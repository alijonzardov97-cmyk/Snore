package app.snore

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log

/**
 * Устройство на руке, которое вибрирует. Сейчас есть только заглушка [PhoneBracelet],
 * позже здесь появится BLE-клиент к DA14531.
 */
interface Bracelet {
    /** level: 1..3, чем выше, тем сильнее/длиннее вибрация. */
    fun vibrate(level: Int)
    fun close() {}
}

/**
 * Заглушка вместо BLE: пишет в лог и (если включено в настройках) вибрирует сам телефон.
 *
 * Будущий BLE-протокол (предложение): одна GATT-характеристика на запись,
 * 1 байт = level (0 = стоп, 1..3 = сила). Прошивка DA14531 сама выбирает длительность.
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
