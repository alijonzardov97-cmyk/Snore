package app.snore

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

/** Строка в Настройках: «О приложении» с меткой, если есть обновление. */
@Composable
fun AboutLink(updateAvailable: Boolean, onClick: () -> Unit) {
    val c = LocalPalette.current
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(shape).background(c.card).border(1.dp, c.border, shape)
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Txt("О приложении", 15, FontWeight.Medium)
            Txt("версия, разработчик, обновление", 13, color = c.muted)
        }
        if (updateAvailable) {
            Box(Modifier.clip(RoundedCornerShape(10.dp)).background(c.accent).padding(horizontal = 8.dp, vertical = 3.dp)) {
                Txt("Есть обновление", 12, FontWeight.SemiBold, c.onAccent)
            }
        }
        SvgIcon(Icons.chevron, c.muted, 18.dp)
    }
}

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val c = LocalPalette.current
    val ctx = LocalContext.current
    BackHandler(onBack = onBack)
    val state by Updater.state.collectAsState()
    LaunchedEffect(Unit) { Updater.checkOnce(ctx) }
    val build = remember { Updater.currentBuild(ctx) }
    val version = remember { "${Updater.versionName(ctx)} · сборка $build" }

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
            Txt("Настройки", 14, FontWeight.Medium, c.muted)
        }
        Column {
            Txt("Snore", 34, FontWeight.Bold)
            Txt("детектор храпа с браслетом", 14, color = c.muted)
        }

        CardBox(padding = 16.dp) {
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Txt("Версия", 15, color = c.muted)
                Text(version, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, fontFamily = FontFamily.Monospace)
            }
            Divider()
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Txt("Разработчик", 15, color = c.muted)
                Txt("Zardov A.N", 15, FontWeight.SemiBold)
            }
        }

        Txt("Обновление", 15, FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
        UpdateCard(state, ctx)
        Txt(
            "Файл берётся из GitHub Releases. Android попросит подтвердить установку; ночные записи и настройки сохранятся.",
            12, color = c.muted, modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun UpdateCard(state: UpdateState, ctx: android.content.Context) {
    val c = LocalPalette.current
    val shape = RoundedCornerShape(20.dp)
    val highlighted = state is UpdateState.Available || state is UpdateState.Ready || state is UpdateState.Downloading
    Column(
        Modifier.fillMaxWidth().clip(shape).background(c.card).border(1.dp, if (highlighted) c.accent else c.border, shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (state) {
            UpdateState.Idle, UpdateState.Checking -> Txt("Проверяю обновления…", 15, color = c.muted)

            UpdateState.UpToDate -> {
                Txt("У вас последняя версия", 16, FontWeight.SemiBold)
                SecondaryButton("Проверить ещё раз") { Updater.check(ctx) }
            }

            is UpdateState.Available -> {
                UpdateHeader(state.info)
                PrimaryButton("Скачать и установить") { Updater.download(ctx) }
                SecondaryButton("Проверить ещё раз") { Updater.check(ctx) }
            }

            is UpdateState.Downloading -> {
                UpdateHeader(state.info)
                Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(c.line)) {
                    Box(Modifier.fillMaxWidth(state.percent / 100f).height(8.dp).background(c.accent))
                }
                Txt("Загрузка ${state.percent}%", 13, color = c.muted)
            }

            is UpdateState.Ready -> {
                UpdateHeader(state.info)
                var hint by remember { mutableStateOf(false) }
                if (hint) {
                    Txt("Разрешите установку из Snore в настройках Android, вернитесь и нажмите ещё раз.", 13, color = c.muted)
                }
                PrimaryButton("Установить") { hint = !Updater.install(ctx) }
            }

            is UpdateState.Failed -> {
                Txt(state.message, 15)
                PrimaryButton("Повторить") { Updater.check(ctx) }
            }
        }
    }
}

@Composable
private fun UpdateHeader(info: UpdateInfo) {
    val c = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(c.line), contentAlignment = Alignment.Center) {
            SvgIcon(listOf("M12 4v11M7 11l5 5 5-5M5 20h14"), c.accent, 24.dp)
        }
        Column(Modifier.weight(1f)) {
            Txt("Доступна сборка ${info.build}", 16, FontWeight.SemiBold)
            val mb = String.format(Locale.US, "%.0f МБ", info.sizeBytes / 1_048_576.0)
            val meta = listOfNotNull(info.date.takeIf { it.isNotEmpty() }?.let { "от $it" }, mb.takeIf { info.sizeBytes > 0 }).joinToString(" · ")
            if (meta.isNotEmpty()) Txt(meta, 13, color = c.muted)
        }
    }
    if (info.notes.isNotEmpty()) Txt(info.notes, 13, color = c.muted)
}

@Composable
private fun PrimaryButton(text: String, onClick: () -> Unit) {
    val c = LocalPalette.current
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
    ) { Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun SecondaryButton(text: String, onClick: () -> Unit) {
    val c = LocalPalette.current
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, c.border),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = c.text),
    ) { Text(text, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
}
