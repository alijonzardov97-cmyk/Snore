package app.snore

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import app.snore.core.Patterns

/**
 * Устройство на руке, которое вибрирует. Основная реализация: [LinkBracelet] (BLE к браслету на nRF52810, см. BraceletLink),
 * запасная: [PhoneBracelet] (вибрирует телефон).
 */
interface Bracelet {
    /** level: 1..3, чем выше, тем сильнее/длиннее вибрация. */
    fun vibrate(level: Int)
    fun close() {}
}

/**
 * Запасной вариант: пишет в лог и (если включено в настройках) вибрирует сам телефон.
 * BLE-протокол браслета: docs/bracelet-protocol.md.
 */
class PhoneBracelet(context: Context) : Bracelet {
    private val vibrator = context.getSystemService(Vibrator::class.java)

    override fun vibrate(level: Int) {
        val pattern = SettingsStore.pattern.value
        val pulses = Patterns.pulses(pattern, level)
        Log.i("Bracelet", "vibrate level=$level pattern=$pattern pulses=${pulses.size}")
        val v = vibrator ?: return
        if (!SettingsStore.phoneVibrate.value) return
        // Тот же узор, что играет браслет: импульсы, между ними пауза
        val timings = ArrayList<Long>()
        val amps = ArrayList<Int>()
        timings.add(0L); amps.add(0)
        pulses.forEachIndexed { i, p ->
            if (i > 0) { timings.add(Patterns.GAP_MS); amps.add(0) }
            timings.add(p.ms)
            amps.add(when (p.level) { 1 -> 80; 2 -> 160; else -> 255 })
        }
        val effect = if (v.hasAmplitudeControl()) {
            VibrationEffect.createWaveform(timings.toLongArray(), amps.toIntArray(), -1)
        } else {
            VibrationEffect.createWaveform(timings.toLongArray(), -1)
        }
        v.vibrate(effect)
    }
}
