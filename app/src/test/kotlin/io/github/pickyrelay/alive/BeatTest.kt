package io.github.pickyrelay.alive

import android.app.AlarmManager
import android.app.Application
import android.content.Intent
import android.os.SystemClock
import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.relay.Destination
import io.github.pickyrelay.relay.Keeping
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.Reading
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.relay.Via
import io.github.pickyrelay.security.PlainSecretBox
import io.github.pickyrelay.store.LogResult
import io.github.pickyrelay.store.LogRow
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowPowerManager
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

/**
 * The local wake-up while alerts wait: arming it again never pushes it back, it is an inexact alarm (no exact-alarm
 * permission), and it is not set while nothing could be sent (sending paused, or no server). Also the alarm that brings
 * the notification reader's catch-up ([CatchUpAlarm]), which the same receiver hands to the reader.
 */
@RunWith(RobolectricTestRunner::class)
class BeatTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val five = 5L * 60 * 1000
    private val server = Destination("https://example.com/hook")

    /** On the clock the wake-up uses, which counts from the phone's start: three days after a start. */
    private val now = 3L * 24 * 60 * 60 * 1000

    /**
     * Relay is made once per process, but each test has its own app and folders: one left by an earlier test would
     * bring that test's settings and send list. Each test starts with its own, with a box that works without the
     * Android Keystore, and ends without one.
     */
    @Before
    fun setUp() {
        Relay.forTests(app, PlainSecretBox())
    }

    @After
    fun tearDown() = Relay.forgetForTests()

    // ── the time of the next wake-up ──

    @Test
    fun theIntervalIsFiveMinutes() = assertEquals(five, Beat.INTERVAL_MS)

    @Test
    fun aTimeAlreadySetIsKept() {
        assertEquals("set for two minutes from now: it stays (arming again does not push it back)", now + 120_000, Beat.nextDue(now + 120_000, now))
        assertEquals("exactly one interval away: it stays", now + five, Beat.nextDue(now + five, now))
    }

    @Test
    fun aMissingPastOrTooFarTimeStartsOver() {
        assertEquals("nothing saved yet", now + five, Beat.nextDue(0, now))
        assertEquals("already past", now + five, Beat.nextDue(now - 1, now))
        assertEquals("due right now", now + five, Beat.nextDue(now, now))
        assertEquals("too far away: saved before the phone started again", now + five, Beat.nextDue(now + five + 1, now))
    }

    @Test
    fun anotherIntervalFollowsTheSameRule() {
        assertEquals(31_000L, Beat.nextDue(31_000, 1_000, interval = 60_000))
        assertEquals(61_000L, Beat.nextDue(61_000, 1_000, interval = 60_000))
        assertEquals(61_000L, Beat.nextDue(61_001, 1_000, interval = 60_000))
        assertEquals(61_000L, Beat.nextDue(1_000, 1_000, interval = 60_000))
    }

    @Test
    fun somethingCanBeSentOnlyWithAServerWhileNotPaused() {
        assertFalse("no server yet", Beat.canSend(Settings()))
        assertFalse("paused", Beat.canSend(Settings(destination = server, paused = true)))
        assertFalse("paused, and no server", Beat.canSend(Settings(paused = true)))
        assertTrue(Beat.canSend(Settings(destination = server)))
        assertTrue(Beat.canSend(Settings(texts = Reading(Mode.ALL), apps = Reading(Mode.ALL), destination = server)))
    }

    // ── the alarm ──

    @Test
    fun theWakeUpIsAnInexactAlarmThatMayGoOffWhileThePhoneSleeps() {
        Beat.ensure(app)
        val alarm = alarm()
        assertEquals("on the clock that counts from the phone's start, waking the phone", AlarmManager.ELAPSED_REALTIME_WAKEUP, alarm.type)
        assertEquals(SystemClock.elapsedRealtime() + Beat.INTERVAL_MS, alarm.triggerAtTime)
        assertTrue("allowed while the phone is idle", alarm.allowWhileIdle)
        assertEquals("inexact: Android may move it, so no exact-alarm permission", ShadowAlarmManager.WINDOW_HEURISTIC, alarm.windowLengthMs)
        assertEquals("not repeating: each one is set again", 0L, alarm.interval)
        val pending = shadowOf(alarm.operation)
        assertTrue(pending.isBroadcast)
        assertTrue(pending.isImmutable)
        assertEquals(Beat.ACTION, pending.savedIntent.action)
        assertEquals("only this app's receiver", BeatReceiver::class.java.name, pending.savedIntent.component?.className)
    }

    @Test
    fun armingAgainNeverPushesTheWakeUpBack() {
        Beat.ensure(app)
        val due = alarm().triggerAtTime
        repeat(4) {
            ShadowSystemClock.advanceBy(Duration.ofMinutes(1))
            Beat.ensure(app) // a new alert, or a round of sending that left something waiting
            assertEquals(due, alarm().triggerAtTime)
        }
        // Its time came without it going off (Android may hold an inexact alarm back): the next one counts from now.
        ShadowSystemClock.advanceBy(Duration.ofMinutes(1))
        Beat.ensure(app)
        assertEquals(SystemClock.elapsedRealtime() + Beat.INTERVAL_MS, alarm().triggerAtTime)
    }

    @Test
    fun rightAfterAWakeUpTheNextOneIsAWholeIntervalAhead() {
        Beat.ensure(app)
        ShadowSystemClock.advanceBy(Duration.ofMillis(Beat.INTERVAL_MS))
        Beat.rearm(app) // the first thing the receiver does when the alarm goes off
        val next = SystemClock.elapsedRealtime() + Beat.INTERVAL_MS
        assertEquals(next, alarm().triggerAtTime)
        ShadowSystemClock.advanceBy(Duration.ofMinutes(1))
        Beat.ensure(app)
        assertEquals("a new alert keeps it", next, alarm().triggerAtTime)
    }

    @Test
    fun cancellingClearsTheAlarmAndItsTime() {
        Beat.cancel(app) // none set: nothing happens
        assertTrue(alarms().isEmpty())
        Beat.ensure(app)
        ShadowSystemClock.advanceBy(Duration.ofMinutes(2))
        Beat.cancel(app)
        assertTrue(alarms().isEmpty())
        // The time of the one cleared is forgotten too: the next one counts from when it is set.
        Beat.ensure(app)
        assertEquals(SystemClock.elapsedRealtime() + Beat.INTERVAL_MS, alarm().triggerAtTime)
    }

    @Test
    fun theReceiverAnswersOnlyItsOwnAction() {
        andWait { BeatReceiver().onReceive(app, Intent("com.example.action.OTHER")) }
        assertTrue(alarms().isEmpty())
    }

    // ── only while something can be sent ──

    @Test
    fun armSetsTheWakeUpWhileSomethingCanBeSent() {
        choose(Settings(apps = Reading(Mode.ALL), destination = server))
        armAndWait()
        val due = alarm().triggerAtTime
        assertEquals(SystemClock.elapsedRealtime() + Beat.INTERVAL_MS, due)
        ShadowSystemClock.advanceBy(Duration.ofMinutes(2))
        armAndWait()
        assertEquals("a second alert does not push it back", due, alarm().triggerAtTime)
    }

    @Test
    fun noWakeUpWhileSendingIsPaused() {
        val paused = Settings(apps = Reading(Mode.ALL), destination = server, paused = true)
        choose(paused)
        armAndWait() // a new alert while paused
        assertTrue(alarms().isEmpty())
        Beat.ensure(app) // one set before the pause
        armAndWait()
        assertTrue("cleared, not left to go off", alarms().isEmpty())

        // Sending again: the next alert, or a round that leaves something waiting, sets it a whole interval ahead.
        ShadowSystemClock.advanceBy(Duration.ofMinutes(1))
        choose(paused.copy(paused = false))
        armAndWait()
        assertEquals(SystemClock.elapsedRealtime() + Beat.INTERVAL_MS, alarm().triggerAtTime)
    }

    @Test
    fun noWakeUpWithoutAServer() {
        choose(Settings(apps = Reading(Mode.ALL), keep = Keeping(on = true)))
        Beat.ensure(app)
        armAndWait()
        assertTrue("kept on the phone: there is nothing to send it to", alarms().isEmpty())
    }

    @Test
    fun aWakeUpHelpsOnlyWhileSomethingWaitsThatCanBeSent() {
        val relay = Relay.get(app)
        val sending = Settings(apps = Reading(Mode.ALL), destination = server)
        choose(sending)
        assertFalse("nothing waits", needed())
        relay.db.addWaiting(LogRow(at = 1_000, via = Via.APP.name, label = "com.example.bank", result = LogResult.WAITING), "E1", "p:AQ==", 1_000)
        assertTrue(needed())
        choose(sending.copy(paused = true))
        assertFalse("paused", needed())
        choose(sending.copy(destination = null))
        assertFalse("no server", needed())
        assertEquals("what waits stays on the list", 1, relay.db.waiting().first)
    }

    // ── the notification reader's catch-up ──

    @Test
    fun theCatchUpIsAnInexactAlarmOfItsOwnThatMayGoOffWhileThePhoneSleeps() {
        CatchUpAlarm.book(app)
        val alarm = alarm()
        assertEquals("on the clock that counts from the phone's start, waking the phone", AlarmManager.ELAPSED_REALTIME_WAKEUP, alarm.type)
        assertEquals("about a minute", SystemClock.elapsedRealtime() + 60_000, alarm.triggerAtTime)
        assertTrue("allowed while the phone is idle", alarm.allowWhileIdle)
        assertEquals("inexact: no exact-alarm permission", ShadowAlarmManager.WINDOW_HEURISTIC, alarm.windowLengthMs)
        assertEquals("not repeating", 0L, alarm.interval)
        val pending = shadowOf(alarm.operation)
        assertTrue(pending.isBroadcast)
        assertTrue(pending.isImmutable)
        assertEquals(CatchUpAlarm.ACTION, pending.savedIntent.action)
        assertEquals("only this app's receiver", BeatReceiver::class.java.name, pending.savedIntent.component?.className)
    }

    @Test
    fun bookingTheCatchUpAgainNeverPushesItBack() {
        CatchUpAlarm.cancel(app) // none booked: nothing happens
        assertTrue(alarms().isEmpty())
        CatchUpAlarm.book(app)
        val due = alarm().triggerAtTime
        ShadowSystemClock.advanceBy(Duration.ofSeconds(30))
        CatchUpAlarm.book(app) // another hand-in failed for now
        assertEquals(due, alarm().triggerAtTime)
        // Its time came without it going off (Android may hold it back while the phone sleeps): the next counts from now.
        ShadowSystemClock.advanceBy(Duration.ofSeconds(40))
        CatchUpAlarm.book(app)
        assertEquals(SystemClock.elapsedRealtime() + CatchUpAlarm.DELAY_MS, alarm().triggerAtTime)
        // Nothing is held any more: cancelled, and the next one counts from when it is booked.
        CatchUpAlarm.cancel(app)
        assertTrue(alarms().isEmpty())
        ShadowSystemClock.advanceBy(Duration.ofSeconds(10))
        CatchUpAlarm.book(app)
        assertEquals(SystemClock.elapsedRealtime() + CatchUpAlarm.DELAY_MS, alarm().triggerAtTime)
    }

    @Test
    fun theCatchUpAndTheWakeUpAreTwoAlarms() {
        Beat.ensure(app)
        CatchUpAlarm.book(app)
        assertEquals(setOf(Beat.ACTION, CatchUpAlarm.ACTION), alarms().map { action(it) }.toSet())
        // Each is cancelled on its own.
        CatchUpAlarm.cancel(app)
        assertEquals(Beat.ACTION, action(alarm()))
        CatchUpAlarm.book(app)
        Beat.cancel(app)
        assertEquals(CatchUpAlarm.ACTION, action(alarm()))
    }

    @Test
    fun theCatchUpAlarmTellsTheReaderInThisProcessAndKeepsThePhoneAwakeUntilItIsQueued() {
        // The reader listens while it runs (NotificationReader.onCreate).
        val heard = CompletableDeferred<CatchUpAlarm.Ring>()
        val listening = CoroutineScope(Dispatchers.Default).launch(start = CoroutineStart.UNDISPATCHED) {
            heard.complete(CatchUpAlarm.rang.first())
        }
        try {
            val parent = Alive.scope.coroutineContext.job
            val before = parent.children.toSet()
            BeatReceiver().onReceive(app, catchUpRang())
            val receiving = parent.children.filterNot { it in before }.toList()
            val ring = runBlocking { withTimeout(10_000) { heard.await() } }
            // The reader heard it: the phone stays awake until its catch-up is in its queue.
            val lock = ShadowPowerManager.getLatestWakeLock()
            assertEquals("pickyrelay:catch-up", shadowOf(lock).tag)
            assertTrue(lock.isHeld)
            assertTrue(receiving.any { it.isActive })
            ring.queued()
            runBlocking { withTimeout(10_000) { receiving.forEach { it.join() } } }
            assertFalse(lock.isHeld)
            // It is not the wake-up for what waits to be sent: no alarm is set or cleared.
            assertTrue(alarms().isEmpty())
        } finally {
            runBlocking { listening.cancelAndJoin() }
        }
    }

    @Test
    fun withNoReaderTheCatchUpAlarmDoesNothing() {
        // The reader takes what is held when Android connects it again.
        andWait { BeatReceiver().onReceive(app, catchUpRang()) }
        assertFalse(ShadowPowerManager.getLatestWakeLock().isHeld)
        assertTrue(alarms().isEmpty())
    }

    /** What the catch-up alarm brings the receiver. */
    private fun catchUpRang(): Intent = Intent(app, BeatReceiver::class.java).setAction(CatchUpAlarm.ACTION)

    private fun alarms(): List<ShadowAlarmManager.ScheduledAlarm> = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms

    private fun alarm(): ShadowAlarmManager.ScheduledAlarm = alarms().single()

    private fun action(alarm: ShadowAlarmManager.ScheduledAlarm): String? = shadowOf(alarm.operation).savedIntent.action

    private fun choose(s: Settings) {
        runBlocking { Relay.get(app).settings.update { s } }
    }

    private fun needed(): Boolean = runBlocking { Beat.needed(app) }

    private fun armAndWait() = andWait { Beat.arm(app) }

    /** Runs [work] and waits for what it started on Alive's scope: [Beat.arm] and the receiver return at once. */
    private fun andWait(work: () -> Unit) = runBlocking {
        val parent = Alive.scope.coroutineContext.job
        val before = parent.children.toSet()
        work()
        withTimeout(10_000) { parent.children.filterNot { it in before }.toList().forEach { it.join() } }
    }
}
