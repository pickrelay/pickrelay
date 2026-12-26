package io.github.pickyrelay.recipe

import io.github.pickyrelay.relay.Senders
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.ZoneId

/**
 * contracts/recipe/regex-vectors.json and reading-vectors.json: what the app and the parsers for servers
 * (parsers/js, parsers/python) must all work out the same. Each of them reads these files in its tests, and the
 * tests of the contracts hold the regex file to RE2 itself.
 */
class SharedVectorsTest {
    private val regex = RepoFiles.json(File(RepoFiles.root, "contracts/recipe/regex-vectors.json"))
    private val reading = RepoFiles.json(File(RepoFiles.root, "contracts/recipe/reading-vectors.json"))

    private fun JsonObject.list(key: String): List<JsonObject> = getValue(key).jsonArray.map { it.jsonObject }
    private fun JsonObject.text(key: String): String = getValue(key).jsonPrimitive.content
    private fun JsonObject.textOrNull(key: String): String? = (get(key) as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
    private fun JsonObject.flag(key: String): Boolean = getValue(key).jsonPrimitive.boolean

    /** [text] with what cannot be seen written out, for the message of a failure. */
    private fun shown(text: String): String = text.map { if (it.code in 0x20..0x7e) it.toString() else "\\u%04x".format(it.code) }.joinToString("", "\"", "\"")

    @Test
    fun patternsEveryEngineTakes() {
        val valid = regex.list("valid")
        assertTrue("only ${valid.size} patterns", valid.size > 100)
        for (v in valid) {
            val pattern = v.text("pattern")
            val compiled = try {
                RuleRegex.compile(pattern)
            } catch (e: IllegalArgumentException) {
                throw AssertionError("${shown(pattern)} is refused: ${e.message}", e)
            }
            assertEquals(shown(pattern), v.getValue("groups").jsonPrimitive.int, compiled.groupCount())
            assertEquals(shown(pattern), v.getValue("cost").jsonPrimitive.long, RuleRegex.cost(pattern))
        }
    }

    @Test
    fun patternsEveryEngineRefuses() {
        val invalid = regex.list("invalid")
        assertTrue("only ${invalid.size} patterns", invalid.size > 100)
        for (v in invalid) {
            val pattern = v.text("pattern")
            assertThrows("${shown(pattern)}: ${v.text("why")}", IllegalArgumentException::class.java) { RuleRegex.compile(pattern) }
            assertEquals(shown(pattern), v.getValue("cost").jsonPrimitive.long, RuleRegex.cost(pattern))
        }
    }

    @Test
    fun aTextFitsAPatternTheSameEverywhere() {
        var texts = 0
        var fitting = 0
        for (part in listOf("matches", "matchesOfRules", "matchesAtRandom")) {
            for (v in regex.list(part)) {
                val pattern = v.text("pattern")
                val compiled = RuleRegex.compile(pattern)
                for (t in v.list("texts")) {
                    val text = t.text("text")
                    val where = "$part: ${shown(pattern)} on ${shown(text)}"
                    val expected = (t.getValue("groups") as? JsonArray)?.map { group ->
                        (group as? JsonArray)?.let { it[0].jsonPrimitive.int to it[1].jsonPrimitive.int }
                    }
                    val matcher = compiled.matcher(text)
                    // The file counts in characters (code points); the app counts in UTF-16 units.
                    val got = if (!matcher.matches()) null else (0..matcher.groupCount()).map { group ->
                        if (matcher.start(group) < 0) null else text.codePointCount(0, matcher.start(group)) to text.codePointCount(0, matcher.end(group))
                    }
                    assertEquals(where, expected, got)
                    // A text with U+0085 gets no details in the app, whatever the pattern (RuleRegex.matchEntire).
                    assertEquals(where, got != null && '\u0085' !in text, RuleRegex.matchEntire(compiled, text) != null)
                    texts++
                    if (got != null) fitting++
                }
            }
        }
        assertTrue("only $texts texts, $fitting fitting", texts > 1000 && fitting > 500)
    }

    @Test
    fun halfACharacterIsReadAsAQuestionMark() {
        val cases = reading.list("wellFormed")
        assertTrue(cases.size > 30)
        for (v in cases) {
            val raw = v.text("raw")
            assertEquals(shown(raw), v.text("read"), RecipeText.wellFormed(raw))
            assertEquals(shown(raw), v.text("flat"), RecipeText.flatten(RecipeText.wellFormed(raw)))
            // Why the rule is this one: it is the text a server gets, since that is what writing it as UTF-8 makes of it.
            assertEquals(shown(raw), v.text("read"), String(raw.toByteArray(Charsets.UTF_8), Charsets.UTF_8))
        }
    }

    @Test
    fun aTextIsMadeOneLine() {
        val cases = reading.list("flatten")
        assertTrue(cases.size > 50)
        for (v in cases) assertEquals(shown(v.text("raw")), v.text("flat"), RecipeText.flatten(v.text("raw")))
    }

    @Test
    fun twoWaysOfWritingOneSenderAreTheSameSender() {
        val cases = reading.list("senders")
        assertTrue(cases.size > 100)
        for (v in cases) {
            val a = v.text("a")
            val b = v.text("b")
            assertEquals("${shown(a)} and ${shown(b)}", v.flag("same"), Senders.same(a, b))
            assertEquals("${shown(b)} and ${shown(a)}", v.flag("same"), Senders.same(b, a))
        }
        for (v in reading.list("international")) assertEquals(shown(v.text("from")), v.flag("international"), Senders.isInternational(v.text("from")))
    }

    @Test
    fun aNumberAsTextsWriteItIsMadeADecimal() {
        val cases = reading.list("numbers")
        assertTrue(cases.size > 50)
        for (v in cases) {
            val format = (v["format"] as? JsonObject)?.let { NumberFormat(it.textOrNull("group"), it.textOrNull("decimal")) }
            assertEquals("${shown(v.text("text"))} $format", v.textOrNull("number"), RecipeReader.number(v.text("text"), format, v.flag("signed")))
        }
    }

    @Test
    fun theTimeATextTells() {
        val cases = reading.list("moments")
        assertTrue(cases.size > 70)
        for (v in cases) {
            val read = v.getValue("read").jsonObject.mapValues { it.value.jsonPrimitive.content }
            val received = v.getValue("receivedAt").jsonPrimitive.long
            val moment = RecipeReader.moment(read, ZoneId.of(v.text("timeZone")), received)
            val where = "${v.text("timeZone")} $read received $received"
            assertEquals(where, v.textOrNull("occurredAt"), moment?.text)
            assertEquals(where, v.textOrNull("utcMinute"), moment?.utcMinute)
        }
    }

    @Test
    fun onlyNamesOfTheTimeZoneDatabaseAreTimeZones() {
        val cases = reading.list("timeZones")
        assertTrue(cases.size > 60)
        for (v in cases) {
            val name = v.text("name")
            val loaded = Recipes.load(JsonObject(RepoFiles.bankJson + ("timeZone" to JsonPrimitive(name))))
            assertEquals(shown(name), v.flag("known"), loaded != null)
        }
    }
}
