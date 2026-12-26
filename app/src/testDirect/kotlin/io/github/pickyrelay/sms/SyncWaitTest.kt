package io.github.pickyrelay.sms

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When one wake-up looks again: only rows of chosen senders end the wait, and the waiting is bounded. */
class SyncWaitTest {
    @Test
    fun aWakeUpFromTheReceiverLooksAgainUntilAChosenSendersRowIsSeen() {
        assertTrue(SyncWait.shouldRecheck(0, afterReceive = true, foundAny = false, waitingFresh = false))
        assertTrue(SyncWait.shouldRecheck(SyncWait.RECEIVER_EMPTY_RECHECKS - 1, afterReceive = true, foundAny = false, waitingFresh = false))
        assertFalse(
            "a few looks only: the watch on the store catches a text written later",
            SyncWait.shouldRecheck(SyncWait.RECEIVER_EMPTY_RECHECKS, afterReceive = true, foundAny = false, waitingFresh = false),
        )
        assertFalse("a chosen sender's row was seen: done", SyncWait.shouldRecheck(0, afterReceive = true, foundAny = true, waitingFresh = false))
        assertFalse(
            "a look woken by the clock or a store change does not wait for nothing",
            SyncWait.shouldRecheck(0, afterReceive = false, foundAny = false, waitingFresh = false),
        )
    }

    @Test
    fun waitingForAnMmsStillBeingWrittenIsBounded() {
        assertTrue(SyncWait.shouldRecheck(5, afterReceive = false, foundAny = true, waitingFresh = true))
        assertTrue(SyncWait.shouldRecheck(SyncWait.MAX_ROUNDS - 2, afterReceive = true, foundAny = false, waitingFresh = true))
        assertFalse(SyncWait.shouldRecheck(SyncWait.MAX_ROUNDS - 1, afterReceive = false, foundAny = true, waitingFresh = true))
        assertFalse(SyncWait.shouldRecheck(SyncWait.MAX_ROUNDS - 1, afterReceive = true, foundAny = false, waitingFresh = true))
    }
}
