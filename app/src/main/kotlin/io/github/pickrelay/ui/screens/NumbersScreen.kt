package io.github.pickrelay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.pickrelay.R
import io.github.pickrelay.app.LocalNav
import io.github.pickrelay.app.Route
import io.github.pickrelay.ui.kit.BoxTone
import io.github.pickrelay.ui.kit.ForwardChevron
import io.github.pickrelay.ui.kit.OutlineButton
import io.github.pickrelay.ui.kit.PickInput
import io.github.pickrelay.ui.kit.PickScaffold
import io.github.pickrelay.ui.kit.PrimaryButton
import io.github.pickrelay.ui.kit.ToneBox
import io.github.pickrelay.ui.kit.TopBar
import io.github.pickrelay.ui.kit.Txt
import io.github.pickrelay.ui.kit.WordsAndButton
import io.github.pickrelay.ui.kit.bottomLine
import io.github.pickrelay.ui.kit.count
import io.github.pickrelay.ui.kit.fieldHeight
import io.github.pickrelay.ui.kit.pressable
import io.github.pickrelay.ui.kit.t
import io.github.pickrelay.ui.kit.widestText
import io.github.pickrelay.ui.theme.Pick
import io.github.pickrelay.ui.theme.Type
import io.github.pickrelay.ui.theme.ts

/**
 * A sender of the sample list.
 *
 * @param name whose number it is; set only when a recipe knows it (contact names are never read)
 * @param texts how many texts came from it in the last 30 days
 * @param recipe the person's recipe already reads this sender
 * @param on whether its switch starts switched on
 */
private data class NumbersSender(val number: String, val name: String?, val texts: Int, val recipe: Boolean, val on: Boolean)

/** The sender whose texts the recipe already sorts: it opens screen 14 instead of having a switch. */
private const val NumbersBankName = "농협은행"
private const val NumbersBankNumber = "1588-2100"
private const val NumbersBankTexts = 12

private val NumbersRecent = listOf(
    NumbersSender("1588-5000", "우리은행", 7, recipe = true, on = true),
    NumbersSender("1577-8000", "신한은행", 4, recipe = false, on = true),
    NumbersSender("010-0000-0000", null, 31, recipe = false, on = false),
    NumbersSender("02-000-0000", null, 1, recipe = false, on = false),
)

/** What is typed counts as a sender once it has three digits in a row. */
private val NumbersDigits = Regex("[0-9]{3}")

/**
 * Screens 7 and 24 — "Whose texts should be sent?" The senders of the last 30 days, each with a switch,
 * and a field to add a sender by hand. A sender the recipe sorts opens screen 14.
 *
 * The Play edition has no such screen: it never reads texts, and nothing there leads here.
 *
 * @param ask text access is not on yet (screen 24): only senders typed in by hand can be chosen, and a box
 * offers to turn text access on to see the list
 */
@Composable
fun NumbersScreen(ask: Boolean = false) {
    val nav = LocalNav.current
    // Text access was turned on from this screen: the list appears here, and what was typed in stays.
    var turnedOn by rememberSaveable { mutableStateOf(false) }
    val asking = ask && !turnedOn
    var draft by rememberSaveable { mutableStateOf("") }
    // The senders typed in here, newest first, and their switches.
    var added by rememberSaveable { mutableStateOf(listOf<String>()) }
    var addedOn by rememberSaveable { mutableStateOf(listOf<Boolean>()) }
    var recentOn by rememberSaveable { mutableStateOf(NumbersRecent.map { it.on }) }

    val add: () -> Unit = {
        val number = draft.trim()
        if (NumbersDigits.containsMatchIn(number)) {
            added = listOf(number) + added
            addedOn = listOf(true) + addedOn
            draft = ""
        }
    }
    // With the list shown, the recipe's bank always counts: some of its texts are sent.
    val listed = if (asking) 0 else 1 + recentOn.count { it }
    val chosen = addedOn.count { it } + listed
    val kind = t(R.string.preview_bank)

    PickScaffold(
        topBar = { TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) },
        bottomBar = {
            if (chosen > 0) {
                PrimaryButton(
                    text = count(R.plurals.senders_done, chosen),
                    // Back to where the person came from: "custom setup" the first time, home later.
                    onClick = { if (!nav.back()) nav.go(Route.Pick) },
                )
            } else {
                PrimaryButton(text = t(R.string.senders_ask_need), onClick = {}, enabled = false)
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(t(R.string.senders_title), style = Type.title, modifier = Modifier.semantics { heading() })
            Txt(t(if (asking) R.string.senders_ask_sub else R.string.senders_sub), style = Type.titleSub, color = Pick.colors.sub)
        }
        NumbersAddRow(draft = draft, onDraft = { draft = it }, onAdd = add)
        if (!asking || added.isNotEmpty()) {
            Column {
                if (!asking) NumbersBankRow(kind = kind, onClick = { nav.go(Route.NumberDetail) })
                added.forEachIndexed { index, number ->
                    // A new sender goes on top, so a row is known by its place counted from the end.
                    key(added.size - index) {
                        DetailSwitchRow(
                            title = number,
                            sub = t(R.string.senders_added),
                            checked = addedOn.getOrElse(index) { true },
                            onChange = { on -> addedOn = addedOn.mapIndexed { i, old -> if (i == index) on else old } },
                            switchLabel = t(R.string.common_send_label, "name" to number),
                        )
                    }
                }
                if (!asking) {
                    NumbersRecent.forEachIndexed { index, sender ->
                        val shown = sender.name ?: sender.number
                        DetailSwitchRow(
                            title = shown,
                            sub = when {
                                sender.name == null -> count(R.plurals.senders_row_other, sender.texts)
                                sender.recipe -> count(R.plurals.senders_row_recipe, sender.texts, "number" to sender.number, "kind" to kind)
                                else -> count(R.plurals.senders_row, sender.texts, "number" to sender.number)
                            },
                            checked = recentOn.getOrElse(index) { sender.on },
                            onChange = { on -> recentOn = recentOn.mapIndexed { i, old -> if (i == index) on else old } },
                            switchLabel = t(R.string.common_send_label, "name" to shown),
                        )
                    }
                }
            }
        }
        if (asking) {
            NumbersAskBox(
                // The real app asks Android for text access here. Once it is on, the list is shown in this
                // screen's place: going back does not ask again, and the senders typed in so far are kept.
                onTurnOn = { turnedOn = true },
            )
        }
    }
}

/** The field to type a sender into, with its label above it and "add" next to it. */
@Composable
private fun NumbersAddRow(draft: String, onDraft: (String) -> Unit, onAdd: () -> Unit) {
    val label = t(R.string.senders_add)
    val hint = t(R.string.senders_add_hint)
    WordsAndButton(
        // The field keeps room for its example on one line (16 at each side of it); when it cannot next to
        // the button, the button goes under the field.
        wordsMin = widestText(listOf(hint), ts(16, 500)) + 32.dp,
        gap = 8.dp,
        buttonAtBottom = true,
        words = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // The field says the same aloud, so the label is read once.
                Txt(label, style = Type.section, modifier = Modifier.clearAndSetSemantics { })
                PickInput(
                    value = draft,
                    onValueChange = onDraft,
                    label = label,
                    placeholder = hint,
                    minHeight = 52.dp,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onAdd() }),
                )
            }
        },
        button = {
            OutlineButton(
                text = t(R.string.common_add),
                onClick = onAdd,
                // Its least width stays the design's 72 at every text size: next to a field to write in, every dp
                // the button gains is lost to the number being typed.
                modifier = Modifier.widthIn(min = 72.dp),
                minHeight = fieldHeight(52.dp),
                horizontalPadding = 12.dp,
                style = ts(16, 600),
            )
        },
    )
}

/**
 * The sender the recipe sorts. It has no switch: the row says which kinds of its texts are sent
 * and opens screen 14, where they are chosen.
 */
@Composable
private fun NumbersBankRow(kind: String, onClick: () -> Unit) {
    val groups = listOf(t(R.string.money_in), t(R.string.money_out)).joinToString(", ")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressable(onClick = onClick)
            .bottomLine(Pick.colors.line)
            .heightIn(min = 72.dp)
            // 9 above and below, and 1 more for the divider, which takes room in the design.
            .padding(top = 9.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Txt(NumbersBankName, style = ts(17, 600))
            Txt(
                count(R.plurals.senders_row_recipe, NumbersBankTexts, "number" to NumbersBankNumber, "kind" to kind),
                style = ts(14),
                color = Pick.colors.sub,
            )
            // Blue: this is what leaves the phone.
            Txt(t(R.string.senders_some, "groups" to groups), style = ts(14, 600), color = Pick.colors.blue)
        }
        ForwardChevron()
    }
}

/** Screen 24: what turning text access on shows, and the button that does it. */
@Composable
private fun NumbersAskBox(onTurnOn: () -> Unit) {
    ToneBox(BoxTone.Grey, corner = 18.dp, padding = PaddingValues(horizontal = 16.dp, vertical = 18.dp), gap = 14.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Txt(t(R.string.senders_ask_title), style = ts(17, 700), modifier = Modifier.semantics { heading() })
            Txt(t(R.string.senders_ask_why), style = Type.note, color = Pick.colors.sub)
        }
        OutlineButton(
            text = t(R.string.senders_ask_on),
            onClick = onTurnOn,
            background = Pick.colors.bg,
            minHeight = 48.dp,
            horizontalPadding = 20.dp,
            style = ts(16, 600),
        )
    }
}
