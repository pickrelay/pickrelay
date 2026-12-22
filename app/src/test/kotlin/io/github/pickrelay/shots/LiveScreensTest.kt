package io.github.pickrelay.shots

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import android.os.Looper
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
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.pickrelay.R
import io.github.pickrelay.app.Edition
import io.github.pickrelay.app.DestinationStart
import io.github.pickrelay.app.Live
import io.github.pickrelay.app.Prefs
import io.github.pickrelay.app.Relay
import io.github.pickrelay.app.Route
import io.github.pickrelay.app.World
import io.github.pickrelay.notify.AppNameList
import io.github.pickrelay.permission.AccessLog
import io.github.pickrelay.relay.Destination
import io.github.pickrelay.relay.Keeping
import io.github.pickrelay.relay.Mode
import io.github.pickrelay.relay.Reading
import io.github.pickrelay.relay.Settings
import io.github.pickrelay.relay.Skip
import io.github.pickrelay.security.PlainSecretBox
import io.github.pickrelay.send.NetNow
import io.github.pickrelay.send.SendStatus
import io.github.pickrelay.send.TestSend
import io.github.pickrelay.send.Webhook
import io.github.pickrelay.store.LogResult
import io.github.pickrelay.store.LogRow
import io.github.pickrelay.ui.kit.Times
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
        relay = Relay.forTests(app, PlainSecretBox())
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
        runBlocking { relay.status.update { SendStatus(lastOkAt = now - 3 * 60_000 - 5_000) } }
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

        // Saving turned off: nothing is saved either, and home does not say that it is.
        chosen { it.copy(keep = it.keep.copy(on = false)) }
        until { shown(word(R.string.one_nothing)) }
        notShown(word(R.string.home_no_dest))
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
        runBlocking { relay.names.update { AppNameList(mapOf(bank to "Example Bank", shop to "Example Shop")) } }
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

    @Test
    fun deletingEverythingStartsOver() {
        val now = System.currentTimeMillis()
        prefs.started = true
        prefs.arrived = true
        prefs.tests = 2
        chosen { it.copy(apps = Reading(Mode.ALL), keep = Keeping(on = true, days = 30), destination = elsewhere, paused = true) }
        runBlocking {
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
        runBlocking { relay.names.update { AppNameList(mapOf(bank to "Example Bank")) } }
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
    }

    // ── the server ──

    @Test
    fun aServerThatTookTheTestIsSaved() {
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

        // One made-up alert went, marked as a test, and nothing else.
        assertEquals(1, server.requestCount)
        val sent = server.takeRequest().body?.utf8().orEmpty()
        assertTrue(sent, sent.contains("\"test\":true") && sent.contains(TestSend.TEST_FROM))
        assertEquals("home tells the test until something else is sent", 1, prefs.tests)
        assertEquals("nothing is saved before 'next'", Settings(), stored())

        press(word(R.string.common_next))
        until { relay.settings.value?.destination?.url == url && relay.status.value?.lastOkAt != null }
        assertEquals(1, server.requestCount)
        assertNotNull(relay.settings.value?.destination)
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
        // "Test later": said until the server took something.
        sees(word(R.string.ready_untested))

        press(word(R.string.common_home))
        until { shown(word(R.string.home_first)) && prefs.started }
        assertFalse("Back at Home must leave the app", compose.activity.onBackPressedDispatcher.hasEnabledCallbacks())
    }

    @Test
    fun aSenderTypedInIsChosenAtOnce() {
        assumeTrue("only the direct edition reads texts", Edition.readsTexts)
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
            Route.Main(), Route.Recipe, Route.Destination(), Route.Destination(DestinationStart.Plain, edit = true), Route.Permission,
            Route.Ready, Route.Home(), Route.Pick, Route.Numbers(), Route.Numbers(ask = true), Route.NumberDetail, Route.Keep(),
            Route.Keep(empty = true), Route.AppDetail, Route.Log, Route.Donate, Route.MyDonations, Route.RecipeUpdate, Route.MyRecipes(),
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

    // ── helpers ──

    private fun chosen(change: (Settings) -> Settings) {
        runBlocking { relay.settings.update(change) }
    }

    /** What is stored now. */
    private fun stored(): Settings = runBlocking { relay.settings.read() }

    /** Puts this app on the phone's list of apps that may read notifications, or takes it off. */
    private fun notificationAccess(on: Boolean) {
        android.provider.Settings.Secure.putString(
            app.contentResolver,
            "enabled_notification_listeners",
            if (on) "${app.packageName}/io.github.pickrelay.notify.NotificationReader" else "",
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
