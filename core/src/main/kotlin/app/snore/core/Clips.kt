package app.snore.core

/** Что записано. */
enum class ClipKind(val id: String) { SNORE("snore"), FART("fart") }

/** Сведения о записи. [score]: для храпа громкость в дБ×10, для пука длительность в мс. */
data class ClipInfo(val kind: ClipKind, val timeMs: Long, val score: Int)

/** Сколько записей хранить и как долго. */
object ClipRules {
    const val KEEP_PER_NIGHT = 5
    const val MAX_AGE_MS = 7L * 24 * 3600 * 1000

    /** Что удалить: всё старше 7 дней и всё сверх 5 лучших за ночь каждого вида. */
    fun toDelete(clips: List<ClipInfo>, nowMs: Long, nightKey: (Long) -> String): List<ClipInfo> {
        val (old, fresh) = clips.partition { nowMs - it.timeMs > MAX_AGE_MS }
        val extra = fresh.groupBy { it.kind to nightKey(it.timeMs) }
            .values.flatMap { group -> group.sortedByDescending { it.score }.drop(KEEP_PER_NIGHT) }
        return old + extra
    }
}

/** Кольцевой буфер последних [capacity] отсчётов. Позиции считаются от начала прослушивания. */
class AudioRing(private val capacity: Int) {
    private val data = ShortArray(capacity)

    var total = 0L
        private set

    fun write(samples: ShortArray, count: Int) {
        for (i in 0 until count) data[((total + i) % capacity).toInt()] = samples[i]
        total += count
    }

    /** Отсчёты [from, to); то, что уже вытеснено или ещё не записано, отрезается. */
    fun read(from: Long, to: Long): ShortArray {
        val a = maxOf(from, total - capacity, 0L)
        val b = minOf(to, total)
        if (b <= a) return ShortArray(0)
        return ShortArray((b - a).toInt()) { data[((a + it) % capacity).toInt()] }
    }
}

class AudioClip(val info: ClipInfo, val samples: ShortArray)

/**
 * Вырезает из потока звука короткие записи. Храп: 10 секунд, из них 3 до начала.
 * Пук: от 1,5 секунды до начала, 5 секунд (до 8, если звук длится).
 */
class ClipCapture(private val sampleRate: Int) {
    private class Pending(val from: Long, val timeMs: Long, var durationMs: Long = 0, var sounding: Boolean = true)

    private val ring = AudioRing(sampleRate * 16)
    private var snore: Pending? = null
    private var fart: Pending? = null
    private var nextSnoreAt = 0L
    private val muted = ArrayDeque<LongRange>()

    /** Телефон сейчас вибрирует: ближайшие 3 секунды не считать при измерении громкости. */
    fun mute() {
        muted.addLast(ring.total until ring.total + sampleRate * 3L)
        while (muted.size > 8) muted.removeFirst()
    }

    /**
     * Подать очередной шаг звука. [snoring] - сейчас слышен храп, [newFart] - на этом шаге засчитан
     * новый пук, [farting] - звук пука ещё длится. Возвращает готовые записи.
     */
    fun feed(samples: ShortArray, count: Int, nowMs: Long, snoring: Boolean, newFart: Boolean, farting: Boolean): List<AudioClip> {
        ring.write(samples, count)
        val stepMs = count * 1000L / sampleRate
        val done = mutableListOf<AudioClip>()

        if (snore == null && snoring && ring.total >= nextSnoreAt) {
            snore = Pending(ring.total - count - sampleRate * 3L, nowMs - stepMs)
        }
        snore?.let { if (ring.total >= it.from + sampleRate * 10L) done += finishSnore(it) }

        if (fart == null && newFart) {
            fart = Pending(ring.total - count - sampleRate * 3L / 2, nowMs - stepMs)
        }
        fart?.let {
            if (it.sounding && farting) it.durationMs += stepMs else it.sounding = false
            val length = ring.total - it.from
            if (length >= sampleRate * 8L || (length >= sampleRate * 5L && !it.sounding)) done += finishFart(it)
        }
        return done
    }

    /** Прослушивание остановлено: отдать то, что не успело дозаписаться. */
    fun finish(): List<AudioClip> = listOfNotNull(snore?.let { finishSnore(it) }, fart?.let { finishFart(it) })

    private fun finishSnore(p: Pending): AudioClip {
        snore = null
        nextSnoreAt = ring.total + sampleRate * 20L
        val from = maxOf(p.from, 0L)
        val samples = ring.read(from, from + sampleRate * 10L)
        val frame = sampleRate / 10
        var loudest = -120f
        var off = 0
        while (off + frame <= samples.size) {
            val at = from + off
            if (muted.none { at in it }) loudest = maxOf(loudest, LoudnessGate.levelDb(samples, off, frame))
            off += frame
        }
        return AudioClip(ClipInfo(ClipKind.SNORE, p.timeMs, (loudest * 10).toInt()), samples)
    }

    private fun finishFart(p: Pending): AudioClip {
        fart = null
        val from = maxOf(p.from, 0L)
        return AudioClip(ClipInfo(ClipKind.FART, p.timeMs, p.durationMs.toInt()), ring.read(from, from + sampleRate * 8L))
    }
}
