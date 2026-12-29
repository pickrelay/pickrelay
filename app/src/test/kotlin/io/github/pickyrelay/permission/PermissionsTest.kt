package io.github.pickyrelay.permission

import android.app.Application
import android.provider.Settings
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * Whether app notifications may be read is what Android itself answers, not the list of readers an app can read on
 * its own: Android rewrites that list a moment after it made up its mind.
 *
 * Seen on a phone (2026-12-29): as the reader was told it had been cut off, the list still named this app (it changed
 * 0.26 s later), so the quiet notification kept saying that all was well; and as the reader was connected again, the
 * list did not name the app yet, so the notification kept saying that nothing could be read.
 */
@RunWith(RobolectricTestRunner::class)
class PermissionsTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val reader = "${app.packageName}/io.github.pickyrelay.notify.NotificationReader"

    private fun theListNames(names: String) {
        Settings.Secure.putString(app.contentResolver, "enabled_notification_listeners", names)
    }

    @After
    fun nothingLeft() {
        TestAccess.set(app, false)
        theListNames("")
    }

    @Test
    fun turnedOffIsKnownWhileTheListStillNamesTheApp() {
        TestAccess.set(app, true)
        theListNames(reader)
        assertTrue(Permissions.canReadApps(app))

        // The person turned it off in the phone's settings: Android knows at once, the list follows.
        TestAccess.set(app, false)
        assertFalse("the list still names the app", Permissions.canReadApps(app))
        theListNames("")
        assertFalse(Permissions.canReadApps(app))
    }

    @Test
    fun turnedOnIsKnownBeforeTheListNamesTheApp() {
        theListNames("com.example.other/com.example.other.Reader")
        assertFalse(Permissions.canReadApps(app))

        TestAccess.set(app, true)
        assertTrue("the list does not name the app yet", Permissions.canReadApps(app))
        theListNames("com.example.other/com.example.other.Reader:$reader")
        assertTrue(Permissions.canReadApps(app))
    }
}
