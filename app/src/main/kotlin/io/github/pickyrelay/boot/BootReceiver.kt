package io.github.pickyrelay.boot

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.pickyrelay.alive.Alive
import io.github.pickyrelay.alive.Beat
import io.github.pickyrelay.core.L
import io.github.pickyrelay.edition.EditionParts
import io.github.pickyrelay.recipe.ListWorker
import io.github.pickyrelay.send.SendWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * After the phone starts again or this app was updated, brings back what keeps it reading and sending: the
 * always-on service, the watch for new texts and, when alerts wait and can be sent, the sender and its wake-up alarm
 * (a restart forgets alarms).
 *
 * From Android 12 these two broadcasts are among the few times an app may start its foreground service from the
 * background, so the service is started before this receiver finishes. LOCKED_BOOT_COMPLETED is not listened to:
 * until the phone is first unlocked, the app's files (the settings, the send list) cannot be read.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val app = context.applicationContext
        val pending = goAsync()
        Alive.scope.launch {
            try {
                withTimeoutOrNull(RUN_MS) {
                    Alive.updateNow(app)
                    EditionParts.watchTexts(app)
                    // A new version of the app may get its recipe list from another place than the one before.
                    ListWorker.start(app)
                    // While sending is paused or no server is set, nothing could be sent: no sending and no wake-up
                    // then. Resuming, or saving a server, sends at once.
                    if (Beat.needed(app)) {
                        SendWorker.enqueueNow(app)
                        Beat.ensure(app)
                    } else {
                        Beat.cancel(app)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                L.w(TAG) { "restart failed: ${e.javaClass.simpleName}" }
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "Boot"

        /** A receiver that went async must still finish within about ten seconds. */
        const val RUN_MS = 8_000L
    }
}
