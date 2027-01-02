package io.github.pickyrelay.give

import io.github.pickyrelay.recipe.Recipes
import io.github.pickyrelay.send.NetCheck
import io.github.pickyrelay.send.NetNow
import io.github.pickyrelay.store.JsonFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.concurrent.TimeUnit

/** Posting from the button to "my contributions", against a local server. */
@RunWith(RobolectricTestRunner::class)
class GiverTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var given: JsonFile<GivenList>
    private lateinit var scope: CoroutineScope
    private var netNow = NetNow.OK
    private var clock = 1_000L
    private val http = GiveClient.client().newBuilder().readTimeout(2, TimeUnit.SECONDS).callTimeout(5, TimeUnit.SECONDS).build()

    private val draft = Draft("com.example.parcel", "Example Parcel", "KR", "ko", "배송 안내", "○○○ 고객님의 상품이 오늘 도착할 예정입니다.")

    private fun giver(clientId: String? = GiveClientTest.CLIENT_ID, elapsed: () -> Long = { System.nanoTime() / 1_000_000 }): Giver {
        val place = GivePlace.forTests(GiveClientTest.REPOSITORY, server.url("/give"), clientId)
        val client = GiveClient(
            http, net = NetCheck { netNow }, allowed = { it.host == server.hostName },
            gitHub = server.url("/gh/"), gitHubApi = server.url("/api/"),
        )
        return Giver({ place }, { client }, { given }, scope, now = { clock }, elapsed = elapsed)
    }

    private fun reply(code: Int, body: String = "") = server.enqueue(MockResponse.Builder().code(code).body(body).build())

    /** The state the giver comes to rest in: the first that is neither "sending" nor (unless [code]) "waiting for the code". */
    private fun settled(giver: Giver, code: Boolean = false): GiveState = runBlocking {
        withTimeout(20_000) { giver.state.first { it != GiveState.Sending && (code || it !is GiveState.Code) } }
    }

    private fun list(): List<Given> = runBlocking { given.read().items }

    private fun body(): JsonObject = Recipes.json.parseToJsonElement(server.takeRequest().body!!.utf8()) as JsonObject

    @Before
    fun start() {
        server = MockWebServer()
        server.start()
        given = JsonFile(File(tmp.root, "contributions.json"), GivenList.serializer()) { GivenList() }
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    @After
    fun stop() {
        scope.cancel()
        server.close()
    }

    @Test
    fun postedWithoutANameItIsRememberedWithItsSecret() {
        reply(201, """{"issue":128}""")
        val giver = giver()
        assertEquals(GiveState.Idle, giver.state.value)
        giver.post(draft)
        assertEquals(GiveState.Sent(128), settled(giver))

        val sent = body()
        assertEquals("push", (sent["via"] as JsonPrimitive).content)
        assertNull("what was sent is a contribution the relay takes", Contributions.problem(sent))
        val item = list().single()
        assertEquals(Given(128, 1_000L, "com.example.parcel", "Example Parcel", "배송 안내", draft.text, named = false, secret = item.secret), item)
        assertTrue(Contributions.isSecret(item.secret))
        assertEquals("only the mark of the secret left the phone", Contributions.markOf(item.secret), (sent["removal"] as JsonPrimitive).content)
        assertFalse(item.secret in sent.toString())
    }

    @Test
    fun aTextIsPostedWithItsSenderAndRememberedWithIt() {
        reply(201, """{"issue":130}""")
        val giver = giver()
        giver.post(Draft(app = null, label = "농협은행", "KR", "ko", title = null, text = "농협 입금58,214원 ○○○", from = "15882100"))
        assertEquals(GiveState.Sent(130), settled(giver))

        val sent = body()
        assertNull("what was sent is a contribution the relay takes", Contributions.problem(sent))
        assertEquals("sms", (sent["via"] as JsonPrimitive).content)
        assertEquals("15882100", (sent["from"] as JsonPrimitive).content)
        assertFalse("whose number it is stays on the phone", "app" in sent || "label" in sent || "농협은행" in sent.toString())
        val item = list().single()
        assertEquals(Given(130, 1_000L, "15882100", "농협은행", null, "농협 입금58,214원 ○○○", secret = item.secret, from = "15882100"), item)
    }

    @Test
    fun everyContributionHasItsOwnSecret() {
        reply(201, """{"issue":128}""")
        reply(201, """{"issue":129}""")
        val giver = giver()
        giver.post(draft)
        settled(giver)
        giver.reset()
        giver.post(draft.copy(title = null))
        assertEquals(GiveState.Sent(129), settled(giver))
        val items = list()
        assertEquals("the newest first", listOf(129, 128), items.map { it.issue })
        assertTrue(items[0].secret != items[1].secret)
        assertNull(items[0].title)
    }

    @Test
    fun whenItIsNotTakenNothingIsRemembered() {
        reply(429, """{"error":"busy"}""")
        val giver = giver()
        giver.post(draft)
        assertEquals(GiveState.Failed(GiveFail.BUSY), settled(giver))
        assertEquals(emptyList<Given>(), list())

        netNow = NetNow.OFFLINE
        giver.post(draft)
        assertEquals(GiveState.Failed(GiveFail.OFFLINE), settled(giver))
        giver.postNamed(draft)
        assertEquals(GiveState.Failed(GiveFail.OFFLINE), settled(giver))
        assertEquals("without internet nothing was asked", 1, server.requestCount)
        assertEquals(emptyList<Given>(), list())
    }

    @Test
    fun whatIsNoContributionNeverLeaves() {
        val giver = giver()
        for (bad in listOf(draft.copy(text = "조회 https://example.com/t/1"), draft.copy(text = ""), draft.copy(label = ""), draft.copy(country = "Korea"), draft.copy(title = "two\nlines"))) {
            giver.post(bad)
            assertEquals(GiveState.Failed(GiveFail.BUSY), settled(giver))
            giver.postNamed(bad)
            assertEquals(GiveState.Failed(GiveFail.BUSY), settled(giver))
        }
        assertEquals(0, server.requestCount)
    }

    @Test
    fun postedWithTheGitHubNameAfterThePersonApproved() {
        reply(200, """{"device_code":"dev-1","user_code":"WDJB-MJHT","expires_in":900,"interval":1}""")
        reply(200, """{"error":"authorization_pending"}""")
        reply(200, """{"access_token":"${GiveClientTest.TOKEN}","token_type":"bearer"}""")
        reply(201, """{"number":131}""")
        val giver = giver()
        giver.postNamed(draft)
        assertEquals(GiveState.Code("WDJB-MJHT", 15), settled(giver, code = true))
        assertEquals(GiveState.Sent(131), settled(giver))

        assertEquals("/gh/login/device/code", server.takeRequest().url.encodedPath)
        assertEquals("/gh/login/oauth/access_token", server.takeRequest().url.encodedPath)
        assertEquals("/gh/login/oauth/access_token", server.takeRequest().url.encodedPath)
        val posted = server.takeRequest()
        assertEquals("/api/repos/example-org/example-repo/issues", posted.url.encodedPath)
        assertEquals("Bearer ${GiveClientTest.TOKEN}", posted.headers["Authorization"])
        val item = list().single()
        assertEquals(131, item.issue)
        assertTrue(item.named)
        // The issue carries the mark of the secret the phone kept, so it can be removed like any other.
        val issue = (Recipes.json.parseToJsonElement(posted.body!!.utf8()) as JsonObject)["body"] as JsonPrimitive
        assertTrue(issue.content.trimEnd().endsWith(Contributions.markLine(Contributions.markOf(item.secret))))
        assertFalse("the token is not kept", GiveClientTest.TOKEN in File(tmp.root, "contributions.json").readText())
    }

    @Test
    fun aCodeThatRanOutOrWasRefused() {
        reply(200, """{"device_code":"dev-1","user_code":"WDJB-MJHT","expires_in":900,"interval":1}""")
        reply(200, """{"error":"expired_token"}""")
        val giver = giver()
        giver.postNamed(draft)
        assertEquals(GiveState.Failed(GiveFail.LATE), settled(giver))

        // The person said no on GitHub: back to the preview.
        reply(200, """{"device_code":"dev-2","user_code":"ABCD-EFGH","expires_in":900,"interval":1}""")
        reply(200, """{"error":"access_denied"}""")
        giver.postNamed(draft)
        assertEquals(GiveState.Code("ABCD-EFGH", 15), settled(giver, code = true))
        assertEquals(GiveState.Idle, runBlocking { withTimeout(20_000) { giver.state.first { it !is GiveState.Code && it != GiveState.Sending } } })
        assertEquals(emptyList<Given>(), list())
    }

    @Test
    fun theCodeIsNotAskedAboutAfterItsTime() {
        reply(200, """{"device_code":"dev-1","user_code":"WDJB-MJHT","expires_in":60,"interval":1}""")
        // The phone's clock since start: the code's minute is over by the first time the app would ask.
        var at = 0L
        val giver = giver(elapsed = { at.also { at += 61_000 } })
        giver.postNamed(draft)
        assertEquals(GiveState.Failed(GiveFail.LATE), settled(giver))
        assertEquals("only the code was asked for", 1, server.requestCount)
    }

    @Test
    fun aCodeGitHubDoesNotGive() {
        reply(200, """{"error":"device_flow_disabled"}""")
        val giver = giver()
        giver.postNamed(draft)
        assertEquals(GiveState.Failed(GiveFail.BUSY), settled(giver))
        // A build without a client id has no such button; pressed all the same, nothing is asked.
        val without = giver(clientId = null)
        without.postNamed(draft)
        assertEquals(GiveState.Failed(GiveFail.BUSY), settled(without))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun cancelledWhileTheCodeWaitsNothingMoreIsAsked() {
        reply(200, """{"device_code":"dev-1","user_code":"WDJB-MJHT","expires_in":900,"interval":1}""")
        val giver = giver()
        giver.postNamed(draft)
        assertEquals(GiveState.Code("WDJB-MJHT", 15), settled(giver, code = true))
        giver.reset()
        assertEquals(GiveState.Idle, giver.state.value)
        Thread.sleep(1_500)
        assertEquals("GitHub was not asked whether it was approved", 1, server.requestCount)
        assertEquals(GiveState.Idle, giver.state.value)
    }

    @Test
    fun onlyOneIsOnItsWayAtATime() {
        reply(200, """{"device_code":"dev-1","user_code":"WDJB-MJHT","expires_in":900,"interval":1}""")
        val giver = giver()
        giver.postNamed(draft)
        settled(giver, code = true)
        giver.post(draft)
        giver.postNamed(draft)
        assertEquals(GiveState.Code("WDJB-MJHT", 15), giver.state.value)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun askingForRemovalIsRemembered() {
        reply(201, """{"issue":128}""")
        val giver = giver()
        giver.post(draft)
        settled(giver)
        val secret = list().single().secret

        reply(503, """{"error":"busy"}""")
        assertFalse(runBlocking { giver.askRemoval(128) })
        assertFalse(list().single().removalAsked)

        reply(200, """{"asked":true}""")
        assertTrue(runBlocking { giver.askRemoval(128) })
        assertTrue(list().single().removalAsked)
        assertFalse(list().single().gone)
        server.takeRequest()
        server.takeRequest()
        assertEquals("""{"issue":128,"secret":"$secret"}""", server.takeRequest().body!!.utf8())

        reply(410, """{"error":"gone"}""")
        assertTrue(runBlocking { giver.askRemoval(128) })
        assertTrue(list().single().gone)
        assertFalse("what is not on the list is not asked about", runBlocking { giver.askRemoval(999) })
        assertEquals(4, server.requestCount)
    }
}
