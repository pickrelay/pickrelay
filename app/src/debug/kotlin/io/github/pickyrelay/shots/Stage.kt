package io.github.pickyrelay.shots

import android.content.res.Configuration
import android.os.LocaleList
import android.view.View
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.text.layoutDirection
import io.github.pickyrelay.app.PickApp
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.app.World
import java.util.Locale
import kotlin.math.roundToInt

/**
 * How a screen is shown in a test or in the list of screens: which screen, in which language, how large the text is, light or dark.
 *
 * @param name file name of the photo; the numbered names are the numbers of the design
 * @param density pixels per dp of the phone to act out; `null` is the screen the look is shown on
 */
data class Look(
    val name: String,
    val route: Route,
    val language: String = "ko",
    val fontScale: Float = 1f,
    val dark: Boolean = false,
    val density: Float? = null,
) {
    override fun toString(): String = name
}

/**
 * Shows [look] the way a phone with these settings would: language, text size and dark mode are set here, not on the test device.
 *
 * @param world what the screens share; null for the stage's own, which has no real app behind it (the samples of the
 *   design). A test of the real app gives one that has.
 */
@Composable
fun Stage(look: Look, world: World? = null) {
    val base = LocalContext.current
    val current = LocalConfiguration.current
    // Found through the activity, which the context made below no longer leads to: without it a screen that can ask
    // Android for a permission could not be shown here.
    val results = LocalActivityResultRegistryOwner.current
    val config = remember(look, current) {
        Configuration(current).apply {
            setLocales(LocaleList.forLanguageTags(look.language))
            fontScale = look.fontScale
            if (look.density != null) densityDpi = (look.density * 160).roundToInt()
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                (if (look.dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
        }
    }
    val context = remember(config) { base.createConfigurationContext(config) }
    val direction = if (Locale.forLanguageTag(look.language).layoutDirection == View.LAYOUT_DIRECTION_RTL) {
        LayoutDirection.Rtl
    } else {
        LayoutDirection.Ltr
    }
    val shared = listOfNotNull(
        LocalContext provides context,
        LocalConfiguration provides config,
        // Density(context) scales large text the way Android does (not in a straight line above 100%).
        LocalDensity provides Density(context),
        LocalLayoutDirection provides direction,
        results?.let { LocalActivityResultRegistryOwner provides it },
    )
    CompositionLocalProvider(*shared.toTypedArray()) {
        // The app follows the phone, as it does after a fresh install; light or dark comes from the configuration above.
        val own = remember(look) { World() }
        PickApp(start = look.route, world = world ?: own)
    }
}
