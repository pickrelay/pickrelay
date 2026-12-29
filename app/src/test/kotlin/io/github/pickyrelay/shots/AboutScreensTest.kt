package io.github.pickyrelay.shots

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.pickyrelay.BuildConfig
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.Live
import io.github.pickyrelay.app.Prefs
import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.app.World
import io.github.pickyrelay.edition.EditionParts
import io.github.pickyrelay.recipe.ListFetch
import io.github.pickyrelay.recipe.ListKeys
import io.github.pickyrelay.recipe.ListSource
import io.github.pickyrelay.recipe.RecipeBook
import io.github.pickyrelay.recipe.Recipes
import io.github.pickyrelay.recipe.RepoFiles
import io.github.pickyrelay.security.PlainSecretBox
import io.github.pickyrelay.send.ConnectionLog
import io.github.pickyrelay.ui.kit.Times
import io.github.pickyrelay.ui.screens.policyDate
import io.github.pickyrelay.update.AboutLinks
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.HttpUrl.Companion.toHttpUrl
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Assume.assumeTrue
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
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * "About" (50) with the real app behind it: what it tells about newer versions, where its rows lead, and the licences
 * of what this very build holds; what the privacy policy (51) takes from the build; and the guide "Show me how" opens
 * on the screen that asks where to send (3). Nothing here leaves the test: the only server is one this test runs
 * itself, and an address that would open in the phone's internet app is only looked at. Both editions run it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-xhdpi")
class AboutScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app: Application = RuntimeEnvironment.getApplication()
    private val server = MockWebServer()
    private val keys = ListKeys()
    private val code = "https://github.com/example-org/example-repo"
    private val links = AboutLinks(code.toHttpUrl(), "$code/issues".toHttpUrl(), "$code/releases".toHttpUrl())
    private lateinit var relay: Relay
    private lateinit var world: World

    private val korean: Context by lazy { inLanguage("ko") }
    private val english: Context by lazy { inLanguage("en") }

    /** The language the screens are shown in; set before the first of them is shown. */
    private var language = "ko"

    private fun inLanguage(tag: String): Context {
        val config = Configuration(compose.activity.resources.configuration).apply { setLocales(LocaleList.forLanguageTags(tag)) }
        return compose.activity.createConfigurationContext(config)
    }

    @Before
    fun setUp() {
        val work = androidx.work.Configuration.Builder()
            .setExecutor(SynchronousExecutor())
            .setTaskExecutor(SynchronousExecutor())
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(app, work)
        server.start()
        start()
    }

    @After
    fun tearDown() {
        server.close()
        WorkManagerTestInitHelper.closeWorkDatabase()
        Relay.forgetForTests()
    }

    /**
     * The real app of a build that points to [about].
     *
     * @param about null: what this very build names (its brand.json)
     * @param downloads the build downloads its recipe list, from this test's server
     */
    private fun start(about: AboutLinks? = links, downloads: Boolean = true) {
        Relay.forgetForTests()
        val fetch = ListFetch(
            ListFetch.client().newBuilder().readTimeout(1, TimeUnit.SECONDS).callTimeout(5, TimeUnit.SECONDS).build(),
            onCall = { ConnectionLog.count(app, ConnectionLog.Place.RECIPES) },
            allowed = { it.host == server.hostName },
        )
        val source = ListSource(if (downloads) server.url("/v1/list.json") else null, listOf(keys.publicKey))
        relay = Relay.forTests(app, PlainSecretBox(), listSource = source, listFetch = fetch, aboutLinks = about)
        world = World(Prefs(app), live = Live(app))
    }

    // ── newer versions ──

    @Test
    fun itTellsNothingBeforeAListCameAndLooksWhenAsked() {
        assumeFalse(Edition.isPlay)
        show(Route.About)
        until { clickable(word(R.string.about_check)) }
        sees(word(R.string.settings_version).replace("{version}", BuildConfig.VERSION_NAME))
        sees(word(R.string.about_what))
        // Nothing is known yet, so nothing is claimed; and opening the screen asked nobody.
        notShown(word(R.string.about_latest))
        assertFalse(anyWith("확인했어요"))
        assertEquals(0, server.requestCount)

        serve(list(2, null))
        press(word(R.string.about_check))
        until { shown(word(R.string.about_latest)) }
        sees(word(R.string.about_checked).replace("{when}", Times.passed(0, 0, Locale.KOREAN)))
        notShown(word(R.string.about_failed))
        // The news is on the screen before the look is over (the list it brought is taken into use first),
        // so the button comes back a moment later.
        until { clickable(word(R.string.about_check)) }
        assertEquals(1, server.requestCount)
    }

    @Test
    fun aNewerVersionIsToldWithWhereThisCopyGetsIt() {
        assumeFalse(Edition.isPlay)
        show(Route.About)
        until { clickable(word(R.string.about_check)) }
        serve(list(2, release(BuildConfig.VERSION_CODE + 1, more = ""","notes":{"en":"Faster","ko":"더 빨라요"},"url":"https://elsewhere.example/app.apk"""")))
        press(word(R.string.about_check))
        val told = word(R.string.about_new).replace("{version}", "9.9.9")
        until { shown(told) }
        sees("더 빨라요")
        sees(word(R.string.about_keep))
        // The version is there to get: nothing is left to look for.
        notShown(word(R.string.about_check))
        notShown(word(R.string.about_latest))

        press(word(R.string.about_get).replace("{store}", "GitHub"))
        val opened = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, opened.action)
        assertEquals("the address written in the app, never one from the list", "$code/releases", opened.dataString)

        // The bottom of the settings tells it too, where the version is.
        show(Route.Settings)
        until { shown(told) }
        notShown(word(R.string.settings_version).replace("{version}", BuildConfig.VERSION_NAME))
    }

    @Test
    fun aVersionWithoutALineIsToldWithoutOne() {
        assumeFalse(Edition.isPlay)
        take(list(2, release(BuildConfig.VERSION_CODE + 1, version = "2.0.0")))
        show(Route.About)
        until { shown(word(R.string.about_new).replace("{version}", "2.0.0")) }
        assertTrue(clickable(word(R.string.about_get).replace("{store}", "GitHub")))
        assertEquals("what the list in use says needs no download", 0, server.requestCount)
    }

    @Test
    fun aLookThatBringsNothingSaysSo() {
        assumeFalse(Edition.isPlay)
        show(Route.About)
        until { clickable(word(R.string.about_check)) }
        server.enqueue(MockResponse.Builder().code(500).build())
        press(word(R.string.about_check))
        until { shown(word(R.string.about_failed)) }
        notShown(word(R.string.about_latest))

        // Signed by someone else: as good as nothing.
        serve(ListKeys().file(listBytes(2, release(BuildConfig.VERSION_CODE + 1))))
        press(word(R.string.about_check))
        until { server.requestCount == 2 && clickable(word(R.string.about_check)) }
        sees(word(R.string.about_failed))
        assertFalse(anyWith("9.9.9"))

        serve(list(2, null))
        press(word(R.string.about_check))
        until { shown(word(R.string.about_latest)) }
        notShown(word(R.string.about_failed))
    }

    @Test
    fun withAutomaticUpdatesOffItSaysSoAndStillLooksWhenAsked() {
        assumeFalse(Edition.isPlay)
        compose.await { relay.settings.update { it.copy(listAuto = false) } }
        show(Route.About)
        until { shown(word(R.string.about_auto_off)) }
        notShown(word(R.string.about_latest))

        serve(list(2, release(BuildConfig.VERSION_CODE + 1)))
        press(word(R.string.about_check))
        until { shown(word(R.string.about_new).replace("{version}", "9.9.9")) }
        assertEquals("the person keeps the list they have", 1, compose.await { relay.recipes.read() }.version)
    }

    @Test
    fun aCopyFromFDroidIsSentToFDroid() {
        assumeFalse(Edition.isPlay)
        shadowOf(app.packageManager).setInstallSourceInfo(app.packageName, "org.fdroid.fdroid", "org.fdroid.fdroid")
        take(list(2, release(BuildConfig.VERSION_CODE + 1)))
        show(Route.About)
        until { shown(word(R.string.about_new).replace("{version}", "9.9.9")) }
        press(word(R.string.about_get).replace("{store}", "F-Droid"))
        assertEquals("https://f-droid.org/packages/${app.packageName}/", shadowOf(compose.activity).nextStartedActivity.dataString)
    }

    @Test
    fun aBuildThatCannotLookSaysNothingAboutVersions() {
        assumeFalse(Edition.isPlay)
        // It downloads no list: there is nothing true to say, and no button that could do anything.
        start(downloads = false)
        show(Route.About)
        until { shown(word(R.string.about_privacy)) }
        notShown(word(R.string.about_check))
        notShown(word(R.string.about_latest))
        notShown(word(R.string.about_auto_off))
        notShown(word(R.string.about_play))
    }

    @Test
    fun thePlayEditionOnlySaysWhereItsVersionsComeFrom() {
        assumeTrue(Edition.isPlay)
        assertNull("the Play build holds nothing that looks for a version", EditionParts.updates(app))
        // Even with a list in use that tells of a newer version of this very app.
        take(list(2, release(BuildConfig.VERSION_CODE + 1)))
        show(Route.About)
        until { shown(word(R.string.about_play)) }
        notShown(word(R.string.about_check))
        notShown(word(R.string.about_latest))
        assertFalse(anyWith("9.9.9"))
        assertFalse(anyWith("F-Droid"))
        show(Route.Settings)
        until { shown(word(R.string.settings_version).replace("{version}", BuildConfig.VERSION_NAME)) }
        assertFalse(anyWith("9.9.9"))
        assertEquals(0, server.requestCount)
    }

    // ── the rows ──

    @Test
    fun theRowsOpenWhatTheBuildNames() {
        show(Route.About)
        until { clickable(word(R.string.about_code)) }
        press(word(R.string.about_code))
        val source = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, source.action)
        assertEquals(code, source.dataString)

        // A report opens as a new issue with three facts written into it, and nothing else of the phone.
        sees(word(R.string.about_bug_why))
        press(word(R.string.about_bug))
        val report = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, report.action)
        val url = report.dataString!!.toHttpUrl()
        assertEquals("$code/issues/new", url.newBuilder().query(null).build().toString())
        assertEquals(setOf("body"), url.queryParameterNames)
        assertEquals(
            "\n\n---\nPhone: ${Build.MANUFACTURER} ${Build.MODEL}\n" +
                "App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}, ${BuildConfig.EDITION})\n" +
                "Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n",
            url.queryParameter("body"),
        )
        assertEquals("nothing was sent by the app itself", 0, server.requestCount)
        assertNull(shadowOf(compose.activity).nextStartedActivity)
    }

    @Test
    fun reportsThatGoElsewhereOpenThatPlaceAsItIs() {
        start(about = AboutLinks(null, "https://example.com/contact".toHttpUrl(), null))
        show(Route.About)
        until { clickable(word(R.string.about_bug)) }
        // Nothing is written into that page, so the line that says what is written is not there.
        notShown(word(R.string.about_bug_why))
        sees("example.com")
        press(word(R.string.about_bug))
        assertEquals(Uri.parse("https://example.com/contact"), shadowOf(compose.activity).nextStartedActivity.data)
        // No address for the code: no row.
        notShown(word(R.string.about_code))
    }

    @Test
    fun aBuildThatNamesNoPlaceShowsNoRowForIt() {
        start(about = AboutLinks.NONE)
        show(Route.About)
        until { shown(word(R.string.about_privacy)) }
        notShown(word(R.string.about_code))
        notShown(word(R.string.about_bug))
        notShown(word(R.string.about_bug_why))
        // Nowhere to get a version from: nothing is said about versions (the Play edition says its own line).
        notShown(word(R.string.about_check))
        sees(word(R.string.about_licenses))
    }

    // ── the privacy policy (51) ──

    @Test
    fun thePolicyNamesWhereToAskAndOpensItsPageOnTheWeb() {
        val onTheWeb = mapOf(AboutLinks.EVERY_LANGUAGE to "https://example.com/privacy".toHttpUrl())
        start(about = AboutLinks(null, null, null, privacyUrls = onTheWeb, email = "privacy@example.com"))
        show(Route.Privacy)
        until { clickable(word(R.string.policy_web)) }
        sees(word(R.string.policy_ask))
        sees(word(R.string.policy_ask_why))
        sees("privacy@example.com")
        // The address on the samples of the design is not this build's.
        assertFalse(anyWith("help@example.com"))

        press(word(R.string.policy_web))
        val page = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, page.action)
        assertEquals("https://example.com/privacy", page.dataString)
        assertNull(shadowOf(compose.activity).nextStartedActivity)
        assertEquals("nothing was sent by the app itself", 0, server.requestCount)
    }

    @Test
    fun aPolicyWithNowhereToAskAndNoPageOnTheWebShowsNeither() {
        start(about = AboutLinks.NONE)
        show(Route.Privacy)
        until { shown(word(R.string.policy_change)) }
        sees(word(R.string.policy_change_why))
        notShown(word(R.string.policy_ask))
        notShown(word(R.string.policy_ask_why))
        notShown(word(R.string.policy_web))
        assertFalse(anyWith("@"))
        // The rest of the policy is there as ever.
        sees(word(R.string.policy_lead))
        sees(word(R.string.policy_delete))
    }

    /** A brand whose policy has a page for every language and one of its own in Korean. */
    private val pagePerLanguage = AboutLinks(
        null, null, null,
        privacyUrls = mapOf(
            AboutLinks.EVERY_LANGUAGE to "https://example.com/privacy".toHttpUrl(),
            "ko" to "https://example.com/ko/privacy".toHttpUrl(),
        ),
    )

    @Test
    fun shownInKoreanThePolicyOpensItsKoreanPage() {
        start(about = pagePerLanguage)
        show(Route.Privacy)
        until { clickable(word(R.string.policy_web)) }
        press(word(R.string.policy_web))
        assertEquals("https://example.com/ko/privacy", shadowOf(compose.activity).nextStartedActivity.dataString)
        assertNull(shadowOf(compose.activity).nextStartedActivity)
        assertEquals("nothing was sent by the app itself", 0, server.requestCount)
    }

    @Test
    fun shownInALanguageWithoutAPageOfItsOwnThePolicyOpensThePageForEveryLanguage() {
        language = "en"
        start(about = pagePerLanguage)
        show(Route.Privacy)
        val button = english.getString(R.string.policy_web)
        until { clickable(button) }
        press(button)
        assertEquals("https://example.com/privacy", shadowOf(compose.activity).nextStartedActivity.dataString)
        assertNull(shadowOf(compose.activity).nextStartedActivity)
        assertEquals("nothing was sent by the app itself", 0, server.requestCount)
    }

    @Test
    fun thePolicyNamesTheDayItLastChangedTheWayTheLanguageWritesADay() {
        // The year, the month by its name, the day.
        assertEquals("2026년 12월 25일", policyDate("2026-12-25", Locale.KOREA))
        assertEquals("December 25, 2026", policyDate("2026-12-25", Locale.US))
        assertEquals("2027년 1월 3일", policyDate("2027-01-03", Locale.KOREA))
        assertEquals("January 3, 2027", policyDate("2027-01-03", Locale.US))

        // The table of screen texts names the day once, as a day there is. It is not a text to translate.
        val day = word(R.string.policy_day)
        assertEquals(day, LocalDate.parse(day).toString())
        assertEquals(day, english.getString(R.string.policy_day))

        start(about = AboutLinks.NONE)
        show(Route.Privacy)
        until { shown(word(R.string.policy_change)) }
        sees(word(R.string.policy_date).replace("{date}", policyDate(day, Locale.KOREA)))
        assertFalse("the day is shown as a date, not the way the table writes it", anyWith(day))
    }

    @Test
    fun thePolicyOfThisBuildShowsWhatItsBrandNames() {
        // Read the way the app reads it, so this holds whatever the brand of this build names.
        val named = app.assets.open("brand.json").use { AboutLinks.parse(it.readBytes()) }
        start(about = null)
        show(Route.Privacy)
        until { shown(word(R.string.policy_change)) }
        val mail = named.email
        if (mail != null) sees(mail) else notShown(word(R.string.policy_ask))
        // The screens of this test are shown in Korean.
        assertEquals(named.privacyUrl(Locale.forLanguageTag(language)) != null, clickable(word(R.string.policy_web)))
    }

    // ── the guide for a person without a server (3) ──

    /** A brand whose guide has a page for every language and one of its own in Korean. */
    private val guidePerLanguage = AboutLinks(
        null, null, null,
        guideUrls = mapOf(
            AboutLinks.EVERY_LANGUAGE to "https://example.com/guide".toHttpUrl(),
            "ko" to "https://example.com/ko/guide".toHttpUrl(),
        ),
    )

    /** Opens "No server?" on the screen that asks where to send, read in the language of [texts]. */
    private fun openNoServer(texts: Context) {
        show(Route.Destination())
        val row = texts.getString(R.string.dest_no_server)
        until { clickable(row) }
        // Closed, the row shows nothing of what is inside it.
        notShown(texts.getString(R.string.dest_guide))
        notShown(texts.getString(R.string.dest_without))
        press(row)
        until { clickable(texts.getString(R.string.dest_without)) }
    }

    @Test
    fun showMeHowOpensTheGuideInTheLanguageTheAppIsShownIn() {
        start(about = guidePerLanguage)
        openNoServer(korean)
        sees(word(R.string.dest_no_server_help))

        press(word(R.string.dest_guide))
        val page = shadowOf(compose.activity).nextStartedActivity
        assertNotNull("the button opens something", page)
        assertEquals(Intent.ACTION_VIEW, page.action)
        assertEquals("https://example.com/ko/guide", page.dataString)
        assertNull(shadowOf(compose.activity).nextStartedActivity)
        assertEquals("nothing was sent by the app itself", 0, server.requestCount)
    }

    @Test
    fun shownInALanguageWithoutAGuideOfItsOwnItOpensTheGuideForEveryLanguage() {
        language = "en"
        start(about = guidePerLanguage)
        openNoServer(english)
        sees(english.getString(R.string.dest_no_server_help))

        press(english.getString(R.string.dest_guide))
        val page = shadowOf(compose.activity).nextStartedActivity
        assertNotNull("the button opens something", page)
        assertEquals(Intent.ACTION_VIEW, page.action)
        assertEquals("https://example.com/guide", page.dataString)
        assertNull(shadowOf(compose.activity).nextStartedActivity)
        assertEquals("nothing was sent by the app itself", 0, server.requestCount)
    }

    @Test
    fun aBuildThatNamesNoGuideOffersNone() {
        start(about = AboutLinks.NONE)
        openNoServer(korean)
        // A button that leads nowhere is not shown, and neither is the note that promises a guide.
        notShown(word(R.string.dest_guide))
        notShown(word(R.string.dest_no_server_help))
        // Starting without a server is still offered.
        sees(word(R.string.dest_later))
        assertTrue(clickable(word(R.string.dest_without)))
    }

    @Test
    fun thisBuildOpensTheGuideItsBrandNames() {
        // Read the way the app reads it, so this holds whatever the brand of this build names.
        val named = app.assets.open("brand.json").use { AboutLinks.parse(it.readBytes()) }
        start(about = null)
        openNoServer(korean)
        // The screens of this test are shown in Korean.
        val guide = named.guideUrl(Locale.forLanguageTag(language))
        assertEquals(guide != null, clickable(word(R.string.dest_guide)))
        assertEquals(guide != null, shown(word(R.string.dest_no_server_help)))
        if (guide != null) {
            press(word(R.string.dest_guide))
            val page = shadowOf(compose.activity).nextStartedActivity
            assertNotNull("the button opens something", page)
            assertEquals(Intent.ACTION_VIEW, page.action)
            assertEquals(guide.toString(), page.dataString)
        }
    }

    @Test
    fun theOfficialAppOpensTheGuideOnItsHomePage() {
        assumeTrue(BuildConfig.FLAVOR_brand == "default")
        // These two addresses are inside every released app: the home page keeps answering at them, whatever it
        // shows there. A build that named none would bring back the button that did nothing (version 0.1.0).
        val named = app.assets.open("brand.json").use { AboutLinks.parse(it.readBytes()) }
        assertEquals("https://pickyrelay.com/ko/guide/google-sheets/", named.guideUrl(Locale.KOREA)?.toString())
        for (other in listOf(Locale.US, Locale.UK, Locale.JAPAN, Locale.ROOT)) {
            assertEquals(other.toLanguageTag(), "https://pickyrelay.com/guide/google-sheets/", named.guideUrl(other)?.toString())
        }
    }

    // ── licences ──

    @Test
    fun theLicencesAreThoseOfWhatThisBuildHolds() {
        val list = Recipes.json.parseToJsonElement(app.assets.open("licenses/list.json").bufferedReader().use { it.readText() }) as JsonArray
        val names = list.map { entry -> ((entry as JsonObject).getValue("name") as JsonPrimitive).takeIf { it !is JsonNull }?.content }
        assertNull("the app itself comes first", names.first())
        for (expected in listOf("AndroidX", "Kotlin", "OkHttp", "Okio", "RE2/J", "IBM Plex Sans KR", "Public Suffix List")) {
            assertTrue("$expected is in ${names.drop(1)}", expected in names)
        }

        show(Route.About)
        until { clickable(word(R.string.about_licenses)) }
        sees(word(R.string.head_count).replace("{n}", names.size.toString()))
        notShown("RE2/J")
        press(word(R.string.about_licenses))
        until { shown("RE2/J") }
        for (name in names) sees(name ?: word(R.string.app_name))

        // Each opens the whole text the app carries for it.
        press("RE2/J")
        until { shown("BSD 3-Clause License") }
        assertTrue(anyWith("Redistributions in binary form must reproduce the above copyright"))
        show(Route.License(names.indexOf("Public Suffix List")))
        until { shown("Mozilla Public License 2.0") }
        assertTrue(anyWith("https://mozilla.org/MPL/2.0/"))
        show(Route.License(0))
        until { shown("Apache License 2.0") }
        sees(word(R.string.app_name))
        assertTrue(anyWith("TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION"))
        // A number past the end of the list shows nothing rather than another licence.
        show(Route.License(names.size))
        compose.waitForIdle()
        assertFalse(anyWith("License"))
    }

    // ── helpers ──

    /** The bytes of a list of this repository's recipes that says [releases] about new versions. */
    private fun listBytes(version: Int, releases: String?): ByteArray {
        val recipes = RepoFiles.recipeFolders.joinToString(",") { File(it, "recipe.json").readText(Charsets.UTF_8) }
        val more = if (releases == null) "" else ""","releases":$releases"""
        return """{"schema":1,"version":$version,"published":"2026-12-23","recipes":[$recipes]$more}""".toByteArray(Charsets.UTF_8)
    }

    /** The same, signed by the maintainer of this build. */
    private fun list(version: Int, releases: String?): ByteArray = keys.file(listBytes(version, releases))

    private fun release(code: Int, version: String = "9.9.9", more: String = "") = """{"${app.packageName}":{"version":"$version","code":$code$more}}"""

    private fun serve(file: ByteArray) = server.enqueue(MockResponse.Builder().code(200).body(Buffer().write(file)).build())

    /** The list comes into use the way the daily download brings it. */
    private fun take(file: ByteArray) = assertEquals(RecipeBook.Taken.NEW, compose.await { relay.recipes.take(file) })

    /** Which screen is shown, and the how-manieth it is: the same screen shown again starts anew. */
    private var showing by mutableStateOf<Pair<Int, Route>?>(null)

    private fun show(route: Route) {
        val first = showing == null
        showing = (showing?.first ?: 0) + 1 to route
        if (first) compose.setContent { showing?.let { (turn, now) -> key(turn) { Stage(Look("live", now, language = language), world) } } }
        compose.waitForIdle()
    }

    private fun word(id: Int): String = korean.getString(id)

    private fun nodes(matcher: SemanticsMatcher) = compose.onAllNodes(matcher).fetchSemanticsNodes()

    private fun shown(text: String): Boolean = nodes(hasText(text)).isNotEmpty()

    /** Whether any text on the screen holds [part]. */
    private fun anyWith(part: String): Boolean = nodes(hasText(part, substring = true)).isNotEmpty()

    private fun clickable(text: String): Boolean = nodes(hasText(text) and hasClickAction()).isNotEmpty()

    private fun sees(text: String) = assertTrue("“$text” should be on the screen", shown(text))

    private fun notShown(text: String) = assertFalse("“$text” should not be on the screen", shown(text))

    private fun press(text: String) {
        compose.onNode(hasText(text) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    /** Waits for what the real app does off the screen's thread: the screen follows a moment later. */
    private fun until(condition: () -> Boolean) {
        compose.waitUntil(10_000) {
            shadowOf(Looper.getMainLooper()).idle()
            condition()
        }
    }
}
