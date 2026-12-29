package io.github.pickyrelay.notify

import android.app.Notification
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.annotation.RequiresApi
import androidx.annotation.VisibleForTesting
import androidx.core.app.NotificationCompat
import io.github.pickyrelay.alive.Alive
import io.github.pickyrelay.alive.CatchUpAlarm
import io.github.pickyrelay.alive.Wake
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.core.L
import io.github.pickyrelay.permission.AccessLog
import io.github.pickyrelay.relay.Chooser
import io.github.pickyrelay.relay.Opened
import io.github.pickyrelay.store.JsonFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Reads app notifications. Android binds this service only while the person has turned it on in the phone's
 * notification access list, and then gives it every notification that is posted.
 *
 * Two kinds are passed over before anything else, and are never listed, kept or sent: this app's own (an alert it
 * sent would come back as a new alert, round and round), and group summaries (the same content comes again in the
 * notifications of the group). In the Play edition the phone's texting app is left alone too ([TextingApp]).
 * The rest goes to [NotificationEngine] as a [Posted], which carries no words: they are read only for a notification
 * that is sent or kept ([NotificationWords]).
 *
 * The work is done off the main thread, one notification at a time and in the order Android gave them, so that an
 * update of a notification is always compared with the look before it. Each one keeps the phone awake for a short
 * while ([Wake]), so that it is handed in, and sent, even on a phone that sleeps with its screen off.
 *
 * When Android connects the reader again, the notifications posted while it was away that are still showing are taken
 * then ([NotificationEngine.onConnected]). The very first time, what is showing is left as it is: reading starts now.
 * Turning notification access off and on again keeps the place, as a text permission taken away and given back does
 * for texts; only turning app notifications off forgets it.
 *
 * A hand-in that failed for now (the phone's key store could not be used just now) is held, and so is all that came
 * while the reader was away when it could not look then (the settings or the place could not be opened, or Android
 * could not be asked what is showing: [answered]). A catch-up takes what is held, if it is still showing
 * ([NotificationEngine.catchUp]): at once when a notification goes through again, otherwise by an alarm about a minute
 * later while the phone is awake; Android may hold the alarm back longer while the phone sleeps deeply ([CatchUps]).
 */
class NotificationReader : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * The work, done one at a time, in order. Work that never runs (the reader went away first) lets go of its wake
     * lock at once; each lock would also end by itself.
     */
    private val work = Channel<Task>(Channel.UNLIMITED, onUndeliveredElement = { Wake.release(it.lock) })

    private val engine: NotificationEngine by lazy { newEngine(applicationContext) }

    /** When what is held is looked at again. */
    private val catchUps: CatchUps by lazy { CatchUps(applicationContext) { queueCatchUp() } }

    /** One piece of work and the wake lock it holds. [action] answers whether something went on the list to send. */
    private class Task(val lock: PowerManager.WakeLock?, val action: suspend () -> Boolean)

    override fun onCreate() {
        super.onCreate()
        scope.launch { doWork() }
        scope.launch { followSettings() }
        // The alarm for a catch-up went off ([CatchUpAlarm]): the receiver keeps the phone awake until it is queued.
        scope.launch {
            CatchUpAlarm.rang.collect { ring ->
                try {
                    catchUps.now()
                } finally {
                    ring.queued()
                }
            }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        val at = System.currentTimeMillis()
        L.i(TAG) { "connected" }
        // Only remembered for home: reading does not depend on it.
        runCatching { AccessLog.look(applicationContext, at) }
        // Notification access is on (again): the quiet notification no longer says it cannot read (design §25).
        runCatching { Alive.update(applicationContext) }
        handIn { engine.onConnected(at) { showing() } }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        L.i(TAG) { "disconnected" }
        // When the person just turned notification access off, this is the moment: home tells it (design §41), and
        // so does the quiet notification (design §25), also while the app is not open.
        runCatching { AccessLog.look(applicationContext) }
        runCatching { Alive.update(applicationContext) }
        // The one call Android allows now. It brings the reader back where Android only paused it; after the person
        // turned notification access off it does nothing. When the app's process ends or the app is updated, Android
        // binds the reader again by itself.
        runCatching { NotificationListenerService.requestRebind(ComponentName(this, NotificationReader::class.java)) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || !worthALook(sbn)) return
        val posted = posted(sbn, System.currentTimeMillis())
        handIn(live = true) {
            val taken = engine.onPosted(posted)
            // What got a line in the log or was kept is shown under the name of its app.
            if (taken != Taken.NOTHING) learnName(sbn)
            listOf(taken)
        }
    }

    /** Remembers what the app that posted [sbn] is called ([AppNames]). Nothing depends on it: a failure is left. */
    private suspend fun learnName(sbn: StatusBarNotification) {
        try {
            AppNames.learn(applicationContext, Relay.get(applicationContext).names, sbn.packageName, sbn.notification)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            L.w(TAG) { "app name not kept: ${e.javaClass.simpleName}" }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null || !NotificationWords.ongoing(sbn.notification)) return
        val key = sbn.key ?: return
        submit(wake = false) {
            engine.removed(key)
            false
        }
    }

    override fun onDestroy() {
        super.onDestroy() // calls onListenerDisconnected()
        // Work not started yet is dropped ([work] lets go of its wake locks), and so is a catch-up queued. A
        // notification handed in already stays handed in; one not handed in yet, or held, is taken when the reader
        // comes back, if it is still showing. An alarm booked for a catch-up then finds no reader, and does nothing.
        work.cancel()
        scope.cancel()
    }

    /** This app's own notifications and group summaries are passed over, before anything else. */
    private fun worthALook(sbn: StatusBarNotification): Boolean {
        if (sbn.packageName == packageName) return false
        val n = sbn.notification ?: return false
        return (n.flags and Notification.FLAG_GROUP_SUMMARY) == 0
    }

    /** What the engine is given: no words, only who posted it, when, and how it behaves. */
    @VisibleForTesting
    internal fun posted(sbn: StatusBarNotification, now: Long): Posted {
        val n: Notification? = sbn.notification
        val app = applicationContext
        return Posted(
            pkg = sbn.packageName,
            key = sbn.key,
            // A time Android could not have given (none, or later than now) counts as now.
            postedAt = sbn.postTime.takeIf { it in 1..now } ?: now,
            ongoing = NotificationWords.ongoing(n),
            category = n?.category,
            open = { NotificationWords.open(app, n) },
        )
    }

    /**
     * What is showing now, as the engine is given it. Asked off the main thread: there can be many, pictures and all.
     *
     * When Android cannot be asked, its answer is not an error (only a SecurityException comes through): it is an empty
     * list, or, on Android 8 to 11, the part of a large list it got before fetching the rest failed. So the answer is
     * checked against the ranking the reader already holds ([answered]): an empty answer while the ranking lists
     * notifications or before Android connected the reader (no ranking yet), and an answer that lacks a notification
     * the ranking lists, fail, rather than tell that nothing more is showing. The look then takes nothing and moves
     * nothing, and what came while away is held for a catch-up ([NotificationEngine.onConnected]).
     */
    private fun showing(): List<Posted> {
        // Android's answer first, then the ranking: one posted in between may be in the ranking only, which costs one
        // more look at worst.
        val active = activeNotifications
        val ranked = currentRanking?.orderedKeys
        val now = System.currentTimeMillis()
        return answered(active, ranked).filter { worthALook(it) }.map { posted(it, now) }
    }

    /**
     * Gives the engine its turn in the queue, keeping the phone awake. [first] runs when the turn comes, before anything
     * else. [action] answers what became of what it handed in; [live] when that is the one notification Android just
     * posted. Afterwards a catch-up is booked while something is held, and the alarm for it cancelled once nothing is
     * ([CatchUps.after]).
     */
    private fun handIn(live: Boolean = false, first: () -> Unit = {}, action: suspend () -> List<Taken>) {
        submit(wake = true) {
            first()
            // Made first: a reader whose parts cannot be made fails here, once.
            val engine = this.engine
            var taken = emptyList<Taken>()
            try {
                taken = action()
                taken.any { it == Taken.TO_SEND }
            } finally {
                catchUps.after(engine.holding(), posted = if (live) taken.singleOrNull() else null)
            }
        }
    }

    /**
     * Puts a catch-up in the queue ([NotificationEngine.catchUp]). It takes its turn as any other work does, keeping the
     * phone awake, and Android is asked for what is showing only when it runs.
     */
    private fun queueCatchUp() {
        // Started even when it fails at once, so that the next one can be queued.
        handIn(first = { catchUps.started() }) {
            // Up to the time it runs: what came before it in the queue is covered, and the ones posted later come to the
            // reader by themselves.
            engine.catchUp { showing() }
        }
    }

    private fun submit(wake: Boolean, action: suspend () -> Boolean) {
        val lock = if (wake) Wake.acquire(applicationContext, WAKE_TAG, WAKE_MS) else null
        if (work.trySend(Task(lock, action)).isFailure) Wake.release(lock)
    }

    private suspend fun doWork() {
        for (task in work) {
            var toSend = false
            try {
                // The reader went away: the rest is not started (its lock is let go below).
                currentCoroutineContext().ensureActive()
                toSend = task.action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                L.w(TAG) { "notification not handled: ${e.javaClass.simpleName}" }
            } finally {
                // Something went on the list to send and the sender was woken: the lock is kept until its time limit,
                // so that the sender starts before the phone sleeps again. Otherwise it is let go now.
                if (!toSend) Wake.release(task.lock)
            }
        }
    }

    /**
     * Follows the settings while the reader runs: turning app notifications off forgets where reading got to, and
     * turning them on starts it, even when no notification comes in between.
     *
     * The settings may not open at first (the phone's key store, or their file, cannot be used just now), and the place
     * may not change just now ([NotificationEngine.reading] throws then): it tries again a while later, waiting longer
     * each time up to an hour, for as long as the reader runs.
     */
    private suspend fun followSettings() {
        var wait = RETRY_FIRST_MS
        while (true) {
            try {
                val settings = Relay.get(applicationContext).settings
                settings.read() // the flow starts with the first read
                settings.flow
                    .map { Chooser.readsApps(it) }
                    .distinctUntilChanged()
                    .collect { engine.reading(it) }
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

    companion object {
        private const val TAG = "NotificationReader"
        private const val WAKE_TAG = "notification"

        /** The longest one notification keeps the phone awake: waiting for its turn, handed in, and the sender woken. */
        private const val WAKE_MS = 30_000L

        /** How long [followSettings] waits before it tries the settings again, the first time and at most. */
        private const val RETRY_FIRST_MS = 60_000L
        private const val RETRY_LAST_MS = 60L * 60 * 1000

        private const val POSITION_FILE = "app-read.json"

        @Volatile
        private var positionFile: JsonFile<AppPosition>? = null

        /** The one place file of the process: a [JsonFile] keeps its value in memory, so a second one would go stale. */
        internal fun position(context: Context): JsonFile<AppPosition> = positionFile ?: synchronized(this) {
            positionFile ?: JsonFile(File(context.applicationContext.noBackupFilesDir, POSITION_FILE), AppPosition.serializer()) { AppPosition() }
                .also { positionFile = it }
        }

        /**
         * Android's answer to what is showing ([active]: all it gave, this app's own notifications and group summaries
         * too), checked against [ranked], the keys of the ranking the reader holds. Android sets that ranking before it
         * connects the reader, and again with every notification posted or removed, so reading it asks Android nothing.
         *
         * When Android cannot be asked, its answer is not an error. The call to it fails, or the list is too large to
         * pass in one go and fetching the rest fails: the answer is then an empty list, or, on Android 8 to 11 (where a
         * large list comes in parts of about 64 KB), the part already received, which is short but not empty. So it
         * throws [ShowingUnavailable] for an empty answer while the ranking lists notifications, for an empty answer
         * while there is no ranking yet (null: Android has not connected the reader, and a reader not bound yet gets an
         * empty list without asking at all; a catch-up the alarm brings may run then), and for an answer that lacks a
         * notification the ranking lists. An answer that lists more than the ranking (one posted just now) is taken as
         * it is. The look takes nothing and moves nothing, and is made again later.
         *
         * Checked before this app's own notifications and group summaries are passed over: while the always-on service
         * shows its quiet notification, that one is in both. A notification posted or removed just as the reader asks,
         * or one whose news has not reached the ranking yet, may look the same; that costs one more look.
         */
        @VisibleForTesting
        internal fun answered(active: Array<out StatusBarNotification?>?, ranked: Array<out String?>?): List<StatusBarNotification> {
            val all = active?.filterNotNull().orEmpty()
            if (all.isEmpty() && (ranked == null || ranked.isNotEmpty())) throw ShowingUnavailable()
            // A short answer: the ranking lists one that Android did not give.
            if (ranked != null) {
                val keys = all.mapTo(HashSet()) { it.key }
                if (ranked.any { it != null && it !in keys }) throw ShowingUnavailable()
            }
            return all
        }

        private fun newEngine(app: Context): NotificationEngine {
            val texting = TextingApp(app)
            return NotificationEngine(
                intake = Relay.get(app).intake,
                position = position(app),
                leftOut = { pkg, category -> Edition.isPlay && texting.leftOut(pkg, category) },
            )
        }
    }
}

/**
 * Android could not be asked what is showing just now, or gave only part of it ([NotificationReader.answered]). The look
 * takes nothing and moves nothing, and is made again later.
 */
internal class ShowingUnavailable : Exception()

/**
 * When the reader looks again at what is showing while something is held ([NotificationEngine.catchUp]).
 *
 * A notification Android just posted that goes through brings a catch-up at once: it was listed, kept or sent, so the
 * phone's key store wrote it, and what failed for now may go through too. Otherwise an alarm brings one about a minute
 * later ([CatchUpAlarm]). A timer in the app would count only the time the phone is awake, so with the screen off "a
 * minute" could take hours; the alarm goes off while the phone sleeps too, though Android may hold it back longer then.
 * Once nothing is held, the alarm is cancelled. Never more than one catch-up waits in the queue.
 *
 * @param queue puts one catch-up in the reader's queue; it calls [started] when it starts
 */
internal class CatchUps(private val context: Context, private val queue: () -> Unit) {
    /** A catch-up waits in the queue and has not started yet. */
    private val waiting = AtomicBoolean(false)

    /**
     * After a hand-in. [holding]: something is held now ([NotificationEngine.holding]). [posted]: what became of the
     * notification Android just posted; null after a connect, a catch-up, or a hand-in that failed. A catch-up never
     * brings another one at once, so one that fails for now again waits for the alarm.
     */
    fun after(holding: Boolean, posted: Taken?) {
        when {
            !holding -> CatchUpAlarm.cancel(context)
            posted != null && posted != Taken.NOTHING -> now()
            else -> CatchUpAlarm.book(context)
        }
    }

    /** A catch-up in the queue now, unless one waits there already: the alarm went off, or the key store works again. */
    fun now() {
        if (waiting.compareAndSet(false, true)) queue()
    }

    /** The catch-up that waited starts: the next one may be queued. */
    fun started() {
        waiting.set(false)
    }
}

/**
 * Opens a notification: its title as shown, the fullest text it carries, and when the alert was shown. Called only for
 * one that is sent or kept.
 *
 * The text is the first of these that has any: the expanded text (big text style), the lines of an inbox style joined
 * by new lines, the newest message of a messaging style, the text shown. Each part is read on its own, so that a part
 * that cannot be read (an app may put data of its own kinds in a notification) does not lose the others.
 *
 * When the alert was shown ([Opened.shownAt]) tells a new alert with the same words from the same one shown again. In a
 * conversation it is the time of the message the conversation is about, so that the person's own reply added to it
 * does not make that message look new; otherwise, and when that message has no time, the notification's own time
 * (Notification.when). Never the time Android posted it, which changes at every post. A time of 0 or less is none.
 *
 * A notification whose words Android hid ([Redaction]) carries Android's line as its text, never words Android meant to
 * hide: where Android leaves the expanded text out of the hiding (a part of Android that can be off), the hidden copy
 * keeps the old expanded text, while the text shown is always the line. Its time is always the notification's own: the
 * one message of a hidden conversation carries the time Android made the copy, anew at every post.
 */
internal object NotificationWords {
    fun open(context: Context, n: Notification?): Opened {
        if (n == null) return Opened(title = null, text = null, redacted = false)
        val own = n.`when`.takeIf { it > 0 }
        val extras: Bundle = n.extras ?: return Opened(title = null, text = null, redacted = false, shownAt = own)
        val message = message(n)
        val title = title(extras)
        val text = text(extras, message)
        val shown = words { extras.getCharSequence(Notification.EXTRA_TEXT) }
        val line = Redaction.line(context, shown, text)
        if (line != null) return Opened(title, text = line, redacted = true, shownAt = own)
        val chat = message != null || n.category in CHAT_CATEGORIES
        return Opened(title, text = text, redacted = false, shownAt = message?.timestamp?.takeIf { it > 0 } ?: own, chat = chat)
    }

    /**
     * What an app files a notification under when people wrote or called each other. "missed_call" is
     * Notification.CATEGORY_MISSED_CALL, which Android names only from version 12 on.
     */
    private val CHAT_CATEGORIES = setOf(Notification.CATEGORY_MESSAGE, Notification.CATEGORY_EMAIL, Notification.CATEGORY_CALL, "missed_call")

    /** The title as Android shows it; the expanded title when there is no other. */
    fun title(extras: Bundle): String? =
        words { extras.getCharSequence(Notification.EXTRA_TITLE) }
            ?: words { extras.getCharSequence(Notification.EXTRA_TITLE_BIG) }

    /** It keeps changing and cannot be swiped away, or the app asked that it cannot be cleared. */
    fun ongoing(n: Notification?): Boolean =
        n != null && (n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_NO_CLEAR)) != 0

    /** The fullest text: [message] is the message a conversation is about, if it is one. */
    private fun text(extras: Bundle, message: NotificationCompat.MessagingStyle.Message?): String? =
        words { extras.getCharSequence(Notification.EXTRA_BIG_TEXT) }
            ?: words { extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.let { lines -> lines.filterNotNull().joinToString("\n") } }
            ?: words { message?.text }
            ?: words { extras.getCharSequence(Notification.EXTRA_TEXT) }

    /**
     * The message a conversation is about: the newest someone else sent; the newest of all when there is none (only the
     * person's own replies, or a message whose sender has no name). Null when it is no conversation, or it cannot be read.
     */
    private fun message(n: Notification): NotificationCompat.MessagingStyle.Message? = runCatching {
        val messages = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)?.messages
        messages?.lastOrNull { !it.person?.name.isNullOrBlank() } ?: messages?.lastOrNull()
    }.getOrNull()

    /** The words as a plain string; null when there are none, only blanks, or they cannot be read. */
    private inline fun words(read: () -> CharSequence?): String? =
        runCatching(read).getOrNull()?.toString()?.takeIf { it.isNotBlank() }
}

/**
 * The phone's texting app, whose notifications the Play edition never reads: they are not listed, kept or sent. That
 * edition reads texts through the text permission alone, which Google Play reviews (docs/구상.md §7-1).
 *
 * Android names the texting app (Telephony.Sms.getDefaultSmsPackage) only to an app that can see it (package
 * visibility, Android 11 and later): the role service answers nothing about an app the caller cannot see, and the
 * answer must also be among the apps that can text that the caller sees. So the Play edition's manifest asks to see
 * the apps that can send a text, a screen every texting app has (`<queries>`: SENDTO with smsto). That needs no
 * permission, and not the list of all apps. Asking for the apps that take new texts (SMS_DELIVER) would not do:
 * Android does not count broadcasts only it may send when it decides what an app sees.
 *
 * When Android still cannot tell on a phone that can text (no texting app chosen, or it cannot be seen), this fails
 * closed: every app that can send a text is left alone, and when none can be seen either, every notification of the
 * message kind is.
 *
 * Asked for each notification while app notifications are read, never for its words. An answer is used again only
 * for a moment, for a run of notifications that come together (as when the reader connects), so a texting app chosen
 * anew in the phone's settings counts from the next notification after that.
 *
 * Sources (Android 15, LineageOS mirrors of AOSP):
 * - SmsApplication.getApplication and getApplicationCollectionInternal:
 *   https://github.com/LineageOS/android_frameworks_base/blob/lineage-22.2/telephony/common/com/android/internal/telephony/SmsApplication.java
 * - RoleService.getSmsRoleHolder, which checks PackageUtils.canCallingOrSelfPackageQuery:
 *   https://github.com/LineageOS/android_packages_modules_Permission/blob/lineage-22.2/service/java/com/android/role/RoleService.java
 * - AppsFilterUtils.matchesPackage, which leaves out protected broadcasts when it matches receivers:
 *   https://github.com/LineageOS/android_frameworks_base/blob/lineage-22.2/services/core/java/com/android/server/pm/AppsFilterUtils.java
 */
internal class TextingApp(
    private val context: Context,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) {
    /** What Android said at [at]: the texting app; or, when it did not say, whether the phone can text and who can. */
    private class Answer(val at: Long, val texting: String?, val canText: Boolean, val canSend: Set<String>)

    @Volatile
    private var last: Answer? = null

    @Volatile
    private var warned = false

    fun leftOut(pkg: String, category: String?): Boolean {
        val a = answer()
        return when {
            a.texting != null -> pkg == a.texting
            !a.canText -> false
            a.canSend.isNotEmpty() -> pkg in a.canSend
            else -> category == Notification.CATEGORY_MESSAGE
        }
    }

    private fun answer(): Answer {
        val now = clock()
        last?.let { if ((now - it.at) in 0L until FRESH_MS) return it }
        val texting = runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()?.takeIf { it.isNotEmpty() }
        val answer = if (texting != null) {
            Answer(now, texting, canText = true, canSend = emptySet())
        } else {
            Answer(now, null, canText(), canSend()).also { if (it.canText) warnOnce(it.canSend.size) }
        }
        last = answer
        return answer
    }

    /** Whether this phone can text at all; a tablet without a phone line cannot. Not knowing counts as yes. */
    private fun canText(): Boolean =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY) ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && textingRoleAvailable())

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun textingRoleAvailable(): Boolean =
        runCatching { context.getSystemService(RoleManager::class.java)?.isRoleAvailable(RoleManager.ROLE_SMS) }.getOrNull() ?: true

    /** The apps this app can see that can send a text. */
    private fun canSend(): Set<String> = runCatching {
        val send = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", "", null))
        val pm = context.packageManager
        val found: List<ResolveInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(send, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            val older = pm.queryIntentActivities(send, 0)
            older
        }
        found.mapNotNullTo(HashSet()) { it.activityInfo?.packageName }
    }.getOrDefault(emptySet())

    private fun warnOnce(canSend: Int) {
        if (warned) return
        warned = true
        L.w(TAG) {
            if (canSend > 0) "texting app unknown: leaving out the $canSend apps that can text" else "texting app unknown: leaving out every message"
        }
    }

    private companion object {
        const val TAG = "TextingApp"

        /** How long one answer is used again. */
        const val FRESH_MS = 2_000L
    }
}
