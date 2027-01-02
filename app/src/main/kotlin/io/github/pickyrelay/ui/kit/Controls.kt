package io.github.pickyrelay.ui.kit

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts

/**
 * "끔 | 고른 것만 | 전체": a grey track with corners 12, the chosen item filled.
 * Side by side while every label fits on one line; otherwise all of them one under another.
 */
@Composable
fun Segmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    style: TextStyle = ts(15, 600),
) {
    Box(
        modifier
            .fillMaxWidth()
            .background(Pick.colors.box, RoundedCornerShape(12.dp))
            // 4 around the items. 2 of the 4 above and below belong to the items themselves,
            // so that each of them (44 high in the design) is pressed in 48.
            .padding(horizontal = 4.dp, vertical = 2.dp),
    ) {
        RowOrStack(gap = 4.dp, stackGap = 0.dp, equalWidths = true) {
            options.forEachIndexed { index, label ->
                val on = index == selected
                val shape = RoundedCornerShape(9.dp)
                Box(
                    modifier = Modifier
                        .selectable(
                            selected = on,
                            onClick = { onSelect(index) },
                            role = Role.Tab,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        )
                        .padding(vertical = 2.dp)
                        .background(if (on) Pick.colors.ink else Color.Transparent, shape)
                        .defaultMinSize(minHeight = 44.dp)
                        .padding(horizontal = 8.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Txt(label, style = style, color = if (on) Pick.colors.onFilled else Pick.colors.ink, align = TextAlign.Center)
                }
            }
        }
    }
}

/** The tick box alone: 24 with corners 7 and a border of 2. With the largest text it is 34 (screen 32). */
@Composable
fun TickBox(checked: Boolean, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape((7f / 24f * 100).toInt())
    Box(
        modifier = modifier
            .size(24.dp.growsTo(34.dp))
            .background(if (checked) Pick.colors.ink else Color.Transparent, shape)
            .border(2.dp, if (checked) Pick.colors.ink else Pick.colors.fieldLine, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) CheckMark(Pick.colors.onFilled)
    }
}

/** The lines of a row's label and note on the design's screens for the largest text (screen 32); 1.5 at normal size. */
private const val RowLargestLine = 1.35f

/**
 * A row with a tick box, a label and a small note at the end, with a divider under it.
 * At least 52 high. When label and note do not fit on one line, the note goes under the label.
 * With the largest text the row is at least 76 high, with more room around its words and closer lines (screen 32).
 *
 * @param sub a second, smaller line under the label
 * @param note the small text at the end of the row
 * @param dim show the row faded (something that cannot be chosen here, with [note] saying why)
 * @param stacked put the note under the label; decide it once for all rows of a list with [mustStack]
 * @param detail anything else to show under the label, inside the row
 */
@Composable
fun CheckRow(
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    sub: String? = null,
    note: String? = null,
    noteColor: Color = Pick.colors.sub,
    enabled: Boolean = true,
    dim: Boolean = false,
    minHeight: Dp = 52.dp.growsTo(76.dp),
    divider: Boolean = true,
    stacked: Boolean? = null,
    detail: (@Composable ColumnScope.() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange)
            .then(if (divider) Modifier.bottomLine(Pick.colors.line) else Modifier)
            .alpha(if (dim) 0.6f else 1f)
            .defaultMinSize(minHeight = minHeight)
            .rowPadding(divider, more = 0.dp.growsTo(2.dp)),
        horizontalArrangement = Arrangement.spacedBy(12.dp.growsTo(16.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TickBox(checked)
        Column(Modifier.weight(1f)) {
            LabelValue(
                modifier = Modifier.fillMaxWidth(),
                stacked = stacked,
                label = {
                    if (sub == null) {
                        Txt(label, style = Type.rowLabel, largestLine = RowLargestLine)
                    } else {
                        Column {
                            Txt(label, style = Type.rowLabel, largestLine = RowLargestLine)
                            Txt(sub, style = ts(13, line = 1.5), color = Pick.colors.sub)
                        }
                    }
                },
                value = {
                    if (note != null) {
                        // At the end of the row; under the label it starts where the label starts.
                        Box(Modifier.fillMaxWidth(), contentAlignment = if (stacked == true) Alignment.CenterStart else Alignment.CenterEnd) {
                            Txt(note, style = Type.rowNote, color = noteColor, largestLine = RowLargestLine)
                        }
                    }
                },
            )
            detail?.invoke(this)
        }
    }
}

/**
 * The room a row keeps above and below its words, so that a second line never touches the dividing line.
 * The dividing line takes the last 1dp of the row (as a border does in the design): 8 + the line below, 8 above.
 */
internal fun Modifier.rowPadding(divider: Boolean, more: Dp = 0.dp): Modifier =
    if (divider) padding(top = 8.dp + more, bottom = 9.dp + more) else padding(vertical = 9.dp + more)

/**
 * A switch: a track of 52 × 30 with a knob of 24, inside a touch area of at least 48.
 *
 * @param tone [Tone.Blue] when turning it on sends something out; [Tone.Ink] for "keep on this phone" and settings
 * @param label what the switch turns on — read aloud, not shown
 */
@Composable
fun PickSwitch(
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    tone: Tone = Tone.Blue,
    enabled: Boolean = true,
) {
    val knob = animateDpAsState(if (checked) 25.dp else 3.dp, label = "knob")
    val on = if (tone == Tone.Blue) Pick.colors.blue else Pick.colors.ink
    Box(
        modifier = modifier
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onValueChange = onChange,
            )
            .semantics { contentDescription = label }
            .minTouch(),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.size(52.dp, 30.dp).background(if (checked) on else Pick.colors.fieldLine, RoundedCornerShape(15.dp))) {
            // The knob has the colour of what stands on a filled button: white on a light screen, near-black
            // on a dark one, where the track of a switch that is on is nearly white.
            Box(
                Modifier
                    .offset { IntOffset(knob.value.roundToPx(), 3.dp.roundToPx()) }
                    .size(24.dp)
                    .background(Pick.colors.onFilled, CircleShape),
            )
        }
    }
}

/**
 * A title that opens and closes what is under it: at least 48 high (60 with the largest text), label 15 semi-bold,
 * with an arrow that points down when closed and up when open.
 *
 * @param state a short text before the arrow, such as "끝자리 7Q2F" or "없어도 돼요"
 * @param stacked put [state] under the title; decide it for all the titles of a group at once
 * (see [expandersMustStack]). Leave it out and the title decides for itself by measuring.
 */
@Composable
fun Expander(
    title: String,
    open: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    state: String? = null,
    stateColor: Color = Pick.colors.sub,
    minHeight: Dp = 48.dp.growsTo(60.dp),
    style: TextStyle = ts(15, 600),
    stacked: Boolean? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onToggle)
                .semantics {
                    if (open) collapse { onToggle(); true } else expand { onToggle(); true }
                }
                .defaultMinSize(minHeight = minHeight)
                .padding(vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LabelValue(
                modifier = Modifier.weight(1f),
                stacked = stacked,
                // Next to the title the state sits at the end, before the arrow; under the title it starts where the title starts.
                valueAtEnd = true,
                label = { Txt(title, style = style) },
                value = { if (state != null) Txt(state, style = ExpanderStateStyle, color = stateColor) },
            )
            DownChevron(open = open)
        }
        if (open) content()
    }
}

private val ExpanderStateStyle = ts(14)

/**
 * Whether the titles of a group of [Expander]s must put their state under the title: true when one of them
 * does not fit on a line. The design stacks the whole group then, never one title alone.
 *
 * @param pairs the title and the state of every expander of the group
 * @param width the width one expander has
 */
@Composable
fun expandersMustStack(pairs: List<Pair<String, String?>>, width: Dp, style: TextStyle = ts(15, 600)): Boolean =
    // The arrow (12, growing with the text) and the room before it (10) are not for the words.
    mustStack(pairs, style, ExpanderStateStyle, width = width - 12.dp * iconGrowth - 10.dp, gap = 12.dp)

/**
 * A row that opens another screen: a label, a value and an arrow, with a divider under it.
 *
 * @param labelWidth the width of the label column (the widest label of the language on that screen)
 * @param stacked put the value under the label; decide it for all rows of a group at once
 */
@Composable
fun NavRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    value: String? = null,
    valueColor: Color = Pick.colors.ink,
    labelWidth: Dp? = null,
    stacked: Boolean? = null,
    minHeight: Dp = 58.dp,
    labelStyle: TextStyle = ts(15),
    labelColor: Color = Pick.colors.sub,
    valueStyle: TextStyle = ts(16, 600),
    divider: Boolean = true,
    arrow: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .pressable(onClick = onClick)
            .then(if (divider) Modifier.bottomLine(Pick.colors.line) else Modifier)
            .defaultMinSize(minHeight = minHeight)
            .rowPadding(divider),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LabelValue(
            modifier = Modifier.weight(1f),
            labelWidth = labelWidth,
            stacked = stacked,
            label = { Txt(label, style = labelStyle, color = labelColor) },
            value = { if (value != null) Txt(value, style = valueStyle, color = valueColor) },
        )
        if (arrow) ForwardChevron()
    }
}

/** What stands in an empty field: 16 medium. */
val FieldHintStyle: TextStyle = ts(16, 500)

/** The room a field keeps between its border and the words, both sides together (14 inside a border of 2). */
val FieldSides: Dp = 32.dp

/**
 * How high a field of [minHeight] is at the text size the person chose. A button that stands next to a field
 * takes this as its least height, so that the two stay level.
 */
@Composable
@ReadOnlyComposable
fun fieldHeight(minHeight: Dp): Dp = minHeight.growsTo(minHeight + 16.dp)

/**
 * A field to type or paste into: corners 12, a border of 2 that turns orange on a mistake, text 16 medium.
 *
 * @param label what the field is for — read aloud, not shown
 * @param minHeight 54 for an address, 52 for a number or a search, 48 for a key or a header. With the
 * largest text a field is 16 higher, as the design draws its search field (52, and 68 there), which also
 * keeps a field level with the button next to it.
 * @param top the words begin at the top of the field: for one that is several lines high
 */
@Composable
fun PickInput(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    error: Boolean = false,
    minHeight: Dp = 54.dp,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    leading: (@Composable () -> Unit)? = null,
    top: Boolean = false,
) {
    val shape = RoundedCornerShape(12.dp)
    val textStyle = ts(16, 500).merge(TextStyle(color = Pick.colors.ink))
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = label }
            .clip(shape)
            .background(Pick.colors.bg, shape)
            .border(2.dp, if (error) Pick.colors.orange else Pick.colors.fieldLine, shape)
            .defaultMinSize(minHeight = fieldHeight(minHeight)),
        textStyle = textStyle,
        singleLine = singleLine,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        cursorBrush = SolidColor(Pick.colors.blue),
        decorationBox = { field ->
            // The room around the words is part of the field, so that a press anywhere inside the border starts typing.
            Row(
                // 14 inside the border of 2.
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp.growsTo(12.dp)),
                verticalAlignment = if (top) Alignment.Top else Alignment.CenterVertically,
            ) {
                leading?.invoke()
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        // On a line of its own where it fits. Where it does not (a narrow phone with the
                        // largest text) it goes on to a second line rather than being cut.
                        Txt(placeholder, style = FieldHintStyle, color = Pick.colors.sub)
                    }
                    field()
                }
            }
        },
    )
}
