package io.github.pickyrelay.send

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/** What the phone's connection allows right now. */
enum class NetNow {
    OK,

    /** No network at all. */
    OFFLINE,

    /** A Wi-Fi that wants a sign-in first: its answers would be its own page, not the server's (design §7). */
    PORTAL,
}

fun interface NetCheck {
    fun now(): NetNow
}

class AndroidNetCheck(private val context: Context) : NetCheck {
    override fun now(): NetNow {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return NetNow.OK
        val network = cm.activeNetwork ?: return NetNow.OFFLINE
        val caps = cm.getNetworkCapabilities(network) ?: return NetNow.OFFLINE
        return if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)) NetNow.PORTAL else NetNow.OK
    }
}
