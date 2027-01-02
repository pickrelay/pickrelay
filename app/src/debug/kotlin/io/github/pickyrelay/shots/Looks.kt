package io.github.pickyrelay.shots

import io.github.pickyrelay.app.DestinationStart
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.HomeState
import io.github.pickyrelay.app.MyRecipesView
import io.github.pickyrelay.app.Route

/**
 * Every picture of the design, as a route and a look. The names are the file names of the design's pictures,
 * so a photo taken here can be laid next to the picture it was built from.
 *
 * Lives in the debug build only: the tests photograph these looks, and the list of screens that comes with a
 * debug build (GalleryActivity) opens them on a phone.
 */
object Looks {
    /** Pictures of the edition that reads texts too. Height of the window in dp → looks. */
    private val direct: Map<Int, List<Look>> = mapOf(
        892 to listOf(
            Look("01-Main", Route.Main()),
            Look("02-Recipe", Route.Recipe()),
            Look("03-Destination", Route.Destination()),
            Look("04-Permission", Route.Permission),
            Look("05-Ready", Route.Ready),
            Look("06-Pick", Route.Pick),
            Look("07-Numbers", Route.Numbers()),
            Look("08-Keep", Route.Keep()),
            Look("09-AppDetail", Route.AppDetail()),
            Look("10-Home", Route.Home()),
            Look("11-HomeProblem", Route.Home(HomeState.PermissionOff)),
            Look("12-Log", Route.Log),
            Look("13-Donate", Route.Donate()),
            Look("13-DonateText", Route.Donate(sender = "1588-2100")),
            Look("14-NumberDetail", Route.NumberDetail()),
            Look("15-MyDonations", Route.MyDonations),
            Look("16-HomeUpdate", Route.Home(HomeState.RecipeAsks)),
            Look("17-RecipeUpdate", Route.RecipeUpdate),
            Look("18-Settings", Route.Settings),
            Look("19-Connections", Route.Connections),
            Look("20-Export", Route.Export),
            Look("21-Import", Route.Import),
            Look("22-HomeEmpty", Route.Home(HomeState.Empty)),
            Look("23-KeepEmpty", Route.Keep(empty = true)),
            Look("24-NumbersAsk", Route.Numbers(ask = true)),
            Look("29-HomeDark", Route.Home(), dark = true),
            Look("30-KeepDark", Route.Keep(), dark = true),
            Look("33-MainEnglish", Route.Main(simCountry = "IN"), language = "en"),
            Look("34-HomeEnglish", Route.Home(recipes = 2), language = "en"),
            Look("35-DestinationKey", Route.Destination(DestinationStart.KeyOpen)),
            Look("36-TestAddress", Route.Destination(DestinationStart.WrongAddress)),
            Look("37-TestSilent", Route.Destination(DestinationStart.NoAnswer)),
            Look("38-TestRefused", Route.Destination(DestinationStart.Refused)),
            Look("35-DestinationNotEncrypted", Route.Destination(DestinationStart.NotEncrypted)),
            Look("39-MyRecipes", Route.MyRecipes()),
            Look("40-RecipeAdd", Route.MyRecipes(MyRecipesView.Add)),
            Look("41-Country", Route.MyRecipes(MyRecipesView.Country)),
            Look("42-RecipeNew", Route.MyRecipes(MyRecipesView.New)),
            Look("43-RecipeEdit", Route.MyRecipes(MyRecipesView.Edit)),
            Look("44-DestinationEdit", Route.Destination(edit = true)),
            Look("44-DestinationNotSaved", Route.Destination(DestinationStart.NotSaved, edit = true)),
            Look("45-HomeServer", Route.Home(HomeState.ServerSilent)),
            Look("48-HomeProblemDark", Route.Home(HomeState.PermissionOff), dark = true),
            Look("50-About", Route.About),
            Look("52-GiveText", Route.GiveText()),
            Look("52-GiveTextSender", Route.GiveText("1600-7777")),
        ),
        1176 to listOf(Look("31-HomeLarge", Route.Home(), fontScale = 2f)),
        1310 to listOf(Look("49-MainLarge", Route.Main(), fontScale = 2f)),
        1372 to listOf(Look("32-RecipeLarge", Route.Recipe(), fontScale = 2f)),
        1994 to listOf(Look("51-Privacy", Route.Privacy)),
    )

    /** Pictures of the Play edition. */
    private val play: Map<Int, List<Look>> = mapOf(
        892 to listOf(
            Look("24-PlayNumbersAsk", Route.Numbers(ask = true)),
            Look("25-PlayMain", Route.Main()),
            Look("26-PlayRecipe", Route.Recipe()),
            Look("27-PlayPick", Route.Pick),
            Look("28-PlayPermission", Route.Permission),
            Look("46-PlayHome", Route.Home(HomeState.Empty)),
            Look("47-PlayHomeOff", Route.Home(HomeState.NeverTurnedOn)),
        ),
    )

    fun ofDesign(height: Int): List<Look> = (if (Edition.isPlay) play else direct)[height].orEmpty()

    /** Every picture of the design this edition has a look for, at any height. */
    val ofDesign: List<Look> get() = (if (Edition.isPlay) play else direct).values.flatten()

    /** Every picture of the design that this edition has, in the order of its numbers. */
    val design: List<Look> by lazy { (if (Edition.isPlay) play else direct).values.flatten().sortedBy { it.name } }

    /** One of each screen, for the checks that are about every screen (cut text, overlapping text). */
    val everyScreen: List<Look> by lazy {
        val seen = LinkedHashMap<Route, Look>()
        (direct.values.flatten() + play.values.flatten()).forEach { seen.putIfAbsent(it.route, it) }
        val all = seen.values.map { it.copy(name = it.name.substringAfter('-'), language = "ko", fontScale = 1f, dark = false) } +
            listOf(
                Look("License", Route.License(0)),
                Look("MainCountry", Route.Main(pickingCountry = true)),
            )
        // Where no texts are read there are no screens about them.
        all.filter { Edition.readsTexts || !it.route.isAboutTexts }
    }
}

/** The screens that only the edition that reads texts has: the senders, one sender, and contributing a text. */
val Route.isAboutTexts: Boolean
    get() = this is Route.Numbers || this is Route.NumberDetail || this is Route.GiveText || (this is Route.Donate && sender != null)
