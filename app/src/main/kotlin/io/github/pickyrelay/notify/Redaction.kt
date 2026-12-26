package io.github.pickyrelay.notify

import android.annotation.SuppressLint
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * Tells whether Android hid a notification's words from this reader.
 *
 * From Android 15, when a notification holds something sensitive (a one-time code, and more: Android decides), Android
 * gives a notification reader it does not trust a copy instead: the app's name as the title, and one fixed line of its
 * own in place of the words. The line always takes the place of the plain text, and of the messages of a conversation.
 * It takes the place of the expanded text only where that part of Android is turned on (the flag
 * redactSensitiveNotificationsBigTextStyle); elsewhere the copy still carries the old expanded text, so the plain text
 * is the sign to go by. In English the line is "Sensitive notification content hidden"; Android writes it in the
 * phone's language. Android 16 also hides one-time codes this way, by a setting that is on unless changed. This app is
 * not trusted for that: trust comes from a permission only system apps get, the platform's signature, an app-op
 * (RECEIVE_SENSITIVE_NOTIFICATIONS) that only the system or a computer connected over adb turns on, or a paired
 * companion device such as a watch, which this app does not use. A trusted reader gets the real words, and then
 * nothing here counts as hidden. The notifications showing when the reader asks for them are hidden the same way.
 *
 * Android marks this nowhere an app can read, so the line itself is the sign: the words opened from the notification
 * are compared with the system's line, looked up by its name while the app runs. When this phone has no such line,
 * nothing counts as hidden. Before Android 15 nothing is hidden this way.
 *
 * Android builds the line with its own resources, so it follows the phone's language, not the language chosen for this
 * app (Android 13 and later apply that one to the app's own process). The line is looked up in both, and kept until
 * either language changes.
 *
 * Sources, read from Android 15 and 16 (LineageOS mirrors of AOSP):
 * - NotificationManagerService, NotificationListeners.redactStatusBarNotification and isAppTrustedNotificationListenerService
 *   (flag redactSensitiveNotificationsFromUntrustedListeners; Android 16 adds the setting
 *   Settings.Global.REDACT_OTP_NOTIFICATIONS_FROM_UNTRUSTED_LISTENERS):
 *   https://github.com/LineageOS/android_frameworks_base/blob/lineage-22.2/services/core/java/com/android/server/notification/NotificationManagerService.java
 *   https://github.com/LineageOS/android_frameworks_base/blob/lineage-23.0/services/core/java/com/android/server/notification/NotificationManagerService.java
 * - The line, redacted_notification_message:
 *   https://github.com/LineageOS/android_frameworks_base/blob/lineage-22.2/core/res/res/values/strings.xml
 * - https://developer.android.com/about/versions/15/behavior-changes-all
 */
object Redaction {
    private const val NAME = "redacted_notification_message"

    /** The system's line in the languages of [locales] (the phone's, then the app's), without spaces at the ends. */
    private class Lines(val locales: String, val lines: Set<String>)

    @Volatile
    private var known: Lines? = null

    /** The line's id; 0 when this phone has none, -1 before it was looked up. */
    @Volatile
    private var knownId = -1

    /** Whether [text], the words opened from a notification, is the line Android puts in place of hidden words. */
    fun hidden(context: Context, text: String?): Boolean = line(context, text) != null

    /**
     * The first of [texts], words opened from one notification, that is the line Android puts in place of hidden words;
     * null when none is. The system's line is looked up once for all of them.
     */
    fun line(context: Context, vararg texts: String?): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return null
        if (texts.all { it.isNullOrBlank() }) return null
        val lines = lines(context)
        return texts.firstOrNull { matches(it, lines) }
    }

    /** Whether [text] is one of [lines], spaces at the ends aside. */
    fun matches(text: String?, lines: Set<String>): Boolean {
        val t = text?.trim()
        return !t.isNullOrEmpty() && t in lines
    }

    /** The system's line as this phone writes it; empty when it cannot be known, so that nothing counts as hidden. */
    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    internal fun lines(context: Context): Set<String> = runCatching { lookUp(context) }.getOrDefault(emptySet())

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun lookUp(context: Context): Set<String> {
        val system = Resources.getSystem()
        val id = lineId(system)
        if (id == 0) return emptySet()
        // The phone's languages, whatever was chosen for this app.
        val phone = runCatching { context.getSystemService(LocaleManager::class.java)?.systemLocales }.getOrNull()
        val locales = "${phone?.toLanguageTags()}|${system.configuration.locales.toLanguageTags()}"
        known?.let { if (it.locales == locales) return it.lines }

        val found = HashSet<String>()
        runCatching { system.getString(id) }.getOrNull()?.let { found += it }
        if (phone != null && !phone.isEmpty) {
            val config = Configuration(context.resources.configuration).apply { setLocales(phone) }
            runCatching { context.createConfigurationContext(config).resources.getString(id) }.getOrNull()?.let { found += it }
        }
        val lines = found.map { it.trim() }.filterTo(HashSet()) { it.isNotEmpty() }
        // Nothing found is not kept: the next notification looks again.
        if (lines.isNotEmpty()) known = Lines(locales, lines)
        return lines
    }

    // The line is not public, so it has no id an app can name in its code: it is found by its name.
    @SuppressLint("DiscouragedApi")
    private fun lineId(system: Resources): Int {
        knownId.takeIf { it >= 0 }?.let { return it }
        return system.getIdentifier(NAME, "string", "android").also { knownId = it }
    }
}
