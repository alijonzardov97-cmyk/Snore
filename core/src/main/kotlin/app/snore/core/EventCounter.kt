package app.snore.core

/**
 * Считает короткие звуковые события по оценке одного класса: по одному событию на каждый подъём
 * оценки выше порога, не чаще чем раз в [minGapMs]. Не зависит от Android.
 */
class EventCounter(var threshold: Float = 0.4f, private val minGapMs: Long = 2_500) {
    private var inEvent = false
    private var lastMs = Long.MIN_VALUE

    var count = 0
        private set

    /** Возвращает true, если засчитано новое событие. */
    fun onScore(timestampMs: Long, score: Float): Boolean {
        if (score < threshold) {
            inEvent = false
            return false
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
    }
}
