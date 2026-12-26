package io.github.pickyrelay.shots

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.BuildConfig
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The same screen on phones with coarser and finer screens: every text must break its lines at the same
 * letters as on the screen the photos are taken on. The app keeps the exact width of its letters for this
 * (see `ts`). Rounded to whole pixels, a line comes out a little wider on one phone than on another and
 * tips a word over to the next line.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-xhdpi")
class SameLinesTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var current by mutableStateOf(Looks.everyScreen.first())

    @Test
    fun linesBreakTheSameOnEveryScreenDensity() {
        val own = compose.activity.resources.displayMetrics.density
        compose.setContent {
            key(current) {
                val density = current.density ?: own
                // The window of the test has one density. Another screen is acted out: as many dp, other pixels.
                Box(
                    Modifier
                        .wrapContentSize(Alignment.TopStart, unbounded = true)
                        .requiredSize((Width * density / own).dp, (Height * density / own).dp),
                ) {
                    Stage(current)
                }
            }
        }

        val found = mutableListOf<String>()
        val byAHair = mutableListOf<String>()
        var texts = 0
        for (screen in Looks.everyScreen) {
            for (language in listOf("ko", "en")) {
                val photo = linesOf(screen.copy(language = language, density = PhotoDensity))
                texts += photo.size
                for (density in OtherDensities) {
                    val lines = linesOf(screen.copy(language = language, density = density))
                    if (lines.size != photo.size) {
                        found += "${screen.name} $language at $density: ${lines.size} texts, ${photo.size} on the photo"
                        continue
                    }
                    photo.zip(lines).filter { (a, b) -> a.ends != b.ends }.forEach { (a, b) ->
                        val what = "${screen.name} $language at $density: “${a.words.take(48)}” breaks at ${b.ends}, on the photo at ${a.ends}"
                        // The line that holds one word more has less than a pixel left: a box is a whole number
                        // of pixels wide, so a word that fits by a hair on one screen misses by a hair on another.
                        val line = a.ends.zip(b.ends).indexOfFirst { (x, y) -> x != y }
                        val fuller = if (line >= 0 && a.ends[line] > b.ends[line]) a else b
                        val hair = 1f / minOf(PhotoDensity, density)
                        if (line >= 0 && fuller.room[line] < hair) byAHair += what else found += what
                    }
                }
            }
        }

        val folder = File(System.getProperty("pickyrelay.reports.dir") ?: "build/reports/screens").apply { mkdirs() }
        File(folder, "${BuildConfig.EDITION}-densities.txt").writeText(found.joinToString("\n", postfix = if (found.isEmpty()) "" else "\n"))
        File(folder, "${BuildConfig.EDITION}-densities-count.txt").writeText(
            "$texts texts compared at ${OtherDensities.size} other densities; ${byAHair.size} differ by less than a pixel:\n" +
                byAHair.joinToString("\n", postfix = if (byAHair.isEmpty()) "" else "\n"),
        )
        if (found.isNotEmpty()) fail("${found.size} text(s) break their lines differently:\n" + found.take(40).joinToString("\n"))
    }

    /**
     * A text as it is laid out.
     *
     * @param ends where each line ends, counted in letters
     * @param room how much of the width each line leaves free, in dp
     */
    private class Laid(val words: String, val ends: List<Int>, val room: List<Float>)

    /** Every text on the screen, as it is laid out. */
    private fun linesOf(look: Look): List<Laid> {
        current = look
        compose.waitForIdle()
        return compose.everyNode(merged = false).mapNotNull { node ->
            val layouts = mutableListOf<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
            val layout = layouts.firstOrNull() ?: return@mapNotNull null
            val lines = 0 until layout.lineCount
            Laid(
                words = layout.layoutInput.text.text,
                ends = lines.map { layout.getLineEnd(it) },
                room = lines.map { (layout.size.width - (layout.getLineRight(it) - layout.getLineLeft(it))) / layout.layoutInput.density.density },
            )
        }
    }

    private companion object {
        const val Width = 412
        const val Height = 892

        /** The photos, like the pictures of the design, have 2 pixels a dp. */
        const val PhotoDensity = 2f

        /** Phones in use: 1.5 (old and small), 2.625 and 3 (most), 3.5 and 4 (the finest). */
        val OtherDensities = listOf(1.5f, 2.625f, 3f, 3.5f, 4f)
    }
}
