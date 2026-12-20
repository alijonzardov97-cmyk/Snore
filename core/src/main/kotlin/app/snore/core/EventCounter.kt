package app.snore.core

/**
 * Считает короткие звуковые события по оценке одного класса: по одному событию на каждый подъём
 * оценки выше порога, не чаще чем раз в [minGapMs]. Не зависит от Android.
 *
 * Дополнительно меряет длительность звука (только по времени, без громкости): если оценка держится
 * выше порога не меньше [megaMinMs], это "мега-событие" (достижение "Мега-пук"). Длительность =
 * время от начала подъёма до последнего шага выше порога + длина шага.
 */
class EventCounter(
    var threshold: Float = 0.4f,
    private val minGapMs: Long = 2_500,
    private val megaMinMs: Long = 1_500,
) {
    private var inEvent = false
    private var lastMs = Long.MIN_VALUE
    private var riseMs = 0L
    private var megaDone = false

    var count = 0
        private set

    /** Сколько звуков продлилось не меньше [megaMinMs]. */
    var megaCount = 0
        private set

    /** true только в вызове [onScore], на котором текущий звук достиг [megaMinMs]. */
    var megaReached = false
        private set

    /** Самый долгий звук за всё время работы счётчика, мс. */
    var longestMs = 0L
        private set

    /** Возвращает true, если засчитано новое событие. [stepMs] - шаг между вызовами. */
    fun onScore(timestampMs: Long, score: Float, stepMs: Long = 500): Boolean {
        megaReached = false
        if (score < threshold) {
            inEvent = false
            return false
        }
        if (!inEvent) {
            riseMs = timestampMs
            megaDone = false
        }
        val dur = timestampMs - riseMs + stepMs
        if (dur > longestMs) longestMs = dur
        if (!megaDone && timestampMs - riseMs + stepMs >= megaMinMs) {
            megaDone = true
            megaReached = true
            megaCount++
        }
        if (inEvent) return false
        inEvent = true
        if (lastMs != Long.MIN_VALUE && timestampMs - lastMs < minGapMs) return false
        lastMs = timestampMs
        count++
        return true
    }

    fun reset() {
        inEvent = false
        lastMs = Long.MIN_VALUE
        count = 0
        megaCount = 0
        megaReached = false
        megaDone = false
        longestMs = 0
    }
}
