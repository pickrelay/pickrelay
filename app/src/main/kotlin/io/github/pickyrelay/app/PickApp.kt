package io.github.pickyrelay.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import io.github.pickyrelay.ui.screens.AboutScreen
import io.github.pickyrelay.ui.screens.AppDetailScreen
import io.github.pickyrelay.ui.screens.ConnectionsScreen
import io.github.pickyrelay.ui.screens.DestinationScreen
import io.github.pickyrelay.ui.screens.DonateScreen
import io.github.pickyrelay.ui.screens.ExportScreen
import io.github.pickyrelay.ui.screens.GiveTextScreen
import io.github.pickyrelay.ui.screens.HomeScreen
import io.github.pickyrelay.ui.screens.ImportScreen
import io.github.pickyrelay.ui.screens.KeepScreen
import io.github.pickyrelay.ui.screens.LicenseScreen
import io.github.pickyrelay.ui.screens.LogScreen
import io.github.pickyrelay.ui.screens.MainScreen
import io.github.pickyrelay.ui.screens.MyDonationsScreen
import io.github.pickyrelay.ui.screens.MyRecipesScreen
import io.github.pickyrelay.ui.screens.NumberDetailScreen
import io.github.pickyrelay.ui.screens.NumbersScreen
import io.github.pickyrelay.ui.screens.PermissionScreen
import io.github.pickyrelay.ui.screens.PickScreen
import io.github.pickyrelay.ui.screens.PrivacyScreen
import io.github.pickyrelay.ui.screens.ReadyScreen
import io.github.pickyrelay.ui.screens.RecipeScreen
import io.github.pickyrelay.ui.screens.RecipeUpdateScreen
import io.github.pickyrelay.ui.screens.SettingsScreen
import io.github.pickyrelay.ui.theme.PickTheme

/**
 * The whole app: the theme, what the screens share, and the screen on top of the pile.
 *
 * @param start the screen the app opens with
 * @param onDark told whether the app is dark, at first and whenever that changes: the bars of the phone follow it
 */
@Composable
fun PickApp(start: Route = Route.Main(), world: World = remember { World() }, onDark: (Boolean) -> Unit = {}) {
    val navigator = rememberNavigator(start)
    val dark = when (world.theme) {
        ThemeChoice.System -> isSystemInDarkTheme()
        ThemeChoice.Light -> false
        ThemeChoice.Dark -> true
    }
    DisposableEffect(dark) {
        onDark(dark)
        onDispose {}
    }
    PickTheme(dark = dark) {
        CompositionLocalProvider(LocalWorld provides world) {
            NavHost(navigator) { route -> Screen(route) }
        }
    }
}

/** The one place that knows which screen a route opens. */
@Composable
fun Screen(route: Route) {
    when (route) {
        is Route.Main -> MainScreen(simCountry = route.simCountry, pickingCountry = route.pickingCountry)
        is Route.Recipe -> RecipeScreen(id = route.id)
        is Route.Destination -> DestinationScreen(start = route.start, edit = route.edit)
        Route.Permission -> PermissionScreen()
        Route.Ready -> ReadyScreen()
        is Route.Home -> HomeScreen(state = route.state, recipes = route.recipes)
        Route.Pick -> PickScreen()
        // Where no texts are read, nothing leads to the screens about senders and their texts, and should one be asked for
        // anyway (a pile of screens restored from an edition that reads them), home is shown instead.
        is Route.Numbers -> if (Edition.readsTexts) NumbersScreen(ask = route.ask) else HomeScreen()
        is Route.NumberDetail -> if (Edition.readsTexts) NumberDetailScreen(sender = route.sender) else HomeScreen()
        is Route.Keep -> KeepScreen(empty = route.empty)
        is Route.AppDetail -> AppDetailScreen(app = route.app)
        Route.Log -> LogScreen()
        is Route.GiveText -> if (Edition.readsTexts) GiveTextScreen(sender = route.sender) else HomeScreen()
        is Route.Donate -> if (route.sender == null || Edition.readsTexts) DonateScreen(app = route.app, sender = route.sender) else HomeScreen()
        Route.MyDonations -> MyDonationsScreen()
        Route.RecipeUpdate -> RecipeUpdateScreen()
        is Route.MyRecipes -> MyRecipesScreen(view = route.view, recipe = route.recipe)
        Route.Settings -> SettingsScreen()
        Route.Connections -> ConnectionsScreen()
        Route.Export -> ExportScreen()
        Route.Import -> ImportScreen()
        Route.About -> AboutScreen()
        Route.Privacy -> PrivacyScreen()
        is Route.License -> LicenseScreen(index = route.index)
    }
}
