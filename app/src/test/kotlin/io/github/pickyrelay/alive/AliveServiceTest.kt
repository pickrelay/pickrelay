package io.github.pickyrelay.alive

import android.Manifest
import android.app.Application
import io.github.pickyrelay.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController

/**
 * The quiet notification of the always-on service when the person allows notifications after the service started.
 *
 * That is the order of the first setup from Android 13 on: reading is allowed on one screen, which starts the
 * service, and notifications on the next. Android does not put up by itself the notification it held back until
 * then (seen on a phone, 2026-12-28: allowed, and nothing showed until the line changed), so the service is asked
 * once more for the line it already shows. Both editions run these tests.
 */
@RunWith(RobolectricTestRunner::class)
class AliveServiceTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private var running: ServiceController<AliveService>? = null

    @After
    fun stoppedAndAllowedAgain() {
        AliveService.stop(app)
        running?.destroy()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @Test
    fun onlyALineThatCouldNotShowAndNowCanIsPutUpAgain() {
        assertTrue(AliveService.putUpAgain(couldShowThen = false, canShowNow = true))
        assertFalse(
            "it showed: asking again would only bring back one the person swiped away",
            AliveService.putUpAgain(couldShowThen = true, canShowNow = true),
        )
        assertFalse("it still cannot show", AliveService.putUpAgain(couldShowThen = false, canShowNow = false))
        assertFalse(AliveService.putUpAgain(couldShowThen = true, canShowNow = false))
    }

    @Test
    fun allowingNotificationsAfterTheServiceStartedPutsTheSameLineUpOnce() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        // Reading was just allowed: the service starts, and its notification cannot show yet.
        AliveService.start(app, QuietLine.USUAL)
        startedAsAsked()
        AliveService.start(app, QuietLine.USUAL)
        assertNull("the same line, and it still cannot show: nothing is asked", shadowOf(app).peekNextStartedService())

        // The person allows notifications: the same line is asked for once more, and now it shows.
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        AliveService.start(app, QuietLine.USUAL)
        startedAsAsked()

        // From then on it is left alone, as before: asked again, it would bring back one the person swiped away.
        AliveService.start(app, QuietLine.USUAL)
        assertNull("it shows now: not asked again", shadowOf(app).peekNextStartedService())
    }

    @Test
    fun aLineThatShowedFromTheStartIsNotPutUpAgain() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        AliveService.start(app, QuietLine.USUAL)
        startedAsAsked()
        AliveService.start(app, QuietLine.USUAL)
        assertNull(shadowOf(app).peekNextStartedService())
        // Another line is another matter: it always goes up.
        AliveService.start(app, QuietLine.Plain(R.string.home_paused))
        startedAsAsked()
    }

    /** Runs the start the app asked Android for, as Android would: the service puts up its line. */
    private fun startedAsAsked() {
        val asked = shadowOf(app).nextStartedService
        assertNotNull("the service was asked to start", asked)
        assertEquals(AliveService::class.java.name, asked.component?.className)
        val controller = running ?: Robolectric.buildService(AliveService::class.java, asked).create().also { running = it }
        controller.get().onStartCommand(asked, 0, 1)
    }
}
