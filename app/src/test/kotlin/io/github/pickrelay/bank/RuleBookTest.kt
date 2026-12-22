package io.github.pickrelay.bank

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The rule file and the bank list: the bundled ones are valid, and a file with anything wrong is rejected whole. */
class RuleBookTest {
    private val text = RuleResources.text("rules.json")
    private val root = Json.parseToJsonElement(text).jsonObject
    private val rules get() = root.getValue("rules").jsonArray
    private val at = Vectors.iso("2026-11-28T22:30:00+09:00")

    // Some tests here install other rules: start and end with the bundled ones
    @Before fun bundledRules() = RuleBook.resetForTest()
    @After fun after() = RuleBook.resetForTest()

    /** The bundled file with some of its top-level keys replaced, as JSON text. */
    private fun fileWith(vararg kv: Pair<String, JsonElement>): String = JsonObject(root + kv).toString()

    /** The bundled file with some keys of its first rule (nh-2) replaced. */
    private fun firstRuleWith(vararg kv: Pair<String, JsonElement>): String =
        fileWith("rules" to JsonArray(rules.mapIndexed { i, r -> if (i == 0) JsonObject(r.jsonObject + kv) else r }))

    /** Why [json] was rejected, or null when it was accepted. */
    private fun rejected(json: String): String? = runCatching { RuleBook.parse(json) }.exceptionOrNull()?.let { it.message ?: "?" }

    private fun JsonObject.string(key: String): String = getValue(key).jsonPrimitive.content
    private fun s(v: String) = JsonPrimitive(v)
    private fun n(v: Int) = JsonPrimitive(v)

    @Test
    fun bundledFile() {
        val b = RuleBook.parse(text)
        assertEquals(1, b.version)
        assertEquals(listOf("nh-2", "kb-2", "kb-1", "kb-3", "woori-3", "woori-2", "ibk-2", "ibk-1"), b.rules.map { it.id })
        assertTrue("every bundled pattern stays under half the size limit", b.rules.all { RuleRegex.cost(it.pattern) <= RuleRegex.MAX_COST / 2 })
    }

    /**
     * A file can turn on only senders and apps from the bundled bank list. A number or app outside the list, a
     * personal number, another bank's number, an app given as a sender, an unknown bank or channel: all rejected.
     */
    @Test
    fun enabledStaysInsideTheCatalog() {
        fun only(bank: String, via: String, source: String) =
            fileWith("enabled" to JsonArray(listOf(JsonObject(mapOf("bank" to s(bank), "via" to s(via), "source" to s(source))))))
        for (bad in listOf(
            only("kb", "sms", "01012345678"),
            only("kb", "sms", "15880001"),
            only("kb", "sms", "15885000"),
            only("kb", "push", "com.example.chat"),
            only("kb", "sms", "com.kbstar.kbbank"),
            only("xyz", "sms", "15880000"),
            only("kb", "fax", "16449999"),
        )) {
            assertTrue(bad.take(90), rejected(bad) != null)
        }
        assertTrue("nothing turned on", rejected(fileWith("enabled" to JsonArray(emptyList()))) != null)
        assertNull("turning on fewer is fine", rejected(only("kb", "sms", "16449999")))
        // In such a file everything else is off
        val narrow = RuleBook.parse(only("kb", "sms", "16449999"))
        assertTrue(narrow.isEnabled(Bank.KB, MessageVia.SMS, "16449999"))
        assertFalse(narrow.isEnabled(Bank.KB, MessageVia.SMS, "15889999"))
        assertFalse(narrow.isEnabled(Bank.NH, MessageVia.PUSH, "nh.smart.nhcok"))
    }

    @Test
    fun brokenFilesAreRejectedWhole() {
        val f = rules[0].jsonObject.getValue("fields").jsonObject
        val cases = mapOf(
            "empty text" to "",
            "cut off" to text.dropLast(20),
            "unknown key" to fileWith("code" to s("x")),
            "unknown schema" to fileWith("schema" to n(2)),
            "version 0" to fileWith("version" to n(0)),
            "no rules" to fileWith("rules" to JsonArray(emptyList())),
            "same id twice" to fileWith("rules" to JsonArray(rules + rules[0])),
            "id of another bank" to firstRuleWith("id" to s("kb-9")),
            "bank not in the list" to firstRuleWith("id" to s("abc-1"), "bank" to s("abc")),
            "no channel" to firstRuleWith("via" to JsonArray(emptyList())),
            "unknown channel" to firstRuleWith("via" to JsonArray(listOf(s("fax")))),
            "lookahead" to firstRuleWith("pattern" to s("(?=a)b")),
            "broken pattern" to firstRuleWith("pattern" to s("(")),
            "pattern that grows when expanded" to firstRuleWith("pattern" to s("(a{1000}){1000}")),
            "pattern too long" to firstRuleWith("pattern" to s("a".repeat(RuleRegex.MAX_PATTERN + 1))),
            "group that does not exist" to firstRuleWith("fields" to JsonObject(f + ("name" to n(99)))),
            "group 0" to firstRuleWith("fields" to JsonObject(f + ("name" to n(0)))),
            "two fields in one group" to firstRuleWith("fields" to JsonObject(f + ("name" to f.getValue("amount")))),
            "empty drop word" to fileWith("dropWords" to JsonArray(listOf(s("")))),
            "one-letter drop word" to fileWith("dropWords" to JsonArray(listOf(s("원")))),
            "no tests" to fileWith("tests" to JsonArray(emptyList())),
            "too big" to firstRuleWith("note" to s("가".repeat(100_000))),
            "amount and balance swapped" to firstRuleWith("fields" to JsonObject(f + ("amount" to f.getValue("balance")) + ("balance" to f.getValue("amount")))),
            "drop word that drops deposits" to fileWith("dropWords" to JsonArray(listOf(s("입금")))),
        )
        for ((why, json) in cases) assertTrue("accepted: $why", rejected(json) != null)
    }

    /** Each rule needs a deposit test on each of its channels, and its bank a drop test on each of those channels. */
    @Test
    fun everyRuleNeedsItsTests() {
        val tests = root.getValue("tests").jsonArray.map { it.jsonObject }
        fun expectOf(t: JsonObject) = t.getValue("expect").jsonObject
        fun without(why: String, gone: (JsonObject) -> Boolean) {
            assertTrue("no such test to take out: $why", tests.any(gone))
            assertTrue("accepted: $why", rejected(fileWith("tests" to JsonArray(tests.filterNot(gone)))) != null)
        }
        for (r in rules.map { it.jsonObject }) for (v in r.getValue("via").jsonArray.map { it.jsonPrimitive.content }) {
            without("${r.string("id")} $v without its deposit test") {
                expectOf(it).string("kind") == "deposit" && it.string("via") == v && expectOf(it).string("ruleId") == r.string("id")
            }
            without("${r.string("bank")} $v without a drop test") {
                expectOf(it).string("kind") == "drop" && it.string("via") == v && it.string("bank") == r.string("bank")
            }
        }
    }

    /**
     * A rule whose groups hold the wrong things (letters where the date goes, a number too big for the month,
     * groups that matched nothing) reads as "no match", never as an exception, so a broken rule cannot stop the app,
     * and the rules after it still read. Such a rule cannot pass a file's own tests, so the book is built directly.
     */
    @Test
    fun badGroupsNeverThrow() {
        val body = "농협 입금58,000원 11/28 22:10 352-****-1234-56 홍길동 잔액241,350원"
        val good = RuleBook.bundled.rules.first()
        assertEquals("nh-2", good.id)
        val fields = RuleFields(month = 1, day = 2, hour = 3, minute = 4, mask = 5, amount = 6, name = 7, balance = 8)
        val ctor = RuleBook::class.java.declaredConstructors.first { it.parameterCount == 4 }.apply { isAccessible = true }
        for ((p, message) in listOf(
            "^농협 시험 (.)(.)(.)(.)(.*?)(.)(.)(.)$" to "농협 시험 가나다라마바사아",
            "^농협 시험 ([0-9]{20})(.)(.)(.)(.)(.)(.)(.)$" to "농협 시험 12345678901234567890가나다라마바사",
            "^농협 시험 ?(1)?(2)?(3)?(4)?(5)?(6)?(7)?(8)?$" to "농협 시험 ",
        )) {
            val compiled = RuleRegex.compile(p)
            // The broken rule comes first, in front of the good one
            val broken = BankRule("nh-9", "nh", setOf(MessageVia.SMS), p, fields, compiled)
            val book = ctor.newInstance(1, listOf(broken, good), emptyList<String>(), emptySet<RuleSource>()) as RuleBook
            assertTrue(message, RuleRegex.matchEntire(compiled, SmsText.flatten(message)) != null)
            assertEquals(message, SmsReading.Unknown, BankRules.readWith(book, Bank.NH, message, at, MessageVia.SMS))
            assertEquals(SmsReading.Unknown, BankRules.readWith(book, Bank.NH, body.replace("입금", "보냄"), at, MessageVia.SMS))
            assertEquals(message, "nh-2", (BankRules.readWith(book, Bank.NH, body, at, MessageVia.SMS) as SmsReading.Deposit).deposit.ruleId)
        }
    }

    /** Drop words in the file come on top of the fixed ones, which still come first. */
    @Test
    fun extraDropWords() {
        val book = RuleBook.parse(fileWith("dropWords" to JsonArray(listOf(s("반환")))))
        assertEquals(SmsReading.Drop(DropWhy.EXTRA), BankRules.readWith(book, Bank.NH, "농협 반환 5,000원", at, MessageVia.SMS))
        assertEquals(SmsReading.Drop(DropWhy.WITHDRAWAL), BankRules.readWith(book, Bank.NH, "농협 출금 반환 5,000원", at, MessageVia.SMS))
        assertEquals(SmsReading.Unknown, BankRules.readWith(RuleBook.current, Bank.NH, "농협 반환 5,000원", at, MessageVia.SMS))
    }

    /**
     * The tests inside a file are chosen by whoever made it, so the app also reads its own must-drop texts with a new
     * file (RuleBook.keepsDrops). Here kb-9's name group swallows '출금' and '입금취소', and the file swaps the bundled
     * KB withdrawal tests for one that kb-9 happens to drop: the file passes its own tests, but not the app's.
     */
    @Test
    fun bundledDropsCatchWhatAFileLeavesOut() {
        val p = "^\\[KB\\] ?([0-9]{1,2})/([0-9]{1,2}) ([0-9]{1,2}):([0-9]{2}) ([0-9*]{1,20}) (.{1,40}?) ([0-9,]{1,15}) 잔액 ?([0-9,]{1,15})$"
        val swallows = JsonObject(
            mapOf(
                "id" to s("kb-9"), "bank" to s("kb"), "via" to JsonArray(listOf(s("sms"))), "pattern" to s(p),
                "fields" to Json.parseToJsonElement("""{"month":1,"day":2,"hour":3,"minute":4,"mask":5,"name":6,"amount":7,"balance":8}"""),
            ),
        )
        val deposit = Json.parseToJsonElement("""{"bank":"kb","via":"sms","at":"2026-11-28T22:30:00+09:00","text":"[KB]11/28 22:15 123456**789 홍길동 5,000 잔액12,000","expect":{"kind":"deposit","ruleId":"kb-9","amount":5000,"name":"홍길동","mask":"123456**789","balance":12000}}""")
        val notice = Json.parseToJsonElement("""{"bank":"kb","via":"sms","at":"2026-11-28T22:30:00+09:00","text":"출금 안내","expect":{"kind":"drop"}}""")
        val tests = root.getValue("tests").jsonArray
        val withoutKbSmsDrops = tests.filterNot {
            val t = it.jsonObject
            t.string("bank") == "kb" && t.string("via") == "sms" && t.getValue("expect").jsonObject.string("kind") == "drop"
        }
        val book = RuleBook.parse(fileWith("version" to n(2), "rules" to JsonArray(rules + swallows), "tests" to JsonArray(withoutKbSmsDrops + deposit + notice)))
        assertFalse("a bundled KB withdrawal is read as a deposit", RuleBook.keepsDrops(book))
        // The same rule in a file that keeps the bundled withdrawal tests is refused by those tests
        assertTrue(rejected(fileWith("version" to n(2), "rules" to JsonArray(rules + swallows), "tests" to JsonArray(tests + deposit))) != null)
    }

    /**
     * Stored rules are used only when their version is higher than the bundled one, and new rules are installed only
     * when higher than the rules in use. A loader that fails leaves the bundled rules. A newer file can also turn a
     * sender off: texts from that number are then not opened at all.
     */
    @Test
    fun onlyNewerRulesAreUsed() {
        RuleBook.loader = { error("the stored file cannot be read") }
        assertSame(RuleBook.bundled, RuleBook.current)
        RuleBook.resetForTest()
        RuleBook.loader = { RuleBook.parse(text) }
        assertSame("same version as the bundled file", RuleBook.bundled, RuleBook.current)

        RuleBook.resetForTest()
        val v3 = RuleBook.parse(fileWith("version" to n(3)))
        RuleBook.loader = { v3 }
        assertSame(v3, RuleBook.current)
        assertFalse(RuleBook.install(RuleBook.parse(fileWith("version" to n(2)))))
        assertFalse(RuleBook.install(RuleBook.parse(fileWith("version" to n(3)))))
        assertSame(v3, RuleBook.current)

        assertEquals(Bank.IBK, BankSenders.bankOf("15662566"))
        val withoutIbk = JsonArray(root.getValue("enabled").jsonArray.filterNot { it.jsonObject.string("bank") == "ibk" })
        val v4 = RuleBook.parse(fileWith("version" to n(4), "enabled" to withoutIbk))
        assertTrue(RuleBook.install(v4))
        assertSame(v4, RuleBook.current)
        assertNull(BankSenders.bankOf("15662566"))
        assertEquals(SmsReading.NotBank, BankRules.read("15662566", "2026/11/28 22:15 입금 100원 잔액 900원 홍길동 123***45678901 기업", at))
        assertEquals(Bank.NH, BankSenders.bankOf("15882100"))
    }

    /** The bundled bank list: four banks for now, service numbers only, nothing listed twice. */
    @Test
    fun catalog() {
        assertEquals(listOf("nh", "kb", "woori", "ibk"), Bank.entries.map { it.code })
        // Each bank's main number first. Adding or changing a number is done on purpose, here as well.
        assertEquals(
            mapOf("nh" to listOf("15882100"), "kb" to listOf("15889999", "16449999"), "woori" to listOf("15885000"), "ibk" to listOf("15662566")),
            Bank.entries.associate { it.code to it.senders },
        )
        fun catalogOf(sender: String = "15880000", also: String = "", app: String = "a.b", code: String = "xx") =
            """{"schema":1,"banks":[{"code":"$code","label":"x","sender":"$sender","alsoFrom":[${if (also.isEmpty()) "" else "\"$also\""}],"apps":["$app"]}]}"""
        assertEquals(1, BankCatalog.parse(catalogOf()).size)
        for (bad in listOf(
            catalogOf(sender = "01012345678"),
            catalogOf(sender = "0215880000"),
            catalogOf(also = "15880000"),
            catalogOf(also = "010"),
            catalogOf(app = "noDot"),
            catalogOf(code = "X"),
        )) {
            assertTrue(bad, runCatching { BankCatalog.parse(bad) }.isFailure)
        }
    }
}
