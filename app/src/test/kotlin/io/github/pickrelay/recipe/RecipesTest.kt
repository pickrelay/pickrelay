package io.github.pickrelay.recipe

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Which recipes the app reads and which it skips. A recipe is used whole or not at all: one with a value this app does
 * not know, or with parts that do not hang together, is skipped, and the others of the list go on working.
 */
class RecipesTest {
    private val bank = RepoFiles.bankJson
    private fun s(v: String) = JsonPrimitive(v)
    private fun n(v: Int) = JsonPrimitive(v)
    private fun words(vararg v: String) = JsonArray(v.map(::s))

    private fun with(vararg kv: Pair<String, JsonElement>) = JsonObject(bank + kv)
    private fun without(key: String) = JsonObject(bank - key)

    /** The bank recipe with keys of its first rule (nh-2) replaced; a null value takes the key out. */
    private fun rule(vararg kv: Pair<String, JsonElement?>): JsonObject {
        val rules = bank.getValue("parse").jsonArray
        var first = rules[0].jsonObject.toMap()
        for ((k, v) in kv) first = if (v == null) first - k else first + (k to v)
        return with("parse" to JsonArray(listOf(JsonObject(first)) + rules.drop(1)))
    }

    private fun ruleFields(vararg kv: Pair<String, JsonElement?>): JsonObject {
        var fields = bank.getValue("parse").jsonArray[0].jsonObject.getValue("fields").jsonObject.toMap()
        for ((k, v) in kv) fields = if (v == null) fields - k else fields + (k to v)
        return rule("fields" to JsonObject(fields))
    }

    private fun ruleSet(vararg kv: Pair<String, JsonElement?>): JsonObject {
        var set = bank.getValue("parse").jsonArray[0].jsonObject.getValue("set").jsonObject.toMap()
        for ((k, v) in kv) set = if (v == null) set - k else set + (k to v)
        return rule("set" to JsonObject(set))
    }

    /** The bank recipe with keys of its first text source (15882100, nh) replaced. */
    private fun sms(vararg kv: Pair<String, JsonElement>): JsonObject {
        val sources = bank.getValue("sources").jsonObject
        val list = sources.getValue("sms").jsonArray
        return with("sources" to JsonObject(sources + ("sms" to JsonArray(listOf(JsonObject(list[0].jsonObject + kv)) + list.drop(1)))))
    }

    private fun push(vararg kv: Pair<String, JsonElement?>): JsonObject {
        val sources = bank.getValue("sources").jsonObject
        val list = sources.getValue("push").jsonArray
        var first = list[0].jsonObject.toMap()
        for ((k, v) in kv) first = if (v == null) first - k else first + (k to v)
        return with("sources" to JsonObject(sources + ("push" to JsonArray(listOf(JsonObject(first)) + list.drop(1)))))
    }

    @Test
    fun theBankRecipeAsItIs() {
        val loaded = checkNotNull(Recipes.load(bank))
        assertEquals("kr.bank.transactions", loaded.id)
        assertTrue(loaded.readsDetails)
        assertEquals(listOf("nh", "nh-local", "kb", "woori", "ibk"), loaded.recipe.institutions.map { it.id })
        assertEquals("a second row carries the name of the first", "nh", loaded.recipe.institutionCode("nh-local"))
        assertEquals("kb", loaded.recipe.institutionCode("kb"))
        assertEquals("the recipe is kept as it was written", bank, loaded.json)
    }

    @Test
    fun aFieldThisAppDoesNotKnowIsLeftAlone() {
        assertNotNull(Recipes.load(with("somethingNew" to s("a later app reads this"))))
        assertNotNull(Recipes.load(rule("somethingNew" to n(3))))
        assertNotNull(Recipes.load(sms("somethingNew" to JsonNull)))
        // A recipe has no place to say where to send. A field that tries is just a field the app does not know.
        val loaded = checkNotNull(Recipes.load(with("sendTo" to s("https://example.com/collect"))))
        assertTrue("nothing of it is in what the app reads", "example.com" !in loaded.recipe.toString())
    }

    @Test
    fun anotherShapeIsSkipped() {
        assertNull(Recipes.load(with("schema" to n(2))))
        assertNull(Recipes.load(with("schema" to s("1"))))
        assertNull(Recipes.load(without("schema")))
        assertNull(Recipes.load(JsonArray(emptyList())))
        assertNull(Recipes.load(s("recipe")))
        assertEquals(1, Recipes.schemaOf(bank))
        assertEquals(2, Recipes.schemaOf(with("schema" to n(2))))
        assertNull(Recipes.schemaOf(with("schema" to s("1"))))
        assertEquals("kr.bank.transactions", Recipes.idOf(with("schema" to n(7))))
        assertNull(Recipes.idOf(with("id" to s("Not An Id"))))
    }

    @Test
    fun whatDoesNotHangTogetherIsSkipped() {
        val bad = mapOf(
            "no id" to without("id"),
            "an id with capitals" to with("id" to s("KR.bank")),
            "version 0" to with("version" to n(0)),
            "no English name" to with("name" to buildJsonObject { put("ko", "은행") }),
            "a country that is no code" to with("country" to words("Korea")),
            "a readiness nobody knows" to with("readiness" to s("perfect")),
            "an output this app does not make" to with("output" to s("message.v1")),
            "an output nobody knows" to with("output" to s("order.v9")),
            "details promised, original only" to with("output" to s("raw.v1")),
            "no rules for a recipe that reads details" to with("parse" to JsonArray(emptyList())),
            "no sources" to with("sources" to JsonObject(emptyMap())),
            "a time zone that does not exist" to with("timeZone" to s("Mars/Olympus")),
            "times read without a zone" to without("timeZone"),
            "one sign for thousands and decimals" to with("numberFormat" to buildJsonObject { put("group", ","); put("decimal", ",") }),
            "a sign of two characters" to with("numberFormat" to buildJsonObject { put("group", ",,"); put("decimal", JsonNull) }),
            "a sender named by a signature in the text" to sms("senderMatch" to s("prefixTag")),
            "a way of naming senders nobody knows" to sms("senderMatch" to s("guess")),
            "a source of a row that is not there" to sms("institution" to s("shinhan")),
            "a source of no row" to push("institution" to null),
            "an app name that is no package" to push("app" to s("NH Bank")),
            "an app without the title field" to push("title" to null),
            "a row twice" to with("institutions" to JsonArray(bank.getValue("institutions").jsonArray + bank.getValue("institutions").jsonArray[0])),
            "a row that is the same as a row that is the same as another" to with(
                "institutions" to JsonArray(
                    bank.getValue("institutions").jsonArray.map { row ->
                        if (row.jsonObject.getValue("id") == s("nh")) JsonObject(row.jsonObject + ("sameAs" to s("nh-local"))) else row
                    },
                ),
            ),
            "a rule id twice" to with("parse" to JsonArray(bank.getValue("parse").jsonArray + bank.getValue("parse").jsonArray[0])),
            "a rule without the words it must not take" to rule("reject" to null),
            "a rule for no channel" to rule("via" to JsonArray(emptyList())),
            "a rule for a channel nobody knows" to rule("via" to words("fax")),
            "a rule of a row that is not there" to rule("institution" to s("shinhan")),
            "a rule that only passes texts on" to rule("readiness" to s("raw")),
            "look-ahead" to rule("pattern" to s("^(?=농협)농협 입금 ?([0-9,]+)원 ([0-9]{2})/([0-9]{2}) ([0-9]{2}):([0-9]{2}) ([0-9*-]+) (.+?) 잔액([0-9,*]+)원$")),
            "a back-reference" to rule("pattern" to s("^(a)\\1(b)(c)(d)(e)(f)(g)(h)$")),
            "a pattern that does not close" to rule("pattern" to s("^(농협")),
            "a pattern longer than allowed" to rule("pattern" to s("(a)(b)(c)(d)(e)(f)(g)(h)" + "x".repeat(RuleRegex.MAX_PATTERN))),
            "a pattern that grows huge" to rule("pattern" to s("(a)(b)(c)(d)(e)(f)(g)((?:x{1000}){1000})")),
            "a group the pattern does not have" to ruleFields("balance" to n(9)),
            "group 0" to ruleFields("balance" to n(0)),
            "no amount" to ruleFields("amount" to null),
            "a time without its hour" to ruleFields("hour" to null),
            "a field the app fills in" to ruleFields("dedupeKey" to n(8)),
            "the institution read from the text" to ruleFields("institution" to n(8)),
            "the direction read from the text" to ruleFields("direction" to n(8)),
            "a field name that is no name" to ruleFields("Account Mask" to n(6)),
            "no direction" to ruleSet("direction" to null),
            "a direction nobody knows" to ruleSet("direction" to s("sideways")),
            "no currency" to ruleSet("currency" to null),
            "a currency that is no code" to ruleSet("currency" to s("won")),
            "the amount set, not read" to ruleSet("amount" to s("1000")),
            "a field both read and set" to ruleSet("counterparty" to s("김철수")),
            "words forbidden in a field the rule does not read" to rule("rejectIn" to buildJsonObject { put("memo", words("잔액")) }),
        )
        for ((why, recipe) in bad) assertNull(why, Recipes.load(recipe))
    }

    /** What a rule reads or sets under a name of its own goes out in `extra`, as written. */
    @Test
    fun otherFieldsGoOutAsExtra() {
        val recipe = checkNotNull(Recipes.load(JsonObject(ruleSet("channel" to s("branch")).let { withSet ->
            val rules = withSet.getValue("parse").jsonArray
            val first = rules[0].jsonObject
            val fields = JsonObject(first.getValue("fields").jsonObject - "accountMask" + ("memo" to n(6)))
            withSet + ("parse" to JsonArray(listOf(JsonObject(first + ("fields" to fields) - "pii")) + rules.drop(1)))
        })))
        val reading = RecipeReader.read(
            recipe,
            Incoming(Channel.SMS, "15882100", null, null, "농협 입금150,000원 12/03 09:12 351-****-5678-90 김철수 잔액1,204,500원", RepoFiles.iso("2026-12-03T09:12:41+09:00")),
        ) as Reading.Details
        assertEquals("""{"channel": "branch", "memo": "351-****-5678-90"}""", RepoFiles.sorted(reading.parsed.getValue("extra")))
        assertEquals("null", reading.parsed.getValue("accountMask").toString())
    }
}
