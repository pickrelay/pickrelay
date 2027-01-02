package io.github.pickyrelay.shots

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import android.os.Looper
import android.telephony.TelephonyManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOff
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.pickyrelay.R
import io.github.pickyrelay.alive.QuietLine
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.DestinationStart
import io.github.pickyrelay.app.Live
import io.github.pickyrelay.app.MyRecipesView
import io.github.pickyrelay.app.Prefs
import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.app.World
import io.github.pickyrelay.notify.AppNameList
import io.github.pickyrelay.permission.AccessLog
import io.github.pickyrelay.recipe.RecipeChoices
import io.github.pickyrelay.recipe.RepoFiles
import io.github.pickyrelay.relay.Choices
import io.github.pickyrelay.relay.Destination
import io.github.pickyrelay.relay.Keeping
import io.github.pickyrelay.relay.KeptWords
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.Reading
import io.github.pickyrelay.relay.RecipeUse
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.relay.Skip
import io.github.pickyrelay.relay.Way
import io.github.pickyrelay.security.PlainSecretBox
import io.github.pickyrelay.security.wrapString
import io.github.pickyrelay.send.Fail
import io.github.pickyrelay.send.LastFail
import io.github.pickyrelay.send.NetNow
import io.github.pickyrelay.send.SendStatus
import io.github.pickyrelay.send.TestSend
import io.github.pickyrelay.send.Webhook
import io.github.pickyrelay.store.LogResult
import io.github.pickyrelay.store.LogRow
import io.github.pickyrelay.store.StoreJson
import io.github.pickyrelay.ui.kit.Times
import io.github.pickyrelay.ui.screens.senderShown
import io.github.pickyrelay.ui.screens.whyNot
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

/**
 * The screens with the real app behind them (app/Live), not the samples of the design: what they show is what is
 * stored on the phone, and what is pressed is stored. Nothing here leaves the test: the only server is one this
 * test runs itself. Both editions run it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-xhdpi")
class LiveScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app: Application = RuntimeEnvironment.getApplication()
    private val server = MockWebServer()
    private val bank = "com.example.bank"
    private val shop = "com.example.shop"
    private val elsewhere = Destination("https://example.com/hook")
    private val talk = "com.kakao.talk"

    /** The name of the bank recipe of this repository, in Korean. */
    private val bankRecipe = "은행 거래내역 저장"
    private val box = PlainSecretBox()
    private lateinit var relay: Relay
    private lateinit var prefs: Prefs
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
        relay = Relay.forTests(app, box)
        prefs = Prefs(app)
        // The test of a server is sent as the real one is, with a phone that is online.
        world = World(prefs, live = Live(app, TestSend(Webhook(Webhook.client()), { NetNow.OK })))
        notificationAccess(true)
        AccessLog.forget(app)
        server.start()
    }

    @After
    fun tearDown() {
        server.close()
        notificationAccess(false)
        WorkManagerTestInitHelper.closeWorkDatabase()
        Relay.forgetForTests()
    }

    // ── home ──

    @Test
    fun homeTellsWhatReallyCameToday() {
        val now = System.currentTimeMillis()
        chosen { it.copy(apps = Reading(Mode.PICKED, picked = setOf(bank)), destination = elsewhere) }
        compose.await { relay.status.update { SendStatus(lastOkAt = now - 3 * 60_000 - 5_000) } }
        relay.db.addLog(LogRow(at = now, via = "APP", label = bank, result = LogResult.SENT, eventId = "E1", attempts = 1, sentAt = now, tookMs = 800))
        relay.db.addLog(LogRow(at = now, via = "APP", label = bank, result = LogResult.SENT, eventId = "E2", attempts = 1, sentAt = now, tookMs = 900))
        relay.db.addLog(LogRow(at = now, via = "APP", label = shop, result = LogResult.NOT_SENT, reason = Skip.NOT_APP.name))
        assertFalse(prefs.started)

        show(Route.Home())
        until { shown(word(R.string.home_ok)) }

        sees(word(R.string.home_last).replace("{when}", "3분 전"))
        sees("오늘 온 3건 가운데 2건만 나갔어요.")
        sees(plural(R.plurals.common_apps, 1, "n" to 1))
        sees("example.com")
        sees(word(R.string.home_sent_today).replace("{n}", "2"))
        // No recipes yet: what is read was chosen by hand.
        sees(word(R.string.common_custom))
        if (Edition.readsTexts) sees(word(R.string.common_off)) else notShown(word(R.string.common_texts))
        // Home was reached, and something came: the app opens here from now on.
        until { prefs.started && prefs.arrived }
    }

    @Test
    fun homeWithoutAServerSaysWhereThingsStay() {
        chosen { it.copy(apps = Reading(Mode.PICKED, picked = setOf(bank)), keep = Keeping(on = true)) }
        show(Route.Home())
        until { shown(word(R.string.home_no_dest)) }
        sees(word(R.string.home_no_dest_sub))
        assertTrue(clickable(word(R.string.home_no_dest_add)))
        fun quietLine() = QuietLine.of(QuietLine.Facts(stored())).words(korean)
        assertEquals("the quiet notification says the same", word(R.string.home_no_dest), quietLine())

        // Saving turned off: nothing is saved either, and home does not say that it is.
        chosen { it.copy(keep = it.keep.copy(on = false)) }
        until { shown(word(R.string.one_nothing)) }
        notShown(word(R.string.home_no_dest))
        assertEquals("nor does the quiet notification", word(R.string.one_nothing), quietLine())
    }

    @Test
    fun homeWithNothingChosenDoesNotWaitForAnAlert() {
        // A server, but nothing to read: no text sender, no app, and nothing is saved.
        chosen { it.copy(destination = elsewhere) }
        show(Route.Home())
        until { shown(word(R.string.one_nothing)) }
        sees(word(R.string.pick_sub))
        notShown(word(R.string.home_first))

        // The button leads to where it is chosen (the row of the list below shows the same words).
        compose.onAllNodes(hasText(word(R.string.common_custom)) and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        until { clickable(word(R.string.common_all)) }
        assertTrue("Back must return to Home", compose.activity.onBackPressedDispatcher.hasEnabledCallbacks())
    }

    @Test
    fun pausingIsStoredAndShown() {
        chosen { it.copy(apps = Reading(Mode.PICKED, picked = setOf(bank)), destination = elsewhere) }
        show(Route.Home())
        until { clickable(word(R.string.home_pause)) }

        press(word(R.string.home_pause))
        until { relay.settings.value?.paused == true && shown(word(R.string.home_paused)) }
        sees(word(R.string.home_paused_sub))

        press(word(R.string.home_resume))
        until { relay.settings.value?.paused == false && clickable(word(R.string.home_pause)) }
    }

    @Test
    fun readingThatWasNeverTurnedOnIsAsked() {
        notificationAccess(false)
        chosen { it.copy(apps = Reading(Mode.PICKED, picked = setOf(bank)), destination = elsewhere) }
        show(Route.Home())
        until { shown(word(R.string.home_no_apps)) }
        sees(word(R.string.home_never_on))
        sees(word(R.string.home_off_today))
        // Never turned on: the screen that says what is asked and why comes first.
        press(word(R.string.common_turn_on))
        until { shown(word(R.string.perm_apps)) }
    }

    @Test
    fun readingThatWasTurnedOffIsSaidWithItsTime() {
        chosen { it.copy(apps = Reading(Mode.PICKED, picked = setOf(bank)), destination = elsewhere) }
        // It was on, and then it was found off.
        AccessLog.look(app)
        notificationAccess(false)
        val at = System.currentTimeMillis()
        AccessLog.look(app, at)

        show(Route.Home())
        until { shown(word(R.string.home_no_apps)) }
        val time = Times.clock(at, java.util.Locale.forLanguageTag("ko"), android.text.format.DateFormat.is24HourFormat(app))
        sees(word(R.string.home_no_both_why).replace("{time}", time))
        assertTrue(clickable(word(R.string.home_fix)))
        assertTrue(clickable(word(R.string.home_source_off), exact = false))
    }

    // ── the history ──

    @Test
    fun theHistoryListsWhatCameAndDeletingKeepsTheCounts() {
        val now = System.currentTimeMillis()
        chosen { it.copy(apps = Reading(Mode.PICKED, picked = setOf(bank)), destination = elsewhere) }
        compose.await { relay.names.update { AppNameList(mapOf(bank to "Example Bank", shop to "Example Shop")) } }
        relay.db.addLog(LogRow(at = now, via = "APP", label = bank, result = LogResult.SENT, eventId = "E1", attempts = 1, sentAt = now, tookMs = 800))
        relay.db.addLog(LogRow(at = now, via = "APP", label = shop, result = LogResult.NOT_SENT, reason = Skip.NOT_APP.name))

        show(Route.Log)
        until { shown("Example Bank") && shown("Example Shop") }

        // A row tells why, when it is pressed.
        press("Example Bank")
        until { shown(word(R.string.log_got).replace("{sec}", "0.8")) }
        press("Example Shop")
        until { shown(word(R.string.log_not_app)) }

        // "Not sent" lists only what stayed.
        pressTab(word(R.string.log_not_sent))
        until { !shown("Example Bank") }
        sees("Example Shop")
        pressTab(word(R.string.common_all))
        until { shown("Example Bank") }

        // "Delete all" asks once.
        press(word(R.string.common_delete_all))
        sees(word(R.string.log_delete_ask))
        press(word(R.string.common_delete_all))
        until { shown(word(R.string.log_deleted)) }
        notShown("Example Bank")
        assertTrue(relay.db.recentLog(10).isEmpty())
        // Home's numbers of today stay as they were.
        assertEquals(2, relay.db.logSince(Times.startOfDay(now)).size)
    }

    @Test
    fun whateverTheReasonALineThatWasNotSentOpensToSayWhy() {
        val now = System.currentTimeMillis()
        chosen { it.copy(apps = Reading(Mode.PICKED, picked = setOf(bank)), destination = elsewhere) }
        // One line for every reason there is, each from an app with a name of its own.
        val apps = Skip.entries.associateWith { "com.example.reason${it.ordinal}" }
        compose.await { relay.names.update { AppNameList(apps.entries.associate { (skip, app) -> app to "Reason ${skip.ordinal}" }) } }
        for ((skip, app) in apps) {
            relay.db.addLog(LogRow(at = now - skip.ordinal, via = "APP", label = app, result = LogResult.NOT_SENT, reason = skip.name))
        }

        show(Route.Log)
        until { Skip.entries.all { shown("Reason ${it.ordinal}") } }
        for (skip in Skip.entries) {
            val words = whyNot(skip.name)
            assertNotNull("${skip.name} has words to say why", words)
            // A row that has nothing to say cannot be pressed: this one opens, and says it.
            assertTrue("the row of ${skip.name} opens", clickable("Reason ${skip.ordinal}"))
            press("Reason ${skip.ordinal}")
            until { shown(word(checkNotNull(words))) }
        }
        // The one that could not be opened in the first version, which had no words for it.
        assertEquals(R.string.log_unreadable, whyNot(Skip.UNREADABLE.name))
        // A reason only a newer version knows has no words here, and its row stays closed rather than opening empty.
        assertEquals(null, whyNot("SOMETHING_NEWER"))
        assertEquals(null, whyNot(null))
    }

    // ── settings ──

    @Test
    fun howLongToKeepIsStored() {
        show(Route.Settings)
        val month = plural(R.plurals.settings_days_one, 30, "days" to 30)
        until { clickable(month) }
        assertEquals(7, stored().keep.days)

        press(month)
        until { relay.settings.value?.keep?.days == 30 }
        press(word(R.string.settings_days_keep))
        until { stored().keep.days == null }
        until { shown(word(R.string.common_days_keep) + " " + word(R.string.common_only_here)) }
    }

    /**
     * Google Play: a reading permission that was never on is not asked from Settings. The person is led to the screen
     * that first says what is read and where it goes, or, with nothing of the kind chosen, to where it is chosen.
     */
    @Test
    fun settingsAsksForNothingBeforeTheBoxWasRead() {
        assumeTrue("only the app from Google Play has the box", Edition.isPlay)
        notificationAccess(false)
        val texts = turnOnLabel(R.string.perm_texts)
        val apps = turnOnLabel(R.string.perm_apps)

        chosen { it.copy(texts = Reading(Mode.PICKED, picked = setOf("15882100")), apps = Reading(Mode.OFF), destination = elsewhere) }
        // The settings screen again for each case, as if it were opened anew.
        var visit by mutableStateOf(0)
        compose.setContent { key(visit) { Stage(Look("live", Route.Settings), world) } }
        openPermissions()
        pressNamed(texts)
        until { shown(word(R.string.perm_tell_texts_only)) }
        assertNull("nothing is asked yet", shadowOf(compose.activity).lastRequestedPermission)

        // App notifications were not chosen: there is nothing to say about them, so they are chosen first.
        visit += 1
        openPermissions()
        pressNamed(apps)
        until { shown(word(R.string.pick_sub)) }
        assertNull("the phone's list is not opened", shadowOf(compose.activity).nextStartedActivity)

        chosen { it.copy(texts = Reading(Mode.OFF), apps = Reading(Mode.PICKED, picked = setOf(bank))) }
        visit += 1
        openPermissions()
        pressNamed(apps)
        until { shown(word(R.string.perm_tell)) }
        assertNull(shadowOf(compose.activity).nextStartedActivity)
        visit += 1
        openPermissions()
        pressNamed(texts)
        until { shown(word(R.string.pick_sub)) }

        // Whoever had it on before knows the box: the phone's list opens at once, as from home.
        notificationAccess(true)
        AccessLog.look(app)
        notificationAccess(false)
        visit += 1
        openPermissions()
        pressNamed(apps)
        assertNotNull(shadowOf(compose.activity).nextStartedActivity)
    }

    /** App notifications were on before and are off, and texts were never on: turning back on starts with the box. */
    @Test
    fun homeTellsAboutTextsFirstEvenWhenAppNotificationsWereOnBefore() {
        assumeTrue("only where texts are read", Edition.readsTexts)
        AccessLog.look(app)
        notificationAccess(false)
        AccessLog.look(app)
        chosen {
            it.copy(
                texts = Reading(Mode.PICKED, picked = setOf("15882100")),
                apps = Reading(Mode.PICKED, picked = setOf(bank)),
                destination = elsewhere,
            )
        }
        show(Route.Home())
        until { clickable(word(R.string.home_fix)) }
        press(word(R.string.home_fix))
        until { shown(word(R.string.perm_no_screen)) }
        assertNull("nothing is asked yet", shadowOf(compose.activity).lastRequestedPermission)
    }

    @Test
    fun deletingEverythingStartsOver() {
        val now = System.currentTimeMillis()
        prefs.started = true
        prefs.arrived = true
        prefs.tests = 2
        chosen { it.copy(apps = Reading(Mode.ALL), keep = Keeping(on = true, days = 30), destination = elsewhere, paused = true) }
        compose.await {
            relay.status.update { SendStatus(lastOkAt = now) }
            relay.names.update { AppNameList(mapOf(bank to "Example Bank")) }
        }
        relay.db.addLog(LogRow(at = now, via = "APP", label = bank, result = LogResult.SENT, eventId = "E1", attempts = 1, sentAt = now, tookMs = 800))
        relay.db.addWaiting(LogRow(at = now, via = "APP", label = bank, result = LogResult.WAITING), "E2", "p:AQ==", now)
        relay.db.keep(bank, "k1", now, "p:AA==", redacted = false, ongoing = false)

        show(Route.Settings)
        until { clickable(word(R.string.settings_reset)) }
        press(word(R.string.settings_reset))
        sees(word(R.string.settings_reset_ask))
        press(word(R.string.common_delete_all))

        // The first screen again, as after installing.
        until { shown(word(R.string.main_title)) }
        assertEquals(Settings(), relay.settings.value)
        assertEquals(SendStatus(), relay.status.value)
        assertEquals(AppNameList(), relay.names.value)
        assertFalse(relay.db.hasLog())
        assertEquals(0 to null, relay.db.waiting())
        assertEquals(0, relay.db.keptCount())
        assertFalse(prefs.started)
        assertFalse(prefs.arrived)
        assertEquals(0, prefs.tests)
    }

    // ── choosing ──

    @Test
    fun whatIsChosenByHandIsStoredAtOnce() {
        show(Route.Pick)
        val all = word(R.string.common_all)
        until { clickable(all) }
        // Looking at the screen stores nothing.
        assertEquals(Settings(), stored())

        // App notifications are the last of the cards.
        val segments = compose.onAllNodes(hasText(all) and hasClickAction())
        segments[segments.fetchSemanticsNodes().size - 1].performSemanticsAction(SemanticsActions.OnClick)
        until { relay.settings.value?.apps?.mode == Mode.ALL }

        val stored = relay.settings.value!!
        assertEquals("texts stay as the screen showed them", if (Edition.readsTexts) Mode.PICKED else Mode.OFF, stored.texts.mode)
        assertTrue("saving first, as the screen showed it", stored.keep.on)
    }

    @Test
    fun aSavedAppIsSentOnceItsSwitchIsOn() {
        val now = System.currentTimeMillis()
        chosen { it.copy(keep = Keeping(on = true)) }
        compose.await { relay.names.update { AppNameList(mapOf(bank to "Example Bank")) } }
        relay.db.keep(bank, "k1", now - 60_000, "p:AA==", redacted = false, ongoing = false)
        relay.db.keep(bank, "k2", now - 30_000, "p:AA==", redacted = false, ongoing = false)

        show(Route.Keep())
        until { shown(plural(R.plurals.saved_title, 2, "n" to 2)) }
        sees("Example Bank")

        val switch = hasContentDescription(word(R.string.common_send_label).replace("{name}", "Example Bank")) and hasClickAction()
        compose.onNode(switch).performSemanticsAction(SemanticsActions.OnClick)
        until { relay.settings.value?.apps == Reading(Mode.PICKED, picked = setOf(bank)) }
        compose.onNode(switch).performSemanticsAction(SemanticsActions.OnClick)
        until { relay.settings.value?.apps?.picked?.isEmpty() == true }

        // "Delete all" asks once, and then nothing is kept.
        press(word(R.string.common_delete_all))
        press(word(R.string.common_delete_all))
        until { relay.db.keptCount() == 0 }
        // The screen says so, although the list is read again only a moment after the press. Until something is kept again.
        until { shown(word(R.string.saved_deleted)) }
        sees(plural(R.plurals.saved_title, 0, "n" to 0))
        relay.db.keep(bank, "k3", now, "p:AA==", redacted = false, ongoing = false)
        until { shown(plural(R.plurals.saved_title, 1, "n" to 1)) }
        until { !shown(word(R.string.saved_deleted)) }
    }

    // ── the server ──

    @Test
    fun aServerThatTookTheTestIsSaved() {
        simCountry("us")
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = MockResponse.Builder().code(204).build()
        }
        val url = server.url("/hook").toString()

        show(Route.Destination())
        until { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasSetTextAction()).performTextInput(url)
        compose.waitForIdle()
        press(word(R.string.test_send))
        until { clickable(word(R.string.common_next)) }
        sees(word(R.string.test_ok))

        // One made-up alert went, marked as a test, and nothing else. It is the example of this phone's country (the
        // region of the test phone is the United States): the one the screen showed under "what will be sent".
        assertEquals(1, server.requestCount)
        val sent = server.takeRequest().body?.utf8().orEmpty()
        assertTrue(sent, sent.contains("\"test\":true") && sent.contains("\"source\":\"push\"") && sent.contains("\"app\":\"com.usbank.mobilebanking\""))
        assertEquals("home tells the test until something else is sent", 1, prefs.tests)
        assertEquals("nothing is saved before 'next'", Settings(), stored())

        press(word(R.string.common_next))
        until { relay.settings.value?.destination?.url == url && relay.status.value?.lastOkAt != null }
        assertEquals(1, server.requestCount)
        assertNotNull(relay.settings.value?.destination)
    }

    @Test
    fun theLineUnderTheTitleFollowsWhatWasJustSaved() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = MockResponse.Builder().code(204).build()
        }
        chosen { it.copy(destination = elsewhere) }
        val url = server.url("/hook").toString()
        val untested = word(R.string.ready_untested)
        show(Route.Destination(edit = true))
        until { shown(untested) }
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement(url)
        compose.waitForIdle()
        press(word(R.string.test_send))
        until { clickable(word(R.string.common_save)) }
        press(word(R.string.common_save))
        until { shown(word(R.string.common_saved)) }
        notShown(untested)

        // Another server, saved without a test: nothing is known about it.
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement(url + "2")
        compose.waitForIdle()
        press(word(R.string.dest_save_untested))
        until { shown(word(R.string.common_saved)) }
        sees(untested)
    }

    /** A phone that is full, or whose key store cannot be used just now, stores nothing. Here the key store is the one. */
    @Test
    fun aServerThatCouldNotBeStoredIsNotCalledSavedAndCanBeSavedAgain() {
        val failed = word(R.string.dest_save_failed)
        val other = server.url("/other").toString()
        chosen { it.copy(destination = elsewhere) }
        show(Route.Destination(edit = true))
        until { shown(word(R.string.ready_untested)) }
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement(other)
        compose.waitForIdle()
        sees(word(R.string.dest_edit_note))

        box.unavailable = true
        press(word(R.string.dest_save_untested))
        until { shown(failed) }
        notShown(word(R.string.common_saved))
        box.unavailable = false
        assertEquals("nothing has changed", elsewhere, stored().destination)

        // What is typed next takes the words away, and the same button saves it.
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement(other + "2")
        compose.waitForIdle()
        notShown(failed)
        sees(word(R.string.dest_edit_note))
        press(word(R.string.dest_save_untested))
        until { shown(word(R.string.common_saved)) }
        notShown(failed)
        assertEquals(other + "2", stored().destination?.url)
    }

    @Test
    fun theFirstScreensGoOnOnlyOnceTheServerIsStored() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = MockResponse.Builder().code(204).build()
        }
        val failed = word(R.string.dest_save_failed)
        val url = server.url("/hook").toString()
        show(Route.Destination())
        until { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }

        // Without an address nothing is stored either: the screen stays.
        box.unavailable = true
        press(word(R.string.dest_no_server))
        press(word(R.string.dest_without))
        until { shown(failed) }
        sees(word(R.string.dest_title))

        compose.onNode(hasSetTextAction()).performTextInput(url)
        compose.waitForIdle()
        notShown(failed)
        press(word(R.string.test_send))
        until { clickable(word(R.string.common_next)) }
        press(word(R.string.common_next))
        until { shown(failed) }
        sees(word(R.string.dest_title))

        box.unavailable = false
        assertEquals(Settings(), stored())
        press(word(R.string.common_next))
        until { !shown(word(R.string.dest_title)) }
        assertEquals(url, stored().destination?.url)
    }

    /** A request can take a minute, and the one to the old server often does: that is why another one is being entered. */
    @Test
    fun savingDoesNotWaitForARequestToTheOldServerThatIsStillRunning() {
        val arrived = CountDownLatch(1)
        val answer = CountDownLatch(1)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.url.encodedPath != "/old") return MockResponse.Builder().code(204).build()
                arrived.countDown()
                answer.await(30, TimeUnit.SECONDS)
                return MockResponse.Builder().code(500).build()
            }
        }
        val now = System.currentTimeMillis()
        chosen { it.copy(apps = Reading(Mode.PICKED, picked = setOf(bank)), destination = Destination(server.url("/old").toString())) }
        val waiting = LogRow(at = now, via = "APP", label = bank, result = LogResult.WAITING)
        relay.db.addWaiting(waiting, "E1", box.wrapString("""{"eventId":"E1"}"""), now)
        val round = CoroutineScope(Dispatchers.IO).launch { relay.sender.round() }
        try {
            until { arrived.count == 0L }
            show(Route.Destination(edit = true))
            until { shown(word(R.string.ready_untested)) }
            compose.onAllNodes(hasSetTextAction())[0].performTextReplacement(server.url("/new").toString())
            compose.waitForIdle()
            press(word(R.string.dest_save_untested))
            until { shown(word(R.string.common_saved)) }
            assertTrue("the old server has still not answered", round.isActive)
            assertEquals(server.url("/new").toString(), stored().destination?.url)
        } finally {
            answer.countDown()
        }
        // Once it has, what waits is turned to the new server: at once, and with its tries counted from the start.
        until { round.isCompleted && relay.db.due(System.currentTimeMillis(), 10).singleOrNull()?.attempts == 0 }
    }

    @Test
    fun anAddressWithoutEncryptionOutsideTheHomeIsNeitherTestedNorSaved() {
        val said = word(R.string.fail_plain_fix)
        var edit by mutableStateOf(false)
        compose.setContent { key(edit) { Stage(Look("live", Route.Destination(edit = edit)), world) } }
        until { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasSetTextAction()).performTextInput("http://example.com/hook")
        compose.waitForIdle()
        // While it is typed: what such an address is for.
        sees(word(R.string.dest_plain))
        press(word(R.string.test_send))
        until { shown(said) }
        notShown(word(R.string.test_sending))
        notShown(word(R.string.test_later))
        assertEquals(Settings(), stored())

        // One saved by an older build: said as soon as the screen opens, and another one like it is not saved.
        val old = Destination("http://example.com/hook")
        chosen { it.copy(destination = old) }
        edit = true
        until { shown(said) }
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("http://example.com/hook2")
        compose.waitForIdle()
        notShown(said)
        press(word(R.string.dest_save_untested))
        until { shown(said) }
        assertEquals(old, stored().destination)
    }

    @Test
    fun homeLeadsToTheAddressThatNothingIsSentTo() {
        chosen { it.copy(apps = Reading(Mode.PICKED, picked = setOf(bank)), destination = Destination("http://example.com/hook")) }
        notificationAccess(true)
        val now = System.currentTimeMillis()
        compose.await { relay.status.update { SendStatus(failingSince = now, last = LastFail(now, Fail.PLAIN)) } }
        relay.db.addWaiting(LogRow(at = now, via = "APP", label = bank, result = LogResult.WAITING), "E1", "p:AQ==", now)
        show(Route.Home())
        until { shown(word(R.string.fail_plain)) }
        press(word(R.string.saved_days_change))
        until { shown(word(R.string.fail_plain_fix)) }
    }

    // ── the way from the first screens to home ──

    @Test
    fun whatIsStillOffIsAskedAndLaterLeadsHome() {
        notificationAccess(false)
        chosen { it.copy(apps = Reading(Mode.PICKED, picked = setOf(bank)), destination = elsewhere) }
        show(Route.Permission)
        val turnOn = word(if (Edition.isPlay) R.string.perm_agree else R.string.perm_need_apps)
        until { clickable(turnOn) }
        // Only what the choices need is asked: app notifications, and the battery limit that only helps.
        sees(plural(R.plurals.perm_title, 2, "n" to 2))
        sees(word(R.string.perm_apps_why))
        notShown(word(R.string.perm_texts))

        press(word(R.string.perm_later))
        until { shown(word(R.string.home_no_apps)) }
        assertFalse("Back at Home must leave the app", compose.activity.onBackPressedDispatcher.hasEnabledCallbacks())
    }

    /**
     * The box of the Play edition says what is read before anything is turned on (Google Play asks for it): the texts
     * and the apps the person chose, where they go, and that it goes on while the app is closed. Whatever is chosen,
     * texts are named while they are read.
     */
    @Test
    fun theBoxNamesTheTextsAndTheAppsThatAreRead() {
        assumeTrue("only the app from Google Play has the box", Edition.isPlay)
        val picked = Reading(Mode.PICKED, picked = setOf("15882100", "15885000"))
        val all = Reading(Mode.ALL)
        val off = Reading(Mode.OFF)
        val oneApp = Reading(Mode.PICKED, picked = setOf(bank))
        val noApp = Reading(Mode.PICKED)
        // Written the way every screen writes a number (this stage names a language and no country: as it came).
        val senders = listOf("15882100", "15885000").joinToString(", ") { senderShown(it, "") }
        val allTexts = word(R.string.perm_tell_all_texts)
        val allApps = word(R.string.perm_tell_all_apps)
        fun closing(id: Int) = word(id).replace("{app_name}", word(R.string.app_name))

        class Case(val texts: Reading, val apps: Reading, val keep: Boolean, val title: Int, val closing: Int, vararg val rows: String)
        val cases = listOf(
            Case(picked, oneApp, false, R.string.perm_tell_both, R.string.perm_tell_both_closed, senders, bank),
            Case(picked, oneApp, true, R.string.perm_tell_both, R.string.perm_tell_saving, senders, bank),
            Case(picked, all, false, R.string.perm_tell_both, R.string.perm_tell_all_closed, senders, allApps),
            Case(picked, off, false, R.string.perm_tell_texts_only, R.string.perm_tell_both_closed, senders),
            // Nothing of the apps is sent yet: they are only kept on this phone, and the last sentence says so.
            Case(picked, noApp, true, R.string.perm_tell_texts_only, R.string.perm_tell_saving, senders),
            Case(all, oneApp, false, R.string.perm_tell_both, R.string.perm_tell_closed, allTexts, bank),
            Case(all, all, false, R.string.perm_tell_both, R.string.perm_tell_all_closed, allTexts, allApps),
            Case(all, off, false, R.string.perm_tell_texts_only, R.string.perm_tell_all_closed, allTexts),
        )
        show(Route.Permission)
        for (case in cases) {
            chosen { it.copy(texts = case.texts, apps = case.apps, keep = it.keep.copy(on = case.keep), destination = elsewhere) }
            until { shown(word(case.title)) && shown(closing(case.closing)) && case.rows.all { row -> shown(row) } }
            sees(word(R.string.perm_tell_texts))
            sees("example.com")
            if (case.title == R.string.perm_tell_texts_only) notShown(word(R.string.perm_tell_apps)) else sees(word(R.string.perm_tell_apps))
        }

        // Before there is a server the texts are named all the same, and no place is.
        chosen { it.copy(texts = picked, apps = noApp, keep = it.keep.copy(on = true), destination = null) }
        until { shown(word(R.string.perm_tell_texts_only)) && !shown("example.com") }
        sees(senders)

        // Without texts nothing is said about them.
        chosen { it.copy(texts = off, apps = oneApp, keep = it.keep.copy(on = false), destination = elsewhere) }
        until { shown(word(R.string.perm_tell)) }
        notShown(word(R.string.perm_tell_texts))
    }

    @Test
    fun withEverythingAllowedTheSetupEndsAtHome() {
        chosen { it.copy(apps = Reading(Mode.ALL), destination = elsewhere) }
        show(Route.Permission)
        until { clickable(word(R.string.common_next)) }
        sees(word(R.string.perm_apps_why_all))

        press(word(R.string.common_next))
        until { shown(word(R.string.ready_title)) }
        sees(word(R.string.common_notifications) + " · " + word(R.string.common_all))
        sees("example.com")
        // "Test later": said until the server took something. (How sending went is read a moment after what was chosen.)
        until { shown(word(R.string.ready_untested)) }

        press(word(R.string.common_home))
        until { shown(word(R.string.home_first)) && prefs.started }
        assertFalse("Back at Home must leave the app", compose.activity.onBackPressedDispatcher.hasEnabledCallbacks())
    }

    @Test
    fun aSenderTypedInIsChosenAtOnce() {
        assumeTrue("only where texts are read", Edition.readsTexts)
        show(Route.Numbers())
        until { nodes(hasSetTextAction()).isNotEmpty() }
        // Text access is off: the list of the last 30 days is not shown, but a known sender can be typed in.
        sees(word(R.string.senders_ask_sub))
        assertEquals(Settings(), stored())

        compose.onNode(hasSetTextAction()).performTextInput("1588-2100")
        compose.waitForIdle()
        press(word(R.string.common_add))
        until { stored().texts == Reading(Mode.PICKED, picked = setOf("1588-2100")) }
        until { clickable(plural(R.plurals.senders_done, 1, "n" to 1)) }
        sees(word(R.string.senders_added))

        // Written another way it is the same sender: nothing is added.
        compose.onNode(hasSetTextAction()).performTextInput("15882100")
        compose.waitForIdle()
        press(word(R.string.common_add))
        compose.waitForIdle()
        assertEquals(setOf("1588-2100"), stored().texts.picked)

        // Its switch takes it off again; the row stays, so it can be turned back on.
        val switch = hasContentDescription(word(R.string.common_send_label).replace("{name}", "1588-2100")) and hasClickAction()
        compose.onNode(switch).performSemanticsAction(SemanticsActions.OnClick)
        until { stored().texts.picked.isEmpty() }
        sees("1588-2100")
    }

    @Test
    fun everyScreenOpensWithTheRealAppBehindIt() {
        val now = System.currentTimeMillis()
        chosen {
            it.copy(
                texts = Reading(Mode.PICKED, picked = setOf("1588-2100")),
                apps = Reading(Mode.PICKED, picked = setOf(bank)),
                keep = Keeping(on = true),
                destination = elsewhere,
            )
        }
        relay.db.addLog(LogRow(at = now, via = "APP", label = bank, result = LogResult.SENT, eventId = "E1", attempts = 1, sentAt = now, tookMs = 800))
        relay.db.keep(shop, "k1", now, "p:AA==", redacted = true, ongoing = false)
        val routes = listOf(
            Route.Main(), Route.Recipe(), Route.Destination(), Route.Destination(DestinationStart.Plain, edit = true), Route.Permission,
            Route.Ready, Route.Home(), Route.Pick, Route.Numbers(), Route.Numbers(ask = true), Route.NumberDetail(), Route.NumberDetail("15882100"), Route.Keep(),
            Route.Keep(empty = true), Route.AppDetail(), Route.Log, Route.Donate(), Route.Donate(sender = "15882100"), Route.GiveText(), Route.GiveText("15882100"), Route.MyDonations, Route.RecipeUpdate, Route.MyRecipes(),
            Route.Settings, Route.Connections, Route.Export, Route.Import, Route.About, Route.Privacy, Route.License(0),
        )
        var route by mutableStateOf(routes.first())
        compose.setContent { key(route) { Stage(Look("live", route), world) } }
        for (next in routes) {
            route = next
            compose.waitForIdle()
            // Something to read is on the screen, once the real app has read what it shows.
            until { nodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).isNotEmpty() }
        }
    }

    // ── recipes ──

    @Test
    fun theFirstScreenOffersThisCountrysRecipesAndPutsTheChosenOneInUse() {
        simCountry("kr")
        show(Route.Main())
        until { shown(bankRecipe) }
        sees("카드 결제 내역")
        sees("메신저 알림")

        press(word(R.string.main_start))
        until { shown(word(R.string.recipe_banks_title)) }
        // No bank is ticked for the person: "next" waits for one, and nothing is stored yet.
        assertFalse(clickable(word(R.string.common_next)))
        assertEquals(Settings(), stored())

        press("KB국민은행")
        press(word(R.string.common_next))
        until { stored().recipes.size == 1 }
        val use = stored().recipes.single()
        assertEquals("kr.bank.transactions", use.id)
        assertEquals(setOf("kb"), use.rows)
        assertEquals(setOf("com.kbstar.kbbank"), use.apps)
        assertEquals(if (Edition.readsTexts) setOf("15889999", "16449999") else emptySet(), use.senders)
        // What it reads is switched on with it: nothing was chosen before, so there is nothing to ask.
        assertEquals(Mode.PICKED, stored().apps.mode)
        assertEquals(if (Edition.readsTexts) Mode.PICKED else Mode.OFF, stored().texts.mode)
        assertEquals("a recipe cannot say where things go", null, stored().destination)
        until { shown(word(R.string.dest_title)) }
    }

    @Test
    fun aPhoneOfACountryWithoutRecipesStillGetsTheOnesOfEveryCountry() {
        simCountry("us")
        show(Route.Main())
        until { shown("메신저 알림") }
        notShown(bankRecipe)

        // A recipe without banks: the first step is the list of what it can read. No app is ticked for the person:
        // "next" waits for one, and nothing is stored yet.
        press(word(R.string.main_start))
        until { shown("카카오톡") }
        assertFalse(clickable(word(R.string.common_next)))
        assertEquals(Settings(), stored())
        press("카카오톡")
        press(word(R.string.common_next))
        until { stored().recipes.singleOrNull()?.apps == setOf(talk) }
        assertEquals(Mode.PICKED, stored().apps.mode)
        // A messenger sends nothing until its chats are chosen.
        assertEquals(mapOf(talk to emptySet<String>()), stored().onlyTitles)
        until { shown(word(R.string.dest_title)) }
    }

    @Test
    fun choosingByHandAfterAllTakesTheRecipeOfTheFirstScreenOutAgain() {
        simCountry("kr")
        chosen { RecipeChoices.put(it, bankUse("kb"), textsOn = true, appsOn = true) }
        show(Route.Main())
        until { shown(bankRecipe) }
        press(word(R.string.common_custom))
        until { stored().recipes.isEmpty() }
        until { shown(word(R.string.pick_sub)) }
    }

    @Test
    fun myRecipesShowsWhatIsInUseAndARemovedRecipeComesBack() {
        simCountry("kr")
        chosen { RecipeChoices.put(it.copy(destination = elsewhere), bankUse("kb"), textsOn = true, appsOn = true) }
        val before = stored()
        show(Route.MyRecipes())
        until { shown(bankRecipe) }
        sees(word(R.string.recipes_title))
        // It never sent anything: it waits for its first alert.
        sees(word(R.string.home_first))

        press(bankRecipe)
        until { clickable(word(R.string.edit_remove)) }
        press(word(R.string.edit_remove))
        until { stored().recipes.isEmpty() }
        until { shown(word(R.string.recipes_removed).replace("{recipe}", bankRecipe)) }
        // Only what the recipe brought is gone.
        assertEquals(before.copy(recipes = emptyList()), stored())

        press(word(R.string.common_undo))
        until { stored() == before }
        until { !shown(word(R.string.recipes_removed).replace("{recipe}", bankRecipe)) }
    }

    @Test
    fun aRecipeAddedWhileAppNotificationsAreOffAsksOnce() {
        simCountry("kr")
        show(Route.MyRecipes(MyRecipesView.New, recipe = "kr.card.payments"))
        until { shown("카드 결제 내역") }
        // Nothing is known of this phone: no app is ticked for the person.
        assertFalse(clickable(word(R.string.common_add)))
        press("KB Pay")
        press(word(R.string.common_add))
        until { shown(word(R.string.add_apps_off)) }
        assertEquals("nothing is stored before the answer", Settings(), stored())

        // "Later": the recipe is in use, and app notifications stay off.
        press(word(R.string.perm_later))
        until { stored().recipes.singleOrNull()?.apps == setOf("com.kbcard.cxh.appcard") }
        assertEquals(Mode.OFF, stored().apps.mode)
        until { shown(word(R.string.recipes_added).replace("{recipe}", "카드 결제 내역")) }
    }

    @Test
    fun aMessengerRecipeLeadsToItsChatsAndSendsOnlyTheChosenOnes() {
        val now = System.currentTimeMillis()
        chosen { it.copy(keep = Keeping(on = true)) }
        keep(talk, "k1", now - 60_000, "CJ대한통운", "배송이 시작되었습니다")
        keep(talk, "k2", now - 30_000, "김하늘", "저녁 먹었어?")
        keep(talk, "k3", now, "CJ대한통운", "배송이 완료되었습니다")
        show(Route.MyRecipes(MyRecipesView.New, recipe = "global.messenger.chat"))
        until { clickable(word(R.string.add_choose_chats)) }
        // It tells what is already saved of the app.
        sees(plural(R.plurals.saved_title, 3, "n" to 3))

        press(word(R.string.add_choose_chats))
        until { shown(word(R.string.add_apps_off)) }
        press(word(R.string.common_turn_on))
        until { stored().recipes.singleOrNull()?.apps == setOf(talk) }
        assertEquals(Mode.PICKED, stored().apps.mode)
        assertEquals(mapOf(talk to emptySet<String>()), stored().onlyTitles)

        // The app's own screen: its titles, and nothing is sent yet.
        until { shown("김하늘") }
        sees("CJ대한통운")
        sees("배송이 완료되었습니다")
        sees(word(R.string.one_nothing))
        val parcels = hasContentDescription(word(R.string.common_send_label).replace("{name}", "CJ대한통운")) and hasClickAction()
        compose.onNode(parcels).performSemanticsAction(SemanticsActions.OnClick)
        until { stored().onlyTitles == mapOf(talk to setOf("CJ대한통운")) }
        until { shown(word(R.string.one_app_from_now)) }

        // "Send all": the app is no longer sent by its titles. Off again: the chosen titles are back.
        val all = hasContentDescription(word(R.string.one_app_all)) and hasClickAction()
        compose.onNode(all).performSemanticsAction(SemanticsActions.OnClick)
        until { stored().onlyTitles.isEmpty() }
        compose.onNode(all).performSemanticsAction(SemanticsActions.OnClick)
        until { stored().onlyTitles == mapOf(talk to setOf("CJ대한통운")) }

        // "Done" goes back to the recipes, where the new one is listed.
        press(word(R.string.one_done))
        until { shown(word(R.string.recipes_title)) }
        sees("메신저 알림")

        // Removing the recipe keeps the titles that were chosen, and takes an unanswered "no title yet" with it.
        chosen { RecipeChoices.remove(it, "global.messenger.chat") }
        assertEquals(mapOf(talk to setOf("CJ대한통운")), stored().onlyTitles)
        chosen { RecipeChoices.remove(RecipeChoices.put(it.copy(onlyTitles = mapOf(talk to emptySet())), messengerUse()), "global.messenger.chat") }
        assertEquals(emptyMap<String, Set<String>>(), stored().onlyTitles)
    }

    @Test
    fun savedNotificationsSayWhichTitlesOfAnAppAreSent() {
        val now = System.currentTimeMillis()
        chosen { RecipeChoices.put(it.copy(keep = Keeping(on = true), onlyTitles = mapOf(talk to emptySet())), messengerUse(), appsOn = true) }
        keep(talk, "k1", now, "CJ대한통운", "배송이 완료되었습니다")
        show(Route.Keep())
        // No chat is chosen yet: nothing of the app is sent, and the row leads to where they are chosen.
        until { shown(word(R.string.one_nothing)) }
        assertTrue(nodes(hasContentDescription(word(R.string.common_send_label).replace("{name}", "카카오톡"))).isEmpty())

        chosen { it.copy(onlyTitles = mapOf(talk to setOf("CJ대한통운", "우체국"))) }
        until { shown(word(R.string.saved_some).replace("{title}", "CJ대한통운, 우체국")) }
        press("카카오톡")
        until { shown(word(R.string.one_app_some)) }
        // A chosen title of which nothing is saved any more stays on the list, so that it can be switched off.
        sees("우체국")
    }

    @Test
    fun theNameOfASavedAppOpensItsOwnScreenWhereTheFirstSwitchChoosesIt() {
        val now = System.currentTimeMillis()
        chosen { it.copy(keep = Keeping(on = true)) }
        compose.await { relay.names.update { AppNameList(mapOf(shop to "Example Shop")) } }
        keep(shop, "k1", now - 60_000, "Order", "Your order 1024 was received")
        keep(shop, "k2", now, "Parcel", "Your parcel is on its way")

        // The words of the row open the app's own screen. Its switch is still there, and off.
        show(Route.Keep())
        until { clickable("Example Shop") }
        val send = hasContentDescription(word(R.string.common_send_label).replace("{name}", "Example Shop"))
        assertEquals(1, nodes(send and isOff()).size)
        press("Example Shop")
        until { shown(word(R.string.one_app_some)) }

        // Nothing of the app is sent, and the screen says so. It is no messenger: nothing is said of other people's words.
        until { shown(plural(R.plurals.one_app_sub_plain, 2, "n" to 2)) }
        notShown(word(R.string.one_app_all_warn))
        sees(word(R.string.one_nothing))
        val all = hasContentDescription(word(R.string.one_app_all))
        val orders = hasContentDescription(word(R.string.common_send_label).replace("{name}", "Order"))
        val parcels = hasContentDescription(word(R.string.common_send_label).replace("{name}", "Parcel"))
        assertEquals(1, nodes(all and isOff()).size)
        assertEquals(1, nodes(orders and isOff()).size)
        assertEquals(1, nodes(parcels and isOff()).size)
        assertEquals("looking chose nothing", Reading(), stored().apps)

        // One title on: the app is chosen by hand, with that title only.
        compose.onNode(orders).performSemanticsAction(SemanticsActions.OnClick)
        until { stored().onlyTitles == mapOf(shop to setOf("Order")) }
        assertEquals(Reading(Mode.PICKED, picked = setOf(shop)), stored().apps)
        until { shown(word(R.string.one_app_from_now)) }
        assertEquals(1, nodes(orders and isOn()).size)
        assertEquals(1, nodes(parcels and isOff()).size)

        // Off again: nothing of the app is sent, so it is no longer chosen, and no empty choice is left behind.
        compose.onNode(orders).performSemanticsAction(SemanticsActions.OnClick)
        until { stored().apps.picked.isEmpty() }
        assertEquals(emptyMap<String, Set<String>>(), stored().onlyTitles)
        until { shown(word(R.string.one_nothing)) }

        // "Send all" on: the app is sent whole. Off: it is not sent.
        compose.onNode(all).performSemanticsAction(SemanticsActions.OnClick)
        until { stored().apps.picked == setOf(shop) }
        assertEquals(emptyMap<String, Set<String>>(), stored().onlyTitles)
        until { nodes(all and isOn()).size == 1 }
        compose.onNode(all).performSemanticsAction(SemanticsActions.OnClick)
        until { stored().apps.picked.isEmpty() }
        assertEquals(emptyMap<String, Set<String>>(), stored().onlyTitles)
        until { shown(word(R.string.one_nothing)) }

        // Back on the list the app has its switch, and it is off.
        press(word(R.string.one_done))
        until { shown(plural(R.plurals.saved_title, 2, "n" to 2)) }
        until { nodes(send and isOff()).size == 1 }
    }

    @Test
    fun ofAnAppARecipeLooksForWordsInAllIsSaidToBeWhatTheRecipeReads() {
        val now = System.currentTimeMillis()
        // The bank recipe looks for words in the notifications of this app.
        val kb = "com.kbstar.kbbank"
        chosen { RecipeChoices.put(it.copy(keep = Keeping(on = true)), bankUse("kb"), textsOn = true, appsOn = true) }
        keep(kb, "k1", now - 60_000, "KB스타뱅킹", "입금 10,000원")
        keep(kb, "k2", now, "이벤트", "(광고) 12월 적금 행사 안내")
        val all = hasContentDescription(word(R.string.one_app_all))
        val note = word(R.string.one_app_all_recipe)

        // Only the recipe brings the app: "all" is on, and what that comes to is said. It is no messenger.
        show(Route.AppDetail(kb))
        until { shown(note) }
        assertEquals(1, nodes(all and isOn()).size)
        sees("이벤트")
        notShown(word(R.string.one_app_all_warn))

        // Chosen by hand as well, the rest goes as it arrived: all is all, and the line is gone.
        chosen { it.copy(apps = it.apps.copy(picked = it.apps.picked + kb)) }
        until { !shown(note) }
        chosen { it.copy(apps = it.apps.copy(picked = it.apps.picked - kb)) }
        until { shown(note) }

        // Switched off the line stays: it tells what the switch would send. On again the app is the recipe's as
        // before, and not one chosen by hand.
        compose.onNode(all and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        until { stored().onlyTitles == mapOf(kb to emptySet<String>()) }
        until { nodes(all and isOff()).size == 1 }
        sees(note)
        compose.onNode(all and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        until { stored().onlyTitles.isEmpty() }
        until { nodes(all and isOn()).size == 1 }
        assertEquals(emptySet<String>(), stored().apps.picked)
        sees(note)

        // Taken out of the recipe (the switch of its row on the list of apps) nothing of it goes. The line is still
        // there, and "all" gives the app back to the recipe.
        chosen { Choices.app(it, kb, send = false) }
        until { nodes(all and isOff()).size == 1 }
        sees(note)
        compose.onNode(all and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        until { kb in stored().recipes.single().apps }
        assertEquals(emptySet<String>(), stored().apps.picked)
        assertEquals(emptySet<String>(), stored().recipes.single().declined)
    }

    @Test
    fun ofAnAppARecipeTakesEveryNotificationOfAllIsAllAndNothingMoreIsSaid() {
        // The same recipe has no words to look for in the notifications of this app.
        val nh = "nh.smart.banking"
        chosen { RecipeChoices.put(it.copy(keep = Keeping(on = true)), bankUse("nh"), textsOn = true, appsOn = true) }
        keep(nh, "k1", System.currentTimeMillis(), "NH스마트뱅킹", "입금 10,000원")
        show(Route.AppDetail(nh))
        // These words come once the recipes are read: from then on the screen knows what the recipe wants.
        until { shown(plural(R.plurals.one_app_sub_plain, 1, "n" to 1)) }
        until { nodes(hasContentDescription(word(R.string.one_app_all)) and isOn()).size == 1 }
        notShown(word(R.string.one_app_all_recipe))
        notShown(word(R.string.one_app_all_warn))
    }

    @Test
    fun anAppOfWhichNoTitleIsSavedHasNoHeadingForTitles() {
        val now = System.currentTimeMillis()
        chosen { it.copy(apps = Reading(Mode.PICKED, picked = setOf(shop)), keep = Keeping(on = true)) }
        val all = hasContentDescription(word(R.string.one_app_all))

        // Nothing of the app is saved: there is the switch that sends all of it, and no list to head.
        show(Route.AppDetail(shop))
        until { shown(plural(R.plurals.one_app_sub_plain, 0, "n" to 0)) }
        assertEquals(1, nodes(all and isOn()).size)
        notShown(word(R.string.one_app_some))
        sees(word(R.string.one_app_from_now))

        // One whose words Android hid has no title to choose by: it only counts.
        relay.db.keep(shop, "k1", now - 60_000, "p:AA==", redacted = true, ongoing = false)
        until { shown(plural(R.plurals.one_app_sub_plain, 1, "n" to 1)) }
        notShown(word(R.string.one_app_some))

        // What is saved with a title is listed under the heading.
        keep(shop, "k2", now, "Order", "Your order 1024 was received")
        until { shown("Order") }
        sees(word(R.string.one_app_some))
    }

    @Test
    fun savedNotificationsOfferTheRecipeThatReadsTheirApp() {
        val now = System.currentTimeMillis()
        chosen { it.copy(keep = Keeping(on = true)) }
        keep("com.kbstar.kbbank", "k1", now, "KB스타뱅킹", "입금 10,000원")
        show(Route.Keep())
        until { shown(word(R.string.saved_recipe).replace("{recipe}", bankRecipe)) }

        // In use: the recipe is no longer offered for the app it reads.
        chosen { RecipeChoices.put(it, bankUse("kb"), textsOn = true, appsOn = true) }
        until { !shown(word(R.string.saved_recipe).replace("{recipe}", bankRecipe)) }
    }

    @Test
    fun aRecipeThatWouldReadMoreAsksOnHomeAndReadsOnlyWhatIsAllowed() {
        val allOne = "com.nonghyup.nhallonebank"
        // As after a newer list added an app to a bank the person uses: it is neither read nor said no to.
        val use = bankUse("nh").let { it.copy(apps = it.apps - allOne) }
        chosen { RecipeChoices.put(it.copy(destination = elsewhere), use, textsOn = true, appsOn = true) }
        show(Route.Home())
        until { shown(plural(R.plurals.home_update, 1, "n" to 1)) }
        // The recipe line names the recipe in use.
        sees(bankRecipe)

        press(plural(R.plurals.home_update, 1, "n" to 1))
        until { shown(word(R.string.update_title)) }
        sees(plural(R.plurals.update_sub, 1, "recipe" to bankRecipe, "n" to 1))
        sees(word(R.string.update_source_app).replace("{name}", "NH올원뱅크"))
        sees(word(R.string.update_dest).replace("{host}", "example.com"))
        // New places start turned off: the button keeps what is read now.
        val reads = if (Edition.readsTexts) 2 else 1
        sees(plural(R.plurals.update_keep, reads, "n" to reads))

        val allow = hasContentDescription(word(R.string.common_read_label).replace("{name}", word(R.string.update_source_app).replace("{name}", "NH올원뱅크"))) and hasClickAction()
        compose.onNode(allow).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        press(plural(R.plurals.update_more, 1, "n" to 1))
        until { allOne in stored().recipes.single().apps }
        assertEquals(emptySet<String>(), stored().recipes.single().declined)
        // Answered: home took the place of the question, and has nothing left to ask.
        until { !shown(word(R.string.update_title)) && shown(bankRecipe) }
        notShown(plural(R.plurals.home_update, 1, "n" to 1))
    }

    @Test
    fun whatARecipeMayNotReadIsNotAskedAgain() {
        val allOne = "com.nonghyup.nhallonebank"
        val use = bankUse("nh").let { it.copy(apps = it.apps - allOne) }
        chosen { RecipeChoices.put(it, use, textsOn = true, appsOn = true) }
        show(Route.RecipeUpdate)
        until { shown(word(R.string.update_title)) }
        // Without a server nothing is said about where things go.
        assertFalse(nodes(hasText("example.com", substring = true)).isNotEmpty())
        val reads = if (Edition.readsTexts) 2 else 1
        press(plural(R.plurals.update_keep, reads, "n" to reads))
        until { stored().recipes.single().declined == setOf("push:$allOne") }
        assertFalse(allOne in stored().recipes.single().apps)
        // Home took the place of the question.
        until { !shown(word(R.string.update_title)) }
    }

    @Test
    fun theScreensCountWhatARecipeReadsWithWhatWasChosenByHand() {
        chosen {
            RecipeChoices.put(it.copy(apps = Reading(Mode.PICKED, picked = setOf(shop)), destination = elsewhere), bankUse("kb"), textsOn = true, appsOn = true)
        }
        show(Route.Home())
        until { shown(bankRecipe) }
        // The shop chosen by hand and the bank's app.
        sees(plural(R.plurals.common_apps, 2, "n" to 2))
    }

    @Test
    fun theSendersOfARecipeAreListedByNameWithTheOnesChosenByHand() {
        assumeTrue("only where texts are read", Edition.readsTexts)
        chosen {
            RecipeChoices.put(it.copy(texts = Reading(Mode.PICKED, picked = setOf("1566-0000"))), bankUse("woori"), textsOn = true, appsOn = true)
        }
        show(Route.Numbers())
        until { shown("우리은행") }
        // The number chosen by hand keeps its number and says so; the recipe's is named, with its number under it.
        sees("1566-0000")
        sees(word(R.string.senders_added))
        // (The test's phone has a language and no region, so the number is not shaped: it shows as the recipe writes it.)
        sees("15885000")
        until { clickable(plural(R.plurals.senders_done, 2, "n" to 2)) }

        // Its switch takes the number out of the recipe: it is not read, and not asked about again.
        val switch = hasContentDescription(word(R.string.common_send_label).replace("{name}", "우리은행")) and hasClickAction()
        compose.onNode(switch).performSemanticsAction(SemanticsActions.OnClick)
        until { stored().recipes.single().senders.isEmpty() }
        assertEquals(setOf("sms:15885000"), stored().recipes.single().declined)
    }

    @Test
    fun readyNamesTheBanksOfTheRecipe() {
        chosen { RecipeChoices.put(it.copy(destination = elsewhere), bankUse("kb", "woori"), textsOn = true, appsOn = true) }
        show(Route.Ready)
        val names = "KB국민은행, 우리은행"
        until { shown(word(if (Edition.readsTexts) R.string.ready_reads_both else R.string.ready_reads_apps).replace("{names}", names)) }
    }

    // ── helpers ──

    /** The phone's SIM is of the country [iso]: the first screens start with that country's recipes. */
    private fun simCountry(iso: String) {
        shadowOf(app.getSystemService(TelephonyManager::class.java)).setSimCountryIso(iso)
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

    /** The messenger recipe of this repository with its app. */
    private fun messengerUse(): RecipeUse = RecipeUse(id = "global.messenger.chat", way = Way.APPS, apps = setOf(talk))

    /** A notification kept on this phone, as the reader keeps it. */
    private fun keep(pkg: String, key: String, at: Long, title: String, text: String) {
        val words = relay.box.wrapString(StoreJson.encodeToString(KeptWords.serializer(), KeptWords(title, text)))
        relay.db.keep(pkg, key, at, words, redacted = false, ongoing = false)
    }

    private fun chosen(change: (Settings) -> Settings) {
        compose.await { relay.settings.update(change) }
    }

    /** How a switch of a permission that is off is called for a screen reader. */
    private fun turnOnLabel(name: Int): String = word(R.string.common_turn_on_label).replace("{name}", word(name))

    private fun pressNamed(description: String) {
        compose.onNode(hasContentDescription(description) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    /** Unfolds the permissions on the settings screen. */
    private fun openPermissions() {
        until { clickable(word(R.string.settings_perms), exact = false) }
        press(word(R.string.settings_perms))
    }

    /** What is stored now. */
    private fun stored(): Settings = compose.await { relay.settings.read() }

    /** Puts this app on the phone's list of apps that may read notifications, or takes it off. */
    private fun notificationAccess(on: Boolean) {
        io.github.pickyrelay.permission.TestAccess.set(app, on)
        android.provider.Settings.Secure.putString(
            app.contentResolver,
            "enabled_notification_listeners",
            if (on) "${app.packageName}/io.github.pickyrelay.notify.NotificationReader" else "",
        )
    }

    private fun show(route: Route) {
        compose.setContent { Stage(Look("live", route), world) }
        compose.waitForIdle()
    }

    private fun word(id: Int): String = korean.getString(id)

    private fun plural(id: Int, n: Int, vararg values: Pair<String, Any>): String =
        values.fold(korean.resources.getQuantityString(id, n)) { text, (name, value) -> text.replace("{$name}", value.toString()) }

    private fun nodes(matcher: SemanticsMatcher) = compose.onAllNodes(matcher).fetchSemanticsNodes()

    private fun shown(text: String): Boolean = nodes(hasText(text)).isNotEmpty()

    private fun clickable(text: String, exact: Boolean = true): Boolean =
        nodes(hasText(text, substring = !exact) and hasClickAction()).isNotEmpty()

    private fun sees(text: String) = assertTrue("“$text” should be on the screen", shown(text))

    private fun notShown(text: String) = assertFalse("“$text” should not be on the screen", shown(text))

    private fun press(text: String) {
        compose.onNode(hasText(text) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    /** One of the choices above a list: a row of the list can show the same word. */
    private fun pressTab(text: String) {
        compose.onNode(hasText(text) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    /**
     * Waits for what the real app does off the screen's thread (reading and writing its files and its database):
     * the screen follows a moment later.
     */
    private fun until(condition: () -> Boolean) {
        compose.waitUntil(10_000) {
            shadowOf(Looper.getMainLooper()).idle()
            condition()
        }
    }
}
