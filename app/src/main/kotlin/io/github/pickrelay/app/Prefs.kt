package io.github.pickrelay.app

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.core.content.edit
import java.util.Locale

/**
 * The two choices of the settings screen that must survive a restart: the theme and the language.
 * The language is the same value as Android's own per-app language (Android 13 and later); on older
 * phones the app keeps it itself.
 */
class Prefs(context: Context) {
    private val store = context.applicationContext.getSharedPreferences("screen", Context.MODE_PRIVATE)
    private val appContext = context.applicationContext

    var theme: ThemeChoice
        get() = runCatching { ThemeChoice.valueOf(store.getString(KEY_THEME, null) ?: "") }.getOrDefault(ThemeChoice.System)
        set(value) = store.edit { putString(KEY_THEME, value.name) }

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
