package io.github.pickyrelay.give

import io.github.pickyrelay.recipe.Recipes
import io.github.pickyrelay.send.NetCheck
import io.github.pickyrelay.send.NetNow
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

/** Posting a contribution and asking for its removal, against a local server: what is asked, and what the answers mean. */
class GiveClientTest {
    private lateinit var server: MockWebServer
    private var calls = 0
    private var netNow = NetNow.OK
    private val http = GiveClient.client().newBuilder().readTimeout(1, TimeUnit.SECONDS).callTimeout(5, TimeUnit.SECONDS).build()

    private val client: GiveClient
        get() = GiveClient(
            http, net = NetCheck { netNow }, onCall = { calls++ }, allowed = { it.host == server.hostName },
            gitHub = server.url("/gh/"), gitHubApi = server.url("/api/"),
        )
    private val place: GivePlace get() = GivePlace.forTests(REPOSITORY, server.url("/give"), CLIENT_ID)

    private val contribution = Contribution(
        app = "com.example.parcel", label = "Example Parcel", from = null, country = "KR", language = "ko",
        samples = listOf(Contribution.Sample("배송 안내", "○○○ 고객님의 상품이 오늘 17~19시에 도착할 예정입니다.")),
        removal = Contributions.markOf(SECRET),
    )

    private fun reply(code: Int, body: String = "", vararg headers: Pair<String, String>) {
        val b = MockResponse.Builder().code(code).body(body)
        for ((k, v) in headers) b.addHeader(k, v)
        server.enqueue(b.build())
    }

    private fun RecordedRequest.text(): String = body?.utf8().orEmpty()

    private fun RecordedRequest.json(): JsonObject = Recipes.json.parseToJsonElement(text()) as JsonObject

    private fun RecordedRequest.headerNames(): Set<String> = headers.names().map { it.lowercase() }.toSet()

    @Before
    fun start() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun stop() {
        server.close()
    }

    // ── without a name: the relay ──

    @Test
    fun postsWhatThePreviewShowedAndNothingAboutThePhone() {
        reply(201, """{"issue":128,"url":"https://elsewhere.example/issues/128"}""")
        assertEquals(GiveResult.Posted(128), client.post(place, contribution))
        assertEquals(1, calls)
        val asked = server.takeRequest()
        assertEquals("POST", asked.method)
        assertEquals("/give/v1/contributions", asked.url.encodedPath)
        assertNull("nothing is added to the address", asked.url.query)
        assertEquals("exactly the contribution", contribution.toJson(), asked.json())
        assertEquals(
            "only what HTTP itself needs",
            setOf("host", "connection", "accept-encoding", "user-agent", "content-type", "content-length"),
            asked.headerNames(),
        )
        assertEquals("the name of the app, without a version", "PickyRelay", asked.headers["User-Agent"])
        assertEquals("application/json; charset=utf-8", asked.headers["Content-Type"])
        // The page of the issue is made from the repository of this build, never from what the relay answered.
        assertEquals("https://github.com/example-org/example-repo/issues/128", place.issueUrl(128))
    }

    @Test
    fun anyOtherAnswerMeansItWasNotTaken() {
        for (code in listOf(200, 204, 301, 302, 307, 400, 404, 413, 415, 429, 500, 503)) {
            reply(code, """{"issue":128}""", "Location" to server.url("/elsewhere").toString(), "Retry-After" to "3600")
            assertEquals("answer $code", GiveResult.Busy, client.post(place, contribution))
            assertEquals("/give/v1/contributions", server.takeRequest().url.encodedPath)
        }
        assertEquals("an answer that points elsewhere is not followed, and nothing is tried twice", 12, server.requestCount)
        for (body in listOf("", "<html>", "[128]", """{"issue":"128"}""", """{"issue":0}""", """{"issue":-3}""", """{"issue":1.5}""", """{"issue":99999999999}""", """{"number":128}""")) {
            reply(201, body)
            assertEquals(body, GiveResult.Busy, client.post(place, contribution))
        }
        reply(201, """{"issue":128,"pad":"${"x".repeat(300_000)}"}""")
        assertEquals("an answer longer than an answer can be", GiveResult.Busy, client.post(place, contribution))
    }

    @Test
    fun withoutInternetNothingIsAsked() {
        for (now in listOf(NetNow.OFFLINE, NetNow.PORTAL)) {
            netNow = now
            assertEquals(GiveResult.Offline, client.post(place, contribution))
            assertEquals(GiveResult.Offline, client.askRemoval(place, 128, SECRET))
            assertNull(client.deviceCode(place))
            assertEquals(GiveResult.Offline, client.failed())
            assertEquals(Approval.Offline, client.approval(place, DeviceCode("d", "WDJB-MJHT", 900_000, 5_000)))
            assertEquals(GiveResult.Offline, client.postNamed(place, TOKEN, contribution))
        }
        assertEquals(0, server.requestCount)
        assertEquals(0, calls)
    }

    @Test
    fun noAnswerWhileThePhoneIsOnlineMeansThePlaceIsBusy() {
        val gone = place
        val client = client
        server.close()
        assertEquals(GiveResult.Busy, client.post(gone, contribution))
        assertEquals(GiveResult.Busy, client.askRemoval(gone, 128, SECRET))
        assertEquals("asking was counted, answered or not", 2, calls)
    }

    @Test
    fun everyRequestSaysWhichOfTheTwoPlacesItGoesTo() {
        // The screen that tells where the app connects counts the relay and GitHub apart: GitHub is a place only
        // for a person who posts under their own GitHub name.
        val hosts = mutableListOf<GiveHost>()
        val counting = GiveClient(
            http, net = NetCheck { netNow }, onCall = { hosts += it }, allowed = { it.host == server.hostName },
            gitHub = server.url("/gh/"), gitHubApi = server.url("/api/"),
        )
        repeat(5) { reply(500) }
        counting.post(place, contribution)
        counting.askRemoval(place, 128, SECRET)
        assertEquals(listOf(GiveHost.RELAY, GiveHost.RELAY), hosts)
        counting.deviceCode(place)
        counting.approval(place, DeviceCode("d", "WDJB-MJHT", 900_000, 5_000))
        counting.postNamed(place, TOKEN, contribution)
        assertEquals(listOf(GiveHost.RELAY, GiveHost.RELAY, GiveHost.GITHUB, GiveHost.GITHUB, GiveHost.GITHUB), hosts)
        assertEquals(
            listOf("/give/v1/contributions", "/give/v1/removals", "/gh/login/device/code", "/gh/login/oauth/access_token", "/api/repos/$REPOSITORY/issues"),
            List(5) { server.takeRequest().url.encodedPath },
        )
    }

    @Test
    fun onlySecureAddressesAreAsked() {
        val strict = GiveClient(http, onCall = { calls++ }, gitHub = server.url("/gh/"), gitHubApi = server.url("/api/"))
        assertEquals("the local server speaks plain http", GiveResult.Busy, strict.post(place, contribution))
        assertEquals(GiveResult.Busy, strict.askRemoval(place, 128, SECRET))
        assertNull(strict.deviceCode(place))
        assertEquals(GiveResult.Busy, strict.postNamed(place, TOKEN, contribution))
        assertEquals(0, server.requestCount)
        assertEquals(0, calls)
        assertEquals("a build that names no place asks nobody", GiveResult.Busy, client.post(GivePlace.NONE, contribution))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun asksForRemovalWithTheSecret() {
        reply(200, """{"asked":true}""")
        assertEquals(GiveResult.Asked, client.askRemoval(place, 128, SECRET))
        val asked = server.takeRequest()
        assertEquals("POST", asked.method)
        assertEquals("/give/v1/removals", asked.url.encodedPath)
        assertEquals("""{"issue":128,"secret":"$SECRET"}""", asked.text())
        assertEquals(setOf("host", "connection", "accept-encoding", "user-agent", "content-type", "content-length"), asked.headerNames())

        reply(410, """{"error":"gone"}""")
        assertEquals("a maintainer already deleted it", GiveResult.Gone, client.askRemoval(place, 128, SECRET))
        for ((code, body) in listOf(404 to """{"error":"not-found"}""", 200 to """{"asked":false}""", 200 to "", 200 to """{"asked":"true"}""", 503 to """{"error":"busy"}""", 302 to "")) {
            reply(code, body)
            assertEquals("$code $body", GiveResult.Busy, client.askRemoval(place, 128, SECRET))
        }
    }

    // ── with the person's GitHub name ──

    @Test
    fun asksGitHubForACode() {
        reply(200, """{"device_code":"3584d83530557fdd1f46af8289938c8ef79f9dc5","user_code":"WDJB-MJHT","verification_uri":"https://elsewhere.example/device","expires_in":900,"interval":5}""")
        val code = checkNotNull(client.deviceCode(place))
        assertEquals("WDJB-MJHT", code.user)
        assertEquals("3584d83530557fdd1f46af8289938c8ef79f9dc5", code.device)
        assertEquals(900_000L, code.lastsMs)
        assertEquals(5_000L, code.everyMs)
        val asked = server.takeRequest()
        assertEquals("POST", asked.method)
        assertEquals("/gh/login/device/code", asked.url.encodedPath)
        assertEquals("client_id=$CLIENT_ID", asked.text())
        assertEquals("application/json", asked.headers["Accept"])
        assertEquals(setOf("host", "connection", "accept-encoding", "user-agent", "content-type", "content-length", "accept"), asked.headerNames())
        // The page the person types the code on is always GitHub's own, whatever the answer named.
        assertEquals("https://github.com/login/device", GiveClient.CODE_PAGE)
    }

    @Test
    fun anAnswerThatIsNoCodeGivesNone() {
        val good = """"device_code":"abc","user_code":"WDJB-MJHT","expires_in":900,"interval":5"""
        val bad = listOf(
            404 to "{$good}",
            200 to "",
            200 to "<html>",
            200 to """{"error":"device_flow_disabled"}""",
            200 to """{"user_code":"WDJB-MJHT","expires_in":900}""",
            200 to """{"device_code":"","user_code":"WDJB-MJHT","expires_in":900}""",
            200 to """{"device_code":"abc","user_code":"<b>WDJB</b>","expires_in":900}""",
            200 to """{"device_code":"abc","user_code":"see https://elsewhere.example","expires_in":900}""",
            200 to """{"device_code":"abc","user_code":"WDJB-MJHT","expires_in":5}""",
            200 to """{"device_code":"abc","user_code":"WDJB-MJHT"}""",
        )
        for ((code, body) in bad) {
            reply(code, body)
            assertNull("$code $body", client.deviceCode(place))
        }
        // How often to ask stays within what is polite, whatever the answer says.
        reply(200, """{"device_code":"abc","user_code":"WDJB-MJHT","expires_in":900000,"interval":0}""")
        val fast = checkNotNull(client.deviceCode(place))
        assertEquals(1_000L, fast.everyMs)
        assertEquals(30 * 60_000L, fast.lastsMs)
        reply(200, """{"device_code":"abc","user_code":"WDJB-MJHT","expires_in":900}""")
        assertEquals(5_000L, checkNotNull(client.deviceCode(place)).everyMs)
        assertNull("a build without a client id cannot ask", client.deviceCode(GivePlace.forTests(REPOSITORY, server.url("/give"), null)))
    }

    @Test
    fun asksWhetherThePersonApproved() {
        val code = DeviceCode("3584d835", "WDJB-MJHT", 900_000, 5_000)
        reply(200, """{"error":"authorization_pending","error_description":"…"}""")
        assertEquals(Approval.NotYet, client.approval(place, code))
        val asked = server.takeRequest()
        assertEquals("/gh/login/oauth/access_token", asked.url.encodedPath)
        assertEquals("client_id=$CLIENT_ID&device_code=3584d835&grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Adevice_code", asked.text())
        assertEquals("application/json", asked.headers["Accept"])

        reply(200, """{"error":"slow_down","interval":10}""")
        assertEquals(Approval.Slower, client.approval(place, code))
        reply(200, """{"error":"expired_token"}""")
        assertEquals(Approval.Late, client.approval(place, code))
        reply(200, """{"error":"access_denied"}""")
        assertEquals(Approval.No, client.approval(place, code))
        for ((status, body) in listOf(200 to """{"error":"device_flow_disabled"}""", 200 to """{"error":"incorrect_client_credentials"}""", 200 to "", 500 to "", 200 to """{"access_token":"has spaces in it and is no token"}""", 200 to """{"access_token":""}""")) {
            reply(status, body)
            assertEquals("$status $body", Approval.Busy, client.approval(place, code))
        }
        reply(200, """{"access_token":"$TOKEN","token_type":"bearer","expires_in":28800,"refresh_token":"ghr_never_kept","scope":""}""")
        val yes = client.approval(place, code)
        assertTrue(yes is Approval.Yes)
        assertEquals(TOKEN, (yes as Approval.Yes).token)
    }

    @Test
    fun opensTheIssueAsThePerson() {
        reply(201, """{"number":131,"html_url":"https://elsewhere.example/issues/131"}""")
        assertEquals(GiveResult.Posted(131), client.postNamed(place, TOKEN, contribution))
        val asked = server.takeRequest()
        assertEquals("POST", asked.method)
        assertEquals("/api/repos/example-org/example-repo/issues", asked.url.encodedPath)
        assertEquals("Bearer $TOKEN", asked.headers["Authorization"])
        assertEquals("application/vnd.github+json", asked.headers["Accept"])
        assertNotNull(asked.headers["X-GitHub-Api-Version"])
        val body = asked.json()
        assertEquals("the same issue the relay would open, and nothing more", setOf("title", "body"), body.keys)
        assertEquals(Contributions.issueTitle(contribution), (body["title"] as JsonPrimitive).content)
        assertEquals(Contributions.issueBody(contribution, named = true), (body["body"] as JsonPrimitive).content)
        assertFalse("the removal secret never leaves with a contribution", SECRET in asked.text())

        for ((code, said) in listOf(401 to "", 403 to """{"message":"Resource not accessible by integration"}""", 404 to "", 410 to "", 422 to "", 201 to """{"number":"131"}""", 201 to "", 302 to "")) {
            reply(code, said)
            assertEquals("$code $said", GiveResult.Busy, client.postNamed(place, TOKEN, contribution))
        }
    }

    @Test
    fun theTokenGoesToGitHubsApiOnly() {
        reply(201, """{"issue":128}""")
        reply(200, """{"asked":true}""")
        client.post(place, contribution)
        client.askRemoval(place, 128, SECRET)
        repeat(2) { assertNull(server.takeRequest().headers["Authorization"]) }
        // The real places: GitHub itself, and nothing else.
        val real = GiveClient(http, net = NetCheck { NetNow.OFFLINE })
        assertEquals(GiveResult.Offline, real.postNamed(GivePlace.of(REPOSITORY, "https://give.example.org", CLIENT_ID), TOKEN, contribution))
        assertEquals("https://github.com/", "https://github.com/".toHttpUrl().toString())
    }

    companion object {
        const val REPOSITORY = "example-org/example-repo"
        const val CLIENT_ID = "Iv23liEXAMPLEclientid"
        const val SECRET = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8"
        const val TOKEN = "ghu_EXAMPLEexampleEXAMPLEexampleEXAMPLE"
    }
}
