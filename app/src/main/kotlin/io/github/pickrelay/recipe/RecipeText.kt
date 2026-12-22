package io.github.pickrelay.recipe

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

    private fun isZeroWidth(c: Char): Boolean = c == '\u200B' || c == '\u200C' || c == '\u200D' || c == '\uFEFF'

    private fun isBlank(c: Char): Boolean =
        c in '\u0009'..'\u000D' || c in '\u001C'..'\u0020' || c == '\u00A0' || c == '\u1680' || c in '\u2000'..'\u200A' ||
            c == '\u2028' || c == '\u2029' || c == '\u202F' || c == '\u205F' || c == '\u3000'
}
