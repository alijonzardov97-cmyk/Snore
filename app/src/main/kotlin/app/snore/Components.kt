package app.snore

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun CardBox(
    modifier: Modifier = Modifier,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalPalette.current
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.card)
            .border(1.dp, c.border, shape)
            .padding(padding),
        content = content,
    )
}

@Composable
fun Txt(
    text: String,
    size: Int = 15,
    weight: FontWeight = FontWeight.Normal,
    color: Color = LocalPalette.current.text,
    modifier: Modifier = Modifier,
    align: TextAlign? = null,
) {
    Text(text, modifier = modifier, color = color, fontSize = size.sp, fontWeight = weight, textAlign = align, lineHeight = (size * 1.3f).sp)
}

@Composable
fun StatCard(value: String, label: String, modifier: Modifier = Modifier, valueColor: Color = LocalPalette.current.text) {
    val c = LocalPalette.current
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(c.card)
            .border(1.dp, c.border, shape)
            .padding(horizontal = 12.dp, vertical = 14.dp),
    ) {
        Txt(value, 24, FontWeight.SemiBold, valueColor)
        Txt(label, 12, color = c.muted, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Переключатель из нескольких вариантов в одной полосе. */
@Composable
fun Segmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    background: Color = LocalPalette.current.card,
    bordered: Boolean = true,
) {
    val c = LocalPalette.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(background)
            .then(if (bordered) Modifier.border(1.dp, c.border, shape) else Modifier)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (on) c.accent else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Txt(label, 14, if (on) FontWeight.SemiBold else FontWeight.Medium, if (on) c.onAccent else c.text)
            }
        }
    }
}

@Composable
fun SwitchRow(title: String, description: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = LocalPalette.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Txt(title, 15, FontWeight.Medium)
            if (description != null) Txt(description, 13, color = c.muted, modifier = Modifier.padding(top = 2.dp))
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = c.accent,
                checkedThumbColor = c.bg,
                checkedBorderColor = c.accent,
                uncheckedTrackColor = c.border,
                uncheckedThumbColor = c.text,
                uncheckedBorderColor = c.border,
            ),
        )
    }
}

@Composable
fun Divider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(LocalPalette.current.line))
}

/** Иконка из SVG-путей 24x24 (как в макете). */
@Composable
fun SvgIcon(paths: List<String>, tint: Color, size: Dp = 24.dp) {
    val parsed = remember(paths) { paths.map { PathParser().parsePathString(it).toPath() } }
    Canvas(Modifier.size(size)) {
        val s = this.size.width / 24f
        withTransform({ scale(s, s, Offset.Zero) }) {
            parsed.forEach {
                drawPath(it, tint, style = Stroke(width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

object Icons {
    val star = listOf("M12 3l2.9 5.9 6.5.9-4.7 4.6 1.1 6.5L12 17.8 6.2 20.9l1.1-6.5L2.6 9.8l6.5-.9z")
    val lock = listOf("M7 11V8a5 5 0 0 1 10 0v3", "M6 11h12v9H6z")
    val bolt = listOf("M13 2L4 14h7l-1 8 9-12h-7z")
    val trash = listOf("M4 7h16", "M9 7V4h6v3", "M6 7l1 13h10l1-13", "M10 11v5M14 11v5")
    val chevron = listOf("M9 5l7 7-7 7")
    val share = listOf("M12 15V3M8 7l4-4 4 4M5 12v7a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-7")
    val back = listOf("M15 5l-7 7 7 7")
    val moon = listOf("M20 14.5A8 8 0 1 1 9.5 4a6.5 6.5 0 0 0 10.5 10.5z")
    val bars = listOf("M5 20V10M12 20V4M19 20v-7")
    val watch = listOf(
        "M10 6h4a3 3 0 0 1 3 3v6a3 3 0 0 1-3 3h-4a3 3 0 0 1-3-3V9a3 3 0 0 1 3-3z",
        "M9 6l1-3h4l1 3M9 18l1 3h4l1-3",
    )
    val sliders = listOf(
        "M4 7h10M18 7h2M4 17h2M10 17h10",
        "M14 7a2 2 0 1 0 4 0a2 2 0 1 0-4 0z",
        "M6 17a2 2 0 1 0 4 0a2 2 0 1 0-4 0z",
    )
}
