package io.github.pickyrelay.alive

import android.content.Context
import androidx.annotation.StringRes
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.core.L
import io.github.pickyrelay.edition.EditionParts
import io.github.pickyrelay.notify.AppPosition
import io.github.pickyrelay.notify.NotificationReader
import io.github.pickyrelay.relay.Chooser
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.store.JsonFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Keeps the always-on service ([AliveService]) running exactly while something is read: texts (when this edition
 * may read them), app notifications, or app notifications kept on the phone.
 *
 * While the service runs, Android rarely ends the app in the background, so what arrives is read and sent at once.
 * When nothing is read, the service and its notification go away. Nothing here reports to any server.
 */
object Alive {
    /** Work that must outlive its caller; the receivers finish their goAsync() in it. */
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val lock = Mutex()
    private val following = AtomicBoolean(false)
    private const val TAG = "Alive"

    /** How long [follow] waits before it tries the settings again, the first time and at most. */
    private const val RETRY_FIRST_MS = 60_000L
    private const val RETRY_LAST_MS = 60L * 60 * 1000

    /** Whether anything is read, so the service must run. Texts count only while this edition may read them. */
    fun readsAnything(ctx: Context, s: Settings): Boolean =
        (s.texts.mode != Mode.OFF && EditionParts.canReadTexts(ctx)) || Chooser.readsApps(s)

    /**
     * The one line of the quiet notification (design §25), as far as the settings tell: paused, kept on the phone
     * because there is no server yet, or sending.
     */
    @StringRes
    fun title(s: Settings): Int = when {
        s.paused -> R.string.home_paused
        s.destination == null -> R.string.home_no_dest
        else -> R.string.quiet_on
    }

    /**
     * Starts or stops the service to match the settings, and from then on follows every change of the settings in
     * this process by itself. Call it when the app starts, after a reading permission was granted or taken away,
     * and after the app's language changed (neither is a change of the settings). Safe to call often, from any
     * thread.
     */
    fun update(ctx: Context) {
        val app = ctx.applicationContext
        scope.launch { updateNow(app) }
    }

    /**
     * What [update] does, returning once the service was asked to start or stop. For a receiver: Android lets it
     * start the service after a restart or an update of the app, but only while it runs.
     */
    suspend fun updateNow(ctx: Context) {
        val app = ctx.applicationContext
        follow(app)
        // One at a time, each reading the settings anew: the last one always matches the last change.
        lock.withLock {
            try {
                val s = Relay.get(app).settings.read()
                if (readsAnything(app, s)) AliveService.start(app, title(s)) else AliveService.stop(app)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                L.w(TAG) { "update failed: ${e.javaClass.simpleName}" }
            }
        }
    }

    /**
     * App notifications that are not read ([Chooser.readsApps]) forget where reading them got to ([AppPosition]), even
     * while the reader is away: turning them on again then takes nothing that came meanwhile, as the reader starts anew
     * when it connects.
     *
     * It decides in the same step as it forgets, on the reader's own place file ([NotificationReader.position]), with
     * the settings as they are then: the current value of [settings], or [s] (the change being followed) before they
     * were read. So a change followed late never forgets a place the reader started after app notifications were turned
     * on again: the reader starts it once, when it sees them turned on. It only ever forgets, so it is harmless when the
     * reader forgets at the same time.
     *
     * It forgets without reading the file first ([JsonFile.reset]), so a place file that cannot be read just now stops
     * nothing: an off is forgotten all the same, and while app notifications are read the file is not even opened. (A
     * failure here would hold back following the settings for a while: see [follow].)
     */
    internal suspend fun forgetAppPlaceIfOff(place: JsonFile<AppPosition>, s: Settings, settings: JsonFile<Settings>? = null) {
        place.reset { !Chooser.readsApps(settings?.value ?: s) }
    }

    /** What [follow] watches in the settings: whether anything is read, the line to show, and whether apps are read. */
    private data class Watched(val reads: Boolean, @StringRes val title: Int, val apps: Boolean)

    /**
     * From the first update on, a change of what is read or of the line to show updates the service, so that a
     * screen that changes the settings (pause, a new server, reading turned off) need not remember to. App
     * notifications turned off also forget where reading them got to ([forgetAppPlaceIfOff]).
     *
     * The settings may not open at first (the phone's key store, or their file, cannot be used just now): it tries again
     * a while later, waiting longer each time up to an hour, for as long as the app runs. The first value it gets updates
     * the service, as the update that could not read them did not. A place that cannot be forgotten just now (its file
     * cannot be written) is tried again the same way, with the settings as they are then.
     */
    private fun follow(app: Context) {
        if (!following.compareAndSet(false, true)) return
        scope.launch {
            var wait = RETRY_FIRST_MS
            while (true) {
                try {
                    val settings = Relay.get(app).settings
                    settings.read() // the flow starts with the first read
                    settings.flow
                        .distinctUntilChangedBy { Watched(readsAnything(app, it), title(it), Chooser.readsApps(it)) }
                        .collect { s ->
                            updateNow(app)
                            // After the service, which it never holds back: a place that cannot be written just now is
                            // forgotten when the settings are followed again. Decided with the settings as they are by
                            // then, which may have changed again while the service was updated.
                            forgetAppPlaceIfOff(NotificationReader.position(app), s, settings)
                        }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    L.w(TAG) { "cannot follow the settings yet: ${e.javaClass.simpleName}" }
                }
                // Only a failure gets here: following the settings never ends by itself.
                delay(wait)
                wait = (wait * 2).coerceAtMost(RETRY_LAST_MS)
            }
        }
    }
}
