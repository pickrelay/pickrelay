package io.github.pickyrelay.sms

import kotlinx.serialization.Serializable

/**
 * Rules for the pending list: MMS that are **not fully written yet**, kept so they can be read again later.
 *
 * An MMS notice comes first; the messaging app then downloads the content and writes it in steps (row, address, text),
 * in the notice's own row or, as AOSP-line apps and Android's MMS service do, in a new row, deleting the notice. If it
 * is read mid-write and the "read up to" id moves past it, the completed MMS is never read again and the message is
 * missed. So the id still moves on, but a half-written MMS is noted here and read again on every wake-up. Only
 * received MMS belong here: one whose sender is not written yet, a chosen sender's whose content is not, and a notice
 * whose words are not wanted (its sender is not chosen, or no server is set). That notice waits unlisted, so that one
 * MMS gets one line: its download is listed, or the notice itself when it leaves the list never downloaded. Each one
 * waits a day at most, but a chosen sender's MMS that waits for its content while a server is set waits a week: a phone
 * that is roaming or has its mobile data off may download an MMS only days after its notice came. Pure rules, no
 * Android dependency.
 */
@Serializable
data class PendingMms(
    val id: Long,
    /** When it was first seen — decides when it leaves the list. */
    val firstSeenAt: Long,
    val failures: Int = 0,
    /**
     * When it was received, as its row says (the MMS date), or 0 while the store gives no time; 0 is not written to the
     * file. A download written as a new row may keep the notice's time, so a new row received about then may be the
     * download of this one ([TextReader]).
     */
    val receivedAt: Long = 0,
)

/** Values from the phone's message store (Telephony.Mms / Telephony.Sms), copied so the pure rules need no Android. */
const val MMS_BOX_INBOX = 1
/** m_type 130 = notice only (M-Notification.ind): the messaging app has not downloaded the content yet. */
const val MMS_TYPE_NOTIFICATION_IND = 130
const val SMS_TYPE_INBOX = 1

object MmsPendingRules {
    /** Stop waiting for an MMS that is still not fully written after this long (but see [CHOSEN_MAX_AGE_MS]). */
    const val MAX_AGE_MS = 24L * 60 * 60 * 1000

    /**
     * Stop waiting for the content of a chosen sender's MMS (with a server set) after this long: about as long as an
     * MMS centre usually keeps an MMS to be downloaded. A phone that is roaming or has its mobile data off may download
     * it only days after its notice came, and it must still be read then, also while a download into the notice's own
     * row is written in steps (the row may say it is downloaded before its parts are written). One that leaves the list
     * without its content leaves without a line in the log.
     */
    const val CHOSEN_MAX_AGE_MS = 7 * MAX_AGE_MS

    /**
     * Maximum list size. On overflow the ones only to be listed leave first (a notice whose words are not wanted: it
     * gets its line as it leaves), then the lowest ids.
     */
    const val MAX_COUNT = 100

    /** While waiting for an MMS first seen within this time, the current wake-up waits a bit and looks again. */
    const val FRESH_MS = 60L * 1000
}

/**
 * Pending list after a check: keeps first-seen times, and the time each was received once its row gives one; drops ids
 * now complete or deleted, and those that waited a day, or a week for the ones in [waitingChosen]. Over the cap, the
 * ids in [listOnly] leave first, then the lowest ids.
 *
 * @param listOnly notices whose words are not wanted: nothing of them is sent, so they are the cheapest to let go
 * @param waitingChosen chosen senders' MMS that wait for their content, with a server set: a notice not downloaded yet,
 *   or a download not fully written. They wait up to [MmsPendingRules.CHOSEN_MAX_AGE_MS]
 * @param receivedTimes when each row was received, as the store gives it now (0 or below: no time). A time already
 *   noted is kept.
 */
fun nextPendingMms(
    prev: List<PendingMms>,
    waiting: Set<Long>,
    failed: Set<Long>,
    now: Long,
    listOnly: Set<Long> = emptySet(),
    waitingChosen: Set<Long> = emptySet(),
    receivedTimes: Map<Long, Long> = emptyMap(),
): List<PendingMms> {
    val before = prev.associateBy { it.id }
    val kept = (waiting + failed)
        .map { id ->
            val old = before[id]
            PendingMms(
                id = id,
                firstSeenAt = old?.firstSeenAt ?: now,
                failures = (old?.failures ?: 0) + (if (id in failed) 1 else 0),
                receivedAt = old?.receivedAt?.takeIf { it > 0 } ?: receivedTimes[id]?.takeIf { it > 0 } ?: 0L,
            )
        }
        .filter {
            val maxAge = if (it.id in waitingChosen) MmsPendingRules.CHOSEN_MAX_AGE_MS else MmsPendingRules.MAX_AGE_MS
            now - it.firstSeenAt < maxAge
        }
    val over = kept.size - MmsPendingRules.MAX_COUNT
    val capped = if (over <= 0) kept else kept.sortedWith(compareBy({ it.id !in listOnly }, { it.id })).drop(over)
    return capped.sortedBy { it.id }
}
