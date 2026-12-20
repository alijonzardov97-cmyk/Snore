package app.snore.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NightStatsTest {

    private fun night(day: Int, fractionPct: Int, vibrations: Int = 0, listened: Int = 28_800) = NightRecord(
        date = "2026-12-%02d".format(day),
        listenedSec = listened,
        snoringSec = listened * fractionPct / 100,
        hourlySnoringSec = List(24) { 0 },
        vibrations = List(vibrations) { VibrationEvent(it.toLong(), 1) },
    )

    @Test
    fun notEnoughNightsGivesNull() {
        assertNull(NightStats.trend((1..13).map { night(it, 20) }))
    }

    @Test
    fun trendComparesFirstAndLastWeek() {
        val records = (1..14).map { night(it, if (it <= 7) 25 else 15, vibrations = if (it <= 7) 6 else 3) }
        val t = assertNotNull(NightStats.trend(records))
        assertTrue(abs(t.firstWeekPct - 25f) < 0.1f)
        assertTrue(abs(t.lastWeekPct - 15f) < 0.1f)
        assertTrue(abs(t.changePct!! + 40f) < 0.5f)
        assertTrue(abs(t.firstWeekVibrations - 6f) < 0.01f)
        assertTrue(abs(t.lastWeekVibrations - 3f) < 0.01f)
    }

    @Test
    fun shortNightsAreIgnored() {
        val records = (1..14).map { night(it, 20) } + night(15, 90, listened = 600)
        val t = assertNotNull(NightStats.trend(records))
        assertTrue(abs(t.lastWeekPct - 20f) < 0.1f)
    }

    @Test
    fun linearFitFindsSlope() {
        val (a, b) = assertNotNull(NightStats.linearFit(listOf(10f, 8f, 6f, 4f)))
        assertTrue(abs(a - 10f) < 0.001f)
        assertTrue(abs(b + 2f) < 0.001f)
        assertNull(NightStats.linearFit(listOf(1f)))
    }
}
