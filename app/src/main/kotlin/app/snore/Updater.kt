package app.snore

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import app.snore.core.Updates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

data class UpdateInfo(
    val build: Int,
    val url: String,
    val sizeBytes: Long,
    val date: String,
    val notes: String,
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val percent: Int) : UpdateState
    data class Ready(val info: UpdateInfo, val file: File) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/** Обновление из GitHub Releases. Один запрос GET к api.github.com, ничего о пользователе не отправляется. */
object Updater {
    private const val REPO = "alijonzardov97-cmyk/Snore"
    private const val APK_NAME = "app-debug.apk"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state

    fun currentBuild(ctx: Context): Int {
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else @Suppress("DEPRECATION") info.versionCode
    }

    fun versionName(ctx: Context): String =
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?"

    /** Тихая проверка один раз за запуск процесса. */
    fun checkOnce(ctx: Context) {
        if (_state.value == UpdateState.Idle) check(ctx)
    }

    fun check(ctx: Context) {
        val s = _state.value
        if (s is UpdateState.Checking || s is UpdateState.Downloading) return
        val current = currentBuild(ctx)
        _state.value = UpdateState.Checking
        scope.launch {
            _state.value = try {
                val found = fetchWithFallback()
                if (found != null && Updates.isNewer(found.build, current)) UpdateState.Available(found) else UpdateState.UpToDate
            } catch (e: Exception) {
                UpdateState.Failed("Не удалось проверить. ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    fun download(ctx: Context) {
        val info = (_state.value as? UpdateState.Available)?.info ?: return
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        val target = File(dir, APK_NAME)
        _state.value = UpdateState.Downloading(info, 0)
        scope.launch {
            _state.value = try {
                target.delete()
                val conn = open(info.url, "*/*")
                val total = conn.contentLengthLong.takeIf { it > 0 } ?: info.sizeBytes
                var done = 0L
                var last = -1
                conn.inputStream.use { input ->
                    target.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            val pct = if (total > 0) (done * 100 / total).toInt().coerceIn(0, 99) else 0
                            if (pct != last) {
                                last = pct
                                _state.value = UpdateState.Downloading(info, pct)
                            }
                        }
                    }
                }
                if (total > 0 && done != total) {
                    target.delete()
                    UpdateState.Failed("Файл скачался не полностью, попробуйте ещё раз")
                } else {
                    UpdateState.Ready(info, target)
                }
            } catch (e: Exception) {
                target.delete()
                UpdateState.Failed("Не удалось скачать. ${describe(e)}")
            }
        }
    }

    /** Открывает системный установщик. Возвращает false, если сначала нужно разрешить установку из приложения. */
    fun install(ctx: Context): Boolean {
        val s = _state.value as? UpdateState.Ready ?: return false
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return false
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", s.file)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        return true
    }

    fun reset() {
        _state.value = UpdateState.Idle
    }

    private fun open(url: String, accept: String = "application/vnd.github+json"): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 20_000
        c.setRequestProperty("Accept", accept)
        c.setRequestProperty("User-Agent", "Snore-app")
        if (c.responseCode !in 200..299) throw java.io.IOException("HTTP ${c.responseCode}")
        return c
    }

    private fun describe(e: Exception): String = when (e) {
        is java.net.UnknownHostException -> "адрес не найден (нет интернета или DNS блокирует)"
        is java.net.SocketTimeoutException -> "время ожидания вышло (сайт не отвечает)"
        is javax.net.ssl.SSLException -> "ошибка защищённого соединения (${e.message ?: "SSL"})"
        else -> e.message ?: e.javaClass.simpleName
    }

    /** Сначала API; если не вышло, лента релизов на github.com (другой адрес, его блокируют реже). */
    private fun fetchWithFallback(): UpdateInfo? {
        val first = try {
            return fetchLatest()
        } catch (e: Exception) {
            describe(e)
        }
        try {
            return fetchFromFeed()
        } catch (e: Exception) {
            throw java.io.IOException("api.github.com: $first; github.com: ${describe(e)}")
        }
    }

    /** Лента https://github.com/<repo>/releases.atom: теги и даты, ссылка на файл строится по тегу. */
    private fun fetchFromFeed(): UpdateInfo? {
        val conn = open("https://github.com/$REPO/releases.atom", "*/*")
        val xml = conn.inputStream.bufferedReader().use { it.readText() }
        var best: UpdateInfo? = null
        val entry = Regex("<entry>(.*?)</entry>", RegexOption.DOT_MATCHES_ALL)
        for (m in entry.findAll(xml)) {
            val body = m.groupValues[1]
            val tag = Regex("/releases/tag/([^\"]+)\"").find(body)?.groupValues?.get(1) ?: continue
            val build = Updates.buildNumber(tag) ?: continue
            if (best != null && build <= best.build) continue
            val date = Regex("<updated>([^<]+)</updated>").find(body)?.groupValues?.get(1) ?: ""
            best = UpdateInfo(
                build = build,
                url = "https://github.com/$REPO/releases/download/$tag/$APK_NAME",
                sizeBytes = 0L,
                date = formatDate(date),
                notes = "",
            )
        }
        return best
    }

    /** Самый новый релиз вида build-N с файлом app-debug.apk. */
    private fun fetchLatest(): UpdateInfo? {
        val conn = open("https://api.github.com/repos/$REPO/releases?per_page=10")
        val arr = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
        var best: UpdateInfo? = null
        for (i in 0 until arr.length()) {
            val r = arr.getJSONObject(i)
            if (r.optBoolean("draft")) continue
            val build = Updates.buildNumber(r.optString("tag_name")) ?: continue
            if (best != null && build <= best.build) continue
            val assets = r.optJSONArray("assets") ?: continue
            for (j in 0 until assets.length()) {
                val a = assets.getJSONObject(j)
                if (a.optString("name") == APK_NAME) {
                    best = UpdateInfo(
                        build = build,
                        url = a.getString("browser_download_url"),
                        sizeBytes = a.optLong("size"),
                        date = formatDate(r.optString("published_at")),
                        notes = r.optString("body").trim().take(240),
                    )
                    break
                }
            }
        }
        return best
    }

    private fun formatDate(iso: String): String = try {
        LocalDate.parse(iso.take(10)).format(DateTimeFormatter.ofPattern("d MMM", Locale("ru")))
    } catch (e: Exception) {
        ""
    }
}
