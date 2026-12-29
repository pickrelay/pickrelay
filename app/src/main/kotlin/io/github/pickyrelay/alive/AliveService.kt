package io.github.pickyrelay.alive

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.annotation.VisibleForTesting
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.pickyrelay.MainActivity
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Prefs
import io.github.pickyrelay.core.L
import io.github.pickyrelay.permission.Permissions

/**
 * The always-on service. It does no work of its own: while it runs, Android treats the app as one the person can
 * see working and rarely ends it in the background, so notifications and texts are read and sent as they arrive.
 *
 * Android requires one notification for it. It is the app's only notification, and a quiet one: no sound, no
 * vibration, no badge, and one line: that alerts are sent, or what the person should know first, in the words home
 * says it with ([QuietLine]). A change of the line changes this one notification; it never puts up another.
 * From Android 13 it shows only if the person allowed notifications (design §42); the service runs and sends
 * either way. It is no harder to dismiss than Android itself makes it. It reports nothing anywhere.
 *
 * Started and stopped through [Alive], which decides from the settings.
 */
class AliveService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Started again by Android itself (no intent): the line shown last, or the usual one until Alive decides.
        val line = intent?.getStringExtra(EXTRA_LINE) ?: shown ?: Prefs.wrap(this).getString(R.string.quiet_on)
        val up = foreground(line)
        starting = false
        if (!up) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!wanted) {
            // Stopped while this start was on its way (see [stop]). A newer start keeps it running.
            stopSelf(startId)
            return START_NOT_STICKY
        }
        // Android started the service again by itself after it ended the app: the settings decide whether it goes
        // on, and which line it shows.
        if (intent == null) Alive.update(this)
        return START_STICKY
    }

    override fun onDestroy() {
        shown = null
        couldShow = false
        super.onDestroy()
    }

    private fun foreground(line: String): Boolean = try {
        // Asked before the notification goes up, never after: allowed in between, it counts as not showing, and the
        // worst that comes of that is the same line put up once more ([start]).
        val can = Permissions.quietShows(this)
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(line), FOREGROUND_TYPE)
        shown = line
        couldShow = can
        true
    } catch (e: Exception) {
        L.w(TAG) { "could not go to the foreground: ${e.javaClass.simpleName}" }
        false
    }

    private fun notification(line: String): Notification {
        // LOW, not MIN: Android raises a foreground service's notification on a MIN channel to LOW by itself,
        // so LOW is the lowest that holds. It makes no sound and never pops up. The channel's name follows the
        // language the app shows (before Android 13 the app keeps that language itself).
        NotificationManagerCompat.from(this).createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(Prefs.wrap(this).getString(R.string.perm_quiet))
                .setShowBadge(false)
                .setSound(null, null)
                .setVibrationEnabled(false)
                .setLightsEnabled(false)
                .build(),
        )
        // Opens the app as its icon does: back where the person left it.
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java)
                .setAction(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_brand)
            .setContentTitle(line)
            .setContentIntent(open)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setLocalOnly(true)
            .build()
    }

    companion object {
        private const val TAG = "AliveService"
        private const val NOTIFICATION_ID = 1
        private const val EXTRA_LINE = "line"

        /** The channel of the quiet notification. */
        internal const val CHANNEL = "quiet"

        /** specialUse from Android 14; ServiceCompat leaves the type out where Android does not know it. */
        private val FOREGROUND_TYPE =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0

        /** Whether [Alive] last asked for the service. True at first, for a service Android restarted by itself. */
        @Volatile
        private var wanted = true

        /** A start was asked for, and the service has not put up its notification yet. */
        @Volatile
        private var starting = false

        /** The words on the notification of the running service; null while it is not in the foreground. */
        @Volatile
        private var shown: String? = null

        /** Whether the notification could show when [shown] went up ([Permissions.quietShows]). */
        @Volatile
        private var couldShow = false

        /**
         * Whether a service that already shows this line must be asked to put it up once more: only when its
         * notification could not show as the line went up and can now. That is the first setup from Android 13 on:
         * the service starts when reading is allowed, the person allows notifications a screen later, and Android
         * does not put up by itself what it held back before (seen on a phone, 2026-12-28).
         */
        @VisibleForTesting
        internal fun putUpAgain(couldShowThen: Boolean, canShowNow: Boolean): Boolean = !couldShowThen && canShowNow

        internal fun start(ctx: Context, title: QuietLine) {
            // The words in the language the app shows, read here rather than on the main thread. Comparing the
            // words, not the text's name, lets a change of the app's language reach the notification too.
            val line = title.words(Prefs.wrap(ctx))
            // Already running with this line: asking again would only bring back a notification the person
            // swiped away (Android 14+ lets them). Unless it never showed ([putUpAgain]).
            if (wanted && shown == line && !putUpAgain(couldShow, Permissions.quietShows(ctx))) return
            wanted = true
            starting = true
            try {
                ContextCompat.startForegroundService(ctx, Intent(ctx, AliveService::class.java).putExtra(EXTRA_LINE, line))
            } catch (e: Exception) {
                starting = false
                // From Android 12 a foreground service cannot be started from the background, except in some cases
                // (no battery limit, just after a restart or an update of the app). The next update tries again.
                L.w(TAG) { "start refused: ${e.javaClass.simpleName}" }
            }
        }

        internal fun stop(ctx: Context) {
            wanted = false
            // Stopping the service between startForegroundService() and its startForeground() makes Android end the
            // app. A start on its way stops by itself once it is in the foreground (onStartCommand).
            if (starting) return
            runCatching { ctx.stopService(Intent(ctx, AliveService::class.java)) }
        }
    }
}
