package io.github.pickyrelay.sms

import io.github.pickyrelay.relay.Chooser
import io.github.pickyrelay.relay.Settings

/** A new received text that one look at the message store found. */
sealed interface NewText {
    val id: Long
    val mms: Boolean

    /** The sender as the phone wrote it; null when it wrote none. */
    val sender: String?
    val receivedAt: Long

    /** From a chosen sender: its words were read. */
    data class Opened(
        override val id: Long,
        override val mms: Boolean,
        override val sender: String?,
        val body: String,
        override val receivedAt: Long,
    ) : NewText

    /** From a chosen sender while no server is set: there is nowhere to send it, so its words were not opened. */
    data class NoServer(
        override val id: Long,
        override val mms: Boolean,
        override val sender: String?,
        override val receivedAt: Long,
    ) : NewText

    /** From a sender that was not chosen: only who sent it and when were read, never its words. */
    data class NotChosen(
        override val id: Long,
        override val mms: Boolean,
        override val sender: String?,
        override val receivedAt: Long,
    ) : NewText
}

/**
 * What one look at the message store found.
 *
 * @param position where the next look starts
 * @param texts the new texts, oldest first
 * @param sawChosen a chosen sender's text was found: a new row, ready or still being written, or one on the pending list
 *   that is ready now. [SyncWait] counts only these. One that still waits since an earlier look is not counted: it is
 *   not the text a wake-up looks for, and a chosen sender's notice may wait days for its download.
 * @param waitingFresh an MMS first seen less than a minute ago is still being written, and its sender is chosen or not
 *   written yet: worth looking again in a moment. A notice that waits only to be listed is not.
 * @param more a limit was reached, so more new texts wait in the store
 * @param old how many texts were passed over as history: received before reading started, or well before the newest
 *   text the place already moved past (see [TextReader]); for the app's log only (core/L)
 */
data class ReadRound(
    val position: TextPosition,
    val texts: List<NewText>,
    val sawChosen: Boolean,
    val waitingFresh: Boolean,
    val more: Boolean,
    val old: Int,
)

/**
 * The message store gave no answer to a question for the words of a chosen text: no cursor, or the permission was
 * taken away between two questions. The look ends before anything is handed in or the place moves, and the next look
 * asks again, so that no answer is never taken for a text without words.
 */
class StoreUnanswered(question: String) : Exception("no answer: $question")

/**
 * Takes the new received texts out of the phone's message store, opening the words only for chosen senders
 * ([Chooser.textChosen]), and only while a server is set: words are opened to be sent, and a text is never kept here
 * (it stays in the phone's inbox).
 *  1. SMS: the heads (sender, time) are read first, then only the bodies of the rows whose sender was chosen.
 *  2. MMS: the inbox heads are read, then the sender of each one; its text parts are opened only for a chosen sender.
 *     While the sender or the content is not written yet, the MMS stays on the pending list and is looked at again on
 *     every wake-up. Its words are never opened before its sender is known. With no server a chosen sender's MMS does
 *     not wait for its content, as its words are not needed. An MMS whose sender is never written leaves the list after
 *     a day and is then handed on as a text without a sender, as an SMS without one is. A notice (an MMS not downloaded
 *     yet) whose words are not wanted, as its sender is not chosen or no server is set, waits on the list unlisted:
 *     the messaging app usually writes the download as a new row and deletes the notice, and the download is listed
 *     then. A notice that leaves the list never downloaded gets its line as it leaves. So one MMS gets one line. A
 *     chosen sender's MMS, while a server is set, waits a week for its content, not a day
 *     ([MmsPendingRules.CHOSEN_MAX_AGE_MS]): a phone that is roaming or has its mobile data off may download it only
 *     days after its notice came, and a download into the notice's own row is written in steps. One that leaves the
 *     list without its content gets no line.
 * Only received texts are looked at: sent ones are not read at all, not even their heads. Texts of senders that were
 * not chosen are returned too, with the sender and the time only, so that the log can list them.
 *
 * New texts are found by their id (above the place, see [readFrom]), not by their time. Ids can mislead, though: a
 * backup restored into the store, rows a phone's privacy controls hid for a while, or a place trusted down to 0 after
 * every text was deleted can put old texts above the place, also texts handed in before, whose marks in the database
 * are tidied away after a week. So the time is a guard: a new row received more than [START_SLACK_MS] before reading
 * started ([TextPosition.startedAt]), or before the newest text the place already moved past ([TextPosition.newestAt]),
 * is passed over. It is not listed or sent, its words are never opened (nor an MMS's sender read), and the place still
 * moves past it. An MMS on the pending list waits on purpose: only the start holds it back when it is handed in. So it
 * is for a new MMS row received within [START_SLACK_MS] of the time of one waiting, as the download of a notice may
 * keep the notice's time ([readNew]): the time that one was received ([PendingMms.receivedAt]), or the first sight of
 * it while the store gave no time. A text whose time is not known (0 or below) is not held back, and keeps the time the
 * store gave. The guards go down only for a new text under a clock that went back ([Guards]).
 *
 * When the store gives no answer for the words of a chosen text, [readNew] throws [StoreUnanswered].
 */
class TextReader(private val store: SmsStore) {

    fun readNew(pos: TextPosition, settings: Settings, now: Long): ReadRound {
        // The settings of this look decide whether there is anywhere to send words to.
        val hasServer = settings.destination != null

        val smsFrom = readFrom(pos.lastSmsId, store.maxSmsId())
        val heads = store.smsHeadsAfter(smsFrom, SMS_LIMIT)
        val mmsFrom = readFrom(pos.lastMmsId, store.maxMmsId())
        val newMms = store.mmsHeadsAfter(mmsFrom, MMS_LIMIT)
        val smsFull = heads.size >= SMS_LIMIT
        val mmsFull = newMms.size >= MMS_LIMIT

        val guards = Guards.after(pos, heads.map { it.date } + newMms.map { it.receivedAt }, now)
        val notBefore = guards.newRows
        // The download of an MMS that waits on the list may come as a new row that keeps the time of its notice (some
        // messaging apps write it so), after the texts read since moved the newest time on: a chosen sender's notice
        // may wait days for its download. A new MMS row received within START_SLACK_MS of the time of one waiting may
        // be that download: like the one waiting, only the start holds it back. The time of one waiting is when it was
        // received, also for a notice first seen hours after it came, or its first sight while the store gave no time.
        // Any other new MMS row keeps the guard of every new row, also while something waits, so that a restored MMS
        // is not sent again.
        val waitingTimes = pos.pendingMms.map { if (it.receivedAt > 0) it.receivedAt else it.firstSeenAt }
        fun mmsNotBefore(at: Long): Long =
            if (waitingTimes.any { at in it - START_SLACK_MS..it + START_SLACK_MS }) guards.pending else notBefore

        val (oldHeads, newHeads) = heads.partition { cameBefore(it.date, notBefore) }
        val (chosenHeads, otherHeads) = newHeads.partition { Chooser.textChosen(settings, it.address.orEmpty()) }

        val newIds = newMms.mapTo(HashSet()) { it.id }
        // No answer for the waiting MMS is never taken for rows that are gone: they would leave the list unseen.
        val again = store.mmsHeadsByIds(pos.pendingMms.map { it.id }.filterNot { it in newIds }) ?: throw StoreUnanswered("mms heads")

        val sms = chosenSms(chosenHeads, hasServer) +
            otherHeads.map { NewText.NotChosen(it.id, mms = false, sender = it.address.blankToNull(), receivedAt = it.date) }

        val waiting = mutableSetOf<Long>()
        val listOnly = mutableSetOf<Long>()
        val waitingChosen = mutableSetOf<Long>()
        val noSender = mutableListOf<MmsHead>()
        val notices = mutableListOf<NewText>()
        val mms = mutableListOf<NewText>()
        var sawChosenMms = false
        var old = oldHeads.size
        for ((h, mmsGuard) in newMms.map { it to mmsNotBefore(it.receivedAt) } + again.map { it to guards.pending }) {
            when (val r = inspect(h, settings, hasServer, mmsGuard)) {
                is Inspect.Ready -> {
                    mms += r.text
                    if (r.text !is NewText.NotChosen) sawChosenMms = true
                }
                Inspect.WaitChosen -> {
                    waiting += h.id
                    // It waits up to a week: a notice for its download, which may come days later, and that download
                    // while it is written in steps into the notice's own row (no longer marked as a notice).
                    waitingChosen += h.id
                    // Counted as a chosen text seen only as a new row: one that waits since an earlier look is not the
                    // text a wake-up looks for, and a notice may wait days.
                    if (h.id in newIds) sawChosenMms = true
                }
                Inspect.WaitSender -> {
                    waiting += h.id
                    noSender += h
                }
                // Never counted as a chosen text seen: nothing of it is sent.
                is Inspect.WaitNotice -> {
                    waiting += h.id
                    listOnly += h.id
                    notices += r.line
                }
                // Not waited for: one on the pending list leaves it.
                Inspect.Old -> old++
                Inspect.Skip -> Unit
            }
        }
        val pending = nextPendingMms(
            pos.pendingMms,
            waiting,
            emptySet(),
            now,
            listOnly = listOnly,
            waitingChosen = waitingChosen,
            receivedTimes = (newMms + again).associate { it.id to it.receivedAt },
        )
        val stays = pending.mapTo(HashSet()) { it.id }
        // One still waiting for its sender that leaves the list (after a day, or early when the list is full) is handed
        // on without a sender rather than dropped without a line in the log.
        for (h in noSender) if (h.id !in stays) mms += withoutSender(h, settings, hasServer)
        // A notice that leaves the list still a notice was never downloaded: it gets its line now. One whose row is
        // gone was replaced by its download, listed under its own id, and leaves without a line. A chosen sender's
        // MMS whose content never came (after a week, or early when the list is full) leaves without a line for now:
        // no line yet says that a chosen text's content never came.
        for (line in notices) if (line.id !in stays) mms += line

        return ReadRound(
            position = pos.copy(
                startedAt = guards.startedAt,
                newestAt = newestAfter(guards.newestAt, heads, smsFull, newMms, mmsFull, now),
                lastSmsId = heads.maxOfOrNull { it.id } ?: smsFrom,
                lastMmsId = newMms.maxOfOrNull { it.id } ?: mmsFrom,
                pendingMms = pending,
            ),
            texts = (sms + mms).sortedBy { it.receivedAt },
            sawChosen = chosenHeads.isNotEmpty() || sawChosenMms,
            waitingFresh = pending.any { it.id !in listOnly && now - it.firstSeenAt < MmsPendingRules.FRESH_MS },
            more = smsFull || mmsFull,
            old = old,
        )
    }

    /** Whether a text received at [at] came before [notBefore]. A time that is not known (0 or below) never did. */
    private fun cameBefore(at: Long, notBefore: Long): Boolean = at > 0 && at < notBefore

    /**
     * Where reading goes on from: after [place], or after [newest] (the largest id in the store now) when that is
     * lower. It is lower when the newest texts were deleted, and the store may then give the next text the id of a
     * deleted one again (SQLite gives a new row the largest id in the table plus one, unless the table uses
     * AUTOINCREMENT): reading on from [place] would skip it. The rows above [newest] are gone, so what was read before
     * is not read again. Zero is an empty store, every text deleted: reading starts again from the first new text.
     * Null tells nothing (the store could not be asked), so the place stays.
     */
    private fun readFrom(place: Long, newest: Long?): Long = if (newest != null && newest < place) newest else place

    /**
     * The times that tell texts the place already moved past from new ones, as one look uses them
     * ([TextPosition.startedAt], [TextPosition.newestAt]).
     */
    private class Guards(val startedAt: Long, val newestAt: Long) {
        /** A new row above the place received before this is history come back. */
        val newRows: Long = maxOf(startedAt, newestAt) - START_SLACK_MS

        /** A row on the pending list waits on purpose: only the start holds it back. */
        val pending: Long = startedAt - START_SLACK_MS

        companion object {
            /**
             * The guards after this look's new rows ([dates]: when each was received; the pending list is not among
             * them). They go down only when a new row shows that the phone's clock went back: dated before the guard,
             * but within [START_SLACK_MS] of this look's own clock, as a text written just now under that clock is.
             * Then both go down to the earliest such row, so that it and the texts after it are read. A look without
             * such a row leaves them as they are, whatever its own clock says: a phone that starts with its clock far
             * back (before it has the network's time) lowers nothing, and neither does a restored text from long
             * before.
             */
            fun after(pos: TextPosition, dates: List<Long>, now: Long): Guards {
                val was = Guards(pos.startedAt, pos.newestAt)
                val back = dates
                    .filter { it > 0 && it < was.newRows && it >= now - START_SLACK_MS && it <= now + START_SLACK_MS }
                    .minOrNull() ?: return was
                return Guards(minOf(pos.startedAt, back), minOf(pos.newestAt, back))
            }
        }
    }

    /**
     * The newest time the place moved past after this look: the latest of the new rows read, but never above this
     * look's own clock. When a limit cut a table short, never above the newest row read from it either: the rows still
     * waiting there may be older than the newest one of the other table, and are no history.
     */
    private fun newestAfter(
        was: Long,
        sms: List<SmsHead>,
        smsFull: Boolean,
        mms: List<MmsHead>,
        mmsFull: Boolean,
        now: Long,
    ): Long {
        val smsTop = sms.maxOfOrNull { it.date } ?: 0L
        val mmsTop = mms.maxOfOrNull { it.receivedAt } ?: 0L
        var top = minOf(now, maxOf(smsTop, mmsTop))
        if (smsFull) top = minOf(top, smsTop)
        if (mmsFull) top = minOf(top, mmsTop)
        return maxOf(was, top)
    }

    /** Chosen senders' SMS: their bodies are asked for in one question, and only when there is a server to send to. */
    private fun chosenSms(heads: List<SmsHead>, hasServer: Boolean): List<NewText> {
        if (!hasServer) {
            return heads.map { NewText.NoServer(it.id, mms = false, sender = it.address.blankToNull(), receivedAt = it.date) }
        }
        if (heads.isEmpty()) return emptyList()
        // No answer is not "no words": the look ends here, and the next one asks again.
        val bodies = store.smsBodies(heads.map { it.id }) ?: throw StoreUnanswered("sms bodies")
        // A row deleted between the two questions has no body left: there is nothing to send.
        return heads.mapNotNull { h ->
            bodies[h.id]?.let { NewText.Opened(h.id, mms = false, sender = h.address.blankToNull(), body = it, receivedAt = h.date) }
        }
    }

    private sealed interface Inspect {
        class Ready(val text: NewText) : Inspect

        /**
         * A chosen sender's MMS whose content is not fully written yet, a notice not downloaded yet among them. It waits
         * up to a week ([MmsPendingRules.CHOSEN_MAX_AGE_MS]).
         */
        data object WaitChosen : Inspect

        /** The sender is not written yet, so whether it is chosen is not known: the words stay closed. */
        data object WaitSender : Inspect

        /**
         * A notice whose words are not wanted: its sender is not chosen, or no server is set. It waits unlisted for its
         * download; [line] is written only if it leaves the list still a notice.
         */
        class WaitNotice(val line: NewText) : Inspect

        /**
         * Received before reading started, or well before the newest text read: passed over, its sender and words
         * unread.
         */
        data object Old : Inspect

        /** Not in the inbox (moved or not received): not looked at further. */
        data object Skip : Inspect
    }

    private fun inspect(h: MmsHead, settings: Settings, hasServer: Boolean, notBefore: Long): Inspect {
        if (h.msgBox != MMS_BOX_INBOX) return Inspect.Skip
        val at = h.receivedAt
        if (cameBefore(at, notBefore)) return Inspect.Old
        val sender = store.mmsSender(h.id)
        if (sender.isNullOrBlank()) return Inspect.WaitSender
        val chosen = Chooser.textChosen(settings, sender)
        if (h.messageType == MMS_TYPE_NOTIFICATION_IND && !(chosen && hasServer)) {
            // Its content is not needed, but it is not listed yet: the messaging app usually writes the download as a
            // new row and deletes the notice, and that row is listed then. Listing the notice too would list one MMS
            // twice.
            val line = if (chosen) {
                NewText.NoServer(h.id, mms = true, sender = sender, receivedAt = at)
            } else {
                NewText.NotChosen(h.id, mms = true, sender = sender, receivedAt = at)
            }
            return Inspect.WaitNotice(line)
        }
        // Another sender's MMS is listed as soon as its sender is known: its content is not needed for that.
        if (!chosen) return Inspect.Ready(NewText.NotChosen(h.id, mms = true, sender = sender, receivedAt = at))
        // Nor is a chosen sender's content needed while there is no server.
        if (!hasServer) return Inspect.Ready(NewText.NoServer(h.id, mms = true, sender = sender, receivedAt = at))
        if (h.messageType == MMS_TYPE_NOTIFICATION_IND) return Inspect.WaitChosen
        val texts = mmsTexts(h.id)
        if (texts.partCount == 0) return Inspect.WaitChosen
        return Inspect.Ready(NewText.Opened(h.id, mms = true, sender = sender, body = texts.text, receivedAt = at))
    }

    /**
     * An MMS whose sender was never written. Like an SMS without a sender, it is chosen only when texts come from every
     * sender (Mode.ALL), and its words, as far as they were written, are opened only when there is a server.
     */
    private fun withoutSender(h: MmsHead, settings: Settings, hasServer: Boolean): NewText {
        val at = h.receivedAt
        return when {
            !Chooser.textChosen(settings, "") -> NewText.NotChosen(h.id, mms = true, sender = null, receivedAt = at)
            !hasServer -> NewText.NoServer(h.id, mms = true, sender = null, receivedAt = at)
            else -> NewText.Opened(h.id, mms = true, sender = null, body = mmsTexts(h.id).text, receivedAt = at)
        }
    }

    /**
     * The text parts of an MMS. No answer is not "no parts yet" (the MMS would wait for nothing) nor "no words" (it
     * would go without them): the look ends here, and the next one asks again.
     */
    private fun mmsTexts(id: Long): MmsTexts = store.mmsTexts(id) ?: throw StoreUnanswered("mms texts")

    /** A sender the phone left blank is no sender. */
    private fun String?.blankToNull(): String? = this?.takeIf { it.isNotBlank() }

    /** When an MMS was received: the store keeps it in seconds. */
    private val MmsHead.receivedAt: Long get() = dateSec * 1000

    companion object {
        /** Most SMS rows in one look; more are read by the next look. */
        const val SMS_LIMIT = 200

        /** Most new MMS rows in one look (the pending ones come on top). */
        const val MMS_LIMIT = 100

        /**
         * How long before reading started, or before the newest text read, a text may have been received and still be
         * read: the phone's clock may have been set back a little since, and a messaging app may write a text late.
         */
        const val START_SLACK_MS = 60L * 60 * 1000
    }
}
