package io.github.pickyrelay.shots

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import io.github.pickyrelay.BuildConfig
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Takes a photo of every picture of the design, in the same size (412dp wide, two pixels per dp), so that the
 * two can be laid side by side. The photos go to build/shots/<edition>/ and are never part of the repository.
 *
 * Run one group with: ./gradlew :app:testDirectDefaultDebugUnitTest --tests '*ShotsTest*'
 * and narrow it with -Ppickyrelay.shots=Main,Home (names that contain one of the words).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ShotsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    @Config(qualifiers = "w412dp-h892dp-xhdpi")
    fun height892() = take(892)

    @Test
    @Config(qualifiers = "w412dp-h1176dp-xhdpi")
    fun height1176() = take(1176)

    @Test
    @Config(qualifiers = "w412dp-h1310dp-xhdpi")
    fun height1310() = take(1310)

    @Test
    @Config(qualifiers = "w412dp-h1372dp-xhdpi")
    fun height1372() = take(1372)

    @Test
    @Config(qualifiers = "w412dp-h1994dp-xhdpi")
    fun height1994() = take(1994)

    /**
     * Every screen in the looks the design has no picture of: English and dark at the usual size, and the
     * largest text in both languages on a window tall enough to show what would otherwise need scrolling.
     * Only with -Ppickyrelay.sets=1; the photos go to build/shots/<edition>/sets/<look>/.
     */
    @Test
    @Config(qualifiers = "w412dp-h892dp-xhdpi")
    fun sets() = takeSets(
        "en" to { look -> look.copy(language = "en") },
        "ko-dark" to { look -> look.copy(dark = true) },
        "en-dark" to { look -> look.copy(language = "en", dark = true) },
    )

    @Test
    @Config(qualifiers = "w412dp-h1784dp-xhdpi")
    fun setsLarge() = takeSets(
        "ko-large" to { look -> look.copy(fontScale = 2f) },
        "en-large" to { look -> look.copy(language = "en", fontScale = 2f) },
        // A size between the two the design draws: what the rules for large text do on the way there.
        "ko-130" to { look -> look.copy(fontScale = 1.3f) },
    )

    private fun takeSets(vararg sets: Pair<String, (Look) -> Look>) {
        if (System.getProperty("pickyrelay.shots.sets").isNullOrEmpty()) return
        val only = System.getProperty("pickyrelay.shots.only").orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val screens = Looks.everyScreen.filter { look -> only.isEmpty() || only.any { look.name.contains(it, ignoreCase = true) } }
        if (screens.isEmpty()) return
        val root = File(File(System.getProperty("pickyrelay.shots.dir") ?: "build/shots", BuildConfig.EDITION), "sets")

        var current by mutableStateOf(screens.first())
        compose.setContent { key(current) { Stage(current) } }
        for ((set, change) in sets) {
            val folder = File(root, set).apply { mkdirs() }
            if (only.isEmpty()) folder.keepOnly(screens.map { it.name })
            for (screen in screens) {
                current = change(screen)
                compose.waitForIdle()
                val bitmap = photograph(compose.activity)
                File(folder, "${screen.name}.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }

    /** Removes the photos of screens that are no longer taken, so that an old photo is never mistaken for a new one. */
    private fun File.keepOnly(names: List<String>) {
        listFiles { file -> file.isFile && file.extension == "png" && file.nameWithoutExtension !in names }?.forEach { it.delete() }
    }

    private fun take(height: Int) {
        val only = System.getProperty("pickyrelay.shots.only").orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val looks = Looks.ofDesign(height).filter { look -> only.isEmpty() || only.any { look.name.contains(it, ignoreCase = true) } }
        if (looks.isEmpty()) return
        val folder = File(System.getProperty("pickyrelay.shots.dir") ?: "build/shots", BuildConfig.EDITION).apply { mkdirs() }
        if (only.isEmpty()) folder.keepOnly(Looks.ofDesign.map { it.name })

        var current by mutableStateOf(looks.first())
        compose.setContent { key(current) { Stage(current) } }
        for (look in looks) {
            current = look
            compose.waitForIdle()
            val bitmap = photograph(compose.activity)
            File(folder, "${look.name}.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
