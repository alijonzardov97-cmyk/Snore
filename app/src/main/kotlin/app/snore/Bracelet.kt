package app.snore

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log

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
        val ms = when (level) {
            1 -> 300L
            2 -> 600L
            else -> 1_000L
        }
        Log.i("Bracelet", "vibrate level=$level ($ms ms)")
        if (SettingsStore.phoneVibrate.value) {
            vibrator?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }
}
