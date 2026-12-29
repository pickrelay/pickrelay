package io.github.pickyrelay.send

import io.github.pickyrelay.relay.Header
import kotlinx.coroutines.CancellationException
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketEffect
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketAddress
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory

/** contracts/signing.md against a local server: what is sent, and when it counts as received. */
class WebhookTest {
    private lateinit var server: MockWebServer
    private val now = 1_797_639_247_000L
    private val client = Webhook.client().newBuilder()
        .readTimeout(1, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.SECONDS)
        .build()
    private val id = "01JF8M300000000000000TEST1"
    private val body = """{"schema":1,"eventId":"01JF8M300000000000000TEST1","text":"입금 안내"}""".toByteArray()

    private fun hook(rule: SheetRule = SheetRule.GOOGLE) = Webhook(client, { now }, rule)

    private fun url(path: String = "/hook") = server.url(path).toString()

    private fun reply(code: Int, text: String = "", vararg headers: Pair<String, String>) {
        val b = MockResponse.Builder().code(code).body(text)
        for ((k, v) in headers) b.addHeader(k, v)
        server.enqueue(b.build())
    }

    private fun RecordedRequest.bytes(): ByteArray = body?.toByteArray() ?: ByteArray(0)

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
    fun sendsTheHeadersAndTheSignatureOfTheContract() {
        reply(204)
        val sent = hook().send(Ready(url(), "K7QF 2M4X 9RTD 7Q2F", emptyList()), id, body)
        assertEquals(Sent.Ok(204), sent)
        val r = server.takeRequest()
        assertEquals("POST", r.method)
        assertEquals("application/json; charset=utf-8", r.headers["Content-Type"])
        assertEquals("PickyRelay", r.headers["User-Agent"])
        assertEquals(id, r.headers["Idempotency-Key"])
        assertEquals("1797639247", r.headers["X-PickyRelay-Timestamp"])
        assertEquals(Signing.sign("K7QF2M4X9RTD7Q2F", 1797639247, body), r.headers["X-PickyRelay-Signature"])
        assertArrayEquals(body, r.bytes())
    }

    @Test
    fun noKeyMeansNoSignature() {
        reply(200)
        assertEquals(Sent.Ok(200), hook().send(Ready(url(), null, emptyList()), id, body))
        assertNull(server.takeRequest().headers["X-PickyRelay-Signature"])
        reply(200)
        hook().send(Ready(url(), " \n ", emptyList()), id, body)
        assertNull(server.takeRequest().headers["X-PickyRelay-Signature"])
    }

    @Test
    fun theirHeadersGoAsEnteredButTheAppKeepsItsOwn() {
        reply(200)
        val own = listOf(
            Header("Authorization", "Bearer abc"),
            Header(" user-agent ", "MyPhone"),
            Header("X-PickyRelay-Signature", "v1=forged"),
            Header("content-type", "text/plain"),
            Header("Idempotency-Key", "other"),
            Header("X-Extra", "값"),
        )
        hook().send(Ready(url(), "K7QF2M4X9RTD7Q2F", own), id, body)
        val r = server.takeRequest()
        assertEquals("Bearer abc", r.headers["Authorization"])
        assertEquals(listOf("MyPhone"), r.headers.values("User-Agent"))
        assertEquals(listOf(Signing.sign("K7QF2M4X9RTD7Q2F", 1797639247, body)), r.headers.values("X-PickyRelay-Signature"))
        assertEquals("application/json; charset=utf-8", r.headers["Content-Type"])
        assertEquals(listOf(id), r.headers.values("Idempotency-Key"))
        assertEquals("값", r.headers["X-Extra"])
    }

    @Test
    fun aHeaderHttpCannotCarryIsAFailureNotASendWithoutIt() {
        assertEquals(Fail.HEADER, (hook().send(Ready(url(), null, listOf(Header("X-A", "a\r\nX-B: b"))), id, body) as Sent.Failed).fail)
        assertEquals(Fail.HEADER, (hook().send(Ready(url(), null, listOf(Header("Bad Name", "v"))), id, body) as Sent.Failed).fail)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun aBadAddressIsAFormatFailure() {
        for (u in listOf("ftp://example.com/x", "example.com/hook", "")) {
            assertEquals(u, Fail.FORMAT, (hook().send(Ready(u, null, emptyList()), id, body) as Sent.Failed).fail)
        }
    }

    @Test
    fun redirectsAreNotFollowed() {
        reply(302, "", "Location" to "/elsewhere")
        val sent = hook().send(Ready(url(), null, emptyList()), id, body) as Sent.Failed
        assertEquals(Fail.MOVED, sent.fail)
        assertEquals(302, sent.code)
        assertEquals(url("/elsewhere"), sent.movedTo)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun onlyTwoHundredsCount() {
        val cases = listOf(
            401 to Fail.REFUSED, 403 to Fail.REFUSED, 404 to Fail.PATH, 405 to Fail.PATH,
            500 to Fail.SERVER, 503 to Fail.SERVER, 418 to Fail.OTHER, 400 to Fail.OTHER,
        )
        for ((code, fail) in cases) {
            reply(code, "  no thanks  ")
            val sent = hook().send(Ready(url(), null, emptyList()), id, body) as Sent.Failed
            assertEquals("$code", fail, sent.fail)
            assertEquals(code, sent.code)
            assertEquals("no thanks", sent.said)
        }
        reply(299)
        assertEquals(Sent.Ok(299), hook().send(Ready(url(), null, emptyList()), id, body))
    }

    @Test
    fun retryAfterInSecondsIsKept() {
        reply(503, "", "Retry-After" to "120")
        assertEquals(120L, (hook().send(Ready(url(), null, emptyList()), id, body) as Sent.Failed).retryAfterSec)
    }

    @Test
    fun noAnswerInTimeIsSilent() {
        server.enqueue(MockResponse.Builder().code(200).headersDelay(3, TimeUnit.SECONDS).build())
        // A real clock here: the wait is measured, and the client gives up after 1 second.
        val sent = Webhook(client, System::currentTimeMillis).send(Ready(url(), null, emptyList()), id, body) as Sent.Failed
        assertEquals(Fail.SILENT, sent.fail)
        assertNull(sent.code)
        assertTrue(sent.unreached)
        assertTrue("waited ${sent.waitedSec}", (sent.waitedSec ?: 0) in 1..2)
    }

    @Test
    fun nothingListeningIsClosed() {
        val port = ServerSocket(0).use { it.localPort }
        val sent = hook().send(Ready("http://127.0.0.1:$port/hook", null, emptyList()), id, body) as Sent.Failed
        assertEquals(Fail.CLOSED, sent.fail)
        assertTrue(sent.unreached)
    }

    @Test
    fun aPhoneThatDoesNotLetTheAppOnTheNetworkIsNoAnswerNotACrash() {
        // Android throws a SecurityException at the name lookup when this app may not use the network. The client
        // lets it through, as it does with anything that is not an IOException.
        val blocked = client.newBuilder().proxy(Proxy.NO_PROXY).dns(object : Dns {
            override fun lookup(hostname: String): List<InetAddress> = throw SecurityException("no network for this app")
        }).build()
        val sent = Webhook(blocked, { now }).send(Ready(url(), null, emptyList()), id, body) as Sent.Failed
        assertEquals(Fail.SILENT, sent.fail)
        assertNull(sent.code)
        assertTrue(sent.unreached)
        assertEquals(0, sent.waitedSec)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun aCancelledSendGoesThroughAsCancelled() {
        val cancelled = client.newBuilder().addInterceptor(object : Interceptor {
            override fun intercept(chain: Interceptor.Chain): Response = throw CancellationException("the round was cancelled")
        }).build()
        assertThrows(CancellationException::class.java) {
            Webhook(cancelled, { now }).send(Ready(url(), null, emptyList()), id, body)
        }
        assertEquals(0, server.requestCount)
    }

    /** A client that finds only [names], at the test server; any other name is not found. */
    private fun homeClient(names: Set<String> = setOf("nas.lan", "files.example.com"), sockets: SocketFactory? = null): OkHttpClient {
        val b = client.newBuilder()
            .proxy(Proxy.NO_PROXY)
            .dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> =
                    if (hostname in names) listOf(InetAddress.getByName(server.hostName)) else throw UnknownHostException("not found")
            })
        if (sockets != null) b.socketFactory(sockets)
        return b.build()
    }

    /** Sockets that never get through: no way from here to that computer. */
    private object NoWayThere : SocketFactory() {
        override fun createSocket(): Socket = object : Socket() {
            override fun connect(endpoint: SocketAddress?, timeout: Int) {
                throw SocketTimeoutException("connect timed out")
            }
        }

        override fun createSocket(host: String?, port: Int): Socket = createSocket()

        override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket = createSocket()

        override fun createSocket(host: InetAddress?, port: Int): Socket = createSocket()

        override fun createSocket(address: InetAddress?, port: Int, localAddress: InetAddress?, localPort: Int): Socket = createSocket()
    }

    @Test
    fun withoutEncryptionNothingLeavesForAServerOutsideTheHome() {
        var calls = 0
        val asked = mutableListOf<String>()
        val watched = client.newBuilder().proxy(Proxy.NO_PROXY).dns(object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                asked += hostname
                return listOf(InetAddress.getByName(server.hostName))
            }
        }).build()
        val hook = Webhook(watched, { now }, onCall = { calls++ })
        val outside = Ready("http://files.example.com:${server.port}/hook", "key", listOf(Header("Authorization", "secret")))
        assertEquals(Sent.Failed(Fail.PLAIN), hook.send(outside, id, body))
        assertEquals("not even its name is looked up", emptyList<String>(), asked)
        assertEquals(0, calls)
        assertEquals(0, server.requestCount)
        // The same server under a name of the home network takes it.
        reply(204)
        assertEquals(Sent.Ok(204), hook.send(Ready("http://nas.lan:${server.port}/hook", null, emptyList()), id, body))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun aHomeServerThatCannotBeReachedFromHereIsHome() {
        // Its name is not found: the phone is not on the home network.
        val notFound = Webhook(homeClient(), { now }).send(Ready("http://printer.lan/hook", null, emptyList()), id, body) as Sent.Failed
        assertEquals(Fail.HOME, notFound.fail)
        // Found, but there is no way to it from here.
        val noWay = Webhook(homeClient(sockets = NoWayThere), { now })
        assertEquals(Fail.HOME, (noWay.send(Ready("http://nas.lan:${server.port}/hook", null, emptyList()), id, body) as Sent.Failed).fail)
        // The same on the internet is no answer, and a name not found there is a wrong address.
        assertEquals(Fail.SILENT, (noWay.send(Ready("https://files.example.com:${server.port}/hook", null, emptyList()), id, body) as Sent.Failed).fail)
        assertEquals(Fail.ADDRESS, (noWay.send(Ready("https://other.example.com/hook", null, emptyList()), id, body) as Sent.Failed).fail)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun aHomeServerThatWasReachedButDidNotAnswerIsSilent() {
        server.enqueue(MockResponse.Builder().code(200).headersDelay(3, TimeUnit.SECONDS).build())
        // A real clock here: the wait is measured, and the client gives up after 1 second.
        val late = Webhook(homeClient(), System::currentTimeMillis).send(Ready("http://nas.lan:${server.port}/hook", null, emptyList()), id, body) as Sent.Failed
        assertEquals(Fail.SILENT, late.fail)
        assertTrue("waited ${late.waitedSec}", (late.waitedSec ?: 0) in 1..2)
        // The answer was cut off.
        server.enqueue(MockResponse.Builder().code(200).onResponseStart(SocketEffect.CloseSocket()).build())
        val cut = Webhook(homeClient(), { now }).send(Ready("http://nas.lan:${server.port}/hook", null, emptyList()), id, body) as Sent.Failed
        assertEquals(Fail.SILENT, cut.fail)
        assertTrue(cut.unreached)
    }

    @Test
    fun aNameAndPasswordInTheAddressGoAsBasicSignInAndNotInTheAddress() {
        val sentTo = mutableListOf<HttpUrl>()
        val watching = client.newBuilder().addInterceptor(object : Interceptor {
            override fun intercept(chain: Interceptor.Chain): Response {
                sentTo += chain.request().url
                return chain.proceed(chain.request())
            }
        }).build()
        val withUser = server.url("/hook").newBuilder().username("me").password("pä ss:word").build().toString()
        reply(200)
        assertEquals(Sent.Ok(200), Webhook(watching, { now }).send(Ready(withUser, null, emptyList()), id, body))
        val basic = "Basic " + Base64.getEncoder().encodeToString("me:pä ss:word".toByteArray(Charsets.UTF_8))
        assertEquals(listOf(basic), server.takeRequest().headers.values("Authorization"))
        assertEquals(url(), sentTo.single().toString())

        // An Authorization header the person entered goes instead.
        reply(200)
        Webhook(watching, { now }).send(Ready(withUser, null, listOf(Header(" authorization: ", "Bearer abc"))), id, body)
        assertEquals(listOf("Bearer abc"), server.takeRequest().headers.values("Authorization"))

        // Where the server says to go is shown without them.
        reply(302, "", "Location" to "/elsewhere")
        assertEquals(url("/elsewhere"), (hook().send(Ready(withUser, null, emptyList()), id, body) as Sent.Failed).movedTo)
        reply(301, "", "Location" to "http://me:pw@example.com/new")
        assertEquals("http://example.com/new", (hook().send(Ready(withUser, null, emptyList()), id, body) as Sent.Failed).movedTo)
    }

    @Test
    fun aHeaderNameIsAnHttpTokenAndOneColonAtItsEndIsDropped() {
        reply(200)
        val own = listOf(Header(" Authorization: ", "Bearer abc"), Header("Content-Length:", "5"), Header("X-My_Header.1", "a"))
        assertEquals(Sent.Ok(200), hook().send(Ready(url(), null, own), id, body))
        val r = server.takeRequest()
        assertEquals("Bearer abc", r.headers["Authorization"])
        assertEquals(listOf(body.size.toString()), r.headers.values("Content-Length"))
        assertEquals("a", r.headers["X-My_Header.1"])

        assertTrue(Webhook.appOnly("Content-Length:"))
        assertTrue(Webhook.appOnly(" x-pickyrelay-anything: "))
        assertFalse(Webhook.appOnly("Authorization:"))
        val signs = "!#\$%&'*+-.^_`|~"
        assertEquals("b", Webhook.headers(id, 1, null, listOf(Header(signs, "b")))?.get(signs))
        for (name in listOf("X(1)", "X/Y", "X@Y", "Na,me", "X;Y", "X=Y", "\"X\"", "X::", "[X]", "{X}", "X?", "X\\Y", "Námé", ":")) {
            assertNull(name, Webhook.headers(id, 1, null, listOf(Header(name, "v"))))
            assertEquals(name, Fail.HEADER, (hook().send(Ready(url(), null, listOf(Header(name, "v"))), id, body) as Sent.Failed).fail)
        }
        assertEquals(1, server.requestCount)
    }

    private fun sheetRule() = SheetRule(
        isSheet = { it.encodedPath == "/macros/s/abc/exec" },
        isAnswer = { it.encodedPath == "/answer" },
    )

    @Test
    fun aGoogleSheetGetsTheSignatureInTheAddressAndItsAnswerIsRead() {
        reply(302, "", "Location" to "/answer?user_content_key=k1")
        reply(200, """ {"ok": true, "rows": 2} """)
        val own = listOf(Header("Authorization", "Bearer abc"))
        val start = url("/macros/s/abc/exec?a=1&pickyrelay_ts=5#top")
        val sent = hook(sheetRule()).send(Ready(start, "K7QF2M4X9RTD7Q2F", own), id, body)
        assertEquals(Sent.Ok(200), sent)

        val post = server.takeRequest()
        val sig = Signing.sign("K7QF2M4X9RTD7Q2F", 1797639247, body)
        assertEquals("POST", post.method)
        assertEquals("1", post.url.queryParameter("a"))
        assertEquals(listOf("1797639247"), post.url.queryParameterValues("pickyrelay_ts"))
        assertEquals(listOf(sig), post.url.queryParameterValues("pickyrelay_sig"))
        assertTrue(post.url.encodedQuery!!.contains("pickyrelay_sig=v1%3D"))
        assertEquals(sig, post.headers["X-PickyRelay-Signature"])
        assertEquals("Bearer abc", post.headers["Authorization"])

        val get = server.takeRequest()
        assertEquals("GET", get.method)
        assertEquals("/answer", get.url.encodedPath)
        assertEquals("k1", get.url.queryParameter("user_content_key"))
        assertNull(get.headers["X-PickyRelay-Signature"])
        assertNull(get.headers["Authorization"])
        assertEquals(0, get.bytes().size)
    }

    @Test
    fun aGoogleSheetCountsOnlyWithOkTrue() {
        val dest = Ready(url("/macros/s/abc/exec"), null, emptyList())
        // The script ran and answered, but did not take it (a wrong key, for example): refused, with what it said.
        for (answer in listOf("""{"ok":false}""", """{"ok":"true"}""", """[{"ok":true}]""", """{"error":"bad signature"}""")) {
            reply(200, answer)
            val sent = hook(sheetRule()).send(dest, id, body) as Sent.Failed
            assertEquals(answer, Fail.REFUSED, sent.fail)
            assertEquals(answer, 200, sent.code)
            assertEquals(answer, answer, sent.said)
        }
        // Not the script's answer: a sign-in page, or more than one JSON value.
        for (answer in listOf("<html>Sign in</html>", """{"ok":true} trailing""")) {
            reply(200, answer)
            assertEquals(answer, Fail.SHEET, (hook(sheetRule()).send(dest, id, body) as Sent.Failed).fail)
        }
        // Redirected to a sign-in page instead of the answer.
        reply(302, "", "Location" to "/signin")
        assertEquals(Fail.SHEET, (hook(sheetRule()).send(dest, id, body) as Sent.Failed).fail)
        // Without a key, nothing is added to the address.
        reply(200, """{"ok":true}""")
        assertEquals(Sent.Ok(200), hook(sheetRule()).send(dest, id, body))
        val last = generateSequence { server.takeRequest(1, TimeUnit.SECONDS) }.last()
        assertNull(last.url.queryParameter("pickyrelay_sig"))
    }

    @Test
    fun aGoogleSheetThatIsNotOpenToEveryoneIsLockedAndNotAServerThatRefused() {
        val dest = Ready(url("/macros/s/abc/exec"), null, emptyList())
        // Deployed for "Only me" or for "Anyone with a Google account", Google answers the send itself: 401 and a page
        // of its own, not a redirect to a sign-in page and never the script's JSON (seen on a real sheet, 2026-12-28).
        for (code in listOf(401, 403)) {
            reply(code, "<!DOCTYPE html><html lang=\"ko\"><head><title>Page not found</title></head></html>")
            val sent = hook(sheetRule()).send(dest, id, body) as Sent.Failed
            assertEquals(Fail.SHEET, sent.fail)
            assertEquals(code, sent.code)
        }
        // The same, where the answer is read after Google's redirect.
        reply(302, "", "Location" to "/answer")
        reply(401, "<html>")
        assertEquals(Fail.SHEET, (hook(sheetRule()).send(dest, id, body) as Sent.Failed).fail)
        // A wrong address of a sheet and Google in trouble are not "locked".
        reply(404, "<html>")
        assertEquals(Fail.PATH, (hook(sheetRule()).send(dest, id, body) as Sent.Failed).fail)
        reply(500, "<html>")
        assertEquals(Fail.SERVER, (hook(sheetRule()).send(dest, id, body) as Sent.Failed).fail)
        // A server that is not a sheet keeps the meaning of 401: it refused.
        reply(401, "no")
        assertEquals(Fail.REFUSED, (hook(sheetRule()).send(Ready(url(), null, emptyList()), id, body) as Sent.Failed).fail)
    }

    @Test
    fun theRealSheetRuleIsGoogleOverHttpsOnly() {
        fun u(s: String) = okhttp3.HttpUrl.Companion.run { s.toHttpUrl() }
        assertTrue(SheetRule.GOOGLE.isSheet(u("https://script.google.com/macros/s/x/exec")))
        assertEquals(false, SheetRule.GOOGLE.isSheet(u("http://script.google.com/macros/s/x/exec")))
        assertEquals(false, SheetRule.GOOGLE.isSheet(u("https://script.google.com.example.com/x")))
        assertTrue(SheetRule.GOOGLE.isAnswer(u("https://script.googleusercontent.com/macros/echo?x=1")))
        assertEquals(false, SheetRule.GOOGLE.isAnswer(u("https://accounts.google.com/signin")))
    }
}
