package io.github.pickyrelay.app

import androidx.compose.runtime.saveable.SaverScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pile of screens: going on, going back, and the ways that lead home. */
class NavigatorTest {
    @Test
    fun backLeavesTheScreenOnTopAndStopsAtTheLastOne() {
        val nav = Navigator(Route.Main())
        nav.go(Route.Pick)
        assertTrue(nav.back())
        assertEquals(listOf<Route>(Route.Main()), nav.routes)
        assertFalse("The only screen cannot be left", nav.back())
    }

    @Test
    fun homeBelowIsFoundWhateverItHasToSay() {
        // The first-day home, then the screens the person opened from it.
        val nav = Navigator(Route.Home(HomeState.Empty))
        nav.go(Route.Keep(empty = true))
        nav.backToHome()
        assertEquals("No second home may be put on the pile", listOf<Route>(Route.Home(HomeState.Empty)), nav.routes)
    }

    @Test
    fun homeBelowStopsAskingOnceItWasAnswered() {
        val nav = Navigator(Route.Home(HomeState.RecipeAsks))
        nav.go(Route.RecipeUpdate)
        nav.backToHome { if (it.state == HomeState.RecipeAsks) it.copy(state = HomeState.Normal) else it }
        assertEquals(listOf<Route>(Route.Home()), nav.routes)
    }

    @Test
    fun anotherHomeBelowStaysAsItIs() {
        // The question can also be opened from "my contributions", with a home below that says something else.
        val nav = Navigator(Route.Home(HomeState.Empty))
        nav.go(Route.Settings)
        nav.go(Route.MyDonations)
        nav.go(Route.RecipeUpdate)
        nav.backToHome { if (it.state == HomeState.RecipeAsks) it.copy(state = HomeState.Normal) else it }
        assertEquals(listOf<Route>(Route.Home(HomeState.Empty)), nav.routes)
    }

    @Test
    fun withoutAHomeBelowHomeBecomesTheOnlyScreen() {
        val nav = Navigator(Route.RecipeUpdate)
        nav.backToHome()
        assertEquals(listOf<Route>(Route.Home()), nav.routes)
    }

    @Test
    fun aChangedHomeIsANewScreen() {
        // What the old home remembered (a pause, an open row) does not belong to the new one.
        val nav = Navigator(Route.Home(HomeState.RecipeAsks))
        val before = nav.top.id
        nav.go(Route.RecipeUpdate)
        nav.backToHome { it.copy(state = HomeState.Normal) }
        assertTrue(nav.top.id != before)
    }

    @Test
    fun afterARebuildANewScreenGetsANumberNoScreenHadBefore() {
        // With the number of a screen that was left, it would begin with what that screen remembered.
        val nav = Navigator(Route.Settings)
        nav.go(Route.About)
        nav.go(Route.Privacy)
        val left = nav.top.id
        nav.back()

        val rebuilt = rebuilt(nav)
        assertEquals(nav.routes, rebuilt.routes)
        rebuilt.go(Route.Privacy)
        assertTrue(rebuilt.top.id != left)
    }

    /** The pile as it is after Android built everything anew (the phone was turned, or the language changed). */
    private fun rebuilt(nav: Navigator): Navigator = with(Navigator.Saver) {
        restore(SaverScope { true }.save(nav)!!)!!
    }
}
