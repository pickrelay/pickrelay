package io.github.pickyrelay.app

import android.content.Context
import io.github.pickyrelay.alive.Alive
import io.github.pickyrelay.alive.Beat
import io.github.pickyrelay.core.L
import io.github.pickyrelay.give.GivenList
import io.github.pickyrelay.give.Giver
import io.github.pickyrelay.move.Mover
import io.github.pickyrelay.notify.AppNameList
import io.github.pickyrelay.permission.AccessLog
import io.github.pickyrelay.recipe.ListWorker
import io.github.pickyrelay.relay.Destination
import io.github.pickyrelay.relay.Header
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.security.BoxUnavailable
import io.github.pickyrelay.security.unwrapString
import io.github.pickyrelay.security.wrapString
import io.github.pickyrelay.send.AndroidNetCheck
import io.github.pickyrelay.send.ConnectionLog
import io.github.pickyrelay.send.LastFail
import io.github.pickyrelay.send.Ready
import io.github.pickyrelay.send.SendStatus
import io.github.pickyrelay.send.SendWorker
import io.github.pickyrelay.send.TestAlert
import io.github.pickyrelay.send.TestSend
import io.github.pickyrelay.send.Tested
import io.github.pickyrelay.send.Webhook
import io.github.pickyrelay.sms.Texts
import io.github.pickyrelay.store.JsonFile
import io.github.pickyrelay.store.RelayDb
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The real app behind the screens: what the person chose, what was read, kept and sent, and how sending goes
 * ([Relay]). A screen that has it shows and changes the real thing. Without it (the gallery, the pictures and the
 * tests of the screens) a screen shows the samples of the design and only acts out what its buttons do.
 *
 * It holds nothing of its own but what a screen typed and must not put into saved state ([memory]).
 *
 * @param tester the test of the "send to" screen; tests give their own
 */
class Live(context: Context, tester: TestSend? = null) {
    val app: Context = context.applicationContext

    /** Asked for each time, never kept: tests make their own parts ([Relay.forTests]). */
    val relay: Relay get() = Relay.get(app)

    /** For changes that must be finished also when the screen that started them is left. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val tester: TestSend by lazy {
        // A test connects to the person's server too, so it is counted with the rest (send/ConnectionLog).
        tester ?: TestSend(Webhook(Webhook.client(), onCall = { ConnectionLog.count(app, ConnectionLog.Place.SERVER) }), AndroidNetCheck(app))
    }

    /**
     * What a screen typed that must not go into saved state (a secret key, the values of headers): kept here, in the
     * app's memory, while the screen may come back (the phone was turned, another screen is on top of it). It is gone
     * when Android ends the app.
     */
    val memory: MutableMap<String, Any> = HashMap()

    // ── starting ──

    /**
     * Brings up what reads and sends, when the app is opened: the always-on service and the watch for new texts as
     * the settings say, and a round of sending when something waits. From then on they follow the settings by
     * themselves. Safe to call often.
     */
    fun start() {
        Alive.update(app)
        Texts.watchTexts(app)
        ListWorker.start(app)
        Alive.scope.launch {
            try {
                if (Beat.needed(app)) {
                    SendWorker.enqueueNow(app)
                    Beat.arm(app)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                L.w(TAG) { "nothing sent at start: ${e.javaClass.simpleName}" }
            }
        }
    }

    /** A permission to read was granted or taken away: that is no change of the settings, so the parts are told. */
    fun permissionsChanged() {
        Alive.update(app)
        Texts.watchTexts(app)
    }

    /**
     * The person reached home for the first time: from here on the quiet notification tells of a permission that is
     * off, as home does (design §25). That is no change of the settings either.
     */
    fun reachedHome() {
        Alive.update(app)
    }

    // ── what the person chose ──

    /** What the person chose, and every change of it. Nothing comes while it cannot be read (the phone's key store). */
    val settings: Flow<Settings> get() = whenReadable(relay.settings)

    /** How sending went lately, and every change of it. */
    val status: Flow<SendStatus> get() = whenReadable(relay.status)

    /** The names of apps that their notifications told (notify/AppNames), and every change of them. */
    val names: Flow<AppNameList> get() = whenReadable(relay.names)

    // ── contributing ──

    /** What the person contributed ("my contributions"), and every change of it. */
    val given: Flow<GivenList> get() = whenReadable(relay.given)

    /** Posts a contribution, and goes on with it while the person is in the browser or on another screen. */
    val giver: Giver by lazy { Giver(place = { relay.givePlace }, client = { relay.giveClient }, given = { relay.given }, scope = scope) }

    private fun <T : Any> whenReadable(file: JsonFile<T>): Flow<T> = flow {
        var wait = RETRY_FIRST_MS
        while (true) {
            try {
                file.read()
                break
            } catch (e: BoxUnavailable) {
                delay(wait)
                wait = (wait * 2).coerceAtMost(RETRY_LAST_MS)
            }
        }
        emitAll(file.flow)
    }

    /**
     * Changes what the person chose. The parts that read and send follow the change by themselves (alive/Alive,
     * sms/Texts, notify/NotificationReader). It goes on when the screen is left.
     */
    fun change(transform: (Settings) -> Settings): Job = scope.launch {
        try {
            relay.settings.update(transform)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            L.w(TAG) { "the settings were not changed: ${e.javaClass.simpleName}" }
        }
    }

    /** Sending stops or goes on. What waited goes at once when it goes on. */
    fun pause(paused: Boolean): Job = scope.launch {
        try {
            relay.settings.update { it.copy(paused = paused) }
            if (!paused) sendNow()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            L.w(TAG) { "pausing was not changed: ${e.javaClass.simpleName}" }
        }
    }

    // ── the server ──

    /**
     * The saved server as the person entered it.
     *
     * @param keyLost a key was saved, but can no longer be read on this phone: it must be entered again
     * @param headersLost the same for the value of a header; those headers are left out of [headers]
     */
    class Server(val url: String, val key: String, val headers: List<Pair<String, String>>, val keyLost: Boolean, val headersLost: Boolean)

    /** The saved server with its key and header values readable; null when there is none, or it cannot be read now. */
    suspend fun server(): Server? = withContext(Dispatchers.IO) {
        try {
            val d = relay.settings.read().destination ?: return@withContext null
            val box = relay.box
            val key = d.key?.let { box.unwrapString(it) }
            val headers = d.headers.map { h -> box.unwrapString(h.value)?.let { h.name to it } }
            Server(d.url, key.orEmpty(), headers.filterNotNull(), keyLost = d.key != null && key == null, headersLost = headers.any { it == null })
        } catch (e: BoxUnavailable) {
            null
        }
    }

    /** The last failure while nothing reaches the server; null while sending works, or nothing was sent yet. */
    suspend fun failing(): LastFail? = try {
        relay.status.read().let { if (it.failingSince != null) it.last else null }
    } catch (e: BoxUnavailable) {
        null
    }

    /** When the server last got something; null when it never did, or was not tested yet. */
    suspend fun lastOkAt(): Long? = try {
        relay.status.read().lastOkAt
    } catch (e: BoxUnavailable) {
        null
    }

    /**
     * Saves the server, or that there is none ([url] blank): then app notifications are only kept on this phone, so
     * keeping is turned on (design §32, §35). It is finished also when the caller is cancelled.
     *
     * It answers as soon as that is stored, and the screen goes on with the answer. What follows is done behind it
     * ([turnTo]): a request to the old server that is still running has to end first, and that can take a minute.
     *
     * @param tested the test of this very server just went through
     * @return false when it could not be stored now (the phone is full, or its key store cannot be used): then nothing
     *   has changed
     */
    suspend fun saveServer(url: String, key: String, headers: List<Pair<String, String>>, tested: Boolean): Boolean =
        withContext(Dispatchers.IO + NonCancellable) {
            val address = url.trim()
            val relay = relay
            val another = try {
                if (address.isEmpty()) {
                    relay.settings.update { it.copy(destination = null, keep = it.keep.copy(on = true)) }
                    true
                } else {
                    val old = server()
                    val same = old != null && !old.keyLost && !old.headersLost && old.url == address && old.key == key && old.headers == headers
                    if (!same) {
                        val box = relay.box
                        val wrappedKey = key.takeIf { it.isNotEmpty() }?.let { box.wrapString(it) }
                        val wrappedHeaders = headers.map { (name, value) -> Header(name, box.wrapString(value)) }
                        relay.settings.update { it.copy(destination = Destination(address, wrappedKey, wrappedHeaders)) }
                    }
                    !same
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                L.w(TAG) { "the server was not saved: ${e.javaClass.simpleName}" }
                return@withContext false
            }
            scope.launch(Dispatchers.IO) { turnTo(relay, server = address.isNotEmpty(), another = another, tested = tested) }
            true
        }

    /**
     * What follows once the server is stored ([saveServer]): everything that waits goes to a new one at once, with its
     * tries counted from the start, and what was known about the old one is forgotten.
     *
     * @param server there is a server now; false when none was entered
     * @param another it is not the one that was saved before
     */
    private suspend fun turnTo(relay: Relay, server: Boolean, another: Boolean, tested: Boolean) {
        try {
            if (!server) {
                relay.status.update { SendStatus() }
                return
            }
            if (another) {
                // The key and the headers were entered again, if they had been lost.
                relay.box.forgetLoss()
                relay.sender.newServer()
            }
            val now = System.currentTimeMillis()
            relay.status.update {
                when {
                    // The server just got the test: the failing, if any, is over until a round says otherwise.
                    tested -> SendStatus(lastOkAt = now)
                    // Another server, not tested: nothing is known about it yet.
                    another -> SendStatus()
                    else -> it
                }
            }
            sendNow()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The server is stored all the same: what waits goes to it when its turn comes.
            L.w(TAG) { "what waits was not turned to the server just saved: ${e.javaClass.simpleName}" }
        }
    }

    /**
     * Sends the test of the "send to" screen to a server as it is typed there, saved or not (send/TestSend).
     *
     * @param alert the made-up alert the screen shows under "what will be sent": that very alert is what goes
     */
    suspend fun test(url: String, key: String, headers: List<Pair<String, String>>, alert: TestAlert): Tested =
        tester.run(Ready(url, key.takeIf { it.isNotEmpty() }, headers.map { (name, value) -> Header(name, value) }), alert)

    // ── sending ──

    /** "Send again now": every one waiting gets its turn at once, and a round starts. */
    fun sendAgainNow(): Job = scope.launch {
        try {
            relay.sender.allDueNow()
            sendNow()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            L.w(TAG) { "not sent again: ${e.javaClass.simpleName}" }
        }
    }

    private fun sendNow() {
        SendWorker.enqueueNow(app)
        Beat.arm(app)
    }

    // ── moving to another phone ──

    /** Puts what the person chose into a settings file, and makes this phone go by one (screens 20 · 21). */
    val mover: Mover by lazy { Mover(relay = { relay }, readsTexts = Edition.readsTexts, wake = ::sendNow) }

    // ── what was read, kept and sent ──

    /** Reads from the database, off the main thread. Null when it cannot be read just now (the phone's key store). */
    suspend fun <T> read(block: (RelayDb) -> T): T? = withContext(Dispatchers.IO) {
        try {
            block(relay.db)
        } catch (e: BoxUnavailable) {
            null
        }
    }

    /** Changes the database, off the main thread. It is finished also when the screen is left. */
    fun write(block: (RelayDb) -> Unit): Job = scope.launch {
        try {
            withContext(Dispatchers.IO) { block(relay.db) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            L.w(TAG) { "the database was not changed: ${e.javaClass.simpleName}" }
        }
    }

    /**
     * "Delete all" on the history. What still waits stays and keeps trying, and the counts of the last days stay
     * as they are (design §60).
     */
    fun clearLog(): Job = write { it.clearLog(countedFrom = System.currentTimeMillis() - RelayDb.COUNTED_DAYS * DAY_MS) }

    // ── starting over ──

    /**
     * "Delete everything and start over" (design §31): what the person chose (the recipes in use among it), the server
     * and its key, what waits, the log, the kept notifications and the list of what the person contributed. Reading
     * stops with the settings. What is already on the server stays there, and so does what was contributed: it is
     * public on GitHub. A downloaded recipe list stays too: it is the file everyone downloads and tells nothing
     * about the person, and without it the app would go back to an older list.
     */
    suspend fun wipe() = withContext(Dispatchers.IO + NonCancellable) {
        try {
            val relay = relay
            relay.settings.reset()
            relay.status.reset()
            relay.names.reset()
            // A contribution on its way is given up first, so that it cannot put itself on the list afterwards.
            giver.forget()
            relay.given.reset()
            relay.db.wipe()
            AccessLog.forget(app)
            memory.clear()
            Beat.cancel(app)
            permissionsChanged()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            L.w(TAG) { "not everything was deleted: ${e.javaClass.simpleName}" }
        }
    }

    companion object {
        private const val TAG = "Live"

        /** How long to wait before a file that could not be read is tried again, the first time and at most. */
        private const val RETRY_FIRST_MS = 500L
        private const val RETRY_LAST_MS = 30_000L
        private const val DAY_MS = 24L * 60 * 60 * 1000

        @Volatile
        private var made: Live? = null

        /** The one of the app: made once, so what it holds in [memory] is still there when the screen is built anew. */
        fun get(context: Context): Live = made ?: synchronized(this) {
            made ?: Live(context).also { made = it }
        }
    }
}
