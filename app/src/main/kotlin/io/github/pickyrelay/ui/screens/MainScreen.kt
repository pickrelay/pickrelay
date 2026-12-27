package io.github.pickyrelay.ui.screens

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.R
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.LocalWorld
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.app.bookNow
import io.github.pickyrelay.fake.SampleRecipe
import io.github.pickyrelay.fake.SampleRecipes
import io.github.pickyrelay.fake.rememberSampleRecipes
import io.github.pickyrelay.recipe.RecipeChoices
import io.github.pickyrelay.ui.kit.BrandIcon
import io.github.pickyrelay.ui.kit.DownChevron
import io.github.pickyrelay.ui.kit.ForwardChevron
import io.github.pickyrelay.ui.kit.OutlineCard
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.PrimaryButton
import io.github.pickyrelay.ui.kit.TextButton
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.currentLocale
import io.github.pickyrelay.ui.kit.mustStack
import io.github.pickyrelay.ui.kit.pressable
import io.github.pickyrelay.ui.kit.scaled
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts

/**
 * Screen 1 — "What do you want to send?" The first thing a new person sees: the suggested recipes of their
 * country, a way to choose by hand, and a way to bring settings over from an old phone.
 *
 * @param simCountry the country the suggestions start with; the real app takes it from the SIM
 * @param pickingCountry start with the list of countries open (screen 41 of the design)
 */
@Composable
fun MainScreen(simCountry: String = "KR", pickingCountry: Boolean = false) {
    val nav = LocalNav.current
    val live = LocalWorld.current.live
    // What an alert about money looks like where this phone is: the example of its country, if the list has one.
    val sample = exampleNow(stageCountry = simCountry)?.sample
    if (live == null) {
        MainView(
            recipes = rememberSampleRecipes(),
            home = simCountry,
            homeNote = R.string.country_sim,
            sample = sample,
            pickingCountry = pickingCountry,
            // The design walks through the bank recipe; the other recipes of the sample have no settings to show.
            onStart = { chosen -> nav.go(if (chosen.isBank && chosen.country == "KR") Route.Recipe() else Route.Destination()) },
            onCustom = { nav.go(Route.Pick) },
        )
        return
    }
    // The real app: the recipes of its recipe list, for the country of this phone.
    val book = live.bookNow()
    if (book == null) {
        PickScaffold {}
        return
    }
    val home = rememberHomeCountry()
    MainView(
        recipes = remember(book) { liveRecipes(book) },
        home = home.code,
        homeNote = home.note,
        sample = sample,
        pickingCountry = pickingCountry,
        onStart = { chosen -> nav.go(Route.Recipe(chosen.real?.id)) },
        onCustom = {
            // Choosing by hand after all: a recipe set up on the way here (and gone back from) is not read.
            live.change { settings -> settings.recipes.fold(settings) { left, use -> RecipeChoices.remove(left, use.id) } }
            nav.go(Route.Pick)
        },
    )
}

/**
 * The first screen as it is drawn, on the recipes it is given.
 *
 * @param home the country of this phone, with how it was found ([homeNote]); empty when the phone tells none: then
 *   the suggestions start with the first country that has recipes, and no country is called the person's own
 * @param sample the few words of the band at the top: the example of the phone's country, or null when there is none
 * @param onStart "start with this recipe" was pressed
 * @param onCustom "choose by hand" was pressed
 */
@Composable
private fun MainView(
    recipes: SampleRecipes,
    home: String,
    @StringRes homeNote: Int,
    sample: String?,
    pickingCountry: Boolean,
    onStart: (SampleRecipe) -> Unit,
    onCustom: () -> Unit,
) {
    val nav = LocalNav.current
    val locale = currentLocale
    var country by rememberSaveable { mutableStateOf(home.ifEmpty { recipes.countries(locale).firstOrNull().orEmpty() }) }
    var chosenName by rememberSaveable { mutableStateOf<String?>(null) }
    var picking by rememberSaveable { mutableStateOf(pickingCountry) }

    if (picking) {
        BackHandler { picking = false }
        CountryPicker(
            recipes = recipes,
            mine = home,
            mineNote = homeNote,
            selected = country,
            onBack = { picking = false },
            onPick = {
                country = it
                picking = false
            },
            onCustom = onCustom,
        )
        return
    }

    val list = recipes.of(country)
    // A list without any recipe (the app always has some) leaves only the way to choose by hand.
    val chosen = list.firstOrNull { it.key == chosenName } ?: list.firstOrNull()
    // On a new phone: the person chooses the file made on the old one, and screen 21 shows it.
    val importSettings = rememberImportAction()

    PickScaffold(
        topColor = Pick.colors.box,
        topBar = { MainHero(sample = sample, onImport = importSettings) },
        bodyPadding = PaddingValues(start = 24.dp, top = 24.dp, end = 24.dp, bottom = 16.dp),
        bodyGap = 18.dp,
        bottomGap = 4.dp,
        bottomBar = {
            if (chosen != null) {
                PrimaryButton(text = t(R.string.main_start), onClick = { onStart(chosen) })
                TextButton(text = t(R.string.common_custom), onClick = onCustom)
            } else {
                PrimaryButton(text = t(R.string.common_custom), onClick = onCustom)
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(t(R.string.main_title), style = Type.title, modifier = Modifier.semantics { heading() })
            Txt(t(R.string.main_sub), style = Type.titleSub, color = Pick.colors.sub)
        }
        SuggestedRecipesLine(country = SampleRecipes.countryName(country, locale), onPickCountry = { picking = true })
        BoxWithConstraints(Modifier.offset(y = (-8).dp)) {
            // A card keeps 2 + 16 at each side for its border and padding.
            val stacked = mustStack(
                pairs = list.map { it.name(locale) to t(if (it.sortsAmounts) R.string.common_amounts else R.string.common_original) },
                firstStyle = RecipeNameStyle,
                secondStyle = RecipeLevelStyle,
                width = maxWidth - 36.dp,
                gap = 10.scaled,
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                list.forEach { recipe ->
                    RecipeCard(recipe = recipe, selected = recipe == chosen, stacked = stacked, onClick = { chosenName = recipe.key })
                }
            }
        }
    }
}

private val RecipeNameStyle = ts(17, 600)
private val RecipeLevelStyle = ts(13)

/**
 * A recipe to choose: its name, how far it goes, and — when chosen — what it sends.
 *
 * @param stacked the level goes under the name; decided once for all cards of the list
 */
@Composable
internal fun RecipeCard(recipe: SampleRecipe, selected: Boolean, stacked: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val locale = currentLocale
    val level = t(if (recipe.sortsAmounts) R.string.common_amounts else R.string.common_original)
    OutlineCard(
        modifier = modifier.fillMaxWidth().semantics { this.selected = selected },
        selected = selected,
        borderWidth = 2.dp,
        borderColor = if (selected) Pick.colors.ink else Pick.colors.line,
        corner = 16.dp,
        padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        gap = 4.dp,
        onClick = onClick,
    ) {
        if (stacked) {
            Column {
                Txt(recipe.name(locale), style = RecipeNameStyle)
                Txt(level, style = RecipeLevelStyle, color = Pick.colors.sub)
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Txt(recipe.name(locale), style = RecipeNameStyle, modifier = Modifier.alignByBaseline())
                Txt(level, style = RecipeLevelStyle, color = Pick.colors.sub, modifier = Modifier.alignByBaseline())
            }
        }
        if (selected) {
            Txt(recipe.description(locale), style = ts(14, line = 1.5), color = Pick.colors.sub)
        }
    }
}

/**
 * The words of the band at the top of the first screen: the example of the phone's country leaves for "my server". A
 * country without an example is not shown another country's: its band says what leaves in words of no country.
 */
@Composable
internal fun mainFlow(sample: String?): String =
    if (sample != null) t(R.string.main_flow, "sample" to sample) else t(R.string.main_flow_any)

/**
 * The top of the first screen: the app's name and icon, the way to import settings, and a small picture of
 * what the app does — grey lines stay, one blue line leaves. With large text the picture is left out and
 * the two things at the top go one under another.
 */
@Composable
private fun MainHero(sample: String?, onImport: () -> Unit) {
    val measurer = rememberTextMeasurer()
    val appName = t(R.string.app_name)
    val importText = t(R.string.main_import)
    val nameStyle = ts(20, 700, line = 1.25, tracking = -0.01)
    val importStyle = ts(15, 600)
    BoxWithConstraints(Modifier.fillMaxWidth().background(Pick.colors.box)) {
        val density = LocalDensity.current
        val sideBySide = with(density) {
            24.dp.roundToPx() + 36.dp.roundToPx() + 10.dp.roundToPx() +
                measurer.measure(appName, nameStyle).size.width + 12.dp.roundToPx() +
                measurer.measure(importText, importStyle).size.width + 24.dp.roundToPx()
        } <= constraints.maxWidth
        if (!sideBySide) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 24.dp, top = 24.dp, end = 24.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    BrandIcon((36 * LocalDensity.current.fontScale).dp.coerceIn(36.dp, 50.dp))
                    Txt(appName, style = nameStyle)
                }
                Row(
                    modifier = Modifier.heightIn(min = 56.dp).pressable(onClick = onImport),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Txt(importText, style = ts(15, 600, line = 1.35), modifier = Modifier.weight(1f, fill = false))
                    ForwardChevron()
                }
            }
            return@BoxWithConstraints
        }
        val flow = mainFlow(sample)
        Box(Modifier.fillMaxWidth().height(180.dp).clipToBounds()) {
            Row(
                modifier = Modifier.padding(start = 24.dp, top = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BrandIcon(36.dp)
                Txt(appName, style = nameStyle)
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 18.dp, end = 12.dp)
                    .heightIn(min = 48.dp)
                    .pressable(onClick = onImport)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Txt(importText, style = importStyle)
            }
            // The picture is decoration: a screen reader skips it.
            Box(Modifier.fillMaxWidth().height(180.dp).clearAndSetSemantics { }) {
                val bar = RoundedCornerShape(9.dp)
                Box(Modifier.offset(24.dp, 76.dp).width(190.dp).height(30.dp).clip(bar).background(Pick.colors.stepOff))
                Box(Modifier.offset(24.dp, 116.dp).width(120.dp).height(30.dp).clip(bar).background(Pick.colors.stepOff))
                Box(Modifier.offset(24.dp, 156.dp).width(172.dp).height(30.dp).clip(bar).background(Pick.colors.stepOff))
                // The blue line leaves the phone: it is anchored to the end and grows towards the start with its text.
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 114.dp)
                        .widthIn(min = 216.dp)
                        .height(34.dp)
                        .clip(RoundedCornerShape(topStart = 9.dp, bottomStart = 9.dp))
                        .background(Pick.colors.blue)
                        .padding(start = 14.dp, end = 14.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Txt(flow, style = ts(14, 600), color = Pick.colors.onFilled, maxLines = 1)
                }
            }
        }
    }
}
