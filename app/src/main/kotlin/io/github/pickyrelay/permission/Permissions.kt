package io.github.pickyrelay.permission

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.pickyrelay.alive.AliveService
import io.github.pickyrelay.core.L
import io.github.pickyrelay.edition.EditionParts
import io.github.pickyrelay.notify.NotificationReader

/**
 * One place for what Android lets this app do, and for the phone's screens where the person changes it.
 * Every check is read fresh: the person can change each of them in the phone's settings at any time, so a screen
 * reads them again when it comes back to the front.
 *
 * Only reading needs a permission: texts (direct edition) and app notifications. The quiet notification, the
 * battery limit and the unused-app setting only help; the app works without them (design §42).
 */
object Permissions {
    private const val TAG = "Permissions"

    /**
     * App notifications can be read: this app is on in the phone's notification access list.
     *
     * Android itself is asked where it answers (from Android 8.1). The list an app can read on its own is a copy
     * Android writes a moment after it made up its mind: read at the moment the reader is told it was cut off or
     * connected, the copy still said the opposite (on a phone it came 0.26 s later), so what was decided from it at
     * that moment, like the line of the quiet notification, stayed wrong until something else changed.
     */
    fun canReadApps(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            val answer = try {
                ctx.getSystemService(NotificationManager::class.java)
                    ?.isNotificationListenerAccessGranted(ComponentName(ctx, NotificationReader::class.java))
            } catch (e: RuntimeException) {
                L.w(TAG) { "Android did not say whether notifications may be read: ${e.javaClass.simpleName}" }
                null
            }
            if (answer != null) return answer
        }
        return NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
    }

    /** Texts can be read. Never in the Play edition, which has no text permission at all. */
    fun canReadTexts(ctx: Context): Boolean = EditionParts.canReadTexts(ctx)

    /** Android lets the app show notifications: asked from Android 13 on, always allowed before. */
    fun mayNotify(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    /** What to ask Android for before the quiet notification can show: nothing before Android 13. */
    val notifyPermissions: List<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList()

    /**
     * The quiet notification can show: notifications are allowed, the app's notifications are on, and its channel
     * is not turned off. The service runs and sends either way.
     */
    fun quietShows(ctx: Context): Boolean {
        val manager = NotificationManagerCompat.from(ctx)
        if (!mayNotify(ctx) || !manager.areNotificationsEnabled()) return false
        // The channel is made when the service first starts; until then nothing can have turned it off.
        val channel = manager.getNotificationChannelCompat(AliveService.CHANNEL) ?: return true
        return channel.importance != NotificationManagerCompat.IMPORTANCE_NONE
    }

    /** Android leaves the app out of battery saving, so it is not held back while the screen is off. */
    fun batteryExempt(ctx: Context): Boolean =
        ctx.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(ctx.packageName) ?: false

    /**
     * Whether Android may take the app's permissions away after months unopened: true = on, false = off,
     * null = unknown. An app like this one is rarely opened once set up, so "on" means it may stop one day.
     */
    suspend fun unusedRestricted(ctx: Context): Boolean? = UnusedAppRestrictions.restricted(ctx)

    // ── the phone's screens ──

    /** The phone's notification access list, where reading app notifications is turned on. */
    fun notificationAccessIntent(): Intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)

    /** App info of this app: its permissions and, from Android 13, "Allow restricted settings" in the menu. */
    fun appDetailsIntent(ctx: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))

    /** The app's notification settings, where the quiet notification is turned back on. */
    fun notificationSettingsIntent(ctx: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)

    /** Where the battery limit is lifted: the direct edition asks right away, the Play edition opens the list. */
    fun batteryIntent(ctx: Context): Intent = EditionParts.batteryIntent(ctx)

    /** Where the unused-app setting is turned off, or null when this phone has no such setting. */
    fun unusedAppsIntent(ctx: Context): Intent? = UnusedAppRestrictions.settingsIntent(ctx)

    /**
     * Opens one of the phone's screens, or [fallback] when this phone has no such screen (some makers leave some
     * out). Returns whether a screen opened. Opened from outside an activity, it gets a task of its own.
     */
    fun open(ctx: Context, intent: Intent, fallback: Intent? = appDetailsIntent(ctx)): Boolean {
        for (each in listOfNotNull(intent, fallback)) {
            val start = Intent(each)
            if (ctx !is Activity) start.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                ctx.startActivity(start)
                return true
            } catch (e: ActivityNotFoundException) {
                L.w(TAG) { "no such screen on this phone" }
            } catch (e: SecurityException) {
                L.w(TAG) { "screen not allowed: ${e.javaClass.simpleName}" }
            }
        }
        return false
    }
}
