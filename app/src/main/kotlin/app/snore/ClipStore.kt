package app.snore

import android.content.Context
import app.snore.core.AudioClip
import app.snore.core.ClipInfo
import app.snore.core.ClipKind
import app.snore.core.ClipRules
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/** Записи храпа и пуков: WAV-файлы во внутреннем хранилище, всё о записи - в имени файла. */
object ClipStore {
    private var dir: File? = null
    private val lock = Any()

    fun init(context: Context) {
        dir = File(context.filesDir, "clips").apply { mkdirs() }
        prune()
    }

    fun file(info: ClipInfo): File = File(dir, "${info.kind.id}_${info.timeMs}_${info.score}.wav")

    fun list(): List<ClipInfo> = synchronized(lock) {
        dir?.list().orEmpty().mapNotNull { name ->
            val parts = name.removeSuffix(".wav").split('_')
            if (parts.size != 3) return@mapNotNull null
            val kind = ClipKind.entries.firstOrNull { it.id == parts[0] } ?: return@mapNotNull null
            ClipInfo(kind, parts[1].toLongOrNull() ?: return@mapNotNull null, parts[2].toIntOrNull() ?: return@mapNotNull null)
        }
    }

    fun delete(info: ClipInfo) {
        synchronized(lock) { file(info).delete() }
    }

    fun deleteAll() {
        synchronized(lock) { list().forEach { file(it).delete() } }
    }

    fun save(clip: AudioClip, sampleRate: Int) {
        synchronized(lock) {
            if (dir == null || clip.samples.isEmpty()) return
            runCatching { file(clip.info).writeBytes(wav(clip.samples, sampleRate)) }
            prune()
        }
    }

    private fun prune() {
        synchronized(lock) {
            ClipRules.toDelete(list(), System.currentTimeMillis()) { NightStore.nightKey(it) }.forEach { file(it).delete() }
        }
    }

    /** Тихий сигнал с микрофона усиливаем перед сохранением (не больше чем в 20 раз). */
    private fun wav(samples: ShortArray, sampleRate: Int): ByteArray {
        val peak = samples.maxOf { abs(it.toInt()) }.coerceAtLeast(1)
        val gain = (23_000f / peak).coerceIn(1f, 20f)
        val bytes = samples.size * 2
        val b = ByteBuffer.allocate(44 + bytes).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + bytes).put("WAVEfmt ".toByteArray())
        b.putInt(16).putShort(1).putShort(1).putInt(sampleRate).putInt(sampleRate * 2).putShort(2).putShort(16)
        b.put("data".toByteArray()).putInt(bytes)
        samples.forEach { b.putShort((it * gain).toInt().coerceIn(-32768, 32767).toShort()) }
        return b.array()
    }

    /** Форма звука для рисунка: [bars] пиков, 0..1. */
    fun waveform(info: ClipInfo, bars: Int = 34): List<Float> {
        val bytes = runCatching { file(info).readBytes() }.getOrNull() ?: return emptyList()
        if (bytes.size <= 44) return emptyList()
        val s = ByteBuffer.wrap(bytes, 44, bytes.size - 44).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val per = (s.limit() / bars).coerceAtLeast(1)
        val peaks = List(bars) { i ->
            var m = 0
            for (k in i * per until minOf((i + 1) * per, s.limit())) m = maxOf(m, abs(s.get(k).toInt()))
            m
        }
        val top = peaks.max().coerceAtLeast(1)
        return peaks.map { it.toFloat() / top }
    }
}
