package app.snore.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EventCounterTest {
    @Test
    fun countsEachRiseOnce() {
        val c = EventCounter()
        assertTrue(c.onScore(0, 0.9f))
        assertFalse(c.onScore(500, 0.9f)) // тот же звук
        c.onScore(1_000, 0f)
        assertTrue(c.onScore(5_000, 0.9f))
        assertEquals(2, c.count)
    }

    @Test
    fun closeEventsAreMerged() {
        val c = EventCounter(minGapMs = 2_500)
        assertTrue(c.onScore(0, 0.9f))
        c.onScore(500, 0f)
        assertFalse(c.onScore(1_000, 0.9f))
        assertEquals(1, c.count)
    }

    @Test
    fun belowThresholdIsIgnored() {
        val c = EventCounter(threshold = 0.4f)
        assertFalse(c.onScore(0, 0.39f))
        assertEquals(0, c.count)
    }

    @Test
    fun megaNeedsAtLeast1500ms() {
        val c = EventCounter()
        // шаг 500 мс: три шага подряд = 1500 мс
        c.onScore(0, 0.9f); assertFalse(c.megaReached)
        c.onScore(500, 0.9f); assertFalse(c.megaReached)
        c.onScore(1_000, 0.9f); assertTrue(c.megaReached)
        c.onScore(1_500, 0.9f); assertFalse(c.megaReached) // один раз на звук
        assertEquals(1, c.megaCount)
        assertEquals(1, c.count)
    }

    @Test
    fun shortSoundIsNotMega() {
        val c = EventCounter()
        c.onScore(0, 0.9f); c.onScore(500, 0.9f)
        c.onScore(1_000, 0f)
        assertEquals(0, c.megaCount)
    }

    @Test
    fun megaWorksWithOneSecondStep() {
        val c = EventCounter()
        c.onScore(0, 0.9f, 1_000); assertFalse(c.megaReached)
        c.onScore(1_000, 0.9f, 1_000); assertTrue(c.megaReached)
        assertEquals(1, c.megaCount)
    }
}
