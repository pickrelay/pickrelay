package io.github.pickyrelay.permission

import android.app.Application
import android.app.NotificationManager
import android.content.ComponentName
import io.github.pickyrelay.notify.NotificationReader
import org.robolectric.Shadows.shadowOf

/**
 * For tests: what Android itself answers when asked whether this app may read notifications ([Permissions.canReadApps]
 * asks it). The tests also write the list an app can read on its own, as a phone holds both.
 */
internal object TestAccess {
    fun set(app: Application, on: Boolean) {
        shadowOf(app.getSystemService(NotificationManager::class.java))
            .setNotificationListenerAccessGranted(ComponentName(app, NotificationReader::class.java), on)
    }
}
