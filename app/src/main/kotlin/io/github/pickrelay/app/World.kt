package io.github.pickrelay.app

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.pickrelay.BuildConfig

/** Which of the two apps this is. The Play edition never reads texts. */
object Edition {
    val isPlay: Boolean = BuildConfig.EDITION == "play"
    val readsTexts: Boolean = !isPlay
}

enum class ThemeChoice { System, Light, Dark }

/**
 * What the screens share: the two choices of the settings screen that change the whole app.
 * Everything else a screen shows at this stage is sample data that lives in that screen.
 *
 * @param prefs where the choices are kept; null in tests, where nothing is kept
 * @param onLanguageChanged called after the language was changed on a phone that does not restart the screen itself
 */
@Stable
class World(private val prefs: Prefs? = null, private val onLanguageChanged: () -> Unit = {}) {
    var theme by mutableStateOf(prefs?.theme ?: ThemeChoice.System)
        private set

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

    /** Back to what a freshly installed app does: it follows the phone ("delete everything and start over"). */
    fun reset() {
        chooseTheme(ThemeChoice.System)
        chooseLanguage(null)
    }
}

val LocalWorld = staticCompositionLocalOf<World> { error("No World") }
