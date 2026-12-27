package io.github.pickyrelay.recipe

import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.security.PlainSecretBox
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.util.Locale

/** The list the build puts into the app: every recipe of the repository, whole, and readable by this very app. */
@RunWith(RobolectricTestRunner::class)
class BundledListTest {
    private val app = RuntimeEnvironment.getApplication()

    @After
    fun tearDown() = Relay.forgetForTests()

    @Test
    fun theAppStartsWithEveryRecipeOfTheRepository() {
        val source = RepoFiles.json(File(RepoFiles.root, "recipes/list.json"))
        val folders = source.getValue("recipes").jsonArray.map { it.jsonPrimitive.content }
        assertTrue("the repository lists recipes", folders.isNotEmpty())

        val bytes = app.assets.open(RecipeBook.ASSET).use { it.readBytes() }
        val list = assertNotNull("the list inside the app is a list", RecipeList.parse(bytes)).let { RecipeList.parse(bytes)!! }
        assertEquals(source.getValue("version").jsonPrimitive.int, list.version)
        assertEquals(source.getValue("published").jsonPrimitive.content, list.published.toString())
        assertEquals(
            "each recipe as its file has it, in the order of recipes/list.json",
            folders.map { RepoFiles.json(File(RepoFiles.root, "recipes/$it/recipe.json")) },
            list.recipes,
        )

        // What the app really starts with: nothing is skipped as unreadable.
        val book = runBlocking { Relay.forTests(app, PlainSecretBox()).recipes.read() }
        assertEquals(list.version, book.version)
        assertEquals(list.recipes.map { Recipes.idOf(it) }, book.recipes.map { it.id })
        // How far contributions got travels with the list: what recipes/list.json tells, and nothing while it tells nothing.
        val told = (source["contributions"] as? JsonObject)?.keys.orEmpty().map { it.toInt() }.toSet()
        assertEquals(told, book.contributions.keys)
        // So does what it tells about new versions (contracts/list.md §2-2).
        assertEquals((source["releases"] as? JsonObject)?.keys.orEmpty(), book.releases.keys)
        // And the examples of the countries (§2-3): every one recipes/list.json names is there, and read by this app.
        val countries = (source["examples"] as? JsonArray).orEmpty().map { it.jsonPrimitive.content.uppercase(Locale.ROOT) }.toSet()
        assertTrue("the repository names examples", countries.isNotEmpty())
        assertEquals(countries, list.examples.keys)
        assertEquals(countries, book.examples.keys)
        // Every folder with a recipe is on the list: a recipe that is only in the repository would never reach a phone.
        assertEquals(RepoFiles.recipeFolders.map { it.relativeTo(File(RepoFiles.root, "recipes")).invariantSeparatorsPath }.toSet(), folders.toSet())
    }
}
