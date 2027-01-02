package io.github.pickyrelay.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Live
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.LocalWorld
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.app.appNamer
import io.github.pickyrelay.app.bookNow
import io.github.pickyrelay.app.fromDb
import io.github.pickyrelay.app.givenNow
import io.github.pickyrelay.fake.SampleRecipes
import io.github.pickyrelay.give.Draft
import io.github.pickyrelay.give.GiveClient
import io.github.pickyrelay.give.GiveFail
import io.github.pickyrelay.give.GiveState
import io.github.pickyrelay.give.Giving
import io.github.pickyrelay.give.Masking
import io.github.pickyrelay.permission.Permissions
import io.github.pickyrelay.relay.KeptWords
import io.github.pickyrelay.security.BoxUnavailable
import io.github.pickyrelay.security.unwrapString
import io.github.pickyrelay.store.RelayDb
import io.github.pickyrelay.store.StoreJson
import io.github.pickyrelay.ui.kit.BoxTone
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.PrimaryButton
import io.github.pickyrelay.ui.kit.TextButton
import io.github.pickyrelay.ui.kit.Tone
import io.github.pickyrelay.ui.kit.ToneBox
import io.github.pickyrelay.ui.kit.TopBar
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.currentLocale
import io.github.pickyrelay.ui.kit.mustStack
import io.github.pickyrelay.ui.kit.pressable
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.kit.widestText
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.security.SecureRandom
import java.util.Locale

// The notification whose format is contributed: a delivery notice that came through a messenger app.
private const val DonateAppName = "카카오톡"
private const val DonatePackage = "com.kakao.talk"
private const val DonateCountry = "KR"
private const val DonateLanguage = "ko"
private const val DonateHead = "CJ대한통운"
private val DonateSampleWords = listOf("홍길동", "고객님의", "상품이", "오늘", "17~19시에", "도착할", "예정입니다.", "운송장 5820-1174-3096")

/** The words of a text that was pasted instead: a deposit, its digits replaced and the name in it hidden. */
private val DonateTextSampleWords = listOf("농협", "입금58,214원", "03/27", "08:51", "614-****-7302-58", "홍길동", "잔액901,337원")
private const val DonateTextSampleName = 5

/** The code GitHub gives for "post with my GitHub name", and how long it can be used. */
private const val DonateCode = "WDJB-MJHT"
private const val DonateCodeMinutes = 15

private val DonateValueStyle = ts(15, line = 1.4)
private val DonateWordStyle = ts(17, 500)
private val DonateColumnGap = 14.dp

/** How far the contribution got: choosing what to hide, entering the code on GitHub, or posted. */
private enum class DonateStep { Ready, Code, Sent }

/**
 * A word of the preview as the screen draws it.
 *
 * @param locked it stays hidden whatever is pressed: a link or a mail address
 * @param newLine it begins a new line of the notification
 */
private class DonateWord(val text: String, val hidden: Boolean, val locked: Boolean = false, val newLine: Boolean = false, val onFlip: () -> Unit)

/**
 * Screen 13 — "This is what goes public". Before the format of a notification or a text is contributed, the person
 * sees exactly what will be posted (app or sender, country, title, text) and can hide more words by pressing them.
 * It is posted without a name, or with their GitHub name after they entered a code on GitHub.
 *
 * @param app in the real app: the package name of the app whose notification is contributed
 * @param sender for a text that was pasted (52): its sender, as the phone wrote it
 */
@Composable
fun DonateScreen(app: String? = null, sender: String? = null) {
    val live = LocalWorld.current.live
    if (live != null) {
        if (sender != null) DonateTextLive(live, sender) else DonateLive(live, app)
        return
    }
    val nav = LocalNav.current
    val locale = currentLocale
    var step by rememberSaveable { mutableStateOf(DonateStep.Ready) }
    var headHidden by rememberSaveable { mutableStateOf(false) }
    val words = if (sender != null) DonateTextSampleWords else DonateSampleWords
    // One bit per word of the text. The name was hidden before the screen opened.
    var hiddenWords by rememberSaveable { mutableIntStateOf(if (sender != null) 1 shl DonateTextSampleName else 1) }
    val sent = step == DonateStep.Sent

    DonateFrame(
        sent = sent,
        editable = !sent,
        name = sender ?: DonateAppName,
        pkg = if (sender != null) null else DonatePackage,
        place = donatePlace(DonateCountry, DonateLanguage, locale),
        head = if (sender != null) emptyList() else listOf(DonateWord(DonateHead, headHidden) { headHidden = !headHidden }),
        body = words.mapIndexed { index, word ->
            val bit = 1 shl index
            DonateWord(word, (hiddenWords and bit) != 0) { hiddenWords = hiddenWords xor bit }
        },
        onBack = { nav.back() },
    ) {
        when (step) {
            DonateStep.Ready -> {
                DonateCheck()
                PrimaryButton(text = t(R.string.give_send), onClick = { step = DonateStep.Sent }, tone = Tone.Blue)
                TextButton(text = t(R.string.give_send_github), onClick = { step = DonateStep.Code })
            }
            // Will copy the code and open GitHub's page for entering it; it is posted once the person allowed it there.
            DonateStep.Code -> DonateCodeBar(DonateCode, DonateCodeMinutes, onOpen = { step = DonateStep.Sent }, onCancel = { step = DonateStep.Ready })
            DonateStep.Sent -> {
                PrimaryButton(text = t(R.string.give_see), onClick = { nav.go(Route.MyDonations) })
                TextButton(text = t(R.string.common_done), onClick = { nav.backTo(if (sender != null) Route.NumberDetail() else Route.AppDetail()) })
            }
        }
    }
}

/** "대한민국, 한국어": the country and the language a format is posted with. */
private fun donatePlace(country: String, language: String, locale: Locale): String {
    val where = SampleRecipes.countryName(country, locale)
    val spoken = Locale.forLanguageTag(language).getDisplayLanguage(locale)
    return if (spoken.isEmpty()) where else "$where, $spoken"
}

/** The preview kept while the person may come back to it. Never in saved state: it holds words of a notification. */
private const val DonateMemory = "give.preview"

/** How many of an app's newest kept notifications are looked through for one to contribute. */
private const val DonateLook = 200

/**
 * The preview with what the person hid so far. It lives in the app's memory ([Live.memory]) while the screen may
 * come back: the phone was turned, or the person went to the browser to approve the code.
 *
 * @param of what it was made for: the package name of an app, or the sender of a text as the phone wrote it
 */
private class DonateHeld(val of: String, val preview: Giving.Preview) {
    val headHidden = mutableStateListOf<Boolean>().apply { addAll(preview.head.map { it.hidden }) }
    val bodyHidden = mutableStateListOf<Boolean>().apply { addAll(preview.body.map { it.hidden }) }

    /** What is posted when a button is pressed now: exactly what the chips show. */
    fun draft(): Draft = preview.draft({ headHidden[it] }, { bodyHidden[it] })
}

/**
 * The notifications kept of [app] that have words, the newest first. One whose words Android hid has none, and one
 * that only shows something going on (music, a download) is no alert whose format helps anyone.
 */
internal fun giveCandidates(live: Live, db: RelayDb, app: String): List<Giving.Candidate> {
    val box = live.relay.box
    return db.keptOf(app, DonateLook).mapNotNull { row ->
        if (row.redacted || row.ongoing) return@mapNotNull null
        val words = try {
            box.unwrapString(row.box)?.let { StoreJson.decodeFromString(KeptWords.serializer(), it) }
        } catch (e: IllegalArgumentException) {
            null
        }
        val text = words?.text?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        Giving.Candidate(row.at, words.title?.takeIf { it.isNotBlank() }, text, words.chat)
    }
}

/**
 * What this build offers to contribute of the kept notifications of [app]; null for the moment before it was read.
 * A build that names no place for contributions offers nothing.
 */
@Composable
internal fun Live.giveOffer(app: String): Giving.Offer? {
    val book = bookNow()
    val given = givenNow()
    return fromDb(app, book, given) { db ->
        if (book == null || given == null || !relay.givePlace.takes) return@fromDb Giving.Offer.None
        Giving.offer(book, app, giveCandidates(this, db, app), given.items.filter { it.app == app }.mapNotNull { it.source }.toSet())
    }
}

/**
 * Leaves what an earlier visit to the preview left behind, before a new one starts from the list of an app or a
 * sender: a result that was shown, a code that waits for nobody any more, or a text that was pasted.
 */
internal fun Live.startGiving() {
    giver.reset()
    memory.remove(DonateMemory)
    forgetPastedText()
}

/** Puts the preview of a pasted text from [sender] where screen 13 finds it, in place of an earlier one. */
internal fun Live.giveText(sender: String, preview: Giving.Preview) {
    giver.reset()
    memory[DonateMemory] = DonateHeld(sender, preview)
}

/**
 * Screen 13 in the real app: the newest kept notification of [app] that may be contributed, masked on this phone
 * before anything is shown. What the chips show when a button is pressed is what is posted, word for word; while it
 * is on its way nothing can be changed any more.
 */
@Composable
private fun DonateLive(live: Live, app: String?) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val locale = currentLocale
    val nameOf = live.appNamer()
    val leave = { if (!nav.back()) nav.restart(Route.Keep()) }
    // Made once, then kept: a new notification that comes while the person reads must not change what they look at.
    val held by produceState(live.memory[DonateMemory] as? DonateHeld, live, app) {
        if (app == null || value?.of == app) return@produceState
        val made = withContext(Dispatchers.IO) {
            try {
                val relay = live.relay
                if (!relay.givePlace.takes) return@withContext null
                val book = relay.recipes.read()
                val given = relay.given.read().items.filter { it.app == app }.mapNotNull { it.source }.toSet()
                val offer = live.read { db -> Giving.offer(book, app, giveCandidates(live, db, app), given) } as? Giving.Offer.Give
                offer?.let { Giving.preview(book, app, nameOf(app), it.of, homeCountry(context).code, locale, SecureRandom()) }
            } catch (e: BoxUnavailable) {
                null
            } catch (e: IOException) {
                null
            }
        }
        if (made == null) {
            // Nothing of this app can be contributed (any more): there is nothing to show.
            leave()
        } else {
            value = DonateHeld(app, made).also { live.memory[DonateMemory] = it }
        }
    }
    val now = held
    if (app == null || now == null || now.of != app) {
        // Nothing in the real app leads here without an app; and the moment before the notification was read.
        if (app == null) LaunchedEffect(Unit) { leave() }
        PickScaffold(topBar = { TopBar(onBack = leave, backLabel = t(R.string.common_back)) }) {}
        return
    }
    DonateHeldView(live, now, onBack = leave, onDone = leave)
}

/**
 * Screen 13 in the real app for a text the person pasted on the screen before (52), which made the preview. When it is
 * gone (Android ended the app meanwhile) there is nothing to show, and that screen asks for the text again.
 */
@Composable
private fun DonateTextLive(live: Live, sender: String) {
    val nav = LocalNav.current
    val state by live.giver.state.collectAsState()
    val held = remember(live, sender) { (live.memory[DonateMemory] as? DonateHeld)?.takeIf { it.of == sender } }
    val back = { if (!nav.back()) nav.restart(Route.Numbers()) }
    if (held == null) {
        LaunchedEffect(Unit) { back() }
        PickScaffold(topBar = { TopBar(onBack = { back() }, backLabel = t(R.string.common_back)) }) {}
        return
    }
    // Once it is posted there is nothing to go on with on the screen before: every way out leads to the sender.
    val sent = state is GiveState.Sent
    val done = { nav.backTo(Route.NumberDetail(sender)) }
    if (sent) LaunchedEffect(Unit) { live.forgetPastedText() }
    BackHandler(enabled = sent) { done() }
    DonateHeldView(live, held, onBack = { if (sent) done() else back() }, onDone = done)
}

/** The preview of the real app, of a notification or a text, with what its buttons do. */
@Composable
private fun DonateHeldView(live: Live, now: DonateHeld, onBack: () -> Unit, onDone: () -> Unit) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val locale = currentLocale
    val state by live.giver.state.collectAsState()
    val preview = now.preview
    val editable = state == GiveState.Idle || state is GiveState.Failed
    val named = remember(live) { live.relay.givePlace.takesNamed }
    fun words(list: List<Masking.Word>, hidden: MutableList<Boolean>): List<DonateWord> = list.mapIndexed { index, word ->
        DonateWord(word.text, hidden[index] || word.locked, word.locked, word.joined == Masking.Joined.LINE) { hidden[index] = !hidden[index] }
    }

    DonateFrame(
        sent = state is GiveState.Sent,
        editable = editable,
        name = preview.from?.let { senderShown(it, locale.country) } ?: preview.label,
        pkg = preview.app,
        place = donatePlace(preview.country, preview.language, locale),
        head = words(preview.head, now.headHidden),
        body = words(preview.body, now.bodyHidden),
        onBack = onBack,
    ) {
        when (val s = state) {
            GiveState.Idle, is GiveState.Failed -> {
                if (s is GiveState.Failed) {
                    DestinationAlert(
                        t(
                            when (s.why) {
                                GiveFail.OFFLINE -> R.string.give_failed
                                GiveFail.BUSY -> R.string.give_busy
                                GiveFail.LATE -> R.string.give_code_late
                            },
                        ),
                    )
                }
                DonateCheck()
                PrimaryButton(text = t(R.string.give_send), onClick = { live.giver.post(now.draft()) }, tone = Tone.Blue)
                if (named) TextButton(text = t(R.string.give_send_github), onClick = { live.giver.postNamed(now.draft()) })
            }
            GiveState.Sending -> PrimaryButton(
                text = t(R.string.give_sending),
                onClick = {},
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                enabled = false,
                tone = Tone.Blue,
            )
            is GiveState.Code -> DonateCodeBar(
                code = s.code,
                minutes = s.minutes,
                onOpen = {
                    copyCode(context, s.code)
                    // Always GitHub's own page, in the phone's internet app: this app shows no web page itself.
                    Permissions.open(context, Intent(Intent.ACTION_VIEW, Uri.parse(GiveClient.CODE_PAGE)), fallback = null)
                },
                onCancel = { live.giver.reset() },
            )
            is GiveState.Sent -> {
                PrimaryButton(text = t(R.string.give_see), onClick = { nav.go(Route.MyDonations) })
                TextButton(text = t(R.string.common_done), onClick = onDone)
            }
        }
    }
}

/** Right above the buttons: no rule finds every name, so the last look is the person's. */
@Composable
private fun DonateCheck() {
    Txt(t(R.string.give_check), style = ts(15, 600, 1.4))
}

/** Puts the code on the clipboard, for pasting it into GitHub's page. It is no secret: it only works with the person's approval there. */
private fun copyCode(context: Context, code: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    try {
        clipboard.setPrimaryClip(ClipData.newPlainText("", code))
    } catch (e: RuntimeException) {
        // Some phones refuse the clipboard to an app that is not in front any more; the code is on the screen too.
    }
}

/** The bottom of the screen while GitHub waits for the code: what to do, the code, and the two buttons. */
@Composable
private fun ColumnScope.DonateCodeBar(code: String, minutes: Int, onOpen: () -> Unit, onCancel: () -> Unit) {
    Column(
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Txt(t(R.string.give_code), style = ts(17, 700, 1.4))
        Txt(t(R.string.give_code_why, "min" to minutes), style = Type.note, color = Pick.colors.sub)
    }
    Box(
        modifier = Modifier
            .padding(vertical = 4.dp)
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .background(Pick.colors.box, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Txt(code, style = ts(28, 700, tracking = 0.08), align = TextAlign.Center)
    }
    PrimaryButton(text = t(R.string.give_code_open), onClick = onOpen, tone = Tone.Blue)
    TextButton(text = t(R.string.common_cancel), onClick = onCancel)
}

/**
 * The screen itself, the same for the sample of the design and for the real app.
 *
 * @param sent it was posted: the title says so, and what is no longer needed is gone
 * @param editable words can still be hidden and shown
 * @param name the app's name; for a text its sender
 * @param pkg the package name of the app; null for a text
 * @param head the words of the title; empty when the notification has none, and then the row is left out
 */
@Composable
private fun DonateFrame(
    sent: Boolean,
    editable: Boolean,
    name: String,
    pkg: String?,
    place: String,
    head: List<DonateWord>,
    body: List<DonateWord>,
    onBack: () -> Unit,
    bottomBar: @Composable ColumnScope.() -> Unit,
) {
    PickScaffold(
        topBar = { TopBar(onBack = onBack, backLabel = t(R.string.common_back)) },
        bottomBar = bottomBar,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(
                t(if (sent) R.string.give_done else R.string.give_title),
                style = Type.title,
                modifier = Modifier.semantics { heading() },
            )
            Txt(
                t(if (sent) R.string.give_thanks else R.string.give_sub),
                style = Type.titleSub,
                color = Pick.colors.sub,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        ToneBox(tone = BoxTone.Blue, corner = 18.dp, padding = PaddingValues(18.dp)) {
            BoxWithConstraints {
                val names = listOf(t(if (pkg == null) R.string.give_sender else R.string.give_app), t(R.string.give_country), t(R.string.give_head), t(R.string.give_body))
                // The longest word must fit on one line next to the names (a word keeps 10 at each side);
                // when it cannot, every name goes above its value and the words get the whole width.
                val stacked = mustStack(
                    // (A link or a mail address is never shown, however long it is.)
                    pairs = (body + head).map { "" to if (it.locked) Masking.HIDDEN else it.text },
                    firstStyle = Type.note,
                    secondStyle = DonateWordStyle,
                    width = maxWidth - 20.dp,
                    firstWidth = widestText(names, Type.note),
                    gap = DonateColumnGap,
                )
                DonateGrid(rowGap = 10.dp, columnGap = DonateColumnGap, stacked = stacked) {
                    DonateLabel(names[0])
                    Column {
                        Txt(name, style = DonateValueStyle)
                        if (pkg != null) Txt(pkg, style = Type.note, color = Pick.colors.blueSub)
                    }
                    DonateLabel(names[1])
                    Txt(place, style = DonateValueStyle)
                    if (head.isNotEmpty()) {
                        DonateLabel(names[2], besideChips = !stacked)
                        DonateWords(head, editable)
                    }
                    DonateLabel(names[3], besideChips = !stacked)
                    DonateWords(body, editable)
                }
            }
        }
        if (!sent) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Txt(t(R.string.give_hide), style = Type.section)
                Txt(t(R.string.give_hide_why), style = Type.note, color = Pick.colors.sub)
            }
            ToneBox(
                tone = BoxTone.Orange,
                corner = 14.dp,
                padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                gap = 2.dp,
            ) {
                Txt(t(R.string.give_warn), style = ts(16, 700), color = Pick.colors.orangeDeep)
                Txt(t(R.string.give_warn_why), style = Type.note, color = Pick.colors.orangeSub)
            }
        }
    }
}

/** The words of the title or the text, one chip each, filling lines as words do. */
@Composable
private fun DonateWords(words: List<DonateWord>, editable: Boolean) {
    DonateWrap(gap = 6.dp) {
        for (word in words) {
            // Nothing to see, as wide as a line: what comes after it starts a new line.
            if (word.newLine) Spacer(Modifier.fillMaxWidth().height(0.dp))
            DonateChip(word = word.text, hidden = word.hidden, enabled = editable && !word.locked, onFlip = word.onFlip)
        }
    }
}

/** The name of a row of the blue box. Next to a row of words it sits level with the first line of them. */
@Composable
private fun DonateLabel(text: String, besideChips: Boolean = false) {
    Txt(
        text,
        modifier = if (besideChips) Modifier.padding(top = 11.dp) else Modifier,
        style = Type.note,
        color = Pick.colors.blueSub,
    )
}

/**
 * A word of the notification. Pressing it hides it (it is posted as ○○○) or shows it again.
 * Once posted, nothing can be changed any more.
 */
@Composable
private fun DonateChip(word: String, hidden: Boolean, enabled: Boolean, onFlip: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    val label = t(R.string.give_word_label, "word" to word)
    Box(
        modifier = Modifier
            .pressable(onClick = onFlip, enabled = enabled, shape = shape)
            .clearAndSetSemantics {
                contentDescription = label
                selected = hidden
            }
            .background(if (hidden) Pick.colors.ink else Pick.colors.bg, shape)
            .defaultMinSize(minHeight = 44.dp)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Txt(
            if (hidden) t(R.string.give_hidden) else word,
            style = DonateWordStyle,
            color = if (hidden) Pick.colors.onFilled else Pick.colors.ink,
        )
    }
}

/**
 * Rows of a name and a value, given as name, value, name, value… The first column is as wide as its widest
 * name, so the values line up; the values take the rest of the width.
 *
 * @param stacked every name goes above its value, and both get the whole width (large text)
 */
@Composable
private fun DonateGrid(
    rowGap: Dp,
    columnGap: Dp,
    modifier: Modifier = Modifier,
    stacked: Boolean = false,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val rows = measurables.size / 2
        val rowGapPx = rowGap.roundToPx()
        val columnGapPx = columnGap.roundToPx()
        if (stacked && constraints.hasBoundedWidth) {
            val whole = Constraints(maxWidth = constraints.maxWidth)
            val placeables = measurables.map { it.measure(whole) }
            // A name sits close to its own value (4) and further from the row before it.
            val nameGapPx = 4.dp.roundToPx()
            val height = placeables.sumOf { it.height } + rows * nameGapPx + rowGapPx * (rows - 1).coerceAtLeast(0)
            return@Layout layout(constraints.maxWidth, height) {
                var y = 0
                for (row in 0 until rows) {
                    placeables[row * 2].placeRelative(0, y)
                    y += placeables[row * 2].height + nameGapPx
                    placeables[row * 2 + 1].placeRelative(0, y)
                    y += placeables[row * 2 + 1].height + rowGapPx
                }
            }
        }
        val nameWidth = (0 until rows).maxOfOrNull { measurables[it * 2].maxIntrinsicWidth(Constraints.Infinity) } ?: 0
        val valueWidth = if (constraints.hasBoundedWidth) {
            (constraints.maxWidth - nameWidth - columnGapPx).coerceAtLeast(0)
        } else {
            Constraints.Infinity
        }
        val names = List(rows) { measurables[it * 2].measure(Constraints(maxWidth = nameWidth)) }
        val values = List(rows) { measurables[it * 2 + 1].measure(Constraints(maxWidth = valueWidth)) }
        val heights = List(rows) { maxOf(names[it].height, values[it].height) }
        val width = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            nameWidth + columnGapPx + (values.maxOfOrNull { it.width } ?: 0)
        }
        val height = heights.sum() + rowGapPx * (rows - 1).coerceAtLeast(0)
        layout(width, height) {
            var y = 0
            for (row in 0 until rows) {
                names[row].placeRelative(0, y)
                values[row].placeRelative(nameWidth + columnGapPx, y)
                y += heights[row] + rowGapPx
            }
        }
    }
}

/**
 * Children side by side, going on in the next line when a line is full — the way words fill lines.
 * A child wider than a whole line gets the line to itself and wraps its own text.
 * The contribution screens (13, 15) and the changed-recipe screen (17) use it for words, sources and buttons.
 */
@Composable
internal fun DonateWrap(gap: Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val gapPx = gap.roundToPx()
        val maxWidth = constraints.maxWidth
        val placeables = measurables.map { it.measure(Constraints(maxWidth = maxWidth)) }
        val xs = IntArray(placeables.size)
        val ys = IntArray(placeables.size)
        var x = 0
        var y = 0
        var lineHeight = 0
        var widest = 0
        placeables.forEachIndexed { index, placeable ->
            if (x > 0 && x + placeable.width > maxWidth) {
                x = 0
                y += lineHeight + gapPx
                lineHeight = 0
            }
            xs[index] = x
            ys[index] = y
            lineHeight = maxOf(lineHeight, placeable.height)
            widest = maxOf(widest, x + placeable.width)
            x += placeable.width + gapPx
        }
        val width = widest.coerceIn(constraints.minWidth, constraints.maxWidth)
        val height = (y + lineHeight).coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            placeables.forEachIndexed { index, placeable -> placeable.placeRelative(xs[index], ys[index]) }
        }
    }
}
