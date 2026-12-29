package io.github.pickyrelay.alive

import android.content.Context
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.Needs
import io.github.pickyrelay.app.Prefs
import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.core.L
import io.github.pickyrelay.edition.EditionParts
import io.github.pickyrelay.notify.AppPosition
import io.github.pickyrelay.notify.NotificationReader
import io.github.pickyrelay.permission.Permissions
import io.github.pickyrelay.recipe.RecipeChoices
import io.github.pickyrelay.relay.Chooser
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.RecipeUse
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.send.LastFail
import io.github.pickyrelay.store.JsonFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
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

    /** A booked look comes this long after its moment, so that the moment has passed by every clock. */
    private const val LOOK_AFTER_MS = 1_000L

    /** Whether anything is read, so the service must run. Texts count only while this edition may read them. */
    fun readsAnything(ctx: Context, s: Settings): Boolean =
        (s.texts.mode != Mode.OFF && EditionParts.canReadTexts(ctx)) || Chooser.readsApps(s)

    /**
     * What the one line of the quiet notification is decided from ([QuietLine.of], design §25), read as it is right
     * now: what Android allows, how sending went lately, how many alerts wait, and what the recipes in use would newly
     * read. What cannot be read just now counts as nothing to tell, so the service is never held back by it.
     *
     * A permission that is off is told only once the person reached home ([Prefs.started]): the first screens ask for
     * it themselves, and the line says what home says. The send list is looked at only while the server takes nothing,
     * and the recipe list only while recipes are in use and only once it was read ([updateNow] has it read; the line
     * follows when it is).
     */
    internal suspend fun facts(ctx: Context, s: Settings, now: Long = System.currentTimeMillis()): QuietLine.Facts {
        val app = ctx.applicationContext
        val relay = Relay.get(app)
        val needs = Needs.of(s)
        val status = try {
            relay.status.read()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            L.w(TAG) { "how sending went cannot be read now: ${e.javaClass.simpleName}" }
            null
        }
        val waiting = if (status?.failingSince == null || s.paused || s.destination == null) {
            0
        } else {
            try {
                withContext(Dispatchers.IO) { relay.db.waiting().first }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                L.w(TAG) { "the send list cannot be read now: ${e.javaClass.simpleName}" }
                0
            }
        }
        val book = if (s.recipes.isEmpty()) null else relay.recipes.book.value
        val asks = if (book == null) 0 else RecipeChoices.pending(s, book, Edition.readsTexts).sumOf { it.sources.size }
        val atHome = Prefs(app).started
        return QuietLine.Facts(
            settings = s,
            missingTexts = atHome && needs.texts && !Permissions.canReadTexts(app),
            missingApps = atHome && needs.apps && !Permissions.canReadApps(app),
            status = status,
            waiting = waiting,
            asks = asks,
            now = now,
        )
    }

    /**
     * Starts or stops the service to match the settings, and from then on follows by itself, in this process, every
     * change of the settings and of what else the line of the notification tells (how sending goes, the recipe list).
     * Call it when the app starts, after a reading permission was granted or taken away, when the person first reached
     * home, and after the app's language changed (none of these is a change it can follow). Safe to call often, from
     * any thread.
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
                val relay = Relay.get(app)
                val s = relay.settings.read()
                if (readsAnything(app, s)) {
                    val facts = facts(app, s)
                    AliveService.start(app, QuietLine.of(facts))
                    lookAgainAt(app, QuietLine.changesAt(facts), facts.now)
                    // What the recipes in use would newly read is told once their list was read. That it was read is
                    // followed ([theRest]), so the service never waits for the list.
                    if (s.recipes.isNotEmpty() && relay.recipes.book.value == null) {
                        scope.launch {
                            try {
                                relay.recipes.read()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                L.w(TAG) { "the recipes were not read: ${e.javaClass.simpleName}" }
                            }
                        }
                    }
                } else {
                    AliveService.stop(app)
                    lookAgainAt(app, null, 0L)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                L.w(TAG) { "update failed: ${e.javaClass.simpleName}" }
            }
        }
    }

    /**
     * Where a look booked for a moment ahead waits ([lookAgainAt]). Apart from [scope], so that nothing that waits for
     * the work there to end waits for a look that is minutes ahead.
     */
    private val looks = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** The one look that is booked, and the moment it is booked for. Changed only under [lock]. */
    private var booked: Job? = null
    private var bookedFor = 0L

    /**
     * Books one more look at the line for the moment [at], when the clock alone changes it (the server will have taken
     * nothing for ten minutes, design §36); null books none. A timer in the app counts only while the phone is awake,
     * so a sleeping phone is late: there the wake-up that sends what waits has the line looked at too ([BeatReceiver]).
     */
    private fun lookAgainAt(app: Context, at: Long?, now: Long) {
        if (at == bookedFor && booked?.isActive == true) return
        booked?.cancel()
        booked = null
        bookedFor = 0L
        if (at == null) return
        bookedFor = at
        booked = looks.launch {
            delay((at - now).coerceAtLeast(0L) + LOOK_AFTER_MS)
            // In a coroutine of its own: this one is the booked look, which the next update may cancel.
            update(app)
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

    /**
     * What [follow] watches in the settings: whether anything is read ([reads]), whether apps are ([readsApps], also
     * for [forgetAppPlaceIfOff]), and the rest of what the line of the notification takes from them ([QuietLine.of],
     * [facts]): paused or not, the server, whether texts and app notifications are on, and the recipes in use.
     */
    private data class Watched(
        val reads: Boolean,
        val readsApps: Boolean,
        val paused: Boolean,
        val server: String?,
        val texts: Mode,
        val apps: Mode,
        val recipes: List<RecipeUse>,
    )

    private fun watched(app: Context, s: Settings) =
        Watched(readsAnything(app, s), Chooser.readsApps(s), s.paused, s.destination?.url, s.texts.mode, s.apps.mode, s.recipes)

    /** What [theRest] watches in how sending went: since when the server takes nothing, and the last failure. */
    private data class Failing(val since: Long?, val last: LastFail?)

    /**
     * From the first update on, a change of what is read or of the line to show updates the service, so that a
     * screen that changes the settings (pause, a new server, reading turned off) need not remember to. App
     * notifications turned off also forget where reading them got to ([forgetAppPlaceIfOff]).
     *
     * The line tells more than the settings (design §25), so the service is updated too when sending starts to fail
     * or works again, and when the recipe list was read or a newer one came ([theRest]).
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
                        .distinctUntilChangedBy { watched(app, it) }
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
        scope.launch { followTheRest(app) }
    }

    /**
     * Updates the service when what the line tells beside the settings may have changed ([theRest]). What cannot be
     * read at first is tried again the way [follow] does.
     */
    private suspend fun followTheRest(app: Context) {
        var wait = RETRY_FIRST_MS
        while (true) {
            try {
                val relay = Relay.get(app)
                relay.status.read() // the flow starts with the first read
                theRest(relay).collect { updateNow(app) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                L.w(TAG) { "cannot follow how sending goes yet: ${e.javaClass.simpleName}" }
            }
            // Only a failure gets here, as in [follow].
            delay(wait)
            wait = (wait * 2).coerceAtMost(RETRY_LAST_MS)
        }
    }

    /**
     * Tells each time what the line takes from beside the settings may have changed ([facts]):
     *
     * - sending starts to fail, fails again or works again (sending that goes on working changes nothing);
     * - the recipe list was read, or a newer one came;
     * - while the server takes nothing: the send list changed, as the line tells of the server only while something
     *   waits.
     *
     * It tells once at the start. Changes that come faster than they are looked at count as one. It starts with the
     * first read of how sending went ([JsonFile.flow]), and never ends by itself.
     */
    internal fun theRest(relay: Relay): Flow<Unit> = merge(
        relay.status.flow.map { Failing(it.failingSince, it.last) }.distinctUntilChanged().map { },
        relay.recipes.book.map { },
        relay.db.changes.filter { relay.status.value?.failingSince != null }.map { },
    ).conflate()
}
