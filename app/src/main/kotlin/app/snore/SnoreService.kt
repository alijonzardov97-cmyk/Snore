package app.snore

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.ServiceCompat
import app.snore.core.DetectorConfig
import app.snore.core.SnoreDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.tensorflow.lite.task.audio.classifier.AudioClassifier

/** Foreground-сервис: слушает микрофон, гоняет YAMNet, при храпе вибрирует браслет. */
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
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "snore:listen").apply { acquire(12 * 60 * 60 * 1000L) }
            bracelet = PhoneBracelet(this)
            SnoreState.error.value = null
            SnoreState.triggers.value = 0
            SnoreState.running.value = true
            job = scope.launch { detectLoop() }
        }
        return START_STICKY
    }

    private suspend fun detectLoop() {
        val options = AudioClassifier.AudioClassifierOptions.builder().setMaxResults(-1).build()
        val classifier = try {
            AudioClassifier.createFromFileAndOptions(this, MODEL_FILE, options)
        } catch (e: Exception) {
            Log.e(TAG, "Model load failed", e)
            SnoreState.error.value = "Не удалось загрузить $MODEL_FILE: положите модель в app/src/main/assets (scripts/fetch_model.sh)"
            stopSelf()
            return
        }

        val tensor = classifier.createInputTensorAudio()
        val record = classifier.createAudioRecord()
        val detector = SnoreDetector(DetectorConfig(scoreThreshold = SnoreState.threshold.value))

        try {
            record.startRecording()
            while (scope.isActive) {
                delay(FRAME_INTERVAL_MS)
                tensor.load(record)
                val results = classifier.classify(tensor)
                val score = results
                    .flatMap { it.categories }
                    .firstOrNull { it.label.equals("Snoring", ignoreCase = true) }
                    ?.score ?: 0f

                detector.config = detector.config.copy(scoreThreshold = SnoreState.threshold.value)
                val trigger = detector.onScore(SystemClock.elapsedRealtime(), score)

                SnoreState.score.value = score
                SnoreState.eventsInSeries.value = detector.eventsInSeries
                if (trigger != null) {
                    SnoreState.triggers.value += 1
                    bracelet?.vibrate(trigger.level)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Detection failed", e)
            SnoreState.error.value = "Ошибка записи/классификации: ${e.message}"
        } finally {
            runCatching { record.stop() }
            record.release()
            classifier.close()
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
        private const val FRAME_INTERVAL_MS = 500L
        const val ACTION_STOP = "app.snore.STOP"
    }
}
