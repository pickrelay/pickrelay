package io.github.pickyrelay.recipe

import com.google.re2j.Matcher
import com.google.re2j.Pattern

/**
 * Regexes for recipe rules, run by RE2/J. It never backtracks, so any pattern takes time in proportion to the text
 * length (texts are at most [RecipeText.MAX_LENGTH]).
 *
 * Why not java.util.regex: Android's Matcher copies the text into a string and hands it to native code when it starts
 * (AOSP 8, 12, 14, 15), so a time limit that checks the clock as each character is read works on desktop Java only,
 * never on Android. Lookaround and backreferences are not available; compile rejects such patterns.
 *
 * Only the part of RE2 that contracts/recipe/reading.md §5-1 allows is taken ([RuleSyntax]): the parsers for servers
 * read the same rules with an engine of their own, and a pattern must mean the same everywhere.
 */
object RuleRegex {
    const val MAX_PATTERN = 500
    /**
     * Limit on a pattern's size with its repeats expanded ([cost]). RE2/J 1.9 allows each repeat up to 1000 and a
     * compiled program of up to 500,000 instructions, so a short pattern such as `(a{700}){700}` still compiles, into
     * tens of megabytes. Such patterns are refused here before compiling, so the phone does not run out of memory.
     */
    const val MAX_COST = 2_000

    /** The pattern, ready to read with. Throws an IllegalArgumentException for a pattern recipes may not use. */
    fun compile(regex: String): Pattern {
        require(regex.length <= MAX_PATTERN) { "pattern too long" }
        require(cost(regex) <= MAX_COST) { "pattern too big" }
        RuleSyntax.check(regex)
        return Pattern.compile(regex)
    }

    /**
     * The Matcher if the whole text matches, otherwise null.
     * A text containing U+0085 (NEXT LINE) never matches. RE2/J's `.` matches that character but java.util.regex's
     * `.` does not, so a `.` never reads more here than it would with java.util.regex. This is stricter than
     * java.util.regex, where a negated class such as `[^ ]` does match U+0085: such a text matches no rule here.
     */
    fun matchEntire(pattern: Pattern, text: String): Matcher? =
        if (text.indexOf('\u0085') >= 0) null else pattern.matcher(text).let { if (it.matches()) it else null }

    /**
     * Size of the pattern with its repeats expanded (a generous estimate): a character, a class ([..]) or an escape
     * counts 1, a group counts its contents + 1, `{m,n}` multiplies by the larger number and `{m,}` by m+1.
     * A broken pattern (unbalanced parentheses and so on) is not judged here; [RuleSyntax] rejects it. The parsers
     * for servers count the same way, sign for sign (contracts/recipe/regex-vectors.json holds what each pattern costs).
     */
    internal fun cost(regex: String): Long {
        val stack = ArrayDeque<Long>()
        var sum = 0L
        var last = 0L
        var i = 0
        fun atom(c: Long) { sum = (sum + c).coerceAtMost(LIMIT); last = c }
        while (i < regex.length) {
            when (regex[i]) {
                '\\' -> { atom(1); i += 2; continue }
                '[' -> {
                    i++
                    if (i < regex.length && regex[i] == '^') i++
                    if (i < regex.length && regex[i] == ']') i++
                    while (i < regex.length && regex[i] != ']') i += if (regex[i] == '\\') 2 else 1
                    atom(1)
                }
                '(' -> { stack.addLast(sum); sum = 0; last = 0 }
                ')' -> { val inner = sum + 1; sum = stack.removeLastOrNull() ?: 0; atom(inner) }
                '{' -> {
                    val m = REPEAT.matchAt(regex, i)
                    if (m == null) atom(1) else {
                        val lo = m.groupValues[1].toLongOrNull() ?: LIMIT
                        val n = when { m.groupValues[2].isEmpty() -> lo; m.groupValues[3].isEmpty() -> lo + 1; else -> maxOf(lo, m.groupValues[3].toLongOrNull() ?: LIMIT) }
                        val times = maxOf(1L, n.coerceAtMost(LIMIT))
                        val grown = (last * times).coerceAtMost(LIMIT)
                        sum = (sum - last + grown).coerceAtMost(LIMIT)
                        last = grown
                        i = m.range.last
                    }
                }
                else -> atom(1)
            }
            i++
        }
        while (stack.isNotEmpty()) sum = (sum + stack.removeLast()).coerceAtMost(LIMIT)
        return sum
    }

    private const val LIMIT = 1_000_000L
    private val REPEAT = Regex("""\{([0-9]{1,9})(,([0-9]{0,9}))?\}""")
}
