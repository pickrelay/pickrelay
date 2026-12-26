package io.github.pickyrelay.ui.theme

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material.ripple.createRippleModifierNode
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.pickyrelay.R

/**
 * The colours of the app. The names are the ones the design uses.
 *
 * The promise behind them: blue = leaves the phone, yellow = stays on this phone,
 * orange = needs fixing or cannot be undone. Main buttons are [ink]. Colour never stands alone:
 * there is always a text that says the same.
 */
@Immutable
data class PickColors(
    val isDark: Boolean,
    /** Screen background. */
    val bg: Color,
    /** Text, main buttons, selected segment, ticked box. */
    val ink: Color,
    /** Secondary text. */
    val sub: Color,
    /** Grey boxes, the track of a segmented control. */
    val box: Color,
    /** Dividers, background of a disabled button, border of a card that is not selected. */
    val line: Color,
    /** Border of a card. */
    val cardLine: Color,
    /** Steps not reached yet, grey bars of the first screen, dividers inside grey boxes. */
    val stepOff: Color,
    /** Border of an input, a switch that is off, border of an empty tick box. */
    val fieldLine: Color,
    /** Chart bars of alerts that were not sent. */
    val barOff: Color,
    /** Leaves the phone. */
    val blue: Color,
    val blueBox: Color,
    /** Secondary text inside a blue box. */
    val blueSub: Color,
    /** Lines inside a blue box. */
    val blueLine: Color,
    /** Stays on this phone (box background). */
    val yellow: Color,
    /** Text inside the yellow box. */
    val onYellow: Color,
    val yellowSub: Color,
    /** Dashed yellow outline: "not yet". */
    val yellowDash: Color,
    /** Needs fixing, or cannot be undone. */
    val orange: Color,
    /** Bold text on the light orange box. */
    val orangeDeep: Color,
    val orangeBox: Color,
    val orangeSub: Color,
    val orangeLine: Color,
    /** Text on filled areas: main buttons, the orange header. */
    val onFilled: Color,
    /** The text of "ask to remove" on screen 15. */
    val removeText: Color,
)

val LightPickColors = PickColors(
    isDark = false,
    bg = Color(0xFFFFFFFF),
    ink = Color(0xFF17181A),
    sub = Color(0xFF5C5E63),
    box = Color(0xFFF1F1EE),
    line = Color(0xFFE4E4DF),
    cardLine = Color(0xFFD3D3CC),
    stepOff = Color(0xFFDCDCD6),
    fieldLine = Color(0xFF8B8D92),
    barOff = Color(0xFFB4B5B0),
    blue = Color(0xFF1546D6),
    blueBox = Color(0xFFE6ECFD),
    blueSub = Color(0xFF3D4B78),
    blueLine = Color(0xFFB9C7F3),
    yellow = Color(0xFFFFE58A),
    onYellow = Color(0xFF17181A),
    yellowSub = Color(0xFF4A3F10),
    yellowDash = Color(0xFFA8892A),
    orange = Color(0xFFB8330B),
    orangeDeep = Color(0xFF8F2706),
    orangeBox = Color(0xFFFDE7DF),
    orangeSub = Color(0xFF6B2108),
    orangeLine = Color(0xFFEFC3B3),
    onFilled = Color(0xFFFFFFFF),
    removeText = Color(0xFFA12C09),
)

val DarkPickColors = PickColors(
    isDark = true,
    bg = Color(0xFF141517),
    ink = Color(0xFFF2F2EF),
    sub = Color(0xFFA9ABB0),
    box = Color(0xFF232528),
    line = Color(0xFF2E3034),
    cardLine = Color(0xFF3D4046),
    stepOff = Color(0xFF3D4046),
    fieldLine = Color(0xFF73767C),
    barOff = Color(0xFF73767C),
    blue = Color(0xFF8FABFF),
    blueBox = Color(0xFF1C2747),
    blueSub = Color(0xFFB9C7F3),
    blueLine = Color(0xFF3A4A7A),
    yellow = Color(0xFF3A3212),
    onYellow = Color(0xFFFFE58A),
    yellowSub = Color(0xFFDCCB8A),
    yellowDash = Color(0xFFA8892A),
    orange = Color(0xFFFF9A76),
    orangeDeep = Color(0xFFFF9A76),
    orangeBox = Color(0xFF43231A),
    orangeSub = Color(0xFFF0C4B4),
    orangeLine = Color(0xFF6B3A29),
    onFilled = Color(0xFF141517),
    removeText = Color(0xFFFF9A76),
)

val LocalPickColors = staticCompositionLocalOf { LightPickColors }

/** Short way to the colours: `Pick.colors.blue`. */
object Pick {
    val colors: PickColors
        @Composable
        @ReadOnlyComposable
        get() = LocalPickColors.current
}

/** The one font family of the app (Korean and Latin letters). */
val PlexSansKr = FontFamily(
    Font(R.font.ibm_plex_sans_kr_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_kr_medium, FontWeight.Medium),
    Font(R.font.ibm_plex_sans_kr_semibold, FontWeight.SemiBold),
    Font(R.font.ibm_plex_sans_kr_bold, FontWeight.Bold),
)

private val WordWrap = LineBreak(LineBreak.Strategy.Simple, LineBreak.Strictness.Normal, LineBreak.WordBreak.Phrase)

/** How far the app font reaches above and below the baseline, as a multiple of the font size (from the font file). */
const val FontAscent = 1.085f
const val FontDescent = 0.415f

/**
 * A text style written the way the design writes it.
 *
 * @param size font size. It is used as sp, so it grows with the text size the person chose.
 * @param weight 400, 500, 600 or 700
 * @param line line height as a multiple of the size (1.25 for `line-height: 1.25`). Leave it out when the
 * design gives none: the font's own line height is used, which is 1.5 for this font ([FontAscent] + [FontDescent]).
 * @param tracking letter spacing in em (-0.02 for the large titles)
 */
fun ts(size: Number, weight: Int = 400, line: Number? = null, tracking: Number = 0): TextStyle {
    val fontSize = size.toFloat()
    return TextStyle(
        fontFamily = PlexSansKr,
        fontSize = fontSize.sp,
        fontWeight = FontWeight(weight),
        // In em, so that the lines keep their proportion when Android enlarges big text less than small text.
        lineHeight = if (line == null) TextUnit.Unspecified else line.toFloat().em,
        letterSpacing = if (tracking.toFloat() == 0f) TextUnit.Unspecified else tracking.toFloat().em,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        // Lines break between words, also in Korean (the design never breaks inside a word); a word longer
        // than the line still breaks. Line by line, the way a web page fills lines, titles included: the design
        // asks for lines of even length in one place only (the values of Home). Needs Android 13.
        lineBreak = WordWrap,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        // Letters keep their exact width instead of being rounded to whole pixels. Rounded, the same line is
        // up to 1.5% wider or narrower from one screen density to the next and breaks at another word than
        // the design shows; exact, every phone breaks the lines the same way.
        textMotion = TextMotion.Animated,
    )
}

/** The text styles that many screens share. Anything else: write it with [ts]. */
object Type {
    /** Screen title. */
    val title = ts(28, 700, 1.25, -0.02)
    /** The line under a screen title. */
    val titleSub = ts(15, 400, 1.5)
    /** Label of a section. */
    val section = ts(15, 600)
    /** Running text. */
    val body = ts(16, 400, 1.5)
    /** Small secondary text. */
    val note = ts(14, 400, 1.5)
    /** Label of the main button. */
    val button = ts(17, 600)
    /** Label of a text button. */
    val textButton = ts(16, 600)
    /** Label in a row with a tick box. */
    val rowLabel = ts(16, 500)
    /** The small text at the end of a row. */
    val rowNote = ts(13, 400)
}

/**
 * Colours, press feedback and font of the app.
 *
 * @param dark whether to use the dark colours; by default it follows the phone
 */
@Composable
fun PickTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (dark) DarkPickColors else LightPickColors
    CompositionLocalProvider(
        LocalPickColors provides colors,
        LocalIndication provides remember(colors.ink) { PressRipple(colors.ink) },
        content = content,
    )
}

/**
 * The wave that spreads from the finger when something is pressed. Only the drawing comes from the
 * ripple library; the colour is the ink of the theme, so it shows on every background.
 */
private data class PressRipple(val color: Color) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        createRippleModifierNode(
            interactionSource = interactionSource,
            bounded = true,
            radius = Dp.Unspecified,
            color = ColorProducer { color },
            rippleAlpha = { RippleAlpha(draggedAlpha = 0.16f, focusedAlpha = 0.12f, hoveredAlpha = 0.08f, pressedAlpha = 0.12f) },
        )
}
