package io.github.pickyrelay.relay

import io.github.pickyrelay.recipe.Book
import io.github.pickyrelay.recipe.Channel
import io.github.pickyrelay.recipe.Incoming
import io.github.pickyrelay.recipe.RecipeChoices
import io.github.pickyrelay.recipe.RepoFiles
import io.github.pickyrelay.security.PlainSecretBox
import io.github.pickyrelay.security.unwrapString
import io.github.pickyrelay.send.NetNow
import io.github.pickyrelay.send.SendEngine
import io.github.pickyrelay.send.SendStatus
import io.github.pickyrelay.send.Webhook
import io.github.pickyrelay.store.JsonFile
import io.github.pickyrelay.store.LogResult
import io.github.pickyrelay.store.LogRow
import io.github.pickyrelay.store.RelayDb
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * What comes in is read with the recipes in use and goes out as the contract says (contracts/event): with the recipes
 * of this repository and the test texts next to them. The only server is a local one.
 */
@RunWith(RobolectricTestRunner::class)
class RecipeIntakeTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var db: RelayDb
    private lateinit var settings: JsonFile<Settings>
    private lateinit var intake: Intake
    private val box = PlainSecretBox()
    private val seoul = ZoneId.of("Asia/Seoul")
    private var now = RepoFiles.iso("2026-12-22T12:00:00+09:00")
    private var ids = 0
    private var handed = 0L
    private val book = Book(1, LocalDate.parse("2026-12-22"), RepoFiles.recipeFolders.map(RepoFiles::recipe))
    private val bank = RepoFiles.bank.recipe
    private val card = checkNotNull(book[CARD]).recipe
    private val messenger = checkNotNull(book[MESSENGER]).recipe
    private val cases = RepoFiles.cases(File(RepoFiles.root, "recipes/kr/bank/tests.json"))
    private val server = Destination("https://example.com/hook")

    @Before
    fun setUp() {
        db = RelayDb(RuntimeEnvironment.getApplication(), box, null)
        settings = JsonFile(File(tmp.root, "settings.json"), Settings.serializer()) { Settings() }
        intake = Intake(
            db, settings, box, wake = {}, clock = { now }, zone = { seoul },
            newId = { "01JF8M30000000000000" + (100_000 + ids++) }, recipes = { book },
        )
    }

    @After
    fun close() = db.close()

    private fun choose(s: Settings) = runBlocking { settings.update { s } }

    /** The bank recipe in use, with texts and app notifications turned on as "only chosen". */
    private fun withBank(
        rows: Set<String>? = null, way: Way = Way.BOTH, details: Boolean = true, original: Boolean = true, once: Boolean = true,
    ): Settings {
        val use = RecipeChoices.choose(bank, null, rows, way, details, original, once, readsTexts = true)
        return RecipeChoices.put(Settings(destination = server), use, textsOn = true, appsOn = true)
    }

    /** Hands [m] in the way the readers do: the sender or the app is looked at first, and the words only when chosen. */
    private suspend fun handIn(m: Incoming, hidden: Boolean = false): Intake.Took? {
        val s = settings.read()
        val id = ++handed
        return when (m.via) {
            Channel.SMS -> {
                val chosen = Chooser.textChosen(s, m.from.orEmpty())
                intake.texts(listOf(TextHandIn(mms = false, id = id, from = m.from, receivedAt = m.receivedAt, chosen = chosen, body = m.text.takeIf { chosen })))
                null
            }
            Channel.PUSH -> {
                val pkg = checkNotNull(m.app)
                intake.appOpened(pkg, "key$id", m.receivedAt, false, Opened(m.title, m.text, hidden, m.receivedAt), Chooser.forApp(s, pkg))
            }
        }
    }

    private fun text(from: String, body: String, at: Long = now) = Incoming(Channel.SMS, from, null, null, body, at)

    private fun alert(app: String, title: String?, body: String?, at: Long = now) = Incoming(Channel.PUSH, null, app, title, body, at)

    private fun waiting(): List<JsonObject> = db.due(Long.MAX_VALUE, 1000).map { Json.parseToJsonElement(box.unwrapString(it.body)!!).jsonObject }

    private fun lastLine(): LogRow = db.recentLog(1000).maxBy { it.id }

    private fun recipeOf(event: JsonObject): String? = (event.getValue("recipe") as? JsonObject)?.getValue("id")?.jsonPrimitive?.content

    private fun case(name: String) = cases.first { it.name == name }

    // ── the bank recipe ──

    @Test
    fun everyTestTextOfTheBankRecipeGoesOutAsItsTestsSay() = runBlocking {
        choose(withBank(once = false))
        var details = 0
        for (case in cases) {
            val before = waiting().size
            handIn(case.incoming)
            val sent = waiting().drop(before)
            when (case.read) {
                "details" -> {
                    val event = sent.single()
                    assertEquals(case.name, BANK, recipeOf(event))
                    assertEquals(case.name, bank.version, event.getValue("recipe").jsonObject.getValue("version").jsonPrimitive.int)
                    assertEquals(case.name, case.parsed, event.getValue("parsed").jsonObject)
                    assertEquals(case.name, "transaction.v1", event.getValue("parsed").jsonObject.getValue("type").jsonPrimitive.content)
                    assertEquals(case.name, case.incoming.text, event.getValue("raw").jsonObject.getValue("text").jsonPrimitive.content)
                    assertEquals(case.name, listOf("schema", "eventId", "test", "recipe", "parsed", "raw"), event.keys.toList())
                    assertTrue(case.name, lastLine().let { it.details && it.original && it.result == LogResult.WAITING })
                    details++
                }
                "original" -> {
                    val event = sent.single()
                    assertEquals(case.name, BANK, recipeOf(event))
                    assertFalse(case.name, "parsed" in event)
                    assertEquals(case.name, case.incoming.text, event.getValue("raw").jsonObject.getValue("text").jsonPrimitive.content)
                    assertTrue(case.name, lastLine().let { !it.details && it.original })
                }
                "filtered" -> {
                    assertTrue(case.name, sent.isEmpty())
                    assertEquals(case.name, Skip.NOT_KIND.name, lastLine().reason)
                }
                else -> {
                    // Not a sender or an app of the recipe: it was never opened.
                    assertTrue(case.name, sent.isEmpty())
                    assertTrue(case.name, lastLine().reason in setOf(Skip.NOT_SENDER.name, Skip.NOT_APP.name))
                }
            }
        }
        assertTrue("the tests hold texts with details", details > 50)
    }

    /** Step 4 is done when the deposits of the four banks reach the server as transaction.v1. */
    @Test
    fun theDepositsOfTheFourBanksReachTheServerAsTransactions() = runBlocking {
        val web = MockWebServer()
        web.start()
        try {
            choose(withBank().copy(destination = Destination(web.url("/hook").toString())))
            val deposits = listOf("nh", "kb", "woori", "ibk").map { bankId ->
                cases.first { it.incoming.via == Channel.SMS && it.parsed?.get("institution")?.jsonPrimitive?.content == bankId }
            }
            for (case in deposits) handIn(case.incoming)

            val status = JsonFile(File(tmp.root, "status.json"), SendStatus.serializer()) { SendStatus() }
            val client = Webhook.client().newBuilder().readTimeout(2, TimeUnit.SECONDS).build()
            val engine = SendEngine(db, settings, status, box, Webhook(client, { now }), { NetNow.OK }, { now })
            repeat(deposits.size) { web.enqueue(MockResponse.Builder().code(200).build()) }
            engine.round()

            assertEquals(deposits.size, web.requestCount)
            val got = deposits.map { Json.parseToJsonElement(web.takeRequest().body!!.utf8()).jsonObject }
            assertEquals(listOf("nh", "kb", "woori", "ibk"), got.map { it.getValue("parsed").jsonObject.getValue("institution").jsonPrimitive.content })
            for ((event, case) in got.zip(deposits)) {
                val parsed = event.getValue("parsed").jsonObject
                assertEquals("transaction.v1", parsed.getValue("type").jsonPrimitive.content)
                assertEquals("in", parsed.getValue("direction").jsonPrimitive.content)
                assertEquals(case.parsed, parsed)
                assertEquals(BANK, recipeOf(event))
                assertFalse(event.getValue("test").jsonPrimitive.boolean)
            }
            assertTrue("nothing waits any more", waiting().isEmpty())
            assertEquals(deposits.size, db.sentByRecipe(BANK, 0))
            assertEquals(0, db.sentByRecipe(CARD, 0))
        } finally {
            web.close()
        }
    }

    @Test
    fun whatTheRecipeDoesNotWantGoesOnlyWhenThePersonChoseTheSenderByHand() = runBlocking {
        val ad = text("15882100", "(광고) 12월 적금 행사 안내")

        choose(withBank())
        handIn(ad)
        assertTrue(waiting().isEmpty())
        assertEquals(LogResult.NOT_SENT, lastLine().result)
        assertEquals(Skip.NOT_KIND.name, lastLine().reason)

        // The same sender chosen by hand too: a recipe's filter is never a limit of the app.
        choose(withBank().let { it.copy(texts = it.texts.copy(picked = setOf("1588-2100"))) })
        handIn(ad)
        waiting().single().let { event ->
            assertEquals(JsonNull, event.getValue("recipe"))
            assertFalse("parsed" in event)
            assertEquals("(광고) 12월 적금 행사 안내", event.getValue("raw").jsonObject.getValue("text").jsonPrimitive.content)
        }

        // With all texts read, the recipe only adds how its own texts are read.
        choose(withBank().let { it.copy(texts = it.texts.copy(mode = Mode.ALL)) })
        handIn(ad)
        handIn(case("nh-deposit").incoming)
        val sent = waiting()
        assertEquals(3, sent.size)
        assertEquals(JsonNull, sent[1].getValue("recipe"))
        assertEquals(BANK, recipeOf(sent[2]))
        assertTrue("parsed" in sent[2])
    }

    @Test
    fun theDetailsAndTheOriginalTextGoAsThePersonSetThem() = runBlocking {
        val deposit = case("nh-deposit").incoming

        choose(withBank(details = true, original = false))
        handIn(deposit)
        waiting().single().let { event ->
            assertEquals(listOf("schema", "eventId", "test", "recipe", "parsed"), event.keys.toList())
            assertEquals(BANK, recipeOf(event))
        }
        assertTrue(lastLine().let { it.details && !it.original })

        choose(withBank(details = false, original = true))
        handIn(deposit)
        waiting().last().let { event ->
            assertEquals(listOf("schema", "eventId", "test", "recipe", "raw"), event.keys.toList())
            assertEquals(BANK, recipeOf(event))
        }
        assertTrue(lastLine().let { !it.details && it.original })
    }

    /** One of the two is always sent (screen 2): a text no rule reads goes as it arrived, whatever is set. */
    @Test
    fun aTextNoRuleReadsIsNotDropped() = runBlocking {
        choose(withBank(details = true, original = false))
        val withdrawal = case("nh-withdrawal")
        assertEquals("original", withdrawal.read)
        handIn(withdrawal.incoming)
        waiting().single().let { event ->
            assertEquals(BANK, recipeOf(event))
            assertFalse("parsed" in event)
            assertEquals(withdrawal.incoming.text, event.getValue("raw").jsonObject.getValue("text").jsonPrimitive.content)
        }
    }

    @Test
    fun onlyTheChosenBanksAreRead() = runBlocking {
        choose(withBank(rows = setOf("woori")))
        handIn(case("nh-deposit").incoming)
        assertTrue(waiting().isEmpty())
        assertEquals("the sender is not chosen: its words were not opened", Skip.NOT_SENDER.name, lastLine().reason)

        handIn(cases.first { it.incoming.via == Channel.SMS && it.parsed?.get("institution")?.jsonPrimitive?.content == "woori" }.incoming)
        assertEquals("woori", waiting().single().getValue("parsed").jsonObject.getValue("institution").jsonPrimitive.content)
    }

    // ── the same transaction as a text and as an app notification ──

    @Test
    fun theSameTransactionThatComesBothWaysGoesOnce() = runBlocking {
        val twins = cases.filter { it.parsed?.get("dedupeKey")?.jsonPrimitive?.content == "abcdbe4332dbc4f0093422990d7960c9" }
        val asText = twins.first { it.incoming.via == Channel.SMS }.incoming
        val asAlert = twins.first { it.incoming.via == Channel.PUSH }.incoming
        choose(withBank())

        handIn(asText)
        assertEquals(1, waiting().size)
        handIn(asAlert)
        assertEquals("the notification is the twin of the text", 1, waiting().size)
        lastLine().let {
            assertEquals(LogResult.NOT_SENT, it.result)
            assertEquals(Skip.DUPLICATE.name, it.reason)
            assertEquals(Intake.VIA_APP, it.via)
        }

        // The same text once more is another alert of its own way: the bank sent it twice.
        handIn(asText)
        assertEquals(2, waiting().size)
        handIn(asAlert)
        assertEquals("and its notification is the twin of that one", 2, waiting().size)

        // A day later nothing is remembered.
        now += 25L * 60 * 60 * 1000
        handIn(asAlert)
        assertEquals(3, waiting().size)
        handIn(asText)
        assertEquals("now the text is the twin", 3, waiting().size)
        assertEquals(Intake.VIA_TEXT, lastLine().via)
        assertEquals(Skip.DUPLICATE.name, lastLine().reason)
    }

    @Test
    fun bothGoWhenThePersonTurnedOnceOff() = runBlocking {
        val twins = cases.filter { it.parsed?.get("dedupeKey")?.jsonPrimitive?.content == "abcdbe4332dbc4f0093422990d7960c9" }
        choose(withBank(once = false))
        for (twin in twins) handIn(twin.incoming)
        assertEquals(2, waiting().size)
    }

    /** Without the balance in it, a key may be shared by two different transactions: nothing is held back by it. */
    @Test
    fun aKeyWithoutTheBalanceHoldsNothingBack() = runBlocking {
        val asText = case("nh-deposit-no-balance").incoming
        val asAlert = alert("nh.smart.nhcok", "입출금 알림", asText.text, asText.receivedAt)
        choose(withBank())
        handIn(asText)
        handIn(asAlert)
        val keys = waiting().map { it.getValue("parsed").jsonObject.getValue("dedupeKey").jsonPrimitive.content }
        assertEquals("both carry the same key, and both go", 2, keys.size)
        assertEquals(keys[0], keys[1])
    }

    // ── the other two recipes ──

    @Test
    fun aCardAppsNotificationGoesAsItArrivedWithTheRecipesName() = runBlocking {
        val use = RecipeChoices.chooseSources(card, null, setOf(RecipeUse.app("com.shcard.smartpay")), readsTexts = true)
        choose(RecipeChoices.put(Settings(destination = server), use, appsOn = true))

        handIn(alert("com.shcard.smartpay", "결제 알림", "12,000원 승인 김밥집 12/19 14:22"))
        waiting().single().let { event ->
            assertEquals(listOf("schema", "eventId", "test", "recipe", "raw"), event.keys.toList())
            assertEquals(CARD, recipeOf(event))
            assertEquals("com.shcard.smartpay", event.getValue("raw").jsonObject.getValue("app").jsonPrimitive.content)
        }
        // A card app of the recipe the person did not tick is not read.
        handIn(alert("com.kbcard.cxh.appcard", "결제 알림", "5,000원 승인"))
        assertEquals(1, waiting().size)
        assertEquals(Skip.NOT_APP.name, lastLine().reason)
    }

    @Test
    fun aMessengerSendsOnlyTheChosenChats() = runBlocking {
        val use = RecipeChoices.chooseSources(messenger, null, setOf(RecipeUse.app("com.kakao.talk")), readsTexts = true)
        val chosen = RecipeChoices.put(Settings(destination = server), use, appsOn = true)

        // Before a chat is chosen nothing of the messenger goes.
        choose(chosen.copy(onlyTitles = mapOf("com.kakao.talk" to emptySet())))
        handIn(alert("com.kakao.talk", "토요 등산 모임", "김민지 : 이번 주는 쉬어 갑니다"))
        assertTrue(waiting().isEmpty())
        assertEquals(Skip.NOT_KIND.name, lastLine().reason)

        choose(chosen.copy(onlyTitles = mapOf("com.kakao.talk" to setOf("토요 등산 모임"))))
        handIn(alert("com.kakao.talk", "토요 등산 모임", "김민지 : 이번 주는 쉬어 갑니다"))
        waiting().single().let { event ->
            assertEquals(MESSENGER, recipeOf(event))
            assertEquals("토요 등산 모임", event.getValue("raw").jsonObject.getValue("title").jsonPrimitive.content)
        }
        handIn(alert("com.kakao.talk", "김민지", "내일 몇 시에 볼까?"))
        assertEquals("a chat that was not chosen stays on the phone", 1, waiting().size)
        assertEquals(Skip.NOT_KIND.name, lastLine().reason)

        // Android hid the words: nobody can tell which chat it is.
        handIn(alert("com.kakao.talk", "카카오톡", "Sensitive notification content hidden"), hidden = true)
        assertEquals(1, waiting().size)
        assertEquals(Skip.NOT_KIND.name, lastLine().reason)
    }

    @Test
    fun theChosenTitlesHoldForAnAppChosenByHandToo() = runBlocking {
        choose(
            Settings(
                apps = Reading(Mode.PICKED, setOf("com.example.shop")),
                onlyTitles = mapOf("com.example.shop" to setOf("New order")),
                keep = Keeping(on = true),
                destination = server,
            ),
        )
        val took = handIn(alert("com.example.shop", "Sale", "Everything half price"))
        assertEquals("kept, since keeping is on, but not sent", Intake.Took(queued = false, kept = true), took)
        assertEquals(Skip.NOT_KIND.name, lastLine().reason)
        handIn(alert("com.example.shop", "New order", "Order 1024"))
        assertEquals(JsonNull, waiting().single().getValue("recipe"))
    }

    @Test
    fun aBankNotificationAndroidHidGoesMarkedAsHidden() = runBlocking {
        choose(withBank())
        handIn(alert("com.kbstar.kbbank", "KB스타뱅킹", "Sensitive notification content hidden"), hidden = true)
        waiting().single().let { event ->
            assertEquals(BANK, recipeOf(event))
            assertFalse("parsed" in event)
            val raw = event.getValue("raw").jsonObject
            assertTrue(raw.getValue("redacted").jsonPrimitive.boolean)
            assertEquals(JsonNull, raw.getValue("text"))
        }
        assertTrue(lastLine().redacted)
    }

    @Test
    fun withoutTheRecipeTheSenderGoesAsChosenByHand() = runBlocking {
        // A recipe in use that the list no longer has reads nothing: only what was chosen by hand goes.
        val gone = RecipeUse(id = "kr.gone.recipe", senders = setOf("15880000"))
        choose(Settings(texts = Reading(Mode.PICKED, setOf("1588-2100")), recipes = listOf(gone), destination = server))
        handIn(text("15882100", "농협 입금10원"))
        assertEquals(JsonNull, waiting().single().getValue("recipe"))
        handIn(text("15880000", "hello"))
        assertEquals(1, waiting().size)
        assertEquals(Skip.NOT_KIND.name, lastLine().reason)
        assertNotNull(lastLine())
        assertNull(lastLine().eventId)
    }

    private companion object {
        const val BANK = "kr.bank.transactions"
        const val CARD = "kr.card.payments"
        const val MESSENGER = "global.messenger.chat"
    }
}
