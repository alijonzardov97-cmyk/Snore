package app.snore.core

/** Вибрация, отправленная на браслет. */
data class VibrationEvent(val timeMs: Long, val level: Int)

/** Итог одной ночи. [date] = "yyyy-MM-dd" (дата вечера, когда легли спать). */
data class NightRecord(
    val date: String,
    val listenedSec: Int,
    val snoringSec: Int,
    /** Секунды храпа по часам суток, 24 значения, индекс = час. */
    val hourlySnoringSec: List<Int>,
    val vibrations: List<VibrationEvent>,
    /** Расход заряда за ночь, %, null если неизвестен (например, на зарядке). */
    val batteryDropPct: Int? = null,
    /** Сколько раз за ночь нейросеть услышала класс "Fart" (только если счётчик включён в настройках). */
    val fartCount: Int = 0,
    val hourlyFarts: List<Int> = List(24) { 0 },
    /** Сколько раз звук "Fart" держался не меньше 1,5 с ("Мега-пук"). */
    val megaFartCount: Int = 0,
    /** Самый долгий звук "Fart" за ночь, мс. */
    val longestFartMs: Int = 0,
    /** Наименьший промежуток между двумя пуками за ночь, секунды (null, если пуков меньше двух). */
    val minFartGapSec: Int? = null,
    /** Счётчик пуков был включён в эту ночь (нужно, чтобы отличить "0 пуков" от "не считали"). */
    val fartsTracked: Boolean = false,
) {
    /** Доля времени прослушивания, когда был храп, 0..1. */
    val snoreFraction: Float
        get() = if (listenedSec > 0) snoringSec.toFloat() / listenedSec else 0f
}

/** Сравнение первой и последней недели. Доли в процентах (0..100). */
data class TrendSummary(
    val firstWeekPct: Float,
    val lastWeekPct: Float,
    /** Изменение в процентах от первой недели, отрицательное = храпа стало меньше. null, если в начале храпа не было. */
    val changePct: Float?,
    val firstWeekVibrations: Float,
    val lastWeekVibrations: Float,
)

object NightStats {
    /** Ночи короче этого времени не учитываются в динамике. */
    const val MIN_LISTENED_SEC = 1_800
    const val WEEK = 7

    /** Нужно минимум 2 недели ночей, чтобы сравнение что-то значило. */
    fun trend(records: List<NightRecord>): TrendSummary? {
        val valid = records.filter { it.listenedSec >= MIN_LISTENED_SEC }.sortedBy { it.date }
        if (valid.size < 2 * WEEK) return null
        val first = valid.take(WEEK)
        val last = valid.takeLast(WEEK)
        val f = first.map { it.snoreFraction }.average().toFloat() * 100
        val l = last.map { it.snoreFraction }.average().toFloat() * 100
        return TrendSummary(
            firstWeekPct = f,
            lastWeekPct = l,
            changePct = if (f > 0f) (l - f) / f * 100 else null,
            firstWeekVibrations = first.map { it.vibrations.size }.average().toFloat(),
            lastWeekVibrations = last.map { it.vibrations.size }.average().toFloat(),
        )
    }

    /** Прямая y = a + b*x по методу наименьших квадратов, x = 0..n-1. Возвращает (a, b). */
    fun linearFit(values: List<Float>): Pair<Float, Float>? {
        val n = values.size
        if (n < 2) return null
        val mx = (n - 1) / 2.0
        val my = values.average()
        var num = 0.0
        var den = 0.0
        for (i in 0 until n) {
            num += (i - mx) * (values[i] - my)
            den += (i - mx) * (i - mx)
        }
        val b = num / den
        return Pair((my - b * mx).toFloat(), b.toFloat())
    }
}
