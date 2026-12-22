package io.github.pickrelay.bank

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Checks the bundled rule files (src/main/resources/pickrelay/rules.json and banks.json) the way any rule file should
 * be checked before it is signed and served:
 *  1. it passes RuleBook.parse, exactly what the app accepts from a download, and the app's own must-drop texts;
 *  2. it reads every vector case ([Vectors]) as expected: a text that must be dropped is never read as a deposit, and
 *     a deposit keeps every value. Only the rule id may differ, because a changed shape gets a new rule number.
 */
class RuleFileCheckTest {
    // Another test may have installed other rules: start and end with the bundled ones
    @Before fun reset() = RuleBook.resetForTest()
    @After fun after() = RuleBook.resetForTest()

    @Test
    fun bundledFilesPassEveryCheck() {
        val banks = BankCatalog.parse(RuleResources.text("banks.json"))
        // Shape, banks, senders and apps from the list, patterns, group numbers, and the tests inside the file
        val book = RuleBook.parse(RuleResources.text("rules.json"), banks)
        assertTrue("a bundled must-drop text is read as a deposit", RuleBook.keepsDrops(book))
        // With no downloaded file, the bundled rules are the ones in use
        assertSame(RuleBook.bundled, RuleBook.current)
        assertEquals(book.rules.map { it.id }, BankRules.ruleIds)
    }

    @Test
    fun bundledRulesReadEveryVector() {
        val cases = listOf("nh", "kb", "woori", "ibk").flatMap { Vectors.cases(it) }
        val book = RuleBook.parse(RuleResources.text("rules.json"))
        var newlyRead = 0
        val bad = ArrayList<String>()
        for (c in cases) {
            val bank = BankSenders.bankOf(c.str("sender")) ?: continue
            val e = c.obj("expect")
            val via = if (c.strOrNull("via") == "push") MessageVia.PUSH else MessageVia.SMS
            val r = BankRules.readWith(book, bank, c.str("body"), Vectors.iso(c.str("receivedAt")), via)
            val ok = when (e.str("kind")) {
                // The rule id is left out on purpose (see above)
                "deposit" -> r is SmsReading.Deposit && r.deposit.let { d ->
                    d.mask == e.str("mask") && d.amount == e.longOrNull("amount") && d.name == e.str("name") &&
                        d.balance == e.longOrNull("balance") && d.smsTime == e.str("smsTime")
                }
                "drop" -> r is SmsReading.Drop
                // A new rule file may learn a shape the vectors still call unknown; counted below
                "unknown" -> { if (r is SmsReading.Deposit) newlyRead++; true }
                else -> r == SmsReading.NotBank
            }
            if (!ok) bad += "${c.str("id")} -> $r"
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
        // The vectors are written for the bundled rules, so what they call unknown stays unknown here
        assertEquals("unknown cases read as deposits", 0, newlyRead)
    }

    private fun JsonObject.str(key: String): String = getValue(key).jsonPrimitive.content
    private fun JsonObject.strOrNull(key: String): String? = this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.content
    private fun JsonObject.longOrNull(key: String): Long? = this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.long
    private fun JsonObject.obj(key: String): JsonObject = getValue(key).jsonObject
}
