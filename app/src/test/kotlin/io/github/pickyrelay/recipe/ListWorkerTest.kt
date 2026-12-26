package io.github.pickyrelay.recipe

import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.security.PlainSecretBox
import io.github.pickyrelay.send.ConnectionLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.util.concurrent.TimeUnit

/** The daily download of the recipe list: when it is booked, what it asks, and what it takes. */
@RunWith(RobolectricTestRunner::class)
class ListWorkerTest {
    private val app = RuntimeEnvironment.getApplication()
    private lateinit var server: MockWebServer
    private val keys = ListKeys()
    private val bank = RepoFiles.bankJson
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        scope.cancel()
        server.close()
        Relay.forgetForTests()
    }

    /** The place a build names: here the local server, with the key of this test. */
    private fun source(publicKeys: List<String> = listOf(keys.publicKey)) = ListSource(server.url("/v1/list.json"), publicKeys)

    private fun fetch() = ListFetch(
        ListFetch.client().newBuilder().readTimeout(1, TimeUnit.SECONDS).callTimeout(5, TimeUnit.SECONDS).build(),
        onCall = { ConnectionLog.count(app, ConnectionLog.Place.RECIPES) },
        allowed = { it.host == server.hostName },
    )

    private fun relay(source: ListSource = source()) = Relay.forTests(app, PlainSecretBox(), source, fetch())

    private fun serve(file: ByteArray) = server.enqueue(MockResponse.Builder().code(200).body(Buffer().write(file)).build())

    private fun booked(): List<WorkInfo> = WorkManager.getInstance(app).getWorkInfosForUniqueWork(ListWorker.NAME).get()

    private fun asked(): Int = ConnectionLog.lately(app, ConnectionLog.Place.RECIPES)

    private fun work() = runBlocking { TestListenableWorkerBuilder.from(app, ListWorker::class.java).build().doWork() }

    private fun until(what: String, check: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!check()) {
            assertTrue(what, System.currentTimeMillis() < end)
            Thread.sleep(20)
        }
    }

    @Test
    fun bookedOnceADayWhileThePersonLetsItAndTheBuildDownloads() {
        ListWorker.match(app, source(), auto = true)
        val first = booked().single()
        // Opening the app again books nothing new: the day goes on counting from the first booking.
        ListWorker.match(app, source(), auto = true)
        val info = booked().single()
        assertEquals(first.id, info.id)
        assertEquals(WorkInfo.State.ENQUEUED, info.state)
        assertEquals(TimeUnit.DAYS.toMillis(1), info.periodicityInfo?.repeatIntervalMillis)
        assertEquals("only while online", NetworkType.CONNECTED, info.constraints.requiredNetworkType)
        assertFalse(info.constraints.requiresCharging())

        ListWorker.match(app, source(), auto = false)
        assertEquals("turned off: nothing is booked any more", WorkInfo.State.CANCELLED, booked().single().state)
        ListWorker.match(app, source(), auto = true)
        assertEquals(listOf(WorkInfo.State.ENQUEUED), booked().filter { !it.state.isFinished }.map { it.state })
    }

    @Test
    fun aBuildWithoutAnAddressOrAKeyBooksNothing() {
        for (none in listOf(ListSource.NONE, source(publicKeys = emptyList()), ListSource(null, listOf(keys.publicKey)))) {
            ListWorker.match(app, none, auto = true)
            assertTrue(booked().all { it.state.isFinished })
        }
        // A version of the app that no longer downloads takes back what an earlier version booked.
        ListWorker.match(app, source(), auto = true)
        ListWorker.match(app, ListSource.NONE, auto = true)
        assertEquals(WorkInfo.State.CANCELLED, booked().single().state)
    }

    @Test
    fun theSwitchOfTheSettingsBooksAndCancelsIt() {
        val relay = relay()
        ListWorker.follow(app, scope) { relay.listSource }
        until("on from the start: booked") { booked().any { it.state == WorkInfo.State.ENQUEUED } }
        runBlocking { relay.settings.update { it.copy(listAuto = false) } }
        until("turned off: cancelled") { booked().all { it.state.isFinished } }
        runBlocking { relay.settings.update { it.copy(listAuto = true) } }
        until("turned on again: booked") { booked().any { it.state == WorkInfo.State.ENQUEUED } }
        // Another change of the settings is no reason to book or cancel anything.
        val id = booked().single { !it.state.isFinished }.id
        runBlocking { relay.settings.update { it.copy(paused = true) } }
        Thread.sleep(200)
        assertEquals(id, booked().single { !it.state.isFinished }.id)
    }

    @Test
    fun takesANewerListSignedByTheMaintainer() {
        val relay = relay()
        val own = runBlocking { relay.recipes.read() }
        assertTrue("the list built into the app has recipes", own.recipes.isNotEmpty())
        serve(keys.file(ListKeys.list(own.version + 1, listOf(bank), published = "2027-01-05")))

        assertEquals(ListenableWorker.Result.success(), work())
        val now = relay.recipes.book.value!!
        assertEquals(own.version + 1, now.version)
        assertEquals("2027-01-05", now.published.toString())
        assertEquals(listOf("kr.bank.transactions"), now.recipes.map { it.id })
        assertEquals("one request, counted for the screen that tells where the app connects", 1, asked())
        assertEquals(1, server.requestCount)
        val request = server.takeRequest()
        assertEquals("/v1/list.json", request.url.encodedPath)
        assertEquals(0L, request.bodySize)
    }

    @Test
    fun whatIsNotTheMaintainersListChangesNothing() {
        val relay = relay()
        val own = runBlocking { relay.recipes.read() }
        fun round() = runBlocking { ListWorker.round(relay.settings, relay.recipes, relay.listSource, relay.listFetch) }

        serve(ListKeys().file(ListKeys.list(own.version + 5, listOf(bank))))
        assertEquals("signed with another key", ListWorker.End.REFUSED, round())
        serve(ListKeys.list(own.version + 5, listOf(bank)))
        assertEquals("not signed at all", ListWorker.End.REFUSED, round())
        serve(keys.file(ListKeys.list(own.version, listOf(bank))))
        assertEquals("not newer than the list of the app", ListWorker.End.NOT_NEWER, round())
        server.enqueue(MockResponse.Builder().code(404).body("no such file").build())
        assertEquals(ListWorker.End.NO_FILE, round())
        server.enqueue(MockResponse.Builder().code(302).addHeader("Location", server.url("/elsewhere").toString()).build())
        assertEquals("an answer that points elsewhere is not followed", ListWorker.End.NO_FILE, round())

        assertEquals(own.version, relay.recipes.book.value!!.version)
        assertEquals(own.recipes.map { it.id }, relay.recipes.book.value!!.recipes.map { it.id })
        assertEquals(5, server.requestCount)
        assertEquals(5, asked())
    }

    @Test
    fun turnedOffItAsksNothingAndStops() {
        val relay = relay()
        ListWorker.match(app, relay.listSource, auto = true)
        runBlocking { relay.settings.update { Settings(listAuto = false) } }
        serve(keys.file(ListKeys.list(99, listOf(bank))))

        assertEquals(ListenableWorker.Result.success(), work())
        assertEquals("nothing was asked", 0, server.requestCount)
        assertEquals(0, asked())
        assertTrue("and the booking is gone", booked().all { it.state.isFinished })
    }

    @Test
    fun aBuildThatNamesNoPlaceAsksNothing() {
        for (none in listOf(ListSource.NONE, source(publicKeys = emptyList()))) {
            val relay = relay(none)
            assertEquals(ListWorker.End.OFF, runBlocking { ListWorker.round(relay.settings, relay.recipes, relay.listSource, relay.listFetch) })
            assertEquals(ListenableWorker.Result.success(), work())
        }
        assertEquals(0, server.requestCount)
        assertEquals(0, asked())
    }

    /** A day without an answer ends the day's try: WorkManager's own retry would ask again within minutes. */
    @Test
    fun aFailedDownloadIsNotTriedAgainBeforeTheNextDay() {
        relay()
        val gone = server.url("/v1/list.json")
        server.close()
        Relay.forTests(app, PlainSecretBox(), ListSource(gone, listOf(keys.publicKey)), fetch())
        assertEquals(ListenableWorker.Result.success(), work())
        assertEquals("asking was counted, answered or not", 1, asked())
    }

    /** Tests never reach the real address of a build: the parts made for a test have no place unless it gives one. */
    @Test
    fun testsDoNotDownloadTheRealList() {
        val relay = Relay.forTests(app, PlainSecretBox())
        assertFalse(relay.listSource.downloads)
        assertEquals(ListenableWorker.Result.success(), work())
        assertEquals(0, asked())
        // What the build itself says is read from the brand file inside the app: an address and a key, or neither.
        val real = ListSource.of(app)
        assertEquals(real.url == null, real.publicKeys.isEmpty())
    }
}
