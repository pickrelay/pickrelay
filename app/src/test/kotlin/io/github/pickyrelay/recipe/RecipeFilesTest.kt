package io.github.pickyrelay.recipe

import com.google.re2j.PatternSyntaxException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * The recipes of this repository, read by the app's engine. Every test text next to a recipe must come out exactly as
 * written there: the same texts hold the parsers for servers to the same results (contracts/recipe/reading.md).
 */
class RecipeFilesTest {
    @Test
    fun theAppReadsEveryRecipeOfTheRepository() {
        assertTrue("recipes/ holds no recipe", RepoFiles.recipeFolders.isNotEmpty())
        for (folder in RepoFiles.recipeFolders) {
            val recipe = RepoFiles.json(File(folder, "recipe.json"))
            if (Recipes.load(recipe) == null) fail("$folder: ${whyNot(recipe)}")
        }
    }

    @Test
    fun aRecipeThatIsNotReadIsToldWhy() {
        val recipe = buildJsonObject {
            put("parse", buildJsonArray {
                add(buildJsonObject { put("id", "fine"); put("pattern", "입금([0-9,]+)원") })
                add(buildJsonObject { put("id", "named"); put("pattern", "입금(?P<amount>[0-9,]+)원") })
                add(buildJsonObject { put("id", "open"); put("pattern", "입금([0-9,]+원") })
            })
        }
        val why = whyNot(recipe)
        assertTrue(why, "rule named: " in why && "(at character 4)" in why && "rule open: " in why && "rule fine" !in why && "§5-1" in why)
        assertTrue("§9" in whyNot(buildJsonObject { put("parse", buildJsonArray { }) }))
    }

    /**
     * What to tell the one who wrote a recipe the app does not read. Most often it is a pattern with something recipes
     * may not use: each such rule is named with the reason and the place.
     */
    private fun whyNot(recipe: JsonElement): String {
        val refused = ((recipe as? JsonObject)?.get("parse") as? JsonArray).orEmpty().mapNotNull { rule ->
            val pattern = ((rule as? JsonObject)?.get("pattern") as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return@mapNotNull null
            val id = (rule["id"] as? JsonPrimitive)?.content
            try {
                RuleRegex.compile(pattern)
                null
            } catch (e: IllegalArgumentException) {
                "rule $id: ${e.message}"
            } catch (e: PatternSyntaxException) {
                "rule $id: ${e.message}"
            }
        }
        return if (refused.isEmpty()) {
            "the app does not read this recipe: contracts/recipe/reading.md §9 lists what a recipe must keep to"
        } else {
            refused.joinToString("; ") + " (contracts/recipe/reading.md §5-1 lists what a pattern may use)"
        }
    }

    @Test
    fun everyTestTextReadsAsWritten() {
        var read = 0
        for (folder in RepoFiles.recipeFolders) {
            val recipe = RepoFiles.recipe(folder)
            for (case in RepoFiles.cases(File(folder, "tests.json"))) {
                check("${recipe.id} ${case.name}", recipe, case)
                read++
            }
        }
        assertTrue("only $read texts were read", read >= 130)
    }

    /** The examples of the contract are a recipe and its texts too: the engine reads them as the contract says. */
    @Test
    fun theExamplesOfTheContractReadAsWritten() {
        val recipes = File(RepoFiles.root, "contracts/recipe/examples/valid").listFiles { f -> f.name.endsWith(".json") }.orEmpty()
            .mapNotNull { Recipes.load(RepoFiles.json(it)) }.associateBy { it.id }
        val files = File(RepoFiles.root, "contracts/recipe-tests/examples/valid").listFiles { f -> f.name.endsWith(".json") }.orEmpty()
        assertTrue("no example", files.isNotEmpty())
        for (file in files) {
            val id = RepoFiles.json(file).getValue("recipe").toString().trim('"')
            val recipe = checkNotNull(recipes[id]) { "${file.name}: no example recipe $id" }
            for (case in RepoFiles.cases(file)) check("${file.name} ${case.name}", recipe, case)
        }
    }

    /**
     * Every rule has, for each channel it reads, a text that it reads; and every recipe has texts it does not send.
     * A rule nothing proves, or a recipe never shown to leave a text alone, is not released.
     */
    @Test
    fun everyRuleIsProvenOnEveryChannelItReads() {
        for (folder in RepoFiles.recipeFolders) {
            val recipe = RepoFiles.recipe(folder)
            val cases = RepoFiles.cases(File(folder, "tests.json"))
            val proven = cases.mapNotNull { c -> c.parsed?.let { it.getValue("rule").toString().trim('"') to c.incoming.via } }.toSet()
            for (rule in recipe.recipe.parse) for (via in rule.via) assertTrue("${recipe.id}: no text shows ${rule.id} reading a $via", (rule.id to via) in proven)
            assertTrue("${recipe.id}: no text of another sender or app", cases.any { it.read == "none" })
            if (recipe.readsDetails) assertTrue("${recipe.id}: no text that goes without details", cases.any { it.read == "original" })
        }
    }

    /**
     * Half of a UTF-16 pair without its other half cannot leave the phone: it is sent as a question mark. A recipe
     * reads it as one too, so that a server reading the text it was sent gets what the phone got
     * (contracts/recipe/reading.md §1).
     */
    @Test
    fun aTextWithHalfACharacterReadsAsTheTextWithAQuestionMarkThere() {
        var read = 0
        var details = 0
        for (folder in RepoFiles.recipeFolders) {
            val recipe = RepoFiles.recipe(folder)
            for (case in RepoFiles.cases(File(folder, "tests.json"))) {
                val m = case.incoming
                val pairs = mutableListOf<Pair<Incoming, Incoming>>()
                for (half in listOf("\ud83d", "\ude42")) {
                    m.text?.let { text ->
                        // not next to another half: the two would be one character
                        val places = listOf(0, text.length / 2, text.length).filter { at -> (at == 0 || !text[at - 1].isSurrogate()) && (at == text.length || !text[at].isSurrogate()) }
                        for (at in places) pairs += m.copy(text = text.substring(0, at) + half + text.substring(at)) to m.copy(text = text.substring(0, at) + "?" + text.substring(at))
                    }
                    m.from?.let { pairs += m.copy(from = it + half) to m.copy(from = "$it?") }
                    m.title?.let { pairs += m.copy(title = it + half) to m.copy(title = "$it?") }
                }
                for ((broken, mended) in pairs) {
                    val got = RecipeReader.read(recipe, broken)
                    val wanted = RecipeReader.read(recipe, mended)
                    val name = "${recipe.id} ${case.name}"
                    assertEquals(name, RepoFiles.word(wanted), RepoFiles.word(got))
                    assertEquals(name, (wanted as? Reading.Details)?.parsed, (got as? Reading.Details)?.parsed)
                    assertEquals(name, RecipeReader.sources(recipe.recipe, mended), RecipeReader.sources(recipe.recipe, broken))
                    if (got is Reading.Details) details++
                    read++
                }
            }
        }
        assertTrue("only $read texts were read, $details with details", read > 500 && details > 50)
    }

    private fun check(name: String, recipe: LoadedRecipe, case: RepoFiles.Case) {
        val reading = RecipeReader.read(recipe, case.incoming)
        assertEquals(name, case.read, RepoFiles.word(reading))
        assertEquals(name, RepoFiles.sorted(case.parsed), RepoFiles.sorted((reading as? Reading.Details)?.parsed))
        if (reading is Reading.Details) {
            assertEquals(name, case.parsed?.get("dedupeKey"), reading.parsed["dedupeKey"])
            assertEquals("$name: the key next to the details", reading.parsed.getValue("dedupeKey").toString().trim('"').takeIf { it != "null" }, reading.dedupeKey)
        }
    }
}
