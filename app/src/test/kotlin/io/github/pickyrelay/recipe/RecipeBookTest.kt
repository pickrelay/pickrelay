package io.github.pickyrelay.recipe

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Which list the app uses: the one it was built with, until a newer one signed by the maintainer arrives. */
class RecipeBookTest {
    @get:Rule val folder = TemporaryFolder()

    private val keys = ListKeys()
    private val bank = RepoFiles.bankJson
    private val card = RepoFiles.json(File(RepoFiles.root, "recipes/kr/card/recipe.json"))
    private val chat = RepoFiles.json(File(RepoFiles.root, "recipes/global/messenger/recipe.json"))

    private fun with(recipe: JsonObject, vararg kv: Pair<String, Any>) =
        JsonObject(recipe + kv.map { (k, v) -> k to if (v is Int) JsonPrimitive(v) else JsonPrimitive(v.toString()) })

    private val file by lazy { File(folder.root, "recipes/list.json") }

    private fun book(bundled: ByteArray = ListKeys.list(1, listOf(bank, card)), publicKeys: List<String> = listOf(keys.publicKey)) =
        RecipeBook({ bundled }, file, publicKeys)

    @Test
    fun startsWithTheListBuiltIntoTheApp() = runTest {
        val book = book()
        assertNull("nothing is read before it is asked for", book.book.value)
        val read = book.read()
        assertEquals(1, read.version)
        assertEquals("2026-12-22", read.published.toString())
        assertEquals(listOf("kr.bank.transactions", "kr.card.payments"), read.recipes.map { it.id })
        assertNotNull(read["kr.card.payments"])
        assertNull(read["global.messenger.chat"])
        assertTrue("nothing is written until a list is downloaded", !file.exists())
    }

    @Test
    fun aNewerSignedListReplacesIt() = runTest {
        val book = book()
        val newer = keys.file(ListKeys.list(2, listOf(chat, bank)))
        assertEquals(RecipeBook.Taken.NEW, book.take(newer))
        assertEquals(2, book.book.value!!.version)
        assertEquals("the order is the order of the list", listOf("global.messenger.chat", "kr.bank.transactions"), book.book.value!!.recipes.map { it.id })
        assertEquals("a recipe that is no longer listed is gone", null, book.book.value!!["kr.card.payments"])
        // The next start of the app reads the same list again.
        assertEquals(2, book().read().version)
        assertEquals(listOf("global.messenger.chat", "kr.bank.transactions"), book().read().recipes.map { it.id })
    }

    @Test
    fun anOlderOrUnsignedListChangesNothing() = runTest {
        val book = book(bundled = ListKeys.list(5, listOf(bank)))
        assertEquals(RecipeBook.Taken.NOT_NEWER, book.take(keys.file(ListKeys.list(5, listOf(card)))))
        assertEquals(RecipeBook.Taken.NOT_NEWER, book.take(keys.file(ListKeys.list(4, listOf(card)))))
        assertEquals(RecipeBook.Taken.REFUSED, book.take(ListKeys().file(ListKeys.list(9, listOf(card)))))
        assertEquals(RecipeBook.Taken.REFUSED, book.take(ListKeys.list(9, listOf(card))))
        assertEquals(RecipeBook.Taken.REFUSED, book.take(keys.file("not a list".toByteArray())))
        assertEquals(5, book.book.value!!.version)
        assertEquals(listOf("kr.bank.transactions"), book.book.value!!.recipes.map { it.id })
        assertTrue("nothing of them is stored", !file.exists())
        // Once a list was taken, an older one that is really the maintainer's cannot bring the app back.
        assertEquals(RecipeBook.Taken.NEW, book.take(keys.file(ListKeys.list(7, listOf(bank, card)))))
        assertEquals(RecipeBook.Taken.NOT_NEWER, book.take(keys.file(ListKeys.list(6, listOf(bank)))))
        assertEquals(7, book.book.value!!.version)
    }

    @Test
    fun anAppWithoutKeysKeepsItsOwnList() = runTest {
        val book = book(publicKeys = emptyList())
        assertEquals(RecipeBook.Taken.REFUSED, book.take(keys.file(ListKeys.list(2, listOf(chat)))))
        assertEquals(1, book.read().version)
    }

    /** After an update of the app, the list built into the new app may be the newer one. */
    @Test
    fun theHigherNumberWinsBetweenTheAppAndTheDownload() = runTest {
        assertEquals(RecipeBook.Taken.NEW, book().take(keys.file(ListKeys.list(3, listOf(bank)))))
        assertEquals("the app was updated: its own list is newer", 4, book(bundled = ListKeys.list(4, listOf(card))).read().version)
        assertEquals("the app's own list is older", 3, book(bundled = ListKeys.list(2, listOf(card))).read().version)
        assertEquals("the same number: the one built into the app", listOf("kr.card.payments"), book(bundled = ListKeys.list(3, listOf(card))).read().recipes.map { it.id })
    }

    /** The stored file is checked again whenever it is read. */
    @Test
    fun aStoredListThatNoLongerPassesIsNotUsed() = runTest {
        assertEquals(RecipeBook.Taken.NEW, book().take(keys.file(ListKeys.list(3, listOf(chat)))))
        assertEquals("a later app without that key", 1, book(publicKeys = listOf(ListKeys().publicKey)).read().version)
        assertEquals("with the key it is still there", 3, book().read().version)
        // One letter of the stored download changed: it is still Base64 and still JSON, but no longer what was signed.
        val text = file.readText()
        val at = text.indexOf("\"file\":\"") + 200
        file.writeText(text.substring(0, at) + (if (text[at] == 'A') 'B' else 'A') + text.substring(at + 1))
        assertEquals("changed on the disk", 1, book().read().version)
        file.writeText(text)
        assertEquals(3, book().read().version)
        file.writeText("{")
        assertEquals("broken on the disk", 1, book().read().version)
        file.writeText("""{"file":"!!!","copies":{}}""")
        assertEquals(1, book().read().version)
    }

    /**
     * A recipe this app cannot read is skipped by itself, and the others of the list go on working. When a recipe in
     * use comes in a shape this app does not know, the app goes on with the copy it read before.
     */
    @Test
    fun aRecipeThisAppCannotReadIsSkippedOrKeptAsItWas() = runTest {
        val book = book()
        val newShape = with(bank, "schema" to 2, "version" to 9)
        assertEquals(RecipeBook.Taken.NEW, book.take(keys.file(ListKeys.list(2, listOf(newShape, with(chat, "schema" to 2), card)))))
        val now = book.book.value!!
        assertEquals("the bank recipe goes on as it was, the new one of another shape is skipped", listOf("kr.bank.transactions", "kr.card.payments"), now.recipes.map { it.id })
        assertEquals(1, now["kr.bank.transactions"]!!.recipe.version)
        // The same after the app starts again.
        assertEquals(1, book().read()["kr.bank.transactions"]!!.recipe.version)
        // A later list still does not come in a shape this app reads: the same copy goes on.
        assertEquals(RecipeBook.Taken.NEW, book.take(keys.file(ListKeys.list(3, listOf(with(newShape, "version" to 10), card)))))
        assertEquals(1, book.book.value!!["kr.bank.transactions"]!!.recipe.version)
        assertEquals(1, book().read()["kr.bank.transactions"]!!.recipe.version)
        // A list that drops the recipe ends it, kept copy or not.
        assertEquals(RecipeBook.Taken.NEW, book.take(keys.file(ListKeys.list(4, listOf(card)))))
        assertNull(book.book.value!!["kr.bank.transactions"])
        assertNull(book().read()["kr.bank.transactions"])
    }

    /** A list may carry one recipe once for every shape, so that older apps keep a copy they can read. */
    @Test
    fun ofSeveralShapesTheAppTakesTheHighestItReads() = runTest {
        val book = book()
        val forLaterApps = with(bank, "schema" to 2, "version" to 9)
        val forThisApp = with(bank, "version" to 8)
        assertEquals(RecipeBook.Taken.NEW, book.take(keys.file(ListKeys.list(2, listOf(forLaterApps, forThisApp, card)))))
        assertEquals(listOf("kr.bank.transactions", "kr.card.payments"), book.book.value!!.recipes.map { it.id })
        assertEquals(8, book.book.value!!["kr.bank.transactions"]!!.recipe.version)
    }
}
