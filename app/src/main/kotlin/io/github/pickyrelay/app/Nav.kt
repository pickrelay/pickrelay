package io.github.pickyrelay.app

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.staticCompositionLocalOf
import java.io.Serializable

/**
 * Where the person is in the app. A route names a screen and, when the design shows the screen in several
 * starting states, which one. Routes are plain values, so a test can open any screen directly.
 */
sealed interface Route : Serializable {
    // First run, in order (screens 1 to 5 of the design).
    data class Main(val simCountry: String = "KR", val pickingCountry: Boolean = false) : Route
    /** @param id the recipe chosen on the first screen of the real app; null on a stage, which shows the design's bank recipe */
    data class Recipe(val id: String? = null) : Route
    data class Destination(val start: DestinationStart = DestinationStart.Plain, val edit: Boolean = false) : Route
    data object Permission : Route
    data object Ready : Route

    // Home and what it leads to.
    /** @param recipes how many recipes the sample person uses (more than one makes the "recipes" line longer) */
    data class Home(val state: HomeState = HomeState.Normal, val recipes: Int = 1) : Route
    data object Pick : Route
    data class Numbers(val ask: Boolean = false) : Route
    /** @param sender the sender whose texts are chosen in the real app, as the phone wrote it; null on a stage, which shows the design's sample */
    data class NumberDetail(val sender: String? = null) : Route
    data class Keep(val empty: Boolean = false) : Route
    /** @param app the package name of the app in the real app; null on a stage, which shows the design's sample */
    data class AppDetail(val app: String? = null) : Route
    data object Log : Route
    /** @param sender the sender of the text that is pasted to contribute its format; null on a stage */
    data class GiveText(val sender: String? = null) : Route
    /**
     * @param app the package name of the app whose notification is contributed; null on a stage
     * @param sender for a text instead of a notification: its sender, as the phone wrote it. A stage shows its sample
     *   of a text for any
     */
    data class Donate(val app: String? = null, val sender: String? = null) : Route
    data object MyDonations : Route
    data object RecipeUpdate : Route
    /** @param recipe in the real app: the recipe whose settings [view] opens ([MyRecipesView.New], [MyRecipesView.Edit]) */
    data class MyRecipes(val view: MyRecipesView = MyRecipesView.List, val recipe: String? = null) : Route

    // Settings and what it leads to.
    data object Settings : Route
    data object Connections : Route
    data object Export : Route
    data object Import : Route
    data object About : Route
    data object Privacy : Route
    data class License(val index: Int) : Route
}

/** The starting states of "where to send" that the design shows (screens 3, 35, 36, 37, 38). */
enum class DestinationStart { Plain, KeyOpen, WrongAddress, NoAnswer, Refused, NotEncrypted, NotSaved }

/** What the home screen has to say first (screens 10, 22, 11, 45, 16, 47). */
enum class HomeState { Normal, Empty, PermissionOff, ServerSilent, RecipeAsks, NeverTurnedOn }

/** The views of "my recipes" (screens 39 to 43). They share what was added and removed. */
enum class MyRecipesView { List, Add, Country, New, Edit }

/** The pile of screens. The last one is on top. */
@Stable
class Navigator private constructor(entries: List<Entry>, private var nextId: Int) {
    constructor(start: Route) : this(listOf(Entry(0, start)), 1)

    /** @param id the screen's own number: no screen opened later gets it, also not after this one was left */
    data class Entry(val id: Int, val route: Route) : Serializable

    private val entries = mutableStateListOf<Entry>().apply { addAll(entries) }

    val top: Entry get() = entries.last()
    val size: Int get() = entries.size
    val routes: List<Route> get() = entries.map { it.route }
    val ids: List<Int> get() = entries.map { it.id }

    fun go(route: Route) {
        entries.add(Entry(nextId++, route))
    }

    /** Leaves the screen on top. False when it is the only one. */
    fun back(): Boolean {
        if (entries.size <= 1) return false
        entries.removeAt(entries.lastIndex)
        return true
    }

    /** Goes back to the nearest screen with this route, or opens it when there is none below. */
    fun backTo(route: Route) {
        val index = entries.indexOfLast { it.route == route }
        if (index >= 0) {
            while (entries.lastIndex > index) entries.removeAt(entries.lastIndex)
        } else {
            go(route)
        }
    }

    /**
     * Goes back to the home screen below, whatever that home has to say first. [change] may give it something
     * else to say, after the person dealt with what it asked. Without a home below, home becomes the only screen.
     */
    fun backToHome(change: (Route.Home) -> Route.Home = { it }) {
        val index = entries.indexOfLast { it.route is Route.Home }
        if (index < 0) {
            restart(change(Route.Home()))
            return
        }
        while (entries.lastIndex > index) entries.removeAt(entries.lastIndex)
        val home = entries[index].route as Route.Home
        val changed = change(home)
        if (changed != home) entries[index] = Entry(nextId++, changed)
    }

    /** Forgets every screen and starts again from [route] (after the first setup, or after "delete everything"). */
    fun restart(route: Route) {
        entries.clear()
        entries.add(Entry(nextId++, route))
    }

    companion object {
        /**
         * Keeps the pile when Android rebuilds the screen (rotation, language, dark mode) or restores the app.
         * The next number is kept with it. Counted anew from the pile, it could be the number of a screen that
         * was left, and the screen opened next would begin with what that one remembered.
         */
        val Saver: Saver<Navigator, Any> = Saver(
            save = { arrayListOf<Any>(ArrayList(it.entries), it.nextId) },
            restore = { saved ->
                val list = saved as List<*>
                @Suppress("UNCHECKED_CAST")
                Navigator(list[0] as List<Entry>, list[1] as Int)
            },
        )
    }
}

@Composable
fun rememberNavigator(start: Route): Navigator = rememberSaveable(saver = Navigator.Saver) { Navigator(start) }

val LocalNav = staticCompositionLocalOf<Navigator> { error("No Navigator") }

/**
 * Shows the screen on top and keeps what each screen below remembers. A screen that left the pile does not come
 * back (one opened later is a new screen), so what it remembered is dropped with it.
 */
@Composable
fun NavHost(navigator: Navigator, screen: @Composable (Route) -> Unit) {
    val holder = rememberSaveableStateHolder()
    // The screens that were on the pile the last time it was shown. The list is kept through a rebuild, so that a
    // screen that left just before one is still dropped after it. It is asked for up here, before a screen is
    // shown: below, Compose gives it another name after the screen on top changed, and it is not found again.
    val before = rememberSaveable(saver = Ids) { mutableListOf() }
    BackHandler(enabled = navigator.size > 1) { navigator.back() }
    CompositionLocalProvider(LocalNav provides navigator) {
        val entry = navigator.top
        holder.SaveableStateProvider(entry.id) {
            screen(entry.route)
        }
    }
    val onPile = navigator.ids
    SideEffect {
        before.filterNot { it in onPile }.forEach(holder::removeState)
        before.clear()
        before.addAll(onPile)
    }
}

/** Hands Android a copy of the list, and takes a copy back: the one in use goes on changing. */
private val Ids = listSaver<MutableList<Int>, Int>(save = { it.toList() }, restore = { it.toMutableList() })
