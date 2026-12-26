package io.github.pickyrelay.ui.kit

import android.icu.text.NumberFormat
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.isUnspecified
import io.github.pickyrelay.ui.theme.FontAscent
import io.github.pickyrelay.ui.theme.FontDescent
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Text. Use this instead of BasicText so that every text has the app font and a colour of the theme.
 * Text is never cut by default: it wraps and takes the room it needs.
 *
 * @param largestLine the line height on the design's screens for the largest text, for a text that has one of
 * its own there (the names in a list: 1.35). Leave it out for every other text; see [forTextSize].
 */
@Composable
fun Txt(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = Type.body,
    color: Color = Pick.colors.ink,
    align: TextAlign = TextAlign.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    largestLine: Float? = null,
) {
    val shown = remember(text) { keepWords(text) }
    val sized = style.forTextSize(largestLine)
    BasicText(
        text = shown,
        // What is read aloud and what a test finds is the text as it was written.
        modifier = modifier.exactLines(sized).then(if (shown === text) Modifier else Modifier.semantics { this.text = AnnotatedString(text) }),
        style = sized.merge(TextStyle(color = color, textAlign = align)),
        maxLines = maxLines,
        overflow = overflow,
    )
}

/** Text with parts in another weight or colour. Make it with [rich]. */
@Composable
fun Txt(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    style: TextStyle = Type.body,
    color: Color = Pick.colors.ink,
    align: TextAlign = TextAlign.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    largestLine: Float? = null,
) {
    val shown = remember(text) { keepWords(text) }
    val sized = style.forTextSize(largestLine)
    BasicText(
        text = shown,
        modifier = modifier.exactLines(sized).then(if (shown === text) Modifier else Modifier.semantics { this.text = text }),
        style = sized.merge(TextStyle(color = color, textAlign = align)),
        maxLines = maxLines,
        overflow = overflow,
    )
}

/** The widest line height the design uses on its screens for the largest text, where the other screens have 1.5. */
private const val LargestTextLine = 1.4f

/**
 * Large text gets closer lines, the way the design draws it (screens 31, 32, 49): lines of 1.5 at normal text
 * size are 1.4 at 200%, and evenly in between. Lines that are closer already (a title's 1.25) stay as they are,
 * and so does a text without a line height of its own (a button's label).
 *
 * With [largestLine] the text goes evenly from its lines at normal size (the font's own 1.5 when the style
 * names none) to exactly that line height at 200%. This is the only place that changes lines for the text
 * size, so that no text is brought closer twice.
 */
@Composable
@ReadOnlyComposable
internal fun TextStyle.forTextSize(largestLine: Float? = null): TextStyle {
    if (largestLine != null) {
        val grown = textGrowth
        if (grown == 0f) return this
        val normal = if (lineHeight.isEm) lineHeight.value else FontAscent + FontDescent
        return copy(lineHeight = (normal - (normal - largestLine) * grown).em)
    }
    if (!lineHeight.isEm) return this
    val line = lineAtTextSize(lineHeight.value)
    return if (line == lineHeight.value) this else copy(lineHeight = line.em)
}

/**
 * The line height a text really gets when the design says [line], as a multiple of its size (see
 * [forTextSize]). For something that must line up with the first line of a text, such as the dot of a list.
 */
@Composable
@ReadOnlyComposable
fun lineAtTextSize(line: Float): Float =
    if (line <= LargestTextLine) line else line - (line - LargestTextLine) * textGrowth

private const val WordJoiner = '\u2060'

private fun Char.isHangul(): Boolean = this in '\uAC00'..'\uD7A3' || this in '\u1100'..'\u11FF' || this in '\u3130'..'\u318F'

/** True when a line may not break between [a] and [b]: inside a Korean word, numbers and Latin letters attached to it included. */
private fun joined(a: Char, b: Char): Boolean {
    if (a.isWhitespace() || b.isWhitespace()) return false
    if (!a.isHangul() && !b.isHangul()) return false
    // A break stays possible after a hyphen or a slash, as in other languages.
    if (a == '-' || a == '/') return false
    return true
}

/**
 * Keeps Korean words whole. Android may break a line between any two Korean letters; the design breaks only
 * between words. An invisible "word joiner" between the letters of a word tells Android not to break there.
 * A word longer than the line is still broken.
 */
internal fun keepWords(text: String): String {
    if (text.none { it.isHangul() }) return text
    val out = StringBuilder(text.length * 2)
    for (i in text.indices) {
        out.append(text[i])
        if (i + 1 < text.length && joined(text[i], text[i + 1])) out.append(WordJoiner)
    }
    return out.toString()
}

/** [keepWords] for a text with styled parts: the parts stay on the same letters. */
internal fun keepWords(text: AnnotatedString): AnnotatedString {
    val raw = text.text
    if (raw.none { it.isHangul() }) return text
    val moved = IntArray(raw.length + 1)
    val out = StringBuilder(raw.length * 2)
    for (i in raw.indices) {
        moved[i] = out.length
        out.append(raw[i])
        if (i + 1 < raw.length && joined(raw[i], raw[i + 1])) out.append(WordJoiner)
    }
    moved[raw.length] = out.length
    return buildAnnotatedString {
        append(out.toString())
        text.spanStyles.forEach { addStyle(it.item, moved[it.start], moved[it.end]) }
    }
}

/**
 * Makes a text exactly as tall as its lines. Android keeps room for the whole height of the font above the
 * first line and under the last one, even when the style asks for tighter lines (a title with lines of 1.25).
 * The design counts every line the same, the way a web page does, so that spare room is taken off here.
 * Nothing is cut: the letters may reach a little outside the box, as they do in the design.
 */
private fun Modifier.exactLines(style: TextStyle): Modifier {
    val lineHeight = style.lineHeight
    if (lineHeight.isUnspecified || style.fontSize.isUnspecified) return this
    return layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val font = style.fontSize.toPx()
        val line = if (lineHeight.isEm) lineHeight.value * font else lineHeight.toPx()
        // Half of what the font's own height is taller than the line.
        val spare = ((FontAscent + FontDescent) * font - line) / 2f
        val first = placeable[FirstBaseline]
        val last = placeable[LastBaseline]
        if (spare <= 0f || first == AlignmentLine.Unspecified || last == AlignmentLine.Unspecified) {
            return@layout layout(placeable.width, placeable.height) { placeable.place(0, 0) }
        }
        // Measured, not assumed: an Android version that already made the lines tight leaves nothing to take off.
        val top = (first - (FontAscent * font - spare)).roundToInt().coerceAtLeast(0)
        val bottom = ((placeable.height - last) - (FontDescent * font - spare)).roundToInt().coerceAtLeast(0)
        val height = constraints.constrainHeight(placeable.height - top - bottom)
        layout(placeable.width, height, mapOf(FirstBaseline to first - top, LastBaseline to last - top)) {
            placeable.place(0, -top)
        }
    }
}

/** The language the app is showing right now. */
val currentLocale: Locale
    @Composable
    @ReadOnlyComposable
    get() = LocalConfiguration.current.locales[0]

/**
 * A screen text with its `{name}` places filled in: `t(R.string.common_step, "n" to 2)`.
 * Whole numbers are written the way the language writes them (73,000).
 */
@Composable
@ReadOnlyComposable
fun t(@StringRes id: Int, vararg values: Pair<String, Any?>): String {
    val template = LocalResources.current.getString(id)
    return if (values.isEmpty()) template else fill(template, currentLocale, *values)
}

/**
 * A screen text that differs for one and many: `count(R.plurals.common_apps, 2)`.
 * `{n}` is filled with [n]; other places with [values].
 */
@Composable
@ReadOnlyComposable
fun count(@PluralsRes id: Int, n: Int, vararg values: Pair<String, Any?>): String {
    val template = LocalResources.current.getQuantityString(id, n)
    return fill(template, currentLocale, "n" to n, *values)
}

/**
 * A screen text whose `**marked**` parts are shown with [strong]:
 * `rich(R.string.home_today, "all" to 48, "sent" to 6)`.
 */
@Composable
@ReadOnlyComposable
fun rich(
    @StringRes id: Int,
    vararg values: Pair<String, Any?>,
    strong: SpanStyle = SpanStyle(fontWeight = FontWeight.Bold),
): AnnotatedString = marked(t(id, *values), strong)

/** Like [rich], for a text that differs for one and many. */
@Composable
@ReadOnlyComposable
fun richCount(
    @PluralsRes id: Int,
    n: Int,
    vararg values: Pair<String, Any?>,
    strong: SpanStyle = SpanStyle(fontWeight = FontWeight.Bold),
): AnnotatedString = marked(count(id, n, *values), strong)

/** Fills the `{name}` places of [template]. Places without a value stay as they are. */
fun fill(template: String, locale: Locale, vararg values: Pair<String, Any?>): String {
    if (values.isEmpty() || !template.contains('{')) return template
    var result = template
    for ((name, value) in values) {
        val text = when (value) {
            null -> ""
            is Int, is Long -> NumberFormat.getIntegerInstance(locale).format((value as Number).toLong())
            else -> value.toString()
        }
        result = result.replace("{$name}", text)
    }
    return result
}

/** Turns `**marked**` parts into spans with [strong] and removes the marks. */
fun marked(text: String, strong: SpanStyle = SpanStyle(fontWeight = FontWeight.Bold)): AnnotatedString {
    if (!text.contains("**")) return AnnotatedString(text)
    return buildAnnotatedString {
        var rest = text
        while (true) {
            val open = rest.indexOf("**")
            val close = if (open < 0) -1 else rest.indexOf("**", open + 2)
            if (open < 0 || close < 0) {
                append(rest)
                break
            }
            append(rest.substring(0, open))
            withStyle(strong) { append(rest.substring(open + 2, close)) }
            rest = rest.substring(close + 2)
        }
    }
}
