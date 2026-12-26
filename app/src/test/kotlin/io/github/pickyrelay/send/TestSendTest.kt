package io.github.pickyrelay.send

import io.github.pickyrelay.relay.Header
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketEffect
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

/** The test of the "send to" screen against a local server: what it sends, and what it finds out about the key. */
class TestSendTest {
    private lateinit var server: MockWebServer
    private val client = Webhook.client().newBuilder()
        .readTimeout(1, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.SECONDS)
        .build()
    private var net = NetNow.OK
    private var calls = 0
    private val key = "K7QF 2M4X 9RTD 7Q2F"

    private fun test() = TestSend(Webhook(client, onCall = { calls++ }), { net })

    private fun url() = server.url("/hook").toString()

    private fun RecordedRequest.text(): String = body?.utf8().orEmpty()

    /** A server that takes only what is signed with [key], as the example servers of the project do. */
    private fun checking(key: String) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val ts = request.headers["X-PickyRelay-Timestamp"]?.toLongOrNull() ?: return MockResponse.Builder().code(400).build()
                val right = Signing.sign(key, ts, request.body?.toByteArray() ?: ByteArray(0))
                val ok = request.headers["X-PickyRelay-Signature"] == right
                return MockResponse.Builder().code(if (ok) 204 else 401).body(if (ok) "" else "invalid signature").build()
            }
        }
    }

    private fun answering(code: Int) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = MockResponse.Builder().code(code).build()
        }
    }

    @Before
    fun start() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun stop() {
        server.close()
    }

    @Test
    fun aServerThatChecksTheKeyIsFoundToCheckIt() = runBlocking {
        checking(key)
        val result = test().run(Ready(url(), key, emptyList()))
        assertTrue("$result", result is Tested.Ok)
        assertEquals(true, (result as Tested.Ok).checksKey)
        assertTrue(result.tookMs >= 0)

        // Two went: the test itself, and the same made-up alert signed with a key that is not the server's.
        assertEquals(2, server.requestCount)
        assertEquals(2, calls)
        val first = server.takeRequest()
        val second = server.takeRequest()
        for (r in listOf(first, second)) {
            assertTrue("marked as a test: ${r.text()}", r.text().contains("\"test\":true"))
            assertTrue(r.text().contains(TestSend.TEST_FROM))
        }
        assertNotEquals(first.headers["X-PickyRelay-Signature"], second.headers["X-PickyRelay-Signature"])
        // Each is an alert of its own: a server that stores by id is not told the same one twice.
        assertNotEquals(first.headers["Idempotency-Key"], second.headers["Idempotency-Key"])
    }

    @Test
    fun aServerThatTakesAWrongKeyIsFoundNotToCheck() = runBlocking {
        answering(200)
        val result = test().run(Ready(url(), key, emptyList())) as Tested.Ok
        assertEquals(false, result.checksKey)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun withoutAKeyOneTestGoesAndNothingIsSaidAboutTheKey() = runBlocking {
        answering(204)
        val result = test().run(Ready(url(), null, listOf(Header("Authorization", "Bearer abc")))) as Tested.Ok
        assertNull(result.checksKey)
        assertEquals(1, server.requestCount)
        val r = server.takeRequest()
        assertNull(r.headers["X-PickyRelay-Signature"])
        assertEquals("Bearer abc", r.headers["Authorization"])
    }

    @Test
    fun aKeyOfSpacesOnlyCountsAsNoKey() = runBlocking {
        answering(204)
        val result = test().run(Ready(url(), "   ", emptyList())) as Tested.Ok
        assertNull(result.checksKey)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun aRefusedTestTellsWhyAndIsNotSentAgain() = runBlocking {
        server.enqueue(MockResponse.Builder().code(401).body("invalid signature").build())
        val result = test().run(Ready(url(), key, emptyList())) as Tested.Failed
        assertEquals(Fail.REFUSED, result.why.fail)
        assertEquals(401, result.why.code)
        assertEquals("invalid signature", result.why.said)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun noAnswerToTheSecondOneSaysNothingAboutTheKey() = runBlocking {
        server.enqueue(MockResponse.Builder().code(204).build())
        server.enqueue(MockResponse.Builder().code(200).onResponseStart(SocketEffect.CloseSocket()).build())
        val result = test().run(Ready(url(), key, emptyList())) as Tested.Ok
        assertNull(result.checksKey)
    }

    @Test
    fun withoutANetworkNothingIsSent() = runBlocking {
        answering(204)
        net = NetNow.OFFLINE
        assertEquals(Fail.OFFLINE, (test().run(Ready(url(), key, emptyList())) as Tested.Failed).why.fail)
        net = NetNow.PORTAL
        assertEquals(Fail.PORTAL, (test().run(Ready(url(), key, emptyList())) as Tested.Failed).why.fail)
        assertEquals(0, server.requestCount)
        assertEquals(0, calls)
    }

    @Test
    fun anAddressThatIsNoneFailsBeforeAnythingIsSent() = runBlocking {
        val result = test().run(Ready("not an address", null, emptyList())) as Tested.Failed
        assertEquals(Fail.FORMAT, result.why.fail)
        assertEquals(0, calls)
    }
}
