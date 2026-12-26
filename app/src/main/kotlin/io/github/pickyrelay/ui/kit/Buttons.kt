package io.github.pickyrelay.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts

/** What a filled button means. */
enum class Tone {
    /** The main step of a screen (black in the light theme). */
    Ink,
    /** Sends something out of the phone. */
    Blue,
    /** Cannot be undone. */
    Orange,
}

@Composable
private fun Tone.color(): Color = when (this) {
    Tone.Ink -> Pick.colors.ink
    Tone.Blue -> Pick.colors.blue
    Tone.Orange -> Pick.colors.orange
}

/**
 * The big button at the bottom of a screen: at least 56 high, corners 14, label 17 semi-bold.
 * When it cannot be pressed, its label says what to do first ("은행을 골라 주세요").
 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tone: Tone = Tone.Ink,
    minHeight: Dp = 56.dp,
    style: TextStyle = Type.button,
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .pressable(onClick = onClick, enabled = enabled, shape = shape)
            .background(if (enabled) tone.color() else Pick.colors.line, shape)
            .defaultMinSize(minHeight = minHeight)
            // 14 above and below: with text at 200% the button grows to 72, as in the design.
            .padding(horizontal = 16.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Txt(text, style = style, color = if (enabled) Pick.colors.onFilled else Pick.colors.sub, align = TextAlign.Center)
    }
}

/** A button that is only text: at least 48 high, label 16 semi-bold. */
@Composable
fun TextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Pick.colors.ink,
    style: TextStyle = Type.textButton,
    fill: Boolean = true,
    minHeight: Dp = 48.dp,
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .then(if (fill) Modifier.fillMaxWidth() else Modifier)
            .pressable(onClick = onClick, shape = shape)
            .defaultMinSize(minHeight = minHeight)
            .padding(horizontal = 8.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Txt(text, style = style, color = color, align = TextAlign.Center)
    }
}

/**
 * "Later" at the bottom of a screen: a label and, under it, a line that says what happens meanwhile.
 * At least 52 high.
 */
@Composable
fun LaterButton(text: String, note: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .pressable(onClick = onClick, shape = shape)
            .defaultMinSize(minHeight = 52.dp)
            // No room is kept at the sides: the line under the label may use the whole width before it wraps.
            .padding(vertical = 3.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Txt(text, style = Type.textButton, align = TextAlign.Center)
        if (note != null) Txt(note, style = ts(14), color = Pick.colors.sub, align = TextAlign.Center)
    }
}

/**
 * A button with an outline: corners 12, border 2, label 15 semi-bold. It looks 44 high;
 * the touch area is 48.
 *
 * With the largest text the design draws it at least 64 high, with 6 more room at each side and corners
 * of 14 (screen 31); between the two text sizes it grows evenly.
 */
@Composable
fun OutlineButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Pick.colors.ink,
    borderColor: Color = color,
    background: Color = Color.Transparent,
    minHeight: Dp = 44.dp,
    horizontalPadding: Dp = 16.dp,
    style: TextStyle = ts(15, 600),
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(SmallButtonCorner)
    Row(
        modifier = modifier
            .pressable(onClick = onClick, shape = shape)
            .background(background, shape)
            .border(2.dp, borderColor, shape)
            .defaultMinSize(minHeight = maxOf(minHeight, SmallButtonLeastHeight))
            // 2 more at the sides for the border, which takes room in the design.
            .padding(horizontal = horizontalPadding + SmallButtonMoreRoom + 2.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // With a drawing at the end the label takes the room that is left and wraps there: measured first,
        // a long label would use the whole width and squeeze the drawing flat.
        Txt(
            text,
            modifier = if (trailing != null) Modifier.weight(1f, fill = false) else Modifier,
            style = style,
            color = color,
            align = TextAlign.Center,
        )
        trailing?.invoke(this)
    }
}

/**
 * How wide an [OutlineButton] with [text] is drawn, before any least width the caller gives it: for a row that
 * decides in advance whether everything fits side by side.
 */
@Composable
fun outlineButtonWidth(text: String, horizontalPadding: Dp = 16.dp, style: TextStyle = ts(15, 600)): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val words = remember(text, style, density) {
        with(density) { measurer.measure(text, style, maxLines = 1).size.width.toDp() }
    }
    // The same room at the sides as the button itself: its padding, the more room of large text and the border.
    return words + (horizontalPadding + SmallButtonMoreRoom + 2.dp) * 2
}

/** The corners of an outlined or a state button: 12, and 14 with the largest text. */
private val SmallButtonCorner: Dp
    @Composable
    @ReadOnlyComposable
    get() = 12.dp.growsTo(14.dp)

/** The least height of an outlined or a state button: 44, and 64 with the largest text. */
private val SmallButtonLeastHeight: Dp
    @Composable
    @ReadOnlyComposable
    get() = 44.dp.growsTo(64.dp)

/** The room an outlined or a state button adds at each side as the text grows: 6 with the largest text. */
private val SmallButtonMoreRoom: Dp
    @Composable
    @ReadOnlyComposable
    get() = 0.dp.growsTo(6.dp)

/** One of the two buttons of [TwoButtons]. */
@Composable
fun HalfButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Filled with this tone; `null` draws an outline. */
    tone: Tone? = null,
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .pressable(onClick = onClick, shape = shape)
            .then(if (tone == null) Modifier.border(2.dp, Pick.colors.ink, shape) else Modifier.background(tone.color(), shape))
            .defaultMinSize(minHeight = 52.dp)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Txt(text, style = ts(16, 600), color = if (tone == null) Pick.colors.ink else Pick.colors.onFilled, align = TextAlign.Center)
    }
}

/**
 * Two buttons of the same weight, such as "새 것부터 | 지난 것도 보내기": side by side with 8 between them,
 * one under another when a label does not fit on one line.
 */
@Composable
fun TwoButtons(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    RowOrStack(modifier = modifier.fillMaxWidth(), gap = 8.dp, equalWidths = true, content = content)
}

/** The back button of the top bar: a touch area of 48 with the arrow in its middle. */
@Composable
fun BackButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Pick.colors.ink) {
    Box(
        modifier = modifier
            .pressable(onClick = onClick, shape = RoundedCornerShape(24.dp))
            .semantics { contentDescription = label }
            .size(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        BackChevron(color = color)
    }
}

/**
 * A small filled or outlined button inside a row, such as "켜기" / "켜짐": at least 76 wide and 44 high.
 * It grows with the text the way [OutlineButton] does.
 */
@Composable
fun StateButton(
    text: String,
    on: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    minWidth: Dp = 76.dp,
) {
    val shape = RoundedCornerShape(SmallButtonCorner)
    Box(
        modifier = modifier
            .pressable(onClick = onClick, shape = shape)
            // Off, it is filled with the page colour also when it stands on a grey box.
            .background(if (on) Pick.colors.ink else Pick.colors.bg, shape)
            .then(if (on) Modifier else Modifier.border(2.dp, Pick.colors.ink, shape))
            .defaultMinSize(minWidth = minWidth, minHeight = SmallButtonLeastHeight)
            .padding(horizontal = 12.dp + SmallButtonMoreRoom, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Txt(text, style = StateButtonStyle, color = if (on) Pick.colors.onFilled else Pick.colors.ink, align = TextAlign.Center)
    }
}

private val StateButtonStyle = ts(15, 600)

/**
 * Whether rows of words with a [StateButton] at their end must put the button under the words
 * (see [WordsAndButton]). Give every word the buttons can show ("켜기" and "켜짐"), so that the rows do
 * not jump when a button is pressed.
 *
 * @param wordsMin the narrowest the words may get next to the button, such as `14.scaled * 12`
 * @param width the width one row has
 */
@Composable
fun stateButtonsGoBelow(labels: List<String>, wordsMin: Dp, width: Dp, gap: Dp = 16.dp, minWidth: Dp = 76.dp): Boolean =
    wordsNeedOwnLine(labels, StateButtonStyle, wordsMin, width, buttonPadding = 24.dp + SmallButtonMoreRoom * 2, buttonMin = minWidth, gap = gap)
