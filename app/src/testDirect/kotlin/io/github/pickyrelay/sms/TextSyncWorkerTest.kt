package io.github.pickyrelay.sms

import android.app.Application
import android.provider.Telephony
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.security.PlainSecretBox
import io.github.pickyrelay.sms.TextFixtures.DAY
import io.github.pickyrelay.sms.TextFixtures.NOW
import io.github.pickyrelay.sms.TextFixtures.SHORT
import io.github.pickyrelay.sms.TextFixtures.picked
import io.github.pickyrelay.store.JsonFile
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.util.concurrent.Executor

/**
 * How the looks for new texts are booked. A look woken by the watch on the message store that fails is tried again,
 * although the watch it books as it ends takes its place. While the permission is missing the look every 15 minutes
 * stays, so it finds the permission back. Texts turned off stop every look and forget where reading got to, also while
 * its file cannot be read just now.
 *
 * Work that WorkManager starts here never runs (its coroutines are never dispatched): what is booked stays as it is,
 * running or waiting, and a test runs the one look it means to itself.
 */
@RunWith(RobolectricTestRunner::class)
class TextSyncWorkerTest {
    private val app: Application = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        val config = Configuration.Builder()
            .setExecutor(SynchronousExecutor())
            .setTaskExecutor(SynchronousExecutor())
            .setWorkerCoroutineContext(Executor { }.asCoroutineDispatcher())
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(app, config)
        forgetThePlaceFile()
    }

    /** Relay and the worker's place file are made once per process: a test forgets what was made for its app. */
    @After
    fun tearDown() {
        WorkManagerTestInitHelper.closeWorkDatabase()
        Relay.forgetForTests()
        forgetThePlaceFile()
    }

    private fun booked(name: String): List<WorkInfo> =
        WorkManager.getInstance(app).getWorkInfosForUniqueWork(name).get()

    /**
     * The worker makes its place file (text-read.json) once per process, in the folder of the test that first needs
     * it, while each test's app has a folder of its own. Dropped before and after each test, so that the one the worker
     * uses is in the test's own folder. TextSyncWorker has no hook for tests, so its private field is cleared.
     */
    private fun forgetThePlaceFile() {
        TextSyncWorker.forgetForTests()
    }

    /** Runs [block] while [file] cannot be read. Skipped where it can be read all the same: a test run as root. */
    private fun unreadable(file: File, block: () -> Unit) {
        try {
            assumeTrue("the file cannot be made unreadable here", file.setReadable(false) && !file.canRead())
            block()
        } finally {
            file.setReadable(true)
        }
    }

    /** The settings are on the disk, but the phone's key store cannot open them just now: a look fails. */
    private fun settingsUnreadableForNow() {
        val box = PlainSecretBox()
        runBlocking { Relay.forTests(app, box).settings.update { picked(SHORT) } }
        // As in a new process: nothing is read yet.
        Relay.forTests(app, box)
        box.unavailable = true
    }

    @Test
    fun aFailedLookWokenByTheStoreWatchIsTriedAgain() {
        settingsUnreadableForNow()
        val worker = TestListenableWorkerBuilder.from(app, TextSyncWorker::class.java)
            .setTriggeredContentUris(listOf(Telephony.Sms.CONTENT_URI))
            .build()

        val result = runBlocking { worker.doWork() }

        assertEquals(ListenableWorker.Result.retry(), result)
        // The watch booked as this run ends replaces it, and its retry with it: a look right away takes the retry over.
        assertFalse("a look is booked again", booked(TextSyncWorker.NOW).single().state.isFinished)
        assertEquals("and the watch too", WorkInfo.State.ENQUEUED, booked(TextSyncWorker.WATCH).single().state)
    }

    @Test
    fun aFailedLookWokenAnotherWayIsLeftToItsOwnRetry() {
        settingsUnreadableForNow()
        val worker = TestListenableWorkerBuilder.from(app, TextSyncWorker::class.java).build()

        val result = runBlocking { worker.doWork() }

        assertEquals(ListenableWorker.Result.retry(), result)
        assertTrue("nothing takes this run's place, so nothing more is booked", booked(TextSyncWorker.NOW).isEmpty())
        assertEquals(WorkInfo.State.ENQUEUED, booked(TextSyncWorker.WATCH).single().state)
    }

    @Test
    fun withoutThePermissionTheLookEveryQuarterHourStays() {
        TextSyncWorker.schedule(app)
        val periodic = booked(TextSyncWorker.PERIODIC).single()

        TextSyncWorker.cancel(app)

        assertEquals(WorkInfo.State.CANCELLED, booked(TextSyncWorker.WATCH).single().state)
        assertEquals(WorkInfo.State.CANCELLED, booked(TextSyncWorker.NOW).single().state)
        val kept = booked(TextSyncWorker.PERIODIC).single()
        assertEquals("the same one", periodic.id, kept.id)
        assertFalse(kept.state.isFinished)
    }

    /** The permission was missing from the start, or the look every 15 minutes was cancelled by an older build. */
    @Test
    fun withoutThePermissionTheLookEveryQuarterHourIsBooked() {
        TextSyncWorker.cancel(app)

        assertFalse(booked(TextSyncWorker.PERIODIC).single().state.isFinished)
        assertTrue("nothing watches the store", booked(TextSyncWorker.WATCH).isEmpty())
    }

    @Test
    fun textsTurnedOffStopEveryLook() {
        Relay.forTests(app, PlainSecretBox())
        TextSyncWorker.schedule(app)

        runBlocking { TextSyncWorker.stop(app) }

        for (name in listOf(TextSyncWorker.WATCH, TextSyncWorker.NOW, TextSyncWorker.PERIODIC)) {
            assertEquals(name, WorkInfo.State.CANCELLED, booked(name).single().state)
        }
    }

    @Test
    fun textsTurnedOffForgetAPlaceThatCannotBeReadJustNow() {
        val file = File(app.noBackupFilesDir, "text-read.json")
        // Reading started a day ago, in an earlier run of the app: this one has not read the place yet.
        val started = TextPosition(started = true, startedAt = NOW - DAY, lastSmsId = 5)
        runBlocking { JsonFile(file, TextPosition.serializer()) { TextPosition() }.update { started } }

        // Forgotten without reading it first: nothing else forgets it later, as no look runs once texts are off.
        unreadable(file) { runBlocking { TextSyncWorker.stop(app) } }

        // Turned on again, reading starts from the newest text, and sends nothing that came while texts were off.
        assertEquals(TextPosition(), runBlocking { JsonFile(file, TextPosition.serializer()) { TextPosition() }.read() })
    }

    @Test
    fun aPlaceThatCannotBeForgottenNowKeepsTheLookThatForgetsItLater() {
        Relay.forTests(app, PlainSecretBox())
        TextSyncWorker.schedule(app)
        val dir = app.noBackupFilesDir
        val file = File(dir, "text-read.json")
        val started = TextPosition(started = true, startedAt = NOW - DAY, lastSmsId = 5)
        runBlocking { JsonFile(file, TextPosition.serializer()) { TextPosition() }.update { started } }

        try {
            assumeTrue("the folder cannot be closed for writing here", dir.setWritable(false) && !dir.canWrite())
            // The place cannot be written now: turning texts off fails, and says so.
            assertThrows(Exception::class.java) { runBlocking { TextSyncWorker.stop(app) } }
        } finally {
            dir.setWritable(true)
        }

        // The look every 15 minutes stays, so it finds texts off and forgets the place itself.
        assertEquals(WorkInfo.State.CANCELLED, booked(TextSyncWorker.WATCH).single().state)
        assertEquals(WorkInfo.State.CANCELLED, booked(TextSyncWorker.NOW).single().state)
        assertNotEquals(WorkInfo.State.CANCELLED, booked(TextSyncWorker.PERIODIC).single().state)
        assertEquals(started, runBlocking { JsonFile(file, TextPosition.serializer()) { TextPosition() }.read() })
    }
}
