package app.snore.core

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BraceletProtocolTest {
    private val key = "00112233445566778899aabbccddeeff"

    @Test
    fun parsesValidQr() {
        val p = BraceletProtocol.parseQr("snore://v1?id=a1b2c3&key=$key")
        assertNotNull(p)
        assertEquals("A1B2C3", p.id)
        assertEquals(key, p.keyHex)
        assertEquals("Snore-A1B2C3", p.advertisedName)
    }

    @Test
    fun parseIgnoresSpacesAndParamOrder() {
        val p = BraceletProtocol.parseQr("  snore://v1?key=${key.uppercase()}&id=A1B2C3\n")
        assertNotNull(p)
        assertEquals(key, p.keyHex)
    }

    @Test
    fun rejectsForeignOrBrokenQr() {
        assertNull(BraceletProtocol.parseQr("https://example.com"))
        assertNull(BraceletProtocol.parseQr("snore://v1?id=A1B2C3"))
        assertNull(BraceletProtocol.parseQr("snore://v1?id=A1B2&key=$key"))
        assertNull(BraceletProtocol.parseQr("snore://v1?id=A1B2C3&key=abcd"))
        assertNull(BraceletProtocol.parseQr("snore://v1?id=ZZZZZZ&key=$key"))
        assertNull(BraceletProtocol.parseQr("snore://v2?id=A1B2C3&key=$key"))
    }

    @Test
    fun commandByteIsClamped() {
        assertEquals(0.toByte(), BraceletProtocol.commandByte(-5))
        assertEquals(2.toByte(), BraceletProtocol.commandByte(2))
        assertEquals(3.toByte(), BraceletProtocol.commandByte(99))
    }

    @Test
    fun authResponseIsStableAndKeyDependent() {
        val nonce = ByteArray(8) { it.toByte() }
        val a = BraceletProtocol.authResponse(key, nonce)
        assertEquals(BraceletProtocol.AUTH_BYTES, a.size)
        assertContentEquals(a, BraceletProtocol.authResponse(key, nonce))
        val other = BraceletProtocol.authResponse("ff".repeat(16), nonce)
        assertTrue(!a.contentEquals(other))
        assertTrue(!a.contentEquals(BraceletProtocol.authResponse(key, ByteArray(8) { 9 })))
    }

    @Test
    fun commandHasLevelAndPattern() {
        assertContentEquals(byteArrayOf(2, 1), BraceletProtocol.command(2, VibrationPattern.TWICE))
        assertContentEquals(byteArrayOf(3, 3), BraceletProtocol.command(3, VibrationPattern.RAMP))
        assertContentEquals(byteArrayOf(0, 0), BraceletProtocol.command(0, VibrationPattern.RAMP))
        assertContentEquals(byteArrayOf(3, 0), BraceletProtocol.command(9, VibrationPattern.ONCE))
    }

    @Test
    fun patternIdsAreStable() {
        assertEquals(listOf(0, 1, 2, 3), VibrationPattern.entries.map { it.id })
        assertEquals(VibrationPattern.TWICE, VibrationPattern.fromId(42))
        assertEquals(VibrationPattern.RAMP, VibrationPattern.fromId(3))
    }

    @Test
    fun pulsesMatchPatterns() {
        assertEquals(1, Patterns.pulses(VibrationPattern.ONCE, 2).size)
        assertEquals(2, Patterns.pulses(VibrationPattern.TWICE, 2).size)
        assertEquals(3, Patterns.pulses(VibrationPattern.THRICE, 1).size)
        assertEquals(listOf(1, 2, 3), Patterns.pulses(VibrationPattern.RAMP, 3).map { it.level })
        assertEquals(listOf(1, 2, 2), Patterns.pulses(VibrationPattern.RAMP, 2).map { it.level })
        assertEquals(listOf(1, 1, 1), Patterns.pulses(VibrationPattern.RAMP, 1).map { it.level })
    }
}
