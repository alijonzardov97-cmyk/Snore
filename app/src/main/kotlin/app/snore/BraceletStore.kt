package app.snore

import android.content.Context
import android.content.SharedPreferences
import app.snore.core.Pairing
import kotlinx.coroutines.flow.MutableStateFlow

/** Сопряжённый браслет (один на телефон). Хранится в SharedPreferences. */
object BraceletStore {
    private var prefs: SharedPreferences? = null
    val paired = MutableStateFlow<Pairing?>(null)

    fun init(context: Context) {
        val p = context.getSharedPreferences("bracelet", Context.MODE_PRIVATE)
        prefs = p
        val id = p.getString("id", null)
        val key = p.getString("key", null)
        paired.value = if (id != null && key != null) Pairing(id, key) else null
    }

    fun save(p: Pairing) {
        prefs?.edit()?.putString("id", p.id)?.putString("key", p.keyHex)?.apply()
        paired.value = p
    }

    fun forget() {
        prefs?.edit()?.clear()?.apply()
        paired.value = null
    }
}
