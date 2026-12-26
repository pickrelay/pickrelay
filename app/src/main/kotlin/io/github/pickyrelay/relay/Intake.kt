package io.github.pickyrelay.relay

import io.github.pickyrelay.core.L
import io.github.pickyrelay.core.Ulid
import io.github.pickyrelay.recipe.Book
import io.github.pickyrelay.security.SecretBox
import io.github.pickyrelay.security.digestString
import io.github.pickyrelay.security.wrapString
import io.github.pickyrelay.store.JsonFile
import io.github.pickyrelay.store.KeepLook
import io.github.pickyrelay.store.LogResult
import io.github.pickyrelay.store.LogRow
import io.github.pickyrelay.store.Once
import io.github.pickyrelay.store.RelayDb
import io.github.pickyrelay.store.StoreJson
import io.github.pickyrelay.store.ToSend
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.time.ZoneId

/**
 * An app notification as the reader opened it. [text] is what Android gave, even when it hid the words ([redacted]).
 *
 * @param shownAt when the alert was shown: Notification.when, or in a conversation the time of the message it is about
 *   (the newest one someone else sent, else the newest); a hidden copy always has Notification.when; null when there is
 *   no time above 0. The same notification shown again keeps it, a new alert with the same words comes with a new one.
 * @param chat the app showed it as a conversation, or filed it under messages, e-mail or calls: what people wrote to
 *   each other. Sending does not look at it; only contributing a format does (give/Giving), which is public.
 */
data class Opened(val title: String?, val text: String?, val redacted: Boolean, val shownAt: Long? = null, val chat: Boolean = false)

/**
 * The words of a kept notification, stored wrapped.
 *
 * @param chat as [Opened.chat]; false for what was kept before the app noted it
 */
@Serializable
data class KeptWords(val title: String?, val text: String?, val chat: Boolean = false)

/**
 * A text one look found, as the reader hands it in ([Intake.texts]).
 *
 * @param mms an MMS: [id] is in the phone's MMS table, not the SMS one
 * @param id its id in the phone's message store
 * @param from the sender as the phone wrote it; null when it wrote none
 * @param chosen the sender is chosen ([Chooser.textChosen])
 * @param body its words, opened only when the sender is chosen and a server was set when the look began; null otherwise
 */
data class TextHandIn(
    val mms: Boolean,
    val id: Long,
    val from: String?,
    val receivedAt: Long,
    val chosen: Boolean,
    val body: String?,
)

/**
 * Where the readers hand in what came: it is written in the log, kept, and put on the list to send, as the person
 * chose (relay/Chooser). The readers look only at the sender or the app first, and open the words only when this
 * alert is sent or kept.
 *
 * Once the words are open, the recipes in use are asked ([Sorting]): one that reads the alert puts its name on the
 * event, and what its rule took out of the text (transaction.v1). What only a recipe brought and the recipe does not
 * want is listed as not sent. The same transaction that comes as a text and as an app notification goes once, when the
 * recipe is set so ([Once]).
 *
 * What one alert writes is written in one step ([RelayDb.look], [RelayDb.handText]): when something fails on the way,
 * none of it is written, so the same alert handed in again is taken then. Calls for notifications must not overlap
 * (the reader makes them one at a time); a look for texts may come at the same time.
 *
 * @param wake the sender has something new on its list: called once per hand-in, not once per text
 * @param kept something was kept: books the daily tidy ([TidyWorker]). Called with the first thing kept in this
 *   process, and again only after the tidy stopped itself ([stopTidyWhenIdle]) or the booking failed.
 * @param recipes the recipes the app can use right now (recipe/RecipeBook); null reads nothing with a recipe
 */
class Intake(
    private val db: RelayDb,
    private val settings: JsonFile<Settings>,
    private val box: SecretBox,
    private val wake: () -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val newId: () -> String = { Ulid.next() },
    private val kept: () -> Unit = {},
    private val recipes: suspend () -> Book? = { null },
) {
    /** Guards [tidyBooked]: booking the daily tidy ([bookTidy]) and its stop ([stopTidyWhenIdle]) never cross. */
    private val booking = Any()

    /** The daily tidy was booked in this process and has not stopped itself since. Used under [booking] only. */
    private var tidyBooked = false

    /** When [tidy] last ran in this process; null before it ran. */
    @Volatile
    private var lastTidy: Long? = null

    suspend fun settings(): Settings = settings.read()

    /**
     * One look's texts, oldest first. A text handed in before (the same [TextHandIn.mms], id and time) is skipped, so a
     * look that is repeated never lists or sends a text twice. Each text is written in one step: its mark as handed in,
     * with its line in the log or with its place on the list to send. Wakes the sender once when anything went on the
     * list, also when a later text of the look failed.
     */
    suspend fun texts(batch: List<TextHandIn>) {
        if (batch.isEmpty()) return
        val s = settings.read()
        // Asked for only when a text was opened: that is when a recipe has something to read.
        val book = if (batch.any { it.body != null }) recipes() else null
        var queued = 0
        try {
            io {
                for (t in batch) if (handIn(t, s, book)) queued++
            }
        } finally {
            if (queued > 0) wake()
        }
    }

    /**
     * A notification of an app that is neither sent nor kept: listed in the log; it was never opened.
     *
     * @param reason [Skip.NOT_APP] for an app that was not chosen; [Skip.NO_DESTINATION] for a chosen app while there is
     *   no server and nothing is kept
     */
    suspend fun appNotChosen(pkg: String, postedAt: Long, reason: Skip = Skip.NOT_APP) {
        io {
            db.addLog(LogRow(at = postedAt, via = VIA_APP, label = pkg, result = LogResult.NOT_SENT, reason = reason.name))
        }
    }

    /**
     * A notification that is sent or kept or both, as [decision] says ([Chooser.forApp]).
     *
     * @param key Android's key of the notification: the same notification shown again under it is not taken twice
     * @param ongoing a notification that keeps changing (music, a download): kept as its last look only, and sent at most
     *   once a minute. A change within the minute waits as its last look and goes when the minute is over. One that is
     *   not ongoing under the same key (the app's final notice under the key of its progress) takes the place of a last
     *   look that waits and was not tried yet, and goes at once: that stale look never goes after it.
     * @return what it did. [Took.queued] only when something new went on the list to send (the sender was woken):
     *   never for the same look again, nor for a newer last look that took the place of one already waiting (the sender
     *   is booked for its time already). A final notice that took the place of one waiting is queued: it goes at once.
     *   [Took.kept] when it was kept.
     * @throws io.github.pickyrelay.security.BoxUnavailable when the phone's key store cannot be used just now: nothing of
     *   it was written
     */
    suspend fun appOpened(pkg: String, key: String?, postedAt: Long, ongoing: Boolean, opened: Opened, decision: Decision): Took {
        if (!decision.send && !decision.keep) {
            appNotChosen(pkg, postedAt, decision.skip ?: Skip.NOT_APP)
            return Took(queued = false, kept = false)
        }
        val s = settings.read()
        val book = if (decision.send) recipes() else null
        val took = io { take(pkg, key, postedAt, ongoing, opened, decision, s, book) }
        if (took.queued) wake()
        if (took.kept) afterKeeping()
        return took
    }

    /**
     * Deletes kept notifications older than the person's choice, old looks at notifications, old marks of texts handed
     * in, and of the transactions sent once. It runs every day ([TidyWorker]) and, while notifications are kept, at most once an hour after one.
     */
    suspend fun tidy() {
        val s = settings.read()
        val now = clock()
        lastTidy = now
        io {
            s.keep.days?.let { db.dropKeptBefore(now - it * DAY_MS) }
            db.forgetSeenBefore(now - SEEN_DAYS * DAY_MS)
            db.forgetHandedBefore(now - HANDED_DAYS * DAY_MS)
            db.forgetOnceBefore(now - DAY_MS)
            // Lines of a deleted log stayed only to be counted: nothing counts further back.
            db.dropClearedBefore(now - RelayDb.COUNTED_DAYS * DAY_MS)
        }
    }

    /**
     * The daily tidy's own check after it ran ([TidyWorker]): while keeping is off and nothing is kept, [stop] cancels
     * it, and the next thing kept books it again. True when it stopped.
     *
     * The count and the stop are made under the same lock as a booking ([bookTidy]), and WorkManager carries out the
     * stop and the bookings in the order they were made. So something kept at the same time is either counted here (the
     * tidy goes on), or books the tidy again after the stop: it is never left without its daily tidy.
     */
    internal suspend fun stopTidyWhenIdle(stop: () -> Unit): Boolean {
        val keeping = settings.read().keep.on
        return io {
            synchronized(booking) {
                if (keeping || db.keptCount() > 0) {
                    false
                } else {
                    stop()
                    tidyBooked = false
                    true
                }
            }
        }
    }

    /** Writes one text; true when it went on the list to send. Runs on the IO dispatcher. */
    private fun handIn(t: TextHandIn, s: Settings, book: Book?): Boolean {
        val mark = box.digestString("text\u0000${if (t.mms) "mms" else "sms"}\u0000${t.id}\u0000${t.receivedAt}")
        if (db.wasHanded(mark)) return false
        val line = LogRow(at = t.receivedAt, via = VIA_TEXT, label = t.from.orEmpty(), result = LogResult.WAITING)
        val body = t.body
        if (!t.chosen || body == null || s.destination == null) {
            // Listed only. A chosen sender's words were not opened (no server when the look began), or the server went
            // away since: then they are dropped here, never stored.
            val reason = if (t.chosen) Skip.NO_DESTINATION else Skip.NOT_SENDER
            db.handText(mark, clock(), line.copy(result = LogResult.NOT_SENT, reason = reason.name), null)
            return false
        }
        val now = clock()
        val handed = when (val sorted = Sorting.text(s, book, t.from, body, t.receivedAt)) {
            Sorted.NotKind -> db.handText(mark, now, line.copy(result = LogResult.NOT_SENT, reason = Skip.NOT_KIND.name), null)
            Sorted.ByHand -> {
                val event = Events.text(newId(), t.from, body, t.receivedAt, zone())
                db.handText(mark, now, line, ToSend(event.eventId, box.wrap(Events.encode(event)), t.receivedAt))
            }
            is Sorted.ByRecipe -> {
                val read = byRecipe(sorted, Events.rawText(t.from, body, t.receivedAt, zone()), text = true, now = now)
                db.handText(mark, now, read.line(line), ToSend(read.event.eventId, box.wrap(Events.encode(read.event)), t.receivedAt), read.once)
            }
        }
        return handed == RelayDb.Handed.QUEUED
    }

    /**
     * What a recipe made of an alert: the event to send, and the transaction it is when the recipe sends the same one
     * once.
     */
    private class Read(val event: Event, val once: Once?) {
        /** [line] telling which recipe read it and what is sent of it. */
        fun line(line: LogRow): LogRow = line.copy(recipe = event.recipe?.id, details = event.parsed != null, original = event.raw != null)
    }

    /**
     * The event of an alert the recipe of [sorted] reads. The details go when the person sends them; the text as it
     * arrived goes when the person sends it, and always when there are no details in its place.
     *
     * The same transaction is sent once only when its key holds the balance: without it two different transactions
     * could share a key, and one of them would be lost (contracts/recipe/reading.md §7).
     */
    private fun byRecipe(sorted: Sorted.ByRecipe, raw: Raw, text: Boolean, now: Long): Read {
        val recipe = sorted.recipe.recipe
        val details = sorted.details
        val event = Events.byRecipe(
            newId(), RecipeRef(recipe.id, recipe.version), details?.parsed?.takeIf { sorted.use.details }, raw, sorted.use.original,
        )
        val key = details?.dedupeKey?.takeIf { sorted.use.once && details.strong }
        val once = key?.let { Once(box.digestString("once\u0000${recipe.id}\u0000$it"), text, since = now - DAY_MS) }
        return Read(event, once)
    }

    /**
     * What one look at a notification did ([appOpened]).
     *
     * @param queued something new went on the list to send, and the sender was woken
     * @param kept it was kept on the phone
     */
    data class Took(val queued: Boolean, val kept: Boolean)

    /** Writes one look at a notification that is sent or kept. Runs on the IO dispatcher. */
    private fun take(
        pkg: String, key: String?, postedAt: Long, ongoing: Boolean, opened: Opened, decision: Decision, s: Settings, book: Book?,
    ): Took {
        val now = clock()
        val digest = digest(opened, ongoing)
        val before = key?.let { db.seen(pkg, it) }
        if (key != null && before != null && before.digest == digest) {
            // The same look again (shown again, or read again after the reader came back): only noted as still there.
            db.saw(pkg, key, digest, now, before.sentAt)
            return Took(queued = false, kept = false)
        }
        // The app is chosen: now that the words are open, what is it sent as?
        val sorted = if (decision.send) Sorting.app(s, book, pkg, opened, postedAt) else null
        val keep = if (decision.keep) KeepLook(postedAt, wrapWords(opened), opened.redacted, ongoing) else null
        val line = LogRow(at = postedAt, via = VIA_APP, label = pkg, result = LogResult.WAITING, redacted = opened.redacted)
        if (sorted == null || sorted == Sorted.NotKind) {
            // Not sent; kept when keeping is on. A notification that keeps changing is listed once, not at every change.
            val reason = if (sorted == null) notSent(decision, opened) else Skip.NOT_KIND
            val log = if (ongoing && before != null) null else line.copy(result = LogResult.NOT_SENT, reason = reason.name)
            db.look(pkg, key, digest, now, before?.sentAt, keep, log, null)
            return Took(queued = false, kept = keep != null)
        }
        val read = when (sorted) {
            is Sorted.ByRecipe ->
                byRecipe(sorted, Events.rawApp(pkg, opened.title, opened.text, postedAt, opened.redacted, zone()), text = false, now = now)
            else -> Read(Events.app(newId(), pkg, opened.title, opened.text, postedAt, opened.redacted, zone()), null)
        }
        val event = read.event
        val body = box.wrap(Events.encode(event))
        // A last send noted further ahead than any wait was noted before the clock was set back: it holds nothing back,
        // and the minute starts again from this send.
        val lastSent = before?.sentAt?.takeIf { it - now <= AHEAD_MS }
        val send = if (ongoing && lastSent != null && now - lastSent < ONGOING_GAP_MS) {
            // Changed within a minute of its last send: it waits as the last look, and goes when the minute is over.
            ToSend(event.eventId, body, postedAt, dueAt = lastSent + ONGOING_GAP_MS, lastLook = true)
        } else {
            ToSend(event.eventId, body, postedAt)
        }
        // A notification that keeps changing is one alert shown many times: it is never counted as a transaction.
        val once = read.once.takeIf { !ongoing }
        val queued = db.look(pkg, key, digest, now, if (send.lastLook) send.dueAt else now, keep, read.line(line), send, once)
        return Took(queued, kept = keep != null)
    }

    /** Why a notification that is kept is not sent. */
    private fun notSent(decision: Decision, opened: Opened): Skip = when (val skip = decision.skip ?: Skip.NOT_APP) {
        Skip.NOT_APP -> if (opened.redacted) Skip.HIDDEN else Skip.NOT_APP
        else -> skip
    }

    /**
     * After something was kept: the daily tidy is booked ([bookTidy]), and what is past its days goes within the hour,
     * even when nothing is ever sent.
     */
    private suspend fun afterKeeping() {
        bookTidy()
        val last = lastTidy
        if (last != null && clock() - last <= TIDY_GAP_MS) return
        try {
            tidy()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            L.w(TAG) { "tidy failed: ${e.javaClass.simpleName}" }
        }
    }

    /**
     * Books the daily tidy, unless it was booked in this process and has not stopped since ([stopTidyWhenIdle]). A
     * booking that failed is tried again with the next thing kept. Always under the lock, also when it was booked: a
     * stop being made right now is waited for, and then this books the tidy again.
     */
    private fun bookTidy() {
        synchronized(booking) {
            if (!tidyBooked) {
                try {
                    kept()
                    tidyBooked = true
                } catch (e: Exception) {
                    L.w(TAG) { "booking the tidy failed: ${e.javaClass.simpleName}" }
                }
            }
        }
    }

    private fun wrapWords(o: Opened): String =
        box.wrapString(StoreJson.encodeToString(KeptWords.serializer(), KeptWords(o.title, o.text, o.chat)))

    /**
     * What a notification showed, as a keyed digest ([SecretBox.digest]): equal looks give equal digests on this phone,
     * and the words cannot be guessed back from it. For a notification that is not ongoing it also covers the time it
     * shows ([Opened.shownAt]): a new alert with the same words is taken, the same notification shown again is not. One
     * that keeps changing is compared by its words only.
     */
    private fun digest(o: Opened, ongoing: Boolean): String {
        val out = ByteArrayOutputStream()
        out.write(WORDS_TAG)
        fun put(s: String?) {
            if (s == null) {
                out.write(0)
                return
            }
            val bytes = s.toByteArray(Charsets.UTF_8)
            out.write(1)
            out.write(ByteBuffer.allocate(4).putInt(bytes.size).array())
            out.write(bytes)
        }
        put(o.title)
        put(o.text)
        out.write(if (o.redacted) 1 else 0)
        if (!ongoing) {
            val shown = o.shownAt
            if (shown == null) {
                out.write(0)
            } else {
                out.write(1)
                out.write(ByteBuffer.allocate(8).putLong(shown).array())
            }
        }
        return box.digest(out.toByteArray())
    }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    companion object {
        const val VIA_TEXT = "TEXT"
        const val VIA_APP = "APP"
        private const val TAG = "Intake"
        private const val DAY_MS = 24L * 60 * 60 * 1000
        private const val SEEN_DAYS = 2L
        private const val HANDED_DAYS = 7L
        private const val ONGOING_GAP_MS = 60_000L

        /**
         * No turn to send waits longer (send/Retry): a last send noted further ahead was noted before the phone's clock
         * was set back.
         */
        private const val AHEAD_MS = 60L * 60 * 1000
        private const val TIDY_GAP_MS = 60L * 60 * 1000
        private val WORDS_TAG = "words".toByteArray(Charsets.UTF_8)
    }
}
