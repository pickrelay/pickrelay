package io.github.pickyrelay.shots

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutInfo
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.text.TextLayoutResult
import io.github.pickyrelay.ui.kit.DrawingSize

/**
 * Texts the design lets reach outside their box on purpose:
 * the link under an app in the list of saved notifications ends right above the dividing line (screen 8),
 * so it is drawn into the room the row keeps free there.
 */
private val IntendedReach = listOf("맞는 레시피가 있어요", "Recipe available")

/** The invisible letter the app puts between the letters of a Korean word so that a line does not break there. */
private const val Joiner = '\u2060'

/** The height of a line of the app's font when nothing is set, in font sizes. */
private const val NaturalLine = 1.5f

/** `**` left over from a text that was meant to be bold. A masked account number (****) is not that. */
private val Unfilled = Regex("""(?<!\*)\*\*(?!\*)""")

/** Every node of what is on the screen: [merged] the way a screen reader meets them, or each piece by itself. */
internal fun SemanticsNodeInteractionsProvider.everyNode(merged: Boolean): List<SemanticsNode> =
    onAllNodes(SemanticsMatcher("anything") { true }, useUnmergedTree = !merged).fetchSemanticsNodes()

/** Everything on the screen that can be pressed. */
internal fun SemanticsNodeInteractionsProvider.pressable(): List<SemanticsNode> =
    everyNode(merged = false).filter { SemanticsActions.OnClick in it.config && it.size.width > 0 && it.size.height > 0 }

/**
 * Looks at the screen the way a careful person would and says what is wrong with it:
 *
 * - a text that is cut off, shortened with "…", or sticks out of the box it sits in;
 * - something standing in a field that is longer than the field and so cut at its edge;
 * - two texts that lie on top of each other;
 * - a text that was not filled in ("{name}" left over);
 * - a drawing (an arrow, a mark) that got less room than its size and so is drawn flat;
 * - something to press that is less than 48dp wide or high, or has no words to read aloud.
 *
 * @param density pixels per dp of the screen
 */
internal fun SemanticsNodeInteractionsProvider.problems(density: Float): List<String> {
    val found = mutableListOf<String>()
    val nodes = everyNode(merged = false)

    // What a layout decided not to place (a time on the chart that has no room) is not on the screen.
    val texts = nodes.filter { SemanticsProperties.Text in it.config && it.size.width > 0 && it.size.height > 0 && it.layoutInfo.isPlaced }
    val reaches = HashMap<Int, Float>()
    val screen = nodes.maxOfOrNull { it.boundsInRoot.right } ?: 0f
    for (node in texts) {
        val words = wordsOf(node)
        if ('{' in words || '}' in words || Unfilled.containsMatchIn(words)) found += "not filled in | $words"

        val layouts = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        val layout = layouts.firstOrNull()
        if (layout != null) {
            // A text reports the width it was given, not the width it uses, so the lines are measured themselves.
            val widest = (0 until layout.lineCount).maxOfOrNull { layout.getLineRight(it) - layout.getLineLeft(it) } ?: 0f
            if (layout.didOverflowHeight || widest > layout.size.width + 1f) found += "cut off | $words"
            if ((0 until layout.lineCount).any { layout.isLineEllipsized(it) }) found += "shortened with … | $words"
            brokenWord(layout)?.let { found += "a word is broken in the middle (“$it”) | $words" }
            // Four or more lines in a column that holds fewer than ten letters of the text's own size, while
            // the screen is clearly wider: the column is squeezed by a neighbour that could go under it.
            val letter = with(layout.layoutInput.density) { layout.layoutInput.style.fontSize.toPx() }
            if (layout.lineCount >= 4 && node.size.width < letter * 10 && node.size.width < screen * 0.75f && besideSomething(node, density)) {
                found += "squeezed into ${layout.lineCount} lines in a column of ${(node.size.width / density).toInt()}dp | $words"
            }
        }

        // Lines closer together than the font's own height let the letters reach that much outside their box:
        // that is how the design draws them, and nothing is cut by it.
        val reach = layout?.let {
            with(it.layoutInput.density) {
                val style = it.layoutInput.style
                val font = style.fontSize.toPx()
                val line = when {
                    style.lineHeight.isEm -> style.lineHeight.value * font
                    style.lineHeight.isSp -> style.lineHeight.toPx()
                    else -> NaturalLine * font
                }
                ((NaturalLine * font - line) / 2f).coerceAtLeast(0f)
            }
        } ?: 0f
        reaches[node.id] = reach
        val box = Rect(node.positionInRoot.x, node.positionInRoot.y, node.positionInRoot.x + node.size.width, node.positionInRoot.y + node.size.height)
        if (IntendedReach.none { words.startsWith(it) }) {
            sticksOut(node.layoutInfo, box, reach, density)?.let { found += "$it | $words" }
        }
    }

    // What stands in a field of one line is cut at the field's edge when it is longer than the field.
    // (A field keeps 16dp between its border and the words at each side.)
    for (node in nodes.filter { SemanticsProperties.EditableText in it.config && it.size.width > 0 && it.layoutInfo.isPlaced }) {
        val typed = node.config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()
        if (typed.isEmpty()) continue
        val layouts = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        val layout = layouts.firstOrNull() ?: continue
        val widest = (0 until layout.lineCount).maxOfOrNull { layout.getLineRight(it) - layout.getLineLeft(it) } ?: 0f
        if (widest > node.size.width - 32 * density + 1f) found += "cut by the edge of its field | ${typed.take(60)}"
    }

    // Only what is on the screen now: what was scrolled away is cut by the edge of the list, not by a neighbour.
    // The room that tight lines leave above and below the letters is not the letters themselves.
    val visible = texts
        .map { it to it.boundsInRoot }
        .filter { it.second.width > 0 && it.second.height > 0 }
        .map { (node, bounds) ->
            val reach = reaches[node.id] ?: 0f
            node to if (bounds.height > 2 * reach) Rect(bounds.left, bounds.top + reach, bounds.right, bounds.bottom - reach) else bounds
        }
    for (i in visible.indices) {
        for (j in i + 1 until visible.size) {
            val shared = visible[i].second.intersect(visible[j].second)
            if (shared.width > 1.5f * density && shared.height > 1.5f * density) {
                found += "on top of each other | ${wordsOf(visible[i].first)} ↔ ${wordsOf(visible[j].first)}"
            }
        }
    }

    // A drawing says how large it is meant to be. Less than that: something before it in the row took the room.
    for (node in nodes.filter { DrawingSize in it.config && it.layoutInfo.isPlaced }) {
        val meant = node.config[DrawingSize]
        if (node.size.width < meant.width.value * density - 1f || node.size.height < meant.height.value * density - 1f) {
            found += "a drawing is squeezed to ${"%.1f".format(node.size.width / density)}×${"%.1f".format(node.size.height / density)}dp " +
                "of ${"%.1f".format(meant.width.value)}×${"%.1f".format(meant.height.value)}dp | " +
                "at ${(node.positionInRoot.x / density).toInt()},${(node.positionInRoot.y / density).toInt()}"
        }
    }

    val least = 48 * density - 1
    for (node in nodes.filter { SemanticsActions.OnClick in it.config && it.size.width > 0 && it.size.height > 0 }) {
        if (node.size.width < least || node.size.height < least) {
            found += "pressed in less than 48dp (${(node.size.width / density).toInt()}×${(node.size.height / density).toInt()}) | ${wordsOf(node)}"
        }
    }
    for (node in everyNode(merged = true).filter { SemanticsActions.OnClick in it.config && it.size.width > 0 && it.size.height > 0 }) {
        if (wordsOf(node).isBlank()) {
            found += "nothing to read aloud | at ${(node.positionInRoot.x / density).toInt()},${(node.positionInRoot.y / density).toInt()}"
        }
    }
    return found
}

/**
 * Whether [box] reaches outside one of the boxes it sits in, by more than [reach] above or below.
 * A list that scrolls ends the search: what is in it may be larger than the list.
 */
private fun sticksOut(from: LayoutInfo, box: Rect, reach: Float, density: Float): String? {
    val slack = 1.5f
    var parent = from.parentInfo
    while (parent != null) {
        if (parent.getModifierInfo().any { it.modifier.javaClass.name.contains("Scroll") }) return null
        val place = parent.coordinates
        if (place.isAttached) {
            val at = place.positionInRoot()
            val over = maxOf(at.x - box.left, box.right - (at.x + place.size.width))
            if (over > slack) return "wider than its box by ${(over / density).toInt()}dp"
            val above = maxOf(at.y - box.top, box.bottom - (at.y + place.size.height))
            if (above > slack + reach) return "taller than its box by ${(above / density).toInt()}dp"
        }
        parent = parent.parentInfo
    }
    return null
}

/**
 * Whether a text shares its line with something that could go under it: the box it sits in is wider than
 * the text by more than the number or the dot of a list (which stays where it is) takes.
 */
private fun besideSomething(node: SemanticsNode, density: Float): Boolean {
    var parent = node.layoutInfo.parentInfo
    while (parent != null) {
        val spare = parent.width - node.size.width
        if (spare > 0) return spare > 56 * density
        parent = parent.parentInfo
    }
    return false
}

/**
 * The word that a line break cuts in two, if there is one: a break with a letter or a digit right before
 * and right after it. Addresses and codes (anything with a dot, a slash or an at sign in it) may break
 * anywhere, as the design lets them, and so may a word that is longer than a whole line of the screen.
 */
private fun brokenWord(layout: TextLayoutResult): String? {
    val text = layout.layoutInput.text.text
    for (line in 0 until layout.lineCount - 1) {
        val end = layout.getLineEnd(line)
        if (end <= 0 || end >= text.length) continue
        // The invisible joiners that keep Korean words whole are not letters themselves.
        val before = text.substring(0, end).lastOrNull { it != Joiner } ?: continue
        val after = text.substring(end).firstOrNull { it != Joiner } ?: continue
        if (!before.isLetterOrDigit() || !after.isLetterOrDigit()) continue
        var from = end
        while (from > 0 && !text[from - 1].isWhitespace()) from--
        var to = end
        while (to < text.length && !text[to].isWhitespace()) to++
        val word = text.substring(from, to).filter { it != Joiner }
        if (word.any { it == '.' || it == '/' || it == '@' || it == ':' || it == '_' }) continue
        return word
    }
    return null
}

/** The words of a node, or of what is inside it. An empty field is read aloud by its label. */
internal fun wordsOf(node: SemanticsNode): String {
    val own = node.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }
        ?: node.config.getOrNull(SemanticsProperties.EditableText)?.text?.ifBlank { null }
        ?: node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")
    if (!own.isNullOrBlank()) return own.take(60)
    return node.children.joinToString(" ") { wordsOf(it) }.trim().take(60)
}
