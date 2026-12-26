package io.github.pickyrelay.ui.kit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.R
import io.github.pickyrelay.ui.theme.Pick

/**
 * The size a drawing is meant to have. The screen checks read it: a drawing that got less room was squeezed
 * by a neighbour (words before it in a row that were measured first and took the whole width).
 */
val DrawingSize = SemanticsPropertyKey<DpSize>("DrawingSize")

/** Gives a drawing its size and tells the screen checks what that size is. */
internal fun Modifier.drawing(width: Dp, height: Dp = width): Modifier =
    size(width, height).semantics { this[DrawingSize] = DpSize(width, height) }

/**
 * A line drawing given as SVG path data, the way the design files give it.
 *
 * @param path the `d` of the path
 * @param viewWidth width of the drawing's own coordinates
 * @param viewHeight height of the drawing's own coordinates
 * @param stroke line width in the drawing's own coordinates
 * @param width shown width; multiply it by [iconGrowth] so that it grows with the text size the way the design's drawings do
 * @param mirrorInRtl flip it where text runs from right to left (arrows that point "forward" or "back")
 */
@Composable
fun StrokeIcon(
    path: String,
    viewWidth: Float,
    viewHeight: Float,
    stroke: Float,
    width: Dp,
    height: Dp,
    color: Color,
    modifier: Modifier = Modifier,
    mirrorInRtl: Boolean = false,
    cap: StrokeCap = StrokeCap.Round,
    join: StrokeJoin = StrokeJoin.Round,
) {
    val parsed = remember(path) { PathParser().parsePathString(path).toPath() }
    val flip = mirrorInRtl && LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier.drawing(width, height)) {
        scale(scaleX = (if (flip) -1f else 1f) * size.width / viewWidth, scaleY = size.height / viewHeight, pivot = if (flip) Offset(size.width / 2, 0f) else Offset.Zero) {
            drawPath(parsed, color, style = Stroke(width = stroke, cap = cap, join = join))
        }
    }
}

/** The arrow of the back button: 12 × 20. */
@Composable
fun BackChevron(modifier: Modifier = Modifier, color: Color = Pick.colors.ink) {
    // The bar at the top keeps its size at every text size, and the arrow with it (screens 32 and 49).
    StrokeIcon("M10 2L2 10l8 8", 12f, 20f, 2f, 12.dp, 20.dp, color, modifier, mirrorInRtl = true)
}

/** The arrow at the end of a row that opens another screen: 10 × 16. */
@Composable
fun ForwardChevron(
    modifier: Modifier = Modifier,
    color: Color = Pick.colors.sub,
    width: Dp = 10.dp * iconGrowth,
    height: Dp = 16.dp * iconGrowth,
) {
    StrokeIcon("M2 2l6 6-6 6", 10f, 16f, 1.8f, width, height, color, modifier, mirrorInRtl = true)
}

/** The arrow of something that opens in place: 12 × 12. It points up while [open]. */
@Composable
fun DownChevron(modifier: Modifier = Modifier, open: Boolean = false, color: Color = Pick.colors.ink) {
    val size = 12.dp * iconGrowth
    StrokeIcon("M2 4l4 4 4-4", 12f, 12f, 1.8f, size, size, color, modifier.rotate(if (open) 180f else 0f))
}

/** The tick inside a tick box: 14 × 14. */
@Composable
fun CheckMark(color: Color, modifier: Modifier = Modifier, size: Dp = 14.dp.growsTo(20.dp)) {
    StrokeIcon("M2.5 7.5l3 3 6-7", 14f, 14f, 2.2f, size, size, color, modifier)
}

/** "Opens outside the app": 14 × 14. */
@Composable
fun ExternalLinkIcon(modifier: Modifier = Modifier, color: Color = Pick.colors.sub) {
    val size = 14.dp * iconGrowth
    StrokeIcon("M3 11L11 3M5 3h6v6", 14f, 14f, 1.8f, size, size, color, modifier, mirrorInRtl = true)
}

/** The magnifying glass of a search field: 18 × 18. */
@Composable
fun SearchIcon(modifier: Modifier = Modifier, color: Color = Pick.colors.sub) {
    Canvas(modifier.drawing(18.dp.growsTo(26.dp))) {
        scale(size.width / 18f, size.height / 18f, pivot = Offset.Zero) {
            drawCircle(color, radius = 5.5f, center = Offset(7.5f, 7.5f), style = Stroke(1.8f))
            drawLine(color, Offset(12f, 12f), Offset(16.5f, 16.5f), strokeWidth = 1.8f, cap = StrokeCap.Round)
        }
    }
}

/** The lock next to "this stays on your phone" lines: 18 × 20. */
@Composable
fun LockIcon(modifier: Modifier = Modifier, color: Color = Pick.colors.sub) {
    val shackle = remember { PathParser().parsePathString("M5 8.5V6a4 4 0 018 0v2.5").toPath() }
    Canvas(modifier.drawing(18.dp * iconGrowth, 20.dp * iconGrowth)) {
        scale(size.width / 18f, size.height / 20f, pivot = Offset.Zero) {
            drawRoundRect(color, topLeft = Offset(2f, 8.5f), size = Size(14f, 10f), cornerRadius = CornerRadius(2.5f), style = Stroke(1.8f))
            drawPath(shackle, color, style = Stroke(1.8f, cap = StrokeCap.Round))
        }
    }
}

/** The gear that opens the settings: drawn 26 inside a touch area of 48. */
@Composable
fun GearIcon(modifier: Modifier = Modifier, color: Color = Pick.colors.ink, size: Dp = 26.dp.growsTo(34.dp)) {
    Canvas(modifier.drawing(size)) {
        scale(this.size.width / 24f, this.size.height / 24f, pivot = Offset.Zero) {
            drawCircle(color, radius = 5.6f, center = Offset(12f, 12f), style = Stroke(2.4f))
            drawCircle(
                color,
                radius = 8.3f,
                center = Offset(12f, 12f),
                style = Stroke(3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.26f, 3.26f))),
            )
        }
    }
}

/**
 * The app icon as the screens show it (the brand's `icon.svg`), with the corners the design gives:
 * 10 at size 36, 12 at 44, 17 at 64.
 */
@Composable
fun BrandIcon(size: Dp, modifier: Modifier = Modifier) {
    val corner = when {
        size <= 36.dp -> 10.dp
        size <= 44.dp -> 12.dp
        else -> size * (17f / 64f)
    }
    Image(
        painter = painterResource(R.drawable.brand_icon),
        contentDescription = null,
        modifier = modifier.drawing(size).clip(RoundedCornerShape(corner)),
    )
}
