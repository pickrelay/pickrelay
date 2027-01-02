package io.github.pickyrelay.alive

import android.Manifest
import android.app.Application
import io.github.pickyrelay.R
import io.github.pickyrelay.notify.AppPosition
import io.github.pickyrelay.relay.Destination
import io.github.pickyrelay.relay.Keeping
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.Reading
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.sms.Texts
import io.github.pickyrelay.store.JsonFile
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
 * When the always-on service runs (exactly while something is read), and what its one line says as far as the
 * settings alone tell (design §25; the whole order is in QuietLineTest, and what is read from the phone for it in
 * AliveLineTest). Texts count only while the app may read them: with all the text permissions. Both editions run these
 * tests.
 */
@RunWith(RobolectricTestRunner::class)
class AliveTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val app: Application = RuntimeEnvironment.getApplication()
    private val server = Destination("https://example.com/hook")
    private val textPermissions = arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS, Manifest.permission.RECEIVE_MMS)

    @Before
    fun noTextPermissionYet() = shadowOf(app).denyPermissions(*textPermissions)

    @After
    fun noTextPermissionLeft() = shadowOf(app).denyPermissions(*textPermissions)

    // ── whether the service runs ──

    @Test
    fun nothingChosenNothingRead() {
        assertFalse(Alive.readsAnything(app, Settings()))
        assertFalse("a server alone reads nothing", Alive.readsAnything(app, Settings(destination = server)))
        assertFalse("how long to keep counts only with keeping on", Alive.readsAnything(app, Settings(keep = Keeping(on = false, days = null))))
    }

    @Test
    fun chosenAppNotificationsAreRead() {
        assertTrue(Alive.readsAnything(app, Settings(apps = Reading(Mode.PICKED, picked = setOf("com.example.bank")))))
        assertTrue(Alive.readsAnything(app, Settings(apps = Reading(Mode.ALL, skipped = setOf("com.example.game")))))
    }

    @Test
    fun keepingAloneIsReading() {
        // Keeping opens every notification to keep it on the phone, even when none is sent.
        assertTrue(Alive.readsAnything(app, Settings(keep = Keeping(on = true))))
    }

    @Test
    fun readingGoesOnWhilePausedOrWithoutAServer() {
        // What comes meanwhile waits or is kept on the phone, so it is still read.
        val apps = Settings(apps = Reading(Mode.ALL))
        assertTrue(Alive.readsAnything(app, apps))
        assertTrue(Alive.readsAnything(app, apps.copy(paused = true)))
        assertTrue(Alive.readsAnything(app, apps.copy(destination = server, paused = true)))
    }

    @Test
    fun textsCountOnlyWhenTheyCanBeRead() {
        val all = Settings(texts = Reading(Mode.ALL))
        val picked = Settings(texts = Reading(Mode.PICKED, picked = setOf("1588-0000")), destination = server)
        assertFalse("no permission yet", Alive.readsAnything(app, all))
        assertFalse(Alive.readsAnything(app, picked))

        shadowOf(app).grantPermissions(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)
        assertFalse("one permission still missing", Alive.readsAnything(app, all))

        shadowOf(app).grantPermissions(*textPermissions)
        assertTrue("both editions read texts", Texts.canReadTexts(app))
        assertTrue(Alive.readsAnything(app, all))
        assertTrue(Alive.readsAnything(app, picked))
        assertFalse("texts off", Alive.readsAnything(app, Settings(texts = Reading(Mode.OFF, picked = setOf("1588-0000")))))
        assertTrue("app notifications count in both editions", Alive.readsAnything(app, all.copy(apps = Reading(Mode.ALL))))
    }

    @Test
    fun theServiceRunsExactlyWhileSomethingIsRead() {
        for (granted in listOf(false, true)) {
            if (granted) shadowOf(app).grantPermissions(*textPermissions)
            val textsReadable = Texts.canReadTexts(app)
            for (s in everyChoice()) {
                val expected = (s.texts.mode != Mode.OFF && textsReadable) || s.apps.mode != Mode.OFF || s.keep.on
                assertEquals("$s", expected, Alive.readsAnything(app, s))
            }
        }
    }

    // ── the line it shows ──

    @Test
    fun withNothingElseToTellTheLineSaysPausedThenNoServerThenSending() {
        fun line(s: Settings) = QuietLine.of(QuietLine.Facts(s))
        assertEquals(QuietLine.USUAL, line(Settings(destination = server)))
        assertEquals("no server yet: kept on the phone", QuietLine.Plain(R.string.home_no_dest), line(Settings(keep = Keeping(on = true))))
        assertEquals("and keeping turned off as well", QuietLine.Plain(R.string.one_nothing), line(Settings()))
        assertEquals(QuietLine.Plain(R.string.home_paused), line(Settings(destination = server, paused = true)))
        assertEquals("paused comes first", QuietLine.Plain(R.string.home_paused), line(Settings(paused = true)))
    }

    @Test
    fun whatIsReadDoesNotChangeTheLine() {
        fun line(s: Settings) = QuietLine.of(QuietLine.Facts(s))
        for (s in everyChoice()) {
            // Whether anything is kept does, but only while there is no server.
            assertEquals("$s", line(Settings(destination = s.destination, paused = s.paused, keep = s.keep)), line(s))
        }
    }

    // ── where reading app notifications got to ──

    @Test
    fun appNotificationsTurnedOffForgetWhereReadingThemGotTo() = runBlocking<Unit> {
        val place = JsonFile(File(tmp.root, "app-read.json"), AppPosition.serializer()) { AppPosition() }
        val gotTo = AppPosition(since = T0, held = T0 + 1)
        place.update { gotTo }
        // Still read: app notifications chosen, or only kept. The place stays.
        Alive.forgetAppPlaceIfOff(place, Settings(apps = Reading(Mode.ALL), destination = server))
        Alive.forgetAppPlaceIfOff(place, Settings(keep = Keeping(on = true)))
        assertEquals(gotTo, place.read())
        // Off, even while the reader is away: forgotten, and what is held with it.
        Alive.forgetAppPlaceIfOff(place, Settings(texts = Reading(Mode.ALL), destination = server))
        assertEquals(AppPosition(), place.read())
        // On again: it stays forgotten, so that the reader starts anew and takes nothing that came meanwhile.
        Alive.forgetAppPlaceIfOff(place, Settings(apps = Reading(Mode.ALL), destination = server))
        assertEquals(AppPosition(), place.read())
        // What is on the disk says the same.
        assertEquals(AppPosition(), JsonFile(File(tmp.root, "app-read.json"), AppPosition.serializer()) { AppPosition() }.read())
    }

    @Test
    fun aChangeFollowedLateDecidesWithTheSettingsAsTheyAreThen() = runBlocking<Unit> {
        val place = JsonFile(File(tmp.root, "app-read.json"), AppPosition.serializer()) { AppPosition() }
        val settings = JsonFile(File(tmp.root, "settings.json"), Settings.serializer()) { Settings() }
        val on = Settings(apps = Reading(Mode.ALL), destination = server)
        val off = Settings(texts = Reading(Mode.ALL), destination = server)
        // App notifications are turned off, and at once on again. The reader saw them on and started anew before the
        // change to off was followed: that change, followed late, does not forget the new place.
        settings.update { off }
        settings.update { on }
        val startedAgain = AppPosition(since = T0)
        place.update { startedAgain }
        Alive.forgetAppPlaceIfOff(place, off, settings)
        assertEquals(startedAgain, place.read())
        // Off again: the change to on, followed late, does not keep the place either.
        settings.update { off }
        Alive.forgetAppPlaceIfOff(place, on, settings)
        assertEquals(AppPosition(), place.read())
        // Settings not read yet in this process: the change being followed decides.
        val unread = JsonFile(File(tmp.root, "other-settings.json"), Settings.serializer()) { Settings() }
        place.update { startedAgain }
        Alive.forgetAppPlaceIfOff(place, on, unread)
        assertEquals(startedAgain, place.read())
        Alive.forgetAppPlaceIfOff(place, off, unread)
        assertEquals(AppPosition(), place.read())
    }

    @Test
    fun aPlaceThatCannotBeReadJustNowFailsNothingAndIsStillForgotten() = runBlocking<Unit> {
        val file = File(tmp.root, "app-read.json")
        JsonFile(file, AppPosition.serializer()) { AppPosition() }.update { AppPosition(since = T0, held = T0 + 1) }
        val saved = file.readBytes()
        // As in a new process: the place is not read yet.
        val place = JsonFile(file, AppPosition.serializer()) { AppPosition() }
        // Still read: there is nothing to forget, so the file is not opened and nothing fails.
        unreadable(file) { Alive.forgetAppPlaceIfOff(place, Settings(apps = Reading(Mode.ALL), destination = server)) }
        assertArrayEquals("the place stays as it is", saved, file.readBytes())
        // Off: forgotten all the same, without reading it first.
        unreadable(file) { Alive.forgetAppPlaceIfOff(place, Settings(texts = Reading(Mode.ALL), destination = server)) }
        assertEquals(AppPosition(), place.read())
        assertEquals("on the disk too", AppPosition(), JsonFile(file, AppPosition.serializer()) { AppPosition() }.read())
    }

    /** Runs [block] while [file] cannot be read. Skipped where it can be read all the same: a test run as root. */
    private inline fun unreadable(file: File, block: () -> Unit) {
        try {
            assumeTrue("the file cannot be made unreadable here", file.setReadable(false) && !file.canRead())
            block()
        } finally {
            file.setReadable(true)
        }
    }

    /** Every way to choose: texts and app notifications off, picked or all; keeping; paused; a server or none. */
    private fun everyChoice(): List<Settings> = buildList {
        for (texts in Mode.entries) for (apps in Mode.entries) for (keep in listOf(false, true)) {
            for (paused in listOf(false, true)) for (destination in listOf(null, server)) {
                add(Settings(reading(texts, "1588-0000"), reading(apps, "com.example.bank"), Keeping(on = keep), destination, paused))
            }
        }
    }

    private fun reading(mode: Mode, one: String): Reading = when (mode) {
        Mode.OFF -> Reading()
        Mode.PICKED -> Reading(Mode.PICKED, picked = setOf(one))
        Mode.ALL -> Reading(Mode.ALL)
    }

    private companion object {
        const val T0 = 1_797_638_647_000L
    }
}
