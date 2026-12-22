package app.snore.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ClipsTest {
    private val rate = 1000

    private fun step(c: ClipCapture, snoring: Boolean = false, newFart: Boolean = false, farting: Boolean = false, value: Short = 100) =
        c.feed(ShortArray(rate) { value }, rate, 0L, snoring, newFart, farting)

    @Test
    fun ringKeepsOnlyLastSamples() {
        val r = AudioRing(4)
        r.write(shortArrayOf(1, 2, 3), 3)
        r.write(shortArrayOf(4, 5, 6), 3)
        assertEquals(listOf<Short>(3, 4, 5, 6), r.read(0, 100).toList())
    }

    @Test
    fun snoreClipIsTenSecondsWithPreRoll() {
        val c = ClipCapture(rate)
        repeat(5) { assertTrue(step(c).isEmpty()) }
        assertTrue(step(c, snoring = true).isEmpty())
        repeat(5) { assertTrue(step(c).isEmpty()) }
        val done = step(c)
        assertEquals(1, done.size)
        assertEquals(10 * rate, done[0].samples.size)
    }

    @Test
    fun fartClipMeasuresDuration() {
        val c = ClipCapture(rate)
        repeat(3) { step(c) }
        step(c, newFart = true, farting = true)
        step(c, farting = true)
        step(c)
        val done = (1..3).flatMap { step(c) }
        assertEquals(2000, done.single().info.score)
    }

    @Test
    fun rulesKeepFiveBestAndDropOld() {
        val day = 24L * 3600 * 1000
        val fresh = (1..7).map { ClipInfo(ClipKind.SNORE, 10 * day + it, it) }
        val old = ClipInfo(ClipKind.FART, day, 9000)
        val gone = ClipRules.toDelete(fresh + old, 10 * day + 100) { "night" }
        assertEquals(setOf(old, fresh[0], fresh[1]), gone.toSet())
    }
}
