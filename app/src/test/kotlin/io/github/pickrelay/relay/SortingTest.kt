package io.github.pickrelay.relay

import io.github.pickrelay.recipe.Book
import io.github.pickrelay.recipe.LoadedRecipe
import io.github.pickrelay.recipe.RecipeChoices
import io.github.pickrelay.recipe.Recipes
import io.github.pickrelay.recipe.RepoFiles
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** Which recipe reads an alert, and when it goes as chosen by hand or not at all (docs/구상.md §13-1). */
class SortingTest {
    private val bank = RepoFiles.bank
    private val deposit = "농협 입금150,000원 12/03 09:12 351-****-5678-90 김철수 잔액1,204,500원"
    private val at = RepoFiles.iso("2026-12-03T09:12:30+09:00")

    /** A recipe that passes on the texts of the NH number as they are: the card recipe's file, given a sender. */
    private val passesOn: LoadedRecipe = run {
        val json = RepoFiles.json(File(RepoFiles.root, "recipes/kr/card/recipe.json"))
        val sender = buildJsonObject {
            put("from", "15882100")
            put("senderMatch", "exact")
            put("label", "농협")
            put("basis", "device")
        }
        val sources = JsonObject(json.getValue("sources").jsonObject + ("sms" to JsonArray(listOf(sender))))
        checkNotNull(Recipes.load(JsonObject(json + mapOf("id" to JsonPrimitive("kr.test.passeson"), "sources" to sources))))
    }

    private fun book(vararg recipes: LoadedRecipe) = Book(1, LocalDate.parse("2026-12-22"), recipes.toList())

    private fun useBank() = RecipeChoices.choose(bank.recipe, null, null, Way.BOTH, details = true, original = true, once = true, readsTexts = true)

    private fun usePassesOn() = RecipeChoices.chooseSources(passesOn.recipe, null, setOf("sms:15882100"), readsTexts = true)

    private fun settings(vararg uses: RecipeUse, picked: Set<String> = emptySet()) =
        Settings(texts = Reading(Mode.PICKED, picked), apps = Reading(Mode.PICKED), recipes = uses.toList())

    @Test
    fun theRecipeWhoseRuleReadsTheDetailsWinsWhereverItStands() {
        val books = book(passesOn, bank)
        for (order in listOf(listOf(usePassesOn(), useBank()), listOf(useBank(), usePassesOn()))) {
            val sorted = Sorting.text(settings(*order.toTypedArray()), books, "15882100", deposit, at) as Sorted.ByRecipe
            assertEquals(bank.id, sorted.recipe.id)
            assertNotNull(sorted.details)
        }
    }

    @Test
    fun ofRecipesThatOnlyPassOnTheFirstInThePersonsOrderIsNamed() {
        // A withdrawal: the bank recipe has no rule for it and passes it on, like the other recipe.
        val withdrawal = "농협 출금35,000원 12/06 19:20 352-****-1234-56 홍길동 잔액-91,000원"
        val books = book(bank, passesOn)
        val first = Sorting.text(settings(usePassesOn(), useBank()), books, "15882100", withdrawal, at) as Sorted.ByRecipe
        assertEquals(passesOn.id, first.recipe.id)
        assertNull(first.details)
        val other = Sorting.text(settings(useBank(), usePassesOn()), books, "15882100", withdrawal, at) as Sorted.ByRecipe
        assertEquals(bank.id, other.recipe.id)
    }

    @Test
    fun whatNoRecipeWantsGoesByHandOrNotAtAll() {
        val ad = "(광고) 12월 적금 행사 안내"
        val books = book(bank)
        assertSame(Sorted.NotKind, Sorting.text(settings(useBank()), books, "15882100", ad, at))
        assertSame(Sorted.ByHand, Sorting.text(settings(useBank(), picked = setOf("1588-2100")), books, "15882100", ad, at))
        assertSame(Sorted.ByHand, Sorting.text(settings(useBank()).copy(texts = Reading(Mode.ALL)), books, "15882100", ad, at))
        // No recipes at all (a list that could not be read yet): everything chosen by hand goes as it arrived.
        assertSame(Sorted.ByHand, Sorting.text(settings(picked = setOf("1588-2100")), null, "15882100", deposit, at))
        assertSame(Sorted.NotKind, Sorting.text(settings(useBank()), null, "15882100", deposit, at))
    }

    @Test
    fun aBankWhoseRowIsNotChosenIsNotReadByTheRecipe() {
        val woori = RecipeChoices.choose(bank.recipe, null, setOf("woori"), Way.BOTH, details = true, original = true, once = true, readsTexts = true)
        // The NH number chosen by hand: it goes as it arrived, without the recipe.
        assertSame(Sorted.ByHand, Sorting.text(settings(woori, picked = setOf("15882100")), book(bank), "15882100", deposit, at))
    }

    @Test
    fun onlyTheChosenTitlesOfAnAppGo() {
        val s = Settings(apps = Reading(Mode.PICKED, setOf("com.example.shop")), onlyTitles = mapOf("com.example.shop" to setOf("New order")))
        assertSame(Sorted.ByHand, Sorting.app(s, null, "com.example.shop", Opened("New order", "Order 1024", false), at))
        assertSame(Sorted.NotKind, Sorting.app(s, null, "com.example.shop", Opened("Sale", "Half price", false), at))
        assertSame(Sorted.NotKind, Sorting.app(s, null, "com.example.shop", Opened(null, "Half price", false), at))
        assertSame("a hidden one cannot be compared", Sorted.NotKind, Sorting.app(s, null, "com.example.shop", Opened("New order", "hidden", true), at))
        // An app without chosen titles sends all of them.
        assertSame(Sorted.ByHand, Sorting.app(s.copy(onlyTitles = emptyMap()), null, "com.example.shop", Opened("Sale", "Half price", false), at))
    }

    @Test
    fun aHiddenNotificationOfARecipesAppIsPassedOnByThatRecipe() {
        val sorted = Sorting.app(settings(useBank()), book(bank), "com.kbstar.kbbank", Opened("KB스타뱅킹", "hidden", true), at) as Sorted.ByRecipe
        assertEquals(bank.id, sorted.recipe.id)
        assertNull(sorted.details)
        assertTrue(useBank().reads(bank.recipe.sources.push.first { it.app == "com.kbstar.kbbank" }))
    }
}
