package io.github.pickyrelay.shots

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.pickyrelay.app.Live
import io.github.pickyrelay.app.Prefs
import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.app.World
import io.github.pickyrelay.recipe.RepoFiles
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.Reading
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.security.PlainSecretBox
import io.github.pickyrelay.security.SecretBox
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * How the screen tests wait for the app's own work: with [await], never by standing still. A test that stood and
 * waited for a file the screen was reading stopped the whole run of tests for good, now and then. The first test here
 * is that moment, held so that it comes every time. Both editions run it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-xhdpi")
class AwaitTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app: Application = RuntimeEnvironment.getApplication()
    private val box = SlowBox()
    private lateinit var relay: Relay

    @Before
    fun setUp() {
        val work = androidx.work.Configuration.Builder()
            .setExecutor(SynchronousExecutor())
            .setTaskExecutor(SynchronousExecutor())
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(app, work)
        Relay.forgetForTests()
        relay = Relay.forTests(app, box)
    }

    @After
    fun tearDown() {
        box.open()
        WorkManagerTestInitHelper.closeWorkDatabase()
        Relay.forgetForTests()
    }

    @Test
    fun theScreenGoesOnWhileATestWaitsForTheApp() {
        val kept = Settings(apps = Reading(Mode.ALL))
        compose.await { relay.settings.update { kept } }
        // The same phone after the app was closed: the file is on the disk, and nothing of it is in memory.
        relay = Relay.forTests(app, box)
        val world = World(Prefs(app), live = Live(app))
        assertNull(relay.settings.value)
        box.slowFor = File(app.noBackupFilesDir, "settings.json").readText().trim()

        // A screen that reads the settings as it comes up, and is kept from getting to the end of the file.
        compose.setContent { Stage(Look("live", Route.Import), world) }
        compose.waitForIdle()
        assertTrue("the screen should be reading the settings by now", box.reading.await(5, TimeUnit.SECONDS))
        assertNull("and should not have them yet", relay.settings.value)

        // The file is read to its end only while the test is waiting for it. A test that stands still here waits for
        // good: the screen cannot let go of the file before the thread of the test is free to run the screen again.
        thread(isDaemon = true) {
            Thread.sleep(200)
            box.open()
        }
        assertEquals(kept, wokenAfter(8_000) { compose.await { relay.settings.read() } })
    }

    @Test
    fun whatTheWorkThrowsComesToTheTest() {
        val thrown = assertThrows(IllegalStateException::class.java) { compose.await { error("as the app's work may") } }
        assertEquals("as the app's work may", thrown.message)
    }

    /** The rule itself, kept: one new screen test that stands and waits would bring the stops back. */
    @Test
    fun noTestThatPutsUpScreensStandsAndWaits() {
        val screenTests = File(RepoFiles.root, "app/src").listFiles { folder -> folder.isDirectory && folder.name.startsWith("test") }.orEmpty()
            .flatMap { folder -> folder.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList() }
            .filter { PUTS_UP_SCREENS.containsMatchIn(it.readText()) }
        assertTrue("the tests that put up screens were not found: have they moved?", screenTests.size >= 5)
        val standing = screenTests.filter { STANDS.containsMatchIn(it.readText()) }.map { it.relativeTo(RepoFiles.root).invariantSeparatorsPath }.sorted()
        assertEquals("these tests put up screens and stand waiting for the app: use compose.await { … } (shots/Await.kt)", emptyList<String>(), standing)
    }

    /** Wakes the thread of the test after [ms]: a test that would stand for good fails instead, and says so. */
    private fun <T> wokenAfter(ms: Long, block: () -> T): T {
        val test = Thread.currentThread()
        val guard = thread(isDaemon = true) {
            try {
                Thread.sleep(ms)
                test.interrupt()
            } catch (e: InterruptedException) {
                // The test went on in time.
            }
        }
        try {
            return block()
        } catch (e: InterruptedException) {
            throw AssertionError("the test stood still for $ms ms", e)
        } finally {
            guard.interrupt()
            guard.join()
            // Not left set for the next test, should the guard have come just as the block ended.
            Thread.interrupted()
        }
    }

    private companion object {
        /** A test that makes the rule that screens are put up with. */
        val PUTS_UP_SCREENS = Regex("""\bcreate\w*ComposeRule\b""")

        /** Standing still until the app's work is done: called, or brought in by its full name. */
        val STANDS = Regex("""\brunBlocking\s*[({<]|\bcoroutines\.runBlocking\b""")
    }
}

/** A box that can be made to take its time over one thing it wrapped: a settings file that is slow to read. */
private class SlowBox(private val plain: PlainSecretBox = PlainSecretBox()) : SecretBox by plain {
    /** What is opened only after [open]; null: nothing is slow. */
    @Volatile
    var slowFor: String? = null

    /** Counted down when a reader has come for [slowFor] and is kept waiting. */
    val reading = CountDownLatch(1)
    private val gate = CountDownLatch(1)

    override fun unwrap(wrapped: String): ByteArray? {
        if (wrapped == slowFor) {
            reading.countDown()
            gate.await()
        }
        return plain.unwrap(wrapped)
    }

    fun open() = gate.countDown()
}
