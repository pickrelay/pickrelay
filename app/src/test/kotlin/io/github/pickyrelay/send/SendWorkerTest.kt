package io.github.pickyrelay.send

import android.app.AlarmManager
import android.app.Application
import android.net.NetworkCapabilities
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.pickyrelay.alive.Alive
import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.relay.Destination
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.relay.Via
import io.github.pickyrelay.security.PlainSecretBox
import io.github.pickyrelay.security.wrapString
import io.github.pickyrelay.store.LogResult
import io.github.pickyrelay.store.LogRow
import io.github.pickyrelay.work.sendingNetwork
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/**
 * Design §36: a server inside the home needs only the home's network, which may have no way to the internet, so the
 * sender does not wait for Android's internet check. A server on the internet waits for the internet. A round that
 * fails is tried again in a minute, and does not send again what the server got.
 */
@RunWith(RobolectricTestRunner::class)
class SendWorkerTest {
    private val app: Application = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        val config = Configuration.Builder()
            .setExecutor(SynchronousExecutor())
            .setTaskExecutor(SynchronousExecutor())
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(app, config)
    }

    /** Relay is made once per process: a test that made its own for this app forgets it. */
    @After
    fun tearDown() {
        WorkManagerTestInitHelper.closeWorkDatabase()
        Relay.forgetForTests()
    }

    private fun booked(name: String): WorkInfo = WorkManager.getInstance(app).getWorkInfosForUniqueWork(name).get().single()

    @Test
    fun theRuleForAServerInsideTheHome() {
        val request = sendingNetwork(homeServer = true).requiredNetworkRequest
        assertNotNull(request)
        assertTrue(request!!.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
        assertFalse(request.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
        // A home reached over a VPN counts too.
        assertFalse(request.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN))
    }

    @Test
    fun theRuleForAServerOnTheInternet() {
        val c = sendingNetwork(homeServer = false)
        assertEquals(NetworkType.CONNECTED, c.requiredNetworkType)
        assertTrue(c.requiredNetworkRequest?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ?: true)
    }

    @Test
    fun aServerInsideTheHomeDoesNotWaitForTheInternetCheck() {
        SendWorker.enqueueNow(app, home = true)
        SendWorker.later(app, 60_000, home = true)
        for (name in listOf(SendWorker.NOW_HOME, SendWorker.LATER)) {
            val request = booked(name).constraints.requiredNetworkRequest
            assertNotNull(name, request)
            assertTrue(name, request!!.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
            assertFalse(name, request.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
        }
    }

    @Test
    fun aRoundForAServerInsideTheHomeDoesNotWaitBehindOneThatWaitsForTheInternet() {
        // Booked for the server saved before, on the internet, while the phone is on a Wi-Fi without internet: it
        // waits (the test scheduler runs no work whose network rule is not met).
        SendWorker.enqueueNow(app, home = false)
        SendWorker.enqueueNow(app, home = true)
        assertEquals(WorkInfo.State.ENQUEUED, booked(SendWorker.NOW).state)
        // Not appended behind it, where it would wait for the internet too.
        assertEquals(WorkInfo.State.ENQUEUED, booked(SendWorker.NOW_HOME).state)
    }

    @Test
    fun aServerOnTheInternetWaitsForTheInternet() {
        SendWorker.enqueueNow(app, home = false)
        SendWorker.later(app, 60_000, home = false)
        for (name in listOf(SendWorker.NOW, SendWorker.LATER)) {
            val c = booked(name).constraints
            assertEquals(name, NetworkType.CONNECTED, c.requiredNetworkType)
            assertTrue(name, c.requiredNetworkRequest?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ?: true)
        }
    }

    @Test
    fun aRoundThatFailsIsTriedAgainInAMinuteNotWithWorkManagersOwnRetry() {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse.Builder().code(200).build())
            val relay = waitingOnAListThatCannotChange(server)
            // Not WorkManager's retry, whose wait grows to hours while a round booked to send now waits behind it.
            assertEquals(ListenableWorker.Result.success(), runRound())
            assertEquals(1, server.requestCount)
            assertEquals("what waits stays on the list", 1, relay.db.waiting().first)
            val next = booked(SendWorker.LATER)
            assertEquals(WorkInfo.State.ENQUEUED, next.state)
            assertEquals(60_000L, next.initialDelayMillis)
            assertEquals("the wake-up is set too", 1, alarms().size)
        }
    }

    @Test
    fun theRoundsAfterOneThatFailedDoNotSendAgainWhatTheServerGot() {
        MockWebServer().use { server ->
            server.start()
            // Two answers: a second send of E1 would be answered, and counted, at once.
            repeat(2) { server.enqueue(MockResponse.Builder().code(200).build()) }
            val relay = waitingOnAListThatCannotChange(server)
            assertEquals(ListenableWorker.Result.success(), runRound())
            val first = booked(SendWorker.LATER).id
            // The round a minute later only tries again to take E1 off the list. That fails too: E1 is not sent again,
            // and the next round is booked a minute later again.
            assertEquals(ListenableWorker.Result.success(), runRound())
            assertEquals(1, server.requestCount)
            booked(SendWorker.LATER).let {
                assertNotEquals("booked again", first, it.id)
                assertEquals(60_000L, it.initialDelayMillis)
            }
            // Once the list can be changed, E1 leaves it, and its line says it was sent. Nothing waits, so no wake-up is
            // left either.
            relay.db.writableDatabase.execSQL("DROP TRIGGER refuse_delete")
            assertEquals(ListenableWorker.Result.success(), runRound())
            assertEquals(1, server.requestCount)
            assertEquals(0, relay.db.waiting().first)
            assertEquals(LogResult.SENT, relay.db.recentLog(10).single().result)
            assertTrue(alarms().isEmpty())
        }
    }

    /**
     * E1 waits to go to [server], and the database refuses to take anything off the list, as on a full disk: a round
     * fails after E1 went.
     */
    private fun waitingOnAListThatCannotChange(server: MockWebServer): Relay {
        val box = PlainSecretBox()
        val relay = Relay.forTests(app, box)
        runBlocking { relay.settings.update { Settings(destination = Destination(server.url("/hook").toString())) } }
        val at = System.currentTimeMillis()
        val line = LogRow(at = at, via = Via.APP.name, label = "com.example.shop", result = LogResult.WAITING)
        relay.db.addWaiting(line, "E1", box.wrapString("""{"eventId":"E1"}"""), at)
        relay.db.writableDatabase.execSQL(
            "CREATE TRIGGER refuse_delete BEFORE DELETE ON outbox BEGIN SELECT RAISE(ABORT, 'disk full'); END",
        )
        return relay
    }

    /** One round of the sender, as WorkManager runs it. */
    private fun runRound(): ListenableWorker.Result =
        andWait { TestListenableWorkerBuilder.from(app, SendWorker::class.java).build().doWork() }

    private fun alarms() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms

    /** Runs [work] and waits for what it started on Alive's scope: the wake-up is set there. */
    private fun <T> andWait(work: suspend () -> T): T = runBlocking {
        val parent = Alive.scope.coroutineContext.job
        val before = parent.children.toSet()
        val result = work()
        withTimeout(10_000) { parent.children.filterNot { it in before }.toList().forEach { it.join() } }
        result
    }
}
