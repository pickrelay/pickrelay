package io.github.pickyrelay.sms

import io.github.pickyrelay.core.L
import io.github.pickyrelay.relay.Intake
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.TextHandIn
import io.github.pickyrelay.store.JsonFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/**
 * Where reading texts got to (text-read.json): when reading started, the newest text read, the last received SMS and
 * MMS ids looked at, and the MMS that were still being written ([PendingMms]). Only ids and times, never a sender or
 * words.
 *
 * [startedAt] and [newestAt] go down only when a new text shows that the phone's clock went back: a new row above the
 * place dated more than an hour before the later of the two, but within an hour of the look's own clock. Then both go
 * down to that text's time, so that it and the texts after it are read. A look under a clock that is wrong for a while
 * (a phone that starts before it has the network's time) changes neither, unless such a text comes ([TextReader]).
 *
 * @param started false until the first look with texts on, and again after texts were turned off: the next look then
 *   starts from the newest text, so the texts already in the inbox are never sent
 * @param startedAt when reading started, by the clock of the look that started it: a text received more than an hour
 *   before it is never handed in, whatever its id ([TextReader]). 0 until reading starts; a place saved by an older
 *   build has 0 too, and the next look gives it its own time.
 * @param newestAt the newest receive time the place has moved past, never above the clock of the look that read it: a
 *   new row above the place received more than an hour before it is a text read before, come back (a restore, rows a
 *   phone hid for a while), and is passed over too. 0 until a text with a time is read; 0 is not written to the file.
 */
@Serializable
data class TextPosition(
    val started: Boolean = false,
    val startedAt: Long = 0,
    val newestAt: Long = 0,
    val lastSmsId: Long = 0,
    val lastMmsId: Long = 0,
    val pendingMms: List<PendingMms> = emptyList(),
)

/**
 * One look for new texts. What [TextReader] found goes to [Intake] in one hand-in: a chosen sender's text goes on the
 * list to send when a server is set (only then were its words opened); without a server it is only listed in the log,
 * as another sender's text always is. Then the new place is saved. A text received well before reading started, or well
 * before the newest text the place already moved past, is passed over, whatever its id ([TextPosition.startedAt],
 * [TextPosition.newestAt]): it is not listed either, and the app's log (core/L) gets only how many.
 *
 * When the message store gives no answer for the words of a chosen text, the look throws [StoreUnanswered] before
 * anything is handed in: the place stays, and [TextSyncWorker] tries again.
 *
 * It does not touch the phone's message store or permissions itself: the store, the permission check and the clock come
 * from outside, so a test can run it with a fake [SmsStore] (the [Intake] and the place file still want Robolectric).
 * Calls must not overlap; [TextSyncWorker] runs them one at a time.
 *
 * @param canRead whether the text permissions are granted; asked at every look, as they can be taken away any time
 */
class TextSync(
    private val store: SmsStore,
    private val intake: Intake,
    private val position: JsonFile<TextPosition>,
    private val canRead: () -> Boolean,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val reader = TextReader(store)

    /**
     * What one look did.
     *
     * @param looked texts are on and can be read; when false nothing was read, and there is nothing to watch
     * @param sawChosen see [ReadRound.sawChosen]
     * @param waitingFresh see [ReadRound.waitingFresh]
     * @param more see [ReadRound.more]
     */
    data class Round(
        val looked: Boolean,
        val sawChosen: Boolean = false,
        val waitingFresh: Boolean = false,
        val more: Boolean = false,
    )

    suspend fun once(): Round {
        val settings = intake.settings()
        if (settings.texts.mode == Mode.OFF) {
            // Nothing is read or listed. Forgetting the place is how "texts were off" is remembered: once they are on
            // again, reading starts from the newest text instead of sending what came while they were off.
            forget()
            return Round(looked = false)
        }
        // Nothing can be read. The place is kept, so what comes meanwhile is read once the permission is back.
        if (!canRead()) return Round(looked = false)

        val now = clock()
        // A place saved by an older build has no start time: it takes the time of this look, and keeps it.
        val from = position.update { if (it.started && it.startedAt <= 0) it.copy(startedAt = now) else it }
        if (!from.started) return start(now)

        val round = io { reader.readNew(from, settings, now) }
        // The texts are handed in and the new place is saved together: a look stopped in between (a newer wake-up
        // replaces the work) still saves the place. If the app dies or the hand-in fails before the place is saved, the
        // next look finds the same texts again, and Intake skips each one it took before (same kind, id and time):
        // none is listed or sent twice, and none is lost.
        withContext(NonCancellable) {
            if (round.texts.isNotEmpty()) intake.texts(round.texts.map { it.handIn() })
            // If texts were turned off meanwhile, the place stays forgotten.
            position.update { if (it.started) round.position else it }
        }
        if (round.old > 0) L.i(TAG) { "passed over old texts=${round.old}" }
        if (round.texts.isNotEmpty()) L.i(TAG) { "texts=${round.texts.size} opened=${round.texts.count { it is NewText.Opened }}" }
        return Round(looked = true, sawChosen = round.sawChosen, waitingFresh = round.waitingFresh, more = round.more)
    }

    /**
     * Forgets where reading got to: the next look with texts on starts from the newest text. The place is forgotten
     * without reading it first ([JsonFile.reset]), so this works also while its file cannot be read just now.
     */
    suspend fun forget() {
        position.reset()
    }

    /**
     * The first look, or the first since texts were off: reading starts after the newest text, so the texts already in
     * the inbox are never sent (older texts are a separate question the screens ask), and its time [now] is noted, so
     * that no old text is sent later under a new id either. While the store cannot tell its newest SMS or MMS, reading
     * does not start, as a start too far back would send the inbox's history: a later look tries again.
     */
    private suspend fun start(now: Long): Round {
        val (sms, mms) = io { store.maxSmsId() to store.maxMmsId() }
        if (sms == null || mms == null) {
            L.i(TAG) { "the newest text is not known yet" }
            return Round(looked = true)
        }
        val newest = TextPosition(started = true, startedAt = now, lastSmsId = sms, lastMmsId = mms)
        position.update { if (it.started) it else newest }
        L.i(TAG) { "reading starts at the newest text" }
        return Round(looked = true)
    }

    /** What [Intake] is given: the words only when they were opened. */
    private fun NewText.handIn(): TextHandIn = when (this) {
        is NewText.Opened -> TextHandIn(mms = mms, id = id, from = sender, receivedAt = receivedAt, chosen = true, body = body)
        is NewText.NoServer -> TextHandIn(mms = mms, id = id, from = sender, receivedAt = receivedAt, chosen = true, body = null)
        is NewText.NotChosen -> TextHandIn(mms = mms, id = id, from = sender, receivedAt = receivedAt, chosen = false, body = null)
    }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    private companion object {
        const val TAG = "TextSync"
    }
}
