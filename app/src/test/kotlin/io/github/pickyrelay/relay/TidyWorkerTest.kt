package io.github.pickyrelay.relay

import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.security.PlainSecretBox
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
class TidyWorkerTest {
    private val app = RuntimeEnvironment.getApplication()

    @Before
    fun startWorkManager() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
    }

    /** Relay is made once per process: a test that made its own for this app forgets it. */
    @After
    fun tearDown() = Relay.forgetForTests()

    private fun booked(): List<WorkInfo> = WorkManager.getInstance(app).getWorkInfosForUniqueWork(TidyWorker.NAME).get()

    @Test
    fun theDailyTidyIsBookedOnceAndNeedsNothing() {
        TidyWorker.schedule(app)
        val first = booked().single()
        // Booked again (something else was kept): the one booked stays.
        TidyWorker.schedule(app)
        val info = booked().single()
        assertEquals(first.id, info.id)
        assertEquals(WorkInfo.State.ENQUEUED, info.state)
        assertEquals(TimeUnit.DAYS.toMillis(1), info.periodicityInfo?.repeatIntervalMillis)
        // No network, no charging: kept notifications are deleted on time even on a phone that is always offline.
        assertEquals(NetworkType.NOT_REQUIRED, info.constraints.requiredNetworkType)
        assertFalse(info.constraints.requiresCharging())
        assertFalse(info.constraints.requiresBatteryNotLow())
        assertFalse(info.constraints.requiresStorageNotLow())
    }

    @Test
    fun theTidyStopsOnceNothingIsKeptAndTheNextThingKeptBooksItAgain() {
        val relay = Relay.forTests(app, PlainSecretBox())
        val keeping = Settings(apps = Reading(Mode.ALL), keep = Keeping(on = true))
        val chat = Chooser.forApp(keeping, "com.example.chat")
        val now = System.currentTimeMillis()
        val tidy = TestListenableWorkerBuilder.from(app, TidyWorker::class.java).build()
        runBlocking {
            relay.settings.update { keeping }
            relay.intake.appOpened("com.example.chat", "c1", now, false, Opened("Chat", "Hi", false, now), chat)
        }
        assertEquals("the first thing kept books it", WorkInfo.State.ENQUEUED, booked().single().state)

        assertEquals(ListenableWorker.Result.success(), runBlocking { tidy.doWork() })
        assertEquals("keeping is on: it goes on", WorkInfo.State.ENQUEUED, booked().single().state)

        // Keeping is turned off, and what was kept is gone (its days are over, or the person deleted it): it stops.
        runBlocking { relay.settings.update { it.copy(keep = Keeping(on = false)) } }
        relay.db.dropKeptBefore(now + 1)
        assertEquals(ListenableWorker.Result.success(), runBlocking { tidy.doWork() })
        assertEquals(WorkInfo.State.CANCELLED, booked().single().state)

        // Keeping is turned on again while the app still runs: the next thing kept books the tidy again.
        runBlocking {
            relay.settings.update { keeping }
            relay.intake.appOpened("com.example.chat", "c2", now + 1, false, Opened("Chat", "Hello", false, now + 1), chat)
        }
        assertEquals(1, relay.db.keptCount())
        assertEquals(WorkInfo.State.ENQUEUED, booked().single().state)
    }
}
