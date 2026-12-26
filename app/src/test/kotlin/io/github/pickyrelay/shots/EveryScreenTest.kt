package io.github.pickyrelay.shots

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import io.github.pickyrelay.BuildConfig
import java.io.File
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Looks at every screen the way a careful person would (see [problems]), in both languages, at the largest
 * text size and on smaller phones. It then presses everything that can be pressed, one thing at a time,
 * and looks again. What it finds is also written to build/reports/screens/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class EveryScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var current by mutableStateOf(Looks.everyScreen.first())
    private var turn by mutableIntStateOf(0)
    private var shown = false

    @Test
    @Config(qualifiers = "w412dp-h892dp-xhdpi")
    fun usualSize() = lookAtAll("usual", listOf("ko" to 1f, "en" to 1f))

    @Test
    @Config(qualifiers = "w412dp-h1784dp-xhdpi")
    fun largestText() = lookAtAll("largest", listOf("ko" to 2f, "en" to 2f))

    /** The most common phone width in the world, and a text size many people choose. */
    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun commonPhone() = lookAtAll("common", listOf("ko" to 1f, "en" to 1f, "ko" to 1.3f, "en" to 1.3f))

    /** The hardest case that is still common: a phone of the usual width with the largest text. */
    @Test
    @Config(qualifiers = "w360dp-h1600dp-xhdpi")
    fun commonPhoneLargestText() = lookAtAll("common-largest", listOf("ko" to 2f, "en" to 2f))

    /** The narrowest phones still in use. */
    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun narrowPhone() = lookAtAll("narrow", listOf("ko" to 1f, "en" to 1f))

    @Test
    @Config(qualifiers = "w412dp-h892dp-xhdpi")
    fun pressEverythingKorean() = pressAll("press-ko", "ko", 1f)

    @Test
    @Config(qualifiers = "w412dp-h1784dp-xhdpi")
    fun pressEverythingEnglishLarge() = pressAll("press-en-large", "en", 2f)

    /** Everything pressed once more in the hardest case, where what a press opens has the least room. */
    @Test
    @Config(qualifiers = "w360dp-h1600dp-xhdpi")
    fun pressEverythingCommonPhoneLargestText() = pressAll("press-common-largest", "ko", 2f)

    /** And in English, whose words are longer: a field opened by a press keeps room for the words in it. */
    @Test
    @Config(qualifiers = "w360dp-h1600dp-xhdpi")
    fun pressEverythingCommonPhoneLargestTextEnglish() = pressAll("press-common-largest-en", "en", 2f)

    private fun lookAtAll(report: String, looks: List<Pair<String, Float>>) {
        val found = LinkedHashSet<String>()
        for ((language, scale) in looks) {
            for (screen in screens()) {
                show(screen.copy(language = language, fontScale = scale))
                inspect().forEach { found += "${screen.name} $language ×$scale | $it" }
            }
        }
        finish(report, found)
    }

    private fun pressAll(report: String, language: String, scale: Float) {
        val found = LinkedHashSet<String>()
        val seen = HashSet<String>()
        var presses = 0
        for (screen in screens()) {
            val look = screen.copy(language = language, fontScale = scale)
            show(look)
            val count = compose.pressable().size
            for (index in 0 until count) {
                show(look)
                val node = compose.pressable().getOrNull(index) ?: continue
                val label = wordsOf(node)
                try {
                    compose.runOnIdle { node.config[SemanticsActions.OnClick].action?.invoke() }
                    presses++
                    compose.waitForIdle()
                    // Lets what a press starts come to its end (the acted test send takes 700 ms).
                    compose.mainClock.advanceTimeBy(1_000)
                    compose.waitForIdle()
                } catch (broken: Throwable) {
                    throw AssertionError("${screen.name} ($language ×$scale) broke after pressing “$label”", broken)
                }
                // A problem of the screen itself is reported once, not after every press.
                inspect().filter { seen.add("${screen.name}|$it") }.forEach { found += "${screen.name} $language ×$scale, after “$label” | $it" }
            }
        }
        reportFolder().resolve("${BuildConfig.EDITION}-$report-count.txt").writeText("pressed $presses things on ${screens().size} screens\n")
        if (screens().size == Looks.everyScreen.size && presses < 200) fail("Only $presses things were pressed: the test no longer finds what can be pressed")
        finish(report, found)
    }

    private fun screens(): List<Look> {
        val only = System.getProperty("pickyrelay.shots.only").orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
        return Looks.everyScreen.filter { look -> only.isEmpty() || only.any { look.name.contains(it, ignoreCase = true) } }
    }

    /** Shows [look] afresh, as if the screen had just been opened. */
    private fun show(look: Look) {
        current = look
        turn++
        if (!shown) {
            shown = true
            compose.setContent { key(turn) { Stage(current) } }
        }
        compose.waitForIdle()
    }

    private fun inspect(): List<String> = compose.problems(compose.activity.resources.displayMetrics.density)

    private fun reportFolder(): File = File(System.getProperty("pickyrelay.reports.dir") ?: "build/reports/screens").apply { mkdirs() }

    private fun finish(report: String, found: Set<String>) {
        File(reportFolder(), "${BuildConfig.EDITION}-$report.txt").writeText(found.joinToString("\n", postfix = if (found.isEmpty()) "" else "\n"))
        if (found.isNotEmpty()) fail("${found.size} problem(s):\n" + found.take(40).joinToString("\n"))
    }
}
