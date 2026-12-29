package io.github.pickyrelay.sms

/**
 * After one message check, whether to wait a moment and look again. Pure rules; **only rows from picked senders count**
 * (foundAny = saw such a row: a new one, or one on the pending list that is ready now, as [ReadRound.sawChosen] says;
 * waitingFresh = waiting for a recent MMS whose sender is picked or not known yet):
 *  - while such a recent MMS is still being written, look again, up to [MAX_ROUNDS] checks in total.
 *  - woken by the receiver, but no row from a picked sender is visible yet: the messaging app may not have written it
 *    to the store yet, so look a few more times. (A row from another sender appearing first does not end the wait, nor
 *    does a picked sender's row still waiting since an earlier look: a notice may wait days for its download.)
 */
object SyncWait {
    /** Most checks in one wake-up — every 3 s, about 45 s in all. Well within one worker run's limit (10 min). */
    const val MAX_ROUNDS = 15
    const val STEP_MS = 3_000L

    /** Extra checks when woken by the receiver but no picked sender's row is visible (3 s apart, about 9 s). */
    const val RECEIVER_EMPTY_RECHECKS = 3

    /**
     * Whether to look again after check [round] (counted from 0). foundAny = a picked sender's row found so far in this
     * wake-up: a new one, or one on the pending list that is ready now; one still waiting since an earlier look is not.
     */
    fun shouldRecheck(round: Int, afterReceive: Boolean, foundAny: Boolean, waitingFresh: Boolean): Boolean =
        round < MAX_ROUNDS - 1 && (waitingFresh || (afterReceive && !foundAny && round < RECEIVER_EMPTY_RECHECKS))
}
