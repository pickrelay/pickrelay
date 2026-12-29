package io.github.pickyrelay.send

import android.database.sqlite.SQLiteException
import io.github.pickyrelay.relay.Destination
import io.github.pickyrelay.relay.Header
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.relay.Skip
import io.github.pickyrelay.security.PlainSecretBox
import io.github.pickyrelay.security.wrapString
import io.github.pickyrelay.store.JsonFile
import io.github.pickyrelay.store.LogResult
import io.github.pickyrelay.store.LogRow
import io.github.pickyrelay.store.OutboxRow
import io.github.pickyrelay.store.RelayDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.Dns
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.Proxy
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/** Design §37: nothing is dropped, gaps grow to at most an hour, a refused one does not hold back the next. */
@RunWith(RobolectricTestRunner::class)
class SendEngineTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var db: RelayDb
    private lateinit var settings: JsonFile<Settings>
    private lateinit var status: JsonFile<SendStatus>
    private lateinit var engine: SendEngine
    private val box = PlainSecretBox()

    /** The box the engine unwraps with: a test makes it act out a key store that cannot be used just now. */
    private val engineBox = PlainSecretBox()

    /** The test server moves it on in some tests, while the engine reads it. */
    @Volatile
    private var now = 1_797_639_247_000L
    private var net = NetNow.OK
    private val day = 24L * 60 * 60 * 1000

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        db = RelayDb(RuntimeEnvironment.getApplication(), box, null)
        settings = JsonFile(File(tmp.root, "settings.json"), Settings.serializer()) { Settings() }
        status = JsonFile(File(tmp.root, "status.json"), SendStatus.serializer()) { SendStatus() }
        val client = Webhook.client().newBuilder().readTimeout(1, TimeUnit.SECONDS).build()
        engine = SendEngine(db, settings, status, engineBox, Webhook(client, { now }), { net }, { now })
        serve(server.url("/hook").toString())
    }

    @After
    fun close() {
        db.close()
        server.close()
    }

    private fun serve(url: String?, key: String? = null, headers: List<Header> = emptyList(), paused: Boolean = false) = runBlocking {
        settings.update {
            Settings(
                destination = url?.let { u -> Destination(u, key?.let(box::wrapString), headers.map { Header(it.name, box.wrapString(it.value)) }) },
                paused = paused,
            )
        }
    }

    private fun add(eventId: String, body: String = box.wrapString("""{"eventId":"$eventId"}""")) {
        db.addWaiting(LogRow(at = now, via = "TEXT", label = "15880000", result = LogResult.WAITING), eventId, body, now)
    }

    /** Acts out an earlier try that got no answer: [eventId] was tried once, and its turn has come again. */
    private fun failedBefore(eventId: String) {
        val row = rows().first { it.eventId == eventId }
        db.failed(row.id, 1, now, now - 30_000, Fail.SILENT.name)
    }

    private fun rows(): List<OutboxRow> = db.due(Long.MAX_VALUE, 10)

    private fun reply(code: Int, vararg headers: Pair<String, String>) {
        val b = MockResponse.Builder().code(code)
        for ((k, v) in headers) b.addHeader(k, v)
        server.enqueue(b.build())
    }

    /** The server takes the event but does not answer before the client gives up (1 second). */
    private fun noAnswer() = server.enqueue(MockResponse.Builder().code(200).headersDelay(2, TimeUnit.SECONDS).build())

    /** Answers every request with [code], after doing [meanwhile]. */
    private fun answerAll(code: Int = 200, meanwhile: (RecordedRequest) -> Unit) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                meanwhile(request)
                return MockResponse.Builder().code(code).build()
            }
        }
    }

    /**
     * A server whose back end dies on the bodies of [eventIds] only: its front answers 503 for those, 200 for the rest.
     */
    private fun busyOn(vararg eventIds: String) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                MockResponse.Builder().code(if (request.headers["Idempotency-Key"] in eventIds) 503 else 200).build()
        }
    }

    /**
     * A server whose back end dies on the bodies of [eventIds] and needs a moment to come back: its front answers 503
     * for those and for the request right after each, 200 for the rest. While [down] is set, the whole server is down:
     * it answers 503 to every request.
     */
    private fun restartsAfter(vararg eventIds: String, down: AtomicBoolean = AtomicBoolean(false)) {
        val restarting = AtomicBoolean(false)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (down.get()) return MockResponse.Builder().code(503).build()
                val dies = request.headers["Idempotency-Key"] in eventIds
                val wasDown = restarting.getAndSet(dies)
                return MockResponse.Builder().code(if (dies || wasDown) 503 else 200).build()
            }
        }
    }

    /**
     * E1 to E4 wait while the server is down ([down] is set). From the second round on, each round holds the first one
     * alone and the next one makes all wait, so after five rounds every one was held alone once, in the order they
     * came. Then the server is back, and all their turns have come.
     */
    private fun heldAloneInAnOutage(down: AtomicBoolean) {
        for (eventId in listOf("E1", "E2", "E3", "E4")) add(eventId)
        repeat(5) { now = round().nextAt!! }
        down.set(false)
        now = rows().maxOf { it.nextAt }
    }

    /** How many requests took their time ([aRequestTakesTime]). */
    private val requestsTimed = AtomicInteger()

    /** A request is on its way: the test's clock moves on by 1, 2 or 3 seconds, in turn. */
    private fun aRequestTakesTime() {
        now += 1_000L + requestsTimed.getAndIncrement() % 3 * 1_000
    }

    /**
     * A server whose back end dies on the body of [eventId] and is back 10 seconds later: it answers [code] to that
     * body (503, or an error such as 500 when the back end answers it before it dies), 503 to every other request
     * until then, and 200 to the rest. Each request takes its time ([aRequestTakesTime]).
     */
    private fun downFor10sAfter(eventId: String, code: Int = 503) {
        val downUntil = AtomicLong()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                aRequestTakesTime()
                val dies = request.headers["Idempotency-Key"] == eventId
                if (dies) downUntil.set(now + 10_000)
                return MockResponse.Builder().code(if (dies) code else if (now <= downUntil.get()) 503 else 200).build()
            }
        }
    }

    /**
     * Answers each event with the code [codeOf] gives for it. Null is no answer: the server takes the event but does
     * not answer before the client gives up (1 second).
     */
    private fun answerBy(codeOf: (String) -> Int?) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val code = codeOf(request.headers["Idempotency-Key"]!!)
                    ?: return MockResponse.Builder().code(200).headersDelay(2, TimeUnit.SECONDS).build()
                return MockResponse.Builder().code(code).build()
            }
        }
    }

    /** The database refuses to take one off the list, as on a full disk. */
    private fun databaseFails() =
        db.writableDatabase.execSQL("CREATE TRIGGER refuse_delete BEFORE DELETE ON outbox BEGIN SELECT RAISE(ABORT, 'disk full'); END")

    /** The disk has room again. */
    private fun databaseWorksAgain() = db.writableDatabase.execSQL("DROP TRIGGER refuse_delete")

    /** The database refuses to change a line of the log, as on a full disk. */
    private fun logFails() =
        db.writableDatabase.execSQL("CREATE TRIGGER refuse_log BEFORE UPDATE ON log BEGIN SELECT RAISE(ABORT, 'disk full'); END")

    /** The log can be changed again. */
    private fun logWorksAgain() = db.writableDatabase.execSQL("DROP TRIGGER refuse_log")

    /** The status file cannot be written: a folder stands where its new copy is written first. */
    private fun statusCannotBeWritten() = assertTrue(File(tmp.root, "status.json.new").mkdirs())

    private fun round() = runBlocking { engine.round() }

    private fun state() = runBlocking { status.read() }

    @Test
    fun sendsInOrderAndClearsTheList() {
        add("E1")
        add("E2")
        reply(200)
        reply(201)
        assertEquals(RoundEnd(2, 0, null), round())
        assertEquals(listOf("""{"eventId":"E1"}""", """{"eventId":"E2"}"""), List(2) { server.takeRequest().body!!.utf8() })
        assertEquals(listOf(LogResult.SENT, LogResult.SENT), db.recentLog(10).map { it.result })
        assertEquals(0, db.waiting().first)
        assertEquals(SendStatus(lastOkAt = now), state())
    }

    @Test
    fun aRefusedOneDoesNotHoldBackTheNext() {
        add("E1")
        add("E2")
        reply(500)
        reply(200)
        val end = round()
        assertEquals(1, end.sent)
        assertEquals(1, end.failed)
        assertEquals(now + 30_000, end.nextAt)
        val left = rows().single()
        assertEquals("E1", left.eventId)
        assertEquals(1, left.attempts)
        val line = db.recentLog(10).first { it.eventId == "E1" }
        assertEquals(LogResult.WAITING, line.result)
        assertEquals(Fail.SERVER.name, line.error)
    }

    @Test
    fun noAnswerStopsTheRoundForAll() {
        val port = ServerSocket(0).use { it.localPort }
        serve("http://127.0.0.1:$port/hook")
        add("E1")
        add("E2")
        val end = round()
        assertEquals(RoundEnd(0, 1, now + 30_000), end)
        val rows = rows()
        assertEquals(listOf(1, 0), rows.map { it.attempts })
        assertEquals(listOf(now + 30_000, now + 30_000), rows.map { it.nextAt })
        state().let {
            assertEquals(now, it.failingSince)
            assertEquals(Fail.CLOSED, it.last?.fail)
            assertNull(it.lastOkAt)
        }
    }

    @Test
    fun aRoundSendsOnlyWhatWasDueWhenItBegan() {
        add("E1")
        add("E2")
        // Each answer takes a minute, so E1's next turn (30 seconds after its failure) comes before the round ends.
        answerAll(500) { now += 60_000 }
        val start = now
        assertEquals(RoundEnd(0, 2, start + 90_000), round())
        assertEquals(2, server.requestCount)
        assertEquals(listOf(1, 1), rows().map { it.attempts })
    }

    @Test
    fun oneThatFailedBeforeAndGetsNoAnswerWaitsAloneWhenTheNextGoesThrough() {
        add("E1")
        add("E2")
        add("E3")
        failedBefore("E1")
        noAnswer()
        reply(200)
        reply(200)
        assertEquals(RoundEnd(2, 1, now + 60_000), round())
        val left = rows().single()
        assertEquals("E1", left.eventId)
        assertEquals(2, left.attempts)
        assertEquals(now + 60_000, left.nextAt)
        assertEquals(SendStatus(lastOkAt = now), state())
    }

    @Test
    fun whenTheNextGetsNoAnswerTooAllWait() {
        add("E1")
        add("E2")
        add("E3")
        failedBefore("E1")
        noAnswer()
        noAnswer()
        assertEquals(RoundEnd(0, 2, now + 60_000), round())
        assertEquals(2, server.requestCount)
        // E1 waits alone from now on: it comes after the others.
        assertEquals(
            listOf(Triple("E2", 1, now + 60_000), Triple("E3", 0, now + 60_000), Triple("E1", 2, now + 60_000)),
            rows().map { Triple(it.eventId, it.attempts, it.nextAt) },
        )
        assertEquals("held alone in this round", listOf(0L, 0L, now), rows().map { it.heldAt })
        assertEquals(Fail.SILENT, state().last?.fail)
    }

    @Test
    fun oneThatKeepsBeingAnsweredBusyWaitsAloneAndTheOthersGo() {
        add("E1")
        add("E2")
        busyOn("E1")
        // Its first failure: the server may be busy for all, so the others wait with it.
        assertEquals(RoundEnd(0, 1, now + 30_000), round())
        assertEquals(listOf("E1" to 1, "E2" to 0), rows().map { it.eventId to it.attempts })
        // It failed before: it waits alone, and E2 goes.
        now += 30_000
        assertEquals(RoundEnd(1, 1, now + 60_000), round())
        assertEquals(listOf("E1" to 2), rows().map { it.eventId to it.attempts })
        // It keeps waiting, with growing gaps.
        val gaps = mutableListOf<Long>()
        repeat(3) {
            now = rows().single().nextAt
            gaps += round().nextAt!! - now
        }
        assertEquals(listOf(120_000L, 240_000, 480_000), gaps)
        assertEquals(5, rows().single().attempts)
        assertEquals(listOf("E1", "E1", "E2", "E1", "E1", "E1"), List(6) { server.takeRequest().headers["Idempotency-Key"] })
    }

    @Test
    fun whenTheNextIsAnsweredBusyTooAllWait() {
        add("E1")
        add("E2")
        add("E3")
        failedBefore("E1")
        reply(503)
        reply(503)
        assertEquals(RoundEnd(0, 2, now + 60_000), round())
        assertEquals(2, server.requestCount)
        // E1 waits alone from now on: it comes after the others.
        assertEquals(
            listOf(Triple("E2", 1, now + 60_000), Triple("E3", 0, now + 60_000), Triple("E1", 2, now + 60_000)),
            rows().map { Triple(it.eventId, it.attempts, it.nextAt) },
        )
        assertEquals(Fail.SERVER, state().last?.fail)
    }

    @Test
    fun oneThatTakesTheServerDownForAMomentGoesAfterTheOthers() {
        add("E1")
        add("E2")
        add("E3")
        restartsAfter("E1")
        // E1's first failure: everyone waits.
        assertEquals(RoundEnd(0, 1, now + 30_000), round())
        // E1 failed before, so it waits alone. But E2 comes while the server is not back yet: everyone waits again.
        now += 30_000
        assertEquals(RoundEnd(0, 2, now + 60_000), round())
        // From now on E1 goes after the others: they go before it takes the server down again, and it keeps waiting.
        now += 60_000
        assertEquals(RoundEnd(2, 1, now + 120_000), round())
        rows().single().let {
            assertEquals("E1", it.eventId)
            assertEquals(3, it.attempts)
            assertEquals("it waits alone, held again in this round", now, it.heldAt)
        }
        assertEquals(listOf("E1", "E1", "E2", "E2", "E3", "E1"), List(6) { server.takeRequest().headers["Idempotency-Key"] })
    }

    @Test
    fun twoThatAlwaysFailHoldBackNeitherTheOthersNorNewOnes() {
        add("E1")
        add("E2")
        add("E3")
        busyOn("E1", "E2")
        // E1's first failure: everyone waits. Then E1 waits alone, but E2 fails too: everyone waits again.
        assertEquals(RoundEnd(0, 1, now + 30_000), round())
        now += 30_000
        assertEquals(RoundEnd(0, 2, now + 60_000), round())
        // E1 goes after the others now. E2 failed before, so it waits alone; E3 goes; then E1 waits alone again, held
        // after E2. E2's turn comes less than two minutes before E1's, so E2 waits for it: they go in one round again.
        now += 60_000
        assertEquals(RoundEnd(1, 2, now + 120_000), round())
        assertEquals(listOf("E2" to now + 120_000, "E1" to now + 120_000), rows().map { it.eventId to it.nextAt })
        // A new one comes when both are due: it goes before them. Then E2, held first, waits alone again, and E1 fails
        // too: it waits at least as long, and E2, whose turn would come before, waits as long as E1.
        now += 120_000
        add("E4")
        assertEquals(RoundEnd(1, 2, now + 240_000), round())
        assertEquals(listOf("E1" to now + 240_000, "E2" to now + 240_000), rows().map { it.eventId to it.nextAt })
        assertEquals(
            listOf("E1", "E1", "E2", "E2", "E3", "E1", "E4", "E2", "E1"),
            List(9) { server.takeRequest().headers["Idempotency-Key"] },
        )
    }

    @Test
    fun afterAnOutageOneThatTakesTheServerDownHoldsBackNoneOfTheOthers() {
        val down = AtomicBoolean(true)
        restartsAfter("E1", down = down)
        val start = now
        heldAloneInAnOutage(down)
        assertEquals(
            listOf("E1" to start + 30_000, "E2" to start + 90_000, "E3" to start + 150_000, "E4" to start + 210_000),
            rows().map { it.eventId to it.heldAt },
        )
        // E1's body takes the server down, and the request right after it fails too: E1 is held alone again, and the
        // others wait with E2.
        assertEquals(RoundEnd(0, 2, now + 240_000), round())
        assertEquals(listOf("E2", "E3", "E4", "E1"), rows().map { it.eventId })
        // E1 was held last, so the others go before it takes the server down again.
        now += 240_000
        assertEquals(RoundEnd(3, 1, now + 480_000), round())
        assertEquals(listOf("E1"), rows().map { it.eventId })
        assertEquals(
            listOf("E1", "E1", "E2", "E2", "E3", "E3", "E4", "E4", "E1", "E1", "E2", "E2", "E3", "E4", "E1"),
            List(15) { server.takeRequest().headers["Idempotency-Key"] },
        )
    }

    @Test
    fun afterAnOutageTwoThatTakeTheServerDownHoldBackNoneOfTheOthers() {
        val down = AtomicBoolean(true)
        restartsAfter("E1", "E2", down = down)
        heldAloneInAnOutage(down)
        // E1 is held alone again, and E2 fails with it. Then E2 is held alone again, and E3 fails with it.
        assertEquals(RoundEnd(0, 2, now + 240_000), round())
        now += 240_000
        assertEquals(RoundEnd(0, 2, now + 240_000), round())
        // Both were held after E3 and E4 now: those go, and the two wait.
        now += 240_000
        assertEquals(RoundEnd(2, 2, now + 480_000), round())
        assertEquals(listOf("E2", "E1"), rows().map { it.eventId })
        assertEquals(
            listOf("E1", "E2", "E2", "E3", "E3", "E4", "E1", "E2"),
            List(17) { server.takeRequest().headers["Idempotency-Key"] }.drop(9),
        )
    }

    @Test
    fun oneHeldAloneAgainAfterTheClockWasSetBackStillGoesLast() {
        val down = AtomicBoolean(true)
        restartsAfter("E1", down = down)
        heldAloneInAnOutage(down)
        // The phone's clock is set back a day, so every turn comes now. E1 is held alone again at an earlier time than
        // the others were, and still goes after them.
        now -= day
        assertEquals(RoundEnd(0, 2, now + 240_000), round())
        assertEquals(listOf("E2", "E3", "E4", "E1"), rows().map { it.eventId })
        now += 240_000
        assertEquals(RoundEnd(3, 1, now + 480_000), round())
        assertEquals(listOf("E1"), rows().map { it.eventId })
    }

    @Test
    fun whenTheNextIsToldHowLongToWaitTheOthersWaitThatLong() {
        add("E1")
        add("E2")
        add("E3")
        // E1 failed many times before: alone, it waits the whole hour.
        db.failed(rows().first().id, 8, now, now - 3_600_000, Fail.SILENT.name)
        reply(503)
        reply(429, "Retry-After" to "60")
        // E1 waits alone. E2 is told to come again in a minute: the others wait that long too, not E1's hour.
        assertEquals(RoundEnd(0, 2, now + 60_000), round())
        assertEquals(
            listOf(Triple("E2", 1, now + 60_000), Triple("E3", 0, now + 60_000), Triple("E1", 9, now + 3_600_000)),
            rows().map { Triple(it.eventId, it.attempts, it.nextAt) },
        )
    }

    @Test
    fun oneHeldAloneKeepsTheWaitTheServerAskedFor() {
        add("E1")
        add("E2")
        failedBefore("E1")
        reply(429, "Retry-After" to "600")
        reply(200)
        assertEquals(RoundEnd(1, 1, now + 600_000), round())
        val left = rows().single()
        assertEquals("E1", left.eventId)
        assertEquals(2, left.attempts)
        assertEquals(now + 600_000, left.nextAt)
    }

    @Test
    fun oneHeldAloneThatTheServerAnswersGoesInItsOwnPlaceAgain() {
        add("E1")
        add("E2")
        failedBefore("E1")
        reply(503)
        reply(200)
        // E1 waits alone, after the others.
        assertEquals(RoundEnd(1, 1, now + 60_000), round())
        assertEquals(now, rows().single().heldAt)
        // The server answers it now, with an error: it has a problem of its own, and no longer waits alone.
        now += 60_000
        reply(500)
        assertEquals(RoundEnd(0, 1, now + 120_000), round())
        assertEquals(0L, rows().single().heldAt)
        // So it goes in its own place again: before one that came after it.
        now += 120_000
        add("E3")
        reply(200)
        reply(200)
        assertEquals(RoundEnd(2, 0, null), round())
        assertEquals(listOf("E1", "E2", "E1", "E1", "E3"), List(5) { server.takeRequest().headers["Idempotency-Key"] })
    }

    @Test
    fun inALongOutageAllTheOnesWaitingShareOneTurn() {
        allShareOneTurnInALongOutage(503)
    }

    @Test
    fun behindAGatewayThatAnswers502InALongOutageAllTheOnesWaitingShareOneTurnToo() {
        // nginx or Caddy answers for the server while it is down: that is no answer from the server itself.
        allShareOneTurnInALongOutage(502)
    }

    /**
     * 10 wait while every request is answered [code], and each request takes its time. Each round comes at the next
     * turn it reports.
     */
    private fun allShareOneTurnInALongOutage(code: Int) {
        for (i in 1..10) add("E$i")
        answerAll(code) { aRequestTakesTime() }
        val dayLater = now + day
        while (now < dayLater) {
            val end = round()
            now = maxOf(now, end.nextAt!!)
        }
        // The gaps have grown to the hour. A round holds one alone and the next one makes all wait, and the turns do
        // not come apart: all the ones waiting share the next turn, an hour or more away.
        repeat(24) {
            val start = now
            val before = server.requestCount
            val end = round()
            assertTrue("two requests at most", server.requestCount - before <= 2)
            assertEquals("one turn for all", listOf(end.nextAt), rows().map { it.nextAt }.distinct())
            assertTrue("an hour or more away", end.nextAt!! - start >= Retry.MAX_MS)
            now = end.nextAt!!
        }
    }

    @Test
    fun everyAnswerThatSaysTheServerCannotTakeAnyNowMakesTheOthersWaitAndAnErrorDoesNot() {
        // The first of each two is answered with the code in its name; the second would go through.
        answerBy { if (it.startsWith("A")) it.drop(1).toInt() else 200 }
        for (code in listOf(429, 502, 503, 504, 520, 521, 522, 523, 524, 530)) {
            add("A$code")
            add("B$code")
            val before = server.requestCount
            // Its first failure: the server may take none now, so the other one waits with it, untried.
            assertEquals("$code", RoundEnd(0, 1, now + 30_000), round())
            assertEquals("$code", 1, server.requestCount - before)
            assertEquals(
                "$code",
                listOf("A$code" to now + 30_000, "B$code" to now + 30_000),
                rows().map { it.eventId to it.nextAt },
            )
            for (row in rows()) db.removeFromOutbox(row.id)
        }
        // The server itself answered with an error: the next one is tried, and goes.
        add("A500")
        add("B500")
        assertEquals(RoundEnd(1, 1, now + 30_000), round())
        assertEquals(listOf("A500"), rows().map { it.eventId })
    }

    @Test
    fun oneWhoseTurnCameJustAfterThatOfOneThatTakesTheServerDownGoesWithinThreeRounds() {
        add("E1")
        add("E2")
        val (e1, e2) = rows()
        // Both failed many times, and their turns came apart: E1's comes now, E2's 5 seconds later. E1's body takes the
        // server down for 10 seconds; E2 is fine. Each round comes at the next turn it reports.
        db.failed(e1.id, 8, now, now - day, Fail.SERVER.name)
        db.failed(e2.id, 8, now + 5_000, now - day, Fail.SERVER.name)
        downFor10sAfter("E1")
        val start = now
        // E1 waits alone, an hour.
        assertEquals(RoundEnd(0, 1, start + 5_000), round())
        // E2's turn comes while the server is still down: it waits alone too. E1's turn comes less than two minutes
        // before E2's, so E1 waits for it.
        now = start + 5_000
        assertEquals(RoundEnd(0, 1, start + 3_607_000), round())
        assertEquals(
            listOf("E1" to start + 3_607_000, "E2" to start + 3_607_000),
            rows().map { it.eventId to it.nextAt },
        )
        // One round for both: E1, held first, takes the server down again, and E2 fails right after it: all wait.
        now = start + 3_607_000
        assertEquals(RoundEnd(0, 2, start + 7_211_000), round())
        // E1 was held last now: E2 goes first, and goes through, in the third round it is in.
        now = start + 7_211_000
        assertEquals(RoundEnd(1, 1, start + 10_816_000), round())
        assertEquals(listOf("E1"), rows().map { it.eventId })
        assertEquals(listOf("E1", "E2", "E1", "E2", "E2", "E1"), List(6) { server.takeRequest().headers["Idempotency-Key"] })
    }

    @Test
    fun oneThatTheServerAnswersWithAnErrorAndThatTakesItDownLetsTheNextGoWithinThreeRounds() {
        add("E1")
        add("E2")
        val (e1, e2) = rows()
        // Both failed many times and share a turn, as after a long outage. The server answers E1's body with an error
        // (500) and is then down for 10 seconds; E2 is fine. Each round comes at the next turn it reports.
        db.failed(e1.id, 8, now, now - day, Fail.SERVER.name)
        db.failed(e2.id, 8, now, now - day, Fail.SERVER.name)
        downFor10sAfter("E1", code = 500)
        val start = now
        // E2 gets a busy answer right after E1's error: E2 waits alone, and so does E1, after it. E1's turn comes less
        // than two minutes before E2's, so it waits for it.
        assertEquals(RoundEnd(0, 2, start + 3_603_000), round())
        assertEquals(
            listOf(Triple("E2", start + 3_000, start + 3_603_000), Triple("E1", start + 3_001, start + 3_603_000)),
            rows().map { Triple(it.eventId, it.heldAt, it.nextAt) },
        )
        // E2 goes first now, while the server is up, and goes through. Then E1 takes the server down again.
        now = start + 3_603_000
        assertEquals(RoundEnd(1, 1, start + 7_207_000), round())
        assertEquals(listOf("E1"), rows().map { it.eventId })
        assertEquals(listOf("E1", "E2", "E2", "E1"), List(4) { server.takeRequest().headers["Idempotency-Key"] })
    }

    @Test
    fun oneAnsweredWithAnErrorWaitsAloneOnlyWhenTheVeryNextRequestGetsNoAnswerOrABusyOne() {
        for (i in 1..11) {
            // E8 can never be unwrapped: it leaves the list without a request.
            if (i == 8) add("E8", body = "x:lost") else add("E$i")
        }
        for (eventId in listOf("E5", "E9")) failedBefore(eventId)
        val codes = mapOf("E1" to 500, "E3" to 500, "E4" to 500, "E5" to 503, "E7" to 500, "E9" to null, "E11" to 500)
        answerBy { if (it in codes) codes[it] else 200 }
        assertEquals(RoundEnd(3, 7, now + 30_000), round())
        // E1: a success came next. E3: another error came next. E11: nothing came after it. None of them waits alone.
        // E5 and E9 failed before and got a busy answer or none: each waits alone. E4 came right before E5, and E7
        // right before E9, as E8 was dropped without a request: each of these waits alone too, right after that one.
        assertEquals(
            listOf(
                "E1" to 0L, "E3" to 0L, "E11" to 0L,
                "E5" to now, "E4" to now + 1, "E9" to now + 2, "E7" to now + 3,
            ),
            rows().map { it.eventId to it.heldAt },
        )
        // Held so, E4 and E7 keep the one try their own failure counted.
        assertEquals(listOf(1, 1), rows().filter { it.eventId == "E4" || it.eventId == "E7" }.map { it.attempts })
        assertEquals(10, server.requestCount)
    }

    @Test
    fun anErrorRightAfterABusyAnswerIsTakenAsTheServerComingBack() {
        add("E1")
        add("E2")
        add("E3")
        failedBefore("E1")
        // E1 failed before and gets a busy answer: it waits alone, a minute. E2 is answered with an error right after:
        // a back end that is coming back may do so for a moment. So E1 stays held, and E2 does not wait alone for it.
        // E3's busy answer then makes all wait, as long as E1.
        answerBy { if (it == "E2") 500 else 503 }
        assertEquals(RoundEnd(0, 3, now + 60_000), round())
        assertEquals(
            listOf(Triple("E2", 0L, now + 60_000), Triple("E3", 0L, now + 60_000), Triple("E1", now, now + 60_000)),
            rows().map { Triple(it.eventId, it.heldAt, it.nextAt) },
        )
        assertEquals(listOf("E1", "E2", "E3"), List(3) { server.takeRequest().headers["Idempotency-Key"] })
    }

    @Test
    fun everyErrorAfterABusyAnswerIsTakenAsTheServerComingBackUntilOneGoesThrough() {
        for (i in 1..5) add("E$i")
        for (eventId in listOf("E1", "E4")) failedBefore(eventId)
        answerBy { if (it == "E2" || it == "E3") 500 else if (it == "E5") 200 else 503 }
        // E1 failed before and gets a busy answer: it waits alone, a minute. The errors to E2 and E3 come before any
        // one goes through: both are taken as the server coming back. So E1 stays held, and E4's busy answer makes all
        // wait, as long as E1, E5 untried. Neither E2 nor E3 waits alone for it.
        assertEquals(RoundEnd(0, 4, now + 60_000), round())
        assertEquals(
            listOf(
                Triple("E2", 0L, now + 60_000), Triple("E3", 0L, now + 60_000), Triple("E4", 0L, now + 60_000),
                Triple("E5", 0L, now + 60_000), Triple("E1", now, now + 60_000),
            ),
            rows().map { Triple(it.eventId, it.heldAt, it.nextAt) },
        )
        assertEquals(listOf("E1", "E2", "E3", "E4"), List(4) { server.takeRequest().headers["Idempotency-Key"] })
    }

    @Test
    fun oneThatGoesThroughEndsTheServerComingBack() {
        for (i in 1..6) add("E$i")
        for (eventId in listOf("E1", "E5")) failedBefore(eventId)
        answerBy { if (it == "E2" || it == "E4") 500 else if (it == "E3" || it == "E6") 200 else 503 }
        // E1 failed before and gets a busy answer: it waits alone, a minute, and E2's error is taken as the server
        // coming back. E3 goes through: the server is back, and E1 no longer holds the others back. So E4's error is
        // news again: E5, which failed before, gets a busy answer and waits alone, and E4 waits alone after it, as one
        // that may have taken the server down. E6 still goes.
        assertEquals(RoundEnd(2, 4, now + 60_000), round())
        assertEquals(
            listOf(
                Triple("E2", 0L, now + 60_000), Triple("E1", now, now + 60_000), Triple("E5", now + 1, now + 60_000),
                Triple("E4", now + 2, now + 60_000),
            ),
            rows().map { Triple(it.eventId, it.heldAt, it.nextAt) },
        )
        assertEquals(6, server.requestCount)
    }

    @Test
    fun anErrorAfterABusyAnswerAndADroppedOneIsStillTakenAsTheServerComingBack() {
        add("E1")
        // E2 can never be unwrapped: it leaves the list without a request.
        add("E2", body = "x:lost")
        add("E3")
        add("E4")
        failedBefore("E1")
        answerBy { if (it == "E3") 500 else 503 }
        // E1 failed before and gets a busy answer: it waits alone, a minute. E2 makes no request, and changes nothing:
        // E3's error still comes before any one went through, so it is taken as the server coming back. E4's busy
        // answer then makes all wait, as long as E1, and E3 does not wait alone for it.
        assertEquals(RoundEnd(0, 3, now + 60_000), round())
        assertEquals(
            listOf(Triple("E3", 0L, now + 60_000), Triple("E4", 0L, now + 60_000), Triple("E1", now, now + 60_000)),
            rows().map { Triple(it.eventId, it.heldAt, it.nextAt) },
        )
        assertEquals(listOf("E1", "E3", "E4"), List(3) { server.takeRequest().headers["Idempotency-Key"] })
    }

    @Test
    fun oneAnsweredWithAnErrorRightBeforeAFirstBusyAnswerWaitsAloneWithItsOwnTurn() {
        add("E1")
        add("E2")
        // E1 failed many times: its next failure waits an hour.
        db.failed(rows().first().id, 8, now, now - day, Fail.SERVER.name)
        answerBy { if (it == "E1") 500 else 503 }
        // E1 is answered with an error, and E2 gets a busy answer: its first failure, so all wait, half a minute. E1
        // may have taken the server down: it waits alone, after E2, and keeps the hour its own failure set.
        assertEquals(RoundEnd(0, 2, now + 30_000), round())
        assertEquals(
            listOf(Triple("E2", 0L, now + 30_000), Triple("E1", now, now + 3_600_000)),
            rows().map { Triple(it.eventId, it.heldAt, it.nextAt) },
        )
        assertEquals(listOf(1, 9), rows().map { it.attempts })
    }

    @Test
    fun aTurnTheServerSetIsNeverBroughtForward() {
        add("E1")
        add("E2")
        add("E3")
        failedBefore("E1")
        // The server told E2 to come again in 70 seconds (Retry-After).
        db.failed(rows().first { it.eventId == "E2" }.id, 1, now + 70_000, now - 30_000, Fail.SERVER.name)
        reply(503)
        reply(503)
        // E1 waits alone, a minute, and E3 makes all wait as long. E2's turn comes after that: it is brought forward
        // neither to E1's turn nor to the others'.
        assertEquals(RoundEnd(0, 2, now + 60_000), round())
        assertEquals(
            listOf("E2" to now + 70_000, "E3" to now + 60_000, "E1" to now + 60_000),
            rows().map { it.eventId to it.nextAt },
        )
        assertEquals(listOf("E1", "E3"), List(2) { server.takeRequest().headers["Idempotency-Key"] })
    }

    @Test
    fun oneDueNowBeyondTheFirstFiftyStillGoesInTheRoundThatHoldsOneAlone() {
        for (i in 1..52) add("E$i")
        failedBefore("E1")
        // E52 failed before with an error of its own, and its turn has come again too.
        db.failed(db.due(Long.MAX_VALUE, 60).last().id, 1, now, now - 30_000, Fail.SERVER.name)
        busyOn("E1")
        // E1 waits alone, a minute. The round reads the ones due 50 at a time: E51 and E52 come after E1 was held,
        // and their turn has come, so they are not moved to E1's turn, and go in this round.
        assertEquals(RoundEnd(51, 1, now + 60_000), round())
        assertEquals(listOf("E1"), rows().map { it.eventId })
        assertEquals(52, server.requestCount)
    }

    @Test
    fun oneDueWhenTheRoundBeganStillGoesInItWhenTheClockIsSetBackMeanwhile() {
        for (i in 1..52) add("E$i")
        failedBefore("E1")
        // E52 failed before with an error of its own, and its turn has come again too.
        db.failed(db.due(Long.MAX_VALUE, 60).last().id, 1, now, now - 30_000, Fail.SERVER.name)
        // The server's back end dies on E1 only, and while E1 is on its way the phone's clock is set back 10 seconds.
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val dies = request.headers["Idempotency-Key"] == "E1"
                if (dies) now -= 10_000
                return MockResponse.Builder().code(if (dies) 503 else 200).build()
            }
        }
        val start = now
        // E1 waits alone, a minute by the clock as it is now. E52's turn came when the round began, which is after that
        // clock's now: it is still not moved to E1's turn, and goes in this round with the others.
        assertEquals(RoundEnd(51, 1, start + 50_000), round())
        assertEquals(listOf("E1"), rows().map { it.eventId })
        assertEquals(52, server.requestCount)
    }

    @Test
    fun gapsGrowToAnHourAndNothingIsDropped() {
        add("E1")
        val gaps = mutableListOf<Long>()
        repeat(12) {
            reply(503)
            val end = round()
            gaps += end.nextAt!! - now
            now = end.nextAt!!
        }
        assertEquals(
            listOf(30L, 60, 120, 240, 480, 960, 1920, 3600, 3600, 3600, 3600, 3600).map { it * 1000 },
            gaps,
        )
        assertEquals(12, rows().single().attempts)
        reply(200)
        assertEquals(1, round().sent)
        assertEquals(0, db.waiting().first)
    }

    @Test
    fun retryAfterIsHonouredWithinTheLimits() {
        add("E1")
        reply(429, "Retry-After" to "600")
        assertEquals(now + 600_000, round().nextAt)
        now += 600_000
        reply(429, "Retry-After" to "86400")
        assertEquals(now + 3_600_000, round().nextAt)
    }

    @Test
    fun aTurnSetBeforeTheClockWasSetBackComesNow() {
        add("E1")
        add("E2")
        val (e1, e2) = rows()
        // E1 waits 30 seconds. Then the phone's clock is set back a day: its turn is a day and 30 seconds away.
        db.failed(e1.id, 1, now + 30_000, now, Fail.SERVER.name)
        now -= day
        // E2 waits half an hour, by the clock as it is now.
        db.failed(e2.id, 1, now + 1_800_000, now, Fail.SERVER.name)
        reply(200)
        // No wait is longer than an hour: E1 goes now, and E2 keeps its turn.
        assertEquals(RoundEnd(1, 0, now + 1_800_000), round())
        assertEquals(listOf("E2" to now + 1_800_000), rows().map { it.eventId to it.nextAt })
        assertEquals("E1", server.takeRequest().headers["Idempotency-Key"])
    }

    @Test
    fun aClockSetBackDuringARoundBooksTheNextOneWithinTheHour() {
        add("E1")
        add("E2")
        // E2 waits half an hour.
        db.failed(rows().last().id, 1, now + 1_800_000, now, Fail.SERVER.name)
        // While E1 is on its way, the phone's clock is set back a day.
        answerAll { now -= day }
        val end = round()
        assertEquals(1, end.sent)
        // E2's turn is now a day and half an hour away: the next round comes within the hour, and brings it to then.
        assertEquals(now + 3_600_000, end.nextAt)
    }

    @Test
    fun aRoundThatFailsOnTheWayRecordsWhatItDidAndThrows() {
        add("E1")
        add("E2")
        databaseFails()
        reply(200)
        assertThrows(SQLiteException::class.java) { round() }
        // E1 reached the server before the list could not be changed: that is recorded. It stays on the list until the
        // list can be changed (the rounds that follow only take it off), and E2 waits untried.
        assertEquals(1, server.requestCount)
        assertEquals(SendStatus(lastOkAt = now), state())
        assertEquals(listOf("E1" to 0, "E2" to 0), rows().map { it.eventId to it.attempts })
    }

    @Test
    fun oneThatReachedTheServerIsNotSentAgainWhenItCouldNotBeTakenOffTheList() {
        add("E1")
        add("E2")
        now += 5_000
        val sentAt = now
        databaseFails()
        reply(200)
        assertThrows(SQLiteException::class.java) { round() }
        // A minute later the round only tries again to take E1 off the list. That fails too, and nothing is sent.
        now += 60_000
        assertThrows(SQLiteException::class.java) { round() }
        assertEquals(1, server.requestCount)
        assertEquals(listOf("E1" to 0, "E2" to 0), rows().map { it.eventId to it.attempts })
        // Once the list can be changed, E1 leaves it without a request, and its line says when it went. Then E2 goes.
        databaseWorksAgain()
        now += 60_000
        reply(200)
        assertEquals(RoundEnd(1, 0, null), round())
        assertEquals(listOf("E1", "E2"), List(2) { server.takeRequest().headers["Idempotency-Key"] })
        assertEquals(0, db.waiting().first)
        db.recentLog(10).single { it.eventId == "E1" }.let {
            assertEquals(LogResult.SENT, it.result)
            assertEquals(sentAt, it.sentAt)
            assertEquals(5_000L, it.tookMs)
            assertEquals(1, it.attempts)
        }
        assertEquals(SendStatus(lastOkAt = now), state())
    }

    @Test
    fun oneThatReachedTheServerHasItsLineMarkedSentOnceTheLogCanBeWritten() {
        add("E1")
        add("E2")
        now += 5_000
        val sentAt = now
        logFails()
        reply(200)
        // E1 leaves the list, but its line cannot say that it went.
        assertThrows(SQLiteException::class.java) { round() }
        assertEquals(listOf("E2"), rows().map { it.eventId })
        // A minute later the round only tries the line again. That fails too, and nothing is sent.
        now += 60_000
        assertThrows(SQLiteException::class.java) { round() }
        assertEquals(1, server.requestCount)
        assertEquals(LogResult.WAITING, db.recentLog(10).single { it.eventId == "E1" }.result)
        // Once the log can be written, E1's line says when it went, without a request. Then E2 goes.
        logWorksAgain()
        now += 60_000
        reply(200)
        assertEquals(RoundEnd(1, 0, null), round())
        assertEquals(listOf("E1", "E2"), List(2) { server.takeRequest().headers["Idempotency-Key"] })
        db.recentLog(10).single { it.eventId == "E1" }.let {
            assertEquals(LogResult.SENT, it.result)
            assertEquals(sentAt, it.sentAt)
            assertEquals(5_000L, it.tookMs)
            assertEquals(1, it.attempts)
        }
        assertEquals(LogResult.SENT, db.recentLog(10).single { it.eventId == "E2" }.result)
    }

    @Test
    fun whenRecordingFailsTooTheRoundsOwnFailureGoesOnWithIt() {
        add("E1")
        databaseFails()
        statusCannotBeWritten()
        reply(200)
        val e = assertThrows(SQLiteException::class.java) { round() }
        // The coroutines may hand on a copy of the failure, with the failure itself as its cause.
        val failure = generateSequence<Throwable>(e) { it.cause }.first { it.suppressed.isNotEmpty() }
        assertTrue(failure.suppressed.single() is IOException)
    }

    @Test
    fun aStatusThatCannotBeWrittenFailsTheRoundAfterTheListIsDone() {
        add("E1")
        statusCannotBeWritten()
        reply(200)
        assertThrows(IOException::class.java) { round() }
        // What reached the server is off the list, and its line says so.
        assertEquals(0, db.waiting().first)
        assertEquals(listOf(LogResult.SENT), db.recentLog(10).map { it.result })
    }

    @Test
    fun aPhoneThatDoesNotLetTheAppOnTheNetworkCountsAsNoAnswer() {
        // Android throws a SecurityException at the name lookup when this app may not use the network.
        val blocked = Webhook.client().newBuilder().proxy(Proxy.NO_PROXY).dns(object : Dns {
            override fun lookup(hostname: String): List<InetAddress> = throw SecurityException("no network for this app")
        }).build()
        engine = SendEngine(db, settings, status, engineBox, Webhook(blocked, { now }), { net }, { now })
        serve("https://hook.example.com/hook")
        add("E1")
        add("E2")
        assertEquals(RoundEnd(0, 1, now + 30_000), round())
        assertEquals(listOf(1, 0), rows().map { it.attempts })
        assertEquals(listOf(now + 30_000, now + 30_000), rows().map { it.nextAt })
        assertEquals(Fail.SILENT, state().last?.fail)
    }

    @Test
    fun anAddressWithoutEncryptionKeepsEverythingUntilItIsChanged() {
        // As an older build saved it, or a settings file brought it.
        serve("http://hook.example.com/hook")
        add("E1")
        add("E2")
        round()
        assertEquals(Fail.PLAIN, state().last?.fail)
        assertEquals("nothing is lost", 2, db.waiting().first)
        assertEquals(ServerTrouble.STUCK, state().trouble("http://hook.example.com/hook", 2, now))
        // Another address: what waited goes there.
        reply(200)
        reply(200)
        serve(server.url("/hook").toString())
        now += 60 * 60_000L
        assertEquals(2, round().sent)
        assertEquals(0, db.waiting().first)
        assertNull(state().failingSince)
    }

    @Test
    fun pausedOrWithoutAServerNothingGoes() {
        add("E1")
        serve(server.url("/hook").toString(), paused = true)
        assertEquals(RoundEnd(0, 0, null), round())
        serve(null)
        assertEquals(RoundEnd(0, 0, null), round())
        assertEquals(0, server.requestCount)
        assertEquals(1, db.waiting().first)
    }

    @Test
    fun pausingInTheMiddleOfARoundStopsItBeforeTheNextOne() {
        add("E1")
        add("E2")
        // The person pauses sending while the first one is on its way.
        answerAll { serve(server.url("/hook").toString(), paused = true) }
        assertEquals(RoundEnd(1, 0, null), round())
        assertEquals(1, server.requestCount)
        assertEquals(listOf("E2" to 0), db.due(now, 10).map { it.eventId to it.attempts })
    }

    @Test
    fun aNewServerInTheMiddleOfARoundStopsItAndTheRestGoToTheNewOne() {
        add("E1")
        add("E2")
        // Another server is saved while the first one is on its way.
        answerAll { if (it.url.encodedPath == "/hook") serve(server.url("/new").toString()) }
        val first = round()
        assertEquals(1, first.sent)
        assertTrue("the next round comes at once", first.nextAt!! <= now)
        assertEquals(RoundEnd(1, 0, null), round())
        assertEquals(listOf("/hook", "/new"), List(2) { server.takeRequest().url.encodedPath })
    }

    @Test
    fun aCancelledRoundRecordsWhatHappenedAndLeavesTheRestDue() {
        add("E1")
        add("E2")
        add("E3")
        val arrived = CountDownLatch(1)
        val answer = CountDownLatch(1)
        answerAll {
            arrived.countDown()
            answer.await(5, TimeUnit.SECONDS)
        }
        runBlocking {
            val job = launch(Dispatchers.IO) { engine.round() }
            assertTrue(arrived.await(5, TimeUnit.SECONDS))
            // Cancelled while the first one is on its way: it still counts, and the round stops after it.
            job.cancel()
            answer.countDown()
            job.join()
        }
        assertEquals(1, server.requestCount)
        assertEquals(SendStatus(lastOkAt = now), state())
        assertEquals(listOf("E2" to 0, "E3" to 0), db.due(now, 10).map { it.eventId to it.attempts })
    }

    @Test
    fun offlineOrBehindASignInPageWaitsWithoutCountingATry() {
        add("E1")
        net = NetNow.OFFLINE
        assertEquals(RoundEnd(0, 0, now + 60_000), round())
        assertEquals(0, rows().single().attempts)
        assertEquals(Fail.OFFLINE, state().last?.fail)
        now += 60_000
        net = NetNow.PORTAL
        assertEquals(RoundEnd(0, 0, now + 60_000), round())
        assertEquals(Fail.PORTAL, state().last?.fail)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun offlineTheOnesWhoseTurnComesWithinTheMinuteWaitWithTheOthers() {
        add("E1")
        add("E2")
        // E2 failed before, and its turn comes in 20 seconds.
        db.failed(rows().last().id, 1, now + 20_000, now - 30_000, Fail.SERVER.name)
        net = NetNow.OFFLINE
        // E1's turn has come, and the phone is offline. E2 does not wake the sender 20 seconds later: it waits the
        // minute with E1. No try is counted.
        assertEquals(RoundEnd(0, 0, now + 60_000), round())
        assertEquals(listOf("E1" to now + 60_000, "E2" to now + 60_000), rows().map { it.eventId to it.nextAt })
        assertEquals(listOf(0, 1), rows().map { it.attempts })
        assertEquals(0, server.requestCount)
    }

    @Test
    fun theKeyAndHeadersAreUnwrappedBeforeSending() {
        serve(server.url("/hook").toString(), key = "K7QF2M4X9RTD7Q2F", headers = listOf(Header("Authorization", "Bearer abc")))
        add("E1")
        reply(200)
        assertEquals(1, round().sent)
        val r = server.takeRequest()
        assertEquals("Bearer abc", r.headers["Authorization"])
        assertEquals(
            Signing.sign("K7QF2M4X9RTD7Q2F", now / 1000, """{"eventId":"E1"}""".toByteArray()),
            r.headers["X-PickyRelay-Signature"],
        )
    }

    @Test
    fun aKeyThatCanNeverBeUnwrappedStopsSendingUntilItIsEnteredAgain() {
        add("E1")
        // Wrapped with a key this phone no longer has.
        runBlocking { settings.update { Settings(destination = Destination(server.url("/hook").toString(), key = "x:lost")) } }
        assertEquals(RoundEnd(0, 0, null), round())
        state().let {
            assertEquals(Fail.SECRET, it.last?.fail)
            assertEquals(now, it.failingSince)
        }
        // A header value the same.
        val header = listOf(Header("Authorization", "x:lost"))
        runBlocking { settings.update { Settings(destination = Destination(server.url("/hook").toString(), headers = header)) } }
        assertEquals(RoundEnd(0, 0, null), round())
        assertEquals(Fail.SECRET, state().last?.fail)
        // And one that never was on this phone: the settings came from a file made without it (move/Mover).
        runBlocking { status.update { SendStatus() } }
        runBlocking { settings.update { Settings(destination = Destination(server.url("/hook").toString(), key = Destination.MISSING)) } }
        assertEquals(RoundEnd(0, 0, null), round())
        assertEquals(Fail.SECRET, state().last?.fail)
        runBlocking { status.update { SendStatus() } }
        val missing = listOf(Header("Authorization", Destination.MISSING))
        runBlocking { settings.update { Settings(destination = Destination(server.url("/hook").toString(), headers = missing)) } }
        assertEquals(RoundEnd(0, 0, null), round())
        assertEquals(Fail.SECRET, state().last?.fail)
        assertEquals(0, server.requestCount)
        assertEquals(listOf(0L to 0), rows().map { it.nextAt to it.attempts })
    }

    @Test
    fun aKeyStoreThatCannotBeUsedNowCountsNothingAndLooksAgainInAMinute() {
        serve(server.url("/hook").toString(), key = "K7QF2M4X9RTD7Q2F")
        add("E1")
        engineBox.unavailable = true
        assertEquals(RoundEnd(0, 0, now + 60_000), round())
        assertEquals(0, server.requestCount)
        assertEquals(listOf(0L to 0), rows().map { it.nextAt to it.attempts })
        assertEquals(SendStatus(), state())
    }

    @Test
    fun aKeyStoreThatStopsWorkingInTheMiddleOfARoundStopsIt() {
        add("E1")
        add("E2")
        answerAll { engineBox.unavailable = true }
        assertEquals(RoundEnd(1, 0, now + 60_000), round())
        assertEquals(1, server.requestCount)
        assertEquals(listOf("E2" to 0), rows().map { it.eventId to it.attempts })
        assertEquals(SendStatus(lastOkAt = now), state())
    }

    @Test
    fun oneThatCanNeverBeUnwrappedLeavesTheListAndTheRestGo() {
        add("E1", body = "x:lost")
        add("E2")
        reply(200)
        assertEquals(RoundEnd(1, 0, null), round())
        assertEquals("""{"eventId":"E2"}""", server.takeRequest().body!!.utf8())
        assertEquals(1, server.requestCount)
        assertEquals(0, db.waiting().first)
        val line = db.recentLog(10).first { it.eventId == "E1" }
        assertEquals(LogResult.NOT_SENT, line.result)
        assertEquals(Skip.UNREADABLE.name, line.reason)
    }

    @Test
    fun sendAgainNowWaitsForTheRoundThatIsSending() {
        add("E1")
        add("E2")
        noAnswer()
        runBlocking {
            val job = launch(Dispatchers.IO) { engine.round() }
            assertNotNull(server.takeRequest(5, TimeUnit.SECONDS))
            // The round is sending now. Had "send again now" not waited for it, the round would put them off afterwards.
            engine.allDueNow()
            job.join()
        }
        assertEquals(listOf("E1" to 1, "E2" to 0), db.due(now, 10).map { it.eventId to it.attempts })
    }

    @Test
    fun aNewServerWaitsForTheRoundAndStartsTheCountAgain() {
        runBlocking { status.update { SendStatus(lastOkAt = now - 1_000) } }
        add("E1")
        add("E2")
        noAnswer()
        runBlocking {
            val job = launch(Dispatchers.IO) { engine.round() }
            assertNotNull(server.takeRequest(5, TimeUnit.SECONDS))
            engine.newServer()
            job.join()
        }
        assertEquals(listOf(0 to 0L, 0 to 0L), rows().map { it.attempts to it.nextAt })
        assertEquals(listOf(null, null), rows().map { it.firstFailAt })
        // The old server's failures are forgotten; when a server last got one stays.
        assertEquals(SendStatus(lastOkAt = now - 1_000), state())
    }

    @Test
    fun aSuccessEndsTheFailingTime() {
        add("E1")
        reply(500)
        round()
        assertEquals(now, state().failingSince)
        now += 30_000
        reply(200)
        round()
        assertEquals(SendStatus(lastOkAt = now), state())
    }
}
