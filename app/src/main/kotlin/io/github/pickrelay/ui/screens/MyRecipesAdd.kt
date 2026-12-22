package io.github.pickrelay.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pickrelay.R
import io.github.pickrelay.app.Edition
import io.github.pickrelay.app.LocalNav
import io.github.pickrelay.app.MyRecipesView
import io.github.pickrelay.app.Route
import io.github.pickrelay.fake.SampleRecipe
import io.github.pickrelay.fake.SampleRecipes
import io.github.pickrelay.ui.kit.BoxTone
import io.github.pickrelay.ui.kit.CheckRow
import io.github.pickrelay.ui.kit.DownChevron
import io.github.pickrelay.ui.kit.HalfButton
import io.github.pickrelay.ui.kit.LockIcon
import io.github.pickrelay.ui.kit.OutlineCard
import io.github.pickrelay.ui.kit.PickScaffold
import io.github.pickrelay.ui.kit.PrimaryButton
import io.github.pickrelay.ui.kit.TextButton
import io.github.pickrelay.ui.kit.Tone
import io.github.pickrelay.ui.kit.ToneBox
import io.github.pickrelay.ui.kit.TopBar
import io.github.pickrelay.ui.kit.TwoButtons
import io.github.pickrelay.ui.kit.Txt
import io.github.pickrelay.ui.kit.count
import io.github.pickrelay.ui.kit.currentLocale
import io.github.pickrelay.ui.kit.growsTo
import io.github.pickrelay.ui.kit.mustStack
import io.github.pickrelay.ui.kit.pressable
import io.github.pickrelay.ui.kit.richCount
import io.github.pickrelay.ui.kit.scaled
import io.github.pickrelay.ui.kit.t
import io.github.pickrelay.ui.theme.Pick
import io.github.pickrelay.ui.theme.Type
import io.github.pickrelay.ui.theme.ts

/**
 * Screen 40 — "Add a recipe". It looks like the first screen: the recipes of a country, one of them chosen.
 * A recipe already in use is grey and cannot be chosen again.
 */
@Composable
internal fun MyRecipesAddView(state: MyRecipesState, recipes: SampleRecipes, bank: RecipeSettingsState) {
    val nav = LocalNav.current
    val locale = currentLocale
    val here = recipes.of(state.country).mapNotNull { recipe -> myRecipeKindOf(recipe)?.let { kind -> kind to recipe } }
    val free = here.map { it.first }.filterNot { state.used(it.id) }
    // The one chosen before while it can still be added; otherwise the first that can.
    val chosen = free.firstOrNull { it.id == state.selected } ?: free.firstOrNull()

    PickScaffold(
        topBar = { TopBar(onBack = { state.back() }, backLabel = t(R.string.common_back)) },
        bodyPadding = PaddingValues(start = 24.dp, top = 8.dp, end = 24.dp, bottom = 16.dp),
        bodyGap = 16.dp,
        bottomGap = 4.dp,
        bottomBar = {
            if (chosen != null) {
                PrimaryButton(text = t(R.string.common_next), onClick = { state.setUp(chosen, MyRecipesView.Add, bank) })
            } else {
                PrimaryButton(text = t(R.string.add_all_used), onClick = {}, enabled = false)
            }
            TextButton(text = t(R.string.common_custom), onClick = { nav.go(Route.Pick) })
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(t(R.string.recipes_add), style = Type.title, modifier = Modifier.semantics { heading() })
            Txt(t(R.string.add_sub), style = Type.titleSub, color = Pick.colors.sub)
        }
        SuggestedRecipesLine(
            country = SampleRecipes.countryName(state.country, locale),
            onPickCountry = { state.view = MyRecipesView.Country },
        )
        BoxWithConstraints(Modifier.offset(y = (-8).dp)) {
            val inUse = t(R.string.add_in_use)
            val amounts = t(R.string.common_amounts)
            val original = t(R.string.common_original)
            val sides = here.map { (kind, recipe) ->
                when {
                    state.used(kind.id) -> inUse
                    recipe.sortsAmounts -> amounts
                    else -> original
                }
            }
            // A card keeps 36 at its sides: 2 + 16 for border and padding, or 18 of padding when it is grey.
            val stacked = mustStack(
                pairs = here.mapIndexed { index, item -> item.second.name(locale) to sides[index] },
                firstStyle = MyRecipesNameStyle,
                secondStyle = MyRecipesSideStyle,
                width = maxWidth - 36.dp,
                gap = 10.scaled,
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                here.forEachIndexed { index, (kind, recipe) ->
                    if (state.used(kind.id)) {
                        ToneBox(
                            tone = BoxTone.Grey,
                            corner = 16.dp,
                            padding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
                        ) {
                            MyRecipesNameLine(name = recipe.name(locale), side = sides[index], stacked = stacked)
                        }
                    } else {
                        MyRecipesChoiceCard(
                            kind = kind,
                            recipe = recipe,
                            level = sides[index],
                            selected = kind.id == chosen?.id,
                            stacked = stacked,
                            onClick = { state.selected = kind.id },
                        )
                    }
                }
            }
        }
    }
}

/**
 * A recipe that can be added: its name and how far it goes; when chosen, also what it sends and — if
 * notifications that fit it are already saved on this phone — how many.
 */
@Composable
private fun MyRecipesChoiceCard(
    kind: MyRecipeKind,
    recipe: SampleRecipe,
    level: String,
    selected: Boolean,
    stacked: Boolean,
    onClick: () -> Unit,
) {
    val locale = currentLocale
    OutlineCard(
        modifier = Modifier.fillMaxWidth().semantics { this.selected = selected },
        selected = selected,
        borderWidth = 2.dp,
        borderColor = if (selected) Pick.colors.ink else Pick.colors.line,
        corner = 16.dp,
        padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        gap = 4.dp,
        onClick = onClick,
    ) {
        MyRecipesNameLine(name = recipe.name(locale), side = level, stacked = stacked)
        if (selected) {
            Txt(recipe.description(locale), style = ts(14, line = 1.5), color = Pick.colors.sub)
            if (kind.saved > 0) {
                Box(
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .background(Pick.colors.yellow, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Txt(
                        count(R.plurals.add_fits, kind.saved, "app" to kind.sources.first()),
                        style = ts(13, 600, 1.5),
                        color = Pick.colors.onYellow,
                    )
                }
            }
        }
    }
}

/**
 * Screens 42 and 43 — the settings of one recipe, while it is added ([MyRecipesView.New]) or while it is
 * in use ([MyRecipesView.Edit]). The bank recipe has the settings of screen 2; any other has a list of
 * the apps or senders it can read.
 */
@Composable
internal fun MyRecipesSetupView(state: MyRecipesState, recipes: SampleRecipes, bank: RecipeSettingsState, draft: MyRecipeEntry) {
    val kind = myRecipeKind(draft.id)
    if (kind.isBank) {
        MyRecipesBankView(state, recipes, bank, draft, kind)
    } else {
        MyRecipesSourcesView(state, recipes, draft, kind)
    }
}

@Composable
private fun MyRecipesSourcesView(state: MyRecipesState, recipes: SampleRecipes, draft: MyRecipeEntry, kind: MyRecipeKind) {
    val nav = LocalNav.current
    val locale = currentLocale
    val recipe = recipes.myRecipe(kind)
    val editing = state.view == MyRecipesView.Edit
    val none = kind.sources.none { it in draft.picked }
    // Notifications of the first app may already be saved on this phone: while it is ticked, they can be sent too.
    val past = if (kind.saved > 0 && kind.sources.first() in draft.picked) kind.saved else 0

    PickScaffold(
        topBar = { TopBar(onBack = { state.back() }, backLabel = t(R.string.common_back)) },
        bottomGap = if (editing) 4.dp else 8.dp,
        // The design leaves 12 under the text button that ends the bar of a recipe in use.
        bottomPadding = if (editing) 12.dp else 24.dp,
        bottomBar = {
            when {
                editing -> MyRecipesEditButtons(
                    canSave = !none,
                    needLabel = t(R.string.add_choose),
                    onSave = { state.save(draft) },
                    onRemove = { state.remove(draft.id) },
                )
                none -> PrimaryButton(text = t(R.string.add_choose), onClick = {}, enabled = false)
                past > 0 -> {
                    Txt(richCount(R.plurals.one_app_past, past), style = ts(15, line = 1.5))
                    TwoButtons {
                        HalfButton(text = t(R.string.one_only_new), onClick = { state.add(draft) })
                        HalfButton(text = t(R.string.one_past_too), onClick = { state.add(draft, past = past) }, tone = Tone.Blue)
                    }
                }
                // A messenger is never switched on as a whole: the chats are chosen on the app's own screen.
                kind.chats -> PrimaryButton(text = t(R.string.add_choose_chats), onClick = { nav.go(Route.AppDetail) })
                else -> PrimaryButton(text = t(R.string.common_add), onClick = { state.add(draft) })
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(recipes.myRecipeName(kind, locale), style = Type.title, modifier = Modifier.semantics { heading() })
            if (recipe != null) Txt(recipe.description(locale), style = Type.titleSub, color = Pick.colors.sub)
        }
        if (editing) MyRecipesSentLine(draft, style = ts(15, 600, 1.5))
        BoxWithConstraints {
            val savedNote = if (kind.saved > 0) count(R.plurals.saved_title, kind.saved) else null
            val notes = kind.sources.mapIndexed { index, source -> source to (if (index == 0) savedNote else null) }
            // The tick box and the room next to it take 24 + 12 of the row.
            val stacked = mustStack(notes, Type.rowLabel, Type.rowNote, width = maxWidth - 24.dp.growsTo(34.dp) - 12.dp.growsTo(16.dp))
            Column {
                Txt(
                    t(R.string.recipe_read_title),
                    style = Type.section,
                    modifier = Modifier.padding(bottom = 4.dp).semantics { heading() },
                )
                notes.forEach { (source, note) ->
                    CheckRow(
                        checked = source in draft.picked,
                        onChange = { state.toggle(source) },
                        label = source,
                        note = note,
                        stacked = stacked,
                    )
                }
                if (myRecipeWay(draft) == 2) {
                    Txt(
                        t(R.string.add_apps_hint),
                        style = ts(14, line = 1.5),
                        color = Pick.colors.sub,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
        }
        // A recipe only says what to read. Where it goes stays what the person set.
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            LockIcon(color = Pick.colors.ink)
            Txt(
                t(R.string.update_dest, "host" to MyRecipesHost),
                style = ts(14, line = 1.5),
                color = Pick.colors.sub,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MyRecipesBankView(
    state: MyRecipesState,
    recipes: SampleRecipes,
    bank: RecipeSettingsState,
    draft: MyRecipeEntry,
    kind: MyRecipeKind,
) {
    val locale = currentLocale
    val editing = state.view == MyRecipesView.Edit
    PickScaffold(
        topBar = { TopBar(onBack = { state.back() }, backLabel = t(R.string.common_back)) },
        bodyPadding = PaddingValues(start = 24.dp, top = 8.dp, end = 24.dp, bottom = 12.dp),
        bodyGap = 16.dp,
        bottomGap = if (editing) 4.dp else 8.dp,
        // The design leaves 12 under the text button that ends the bar of a recipe in use.
        bottomPadding = if (editing) 12.dp else 24.dp,
        bottomBar = {
            when {
                editing -> MyRecipesEditButtons(
                    canSave = bank.anyPicked,
                    needLabel = t(R.string.recipe_choose_bank),
                    onSave = { state.save(bank.toMyRecipe(draft)) },
                    onRemove = { state.remove(draft.id) },
                )
                bank.anyPicked -> PrimaryButton(text = t(R.string.common_add), onClick = { state.add(bank.toMyRecipe(draft)) })
                else -> PrimaryButton(text = t(R.string.recipe_choose_bank), onClick = {}, enabled = false)
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(recipes.myRecipeName(kind, locale), style = Type.title, modifier = Modifier.semantics { heading() })
            // Without the choice of what to read, the hint about app notifications moves up here, as on screen 2.
            if (Edition.isPlay) Txt(t(R.string.recipe_apps_hint), style = Type.titleSub, color = Pick.colors.sub)
            if (editing) MyRecipesSentLine(draft, style = ts(15, 600, 1.5))
        }
        RecipeSettings(bank)
    }
}

/**
 * The buttons under a recipe in use: save — or, while nothing is chosen, what is missing — and remove.
 * Removing is not asked twice, because the list offers to undo it.
 */
@Composable
private fun MyRecipesEditButtons(canSave: Boolean, needLabel: String, onSave: () -> Unit, onRemove: () -> Unit) {
    if (canSave) {
        PrimaryButton(text = t(R.string.common_save), onClick = onSave)
    } else {
        PrimaryButton(text = needLabel, onClick = {}, enabled = false)
    }
    TextButton(
        text = t(R.string.edit_remove),
        onClick = onRemove,
        color = Pick.colors.orange,
    )
}
