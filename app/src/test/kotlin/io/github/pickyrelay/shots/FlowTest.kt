package io.github.pickyrelay.shots

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.HomeState
import io.github.pickyrelay.app.Route
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Walks through the app the way a new person does: from the first screen after installing to Home,
 * by pressing what the screens offer. Runs for the edition under test (direct or Play).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-xhdpi")
class FlowTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val korean: Context by lazy {
        val config = Configuration(compose.activity.resources.configuration).apply { setLocales(LocaleList.forLanguageTags("ko")) }
        compose.activity.createConfigurationContext(config)
    }

    private fun word(id: Int): String = korean.getString(id)

    @Test
    fun firstInstallToHome() {
        start()
        press(R.string.main_start)
        // The suggested recipe of the sample country is the bank one, which asks which banks first.
        press(R.string.common_next)
        sees(R.string.dest_title)

        compose.onNode(hasSetTextAction()).performTextInput("example.com/hook")
        press(R.string.test_send)
        waitFor(R.string.common_next)
        sees(R.string.test_ok)
        press(R.string.common_next)

        // Turning on what is still off brings "Next".
        press(if (Edition.isPlay) R.string.perm_agree else R.string.perm_need_apps)
        press(R.string.common_next)
        sees(R.string.ready_title)

        press(R.string.common_home)
        sees(R.string.home_first)
        // Home is where the app ends: going back from here leaves the app instead of returning to the setup.
        assertFalse("Back at Home must leave the app", compose.activity.onBackPressedDispatcher.hasEnabledCallbacks())
        if (Edition.readsTexts) sees(R.string.common_texts) else notShown(R.string.common_texts)
    }

    @Test
    fun aFailedTestAndLaterStillLeadHome() {
        start()
        press(R.string.main_start)
        press(R.string.common_next)

        // The sample server answers "no such address" for this misspelling.
        compose.onNode(hasSetTextAction()).performTextInput("exmaple.com/hook")
        press(R.string.test_send)
        waitFor(R.string.test_later)
        press(R.string.test_later)

        press(R.string.perm_later)
        sees(R.string.home_no_apps)
        assertFalse("Back at Home must leave the app", compose.activity.onBackPressedDispatcher.hasEnabledCallbacks())

        if (!Edition.readsTexts) {
            // Never turned on: the button leads back to the screen that asks.
            press(R.string.common_turn_on)
            sees(R.string.perm_agree)
            assertTrue("Back must return to Home", compose.activity.onBackPressedDispatcher.hasEnabledCallbacks())
        } else {
            press(R.string.home_fix)
            sees(R.string.home_ok)
        }
    }

    @Test
    fun choosingByHand() {
        start()
        press(R.string.common_custom)
        // The same words are the button on the first screen and the title of the next one.
        compose.onNode(hasText(word(R.string.common_custom)) and hasClickAction().not()).assertExists()
        assertTrue("Back must return to the first screen", compose.activity.onBackPressedDispatcher.hasEnabledCallbacks())
    }

    @Test
    fun homeStaysTheOnlyHome() {
        // The first-day home opens "save first"; "go to home" there returns to that same home.
        compose.setContent { Stage(Look("flow", Route.Home(HomeState.Empty))) }
        compose.waitForIdle()
        sees(R.string.home_first)
        press(R.string.common_save_first)
        sees(R.string.saved_start)
        press(R.string.common_home)
        sees(R.string.home_first)
        assertFalse("Back at Home must leave the app", compose.activity.onBackPressedDispatcher.hasEnabledCallbacks())
    }

    @Test
    fun anAnsweredQuestionLeavesHome() {
        // Home says that a recipe wants to read more. Once the person answered, home no longer says so.
        compose.setContent { Stage(Look("flow", Route.Home(HomeState.RecipeAsks))) }
        compose.waitForIdle()
        // Without texts it asks about one place less: the other one is a text sender.
        val asks = if (Edition.readsTexts) 2 else 1
        val card = korean.resources.getQuantityString(R.plurals.home_update, asks).replace("{n}", asks.toString())
        compose.onNode(hasText(card) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        sees(R.string.update_title)

        // Nothing new is allowed: the button keeps things as they are and leads home.
        val keep = korean.resources.getQuantityString(R.plurals.update_keep, 3).substringBefore("{n}")
        compose.onNode(hasText(keep, substring = true) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        sees(R.string.home_ok)
        assertTrue("Home must no longer ask", compose.onAllNodes(hasText(card)).fetchSemanticsNodes().isEmpty())
        assertFalse("Back at Home must leave the app", compose.activity.onBackPressedDispatcher.hasEnabledCallbacks())
    }

    private fun start() {
        compose.setContent { Stage(Look("flow", Route.Main())) }
        compose.waitForIdle()
        sees(R.string.main_title)
    }

    private fun press(id: Int) {
        compose.onNode(hasText(word(id)) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    private fun sees(id: Int) {
        assertTrue("“${word(id)}” should be on the screen", compose.onAllNodes(hasText(word(id))).fetchSemanticsNodes().isNotEmpty())
    }

    private fun notShown(id: Int) {
        assertTrue("“${word(id)}” should not be on the screen", compose.onAllNodes(hasText(word(id))).fetchSemanticsNodes().isEmpty())
    }

    private fun waitFor(id: Int) {
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(word(id)) and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
    }
}
