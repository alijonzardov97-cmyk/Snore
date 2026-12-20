package app.snore.core

import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Дешёвый предфильтр перед нейросетью. Следит за уровнем шума комнаты и говорит,
 * стоит ли сейчас запускать YAMNet. В тихую ночь нейросеть простаивает.
 *
 * Звук считается "интересным", если он громче адаптивного фона на [marginDb] и громче [minLevelDb].
 * После такого звука окно остаётся открытым ещё [hangoverMs], чтобы нейросеть увидела весь храп целиком.
 * Фон быстро опускается за тишиной и медленно поднимается за громким звуком, поэтому
 * долгий постоянный шум (телевизор, вентилятор) со временем перестаёт открывать окно.
 */
class LoudnessGate(
    private val marginDb: Float = 8f,
    private val minLevelDb: Float = -60f,
    private val hangoverMs: Long = 4_000,
) {
    private var floorDb = 0f
    private var initialized = false
    private var openUntilMs = Long.MIN_VALUE

    /** Текущая оценка фона, дБFS (для отладки и тестов). */
    val noiseFloorDb: Float get() = floorDb

    /**
     * Подать уровень очередного короткого кадра (около 100 мс).
     * Возвращает true, если нейросеть нужно запускать.
     */
    fun update(nowMs: Long, levelDb: Float): Boolean {
        if (!initialized) {
            floorDb = levelDb
            initialized = true
        }
        val k = if (levelDb < floorDb) 0.2f else 0.002f
        floorDb += (levelDb - floorDb) * k

        if (levelDb > minLevelDb && levelDb > floorDb + marginDb) {
            openUntilMs = nowMs + hangoverMs
        }
        return nowMs <= openUntilMs
    }

    fun reset() {
        initialized = false
        openUntilMs = Long.MIN_VALUE
    }

    companion object {
        /** Среднеквадратичный уровень участка PCM16 в дБFS (0 дБ = полная шкала). */
        fun levelDb(samples: ShortArray, from: Int, count: Int): Float {
            if (count <= 0) return -120f
            var sum = 0.0
            for (i in from until from + count) {
                val v = samples[i] / 32768.0
                sum += v * v
            }
            val rms = sqrt(sum / count)
            return (20 * log10(rms + 1e-9)).toFloat()
        }
    }
}
