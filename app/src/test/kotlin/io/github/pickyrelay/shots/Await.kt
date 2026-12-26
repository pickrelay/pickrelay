package io.github.pickyrelay.shots

import android.os.Looper
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.junit4.ComposeTestRule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.robolectric.Shadows.shadowOf

/** How long [await] goes on before it gives up: as long as the screen tests wait for the screen. */
private const val WAIT_MS = 10_000L

/**
 * Lets the app do [work] that may have to wait (reading or changing one of its files, taking a recipe list) and gives
 * back what it gave. The screen goes on running meanwhile.
 *
 * A test that puts up screens never stands and waits for the app (`runBlocking`). Such a test runs on the thread that
 * the screen's own work comes back to. A screen that is reading a file holds the file's lock until it gets that thread
 * again, so a test that stands on the thread and waits for the same lock never gets it: neither moves again, and the
 * whole run of tests stops for good. That happened on the machines that check this repository
 * (docs/이어서-개발하기.md, "여덟 번째 검사"). Here the work is started the way a screen starts it, and the test keeps the
 * screen running until it is done.
 */
internal fun <T> ComposeTestRule.await(work: suspend () -> T): T {
    var done: Result<T>? = null
    // As the app's own callers do (Live.scope): begun at once, and carried on by the main thread whenever it is free.
    val job = CoroutineScope(Dispatchers.Main.immediate).launch { done = runCatching { work() } }
    try {
        waitUntil(WAIT_MS) {
            shadowOf(Looper.getMainLooper()).idle()
            done != null
        }
    } catch (e: ComposeTimeoutException) {
        throw AssertionError("the app's work was not done after $WAIT_MS ms", e)
    } finally {
        job.cancel()
    }
    return done!!.getOrThrow()
}
