package app.snore

import android.app.Application

class SnoreApp : Application() {
    override fun onCreate() {
        super.onCreate()
        SettingsStore.init(this)
        NightStore.init(this)
        ClipStore.init(this)
        BraceletStore.init(this)
    }
}
