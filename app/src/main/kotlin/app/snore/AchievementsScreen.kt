package app.snore

import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.snore.core.Achievements
import app.snore.core.NightRecord
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private class AchInfo(val title: String, val desc: String, val icon: List<String>)

private val achInfo = mapOf(
    "mega" to AchInfo("Мега-пук", "Пук дольше 1,5 секунды.", Icons.bolt),
    "quiet_evening" to AchInfo("Тихий вечер", "Ночь без единого пука", Icons.star),
    "warmup" to AchInfo("Разминка", "5 пуков за одну ночь", Icons.star),
    "night_watch" to AchInfo("Ночной дозор", "Пук между 3:00 и 4:00", Icons.star),
    "exhaled" to AchInfo("Выдохнул", "За месяц пуков меньше, чем в прошлом", Icons.star),
    "personal_record" to AchInfo("Личный рекорд", "Новый максимум за ночь", Icons.star),
    "orchestra" to AchInfo("Духовой оркестр", "15 пуков за одну ночь", Icons.star),
    "symphony" to AchInfo("Симфония", "30 пуков за одну ночь", Icons.star),
    "persistence" to AchInfo("Постоянство", "Пуки 7 ночей подряд", Icons.star),
    "clean_week" to AchInfo("Чистая неделя", "7 ночей подряд без пуков", Icons.star),
    "hundred" to AchInfo("Сотка", "100 пуков за всё время", Icons.star),
    "millennium" to AchInfo("Тысячелетие", "1000 пуков за всё время", Icons.star),
    "double_salvo" to AchInfo("Двойной залп", "Два пука меньше чем за минуту", Icons.star),
    "mega_series" to AchInfo("Мега-серия", "3 мега-пука за одну ночь", Icons.bolt),
    "early_bird" to AchInfo("Ранняя пташка", "Пук до 23:00", Icons.star),
    "alarm" to AchInfo("Будильник", "Пук между 6:00 и 7:00", Icons.star),
    "quiet_harbor" to AchInfo("Тихая гавань", "Храпа меньше 5 минут за ночь", Icons.star),
    "no_bracelet" to AchInfo("Ночь без браслета", "Ни одной вибрации за ночь", Icons.star),
    "minus30" to AchInfo("Минус 30%", "Храпа стало меньше на 30% и больше (последняя неделя против первой)", Icons.star),
    "calm_week" to AchInfo("Неделя покоя", "7 ночей подряд без вибраций", Icons.star),
)

/** Название достижения по id. */
fun achievementTitle(id: String): String = achInfo.getValue(id).title

/** Достижения, которые сейчас видны: про пуки показываем только при включённом счётчике. */
fun visibleAchievements(records: List<NightRecord>, countFarts: Boolean): List<Achievements.Result> =
    Achievements.evaluate(records).filter { countFarts || !it.needsFarts }

/** Есть ли достижение, полученное в последнюю записанную ночь. */
fun hasNewAchievement(records: List<NightRecord>, results: List<Achievements.Result>): Boolean {
    val last = records.maxOfOrNull { it.date } ?: return false
    return results.any { it.unlockedOn == last }
}

private fun dateText(iso: String): String =
    LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("d MMM", Locale("ru")))

private fun progressText(r: Achievements.Result): String? {
    if (r.target == 0) return null
    if (r.id == "mega") return "самый долгий: %.1f с из 1,5 с".format(Locale("ru"), r.progress / 1000f)
    return "${r.progress} из ${r.target}"
}

@Composable
fun AchievementsScreen(records: List<NightRecord>, countFarts: Boolean, onBack: () -> Unit) {
    val c = LocalPalette.current
    BackHandler(onBack = onBack)
    val results = remember(records, countFarts) { visibleAchievements(records, countFarts) }
    val open = results.count { it.unlockedOn != null }
    val mega = results.firstOrNull { it.id == "mega" }
    // Сначала достижения про храп, потом особое «Мега-пук», потом остальные
    val snore = results.filter { it.id in snoreIds }
    val rest = results.filter { it.id != "mega" && it.id !in snoreIds }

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
        Txt("Достижения", 22, FontWeight.Bold)
        if (!countFarts) {
            Txt("Достижения про пуки скрыты: включите «Считать пуки» в настройках.", 13, color = c.muted)
        }
        CardBox {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
                Txt("$open из ${results.size}", 28, FontWeight.Bold)
                Txt("открыто", 13, color = c.muted)
            }
            Bar(if (results.isEmpty()) 0f else open.toFloat() / results.size, Modifier.padding(top = 12.dp), 8)
        }
        AchGrid(snore)
        if (mega != null) AchCard(mega, featured = true)
        AchGrid(rest)
    }
}

private val snoreIds = setOf("quiet_harbor", "no_bracelet", "minus30", "calm_week")

@Composable
private fun AchGrid(list: List<Achievements.Result>) {
    list.chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { AchCard(it, featured = false, modifier = Modifier.weight(1f)) }
            if (row.size == 1) Box(Modifier.weight(1f))
        }
    }
}

@Composable
private fun Bar(fraction: Float, modifier: Modifier = Modifier, heightDp: Int = 6) {
    val c = LocalPalette.current
    Box(modifier.fillMaxWidth().height(heightDp.dp).clip(RoundedCornerShape(4.dp)).background(c.line)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(heightDp.dp).background(c.accent))
    }
}

@Composable
private fun AchCard(r: Achievements.Result, featured: Boolean, modifier: Modifier = Modifier) {
    val c = LocalPalette.current
    val info = achInfo.getValue(r.id)
    val done = r.unlockedOn != null
    val shape = RoundedCornerShape(18.dp)
    val border = if (featured || done) c.accent.copy(alpha = if (featured) 1f else 0.5f) else c.border
    val circle = if (featured) 56.dp else 44.dp
    val content: @Composable () -> Unit = {
        Box(
            Modifier.size(circle).clip(CircleShape).background(if (done) c.accent else c.line),
            contentAlignment = Alignment.Center,
        ) {
            SvgIcon(if (done || featured) info.icon else Icons.lock, if (done) c.onAccent else if (featured) c.accent else c.muted, if (featured) 30.dp else 22.dp)
        }
    }
    val body: @Composable () -> Unit = {
        Txt(info.title, if (featured) 18 else 15, FontWeight.Bold)
        Txt(info.desc, 13, color = c.muted, modifier = Modifier.padding(top = 4.dp))
        if (done) {
            Txt(dateText(r.unlockedOn!!), 12, FontWeight.Medium, c.accent, Modifier.padding(top = 8.dp))
        } else {
            progressText(r)?.let { t ->
                Bar(if (r.target > 0) r.progress.toFloat() / r.target else 0f, Modifier.padding(top = 10.dp))
                Txt(t, 12, color = c.muted, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
    if (featured) {
        Row(
            modifier.fillMaxWidth().clip(shape).background(c.card).border(1.dp, border, shape).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            content()
            Column(Modifier.weight(1f)) { body() }
        }
    } else {
        Column(
            modifier.heightIn(min = 140.dp).clip(shape).background(c.card).border(1.dp, border, shape).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            content()
            Column { body() }
        }
    }
}

/** Карточка-ссылка на экран достижений (экран "Ночь"). */
@Composable
fun AchievementsLink(open: Int, total: Int, hasNew: Boolean, onClick: () -> Unit) {
    val c = LocalPalette.current
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(shape).background(c.card).border(1.dp, c.border, shape)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) {
            SvgIcon(Icons.star, c.onAccent, 22.dp)
        }
        Column(Modifier.weight(1f)) {
            Txt("Достижения", 15, FontWeight.SemiBold)
            Txt("$open из $total" + if (hasNew) " · есть новое" else "", 13, color = c.muted)
        }
        SvgIcon(Icons.chevron, c.muted, 20.dp)
    }
}
