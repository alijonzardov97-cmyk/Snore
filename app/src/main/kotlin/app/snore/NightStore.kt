package app.snore

import android.content.Context
import app.snore.core.NightRecord
import app.snore.core.VibrationEvent
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/** Журнал ночей в файле nights.json (внутреннее хранилище приложения). */
object NightStore {
    private var file: File? = null
    private val lock = Any()

    fun init(context: Context) {
        if (file == null) file = File(context.filesDir, "nights.json")
    }

    fun load(): List<NightRecord> {
        synchronized(lock) {
            val f = file ?: return emptyList()
            if (!f.exists()) return emptyList()
            return try {
                val arr = JSONArray(f.readText())
                (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }.sortedBy { it.date }
            } catch (e: Exception) {
                emptyList()
            }
        }
    }

    fun upsert(record: NightRecord) {
        synchronized(lock) {
            val f = file ?: return
            val all = load().filter { it.date != record.date } + record
            val arr = JSONArray()
            all.sortedBy { it.date }.forEach { arr.put(toJson(it)) }
            f.writeText(arr.toString())
        }
    }

    /** Ночь считается по дате вечера: всё до полудня относится к предыдущей дате. */
    fun nightKey(nowMs: Long = System.currentTimeMillis()): String =
        java.time.Instant.ofEpochMilli(nowMs - 12 * 3_600_000L)
            .atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()

    fun parseDate(key: String): LocalDate = LocalDate.parse(key)

    private fun toJson(r: NightRecord) = JSONObject().apply {
        put("date", r.date)
        put("listenedSec", r.listenedSec)
        put("snoringSec", r.snoringSec)
        put("hourly", JSONArray(r.hourlySnoringSec))
        put("vibrations", JSONArray().also { a ->
            r.vibrations.forEach { a.put(JSONObject().put("t", it.timeMs).put("l", it.level)) }
        })
        r.batteryDropPct?.let { put("batteryDrop", it) }
        put("farts", r.fartCount)
        put("megaFarts", r.megaFartCount)
        put("longestFartMs", r.longestFartMs)
        r.minFartGapSec?.let { put("minFartGapSec", it) }
        put("fartsTracked", r.fartsTracked)
        put("hourlyFarts", JSONArray(r.hourlyFarts))
    }

    private fun fromJson(o: JSONObject): NightRecord {
        val h = o.getJSONArray("hourly")
        val v = o.getJSONArray("vibrations")
        return NightRecord(
            date = o.getString("date"),
            listenedSec = o.getInt("listenedSec"),
            snoringSec = o.getInt("snoringSec"),
            hourlySnoringSec = (0 until h.length()).map { h.getInt(it) },
            vibrations = (0 until v.length()).map {
                val e = v.getJSONObject(it)
                VibrationEvent(e.getLong("t"), e.getInt("l"))
            },
            batteryDropPct = if (o.has("batteryDrop")) o.getInt("batteryDrop") else null,
            fartCount = o.optInt("farts", 0),
            megaFartCount = o.optInt("megaFarts", 0),
            longestFartMs = o.optInt("longestFartMs", 0),
            minFartGapSec = if (o.has("minFartGapSec")) o.getInt("minFartGapSec") else null,
            fartsTracked = o.optBoolean("fartsTracked", false),
            hourlyFarts = o.optJSONArray("hourlyFarts")?.let { a -> (0 until a.length()).map { a.getInt(it) } } ?: List(24) { 0 },
        )
    }
}
