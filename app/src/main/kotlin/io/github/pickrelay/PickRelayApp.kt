package io.github.pickrelay

import android.app.Application
import io.github.pickrelay.send.NetworkWatch

class PickRelayApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NetworkWatch.start(this)
    }
}
