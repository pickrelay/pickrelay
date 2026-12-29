package io.github.pickyrelay.ui.screens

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
import android.telephony.PhoneNumberUtils
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.Live
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.LocalWorld
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.app.bookNow
import io.github.pickyrelay.app.rememberAllowed
import io.github.pickyrelay.app.rememberResumes
import io.github.pickyrelay.app.settingsNow
import io.github.pickyrelay.recipe.Recipe
import io.github.pickyrelay.relay.Choices
import io.github.pickyrelay.relay.Chooser
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.Reading
import io.github.pickyrelay.relay.RecentSender
import io.github.pickyrelay.relay.Senders
import io.github.pickyrelay.relay.TextKinds
import io.github.pickyrelay.sms.Texts
import io.github.pickyrelay.ui.permission.rememberPermissionGrantAction
import io.github.pickyrelay.ui.kit.BoxTone
import io.github.pickyrelay.ui.kit.ForwardChevron
import io.github.pickyrelay.ui.kit.OutlineButton
import io.github.pickyrelay.ui.kit.PickInput
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.PrimaryButton
import io.github.pickyrelay.ui.kit.ToneBox
import io.github.pickyrelay.ui.kit.TopBar
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.WordsAndButton
import io.github.pickyrelay.ui.kit.bottomLine
import io.github.pickyrelay.ui.kit.count
import io.github.pickyrelay.ui.kit.currentLocale
import io.github.pickyrelay.ui.kit.fieldHeight
import io.github.pickyrelay.ui.kit.pressable
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.kit.widestText
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
 * An edition that reads no texts ([Edition.readsTexts]) has no such screen, and nothing there leads here.
 *
 * @param ask text access is not on yet (screen 24): only senders typed in by hand can be chosen, and a box
 * offers to turn text access on to see the list. In the Play edition the blue box of screen 28 comes first
 */
@Composable
fun NumbersScreen(ask: Boolean = false) {
    val live = LocalWorld.current.live
    if (live != null) {
        NumbersLive(live)
        return
    }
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
                if (!asking) {
                    NumbersSomeRow(
                        title = NumbersBankName,
                        sub = count(R.plurals.senders_row_recipe, NumbersBankTexts, "number" to NumbersBankNumber, "kind" to kind),
                        groups = listOf(t(R.string.money_in), t(R.string.money_out)),
                        onClick = { nav.go(Route.NumberDetail()) },
                    )
                }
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
            if (Edition.isPlay) TextsTellFirst(settings = null)
            NumbersAskBox(
                // The real app asks Android for text access here. Once it is on, the list is shown in this
                // screen's place: going back does not ask again, and the senders typed in so far are kept.
                onTurnOn = { turnedOn = true },
            )
        }
    }
}

/** How far back the list of senders looks: the screen says "the last 30 days". */
private const val NumbersDays = 30L

/** What is typed counts as a sender once this much of it is left to compare by: three digits, or three letters. */
private const val NumbersLeast = 3

/**
 * The same screen in the real app. The list is made from the phone's message store (who sent each text of the last
 * 30 days and when, never its words) once text access is on; until then only senders typed in can be chosen
 * (screen 24). Every switch changes at once what is sent, as [Chooser] decides it: with texts set to "all", a switch
 * that is turned off leaves that sender out.
 *
 * A sender has a name only when a recipe of the recipe list knows whose number it is; contacts are never read. A
 * sender that a recipe in use reads is listed with the others and says so.
 *
 * While texts can be read, pressing a sender opens its texts (screen 14). A sender of whose texts only some kinds are
 * sent (relay/TextKinds: a recipe that looks for words reads it, or the person chose kinds there) has no switch, as
 * the design draws it: its row says in blue which kinds go, and they are changed on screen 14. Every other sender has
 * a switch for all of its texts; turning it off takes the sender out of the recipe that read it (relay/Choices).
 */
@Composable
private fun NumbersLive(live: Live) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val settings = live.settingsNow()
    val book = live.bookNow()
    val allowed = rememberAllowed(live)
    val askTexts = rememberPermissionGrantAction(Texts.textPermissions)
    val resumes = rememberResumes()
    var draft by rememberSaveable { mutableStateOf("") }
    // The senders typed in here, newest first: they stay in the list when they are switched off again.
    var typed by rememberSaveable { mutableStateOf(listOf<String>()) }
    val asking = !allowed.texts
    // Null until the phone answered. Asked again when the screen comes back: a text may have come meanwhile.
    val recent by produceState<List<RecentSender>?>(null, allowed.texts, resumes) {
        value = if (!allowed.texts) {
            null
        } else {
            withContext(Dispatchers.IO) {
                val since = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(NumbersDays)
                runCatching { Texts.recentSenders(context, since) }.getOrDefault(emptyList())
            }
        }
    }

    val texts = settings?.texts ?: Reading()
    val all = texts.mode == Mode.ALL
    val listed = recent.orEmpty()
    // What was typed in before (chosen, or left out of "all") and is not in the list of the last 30 days.
    // The chosen ones are the ones chosen by hand and the ones the recipes in use read.
    val byChoice = settings?.let { Chooser.chosenSenders(it) }.orEmpty()
    val stored = (if (all) texts.skipped else byChoice).filter { old -> listed.none { Senders.same(it.sender, old) } }
    val added = (typed + stored.sorted()).fold(listOf<String>()) { shown, sender ->
        if (Senders.inList(sender, shown) || listed.any { Senders.same(it.sender, sender) }) shown else shown + sender
    }
    val chosen = byChoice.size
    // Whose number a recipe of the list says it is, and the recipe in use that reads it.
    val known = remember(book) { book?.recipes.orEmpty().flatMap { loaded -> loaded.recipe.sources.sms.map { it to loaded.recipe } } }
    val nameOf: (String) -> String? = { sender -> known.firstOrNull { Senders.same(it.first.from, sender) }?.first?.label }
    val bankKind = t(R.string.preview_bank)
    // The recipe in use that reads a sender.
    val readBy: (String) -> Recipe? = { sender ->
        settings?.recipes?.firstOrNull { Senders.inList(sender, it.senders) }?.let { use -> book?.get(use.id)?.recipe }
    }
    // A sender has a name when a recipe in use reads it, or when it is on the list of the last 30 days and a recipe
    // knows it. One the person typed in stays the number they typed.
    val titleOf: (sender: String, shown: String, typedIn: Boolean) -> String = { sender, shown, typedIn ->
        if (readBy(sender) != null || !typedIn) nameOf(sender) ?: shown else shown
    }
    // [texts]: how many texts came in the last 30 days; null when that is not known (text access is off).
    val subOf: @Composable (sender: String, shown: String, texts: Int?, typedIn: Boolean) -> String = { sender, shown, n, typedIn ->
        val reading = readBy(sender)
        when {
            reading != null && n == null -> shown
            // The design names the kind of a recipe for banks only.
            reading != null && reading.category == "transactions" -> count(R.plurals.senders_row_recipe, n ?: 0, "number" to shown, "kind" to bankKind)
            reading != null -> count(R.plurals.senders_row, n ?: 0, "number" to shown)
            typedIn -> t(R.string.senders_added)
            nameOf(sender) != null -> count(R.plurals.senders_row, n ?: 0, "number" to shown)
            else -> count(R.plurals.senders_row_other, n ?: 0)
        }
    }

    val add: () -> Unit = {
        val sender = draft.trim()
        if (Senders.key(sender).length >= NumbersLeast) {
            if (!Senders.inList(sender, typed)) typed = listOf(sender) + typed
            live.change { Choices.sender(it, sender, send = true) }
            draft = ""
        }
    }

    // One row of the list. [texts]: how many texts came in the last 30 days; null when that is not known.
    val row: @Composable (sender: String, texts: Int?, typedIn: Boolean) -> Unit = row@{ sender, n, typedIn ->
        val chosenNow = settings ?: return@row
        val shown = shownNumber(sender)
        val title = titleOf(sender, shown, typedIn)
        val sub = subOf(sender, shown, n, typedIn)
        // The words of a sender's texts are opened there: only while texts can be read.
        val open = if (asking) null else ({ nav.go(Route.NumberDetail(sender)) })
        val kinds = remember(chosenNow, book, sender) { TextKinds.known(chosenNow, book, sender) }
        val now = remember(chosenNow, kinds, sender) { TextKinds.now(chosenNow, kinds, sender) }
        if (open != null && now.some) {
            NumbersSomeRow(title = title, sub = sub, groups = kinds.kinds.filter { it in now.kinds }.map { textKindName(it) }, onClick = open)
        } else {
            DetailSwitchRow(
                title = title,
                sub = sub,
                checked = Chooser.textChosen(chosenNow, sender),
                onChange = { on -> live.change { Choices.sender(it, sender, on) } },
                switchLabel = t(R.string.common_send_label, "name" to title),
                onOpen = open,
            )
        }
    }

    PickScaffold(
        topBar = { TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) },
        bottomBar = {
            if (settings == null) return@PickScaffold
            // Back to where the person came from: "custom setup" the first time, home later.
            val done = { if (!nav.back()) nav.go(Route.Pick) }
            when {
                // Everything is sent but what was switched off here: there is no number of senders to tell.
                all -> PrimaryButton(text = t(R.string.one_done), onClick = done)
                chosen > 0 || !asking -> PrimaryButton(text = count(R.plurals.senders_done, chosen), onClick = done)
                else -> PrimaryButton(text = t(R.string.senders_ask_need), onClick = {}, enabled = false)
            }
        },
    ) {
        if (settings == null) return@PickScaffold
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(t(R.string.senders_title), style = Type.title, modifier = Modifier.semantics { heading() })
            Txt(t(if (asking) R.string.senders_ask_sub else R.string.senders_sub), style = Type.titleSub, color = Pick.colors.sub)
        }
        NumbersAddRow(draft = draft, onDraft = { draft = it }, onAdd = add)
        if (added.isNotEmpty() || listed.isNotEmpty()) {
            Column {
                added.forEach { sender ->
                    // Not on the list of the last 30 days: no text came, when the list could be read.
                    key("added", Senders.key(sender)) { row(sender, if (asking) null else 0, true) }
                }
                listed.forEach { sender ->
                    key("recent", Senders.key(sender.sender)) { row(sender.sender, sender.texts, false) }
                }
            }
        }
        // Android's own question. Once text access is on, the list is shown in this screen's place, and the
        // senders typed in so far are kept.
        if (asking) {
            // Google Play: what is read and where it goes is said right before it is asked, here as on screen 28.
            if (Edition.isPlay) TextsTellFirst(settings)
            NumbersAskBox(onTurnOn = askTexts)
        }
    }
}

/** A sender the way the phone writes numbers ("1588-0000"); a name, or a number it cannot shape, as it is. */
@Composable
private fun shownNumber(sender: String): String {
    val region = currentLocale.country
    return remember(sender, region) { senderShown(sender, region) }
}

/**
 * A sender the way the country [region] writes numbers ("1588-0000"); a name, or a number it cannot shape, as it is.
 * Contacts are never looked up: the number is shown as it came (design §59).
 */
internal fun senderShown(sender: String, region: String): String =
    if (sender.any { it.isLetter() } || region.isEmpty()) {
        sender
    } else {
        runCatching { PhoneNumberUtils.formatNumber(sender, region) }.getOrNull()?.takeIf { it.isNotBlank() } ?: sender
    }

/** The field to type a sender into, with its label above it and "add" next to it. */
@Composable
private fun NumbersAddRow(draft: String, onDraft: (String) -> Unit, onAdd: () -> Unit) {
    val label = t(R.string.senders_add)
    // A number shaped like the ones of the phone's country. A country without an example gets no hint: the numbers
    // of another country would be the wrong shape.
    val hint = exampleNow()?.sender?.let { t(R.string.senders_add_hint, "number" to it) }.orEmpty()
    WordsAndButton(
        // The field keeps room for its example on one line (16 at each side of it); when it cannot next to
        // the button, the button goes under the field. Without an example it keeps room for a number of eight digits.
        wordsMin = widestText(listOf(hint.ifEmpty { "00000000" }), ts(16, 500)) + 32.dp,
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
 * A sender of whose texts only some kinds are sent: the one the recipe sorts, or one the person chose kinds for. It
 * has no switch: the row says which kinds of its texts are sent and opens screen 14, where they are chosen.
 *
 * @param groups the names of the kinds that are sent
 */
@Composable
private fun NumbersSomeRow(title: String, sub: String, groups: List<String>, onClick: () -> Unit) {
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
            Txt(title, style = ts(17, 600))
            Txt(sub, style = ts(14), color = Pick.colors.sub)
            // Blue: this is what leaves the phone.
            if (groups.isNotEmpty()) {
                Txt(t(R.string.senders_some, "groups" to groups.joinToString(", ")), style = ts(14, 600), color = Pick.colors.blue)
            }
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
            text = t(if (Edition.isPlay) R.string.perm_agree else R.string.senders_ask_on),
            onClick = onTurnOn,
            background = Pick.colors.bg,
            minHeight = 48.dp,
            horizontalPadding = 20.dp,
            style = ts(16, 600),
        )
    }
}
