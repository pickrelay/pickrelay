package io.github.pickyrelay.alive

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.content.edit
import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.core.L
import io.github.pickyrelay.edition.EditionParts
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.send.SendWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * A wake-up on this phone, about every five minutes while alerts wait on the send list and can be sent. It wakes the
 * sender and the watch for new texts, and stops once nothing waits. Nothing but the waiting alerts leaves the phone
 * because of it.
 *
 * It backs up the other ways the sender is woken (a new alert, the network coming back, the retry booked with
 * WorkManager): while the phone sleeps, Android may hold booked work back for a long time, but an alarm allowed
 * while idle still goes off, and Android then gives the app a few seconds to work. The alarm is inexact (Android
 * may move it to save battery), so no exact-alarm permission is needed.
 *
 * While sending is paused or no server is set, nothing could be sent, so it is not set at all and the phone is not
 * woken for nothing. Resuming, or saving a server, sends at once, and a round that leaves something waiting sets it
 * again.
 *
 * The time of the next wake-up is kept in a small file, so that arming it again (at every new alert, and after
 * every round of sending) never pushes it back.
 */
object Beat {
    const val ACTION = "io.github.pickyrelay.action.BEAT"
    const val INTERVAL_MS = 5L * 60 * 1000

    private const val PREFS = "beat"
    private const val KEY_DUE = "dueAt"
    private const val TAG = "Beat"

    /**
     * The time of the next wake-up, on the clock that counts from the phone's start: a saved time within one
     * interval from now stays; a past one, or one too far away (the phone restarted since), becomes now + [interval].
     */
    fun nextDue(savedDue: Long, now: Long, interval: Long = INTERVAL_MS): Long =
        if (savedDue > now && savedDue <= now + interval) savedDue else now + interval

    /** Whether what waits can be sent at all: sending is not paused, and there is a server to send it to. */
    fun canSend(s: Settings): Boolean = !s.paused && s.destination != null

    /**
     * Makes sure the wake-up is set, keeping the time of one already set. Call it when an alert starts to wait, and
     * after a round of sending that left something waiting. It returns at once: the settings are read in the
     * background, and while sending is paused or no server is set the wake-up is cleared instead of set.
     */
    fun arm(ctx: Context) {
        val app = ctx.applicationContext
        Alive.scope.launch {
            try {
                if (canSend(Relay.get(app).settings.read())) ensure(app) else cancel(app)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                L.w(TAG) { "wake-up not checked: ${e.javaClass.simpleName}" }
            }
        }
    }

    /** Clears the wake-up: nothing waits, or nothing can be sent. */
    fun cancel(ctx: Context) {
        synchronized(this) {
            runCatching { ctx.getSystemService(AlarmManager::class.java)?.cancel(pending(ctx)) }
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { remove(KEY_DUE) }
        }
    }

    /** Sets the wake-up, keeping the time of one already set, for a caller that checked [needed] itself. */
    internal fun ensure(ctx: Context) = set(ctx, fresh = false)

    /** Right after a wake-up: the next one a whole interval from now. */
    internal fun rearm(ctx: Context) = set(ctx, fresh = true)

    /**
     * Whether a wake-up can help: alerts wait on the send list, and they can be sent ([canSend]). It reads the
     * settings and the send list, so it is not called on the main thread.
     */
    internal suspend fun needed(ctx: Context): Boolean {
        val relay = Relay.get(ctx)
        if (!canSend(relay.settings.read())) return false
        return withContext(Dispatchers.IO) { relay.db.waiting().first } > 0
    }

    /** One change at a time, so that the saved time and the alarm always go together. */
    private fun set(ctx: Context, fresh: Boolean) {
        synchronized(this) {
            val now = SystemClock.elapsedRealtime()
            val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val due = if (fresh) now + INTERVAL_MS else nextDue(prefs.getLong(KEY_DUE, 0L), now)
            prefs.edit { putLong(KEY_DUE, due) }
            val alarms = ctx.getSystemService(AlarmManager::class.java) ?: return
            runCatching { alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, due, pending(ctx)) }
                .onFailure { L.w(TAG) { "wake-up not set: ${it.javaClass.simpleName}" } }
        }
    }

    private fun pending(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx,
        0,
        Intent(ctx, BeatReceiver::class.java).setAction(ACTION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/**
 * The alarm that brings the notification reader's catch-up (notify/NotificationReader) while something is held (a
 * hand-in failed for now, or the reader could not look at what came while it was away): about a minute later while the
 * phone is awake. A timer in the app would count only the time the phone is awake, so with the screen off it could
 * take hours. This alarm is allowed while idle, as [Beat] is, so it goes off while the phone sleeps too, though Android
 * may hold it back longer then. It is inexact, so no exact-alarm permission is needed.
 *
 * [BeatReceiver] receives it and tells the reader in this process ([rang]), keeping the phone awake until the reader's
 * catch-up is in its queue. With no reader running it does nothing: the reader takes what is held when Android connects
 * it again. Booking it again never pushes it back.
 */
object CatchUpAlarm {
    const val ACTION = "io.github.pickyrelay.action.CATCH_UP"
    const val DELAY_MS = 60_000L

    private const val PREFS = "catch-up"
    private const val KEY_DUE = "dueAt"
    private const val REQUEST = 1
    private const val TAG = "CatchUpAlarm"

    /**
     * One time the alarm went off. The reader calls [queued] once its catch-up is in its queue, which keeps the phone
     * awake by itself; until then the receiver keeps it awake.
     */
    class Ring internal constructor() {
        private val done = CompletableDeferred<Unit>()

        fun queued() {
            done.complete(Unit)
        }

        internal suspend fun awaitQueued() = done.await()
    }

    /** No buffer: a ring reaches only the readers that listen just then. */
    private val rings = MutableSharedFlow<Ring>()

    /** Each time the alarm goes off: the reader in this process listens while it runs. */
    val rang: SharedFlow<Ring> = rings.asSharedFlow()

    /**
     * Books the alarm [DELAY_MS] from now, keeping the time of one already booked, on the clock that counts from the
     * phone's start ([Beat.nextDue]). A small file keeps the time, as for [Beat]; the alarm is set again each time, so
     * that one the phone forgot as it restarted is there again.
     */
    fun book(ctx: Context) {
        synchronized(this) {
            try {
                val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                val due = Beat.nextDue(prefs.getLong(KEY_DUE, 0L), SystemClock.elapsedRealtime(), DELAY_MS)
                val alarms = ctx.getSystemService(AlarmManager::class.java) ?: return
                alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, due, pending(ctx))
                prefs.edit { putLong(KEY_DUE, due) }
            } catch (e: Exception) {
                L.w(TAG) { "catch-up not booked: ${e.javaClass.simpleName}" }
            }
        }
    }

    /** Cancels the alarm: nothing is held. Nothing happens when none is booked. */
    fun cancel(ctx: Context) {
        synchronized(this) {
            try {
                val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                if (!prefs.contains(KEY_DUE)) return
                runCatching { ctx.getSystemService(AlarmManager::class.java)?.cancel(pending(ctx)) }
                prefs.edit { remove(KEY_DUE) }
            } catch (e: Exception) {
                L.w(TAG) { "catch-up not cancelled: ${e.javaClass.simpleName}" }
            }
        }
    }

    /**
     * The alarm went off: tells the reader in this process, and returns once its catch-up is in its queue; at once when
     * no reader listens.
     */
    internal suspend fun ring() {
        val ring = Ring()
        if (rings.tryEmit(ring)) return // no reader listens: the ring is dropped
        rings.emit(ring)
        ring.awaitQueued()
    }

    private fun pending(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx,
        REQUEST,
        Intent(ctx, BeatReceiver::class.java).setAction(ACTION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/**
 * Receives the wake-up ([Beat]) and the reader's catch-up ([CatchUpAlarm]). Only this app's alarms reach it: the
 * receiver is not exported, and the alarms name it.
 */
class BeatReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Beat.ACTION -> beat(context.applicationContext)
            CatchUpAlarm.ACTION -> catchUp(context.applicationContext)
        }
    }

    private fun beat(app: Context) {
        val pending: BroadcastReceiver.PendingResult? = goAsync()
        val wake = Wake.acquire(app, "beat", WAKE_MS)
        Alive.scope.launch {
            try {
                // The next one first, so that the chain goes on even if Android ends the app in the middle of this
                // one. It writes a small file, so it is done here and not on the main thread.
                Beat.rearm(app)
                val needed = withTimeoutOrNull(RUN_MS) {
                    EditionParts.watchTexts(app)
                    val needed = Beat.needed(app).also { if (it) SendWorker.enqueueNow(app) }
                    // Once the server has taken nothing for ten minutes, the quiet notification says so (design §36).
                    // The app's own timer for that moment is late on a phone that sleeps, so the line is looked at
                    // here too: this wake-up comes exactly while something waits to be sent.
                    Alive.updateNow(app)
                    needed
                }
                // The next one stays only while alerts wait that can be sent: not once nothing waits, and not while
                // sending is paused or no server is set (resuming or saving a server sends at once). After a
                // timeout it stays.
                if (needed == false) Beat.cancel(app)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                L.w(TAG) { "wake-up failed: ${e.javaClass.simpleName}" }
            } finally {
                Wake.release(wake)
                pending?.finish()
            }
        }
    }

    /**
     * Tells the reader in this process to catch up, keeping the phone awake until the catch-up is in the reader's queue,
     * which keeps the phone awake from then on. With no reader it ends at once.
     */
    private fun catchUp(app: Context) {
        val pending: BroadcastReceiver.PendingResult? = goAsync()
        val wake = Wake.acquire(app, "catch-up", WAKE_MS)
        Alive.scope.launch {
            try {
                withTimeoutOrNull(RUN_MS) { CatchUpAlarm.ring() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                L.w(TAG) { "catch-up not passed on: ${e.javaClass.simpleName}" }
            } finally {
                Wake.release(wake)
                pending?.finish()
            }
        }
    }

    private companion object {
        const val TAG = "Beat"

        /** A receiver that went async must still finish within about ten seconds. */
        const val RUN_MS = 8_000L
        const val WAKE_MS = 10_000L
    }
}
