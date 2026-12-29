package io.github.pickyrelay.sms

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The receiver of new texts finishes its broadcast in time whatever its work does ([finishWithin]): anyone who can send
 * a WAP push chooses the bytes it reads, and a broadcast left unfinished gets the app's process killed.
 */
class FinishWithinTest {
    @Test(timeout = 5_000)
    fun workThatEndsInTimeFinishesWithoutTheLateStep() = runBlocking {
        val steps = Collections.synchronizedList(mutableListOf<String>())
        finishWithin(2_000, work = { steps += "work" }, late = { steps += "late" }, finish = { steps += "finish" })
        assertEquals(listOf("work", "finish"), steps)
    }

    @Test(timeout = 5_000)
    fun workThatWaitsForeverIsCancelledAndTheBroadcastFinishes() = runBlocking {
        val steps = Collections.synchronizedList(mutableListOf<String>())
        finishWithin(
            100,
            work = {
                try {
                    awaitCancellation()
                } finally {
                    steps += "work cancelled"
                }
            },
            late = { steps += "late" },
            finish = { steps += "finish" },
        )
        // The call returns only once the work has ended, so its cancellation is seen by then.
        assertTrue("work cancelled" in steps)
        assertEquals(listOf("late", "finish"), steps.filter { it != "work cancelled" })
    }

    @Test(timeout = 5_000)
    fun workThatNeverGivesItsThreadBackStillFinishesInTime() = runBlocking {
        val release = CountDownLatch(1)
        val finished = CountDownLatch(1)
        val late = AtomicBoolean(false)
        val call = async(Dispatchers.IO) {
            finishWithin(100, work = { release.await() }, late = { late.set(true) }, finish = { finished.countDown() })
        }
        try {
            assertTrue("the broadcast finishes while the work still holds its thread", finished.await(2, TimeUnit.SECONDS))
            assertTrue(late.get())
        } finally {
            release.countDown()
        }
        call.await()
    }

    @Test(timeout = 5_000)
    fun workThatFailsStillFinishes() = runBlocking {
        val finished = AtomicBoolean(false)
        val failure = runCatching {
            finishWithin(2_000, work = { error("broken") }, late = {}, finish = { finished.set(true) })
        }.exceptionOrNull()
        assertTrue(finished.get())
        assertTrue(failure is IllegalStateException)
    }
}
