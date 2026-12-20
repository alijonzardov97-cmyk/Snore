package app.snore.core

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Данные из QR-кода браслета: [id] (6 hex, он же хвост имени в эфире) и секретный [keyHex] (32 hex = 16 байт). */
data class Pairing(val id: String, val keyHex: String) {
    /** Имя, под которым браслет рекламируется по BLE. */
    val advertisedName: String get() = BraceletProtocol.advertisedName(id)
}

/**
 * Протокол телефон <-> браслет (nRF52810). Не зависит от Android, описание для прошивки: docs/bracelet-protocol.md.
 *
 * QR: `snore://v1?id=A1B2C3&key=00112233445566778899aabbccddeeff`.
 * После подключения: прочитать CHALLENGE (8 байт), записать в AUTH первые 8 байт HMAC-SHA256(key, challenge),
 * затем писать в COMMAND по 1 байту: 0 = стоп, 1..3 = сила вибрации.
 */
object BraceletProtocol {
    const val SERVICE = "7a1c0001-6b2d-4f3e-8a90-534e4f524500"
    const val COMMAND = "7a1c0002-6b2d-4f3e-8a90-534e4f524500"
    const val CHALLENGE = "7a1c0003-6b2d-4f3e-8a90-534e4f524500"
    const val AUTH = "7a1c0004-6b2d-4f3e-8a90-534e4f524500"

    /** Стандартный Battery Service (необязательный). */
    const val BATTERY_SERVICE = "0000180f-0000-1000-8000-00805f9b34fb"
    const val BATTERY_LEVEL = "00002a19-0000-1000-8000-00805f9b34fb"

    const val AUTH_BYTES = 8

    private val ID_RE = Regex("^[0-9A-Fa-f]{6}$")
    private val KEY_RE = Regex("^[0-9A-Fa-f]{32}$")

    fun advertisedName(id: String) = "Snore-" + id.uppercase()

    /** Байт команды: 0 = стоп, 1..3 = сила. */
    fun commandByte(level: Int): Byte = level.coerceIn(0, 3).toByte()

    /** Команда из двух байт: [сила 0..3, номер узора]. Сила 0 = стоп. Браслет проигрывает узор сам. */
    fun command(level: Int, pattern: VibrationPattern): ByteArray =
        byteArrayOf(commandByte(level), if (level <= 0) 0 else pattern.id.toByte())

    /** Разбор текста QR-кода. null, если это не QR браслета Snore. */
    fun parseQr(text: String): Pairing? {
        val t = text.trim()
        val prefix = "snore://v1?"
        if (!t.startsWith(prefix)) return null
        val params = t.removePrefix(prefix).split('&').mapNotNull {
            val i = it.indexOf('=')
            if (i <= 0) null else it.substring(0, i) to it.substring(i + 1)
        }.toMap()
        val id = params["id"] ?: return null
        val key = params["key"] ?: return null
        if (!ID_RE.matches(id) || !KEY_RE.matches(key)) return null
        return Pairing(id.uppercase(), key.lowercase())
    }

    /** Ответ на запрос: первые [AUTH_BYTES] байт HMAC-SHA256(ключ, nonce). */
    fun authResponse(keyHex: String, nonce: ByteArray): ByteArray {
        val key = ByteArray(keyHex.length / 2) { keyHex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(nonce).copyOf(AUTH_BYTES)
    }
}

/** Узор вибрации. Номера входят в протокол (docs/bracelet-protocol.md), менять нельзя. */
enum class VibrationPattern(val id: Int) {
    /** Одна длинная вибрация. */
    ONCE(0),
    /** Две коротких. */
    TWICE(1),
    /** Три коротких. */
    THRICE(2),
    /** Три импульса, каждый сильнее предыдущего (но не сильнее выбранной силы). */
    RAMP(3);

    companion object {
        fun fromId(id: Int): VibrationPattern = entries.firstOrNull { it.id == id } ?: TWICE
    }
}

/** Один импульс узора: длительность и сила 1..3. Между импульсами пауза [Patterns.GAP_MS]. */
data class Pulse(val ms: Long, val level: Int)

object Patterns {
    const val GAP_MS = 300L

    /** Узор в виде импульсов. Телефон играет его так же, как браслет. */
    fun pulses(pattern: VibrationPattern, level: Int): List<Pulse> {
        val l = level.coerceIn(1, 3)
        return when (pattern) {
            VibrationPattern.ONCE -> listOf(Pulse(when (l) { 1 -> 400L; 2 -> 700L; else -> 1_000L }, l))
            VibrationPattern.TWICE -> List(2) { Pulse(250L, l) }
            VibrationPattern.THRICE -> List(3) { Pulse(200L, l) }
            VibrationPattern.RAMP -> (1..3).map { Pulse(250L, minOf(it, l)) }
        }
    }
}
