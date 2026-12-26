package io.github.pickyrelay.notify

import io.github.pickyrelay.core.L
import io.github.pickyrelay.relay.Chooser
import io.github.pickyrelay.relay.Intake
import io.github.pickyrelay.relay.Opened
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.relay.Skip
import io.github.pickyrelay.security.BoxUnavailable
import io.github.pickyrelay.store.JsonFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/**
 * One notification as Android posted it, before anything in it is read.
 *
 * Only who posted it and how it behaves are here. Its words stay behind [open], which reads them from the
 * notification and is called only when the notification is sent or kept ([NotificationEngine]).
 *
 * @param pkg the app that posted it
 * @param key Android's key of the notification: an update of a notification comes again under the same key
 * @param postedAt when Android posted it (or last updated it), on the phone's clock
 * @param ongoing it keeps changing and cannot be swiped away: music, a download, directions
 * @param category the kind the app gave it (Notification.CATEGORY_MESSAGE and so on), or null
 * @param open reads the title and the words
 */
data class Posted(
    val pkg: String,
    val key: String?,
    val postedAt: Long,
    val ongoing: Boolean,
    val category: String?,
    val open: () -> Opened,
)

/**
 * Where reading app notifications got to (app-read.json): times only, never an app or a word.
 *
 * @param since 0 until reading starts, and again whenever app notifications were found off: the next start then takes
 *   nothing that is already showing, as texts never send what was in the inbox before. Otherwise the notifications
 *   posted up to this time were handled when they came (or on purpose not taken), and one posted later that is still
 *   showing when the reader connects again came while Android had the reader away. A look while the settings cannot
 *   be opened starts it too, with what comes after it held: the catch-up then decides with the settings.
 * @param held 0, or the time from which a notification may still wait to be taken: the earliest post of one whose
 *   hand-in failed for now (the phone's key store could not be used just now, so nothing of it was written), or just
 *   after [since] when the reader came back and could not look at all (the settings could not be opened, or Android
 *   could not be asked what is showing). [since] stays below it, so that a catch-up, or the reader that comes back,
 *   still takes such a notification while it is showing. Forgotten with [since].
 */
@Serializable
data class AppPosition(val since: Long = 0, val held: Long = 0)

/** What [NotificationEngine] did with one notification. */
enum class Taken {
    /**
     * Nothing new: app notifications are not read, this edition leaves the app alone, a notification that keeps
     * changing was listed already, [Intake] found the same look again, or, while nothing is kept, the newer look of one
     * that keeps changing took the place of its last look waiting to be sent (the sender is booked for that time
     * already).
     */
    NOTHING,

    /**
     * A line in the log only: the app is not chosen, or it is chosen but there is no server and nothing is kept. Its
     * words were not read.
     */
    LISTED,

    /**
     * Read and kept on the phone, and nothing new went on the list to send: the app is not chosen to be sent, there is
     * no server yet, or it took the place of a last look that already waits.
     */
    KEPT,

    /** Read, and something new went on the list to send (it is kept too, if keeping is on): the sender was woken. */
    TO_SEND,
}

/**
 * Decides what happens to each app notification and hands it to [Intake]. The order is fixed, so that the words are
 * read only when they are needed: are app notifications read at all, does this edition leave the app alone, is the app
 * chosen ([Chooser.forApp]); only a notification that is sent or kept is opened.
 *
 * A hand-in that fails for now ([BoxUnavailable]: the phone's key store cannot be used just now) wrote nothing of the
 * notification, so it is held ([AppPosition.held]): the place never moves past it, and a catch-up ([catchUp]) or the
 * reader that comes back ([onConnected]) takes it while it is still showing. A connect that cannot look (the settings
 * cannot be opened, or Android cannot be asked what is showing) holds all that came after the place in the same way.
 * Any other failure (words that cannot be read) holds nothing: that notification is left, and the others go on.
 *
 * The place itself may not open just now ([JsonFile] throws [BoxUnavailable] for a file it cannot read now, or it may
 * not be written). That is never taken for a new start: notifications are still handed in, and what would have been
 * noted in the place (reading started, or what is held) waits in memory ([Unnoted]) and goes on the place first, before
 * any other change to it, once it can be changed. A connect that cannot open it holds all that came after the place,
 * as one that cannot look.
 *
 * Nothing here needs Android: the reader ([NotificationReader]) turns what Android gives into [Posted], so a test can
 * run this with made-up notifications. Calls must not overlap (the reader makes them one at a time, in the order
 * Android gave the notifications), except [reading] and [holding], which may come at any time.
 *
 * @param position where reading got to ([AppPosition])
 * @param leftOut apps this edition never reads at all, not even to list them, by package and category: the Play
 *   edition's texting app. Asked only while app notifications are read, before the app's choice is looked at.
 */
class NotificationEngine(
    private val intake: Intake,
    private val position: JsonFile<AppPosition>,
    private val leftOut: (pkg: String, category: String?) -> Boolean = { _, _ -> false },
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /** Keys of ongoing notifications of apps not chosen that have their line in the log already, oldest first. */
    private val listedOngoing = LinkedHashSet<String>()

    /** Every change of the place, and of [unnoted] with it, one at a time: [reading] may come at any time. */
    private val placeLock = Mutex()

    /** What waits to be noted in the place ([Unnoted]); null while nothing does. Changed under [placeLock] only. */
    @Volatile
    private var unnoted: Unnoted? = null

    /**
     * A notification Android just posted, or one that came while the reader was away ([onConnected], [catchUp]).
     *
     * Throws [BoxUnavailable] when the phone's key store cannot be used just now: nothing of it was written, and it is
     * held. When it is the settings that cannot be opened, whether app notifications are read is not known either: a
     * place not started yet then starts just before this one, and the catch-up decides with the settings. Any other
     * failure is thrown as it is, and holds nothing. A place that cannot be read or written just now does not hold the
     * hand-in back: what it would note waits ([Unnoted]).
     */
    suspend fun onPosted(n: Posted): Taken {
        // When the place cannot be read or written just now, all that came after it is held, from just before this one.
        val unknown = Unnoted(holdAfter = n.postedAt - 1)
        val settings = try {
            intake.settings()
        } catch (e: BoxUnavailable) {
            hold(unknown) { it.heldWhileUnknown(n.postedAt - 1) }
            throw e
        }
        return try {
            handIn(settings, n)
        } catch (e: BoxUnavailable) {
            // Held, so that the place does not move past it while it waits to be taken. The settings said app
            // notifications are read: a place forgotten meanwhile, as they were turned off, stays forgotten.
            hold(unknown) { it.heldFrom(n.postedAt) }
            throw e
        }
    }

    /**
     * Android connected the reader at [at]; [showing] gives the notifications showing then. It is asked only when some
     * of them may be taken.
     *
     * The first time, and the first time since app notifications were off, nothing that is showing is taken: it was
     * there before reading started. Otherwise the ones posted while the reader was away, or held, are taken now, oldest
     * first ([replay]); the ones posted after [at] come to [onPosted] by themselves. [Intake] skips one whose words it
     * already took under the same key.
     *
     * Throws [BoxUnavailable] when the settings cannot be opened just now: then nothing is taken, and all that came
     * after the place is held. The very first time, reading starts then, and what comes from then on is held: the
     * catch-up decides with the settings. What [showing] throws when Android cannot be asked what is showing comes
     * through the same way: nothing is taken, and all that came after the place is held. So does a [BoxUnavailable]
     * when the place cannot be read just now: then that hold waits in memory ([Unnoted]) until it can be.
     */
    suspend fun onConnected(at: Long = clock(), showing: () -> List<Posted>): List<Taken> {
        // What came while away is not known while the reader cannot look: all of it is held. A place not started yet
        // starts now, and what comes from now on is held, so that it is not passed over once the reader can look.
        val unknown = Unnoted(holdAfter = at)
        val settings = try {
            intake.settings()
        } catch (e: BoxUnavailable) {
            hold(unknown) { if (it.since == 0L) it.heldWhileUnknown(at) else it.heldFrom(it.since + 1) }
            throw e
        }
        if (!Chooser.readsApps(settings)) {
            forget()
            return emptyList()
        }
        // Starts reading if it has not started, and notes where it had got to before.
        var from = 0L
        place(instead = unknown) { p ->
            from = p.since
            if (p.since == 0L) AppPosition(since = at) else p
        }
        if (from == 0L) {
            L.i(TAG) { "reading starts; what is showing is left as it is" }
            return emptyList()
        }
        val looked = try {
            showing()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Android could not be asked: what came while away is not known, so all of it is held, as when the
            // settings cannot be opened. Not when app notifications were turned off meanwhile.
            hold(unknown) { it.heldFrom(it.since + 1) }
            throw e
        }
        return replay(from, at, looked, "came while away")
    }

    /**
     * Another look at [at], which the reader makes while something is held ([holding]). The notifications showing then
     * ([showing]) that were posted after the place and up to [at] are taken as when the reader connects again
     * ([onConnected]), oldest first; the ones posted after [at] come to [onPosted] by themselves. It never starts
     * reading, as a first connect does: with nothing held, or no place, it asks for nothing. App notifications found
     * off forget the place, and what is held with it, as [reading] does.
     *
     * Throws [BoxUnavailable] when the settings or the place cannot be opened just now, and what [showing] throws when
     * Android cannot be asked what is showing: then nothing is taken, and the place and what is held stay as they were.
     */
    suspend fun catchUp(at: Long = clock(), showing: () -> List<Posted>): List<Taken> {
        if (!Chooser.readsApps(intake.settings())) {
            forget()
            return emptyList()
        }
        // What waits to be noted goes on the place first ([Unnoted]).
        val p = place { it }
        if (p.since == 0L || p.held == 0L) return emptyList()
        return replay(p.since, at, showing(), "looked at again")
    }

    /**
     * Whether a notification may wait to be taken ([AppPosition.held]): a hand-in failed for now, or a connect could
     * not look. Also while such a hold waits to be noted, as the place cannot be read or written just now ([Unnoted]).
     */
    fun holding(): Boolean = (unnoted?.holdAfter ?: 0L) != 0L || (position.value?.held ?: 0L) != 0L

    /** An ongoing notification went away: if it comes again, it gets a line again. */
    fun removed(key: String) {
        listedOngoing.remove(key)
    }

    /**
     * App notifications are read ([on]) or not, as the settings say now ([Chooser.readsApps]). Off forgets where reading
     * got to, and all that waits to be noted ([Unnoted]), so that starting again takes nothing that is showing then; it
     * is written without reading the place first, so it works also while the place cannot be read just now. On, and not
     * started yet, starts at [at]; when the place cannot be read or written just now, the start waits ([Unnoted]) and
     * this throws. Returns [on].
     */
    suspend fun reading(on: Boolean, at: Long = clock()): Boolean {
        if (on) start(at) else forget()
        return on
    }

    /** Starts reading at [at] if it has not started, as [reading] says. */
    private suspend fun start(at: Long) {
        place(instead = Unnoted(start = at)) { if (it.since == 0L) AppPosition(since = at) else it }
    }

    /** Forgets where reading got to, and all that waits to be noted, as [reading] says. */
    private suspend fun forget() {
        placeLock.withLock {
            unnoted = null
            position.reset()
        }
    }

    /** What [onPosted] does with the [settings], but for holding what fails for now. */
    private suspend fun handIn(settings: Settings, n: Posted): Taken {
        if (!Chooser.readsApps(settings)) {
            forget()
            return Taken.NOTHING
        }
        // A place that cannot be read or written just now does not hold the hand-in back: the start waits ([Unnoted]),
        // and the place is not moved for this one. A later look may find it again, and Intake skips the repeat.
        val placed = try {
            start(clock())
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            L.w(TAG) { "the place cannot be changed just now: ${e.javaClass.simpleName}" }
            false
        }
        // A hand-in that started is finished, even when the reader is stopped meanwhile: Intake notes the look at a
        // notification before it puts it on the list to send, so one stopped in between would later be skipped as a
        // repeat. The hand-in and the new place go together, as for texts.
        return withContext(NonCancellable) {
            val taken = take(settings, n)
            // Handled: a reader that comes back later does not take it again. Moved only after the hand-in, so one
            // that never got there (the app ended first) is taken when the reader comes back, if it is still showing.
            // Not moved for one that keeps changing: it may change many times a minute, and Intake skips a repeat.
            if (placed && !n.ongoing) place { it.handled(n.postedAt) }
            taken
        }
    }

    /**
     * Takes the notifications of [showing] posted after [from] and up to [at], oldest first, one at a time as [onPosted]
     * does. Afterwards the place is [at], kept below the earliest that failed for now again, which is what is held now.
     * [what] names the look in the log.
     */
    private suspend fun replay(from: Long, at: Long, showing: List<Posted>, what: String): List<Taken> {
        val missed = showing.filter { it.postedAt > from && it.postedAt <= at }.sortedBy { it.postedAt }
        var failed = 0L
        var failedForNow = 0
        val taken = missed.mapNotNull { n ->
            try {
                // The reader went away: the rest stays for the next time (the place is not moved past it).
                currentCoroutineContext().ensureActive()
                onPosted(n)
            } catch (e: CancellationException) {
                throw e
            } catch (e: BoxUnavailable) {
                // Held by onPosted. Oldest first: the first is the earliest.
                if (failed == 0L) failed = n.postedAt
                failedForNow++
                null
            } catch (e: Exception) {
                L.w(TAG) { "one of what is showing failed: ${e.javaClass.simpleName}" }
                null
            }
        }
        // If app notifications were turned off meanwhile, the place stays forgotten.
        place { it.replayed(at, failed) }
        if (missed.isNotEmpty()) {
            L.i(TAG) { "$what: ${missed.size}, to send: ${taken.count { it == Taken.TO_SEND }}, failed for now: $failedForNow" }
        }
        return taken
    }

    /**
     * Holds what [held] says may still wait to be taken ([heldFrom], [heldWhileUnknown]). When the place cannot be read
     * or written just now, [instead] waits in memory and goes on the place first once it can be changed ([Unnoted]): it
     * holds no less than [held] would. What failed for now is what the caller tells.
     */
    private suspend fun hold(instead: Unnoted, held: (AppPosition) -> AppPosition) {
        try {
            withContext(NonCancellable) { place(instead, held) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            L.w(TAG) { "what failed for now waits to be held: ${e.javaClass.simpleName}" }
        }
    }

    /**
     * Changes the place with [change], once what waits to be noted ([unnoted]) went on it, and returns the new place.
     * When the place cannot be read or written just now, nothing of it changes: [instead], if given, waits to be noted
     * too, and the failure is thrown.
     */
    private suspend fun place(instead: Unnoted? = null, change: (AppPosition) -> AppPosition): AppPosition =
        placeLock.withLock {
            val waiting = unnoted
            try {
                position.update { change(waiting?.on(it) ?: it) }.also { unnoted = null }
            } catch (e: Exception) {
                if (instead != null && e !is CancellationException) unnoted = waiting?.and(instead) ?: instead
                throw e
            }
        }

    private suspend fun take(settings: Settings, n: Posted): Taken {
        if (leftOut(n.pkg, n.category)) return Taken.NOTHING
        val decision = Chooser.forApp(settings, n.pkg)
        if (!decision.send && !decision.keep) {
            if (!firstLine(n)) return Taken.NOTHING
            try {
                // Why nothing is sent: the app is not chosen, or there is no server yet.
                intake.appNotChosen(n.pkg, n.postedAt, decision.skip ?: Skip.NOT_APP)
            } catch (e: Exception) {
                // Not listed after all: when it is taken again, it gets its line.
                n.key?.let { listedOngoing.remove(it) }
                throw e
            }
            return Taken.LISTED
        }
        val took = intake.appOpened(n.pkg, n.key, n.postedAt, n.ongoing, n.open(), decision)
        return when {
            took.queued -> Taken.TO_SEND
            took.kept -> Taken.KEPT
            else -> Taken.NOTHING
        }
    }

    /**
     * Whether a notification of an app that is not chosen gets a line in the log. One that keeps changing (a download,
     * music) gets one line, not one at every change, as [Intake] does for the ones it opens; it gets a line again once
     * it went away or stopped changing. Remembered in memory only, so after a restart of the app it may be listed once
     * more.
     */
    private fun firstLine(n: Posted): Boolean {
        val key = n.key ?: return true
        if (!n.ongoing) {
            listedOngoing.remove(key)
            return true
        }
        if (!listedOngoing.add(key)) return false
        if (listedOngoing.size > MAX_LISTED_ONGOING) listedOngoing.remove(listedOngoing.first())
        return true
    }

    private companion object {
        const val TAG = "NotificationEngine"
        const val MAX_LISTED_ONGOING = 200
    }
}

/** One posted at [at] was handled: the place moves on to it if it is later, but stays below what is held. */
private fun AppPosition.handled(at: Long): AppPosition {
    if (since == 0L) return this
    val to = if (held != 0L) minOf(at, held - 1) else at
    return if (to > since) copy(since = to) else this
}

/** What was posted from [from] on may wait to be taken: it is held, and the place stays below it. Not while off. */
private fun AppPosition.heldFrom(from: Long): AppPosition {
    if (since == 0L) return this
    val h = if (held == 0L) from else minOf(held, from)
    return AppPosition(since = minOf(since, h - 1), held = h)
}

/**
 * What was posted after [after] may wait to be taken, while it is not known whether app notifications are read (the
 * settings cannot be opened just now): as [heldFrom], but a place not started yet starts at [after], so that what comes
 * from then on is held too, and not passed over once the settings open. The catch-up then decides with the settings:
 * app notifications off forget it all, on take only what came after that start, never what was showing before it.
 */
private fun AppPosition.heldWhileUnknown(after: Long): AppPosition =
    if (since == 0L) AppPosition(since = after, held = after + 1) else heldFrom(after + 1)

/**
 * A replay looked at what was posted up to [at]: the place moves to [at], kept below [failed], the earliest that failed
 * for now again (0: none), which is all that is held now. A place forgotten meanwhile stays forgotten.
 */
private fun AppPosition.replayed(at: Long, failed: Long): AppPosition = when {
    since == 0L -> this
    failed != 0L -> AppPosition(since = minOf(at, failed - 1), held = failed)
    else -> AppPosition(since = at)
}

/**
 * What waits to be noted in the place ([AppPosition]) because its file could not be read or written just now: kept in
 * memory by [NotificationEngine], and put on the place first, before any other change to it, once it can be changed.
 * Each part keeps the earliest time, so it stays this small however often a change fails. It never holds less than the
 * changes that failed would have; at worst it holds more, which costs one more look, as [Intake] skips what it took.
 *
 * @param start reading was on at this time: a place not started yet starts here (0: no start waits)
 * @param holdAfter a look at this time could not be noted: all that came after the place is held, as when the reader
 *   comes back and cannot look, and all that came after this time if the place is past it; a place not started yet
 *   starts here, and what came after is held (0: no hold waits)
 */
private class Unnoted(val start: Long = 0, val holdAfter: Long = 0) {
    /** This and [later] together. */
    fun and(later: Unnoted): Unnoted = Unnoted(earliest(start, later.start), earliest(holdAfter, later.holdAfter))

    /** [p] with this put on it. */
    fun on(p: AppPosition): AppPosition {
        val from = earliest(start, holdAfter)
        val started = if (p.since == 0L && from != 0L) AppPosition(since = from) else p
        return if (holdAfter != 0L) started.heldFrom(minOf(started.since, holdAfter) + 1) else started
    }
}

/** The earlier of two times, where 0 is none. */
private fun earliest(a: Long, b: Long): Long = if (a == 0L || (b != 0L && b < a)) b else a
