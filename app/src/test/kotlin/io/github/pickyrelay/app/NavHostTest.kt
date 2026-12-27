package io.github.pickyrelay.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import io.github.pickyrelay.ui.theme.PickTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What a screen remembers (how far it was scrolled, what was typed into it), and for how long. A screen below
 * keeps it while it waits. A screen that was left takes it along: one opened later is a new screen and starts
 * with nothing, also after Android built everything anew (which it does when the phone is turned or the
 * language is changed).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w412dp-h892dp-xhdpi")
class NavHostTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val android = StateRestorationTester(compose)
    private lateinit var nav: Navigator

    @Test
    fun aScreenBelowKeepsWhatItRemembered() {
        android.setContent { Pile(Route.About) }
        press()
        open(Route.Privacy)
        sees("Privacy: fresh")
        press()

        rebuild()
        sees("Privacy: used")
        back()
        sees("About: used")
    }

    @Test
    fun aScreenOpenedAfterTheRebuildStartsWithNothing() {
        android.setContent { Pile(Route.About) }
        open(Route.Privacy)
        press()
        back()

        rebuild()
        open(Route.Privacy)
        sees("Privacy: fresh")
    }

    /** Seen on a phone: after the language was changed, the privacy policy opened in the middle of its text. */
    @Test
    fun thePolicyOpenedAgainAfterTheRebuildStartsAtTheTop() {
        android.setContent {
            PickTheme {
                CompositionLocalProvider(LocalWorld provides remember { World() }) {
                    nav = rememberNavigator(Route.About)
                    NavHost(nav) { Screen(it) }
                }
            }
        }
        open(Route.Privacy)
        compose.onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 600f) }
        compose.mainClock.advanceTimeBy(1_000)
        assertTrue("The policy should be longer than the screen, and scrolled by now", scrolled() > 0f)
        back()

        rebuild()
        open(Route.Privacy)
        assertEquals(0f, scrolled())
    }

    /** What a screen that was left remembered is not handed to Android to keep: it would only pile up there. */
    @Test
    fun whatAScreenThatWasLeftRememberedIsNotKept() {
        val handed = SaveableStateRegistry(restoredValues = null) { true }
        compose.setContent {
            CompositionLocalProvider(LocalSaveableStateRegistry provides handed) { Pile(Route.About) }
        }
        press()
        open(Route.Privacy)
        press()
        open(Route.License(0))
        assertTrue("A screen that waits below is kept", "Privacy: used" in kept(handed))

        // Two screens leave at once: the one on top and the one that waited below it.
        compose.runOnIdle { nav.backTo(Route.About) }
        assertFalse("Privacy: used" in kept(handed))
        assertTrue("About: used" in kept(handed))
    }

    /** Android may ask for what to keep at any moment, also before the pile was drawn again without a screen that just left. */
    @Test
    fun aScreenThatLeftJustBeforeTheRebuildIsNotKeptAfterIt() {
        var handed = SaveableStateRegistry(restoredValues = null) { true }
        var built by mutableStateOf(true)
        compose.setContent {
            if (built) {
                CompositionLocalProvider(LocalSaveableStateRegistry provides handed) { Pile(Route.About) }
            }
        }
        press()
        open(Route.Privacy)
        press()

        // The screen leaves, and in the same moment Android takes what there is to keep and builds everything anew.
        compose.runOnUiThread {
            nav.back()
            val atThatMoment = handed.performSave()
            assertTrue("The screen that just left is still among what Android is handed", "Privacy: used" in atThatMoment.toString())
            handed = SaveableStateRegistry(atThatMoment) { true }
            built = false
        }
        compose.waitForIdle()
        compose.runOnUiThread { built = true }
        compose.waitForIdle()
        sees("About: used")
        assertFalse("Privacy: used" in kept(handed))
    }

    /** The pile, with screens that remember whether they were pressed the way a real one remembers its place. */
    @Composable
    private fun Pile(start: Route) {
        nav = rememberNavigator(start)
        NavHost(nav) { route ->
            var memory by rememberSaveable { mutableStateOf("$route: fresh") }
            BasicText(memory, Modifier.clickable { memory = "$route: used" })
        }
    }

    private fun open(route: Route) {
        compose.runOnIdle { nav.go(route) }
        compose.waitForIdle()
    }

    private fun back() {
        compose.runOnIdle { nav.back() }
        compose.waitForIdle()
    }

    private fun press() {
        compose.onNode(hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    /** What Android does when the phone is turned or the language is changed: it keeps what it is handed and builds everything anew. */
    private fun rebuild() {
        android.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
    }

    private fun sees(text: String) {
        compose.onNode(hasText(text)).assertExists()
    }

    private fun scrolled(): Float =
        compose.onNode(hasScrollAction()).fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

    private fun kept(handed: SaveableStateRegistry): String = compose.runOnIdle { handed.performSave().toString() }
}
