package io.github.pickyrelay.alive

import android.Manifest
import android.app.Application
import android.content.Intent
import androidx.work.Configuration
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.Prefs
import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.permission.TestAccess
import io.github.pickyrelay.recipe.RecipeBook
import io.github.pickyrelay.recipe.RecipeChoices
import io.github.pickyrelay.relay.Destination
import io.github.pickyrelay.relay.Keeping
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.Reading
import io.github.pickyrelay.relay.RecipeUse
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.relay.Via
import io.github.pickyrelay.security.PlainSecretBox
import io.github.pickyrelay.send.Fail
import io.github.pickyrelay.send.LastFail
import io.github.pickyrelay.send.SERVER_STUCK_MS
import io.github.pickyrelay.send.SendStatus
import io.github.pickyrelay.store.LogResult
import io.github.pickyrelay.store.LogRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.io.File

/**
 * The line of the quiet notification as the app decides it on a phone (design §25): what it reads for it (what
 * Android allows, how sending went, the send list, the recipe list), the line the service is asked for, and that the
 * line follows what changes without a change of the settings: sending that starts to fail or works again, the ten
 * minutes a server may take nothing (design §36), and the wake-up while the phone sleeps. Which facts give which line
 * is in QuietLineTest. Both editions run these tests.
 */
@RunWith(RobolectricTestRunner::class)
class AliveLineTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val app: Application = RuntimeEnvironment.getApplication()
    private val server = Destination("https://example.com/hook")
    private val reading = Settings(apps = Reading(Mode.ALL), destination = server)
    private val textPermissions = arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS, Manifest.permission.RECEIVE_MMS)
    private lateinit var relay: Relay

    /** The app as it is in use: home was reached once, and reading is allowed. Each test has its own (see BeatTest). */
    @Before
    fun setUp() {
        relay = Relay.forTests(app, PlainSecretBox())
        Prefs(app).started = true
        notificationAccess(true)
        shadowOf(app).grantPermissions(*textPermissions)
    }

    @After
    fun tearDown() {
        // Nothing is read any more: the service is not wanted, and no look stays booked for a test that comes later.
        runBlocking {
            relay.settings.update { Settings() }
            relay.status.update { SendStatus() }
            Alive.updateNow(app)
        }
        notificationAccess(false)
        shadowOf(app).denyPermissions(*textPermissions)
        Relay.forgetForTests()
    }

    // ── what is read for the line ──

    @Test
    fun aPermissionThatIsOffIsToldOnceHomeWasReached() {
        val both = reading.copy(texts = Reading(Mode.ALL))
        notificationAccess(false)
        shadowOf(app).denyPermissions(*textPermissions)

        // The first screens are not over: they ask for it themselves, and the line does not say it before they do.
        Prefs(app).started = false
        assertFalse(facts(both).missingApps)
        assertFalse(facts(both).missingTexts)
        assertEquals(QuietLine.USUAL, QuietLine.of(facts(both)))

        // Home was reached: the line says what home says.
        Prefs(app).started = true
        assertTrue(facts(both).missingApps)
        assertEquals("texts are missing only where they are read", Edition.readsTexts, facts(both).missingTexts)
        val off = if (Edition.readsTexts) R.string.home_no_both else R.string.home_no_apps
        assertEquals(QuietLine.Plain(off), QuietLine.of(facts(both)))

        // Only what is to be read can be missing.
        assertFalse("texts are off", facts(reading).missingTexts)
        assertFalse("app notifications are off", facts(Settings(texts = Reading(Mode.ALL), destination = server)).missingApps)
        assertTrue("kept on the phone: they are read for that", facts(Settings(keep = Keeping(on = true))).missingApps)

        // Allowed again, one after the other.
        notificationAccess(true)
        assertFalse(facts(both).missingApps)
        if (Edition.readsTexts) assertEquals(QuietLine.Plain(R.string.home_no_texts), QuietLine.of(facts(both)))
        shadowOf(app).grantPermissions(*textPermissions)
        assertFalse(facts(both).missingTexts)
        assertEquals(QuietLine.USUAL, QuietLine.of(facts(both)))
    }

    @Test
    fun theSendListIsCountedOnlyWhileTheServerTakesNothing() {
        oneWaits()
        assertEquals("sending works: the list is not looked at", 0, facts(reading).waiting)
        assertEquals(QuietLine.USUAL, QuietLine.of(facts(reading)))

        val now = System.currentTimeMillis()
        failingFor(11 * MINUTE, Fail.REFUSED, 401, now)
        val stuck = facts(reading, now)
        assertEquals(1, stuck.waiting)
        assertEquals(QuietLine.Failure(Fail.REFUSED, 401), QuietLine.of(stuck))

        // Paused, or used without a server: nothing is tried, so nothing is counted.
        val paused = facts(reading.copy(paused = true), now)
        assertEquals(0, paused.waiting)
        assertEquals(QuietLine.Plain(R.string.home_paused), QuietLine.of(paused))
        val kept = facts(reading.copy(destination = null, keep = Keeping(on = true)), now)
        assertEquals(0, kept.waiting)
        assertEquals(QuietLine.Plain(R.string.home_no_dest), QuietLine.of(kept))
    }

    @Test
    fun whatARecipeWouldNewlyReadIsToldOnceItsListWasRead() {
        // The list this app is built with, read apart from the app's own, which nothing has read yet.
        val book = runBlocking {
            RecipeBook({ app.assets.open(RecipeBook.ASSET).use { it.readBytes() } }, File(tmp.root, "none.json"), emptyList()).read()
        }
        val recipe = book.recipes.first { it.recipe.institutions.isNotEmpty() && it.recipe.sources.push.isNotEmpty() }
        // The recipe is in use, and the person has agreed to none of its senders and apps yet.
        val asking = Settings(
            texts = Reading(Mode.PICKED),
            apps = Reading(Mode.PICKED),
            destination = server,
            recipes = listOf(RecipeUse(recipe.id)),
        )
        val sources = RecipeChoices.pending(asking, book, Edition.readsTexts).sumOf { it.sources.size }
        assertTrue("the bank recipe of this repository has apps to read", sources > 0)

        assertNull(relay.recipes.book.value)
        assertEquals("not read yet: nothing is told, and nothing waits for the list", 0, facts(asking).asks)
        runBlocking { relay.recipes.read() }
        assertEquals(sources, facts(asking).asks)
        assertEquals(QuietLine.Asks(sources), QuietLine.of(facts(asking)))
        assertEquals("no recipe in use: nothing asks", 0, facts(asking.copy(recipes = emptyList())).asks)
    }

    // ── the line the service is asked for ──

    @Test
    fun theServiceIsAskedForTheLineThatIsTrueNow() {
        choose(reading)
        assertEquals("Sending only what you chose", lineAfterUpdate())

        // The server has taken nothing for eleven minutes, and an alert waits for it.
        oneWaits()
        failingFor(11 * MINUTE, Fail.REFUSED, 401)
        assertEquals("Your server refused it", lineAfterUpdate())

        choose(reading.copy(paused = true))
        assertEquals("Paused", lineAfterUpdate())

        // Sending again; meanwhile notification access was turned off in the phone's settings.
        choose(reading)
        notificationAccess(false)
        assertEquals("Can’t read app notifications", lineAfterUpdate())

        // On again, and the server took what waited.
        notificationAccess(true)
        runBlocking { relay.status.update { SendStatus(lastOkAt = System.currentTimeMillis()) } }
        assertEquals("Sending only what you chose", lineAfterUpdate())
    }

    /**
     * Seen on a phone (2026-12-29): Android tells the reader that it was cut off, or connected, a moment before it
     * rewrites the list of readers an app can read on its own (0.26 s there). The line is decided at that moment, so
     * it must come from what Android itself answers, or it keeps saying the opposite until something else changes.
     */
    @Test
    fun theLineIsTrueAtTheMomentTheReaderIsCutOffOrConnected() {
        choose(reading)
        assertEquals("Sending only what you chose", lineAfterUpdate())

        // Turned off in the phone's settings: Android knows, the list still names the app.
        TestAccess.set(app, false)
        assertEquals("Can’t read app notifications", lineAfterUpdate())

        // The list followed; then turned on again: Android knows, the list does not name the app yet.
        android.provider.Settings.Secure.putString(app.contentResolver, "enabled_notification_listeners", "")
        assertEquals("Can’t read app notifications", lineAfterUpdate())
        TestAccess.set(app, true)
        assertEquals("Sending only what you chose", lineAfterUpdate())
    }

    @Test
    fun theLineChangesByItselfOnceTheServerHasTakenNothingForTenMinutes() {
        choose(reading)
        oneWaits()
        // In two seconds the server will have taken nothing for ten minutes.
        failingFor(SERVER_STUCK_MS - 2_000, Fail.SILENT)
        assumeTrue("this run was too slow to see the line before that moment", lineAfterUpdate() == "Sending only what you chose")
        // Nothing changes from here on but the clock.
        awaitLine("Your server isn’t answering")
    }

    @Test
    fun theWakeUpForWhatWaitsLooksAtTheLineToo() {
        val work = Configuration.Builder().setExecutor(SynchronousExecutor()).setTaskExecutor(SynchronousExecutor()).build()
        WorkManagerTestInitHelper.initializeTestWorkManager(app, work)
        try {
            choose(reading)
            oneWaits()
            failingFor(11 * MINUTE, Fail.SILENT)
            // The alarm of the wake-up went off: on a phone that sleeps, the app's own timer may be late.
            BeatReceiver().onReceive(app, Intent(app, BeatReceiver::class.java).setAction(Beat.ACTION))
            awaitLine("Your server isn’t answering")
        } finally {
            WorkManagerTestInitHelper.closeWorkDatabase()
        }
    }

    // ── what is followed beside the settings ──

    @Test
    fun whatElseTheLineTellsIsFollowed() = runBlocking<Unit> {
        relay.settings.update { reading }
        relay.status.read()
        val told = Channel<Unit>(Channel.UNLIMITED)
        val following = CoroutineScope(Dispatchers.Default).launch { Alive.theRest(relay).collect { told.send(Unit) } }

        /** At least once; changes that come close together may count as one. */
        suspend fun told(what: String) {
            assertTrue(what, withTimeoutOrNull(10_000) { told.receive() } != null)
            while (withTimeoutOrNull(QUIET_MS) { told.receive() } != null) Unit
        }

        suspend fun notTold(what: String) = assertNull(what, withTimeoutOrNull(QUIET_MS) { told.receive() })

        try {
            told("at the start")

            // Sending works: neither an alert that comes nor one that is sent changes what the line tells.
            relay.status.update { SendStatus(lastOkAt = T0) }
            notTold("sending works")
            oneWaits("E1")
            notTold("an alert came while sending works")
            relay.status.update { SendStatus(lastOkAt = T0 + MINUTE) }
            notTold("sending goes on working")

            relay.status.update { SendStatus(lastOkAt = T0 + MINUTE, failingSince = T0 + 2 * MINUTE, last = LastFail(T0 + 2 * MINUTE, Fail.SILENT)) }
            told("sending started to fail")
            relay.status.update { it.copy(last = LastFail(T0 + 3 * MINUTE, Fail.SERVER, 500)) }
            told("it failed again, another way")
            // The line tells of the server only while something waits, so the send list counts now.
            oneWaits("E2")
            told("the send list changed while the server takes nothing")

            relay.status.update { SendStatus(lastOkAt = T0 + 4 * MINUTE) }
            told("sending works again")
            oneWaits("E3")
            notTold("an alert came while sending works again")

            relay.recipes.read()
            told("the recipe list was read")
        } finally {
            following.cancelAndJoin()
        }
    }

    // ── helpers ──

    private fun facts(s: Settings, now: Long = System.currentTimeMillis()): QuietLine.Facts = runBlocking { Alive.facts(app, s, now) }

    private fun choose(s: Settings) {
        runBlocking { relay.settings.update { s } }
    }

    /** An alert that waits to be sent. */
    private fun oneWaits(id: String = "E1") {
        relay.db.addWaiting(LogRow(at = 1_000, via = Via.APP.name, label = "com.example.bank", result = LogResult.WAITING), id, "p:AQ==", 1_000)
    }

    /** The server has taken nothing for [millis], and failed last just now. */
    private fun failingFor(millis: Long, how: Fail, code: Int? = null, now: Long = System.currentTimeMillis()) {
        runBlocking { relay.status.update { SendStatus(failingSince = now - millis, last = LastFail(at = now, fail = how, code = code)) } }
    }

    /** Has the line looked at, and gives the words the service was asked for last (in English, as this test runs). */
    private fun lineAfterUpdate(): String? {
        runBlocking { Alive.updateNow(app) }
        var last: String? = null
        while (true) last = shadowOf(app).nextStartedService?.getStringExtra("line") ?: return last
    }

    /** Waits until the service is asked for [words], without anything being asked of the app meanwhile. */
    private fun awaitLine(words: String) {
        val until = System.nanoTime() + 30_000_000_000L
        while (System.nanoTime() < until) {
            val line = shadowOf(app).nextStartedService?.getStringExtra("line")
            if (line == words) return
            if (line == null) Thread.sleep(50)
        }
        fail("the service was never asked for: $words")
    }

    /** Puts this app on the phone's list of apps that may read notifications, or takes it off. */
    private fun notificationAccess(on: Boolean) {
        TestAccess.set(app, on)
        android.provider.Settings.Secure.putString(
            app.contentResolver,
            "enabled_notification_listeners",
            if (on) "${app.packageName}/io.github.pickyrelay.notify.NotificationReader" else "",
        )
    }

    private companion object {
        const val T0 = 1_797_638_647_000L
        const val MINUTE = 60_000L

        /** How long nothing must come before a change counts as not told. */
        const val QUIET_MS = 400L
    }
}
