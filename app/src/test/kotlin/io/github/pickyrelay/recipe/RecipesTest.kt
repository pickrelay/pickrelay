package io.github.pickyrelay.recipe

import kotlinx.serialization.json.Json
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

    /** A value exactly as a file would write it: `1.0`, `1e0`, `2147483648`. */
    private fun written(json: String) = Json.parseToJsonElement(json)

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
            "an id with a line break" to with("id" to s("kr.bank\n")),
            "version 0" to with("version" to n(0)),
            "a version that is a text" to with("version" to s("1")),
            "a version that is no whole number" to with("version" to written("1.5")),
            "a version written with a dot" to with("version" to written("1.0")),
            "a version written with an exponent" to with("version" to written("1e0")),
            "a version too big for the app" to with("version" to written("2147483648")),
            "no English name" to with("name" to buildJsonObject { put("ko", "은행") }),
            "an English name of blanks" to with("name" to buildJsonObject { put("en", " \u3000") }),
            "a name that is no text" to with("name" to buildJsonObject { put("en", "Bank"); put("ko", 3) }),
            "a country that is no code" to with("country" to words("Korea")),
            "countries that are no list" to with("country" to s("KR")),
            "no category" to without("category"),
            "a readiness nobody knows" to with("readiness" to s("perfect")),
            "an output this app does not make" to with("output" to s("message.v1")),
            "an output nobody knows" to with("output" to s("order.v9")),
            "details promised, original only" to with("output" to s("raw.v1")),
            "no rules for a recipe that reads details" to with("parse" to JsonArray(emptyList())),
            "no rules field" to without("parse"),
            "no sources" to with("sources" to JsonObject(emptyMap())),
            "sources that are no lists" to with("sources" to JsonObject(bank.getValue("sources").jsonObject + ("sms" to JsonNull))),
            "rows that are no list" to with("institutions" to JsonNull),
            "a time zone that does not exist" to with("timeZone" to s("Mars/Olympus")),
            "a time zone in small letters" to with("timeZone" to s("asia/seoul")),
            "a second name of a time zone in small letters" to with("timeZone" to s("Asia/kolkata")),
            "a time zone written as an offset" to with("timeZone" to s("UTC+9")),
            "a short name of a time zone" to with("timeZone" to s("JST")),
            "a time zone outside the continents and oceans" to with("timeZone" to s("Etc/GMT+9")),
            "times read without a zone" to without("timeZone"),
            "one sign for thousands and decimals" to with("numberFormat" to buildJsonObject { put("group", ","); put("decimal", ",") }),
            "a sign of two characters" to with("numberFormat" to buildJsonObject { put("group", ",,"); put("decimal", JsonNull) }),
            "a number format without its decimal sign" to with("numberFormat" to buildJsonObject { put("group", ",") }),
            "a sender named by a signature in the text" to sms("senderMatch" to s("prefixTag")),
            "a way of naming senders nobody knows" to sms("senderMatch" to s("guess")),
            "a sender of blanks" to sms("from" to s("  ")),
            "a source of a row that is not there" to sms("institution" to s("shinhan")),
            "a source of no row" to push("institution" to null),
            "a source with a readiness nobody knows" to sms("readiness" to s("perfect")),
            "a filter that is a word" to sms("filter" to s("입금")),
            "a filter whose words are no list" to sms("filter" to buildJsonObject { put("include", "입금") }),
            "an app name that is no package" to push("app" to s("NH Bank")),
            "an app without the title field" to push("title" to null),
            "an app whose title is a number" to push("title" to n(5)),
            "a source without where it is known from" to push("basis" to null),
            "a row twice" to with("institutions" to JsonArray(bank.getValue("institutions").jsonArray + bank.getValue("institutions").jsonArray[0])),
            "a row whose id is no id" to with("institutions" to JsonArray(listOf(JsonObject(bank.getValue("institutions").jsonArray[0].jsonObject + ("id" to s("NH")))) + bank.getValue("institutions").jsonArray.drop(1))),
            "a row that is the same as itself" to with("institutions" to JsonArray(listOf(JsonObject(bank.getValue("institutions").jsonArray[0].jsonObject + ("sameAs" to s("nh")))) + bank.getValue("institutions").jsonArray.drop(1))),
            "a row that is the same as a row that is not there" to with("institutions" to JsonArray(listOf(JsonObject(bank.getValue("institutions").jsonArray[0].jsonObject + ("sameAs" to s("shinhan")))) + bank.getValue("institutions").jsonArray.drop(1))),
            "a row that is the same as a row that is the same as another" to with(
                "institutions" to JsonArray(
                    bank.getValue("institutions").jsonArray.map { row ->
                        if (row.jsonObject.getValue("id") == s("nh")) JsonObject(row.jsonObject + ("sameAs" to s("nh-local"))) else row
                    },
                ),
            ),
            "a rule id twice" to with("parse" to JsonArray(bank.getValue("parse").jsonArray + bank.getValue("parse").jsonArray[0])),
            "a rule without the words it must not take" to rule("reject" to null),
            "a rule whose words are no texts" to rule("reject" to JsonArray(listOf(n(1)))),
            "a rule version that is a text" to rule("version" to s("1")),
            "a rule version written with a dot" to rule("version" to written("1.0")),
            "a rule without a pattern" to rule("pattern" to null),
            "a rule for no channel" to rule("via" to JsonArray(emptyList())),
            "a rule for a channel nobody knows" to rule("via" to words("fax")),
            "a rule of a row that is not there" to rule("institution" to s("shinhan")),
            "a rule that only passes texts on" to rule("readiness" to s("raw")),
            "look-ahead" to rule("pattern" to s("^(?=농협)농협 입금 ?([0-9,]+)원 ([0-9]{2})/([0-9]{2}) ([0-9]{2}):([0-9]{2}) ([0-9*-]+) (.+?) 잔액([0-9,*]+)원$")),
            "a back-reference" to rule("pattern" to s("^(a)\\1(b)(c)(d)(e)(f)(g)(h)$")),
            "a pattern that does not close" to rule("pattern" to s("^(농협")),
            "a pattern longer than allowed" to rule("pattern" to s("(a)(b)(c)(d)(e)(f)(g)(h)" + "x".repeat(RuleRegex.MAX_PATTERN))),
            "a pattern that grows huge" to rule("pattern" to s("(a)(b)(c)(d)(e)(f)(g)((?:x{1000}){1000})")),
            "a pattern that repeats what can be empty" to rule("pattern" to s("(a)(b)(c)(d)(e)(f)(g)((?:h*)*)")),
            "a pattern with a named group" to rule("pattern" to s("(?P<a>a)(b)(c)(d)(e)(f)(g)(h)")),
            "a pattern that repeats a piece no times" to rule("pattern" to s("(a)(b)(c)(d)(e)(f)(g)(h)x{0}")),
            "a group the pattern does not have" to ruleFields("balance" to n(9)),
            "group 0" to ruleFields("balance" to n(0)),
            "a group named by a text" to ruleFields("balance" to s("8")),
            "a group written with a dot" to ruleFields("balance" to written("8.0")),
            "no fields" to rule("fields" to JsonObject(emptyMap())),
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
            "a field set to a number" to ruleSet("channel" to n(5)),
            "nothing set" to rule("set" to JsonNull),
            "words forbidden in a field the rule does not read" to rule("rejectIn" to buildJsonObject { put("memo", words("잔액")) }),
            "words forbidden that are no list" to rule("rejectIn" to buildJsonObject { put("counterparty", "잔액") }),
            "half a character in the name" to with("name" to buildJsonObject { put("en", "Bank\ude42") }),
            "half a character in a word of a filter" to sms("filter" to buildJsonObject { put("include", words("입금\ud83d")) }),
            "half a character in what a rule sets" to ruleSet("memo" to s("a\ude42")),
            "half a character in a field this app does not know" to with("later" to s("\ud83d")),
            "half a character in the name of a field this app does not know" to with("later" to buildJsonObject { put("a\ud83d", 1) }),
        )
        for ((why, recipe) in bad) assertNull(why, Recipes.load(recipe))
        // A whole character written as its two halves is a character like any other.
        assertNotNull(Recipes.load(with("name" to buildJsonObject { put("en", "Bank \ud83d\ude42") })))
        assertNotNull(Recipes.load(with("later" to buildJsonObject { put("\ud83d\ude42", "\ud83d\ude42") })))
    }

    /** In a recipe without rows the sources say which institution a text is of, and a rule may name the one it is for. */
    @Test
    fun aRecipeWithoutRowsNamesTheInstitutionAtItsSources() {
        fun of(part: JsonObject, institution: JsonElement?) =
            if (institution == null) JsonObject(part - "institution") else JsonObject(part + ("institution" to institution))
        fun withoutRows(ofSource: JsonElement?, ofRule: JsonElement?): JsonObject {
            val source = of(bank.getValue("sources").jsonObject.getValue("sms").jsonArray[0].jsonObject, ofSource)
            val first = of(bank.getValue("parse").jsonArray[0].jsonObject, ofRule)
            val sources = JsonObject(mapOf("sms" to JsonArray(listOf(source))))
            return JsonObject(bank - "institutions" + ("sources" to sources) + ("parse" to JsonArray(listOf(first))))
        }
        fun read(recipe: JsonObject) = RecipeReader.read(
            checkNotNull(Recipes.load(recipe)),
            Incoming(Channel.SMS, "15882100", null, null, "농협 입금150,000원 12/03 09:12 351-****-5678-90 김철수 잔액1,204,500원", RepoFiles.iso("2026-12-03T09:12:41+09:00")),
        )
        assertEquals(s("exbank"), (read(withoutRows(s("exbank"), s("exbank"))) as Reading.Details).parsed.getValue("institution"))
        assertEquals("a rule for every source takes the name of the source", s("exbank"), (read(withoutRows(s("exbank"), null)) as Reading.Details).parsed.getValue("institution"))
        assertEquals("a rule of another institution is not asked", Reading.Original, read(withoutRows(s("exbank"), s("other"))))
        assertEquals("nobody names the institution: no details", Reading.Original, read(withoutRows(null, null)))
        for (notAnId in listOf(s("NH"), s(""), s("nh bank"), s("농협"), s("n".repeat(41)), n(5))) {
            assertNull("rule: $notAnId", Recipes.load(withoutRows(s("exbank"), notAnId)))
            assertNull("source: $notAnId", Recipes.load(withoutRows(notAnId, null)))
        }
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
