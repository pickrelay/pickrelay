package io.github.pickrelay.ui.screens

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
import io.github.pickrelay.R
import io.github.pickrelay.app.Edition
import io.github.pickrelay.app.LocalNav
import io.github.pickrelay.app.MyRecipesView
import io.github.pickrelay.app.Route
import io.github.pickrelay.fake.SampleRecipes
import io.github.pickrelay.ui.kit.BoxTone
import io.github.pickrelay.ui.kit.ForwardChevron
import io.github.pickrelay.ui.kit.LabelValue
import io.github.pickrelay.ui.kit.OutlineButton
import io.github.pickrelay.ui.kit.OutlineCard
import io.github.pickrelay.ui.kit.PickScaffold
import io.github.pickrelay.ui.kit.PrimaryButton
import io.github.pickrelay.ui.kit.ToneBox
import io.github.pickrelay.ui.kit.TopBar
import io.github.pickrelay.ui.kit.Txt
import io.github.pickrelay.ui.kit.WordsAndButton
import io.github.pickrelay.ui.kit.bottomLine
import io.github.pickrelay.ui.kit.count
import io.github.pickrelay.ui.kit.currentLocale
import io.github.pickrelay.ui.kit.iconGrowth
import io.github.pickrelay.ui.kit.mustStack
import io.github.pickrelay.ui.kit.pressable
import io.github.pickrelay.ui.kit.scaled
import io.github.pickrelay.ui.kit.t
import io.github.pickrelay.ui.theme.Pick
import io.github.pickrelay.ui.theme.Type
import io.github.pickrelay.ui.theme.ts

internal val MyRecipesNameStyle = ts(17, 600)
internal val MyRecipesSideStyle = ts(13)
private val MyRecipesCustomLabelStyle = ts(15)
private val MyRecipesCustomValueStyle = ts(16, 600)

/**
 * Screen 39 — the recipes in use. A recipe opens its settings, where it can be changed or removed.
 * Under them: a recipe that fits notifications already saved on this phone, and what was chosen by hand.
 */
@Composable
internal fun MyRecipesListView(state: MyRecipesState, recipes: SampleRecipes, bank: RecipeSettingsState) {
    val nav = LocalNav.current
    val locale = currentLocale
    val note = state.note
    val fit = myRecipeKind(MyRecipesFitId)
    val fitRecipe = recipes.myRecipe(fit)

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
                t(if (state.mine.isEmpty()) R.string.recipes_empty else R.string.recipes_sub),
                style = Type.titleSub,
                color = Pick.colors.sub,
            )
        }
        if (note != null) {
            MyRecipesNoteBox(
                note = note,
                name = if (note.id.isEmpty()) "" else recipes.myRecipeName(myRecipeKind(note.id), locale),
                onUndo = { state.undo() },
            )
        }
        if (state.mine.isNotEmpty()) {
            BoxWithConstraints {
                val rows = state.mine.map { entry ->
                    val kind = myRecipeKind(entry.id)
                    val country = kind.country
                    // The country is named only for a recipe of another country.
                    val place = if (country == null || country == MyRecipesHome) "" else SampleRecipes.countryName(country, locale)
                    Triple(entry, recipes.myRecipeName(kind, locale), place)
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
                        MyRecipesCard(
                            entry = entry,
                            name = name,
                            place = place,
                            stacked = stacked,
                            onClick = { state.edit(entry, bank) },
                        )
                    }
                }
            }
        }
        if (fitRecipe != null && !state.used(fit.id)) {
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
                            count(R.plurals.add_fits, fit.saved, "app" to fit.sources.first()),
                            style = ts(14, line = 1.5),
                            color = Pick.colors.yellowSub,
                        )
                    }
                    ForwardChevron()
                }
            }
        }
        MyRecipesCustomRow(onClick = { nav.go(Route.Pick) })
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
    val more: String? = when (note.kind) {
        MyRecipesNoteKind.Added -> if (note.past > 0) count(R.plurals.one_app_past_added, note.past) else t(R.string.recipes_from_now)
        MyRecipesNoteKind.Removed -> t(R.string.recipes_stopped, "sources" to myRecipeSourcesText(note.senders, note.apps))
        MyRecipesNoteKind.Saved -> null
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
private fun MyRecipesCard(entry: MyRecipeEntry, name: String, place: String, stacked: Boolean, onClick: () -> Unit) {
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
                Txt(myRecipeReads(entry), style = ts(14, line = 1.5), color = Pick.colors.sub)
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
        else -> Txt(t(R.string.home_first), style = style, color = Pick.colors.sub)
    }
}

/** "Custom setup": what the person chose by hand stays whatever happens to the recipes. It opens that screen. */
@Composable
private fun MyRecipesCustomRow(onClick: () -> Unit) {
    val label = t(R.string.recipes_custom)
    // The Play edition reads no texts, so it has no senders to count.
    val value = myRecipeSourcesText(
        senders = if (Edition.readsTexts) MyRecipesCustomSenders else 0,
        apps = MyRecipesCustomApps,
    )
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
