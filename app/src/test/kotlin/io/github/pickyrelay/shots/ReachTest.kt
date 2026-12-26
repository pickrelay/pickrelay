package io.github.pickyrelay.shots

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import io.github.pickyrelay.BuildConfig
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.LocalWorld
import io.github.pickyrelay.app.NavHost
import io.github.pickyrelay.app.Navigator
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.app.Screen
import io.github.pickyrelay.app.World
import io.github.pickyrelay.ui.theme.PickTheme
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
 * Walks through the app the way presses lead. It starts at the first screen, presses everything on every
 * screen it reaches (and, where a press opens something on the same screen, everything that appeared), and
 * notes which screens that opens.
 *
 * In the Play edition no press may lead to the screens about texts: that edition reads none.
 * The screens reached, and the ones no press leads to, are written to build/reports/screens/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w412dp-h892dp-xhdpi")
class ReachTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var navigator by mutableStateOf(Navigator(Route.Main()))
    private var turn by mutableIntStateOf(0)

    @Test
    fun whereThePressesLead() {
        compose.setContent {
            key(turn) {
                PickTheme {
                    CompositionLocalProvider(LocalWorld provides remember { World() }) {
                        NavHost(navigator) { Screen(it) }
                    }
                }
            }
        }

        val how = LinkedHashMap<Route, String>()
        val waiting = ArrayDeque<Route>()
        fun note(route: Route, way: String) {
            if (route !in how) {
                how[route] = way
                waiting.add(route)
            }
        }
        note(Route.Main(), "the app starts here")

        var presses = 0
        while (waiting.isNotEmpty()) {
            val route = waiting.removeFirst()
            open(route)
            val first = compose.pressable().map { wordsOf(it) }
            for (i in first.indices) {
                open(route)
                val node = compose.pressable().getOrNull(i) ?: continue
                press(node)
                presses++
                navigator.routes.forEach { note(it, "$route, pressing “${first[i]}”") }
                if (navigator.routes != listOf(route)) continue

                // The press changed this screen instead of leaving it: press what it brought up as well.
                val second = compose.pressable().map { wordsOf(it) }
                val fresh = second.indices.filter { second[it] !in first }
                for (j in fresh) {
                    open(route)
                    press(compose.pressable().getOrNull(i) ?: break)
                    val inner = compose.pressable().getOrNull(j) ?: continue
                    if (wordsOf(inner) != second[j]) continue
                    press(inner)
                    presses++
                    navigator.routes.forEach { note(it, "$route, pressing “${first[i]}”, then “${second[j]}”") }
                }
            }
        }

        val reached = how.keys
        val never = Looks.everyScreen.filter { it.route !in reached }
        val report = buildString {
            appendLine("pressed $presses things; ${reached.size} screens reached")
            how.forEach { (route, way) -> appendLine("$route  <-  $way") }
            appendLine()
            appendLine("designed looks that no press leads to (${never.size}): they are opened from the list of screens of the debug build")
            never.forEach { appendLine("${it.name}  ${it.route}") }
        }
        File(System.getProperty("pickyrelay.reports.dir") ?: "build/reports/screens").apply { mkdirs() }
            .resolve("${BuildConfig.EDITION}-reach.txt").writeText(report)

        assertTrue("Only ${reached.size} screens were reached: the test no longer finds what can be pressed", reached.size >= 15)
        if (!Edition.readsTexts) {
            assertEquals("The Play edition must have no way to the screens about texts", emptyList<Route>(), reached.filter { it.isAboutTexts })
        } else {
            assertTrue("The edition that reads texts should reach the list of senders", reached.any { it is Route.Numbers })
        }
    }

    /** Shows [route] afresh, as the only screen of the pile. */
    private fun open(route: Route) {
        navigator = Navigator(route)
        turn++
        compose.waitForIdle()
    }

    private fun press(node: SemanticsNode) {
        compose.runOnIdle { node.config[SemanticsActions.OnClick].action?.invoke() }
        compose.waitForIdle()
        // Lets what a press starts come to its end (the acted test send takes 700 ms).
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }
}
