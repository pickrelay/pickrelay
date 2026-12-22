package io.github.pickrelay.bank

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Bank messages read the way the app reads them, compared with the reading each must give. Three sets of samples:
 *  - the vector files ([Vectors]), with many cases per bank;
 *  - the tests inside the bundled rules.json, read here through a sender number or a bank app, as the app meets them;
 *  - a few texts invented below, for what the bundled tests do not show: every value of a deposit, the reason of a
 *    drop, when a reading carries the account, tidied text, values that make a message unknown, foreign marks and
 *    which sender numbers count.
 */
class BankRulesVectorsTest {
    // Another test may have installed other rules: start and end with the bundled ones
    @Before fun reset() = RuleBook.resetForTest()
    @After fun after() = RuleBook.resetForTest()

    /** The tests inside the bundled rules.json */
    private val bundledTests: List<JsonObject> =
        Json.parseToJsonElement(RuleResources.text("rules.json")).jsonObject.getValue("tests").jsonArray.map { it.jsonObject }

    // ---- Vector files (skipped while they are missing)

    @Test fun nh() = check("nh")
    @Test fun kb() = check("kb")
    @Test fun woori() = check("woori")
    @Test fun ibk() = check("ibk")

    /** Every rule the app knows reads at least one deposit case, so a new rule comes with a case for it. */
    @Test
    fun everyRuleHasADepositVector() {
        val used = BANKS.flatMap { Vectors.cases(it) }
            .map { it.obj("expect") }
            .filter { it.str("kind") == "deposit" }
            .map { it.str("ruleId") }
            .toSet()
        assertEquals(BankRules.ruleIds.toSet(), used)
    }

    /**
     * The account (bank and masked number) comes only from a message a rule read: a deposit, or a drop after a deposit
     * rule matched (the time in the message is too far off). A withdrawal, a cancelled or scheduled deposit and a text
     * from abroad match no rule, so no account is read from them.
     */
    @Test
    fun accountOnlyWhenARuleReadIt() {
        val nh = Vectors.cases("nh")
        val ibk = Vectors.cases("ibk")
        fun read(cases: List<JsonObject>, id: String): SmsReading =
            cases.first { it.str("id") == id }.let { BankRules.read(it.str("sender"), it.str("body"), Vectors.iso(it.str("receivedAt"))) }

        val deposit = nh.first { it.obj("expect").str("kind") == "deposit" }
        val e = deposit.obj("expect")
        assertEquals(
            MaskedAccount(Bank.ofCode(e.str("bank"))!!, e.str("mask")),
            BankRules.read(deposit.str("sender"), deposit.str("body"), Vectors.iso(deposit.str("receivedAt"))).account,
        )
        assertEquals(SmsReading.Drop(DropWhy.TIME, MaskedAccount(Bank.NH, "352-****-1234-56")), read(nh, "nh-time-too-far"))
        assertEquals(SmsReading.Drop(DropWhy.TIME, MaskedAccount(Bank.IBK, "123***45678901")), read(ibk, "ibk-wrong-year"))
        for (id in listOf("nh-withdrawal", "nh-deposit-cancel", "nh-deposit-scheduled", "nh-international")) assertNull(id, read(nh, id).account)
        assertNull(read(ibk, "ibk-withdrawal").account)
        assertNull(SmsReading.Unknown.account)
        assertNull(SmsReading.NotBank.account)
    }

    /** Each rule reads only on the channel it is written for: a notification shape is not read from a text, nor the other way round. */
    @Test
    fun rulesByVia() {
        val nh = Vectors.cases("nh")
        val woori = Vectors.cases("woori")
        fun reads(cases: List<JsonObject>, id: String) = (readCase(cases.first { it.str("id") == id }) as? SmsReading.Deposit)?.deposit?.ruleId
        assertEquals("nh-2", reads(nh, "nh-app-push-deposit"))
        assertEquals("woori-2", reads(woori, "woori-app-push-deposit"))
        assertNull("a notification shape is not read from a text", reads(woori, "woori-push-shape-by-sms"))
        assertNull("a text shape is not read from a notification", reads(woori, "woori-sms-shape-by-push"))
    }

    // ---- The tests inside the bundled rules.json

    /**
     * RuleBook.parse already runs these tests, with the bank given. Here each one goes through the app's own path (a
     * text from a sender number of its bank, a notification from an app of its bank), and a deposit must also carry
     * the bank's main number and the time it was received.
     */
    @Test
    fun bundledTestsReadAsExpected() {
        val failures = mutableListOf<String>()
        for ((n, t) in bundledTests.withIndex()) {
            val bank = bankOf(t)
            val got = readBundled(t)
            val e = t.obj("expect")
            val ok = when (e.str("kind")) {
                "deposit" -> (got as? SmsReading.Deposit)?.deposit.let { d ->
                    d != null &&
                        d.sender == bank.sender && d.bank == bank && d.ruleId == e.str("ruleId") && d.mask == e.str("mask") &&
                        d.amount == e.longOrNull("amount") && d.name == e.str("name") && d.balance == e.longOrNull("balance") &&
                        d.receivedAt == Vectors.iso(t.str("at")) && !d.foreign
                }
                // A bundled test does not say why it is dropped; dropReasons checks the reasons
                "drop" -> got is SmsReading.Drop
                "unknown" -> got == SmsReading.Unknown
                else -> false
            }
            if (!ok) failures += "test $n (${bank.code} ${t.str("via")}): expected $e, got $got"
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    /** [everyRuleHasADepositVector] with the bundled tests: every rule, on each channel it is for, reads one of them as a deposit. */
    @Test
    fun everyRuleReadsABundledDeposit() {
        val read = bundledTests.mapNotNull { t -> (readBundled(t) as? SmsReading.Deposit)?.let { it.deposit.ruleId to t.str("via") } }.toSet()
        assertEquals(BankRules.ruleIds.toSet(), read.map { it.first }.toSet())
        for (rule in RuleBook.current.rules) for (via in rule.via) {
            val channel = RuleBook.code(via)
            assertTrue("${rule.id} reads no bundled $channel deposit", (rule.id to channel) in read)
        }
    }

    // ---- Invented texts

    /** Every value of a deposit text, and what the sender number changes in it. */
    @Test
    fun readsEveryValueOfADeposit() {
        val deposit = ParsedDeposit(
            sender = "15882100", bank = Bank.NH, mask = "352-****-1234-56", amount = 58_000, name = "홍길동",
            balance = 241_350, smsTime = "202611282210", receivedAt = AT, ruleId = "nh-2",
        )
        assertEquals(SmsReading.Deposit(deposit), BankRules.read("1588-2100", NH_DEPOSIT, AT))
        // A number in international form may be a text from abroad: it is still read, only marked
        assertEquals(SmsReading.Deposit(deposit.copy(foreign = true)), BankRules.read("+82 1588-2100", NH_DEPOSIT, AT))
        assertEquals(SmsReading.Deposit(deposit.copy(foreign = true)), BankRules.read("0082 1588 2100", NH_DEPOSIT, AT))
        // A deposit from another number of the same bank carries the bank's main number
        assertEquals("15889999", (BankRules.read("1644-9999", KB_DEPOSIT, AT) as SmsReading.Deposit).deposit.sender)
        // Not a bank number: the body is not read at all
        assertEquals(SmsReading.NotBank, BankRules.read("010-1234-5678", NH_DEPOSIT, AT))
    }

    /** The reason of a drop, for each reason the app knows itself (a rule file can only add words: [DropWhy.EXTRA]). */
    @Test
    fun dropReasons() {
        fun why(body: String, receivedAt: Long = AT) = (BankRules.read("15882100", body, receivedAt) as? SmsReading.Drop)?.why
        assertEquals(DropWhy.WITHDRAWAL, why(NH_WITHDRAWAL))
        assertEquals(DropWhy.CANCEL, why(NH_DEPOSIT.replace("입금", "입금취소")))
        assertEquals(DropWhy.CORRECTION, why(NH_DEPOSIT.replace("입금", "입금정정")))
        assertEquals(DropWhy.SCHEDULED, why(NH_DEPOSIT.replace("입금", "입금예정")))
        assertEquals(DropWhy.INTERNATIONAL, why("[국제발신]\n$NH_DEPOSIT"))
        assertEquals(DropWhy.TIME, why(NH_DEPOSIT, receivedAt = TWO_DAYS_LATER))
    }

    /** [accountOnlyWhenARuleReadIt] with invented texts. */
    @Test
    fun accountOnlyAfterADepositRuleMatched() {
        val nh = MaskedAccount(Bank.NH, "352-****-1234-56")
        val ibk = MaskedAccount(Bank.IBK, "123***45678901")
        assertEquals(nh, BankRules.read("15882100", NH_DEPOSIT, AT).account)
        assertEquals(ibk, BankRules.read("15662566", IBK_DEPOSIT, AT).account)
        // A deposit rule matched, then the message was dropped: the account was read
        assertEquals(SmsReading.Drop(DropWhy.TIME, nh), BankRules.read("15882100", NH_DEPOSIT, TWO_DAYS_LATER))
        assertEquals(SmsReading.Drop(DropWhy.TIME, ibk), BankRules.read("15662566", IBK_DEPOSIT.replace("2026/", "2025/"), AT))
        assertEquals(
            SmsReading.Drop(DropWhy.CORRECTION, MaskedAccount(Bank.KB, "123456**789")),
            BankRules.readFor(Bank.KB, KB_PUSH_DEPOSIT.replace("FBS", "정정"), AT, MessageVia.PUSH),
        )
        // No rule matched: no account is read
        for (body in listOf(NH_WITHDRAWAL, NH_DEPOSIT.replace("입금", "입금취소"), NH_DEPOSIT.replace("입금", "입금예정"), "[국제발신]\n$NH_DEPOSIT")) {
            assertNull(body, BankRules.read("15882100", body, AT).account)
        }
        assertNull(BankRules.read("15662566", IBK_DEPOSIT.replace("입금", "출금"), AT).account)
        assertNull(SmsReading.Unknown.account)
        assertNull(SmsReading.NotBank.account)
    }

    /** [rulesByVia] with invented texts. */
    @Test
    fun rulesOnlyReadTheirOwnChannel() {
        fun ruleId(r: SmsReading) = (r as? SmsReading.Deposit)?.deposit?.ruleId
        assertEquals("nh-2", ruleId(BankRules.readFor(Bank.NH, NH_PUSH_DEPOSIT, AT, MessageVia.PUSH)))
        assertEquals("woori-2", ruleId(BankRules.readFor(Bank.WOORI, WOORI_PUSH_DEPOSIT, AT, MessageVia.PUSH)))
        assertEquals("woori-3", ruleId(BankRules.read("15885000", WOORI_SMS_DEPOSIT, AT)))
        assertNull("a notification shape is not read from a text", ruleId(BankRules.read("15885000", WOORI_PUSH_DEPOSIT, AT)))
        assertNull("a text shape is not read from a notification", ruleId(BankRules.readFor(Bank.WOORI, WOORI_SMS_DEPOSIT, AT, MessageVia.PUSH)))
        assertEquals("kb-3", ruleId(BankRules.readFor(Bank.KB, KB_PUSH_DEPOSIT, AT, MessageVia.PUSH)))
        assertNull(ruleId(BankRules.read("15889999", KB_PUSH_DEPOSIT, AT)))
        assertNull(ruleId(BankRules.readFor(Bank.KB, KB_DEPOSIT, AT, MessageVia.PUSH)))
    }

    /** What SmsText.flatten tidies away does not change the reading: the `[Web발신]` tag, line breaks, odd spaces, zero-width characters. */
    @Test
    fun tidiedTextsReadTheSame() {
        val plain = BankRules.read("15882100", NH_DEPOSIT, AT)
        assertTrue(plain is SmsReading.Deposit)
        for (body in listOf(
            "[Web발신]\n$NH_DEPOSIT",
            "[web 발신] $NH_DEPOSIT",
            NH_DEPOSIT.replace(" 홍길동 ", "\n홍길동\u3000\u3000\n"),
            NH_DEPOSIT.replace("홍길동", "홍\u200B길동"),
            NH_DEPOSIT.replace(" ", "\u00A0"),
        )) {
            assertEquals(body, plain, BankRules.read("15882100", body, AT))
        }
    }

    /** The name is kept as printed, a space inside it included; a drop word inside the name does not drop the deposit. */
    @Test
    fun namesAsPrinted() {
        fun name(body: String) = (BankRules.read("15882100", body, AT) as SmsReading.Deposit).deposit.name
        assertEquals("가나 다라", name(NH_DEPOSIT.replace("홍길동", "가나 다라")))
        assertEquals("예정상회", name(NH_DEPOSIT.replace("홍길동", "예정상회")))
    }

    /** The balance as the message prints it: below zero, hidden with '*' (null: unknown), or not given (null). */
    @Test
    fun balanceAsPrinted() {
        fun balance(printed: String) =
            (BankRules.read("15882100", NH_DEPOSIT.replace(" 잔액241,350원", printed), AT) as SmsReading.Deposit).deposit.balance
        assertEquals(-12_345L, balance(" 잔액-12,345원"))
        assertNull(balance(" 잔액***원"))
        assertNull(balance(" 잔액12*,***원"))
        assertNull(balance(""))
    }

    /** Parts a rule marks optional may be missing: the transaction type before 입금 (KB app), the seconds (Woori app). */
    @Test
    fun optionalPartsMayBeMissing() {
        fun deposit(r: SmsReading) = (r as SmsReading.Deposit).deposit
        assertEquals("kb-3", deposit(BankRules.readFor(Bank.KB, KB_PUSH_DEPOSIT.replace("FBS입금", "입금"), AT, MessageVia.PUSH)).ruleId)
        assertEquals("202611282215", deposit(BankRules.readFor(Bank.WOORI, WOORI_PUSH_DEPOSIT.replace(":16", ""), AT, MessageVia.PUSH)).smsTime)
    }

    /** A rule matched, but a value is not right: such a message is an unknown shape, never a deposit. */
    @Test
    fun wrongValuesAreUnknown() {
        for ((why, body) in listOf(
            "amount 0" to NH_DEPOSIT.replace("58,000", "0"),
            "account number not masked" to NH_DEPOSIT.replace("352-****-1234-56", "352-1111-1234-56"),
            "fewer than 4 digits shown" to NH_DEPOSIT.replace("352-****-1234-56", "***-****-**12-3"),
            "no letter in the name" to NH_DEPOSIT.replace("홍길동", "12345"),
            "a word where the balance goes" to NH_DEPOSIT.replace(" 잔액241,350원", " 잔액 비공개"),
        )) {
            assertEquals(why, SmsReading.Unknown, BankRules.read("15882100", body, AT))
        }
    }

    /**
     * A text that may come from abroad. A bracketed `[국제발신]` or `[국외발신]` drops the whole message; the same words
     * anywhere else in an SMS, or a sender number in international form (readsEveryValueOfADeposit), only mark the
     * deposit as foreign. A bank app notification is never marked.
     */
    @Test
    fun foreignMarks() {
        fun foreign(r: SmsReading) = (r as SmsReading.Deposit).deposit.foreign
        assertEquals(SmsReading.Drop(DropWhy.INTERNATIONAL), BankRules.read("15882100", "[국외발신]\n$NH_DEPOSIT", AT))
        assertEquals(SmsReading.Drop(DropWhy.INTERNATIONAL), BankRules.read("15882100", "[ 국제 발신 ] $NH_DEPOSIT", AT))
        assertTrue(foreign(BankRules.read("15882100", NH_DEPOSIT.replace("홍길동", "홍길동 국외발신"), AT)))
        assertFalse(foreign(BankRules.readFor(Bank.NH, NH_PUSH_DEPOSIT.replace("홍길동", "홍길동 국외발신"), AT, MessageVia.PUSH)))
        for (sender in listOf("1588.2100", "(1588) 2100", "015882100")) assertFalse(sender, foreign(BankRules.read(sender, NH_DEPOSIT, AT)))
        for (t in listOf("해외 발신 문자입니다", "<국외 발신>", "해외\n\n발신", "국\u200D외발신")) assertTrue(t, SmsText.hasForeignMark(t))
        // The words must stand together: 국외 or 발신 alone, or a word between them, is no mark
        for (t in listOf("[Web발신] 기업 입금 100원", "국외 결제 승인", "국제선 발신", "발신 번호 안내")) assertFalse(t, SmsText.hasForeignMark(t))
    }

    /**
     * Only a bank's own numbers count, in any written form (spaces, dashes, dots, brackets, +82 or 0082 in front); a
     * number that only contains one, or is one digit off, is not a bank. A number in international form is told
     * apart, so that its deposits can be marked foreign.
     */
    @Test
    fun sendersMatchExactly() {
        for (s in listOf("15882100", "1588.2100", "(1588) 2100", "015882100", "+82-1588-2100", "+82 15882100", "0082-1588-2100")) {
            assertEquals(s, Bank.NH, BankSenders.bankOf(s))
        }
        assertEquals(Bank.KB, BankSenders.bankOf("1644 9999"))
        for (s in listOf("0315882100", "915882100", "158821000", "5882100", "15882109", "010-1234-5678", "", " ", null)) {
            assertNull("$s", BankSenders.bankOf(s))
        }
        for (s in listOf("+82-1588-2100", " 0082 1588 2100", "+44 20 0000 0000")) assertTrue(s, BankSenders.isInternationalForm(s))
        for (s in listOf("1588-2100", "010-1234-5678", "82 1588 2100", "", null)) assertFalse("$s", BankSenders.isInternationalForm(s))
    }

    // ---- Helpers

    private fun check(name: String) {
        val cases = Vectors.cases(name)
        assertTrue("${Vectors.path(name)} has too few cases", cases.size >= 5)
        val ids = cases.map { it.str("id") }
        assertEquals("${Vectors.path(name)} repeats an id", ids.size, ids.toSet().size)
        val failures = mutableListOf<String>()
        for (c in cases) {
            val got = readCase(c)
            val e = c.obj("expect")
            val ok = when (e.str("kind")) {
                "deposit" -> {
                    val d = (got as? SmsReading.Deposit)?.deposit
                    d != null &&
                        d.sender == e.str("sender") && d.bank.code == e.str("bank") && d.mask == e.str("mask") &&
                        d.amount == e.longOrNull("amount") && d.name == e.str("name") && d.balance == e.longOrNull("balance") &&
                        d.smsTime == e.str("smsTime") && d.ruleId == e.str("ruleId") &&
                        d.receivedAt == Vectors.iso(c.str("receivedAt")) &&
                        d.foreign == e.boolOrFalse("foreign")
                }
                // A case gives only the reason; the account of a drop is checked in accountOnlyWhenARuleReadIt
                "drop" -> (got as? SmsReading.Drop)?.why?.code == e.str("why")
                "unknown" -> got == SmsReading.Unknown
                "not-bank" -> got == SmsReading.NotBank
                else -> false
            }
            if (!ok) failures += "${c.str("id")}: expected $e, got $got"
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    /** A vector case with via "push" is a notification from the bank's app (the bank of its sender); any other is a text. */
    private fun readCase(c: JsonObject): SmsReading {
        val at = Vectors.iso(c.str("receivedAt"))
        return when (val via = c.strOrNull("via")) {
            null, "sms" -> BankRules.read(c.str("sender"), c.str("body"), at)
            "push" -> BankRules.readFor(BankSenders.bankOf(c.str("sender"))!!, c.str("body"), at, MessageVia.PUSH)
            else -> error("${c.str("id")}: unknown via $via")
        }
    }

    private fun bankOf(t: JsonObject): Bank = checkNotNull(Bank.ofCode(t.str("bank"))) { "unknown bank ${t.str("bank")}" }

    /**
     * Reads a bundled test as the app meets it: a text from the first number of its bank that the rules turn on (the
     * main number comes first); a notification from the first app of its bank that the rules turn on, read for the
     * bank BankApps finds from that app.
     */
    private fun readBundled(t: JsonObject): SmsReading {
        val bank = bankOf(t)
        val at = Vectors.iso(t.str("at"))
        return when (val via = t.str("via")) {
            "sms" -> {
                val number = bank.senders.firstOrNull { RuleBook.current.isEnabled(bank, MessageVia.SMS, it) }
                    ?: error("${bank.code}: no sender number is turned on for texts")
                BankRules.read(number, t.str("text"), at)
            }
            "push" -> {
                val app = bank.apps.firstOrNull { RuleBook.current.isEnabled(bank, MessageVia.PUSH, it) }
                    ?: error("${bank.code}: no app is turned on for notifications")
                val found = checkNotNull(BankApps.bankOf(app)) { "$app is not read as a bank app" }
                val message = BankText(t.str("text"), t.strOrNull("title").orEmpty(), t.strOrNull("short").orEmpty(), t.strOrNull("lines").orEmpty())
                BankRules.readFor(found, message, at, MessageVia.PUSH)
            }
            else -> error("unknown via $via")
        }
    }

    private fun JsonObject.str(key: String): String = getValue(key).jsonPrimitive.content
    private fun JsonObject.strOrNull(key: String): String? = this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.content
    private fun JsonObject.longOrNull(key: String): Long? = this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.long
    /** A true/false field that is false when missing or null (as `foreign` usually is). */
    private fun JsonObject.boolOrFalse(key: String): Boolean = this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.boolean ?: false
    private fun JsonObject.obj(key: String): JsonObject = getValue(key).jsonObject

    private companion object {
        val BANKS = listOf("nh", "kb", "woori", "ibk")
        val AT = Vectors.iso("2026-11-28T22:30:00+09:00")
        val TWO_DAYS_LATER = Vectors.iso("2026-11-30T22:30:00+09:00")

        // Invented messages in the shapes the bundled rules read
        const val NH_DEPOSIT = "농협 입금58,000원 11/28 22:10 352-****-1234-56 홍길동 잔액241,350원"
        const val NH_WITHDRAWAL = "농협 출금5,000원 11/28 22:10 352-****-1234-56 홍길동 잔액236,350원"
        const val NH_PUSH_DEPOSIT = "농협 입금58,000원\n11/28 22:10 352-****-1234-56 홍길동 잔액***원"
        const val KB_DEPOSIT = "[KB]11/28 22:15\n123456**789\n홍길동\n입금\n5,000\n잔액12,000"
        const val KB_PUSH_DEPOSIT = "홍*동님 11/28 22:15 123456**789 홍길동 FBS입금 1,000 잔액1,000"
        const val WOORI_SMS_DEPOSIT = "우리 11/28 22:15\n*123456\n입금 650원\n홍길동\n잔액 1,815,060원"
        const val WOORI_PUSH_DEPOSIT = "[입금] 홍길동 5,000원 1002-123-456***계좌 11/28 22:15:16"
        const val IBK_DEPOSIT = "2026/11/28 22:15\n입금 100원\n잔액 900원\n홍길동\n123***45678901\n기업"
    }
}
