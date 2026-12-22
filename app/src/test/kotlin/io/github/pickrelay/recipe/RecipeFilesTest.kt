package io.github.pickrelay.recipe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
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
        for (folder in RepoFiles.recipeFolders) assertNotNull("$folder", Recipes.load(RepoFiles.json(File(folder, "recipe.json"))))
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
