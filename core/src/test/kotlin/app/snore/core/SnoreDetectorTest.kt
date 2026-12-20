package app.snore.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SnoreDetectorTest {

    /** Один храп: два кадра выше порога (~1 с), потом тишина. Возвращает первый Trigger. */
    private fun snore(d: SnoreDetector, t: Long): Trigger? =
        listOf(d.onScore(t, 0.9f), d.onScore(t + 500, 0.9f), d.onScore(t + 1000, 0f))
            .firstOrNull { it != null }

    @Test
    fun threeSnoresInARowTrigger() {
        val d = SnoreDetector()
        assertNull(snore(d, 0))
        assertNull(snore(d, 4_000))
        val t = snore(d, 8_000)
        assertNotNull(t)
        assertEquals(1, t.level)
    }

    @Test
    fun singleSnoreTriggersWhenMinEventsIsOne() {
        val d = SnoreDetector(DetectorConfig(minEventsInSeries = 1))
        assertEquals(1, snore(d, 0)?.level)
    }

    @Test
    fun fiveSnoresNeededWhenConfigured() {
        val d = SnoreDetector(DetectorConfig(minEventsInSeries = 5))
        assertNull(snore(d, 0)); assertNull(snore(d, 4_000)); assertNull(snore(d, 8_000)); assertNull(snore(d, 12_000))
        assertNotNull(snore(d, 16_000))
    }

    @Test
    fun longContinuousSnoreIsOneEvent() {
        val d = SnoreDetector()
        var trig: Trigger? = null
        for (i in 0 until 40) trig = d.onScore(i * 500L, 0.9f) ?: trig
        assertNull(trig)
        assertEquals(1, d.eventsInSeries)
    }

    @Test
    fun isolatedEventsDoNotTrigger() {
        val d = SnoreDetector()
        assertNull(snore(d, 0))
        assertNull(snore(d, 30_000))
        assertNull(snore(d, 60_000))
    }

    @Test
    fun closeEventsAreMerged() {
        val d = SnoreDetector()
        d.onScore(0, 0.9f)
        d.onScore(500, 0f)
        d.onScore(1_000, 0.9f) // 1 с после начала: слишком близко, то же событие
        assertEquals(1, d.eventsInSeries)
    }

    @Test
    fun cooldownThenEscalation() {
        val d = SnoreDetector()
        snore(d, 0); snore(d, 4_000)
        assertEquals(1, snore(d, 8_000)?.level)

        // В паузе не срабатывает
        snore(d, 12_000); snore(d, 16_000)
        assertNull(snore(d, 20_000))

        // После паузы срабатывает с большим уровнем
        snore(d, 200_000); snore(d, 204_000)
        assertEquals(2, snore(d, 208_000)?.level)
    }

    @Test
    fun levelResetsAfterEscalationWindow() {
        val d = SnoreDetector()
        snore(d, 0); snore(d, 4_000); snore(d, 8_000)
        val later = 8_000L + 1_000_000
        snore(d, later); snore(d, later + 4_000)
        assertEquals(1, snore(d, later + 8_000)?.level)
    }
}
