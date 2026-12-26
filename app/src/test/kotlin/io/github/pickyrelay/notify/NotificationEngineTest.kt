package io.github.pickyrelay.notify

import android.app.AlarmManager
import android.app.Notification
import android.app.Person
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.Process
import android.service.notification.StatusBarNotification
import io.github.pickyrelay.alive.CatchUpAlarm
import io.github.pickyrelay.relay.Destination
import io.github.pickyrelay.relay.Event
import io.github.pickyrelay.relay.Events
import io.github.pickyrelay.relay.Intake
import io.github.pickyrelay.relay.Keeping
import io.github.pickyrelay.relay.KeptWords
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.Opened
import io.github.pickyrelay.relay.Raw
import io.github.pickyrelay.relay.Reading
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.relay.Skip
import io.github.pickyrelay.security.BoxUnavailable
import io.github.pickyrelay.security.PlainSecretBox
import io.github.pickyrelay.security.unwrapString
import io.github.pickyrelay.store.JsonFile
import io.github.pickyrelay.store.KeptRow
import io.github.pickyrelay.store.LogResult
import io.github.pickyrelay.store.LogRow
import io.github.pickyrelay.store.RelayDb
import io.github.pickyrelay.store.StoreJson
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLog
import org.robolectric.shadows.ShadowPowerManager
import org.robolectric.shadows.ShadowTelephony
import java.io.File
import java.time.ZoneOffset

/**
 * The app notification engine with the real [Intake] and a database in memory: what is read, listed, kept and sent,
 * and where reading got to. Notifications are made up as [Posted] where only their behaviour matters, and built with
 * Android's own Notification.Builder where their words matter ([NotificationWords]). Every clock is the test's.
 *
 * Also here: the reader's own steps before the engine ([NotificationReader]: what it passes over, the time it gives),
 * and how the Play edition finds the texting app it leaves alone ([TextingApp]).
 */
@RunWith(RobolectricTestRunner::class)
class NotificationEngineTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val app = RuntimeEnvironment.getApplication()
    private val box = PlainSecretBox()
    private val db = RelayDb(app, box, null)
    private lateinit var settings: JsonFile<Settings>
    private lateinit var position: JsonFile<AppPosition>
    private lateinit var engine: NotificationEngine

    /** The phone's clock, for Intake and the engine. */
    private var now = NOW

    /** The time since the phone started, for [TextingApp]. */
    private var elapsed = 60_000L

    private var wakes = 0
    private var events = 0
    private var keys = 0

    /** The apps whose words were read, in order. */
    private val opened = mutableListOf<String>()

    /** What the engine asked about the apps this edition leaves alone. */
    private val leftOutAsked = mutableListOf<Pair<String, String?>>()
    private val leftOutApps = mutableSetOf<String>()
    private var showingAsked = 0

    private val me = Person.Builder().setName("Me").build()
    private val friend = Person.Builder().setName("Example Friend").build()

    @Before
    fun setUp() {
        settings = JsonFile(File(tmp.root, "settings.json"), Settings.serializer()) { Settings() }
        position = JsonFile(File(tmp.root, POSITION), AppPosition.serializer()) { AppPosition() }
        val intake = Intake(
            db, settings, box, wake = { wakes++ }, clock = { now }, zone = { ZoneOffset.UTC },
            newId = { "E" + events++ },
        )
        engine = NotificationEngine(
            intake, position,
            leftOut = { pkg, category ->
                leftOutAsked += pkg to category
                pkg in leftOutApps
            },
            clock = { now },
        )
    }

    @After
    fun close() = db.close()

    // ── what is read, listed, kept and sent ──

    @Test
    fun aChosenAppsNotificationWaitsToBeSent() = runBlocking<Unit> {
        choose(picked(BANK))
        start(T0)
        val at = T0 + MINUTE
        assertEquals(Taken.TO_SEND, post(posted(BANK, "Paid 73.00 to Example Shop", at)))

        val raw = waiting().single()
        assertEquals("raw.v1", raw.type)
        assertEquals("push", raw.source)
        assertNull(raw.from)
        assertEquals(BANK, raw.app)
        assertEquals("Example Bank", raw.title)
        assertEquals("Paid 73.00 to Example Shop", raw.text)
        assertEquals(Events.time(at, ZoneOffset.UTC), raw.receivedAt)
        assertFalse(raw.redacted)
        val line = log().single()
        assertEquals(LogResult.WAITING, line.result)
        assertEquals(Intake.VIA_APP, line.via)
        assertEquals(BANK, line.label)
        assertEquals(at, line.at)
        assertEquals(listOf(BANK), opened)
        assertEquals(1, wakes)
        // Nothing is kept while keeping is off.
        assertTrue(kept(BANK).isEmpty())
        // Handled: a reader that comes back later does not take it again.
        assertEquals(at, place())
    }

    @Test
    fun otherAppsAreListedAndTheirWordsAreNeverRead() = runBlocking<Unit> {
        choose(picked(BANK))
        start(T0)
        // The very words the chosen app shows, from an app that was not chosen, and from one whose name only starts
        // like the chosen app's.
        assertEquals(Taken.LISTED, post(posted(GAME, "Paid 73.00 to Example Shop", T0 + 1_000)))
        assertEquals(Taken.LISTED, post(posted("$BANK.lookalike", "Paid 73.00 to Example Shop", T0 + 2_000)))
        assertTrue(opened.isEmpty())
        assertTrue(waiting().isEmpty())
        assertEquals(0, wakes)
        val lines = log()
        assertEquals(listOf(GAME, "$BANK.lookalike"), lines.map { it.label })
        assertTrue(lines.all { it.result == LogResult.NOT_SENT && it.reason == Skip.NOT_APP.name && it.via == Intake.VIA_APP })
        // The chosen app's own notification is taken.
        assertEquals(Taken.TO_SEND, post(posted(BANK, "Paid 73.00 to Example Shop", T0 + 3_000)))
        assertEquals(listOf(BANK), opened)
        assertEquals(listOf("Paid 73.00 to Example Shop"), waitingTexts())
    }

    @Test
    fun aChosenAppsNotificationsAllGoWhateverTheySay() = runBlocking<Unit> {
        // Nothing a chosen app says is held back on the phone: what the words mean is for the person's server to
        // decide, one-time codes included.
        choose(picked(BANK))
        val said = listOf(
            "Paid 73.00 to Example Shop",
            "Withdrawal 40.00 at Example ATM",
            "Your code is 123456",
            "A notice this app has never seen before",
        )
        said.forEachIndexed { i, text -> assertEquals(Taken.TO_SEND, post(posted(BANK, text, T0 + i * 1_000L))) }
        assertEquals(said, waitingTexts())
        assertEquals(List(said.size) { LogResult.WAITING }, log().map { it.result })
    }

    @Test
    fun theSameNotificationShownAgainIsSentOnce() = runBlocking<Unit> {
        choose(picked(BANK))
        val first = posted(BANK, "Paid 73.00 to Example Shop", T0, key = "bank|1", shownAt = T0)
        assertEquals(Taken.TO_SEND, post(first))
        // Android gives the same notification again (shown again, or looked at again): it is not sent twice, and the
        // reader is told nothing new went on the list.
        assertEquals(Taken.NOTHING, post(first))
        assertEquals(1, waiting().size)
        assertEquals(1, log().size)
        // The same words in a new alert under the same key: it shows a time of its own, so it is new.
        post(posted(BANK, "Paid 73.00 to Example Shop", T0 + MINUTE, key = "bank|1", shownAt = T0 + MINUTE))
        // And under another key.
        post(posted(BANK, "Paid 73.00 to Example Shop", T0 + 2 * MINUTE, key = "bank|2", shownAt = T0 + MINUTE))
        assertEquals(3, waiting().size)
        assertEquals(3, log().size)
        assertEquals(3, wakes)
    }

    @Test
    fun appNotificationsOffReadNothingAndForgetThePlace() = runBlocking<Unit> {
        choose(picked(BANK))
        start(T0)
        // App notifications off and nothing kept: not even a line in the log.
        choose(Settings(destination = SERVER))
        assertEquals(Taken.NOTHING, post(posted(BANK, "Paid 73.00 to Example Shop", T0 + MINUTE)))
        assertTrue(opened.isEmpty())
        assertTrue(leftOutAsked.isEmpty())
        assertTrue(log().isEmpty())
        assertTrue(waiting().isEmpty())
        assertEquals(0L, place())
        // On again: reading starts anew when the reader connects, and what came while it was off is not taken.
        choose(picked(BANK))
        assertEquals(emptyList<Taken>(), connect(NOW, listOf(posted(BANK, "Paid 12.00 to Example Shop", T0 + 2 * MINUTE))))
        assertEquals(0, showingAsked)
        assertTrue(waiting().isEmpty())
        assertEquals(NOW, place())
    }

    @Test
    fun keepingAloneKeepsEveryAppAndSendsNothing() = runBlocking<Unit> {
        // No app is chosen to be sent and keeping is on: every app's notification is read and kept on the phone.
        choose(Settings(keep = Keeping(on = true), destination = SERVER))
        start(T0)
        assertEquals(Taken.KEPT, post(posted(GAME, "Your energy is full", T0 + MINUTE)))
        assertEquals(Taken.KEPT, post(posted(BANK, "Paid 73.00 to Example Shop", T0 + 2 * MINUTE)))
        assertEquals(listOf(GAME, BANK), opened)
        assertTrue(waiting().isEmpty())
        assertEquals(0, wakes)
        val game = kept(GAME).single()
        assertEquals(KeptWords("Example Game", "Your energy is full"), keptWords(game))
        assertEquals(T0 + MINUTE, game.at)
        assertFalse(game.redacted)
        assertFalse(game.ongoing)
        assertEquals(1, kept(BANK).size)
        val lines = log()
        assertEquals(2, lines.size)
        assertTrue(lines.all { it.result == LogResult.NOT_SENT && it.reason == Skip.NOT_APP.name })
        assertEquals(T0 + 2 * MINUTE, place())
    }

    @Test
    fun aChosenAppIsSentAndKeptWhenKeepingIsOn() = runBlocking<Unit> {
        choose(picked(BANK, keep = true))
        assertEquals(Taken.TO_SEND, post(posted(BANK, "Paid 73.00 to Example Shop", T0)))
        assertEquals(listOf("Paid 73.00 to Example Shop"), waitingTexts())
        assertEquals(KeptWords("Example Bank", "Paid 73.00 to Example Shop"), keptWords(kept(BANK).single()))
        assertEquals(LogResult.WAITING, log().single().result)
    }

    @Test
    fun withoutAServerAChosenAppIsKeptAndWaitsForNothing() = runBlocking<Unit> {
        choose(picked(BANK, server = null, keep = true))
        assertEquals(Taken.KEPT, post(posted(BANK, "Paid 73.00 to Example Shop", T0)))
        assertTrue(waiting().isEmpty())
        assertEquals(0, wakes)
        assertEquals(1, kept(BANK).size)
        val line = log().single()
        assertEquals(LogResult.NOT_SENT, line.result)
        assertEquals(Skip.NO_DESTINATION.name, line.reason)
    }

    @Test
    fun withoutAServerOrKeepingAChosenAppIsListedAsHavingNoServer() = runBlocking<Unit> {
        // Nothing would use the words, so they are not read; the line tells why nothing was sent: there is no
        // server yet, not that the app was left out.
        choose(picked(BANK, server = null))
        assertEquals(Taken.LISTED, post(posted(BANK, "Paid 73.00 to Example Shop", T0)))
        assertTrue(opened.isEmpty())
        assertTrue(waiting().isEmpty())
        val line = log().single()
        assertEquals(LogResult.NOT_SENT, line.result)
        assertEquals(Skip.NO_DESTINATION.name, line.reason)
    }

    // ── notifications that keep changing ──

    @Test
    fun anOngoingNotificationOfAnAppNotChosenIsListedOncePerShowing() = runBlocking<Unit> {
        choose(picked(BANK))
        start(T0)
        val playing = { at: Long, song: String -> posted(MUSIC, song, at, key = "player", ongoing = true) }
        assertEquals(Taken.LISTED, post(playing(T0 + 1_000, "Song 1")))
        // It keeps changing: one line, not one at every change.
        assertEquals(Taken.NOTHING, post(playing(T0 + 2_000, "Song 2")))
        assertEquals(Taken.NOTHING, post(playing(T0 + 3_000, "Song 3")))
        // It went away and came back: a line again.
        engine.removed("player")
        assertEquals(Taken.LISTED, post(playing(T0 + 4_000, "Song 4")))
        // It stopped changing (a last notice under the same key): listed, and the next change is listed again.
        assertEquals(Taken.LISTED, post(posted(MUSIC, "Playlist finished", T0 + 5_000, key = "player")))
        assertEquals(Taken.LISTED, post(playing(T0 + 6_000, "Song 5")))
        // Without a key there is nothing to compare: each one is listed.
        assertEquals(Taken.LISTED, post(posted(MUSIC, "Song 6", T0 + 7_000, key = null, ongoing = true)))
        assertEquals(Taken.LISTED, post(posted(MUSIC, "Song 6", T0 + 8_000, key = null, ongoing = true)))
        assertTrue(opened.isEmpty())
        val lines = log()
        assertEquals(6, lines.size)
        assertTrue(lines.all { it.reason == Skip.NOT_APP.name })
        // Only the one that stopped changing moved the place.
        assertEquals(T0 + 5_000, place())
    }

    @Test
    fun aChosenOngoingNotificationIsSentAtMostOnceAMinuteAndLeavesThePlace() = runBlocking<Unit> {
        choose(picked(MUSIC))
        start(T0)
        val playing = { song: String -> posted(MUSIC, song, now, key = "player", ongoing = true) }
        assertEquals(Taken.TO_SEND, post(playing("Song 1")))
        assertEquals(listOf("Song 1"), dueTexts(now))
        // Changes within the minute wait for it, as one last look: the newest. Only the first of them is new on the
        // list; the next takes its place, and the sender is booked for that time already.
        now += 10_000
        assertEquals(Taken.TO_SEND, post(playing("Song 2")))
        now += 10_000
        assertEquals(Taken.NOTHING, post(playing("Song 3")))
        assertEquals(listOf("Song 1"), dueTexts(now))
        assertEquals(listOf("Song 1", "Song 3"), dueTexts(NOW + MINUTE))
        assertEquals(2, log().size)
        assertEquals(2, wakes)
        // The same look again is no change.
        now += 10_000
        assertEquals(Taken.NOTHING, post(playing("Song 3")))
        assertEquals(listOf("Song 1", "Song 3"), waitingTexts())
        // It may change many times a minute, so it never moves the place. A reader that comes back finds it showing
        // again, and the look it already took is not taken twice.
        assertEquals(T0, place())
        now += 10_000
        connect(now, listOf(posted(MUSIC, "Song 3", NOW + 20_000, key = "player", ongoing = true)))
        assertEquals(listOf("Song 1", "Song 3"), waitingTexts())
        assertEquals(2, log().size)
        assertEquals(now, place())
    }

    // ── what this edition leaves alone ──

    @Test
    fun anAppThisEditionLeavesAloneIsNotEvenListed() = runBlocking<Unit> {
        // As the Play edition does with the phone's texting app: not listed, kept or sent, its words never read,
        // even when every app is chosen and keeping is on.
        leftOutApps += TEXTING
        choose(Settings(apps = Reading(Mode.ALL), keep = Keeping(on = true), destination = SERVER))
        start(T0)
        val message = Notification.CATEGORY_MESSAGE
        assertEquals(Taken.NOTHING, post(posted(TEXTING, "Your code is 123456", T0 + 1_000, category = message)))
        assertEquals(Taken.TO_SEND, post(posted(CHAT, "See you at six", T0 + 2_000, category = message)))
        assertEquals(listOf(TEXTING to message, CHAT to message), leftOutAsked)
        assertEquals(listOf(CHAT), opened)
        assertEquals(listOf(CHAT), log().map { it.label })
        assertTrue(kept(TEXTING).isEmpty())
        assertEquals(listOf("See you at six"), waitingTexts())
        // Asked only while app notifications are read.
        leftOutAsked.clear()
        choose(Settings())
        assertEquals(Taken.NOTHING, post(posted(TEXTING, "Your code is 654321", T0 + 3_000, category = message)))
        assertTrue(leftOutAsked.isEmpty())
    }

    // ── when the reader connects ──

    @Test
    fun theFirstConnectTakesNothingThatIsShowing() = runBlocking<Unit> {
        val showing = listOf(posted(BANK, "Paid 73.00 to Example Shop", NOW - MINUTE))
        // App notifications off: what is showing is not asked for, and reading does not start.
        choose(Settings(destination = SERVER))
        assertEquals(emptyList<Taken>(), connect(NOW - 2 * MINUTE, showing))
        assertEquals(0L, place())
        // The first time they are read, what is showing was there before reading started (as the inbox is for
        // texts): it is left as it is, and reading starts now.
        choose(picked(BANK))
        assertEquals(emptyList<Taken>(), connect(NOW, showing))
        assertEquals(0, showingAsked)
        assertTrue(opened.isEmpty())
        assertTrue(waiting().isEmpty())
        assertTrue(log().isEmpty())
        assertEquals(NOW, place())
    }

    @Test
    fun aConnectAgainTakesWhatCameWhileAwayOldestFirst() = runBlocking<Unit> {
        choose(picked(BANK, CHAT))
        start(T0)
        val showing = listOf(
            posted(BANK, "Paid 3.00 to Example Shop", T0 + 3 * MINUTE),
            posted(GAME, "Your energy is full", T0 + MINUTE),
            posted(CHAT, "See you at six", T0 + 2 * MINUTE),
            // Handled before the reader went away.
            posted(BANK, "Paid 1.00 to Example Shop", T0),
            posted(CHAT, "Good morning", T0 - MINUTE),
            // Posted after the connect: it comes to the reader by itself.
            posted(BANK, "Paid 9.00 to Example Shop", NOW + 1_000),
            posted(BANK, "Paid 4.00 to Example Shop", NOW),
        )
        assertEquals(listOf(Taken.LISTED, Taken.TO_SEND, Taken.TO_SEND, Taken.TO_SEND), connect(NOW, showing))
        assertEquals(1, showingAsked)
        assertEquals(listOf("See you at six", "Paid 3.00 to Example Shop", "Paid 4.00 to Example Shop"), waitingTexts())
        assertEquals(listOf(CHAT, BANK, BANK), opened)
        assertEquals(listOf(GAME, CHAT, BANK, BANK), log().map { it.label })
        assertEquals(NOW, place())
    }

    @Test
    fun appNotificationsTurnedOffMeanwhileStartReadingAnew() = runBlocking<Unit> {
        choose(picked(BANK))
        start(T0)
        val showing = listOf(posted(BANK, "Paid 3.00 to Example Shop", T0 + MINUTE))
        val taken = engine.onConnected(NOW) {
            // The person turns app notifications off just as the reader looks, and the reader follows the settings.
            runBlocking {
                choose(Settings(destination = SERVER))
                engine.reading(false, NOW)
            }
            showing
        }
        assertEquals(listOf(Taken.NOTHING), taken)
        assertTrue(opened.isEmpty())
        assertEquals(0L, place())
        // On again: reading starts at the next connect, without what was showing.
        choose(picked(BANK))
        assertEquals(emptyList<Taken>(), connect(NOW + MINUTE, showing))
        assertTrue(waiting().isEmpty())
        assertEquals(NOW + MINUTE, place())
    }

    @Test
    fun readingFollowsTheSwitch() = runBlocking<Unit> {
        assertEquals(0L, place())
        assertTrue(engine.reading(true, T0))
        assertEquals(T0, place())
        // Already reading: the place stays.
        assertTrue(engine.reading(true, T0 + MINUTE))
        assertEquals(T0, place())
        // Off forgets it, so that starting again takes nothing that is showing then.
        assertFalse(engine.reading(false, T0 + 2 * MINUTE))
        assertEquals(0L, place())
        assertTrue(engine.reading(true, T0 + 3 * MINUTE))
        assertEquals(T0 + 3 * MINUTE, place())
    }

    // ── when something stops or fails ──

    @Test
    fun aHandInThatStartedIsFinishedWhenTheReaderStops() = runBlocking<Unit> {
        // Intake notes a look before the list to send takes it, so a hand-in cut in half would later be skipped as
        // a repeat: once started, it is finished, and the place moves with it.
        choose(picked(BANK))
        start(T0)
        lateinit var job: Job
        job = launch {
            post(posted(BANK, "Paid 12.00 to Example Shop", T0 + MINUTE, onOpen = { job.cancel() }))
        }
        job.join()
        assertTrue(job.isCancelled)
        assertEquals(listOf("Paid 12.00 to Example Shop"), waitingTexts())
        assertEquals(T0 + MINUTE, place())
    }

    @Test
    fun aCatchUpThatIsStoppedLeavesTheRestForNextTime() = runBlocking<Unit> {
        choose(picked(BANK))
        start(T0)
        lateinit var job: Job
        val showing = listOf(
            posted(BANK, "Paid 1.00 to Example Shop", T0 + MINUTE, onOpen = { job.cancel() }),
            posted(BANK, "Paid 2.00 to Example Shop", T0 + 2 * MINUTE),
            posted(BANK, "Paid 3.00 to Example Shop", T0 + 3 * MINUTE),
        )
        job = launch { connect(NOW - MINUTE, showing) }
        job.join()
        assertTrue(job.isCancelled)
        // The one being handed in went in, and the place moved past it only.
        assertEquals(listOf("Paid 1.00 to Example Shop"), waitingTexts())
        assertEquals(T0 + MINUTE, place())
        // The next time the reader connects, the rest is taken.
        assertEquals(listOf(Taken.TO_SEND, Taken.TO_SEND), connect(NOW, showing))
        assertEquals(
            listOf("Paid 1.00 to Example Shop", "Paid 2.00 to Example Shop", "Paid 3.00 to Example Shop"),
            waitingTexts(),
        )
        assertEquals(NOW, place())
    }

    @Test
    fun oneThatCannotBeReadDoesNotHoldBackTheOthers() = runBlocking<Unit> {
        choose(picked(BANK))
        start(T0)
        val showing = listOf(
            posted(BANK, "Paid 1.00 to Example Shop", T0 + MINUTE, onOpen = { throw IllegalStateException("unreadable") }),
            posted(BANK, "Paid 2.00 to Example Shop", T0 + 2 * MINUTE),
        )
        assertEquals(listOf(Taken.TO_SEND), connect(NOW, showing))
        assertEquals(listOf("Paid 2.00 to Example Shop"), waitingTexts())
    }

    @Test
    fun aHandInThatFailedForNowIsTakenWhenTheReaderComesBack() = runBlocking<Unit> {
        // The phone's key store could not be used just now: Intake wrote none of it, and the same notification, still
        // showing when the reader connects again, is taken then. What was chosen is never dropped.
        choose(picked(BANK))
        start(T0)
        val showing = listOf(posted(BANK, "Paid 12.00 to Example Shop", T0 + MINUTE))
        box.unavailable = true
        assertEquals(emptyList<Taken>(), connect(NOW - MINUTE, showing))
        box.unavailable = false
        assertEquals(listOf(Taken.TO_SEND), connect(NOW, showing))
        assertEquals(listOf("Paid 12.00 to Example Shop"), waitingTexts())
    }

    @Test
    fun aLiveHandInThatFailedForNowIsHeldAndALaterCatchUpTakesIt() = runBlocking<Unit> {
        choose(picked(BANK))
        start(T0)
        val paid = posted(BANK, "Paid 12.00 to Example Shop", T0 + MINUTE)
        postFailingForNow(paid)
        // Nothing of it was written, and the place stays below it.
        assertTrue(waiting().isEmpty())
        assertTrue(log().isEmpty())
        assertEquals(AppPosition(since = T0, held = T0 + MINUTE), stored())
        assertTrue(engine.holding())
        // The catch-up (at once when another notification goes through, otherwise by an alarm about a minute later
        // while the phone is awake) finds it still showing, and takes it.
        assertEquals(listOf(Taken.TO_SEND), catchUp(T0 + 2 * MINUTE, listOf(paid)))
        assertEquals(1, showingAsked)
        assertEquals(listOf("Paid 12.00 to Example Shop"), waitingTexts())
        assertEquals(1, wakes)
        assertEquals(AppPosition(since = T0 + 2 * MINUTE), stored())
        assertFalse(engine.holding())
    }

    @Test
    fun oneThatWentThroughAfterwardsDoesNotMoveThePlacePastTheHeldOne() = runBlocking<Unit> {
        choose(picked(BANK))
        start(T0)
        val first = posted(BANK, "Paid 12.00 to Example Shop", T0 + MINUTE)
        postFailingForNow(first)
        // The key store works again: the next one goes through, and the place moves up to the held one, not past it.
        val second = posted(BANK, "Paid 7.50 to Example Shop", T0 + 2 * MINUTE)
        assertEquals(Taken.TO_SEND, post(second))
        assertEquals(AppPosition(since = T0 + MINUTE - 1, held = T0 + MINUTE), stored())
        // So the reader that comes back still takes the held one, and the other is not taken twice.
        assertEquals(listOf(Taken.TO_SEND, Taken.NOTHING), connect(NOW, listOf(second, first)))
        assertEquals(listOf("Paid 7.50 to Example Shop", "Paid 12.00 to Example Shop"), waitingTexts())
        assertEquals(AppPosition(since = NOW), stored())
    }

    @Test
    fun aCatchUpThatGoesThroughClearsTheHold() = runBlocking<Unit> {
        choose(picked(BANK))
        start(T0)
        val first = posted(BANK, "Paid 1.00 to Example Shop", T0 + MINUTE)
        val second = posted(BANK, "Paid 2.00 to Example Shop", T0 + 2 * MINUTE)
        postFailingForNow(first)
        postFailingForNow(second)
        assertEquals(AppPosition(since = T0, held = T0 + MINUTE), stored())
        // A catch-up while the key store still cannot be used: both stay held, from the earlier one.
        box.unavailable = true
        assertEquals(emptyList<Taken>(), catchUp(T0 + 3 * MINUTE, listOf(second, first)))
        box.unavailable = false
        assertEquals(AppPosition(since = T0 + MINUTE - 1, held = T0 + MINUTE), stored())
        assertTrue(engine.holding())
        // The next one goes through: both are taken, oldest first, nothing is held, and the place is its time.
        assertEquals(listOf(Taken.TO_SEND, Taken.TO_SEND), catchUp(T0 + 4 * MINUTE, listOf(second, first)))
        assertEquals(listOf("Paid 1.00 to Example Shop", "Paid 2.00 to Example Shop"), waitingTexts())
        assertEquals(AppPosition(since = T0 + 4 * MINUTE), stored())
        assertFalse(engine.holding())
        // One held that went away before the catch-up is not waited for.
        postFailingForNow(posted(BANK, "Paid 3.00 to Example Shop", T0 + 5 * MINUTE))
        assertEquals(emptyList<Taken>(), catchUp(T0 + 6 * MINUTE, emptyList()))
        assertEquals(AppPosition(since = T0 + 6 * MINUTE), stored())
        assertFalse(engine.holding())
    }

    @Test
    fun onlyAFailureForNowHoldsThePlace() = runBlocking<Unit> {
        // Words that cannot be read: that notification is left, when it comes and when the reader comes back, and
        // nothing is held for it.
        choose(picked(BANK))
        start(T0)
        val unreadable = posted(BANK, "Paid 1.00 to Example Shop", T0 + MINUTE, onOpen = { throw IllegalStateException("unreadable") })
        val failed = runCatching { post(unreadable) }.exceptionOrNull()
        assertTrue("$failed", failed is IllegalStateException)
        assertEquals(AppPosition(since = T0), stored())
        assertFalse(engine.holding())
        assertEquals(listOf(Taken.TO_SEND), connect(NOW, listOf(unreadable, posted(BANK, "Paid 2.00 to Example Shop", T0 + 2 * MINUTE))))
        assertEquals(AppPosition(since = NOW), stored())
        assertFalse(engine.holding())
    }

    @Test
    fun aReaderThatComesBackBeforeTheSettingsOpenHoldsAllThatCameMeanwhile() = runBlocking<Unit> {
        // The phone just started, and its key store cannot be used yet: the settings, stored wrapped, do not open.
        val afterStart = engineAfterAStart(picked(BANK))
        start(T0)
        val came = posted(BANK, "Paid 12.00 to Example Shop", T0 + MINUTE)
        box.unavailable = true
        val failed = runCatching { afterStart.onConnected(NOW - MINUTE) { listOf(came) } }.exceptionOrNull()
        box.unavailable = false
        assertTrue("$failed", failed is BoxUnavailable)
        assertEquals(AppPosition(since = T0, held = T0 + 1), stored())
        assertTrue(afterStart.holding())
        // One that comes next goes through, and the place stays where it was.
        val next = posted(BANK, "Paid 7.50 to Example Shop", NOW - 30_000)
        assertEquals(Taken.TO_SEND, afterStart.onPosted(next))
        assertEquals(AppPosition(since = T0, held = T0 + 1), stored())
        // The catch-up takes what came while the reader was away.
        assertEquals(listOf(Taken.TO_SEND, Taken.NOTHING), afterStart.catchUp(NOW) { listOf(next, came) })
        assertEquals(listOf("Paid 7.50 to Example Shop", "Paid 12.00 to Example Shop"), waitingTexts())
        assertEquals(AppPosition(since = NOW), stored())
    }

    @Test
    fun aCatchUpNeverStartsReadingAndLooksOnlyWhileSomethingIsHeld() = runBlocking<Unit> {
        choose(picked(BANK))
        val paid = posted(BANK, "Paid 12.00 to Example Shop", T0 + MINUTE)
        // Reading has not started: a catch-up does not start it, as a first connect would.
        assertEquals(emptyList<Taken>(), catchUp(T0 + 2 * MINUTE, listOf(paid)))
        assertEquals(AppPosition(), stored())
        // Nothing held: nothing to look at again.
        start(T0)
        assertEquals(emptyList<Taken>(), catchUp(T0 + 2 * MINUTE, listOf(paid)))
        assertEquals(AppPosition(since = T0), stored())
        assertEquals(0, showingAsked)
        // Held, and then app notifications are turned off: the hold is forgotten with the place, and nothing is taken.
        postFailingForNow(paid)
        choose(Settings(destination = SERVER))
        assertEquals(emptyList<Taken>(), catchUp(T0 + 3 * MINUTE, listOf(paid)))
        assertEquals(AppPosition(), stored())
        assertFalse(engine.holding())
        assertEquals(0, showingAsked)
        assertTrue(waiting().isEmpty())
    }

    @Test
    fun aLookThatCannotSeeWhatIsShowingMovesNothing() = runBlocking<Unit> {
        // Android could not be asked what is showing: its call failed with a SecurityException, or it gave nothing while
        // the reader's ranking listed notifications (NotificationReader.answered). That is not taken for "nothing is
        // showing", so the held one is not let go and the place does not move past it.
        choose(picked(BANK))
        start(T0)
        val paid = posted(BANK, "Paid 12.00 to Example Shop", T0 + MINUTE)
        postFailingForNow(paid)
        val held = AppPosition(since = T0, held = T0 + MINUTE)
        val caughtUp = runCatching { engine.catchUp(T0 + 2 * MINUTE) { throw ShowingUnavailable() } }.exceptionOrNull()
        assertTrue("$caughtUp", caughtUp is ShowingUnavailable)
        assertEquals(held, stored())
        val refused = runCatching { engine.catchUp(T0 + 2 * MINUTE) { throw SecurityException("not asked") } }.exceptionOrNull()
        assertTrue("$refused", refused is SecurityException)
        assertEquals(held, stored())
        // At a connect, what came while the reader was away is not known either: all of it is held.
        val connected = runCatching { engine.onConnected(T0 + 3 * MINUTE) { throw SecurityException("not asked") } }.exceptionOrNull()
        assertTrue("$connected", connected is SecurityException)
        assertEquals(AppPosition(since = T0, held = T0 + 1), stored())
        assertTrue(engine.holding())
        // The next look that can ask takes it.
        assertEquals(listOf(Taken.TO_SEND), catchUp(T0 + 4 * MINUTE, listOf(paid)))
        assertEquals(listOf("Paid 12.00 to Example Shop"), waitingTexts())
        assertEquals(AppPosition(since = T0 + 4 * MINUTE), stored())
    }

    @Test
    fun aConnectThatCannotLookHoldsAllThatCameWhileAway() = runBlocking<Unit> {
        // Android gave nothing while the reader's ranking listed notifications: the look fails, and does not tell
        // that nothing is showing.
        choose(picked(BANK))
        start(T0)
        val came = posted(BANK, "Paid 12.00 to Example Shop", T0 + MINUTE)
        val failed = runCatching { engine.onConnected(T0 + 2 * MINUTE) { throw ShowingUnavailable() } }.exceptionOrNull()
        assertTrue("$failed", failed is ShowingUnavailable)
        assertEquals(AppPosition(since = T0, held = T0 + 1), stored())
        assertTrue(engine.holding())
        assertTrue(opened.isEmpty())
        // One that comes next goes through, and does not move the place past what came while away.
        val next = posted(BANK, "Paid 7.50 to Example Shop", T0 + 3 * MINUTE)
        assertEquals(Taken.TO_SEND, post(next))
        assertEquals(AppPosition(since = T0, held = T0 + 1), stored())
        // The catch-up takes what came while away, and the other one is not taken twice.
        assertEquals(listOf(Taken.TO_SEND, Taken.NOTHING), catchUp(T0 + 4 * MINUTE, listOf(next, came)))
        assertEquals(listOf("Paid 7.50 to Example Shop", "Paid 12.00 to Example Shop"), waitingTexts())
        assertEquals(AppPosition(since = T0 + 4 * MINUTE), stored())
        assertFalse(engine.holding())
    }

    @Test
    fun aFirstConnectBeforeTheSettingsOpenStartsReadingAndHoldsWhatComes() = runBlocking<Unit> {
        // Reading app notifications never started, and the phone's key store cannot be used yet.
        val afterStart = engineAfterAStart(picked(BANK))
        val before = posted(BANK, "Paid 1.00 to Example Shop", T0 - MINUTE)
        box.unavailable = true
        val failed = runCatching { afterStart.onConnected(T0) { listOf(before) } }.exceptionOrNull()
        assertTrue("$failed", failed is BoxUnavailable)
        // Reading starts now, and what comes from now on is held.
        assertEquals(AppPosition(since = T0, held = T0 + 1), stored())
        assertTrue(afterStart.holding())
        // One that comes meanwhile cannot be handed in either: it stays held.
        val came = posted(BANK, "Paid 12.00 to Example Shop", T0 + MINUTE)
        val alsoFailed = runCatching { afterStart.onPosted(came) }.exceptionOrNull()
        assertTrue("$alsoFailed", alsoFailed is BoxUnavailable)
        assertEquals(AppPosition(since = T0, held = T0 + 1), stored())
        box.unavailable = false
        // The key store works again: the catch-up takes what came after the start, never what was showing before it.
        assertEquals(listOf(Taken.TO_SEND), afterStart.catchUp(T0 + 2 * MINUTE) { listOf(came, before) })
        assertEquals(listOf(BANK), opened)
        assertEquals(listOf("Paid 12.00 to Example Shop"), waitingTexts())
        assertEquals(AppPosition(since = T0 + 2 * MINUTE), stored())
        assertFalse(afterStart.holding())
    }

    @Test
    fun aFirstConnectBeforeTheSettingsOpenTakesNothingWhenAppNotificationsAreOff() = runBlocking<Unit> {
        val afterStart = engineAfterAStart(Settings(destination = SERVER))
        val came = posted(BANK, "Paid 12.00 to Example Shop", T0 + MINUTE)
        box.unavailable = true
        assertTrue(runCatching { afterStart.onConnected(T0) { listOf(came) } }.exceptionOrNull() is BoxUnavailable)
        assertTrue(runCatching { afterStart.onPosted(came) }.exceptionOrNull() is BoxUnavailable)
        assertEquals(AppPosition(since = T0, held = T0 + 1), stored())
        box.unavailable = false
        // The settings open, and say app notifications are not read: the place is forgotten, and nothing is asked for.
        assertEquals(emptyList<Taken>(), afterStart.catchUp(T0 + 2 * MINUTE) { showingAsked++; listOf(came) })
        assertEquals(0, showingAsked)
        assertEquals(AppPosition(), stored())
        assertFalse(afterStart.holding())
        assertTrue(opened.isEmpty())
        assertTrue(waiting().isEmpty())
        assertTrue(log().isEmpty())
    }

    @Test
    fun aNotificationBeforeTheSettingsOpenStartsReadingJustBeforeIt() = runBlocking<Unit> {
        // No connect yet, and reading never started: whether app notifications are read is not known.
        val afterStart = engineAfterAStart(picked(BANK))
        val came = posted(BANK, "Paid 12.00 to Example Shop", T0 + MINUTE)
        box.unavailable = true
        assertTrue(runCatching { afterStart.onPosted(came) }.exceptionOrNull() is BoxUnavailable)
        box.unavailable = false
        assertEquals(AppPosition(since = T0 + MINUTE - 1, held = T0 + MINUTE), stored())
        assertTrue(afterStart.holding())
        // The catch-up takes it, and nothing that was showing before it.
        val before = posted(BANK, "Paid 1.00 to Example Shop", T0)
        assertEquals(listOf(Taken.TO_SEND), afterStart.catchUp(T0 + 2 * MINUTE) { listOf(before, came) })
        assertEquals(listOf("Paid 12.00 to Example Shop"), waitingTexts())
        assertEquals(AppPosition(since = T0 + 2 * MINUTE), stored())
    }

    @Test
    fun aPlaceForgottenMeanwhileStaysForgottenWhenAHandInFailsForNow() = runBlocking<Unit> {
        // The settings say app notifications are read, and the hand-in begins. Before it is written, the person turns
        // them off (the reader follows the settings), and then the key store fails: the place is not started again.
        choose(picked(BANK))
        start(T0)
        val paid = posted(BANK, "Paid 12.00 to Example Shop", T0 + MINUTE, onOpen = {
            runBlocking {
                choose(Settings(destination = SERVER))
                engine.reading(false, T0 + MINUTE)
            }
            box.unavailable = true
        })
        try {
            assertTrue(runCatching { post(paid) }.exceptionOrNull() is BoxUnavailable)
        } finally {
            box.unavailable = false
        }
        assertEquals(AppPosition(), stored())
        assertFalse(engine.holding())
    }

    @Test
    fun aNotificationThatGoesThroughWhileOneIsHeldBringsTheCatchUpAtOnce() = runBlocking<Unit> {
        // What the reader does after each hand-in (CatchUps), with the engine's answers.
        var queued = 0
        val catchUps = CatchUps(app) { queued++ }
        choose(picked(BANK))
        start(T0)
        val first = posted(BANK, "Paid 12.00 to Example Shop", T0 + MINUTE)
        postFailingForNow(first)
        catchUps.after(engine.holding(), posted = null)
        // Held: an alarm brings the catch-up about a minute later, not at once.
        assertEquals(0, queued)
        assertEquals(1, catchUpAlarms().size)
        // The key store works again: the next one goes through, and the catch-up comes at once.
        val second = posted(BANK, "Paid 7.50 to Example Shop", T0 + 2 * MINUTE)
        val taken = post(second)
        assertEquals(Taken.TO_SEND, taken)
        catchUps.after(engine.holding(), posted = taken)
        assertEquals(1, queued)
        catchUps.started()
        assertEquals(listOf(Taken.TO_SEND, Taken.NOTHING), catchUp(T0 + 2 * MINUTE, listOf(first, second)))
        assertEquals(listOf("Paid 7.50 to Example Shop", "Paid 12.00 to Example Shop"), waitingTexts())
        // Nothing is held any more: the alarm is cancelled.
        catchUps.after(engine.holding(), posted = null)
        assertFalse(engine.holding())
        assertTrue(catchUpAlarms().isEmpty())
        assertEquals(1, queued)
    }

    @Test
    fun theLogAndThePlaceHoldNoAppsOrWords() = runBlocking<Unit> {
        choose(picked(BANK, keep = true))
        connect(T0, emptyList())
        post(posted(GAME, "Your energy is full", T0 + 500))
        connect(NOW, listOf(posted(BANK, "Paid 73.00 to Example Shop", T0 + 1_000)))
        val failing = posted(BANK, "Your code is 123456", NOW + 30_000, onOpen = { throw IllegalStateException("Your code is 123456") })
        connect(NOW + MINUTE, listOf(failing))

        val lines = ShadowLog.getLogs().filter { it.tag?.startsWith("PickyRelay.") == true }.map { it.msg.orEmpty() }
        assertTrue(lines.isNotEmpty())
        val placeFile = File(tmp.root, POSITION).readText()
        for (secret in listOf("com.example", "Example", "energy", "73.00", "123456")) {
            for (line in lines) assertFalse(line, secret in line)
            assertFalse(placeFile, secret in placeFile)
        }
    }

    // ── the words ──

    @Test
    fun theFullestTextIsTakenInItsOrder() {
        // The expanded text, then the lines of an inbox, then the newest message, then the text shown. Android's
        // builder makes one style at a time; an app can put more in, and each is taken only when the ones before it
        // are missing.
        val n = notification {
            setContentTitle("Example Friend")
            setStyle(
                Notification.MessagingStyle(me)
                    .addMessage("See you at six", T0, friend)
                    .addMessage("Are you coming?", T0 + MINUTE, friend),
            )
        }
        val extras = n.extras
        extras.putCharSequence(Notification.EXTRA_TEXT, "2 new messages")
        extras.putCharSequence(Notification.EXTRA_BIG_TEXT, "Are you coming? The table is booked for six.")
        extras.putCharSequenceArray(Notification.EXTRA_TEXT_LINES, arrayOf<CharSequence>("See you at six", "Are you coming?"))
        assertEquals("Are you coming? The table is booked for six.", NotificationWords.open(app, n).text)
        extras.remove(Notification.EXTRA_BIG_TEXT)
        assertEquals("See you at six\nAre you coming?", NotificationWords.open(app, n).text)
        extras.remove(Notification.EXTRA_TEXT_LINES)
        assertEquals("Are you coming?", NotificationWords.open(app, n).text)
        extras.remove(Notification.EXTRA_MESSAGES)
        assertEquals("2 new messages", NotificationWords.open(app, n).text)
    }

    @Test
    fun anInboxGivesEachOfItsLines() {
        val o = NotificationWords.open(
            app,
            notification {
                setContentTitle("Example Bank")
                setContentText("2 new payments")
                setStyle(Notification.InboxStyle().addLine("Paid 12.00 to Example Shop").addLine("Paid 7.50 to Example Cafe"))
            },
        )
        assertEquals("Example Bank", o.title)
        assertEquals("Paid 12.00 to Example Shop\nPaid 7.50 to Example Cafe", o.text)
        assertFalse(o.redacted)
    }

    @Test
    fun aConversationGivesTheNewestMessageSomeoneElseSent() {
        val n = notification {
            setStyle(
                Notification.MessagingStyle(me)
                    .addMessage("See you at six", T0, friend)
                    .addMessage("Are you coming?", T0 + MINUTE, friend)
                    .addMessage("Yes, on my way", T0 + 2 * MINUTE, null as Person?),
            )
        }
        // An app may show only a count as its text: the message is what the conversation is about, and the person's
        // own reply is not.
        n.extras.putCharSequence(Notification.EXTRA_TEXT, "3 new messages")
        assertEquals("Are you coming?", NotificationWords.open(app, n).text)
        // Only the person's own replies: the newest of them.
        val own = notification {
            setStyle(
                Notification.MessagingStyle(me)
                    .addMessage("On my way", T0, null as Person?)
                    .addMessage("Almost there", T0 + MINUTE, null as Person?),
            )
        }
        assertEquals("Almost there", NotificationWords.open(app, own).text)
    }

    @Test
    fun aPlainNotificationGivesItsTitleAndText() {
        val o = NotificationWords.open(app, notification { setContentTitle("Example Game"); setContentText("Your energy is full") })
        assertEquals("Example Game", o.title)
        assertEquals("Your energy is full", o.text)
        assertFalse(o.redacted)
    }

    @Test
    fun blankPartsAreSkipped() {
        val o = NotificationWords.open(
            app,
            notification {
                setContentTitle("  ")
                setContentText("Paid 73.00 to Example Shop")
                setStyle(Notification.BigTextStyle().setBigContentTitle("Example Bank").bigText(" \n "))
            },
        )
        assertEquals("Example Bank", o.title)
        assertEquals("Paid 73.00 to Example Shop", o.text)
    }

    @Test
    fun aNotificationWithoutWordsIsStillHandedIn() = runBlocking<Unit> {
        val none = NotificationWords.open(app, null)
        assertNull(none.title)
        assertNull(none.text)
        assertFalse(none.redacted)
        val empty = notification { }
        val o = NotificationWords.open(app, empty)
        assertNull(o.title)
        assertNull(o.text)
        assertFalse(o.redacted)
        // A chosen app's notification without words still goes: what it means is for the server to decide.
        choose(picked(BANK))
        assertEquals(Taken.TO_SEND, post(postedFrom(BANK, empty, T0)))
        val raw = waiting().single()
        assertNull(raw.title)
        assertNull(raw.text)
    }

    @Test
    fun theFullestTextIsWhatIsSent() = runBlocking<Unit> {
        choose(picked(BANK))
        val n = notification {
            setContentTitle("Example Bank")
            setContentText("Paid 73.00 to Example...")
            setStyle(Notification.BigTextStyle().bigText("Paid 73.00 to Example Shop. Balance 1,000.00"))
        }
        assertEquals(Taken.TO_SEND, post(postedFrom(BANK, n, T0)))
        val raw = waiting().single()
        assertEquals("Example Bank", raw.title)
        assertEquals("Paid 73.00 to Example Shop. Balance 1,000.00", raw.text)
        assertFalse(raw.redacted)
    }

    @Test
    fun ongoingMeansItCannotBeSwipedAway() {
        assertTrue(NotificationWords.ongoing(notification { setOngoing(true) }))
        assertTrue(NotificationWords.ongoing(notification { }.apply { flags = flags or Notification.FLAG_NO_CLEAR }))
        assertFalse(NotificationWords.ongoing(notification { setContentText("Your energy is full") }))
        assertFalse(NotificationWords.ongoing(null))
    }

    // ── the reader's own steps ──

    @Test
    fun theReaderPassesOverItsOwnNotificationsAndGroupSummaries() {
        // Not created, so its queue is never worked and nothing reaches the app's parts. Each notification the reader
        // does not pass over takes a wake lock for its turn in the queue; one it passes over takes none.
        val controller = Robolectric.buildService(NotificationReader::class.java)
        val reader = controller.get()
        reader.onNotificationPosted(null)
        reader.onNotificationPosted(statusBar(app.packageName, notification { setContentTitle("Sent to your server") }))
        reader.onNotificationPosted(
            statusBar(CHAT, notification { setContentTitle("Example Friend"); setGroup("chats"); setGroupSummary(true) }),
        )
        assertNull(ShadowPowerManager.getLatestWakeLock())

        reader.onNotificationPosted(
            statusBar(CHAT, notification { setContentTitle("Example Friend"); setContentText("See you at six"); setGroup("chats") }, id = 2),
        )
        val lock = ShadowPowerManager.getLatestWakeLock()
        assertNotNull(lock)
        assertTrue(lock.isHeld)
        assertEquals("pickyrelay:notification", shadowOf(lock).tag)
        // Work that never ran lets go of its lock when the reader goes away.
        controller.destroy()
        assertFalse(lock.isHeld)
    }

    @Test
    fun aTimeAndroidCouldNotHaveGivenCountsAsNow() {
        val reader = Robolectric.buildService(NotificationReader::class.java).get()
        val n = notification { setContentTitle("Example Bank"); setContentText("Paid 73.00 to Example Shop") }
        // A phone whose clock was set back after the notification came: its time is later than now.
        assertEquals(NOW, reader.posted(statusBar(BANK, n, postTime = NOW + HOUR), NOW).postedAt)
        assertEquals(NOW, reader.posted(statusBar(BANK, n, postTime = 0), NOW).postedAt)
        assertEquals(NOW - MINUTE, reader.posted(statusBar(BANK, n, postTime = NOW - MINUTE), NOW).postedAt)
    }

    @Test
    fun theReaderHandsOnWhoAndHowAndReadsTheWordsOnlyWhenAsked() {
        val reader = Robolectric.buildService(NotificationReader::class.java).get()
        val n = notification {
            setContentTitle("Example Player")
            setContentText("Song 1")
            setOngoing(true)
            setCategory(Notification.CATEGORY_TRANSPORT)
        }
        val sbn = statusBar(MUSIC, n, id = 7, postTime = NOW - MINUTE)
        val p = reader.posted(sbn, NOW)
        assertEquals(MUSIC, p.pkg)
        assertEquals(sbn.key, p.key)
        assertEquals(NOW - MINUTE, p.postedAt)
        assertTrue(p.ongoing)
        assertEquals(Notification.CATEGORY_TRANSPORT, p.category)
        val o = p.open()
        assertEquals("Example Player", o.title)
        assertEquals("Song 1", o.text)
    }

    @Test
    fun theReaderTellsWhenEachAlertWasShown() {
        // Two alerts with the same words under one key are told apart by their own time (Opened.shownAt): the
        // notification's time, or the newest message's in a conversation. Without it the second is taken for the
        // first one shown again.
        val reader = Robolectric.buildService(NotificationReader::class.java).get()
        val parcel = notification { setContentTitle("Example Shop"); setContentText("Your parcel has arrived"); setWhen(T0) }
        assertEquals(T0, reader.posted(statusBar(SHOP, parcel, postTime = T0 + 1_000), NOW).open().shownAt)
        val chat = notification {
            setWhen(T0)
            setStyle(
                Notification.MessagingStyle(me)
                    .addMessage("See you at six", T0 + MINUTE, friend)
                    .addMessage("Are you coming?", T0 + 2 * MINUTE, friend),
            )
        }
        assertEquals(T0 + 2 * MINUTE, reader.posted(statusBar(CHAT, chat, postTime = T0 + 2 * MINUTE), NOW).open().shownAt)
    }

    @Test
    fun thePersonsOwnReplyDoesNotMakeTheMessageItAnswersLookNew() = runBlocking<Unit> {
        // The person answers from the notification, and the app shows the conversation again with the answer in it.
        // It is still about the same message, which keeps its time: it is not a new alert.
        choose(picked(CHAT))
        val asked = notification {
            setWhen(T0 + MINUTE)
            setStyle(Notification.MessagingStyle(me).addMessage("Are you coming?", T0 + MINUTE, friend))
        }
        val answered = notification {
            setWhen(T0 + 2 * MINUTE)
            setStyle(
                Notification.MessagingStyle(me)
                    .addMessage("Are you coming?", T0 + MINUTE, friend)
                    .addMessage("Yes, on my way", T0 + 2 * MINUTE, null as Person?),
            )
        }
        assertEquals(T0 + MINUTE, NotificationWords.open(app, answered).shownAt)
        assertEquals(Taken.TO_SEND, post(postedFrom(CHAT, asked, T0 + MINUTE, key = "chat|1")))
        assertEquals(Taken.NOTHING, post(postedFrom(CHAT, answered, T0 + 2 * MINUTE, key = "chat|1")))
        assertEquals(listOf("Are you coming?"), waitingTexts())
        assertEquals(1, wakes)
    }

    // ── the Play edition's texting app ──

    @Test
    fun theTextingAppAndroidNamesIsLeftAloneAndNoOther() {
        ShadowTelephony.ShadowSms.setDefaultSmsPackage(TEXTING)
        // Other apps that can text are read as any app, once Android has named the texting app.
        canSendTexts(TEXTING, OTHER_TEXTING)
        val texting = TextingApp(app) { elapsed }
        assertTrue(texting.leftOut(TEXTING, null))
        assertTrue(texting.leftOut(TEXTING, Notification.CATEGORY_MESSAGE))
        assertFalse(texting.leftOut(OTHER_TEXTING, Notification.CATEGORY_MESSAGE))
        assertFalse(texting.leftOut(CHAT, Notification.CATEGORY_MESSAGE))
        assertTrue(textingWarnings().isEmpty())
    }

    @Test
    fun whenAndroidDoesNotSayEveryAppThatCanTextIsLeftAlone() {
        // A phone that can text, but Android names no texting app to this one: fail closed.
        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_TELEPHONY, true)
        canSendTexts(TEXTING, OTHER_TEXTING)
        val texting = TextingApp(app) { elapsed }
        assertTrue(texting.leftOut(TEXTING, null))
        assertTrue(texting.leftOut(OTHER_TEXTING, null))
        assertFalse(texting.leftOut(CHAT, Notification.CATEGORY_MESSAGE))
        elapsed += 10_000
        assertTrue(texting.leftOut(TEXTING, null))
        // Said once, as a count: never which apps.
        val warning = textingWarnings().single()
        assertFalse(warning, warning.contains("com.example"))
    }

    @Test
    fun whenNoAppThatCanTextIsSeenEveryMessageIsLeftAlone() {
        // The phone can text (it has the texting role, if no phone line), yet no texting app can be seen.
        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_TELEPHONY, false)
        shadowOf(app.getSystemService(RoleManager::class.java)).addAvailableRole(RoleManager.ROLE_SMS)
        val texting = TextingApp(app) { elapsed }
        assertTrue(texting.leftOut(CHAT, Notification.CATEGORY_MESSAGE))
        assertFalse(texting.leftOut(CHAT, null))
        assertFalse(texting.leftOut(GAME, Notification.CATEGORY_PROMO))
        assertEquals(1, textingWarnings().size)
    }

    @Test
    fun aPhoneThatCannotTextLeavesNothingAlone() {
        // No phone line and no texting role, as on a tablet: there is no texting app to leave alone.
        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_TELEPHONY, false)
        val texting = TextingApp(app) { elapsed }
        assertFalse(texting.leftOut(CHAT, Notification.CATEGORY_MESSAGE))
        assertFalse(texting.leftOut(TEXTING, Notification.CATEGORY_MESSAGE))
        assertTrue(textingWarnings().isEmpty())
    }

    @Test
    fun anAnswerIsUsedAgainForAMomentOnly() {
        ShadowTelephony.ShadowSms.setDefaultSmsPackage(TEXTING)
        val texting = TextingApp(app) { elapsed }
        assertTrue(texting.leftOut(TEXTING, null))
        // Another texting app chosen in the phone's settings counts from the first notification after the moment.
        ShadowTelephony.ShadowSms.setDefaultSmsPackage(OTHER_TEXTING)
        elapsed += 1_999
        assertTrue(texting.leftOut(TEXTING, null))
        elapsed += 1
        assertFalse(texting.leftOut(TEXTING, null))
        assertTrue(texting.leftOut(OTHER_TEXTING, null))
        // A clock that went back is not trusted to say the answer is fresh.
        ShadowTelephony.ShadowSms.setDefaultSmsPackage(TEXTING)
        elapsed -= 5_000
        assertTrue(texting.leftOut(TEXTING, null))
    }

    // ── helpers ──

    private suspend fun choose(s: Settings) {
        settings.update { s }
    }

    private suspend fun start(at: Long) {
        engine.reading(true, at)
    }

    private suspend fun post(n: Posted): Taken = engine.onPosted(n)

    private suspend fun connect(at: Long, showing: List<Posted>): List<Taken> =
        engine.onConnected(at) {
            showingAsked++
            showing
        }

    private suspend fun catchUp(at: Long, showing: List<Posted>): List<Taken> =
        engine.catchUp(at) {
            showingAsked++
            showing
        }

    /**
     * An engine as the reader makes it just after the phone started: the settings ([s]) are stored wrapped and not read
     * yet, so they open only while the phone's key store can be used. It shares the place file and the database.
     */
    private suspend fun engineAfterAStart(s: Settings): NotificationEngine {
        val file = File(tmp.root, "wrapped-settings.json")
        JsonFile(file, Settings.serializer(), box) { Settings() }.update { s }
        val wrapped = JsonFile(file, Settings.serializer(), box) { Settings() }
        val intake = Intake(db, wrapped, box, wake = { wakes++ }, clock = { now }, zone = { ZoneOffset.UTC }, newId = { "E" + events++ })
        return NotificationEngine(intake, position, clock = { now })
    }

    /** The reader's catch-up alarms that are booked ([CatchUpAlarm]). */
    private fun catchUpAlarms() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
        .filter { shadowOf(it.operation).savedIntent.action == CatchUpAlarm.ACTION }

    /** Hands [n] in while the phone's key store cannot be used just now: it fails for now, and nothing is written. */
    private suspend fun postFailingForNow(n: Posted) {
        box.unavailable = true
        try {
            post(n)
            fail("handed in while the key store could not be used")
        } catch (e: BoxUnavailable) {
            // As the reader would get it.
        } finally {
            box.unavailable = false
        }
    }

    /** Where reading got to, as the place file on the disk says. */
    private suspend fun place(): Long = stored().since

    /** The whole place file on the disk: where reading got to, and what is held. */
    private suspend fun stored(): AppPosition =
        JsonFile(File(tmp.root, POSITION), AppPosition.serializer()) { AppPosition() }.read()

    /** What waits to be sent, its turn come or not, oldest first. */
    private fun waiting(): List<Raw> = db.due(Long.MAX_VALUE, 100).map { raw(it.body) }

    private fun waitingTexts(): List<String?> = waiting().map { it.text }

    /** What the sender would send at [at], oldest first. */
    private fun dueTexts(at: Long): List<String?> = db.due(at, 100).map { raw(it.body).text }

    private fun raw(body: String): Raw = Json.decodeFromString(Event.serializer(), box.unwrapString(body)!!).raw!!

    /** The log, oldest first. */
    private fun log(): List<LogRow> = db.recentLog(100).sortedBy { it.id }

    private fun kept(pkg: String): List<KeptRow> = db.keptOf(pkg, 100)

    private fun keptWords(row: KeptRow): KeptWords =
        StoreJson.decodeFromString(KeptWords.serializer(), box.unwrapString(row.box)!!)

    /** A notification as the engine gets it, with made-up words. Reading them is noted in [opened]. */
    private fun posted(
        pkg: String,
        text: String?,
        at: Long,
        key: String? = "$pkg|${keys++}",
        ongoing: Boolean = false,
        category: String? = null,
        title: String? = TITLES[pkg],
        shownAt: Long? = null,
        onOpen: () -> Unit = {},
    ) = Posted(pkg, key, at, ongoing, category) {
        onOpen()
        opened += pkg
        Opened(title, text, redacted = false, shownAt = shownAt)
    }

    /** A notification made by Android's own builder, as the reader hands it to the engine. */
    private fun postedFrom(pkg: String, n: Notification, at: Long, key: String = "$pkg|${keys++}") =
        Posted(pkg, key, at, NotificationWords.ongoing(n), n.category) {
            opened += pkg
            NotificationWords.open(app, n)
        }

    private fun notification(build: Notification.Builder.() -> Unit): Notification =
        Notification.Builder(app, CHANNEL).apply(build).build()

    @Suppress("DEPRECATION")
    private fun statusBar(pkg: String, n: Notification, id: Int = 1, postTime: Long = T0) =
        StatusBarNotification(pkg, pkg, id, null, UID, 0, 0, n, Process.myUserHandle(), postTime)

    /** Apps that can send a text, as the Play edition may see them (SENDTO with smsto). */
    private fun canSendTexts(vararg apps: String) {
        val send = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", "", null))
        val found = apps.map { pkg ->
            ResolveInfo().apply {
                activityInfo = ActivityInfo().apply {
                    packageName = pkg
                    name = "$pkg.Compose"
                }
            }
        }
        shadowOf(app.packageManager).addResolveInfoForIntent(send, found)
    }

    private fun textingWarnings(): List<String> = ShadowLog.getLogsForTag("PickyRelay.TextingApp").map { it.msg }

    private companion object {
        const val NOW = 1_797_639_247_000L
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
        const val T0 = NOW - 10 * MINUTE
        const val CHANNEL = "alerts"
        const val POSITION = "app-read.json"
        const val UID = 10_001

        const val BANK = "com.example.bank"
        const val CHAT = "com.example.chat"
        const val GAME = "com.example.game"
        const val MUSIC = "com.example.music"
        const val SHOP = "com.example.shop"
        const val TEXTING = "com.example.messages"
        const val OTHER_TEXTING = "com.example.sms"

        val TITLES = mapOf(
            BANK to "Example Bank",
            CHAT to "Example Friend",
            GAME to "Example Game",
            MUSIC to "Example Player",
            SHOP to "Example Shop",
        )
        val SERVER = Destination("https://example.com/hook")

        fun picked(vararg apps: String, server: Destination? = SERVER, keep: Boolean = false) =
            Settings(apps = Reading(Mode.PICKED, picked = apps.toSet()), keep = Keeping(on = keep), destination = server)
    }
}
