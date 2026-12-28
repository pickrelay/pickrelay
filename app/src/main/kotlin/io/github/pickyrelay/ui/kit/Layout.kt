package io.github.pickyrelay.ui.kit

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pickyrelay.ui.theme.Pick

/** Content is never wider than this; on wide screens it sits in the middle. */
val MaxContentWidth = 600.dp

/** The smallest height and width of anything that can be pressed. */
val MinTouch = 48.dp

/**
 * A length that grows with the text size the person chose: `12.scaled` is 12dp at normal text size
 * and 24dp at 200%. For the small drawings that sit next to text: chevrons, tick boxes, the gear.
 */
val Int.scaled: Dp
    @Composable
    @ReadOnlyComposable
    get() = with(LocalDensity.current) { this@scaled.sp.toDp() }

/**
 * How far the text size the person chose is on the way from normal (0) to the largest, 200% (1).
 * The design draws three of its screens at the largest size (31, 32, 49); the sizes between are spread evenly.
 */
val textGrowth: Float
    @Composable
    @ReadOnlyComposable
    get() = (LocalDensity.current.fontScale - 1f).coerceIn(0f, 1f)

/**
 * A length the design gives twice: this one at normal text size, [large] on its screens for the largest text.
 * `44.dp.growsTo(64.dp)` is the least height of an outlined button.
 */
@Composable
@ReadOnlyComposable
fun Dp.growsTo(large: Dp): Dp = this + (large - this) * textGrowth

/**
 * How much the small drawings next to text grow: with the text, but to one and a half times at most.
 * The design's arrows are 10 × 16 at normal size and 15 × 24 at the largest, where the text itself is nearly twice as large.
 */
val iconGrowth: Float
    @Composable
    @ReadOnlyComposable
    get() = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)

/** How far down the drawn thing starts inside its touch area. It tells [touchOverhang] how much room [minTouch] added. */
private val TouchSlack = HorizontalAlignmentLine(::minOf)

/**
 * Makes the touch area at least 48dp in both directions and keeps the content in its middle.
 * The extra width takes room in the layout. The extra height does not, when [touchOverhang] comes before it.
 */
fun Modifier.minTouch(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val min = MinTouch.roundToPx()
    val width = maxOf(placeable.width, minOf(min, constraints.maxWidth))
    val height = maxOf(placeable.height, min)
    val top = (height - placeable.height) / 2
    layout(width, height, mapOf(TouchSlack to top)) {
        placeable.placeRelative((width - placeable.width) / 2, top)
    }
}

/**
 * Takes only as much height in the layout as the drawn thing has, and lets the touch area reach over the
 * edge above and below. A button drawn 44 high keeps its place in the design and is still 48 to the finger.
 */
private fun Modifier.touchOverhang(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val slack = placeable[TouchSlack].let { if (it == AlignmentLine.Unspecified) 0 else it }
    layout(placeable.width, (placeable.height - 2 * slack).coerceAtLeast(0)) {
        placeable.place(0, -slack)
    }
}

/**
 * Makes something pressable: a touch area of at least 48dp, and press feedback that stays inside [shape].
 * Put it before the size, background and padding of the thing: `Modifier.pressable(...).background(...)`.
 */
@Composable
fun Modifier.pressable(
    onClick: () -> Unit,
    enabled: Boolean = true,
    role: Role? = Role.Button,
    shape: Shape = RectangleShape,
    onClickLabel: String? = null,
): Modifier {
    val source = remember { MutableInteractionSource() }
    return this
        .touchOverhang()
        .clickable(
            interactionSource = source,
            indication = null,
            enabled = enabled,
            onClickLabel = onClickLabel,
            role = role,
            onClick = onClick,
        )
        .minTouch()
        .clip(shape)
        .indication(source, LocalIndication.current)
}

/** A line of 1dp at the bottom edge. */
fun Modifier.bottomLine(color: Color): Modifier = drawBehind {
    val y = size.height - 1.dp.toPx() / 2
    drawLine(color, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
}

/** A line of 1dp at the top edge. */
fun Modifier.topLine(color: Color): Modifier = drawBehind {
    val y = 1.dp.toPx() / 2
    drawLine(color, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
}

/**
 * The frame of every screen: a bar on top, content that scrolls, and buttons pinned to the bottom.
 *
 * - Content is at most 600dp wide and sits in the middle on wide screens.
 * - If the bottom buttons would take more than 40% of the height (large text, small screens),
 *   they are not pinned: they come at the end of the scrolling content.
 * - Space for the status bar, the navigation bar and the keyboard is kept free.
 *
 * @param topBar the bar that does not scroll — usually [TopBar]
 * @param topColor colour behind the status bar and [topBar]
 * @param bottomBar the buttons at the bottom, one under another with 8dp between them
 * @param bodyPadding padding of the scrolling content; the design default is 8 / 24 / 20
 * @param bodyGap space between the children of [content]
 * @param bottomGap space between the buttons of [bottomBar]
 * @param bottomPadding room under the last button: 24, or 12 where the design ends the bar with a text button
 */
@Composable
fun PickScaffold(
    modifier: Modifier = Modifier,
    background: Color = Pick.colors.bg,
    topColor: Color = background,
    topBar: @Composable () -> Unit = {},
    bottomBar: (@Composable ColumnScope.() -> Unit)? = null,
    bottomLine: Boolean = true,
    bodyPadding: PaddingValues = PaddingValues(start = 24.dp, top = 8.dp, end = 24.dp, bottom = 20.dp),
    bodyGap: Dp = 20.dp,
    bottomGap: Dp = 8.dp,
    bottomPadding: Dp = 24.dp,
    scrollState: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val lineColor = Pick.colors.line
    val bottom: (@Composable () -> Unit)? = bottomBar?.let { bar ->
        {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (bottomLine) Modifier.topLine(lineColor) else Modifier)
                    .padding(start = 24.dp, top = 12.dp, end = 24.dp, bottom = bottomPadding),
                verticalArrangement = Arrangement.spacedBy(bottomGap),
                content = bar,
            )
        }
    }
    Box(modifier = modifier.fillMaxSize().background(background), contentAlignment = Alignment.TopCenter) {
        // The colour of the top bar also fills the room of the status bar.
        Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.safeDrawing).background(topColor))
        SubcomposeLayout(
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .fillMaxSize(),
        ) { constraints ->
            val width = minOf(constraints.maxWidth, MaxContentWidth.roundToPx())
            val loose = Constraints(minWidth = width, maxWidth = width)
            val top = subcompose("top") {
                Box(Modifier.fillMaxWidth().background(topColor)) { topBar() }
            }.map { it.measure(loose) }
            val topHeight = top.maxOfOrNull { it.height } ?: 0

            val bottomMeasured = if (bottom == null) emptyList() else subcompose("bottom", bottom).map { it.measure(loose) }
            val bottomHeight = bottomMeasured.maxOfOrNull { it.height } ?: 0
            val pinned = bottomHeight <= constraints.maxHeight * 0.4f

            val bodyHeight = (constraints.maxHeight - topHeight - if (pinned) bottomHeight else 0).coerceAtLeast(0)
            // One slot whether the buttons are pinned or not. The keyboard coming up can change that in the middle
            // of typing, and content built anew in another slot would be a new field, without the cursor: the
            // keyboard went away after the first letter and did not come back (seen on a phone, 2026-12-28).
            val body = subcompose("body") {
                Column(Modifier.fillMaxSize().verticalScroll(scrollState)) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(bodyPadding),
                        verticalArrangement = Arrangement.spacedBy(bodyGap),
                        content = content,
                    )
                    if (!pinned && bottom != null) bottom()
                }
            }.map { it.measure(Constraints.fixed(width, bodyHeight)) }

            val x = (constraints.maxWidth - width) / 2
            layout(constraints.maxWidth, constraints.maxHeight) {
                top.forEach { it.place(x, 0) }
                body.forEach { it.place(x, topHeight) }
                if (pinned) bottomMeasured.forEach { it.place(x, constraints.maxHeight - bottomHeight) }
            }
        }
    }
}

/**
 * Puts its children side by side when every one of them fits on one line, otherwise one under another.
 * The decision is made by measuring, never by a percentage of the screen.
 *
 * @param equalWidths side by side, every child gets the same width (segments, two buttons)
 * @param gap space between the children side by side
 * @param stackGap space between the children when they are one under another
 */
@Composable
fun RowOrStack(
    modifier: Modifier = Modifier,
    gap: Dp = 8.dp,
    stackGap: Dp = gap,
    equalWidths: Boolean = true,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val gapPx = gap.roundToPx()
        val stackGapPx = stackGap.roundToPx()
        val count = measurables.size
        if (count == 0) return@Layout layout(constraints.minWidth, constraints.minHeight) {}
        val maxWidth = constraints.maxWidth
        val bounded = constraints.hasBoundedWidth
        val wanted = measurables.map { it.maxIntrinsicWidth(Constraints.Infinity) }
        val cell = if (bounded) (maxWidth - gapPx * (count - 1)) / count else wanted.max()
        val sideBySide = if (!bounded) true
        else if (equalWidths) wanted.all { it <= cell }
        else wanted.sum() + gapPx * (count - 1) <= maxWidth

        if (sideBySide) {
            val widths = if (equalWidths) List(count) { cell } else wanted
            val height = measurables.indices.maxOf { measurables[it].minIntrinsicHeight(widths[it]) }
            val placeables = measurables.mapIndexed { i, m -> m.measure(Constraints.fixed(widths[i], height)) }
            val total = if (bounded) maxWidth else widths.sum() + gapPx * (count - 1)
            layout(total, height) {
                var x = 0
                placeables.forEachIndexed { i, p ->
                    p.placeRelative(x, 0)
                    x += widths[i] + gapPx
                }
            }
        } else {
            val placeables = measurables.map { it.measure(Constraints(minWidth = maxWidth, maxWidth = maxWidth)) }
            val height = placeables.sumOf { it.height } + stackGapPx * (count - 1)
            layout(maxWidth, height) {
                var y = 0
                placeables.forEach { p ->
                    p.placeRelative(0, y)
                    y += p.height + stackGapPx
                }
            }
        }
    }
}

/**
 * Whether a group of rows must be stacked: true when in at least one row the two texts do not fit side by
 * side with comfortable room between them ([gap], about two letters wide — it grows with the text size).
 * The design stacks the whole group then, never one row alone.
 *
 * @param pairs the two texts of every row
 * @param width the room one row has for both texts
 * @param firstWidth a fixed width of the first text's column, if the rows have one
 */
@Composable
fun mustStack(
    pairs: List<Pair<String, String?>>,
    firstStyle: TextStyle,
    secondStyle: TextStyle,
    width: Dp,
    firstWidth: Dp? = null,
    gap: Dp = 32.scaled,
): Boolean {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(pairs, firstStyle, secondStyle, width, firstWidth, gap, density) {
        with(density) {
            pairs.any { (first, second) ->
                if (second.isNullOrEmpty()) return@any false
                val a = firstWidth?.roundToPx() ?: measurer.measure(first, firstStyle, maxLines = 1).size.width
                val b = measurer.measure(second, secondStyle, maxLines = 1).size.width
                a + gap.roundToPx() + b > width.roundToPx()
            }
        }
    }
}

/** The width of the widest of [texts] when each is written on one line. */
@Composable
fun widestText(texts: List<String>, style: TextStyle): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(texts, style, density) {
        with(density) { (texts.maxOfOrNull { measurer.measure(it, style, maxLines = 1).size.width } ?: 0).toDp() }
    }
}

/**
 * A label at the start and a value next to it on one line; when they do not fit, the value goes under the label.
 * Used by rows such as "문자 — 번호 3개".
 *
 * @param labelWidth a fixed width for the label column, so that the values of several rows line up
 * @param stacked decide it for the row: when one row of a group has to stack, the whole group stacks
 * (see [mustStack]). Leave it out and the row decides for itself by measuring.
 * @param valueAtEnd side by side, the value sits at the end of the line (a state before an arrow, a link);
 * under the label it starts where the label starts
 */
@Composable
fun LabelValue(
    modifier: Modifier = Modifier,
    gap: Dp = 12.dp,
    labelWidth: Dp? = null,
    stacked: Boolean? = null,
    valueAtEnd: Boolean = false,
    label: @Composable () -> Unit,
    value: @Composable () -> Unit,
) {
    Layout(contents = listOf(label, value), modifier = modifier) { (labels, values), constraints ->
        val gapPx = gap.roundToPx()
        val maxWidth = constraints.maxWidth
        val labelMeasurable = labels.firstOrNull()
        val valueMeasurable = values.firstOrNull()
        val fixedLabel = labelWidth?.roundToPx()
        val labelWanted = fixedLabel ?: (labelMeasurable?.maxIntrinsicWidth(Constraints.Infinity) ?: 0)
        val valueWanted = valueMeasurable?.maxIntrinsicWidth(Constraints.Infinity) ?: 0
        val sideBySide = if (stacked != null) !stacked else labelWanted + gapPx + valueWanted <= maxWidth
        if (sideBySide) {
            // The label takes what it wants, but leaves the value the room for its one line: a long second
            // line under the label (the apps of a bank) then goes on to another line instead of squeezing the value.
            // When both are long, each gets at least half of the line.
            val labelRoom = if (fixedLabel != null || valueWanted == 0) {
                labelWanted
            } else {
                minOf(labelWanted, maxOf(maxWidth - gapPx - valueWanted, (maxWidth - gapPx) / 2))
            }
            val labelWidth = labelRoom.coerceIn(0, maxWidth)
            val labelPlaceable = labelMeasurable?.measure(Constraints(minWidth = labelWidth, maxWidth = labelWidth))
            val valueWidth = (maxWidth - labelWidth - gapPx).coerceAtLeast(0)
            val valuePlaceable = valueMeasurable?.measure(Constraints(maxWidth = valueWidth))
            val height = maxOf(labelPlaceable?.height ?: 0, valuePlaceable?.height ?: 0)
            layout(maxWidth, height) {
                labelPlaceable?.placeRelative(0, (height - labelPlaceable.height) / 2)
                val valueX = if (valueAtEnd && valuePlaceable != null) maxWidth - valuePlaceable.width else labelWidth + gapPx
                valuePlaceable?.placeRelative(valueX, (height - valuePlaceable.height) / 2)
            }
        } else {
            val labelPlaceable = labelMeasurable?.measure(Constraints(maxWidth = maxWidth))
            val valuePlaceable = valueMeasurable?.measure(Constraints(maxWidth = maxWidth))
            val height = (labelPlaceable?.height ?: 0) + (valuePlaceable?.height ?: 0)
            layout(maxWidth, height) {
                labelPlaceable?.placeRelative(0, 0)
                valuePlaceable?.placeRelative(0, labelPlaceable?.height ?: 0)
            }
        }
    }
}

/**
 * Words with a button (or a link, a picker) at their end. They stay side by side while the words keep a
 * column of at least [wordsMin]; when they cannot, the button goes under the words, at the start, in its
 * own width — so that words are never squeezed into a column of one or two words a line.
 *
 * @param wordsMin the narrowest the words may get next to the button. Give it in letters of the words'
 * size, such as `17.scaled * 9`, so that it grows with the text size. (A large number with `.scaled`
 * does not grow: Android stops enlarging sizes near 100.)
 * @param stacked decide it from outside, for all rows of a group at once (see [wordsNeedOwnLine])
 * @param gap room between the words and the button side by side
 * @param stackGap room between them when the button is under the words
 * @param buttonAtBottom side by side, the button stands level with the bottom of the words (a field with
 * its name above it) instead of in the middle
 */
@Composable
fun WordsAndButton(
    wordsMin: Dp,
    modifier: Modifier = Modifier,
    gap: Dp = 12.dp,
    stackGap: Dp = gap,
    stacked: Boolean? = null,
    buttonAtBottom: Boolean = false,
    words: @Composable () -> Unit,
    button: @Composable () -> Unit,
) {
    Layout(contents = listOf(words, button), modifier = modifier.fillMaxWidth()) { (wordsParts, buttonParts), constraints ->
        val gapPx = gap.roundToPx()
        val maxWidth = constraints.maxWidth
        val buttonPlaceable = buttonParts.firstOrNull()?.measure(Constraints(maxWidth = maxWidth))
        val buttonWidth = buttonPlaceable?.width ?: 0
        val sideBySide = buttonPlaceable == null || (stacked?.not() ?: (wordsMin.roundToPx() + gapPx + buttonWidth <= maxWidth))
        val wordsWidth = if (sideBySide && buttonPlaceable != null) (maxWidth - gapPx - buttonWidth).coerceAtLeast(0) else maxWidth
        val wordsPlaceable = wordsParts.firstOrNull()?.measure(Constraints(minWidth = wordsWidth, maxWidth = wordsWidth))
        val wordsHeight = wordsPlaceable?.height ?: 0
        if (sideBySide) {
            val height = maxOf(wordsHeight, buttonPlaceable?.height ?: 0)
            layout(maxWidth, height) {
                wordsPlaceable?.placeRelative(0, (height - wordsHeight) / 2)
                buttonPlaceable?.placeRelative(
                    maxWidth - buttonWidth,
                    if (buttonAtBottom) height - buttonPlaceable.height else (height - buttonPlaceable.height) / 2,
                )
            }
        } else {
            val between = stackGap.roundToPx()
            layout(maxWidth, wordsHeight + between + (buttonPlaceable?.height ?: 0)) {
                wordsPlaceable?.placeRelative(0, 0)
                buttonPlaceable?.placeRelative(0, wordsHeight + between)
            }
        }
    }
}

/**
 * Whether the words of a group of rows need the whole line, so that the buttons of every row go under the
 * words (see [WordsAndButton]): true when next to the widest button the words would get less than [wordsMin].
 *
 * @param buttons the words on the buttons of the group
 * @param buttonPadding the room a button has around its words, both sides together
 * @param buttonMin the narrowest a button is
 * @param width the width one row has
 */
@Composable
fun wordsNeedOwnLine(
    buttons: List<String>,
    buttonStyle: TextStyle,
    wordsMin: Dp,
    width: Dp,
    buttonPadding: Dp = 24.dp,
    buttonMin: Dp = 0.dp,
    gap: Dp = 12.dp,
): Boolean {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(buttons, buttonStyle, wordsMin, width, buttonPadding, buttonMin, gap, density) {
        with(density) {
            val widest = buttons.maxOfOrNull { measurer.measure(it, buttonStyle, maxLines = 1).size.width } ?: 0
            val button = maxOf(widest + buttonPadding.roundToPx(), buttonMin.roundToPx())
            wordsMin.roundToPx() + gap.roundToPx() + button > width.roundToPx()
        }
    }
}

/** Free room of a fixed height. */
@Composable
fun Gap(height: Dp) {
    Box(Modifier.height(height))
}

/** Padding that keeps clear of the system bars at the sides only. */
val SideInsets: WindowInsets
    @Composable
    get() = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
