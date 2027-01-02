package io.github.pickyrelay.shots

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.LocaleList
import android.os.Looper
import android.telephony.TelephonyManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Live
import io.github.pickyrelay.app.Prefs
import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.app.World
import io.github.pickyrelay.give.Contributions
import io.github.pickyrelay.give.GiveClient
import io.github.pickyrelay.give.GivePlace
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.give.Given
import io.github.pickyrelay.give.GivenList
import io.github.pickyrelay.recipe.ListKeys
import io.github.pickyrelay.recipe.ListSource
import io.github.pickyrelay.recipe.RecipeBook
import io.github.pickyrelay.recipe.RecipeChoices
import io.github.pickyrelay.recipe.Recipes
import io.github.pickyrelay.recipe.RepoFiles
import io.github.pickyrelay.relay.Keeping
import io.github.pickyrelay.relay.KeptWords
import io.github.pickyrelay.relay.Reading
import io.github.pickyrelay.relay.RecipeUse
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.relay.Way
import io.github.pickyrelay.security.PlainSecretBox
import io.github.pickyrelay.security.wrapString
import io.github.pickyrelay.sms.FakeSmsStore
import io.github.pickyrelay.sms.FakeTextProvider
import io.github.pickyrelay.sms.Texts
import io.github.pickyrelay.send.ConnectionLog
import io.github.pickyrelay.send.NetCheck
import io.github.pickyrelay.send.NetNow
import io.github.pickyrelay.store.StoreJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Contributing a format with the real app behind the screens (9 → 13 → 15, and for a text 14 → 52 → 13 → 15): what the preview shows is what leaves,
 * and what was posted is on the list. Nothing here leaves the test: the relay and GitHub are a server this test runs
 * itself. Both editions run it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-xhdpi")
class GiveScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app: Application = RuntimeEnvironment.getApplication()
    private val server = MockWebServer()
    private val shop = "com.example.shop"
    private val chat = "com.example.chat"
    private val talk = "com.kakao.talk"
    private val asked = CopyOnWriteArrayList<Pair<String, String>>()
    private val DAY = 24 * 60 * 60_000L

    /** What GitHub says when it is asked whether the person approved: "not yet" this many times, then yes. */
    @Volatile
    private var notYet = 1

    /** What the relay answers to a contribution. */
    @Volatile
    private var relayAnswer: MockResponse = MockResponse.Builder().code(201).body("""{"issue":128}""").build()

    /** What the relay answers when it is asked to have a contribution removed. */
    @Volatile
    private var removalAnswer: MockResponse = MockResponse.Builder().code(200).body("""{"asked":true}""").build()

    private lateinit var relay: Relay
    private lateinit var world: World

    private val korean: Context by lazy {
        val config = Configuration(compose.activity.resources.configuration).apply { setLocales(LocaleList.forLanguageTags("ko")) }
        compose.activity.createConfigurationContext(config)
    }

    @Before
    fun setUp() {
        val work = androidx.work.Configuration.Builder()
            .setExecutor(SynchronousExecutor())
            .setTaskExecutor(SynchronousExecutor())
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(app, work)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.url.encodedPath
                asked += path to request.body?.utf8().orEmpty()
                fun json(code: Int, body: String) = MockResponse.Builder().code(code).body(body).build()
                return when (path) {
                    "/give/v1/contributions" -> relayAnswer
                    "/give/v1/removals" -> removalAnswer
                    "/gh/login/device/code" -> json(200, """{"device_code":"dev-1","user_code":"WDJB-MJHT","verification_uri":"https://elsewhere.example/device","expires_in":900,"interval":1}""")
                    "/gh/login/oauth/access_token" ->
                        if (notYet-- > 0) json(200, """{"error":"authorization_pending"}""") else json(200, """{"access_token":"ghu_EXAMPLEexampleEXAMPLEexampleEXAMPLE","token_type":"bearer"}""")
                    "/api/repos/example-org/example-repo/issues" -> json(201, """{"number":131}""")
                    else -> json(404, "")
                }
            }
        }
        server.start()
        start(named = true)
    }

    /**
     * The real app of a build that takes contributions at this test's server.
     *
     * @param keys the build takes recipe lists signed with these keys ([newList])
     */
    private fun start(named: Boolean, takes: Boolean = true, keys: ListKeys? = null) {
        Relay.forgetForTests()
        val place = if (takes) GivePlace.forTests("example-org/example-repo", server.url("/give"), if (named) "Iv23liEXAMPLEclientid" else null) else GivePlace.NONE
        val client = GiveClient(
            net = NetCheck { NetNow.OK },
            onCall = { host -> ConnectionLog.count(app, Relay.placeOf(host)) },
            allowed = { it.host == server.hostName },
            gitHub = server.url("/gh/"),
            gitHubApi = server.url("/api/"),
        )
        val lists = if (keys == null) ListSource.NONE else ListSource(null, listOf(keys.publicKey))
        relay = Relay.forTests(app, PlainSecretBox(), listSource = lists, givePlace = place, giveClient = client)
        world = World(Prefs(app), live = Live(app))
    }

    @After
    fun tearDown() {
        server.close()
        FakeTextProvider.texts.clear()
        FakeTextProvider.bodyReads.clear()
        WorkManagerTestInitHelper.closeWorkDatabase()
        Relay.forgetForTests()
    }

    @Test
    fun aFormatIsContributedWithoutANameAndIsOnTheListAfterwards() {
        val now = System.currentTimeMillis()
        keep(shop, "k1", now - 60_000, "주문 안내", "홍길동 고객님의 주문이 접수되었습니다.\n주문번호 20261223-0042 문의 010-1234-5678 조회 https://example.com/o/1")
        val before = ConnectionLog.lately(app, ConnectionLog.Place.GIVE)

        show(Route.AppDetail(shop))
        until { clickable(word(R.string.one_app_contribute)) }
        press(word(R.string.one_app_contribute))
        until { shown(word(R.string.give_title)) }

        // Everything that goes public is on the screen: the app with its package name, the country, the title, the words.
        sees(shop)
        assertTrue("the words of the title", hasWord("주문") && hasWord("안내"))
        sees(word(R.string.give_hide_why))
        sees(word(R.string.give_check))
        sees(word(R.string.give_warn))
        // The name starts hidden and can be shown; the link is hidden for good; every digit is another one, also
        // in what is hidden, so that showing a word again never shows a real number.
        assertTrue(hidden("홍길동") && flips("홍길동"))
        val phone = wordLike(Regex("""0\d{2}-\d{4}-\d{4}"""))
        assertTrue(phone, phone != "010-1234-5678" && hidden(phone) && flips(phone))
        val link = wordLike(Regex("""https://example\.com/o/\d"""))
        assertTrue(link, link != "https://example.com/o/1" && hidden(link))
        assertFalse("a link cannot be shown again", flips(link))
        assertFalse(hidden("고객님의"))
        val order = wordLike(Regex("""\d{8}-\d{4}"""))
        assertTrue(order, order != "20261223-0042" && !hidden(order))
        assertTrue(hasWord("주문번호"))
        assertEquals("nothing left the phone for the preview", 0, asked.size)

        // The person hides one more word, then posts.
        flip("접수되었습니다.")
        until { hidden("접수되었습니다.") }
        press(word(R.string.give_send))
        until { shown(word(R.string.give_done)) }
        sees(word(R.string.give_thanks))

        val (path, body) = asked.single()
        assertEquals("/give/v1/contributions", path)
        val sent = Recipes.json.parseToJsonElement(body) as JsonObject
        assertNull("what left is a contribution as the contract says", Contributions.problem(sent))
        val sample = (sent.getValue("samples") as JsonArray).single() as JsonObject
        val text = (sample.getValue("text") as JsonPrimitive).content
        assertEquals("주문 안내", (sample.getValue("title") as JsonPrimitive).content)
        assertTrue(text, text.startsWith("○○○ 고객님의 주문이 ○○○\n주문번호 "))
        assertTrue(text, text.endsWith(" 문의 ○○○ 조회 ○○○"))
        stayedOnThePhone(body, sent, "홍길동", "20261223", "0042", "010-1234-5678", "example.com", "접수")
        assertEquals(shop, (sent.getValue("app") as JsonPrimitive).content)
        assertEquals("ko", (sent.getValue("language") as JsonPrimitive).content)
        assertEquals(1, ConnectionLog.lately(app, ConnectionLog.Place.GIVE) - before)

        // It is remembered on this phone, with the secret whose mark left.
        val item = given().single()
        assertEquals(128, item.issue)
        assertEquals(text, item.text)
        assertEquals("주문 안내", item.title)
        assertFalse(item.named)
        assertEquals(Contributions.markOf(item.secret), (sent.getValue("removal") as JsonPrimitive).content)

        // "My contributions" lists it, waiting for review, with what was posted.
        press(word(R.string.give_see))
        until { shown(word(R.string.mine_title).replace("{n}", "1")) }
        sees(word(R.string.mine_sub))
        sees(word(R.string.mine_waiting))
        sees("주문 안내\n$text")
        sees(word(R.string.mine_issue).replace("{n}", "128"))
        notShown(word(R.string.mine_news))

        // Its page opens in the phone's internet app, at the address of this build's repository.
        press(word(R.string.mine_open))
        val opened = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, opened.action)
        assertEquals("https://github.com/example-org/example-repo/issues/128", opened.dataString)

        // Asking for its removal goes to the relay with the secret, and is remembered.
        press(word(R.string.mine_remove))
        until { shown(word(R.string.mine_remove_sent)) }
        assertEquals("/give/v1/removals" to """{"issue":128,"secret":"${item.secret}"}""", asked.last())
        assertTrue(given().single().removalAsked)
        assertFalse(clickable(word(R.string.mine_remove)))

        // The same notification is not offered a second time.
        show(Route.AppDetail(shop))
        until { shown(shop) }
        compose.waitForIdle()
        until { !clickable(word(R.string.one_app_contribute)) }

        // "Delete everything" forgets the list, too.
        compose.await { world.live!!.wipe() }
        assertEquals(emptyList<Given>(), given())
    }

    @Test
    fun theNameOfAnAppOnTheSavedListLeadsToThePreviewOfItsFormat() {
        chosen { it.copy(keep = Keeping(on = true)) }
        keep(shop, "k1", System.currentTimeMillis() - 60_000, "Order", "Your order 1024 has shipped")

        // The way a person takes: the saved notifications, the name of an app, its own screen, the preview.
        show(Route.Keep())
        until { clickable(shop) }
        press(shop)
        until { clickable(word(R.string.one_app_contribute)) }
        press(word(R.string.one_app_contribute))
        until { shown(word(R.string.give_title)) }
        sees(shop)
        assertTrue(hasWord("shipped"))

        // Looking chose nothing, and nothing left the phone.
        assertEquals(Reading(), compose.await { relay.settings.read() }.apps)
        assertEquals(0, asked.size)
    }

    @Test
    fun postedWithTheGitHubNameAfterTheCodeWasApproved() {
        keep(shop, "k1", System.currentTimeMillis(), "Order", "Your order 1024 has shipped")
        show(Route.Donate(shop))
        until { clickable(word(R.string.give_send_github)) }
        press(word(R.string.give_send_github))
        until { shown("WDJB-MJHT") }
        sees(word(R.string.give_code))
        sees(word(R.string.give_code_why).replace("{min}", "15"))
        // While the code waits, what will be posted cannot be changed any more.
        assertFalse(flips("shipped"))

        press(word(R.string.give_code_open))
        val clip = app.getSystemService(ClipboardManager::class.java).primaryClip
        assertEquals("WDJB-MJHT", clip?.getItemAt(0)?.text?.toString())
        val opened = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, opened.action)
        assertEquals("GitHub's own page, whatever address the answer named", "https://github.com/login/device", opened.dataString)

        later { shown(word(R.string.give_done)) }
        assertEquals(
            listOf("/gh/login/device/code", "/gh/login/oauth/access_token", "/gh/login/oauth/access_token", "/api/repos/example-org/example-repo/issues"),
            asked.map { it.first },
        )
        val item = given().single()
        assertEquals(131, item.issue)
        assertTrue(item.named)
        assertFalse("the token is not kept", "ghu_" in app.noBackupFilesDir.resolve("contributions.json").readText())

        press(word(R.string.give_see))
        until { shown(word(R.string.mine_title).replace("{n}", "1")) }
        sees(word(R.string.mine_sub_github))
    }

    @Test
    fun whenItIsNotTakenThePreviewSaysSoAndStays() {
        keep(shop, "k1", System.currentTimeMillis(), "Order", "Your order 1024 has shipped")
        relayAnswer = MockResponse.Builder().code(429).body("""{"error":"busy"}""").build()
        show(Route.Donate(shop))
        until { clickable(word(R.string.give_send)) }
        press(word(R.string.give_send))
        until { shown(word(R.string.give_busy)) }
        assertEquals(emptyList<Given>(), given())
        assertTrue("the words can still be changed", flips("shipped"))

        // Pressed again when the place takes it.
        relayAnswer = MockResponse.Builder().code(201).body("""{"issue":7}""").build()
        press(word(R.string.give_send))
        until { shown(word(R.string.give_done)) }
        assertEquals(7, given().single().issue)
        assertEquals("the same words both times", asked[0].second.substringBefore("\"removal\""), asked[1].second.substringBefore("\"removal\""))
    }

    @Test
    fun aBuildWithoutTheGitHubButtonOffersOnlyTheNamelessWay() {
        start(named = false)
        keep(shop, "k1", System.currentTimeMillis(), "Order", "Your order 1024 has shipped")
        show(Route.Donate(shop))
        until { clickable(word(R.string.give_send)) }
        notShown(word(R.string.give_send_github))
    }

    @Test
    fun whatMayNotBeContributedSaysWhy() {
        val now = System.currentTimeMillis()
        // A conversation with a person, as the app itself filed it.
        keep(chat, "k1", now, "김민지", "내일 몇 시에 볼까?", chat = true)
        show(Route.AppDetail(chat))
        until { shown(word(R.string.give_no_chat)) }
        sees(word(R.string.give_no_why))
        notShown(word(R.string.one_app_contribute))
        // Of such an app the screen says what the design says of a messenger: other people's words are in it.
        sees(korean.resources.getQuantityString(R.plurals.one_app_sub, 1).replace("{n}", "1"))
        sees(word(R.string.one_app_all_warn))

        // A messenger a recipe for conversations reads: whatever the app says about one notification.
        keep(talk, "k2", now, "CJ대한통운", "고객님의 상품이 오늘 도착할 예정입니다.")
        show(Route.AppDetail(talk))
        until { shown(word(R.string.give_no_chat)) }
        sees(word(R.string.one_app_all_warn))

        // A one-time code. The app shows no conversations, and that is not said of it.
        keep(shop, "k3", now, "Example", "[Example] 인증번호 [482913]를 입력해 주세요")
        show(Route.AppDetail(shop))
        until { shown(word(R.string.give_no_code)) }
        sees(word(R.string.give_no_why))
        until { shown(korean.resources.getQuantityString(R.plurals.one_app_sub_plain, 1).replace("{n}", "1")) }
        notShown(word(R.string.one_app_all_warn))

        // Opened all the same, the preview has nothing to show and gives way.
        show(Route.Donate(shop))
        until { !shown(word(R.string.give_title)) && nodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).isNotEmpty() }
        notShown(word(R.string.give_send))
        assertEquals("nothing was asked of anyone", 0, asked.size)
    }

    @Test
    fun aBuildThatNamesNoPlaceOffersNoContributing() {
        start(named = false, takes = false)
        keep(shop, "k1", System.currentTimeMillis(), "Order", "Your order 1024 has shipped")
        keep(chat, "k2", System.currentTimeMillis(), "김민지", "내일 몇 시에 볼까?", chat = true)
        show(Route.AppDetail(shop))
        until { shown(shop) && shown("Order") }
        notShown(word(R.string.one_app_contribute))
        show(Route.AppDetail(chat))
        until { shown("김민지") }
        notShown(word(R.string.give_no_chat))
        show(Route.MyDonations)
        until { shown(word(R.string.mine_empty)) }
        sees(word(R.string.mine_empty_why))
        assertEquals(0, asked.size)
    }

    @Test
    fun myContributionsTellHowFarEachOneGotAsTheRecipeListSays() {
        val keys = ListKeys()
        start(named = true, keys = keys)
        val now = System.currentTimeMillis()
        remember(
            posted(128, now, shop, "쇼핑 알림"),
            posted(97, now - DAY, shop, "스마트스토어센터"),
            posted(61, now - 2 * DAY, allOne, "NH올원뱅크"),
            posted(140, now - 3 * DAY, shop, "이미 있는 모양"),
            posted(152, now - 4 * DAY, shop, "지워진 것"),
        )
        // Before a list tells anything, every one waits for review, and there is no news.
        show(Route.MyDonations)
        until { shown(word(R.string.mine_title).replace("{n}", "5")) }
        assertEquals(5, nodes(hasText(word(R.string.mine_waiting))).size)
        notShown(word(R.string.mine_news))

        newList(
            keys,
            """{
              "61":{"state":"added","recipe":"kr.bank.transactions","app":"$allOne"},
              "97":{"state":"making"},
              "140":{"state":"known","recipe":"kr.bank.transactions","app":"$allOne"},
              "152":{"state":"removed"},
              "9000":{"state":"added","recipe":"kr.card.payments","app":"com.kbcard.cxh.appcard"}
            }""",
        )
        until { shown(word(R.string.mine_added)) }
        for (state in listOf(R.string.mine_waiting, R.string.mine_making, R.string.mine_added, R.string.mine_known, R.string.mine_removed)) {
            assertEquals(word(state), 1, nodes(hasText(word(state))).size)
        }
        // The steps are read aloud for the three on the way into a recipe; the other two have their state in words only.
        for ((n, state) in listOf(1 to R.string.mine_waiting, 2 to R.string.mine_making, 3 to R.string.mine_added)) {
            assertEquals(1, nodes(hasContentDescription(word(R.string.mine_step).replace("{n}", "$n").replace("{state}", word(state)))).size)
        }
        assertEquals(3, nodes(hasContentDescription(word(R.string.mine_step).substringBefore("{n}"), substring = true)).size)

        // One that a recipe already read: told why, and it can still be looked at and removed.
        press("이미 있는 모양")
        until { shown(word(R.string.mine_known_why)) }
        sees(word(R.string.mine_issue).replace("{n}", "140"))
        assertTrue(clickable(word(R.string.mine_open)) && clickable(word(R.string.mine_remove)))

        // One a maintainer deleted: nothing is left to look at or to ask for.
        press("지워진 것")
        until { shown(word(R.string.mine_removed_why)) }
        assertFalse(clickable(word(R.string.mine_open)) || clickable(word(R.string.mine_remove)))
        notShown(word(R.string.mine_issue).replace("{n}", "152"))

        // My format became part of a recipe this phone does not use: the news leads to turning that recipe on.
        sees(word(R.string.mine_news))
        sees(word(R.string.mine_news_why).replace("{app}", "NH올원뱅크"))
        press(word(R.string.mine_turn_on))
        until { shown(bankRecipe) && !shown(word(R.string.mine_news)) }
        assertEquals("nothing was asked of anyone", 0, asked.size)
    }

    @Test
    fun theNewsIsGoneOnceThePhoneReadsThatAppOrThePersonSaidNo() {
        val keys = ListKeys()
        start(named = true, keys = keys)
        remember(posted(61, System.currentTimeMillis(), allOne, "NH올원뱅크"))
        newList(keys, """{"61":{"state":"added","recipe":"kr.bank.transactions","app":"$allOne"}}""")
        val all = bankUse("nh")
        assertTrue(allOne in all.apps)

        // The recipe is in use but does not read that app yet: the question of screen 17 is where it is turned on.
        chosen { RecipeChoices.put(it, all.copy(apps = all.apps - allOne), textsOn = true, appsOn = true) }
        show(Route.MyDonations)
        until { shown(word(R.string.mine_news)) }
        press(word(R.string.mine_turn_on))
        until { shown(word(R.string.update_title)) }
        // There, the new place says whose format it comes from.
        sees(word(R.string.update_from_me).replace("{name}", "농협은행"))

        // Read already: no news.
        chosen { RecipeChoices.put(it, all, textsOn = true, appsOn = true) }
        show(Route.MyDonations)
        until { shown(word(R.string.mine_added)) }
        notShown(word(R.string.mine_news))

        // Said no to it: not asked again here either.
        chosen { RecipeChoices.put(it, all.copy(apps = all.apps - allOne, declined = setOf("push:$allOne")), textsOn = true, appsOn = true) }
        show(Route.MyDonations)
        until { shown(word(R.string.mine_added)) }
        notShown(word(R.string.mine_news))
    }

    @Test
    fun aNewPlaceOfARecipeSaysHowManyContributionsConfirmedIt() {
        val keys = ListKeys()
        start(named = true, keys = keys)
        val all = bankUse("nh")
        chosen { RecipeChoices.put(it, all.copy(apps = all.apps - allOne), textsOn = true, appsOn = true) }

        // One contribution of somebody else: nothing is said about it.
        newList(keys, """{"61":{"state":"added","recipe":"kr.bank.transactions","app":"$allOne"}}""", version = 2)
        show(Route.RecipeUpdate)
        until { shown(word(R.string.update_title)) }
        assertTrue(nodes(hasText("서로 다른 기부", substring = true)).isEmpty())
        assertTrue(nodes(hasText("내가 기부한", substring = true)).isEmpty())

        // Three that the list counts for this app of this recipe; the ones of another app, another recipe or not in
        // a recipe do not count.
        newList(
            keys,
            """{
              "61":{"state":"added","recipe":"kr.bank.transactions","app":"$allOne"},
              "70":{"state":"known","recipe":"kr.bank.transactions","app":"$allOne"},
              "71":{"state":"known","recipe":"kr.bank.transactions","app":"$allOne"},
              "72":{"state":"known","recipe":"kr.bank.transactions","app":"com.kbstar.kbbank"},
              "73":{"state":"known","recipe":"kr.card.payments","app":"$allOne"},
              "74":{"state":"making"},
              "75":{"state":"removed"}
            }""",
            version = 3,
        )
        until { shown(word(R.string.update_from_many).replace("{name}", "농협은행").replace("{n}", "3")) }
    }

    @Test
    fun whenRemovalCannotBeAskedForItSaysSoAndCanBeTriedAgain() {
        remember(posted(128, System.currentTimeMillis(), shop, "쇼핑 알림"))
        removalAnswer = MockResponse.Builder().code(503).body("").build()
        show(Route.MyDonations)
        until { clickable(word(R.string.mine_remove)) }
        press(word(R.string.mine_remove))
        until { shown(word(R.string.give_busy)) }
        assertFalse(given().single().removalAsked)
        sees(word(R.string.mine_issue).replace("{n}", "128"))

        // A maintainer had deleted it already: it is told as removed, and nothing more can be asked.
        removalAnswer = MockResponse.Builder().code(410).body("""{"error":"gone"}""").build()
        press(word(R.string.mine_remove))
        until { shown(word(R.string.mine_removed)) }
        sees(word(R.string.mine_removed_why))
        notShown(word(R.string.give_busy))
        assertTrue(given().single().gone)
        assertFalse(clickable(word(R.string.mine_open)) || clickable(word(R.string.mine_remove)))
    }

    @Test
    fun settingsCountMyContributionsAndSayTheyStayPublic() {
        val now = System.currentTimeMillis()
        remember(posted(128, now, shop, "쇼핑 알림"), posted(97, now - DAY, shop, "스마트스토어센터"))
        show(Route.Settings)
        until { shown(word(R.string.settings_mine)) && shown(word(R.string.common_count).replace("{n}", "2")) }
        press(word(R.string.settings_reset))
        until { shown(word(R.string.settings_reset_ask)) }
        sees(korean.resources.getQuantityString(R.plurals.settings_reset_public, 2).replace("{n}", "2"))
    }

    @Test
    fun gitHubIsAFourthPlaceOnlyForAPersonWhoPostedWithTheirGitHubName() {
        fun places(n: Int) = korean.resources.getQuantityString(R.plurals.links_title, n).replace("{n}", n.toString())
        fun counted(place: ConnectionLog.Place) = ConnectionLog.lately(app, place)
        /** The line of the settings that leads to the screen says the same number. */
        fun settingsSay(n: Int) {
            show(Route.Settings)
            until { shown(korean.resources.getQuantityString(R.plurals.settings_connections_n, n).replace("{n}", n.toString())) }
        }
        app.getSharedPreferences("connections", Context.MODE_PRIVATE).edit().clear().commit()

        // Nothing contributed: the three places of the design.
        show(Route.Connections)
        until { shown(places(3)) }
        sees(word(R.string.links_give))
        notShown("GitHub")
        settingsSay(3)

        // Posted without a name: it went to the relay, and GitHub is still no place of this phone.
        keep(shop, "k1", System.currentTimeMillis() - 60_000, "Order", "Your order 1024 has shipped")
        show(Route.AppDetail(shop))
        until { clickable(word(R.string.one_app_contribute)) }
        press(word(R.string.one_app_contribute))
        until { clickable(word(R.string.give_send)) }
        press(word(R.string.give_send))
        until { shown(word(R.string.give_done)) }
        assertEquals(1, counted(ConnectionLog.Place.GIVE))
        assertEquals(0, counted(ConnectionLog.Place.GITHUB))
        show(Route.Connections)
        until { shown(places(3)) }
        notShown("GitHub")
        settingsSay(3)

        // Posted with the GitHub name: the app asked GitHub for the code, twice whether it was approved, and
        // opened the issue there. Now GitHub is the fourth place, with its own number.
        keep(shop, "k2", System.currentTimeMillis(), "Order", "Your order 2048 has shipped")
        show(Route.AppDetail(shop))
        until { clickable(word(R.string.one_app_contribute)) }
        press(word(R.string.one_app_contribute))
        until { clickable(word(R.string.give_send_github)) }
        press(word(R.string.give_send_github))
        later { shown(word(R.string.give_done)) }
        assertEquals("the relay was not asked again", 1, counted(ConnectionLog.Place.GIVE))
        assertEquals(4, counted(ConnectionLog.Place.GITHUB))
        show(Route.Connections)
        until { shown(places(4)) }
        sees("GitHub")
        sees(korean.resources.getQuantityString(R.plurals.links_times, 4).replace("{n}", "4"))
        notShown(places(3))
        settingsSay(4)
    }

    @Test
    fun aPersonWhoseListHasANamedContributionSeesGitHubEvenAfterAQuietWeek() {
        app.getSharedPreferences("connections", Context.MODE_PRIVATE).edit().clear().commit()
        remember(posted(131, System.currentTimeMillis() - 30 * DAY, shop, "쇼핑 알림").copy(named = true))
        show(Route.Connections)
        until { shown(korean.resources.getQuantityString(R.plurals.links_title, 4).replace("{n}", "4")) }
        sees("GitHub")
        sees(korean.resources.getQuantityString(R.plurals.links_times, 0).replace("{n}", "0"))
        show(Route.Settings)
        until { shown(korean.resources.getQuantityString(R.plurals.settings_connections_n, 4).replace("{n}", "4")) }
    }

    // ── a text the person pastes ──

    private val nh = "15882100"
    private val unnamed = "16007777"
    private val friend = "01012345678"
    private val pasted = "[Web발신]\n농협 입금73,000원\n12/18 09:12 352-****-4054-93 홍길동 잔액123,189원"

    /** A phone with a text from the bank and one from a person, whose texts this app may read. */
    private fun phoneWithTexts() {
        val now = System.currentTimeMillis()
        Robolectric.buildContentProvider(FakeTextProvider::class.java).create("sms")
        Robolectric.buildContentProvider(FakeTextProvider::class.java).create("mms")
        FakeTextProvider.texts += listOf(
            FakeSmsStore.Sms(1, nh, "농협 출금35,000원 12/06 19:20 352-****-1234-56 읽은문자 잔액91,000원", now - 60_000),
            FakeSmsStore.Sms(2, friend, "저녁 먹고 들어갈게", now - 50_000),
            FakeSmsStore.Sms(3, unnamed, "예시가게 결제 12,000원", now - 40_000),
        )
        shadowOf(app).grantPermissions(*Texts.textPermissions.toTypedArray())
    }

    private fun copy(words: String) =
        app.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", words))

    /** What stands in the field for the text. */
    private fun field(label: Int = R.string.give_paste_body): String =
        compose.onNode(hasContentDescription(word(label))).fetchSemanticsNode().config[SemanticsProperties.EditableText].text

    private fun canPress(text: String): Boolean =
        nodes(hasText(text) and hasClickAction() and SemanticsMatcher.keyNotDefined(SemanticsProperties.Disabled)).isNotEmpty()

    @Test
    fun aTextIsPastedLookedAtAndPosted() {
        phoneWithTexts()
        show(Route.NumberDetail(nh))
        until { clickable(word(R.string.one_sender_contribute)) }
        press(word(R.string.one_sender_contribute))
        until { shown("농협 $nh") }
        sees(word(R.string.give_paste_sub))
        sees(word(R.string.give_paste_note))

        // The text that was read from the phone is not put in: only the person does that. Until then the button
        // says what to do, and "paste" with nothing copied says so.
        assertEquals("", field())
        assertFalse(canPress(word(R.string.give_paste_title)) || shown(word(R.string.common_next)))
        press(word(R.string.key_paste))
        until { shown(word(R.string.give_paste_none)) }

        // A one-time code goes no further.
        copy("농협 인증번호 [482913] 3분 안에 입력해 주세요")
        press(word(R.string.key_paste))
        until { canPress(word(R.string.common_next)) }
        notShown(word(R.string.give_paste_none))
        press(word(R.string.common_next))
        until { shown(word(R.string.give_no_code)) }
        sees(word(R.string.give_no_why))
        notShown(word(R.string.give_title))

        // Another text in its place.
        copy(pasted)
        press(word(R.string.key_paste))
        until { field() == pasted }
        notShown(word(R.string.give_no_code))
        press(word(R.string.common_next))
        until { shown(word(R.string.give_title)) }

        // The sender instead of an app, and no title; every digit is another one and the name starts hidden.
        sees(word(R.string.give_sender))
        sees(nh)
        notShown(word(R.string.give_app))
        notShown(word(R.string.give_head))
        assertTrue(hidden("홍길동") && flips("홍길동"))
        val amount = wordLike(Regex("입금[0-9,]+원"))
        assertTrue(amount, amount != "입금73,000원")
        assertFalse("a text that was read is not what is shown", hasWord("읽은문자"))
        assertEquals("nothing left the phone for the preview", 0, asked.size)

        // Back, the pasted text is still there; on again, a preview of it.
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        until { shown(word(R.string.give_paste_sub)) }
        assertEquals(pasted, field())
        press(word(R.string.common_next))
        until { clickable(word(R.string.give_send)) }
        press(word(R.string.give_send))
        until { shown(word(R.string.give_done)) }

        val (path, body) = asked.single()
        assertEquals("/give/v1/contributions", path)
        val sent = Recipes.json.parseToJsonElement(body) as JsonObject
        assertNull("what left is a contribution as the contract says", Contributions.problem(sent))
        assertEquals("sms", (sent.getValue("via") as JsonPrimitive).content)
        assertEquals(nh, (sent.getValue("from") as JsonPrimitive).content)
        stayedOnThePhone(body, sent, "73,000", "12/18", "4054", "홍길동", "123,189", "읽은문자", "저녁")
        val item = given().single()
        assertEquals(listOf(nh, "농협", null), listOf(item.from, item.name, item.title))

        // Done: back at the sender, not at the field, and the pasted words are forgotten.
        press(word(R.string.common_done))
        until { shown(word(R.string.one_sender_all)) }
        assertEquals(emptySet<String>(), world.live!!.memory.keys.filter { it == "give.text" }.toSet())
        press(word(R.string.one_sender_contribute))
        until { shown(word(R.string.give_paste_sub)) }
        assertEquals("", field())

        show(Route.MyDonations)
        until { shown(word(R.string.mine_title).replace("{n}", "1")) }
        sees("농협")
        sees(item.text)
    }

    @Test
    fun aSenderNoRecipeNamesIsPostedOnlyAsThePersonTypedIt() {
        phoneWithTexts()
        // Eight digits are the number of a business in Korea only.
        shadowOf(app.getSystemService(TelephonyManager::class.java)).setSimCountryIso("kr")
        copy(pasted)
        show(Route.NumberDetail(unnamed))
        until { clickable(word(R.string.one_sender_contribute)) }
        press(word(R.string.one_sender_contribute))
        until { clickable(word(R.string.give_paste_sender_need)) || shown(word(R.string.give_paste_sender_need)) }

        // The number that was read with the text permission is shown, but not put in.
        assertEquals("", field(R.string.give_sender))
        press(word(R.string.key_paste))
        until { field() == pasted }
        assertFalse(canPress(word(R.string.give_paste_sender_need)) || shown(word(R.string.common_next)))

        // A slip of the finger goes no further.
        val typed = compose.onNode(hasContentDescription(word(R.string.give_sender)))
        typed.performTextReplacement("1600-7778")
        until { canPress(word(R.string.common_next)) }
        press(word(R.string.common_next))
        until { shown(word(R.string.give_paste_sender_other)) }
        notShown(word(R.string.give_title))

        typed.performTextReplacement("1600 7777")
        until { !shown(word(R.string.give_paste_sender_other)) }
        press(word(R.string.common_next))
        until { shown(word(R.string.give_title)) }
        // No recipe says where the name stands, and it is hidden all the same (seen showing on a phone, 2027-01-02).
        assertTrue(hidden("홍길동") && flips("홍길동"))
        sees(word(R.string.give_check))

        // Back, both are still there.
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        until { shown(word(R.string.give_paste_sub)) }
        assertEquals(listOf("1600 7777", pasted), listOf(field(R.string.give_sender), field()))
        press(word(R.string.common_next))
        until { clickable(word(R.string.give_send)) }
        press(word(R.string.give_send))
        until { shown(word(R.string.give_done)) }
        val sent = Recipes.json.parseToJsonElement(asked.single().second) as JsonObject
        assertNull(Contributions.problem(sent))
        assertEquals(unnamed, (sent.getValue("from") as JsonPrimitive).content)
        assertFalse("the name left the phone", "홍길동" in asked.single().second)
        assertEquals(unnamed, given().single().from)
    }

    @Test
    fun theWayBackAfterPostingATextLeadsToTheSender() {
        phoneWithTexts()
        copy(pasted)
        show(Route.NumberDetail(nh))
        until { clickable(word(R.string.one_sender_contribute)) }
        press(word(R.string.one_sender_contribute))
        until { clickable(word(R.string.key_paste)) }
        press(word(R.string.key_paste))
        until { canPress(word(R.string.common_next)) }
        press(word(R.string.common_next))
        until { clickable(word(R.string.give_send)) }
        press(word(R.string.give_send))
        until { shown(word(R.string.give_done)) }
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        until { shown(word(R.string.one_sender_all)) }
    }

    @Test
    fun aTextFromANumberThatMayBeAPersonsIsNotOffered() {
        phoneWithTexts()
        show(Route.NumberDetail(friend))
        until { shown(word(R.string.give_no_person)) }
        sees(word(R.string.give_no_why))
        assertFalse(clickable(word(R.string.one_sender_contribute)))
    }

    @Test
    fun aBuildWithoutAPlaceForContributionsOffersNoneOfATextEither() {
        start(named = true, takes = false)
        phoneWithTexts()
        show(Route.NumberDetail(nh))
        until { shown(word(R.string.one_sender_all)) }
        compose.waitForIdle()
        assertFalse(clickable(word(R.string.one_sender_contribute)))
        notShown(word(R.string.give_no_why))
    }

    @Test
    fun aPreviewOfATextThatIsGoneIsNotShown() {
        phoneWithTexts()
        show(Route.Donate(sender = nh))
        until { shown(word(R.string.senders_title)) }
        assertEquals(0, asked.size)
    }

    @Test
    fun theNewsOfATextThatBecamePartOfARecipeNamesItsSender() {
        val keys = ListKeys()
        start(named = true, keys = keys)
        remember(posted(61, System.currentTimeMillis(), nh, "농협은행").copy(from = nh))
        newList(keys, """{"61":{"state":"added","recipe":"kr.bank.transactions","from":"$nh"}}""")
        show(Route.MyDonations)
        until { shown(word(R.string.mine_news)) }
        sees(word(R.string.mine_news_why_text).replace("{name}", "농협은행"))

        // Read on this phone already: no news.
        chosen { RecipeChoices.put(it, bankUse("nh"), textsOn = true, appsOn = true) }
        show(Route.MyDonations)
        until { shown(word(R.string.mine_added)) }
        notShown(word(R.string.mine_news))
    }

    // ── helpers ──

    /**
     * None of [reals] is in [body], what was posted. A number counts only when it stands there by itself: a few of its
     * digits can turn up by chance in a longer made-up number, or in the removal mark, which is random
     * (0042 did in one run, 2027-01-02).
     */
    private fun stayedOnThePhone(body: String, sent: JsonObject, vararg reals: String) {
        val said = body.replace((sent.getValue("removal") as JsonPrimitive).content, "")
        for (real in reals) {
            assertFalse("$real left the phone", Regex("(?<![0-9])" + Regex.escape(real) + "(?![0-9])").containsMatchIn(said))
        }
    }

    private val allOne = "com.nonghyup.nhallonebank"
    private val bankRecipe = "은행 거래내역 저장"

    /** A contribution this phone posted earlier, as it remembers it. */
    private fun posted(issue: Int, at: Long, pkg: String, name: String): Given = Given(
        issue = issue,
        at = at,
        app = pkg,
        name = name,
        title = null,
        text = "○○○ 고객님의 상품이 도착할 예정입니다.",
        secret = "s".repeat(42) + issue % 10,
    )

    private fun remember(vararg items: Given) {
        compose.await { relay.given.update { GivenList(items.toList()) } }
    }

    /** The bank recipe of this repository with the banks [rows] chosen, read every way this edition can. */
    private fun bankUse(vararg rows: String): RecipeUse = RecipeChoices.choose(
        recipe = RepoFiles.bank.recipe,
        before = null,
        rows = rows.toSet(),
        way = if (Edition.readsTexts) Way.BOTH else Way.APPS,
        details = true,
        original = true,
        once = true,
        readsTexts = Edition.readsTexts,
    )

    private fun chosen(change: (Settings) -> Settings) {
        compose.await { relay.settings.update(change) }
    }

    /**
     * A newer recipe list arrives, signed by the maintainer of this build: the recipes of this repository, and
     * [contributions] telling how far contributed formats got (contracts/list.md §2-1).
     */
    private fun newList(keys: ListKeys, contributions: String, version: Int = 2) {
        val recipes = RepoFiles.recipeFolders.joinToString(",") { File(it, "recipe.json").readText(Charsets.UTF_8) }
        val list = """{"schema":1,"version":$version,"published":"2026-12-23","recipes":[$recipes],"contributions":$contributions}"""
        assertEquals(RecipeBook.Taken.NEW, compose.await { relay.recipes.take(keys.file(list.toByteArray(Charsets.UTF_8))) })
    }

    /** A notification kept on this phone, as the reader keeps it. */
    private fun keep(pkg: String, key: String, at: Long, title: String, text: String, chat: Boolean = false) {
        val words = relay.box.wrapString(StoreJson.encodeToString(KeptWords.serializer(), KeptWords(title, text, chat)))
        relay.db.keep(pkg, key, at, words, redacted = false, ongoing = false)
    }

    private fun given(): List<Given> = compose.await { relay.given.read().items }

    /** Which screen is shown, and the how-manieth it is: the same screen shown again starts anew. */
    private var showing by mutableStateOf<Pair<Int, Route>?>(null)

    private fun show(route: Route) {
        val first = showing == null
        showing = (showing?.first ?: 0) + 1 to route
        if (first) compose.setContent { showing?.let { (turn, now) -> key(turn) { Stage(Look("live", now), world) } } }
        compose.waitForIdle()
    }

    private fun word(id: Int): String = korean.getString(id)

    private fun nodes(matcher: SemanticsMatcher) = compose.onAllNodes(matcher).fetchSemanticsNodes()

    private fun shown(text: String): Boolean = nodes(hasText(text)).isNotEmpty()

    private fun clickable(text: String): Boolean = nodes(hasText(text) and hasClickAction()).isNotEmpty()

    private fun sees(text: String) = assertTrue("“$text” should be on the screen", shown(text))

    private fun notShown(text: String) = assertFalse("“$text” should not be on the screen", shown(text))

    private fun press(text: String) {
        compose.onNode(hasText(text) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    /** The chip of a word of the preview, by the word as it would be read aloud. */
    private fun chip(word: String) = hasContentDescription(word(R.string.give_word_label).replace("{word}", word))

    private fun hidden(word: String): Boolean = nodes(chip(word) and SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)).isNotEmpty()

    /** Whether pressing the chip of [word] does anything. */
    private fun flips(word: String): Boolean =
        nodes(chip(word) and hasClickAction() and SemanticsMatcher.keyNotDefined(SemanticsProperties.Disabled)).isNotEmpty()

    /** The one word of the preview that looks like [shape]. */
    private fun wordLike(shape: Regex): String {
        val label = word(R.string.give_word_label)
        val (before, after) = label.substringBefore("{word}") to label.substringAfter("{word}")
        return nodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected))
            .flatMap { it.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() } }
            .map { it.removePrefix(before).removeSuffix(after) }
            .single { shape.matches(it) }
    }

    /** Whether [word] is one of the words of the preview. */
    private fun hasWord(word: String): Boolean = nodes(chip(word)).isNotEmpty()

    private fun flip(word: String) {
        compose.onNode(chip(word) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    /** Waits for what the real app does off the screen's thread: the screen follows a moment later. */
    private fun until(condition: () -> Boolean) {
        compose.waitUntil(10_000) {
            shadowOf(Looper.getMainLooper()).idle()
            condition()
        }
    }

    /** As [until], for what the app waits for by the clock (asking GitHub again): the phone's clock goes on meanwhile. */
    private fun later(condition: () -> Boolean) {
        compose.waitUntil(20_000) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(250))
            condition()
        }
    }
}
