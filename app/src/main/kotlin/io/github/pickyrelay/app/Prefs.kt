package io.github.pickyrelay.app

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.core.content.edit
import java.util.Locale

/**
 * What must be known before the first screen is drawn: the two choices of the settings screen that must survive a
 * restart (the theme and the language), and whether the first screens are over. Nothing here tells what is read or
 * where it is sent: that is stored wrapped (app/Relay).
 * The language is the same value as Android's own per-app language (Android 13 and later); on older
 * phones the app keeps it itself.
 */
class Prefs(context: Context) {
    private val store = context.applicationContext.getSharedPreferences("screen", Context.MODE_PRIVATE)
    private val appContext = context.applicationContext

    var theme: ThemeChoice
        get() = runCatching { ThemeChoice.valueOf(store.getString(KEY_THEME, null) ?: "") }.getOrDefault(ThemeChoice.System)
        set(value) = store.edit { putString(KEY_THEME, value.name) }

    /** The person went through the first screens once and reached home: the app opens with home from then on. */
    var started: Boolean
        get() = store.getBoolean(KEY_STARTED, false)
        set(value) = store.edit { putBoolean(KEY_STARTED, value) }

    /** Something the app reads came once: home no longer says it waits for the first alert. */
    var arrived: Boolean
        get() = store.getBoolean(KEY_ARRIVED, false)
        set(value) = store.edit { putBoolean(KEY_ARRIVED, value) }

    /** How many tests the person's server took ("1 test" on home, before anything else was sent). */
    var tests: Int
        get() = store.getInt(KEY_TESTS, 0)
        set(value) = store.edit { putInt(KEY_TESTS, value) }

    /** The language tag the person chose, or null to follow the phone. */
    var language: String?
        get() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val locales = appContext.getSystemService(LocaleManager::class.java).applicationLocales
                return if (locales.isEmpty) null else locales[0].toLanguageTag()
            }
            return store.getString(KEY_LANGUAGE, null)
        }
        set(value) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.getSystemService(LocaleManager::class.java).applicationLocales =
                    if (value == null) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(value)
            } else {
                store.edit { putString(KEY_LANGUAGE, value) }
            }
        }

    companion object {
        private const val KEY_THEME = "theme"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_STARTED = "started"
        private const val KEY_ARRIVED = "arrived"
        private const val KEY_TESTS = "tests"

        /** From Android 13 the system rebuilds the screen when the app's language changes. */
        val restartsItself: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

        /** The languages the app has texts for. The first one is used when the phone's language is not here. */
        val languages = listOf("en", "ko")

        /**
         * The language the app shows when it follows the phone, whatever the person chose for this app: the first
         * of the phone's languages that the app has texts for, and the first of [languages] when it has none.
         */
        fun phoneLanguage(context: Context): Locale {
            val phone = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.getSystemService(LocaleManager::class.java).systemLocales
            } else {
                Resources.getSystem().configuration.locales
            }
            for (i in 0 until phone.size()) {
                if (phone[i].language in languages) return Locale.forLanguageTag(phone[i].language)
            }
            return Locale.forLanguageTag(languages.first())
        }

        /** On phones before Android 13: wraps the context so that the chosen language is used. */
        fun wrap(base: Context): Context {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
            val tag = base.getSharedPreferences("screen", Context.MODE_PRIVATE).getString(KEY_LANGUAGE, null) ?: return base
            val config = Configuration(base.resources.configuration)
            config.setLocales(LocaleList(Locale.forLanguageTag(tag)))
            return base.createConfigurationContext(config)
        }
    }
}
