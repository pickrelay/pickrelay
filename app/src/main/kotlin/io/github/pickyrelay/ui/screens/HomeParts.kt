package io.github.pickyrelay.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pickyrelay.R
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.ui.kit.BoxTone
import io.github.pickyrelay.ui.kit.ForwardChevron
import io.github.pickyrelay.ui.kit.GearIcon
import io.github.pickyrelay.ui.kit.LabelValue
import io.github.pickyrelay.ui.kit.OutlineButton
import io.github.pickyrelay.ui.kit.ToneBox
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.bottomLine
import io.github.pickyrelay.ui.kit.growsTo
import io.github.pickyrelay.ui.kit.keepWords
import io.github.pickyrelay.ui.kit.pressable
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts

/** Icons grow with the text, but less: at the largest text they are this many times their size. */
private const val ChevronGrowth = 1.5f
private const val GearGrowth = 1.3f

/**
 * The top of Home: what is going on in one large line, one line of detail, and the one thing to do about it.
 * When something needs attention the whole header turns orange.
 */
@Composable
internal fun HomeHeader(title: String, sub: String, action: String, onAction: () -> Unit, attention: Boolean) {
    val nav = LocalNav.current
    val content = if (attention) Pick.colors.onFilled else Pick.colors.ink
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, top = 28.dp, end = 24.dp, bottom = if (attention) 22.dp else 8.dp),
        // 14 between the words and the button and 6 between the two lines; 16 and 8 with the largest text (screen 31).
        verticalArrangement = Arrangement.spacedBy(14.dp.growsTo(16.dp)),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp.growsTo(8.dp))) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                Txt(title, style = ts(32, 700, 1.2, -0.02), color = content, modifier = Modifier.weight(1f).semantics { heading() })
                HomeSettingsButton(label = t(R.string.settings_title), color = content, onClick = { nav.go(Route.Settings) })
            }
            Txt(sub, style = Type.titleSub, color = if (attention) content else Pick.colors.sub)
        }
        if (attention) {
            // It grows with the text the way the outlined button of the calm header does (screen 31):
            // 20 higher, 6 more room at each side and corners of 14 with the largest text.
            val shape = RoundedCornerShape(12.dp.growsTo(14.dp))
            Box(
                modifier = Modifier
                    .pressable(onClick = onAction, shape = shape)
                    .background(Pick.colors.bg, shape)
                    .defaultMinSize(minHeight = 48.dp.growsTo(68.dp))
                    .padding(horizontal = 22.dp.growsTo(28.dp), vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Txt(action, style = ts(16, 600), color = Pick.colors.ink)
            }
        } else {
            OutlineButton(text = action, onClick = onAction, background = Pick.colors.bg, horizontalPadding = 18.dp)
        }
    }
}

/**
 * The gear at the end of the title line. It is pressed in a 48dp square that reaches past the title line and
 * into the side margin, so that the icon itself lines up with the edge of the text.
 */
@Composable
private fun HomeSettingsButton(label: String, color: Color, onClick: () -> Unit) {
    val scale = LocalDensity.current.fontScale.coerceIn(1f, GearGrowth)
    val icon = (26 * scale).dp
    val touch = icon + 22.dp
    Box(Modifier.size(width = touch - 12.dp, height = touch - 10.dp), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .requiredSize(touch)
                .offset(x = 6.dp)
                .pressable(onClick = onClick, shape = RoundedCornerShape(50))
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            GearIcon(color = color, size = icon)
        }
    }
}

/** One alert of the day on the chart. */
internal class HomeBar(val at: Float, val kind: Kind) {
    enum class Kind { Kept, Sent, Waiting }
}

/** Where the 48 alerts of the sample day are, in percent of the day so far. */
private val BarPositions = floatArrayOf(
    3.3f, 4.2f, 5.0f, 5.8f, 6.7f, 7.5f, 9.2f, 10.0f, 12.5f, 14.2f, 15.0f, 15.8f, 19.2f, 22.5f, 23.3f, 25.0f,
    30.8f, 32.5f, 34.2f, 38.3f, 41.7f, 44.2f, 45.0f, 45.8f, 53.3f, 56.7f, 57.5f, 58.3f, 59.2f, 60.0f, 60.8f, 61.7f,
    66.7f, 68.3f, 69.2f, 73.3f, 75.0f, 76.7f, 77.5f, 78.3f, 80.0f, 85.0f, 86.7f, 87.5f, 90.0f, 90.8f, 95.8f, 97.5f,
)

/** The six that the person chose to send. */
private val SentPositions = setOf(6.7f, 15.8f, 38.3f, 58.3f, 75.0f, 90.0f)

/** The two that came after the server stopped answering. */
private val LatePositions = setOf(75.0f, 90.0f)

/** The sample day. With [serverSilent] the last two chosen alerts are still waiting to be sent. */
internal fun sampleBars(serverSilent: Boolean): List<HomeBar> = BarPositions.map { at ->
    HomeBar(
        at = at,
        kind = when {
            at !in SentPositions -> HomeBar.Kind.Kept
            serverSilent && at in LatePositions -> HomeBar.Kind.Waiting
            else -> HomeBar.Kind.Sent
        },
    )
}

/**
 * The day as a row of thin bars on a line: a short grey bar for every alert that stayed on the phone, a tall
 * blue one for every alert that was sent, a tall orange one for every alert that waits for the server.
 *
 * @param label what the chart shows, for people who have the screen read aloud
 */
@Composable
internal fun HomeChart(bars: List<HomeBar>, label: String) {
    val ink = Pick.colors.ink
    val kept = Pick.colors.barOff
    val sent = Pick.colors.blue
    val waiting = Pick.colors.orange
    Canvas(
        Modifier
            .fillMaxWidth()
            // The line takes the last 2 of the 64; a tall bar is 64 itself and stands 2 above the box.
            .height(64.dp)
            .semantics {
                contentDescription = label
                role = Role.Image
            },
    ) {
        val line = 2.dp.toPx()
        val width = 3.dp.toPx()
        val base = size.height - line
        bars.forEach { bar ->
            val height = (if (bar.kind == HomeBar.Kind.Kept) 26.dp else 64.dp).toPx()
            val start = size.width * bar.at / 100f
            // The day runs from the start of the line to its end, also where writing runs right to left.
            val x = if (layoutDirection == LayoutDirection.Rtl) size.width - start - width else start
            drawRoundRect(
                color = when (bar.kind) {
                    HomeBar.Kind.Kept -> kept
                    HomeBar.Kind.Sent -> sent
                    HomeBar.Kind.Waiting -> waiting
                },
                topLeft = Offset(x, base - height),
                size = Size(width, height),
                cornerRadius = CornerRadius(2.dp.toPx()),
            )
        }
        drawRect(ink, topLeft = Offset(0f, base), size = Size(size.width, line))
    }
}

/** Where noon is on the sample day, in parts of the line: "now" is three in the afternoon. */
private const val NoonAt = 0.8f

/**
 * The times under the chart: the start of the day, noon and "now". Noon is left out when it would come
 * closer than 16dp to one of the others (large text, or a language that writes times longer).
 *
 * @param noonAt where noon is, in parts of the line; null in the morning, when the day has not reached it
 */
@Composable
internal fun HomeAxis(start: String, noon: String, end: String, noonAt: Float? = NoonAt) {
    val style = ts(13, 400, 18f / 13f)
    val color = Pick.colors.sub
    Layout(
        content = {
            Txt(start, style = style, color = color)
            Txt(noon, style = style, color = color)
            Txt(end, style = style, color = color)
        },
        // The chart's own description already tells the day; these are marks for the eye.
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
    ) { measurables, constraints ->
        val loose = Constraints(maxWidth = constraints.maxWidth)
        val (first, middle, last) = measurables.map { it.measure(loose) }
        val width = constraints.maxWidth
        val room = 16.dp.roundToPx()
        val noonX = (width * (noonAt ?: 0f)).toInt()
        val noonFits = noonAt != null && noonX - first.width >= room && width - last.width - (noonX + middle.width) >= room
        layout(width, maxOf(first.height, last.height)) {
            first.placeRelative(0, 0)
            if (noonFits) middle.placeRelative(noonX, 0)
            last.placeRelative(width - last.width, 0)
        }
    }
}

/** One line of Home: what it is about, where it stands, and where a press leads. */
internal class HomeRow(val label: String, val value: String, val problem: Boolean = false, val onClick: () -> Unit)

private val RowLabelStyle = ts(15, 400, 1.35)

/** A value that needs two lines is broken into lines of about the same length. */
private val RowValueStyle = ts(16, 600, 1.35).copy(lineBreak = LineBreak.Heading)

/**
 * The lines of Home, as one group. The names stand in one column (see [homeLabelWidth]). One value that is
 * too long for its line may wrap, as the English design shows; when two or more are too long (large text),
 * every value moves under its name, so that the lines keep the same shape.
 */
@Composable
internal fun HomeRows(rows: List<HomeRow>) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val chevronScale = density.fontScale.coerceIn(1f, ChevronGrowth)
    val chevronWidth = (10 * chevronScale).dp
    // How much larger than usual the text of a line is drawn (1 at the usual size).
    val grow = with(density) { 15.sp.toDp() / 15.dp }
    val labelWidth = homeLabelWidth(rows.map { it.label }, grow)
    BoxWithConstraints {
        val room = maxWidth - labelWidth - 12.dp - 12.dp - chevronWidth
        val tooLong = remember(rows.map { it.value }, room, density) {
            with(density) { rows.count { measurer.measure(keepWords(it.value), RowValueStyle, maxLines = 1).size.width > room.roundToPx() } }
        }
        val stacked = tooLong >= 2
        Column {
            rows.forEach { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressable(onClick = row.onClick)
                        .bottomLine(Pick.colors.line)
                        // At least 58 high; 104 with the largest text (screen 31).
                        .heightIn(min = 58.dp.growsTo(104.dp))
                        // 1 more below for the line, which takes room in the design.
                        .padding(top = if (stacked) 12.dp else 10.dp, bottom = if (stacked) 13.dp else 11.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LabelValue(
                        modifier = Modifier.weight(1f),
                        gap = 12.dp,
                        labelWidth = if (stacked) null else labelWidth,
                        stacked = stacked,
                        label = { Txt(row.label, style = RowLabelStyle, color = Pick.colors.sub, modifier = Modifier.padding(bottom = if (stacked) 2.dp else 0.dp)) },
                        value = { Txt(row.value, style = RowValueStyle, color = if (row.problem) Pick.colors.orange else Pick.colors.ink) },
                    )
                    ForwardChevron(width = (10 * chevronScale).dp, height = (16 * chevronScale).dp)
                }
            }
        }
    }
}

/**
 * The width of the column of names: 84dp at the usual text size, growing with the text, and never less than
 * the longest name of the language with a little room after it (122dp in English).
 */
@Composable
private fun homeLabelWidth(labels: List<String>, grow: Float): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val widest = remember(labels, density) {
        with(density) { labels.maxOf { measurer.measure(keepWords(it), RowLabelStyle, maxLines = 1).size.width }.toDp() }
    }
    return maxOf(84.dp * grow, widest + 7.dp)
}

/**
 * A coloured card with a bold line and a line of detail. With [onClick] it leads somewhere and shows an arrow.
 */
@Composable
internal fun HomeCard(
    tone: BoxTone,
    title: String,
    sub: String,
    subColor: Color,
    onClick: (() -> Unit)?,
    titleColor: Color = Pick.colors.ink,
) {
    ToneBox(tone = tone, padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp), onClick = onClick) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Txt(title, style = CardTitleStyle, color = titleColor, largestLine = 1.35f)
                Txt(sub, style = Type.note, color = subColor)
            }
            if (onClick != null) {
                val scale = LocalDensity.current.fontScale.coerceIn(1f, ChevronGrowth)
                ForwardChevron(width = (10 * scale).dp, height = (16 * scale).dp)
            }
        }
    }
}

private val CardTitleStyle: TextStyle = ts(16, 700)
