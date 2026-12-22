package app.snore

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.BatteryManager
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.ServiceCompat
import app.snore.core.ClipCapture
import app.snore.core.DetectorConfig
import app.snore.core.EventCounter
import app.snore.core.LoudnessGate
import app.snore.core.SnoreDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.tensorflow.lite.task.audio.classifier.AudioClassifier

/**
 * Foreground-сервис: слушает микрофон, при храпе вибрирует браслет.
 *
 * Экономия энергии:
 *  - звук читается пачками по [SettingsStore.stepMs] (процессор просыпается раз в шаг, а не десять раз в секунду);
 *  - [LoudnessGate] на сыром звуке решает, нужна ли нейросеть, в тишине YAMNet не запускается;
 *  - шаг 1 с = окна YAMNet без перекрытия, нейросеть считает вдвое реже, чем при 0,5 с.
 */
class SnoreService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var bracelet: Bracelet? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, buildNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
        )
        if (job == null) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "snore:listen").apply {
                acquire(MAX_SESSION_MS + 60_000L)
            }
            bracelet = LinkBracelet(this)
            SnoreState.error.value = null
            SnoreState.triggers.value = 0
            SnoreState.nnShare.value = 0f
            SnoreState.startedAt.value = android.os.SystemClock.elapsedRealtime()
            SnoreState.running.value = true
            job = scope.launch { detectLoop() }
        }
        return START_STICKY
    }

    private fun isCharging(): Boolean {
        val i = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val status = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        return status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    }

    private fun batteryPct(): Int {
        val bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }

    private fun createRecord(sampleRate: Int, bufferBytes: Int): AudioRecord {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val unprocessed = am.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
        val source = if (unprocessed) MediaRecorder.AudioSource.UNPROCESSED else MediaRecorder.AudioSource.MIC
        return AudioRecord(
            source, sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufferBytes,
        )
    }

    private fun fail(message: String) {
        SnoreState.error.value = message
        stopSelf()
    }

    private fun detectLoop() {
        if (SettingsStore.chargingOnly.value && !isCharging()) {
            fail("Включён режим «только на зарядке»: подключите зарядку.")
            return
        }

        val options = AudioClassifier.AudioClassifierOptions.builder().setMaxResults(-1).build()
        val classifier = try {
            AudioClassifier.createFromFileAndOptions(this, MODEL_FILE, options)
        } catch (e: Exception) {
            Log.e(TAG, "Model load failed", e)
            fail("Не удалось загрузить $MODEL_FILE: положите модель в app/src/main/assets (scripts/fetch_model.sh)")
            return
        }

        val tensor = classifier.createInputTensorAudio()
        val sampleRate = tensor.format.sampleRate
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        // Буфер на 4 секунды: даже если процессор поспит, звук не потеряется.
        val record = createRecord(sampleRate, maxOf(minBuf, sampleRate * 2 * 4))
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            classifier.close()
            fail("Не удалось открыть микрофон (нет разрешения?)")
            return
        }

        val gate = LoudnessGate()
        val detector = SnoreDetector(DetectorConfig())
        val recorder = NightRecorder()
        val fartCounter = EventCounter()
        SnoreState.farts.value = 0
        var capture: ClipCapture? = null
        val startedMs = SystemClock.elapsedRealtime()
        val batteryAtStart = batteryPct()
        val chargingAtStart = isCharging()

        var buf = ShortArray(0)
        var steps = 0L
        var nnRuns = 0L

        try {
            record.startRecording()
            while (scope.isActive) {
                val stepMs = SettingsStore.stepMs.value
                val n = (sampleRate * stepMs / 1000).toInt()
                if (buf.size != n) buf = ShortArray(n)

                var read = 0
                while (read < n && scope.isActive) {
                    val r = record.read(buf, read, n - read)
                    if (r <= 0) {
                        SnoreState.error.value = "Ошибка чтения микрофона ($r)"
                        return
                    }
                    read += r
                }
                if (!scope.isActive) break
                val now = SystemClock.elapsedRealtime()
                tensor.load(buf, 0, read)

                // Предфильтр: уровень по кадрам 100 мс.
                var needNn = !SettingsStore.prefilter.value
                if (!needNn) {
                    val frame = sampleRate / 10
                    var off = 0
                    while (off + frame <= read) {
                        val frameTime = now - stepMs + off * 1000L / sampleRate
                        if (gate.update(frameTime, LoudnessGate.levelDb(buf, off, frame))) needNn = true
                        off += frame
                    }
                }

                var score = 0f
                var fartScore = 0f
                if (needNn) {
                    nnRuns++
                    val categories = classifier.classify(tensor).flatMap { it.categories }
                    score = categories.firstOrNull { it.label.equals("Snoring", ignoreCase = true) }?.score ?: 0f
                    if (SettingsStore.countFarts.value) {
                        fartScore = categories.firstOrNull { it.label.equals("Fart", ignoreCase = true) }?.score ?: 0f
                    }
                }
                var newFart = false
                if (SettingsStore.countFarts.value) {
                    if (fartCounter.onScore(now, fartScore, stepMs.toLong())) {
                        newFart = true
                        SnoreState.farts.value += 1
                        recorder.addFart()
                    }
                    if (fartCounter.megaReached) recorder.addMegaFart()
                    recorder.noteFartCounting(fartCounter.longestMs)
                }
                steps++

                val threshold = SettingsStore.threshold.value
                detector.config = detector.config.copy(
                    scoreThreshold = threshold,
                    maxLevel = SettingsStore.maxLevel.value,
                    minEventsInSeries = SettingsStore.minEvents.value,
                    cooldownMs = SettingsStore.cooldownSec.value * 1_000L,
                )
                val trigger = detector.onScore(now, score)
                recorder.addStep(stepMs, score >= threshold)

                if (SettingsStore.recordSound.value) {
                    val cap = capture ?: ClipCapture(sampleRate).also { capture = it }
                    val farting = SettingsStore.countFarts.value && fartScore >= fartCounter.threshold
                    cap.feed(buf, read, System.currentTimeMillis(), score >= threshold, newFart, farting)
                        .forEach { ClipStore.save(it, sampleRate) }
                    if (trigger != null) cap.mute()
                } else {
                    capture = null
                }

                SnoreState.score.value = score
                SnoreState.eventsInSeries.value = detector.eventsInSeries
                SnoreState.nnShare.value = nnRuns.toFloat() / steps
                if (trigger != null) {
                    SnoreState.triggers.value += 1
                    recorder.addVibration(trigger.level)
                    bracelet?.vibrate(trigger.level)
                }

                if (SettingsStore.autostop.value && now - startedMs > MAX_SESSION_MS) {
                    stopSelf()
                    break
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Detection failed", e)
            SnoreState.error.value = "Ошибка записи/классификации: ${e.message}"
        } finally {
            runCatching { record.stop() }
            record.release()
            classifier.close()
            capture?.finish()?.forEach { ClipStore.save(it, sampleRate) }
            if (!chargingAtStart && !isCharging()) {
                recorder.setBatteryDrop((batteryAtStart - batteryPct()).coerceAtLeast(0))
            }
            recorder.flush()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        bracelet?.close()
        wakeLock?.let { if (it.isHeld) it.release() }
        SnoreState.running.value = false
        SnoreState.score.value = 0f
        SnoreState.eventsInSeries.value = 0
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Прослушивание", NotificationManager.IMPORTANCE_LOW),
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, SnoreService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("Snore слушает")
            .setContentText("Детектор храпа активен")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Стоп", stop).build())
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val TAG = "SnoreService"
        private const val MODEL_FILE = "yamnet.tflite"
        private const val CHANNEL_ID = "snore_listen"
        private const val NOTIFICATION_ID = 1
        private const val MAX_SESSION_MS = 8 * 60 * 60 * 1000L
        const val ACTION_STOP = "app.snore.STOP"
    }
}
