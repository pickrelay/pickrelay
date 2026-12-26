package io.github.pickyrelay.notify

import android.app.Notification
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.core.os.BundleCompat
import io.github.pickyrelay.store.JsonFile
import kotlinx.serialization.Serializable

/**
 * The names of the apps whose notifications were listed or kept, by package name (app-names.json, stored wrapped as
 * the log is, and only on this phone).
 */
@Serializable
data class AppNameList(val names: Map<String, String> = emptyMap())

/**
 * The names of other apps for the screens: "Example Bank", not "com.example.bank".
 *
 * Since Android 11 the phone tells an app only about some of the other apps, unless it asks to see them all, which
 * this app never does (no QUERY_ALL_PACKAGES, in either edition). A notification, though, carries what its app is, so
 * the name is learned from the notifications the reader lists or keeps, and from nothing else: an app whose
 * notifications are not read stays unknown.
 */
object AppNames {
    /** Notification.EXTRA_BUILDER_APPLICATION_INFO: the app that built the notification. Not in the SDK, but in every notification since Android 7. */
    private const val EXTRA_APP_INFO = "android.appInfo"

    /** The name [n] tells for the app [pkg] that posted it; null when it tells none. */
    fun from(context: Context, pkg: String, n: Notification?): String? = try {
        val extras = n?.extras
        val info = extras?.let { BundleCompat.getParcelable(it, EXTRA_APP_INFO, ApplicationInfo::class.java) }
        // The name is read from the app's own files, which needs no leave to see the app.
        // An app that shows another one's notification (a download manager) tells its own name: not taken.
        info?.takeIf { it.packageName == pkg }?.let { clean(it.loadLabel(context.packageManager), pkg) }
    } catch (e: RuntimeException) {
        // A notification of another app can hold anything.
        null
    }

    /**
     * Remembers the name of the app [pkg] from its notification [n], the first time one of its notifications is taken.
     * A name that changes later (the app was renamed, the phone's language changed) stays as it was first seen.
     *
     * @throws io.github.pickyrelay.security.BoxUnavailable when [file] cannot be read or written just now
     */
    suspend fun learn(context: Context, file: JsonFile<AppNameList>, pkg: String, n: Notification?) {
        if (pkg in file.read().names) return
        val name = from(context, pkg, n) ?: return
        file.update { if (pkg in it.names) it else it.copy(names = it.names + (pkg to name)) }
    }

    /**
     * The name to show for the app [pkg]: what the phone tells now (in the phone's language), else what a notification
     * told ([learned]), else the package name itself.
     */
    fun show(context: Context, pkg: String, learned: Map<String, String>): String =
        fromPhone(context, pkg) ?: learned[pkg] ?: pkg

    /** What the phone tells about [pkg]; null for an app it does not show to this app, or one that is gone. */
    private fun fromPhone(context: Context, pkg: String): String? = try {
        val pm = context.packageManager
        clean(pm.getApplicationInfo(pkg, 0).loadLabel(pm), pkg)
    } catch (e: PackageManager.NameNotFoundException) {
        null
    } catch (e: RuntimeException) {
        null
    }

    /** A label that is empty, or only the package name again (what Android gives when it finds no name), is no name. */
    private fun clean(label: CharSequence?, pkg: String): String? =
        label?.toString()?.trim()?.takeIf { it.isNotEmpty() && it != pkg }
}
