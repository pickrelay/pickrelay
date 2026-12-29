package io.github.pickyrelay.permission

import android.Manifest
import android.app.Application
import android.provider.Settings
import io.github.pickyrelay.BuildConfig
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/**
 * What the app remembers of its two reading permissions, so that home can tell "not turned on yet" from "turned off
 * at 9:12". Both editions run these tests; the Play edition never reads texts.
 */
@RunWith(RobolectricTestRunner::class)
class AccessLogTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val textPermissions = arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS, Manifest.permission.RECEIVE_MMS)
    private val direct = BuildConfig.EDITION == "direct"

    private fun notificationAccess(on: Boolean) {
        io.github.pickyrelay.permission.TestAccess.set(app, on)
        Settings.Secure.putString(
            app.contentResolver,
            "enabled_notification_listeners",
            if (on) "${app.packageName}/io.github.pickyrelay.notify.NotificationReader" else "com.example.other/com.example.other.Reader",
        )
    }

    @Before
    fun nothingAllowedAndNothingRemembered() {
        shadowOf(app).denyPermissions(*textPermissions)
        notificationAccess(false)
        AccessLog.forget(app)
    }

    @After
    fun nothingLeft() {
        shadowOf(app).denyPermissions(*textPermissions)
        notificationAccess(false)
        AccessLog.forget(app)
    }

    @Test
    fun whatWasNeverOnIsNotTurnedOff() {
        val seen = AccessLog.look(app, now = 1_000)
        assertEquals(AccessLog.Seen(appsEverOn = false, appsOffAt = null, textsEverOn = false, textsOffAt = null), seen)
        // However often it is looked at.
        assertEquals(seen, AccessLog.look(app, now = 2_000))
    }

    @Test
    fun notificationAccessFoundOffAfterItWasOnIsTurnedOffThen() {
        notificationAccess(true)
        assertEquals(AccessLog.Seen(true, null, false, null), AccessLog.look(app, now = 1_000))

        notificationAccess(false)
        assertEquals(5_000L, AccessLog.look(app, now = 5_000).appsOffAt)
        // The time of the look that found it stays, whenever it is looked at again.
        assertEquals(5_000L, AccessLog.look(app, now = 9_000).appsOffAt)

        // Turned on again: nothing is off any more. Turned off again: the new time.
        notificationAccess(true)
        assertNull(AccessLog.look(app, now = 10_000).appsOffAt)
        notificationAccess(false)
        val again = AccessLog.look(app, now = 12_000)
        assertTrue(again.appsEverOn)
        assertEquals(12_000L, again.appsOffAt)
    }

    @Test
    fun textsAreRememberedApartAndOnlyWhereTheyCanBeRead() {
        shadowOf(app).grantPermissions(*textPermissions)
        val on = AccessLog.look(app, now = 1_000)
        assertEquals("only the direct edition reads texts", direct, on.textsEverOn)
        assertFalse(on.appsEverOn)

        shadowOf(app).denyPermissions(*textPermissions)
        val off = AccessLog.look(app, now = 3_000)
        assertEquals(if (direct) 3_000L else null, off.textsOffAt)
        assertNull("app notifications were never on", off.appsOffAt)
    }

    @Test
    fun forgettingStartsAnew() {
        notificationAccess(true)
        AccessLog.look(app, now = 1_000)
        notificationAccess(false)
        assertEquals(2_000L, AccessLog.look(app, now = 2_000).appsOffAt)

        AccessLog.forget(app)
        assertEquals(AccessLog.Seen(false, null, false, null), AccessLog.look(app, now = 3_000))
    }
}
