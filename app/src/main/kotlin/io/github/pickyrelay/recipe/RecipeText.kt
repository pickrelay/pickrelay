package io.github.pickyrelay.recipe

/**
 * Making a text one line before a rule or a filter looks at it (contracts/recipe/reading.md §2). Banks break lines
 * and pad with blanks differently, so every run of blank characters becomes one space.
 */
object RecipeText {
    /** A text longer than this after [flatten] gets no details. Counted in UTF-16 units. */
    const val MAX_LENGTH = 1000

    /**
     * [raw] with its zero-width characters taken out, every run of blank characters made one space, and no blank at
     * either end. Which characters are blank is written out here, so that every engine agrees: a language's own idea
     * of "whitespace" is not used. Nothing else is touched, not even tags such as `[Web발신]`.
     */
    fun flatten(raw: String): String {
        val out = StringBuilder(raw.length)
        var pending = false
        for (c in raw) {
            when {
                isZeroWidth(c) -> Unit
                isBlank(c) -> pending = out.isNotEmpty()
                else -> {
                    if (pending) out.append(' ')
                    pending = false
                    out.append(c)
                }
            }
        }
        return out.toString()
    }

    /**
     * [text] with every half of a UTF-16 pair that has no other half made a `?` (contracts/recipe/reading.md §1).
     * That is how such a text leaves the phone: written as UTF-8, a half without its pair becomes `?`. Reading it
     * the same way here keeps what the app reads and what a server reads from the event the same.
     */
    fun wellFormed(text: String): String {
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c.isHighSurrogate() && i + 1 < text.length && text[i + 1].isLowSurrogate()) i += 2 else if (c.isSurrogate()) break else i++
        }
        if (i == text.length) return text
        val out = StringBuilder(text.length).append(text, 0, i)
        while (i < text.length) {
            val c = text[i]
            if (c.isHighSurrogate() && i + 1 < text.length && text[i + 1].isLowSurrogate()) {
                out.append(c).append(text[i + 1])
                i += 2
            } else {
                out.append(if (c.isSurrogate()) '?' else c)
                i++
            }
        }
        return out.toString()
    }

    /** [text] without the blank characters at its ends: the same list as [flatten], not the language's own. */
    fun trimBlank(text: String): String {
        var start = 0
        var end = text.length
        while (start < end && isBlank(text[start])) start++
        while (end > start && isBlank(text[end - 1])) end--
        return text.substring(start, end)
    }

    /** Whether [text] is empty or holds blank characters only. */
    fun isAllBlank(text: String): Boolean = text.all(::isBlank)

    private fun isZeroWidth(c: Char): Boolean = c == '\u200B' || c == '\u200C' || c == '\u200D' || c == '\uFEFF'

    private fun isBlank(c: Char): Boolean =
        c in '\u0009'..'\u000D' || c in '\u001C'..'\u0020' || c == '\u00A0' || c == '\u1680' || c in '\u2000'..'\u200A' ||
            c == '\u2028' || c == '\u2029' || c == '\u202F' || c == '\u205F' || c == '\u3000'
}
