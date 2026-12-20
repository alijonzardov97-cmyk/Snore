package app.snore

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.snore.core.VibrationPattern

private class PatternLook(val title: String, val desc: String, val bars: List<Pair<Dp, Dp>>)

private val looks = mapOf(
    VibrationPattern.ONCE to PatternLook("Один раз", "1 длинная", listOf(34.dp to 30.dp)),
    VibrationPattern.TWICE to PatternLook("Два раза", "2 коротких", listOf(14.dp to 30.dp, 14.dp to 30.dp)),
    VibrationPattern.THRICE to PatternLook("Три раза", "3 коротких", listOf(10.dp to 30.dp, 10.dp to 30.dp, 10.dp to 30.dp)),
    VibrationPattern.RAMP to PatternLook("Нарастающая", "слабее → сильнее", listOf(10.dp to 12.dp, 10.dp to 20.dp, 10.dp to 30.dp)),
)

/** Выбор узора вибрации: четыре карточки 2×2 с мини-графиком импульсов. */
@Composable
fun PatternPicker() {
    val selected by SettingsStore.pattern.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        VibrationPattern.entries.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { p ->
                    PatternCard(p, p == selected, Modifier.weight(1f)) { SettingsStore.setPattern(p) }
                }
            }
        }
    }
}

@Composable
private fun PatternCard(pattern: VibrationPattern, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = LocalPalette.current
    val look = looks.getValue(pattern)
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .heightIn(min = 96.dp)
            .clip(shape)
            .background(c.card)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.accent else c.border, shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(12.dp),
    ) {
        Row(Modifier.height(34.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
            look.bars.forEach { (w, h) ->
                Box(Modifier.width(w).height(h).clip(RoundedCornerShape(3.dp)).background(if (selected) c.accent else c.muted))
            }
        }
        Txt(look.title, 15, FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
        Txt(look.desc, 12, color = c.muted, modifier = Modifier.padding(top = 2.dp))
    }
}
