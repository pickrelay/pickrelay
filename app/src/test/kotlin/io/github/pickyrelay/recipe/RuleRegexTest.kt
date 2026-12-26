package io.github.pickyrelay.recipe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class RuleRegexTest {
    /** Every pattern of every recipe of the repository, with the id of its rule. */
    private val patterns: List<Pair<String, String>> =
        RepoFiles.recipeFolders.flatMap { folder -> RepoFiles.recipe(folder).recipe.parse.map { it.id to it.pattern } }

    /**
     * The engine gives every rule the same reading as java.util.regex: the same match or no match, and the same text
     * in each group. Checked on the test texts of the recipes and on many slightly broken copies of them. Parsers for
     * servers run the same patterns with other engines, so a rule must not lean on what only one engine does.
     */
    @Test
    fun sameAsJavaRegexOnTheTestTexts() {
        val texts = RepoFiles.recipeFolders.flatMap { folder -> RepoFiles.cases(File(folder, "tests.json")).mapNotNull { it.incoming.text } }
        val matched = compareWithJavaRegex(texts.map(RecipeText::flatten), rounds = 20_000)
        assertTrue("enough texts must match for the comparison to mean something: $matched", matched > 1000)
    }

    /**
     * Reads [texts], then [rounds] copies of them with one to three small changes (a character put in or taken out,
     * or a piece of another text put in), with every rule in both engines and fails on any difference.
     * The copies are made one line first, as the app always does. Returns how many (rule, text) pairs matched.
     */
    private fun compareWithJavaRegex(texts: List<String>, rounds: Int): Int {
        val rnd = Random(SEED)
        val junk = JUNK.let { s -> buildList { var i = 0; while (i < s.length) { val c = s.codePointAt(i); add(String(Character.toChars(c))); i += Character.charCount(c) } } }
        var compared = 0
        var matched = 0
        val rules = patterns.map { (id, p) -> Triple(id, java.util.regex.Pattern.compile(p), RuleRegex.compile(p)) }
        fun check(text: String) {
            for ((id, old, new) in rules) {
                // RuleRegex.matchEntire never matches a text with U+0085 (see there), so java.util.regex is held to
                // the same rule. Without it the two differ where a rule has a negated class such as [^ ], which
                // java.util.regex lets match U+0085.
                val o = if ('\u0085' in text) null else old.matcher(text).let { if (it.matches()) (0..it.groupCount()).map { g -> it.group(g) } else null }
                val n = RuleRegex.matchEntire(new, text)?.let { (0..it.groupCount()).map { g -> it.group(g) } }
                assertEquals("$id: $text", o, n)
                compared++
                if (o != null) matched++
            }
        }
        for (t in texts) check(t)
        repeat(rounds) {
            var t = texts[rnd.nextInt(texts.size)]
            repeat(rnd.nextInt(1, 4)) {
                if (t.isEmpty()) return@repeat
                var at = rnd.nextInt(t.length + 1)
                if (at in 1 until t.length && Character.isLowSurrogate(t[at])) at--
                t = when (rnd.nextInt(3)) {
                    0 -> t.substring(0, at) + junk[rnd.nextInt(junk.size)] + t.substring(at)
                    1 -> if (at < t.length) t.removeRange(at, at + if (Character.isHighSurrogate(t[at])) 2 else 1) else t
                    else -> t.substring(0, at) + texts[rnd.nextInt(texts.size)].take(rnd.nextInt(30)) + t.substring(at)
                }
            }
            check(RecipeText.flatten(t))
        }
        println("RuleRegexTest compared=$compared matched=$matched")
        return matched
    }

    /** Patterns that make a backtracking engine run for ages still finish at once (`(.*a){20}` takes java.util.regex tens of seconds). */
    @Test
    fun catastrophicPatternsStayFast() {
        for (p in listOf("(.*a){20}", "(a+)+b", "(a|aa)+c", "(?:a{1,40}){40}b", "(.{1,40}?){20}z")) {
            val pat = RuleRegex.compile(p)
            val start = System.nanoTime()
            RuleRegex.matchEntire(pat, "a".repeat(RecipeText.MAX_LENGTH - 1) + "!")
            val ms = (System.nanoTime() - start) / 1_000_000
            println("RuleRegexTest $p ${ms}ms")
            assertTrue("$p ${ms}ms", ms < 2_000)
        }
    }

    /**
     * What RE2 does not have, and what RE2 has but recipes may not use (contracts/recipe/reading.md §5-1): the
     * parsers for servers do not know it, so the app does not take it either. The whole list of what is taken and
     * what is refused is in contracts/recipe/regex-vectors.json ([SharedVectorsTest]).
     */
    @Test
    fun unsupportedPatternsAreRejected() {
        for (p in listOf("(?=a)b", "(?<!x)a", "(a)\\1", "a{1001}", "(", "(a*)*d", "(?i)a", "(?P<n>a)", "\\pL", "[[:alpha:]]", "\\x41", "a{0}", "\\bword", "a**")) {
            assertThrows(p, IllegalArgumentException::class.java) { RuleRegex.compile(p) }
        }
        assertThrows(IllegalArgumentException::class.java) { RuleRegex.compile("a".repeat(RuleRegex.MAX_PATTERN + 1)) }
        // Short patterns that grow huge when expanded: RuleRegex refuses them by their cost, before RE2/J compiles
        // them (see RuleRegex.MAX_COST)
        for (p in listOf("(a{1000}){1000}", "((a{100}){100}){100}", "(?:[0-9]{500}){5}", "(?:a{50}){50}b{999}", "(\\(a{900}){900})")) {
            assertThrows(p, IllegalArgumentException::class.java) { RuleRegex.compile(p) }
        }
    }

    /**
     * The rules of the repository fit well under the size limit. And the estimate keeps up with the real thing: a
     * compiled pattern is never bigger than a fixed multiple of its cost, so limiting the cost also limits memory.
     */
    @Test
    fun costBoundsCompiledSize() {
        assertTrue("the repository has rules", patterns.isNotEmpty())
        for ((id, p) in patterns) {
            println("RuleRegexTest $id length=${p.length} cost=${RuleRegex.cost(p)} compiled=${RuleRegex.compile(p).programSize()}")
            assertTrue(id, RuleRegex.cost(p) <= RuleRegex.MAX_COST / 2)
        }
        val rnd = Random(7)
        val parts = listOf("a", "[0-9*]", "\\(", "(b|c)", "(?:d{3}e)", ".", "[^\\]x]")
        var biggest = 0
        var compiled = 0
        repeat(3000) {
            var p = ""
            repeat(rnd.nextInt(1, 5)) {
                val x = parts[rnd.nextInt(parts.size)] + listOf("", "*", "+", "?", "{3}", "{0,7}", "{2,}", "{1,20}?")[rnd.nextInt(8)]
                p = if (rnd.nextInt(3) == 0) "(?:$p$x)" + listOf("", "{4}", "{1,9}", "*")[rnd.nextInt(4)] else p + x
            }
            val c = RuleRegex.cost(p)
            if (c <= RuleRegex.MAX_COST) {
                // Some of these repeat what can be empty, such as (?:a*)*: recipes may not, and compile says so.
                val size = try {
                    RuleRegex.compile(p).programSize()
                } catch (e: IllegalArgumentException) {
                    return@repeat
                }
                compiled++
                biggest = maxOf(biggest, size)
                assertTrue("$p cost=$c size=$size", size <= c * 4 + 40)
            }
        }
        println("RuleRegexTest biggest=$biggest compiled=$compiled")
        assertTrue("only $compiled patterns were compiled", compiled > 1000)
    }

    private companion object {
        const val SEED = 12345

        /**
         * What the broken copies get put into them: digits, signs and words of bank texts, odd spaces, U+0085,
         * U+2028, a zero-width space, an emoji (🙂), é, 漢, a fullwidth 1, an Arabic-Indic 3, regex signs, a line
         * break and a tab.
         */
        const val JUNK = " 0123456789,*-:/()[]원입금출금잔액홍길동김KBNH농협국민우리기업님계좌취소정정예정" +
            "\u3000\u00a0\u0085\u2028\u200b\uD83D\uDE42\u00e9\u6f22\uff11\u0663.+?|\\^$\n\t"
    }
}
