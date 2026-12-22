package io.github.pickrelay.bank

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Which part of a bank app notification a rule reads (`input` in the rule file): each rule picks one. All bundled
 * rules read the text only.
 */
class RuleInputTest {
    private val root = Json.parseToJsonElement(RuleResources.text("rules.json")).jsonObject
    private val at = Vectors.iso("2026-11-28T22:30:00+09:00")
    private fun j(v: String): JsonElement = JsonPrimitive(v)

    @Before fun reset() = RuleBook.resetForTest()
    @After fun after() = RuleBook.resetForTest()

    private val shape = "^(?:새알림 )?입금 ([0-9,]{1,15})원 ([0-9]{1,2})/([0-9]{1,2}) ([0-9]{1,2}):([0-9]{2}) ([0-9*]{1,20}) (.{1,40}?)$"
    private val line = "입금 5,000원 11/28 22:15 123456**789 홍길동"

    /** The bundled rule file plus one rule (kb-9) that reads [input], with a deposit test of [message] for it. */
    private fun book(input: String, message: BankText, via: String = "push"): String {
        val rule = JsonObject(mapOf("id" to j("kb-9"), "bank" to j("kb"), "via" to JsonArray(listOf(j(via))), "input" to j(input), "pattern" to j(shape), "fields" to Json.parseToJsonElement("""{"month":2,"day":3,"hour":4,"minute":5,"mask":6,"amount":1,"name":7}""")))
        val test = JsonObject(mapOf("bank" to j("kb"), "via" to j(via), "at" to j("2026-11-28T22:30:00+09:00"), "text" to j(message.text), "title" to j(message.title), "short" to j(message.short), "lines" to j(message.lines), "expect" to Json.parseToJsonElement("""{"kind":"deposit","ruleId":"kb-9","amount":5000,"name":"홍길동","mask":"123456**789"}""")))
        return JsonObject(root + ("version" to JsonPrimitive(2)) + ("rules" to JsonArray(root["rules"]!!.jsonArray + rule)) + ("tests" to JsonArray(root["tests"]!!.jsonArray + test))).toString()
    }
    private fun read(json: String, m: BankText) = BankRules.readWith(RuleBook.parse(json), Bank.KB, m, at, MessageVia.PUSH)

    @Test
    fun currentRulesReadOnlyText() {
        assertTrue(RuleBook.bundled.rules.all { it.input == RuleInput.TEXT })
        // A notification text that kb-3 reads as a deposit. Put in another part instead, nothing is read from it.
        val kb3 = "홍*동님 11/28 22:15 123456**789 홍길동 FBS입금 1,000 잔액1,000"
        assertEquals("kb-3", (BankRules.readFor(Bank.KB, BankText(kb3), at, MessageVia.PUSH) as SmsReading.Deposit).deposit.ruleId)
        for (m in listOf(BankText("", title = kb3), BankText("알림", lines = kb3), BankText("알림", short = kb3), BankText("", title = line))) {
            assertEquals("$m", SmsReading.Unknown, BankRules.readFor(Bank.KB, m, at, MessageVia.PUSH))
        }
    }

    @Test
    fun eachPlaceCanBeRead() {
        for ((input, m) in listOf(
            "title" to BankText("자세히 보기", title = line),
            "title" to BankText("", title = line),
            "short" to BankText("펼친 글", short = line),
            "lines" to BankText("알림 2건", lines = line),
            "title+text" to BankText(line, title = "새알림"),
            "text" to BankText(line, title = "새알림"),
        )) {
            val r = read(book(input, m), m)
            assertEquals(input, "kb-9", (r as SmsReading.Deposit).deposit.ruleId)
        }
        // With nothing in the part it reads, the rule does not match
        val titleRule = book("title+text", BankText(line, title = "새알림"))
        assertEquals(SmsReading.Unknown, read(titleRule, BankText(line)))
    }

    /**
     * A rule that reads another part than the text still drops the message when the rest of the notification says
     * withdrawal, cancelled or scheduled. '입출금' (deposits and withdrawals, a heading) is not a withdrawal.
     */
    @Test
    fun otherPlacesCanDrop() {
        val json = book("title", BankText("자세히 보기", title = line))
        fun r(m: BankText) = read(json, m)
        assertTrue(r(BankText("입출금 알림 자세히 보기", title = line)) is SmsReading.Deposit)
        for (m in listOf(BankText("출금 5,000원", title = line), BankText("보기", title = line, short = "입금취소"), BankText("보기", title = line, lines = "a\n입금예정"), BankText("입출금 알림 출금", title = line))) {
            assertTrue("$m", r(m) is SmsReading.Drop)
        }
        // A drop word inside the name (as in '이예정') does not count
        val both = book("title+text", BankText(line, title = "새알림"))
        assertTrue(BankRules.readWith(RuleBook.parse(both), Bank.KB, BankText(line.replace("홍길동", "이예정"), title = "새알림"), at, MessageVia.PUSH) is SmsReading.Deposit)
        assertTrue(BankRules.readWith(RuleBook.parse(both), Bank.KB, BankText(line, title = "새알림", lines = "출금"), at, MessageVia.PUSH) is SmsReading.Drop)
    }

    /** A text rule reads only the text (an SMS has nothing else), and an unknown part is refused. */
    @Test
    fun inputsAreValidated() {
        fun rejected(s: String) = runCatching { RuleBook.parse(s) }.isFailure
        for (i in listOf("title", "short", "title+text", "lines")) assertTrue(i, rejected(book(i, BankText(line, title = line, short = line, lines = line), via = "sms")))
        assertTrue(rejected(book("ticker", BankText(line))))
        assertTrue(rejected(book("", BankText(line))))
        assertFalse(rejected(book("text", BankText(line), via = "sms")))
    }

    /**
     * A rule that reads the title and the text together (kb-8 below) swallows the text's '출금' into the name on the
     * bundled KB withdrawal notifications, yet still drops them: the '출금' in their title is outside the name.
     */
    @Test
    fun titleRuleCannotReadKnownWithdrawals() {
        val p = "^(?:입금|출금) ([0-9,]{1,15})원 .{1,20}님 ([0-9]{1,2})/([0-9]{1,2}) ([0-9]{1,2}):([0-9]{2}) ([0-9*]{1,20}) (.{1,40}?) ([0-9,]{1,15}) 잔액[0-9,]{1,15}$"
        val rule = JsonObject(mapOf("id" to j("kb-8"), "bank" to j("kb"), "via" to JsonArray(listOf(j("push"))), "input" to j("title+text"), "pattern" to j(p), "fields" to Json.parseToJsonElement("""{"month":2,"day":3,"hour":4,"minute":5,"mask":6,"amount":1,"name":7}""")))
        // A deposit for kb-8 to read: with no transaction type before the amount, kb-3 does not read it first
        val deposit = JsonObject(mapOf("bank" to j("kb"), "via" to j("push"), "at" to j("2026-11-28T22:30:00+09:00"), "title" to j("입금 1,000원"), "text" to j("홍*동님 11/28 22:15 123456**789 홍길동 1,000 잔액1,000"), "expect" to Json.parseToJsonElement("""{"kind":"deposit","ruleId":"kb-8","amount":1000,"name":"홍길동","mask":"123456**789"}""")))
        // kb-8 comes after the bundled rules, so kb-3 still reads its own deposits, and every bundled test stays in
        // the file: the file must be accepted, so that the rule really is used below
        val withKb8 = RuleBook.parse(JsonObject(root + ("version" to JsonPrimitive(2)) + ("rules" to JsonArray(root["rules"]!!.jsonArray + rule)) + ("tests" to JsonArray(root["tests"]!!.jsonArray + deposit))).toString())
        assertTrue(RuleBook.keepsDrops(withKb8))
        val kbPush = RuleBook.bundled.dropSamples.filter { it.bank == "kb" && it.via == MessageVia.PUSH }
        assertTrue(kbPush.isNotEmpty() && kbPush.all { it.message.title.contains("출금") })
        for (d in kbPush) {
            // The account is read only after a rule matched: kb-8 did (kb-3 needs '입금'), and the title dropped it
            assertEquals(
                d.message.text,
                SmsReading.Drop(DropWhy.WITHDRAWAL, MaskedAccount(Bank.KB, "123456**789")),
                BankRules.readWith(withKb8, Bank.KB, d.message, d.at, MessageVia.PUSH),
            )
        }
    }

    /**
     * Notifications are read with the rules only when they come from a bank app in the bundled list that the rule
     * file turns on. For any other app there is no bank, so the rules never see its words.
     */
    @Test
    fun onlyBankAppsAreRead() {
        assertEquals(Bank.NH, BankApps.bankOf("nh.smart.nhcok"))
        assertEquals(Bank.KB, BankApps.bankOf("com.kbstar.kbbank"))
        assertEquals(Bank.WOORI, BankApps.bankOf("com.wooribank.smart.npib"))
        assertNull(BankApps.bankOf("com.example.chat"))
        assertNull(BankApps.bankOf(null))
        assertEquals(setOf("nh.smart.nhcok", "com.kbstar.kbbank", "com.wooribank.smart.npib"), BankApps.packages)
        assertFalse("com.example.chat" in BankApps.packages)
    }
}
