package app.snore.core

/**
 * Параметры логики срабатывания. Все времена в миллисекундах.
 */
data class DetectorConfig(
    /** Порог оценки класса "Snoring" (0..1), выше которого кадр считается храпом. */
    val scoreThreshold: Float = 0.35f,
    /** Храп ближе этого интервала к предыдущему считается тем же событием. */
    val minEventGapMs: Long = 1_500,
    /** Если между событиями больше этого времени, серия обрывается (дыхание ~3-6 с). */
    val maxSeriesGapMs: Long = 10_000,
    /** Сколько событий подряд нужно, чтобы сработать. */
    val minEventsInSeries: Int = 3,
    /** Пауза после срабатывания. */
    val cooldownMs: Long = 180_000,
    /** Если новое срабатывание в пределах этого окна после прошлого, сила растёт. */
    val escalationWindowMs: Long = 900_000,
    /** Максимальный уровень вибрации. */
    val maxLevel: Int = 3,
)

/** Команда на вибрацию. level: 1..maxLevel. */
data class Trigger(val level: Int, val timestampMs: Long)

/**
 * Превращает поток оценок классификатора (одна оценка на кадр) в решение "вибрировать".
 * Не зависит от Android, поэтому тестируется на JVM.
 *
 * Событие храпа = переход оценки через порог снизу вверх. Срабатывание = серия из
 * [DetectorConfig.minEventsInSeries] событий с интервалами не больше [DetectorConfig.maxSeriesGapMs].
 */
class SnoreDetector(var config: DetectorConfig = DetectorConfig()) {

    private val eventStarts = ArrayDeque<Long>()
    private var inEvent = false
    private var cooldownUntilMs = Long.MIN_VALUE
    private var lastTriggerMs = Long.MIN_VALUE
    private var level = 0

    /** Сколько событий в текущей серии (для UI). */
    val eventsInSeries: Int get() = eventStarts.size

    /** Подать оценку класса "Snoring" с отметкой времени. Возвращает [Trigger], если пора вибрировать. */
    fun onScore(timestampMs: Long, score: Float): Trigger? {
        val c = config

        if (score < c.scoreThreshold) {
            inEvent = false
            val last = eventStarts.lastOrNull()
            if (last != null && timestampMs - last > c.maxSeriesGapMs) eventStarts.clear()
            return null
        }

        // Выше порога: считаем только фронт, длинный храп = одно событие.
        if (inEvent) return null
        inEvent = true

        val last = eventStarts.lastOrNull()
        if (last != null) {
            val gap = timestampMs - last
            if (gap < c.minEventGapMs) return null
            if (gap > c.maxSeriesGapMs) eventStarts.clear()
        }
        eventStarts.addLast(timestampMs)
        if (eventStarts.size < c.minEventsInSeries) return null

        eventStarts.clear()
        if (timestampMs < cooldownUntilMs) return null

        level = if (lastTriggerMs != Long.MIN_VALUE && timestampMs - lastTriggerMs <= c.escalationWindowMs) {
            minOf(level + 1, c.maxLevel)
        } else {
            1
        }
        lastTriggerMs = timestampMs
        cooldownUntilMs = timestampMs + c.cooldownMs
        return Trigger(level, timestampMs)
    }

    fun reset() {
        eventStarts.clear()
        inEvent = false
        cooldownUntilMs = Long.MIN_VALUE
        lastTriggerMs = Long.MIN_VALUE
        level = 0
    }
}
