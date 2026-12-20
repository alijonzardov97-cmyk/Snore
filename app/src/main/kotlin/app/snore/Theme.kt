package app.snore

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class Palette(
    val bg: Color,
    val card: Color,
    val border: Color,
    val line: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val onAccent: Color,
    val ok: Color,
)

enum class ThemeId(val label: String, val palette: Palette) {
    AMBER(
        "Янтарь",
        Palette(Color(0xFF0B1020), Color(0xFF151D33), Color(0xFF26304D), Color(0xFF1D2742), Color(0xFFEAEFFA), Color(0xFF9AA6C2), Color(0xFFF2B866), Color(0xFF1A1405), Color(0xFF5FD0C0)),
    ),
    TEAL(
        "Бирюза",
        Palette(Color(0xFF0B1020), Color(0xFF151D33), Color(0xFF26304D), Color(0xFF1D2742), Color(0xFFEAEFFA), Color(0xFF9AA6C2), Color(0xFF5FD0C0), Color(0xFF04201C), Color(0xFF5FD0C0)),
    ),
    VIOLET(
        "Фиалка",
        Palette(Color(0xFF120E24), Color(0xFF1C1736), Color(0xFF322B57), Color(0xFF261F47), Color(0xFFEEEAFB), Color(0xFFA59DC9), Color(0xFFB79CFF), Color(0xFF1A0F3A), Color(0xFF5FD0C0)),
    ),
    LIGHT(
        "Светлая",
        Palette(Color(0xFFF4F6FB), Color(0xFFFFFFFF), Color(0xFFDDE2EE), Color(0xFFE6EAF4), Color(0xFF121A2E), Color(0xFF566079), Color(0xFF2F5BEA), Color(0xFFFFFFFF), Color(0xFF0F8F7E)),
    ),
}

val LocalPalette = staticCompositionLocalOf { ThemeId.AMBER.palette }
