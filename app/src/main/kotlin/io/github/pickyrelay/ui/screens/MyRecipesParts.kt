package io.github.pickyrelay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.R
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.MyRecipesView
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.fake.SampleRecipes
import io.github.pickyrelay.ui.kit.BoxTone
import io.github.pickyrelay.ui.kit.ForwardChevron
import io.github.pickyrelay.ui.kit.LabelValue
import io.github.pickyrelay.ui.kit.OutlineButton
import io.github.pickyrelay.ui.kit.OutlineCard
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.PrimaryButton
import io.github.pickyrelay.ui.kit.ToneBox
import io.github.pickyrelay.ui.kit.TopBar
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.WordsAndButton
import io.github.pickyrelay.ui.kit.bottomLine
import io.github.pickyrelay.ui.kit.count
import io.github.pickyrelay.ui.kit.currentLocale
import io.github.pickyrelay.ui.kit.iconGrowth
import io.github.pickyrelay.ui.kit.mustStack
import io.github.pickyrelay.ui.kit.pressable
import io.github.pickyrelay.ui.kit.scaled
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts

internal val MyRecipesNameStyle = ts(17, 600)
internal val MyRecipesSideStyle = ts(13)
private val MyRecipesCustomLabelStyle = ts(15)
private val MyRecipesCustomValueStyle = ts(16, 600)

/**
 * Screen 39 — the recipes in use. A recipe opens its settings, where it can be changed or removed.
 * Under them: a recipe that fits notifications already saved on this phone, and what was chosen by hand.
 */
@Composable
internal fun MyRecipesListView(state: MyRecipesState, catalog: MyRecipesCatalog, bank: RecipeSettingsState) {
    val nav = LocalNav.current
    val locale = currentLocale
    val note = state.note
    val fit = catalog.fit { state.used(it) }
    val fitRecipe = fit?.let { catalog.recipe(it) }
    val fitSource = fit?.fit

    PickScaffold(
        topBar = { TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) },
        bodyGap = 14.dp,
        bottomBar = {
            PrimaryButton(
                text = t(R.string.recipes_add),
                onClick = {
                    state.note = null
                    state.view = MyRecipesView.Add
                },
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(t(R.string.recipes_title), style = Type.title, modifier = Modifier.semantics { heading() })
            Txt(
                t(
                    when {
                        state.mine.isNotEmpty() -> R.string.recipes_sub
                        // Nothing was chosen by hand either: there is nothing that "still works".
                        catalog.custom.nothing -> R.string.recipes_empty_all
                        else -> R.string.recipes_empty
                    },
                ),
                style = Type.titleSub,
                color = Pick.colors.sub,
            )
        }
        if (note != null) {
            MyRecipesNoteBox(
                note = note,
                name = if (note.id.isEmpty()) "" else catalog.name(catalog.kind(note.id), locale),
                onUndo = { state.undo() },
            )
        }
        if (state.mine.isNotEmpty()) {
            BoxWithConstraints {
                val rows = state.mine.map { entry ->
                    val kind = catalog.kind(entry.id)
                    val country = kind.country
                    // The country is named only for a recipe of another country.
                    val place = if (country == null || country == catalog.home) "" else SampleRecipes.countryName(country, locale)
                    Triple(entry, catalog.name(kind, locale), place)
                }
                // A card keeps 2 + 16 at each side; the arrow and the room next to it take 10 + 12.
                val stacked = mustStack(
                    pairs = rows.map { it.second to it.third },
                    firstStyle = MyRecipesNameStyle,
                    secondStyle = MyRecipesSideStyle,
                    width = maxWidth - 36.dp - 12.dp - 10.dp * iconGrowth,
                    gap = 10.scaled,
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    rows.forEach { (entry, name, place) ->
                        val kind = catalog.kind(entry.id)
                        MyRecipesCard(
                            entry = entry,
                            kind = kind,
                            name = name,
                            place = place,
                            stacked = stacked,
                            onClick = { state.edit(entry, kind, bank) },
                        )
                    }
                }
            }
        }
        if (fit != null && fitRecipe != null && fitSource != null) {
            ToneBox(
                tone = BoxTone.Yellow,
                corner = 16.dp,
                padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                onClick = { state.setUp(fit, MyRecipesView.List, bank) },
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Txt(
                            t(R.string.saved_recipe, "recipe" to fitRecipe.name(locale)),
                            style = ts(16, 600, 1.45),
                            color = Pick.colors.onYellow,
                        )
                        Txt(
                            count(R.plurals.add_fits, fit.savedOf(fitSource), "app" to fit.label(fitSource)),
                            style = ts(14, line = 1.5),
                            color = Pick.colors.yellowSub,
                        )
                    }
                    ForwardChevron()
                }
            }
        }
        MyRecipesCustomRow(custom = catalog.custom, onClick = { nav.go(Route.Pick) })
    }
}

/**
 * What just happened, at the top of the list: a recipe was added (blue: from now on it sends), removed
 * (with a way to undo it, because removing is not asked twice) or saved.
 */
@Composable
private fun MyRecipesNoteBox(note: MyRecipesNote, name: String, onUndo: () -> Unit) {
    val title = when (note.kind) {
        MyRecipesNoteKind.Added -> t(R.string.recipes_added, "recipe" to name)
        MyRecipesNoteKind.Removed -> t(R.string.recipes_removed, "recipe" to name)
        MyRecipesNoteKind.Saved -> t(R.string.common_saved)
    }
    val still = note.stillTexts || note.stillApps || note.stillShared
    val more: String? = when (note.kind) {
        MyRecipesNoteKind.Added -> if (note.past > 0) count(R.plurals.one_app_past_added, note.past) else t(R.string.recipes_from_now)
        // Nothing stopped when everything it read is still sent for another reason; then only that is said.
        MyRecipesNoteKind.Removed ->
            if (note.senders + note.apps > 0 || !still) t(R.string.recipes_stopped, "sources" to myRecipeSourcesText(note.senders, note.apps)) else null
        MyRecipesNoteKind.Saved -> null
    }
    // What is still sent although the recipe is gone (the real app only): the person must not think it stopped.
    val stillLines = buildList {
        if (note.stillTexts) add(t(R.string.recipes_still_texts))
        if (note.stillApps) add(t(R.string.recipes_still_apps))
        if (note.stillShared) add(t(R.string.recipes_still_shared))
    }
    ToneBox(
        tone = if (note.kind == MyRecipesNoteKind.Added) BoxTone.Blue else BoxTone.Grey,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        corner = 16.dp,
        padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    ) {
        WordsAndButton(
            // The words keep at least twelve letters of their second line (14) next to "undo";
            // with less room the button goes under them.
            wordsMin = 14.scaled * 12,
            words = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Txt(title, style = ts(15, 600, 1.45))
                    if (more != null) Txt(more, style = ts(14, line = 1.5))
                    stillLines.forEach { Txt(it, style = ts(14, line = 1.5)) }
                }
            },
            button = {
                if (note.kind == MyRecipesNoteKind.Removed) {
                    OutlineButton(
                        text = t(R.string.common_undo),
                        onClick = onUndo,
                        background = Pick.colors.bg,
                        horizontalPadding = 14.dp,
                    )
                }
            },
        )
    }
}

/** A recipe in use: its name, what it reads and how it is doing. Pressing it opens its settings. */
@Composable
private fun MyRecipesCard(entry: MyRecipeEntry, kind: MyRecipeKind, name: String, place: String, stacked: Boolean, onClick: () -> Unit) {
    OutlineCard(
        borderWidth = 2.dp,
        borderColor = Pick.colors.line,
        corner = 16.dp,
        padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        onClick = onClick,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MyRecipesNameLine(name = name, side = place, stacked = stacked)
                Txt(myRecipeReads(entry, kind), style = ts(14, line = 1.5), color = Pick.colors.sub)
                MyRecipesSentLine(entry, style = ts(14, 600, 1.5))
            }
            ForwardChevron()
        }
    }
}

/**
 * The name of a recipe with a small text at the end of the line (how far it goes, "in use", a country).
 *
 * @param side nothing is drawn for an empty text
 * @param stacked the small text goes under the name; decided once for all cards of a list
 */
@Composable
internal fun MyRecipesNameLine(name: String, side: String, stacked: Boolean) {
    when {
        side.isEmpty() -> Txt(name, style = MyRecipesNameStyle)
        stacked -> Column {
            Txt(name, style = MyRecipesNameStyle)
            Txt(side, style = MyRecipesSideStyle, color = Pick.colors.sub)
        }
        else -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Txt(name, style = MyRecipesNameStyle, modifier = Modifier.alignByBaseline())
            Txt(side, style = MyRecipesSideStyle, color = Pick.colors.sub, modifier = Modifier.alignByBaseline())
        }
    }
}

/**
 * How a recipe is doing: sending earlier notifications, how many it sent in the last 7 days, or still
 * waiting for the first one. A bank that changes its number makes a recipe go quiet without an error,
 * so this line is where the person notices.
 */
@Composable
internal fun MyRecipesSentLine(entry: MyRecipeEntry, style: TextStyle) {
    when {
        entry.waiting > 0 -> Txt(count(R.plurals.recipes_sending, entry.waiting), style = style, color = Pick.colors.blue)
        entry.sent > 0 -> Txt(count(R.plurals.recipes_sent_week, entry.sent), style = style, color = Pick.colors.blue)
        entry.quiet -> Txt(t(R.string.recipes_none_week), style = style, color = Pick.colors.sub)
        else -> Txt(t(R.string.home_first), style = style, color = Pick.colors.sub)
    }
}

/** "Custom setup": what the person chose by hand stays whatever happens to the recipes. It opens that screen. */
@Composable
private fun MyRecipesCustomRow(custom: MyRecipesCustom, onClick: () -> Unit) {
    val label = t(R.string.recipes_custom)
    // The Play edition reads no texts, so it has no senders to count. With "all" there is nothing to count either.
    val value = buildList {
        if (custom.allTexts) add(t(R.string.common_texts) + " · " + t(R.string.common_all)) else if (custom.senders > 0) add(count(R.plurals.common_senders, custom.senders))
        if (custom.allApps) add(t(R.string.common_notifications) + " · " + t(R.string.common_all)) else if (custom.apps > 0) add(count(R.plurals.common_apps, custom.apps))
    }.joinToString(", ")
    BoxWithConstraints {
        // The arrow and the room next to it take 10 + 12 of the row.
        val stacked = mustStack(
            pairs = listOf(label to value),
            firstStyle = MyRecipesCustomLabelStyle,
            secondStyle = MyRecipesCustomValueStyle,
            width = maxWidth - 10.dp * iconGrowth - 12.dp,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pressable(onClick = onClick)
                .bottomLine(Pick.colors.line)
                .defaultMinSize(minHeight = 58.dp)
                .padding(vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LabelValue(
                modifier = Modifier.weight(1f),
                stacked = stacked,
                label = { Txt(label, style = MyRecipesCustomLabelStyle, color = Pick.colors.sub) },
                value = {
                    // At the end of the row; under the label it starts where the label starts.
                    Box(Modifier.fillMaxWidth(), contentAlignment = if (stacked) Alignment.CenterStart else Alignment.CenterEnd) {
                        Txt(value, style = MyRecipesCustomValueStyle)
                    }
                },
            )
            ForwardChevron()
        }
    }
}
