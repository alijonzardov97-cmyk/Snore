package app.snore

import android.media.MediaPlayer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.snore.core.ClipInfo
import app.snore.core.ClipKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Списки записей за ночь [night] (дата вечера). */
@Composable
fun Recordings(night: String, countFarts: Boolean) {
    val c = LocalPalette.current
    var clips by remember(night) { mutableStateOf(emptyList<ClipInfo>()) }
    LaunchedEffect(night) {
        delay(700) // сервис успевает дозаписать последнее после остановки
        clips = withContext(Dispatchers.IO) { ClipStore.list().filter { NightStore.nightKey(it.timeMs) == night } }
    }

    var playing by remember { mutableStateOf<ClipInfo?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    fun stop() {
        player?.release()
        player = null
        playing = null
        progress = 0f
    }
    DisposableEffect(Unit) { onDispose { player?.release() } }
    fun toggle(info: ClipInfo) {
        val same = playing == info
        stop()
        if (same) return
        val p = MediaPlayer()
        try {
            p.setDataSource(ClipStore.file(info).path)
            p.prepare()
            p.setOnCompletionListener { stop() }
            p.start()
            player = p
            playing = info
        } catch (e: Exception) {
            p.release()
        }
    }
    LaunchedEffect(playing) {
        while (playing != null) {
            player?.let { if (it.duration > 0) progress = it.currentPosition.toFloat() / it.duration }
            delay(100)
        }
    }

    fun remove(info: ClipInfo) {
        if (playing == info) stop()
        ClipStore.delete(info)
        clips = clips - info
    }

    val snores = clips.filter { it.kind == ClipKind.SNORE }.sortedByDescending { it.score }
    val farts = if (countFarts) clips.filter { it.kind == ClipKind.FART }.sortedByDescending { it.score } else emptyList()

    if (snores.isNotEmpty()) {
        val loudest = snores.first().score
        ClipSection("Записи храпа", "5 самых громких за ночь, по 10 секунд") {
            snores.forEach { info ->
                // громкость сравнивается внутри ночи: в пределах 6 дБ от самой громкой
                val label = if (loudest - info.score <= 60) "очень громко" else "громко"
                ClipRow(info, label, false, playing == info, progress, { remove(info) }) { toggle(info) }
            }
        }
    }
    if (farts.isNotEmpty()) {
        ClipSection("Записи пуков", "5 самых долгих за ночь") {
            farts.forEach { info ->
                ClipRow(info, "%.1f с".format(Locale("ru"), info.score / 1000f), info.score >= 1500, playing == info, progress, { remove(info) }) { toggle(info) }
            }
        }
    }
    if (snores.isNotEmpty() || farts.isNotEmpty()) {
        Txt("Записи хранятся только на телефоне и удаляются через 7 дней.", 12, color = c.muted, modifier = Modifier.fillMaxWidth(), align = TextAlign.Center)
    }
}

@Composable
private fun ClipSection(title: String, note: String, rows: @Composable () -> Unit) {
    val c = LocalPalette.current
    CardBox {
        Txt(title, 15, FontWeight.SemiBold)
        Txt(note, 12, color = c.muted, modifier = Modifier.padding(top = 2.dp, bottom = 6.dp))
        rows()
    }
}

@Composable
private fun ClipRow(info: ClipInfo, label: String, mega: Boolean, playing: Boolean, progress: Float, onDelete: () -> Unit, onClick: () -> Unit) {
    val c = LocalPalette.current
    val time = remember(info) { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(info.timeMs)) }
    var wave by remember(info) { mutableStateOf(emptyList<Float>()) }
    LaunchedEffect(info) { wave = withContext(Dispatchers.IO) { ClipStore.waveform(info) } }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(if (playing) c.text else c.accent)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = if (playing) "Остановить запись $time" else "Прослушать запись $time" },
            contentAlignment = Alignment.Center,
        ) {
            val icon = if (playing) c.bg else c.onAccent
            Canvas(Modifier.size(16.dp)) {
                if (playing) {
                    drawRect(icon, Offset(size.width * 0.12f, 0f), Size(size.width * 0.26f, size.height))
                    drawRect(icon, Offset(size.width * 0.62f, 0f), Size(size.width * 0.26f, size.height))
                } else {
                    val p = Path().apply {
                        moveTo(size.width * 0.18f, 0f)
                        lineTo(size.width, size.height / 2)
                        lineTo(size.width * 0.18f, size.height)
                        close()
                    }
                    drawPath(p, icon)
                }
            }
        }
        Column(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Txt(time, 15, FontWeight.SemiBold)
                if (mega) {
                    Box(Modifier.padding(start = 8.dp).clip(RoundedCornerShape(9.dp)).background(c.accent).padding(horizontal = 8.dp)) {
                        Txt("мега", 11, FontWeight.Bold, c.onAccent)
                    }
                }
                Txt(label, 12, color = c.muted, modifier = Modifier.weight(1f), align = TextAlign.End)
            }
            val idle = c.muted.copy(alpha = 0.45f)
            val active: Color = c.accent
            Canvas(Modifier.fillMaxWidth().height(24.dp).padding(top = 4.dp)) {
                if (wave.isEmpty()) return@Canvas
                val step = size.width / wave.size
                wave.forEachIndexed { i, v ->
                    val h = maxOf(size.height * v, 3.dp.toPx())
                    val on = playing && (i + 0.5f) / wave.size <= progress
                    drawRoundRect(if (on) active else idle, Offset(i * step, (size.height - h) / 2), Size(step * 0.6f, h), CornerRadius(2.dp.toPx()))
                }
            }
        }
        Box(
            Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onDelete)
                .semantics { contentDescription = "Удалить запись $time" },
            contentAlignment = Alignment.Center,
        ) {
            SvgIcon(Icons.trash, c.muted, 20.dp)
        }
    }
    Divider()
}
