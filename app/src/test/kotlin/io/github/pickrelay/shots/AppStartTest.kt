package io.github.pickrelay.shots

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import io.github.pickrelay.MainActivity
import io.github.pickrelay.R
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Starts the app the way a phone does: the real first activity, not a stage built for a test. It must come up
 * with the first screen, take a press, and still be at the same place after Android builds the activity anew
 * (which it does when the phone is turned or its settings change).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w412dp-h892dp-xhdpi")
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

    private fun sees(id: Int) {
        assertTrue("“${word(id)}” should be on the screen", compose.onAllNodes(hasText(word(id))).fetchSemanticsNodes().isNotEmpty())
    }
}
