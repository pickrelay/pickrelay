package io.github.pickyrelay.ui.screens

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Live
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.LocalWorld
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.app.bookNow
import io.github.pickyrelay.app.rememberAllowed
import io.github.pickyrelay.app.rememberResumes
import io.github.pickyrelay.app.settingsNow
import io.github.pickyrelay.give.GiveNo
import io.github.pickyrelay.recipe.Book
import io.github.pickyrelay.recipe.RecipeText
import io.github.pickyrelay.relay.Choices
import io.github.pickyrelay.relay.SenderText
import io.github.pickyrelay.relay.Senders
import io.github.pickyrelay.relay.TextKinds
import io.github.pickyrelay.sms.Texts
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.count
import io.github.pickyrelay.ui.kit.currentLocale
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The sample sender and one text of each kind, written the way the bank writes them. */
private const val NumberDetailName = "농협은행"
private const val NumberDetailNumber = "1588-2100"
private const val NumberDetailTexts = 12
private const val NumberDetailMoneyIn = "농협 입금73,000원 12/18 09:12 352-****-4054-93 홍길동 잔액123,189원"
private const val NumberDetailMoneyOut = "농협 출금12,000원 12/19 14:22 352-****-4054-93 김밥집 잔액111,189원"
private const val NumberDetailCode = "농협 인증번호 000000 3분 안에 입력해 주세요"
private const val NumberDetailOther = "(광고) 12월 적금 행사 안내"

/** The place of the one-time codes among the kinds. */
private const val NumberDetailCodesIndex = 2

/** From Android 17 (API 37) on, the phone hands one-time codes to apps up to three hours late. */
private val NumberDetailCodesLate = Build.VERSION.SDK_INT >= 37

private val NumberDetailWords = DetailChoiceWords(
    all = R.string.one_sender_all,
    allWarn = R.string.one_sender_all_warn,
    allNote = null,
    some = R.string.one_sender_some,
    someNote = R.string.one_sender_recipe,
    past = R.plurals.one_sender_past,
    fromNow = R.string.one_sender_from_now,
    pastAdded = R.plurals.one_sender_past_added,
)

/** The same words for a sender no recipe chose the kinds of: without the line that says the recipe did. */
private val NumberDetailOwnWords = DetailChoiceWords(
    all = R.string.one_sender_all,
    allWarn = R.string.one_sender_all_warn,
    allNote = null,
    some = R.string.one_sender_some,
    someNote = null,
    past = R.plurals.one_sender_past,
    fromNow = R.string.one_sender_from_now,
    pastAdded = R.plurals.one_sender_past_added,
)

/**
 * Screen 14 — one sender's texts. The person sends all of them or only some kinds (money in, money out,
 * one-time codes, the rest), sees one text of each kind, and decides whether the texts that already came
 * are sent too. One-time codes are chosen like any other kind: the app does not hold them back.
 *
 * An edition that reads no texts ([Edition.readsTexts]) has no such screen.
 *
 * @param sender in the real app: the sender whose texts are chosen, as the phone wrote it
 */
@Composable
fun NumberDetailScreen(sender: String? = null) {
    val live = LocalWorld.current.live
    val nav = LocalNav.current
    if (live != null) {
        if (sender != null) {
            NumberDetailLive(live, sender)
        } else {
            // Nothing in the real app leads here without a sender: back to the list of senders.
            LaunchedEffect(Unit) { if (!nav.back()) nav.restart(Route.Numbers()) }
            PickScaffold(topColor = Pick.colors.yellow) {}
        }
        return
    }
    val groups = listOf(
        DetailChoiceGroup(t(R.string.money_in), 5, NumberDetailMoneyIn),
        DetailChoiceGroup(t(R.string.money_out), 4, NumberDetailMoneyOut),
        DetailChoiceGroup(t(R.string.common_codes), 1, NumberDetailCode),
        DetailChoiceGroup(t(R.string.one_sender_other), 2, NumberDetailOther),
    )
    // What the recipe chose starts switched on: money in and money out.
    val state = rememberDetailChoiceState(picked = listOf(true, true, false, false))
    DetailChoiceScreen(
        title = NumberDetailName,
        sub = count(R.plurals.one_sender_sub, NumberDetailTexts, "number" to NumberDetailNumber),
        words = NumberDetailWords,
        groups = groups,
        total = NumberDetailTexts,
        state = state,
        onBack = { nav.back() },
        // Back to the list of senders this screen was opened from.
        onDone = { if (!nav.back()) nav.go(Route.Numbers()) },
        bodyBottom = 12.dp,
        groupNote = { index ->
            // Nothing the app can change, so it only says why a code may arrive late.
            if (index == NumberDetailCodesIndex && NumberDetailCodesLate && state.isOn(index)) {
                Txt(t(R.string.one_sender_code_late), style = Type.note, color = Pick.colors.sub)
            }
        },
        footer = { DetailGive(t(R.string.one_sender_contribute)) { nav.go(Route.GiveText()) } },
    )
}

/** How far back the texts of the sender are looked at: the screen says "the last 30 days". */
private const val NumberDetailDays = 30L

/** An example is shown on one line that wraps, as the design draws it; more of a long text than this is not shown. */
private const val NumberDetailExample = 200

/** The name of a kind of texts ([TextKinds]): the four of the design, or the word a recipe looks for. */
@Composable
internal fun textKindName(kind: String): String = when (kind) {
    TextKinds.IN -> t(R.string.money_in)
    TextKinds.OUT -> t(R.string.money_out)
    TextKinds.CODE -> t(R.string.common_codes)
    TextKinds.OTHER -> t(R.string.one_sender_other)
    else -> TextKinds.wordOf(kind) ?: kind
}

/** Whose number [sender] is, as the first recipe of the list that names it says; null when none does. */
internal fun senderNameByRecipe(book: Book?, sender: String): String? {
    for (recipe in book?.recipes.orEmpty()) for (source in recipe.recipe.sources.sms) if (Senders.same(source.from, sender)) return source.label
    return null
}

/** One text as an example of its kind: made one line, and not longer than [NumberDetailExample]. */
private fun exampleOf(body: String): String {
    val line = RecipeText.flatten(body)
    if (line.length <= NumberDetailExample) return line
    // Not in the middle of a character that takes two places (an emoji).
    val end = if (Character.isHighSurrogate(line[NumberDetailExample - 1])) NumberDetailExample - 1 else NumberDetailExample
    return line.substring(0, end) + "…"
}

/**
 * Screen 14 in the real app: which texts of one sender are sent — all of them, or only the kinds the person switches
 * on ([io.github.pickyrelay.relay.Settings.onlyKinds], relay/Sorting). How a text is told to be of a kind is written in
 * relay/TextKinds: what a recipe looks for in this sender's texts (money in, money out), one-time codes, and the rest.
 *
 * The texts of the last 30 days from this sender are read from the phone's message store when the screen opens, to
 * count them by kind and to show the newest of each kind as its example. They are read for this sender only, shown
 * here and kept nowhere. Every switch changes the settings at once. Texts that came before are not sent.
 *
 * With every kind switched off the sender is no longer chosen (its line in the list of senders is off), and switching
 * a kind on chooses it again. While only a recipe reads the sender and nothing was changed here, the kinds that are on
 * are the ones that recipe looks for, and the screen says so.
 */
@Composable
private fun NumberDetailLive(live: Live, sender: String) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val settings = live.settingsNow()
    val book = live.bookNow()
    val allowed = rememberAllowed(live)
    val resumes = rememberResumes()
    val offer = live.giveTextOffer(sender)
    // Null until the phone answered. Asked again when the screen comes back: a text may have come meanwhile.
    val texts by produceState<List<SenderText>?>(null, sender, allowed.texts, resumes) {
        value = if (!allowed.texts) {
            null
        } else {
            withContext(Dispatchers.IO) {
                val since = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(NumberDetailDays)
                runCatching { Texts.textsOf(context, sender, since) }.getOrDefault(emptyList())
            }
        }
    }
    // The kinds that were on before "send all" was switched on: they are on again when it is switched off.
    var before by rememberSaveable { mutableStateOf(ArrayList<String>()) }
    val back = { if (!nav.back()) nav.restart(Route.Numbers()) }
    // Without text access there is nothing to list: the list of senders offers to turn it on.
    if (!allowed.texts) {
        LaunchedEffect(Unit) { back() }
        PickScaffold(topColor = Pick.colors.yellow) {}
        return
    }
    val came = texts
    // The moment before the real app has read what was chosen and what came: nothing can be said yet.
    if (settings == null || book == null || came == null) {
        PickScaffold(topColor = Pick.colors.yellow) {}
        return
    }
    val known = remember(settings, book, sender) { TextKinds.known(settings, book, sender) }
    val now = remember(settings, known, sender) { TextKinds.now(settings, known, sender) }
    val kinds = known.kinds
    val byKind = remember(came, known) { came.groupBy { TextKinds.of(known, it.body) } }
    val names = kinds.map { textKindName(it) }
    val groups = remember(byKind, names) {
        kinds.mapIndexed { index, kind ->
            val of = byKind[kind].orEmpty()
            // The newest one with words: a long text whose words are not written yet has none to show.
            DetailChoiceGroup(names[index], of.size, of.firstOrNull { it.body.isNotBlank() }?.let { exampleOf(it.body) }.orEmpty())
        }
    }
    val state = remember(groups, now) { DetailChoiceState(all = now.all, picked = kinds.map { !now.all && it in now.kinds }) }
    val region = currentLocale.country
    val shown = remember(sender, region) { senderShown(sender, region) }
    // Whose number it is, when a recipe says so, as the list of senders names it: a sender a recipe in use reads, or
    // one that texts came from. Contacts are never read.
    val name = remember(book, sender, known.inUse, came.isNotEmpty()) {
        if (known.inUse || came.isNotEmpty()) senderNameByRecipe(book, sender) else null
    }
    DetailChoiceScreen(
        title = name ?: shown,
        sub = count(R.plurals.one_sender_sub, came.size, "number" to shown),
        // The line about the recipe is true while the sender is left to its recipe.
        words = if (now.byRecipe) NumberDetailWords else NumberDetailOwnWords,
        groups = groups,
        total = came.size,
        state = state,
        onBack = { back() },
        onDone = { back() },
        bodyBottom = 12.dp,
        askPast = false,
        groupNote = { index ->
            // Nothing the app can change, so it only says why a code may arrive late.
            if (kinds[index] == TextKinds.CODE && NumberDetailCodesLate && state.isOn(index)) {
                Txt(t(R.string.one_sender_code_late), style = Type.note, color = Pick.colors.sub)
            }
        },
        footer = {
            when (offer) {
                // The texts read here are not handed on: the person pastes the one to contribute.
                GiveTextOffer.Give -> DetailGive(t(R.string.one_sender_contribute)) {
                    live.startGiving()
                    nav.go(Route.GiveText(sender))
                }
                GiveTextOffer.Person -> DetailGiveRefused(GiveNo.PERSON)
                GiveTextOffer.None, null -> Unit
            }
        },
        onAll = {
            if (!now.all) before = ArrayList(now.kinds)
            // Nothing was on before: what the recipe looks for, when a recipe reads the sender; else nothing.
            val earlier = before.toSet().ifEmpty { if (known.inUse && !known.wantsAll) known.wanted else emptySet() }
            live.change { s ->
                val all = TextKinds.now(s, TextKinds.known(s, book, sender), sender).all
                Choices.senderKinds(s, book, sender, if (all) earlier else null)
            }
        },
        onToggle = { index ->
            val kind = kinds[index]
            live.change { s ->
                val k = TextKinds.known(s, book, sender)
                val n = TextKinds.now(s, k, sender)
                // Everything was sent: turning one off keeps the others on. A kind that is listed no more is dropped.
                val on = k.kinds.filterTo(LinkedHashSet()) { n.all || it in n.kinds }
                Choices.senderKinds(s, book, sender, if (kind in on) on - kind else on + kind)
            }
        },
    )
}
