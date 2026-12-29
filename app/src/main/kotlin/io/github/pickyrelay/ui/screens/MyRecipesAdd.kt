package io.github.pickyrelay.ui.screens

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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.MyRecipesView
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.fake.SampleRecipe
import io.github.pickyrelay.fake.SampleRecipes
import io.github.pickyrelay.relay.RecipeUse
import io.github.pickyrelay.ui.kit.BoxTone
import io.github.pickyrelay.ui.kit.CheckRow
import io.github.pickyrelay.ui.kit.DownChevron
import io.github.pickyrelay.ui.kit.HalfButton
import io.github.pickyrelay.ui.kit.LockIcon
import io.github.pickyrelay.ui.kit.OutlineCard
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.PrimaryButton
import io.github.pickyrelay.ui.kit.StepBars
import io.github.pickyrelay.ui.kit.TextButton
import io.github.pickyrelay.ui.kit.Tone
import io.github.pickyrelay.ui.kit.ToneBox
import io.github.pickyrelay.ui.kit.TopBar
import io.github.pickyrelay.ui.kit.TwoButtons
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.count
import io.github.pickyrelay.ui.kit.currentLocale
import io.github.pickyrelay.ui.kit.growsTo
import io.github.pickyrelay.ui.kit.mustStack
import io.github.pickyrelay.ui.kit.pressable
import io.github.pickyrelay.ui.kit.richCount
import io.github.pickyrelay.ui.kit.scaled
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts

/**
 * Screen 40 — "Add a recipe". It looks like the first screen: the recipes of a country, one of them chosen.
 * A recipe already in use is grey and cannot be chosen again.
 */
@Composable
internal fun MyRecipesAddView(state: MyRecipesState, catalog: MyRecipesCatalog, bank: RecipeSettingsState) {
    val nav = LocalNav.current
    val locale = currentLocale
    val here = catalog.recipes.of(state.country).mapNotNull { recipe -> catalog.kindOf(recipe)?.let { kind -> kind to recipe } }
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
            val fit = kind.fit
            if (fit != null) {
                Box(
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .background(Pick.colors.yellow, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Txt(
                        count(R.plurals.add_fits, kind.savedOf(fit), "app" to kind.label(fit)),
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
internal fun MyRecipesSetupView(state: MyRecipesState, catalog: MyRecipesCatalog, bank: RecipeSettingsState, draft: MyRecipeEntry) {
    val kind = catalog.kind(draft.id)
    if (kind.isBank) {
        MyRecipesBankView(state, catalog, bank, draft, kind)
    } else {
        MyRecipesSourcesView(state, catalog, draft, kind)
    }
}

/**
 * "Add" or "save" was pressed for [entry]: when texts or app notifications are switched off and the recipe reads
 * them, the person is asked once whether to switch them on (docs/구상.md §13-1). The design has nothing switched off.
 *
 * @param open the app whose chats are chosen right after (a messenger)
 */
private fun MyRecipesState.commit(catalog: MyRecipesCatalog, entry: MyRecipeEntry, open: String? = null) {
    val (senders, apps) = if (catalog.textsOff || catalog.appsOff) catalog.counts(entry) else 0 to 0
    commit(entry, texts = catalog.textsOff && senders > 0, apps = catalog.appsOff && apps > 0, open = open)
}

/**
 * The question in the place of the button: what the recipe reads is switched off. Either answer puts the recipe in
 * use; "later" leaves it off, and the recipe reads nothing of it until it is switched on.
 */
@Composable
private fun MyRecipesAskOff(ask: MyRecipesAsk, onAnswer: (Boolean) -> Unit) {
    Txt(
        t(if (ask.aboutTexts) R.string.add_texts_off else R.string.add_apps_off),
        style = ts(15, line = 1.5),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    TwoButtons {
        HalfButton(text = t(R.string.perm_later), onClick = { onAnswer(false) })
        HalfButton(text = t(R.string.common_turn_on), onClick = { onAnswer(true) }, tone = Tone.Blue)
    }
}

@Composable
private fun MyRecipesSourcesView(state: MyRecipesState, catalog: MyRecipesCatalog, draft: MyRecipeEntry, kind: MyRecipeKind) {
    val nav = LocalNav.current
    val locale = currentLocale
    val recipe = catalog.recipe(kind)
    val editing = state.view == MyRecipesView.Edit
    val none = kind.sources.none { it in draft.picked }
    // Notifications of a ticked app may already be saved on this phone: then they can be sent too.
    val past = if (catalog.pastToo) kind.sources.filter { it in draft.picked }.sumOf { kind.savedOf(it) } else 0
    val ask = state.ask

    PickScaffold(
        topBar = { TopBar(onBack = { state.back() }, backLabel = t(R.string.common_back)) },
        bottomGap = if (editing) 4.dp else 8.dp,
        // The design leaves 12 under the text button that ends the bar of a recipe in use.
        bottomPadding = if (editing) 12.dp else 24.dp,
        bottomBar = {
            when {
                ask != null -> MyRecipesAskOff(ask, onAnswer = { state.answer(it) })
                editing -> MyRecipesEditButtons(
                    canSave = !none,
                    needLabel = t(R.string.add_choose),
                    onSave = { state.commit(catalog, draft) },
                    onRemove = { state.remove(draft.id) { catalog.counts(it) } },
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
                // The real app puts the recipe in use first, sending nothing of the app until a chat is chosen.
                kind.chats -> PrimaryButton(
                    text = t(R.string.add_choose_chats),
                    onClick = {
                        if (state.store == null) {
                            nav.go(Route.AppDetail())
                        } else {
                            state.commit(catalog, draft, open = draft.picked.firstNotNullOfOrNull { RecipeUse.appOf(it) })
                        }
                    },
                )
                else -> PrimaryButton(text = t(R.string.common_add), onClick = { state.commit(catalog, draft) })
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(catalog.name(kind, locale), style = Type.title, modifier = Modifier.semantics { heading() })
            if (recipe != null) Txt(recipe.description(locale), style = Type.titleSub, color = Pick.colors.sub)
        }
        if (editing) MyRecipesSentLine(draft, style = ts(15, 600, 1.5))
        MyRecipesSourceList(kind = kind, picked = draft.picked, onToggle = { state.toggle(it) })
        // A recipe only says what to read. Where it goes stays what the person set. (Nothing to say before there is a server.)
        val host = catalog.host
        if (host != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                LockIcon(color = Pick.colors.ink)
                Txt(
                    t(R.string.update_dest, "host" to host),
                    style = ts(14, line = 1.5),
                    color = Pick.colors.sub,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * The apps or senders a recipe can read, to tick one by one; next to each, how many of its notifications are already
 * saved on this phone. Call it inside the scrolling column of a screen.
 */
@Composable
internal fun MyRecipesSourceList(kind: MyRecipeKind, picked: Set<String>, onToggle: (String) -> Unit) {
    BoxWithConstraints {
        val notes = kind.sources.map { source ->
            val saved = kind.savedOf(source)
            kind.label(source) to (if (saved > 0) count(R.plurals.saved_title, saved) else null)
        }
        // The tick box and the room next to it take 24 + 12 of the row.
        val stacked = mustStack(notes, Type.rowLabel, Type.rowNote, width = maxWidth - 24.dp.growsTo(34.dp) - 12.dp.growsTo(16.dp))
        Column {
            Txt(
                t(R.string.recipe_read_title),
                style = Type.section,
                modifier = Modifier.padding(bottom = 4.dp).semantics { heading() },
            )
            kind.sources.forEachIndexed { index, source ->
                CheckRow(
                    checked = source in picked,
                    onChange = { onToggle(source) },
                    label = notes[index].first,
                    note = notes[index].second,
                    stacked = stacked,
                )
            }
            if (!Edition.readsTexts || kind.way == 2) {
                Txt(
                    t(R.string.add_apps_hint),
                    style = ts(14, line = 1.5),
                    color = Pick.colors.sub,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
        }
    }
}

/**
 * Step 1 of 4 for a recipe without banks, in the real app: the list of what it can read, as where a recipe is added
 * later (screen 42), under the step bars of the first screens. The design draws this step for the bank recipe only.
 */
@Composable
internal fun RecipeFirstSources(
    title: String,
    description: String,
    kind: MyRecipeKind,
    picked: Set<String>,
    onToggle: (String) -> Unit,
    onNext: () -> Unit,
) {
    val nav = LocalNav.current
    PickScaffold(
        topBar = {
            TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) {
                StepBars(step = 1, label = t(R.string.common_step, "n" to 1))
            }
        },
        bottomBar = {
            if (kind.sources.any { it in picked }) {
                PrimaryButton(text = t(R.string.common_next), onClick = onNext)
            } else {
                PrimaryButton(text = t(R.string.add_choose), onClick = {}, enabled = false)
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(title, style = Type.title, modifier = Modifier.semantics { heading() })
            if (description.isNotEmpty()) Txt(description, style = Type.titleSub, color = Pick.colors.sub)
        }
        MyRecipesSourceList(kind = kind, picked = picked, onToggle = onToggle)
    }
}

@Composable
private fun MyRecipesBankView(
    state: MyRecipesState,
    catalog: MyRecipesCatalog,
    bank: RecipeSettingsState,
    draft: MyRecipeEntry,
    kind: MyRecipeKind,
) {
    val locale = currentLocale
    val editing = state.view == MyRecipesView.Edit
    val ask = state.ask
    // The banks are not kept with the choices: after the screen was made again they are told again.
    if (bank.banks != kind.banks) bank.banks = kind.banks
    PickScaffold(
        topBar = { TopBar(onBack = { state.back() }, backLabel = t(R.string.common_back)) },
        bodyPadding = PaddingValues(start = 24.dp, top = 8.dp, end = 24.dp, bottom = 12.dp),
        bodyGap = 16.dp,
        bottomGap = if (editing) 4.dp else 8.dp,
        // The design leaves 12 under the text button that ends the bar of a recipe in use.
        bottomPadding = if (editing) 12.dp else 24.dp,
        bottomBar = {
            when {
                ask != null -> MyRecipesAskOff(ask, onAnswer = { state.answer(it) })
                editing -> MyRecipesEditButtons(
                    canSave = bank.anyPicked,
                    needLabel = t(R.string.recipe_choose_bank),
                    onSave = { state.commit(catalog, bank.toMyRecipe(draft)) },
                    onRemove = { state.remove(draft.id) { catalog.counts(it) } },
                )
                bank.anyPicked -> PrimaryButton(text = t(R.string.common_add), onClick = { state.commit(catalog, bank.toMyRecipe(draft)) })
                else -> PrimaryButton(text = t(R.string.recipe_choose_bank), onClick = {}, enabled = false)
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(catalog.name(kind, locale), style = Type.title, modifier = Modifier.semantics { heading() })
            // Without the choice of what to read, the hint about app notifications moves up here, as on screen 2.
            if (!Edition.readsTexts) Txt(t(R.string.recipe_apps_hint), style = Type.titleSub, color = Pick.colors.sub)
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
