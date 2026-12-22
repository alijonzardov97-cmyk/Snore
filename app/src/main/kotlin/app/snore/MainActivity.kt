package app.snore

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val theme by SettingsStore.theme.collectAsState()
            val p = theme.palette
            DisposableEffect(theme) {
                val transparent = android.graphics.Color.TRANSPARENT
                val style = if (theme == ThemeId.LIGHT) SystemBarStyle.light(transparent, transparent) else SystemBarStyle.dark(transparent)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            CompositionLocalProvider(LocalPalette provides p) {
                MaterialTheme(
                    colorScheme = if (theme == ThemeId.LIGHT) {
                        lightColorScheme(primary = p.accent, background = p.bg, surface = p.card)
                    } else {
                        darkColorScheme(primary = p.accent, background = p.bg, surface = if (theme.scenic) p.bg else p.card)
                    },
                ) {
                    AppRoot()
                }
            }
        }
    }

    private fun startListening() {
        startForegroundService(Intent(this, SnoreService::class.java))
    }

    private fun stopListening() {
        startService(Intent(this, SnoreService::class.java).setAction(SnoreService.ACTION_STOP))
    }

    @Composable
    private fun AppRoot() {
        val c = LocalPalette.current
        val running by SnoreState.running.collectAsState()
        var tab by remember { mutableIntStateOf(0) }

        val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
            if (granted[Manifest.permission.RECORD_AUDIO] == true) startListening()
        }
        val toggle = {
            if (running) {
                stopListening()
            } else {
                val needed = buildList {
                    add(Manifest.permission.RECORD_AUDIO)
                    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                }
                permissions.launch(needed.toTypedArray())
            }
        }

        val theme by SettingsStore.theme.collectAsState()
        Box(Modifier.fillMaxSize().background(c.bg)) {
            if (theme.scenic) SceneBackground(theme, sleep = tab == 0)
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when (tab) {
                        0 -> if (theme.scenic) ScenicSleepScreen(theme, toggle) else SleepScreen(toggle)
                        1 -> NightScreen()
                        2 -> BraceletScreen()
                        else -> SettingsScreen()
                    }
                }
                if (theme.scenic) {
                    ScenicBar(tab) { tab = it }
                } else {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        TabItem("Сон", Icons.moon, tab == 0) { tab = 0 }
                        TabItem("Ночь", Icons.bars, tab == 1) { tab = 1 }
                        TabItem("Браслет", Icons.watch, tab == 2) { tab = 2 }
                        TabItem("Настройки", Icons.sliders, tab == 3) { tab = 3 }
                    }
                }
            }
        }
    }

    @Composable
    private fun androidx.compose.foundation.layout.RowScope.TabItem(label: String, icon: List<String>, selected: Boolean, onClick: () -> Unit) {
        val c = LocalPalette.current
        val color = if (selected) c.accent else c.muted
        Column(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 52.dp)
                .clickable(role = Role.Tab, onClick = onClick),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            SvgIcon(icon, color)
            Txt(label, 12, if (selected) FontWeight.SemiBold else FontWeight.Medium, color, Modifier.padding(top = 4.dp))
        }
    }
}
