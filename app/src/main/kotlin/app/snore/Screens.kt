package app.snore

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.snore.core.NightRecord
import app.snore.core.NightStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

private val screenPadding = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)

@Composable
private fun ScreenColumn(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).then(screenPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

// ---------------------------------------------------------------- Сон

@Composable
fun SleepScreen(onToggle: () -> Unit) {
    val c = LocalPalette.current
    val running by SnoreState.running.collectAsState()
    val score by SnoreState.score.collectAsState()
    val events by SnoreState.eventsInSeries.collectAsState()
    val triggers by SnoreState.triggers.collectAsState()
    val nnShare by SnoreState.nnShare.collectAsState()
    val farts by SnoreState.farts.collectAsState()
    val countFarts by SettingsStore.countFarts.collectAsState()
    val error by SnoreState.error.collectAsState()
    val threshold by SettingsStore.threshold.collectAsState()

    ScreenColumn {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Txt("Snore", 22, FontWeight.Bold)
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(c.card)
                    .border(1.dp, c.border, CircleShape)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(if (running) c.ok else c.muted))
                Txt(if (running) "Слушаю" else "Остановлено", 13, FontWeight.Medium)
            }
        }

        Box(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(240.dp)) {
                val stroke = 14.dp.toPx()
                val inset = stroke / 2 + 8.dp.toPx()
                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                val topLeft = Offset(inset, inset)
                drawArc(c.line, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
                drawArc(c.accent, -90f, 360f * score.coerceIn(0f, 1f), false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                val angle = (-90.0 + 360.0 * threshold) * PI / 180.0
                val r = arcSize.width / 2
                val cx = size.width / 2
                val cy = size.height / 2
                drawLine(
                    c.text,
                    Offset(cx + ((r - 13.dp.toPx()) * cos(angle)).toFloat(), cy + ((r - 13.dp.toPx()) * sin(angle)).toFloat()),
                    Offset(cx + ((r + 13.dp.toPx()) * cos(angle)).toFloat(), cy + ((r + 13.dp.toPx()) * sin(angle)).toFloat()),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Txt("%.2f".format(Locale.US, score), 52, FontWeight.Bold)
                Txt("оценка храпа", 14, color = c.muted, modifier = Modifier.padding(top = 8.dp))
                Txt("порог %.2f".format(Locale.US, threshold), 13, color = c.muted, modifier = Modifier.padding(top = 4.dp))
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("$events", "храпов в серии", Modifier.weight(1f))
            StatCard("$triggers", "вибраций за ночь", Modifier.weight(1f))
            StatCard("${(nnShare * 100).toInt()}%", "времени работает нейросеть", Modifier.weight(1f))
        }
        if (countFarts) {
            StatCard("$farts", "пуков за эту сессию", Modifier.fillMaxWidth())
        }

        if (running) {
            OutlinedButton(
                onClick = onToggle,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(2.dp, c.accent),
            ) { Txt("Остановить", 17, FontWeight.SemiBold, c.accent) }
        } else {
            Button(
                onClick = onToggle,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
            ) { Txt("Начать прослушивание", 17, FontWeight.SemiBold, c.onAccent) }
        }

        error?.let { Txt(it, 14, color = Color(0xFFFF8A80), align = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
    }
}

// ---------------------------------------------------------------- Ночь / Месяц

@Composable
fun NightScreen() {
    val running by SnoreState.running.collectAsState()
    val countFarts by SettingsStore.countFarts.collectAsState()
    var sub by remember { mutableIntStateOf(0) }
    var records by remember { mutableStateOf(emptyList<NightRecord>()) }
    LaunchedEffect(running, sub) {
        delay(600) // сервис успевает записать итог ночи после остановки
        records = withContext(Dispatchers.IO) { NightStore.load() }
    }

    var showAch by remember { mutableStateOf(false) }
    var showCard by remember { mutableStateOf(false) }
    val results = remember(records, countFarts) { visibleAchievements(records, countFarts) }

    if (showAch) {
        AchievementsScreen(records, countFarts) { showAch = false }
        return
    }

    if (showCard) {
        MorningCardScreen(records, countFarts) { showCard = false }
        return
    }

    ScreenColumn {
        Txt(if (sub == 0) "Последняя ночь" else "Динамика за месяц", 22, FontWeight.Bold)
        Segmented(listOf("Ночь", "Месяц"), sub, { sub = it })
        AchievementsLink(results.count { it.unlockedOn != null }, results.size, hasNewAchievement(records, results)) { showAch = true }
        if (sub == 0 && records.isNotEmpty()) MorningCardLink { showCard = true }
        if (sub == 0) NightContent(records.lastOrNull(), countFarts) else MonthContent(records)
    }
}

@Composable
private fun NightContent(record: NightRecord?, countFarts: Boolean) {
    val c = LocalPalette.current
    if (record == null) {
        Txt("Пока нет записей. Итог ночи сохраняется, когда вы останавливаете прослушивание. Счётчик пуков в реальном времени виден на экране «Сон».", 15, color = c.muted)
        return
    }
    val h = record.listenedSec / 3600
    val m = record.listenedSec % 3600 / 60
    val theme by SettingsStore.theme.collectAsState()
    val nightDate = remember(record.date) {
        LocalDate.parse(record.date).plusDays(1).format(DateTimeFormatter.ofPattern("d MMMM", Locale("ru")))
    }
    Txt("Ночь на $nightDate", 14, color = c.muted)
    if (theme.scenic) Txt(nightTitle(record.snoreFraction), 30, FontWeight.Bold)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatCard("${record.vibrations.size}", "вибраций", Modifier.weight(1f))
        StatCard("%d:%02d".format(h, m), "слушал", Modifier.weight(1f))
        StatCard(record.batteryDropPct?.let { "−$it%" } ?: "—", "заряд за ночь", Modifier.weight(1f))
    }

    if (countFarts) {
        StatCard("${record.fartCount}", "пуков за ночь (примерно)", Modifier.fillMaxWidth())
    }

    val hours = listOf(23, 0, 1, 2, 3, 4, 5, 6)
    val values = hours.map { record.hourlySnoringSec.getOrElse(it) { 0 } }
    when (theme) {
        ThemeId.SIYANIE -> AuroraChart(hours, values)
        ThemeId.AURORA -> WaveChart(hours, values)
        else -> BarChart(hours, values)
    }

    Recordings(record.date, countFarts)

    Txt("Вибрации", 15, FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
    if (record.vibrations.isEmpty()) {
        Txt("В эту ночь вибраций не было", 14, color = c.muted)
    }
    val fmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    record.vibrations.sortedBy { it.timeMs }.forEach { v ->
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Txt(fmt.format(Date(v.timeMs)), 15)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Txt(listOf("слабая", "средняя", "сильная")[(v.level - 1).coerceIn(0, 2)], 14, color = c.muted)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (1..3).forEach { i -> Box(Modifier.size(8.dp).clip(CircleShape).background(if (i <= v.level) c.accent else c.border)) }
                }
            }
        }
        Divider()
    }
}

@Composable
private fun BarChart(hours: List<Int>, values: List<Int>) {
    val c = LocalPalette.current
    CardBox {
        Txt("Храп по часам", 15, FontWeight.SemiBold)
        val top = maxOf(values.max(), 1)
        Row(
            Modifier.fillMaxWidth().height(130.dp).padding(top = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            values.forEach { v ->
                val frac = v.toFloat() / top
                Box(
                    Modifier
                        .weight(1f)
                        .height(if (v > 0) (116.dp * frac).coerceAtLeast(3.dp) else 1.dp)
                        .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                        .background(c.accent.copy(alpha = 0.4f + 0.6f * frac)),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            hours.forEach { Txt("%02d".format(it), 12, color = c.muted, modifier = Modifier.weight(1f), align = TextAlign.Center) }
        }
    }
}

@Composable
private fun MonthContent(all: List<NightRecord>) {
    val c = LocalPalette.current
    val cutoff = LocalDate.now().minusDays(30).toString()
    val records = all.filter { it.date >= cutoff }.takeLast(30)
    if (records.isEmpty()) {
        Txt("Пока нет записей. Данные появятся после первой ночи.", 15, color = c.muted)
        return
    }

    val trend = NightStats.trend(records)
    CardBox {
        if (trend == null) {
            Txt("Динамика", 14, color = c.muted)
            Txt(
                "Чтобы сравнить первую и последнюю неделю, нужно минимум 14 ночей по 30 минут и дольше. Сейчас записано: ${records.size}.",
                14, color = c.muted, modifier = Modifier.padding(top = 6.dp),
            )
        } else {
            val ch = trend.changePct
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Txt(
                        when {
                            ch == null -> "Храпа в начале не было"
                            ch < -2f -> "Храп стал реже"
                            ch > 2f -> "Храп стал чаще"
                            else -> "Без заметных изменений"
                        },
                        14, color = c.muted,
                    )
                    if (ch != null) {
                        Txt("%+.0f%%".format(Locale.US, ch).replace("-", "−"), 34, FontWeight.Bold, if (ch < -2f) c.ok else c.text, Modifier.padding(top = 4.dp))
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Txt("1-я неделя: %.0f%% ночи".format(Locale.US, trend.firstWeekPct), 14, color = c.muted)
                    Txt("последняя: %.0f%% ночи".format(Locale.US, trend.lastWeekPct), 14, color = c.muted, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }

    CardBox {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Txt("Доля ночи с храпом", 15, FontWeight.SemiBold)
            Txt("по ночам", 12, color = c.muted)
        }
        val values = records.map { it.snoreFraction * 100f }
        val top = maxOf(40f, ceil(values.max() / 10f) * 10f)
        val fit = NightStats.linearFit(values)
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.height(140.dp), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.End) {
                Txt("%.0f%%".format(Locale.US, top), 11, color = c.muted)
                Txt("%.0f%%".format(Locale.US, top / 2), 11, color = c.muted)
                Txt("0", 11, color = c.muted)
            }
            Canvas(Modifier.weight(1f).height(140.dp)) {
                val n = values.size
                val gap = 2.dp.toPx()
                val bw = (size.width - gap * (n - 1)) / n
                values.forEachIndexed { i, v ->
                    val bh = size.height * (v / top)
                    drawRect(c.accent.copy(alpha = 0.85f), Offset(i * (bw + gap), size.height - bh), Size(bw, bh))
                }
                drawLine(c.border, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
                if (fit != null) {
                    val (a, b) = fit
                    fun y(x: Float) = size.height * (1f - (a + b * x).coerceIn(0f, top) / top)
                    drawLine(
                        c.ok, Offset(bw / 2, y(0f)), Offset(size.width - bw / 2, y((n - 1).toFloat())),
                        strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 12f)),
                    )
                }
            }
        }
        val dfmt = DateTimeFormatter.ofPattern("d MMM", Locale("ru"))
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, start = 34.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Txt(NightStore.parseDate(records.first().date).format(dfmt), 12, color = c.muted)
            Txt(NightStore.parseDate(records.last().date).format(dfmt), 12, color = c.muted)
        }
        Txt("Пунктир: тренд", 13, color = c.muted, modifier = Modifier.padding(top = 8.dp))
    }

    if (trend != null) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(
                "%.0f → %.0f".format(Locale.US, trend.firstWeekVibrations, trend.lastWeekVibrations),
                "вибраций за ночь: первая и последняя неделя", Modifier.weight(1f),
            )
            StatCard("${records.size}", "ночей с записью за 30 дней", Modifier.weight(1f))
        }
    }
}

// ---------------------------------------------------------------- Браслет

@Composable
fun BraceletScreen() {
    val c = LocalPalette.current
    val ctx = LocalContext.current
    val level by SettingsStore.maxLevel.collectAsState()
    val phoneVibrate by SettingsStore.phoneVibrate.collectAsState()
    val paired by BraceletStore.paired.collectAsState()
    val status by BraceletLink.status.collectAsState()
    val battery by BraceletLink.battery.collectAsState()
    var message by remember { mutableStateOf<String?>(null) }

    // Соединение держится, пока экран открыт (и пока работает сервис прослушивания).
    val bracelet = remember { LinkBracelet(ctx) }
    DisposableEffect(Unit) { onDispose { bracelet.close() } }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.all { it }) BraceletLink.restart() else message = "Без разрешения на Bluetooth браслет не найти"
    }
    val addBracelet = {
        scanBraceletQr(
            ctx,
            onPaired = { if (!BlePerms.granted(ctx)) permLauncher.launch(BlePerms.required()) },
            onMessage = { message = it },
        )
    }

    ScreenColumn {
        Txt("Браслет", 22, FontWeight.Bold)
        CardBox {
            val p = paired
            if (p == null) {
                Txt("Браслет не добавлен", 17, FontWeight.SemiBold)
                Txt(
                    "Отсканируйте QR-код на браслете. Пока его нет, вибрирует сам телефон (если включено ниже).",
                    13, color = c.muted, modifier = Modifier.padding(top = 8.dp),
                )
                Button(
                    onClick = { addBracelet() },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(top = 12.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                ) { Txt("Добавить по QR-коду", 16, FontWeight.SemiBold, c.onAccent) }
            } else {
                Txt(p.advertisedName, 17, FontWeight.SemiBold)
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(if (status == BraceletStatus.CONNECTED) c.ok else c.muted))
                    Txt(status.text + (battery?.let { " · заряд $it%" } ?: ""), 13, color = c.muted)
                }
                if (status == BraceletStatus.NO_PERMISSION) {
                    OutlinedButton(
                        onClick = { permLauncher.launch(BlePerms.required()) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 12.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) { Txt("Дать разрешение", 15, FontWeight.Medium, c.accent) }
                }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { addBracelet() },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) { Txt("Заменить", 15, FontWeight.Medium, c.text) }
                    OutlinedButton(
                        onClick = { BraceletStore.forget(); BraceletLink.restart(); message = "Браслет удалён" },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) { Txt("Забыть", 15, FontWeight.Medium, c.text) }
                }
            }
            message?.let { Txt(it, 13, color = c.accent, modifier = Modifier.padding(top = 10.dp)) }
        }
        Button(
            onClick = { bracelet.vibrate(level) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
        ) { Txt("Проверить вибрацию", 17, FontWeight.SemiBold, c.onAccent) }

        Txt("Узор вибрации", 15, FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
        Txt("Браслет играет узор сам. Нажмите «Проверить вибрацию», чтобы почувствовать.", 13, color = c.muted)
        PatternPicker()

        Txt("Максимальная сила", 15, FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
        Txt("При повторном храпе сила растёт ступенями до выбранного максимума.", 13, color = c.muted)
        Segmented(listOf("Слабая", "Средняя", "Сильная"), level - 1, { SettingsStore.setMaxLevel(it + 1) })

        Divider()
        SwitchRow("Вибрировать на телефоне", "Когда браслет не подключён, вибрирует телефон", phoneVibrate, SettingsStore::setPhoneVibrate)
        Divider()
    }
}

// ---------------------------------------------------------------- Настройки

@Composable
fun SettingsScreen() {
    val c = LocalPalette.current
    val threshold by SettingsStore.threshold.collectAsState()
    val stepMs by SettingsStore.stepMs.collectAsState()
    val prefilter by SettingsStore.prefilter.collectAsState()
    val autostop by SettingsStore.autostop.collectAsState()
    val chargingOnly by SettingsStore.chargingOnly.collectAsState()
    val theme by SettingsStore.theme.collectAsState()
    val countFarts by SettingsStore.countFarts.collectAsState()
    val recordSound by SettingsStore.recordSound.collectAsState()
    var askRecord by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    var clipCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { clipCount = withContext(Dispatchers.IO) { ClipStore.list().size } }
    val minEvents by SettingsStore.minEvents.collectAsState()
    val cooldownSec by SettingsStore.cooldownSec.collectAsState()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val updateState by Updater.state.collectAsState()
    var showAbout by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { Updater.checkOnce(ctx) }

    if (showAbout) {
        AboutScreen { showAbout = false }
        return
    }

    ScreenColumn {
        Txt("Настройки", 22, FontWeight.Bold)

        CardBox {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Txt("Чувствительность", 15, FontWeight.SemiBold)
                Txt("порог %.2f".format(Locale.US, threshold), 14, color = c.muted)
            }
            Slider(
                value = threshold,
                onValueChange = { SettingsStore.setThreshold((Math.round(it * 20) / 20f)) },
                valueRange = 0.1f..0.9f,
                colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent, inactiveTrackColor = c.border),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Txt("ловит больше", 12, color = c.muted)
                Txt("реже ложные", 12, color = c.muted)
            }
        }

        CardBox(padding = 16.dp) {
            Txt("Вибрировать после")
            Row(
                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StepButton("−", enabled = minEvents > 1, label = "Меньше храпов") { SettingsStore.setMinEvents(minEvents - 1) }
                Txt(
                    "$minEvents ${snorePlural(minEvents)} подряд", 17, FontWeight.SemiBold, c.accent,
                    Modifier.padding(horizontal = 16.dp), TextAlign.Center,
                )
                StepButton("+", enabled = minEvents < 10, label = "Больше храпов") { SettingsStore.setMinEvents(minEvents + 1) }
            }
            Divider()
            Txt("Пауза после вибрации", modifier = Modifier.padding(top = 10.dp))
            Txt("Столько программа не вибрирует снова, даже если храп продолжается.", 13, color = c.muted)
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StepButton("−", enabled = cooldownSec > 1, label = "Меньше пауза") { SettingsStore.setCooldownSec(cooldownSec - cooldownStep(cooldownSec - 1)) }
                Txt(cooldownText(cooldownSec), 17, FontWeight.SemiBold, c.accent, Modifier.padding(horizontal = 16.dp), TextAlign.Center)
                StepButton("+", enabled = cooldownSec < 120, label = "Больше пауза") { SettingsStore.setCooldownSec(cooldownSec + cooldownStep(cooldownSec)) }
            }
        }

        Txt("Цветовая схема", 15, FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
        ThemeId.entries.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { t ->
                val on = t == theme
                val shape = RoundedCornerShape(16.dp)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 76.dp)
                        .clip(shape)
                        .background(c.card)
                        .border(2.dp, if (on) c.accent else c.border, shape)
                        .clickable(role = androidx.compose.ui.semantics.Role.RadioButton) { SettingsStore.setTheme(t) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(Modifier.size(32.dp).clip(CircleShape).background(t.palette.bg), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(14.dp).clip(CircleShape).background(t.palette.accent))
                    }
                    Txt(t.label, 12, FontWeight.Medium, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
        }

        Txt("Энергосбережение", 15, FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
        CardBox(padding = 16.dp) {
            SwitchRow("Предфильтр по громкости", "Нейросеть включается, только если звук громче фона", prefilter, SettingsStore::setPrefilter)
            Divider()
            Column(Modifier.padding(vertical = 12.dp)) {
                Txt("Шаг анализа", 15, FontWeight.Medium)
                Txt("1 с: окна без перекрытия, нейросеть считает вдвое реже", 13, color = c.muted, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
                Segmented(
                    listOf("0,5 с", "1 с"), if (stepMs <= 500L) 0 else 1,
                    { SettingsStore.setStepMs(if (it == 0) 500L else 1000L) },
                    background = c.bg, bordered = false,
                )
            }
            Divider()
            SwitchRow("Автостоп через 8 часов", "Сам выключится утром", autostop, SettingsStore::setAutostop)
            Divider()
            SwitchRow("Только на зарядке", "Не слушать, пока телефон не заряжается", chargingOnly, SettingsStore::setChargingOnly)
        }

        Txt("Дополнительно", 15, FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
        CardBox(padding = 16.dp) {
            SwitchRow("Считать пуки", "Отдельный счётчик за ночь, на вибрацию не влияет", countFarts, SettingsStore::setCountFarts)
            Divider()
            SwitchRow("Записывать звук", "Самые громкие эпизоды остаются на телефоне 7 дней", recordSound) {
                if (it) askRecord = true else SettingsStore.setRecordSound(false)
            }
            if (clipCount > 0) {
                val danger = if (theme == ThemeId.LIGHT) Color(0xFFB3261E) else Color(0xFFFF8A80)
                Divider()
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = androidx.compose.ui.semantics.Role.Button) { askDelete = true },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SvgIcon(Icons.trash, danger, 20.dp)
                    Txt("Удалить все записи ($clipCount)", 15, FontWeight.Medium, danger)
                }
            }
        }

        if (askRecord) {
            AlertDialog(
                onDismissRequest = { askRecord = false },
                containerColor = c.bg,
                title = { Txt("Запись звука в спальне", 18, FontWeight.Bold) },
                text = { Txt("В записи могут попасть разговоры и другие люди в комнате. Файлы никуда не отправляются.", 14, color = c.muted) },
                confirmButton = {
                    TextButton(onClick = { SettingsStore.setRecordSound(true); askRecord = false }) { Txt("Включить", 15, FontWeight.Bold, c.accent) }
                },
                dismissButton = { TextButton(onClick = { askRecord = false }) { Txt("Отмена", 15, color = c.text) } },
            )
        }

        if (askDelete) {
            AlertDialog(
                onDismissRequest = { askDelete = false },
                containerColor = c.bg,
                title = { Txt("Удалить все записи?", 18, FontWeight.Bold) },
                text = { Txt("Записи храпа и пуков ($clipCount) будут удалены без возможности восстановления. Статистика ночей останется.", 14, color = c.muted) },
                confirmButton = {
                    TextButton(onClick = { ClipStore.deleteAll(); clipCount = 0; askDelete = false }) { Txt("Удалить", 15, FontWeight.Bold, c.accent) }
                },
                dismissButton = { TextButton(onClick = { askDelete = false }) { Txt("Отмена", 15, color = c.text) } },
            )
        }

        AboutLink(updateState is UpdateState.Available || updateState is UpdateState.Ready || updateState is UpdateState.Downloading) { showAbout = true }
    }
}

private fun snorePlural(n: Int): String = when {
    n % 10 == 1 && n % 100 != 11 -> "храп"
    n % 10 in 2..4 && n % 100 !in 12..14 -> "храпа"
    else -> "храпов"
}

@Composable
private fun StepButton(symbol: String, enabled: Boolean, label: String, onClick: () -> Unit) {
    val c = LocalPalette.current
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(c.bg)
            .border(1.dp, c.border, CircleShape)
            .clickable(enabled = enabled, role = androidx.compose.ui.semantics.Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Txt(symbol, 22, FontWeight.SemiBold, if (enabled) c.accent else c.muted.copy(alpha = 0.4f))
    }
}

/** Шаг паузы зависит от величины: до 10 с по 1 с, до 60 с по 5 с, дальше по 10 с. [from] = значение, от которого считаем шаг. */
private fun cooldownStep(from: Int): Int = when {
    from < 10 -> 1
    from < 60 -> 5
    else -> 10
}

private fun cooldownText(sec: Int): String = when {
    sec < 60 -> "$sec сек"
    sec % 60 == 0 -> "${sec / 60} мин"
    else -> "${sec / 60} мин ${sec % 60} сек"
}
