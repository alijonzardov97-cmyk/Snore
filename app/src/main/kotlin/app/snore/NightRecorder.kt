package app.snore

import app.snore.core.NightRecord
import app.snore.core.VibrationEvent
import java.util.Calendar

/**
 * Копит итоги текущей сессии и дописывает их к записи этой ночи (если сессий было несколько).
 * Вызывать из одного потока (цикл сервиса).
 */
class NightRecorder(startMs: Long = System.currentTimeMillis()) {
    private val key = NightStore.nightKey(startMs)
    private val base: NightRecord? = NightStore.load().firstOrNull { it.date == key }

    private var listenedMs = 0L
    private var snoringMs = 0L
    private val hourlyMs = LongArray(24)
    private val vibrations = mutableListOf<VibrationEvent>()
    private val hourlyFarts = IntArray(24)
    private var farts = 0
    private var megaFarts = 0
    private var longestFartMs = 0
    private var minGapSec: Int? = null
    private var lastFartMs: Long? = null
    private var fartsTracked = false
    private var batteryDrop: Int? = null
    private var lastFlushMs = System.currentTimeMillis()

    fun addStep(stepMs: Long, snoring: Boolean, nowMs: Long = System.currentTimeMillis()) {
        listenedMs += stepMs
        if (snoring) {
            snoringMs += stepMs
            val hour = Calendar.getInstance().apply { timeInMillis = nowMs }.get(Calendar.HOUR_OF_DAY)
            hourlyMs[hour] += stepMs
        }
        if (nowMs - lastFlushMs > 5 * 60_000L) flush()
    }

    fun addVibration(level: Int, nowMs: Long = System.currentTimeMillis()) {
        vibrations += VibrationEvent(nowMs, level)
    }

    /** Вызывать на каждом шаге, пока счётчик пуков включён. */
    fun noteFartCounting(longestMs: Long) {
        fartsTracked = true
        if (longestMs > longestFartMs) longestFartMs = longestMs.toInt()
    }

    fun addFart(nowMs: Long = System.currentTimeMillis()) {
        lastFartMs?.let { prev ->
            val gap = ((nowMs - prev) / 1000).toInt()
            minGapSec = minGapSec?.let { minOf(it, gap) } ?: gap
        }
        lastFartMs = nowMs
        farts++
        hourlyFarts[Calendar.getInstance().apply { timeInMillis = nowMs }.get(Calendar.HOUR_OF_DAY)]++
    }

    fun addMegaFart() { megaFarts++ }

    fun setBatteryDrop(pct: Int?) { batteryDrop = pct }

    fun flush() {
        lastFlushMs = System.currentTimeMillis()
        if (listenedMs < 1_000) return
        val baseHourly = base?.hourlySnoringSec ?: List(24) { 0 }
        NightStore.upsert(
            NightRecord(
                date = key,
                listenedSec = (base?.listenedSec ?: 0) + (listenedMs / 1000).toInt(),
                snoringSec = (base?.snoringSec ?: 0) + (snoringMs / 1000).toInt(),
                hourlySnoringSec = List(24) { baseHourly.getOrElse(it) { 0 } + (hourlyMs[it] / 1000).toInt() },
                vibrations = (base?.vibrations ?: emptyList()) + vibrations,
                fartCount = (base?.fartCount ?: 0) + farts,
                megaFartCount = (base?.megaFartCount ?: 0) + megaFarts,
                longestFartMs = maxOf(base?.longestFartMs ?: 0, longestFartMs),
                minFartGapSec = listOfNotNull(base?.minFartGapSec, minGapSec).minOrNull(),
                fartsTracked = (base?.fartsTracked ?: false) || fartsTracked,
                hourlyFarts = List(24) { (base?.hourlyFarts?.getOrNull(it) ?: 0) + hourlyFarts[it] },
                batteryDropPct = if (batteryDrop == null) base?.batteryDropPct else (base?.batteryDropPct ?: 0) + batteryDrop!!,
            ),
        )
    }
}
