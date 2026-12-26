package io.github.pickyrelay.notify

import android.app.AlarmManager
import android.app.Notification
import android.os.Process
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import io.github.pickyrelay.alive.CatchUpAlarm
import io.github.pickyrelay.relay.Destination
import io.github.pickyrelay.relay.Intake
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.Opened
import io.github.pickyrelay.relay.Reading
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.security.BoxUnavailable
import io.github.pickyrelay.security.PlainSecretBox
import io.github.pickyrelay.store.JsonFile
import io.github.pickyrelay.store.RelayDb
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration
import java.time.ZoneOffset

/**
 * The reader's own decisions around the engine: whether Android answered when it was asked what is showing
 * ([NotificationReader.answered]), and when what is held is looked at again ([CatchUps]). Robolectric's reader always
 * holds an empty ranking, so the answer is checked here with made-up keys, or with none (null: no ranking yet).
 *
 * Also here: what the engine does while the reader's place file ([NotificationReader.position]) cannot be read just
 * now. The file is made unreadable for a while; where it can be read all the same (a test run as root), those tests
 * are skipped.
 */
@RunWith(RobolectricTestRunner::class)
class NotificationReaderTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val app = RuntimeEnvironment.getApplication()
    private val box = PlainSecretBox()

    /** The catch-ups the reader would have put in its queue. */
    private var queued = 0
    private val catchUps by lazy { CatchUps(app) { queued++ } }

    /** The reader's place file. */
    private val placeFile by lazy { File(tmp.root, "app-read.json") }

    /** The database of the engine made by [engine], in memory. */
    private var db: RelayDb? = null

    @After
    fun close() {
        db?.close()
    }

    // ── what is showing ──

    @Test
    fun whatAndroidGivesIsTakenAsItIs() {
        val own = statusBar(app.packageName, id = 1)
        val bank = statusBar(BANK, id = 2)
        // This app's own quiet notification is in the answer and in the ranking: the reader passes it over afterwards.
        assertEquals(listOf(own, bank), NotificationReader.answered(arrayOf(own, bank), arrayOf(own.key, bank.key)))
        // A ranking that does not list them all (one posted just now) does not matter.
        assertEquals(listOf(own, bank), NotificationReader.answered(arrayOf(own, bank), arrayOf(own.key)))
        assertEquals(listOf(bank), NotificationReader.answered(arrayOf(null, bank), emptyArray<String>()))
        // Android answered before its ranking reached the reader: what it gave is still its answer.
        assertEquals(listOf(bank), NotificationReader.answered(arrayOf(bank), null))
    }

    @Test
    fun nothingInTheAnswerAndNothingInTheRankingIsNothingShowing() {
        val none = emptyList<StatusBarNotification>()
        assertEquals(none, NotificationReader.answered(emptyArray<StatusBarNotification>(), emptyArray<String>()))
        assertEquals(none, NotificationReader.answered(null, emptyArray<String>()))
    }

    @Test
    fun anEmptyAnswerBeforeAndroidConnectedTheReaderIsNoAnswer() {
        // No ranking yet: Android has not connected the reader, and a reader it has not bound yet gets an empty list
        // without asking at all. A catch-up the alarm brings may run then, in a reader Android has only just made.
        val empty = runCatching { NotificationReader.answered(emptyArray<StatusBarNotification>(), null) }.exceptionOrNull()
        assertTrue("$empty", empty is ShowingUnavailable)
        val nothing = runCatching { NotificationReader.answered(null, null) }.exceptionOrNull()
        assertTrue("$nothing", nothing is ShowingUnavailable)
    }

    @Test
    fun anEmptyAnswerWhileTheRankingListsNotificationsIsNoAnswer() {
        // Android's call failed (or the list was too large to pass), so it gave nothing, while the reader was told of
        // notifications that are showing: this app's own quiet one, for example, while the always-on service shows it.
        val ranked = arrayOf(statusBar(app.packageName, id = 1).key, statusBar(BANK, id = 2).key)
        val empty = runCatching { NotificationReader.answered(emptyArray<StatusBarNotification>(), ranked) }.exceptionOrNull()
        assertTrue("$empty", empty is ShowingUnavailable)
        val nothing = runCatching { NotificationReader.answered(null, ranked) }.exceptionOrNull()
        assertTrue("$nothing", nothing is ShowingUnavailable)
        val onlyGaps = runCatching { NotificationReader.answered(arrayOf<StatusBarNotification?>(null), ranked) }.exceptionOrNull()
        assertTrue("$onlyGaps", onlyGaps is ShowingUnavailable)
    }

    @Test
    fun anAnswerThatLacksANotificationTheRankingListsIsNoAnswer() {
        // On Android 8 to 11 a large list comes in parts, and when fetching the rest fails, Android gives the part it
        // got: here this app's own quiet notification, without the bank's that the ranking lists too.
        val own = statusBar(app.packageName, id = 1)
        val bank = statusBar(BANK, id = 2)
        val short = runCatching { NotificationReader.answered(arrayOf(own), arrayOf(own.key, bank.key)) }.exceptionOrNull()
        assertTrue("$short", short is ShowingUnavailable)
        val withGaps = runCatching { NotificationReader.answered(arrayOf(null, own), arrayOf(own.key, bank.key)) }.exceptionOrNull()
        assertTrue("$withGaps", withGaps is ShowingUnavailable)
        // An answer that lists more than the ranking (one posted just now) is still the answer; a gap in the ranking
        // lists nothing.
        assertEquals(listOf(own, bank), NotificationReader.answered(arrayOf(own, bank), arrayOf(own.key)))
        assertEquals(listOf(bank), NotificationReader.answered(arrayOf(bank), arrayOf(null, bank.key)))
    }

    // ── where reading got to, while its file cannot be read ──

    @Test
    fun aPlaceThatCannotBeReadJustNowIsNeverTakenForANewStart() = runBlocking<Unit> {
        placed(AppPosition(since = T0))
        val engine = engine(picked(BANK))
        val came = posted("Paid 12.00 to Example Shop", T0 + MINUTE)
        val next = posted("Paid 7.50 to Example Shop", T0 + 3 * MINUTE)
        var asked = 0
        unreadable(placeFile) {
            // The reader comes back: what came while it was away is not known, so all of it waits to be held, in
            // memory, and Android is not asked what is showing.
            val connected = runCatching { engine.onConnected(T0 + 2 * MINUTE) { asked++; listOf(came) } }.exceptionOrNull()
            assertTrue("$connected", connected is BoxUnavailable)
            assertEquals(0, asked)
            assertTrue(engine.holding())
            // A notification that comes meanwhile is handed in all the same.
            assertEquals(Taken.TO_SEND, engine.onPosted(next))
            assertEquals(1, waiting())
        }
        // Nothing was written over the place.
        assertEquals(AppPosition(since = T0), stored())
        // Once it can be read, the catch-up takes what came while the reader was away, and not the other one again.
        assertEquals(listOf(Taken.TO_SEND, Taken.NOTHING), engine.catchUp(T0 + 4 * MINUTE) { listOf(next, came) })
        assertEquals(2, waiting())
        assertEquals(AppPosition(since = T0 + 4 * MINUTE), stored())
        assertFalse(engine.holding())
    }

    @Test
    fun whatFailsForNowWhileThePlaceCannotBeReadIsHeldInMemory() = runBlocking<Unit> {
        placed(AppPosition(since = T0))
        val engine = engine(picked(BANK))
        val paid = posted("Paid 12.00 to Example Shop", T0 + MINUTE)
        unreadable(placeFile) {
            // The phone's key store cannot be used just now either: the hand-in fails for now, and its hold cannot be
            // written, so it waits in memory.
            box.unavailable = true
            try {
                val failed = runCatching { engine.onPosted(paid) }.exceptionOrNull()
                assertTrue("$failed", failed is BoxUnavailable)
            } finally {
                box.unavailable = false
            }
            assertTrue(engine.holding())
            assertEquals(0, waiting())
        }
        assertEquals(AppPosition(since = T0), stored())
        // The catch-up, once both can be used again, takes it.
        assertEquals(listOf(Taken.TO_SEND), engine.catchUp(T0 + 2 * MINUTE) { listOf(paid) })
        assertEquals(1, waiting())
        assertEquals(AppPosition(since = T0 + 2 * MINUTE), stored())
        assertFalse(engine.holding())
    }

    @Test
    fun aStartThatCannotBeNotedJustNowWaitsInMemory() = runBlocking<Unit> {
        // App notifications were off before: the file says reading has not started.
        placeFile.writeText("{}")
        val engine = engine(picked(BANK))
        unreadable(placeFile) {
            assertEquals(Taken.TO_SEND, engine.onPosted(posted("Paid 12.00 to Example Shop", NOW - MINUTE)))
            // Only the start waits: nothing is held, so the reader does not look again for it.
            assertFalse(engine.holding())
        }
        assertEquals(AppPosition(), stored())
        // The reader comes back once the place can be read. Reading started with that notification, so what came while
        // the reader was away is taken, and what was showing before the start is not.
        val before = posted("Paid 1.00 to Example Shop", NOW - 2 * MINUTE)
        val away = posted("Paid 3.00 to Example Shop", NOW + MINUTE)
        assertEquals(listOf(Taken.TO_SEND), engine.onConnected(NOW + 2 * MINUTE) { listOf(before, away) })
        assertEquals(2, waiting())
        assertEquals(AppPosition(since = NOW + 2 * MINUTE), stored())
    }

    @Test
    fun appNotificationsTurnedOffForgetAPlaceThatCannotBeReadJustNow() = runBlocking<Unit> {
        placed(AppPosition(since = T0, held = T0 + MINUTE))
        val engine = engine(Settings(destination = SERVER))
        unreadable(placeFile) {
            // Written without reading it first: turned on again later, reading starts anew, and takes nothing that came
            // while app notifications were off.
            assertEquals(Taken.NOTHING, engine.onPosted(posted("Paid 12.00 to Example Shop", T0 + 2 * MINUTE)))
            assertFalse(engine.holding())
        }
        assertEquals(AppPosition(), stored())
        assertEquals(0, waiting())
    }

    // ── looking again at what is held ──

    @Test
    fun whileSomethingIsHeldAnAlarmBringsTheCatchUpAndOnceNothingIsItIsCancelled() {
        // A hand-in failed for now: a catch-up about a minute later, by an alarm that may go off while the phone sleeps.
        catchUps.after(holding = true, posted = null)
        val alarm = catchUpAlarm()
        assertEquals(AlarmManager.ELAPSED_REALTIME_WAKEUP, alarm.type)
        assertEquals(SystemClock.elapsedRealtime() + CatchUpAlarm.DELAY_MS, alarm.triggerAtTime)
        assertTrue("allowed while the phone is idle", alarm.allowWhileIdle)
        assertEquals("inexact: no exact-alarm permission", ShadowAlarmManager.WINDOW_HEURISTIC, alarm.windowLengthMs)
        assertEquals(0, queued)
        // Another one fails, or goes through without writing anything: the alarm is not pushed back.
        ShadowSystemClock.advanceBy(Duration.ofSeconds(20))
        catchUps.after(holding = true, posted = null)
        catchUps.after(holding = true, posted = Taken.NOTHING)
        assertEquals(alarm.triggerAtTime, catchUpAlarm().triggerAtTime)
        assertEquals(0, queued)
        // Nothing is held any more (the catch-up took it, or app notifications were turned off): the alarm goes.
        catchUps.after(holding = false, posted = null)
        assertTrue(catchUpAlarms().isEmpty())
        // And a hand-in while nothing is held books none.
        catchUps.after(holding = false, posted = Taken.TO_SEND)
        assertTrue(catchUpAlarms().isEmpty())
        assertEquals(0, queued)
    }

    @Test
    fun aNotificationThatGoesThroughBringsTheCatchUpAtOnce() {
        // Listed, kept or sent: the phone's key store wrote it, so it works again, and what is held is looked at now.
        for (wrote in listOf(Taken.LISTED, Taken.KEPT, Taken.TO_SEND)) {
            var atOnce = 0
            CatchUps(app) { atOnce++ }.after(holding = true, posted = wrote)
            assertEquals("$wrote", 1, atOnce)
        }
        assertTrue("no alarm for it", catchUpAlarms().isEmpty())
    }

    @Test
    fun neverMoreThanOneCatchUpWaits() {
        catchUps.after(holding = true, posted = Taken.TO_SEND)
        assertEquals(1, queued)
        // Before it starts, more notifications go through and the alarm goes off: it still waits alone.
        catchUps.after(holding = true, posted = Taken.LISTED)
        catchUps.now()
        assertEquals(1, queued)
        // It starts, and fails for now again: the next one comes by the alarm, not at once.
        catchUps.started()
        catchUps.after(holding = true, posted = null)
        assertEquals(1, queued)
        assertEquals(1, catchUpAlarms().size)
        // The alarm goes off.
        catchUps.now()
        assertEquals(2, queued)
    }

    private fun catchUpAlarms(): List<ShadowAlarmManager.ScheduledAlarm> =
        shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
            .filter { shadowOf(it.operation).savedIntent.action == CatchUpAlarm.ACTION }

    private fun catchUpAlarm(): ShadowAlarmManager.ScheduledAlarm = catchUpAlarms().single()

    @Suppress("DEPRECATION")
    private fun statusBar(pkg: String, id: Int): StatusBarNotification {
        val n = Notification.Builder(app, CHANNEL).setContentTitle("Example Bank").setContentText("Paid 73.00 to Example Shop").build()
        return StatusBarNotification(pkg, pkg, id, null, UID, 0, 0, n, Process.myUserHandle(), T0)
    }

    /**
     * An engine as the reader makes it, on the reader's place file ([placeFile]): the real [Intake] with the settings
     * [s], and a database in memory. Its clock says [NOW].
     */
    private suspend fun engine(s: Settings): NotificationEngine {
        val settings = JsonFile(File(tmp.root, "settings.json"), Settings.serializer()) { Settings() }
        settings.update { s }
        val store = RelayDb(app, box, null).also { db = it }
        val intake = Intake(store, settings, box, wake = {}, clock = { NOW }, zone = { ZoneOffset.UTC })
        return NotificationEngine(intake, JsonFile(placeFile, AppPosition.serializer()) { AppPosition() }, clock = { NOW })
    }

    /** Writes the place file as an earlier run of the app left it. */
    private suspend fun placed(p: AppPosition) {
        JsonFile(placeFile, AppPosition.serializer()) { AppPosition() }.update { p }
    }

    /** The place file as it is on the disk. */
    private suspend fun stored(): AppPosition = JsonFile(placeFile, AppPosition.serializer()) { AppPosition() }.read()

    /** How many wait to be sent. */
    private fun waiting(): Int = db!!.due(Long.MAX_VALUE, 100).size

    /** A notification of the bank posted at [at], as the engine gets it, with made-up words. */
    private fun posted(text: String, at: Long) = Posted(BANK, key = "$BANK|$at", postedAt = at, ongoing = false, category = null) {
        Opened(title = "Example Bank", text = text, redacted = false)
    }

    /** Runs [block] while [file] cannot be read. Skipped where it can be read all the same: a test run as root. */
    private inline fun <R> unreadable(file: File, block: () -> R): R {
        try {
            assumeTrue("the file cannot be made unreadable here", file.setReadable(false) && !file.canRead())
            return block()
        } finally {
            file.setReadable(true)
        }
    }

    private companion object {
        const val BANK = "com.example.bank"
        const val CHANNEL = "alerts"
        const val UID = 10_001
        const val T0 = 1_797_638_647_000L
        const val MINUTE = 60_000L
        const val NOW = T0 + 10 * MINUTE
        val SERVER = Destination("https://example.com/hook")

        fun picked(pkg: String) = Settings(apps = Reading(Mode.PICKED, picked = setOf(pkg)), destination = SERVER)
    }
}
