package io.github.pickyrelay.shots

import android.app.Application
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.LocaleList
import android.os.Looper
import android.telephony.TelephonyManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.pickyrelay.BuildConfig
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.Live
import io.github.pickyrelay.app.LocalWorld
import io.github.pickyrelay.app.Prefs
import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.app.World
import io.github.pickyrelay.permission.AccessLog
import io.github.pickyrelay.recipe.RepoFiles
import io.github.pickyrelay.security.PlainSecretBox
import io.github.pickyrelay.send.NetNow
import io.github.pickyrelay.send.TestSend
import io.github.pickyrelay.send.Webhook
import io.github.pickyrelay.ui.screens.exampleNow
import io.github.pickyrelay.ui.screens.mainFlow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** What the app's screens are given by a phone set to [language], with the real app [world] behind them. */
@Composable
private fun InLanguage(language: String, world: World, content: @Composable () -> Unit) {
    val base = LocalContext.current
    val current = LocalConfiguration.current
    val config = remember(language, current) { Configuration(current).apply { setLocales(LocaleList.forLanguageTags(language)) } }
    val context = remember(config) { base.createConfigurationContext(config) }
    CompositionLocalProvider(LocalContext provides context, LocalConfiguration provides config, LocalWorld provides world, content = content)
}

/**
 * The examples the screens show follow the country of the phone (contracts/list.md §2-3): the band of the first
 * screen, the preview "what will be sent" with the test that sends it, the hint of the field where a sender is typed,
 * and the order of the apps of the messenger recipe. The real app is behind the screens, with the recipe list built
 * into it, and the only server is one this test runs itself.
 *
 * A phone of the United States must show nothing of another country, and a phone of a country without an example must
 * show the app's own example, not another country's. The phone of South Korea shows what it always showed, as long as
 * it is set to Korean: in English it shows the example of the United States.
 *
 * Each screen is also written as a picture to build/shots/<edition>/examples/, for a person to look at.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-xhdpi")
class CountryExampleScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app: Application = RuntimeEnvironment.getApplication()
    private val server = MockWebServer()
    private lateinit var relay: Relay
    private lateinit var world: World

    private val messengers = listOf("WhatsApp", "WhatsApp Business", "Messenger", "Telegram", "Signal", "LINE", "KakaoTalk", "카카오톡")
    private val koreanText = "농협 입금73,000원 11/04 23:34 352-****-4054-93 홍길동 잔액123,189원"

    @Before
    fun setUp() {
        val work = androidx.work.Configuration.Builder()
            .setExecutor(SynchronousExecutor())
            .setTaskExecutor(SynchronousExecutor())
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(app, work)
        relay = Relay.forTests(app, PlainSecretBox())
        world = World(Prefs(app), live = Live(app, TestSend(Webhook(Webhook.client()), { NetNow.OK })))
        android.provider.Settings.Secure.putString(
            app.contentResolver, "enabled_notification_listeners", "${app.packageName}/io.github.pickyrelay.notify.NotificationReader",
        )
        io.github.pickyrelay.permission.TestAccess.set(app, true)
        AccessLog.forget(app)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = MockResponse.Builder().code(204).build()
        }
        server.start()
    }

    @After
    fun tearDown() {
        server.close()
        android.provider.Settings.Secure.putString(app.contentResolver, "enabled_notification_listeners", "")
        io.github.pickyrelay.permission.TestAccess.set(app, false)
        WorkManagerTestInitHelper.closeWorkDatabase()
        Relay.forgetForTests()
    }

    @Test
    fun aPhoneOfTheUnitedStatesShowsTheExampleOfTheUnitedStatesAndNothingOfAnotherCountry() {
        simCountry("us")
        bandIs("en", "You received \$120.00 → your server")
        bandIs("ko", "You received \$120.00 → 내 서버")
        show(Route.Main(), "en")
        until { shown("Messenger notifications") }
        nothingKorean("the first screen")
        picture("us-1-first-screen")

        // The apps of the messenger recipe: the ones made in this country first, by their names in this language.
        press("Start with this recipe")
        until { shown("WhatsApp") }
        assertEquals(listOf("WhatsApp", "WhatsApp Business", "Messenger", "Signal", "Telegram", "LINE", "KakaoTalk"), messengersShown())
        // Nothing is ticked for the person.
        assertFalse(clickable("Next"))
        nothingKorean("the apps of the messenger recipe")
        picture("us-5-messenger-apps")

        press("WhatsApp")
        press("Next")
        until { shown("Where should it go?") }
        assertEquals(setOf("com.whatsapp"), compose.await { relay.settings.read() }.recipes.single().apps)

        // "What will be sent": the alert as it arrives, because no recipe of this country sorts it.
        sees("What will be sent")
        sees("Original text")
        sees("U.S. Bank")
        sees("You received a Zelle® payment")
        sees("Jane Doe sent you \$120.00. Memo: Order 1042")
        notShown("Amount")
        nothingKorean("the screen of the server")
        picture("us-2-what-will-be-sent")

        // The test sends that very alert, as an app notification.
        val sent = testSent("Send a test", "Your server got it")
        assertTrue(sent, sent.contains("\"test\":true") && sent.contains("\"source\":\"push\""))
        assertTrue(sent, sent.contains("\"app\":\"com.usbank.mobilebanking\"") && sent.contains("\"from\":null"))
        assertTrue(sent, sent.contains("\"title\":\"You received a Zelle® payment\""))
        assertTrue(sent, sent.contains("\"text\":\"Jane Doe sent you \$120.00. Memo: Order 1042\""))
        assertFalse("nothing of another country goes", sent.contains("농협") || sent.contains("15882100"))
        until { shownPart("Sent 1 made-up transaction marked as a test.") }
        nothingKorean("the screen after the test")
        picture("us-3-test-sent")

        if (Edition.readsTexts) {
            show(Route.Numbers(), "en")
            until { field("Add a sender") }
            until { anywhere("e.g. 12345") }
            assertFalse(anywhere("e.g. 1588-0000"))
            nothingKorean("the screen of the senders")
            picture("us-4-sender-hint")
        }
    }

    @Test
    fun aPhoneOfTheUnitedKingdomShowsTheExampleOfTheUnitedKingdomAndNothingOfAnotherCountry() {
        simCountry("gb")
        bandIs("en", "You received £85.00 → your server")
        show(Route.Main(), "en")
        until { shown("Messenger notifications") }
        nothingKorean("the first screen")
        picture("gb-1-first-screen")

        // No app of the messenger recipe is made here: the order of the recipe.
        show(Route.Recipe("global.messenger.chat"), "en")
        until { shown("WhatsApp") }
        assertEquals(listOf("WhatsApp", "WhatsApp Business", "Messenger", "Telegram", "Signal", "LINE", "KakaoTalk"), messengersShown())

        // "What will be sent": the notification as it arrives, under the name of its app. It has no title.
        show(Route.Destination(), "en")
        until { shown("Where should it go?") }
        sees("Original text")
        sees("Starling")
        sees("Business • You received £85.00 from Jo Lee (2087)")
        notShown("U.S. Bank")
        notShown("Test alert")
        nothingKorean("the screen of the server")
        picture("gb-2-what-will-be-sent")

        val sent = testSent("Send a test", "Your server got it")
        assertTrue(sent, sent.contains("\"test\":true") && sent.contains("\"source\":\"push\""))
        assertTrue(sent, sent.contains("\"app\":\"com.starlingbank.android\"") && sent.contains("\"from\":null") && sent.contains("\"title\":null"))
        assertTrue(sent, sent.contains("\"text\":\"Business • You received £85.00 from Jo Lee (2087)\""))
        assertFalse("nothing of another country goes", sent.contains("농협") || sent.contains("Zelle"))
        until { shownPart("Sent 1 made-up transaction marked as a test.") }
        picture("gb-3-test-sent")

        if (Edition.readsTexts) {
            // No number is known to be the shape of a British sender: the field shows no example.
            show(Route.Numbers(), "en")
            until { field("Add a sender") }
            assertFalse("no number of another country is shown", anywherePart("e.g."))
            nothingKorean("the screen of the senders")
            picture("gb-4-sender-hint")
        }
    }

    @Test
    fun aPhoneOfSouthKoreaShowsWhatItAlwaysShowed() {
        simCountry("kr")
        bandIs("ko", "입금 73,000원 → 내 서버")
        show(Route.Main(), "ko")
        until { shown("은행 거래내역 저장") }
        picture("kr-1-first-screen")

        show(Route.Destination(), "ko")
        until { shown("어디로 보낼까요?") }
        sees("이렇게 나가요")
        for (word in listOf("종류", "입금", "금액", "73,000원", "상대", "홍길동", "은행", "농협은행", koreanText)) sees(word)
        notShown("받은 글 그대로")
        picture("kr-2-what-will-be-sent")

        val sent = testSent("시험 보내기", "서버가 잘 받았어요")
        assertTrue(sent, sent.contains("\"test\":true") && sent.contains("\"source\":\"sms\"") && sent.contains("\"from\":\"15882100\""))
        assertTrue(sent, sent.contains("\"text\":\"$koreanText\"") && sent.contains("\"app\":null"))
        until { shownPart("시험이라고 표시한 가짜 거래 1건을 보냈어요.") }
        picture("kr-3-test-sent")

        if (Edition.readsTexts) {
            show(Route.Numbers(), "ko")
            until { field("번호 직접 넣기") }
            until { anywhere("예: 1588-0000") }
            picture("kr-4-sender-hint")
        }

        // The messenger recipe: the app made in this country first, by its Korean name.
        show(Route.Recipe("global.messenger.chat"), "ko")
        until { shown("카카오톡") }
        assertEquals(listOf("카카오톡", "WhatsApp", "WhatsApp Business", "Messenger", "Telegram", "Signal", "LINE"), messengersShown())
        picture("kr-5-messenger-apps")
    }

    @Test
    fun aKoreanPhoneSetToEnglishShowsTheExampleOfTheUnitedStatesAndNotOneKoreanLetter() {
        simCountry("kr")
        // The example of South Korea is written in Korean: beside English words it would be the only Korean there.
        bandIs("en", "You received \$120.00 → your server")
        bandIs("en-US", "You received \$120.00 → your server")
        // A language the app is not translated into reads the English texts, so it gets the same example.
        bandIs("ja", "You received \$120.00 → your server")
        show(Route.Main(), "en")
        // The recipes are not an example: the ones this phone can use are still suggested.
        until { shown("Bank transactions") }
        nothingKorean("the first screen")
        picture("kr-en-1-first-screen")

        show(Route.Destination(), "en")
        until { shown("Where should it go?") }
        for (word in listOf("Original text", "U.S. Bank", "You received a Zelle® payment", "Jane Doe sent you \$120.00. Memo: Order 1042")) sees(word)
        nothingKorean("the screen of the server")
        picture("kr-en-2-what-will-be-sent")

        // The test sends what the screen shows.
        val sent = testSent("Send a test", "Your server got it")
        assertTrue(sent, sent.contains("\"app\":\"com.usbank.mobilebanking\"") && sent.contains("Jane Doe sent you \$120.00"))
        assertFalse("nothing Korean goes", sent.contains("농협") || sent.contains("15882100"))
        nothingKorean("the screen after the test")

        if (Edition.readsTexts) {
            show(Route.Numbers(), "en")
            until { field("Add a sender") }
            until { anywhere("e.g. 12345") }
            assertFalse(anywherePart("1588"))
            nothingKorean("the screen of the senders")
        }

        show(Route.Recipe("global.messenger.chat"), "en")
        until { shown("KakaoTalk") }
        assertEquals(listOf("KakaoTalk", "WhatsApp", "WhatsApp Business", "Messenger", "Telegram", "Signal", "LINE"), messengersShown())
    }

    @Test
    fun aPhoneOfACountryWithoutAnExampleShowsTheAppsOwnAndNeverAnotherCountrys() {
        val country = countryWithoutExample()
        simCountry(country)
        bandIs("en", "Alerts you choose → your server")
        show(Route.Main(), "en")
        until { shown("Messenger notifications") }
        nothingKorean("the first screen")
        picture("none-1-first-screen")

        show(Route.Recipe("global.messenger.chat"), "en")
        until { shown("WhatsApp") }
        // No app of the recipe is made here: the order of the recipe.
        assertEquals(listOf("WhatsApp", "WhatsApp Business", "Messenger", "Telegram", "Signal", "LINE", "KakaoTalk"), messengersShown())
        nothingKorean("the apps of the messenger recipe")

        show(Route.Destination(), "en")
        until { shown("Where should it go?") }
        sees("Original text")
        sees("PickyRelay")
        sees("Test alert")
        sees("This is a test alert from PickyRelay.")
        notShown("U.S. Bank")
        nothingKorean("the screen of the server")
        picture("none-2-what-will-be-sent")

        val sent = testSent("Send a test", "Your server got it")
        assertTrue(sent, sent.contains("\"test\":true") && sent.contains("\"source\":\"push\"") && sent.contains("\"from\":null"))
        // It says where it comes from: this very app.
        assertTrue(sent, sent.contains("\"app\":\"${app.packageName}\""))
        assertTrue(sent, sent.contains("\"title\":\"Test alert\"") && sent.contains("\"text\":\"This is a test alert from PickyRelay.\""))
        until { shownPart("Sent 1 made-up alert marked as a test.") }
        assertFalse(shownPart("made-up transaction"))
        nothingKorean("the screen after the test")
        picture("none-3-test-sent")

        if (Edition.readsTexts) {
            show(Route.Numbers(), "en")
            until { field("Add a sender") }
            assertFalse("no number of another country is shown", anywherePart("e.g."))
            nothingKorean("the screen of the senders")
            picture("none-4-sender-hint")
        }
    }

    @Test
    fun aPhoneOfACountryWithoutAnExampleSetToKoreanReadsTheAppsOwnInKorean() {
        simCountry(countryWithoutExample())
        bandIs("ko", "고른 알림 → 내 서버")
        show(Route.Main(), "ko")
        until { shown("메신저 알림") }
        show(Route.Destination(), "ko")
        until { shown("어디로 보낼까요?") }
        for (word in listOf("받은 글 그대로", "피키릴레이", "시험 알림", "피키릴레이가 보낸 시험 알림이에요.")) sees(word)
        notShown("농협은행")
        val sent = testSent("시험 보내기", "서버가 잘 받았어요")
        assertTrue(sent, sent.contains("\"title\":\"시험 알림\"") && sent.contains("\"text\":\"피키릴레이가 보낸 시험 알림이에요.\""))
        until { shownPart("시험이라고 표시한 가짜 알림 1건을 보냈어요.") }
        picture("none-ko-3-test-sent")
    }

    @Test
    fun aPhoneOfIndiaKeepsItsBandAndGetsTheAppsOwnForTheRest() {
        simCountry("in")
        bandIs("en", "₹1,500 received → your server")
        show(Route.Main(), "en")
        until { shown("Messenger notifications") }
        picture("in-1-first-screen")
        show(Route.Destination(), "en")
        until { shown("Where should it go?") }
        sees("Test alert")
        nothingKorean("the screen of the server")
    }

    // ── helpers ──

    /** The phone's SIM is of the country [iso]. */
    private fun simCountry(iso: String) {
        shadowOf(app.getSystemService(TelephonyManager::class.java)).setSimCountryIso(iso)
    }

    /** A country the recipe list of this repository has no example for. */
    private fun countryWithoutExample(): String {
        val listed = (RepoFiles.json(File(RepoFiles.root, "recipes/list.json"))["examples"] as? JsonArray).orEmpty().map { it.jsonPrimitive.content }
        return listOf("gb", "nz", "ie", "za").first { it !in listed }
    }

    /** What the one window of a test shows: a screen of the app, or only the words of the band of the first screen. */
    private data class Scene(val n: Int, val language: String, val route: Route?)

    private var scene by mutableStateOf<Scene?>(null)
    private var scenes = 0
    private var said = ""

    /** A window takes its content once; what it shows changes with [scene]. */
    private fun put(language: String, route: Route?) {
        val first = scenes == 0
        scene = Scene(++scenes, language, route)
        if (first) {
            compose.setContent {
                val now = scene ?: return@setContent
                key(now) {
                    if (now.route != null) {
                        Stage(Look("live", now.route, language = now.language), world)
                    } else {
                        InLanguage(now.language, world) { said = mainFlow(exampleNow()?.sample) }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun show(route: Route, language: String) = put(language, route)

    /**
     * The band at the top of the first screen says [words] on this phone, set to [language]. The band is part of a
     * picture that a screen reader skips, so the screen does not tell its words: they are made here the way the
     * first screen makes them (the example of the phone's country, in the sentence of the phone's language).
     */
    private fun bandIs(language: String, words: String) {
        said = ""
        put(language, null)
        try {
            until { said == words }
        } catch (e: ComposeTimeoutException) {
            throw AssertionError("the band should say “$words” but says “$said”", e)
        }
    }

    /** Types the address of this test's server, presses [button] and gives back what the server got. */
    private fun testSent(button: String, done: String): String {
        val before = server.requestCount
        until { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasSetTextAction()).performTextInput(server.url("/hook").toString())
        compose.waitForIdle()
        press(button)
        until { shown(done) }
        assertEquals("one made-up alert went, and nothing else", before + 1, server.requestCount)
        return server.takeRequest().body?.utf8().orEmpty()
    }

    private fun nodes(matcher: SemanticsMatcher, unmerged: Boolean = false) = compose.onAllNodes(matcher, useUnmergedTree = unmerged).fetchSemanticsNodes()

    private fun shown(text: String): Boolean = nodes(hasText(text)).isNotEmpty()

    private fun shownPart(text: String): Boolean = nodes(hasText(text, substring = true)).isNotEmpty()

    /** Also inside a field: the hint of an empty field is part of the field. */
    private fun anywhere(text: String): Boolean = nodes(hasText(text), unmerged = true).isNotEmpty() || shown(text)

    private fun anywherePart(text: String): Boolean = nodes(hasText(text, substring = true), unmerged = true).isNotEmpty() || shownPart(text)

    private fun clickable(text: String): Boolean = nodes(hasText(text) and hasClickAction()).isNotEmpty()

    /** The field to type into that is called [label]: its label is read aloud with it, not as a text of its own. */
    private fun field(label: String): Boolean = nodes(hasContentDescription(label) and hasSetTextAction()).isNotEmpty()

    private fun sees(text: String) = assertTrue("“$text” should be on the screen", shown(text))

    private fun notShown(text: String) = assertFalse("“$text” should not be on the screen", shown(text))

    private fun press(text: String) {
        compose.onNode(hasText(text) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    /** Every text the screen shows, in the order of the screen. */
    private fun texts(): List<String> = nodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), unmerged = true)
        .flatMap { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }

    /** The apps of the messenger recipe the screen lists, in its order. */
    private fun messengersShown(): List<String> = texts().filter { it in messengers }

    /** Not one Korean letter on the screen: what a phone of another country must never see. */
    private fun nothingKorean(where: String) {
        val korean = texts().filter { text -> text.any { it in '\uAC00'..'\uD7A3' || it in '\u3131'..'\u318E' } }
        assertTrue("$where shows Korean on a phone of another country: $korean", korean.isEmpty())
    }

    private fun picture(name: String) {
        compose.waitForIdle()
        val folder = File(File(System.getProperty("pickyrelay.shots.dir") ?: "build/shots", BuildConfig.EDITION), "examples").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { photograph(compose.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun until(condition: () -> Boolean) {
        compose.waitUntil(10_000) {
            shadowOf(Looper.getMainLooper()).idle()
            condition()
        }
    }
}
