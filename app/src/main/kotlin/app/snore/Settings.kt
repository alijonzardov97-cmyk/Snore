package app.snore

import android.content.Context
import android.content.SharedPreferences
import app.snore.core.VibrationPattern
import kotlinx.coroutines.flow.MutableStateFlow

/** Настройки приложения, хранятся в SharedPreferences. Вызвать [init] один раз (в Application). */
object SettingsStore {
    private var prefs: SharedPreferences? = null

    val threshold = MutableStateFlow(0.35f)
    /** Шаг анализа: 500 или 1000 мс. */
    val stepMs = MutableStateFlow(1000L)
    val prefilter = MutableStateFlow(true)
    val autostop = MutableStateFlow(true)
    val chargingOnly = MutableStateFlow(false)
    /** Максимальная сила вибрации, 1..3. */
    val maxLevel = MutableStateFlow(3)
    val phoneVibrate = MutableStateFlow(true)
    /** Считать пуки (класс "Fart" в YAMNet). По умолчанию выключено. */
    val countFarts = MutableStateFlow(false)
    /** Сколько храпов подряд нужно для вибрации, 1..10. */
    val minEvents = MutableStateFlow(3)
    /** Пауза после вибрации, секунды (1..120). */
    val cooldownSec = MutableStateFlow(120)
    val theme = MutableStateFlow(ThemeId.AURORA)
    /** Записывать самые громкие эпизоды. По умолчанию выключено. */
    val recordSound = MutableStateFlow(false)
    /** Узор вибрации (id из VibrationPattern). */
    val pattern = MutableStateFlow(VibrationPattern.TWICE)

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        prefs = p
        threshold.value = p.getFloat("threshold", 0.35f)
        stepMs.value = p.getLong("stepMs", 1000L)
        prefilter.value = p.getBoolean("prefilter", true)
        autostop.value = p.getBoolean("autostop", true)
        chargingOnly.value = p.getBoolean("chargingOnly", false)
        maxLevel.value = p.getInt("maxLevel", 3)
        phoneVibrate.value = p.getBoolean("phoneVibrate", true)
        countFarts.value = p.getBoolean("countFarts", false)
        recordSound.value = p.getBoolean("recordSound", false)
        minEvents.value = p.getInt("minEvents", 3).coerceIn(1, 10)
        cooldownSec.value = p.getInt("cooldownSec", 120).coerceIn(1, 120)
        pattern.value = VibrationPattern.fromId(p.getInt("pattern", VibrationPattern.TWICE.id))
        theme.value = ThemeId.entries.firstOrNull { it.name == p.getString("theme", null) } ?: ThemeId.AURORA
    }

    fun setThreshold(v: Float) { threshold.value = v; prefs?.edit()?.putFloat("threshold", v)?.apply() }
    fun setStepMs(v: Long) { stepMs.value = v; prefs?.edit()?.putLong("stepMs", v)?.apply() }
    fun setPrefilter(v: Boolean) { prefilter.value = v; prefs?.edit()?.putBoolean("prefilter", v)?.apply() }
    fun setAutostop(v: Boolean) { autostop.value = v; prefs?.edit()?.putBoolean("autostop", v)?.apply() }
    fun setChargingOnly(v: Boolean) { chargingOnly.value = v; prefs?.edit()?.putBoolean("chargingOnly", v)?.apply() }
    fun setMaxLevel(v: Int) { maxLevel.value = v; prefs?.edit()?.putInt("maxLevel", v)?.apply() }
    fun setPhoneVibrate(v: Boolean) { phoneVibrate.value = v; prefs?.edit()?.putBoolean("phoneVibrate", v)?.apply() }
    fun setCountFarts(v: Boolean) { countFarts.value = v; prefs?.edit()?.putBoolean("countFarts", v)?.apply() }
    fun setRecordSound(v: Boolean) { recordSound.value = v; prefs?.edit()?.putBoolean("recordSound", v)?.apply() }
    fun setCooldownSec(v: Int) { val n = v.coerceIn(1, 120); cooldownSec.value = n; prefs?.edit()?.putInt("cooldownSec", n)?.apply() }
    fun setMinEvents(v: Int) { val n = v.coerceIn(1, 10); minEvents.value = n; prefs?.edit()?.putInt("minEvents", n)?.apply() }
    fun setPattern(v: VibrationPattern) { pattern.value = v; prefs?.edit()?.putInt("pattern", v.id)?.apply() }
    fun setTheme(v: ThemeId) { theme.value = v; prefs?.edit()?.putString("theme", v.name)?.apply() }
}
