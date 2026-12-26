package io.github.pickyrelay.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.ui.theme.Pick

/** What a tinted box means. */
enum class BoxTone {
    /** Just grouped. */
    Grey,
    /** This leaves the phone. */
    Blue,
    /** This stays on the phone. */
    Yellow,
    /** This needs fixing, or cannot be undone. */
    Orange,
}

/**
 * A tinted box with rounded corners. The colour carries a meaning (see [BoxTone]); the text inside must say it too.
 *
 * @param corner 14–18 in the design, depending on the screen
 * @param onClick makes the whole box pressable
 */
@Composable
fun ToneBox(
    tone: BoxTone,
    modifier: Modifier = Modifier,
    corner: Dp = 16.dp,
    padding: PaddingValues = PaddingValues(16.dp),
    gap: Dp = 0.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(corner)
    val color = when (tone) {
        BoxTone.Grey -> Pick.colors.box
        BoxTone.Blue -> Pick.colors.blueBox
        BoxTone.Yellow -> Pick.colors.yellow
        BoxTone.Orange -> Pick.colors.orangeBox
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.pressable(onClick = onClick, shape = shape) else Modifier)
            .background(color, shape)
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(gap),
        content = content,
    )
}

/** A card with a border instead of a tint: border 1 (2 when it is the chosen one), corners 16–18. */
@Composable
fun OutlineCard(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    borderWidth: Dp = if (selected) 2.dp else 1.dp,
    borderColor: Color = if (selected) Pick.colors.ink else Pick.colors.cardLine,
    corner: Dp = 18.dp,
    padding: PaddingValues = PaddingValues(16.dp),
    gap: Dp = 0.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(corner)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.pressable(onClick = onClick, shape = shape) else Modifier)
            .border(borderWidth, borderColor, shape)
            // The border takes room, as it does in the design: the padding starts inside it.
            .padding(borderWidth)
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(gap),
        content = content,
    )
}

/**
 * A dashed outline: "not yet". Dashes twice as long as the line is thick with gaps as wide as the line,
 * stretched a little so that a whole number of them goes round.
 */
fun Modifier.dashedBorder(color: Color, corner: Dp, width: Dp = 2.dp, dash: Dp = 4.dp, gap: Dp = 2.dp): Modifier = drawBehind {
    val stroke = width.toPx()
    val w = size.width - stroke
    val h = size.height - stroke
    if (w <= 0f || h <= 0f) return@drawBehind
    val radius = minOf(corner.toPx(), w / 2, h / 2)
    val around = 2 * (w + h - 4 * radius) + 2 * Math.PI.toFloat() * radius
    val step = dash.toPx() + gap.toPx()
    val fit = around / (step * maxOf(1f, Math.round(around / step).toFloat()))
    drawRoundRect(
        color = color,
        topLeft = androidx.compose.ui.geometry.Offset(stroke / 2, stroke / 2),
        size = androidx.compose.ui.geometry.Size(w, h),
        cornerRadius = CornerRadius(radius),
        style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash.toPx() * fit, gap.toPx() * fit))),
    )
}

/** A thin line across. */
@Composable
fun Divider(modifier: Modifier = Modifier, color: Color = Pick.colors.line) {
    Box(modifier.fillMaxWidth().height(1.dp).background(color))
}

/**
 * "Step 2 of 4" at the end of the top bar: four short bars, the reached ones dark.
 *
 * @param label the same as a sentence — read aloud
 */
@Composable
fun StepBars(step: Int, label: String, modifier: Modifier = Modifier, total: Int = 4) {
    Row(
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = label },
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        repeat(total) { index ->
            Box(
                Modifier
                    .width(28.dp)
                    .height(4.dp)
                    .background(if (index < step) Pick.colors.ink else Pick.colors.stepOff, RoundedCornerShape(2.dp)),
            )
        }
    }
}

/**
 * The bar at the top of a screen: 64 high, the back button at the start and one thing at the end
 * (the steps, or a text action).
 *
 * @param onBack `null` when the screen has no way back
 * @param backLabel "뒤로" — read aloud
 */
@Composable
fun TopBar(
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    backLabel: String = "",
    contentColor: Color = Pick.colors.ink,
    end: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(start = 12.dp, top = 12.dp, end = 24.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) BackButton(backLabel, onBack, color = contentColor) else Box(Modifier.width(48.dp))
        end?.invoke()
    }
}
