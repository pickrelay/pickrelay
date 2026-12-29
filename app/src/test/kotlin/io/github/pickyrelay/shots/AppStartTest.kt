package io.github.pickyrelay.shots

import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.core.view.WindowCompat
import io.github.pickyrelay.MainActivity
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Prefs
import io.github.pickyrelay.app.ThemeChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Starts the app the way a phone does: the real first activity, not a stage built for a test. It must come up
 * with the first screen, take a press, and still be at the same place after Android builds the activity anew
 * (which it does when the phone is turned or its settings change).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-rKR-w412dp-h892dp-xhdpi")
class AppStartTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun word(id: Int): String = compose.activity.getString(id)

    @Test
    fun startsOnTheFirstScreenAndKeepsItsPlace() {
        sees(R.string.main_title)

        compose.onNode(hasText(word(R.string.main_start)) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        sees(R.string.recipe_banks_title)

        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        sees(R.string.recipe_banks_title)
        assertTrue(
            "the first screen must not come back",
            compose.onAllNodes(hasText(word(R.string.main_title))).fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun theClockOfThePhoneIsSeenOnTheLookChosenForTheApp() {
        // The phone is light here.
        assertTrue("dark signs on a light app", darkSigns())
        choose(ThemeChoice.Dark)
        assertFalse("light signs on a dark app", darkSigns())
        choose(ThemeChoice.System)
        assertTrue(darkSigns())
    }

    @Test
    @Config(qualifiers = "+night")
    fun theClockOfADarkPhoneIsSeenOnALightApp() {
        assertFalse(darkSigns())
        choose(ThemeChoice.Light)
        assertTrue("dark signs on a light app", darkSigns())
    }

    private fun choose(theme: ThemeChoice) {
        Prefs(compose.activity).theme = theme
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
    }

    private fun darkSigns(): Boolean {
        compose.waitForIdle()
        val window = compose.activity.window
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        assertEquals(bars.isAppearanceLightStatusBars, bars.isAppearanceLightNavigationBars)
        return bars.isAppearanceLightStatusBars
    }

    /** The real app reads its recipe list and what was chosen off the screen's thread: the screen follows a moment later. */
    private fun sees(id: Int) {
        val shown = { compose.onAllNodes(hasText(word(id))).fetchSemanticsNodes().isNotEmpty() }
        try {
            compose.waitUntil(10_000) {
                shadowOf(Looper.getMainLooper()).idle()
                shown()
            }
        } catch (e: ComposeTimeoutException) {
            // Said below, in words.
        }
        assertTrue("“${word(id)}” should be on the screen", shown())
    }
}
