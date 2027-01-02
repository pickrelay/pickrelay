package io.github.pickyrelay.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import io.github.pickyrelay.app.Live
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.LocalWorld
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.app.bookNow
import io.github.pickyrelay.give.GiveNo
import io.github.pickyrelay.give.Giving
import io.github.pickyrelay.relay.Senders
import io.github.pickyrelay.ui.kit.BoxTone
import io.github.pickyrelay.ui.kit.OutlineButton
import io.github.pickyrelay.ui.kit.PickInput
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.PrimaryButton
import io.github.pickyrelay.ui.kit.Tone
import io.github.pickyrelay.ui.kit.ToneBox
import io.github.pickyrelay.ui.kit.TopBar
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.currentLocale
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts
import java.security.SecureRandom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The text of the design: a deposit, as the bank writes it.
private const val GiveTextName = "농협은행"
private const val GiveTextNumber = "1588-2100"
private const val GiveTextSample = "농협 입금73,000원\n12/18 09:12\n352-****-4054-93 홍길동\n잔액123,189원"

/** What was pasted, kept while the person may come back to it. Never in saved state: it holds the words of a text. */
private const val GiveTextMemory = "give.text"

/** More than this is not taken from the clipboard: a contribution holds far less (Contributions.MAX_TEXT). */
private const val GiveTextMost = 4000

/** Longer than any sender that is taken (Contributions.isSender). */
private const val GiveTextSenderMost = 40

/** @param typed the sender as the person typed it, where they have to */
private class GiveTextHeld(val sender: String, val text: String, val typed: String)

/** Why the button did not lead on. */
private enum class GiveTextAlert { NothingCopied, Code, OtherSender, Person }

/** Forgets the pasted text: it was posted, or another one is begun. */
internal fun Live.forgetPastedText() {
    memory.remove(GiveTextMemory)
}

/** Whether texts from a sender can be contributed from this phone. */
internal enum class GiveTextOffer { Give, Person, None }

/**
 * Whether a text from [sender] can be contributed; null for the moment before the recipes were read. A build that names
 * no place for contributions offers nothing.
 */
@Composable
internal fun Live.giveTextOffer(sender: String): GiveTextOffer? {
    val context = LocalContext.current
    val book = bookNow() ?: return null
    return remember(book, sender) {
        when {
            !relay.givePlace.takes -> GiveTextOffer.None
            Giving.sender(book, sender, homeCountry(context).code) == null -> GiveTextOffer.Person
            else -> GiveTextOffer.Give
        }
    }
}

/**
 * Screen 52 — the person pastes one text, whose format is then shown as it would be made public (13).
 *
 * The app does not fill in a text it read from the phone: what it reads with the text permission is for the person's own
 * server only (give/Giving, docs/화면-설계.md §4). The same goes for the sender: unless a recipe names it, the person
 * types it, and what they typed is what is posted. Nothing leaves the phone here.
 *
 * @param sender in the real app: the sender the text came from, as the phone wrote it
 */
@Composable
fun GiveTextScreen(sender: String? = null) {
    val live = LocalWorld.current.live
    val nav = LocalNav.current
    if (live != null) {
        if (sender != null) {
            GiveTextLive(live, sender)
        } else {
            // Nothing in the real app leads here without a sender.
            LaunchedEffect(Unit) { if (!nav.back()) nav.restart(Route.Numbers()) }
            PickScaffold {}
        }
        return
    }
    var text by remember { mutableStateOf(GiveTextSample) }
    var typed by remember { mutableStateOf("") }
    GiveTextView(
        sender = sender ?: "$GiveTextName $GiveTextNumber",
        typed = if (sender == null) null else typed,
        onTyped = { typed = it },
        text = text,
        onText = { text = it },
        onPaste = { text = GiveTextSample },
        alert = null,
        onBack = { nav.back() },
        onNext = { nav.go(Route.Donate(sender = sender ?: GiveTextNumber)) },
    )
}

@Composable
private fun GiveTextLive(live: Live, sender: String) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val locale = currentLocale
    val scope = rememberCoroutineScope()
    val book = live.bookNow()
    val before = remember(live, sender) { (live.memory[GiveTextMemory] as? GiveTextHeld)?.takeIf { it.sender == sender } }
    var text by remember(live, sender) { mutableStateOf(before?.text.orEmpty()) }
    var typed by remember(live, sender) { mutableStateOf(before?.typed.orEmpty()) }
    var alert by remember { mutableStateOf<GiveTextAlert?>(null) }
    var busy by remember { mutableStateOf(false) }
    val keep = {
        alert = null
        live.memory[GiveTextMemory] = GiveTextHeld(sender, text, typed)
    }
    val put = { words: String ->
        text = words.take(GiveTextMost)
        keep()
    }
    val back = { if (!nav.back()) nav.restart(Route.Numbers()) }
    val shown = remember(sender, locale) { senderShown(sender, locale.country) }
    val name = remember(book, sender) { senderNameByRecipe(book, sender) }
    val asks = remember(book, sender) { book != null && !Giving.knows(book, sender) }
    GiveTextView(
        sender = if (name == null) shown else "$name $shown",
        typed = if (asks) typed else null,
        onTyped = {
            typed = it.take(GiveTextSenderMost)
            keep()
        },
        text = text,
        onText = put,
        onPaste = {
            val copied = copiedText(context)
            if (copied == null) alert = GiveTextAlert.NothingCopied else put(copied)
        },
        alert = alert,
        onBack = { back() },
        onNext = next@{
            if (busy || book == null) return@next
            // A slip of the finger would make the number of somebody else public.
            if (asks && !Senders.same(typed, sender)) {
                alert = GiveTextAlert.OtherSender
                return@next
            }
            val from = if (asks) typed else sender
            busy = true
            scope.launch {
                val made = withContext(Dispatchers.Default) {
                    Giving.ofText(
                        book = book, sender = from, name = name ?: shown, pasted = text, phone = homeCountry(context).code,
                        at = System.currentTimeMillis(), locale = locale, random = SecureRandom(),
                    )
                }
                busy = false
                when (made) {
                    is Giving.TextOffer.Ready -> {
                        live.giveText(sender, made.preview)
                        nav.go(Route.Donate(sender = sender))
                    }
                    // A number that may be a person's has no way to this screen; one typed the international way is refused.
                    is Giving.TextOffer.Refused -> alert = if (made.why == GiveNo.CODE) GiveTextAlert.Code else GiveTextAlert.Person
                    Giving.TextOffer.Empty -> put("")
                }
            }
        },
    )
}

/** The words on the clipboard; null when there are none. Asked for only when the person presses "paste". */
private fun copiedText(context: Context): String? = try {
    val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
    clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()?.takeIf { it.isNotBlank() }
} catch (e: RuntimeException) {
    // Some phones refuse the clipboard; the words can still be pasted with the keyboard.
    null
}

/**
 * The screen itself, the same for the sample of the design and for the real app.
 *
 * @param typed what the person typed as the sender; null when a recipe names it and it is only shown
 */
@Composable
private fun GiveTextView(
    sender: String,
    typed: String?,
    onTyped: (String) -> Unit,
    text: String,
    onText: (String) -> Unit,
    onPaste: () -> Unit,
    alert: GiveTextAlert?,
    onBack: () -> Unit,
    onNext: () -> Unit,
) {
    val noSender = typed != null && typed.isBlank()
    val ready = text.isNotBlank() && !noSender
    PickScaffold(
        topBar = { TopBar(onBack = onBack, backLabel = t(R.string.common_back)) },
        bottomBar = {
            // While there is nothing to go on with, the button says what to do first.
            PrimaryButton(
                text = t(
                    when {
                        ready -> R.string.common_next
                        noSender -> R.string.give_paste_sender_need
                        else -> R.string.give_paste_title
                    },
                ),
                onClick = onNext,
                enabled = ready,
                tone = Tone.Blue,
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(t(R.string.give_paste_title), style = Type.title, modifier = Modifier.semantics { heading() })
            Txt(t(R.string.give_paste_sub), style = Type.titleSub, color = Pick.colors.sub)
        }
        if (typed == null) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Txt(t(R.string.give_sender), style = Type.note, color = Pick.colors.sub)
                Txt(sender, style = ts(17, 600))
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val label = t(R.string.give_sender)
                Txt(label, style = Type.note, color = Pick.colors.sub, modifier = Modifier.clearAndSetSemantics { })
                PickInput(
                    value = typed,
                    onValueChange = onTyped,
                    label = label,
                    error = alert == GiveTextAlert.OtherSender || alert == GiveTextAlert.Person,
                    minHeight = 52.dp,
                    keyboardOptions = KeyboardOptions(
                        autoCorrectEnabled = false,
                        keyboardType = if (sender.any { it.isLetter() }) KeyboardType.Ascii else KeyboardType.Phone,
                        imeAction = ImeAction.Next,
                    ),
                )
                Txt(t(R.string.give_paste_sender_note, "number" to sender), style = Type.note, color = Pick.colors.sub)
                when (alert) {
                    GiveTextAlert.OtherSender -> DestinationAlert(t(R.string.give_paste_sender_other))
                    GiveTextAlert.Person -> DestinationAlert(t(R.string.give_no_person))
                    else -> Unit
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val label = t(R.string.give_paste_body)
            // The field says the same aloud, so the label is read once.
            Txt(label, style = Type.note, color = Pick.colors.sub, modifier = Modifier.clearAndSetSemantics { })
            PickInput(
                value = text,
                onValueChange = onText,
                label = label,
                error = alert == GiveTextAlert.Code,
                minHeight = 128.dp,
                singleLine = false,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                top = true,
            )
            OutlineButton(t(R.string.key_paste), onClick = onPaste, modifier = Modifier.align(Alignment.End))
            when (alert) {
                GiveTextAlert.NothingCopied -> DestinationAlert(t(R.string.give_paste_none))
                GiveTextAlert.Code -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    DestinationAlert(t(R.string.give_no_code))
                    Txt(t(R.string.give_no_why), style = Type.note, color = Pick.colors.sub)
                }
                else -> Unit
            }
        }
        ToneBox(tone = BoxTone.Grey, corner = 14.dp, padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
            Txt(t(R.string.give_paste_note), style = Type.note, color = Pick.colors.sub)
        }
    }
}
