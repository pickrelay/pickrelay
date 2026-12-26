package io.github.pickyrelay.shots

import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import io.github.pickyrelay.BuildConfig
import io.github.pickyrelay.debug.GalleryActivity
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The list of design screens that comes with a debug build: every row opens a screen, and going back
 * returns to the list.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w412dp-h892dp-xhdpi")
class GalleryTest {
    @get:Rule
    val compose = createAndroidComposeRule<GalleryActivity>()

    @Test
    fun everyRowOpensAScreenAndBackReturns() {
        compose.waitForIdle()
        val density = compose.activity.resources.displayMetrics.density
        assertEquals(emptyList<String>(), compose.problems(density))
        val folder = File(System.getProperty("pickyrelay.shots.dir") ?: "build/shots", BuildConfig.EDITION).apply { mkdirs() }
        File(folder, "Gallery.png").outputStream().use { photograph(compose.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }

        val rows = compose.pressable().map { wordsOf(it) }
        assertTrue("The list should name every picture of the design, found ${rows.size}", rows.size >= Looks.design.size)
        for (index in rows.indices) {
            val row = compose.pressable()[index]
            compose.runOnIdle { row.config[SemanticsActions.OnClick].action?.invoke() }
            compose.waitForIdle()
            assertTrue("“${rows[index]}” should open a screen", compose.pressable().map { wordsOf(it) } != rows)
            // Some screens open on an inner step of their own (adding a recipe), which Back leaves first.
            var backs = 0
            while (compose.pressable().map { wordsOf(it) } != rows && backs < 4) {
                compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
                compose.waitForIdle()
                backs++
            }
            assertEquals("Back from “${rows[index]}” should return to the list", rows, compose.pressable().map { wordsOf(it) })
        }
    }
}
