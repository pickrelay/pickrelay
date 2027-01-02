package io.github.pickyrelay.app

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.pickyrelay.BuildConfig

/** Which of the two apps this is. */
object Edition {
    val isPlay: Boolean = BuildConfig.EDITION == "play"

    /**
     * Whether this app reads texts: both editions do. Google Play has allowed it since version 0.2.0 (2026-12-30);
     * before that its edition read app notifications only. The screens still ask, and know what to show without texts:
     * that goes when it is decided what becomes of the direct edition (docs/구상.md §7-1).
     */
    val readsTexts: Boolean = true
}

enum class ThemeChoice { System, Light, Dark }

/**
 * What the screens share: the two choices of the settings screen that change the whole app, and the real app behind
 * the screens ([live]).
 *
 * @param prefs where the choices are kept; null in tests, where nothing is kept
 * @param onLanguageChanged called after the language was changed on a phone that does not restart the screen itself
 * @param live what the person chose and what was read, kept and sent. Null on a stage (the gallery, the pictures and
 *   the tests of the screens): every screen then shows the samples of the design, and its buttons only act
 */
@Stable
class World(private val prefs: Prefs? = null, private val onLanguageChanged: () -> Unit = {}, val live: Live? = null) {
    var theme by mutableStateOf(prefs?.theme ?: ThemeChoice.System)
        private set

    /** The person went through the first screens once: the app opens with home from then on. */
    val started: Boolean get() = prefs?.started == true

    /** Home was reached: the first screens are over. */
    fun markStarted() {
        if (prefs?.started == false) {
            prefs.started = true
            live?.reachedHome()
        }
    }

    /** Something the app reads came once (it stays so when the log is deleted). */
    val arrived: Boolean get() = prefs?.arrived == true

    fun markArrived() {
        if (prefs?.arrived == false) prefs.arrived = true
    }

    /** How many tests the person's server took. */
    val tests: Int get() = prefs?.tests ?: 0

    /** The person's server took a test. */
    fun countTest() {
        if (prefs != null) prefs.tests += 1
    }

    /** The language tag the person chose ("ko", "en"), or null to follow the phone. */
    var language by mutableStateOf(prefs?.language)
        private set

    fun chooseTheme(choice: ThemeChoice) {
        theme = choice
        prefs?.theme = choice
    }

    fun chooseLanguage(tag: String?) {
        if (tag == language) return
        language = tag
        prefs?.language = tag
        onLanguageChanged()
    }

    /**
     * Back to what a freshly installed app does: it follows the phone, and opens with its first screen again ("delete
     * everything and start over").
     */
    fun reset() {
        prefs?.started = false
        prefs?.arrived = false
        prefs?.tests = 0
        chooseTheme(ThemeChoice.System)
        chooseLanguage(null)
    }
}

val LocalWorld = staticCompositionLocalOf<World> { error("No World") }
