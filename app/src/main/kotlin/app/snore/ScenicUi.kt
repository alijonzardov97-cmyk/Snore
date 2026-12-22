package app.snore

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.util.Locale

private val buttonBrush = Brush.horizontalGradient(listOf(Color(0xFF9CFFE0), Color(0xFF8FB8FF)))

/** Нижняя панель-«таблетка» для тем «Аврора» и «Сияние». */
@Composable
fun ScenicBar(tab: Int, onSelect: (Int) -> Unit) {
    val c = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp).clip(CircleShape)
            .background(c.card).border(1.dp, c.border, CircleShape).padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val items = listOf("Сон" to Icons.moon, "Ночь" to Icons.bars, "Браслет" to Icons.watch, "Настройки" to Icons.sliders)
        items.forEachIndexed { i, (label, icon) ->
            val on = i == tab
            Box(
                Modifier.weight(1f).height(48.dp).clip(CircleShape).background(if (on) c.accent else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(i) }.semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                SvgIcon(icon, if (on) c.onAccent else c.muted)
            }
        }
    }
}

/** Сколько уже слушаем, «ч:мм». */
@Composable
private fun elapsedText(running: Boolean): String {
    val startedAt by SnoreState.startedAt.collectAsState()
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(running) {
        while (running) {
            now = SystemClock.elapsedRealtime()
            delay(1000)
        }
    }
    val minutes = if (running && startedAt > 0) ((now - startedAt) / 60_000).coerceAtLeast(0) else 0
    return "%d:%02d".format(minutes / 60, minutes % 60)
}

@Composable
private fun Header(running: Boolean) {
    val c = LocalPalette.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Txt("Snore", 22, FontWeight.ExtraBold)
        Box(Modifier.clip(CircleShape).background(c.card).border(1.dp, c.border, CircleShape).padding(horizontal = 14.dp, vertical = 7.dp)) {
            Txt(if (running) "● слушаю" else "○ остановлено", 13, FontWeight.Medium, if (running) c.accent else c.muted)
        }
    }
}

@Composable
private fun MainButton(running: Boolean, onToggle: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(CircleShape).background(buttonBrush)
            .clickable(role = Role.Button, onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        Txt(if (running) "Остановить" else "Начать прослушивание", 17, FontWeight.Bold, Color(0xFF04121F))
    }
}

@Composable
fun ScenicSleepScreen(theme: ThemeId, onToggle: () -> Unit) {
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

    val time = elapsedText(running)
    val scoreLine = "оценка %.2f · порог %.2f".format(Locale.US, score, threshold)
    val stats = listOf("$events" to "храпов в серии", "$triggers" to "вибраций", "${(nnShare * 100).toInt()}%" to "нейросеть")

    if (theme == ThemeId.SIYANIE) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // на низких экранах прокручивается, на обычных панель прижата к низу
            val gap = (maxHeight - 450.dp).coerceAtLeast(16.dp)
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Header(running)
                Txt(time, 84, FontWeight.ExtraLight, modifier = Modifier.padding(top = 24.dp))
                Txt(scoreLine, 14, FontWeight.Medium)
                Spacer(Modifier.height(gap))
                CardBox {
                    Row(Modifier.fillMaxWidth()) {
                        stats.forEach { (value, label) ->
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Txt(value, 24, FontWeight.Bold)
                                Txt(label, 12, color = c.muted)
                            }
                        }
                    }
                    if (countFarts) {
                        Txt("пуков за эту сессию: $farts", 13, color = c.muted, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), align = TextAlign.Center)
                    }
                    Spacer(Modifier.height(14.dp))
                    MainButton(running, onToggle)
                }
                error?.let { Txt(it, 14, color = Color(0xFFFF8A80), modifier = Modifier.padding(top = 8.dp), align = TextAlign.Center) }
            }
        }
        return
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Header(running)
        Box(Modifier.size(290.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.width / 2
                drawCircle(Color.White.copy(alpha = 0.10f), r - 2.dp.toPx(), style = Stroke(1.dp.toPx()))
                drawCircle(Color.White.copy(alpha = 0.18f), r * 0.82f, style = Stroke(1.dp.toPx()))
                drawCircle(
                    Brush.radialGradient(
                        0f to Color(0xFFC8FFE9), 0.4f to Color(0xFF27E3B0), 1f to Color(0xFF6C6CFF),
                        center = Offset(center.x - r * 0.15f, center.y - r * 0.22f), radius = r * 0.95f,
                    ),
                    r * 0.65f,
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Txt(time, 46, FontWeight.ExtraBold, Color(0xFF0B1030))
                Txt(if (running) "слушаю" else "готов", 13, FontWeight.SemiBold, Color(0xFF0B1030))
            }
        }
        Txt(scoreLine, 14, color = c.muted)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            stats.forEach { (value, label) -> StatCard(value, label, Modifier.weight(1f)) }
        }
        if (countFarts) StatCard("$farts", "пуков за эту сессию", Modifier.fillMaxWidth())
        MainButton(running, onToggle)
        error?.let { Txt(it, 14, color = Color(0xFFFF8A80), align = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
    }
}
