package io.github.pickyrelay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.LocalWorld
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.fake.rememberSampleRecipes
import io.github.pickyrelay.ui.kit.CheckRow
import io.github.pickyrelay.ui.kit.Expander
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.PrimaryButton
import io.github.pickyrelay.ui.kit.Segmented
import io.github.pickyrelay.ui.kit.StepBars
import io.github.pickyrelay.ui.kit.TopBar
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.count
import io.github.pickyrelay.ui.kit.currentLocale
import io.github.pickyrelay.ui.kit.growsTo
import io.github.pickyrelay.ui.kit.mustStack
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts

/**
 * A bank to choose in the settings of a recipe: one of the design's sample, or a row of a real recipe (RecipesLive).
 *
 * @param sorted the recipe turns its alerts into amounts and names (for a real recipe: its texts)
 * @param apps the names of its apps
 * @param textsToo it has text alerts to read
 * @param appsSorted its app notifications are turned into amounts too; the banks of the design are the same either way
 * @param appsToo it has an app to read
 */
internal data class SampleBank(
    val id: String,
    val name: String,
    val sorted: Boolean,
    val apps: List<String>,
    val textsToo: Boolean = true,
    val appsSorted: Boolean = sorted,
    val appsToo: Boolean = true,
) {
    /** Whether amounts are read with [way]: 0 texts and app notifications, 1 texts only, 2 app notifications only. */
    fun sortedFor(way: Int): Boolean = when {
        !Edition.readsTexts || way == 2 -> appsSorted
        way == 1 -> sorted
        else -> sorted || appsSorted
    }
}

internal val SampleBanks = listOf(
    SampleBank("nh", "농협은행", true, listOf("NH스마트뱅킹", "NH올원뱅크")),
    SampleBank("kb", "KB국민은행", true, listOf("KB스타뱅킹")),
    SampleBank("wr", "우리은행", true, listOf("우리WON뱅킹")),
    SampleBank("ibk", "IBK기업은행", true, listOf("i-ONE Bank")),
    SampleBank("sh", "신한은행", false, listOf("신한 슈퍼SOL")),
    SampleBank("kk", "카카오뱅크", false, listOf("카카오뱅크"), textsToo = false),
)

/**
 * What the person chose for the bank recipe: what to read, which banks, and what to send.
 * Screen 2 and the "edit" view of "my recipes" (43) both show it.
 */
@Stable
class RecipeSettingsState internal constructor(
    way: Int = 0,
    picked: Set<String> = setOf("nh", "wr"),
    open: Boolean = false,
    flags: Int = 7,
    banks: List<SampleBank> = SampleBanks,
) {
    /** The banks to choose from: those of the design, or the rows of a real recipe. They are not kept with the rest. */
    internal var banks by mutableStateOf(banks)

    /** 0 both, 1 texts only, 2 app notifications only. Where no texts are read, always app notifications only. */
    var way by mutableIntStateOf(way)
    var picked by mutableStateOf(picked)
    var moreOpen by mutableStateOf(open)
    var sendDetails by mutableStateOf(flags and 1 != 0)
    var sendOriginal by mutableStateOf(flags and 2 != 0)
    var onlyOnce by mutableStateOf(flags and 4 != 0)

    /** A bank without text alerts cannot be chosen while only texts are read; nor one without an app while only apps are. */
    internal fun blocked(bank: SampleBank): Boolean = (way == 1 && !bank.textsToo) || (way == 2 && !bank.appsToo)

    private val free: List<SampleBank> get() = banks.filterNot { blocked(it) }
    val allPicked: Boolean get() = free.all { it.id in picked }
    val anyPicked: Boolean get() = free.any { it.id in picked }

    /** The banks that are chosen and can be read the chosen way. */
    internal val chosen: List<SampleBank> get() = free.filter { it.id in picked }

    /** Whether the person chooses between texts and app notifications: not when the banks have only one of the two. */
    internal val choosesWay: Boolean get() = Edition.readsTexts && banks.any { it.textsToo } && banks.any { it.appsToo }

    fun toggleAll() {
        picked = if (allPicked) emptySet() else banks.map { it.id }.toSet()
    }

    fun toggle(id: String) {
        picked = if (id in picked) picked - id else picked + id
    }

    companion object {
        val Saver: Saver<RecipeSettingsState, Any> = Saver(
            save = {
                arrayListOf<Any>(
                    it.way,
                    ArrayList(it.picked),
                    it.moreOpen,
                    (if (it.sendDetails) 1 else 0) or (if (it.sendOriginal) 2 else 0) or (if (it.onlyOnce) 4 else 0),
                )
            },
            restore = { saved ->
                val list = saved as List<*>
                @Suppress("UNCHECKED_CAST")
                RecipeSettingsState(list[0] as Int, (list[1] as List<String>).toSet(), list[2] as Boolean, list[3] as Int)
            },
        )
    }
}

@Composable
fun rememberRecipeSettingsState(): RecipeSettingsState = rememberSaveable(saver = RecipeSettingsState.Saver) { RecipeSettingsState() }

/**
 * Screen 2 — settings of the bank recipe, step 1 of 4.
 *
 * @param id the recipe the person chose on the first screen of the real app; the design shows the bank recipe
 */
@Composable
fun RecipeScreen(id: String? = null) {
    val live = LocalWorld.current.live
    if (live != null) {
        RecipeFirstLive(live, id)
        return
    }
    val nav = LocalNav.current
    val state = rememberRecipeSettingsState()
    val title = rememberSampleRecipes().find("KR", "Bank transactions").name(currentLocale)
    RecipeFirstBanks(title = title, state = state, onNext = { nav.go(Route.Destination()) })
}

/** Screen 2 as it is drawn: the title, the settings of [state], and "next" once a bank is chosen. */
@Composable
internal fun RecipeFirstBanks(title: String, state: RecipeSettingsState, onNext: () -> Unit) {
    val nav = LocalNav.current
    PickScaffold(
        topBar = {
            TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) {
                StepBars(step = 1, label = t(R.string.common_step, "n" to 1))
            }
        },
        bottomBar = {
            if (state.anyPicked) {
                PrimaryButton(text = t(R.string.common_next), onClick = onNext)
            } else {
                PrimaryButton(text = t(R.string.recipe_choose_bank), onClick = {}, enabled = false)
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(title, style = Type.title, modifier = Modifier.semantics { heading() })
            // Without the choice of what to read, the hint about app notifications moves up here.
            if (!Edition.readsTexts) Txt(t(R.string.recipe_apps_hint), style = Type.titleSub, color = Pick.colors.sub)
        }
        RecipeSettings(state)
    }
}

/**
 * The parts of the bank recipe's settings: what to read (where texts are read), the banks, and what is sent.
 * Call it inside the scrolling column of a screen.
 */
@Composable
fun RecipeSettings(state: RecipeSettingsState) {
    val banks = state.banks
    if (state.choosesWay) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // The two questions have lines of 1.4 with the largest text (screen 32).
            Txt(t(R.string.recipe_read_title), style = Type.section, largestLine = 1.4f, modifier = Modifier.semantics { heading() })
            Segmented(
                options = listOf(t(R.string.recipe_both), t(R.string.recipe_texts_only), t(R.string.recipe_apps_only)),
                selected = state.way,
                onSelect = { state.way = it },
            )
            Txt(
                t(if (state.way == 1) R.string.recipe_texts_hint else R.string.recipe_apps_hint),
                style = ts(14, line = 1.5),
                color = Pick.colors.sub,
            )
        }
    }
    BoxWithConstraints {
        val appsOnly = t(R.string.recipe_bank_apps_only)
        val amounts = t(R.string.common_amounts)
        val original = t(R.string.common_original)
        // A bank that cannot be read the chosen way says why when the design has words for it: it has no text alerts.
        val notes = banks.map { bank ->
            bank.name to when {
                state.blocked(bank) -> if (state.way == 1) appsOnly else ""
                bank.sortedFor(state.way) -> amounts
                else -> original
            }
        }
        // The tick box and the room next to it take 24 + 12 of the row.
        val stacked = mustStack(notes, Type.rowLabel, Type.rowNote, width = maxWidth - 24.dp.growsTo(34.dp) - 12.dp.growsTo(16.dp))
        Column {
        Txt(
            t(R.string.recipe_banks_title),
            style = Type.section,
            largestLine = 1.4f,
            modifier = Modifier.padding(bottom = 4.dp).semantics { heading() },
        )
        CheckRow(checked = state.allPicked, onChange = { state.toggleAll() }, label = t(R.string.recipe_banks_all))
        banks.forEachIndexed { index, bank ->
            val apps = if (!Edition.readsTexts) count(R.plurals.recipe_bank_apps, bank.apps.size, "apps" to bank.apps.joinToString(", ")) else null
            if (state.blocked(bank)) {
                CheckRow(
                    checked = false,
                    onChange = {},
                    label = bank.name,
                    sub = apps,
                    note = notes[index].second.ifEmpty { null },
                    enabled = false,
                    dim = true,
                    stacked = stacked,
                )
            } else {
                CheckRow(
                    checked = bank.id in state.picked,
                    onChange = { state.toggle(bank.id) },
                    label = bank.name,
                    sub = apps,
                    note = notes[index].second,
                    stacked = stacked,
                )
            }
        }
        }
    }
    Expander(title = t(R.string.recipe_more), open = state.moreOpen, onToggle = { state.moreOpen = !state.moreOpen }) {
        // One of the two must stay on: turning the last one off turns the other one on.
        CheckRow(
            checked = state.sendDetails,
            onChange = {
                state.sendDetails = it
                if (!it) state.sendOriginal = true
            },
            label = t(R.string.recipe_details),
        )
        CheckRow(
            checked = state.sendOriginal,
            onChange = {
                state.sendOriginal = it
                if (!it) state.sendDetails = true
            },
            label = t(R.string.common_original),
        )
        CheckRow(checked = state.onlyOnce, onChange = { state.onlyOnce = it }, label = t(R.string.recipe_once))
        Txt(
            t(R.string.recipe_need_one),
            style = ts(14, line = 1.5),
            color = Pick.colors.sub,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}
