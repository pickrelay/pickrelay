package io.github.pickyrelay.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.ui.kit.PickInput
import io.github.pickyrelay.ui.kit.PickScaffold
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
 * The frame of every screen ([PickScaffold]) while the room under it changes.
 *
 * Seen on a phone (2026-12-28): on the screen that changes the server address the keyboard went away after the
 * first letter and did not come back. With the keyboard up, the buttons at the bottom took more than 40% of the
 * room that was left; the frame then stops pinning them, and it built the whole content anew to do so — the field
 * that was being typed into was a new one, without the cursor.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w412dp-h892dp-xhdpi")
class ScaffoldTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** How many times the content of the frame was built from nothing. */
    private var built = 0

    @Test
    fun theFieldBeingTypedIntoStaysWhenTheButtonsStopBeingPinned() {
        var room by mutableStateOf(800.dp)
        compose.setContent { Frame(room) }
        field().performSemanticsAction(SemanticsActions.RequestFocus)
        field().assertIsFocused()
        assertTrue("With room to spare the buttons are pinned under the content", pinned())

        // The keyboard comes up: the buttons are now more than 40% of the room that is left.
        compose.runOnIdle { room = 400.dp }
        compose.waitForIdle()
        assertFalse("With little room the buttons come at the end of the content", pinned())
        field().assertIsFocused()
        // The cursor of a field that was given the focus without a press is at its start.
        field().performTextInput("d")
        field().assertTextEquals("dabc")

        // The keyboard goes away again.
        compose.runOnIdle { room = 800.dp }
        compose.waitForIdle()
        assertTrue(pinned())
        field().assertIsFocused()
        field().assertTextEquals("dabc")
        assertEquals("The content is built once, however the room changes", 1, built)
    }

    /** A frame in a room of [room]: a field, and buttons 236dp high (200, and the 36 the frame keeps free around them). */
    @Composable
    private fun Frame(room: Dp) {
        PickTheme {
            Box(Modifier.size(360.dp, room)) {
                PickScaffold(bottomBar = { BasicText("Buttons", Modifier.height(200.dp)) }) {
                    remember { built++ }
                    var typed by remember { mutableStateOf("abc") }
                    PickInput(value = typed, onValueChange = { typed = it }, label = "Address")
                }
            }
        }
    }

    private fun field() = compose.onNode(hasContentDescription("Address"))

    /** Buttons that are not pinned scroll with the content. */
    private fun pinned(): Boolean =
        compose.onAllNodes(hasText("Buttons") and hasAnyAncestor(hasScrollAction())).fetchSemanticsNodes().isEmpty()
}
