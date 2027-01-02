package io.github.pickyrelay.ui.screens

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.R
import io.github.pickyrelay.send.Fail
import io.github.pickyrelay.ui.kit.BoxTone
import io.github.pickyrelay.ui.kit.Divider
import io.github.pickyrelay.ui.kit.Expander
import io.github.pickyrelay.ui.kit.FieldHintStyle
import io.github.pickyrelay.ui.kit.FieldSides
import io.github.pickyrelay.ui.kit.LabelValue
import io.github.pickyrelay.ui.kit.OutlineButton
import io.github.pickyrelay.ui.kit.PickInput
import io.github.pickyrelay.ui.kit.ToneBox
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.WordsAndButton
import io.github.pickyrelay.ui.kit.expandersMustStack
import io.github.pickyrelay.ui.kit.fieldHeight
import io.github.pickyrelay.ui.kit.growsTo
import io.github.pickyrelay.ui.kit.mustStack
import io.github.pickyrelay.ui.kit.outlineButtonWidth
import io.github.pickyrelay.ui.kit.pressable
import io.github.pickyrelay.ui.kit.scaled
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.kit.topLine
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts


/** A value that is kept but never shown. */
private const val Hidden = "••••"

/** A short orange line under a field, or above the buttons: something has to be fixed before going on, or done again. */
@Composable
internal fun DestinationAlert(text: String, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Unspecified) {
    Txt(
        text,
        style = ts(14, 600, 1.5),
        color = Pick.colors.orange,
        align = align,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Assertive },
    )
}

/**
 * The title of a failure: the same words on this screen, on home while the server takes nothing (45) and in the
 * history (screen texts §3-5).
 *
 * [Fail.SECRET] and [Fail.HEADER] have no words of their own yet: they say what must be entered again.
 */
@Composable
@ReadOnlyComposable
internal fun failTitle(fail: Fail, code: Int?): String = t(failTitleText(fail), FailCodePlace to failCode(code))

/**
 * The text [failTitle] shows, for where no screen is drawn (the quiet notification says the same words, design §25).
 * Only the one of [Fail.OTHER] has a place to fill: the server's code, at [FailCodePlace], written as [failCode].
 */
@StringRes
internal fun failTitleText(fail: Fail): Int = when (fail) {
    Fail.FORMAT, Fail.ADDRESS -> R.string.fail_address
    Fail.OFFLINE -> R.string.fail_offline
    Fail.PORTAL -> R.string.fail_portal
    Fail.SILENT -> R.string.fail_silent
    Fail.CLOSED -> R.string.fail_closed
    Fail.HOME -> R.string.fail_home
    Fail.SECURE -> R.string.fail_secure
    Fail.PLAIN -> R.string.fail_plain
    Fail.REFUSED -> R.string.fail_refused
    Fail.PATH -> R.string.fail_path
    Fail.SERVER -> R.string.fail_server
    Fail.MOVED -> R.string.fail_moved
    Fail.SHEET -> R.string.fail_sheet
    Fail.OTHER -> R.string.fail_other
    Fail.SECRET -> R.string.key_need
    Fail.HEADER -> R.string.head_need
}

/** The place of the server's code in the title of a failure. */
internal const val FailCodePlace = "code"

/** The server's code as a title shows it: its digits as they are, never grouped the way a language writes a number. */
internal fun failCode(code: Int?): String = (code ?: 0).toString()

/** The orange box that says why the test did not arrive and what to do about it. */
@Composable
internal fun DestinationFailure(failure: TestFailure, state: DestinationState) {
    val title = failTitle(failure.fail, failure.code)
    val fix = when (failure.fail) {
        Fail.FORMAT, Fail.ADDRESS -> t(R.string.fail_address_fix)
        Fail.OFFLINE -> t(R.string.fail_offline_fix)
        Fail.PORTAL -> t(R.string.fail_portal_fix)
        Fail.SILENT -> t(R.string.fail_silent_fix, "sec" to (failure.waitedSec ?: 0))
        Fail.CLOSED -> t(R.string.fail_closed_fix)
        Fail.HOME -> t(R.string.fail_home_fix)
        Fail.SECURE -> t(R.string.fail_secure_fix)
        Fail.PLAIN -> t(R.string.fail_plain_fix)
        Fail.REFUSED ->
            if (state.key.isNotEmpty()) t(R.string.fail_refused_key, "key" to state.keyTail) else t(R.string.fail_refused_no_key)
        Fail.PATH -> t(R.string.fail_path_fix)
        Fail.SERVER -> t(R.string.fail_server_fix)
        Fail.MOVED -> t(R.string.fail_moved_fix)
        Fail.SHEET -> t(R.string.fail_sheet_fix)
        Fail.OTHER -> t(R.string.fail_other_fix)
        // Their parts are open below, with the same words under the field.
        Fail.SECRET, Fail.HEADER -> null
    }
    // What the server wrote is shown as it came, never translated.
    val said = failure.said?.let { t(R.string.fail_fact_said) to it }
    val facts = when (failure.fail) {
        Fail.SILENT -> listOf(
            t(R.string.fail_fact_phone) to t(R.string.fail_fact_phone_ok),
            t(R.string.fail_fact_reply) to t(R.string.fail_fact_none),
        )
        Fail.REFUSED -> listOfNotNull(
            failure.code?.let { t(R.string.fail_fact_reply) to t(R.string.fail_fact_refused, "code" to it.toString()) },
            said,
        )
        Fail.PATH, Fail.SERVER, Fail.OTHER -> listOfNotNull(said)
        else -> emptyList()
    }
    // What is shown large: the name that cannot be found, or the address the server said to send to instead.
    val large = when (failure.fail) {
        Fail.FORMAT, Fail.ADDRESS -> state.host
        Fail.MOVED -> failure.movedTo
        else -> null
    }
    ToneBox(
        tone = BoxTone.Orange,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
        gap = 8.dp,
    ) {
        Txt(title, style = ts(18, 700, 1.4), color = Pick.colors.orangeDeep)
        if (large != null) Txt(large, style = ts(26, 700, 1.3, -0.01))
        if (fix != null) Txt(fix, style = ts(15, 400, 1.55), color = Pick.colors.orangeSub)
        // The address is changed only when the person says so.
        if (failure.fail == Fail.MOVED && failure.movedTo != null) {
            OutlineButton(text = t(R.string.fail_moved_use), onClick = { state.useMoved() }, background = Pick.colors.bg)
        }
        if (facts.isNotEmpty()) {
            // 4 more above the line, 1 for the line itself and 10 under it.
            Box(Modifier.padding(top = 4.dp).topLine(Pick.colors.orangeLine).padding(top = 11.dp)) {
                FactRows(facts, labelColor = Pick.colors.orangeSub)
            }
        }
    }
}

/**
 * The server took the test, and the one signed with a wrong key too: it does not check the key, so anyone who knows
 * the address can send to it (design §14). Told the way a failure is, but the person can go on.
 */
@Composable
internal fun DestinationUnchecked() {
    ToneBox(
        tone = BoxTone.Orange,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
        gap = 8.dp,
    ) {
        Txt(t(R.string.fail_unchecked), style = ts(18, 700, 1.4), color = Pick.colors.orangeDeep)
        Txt(t(R.string.fail_unchecked_fix), style = ts(15, 400, 1.55), color = Pick.colors.orangeSub)
    }
}

/** Rows of "what — value": the values at the end of the line, or under their labels when one does not fit. */
@Composable
internal fun FactRows(rows: List<Pair<String, String>>, labelColor: Color) {
    val labelStyle = ts(15, 400, 1.5)
    val valueStyle = ts(15, 600, 1.5)
    BoxWithConstraints {
        val stacked = mustStack(rows, labelStyle, valueStyle, width = maxWidth, gap = 12.dp)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            rows.forEach { (label, value) ->
                LabelValue(
                    modifier = Modifier.fillMaxWidth(),
                    stacked = stacked,
                    label = { Txt(label, style = labelStyle, color = labelColor) },
                    value = {
                        Box(Modifier.fillMaxWidth(), contentAlignment = if (stacked) Alignment.CenterStart else Alignment.CenterEnd) {
                            Txt(value, style = valueStyle, align = if (stacked) TextAlign.Start else TextAlign.End)
                        }
                    },
                )
            }
        }
    }
}

/**
 * "What will be sent": the made-up alert the test sends ([shown]). Where a recipe of the phone's country sorts it,
 * the amounts and names it is sorted into stand above it; else it is shown as it goes, as it arrived.
 */
@Composable
internal fun DestinationPreview(shown: ShownAlert) {
    val sorted = shown.sorted
    val title = shown.title
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Txt(t(R.string.preview_title), style = Type.section, modifier = Modifier.semantics { heading() })
        ToneBox(tone = BoxTone.Blue, gap = 4.dp) {
            FactRows(
                rows = if (sorted != null) {
                    listOfNotNull(
                        t(R.string.preview_type) to t(if (sorted.moneyIn) R.string.money_in else R.string.money_out),
                        t(R.string.preview_amount) to sorted.amount,
                        sorted.counterparty?.let { t(R.string.preview_name) to it },
                        sorted.institution?.let { t(R.string.preview_bank) to it },
                    )
                } else {
                    listOf(t(R.string.common_original) to shown.by)
                },
                labelColor = Pick.colors.blueSub,
            )
            // 6 more above the line, 1 for the line itself and 10 under it.
            Column(Modifier.fillMaxWidth().padding(top = 6.dp).topLine(Pick.colors.blueLine).padding(top = 11.dp)) {
                // The title of a notification, in heavier letters above its text.
                if (title != null) Txt(title, style = ts(14, 600, 1.5), color = Pick.colors.blueSub)
                Txt(shown.alert.text, style = Type.note, color = Pick.colors.blueSub)
            }
        }
    }
}

/**
 * The grey box of things most people skip: no server yet, the secret key, and headers.
 *
 * @param onGuide opens the guide to receiving without a server, in the browser; null leaves the guide and its
 *   button out (a build that names no guide)
 */
@Composable
internal fun DestinationOptions(state: DestinationState, onGuide: (() -> Unit)?, onStartWithout: () -> Unit) {
    val optional = t(R.string.key_optional)
    val keyState = if (state.key.isNotEmpty()) t(R.string.key_state, "key" to state.keyTail) else optional
    val headersState = if (state.headers.isNotEmpty()) t(R.string.head_count, "n" to state.headers.size) else optional
    ToneBox(tone = BoxTone.Grey, corner = 14.dp, padding = PaddingValues(horizontal = 16.dp, vertical = 2.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // When one title has no room for its state on the same line, every title of the box puts it underneath.
            val stacked = expandersMustStack(
                listOf(t(R.string.common_secret_key) to keyState, t(R.string.head_title) to headersState),
                width = maxWidth,
            )
            Column {
                if (!state.edit) {
                    Expander(
                        title = t(R.string.dest_no_server),
                        open = state.guideOpen,
                        onToggle = { state.guideOpen = !state.guideOpen },
                        stacked = stacked,
                    ) {
                        Column(Modifier.padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            if (onGuide != null) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Txt(t(R.string.dest_no_server_help), style = Type.note, color = Pick.colors.sub)
                                    OutlineButton(text = t(R.string.dest_guide), onClick = onGuide, background = Pick.colors.bg)
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Txt(t(R.string.dest_later), style = Type.note, color = Pick.colors.sub)
                                OutlineButton(text = t(R.string.dest_without), onClick = onStartWithout, background = Pick.colors.bg)
                            }
                        }
                    }
                    Divider(color = Pick.colors.stepOff)
                }
                Expander(
                    title = t(R.string.common_secret_key),
                    open = state.keyOpen,
                    onToggle = { state.keyOpen = !state.keyOpen },
                    state = keyState,
                    stacked = stacked,
                ) {
                    KeySection(state)
                }
                Divider(color = Pick.colors.stepOff)
                Expander(
                    title = t(R.string.head_title),
                    open = state.headersOpen,
                    onToggle = { state.headersOpen = !state.headersOpen },
                    state = headersState,
                    stacked = stacked,
                ) {
                    HeaderSection(state)
                }
            }
        }
    }
}

private val KeyStyle = ts(16, 600)

/** A note keeps at least twelve of its letters (14) a line next to a button; with less room the button goes under it. */
private val NoteWordsMin: Dp
    @Composable
    @ReadOnlyComposable
    get() = 14.scaled * 12

/** A secret that is typed or pasted: the keyboard must not learn or suggest it. */
private val SecretKeyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeySection(state: DestinationState) {
    val context = LocalContext.current
    Column(Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Txt(t(R.string.key_why), style = Type.note, color = Pick.colors.sub)
        if (state.key.isEmpty()) {
            if (state.wiped) {
                WordsAndButton(
                    wordsMin = NoteWordsMin,
                    words = {
                        Txt(
                            t(R.string.key_removed),
                            style = Type.note,
                            color = Pick.colors.sub,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    },
                    button = { OutlineButton(text = t(R.string.common_undo), onClick = { state.undoKey() }, background = Pick.colors.bg) },
                )
            }
            // The name of the field and, at the end of its line, the way out for someone who has no key yet.
            // When the two do not fit on one line the link goes under the name.
            LabelValue(
                modifier = Modifier.fillMaxWidth(),
                valueAtEnd = true,
                label = { Txt(t(R.string.key_input), style = ts(14, 600), modifier = Modifier.clearAndSetSemantics {}) },
                value = {
                    Box(
                        modifier = Modifier.pressable(onClick = { state.makeKey() }).heightIn(min = 32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Txt(t(R.string.key_none), style = ts(14, 600).merge(TextStyle(textDecoration = TextDecoration.Underline)))
                    }
                },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                PickInput(
                    value = state.draft,
                    onValueChange = {
                        state.draft = it
                        state.needKey = false
                    },
                    label = t(R.string.key_input),
                    modifier = Modifier.weight(1f),
                    placeholder = t(R.string.key_paste),
                    minHeight = 48.dp,
                    keyboardOptions = SecretKeyboard,
                    keyboardActions = KeyboardActions(onDone = { state.putKey() }),
                )
                SideButton(t(R.string.common_add)) { state.putKey() }
            }
            if (state.needKey) DestinationAlert(t(R.string.key_need))
        } else {
            val label = t(R.string.key_masked_label, "key" to state.keyTail)
            val masked = t(R.string.key_masked, "key" to state.keyTail)
            WordsAndButton(
                // The hidden key stays on one line: when it cannot next to the button, the button goes under it.
                // Measured on the hidden key also while the key is shown, so that showing it moves nothing.
                wordsMin = widestOf(listOf(masked), KeyStyle, atLeast = 0.dp) + 28.dp,
                gap = 8.dp,
                words = {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Pick.colors.bg, RoundedCornerShape(12.dp))
                            // As high as the button next to it at every text size.
                            .heightIn(min = fieldHeight(48.dp))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (state.keyShown) {
                            Txt(state.readableKey, style = ts(16, 600, 1.4))
                        } else {
                            Txt(masked, style = KeyStyle, modifier = Modifier.clearAndSetSemantics { contentDescription = label })
                        }
                    }
                },
                button = {
                    SideButton(t(R.string.key_copy), widens = true) {
                        copySecret(context, state.key)
                        state.copied = true
                    }
                },
            )
            WordsAndButton(
                wordsMin = NoteWordsMin,
                words = {
                    Txt(
                        t(
                            when {
                                state.copied -> R.string.key_copied
                                state.swapped -> R.string.key_changed
                                state.made -> R.string.key_same
                                else -> R.string.key_match
                            },
                        ),
                        style = Type.note,
                        color = Pick.colors.sub,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                },
                button = {
                    if (state.swapped) {
                        OutlineButton(
                            text = t(R.string.common_undo),
                            onClick = { state.undoKey() },
                            background = Pick.colors.bg,
                            horizontalPadding = 14.dp,
                        )
                    }
                },
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlineButton(
                    text = t(if (state.keyShown) R.string.key_hide else R.string.key_show),
                    onClick = { state.keyShown = !state.keyShown },
                    background = Pick.colors.bg,
                )
                OutlineButton(text = t(R.string.key_make), onClick = { state.makeKey() }, background = Pick.colors.bg)
                OutlineButton(text = t(R.string.key_remove), onClick = { state.dropKey() }, background = Pick.colors.bg)
            }
        }
    }
}

/** What stands in the empty field for a header's name. A header's name is written the same in every language. */
private const val HeaderNameHint = "Authorization"

@Composable
private fun HeaderSection(state: DestinationState) {
    val nameLabel = t(R.string.head_name)
    val valueLabel = t(R.string.head_value)
    val paste = t(R.string.key_paste)
    val add = t(R.string.common_add)
    val labelStyle = ts(14, 600)
    val labelWidth = widestOf(listOf(nameLabel, valueLabel), labelStyle, atLeast = 32.dp)
    // What each field needs to show its hint whole: the second one has the button at its end.
    val nameNeeds = FieldSides + widestOf(listOf(HeaderNameHint), FieldHintStyle, atLeast = 0.dp)
    val valueFieldNeeds = FieldSides + widestOf(listOf(paste), FieldHintStyle, atLeast = 0.dp)
    val valueNeeds = valueFieldNeeds + 8.dp + maxOf(SideButtonLeast, outlineButtonWidth(add, horizontalPadding = 8.dp))
    Column(Modifier.padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Txt(t(R.string.head_why), style = Type.note, color = Pick.colors.sub)
        state.headers.forEachIndexed { index, (name, _) ->
            val removeLabel = t(R.string.head_remove_label, "name" to name)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Pick.colors.bg, RoundedCornerShape(12.dp))
                    .heightIn(min = 48.dp)
                    .padding(start = 14.dp, end = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Txt(name, style = ts(15, 600), modifier = Modifier.weight(1f))
                Txt(Hidden, style = ts(15), color = Pick.colors.sub, modifier = Modifier.clearAndSetSemantics {})
                Box(
                    modifier = Modifier
                        .pressable(onClick = { state.dropHeader(index) })
                        .semantics { contentDescription = removeLabel }
                        .heightIn(min = 44.dp)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Txt(t(R.string.key_remove), style = ts(15, 600))
                }
            }
        }
        BoxWithConstraints {
            // The names stand before the fields, as the design draws them, while both fields keep room for what
            // stands in them. Where they cannot (a narrow phone with large text) the names go above the fields.
            val namesAbove = labelWidth + 8.dp + maxOf(nameNeeds, valueNeeds) > maxWidth
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HeaderField(nameLabel, labelStyle, labelWidth, namesAbove) {
                    PickInput(
                        value = state.headerName,
                        onValueChange = {
                            state.headerName = it
                            state.needHeader = false
                        },
                        label = nameLabel,
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = HeaderNameHint,
                        minHeight = 48.dp,
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next),
                    )
                }
                HeaderField(valueLabel, labelStyle, labelWidth, namesAbove) {
                    // Even above its name the field may be too narrow next to the button: then the button goes under it.
                    WordsAndButton(wordsMin = valueFieldNeeds, gap = 8.dp, stackGap = 8.dp, words = {
                        PickInput(
                            value = state.headerValue,
                            onValueChange = {
                                state.headerValue = it
                                state.needHeader = false
                            },
                            label = valueLabel,
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = paste,
                            minHeight = 48.dp,
                            keyboardOptions = SecretKeyboard,
                            keyboardActions = KeyboardActions(onDone = { state.putHeader() }),
                        )
                    }) {
                        SideButton(add) { state.putHeader() }
                    }
                }
            }
        }
        if (state.needHeader) DestinationAlert(t(R.string.head_need))
    }
}

/** A field of the headers part with its name: before it in a column of [labelWidth], or above it when [above]. */
@Composable
private fun HeaderField(label: String, style: TextStyle, labelWidth: Dp, above: Boolean, field: @Composable () -> Unit) {
    // The field says its name itself; the name shown here is not read aloud a second time.
    val name: @Composable (Modifier) -> Unit = { modifier -> Txt(label, style = style, modifier = modifier.clearAndSetSemantics {}) }
    if (above) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            name(Modifier)
            field()
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            name(Modifier.width(labelWidth))
            Box(Modifier.weight(1f)) { field() }
        }
    }
}

/** The least width of the small button at the end of a field: 68 in the design. */
private val SideButtonLeast = 68.dp

/**
 * The small button at the end of a field ("add", "copy"). The design draws it 68 wide for a word of two letters,
 * which leaves about 20 at each side.
 *
 * @param widens with the largest text that word is 20 wider and a small button gets 6 more room at each side,
 * so the least width grows to 100. Only for a button that takes no room from a field to write in: next to an
 * input field the button stays as narrow as its word allows, because on a narrow phone every dp it gains
 * is lost to what is typed.
 */
@Composable
private fun SideButton(text: String, widens: Boolean = false, onClick: () -> Unit) {
    OutlineButton(
        text = text,
        onClick = onClick,
        modifier = Modifier.widthIn(min = if (widens) SideButtonLeast.growsTo(100.dp) else SideButtonLeast),
        background = Pick.colors.bg,
        minHeight = fieldHeight(48.dp),
        horizontalPadding = 8.dp,
    )
}

/** The width of the widest of [texts], so that the fields next to them start in one line. */
@Composable
private fun widestOf(texts: List<String>, style: TextStyle, atLeast: Dp): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(texts, style, density) {
        with(density) { texts.maxOf { measurer.measure(it, style, maxLines = 1).size.width }.toDp() }
    }.coerceAtLeast(atLeast)
}

/** Copies a secret to the clipboard and asks Android not to show it in the clipboard preview. */
private fun copySecret(context: Context, secret: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    val clip = ClipData.newPlainText("", secret)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    }
    clipboard.setPrimaryClip(clip)
}
