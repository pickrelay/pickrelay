package io.github.pickyrelay.send

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.core.L
import io.github.pickyrelay.security.BoxUnavailable
import kotlinx.coroutines.runBlocking
import java.util.concurrent.Executors

/**
 * Sends what waits as soon as the phone gets onto a network or through a Wi-Fi sign-in page, instead of waiting for
 * the next retry (design §37). It works while the app's process runs, which is most of the time when notification
 * access is on; otherwise the booked retries still come, at most an hour apart.
 */
object NetworkWatch {
    @Volatile
    private var started = false
    private val worker = Executors.newSingleThreadExecutor()

    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return
        // Read before the watch starts, which Android answers at once with the default network: only this one is the
        // state at the start. With no network then, the first one that comes is a change.
        val changes = NetworkChanges(runCatching { cm.activeNetwork }.getOrNull())
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(n: Network, caps: NetworkCapabilities) {
                val usable = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) &&
                    !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
                if (changes.changed(n, usable)) worker.execute { sendWaiting(app) }
            }

            override fun onLost(n: Network) {
                changes.lost(n)
            }
        }
        runCatching { cm.registerDefaultNetworkCallback(callback) }
            .onFailure { L.w(TAG) { "cannot watch the network: ${it.javaClass.simpleName}" } }
    }

    private fun sendWaiting(context: Context) {
        runCatching {
            val relay = Relay.get(context)
            if (relay.db.waiting().first == 0) return
            runBlocking {
                // In turn with the sender, so a round that is sending now cannot put them off again afterwards. The
                // wait is on the watch's own thread, never on the main thread.
                relay.sender.allDueNow()
                // Read, so that the round waits for the network that the saved server needs (SendWorker.enqueueNow).
                // While the key store cannot be used, the rule for a server on the internet stays.
                try {
                    relay.settings.read()
                } catch (e: BoxUnavailable) {
                    L.w(TAG) { "settings not readable now: ${e.javaClass.simpleName}" }
                }
            }
            SendWorker.enqueueNow(context)
        }.onFailure { L.w(TAG) { "could not wake the sender: ${it.javaClass.simpleName}" } }
    }

    private const val TAG = "NetworkWatch"
}

/**
 * What [NetworkWatch] knows of the phone's default network, and which news of it is a change that wakes the sender:
 * another network than before, or the same one getting through to the internet (validated, past any sign-in page).
 * Android calls in on one thread. [N] tells networks apart: Android's Network, or anything in tests.
 *
 * @param atStart the default network just before the watch started; null when there was none. Android tells the
 *   default network as soon as the watch starts, and that first news is the state at the start only when it is about
 *   this network. Otherwise it is a change, even for a network that never gets through to the internet: a Wi-Fi at
 *   home without internet still reaches a server inside the home.
 */
internal class NetworkChanges<N : Any>(private val atStart: N?) {
    /** The network of the last news; null before the first. */
    private var network: N? = null

    /** Whether [network] got through to the internet. */
    private var usable = false

    /**
     * The default network is [n] now, and gets through to the internet or not ([nowUsable]): true when that is a
     * change.
     */
    fun changed(n: N, nowUsable: Boolean): Boolean {
        val before = network
        val change = if (before == null) n != atStart else n != before || (nowUsable && !usable)
        network = n
        usable = nowUsable
        return change
    }

    /** The network [n] went away: when it comes back, getting through to the internet is a change again. */
    fun lost(n: N) {
        if (n == network) usable = false
    }
}
