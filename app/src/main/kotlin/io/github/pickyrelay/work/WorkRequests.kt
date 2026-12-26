package io.github.pickyrelay.work

import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OutOfQuotaPolicy

/** Only while connected to the internet: the shared constraint for work that talks to a server. */
fun networkConnected(): Constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

/**
 * The network that sending waits for. A server on the internet needs the internet, as Android checks it. A server
 * inside the home needs only the home's network, which may have no way to the internet at all (design §36): from
 * Android 9 on, a network that Android could not check counts too. Before Android 9 only the internet can be asked for.
 *
 * @param homeServer the saved server is inside the home (send/Hosts)
 */
fun sendingNetwork(homeServer: Boolean): Constraints {
    if (!homeServer || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return networkConnected()
    // What WorkManager asks for "connected", but without Android's check that the internet is really there (VALIDATED).
    val anyNetwork = NetworkRequest.Builder()
        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED)
        .build()
    return Constraints.Builder().setRequiredNetworkRequest(anyNetwork, NetworkType.CONNECTED).build()
}

/**
 * Runs as expedited work, so it starts right away instead of being held back by app standby buckets
 * (for example, sending a text as soon as it arrives).
 * Below Android 12, expedited work runs as a foreground service with a notification, so it stays regular work there.
 * When the expedited quota runs out, it runs as regular work.
 */
fun OneTimeWorkRequest.Builder.expeditedOnS(): OneTimeWorkRequest.Builder =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST) else this
