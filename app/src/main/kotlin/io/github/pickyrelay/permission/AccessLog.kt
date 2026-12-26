package io.github.pickyrelay.permission

import android.content.Context
import androidx.core.content.edit

/**
 * What the app remembers about its two reading permissions, so that home can tell "not turned on yet" from
 * "turned off at 9:12" (design §41). Android tells neither: it only says whether a permission is on right now.
 *
 * So the app looks ([look]) whenever it has a reason to: when it starts, when Android connects or disconnects the
 * notification reader, and when a screen comes to the front. A permission found off that was on at an earlier look
 * was turned off; the time kept is that of the look that found it, which is the moment itself for app notifications
 * (Android disconnects the reader at once) and as close as the app can tell for texts.
 *
 * Only yes or no and two times are kept, never what is read or where it goes.
 */
object AccessLog {
    /**
     * @param appsEverOn reading app notifications was on at some look
     * @param appsOffAt when it was found off after it had been on; null while it is on, or was never on
     */
    data class Seen(val appsEverOn: Boolean, val appsOffAt: Long?, val textsEverOn: Boolean, val textsOffAt: Long?)

    /** Looks at the two permissions as they are now, remembers what changed, and tells what is remembered. */
    fun look(context: Context, now: Long = System.currentTimeMillis()): Seen = synchronized(this) {
        val app = context.applicationContext
        val store = app.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val apps = Permissions.canReadApps(app)
        val texts = Permissions.canReadTexts(app)
        var appsOn = store.getBoolean(APPS_ON, false)
        var appsOffAt = store.getLong(APPS_OFF_AT, 0L)
        var textsOn = store.getBoolean(TEXTS_ON, false)
        var textsOffAt = store.getLong(TEXTS_OFF_AT, 0L)
        val before = Seen(appsOn, appsOffAt, textsOn, textsOffAt)
        if (apps) {
            appsOn = true
            appsOffAt = 0L
        } else if (appsOn && appsOffAt == 0L) {
            appsOffAt = now
        }
        if (texts) {
            textsOn = true
            textsOffAt = 0L
        } else if (textsOn && textsOffAt == 0L) {
            textsOffAt = now
        }
        if (Seen(appsOn, appsOffAt, textsOn, textsOffAt) != before) {
            store.edit {
                putBoolean(APPS_ON, appsOn)
                putLong(APPS_OFF_AT, appsOffAt)
                putBoolean(TEXTS_ON, textsOn)
                putLong(TEXTS_OFF_AT, textsOffAt)
            }
        }
        Seen(appsOn, appsOffAt.takeIf { it > 0L }, textsOn, textsOffAt.takeIf { it > 0L })
    }

    /** "Delete everything and start over": what was remembered is forgotten. The next look starts anew. */
    fun forget(context: Context) = synchronized(this) {
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { clear() }
    }

    private const val FILE = "access"
    private const val APPS_ON = "apps_on"
    private const val APPS_OFF_AT = "apps_off_at"
    private const val TEXTS_ON = "texts_on"
    private const val TEXTS_OFF_AT = "texts_off_at"
}
