package app.snore

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.snore.core.NightRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Название ночи по доле храпа. */
fun nightTitle(snoreFraction: Float): String = when {
    snoreFraction < 0.05f -> "Очень тихая ночь"
    snoreFraction < 0.15f -> "Тихая ночь"
    snoreFraction < 0.30f -> "Шумноватая ночь"
    else -> "Громкая ночь"
}

/** Строка-ссылка на карточку (экран «Ночь», вкладка «Ночь»). */
@Composable
fun MorningCardLink(onClick: () -> Unit) {
    val c = LocalPalette.current
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(shape).background(c.card).border(1.dp, c.border, shape)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(c.line), contentAlignment = Alignment.Center) {
            SvgIcon(Icons.share, c.accent, 22.dp)
        }
        Column(Modifier.weight(1f)) {
            Txt("Утренняя карточка", 15, FontWeight.SemiBold)
            Txt("поделиться итогом ночи", 13, color = c.muted)
        }
        SvgIcon(Icons.chevron, c.muted, 20.dp)
    }
}

@Composable
fun MorningCardScreen(records: List<NightRecord>, countFarts: Boolean, onBack: () -> Unit) {
    val record = records.maxByOrNull { it.date }
    val c = LocalPalette.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    BackHandler(onBack = onBack)
    var message by remember { mutableStateOf<String?>(null) }
    val layer = rememberGraphicsLayer()

    // Достижение, открытое именно в этой ночи
    val newAch = remember(records, countFarts) {
        record?.let { r ->
            visibleAchievements(records, countFarts).firstOrNull { it.unlockedOn == r.date }?.let { achievementTitle(it.id) }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            Modifier.heightIn(min = 44.dp).clickable(onClick = onBack),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SvgIcon(Icons.back, c.muted, 18.dp)
            Txt("Ночь", 14, FontWeight.Medium, c.muted)
        }
        Txt("Утренняя карточка", 22, FontWeight.Bold)

        if (record == null) {
            Txt("Пока нет записей. Карточка появится после первой ночи.", 15, color = c.muted)
            return@Column
        }

        // Содержимое рисуется на экран и одновременно записывается в слой, из которого потом делается картинка
        Box(
            Modifier
                .fillMaxWidth()
                .drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                },
        ) {
            Box(Modifier.fillMaxWidth().background(c.bg).padding(vertical = 4.dp)) {
                NightCard(record, countFarts, newAch)
            }
        }

        fun withBitmap(action: suspend (Bitmap) -> Unit) {
            scope.launch {
                try {
                    val bmp = layer.toImageBitmap().asAndroidBitmap()
                    action(bmp)
                } catch (e: Exception) {
                    message = "Не удалось сделать картинку"
                }
            }
        }

        Button(
            onClick = {
                withBitmap { bmp ->
                    val uri = withContext(Dispatchers.IO) { cacheImage(ctx, bmp) }
                    val send = Intent(Intent.ACTION_SEND)
                        .setType("image/png")
                        .putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    ctx.startActivity(Intent.createChooser(send, "Поделиться"))
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
        ) { Txt("Поделиться", 16, FontWeight.SemiBold, c.onAccent) }

        OutlinedButton(
            onClick = {
                withBitmap { bmp ->
                    message = withContext(Dispatchers.IO) { saveToGallery(ctx, bmp, record.date) }
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = RoundedCornerShape(16.dp),
        ) { Txt("Сохранить в галерею", 15, FontWeight.Medium, c.text) }

        message?.let { Txt(it, 13, color = c.accent, modifier = Modifier.padding(horizontal = 4.dp)) }
    }
}

@Composable
private fun NightCard(record: NightRecord, countFarts: Boolean, newAchievement: String?) {
    val c = LocalPalette.current
    val shape = RoundedCornerShape(24.dp)
    val frac = record.snoreFraction
    val h = record.listenedSec / 3600
    val m = record.listenedSec % 3600 / 60
    val morning = remember(record.date) {
        LocalDate.parse(record.date).plusDays(1).format(DateTimeFormatter.ofPattern("d MMMM", Locale("ru")))
    }
    Column(
        Modifier.fillMaxWidth().clip(shape).background(c.card).border(1.dp, c.border, shape).padding(20.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Txt("SNORE", 13, FontWeight.Bold)
            Txt(morning, 13, color = c.muted)
        }
        Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Box(Modifier.size(124.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 12.dp.toPx()
                    val inset = stroke / 2
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    drawArc(c.line, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                    if (frac > 0f) {
                        drawArc(
                            c.accent, -90f, (360f * frac).coerceAtLeast(6f), false, Offset(inset, inset), arcSize,
                            style = Stroke(stroke, cap = StrokeCap.Round),
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Txt("%.0f%%".format(Locale.US, frac * 100), 26, FontWeight.Bold)
                    Txt("храпа", 11, color = c.muted)
                }
            }
            Column(Modifier.weight(1f)) {
                Txt(nightTitle(frac), 24, FontWeight.Bold)
                Txt("храп ${record.snoringSec / 60} мин из $h:%02d".format(m), 13, color = c.muted, modifier = Modifier.padding(top = 6.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile("${record.vibrations.size}", "вибраций", Modifier.weight(1f))
            Tile("%d:%02d".format(h, m), "слушал", Modifier.weight(1f))
            if (countFarts) {
                Tile("${record.fartCount}", "пуков", Modifier.weight(1f))
            } else {
                Tile(record.batteryDropPct?.let { "−$it%" } ?: "—", "заряд", Modifier.weight(1f))
            }
        }
        Txt("Храп по часам", 13, FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp))
        val hours = listOf(23, 0, 1, 2, 3, 4, 5, 6)
        val values = hours.map { record.hourlySnoringSec.getOrElse(it) { 0 } }
        val top = maxOf(values.max(), 1)
        Row(
            Modifier.fillMaxWidth().height(64.dp).padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            values.forEach { v ->
                val f = v.toFloat() / top
                Box(
                    Modifier
                        .weight(1f)
                        .height(if (v > 0) (56.dp * f).coerceAtLeast(3.dp) else 1.dp)
                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                        .background(c.accent.copy(alpha = 0.4f + 0.6f * f)),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            hours.forEach { Txt("%02d".format(it), 11, color = c.muted, modifier = Modifier.weight(1f), align = TextAlign.Center) }
        }
        if (newAchievement != null) {
            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(14.dp)).background(c.bg).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) {
                    SvgIcon(Icons.star, c.onAccent, 20.dp)
                }
                Column {
                    Txt(newAchievement, 14, FontWeight.SemiBold)
                    Txt("новое достижение", 12, color = c.muted)
                }
            }
        }
    }
}

@Composable
private fun Tile(value: String, label: String, modifier: Modifier) {
    val c = LocalPalette.current
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(c.bg).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Txt(value, 22, FontWeight.SemiBold)
        Txt(label, 12, color = c.muted, modifier = Modifier.padding(top = 2.dp))
    }
}

private fun cacheImage(ctx: Context, bmp: Bitmap): android.net.Uri {
    val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
    val file = File(dir, "snore-night.png")
    FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    return FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
}

/** Возвращает сообщение для пользователя. */
private fun saveToGallery(ctx: Context, bmp: Bitmap, date: String): String {
    if (Build.VERSION.SDK_INT < 29) return "Сохранение в галерею есть на Android 10 и новее. Нажмите «Поделиться»."
    return try {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "snore-$date.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Snore")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return "Не удалось сохранить картинку"
        ctx.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        "Сохранено в Pictures/Snore"
    } catch (e: Exception) {
        "Не удалось сохранить картинку"
    }
}
