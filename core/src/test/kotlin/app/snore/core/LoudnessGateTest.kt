package app.snore.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LoudnessGateTest {

    /** Прогон кадров по 100 мс, возвращает ответы gate. */
    private fun run(g: LoudnessGate, startMs: Long, frames: Int, db: Float): List<Boolean> =
        (0 until frames).map { g.update(startMs + it * 100L, db) }

    @Test
    fun quietRoomKeepsGateClosed() {
        val g = LoudnessGate()
        assertFalse(run(g, 0, 600, -55f).any { it })
    }

    @Test
    fun loudBurstOpensThenClosesAfterHangover() {
        val g = LoudnessGate()
        run(g, 0, 100, -55f)
        val burst = run(g, 10_000, 10, -35f)
        assertTrue(burst.first())
        // сразу после всплеска окно ещё открыто, через 5 с закрыто
        assertTrue(g.update(11_500, -55f))
        assertFalse(g.update(16_500, -55f))
    }

    @Test
    fun belowAbsoluteMinimumNeverOpens() {
        val g = LoudnessGate(minLevelDb = -60f)
        run(g, 0, 100, -90f)
        assertFalse(run(g, 10_000, 20, -65f).any { it })
    }

    @Test
    fun sustainedNoiseIsLearnedAsBackground() {
        val g = LoudnessGate()
        run(g, 0, 100, -55f)
        // 120 с постоянного громкого шума
        val noise = run(g, 10_000, 1_200, -35f)
        assertTrue(noise.first())
        assertFalse(noise.last())
    }

    @Test
    fun levelDbOfSilenceAndFullScale() {
        assertEquals(-120f, LoudnessGate.levelDb(ShortArray(0), 0, 0))
        val full = ShortArray(100) { Short.MAX_VALUE }
        assertTrue(LoudnessGate.levelDb(full, 0, 100) > -0.1f)
        assertTrue(LoudnessGate.levelDb(ShortArray(100), 0, 100) < -100f)
    }
}
