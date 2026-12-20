package app.snore.core

import java.time.LocalDate

/**
 * Достижения. Всё считается по ночным записям: ни отдельного файла, ни "уже получено" не хранится.
 * Дата получения = первая ночь, на которой условие выполнилось (считаем по префиксам записей).
 * Не зависит от Android.
 */
object Achievements {
    /** [unlockedOn] = дата ночи или null; [progress]/[target] для закрытых с числовой целью (target = 0, если цели нет). */
    data class Result(val id: String, val unlockedOn: String?, val progress: Int, val target: Int, val needsFarts: Boolean)

    private class Check(val unlocked: Boolean, val progress: Int = 0, val target: Int = 0)

    private val fartIds = setOf(
        "quiet_evening", "warmup", "night_watch", "exhaled", "personal_record", "orchestra", "symphony",
        "persistence", "clean_week", "hundred", "millennium", "mega", "double_salvo", "mega_series",
        "early_bird", "alarm",
    )

    /** В порядке показа на экране. */
    val ids = listOf(
        "mega",
        "quiet_evening", "warmup", "night_watch", "exhaled", "personal_record", "orchestra", "symphony",
        "persistence", "clean_week", "hundred", "millennium", "double_salvo", "mega_series", "early_bird", "alarm",
        "quiet_harbor", "no_bracelet", "minus30", "calm_week",
    )

    const val MEGA_MS = 1_500

    fun evaluate(records: List<NightRecord>): List<Result> {
        val nights = records.filter { it.listenedSec >= NightStats.MIN_LISTENED_SEC }.sortedBy { it.date }
        val firstDate = HashMap<String, String>()
        for (i in nights.indices) {
            val checks = check(nights.subList(0, i + 1))
            for ((id, c) in checks) if (c.unlocked && id !in firstDate) firstDate[id] = nights[i].date
            if (firstDate.size == ids.size) break
        }
        val final = check(nights)
        return ids.map { id ->
            val c = final.getValue(id)
            val done = id in firstDate
            Result(id, firstDate[id], if (done) c.target else c.progress, c.target, id in fartIds)
        }
    }

    private fun tracked(r: NightRecord) = r.fartsTracked || r.fartCount > 0

    private fun check(list: List<NightRecord>): Map<String, Check> {
        val ft = list.filter(::tracked)
        val best = ft.maxOfOrNull { it.fartCount } ?: 0
        val total = ft.sumOf { it.fartCount }
        val persist = longestStreak(ft) { it.fartCount > 0 }
        val clean = longestStreak(ft) { it.fartCount == 0 }
        val calm = longestStreak(list) { it.vibrations.isEmpty() }
        val longest = list.maxOfOrNull { it.longestFartMs } ?: 0
        val m = LinkedHashMap<String, Check>()
        fun put(id: String, ok: Boolean, progress: Int = 0, target: Int = 0) { m[id] = Check(ok, progress, target) }

        put("mega", list.any { it.megaFartCount >= 1 }, minOf(longest, MEGA_MS), MEGA_MS)
        put("quiet_evening", ft.any { it.fartCount == 0 })
        put("warmup", ft.any { it.fartCount >= 5 }, minOf(best, 5), 5)
        put("night_watch", ft.any { it.hourlyFarts.getOrElse(3) { 0 } > 0 })
        put("exhaled", exhaled(ft))
        put("personal_record", personalRecord(ft))
        put("orchestra", best >= 15, minOf(best, 15), 15)
        put("symphony", best >= 30, minOf(best, 30), 30)
        put("persistence", persist >= 7, minOf(persist, 7), 7)
        put("clean_week", clean >= 7, minOf(clean, 7), 7)
        put("hundred", total >= 100, minOf(total, 100), 100)
        put("millennium", total >= 1000, minOf(total, 1000), 1000)
        put("double_salvo", list.any { (it.minFartGapSec ?: Int.MAX_VALUE) <= 60 })
        put("mega_series", list.any { it.megaFartCount >= 3 }, minOf(list.maxOfOrNull { it.megaFartCount } ?: 0, 3), 3)
        put("early_bird", list.any { r -> (18..22).any { r.hourlyFarts.getOrElse(it) { 0 } > 0 } })
        put("alarm", list.any { it.hourlyFarts.getOrElse(6) { 0 } > 0 })
        put("quiet_harbor", list.any { it.snoringSec < 300 })
        put("no_bracelet", list.any { it.vibrations.isEmpty() })
        val change = NightStats.trend(list)?.changePct
        put("minus30", change != null && change <= -30f)
        put("calm_week", calm >= 7, minOf(calm, 7), 7)
        return m
    }

    /** Самая длинная серия ночей подряд (по датам), для которых [pred] верно. [sorted] отсортирован по дате. */
    private fun longestStreak(sorted: List<NightRecord>, pred: (NightRecord) -> Boolean): Int {
        var best = 0
        var cur = 0
        var prev: LocalDate? = null
        for (r in sorted) {
            val d = LocalDate.parse(r.date)
            if (!pred(r)) { cur = 0; prev = null; continue }
            cur = if (prev != null && prev.plusDays(1) == d) cur + 1 else 1
            prev = d
            if (cur > best) best = cur
        }
        return best
    }

    /** Новый рекорд за ночь: больше любой прошлой, при условии что до него было минимум две ночи со счётчиком. */
    private fun personalRecord(ft: List<NightRecord>): Boolean {
        var max = 0
        for ((i, r) in ft.withIndex()) {
            if (i >= 2 && r.fartCount >= 1 && r.fartCount > max) return true
            if (r.fartCount > max) max = r.fartCount
        }
        return false
    }

    /** Среднее число пуков за ночь за последние 30 дней меньше, чем за 30 дней до них (в каждом окне минимум 7 ночей). */
    private fun exhaled(ft: List<NightRecord>): Boolean {
        val last = ft.lastOrNull() ?: return false
        val end = LocalDate.parse(last.date)
        val cut1 = end.minusDays(30).toString()
        val cut2 = end.minusDays(60).toString()
        val now = ft.filter { it.date > cut1 }
        val before = ft.filter { it.date > cut2 && it.date <= cut1 }
        if (now.size < 7 || before.size < 7) return false
        return now.map { it.fartCount }.average() < before.map { it.fartCount }.average()
    }
}
