package io.github.pickyrelay.recipe

/**
 * The part of RE2 a recipe rule may use (contracts/recipe/reading.md §5-1). The parsers for servers (parsers/) run
 * rules with a small engine of their own that knows this part only, so the app refuses everything else too: a
 * pattern never means one thing on the phone and another on a server. Nothing is matched here; RE2/J does that.
 *
 * In short: literals, `.`, `^`, `$`, groups `(…)` and `(?:…)`, `|`, the repeats `*` `+` `?` `{n}` `{n,}` `{n,m}` and
 * their lazy forms, classes `[…]` `[^…]`, and after a backslash only d D s S w W or an ASCII sign.
 */
internal object RuleSyntax {
    /** The biggest number a repeat such as {3,40} may hold. */
    const val MAX_REPEAT = 1000

    /** Groups inside groups, at most this deep. */
    const val MAX_DEPTH = 50

    /** The signs a backslash may stand in front of, to mean the sign itself. */
    private const val SIGNS = "!\"#$%&'()*+,-./:;<=>?@[\\]^_`{|}~"

    /** Throws an IllegalArgumentException when [regex] uses anything outside the allowed part. */
    fun check(regex: String) = Reader(regex).read()

    /** What one piece of a pattern can do, as far as repeating it is concerned. */
    private enum class Piece { TAKES, MAY_BE_EMPTY, ANCHOR }

    private class Reader(regex: String) {
        // By character, not by UTF-16 unit: an emoji in a pattern is one character.
        private val cps: IntArray = regex.codePoints().toArray()
        private var i = 0
        private var depth = 0

        private fun fail(why: String): Nothing = throw IllegalArgumentException("$why (at character ${i + 1})")

        private fun peek(): Int = if (i < cps.size) cps[i] else -1

        private fun after(): Int = if (i + 1 < cps.size) cps[i + 1] else -1

        fun read() {
            alternatives()
            if (i < cps.size) fail("a ) without its (")
        }

        /** Returns whether what was read can fit without taking a single character. */
        private fun alternatives(): Boolean {
            var empty = sequence()
            while (peek() == '|'.code) {
                i++
                if (sequence()) empty = true
            }
            return empty
        }

        private fun sequence(): Boolean {
            var empty = true
            while (true) {
                val c = peek()
                if (c == -1 || c == '|'.code || c == ')'.code) break
                if (!piece()) empty = false
            }
            return empty
        }

        private fun piece(): Boolean {
            val x = single()
            val low: Int
            val high: Int // -1: as often as it likes
            when (peek()) {
                '*'.code -> { i++; low = 0; high = -1 }
                '+'.code -> { i++; low = 1; high = -1 }
                '?'.code -> { i++; low = 0; high = 1 }
                '{'.code -> {
                    i++
                    low = count()
                    var most = low
                    if (peek() == ','.code) {
                        i++
                        most = if (peek() == '}'.code) -1 else count()
                    }
                    if (peek() != '}'.code) fail("a repeat is written {n}, {n,} or {n,m}")
                    i++
                    if (most != -1 && most < low) fail("{n,m} needs m to be n or more")
                    // A piece that is never taken: engines disagree on whether a group inside it took part.
                    if (most == 0) fail("a repeat allows its piece at least once")
                    high = most
                }
                else -> return x != Piece.TAKES
            }
            if (peek() == '?'.code) i++
            when (peek()) {
                '*'.code, '+'.code, '?'.code, '{'.code -> fail("a repeat cannot follow a repeat")
            }
            if (x == Piece.ANCHOR) fail("^ and $ cannot be repeated")
            // Engines disagree on what a repeated empty piece took, so such a pattern is not allowed at all.
            if ((high == -1 || high > 1) && x != Piece.TAKES) fail("what is repeated must take at least one character")
            return low == 0 || x != Piece.TAKES
        }

        private fun count(): Int {
            val start = i
            while (peek() in '0'.code..'9'.code) i++
            val digits = i - start
            if (digits == 0 || digits > 4 || (digits > 1 && cps[start] == '0'.code)) {
                fail("a repeat count is a number from 0 to $MAX_REPEAT, without zeros in front")
            }
            var n = 0
            for (k in start until i) n = n * 10 + (cps[k] - '0'.code)
            if (n > MAX_REPEAT) fail("a repeat count is a number from 0 to $MAX_REPEAT")
            return n
        }

        private fun single(): Piece {
            when (peek()) {
                '('.code -> {
                    i++
                    if (peek() == '?'.code) {
                        if (after() != ':'.code) fail("groups are written (…) or (?:…) only")
                        i += 2
                    }
                    depth++
                    if (depth > MAX_DEPTH) fail("groups are nested too deep")
                    val empty = alternatives()
                    depth--
                    if (peek() != ')'.code) fail("a group is not closed")
                    i++
                    return if (empty) Piece.MAY_BE_EMPTY else Piece.TAKES
                }
                '['.code -> { set(); return Piece.TAKES }
                '^'.code, '$'.code -> { i++; return Piece.ANCHOR }
                '\\'.code -> { escape(); return Piece.TAKES }
                '*'.code, '+'.code, '?'.code, '{'.code -> fail("a repeat has nothing in front of it")
                '}'.code, ']'.code -> fail("} and ] are written \\} and \\] when they are meant as themselves")
                else -> { i++; return Piece.TAKES }
            }
        }

        /** What follows a backslash: the sign it stands for, or -1 for one of \d \D \s \S \w \W. */
        private fun escape(): Int {
            i++
            val c = peek()
            if (c == -1) fail("a backslash at the end")
            i++
            when (c) {
                'd'.code, 'D'.code, 's'.code, 'S'.code, 'w'.code, 'W'.code -> return -1
            }
            if (c > 0x7f || SIGNS.indexOf(c.toChar()) < 0) fail("after a backslash only d D s S w W or a sign")
            return c
        }

        private fun set() {
            i++
            if (peek() == '^'.code) i++
            var first = true
            var any = false
            while (true) {
                val c = peek()
                if (c == -1) fail("a class is not closed")
                if (c == ']'.code) {
                    i++
                    break
                }
                if (c == '['.code) fail("[ inside a class is written \\[")
                val low: Int
                if (c == '\\'.code) {
                    val sign = escape()
                    if (sign == -1) {
                        any = true
                        first = false
                        continue
                    }
                    low = sign
                } else {
                    if (c == '-'.code && !first && after() != ']'.code) fail("- inside a class is first, last, or written \\-")
                    i++
                    low = c
                }
                first = false
                if (peek() == '-'.code && i + 1 < cps.size && cps[i + 1] != ']'.code) {
                    i++
                    val high: Int
                    when (val d = peek()) {
                        '\\'.code -> {
                            high = escape()
                            if (high == -1) fail("a range cannot end with \\d, \\s or \\w")
                        }
                        '['.code -> fail("[ inside a class is written \\[")
                        else -> { i++; high = d }
                    }
                    if (high < low) fail("a range runs backwards")
                }
                any = true
            }
            if (!any) fail("a class is empty")
        }
    }
}
