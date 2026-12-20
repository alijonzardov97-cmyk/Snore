package app.snore.core

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AchievementsTest {
    private val base = LocalDate.of(2026, 1, 1)

    private fun night(
        day: Int,
        farts: Int = 0,
        snoringSec: Int = 1_000,
        vibrations: Int = 1,
        tracked: Boolean = true,
        mega: Int = 0,
        longestMs: Int = 0,
        gapSec: Int? = null,
        hourly: Map<Int, Int> = emptyMap(),
    ) = NightRecord(
        date = base.plusDays(day.toLong()).toString(),
        listenedSec = 25_000,
        snoringSec = snoringSec,
        hourlySnoringSec = List(24) { 0 },
        vibrations = List(vibrations) { VibrationEvent(it.toLong(), 1) },
        fartCount = farts,
        hourlyFarts = List(24) { hourly[it] ?: 0 },
        megaFartCount = mega,
        longestFartMs = longestMs,
        minFartGapSec = gapSec,
        fartsTracked = tracked,
    )

    private fun get(r: List<Achievements.Result>, id: String) = r.first { it.id == id }

    @Test
    fun noRecordsNothingUnlocked() {
        val r = Achievements.evaluate(emptyList())
        assertEquals(Achievements.ids.size, r.size)
        assertTrue(r.all { it.unlockedOn == null })
    }

    @Test
    fun quietEveningNeedsTrackedZeroNight() {
        assertNull(get(Achievements.evaluate(listOf(night(0, farts = 0, tracked = false))), "quiet_evening").unlockedOn)
        assertNotNull(get(Achievements.evaluate(listOf(night(0, farts = 0))), "quiet_evening").unlockedOn)
    }

    @Test
    fun shortNightsAreIgnored() {
        val short = night(0).copy(listenedSec = 600)
        assertTrue(Achievements.evaluate(listOf(short)).all { it.unlockedOn == null })
    }

    @Test
    fun warmupOrchestraAndProgress() {
        val r = Achievements.evaluate(listOf(night(0, farts = 9)))
        assertEquals("2026-01-01", get(r, "warmup").unlockedOn)
        assertNull(get(r, "orchestra").unlockedOn)
        assertEquals(9, get(r, "orchestra").progress)
        assertEquals(15, get(r, "orchestra").target)
    }

    @Test
    fun unlockDateIsFirstNightItHappened() {
        val r = Achievements.evaluate(listOf(night(0, farts = 1), night(1, farts = 6), night(2, farts = 7)))
        assertEquals("2026-01-02", get(r, "warmup").unlockedOn)
    }

    @Test
    fun persistenceNeedsConsecutiveDates() {
        val gap = (0..6).filter { it != 3 }.map { night(it, farts = 1) }
        assertNull(get(Achievements.evaluate(gap), "persistence").unlockedOn)
        val ok = (0..6).map { night(it, farts = 1) }
        assertEquals("2026-01-07", get(Achievements.evaluate(ok), "persistence").unlockedOn)
    }

    @Test
    fun cleanWeek() {
        val r = Achievements.evaluate((0..6).map { night(it, farts = 0) })
        assertEquals("2026-01-07", get(r, "clean_week").unlockedOn)
    }

    @Test
    fun totalsHundred() {
        val r = Achievements.evaluate((0..9).map { night(it, farts = 10) })
        assertEquals("2026-01-10", get(r, "hundred").unlockedOn)
        assertNull(get(r, "millennium").unlockedOn)
    }

    @Test
    fun megaAndSeries() {
        val r = Achievements.evaluate(listOf(night(0, mega = 1, longestMs = 1_800), night(1, mega = 3)))
        assertEquals("2026-01-01", get(r, "mega").unlockedOn)
        assertEquals("2026-01-02", get(r, "mega_series").unlockedOn)
        val none = Achievements.evaluate(listOf(night(0, longestMs = 900)))
        assertEquals(900, get(none, "mega").progress)
        assertEquals(1_500, get(none, "mega").target)
    }

    @Test
    fun doubleSalvoByGap() {
        assertNotNull(get(Achievements.evaluate(listOf(night(0, farts = 2, gapSec = 45))), "double_salvo").unlockedOn)
        assertNull(get(Achievements.evaluate(listOf(night(0, farts = 2, gapSec = 120))), "double_salvo").unlockedOn)
    }

    @Test
    fun hoursAchievements() {
        val r = Achievements.evaluate(listOf(night(0, farts = 3, hourly = mapOf(3 to 1, 6 to 1, 22 to 1))))
        assertNotNull(get(r, "night_watch").unlockedOn)
        assertNotNull(get(r, "alarm").unlockedOn)
        assertNotNull(get(r, "early_bird").unlockedOn)
        assertNull(get(Achievements.evaluate(listOf(night(0, farts = 1, hourly = mapOf(1 to 1)))), "early_bird").unlockedOn)
    }

    @Test
    fun personalRecordNeedsHistory() {
        val r = Achievements.evaluate(listOf(night(0, farts = 2), night(1, farts = 3)))
        assertNull(get(r, "personal_record").unlockedOn)
        val r2 = Achievements.evaluate(listOf(night(0, farts = 2), night(1, farts = 3), night(2, farts = 4)))
        assertEquals("2026-01-03", get(r2, "personal_record").unlockedOn)
    }

    @Test
    fun exhaledComparesMonths() {
        val prev = (0..9).map { night(it, farts = 8) }
        val now = (35..44).map { night(it, farts = 3) }
        assertNotNull(get(Achievements.evaluate(prev + now), "exhaled").unlockedOn)
        val worse = (35..44).map { night(it, farts = 12) }
        assertNull(get(Achievements.evaluate(prev + worse), "exhaled").unlockedOn)
    }

    @Test
    fun snoreAchievements() {
        val r = Achievements.evaluate(listOf(night(0, snoringSec = 120, vibrations = 0, tracked = false)))
        assertNotNull(get(r, "quiet_harbor").unlockedOn)
        assertNotNull(get(r, "no_bracelet").unlockedOn)
        assertFalse(get(Achievements.evaluate(listOf(night(0, snoringSec = 900, vibrations = 2))), "quiet_harbor").unlockedOn != null)
    }

    @Test
    fun calmWeekAndMinus30() {
        val calm = Achievements.evaluate((0..6).map { night(it, vibrations = 0) })
        assertEquals("2026-01-07", get(calm, "calm_week").unlockedOn)
        // 14 ночей: храп в первой неделе 4000 с, в последней 2000 с (-50%)
        val nights = (0..6).map { night(it, snoringSec = 4_000) } + (7..13).map { night(it, snoringSec = 2_000) }
        assertEquals("2026-01-14", get(Achievements.evaluate(nights), "minus30").unlockedOn)
    }
}
