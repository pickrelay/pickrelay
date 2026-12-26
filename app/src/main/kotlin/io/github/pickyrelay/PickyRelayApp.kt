package io.github.pickyrelay

import android.app.Application
import io.github.pickyrelay.permission.AccessLog
import io.github.pickyrelay.send.NetworkWatch

class PickyRelayApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NetworkWatch.start(this)
        // Android ends the app when a permission is taken away in the phone's settings. The next time anything starts
        // it (a check for texts, a wake-up to send), the permission is found off: about when that was is kept for home.
        runCatching { AccessLog.look(this) }
    }
}
