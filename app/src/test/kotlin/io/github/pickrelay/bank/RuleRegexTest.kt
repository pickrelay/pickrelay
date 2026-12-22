package io.github.pickrelay.bank

import com.google.re2j.PatternSyntaxException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import kotlin.random.Random

class RuleRegexTest {
    // The comparisons read BankRules.patterns, the rules in use: start and end with the bundled ones
    @Before fun bundledRules() = RuleBook.resetForTest()
    @After fun after() = RuleBook.resetForTest()

    /**
     * The engine gives every rule the same reading as java.util.regex: the same match or no match, and the same text
     * in each group. Checked on the bank texts of the vector files and on many slightly broken copies of them.
     */
    @Test
    fun sameAsJavaRegexOnVectorTexts() {
        val files = listOf("nh", "kb", "woori", "ibk").associateWith { Vectors.load(it) }
        for ((name, data) in files) assumeTrue("bank-vectors/$name.json is not in this repository yet", data != null)
        val texts = files.values.flatMap { data ->
            Json.parseToJsonElement(data!!).jsonObject.getValue("cases").jsonArray.map { it.jsonObject.getValue("body").jsonPrimitive.content }
        }
        val matched = compareWithJavaRegex(texts.map(SmsText::flatten), rounds = 10_000)
        assertTrue("enough texts must match for the comparison to mean something: $matched", matched > 1000)
    }

    /** The same comparison on the texts of the tests inside the bundled rule file, so it runs without vector files. */
    @Test
    fun sameAsJavaRegexOnBundledTests() {
        val tests = Json.parseToJsonElement(RuleResources.text("rules.json")).jsonObject.getValue("tests").jsonArray
        val texts = tests.map { SmsText.flatten(it.jsonObject.getValue("text").jsonPrimitive.content) }
        // Fewer texts, and most of them not deposits, so more broken copies are needed for as many matches
        val matched = compareWithJavaRegex(texts, rounds = 20_000)
        assertTrue("enough texts must match for the comparison to mean something: $matched", matched > 1000)
    }

    /**
     * Reads [texts], then [rounds] copies of them with one to three small changes (a character put in or taken out,
     * or a piece of another text put in), with every bundled rule in both engines and fails on any difference.
     * The copies are flattened first, as the app always does. Returns how many (rule, text) pairs matched.
     */
    private fun compareWithJavaRegex(texts: List<String>, rounds: Int): Int {
        val rnd = Random(SEED)
        val junk = JUNK.let { s -> buildList { var i = 0; while (i < s.length) { val c = s.codePointAt(i); add(String(Character.toChars(c))); i += Character.charCount(c) } } }
        var compared = 0
        var matched = 0
        val rules = BankRules.patterns.map { (id, p) -> Triple(id, java.util.regex.Pattern.compile(p), RuleRegex.compile(p)) }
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
            check(SmsText.flatten(t))
        }
        println("RuleRegexTest compared=$compared matched=$matched")
        return matched
    }

    /** Patterns that make a backtracking engine run for ages still finish at once (`(.*a){20}` takes java.util.regex tens of seconds). */
    @Test
    fun catastrophicPatternsStayFast() {
        for (p in listOf("(.*a){20}", "(a+)+b", "(a|aa)+c", "(a*)*d", "(.{1,40}?){20}z")) {
            val pat = RuleRegex.compile(p)
            val start = System.nanoTime()
            RuleRegex.matchEntire(pat, "a".repeat(SmsText.MAX_LENGTH - 1) + "!")
            val ms = (System.nanoTime() - start) / 1_000_000
            println("RuleRegexTest $p ${ms}ms")
            assertTrue("$p ${ms}ms", ms < 2_000)
        }
    }

    @Test
    fun unsupportedPatternsAreRejected() {
        for (p in listOf("(?=a)b", "(?<!x)a", "(a)\\1", "a{1001}", "(")) {
            assertThrows(p, PatternSyntaxException::class.java) { RuleRegex.compile(p) }
        }
        assertThrows(IllegalArgumentException::class.java) { RuleRegex.compile("a".repeat(RuleRegex.MAX_PATTERN + 1)) }
        // Short patterns that grow huge when expanded: RuleRegex refuses them by their cost, before RE2/J compiles
        // them (see RuleRegex.MAX_COST)
        for (p in listOf("(a{1000}){1000}", "((a{100}){100}){100}", "(?:[0-9]{500}){5}", "(?:a{50}){50}b{999}", "(\\(a{900}){900})")) {
            assertThrows(p, IllegalArgumentException::class.java) { RuleRegex.compile(p) }
        }
    }

    /**
     * The bundled rules fit well under the size limit. And the estimate keeps up with the real thing: a compiled
     * pattern is never bigger than a fixed multiple of its cost, so limiting the cost also limits memory.
     */
    @Test
    fun costBoundsCompiledSize() {
        for ((id, p) in BankRules.patterns) {
            println("RuleRegexTest $id length=${p.length} cost=${RuleRegex.cost(p)} compiled=${RuleRegex.compile(p).programSize()}")
            assertTrue(id, RuleRegex.cost(p) <= RuleRegex.MAX_COST / 2)
        }
        val rnd = Random(7)
        val parts = listOf("a", "[0-9*]", "\\(", "(b|c)", "(?:d{3}e)", ".", "[^\\]x]")
        var biggest = 0
        repeat(3000) {
            var p = ""
            repeat(rnd.nextInt(1, 5)) {
                val x = parts[rnd.nextInt(parts.size)] + listOf("", "*", "+", "?", "{3}", "{0,7}", "{2,}", "{1,20}?")[rnd.nextInt(8)]
                p = if (rnd.nextInt(3) == 0) "(?:$p$x)" + listOf("", "{4}", "{1,9}", "*")[rnd.nextInt(4)] else p + x
            }
            val c = RuleRegex.cost(p)
            if (c <= RuleRegex.MAX_COST) {
                val size = RuleRegex.compile(p).programSize()
                biggest = maxOf(biggest, size)
                assertTrue("$p cost=$c size=$size", size <= c * 4 + 40)
            }
        }
        println("RuleRegexTest biggest=$biggest")
    }

    /**
     * A text from a bank longer than SmsText.MAX_LENGTH is not looked at at all, not even for drop words: it reads as
     * an unknown shape. (The bundled rules cannot read a deposit that long anyway, so a drop word shows the limit.)
     */
    @Test
    fun tooLongIsUnknown() {
        val withdrawal = "농협 출금1,000원 11/04 09:05 352-****-1234-56 홍길동 잔액5,000원"
        fun padded(length: Int) = withdrawal + " " + "가".repeat(length - withdrawal.length - 1)
        assertEquals(SmsReading.Drop(DropWhy.WITHDRAWAL), BankRules.read("15882100", padded(SmsText.MAX_LENGTH), 0))
        assertEquals(SmsReading.Unknown, BankRules.read("15882100", padded(SmsText.MAX_LENGTH + 1), 0))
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
