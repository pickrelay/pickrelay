package io.github.pickyrelay.relay

import io.github.pickyrelay.recipe.Book
import io.github.pickyrelay.recipe.LoadedRecipe
import io.github.pickyrelay.recipe.RecipeChoices
import io.github.pickyrelay.recipe.Recipes
import io.github.pickyrelay.recipe.RepoFiles
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    /**
     * A recipe that passes on the notifications of the apps of [lines]: the card recipe's file with other apps. A line
     * is an app with the title it reads (null for every title) and the words its filter looks for and leaves out.
     */
    private fun passesOnApps(vararg lines: Line): LoadedRecipe {
        val json = RepoFiles.json(File(RepoFiles.root, "recipes/kr/card/recipe.json"))
        val first = json.getValue("sources").jsonObject.getValue("push").jsonArray.first().jsonObject
        val apps = lines.map { line ->
            val filter = buildJsonObject {
                line.include?.let { words -> put("include", JsonArray(words.map(::JsonPrimitive))) }
                line.exclude?.let { words -> put("exclude", JsonArray(words.map(::JsonPrimitive))) }
            }
            val changed = mapOf(
                "app" to JsonPrimitive(line.app),
                "title" to (line.title?.let(::JsonPrimitive) ?: JsonNull),
            ) + if (filter.isEmpty()) emptyMap() else mapOf("filter" to filter)
            JsonObject(first + changed)
        }
        val sources = JsonObject(json.getValue("sources").jsonObject + ("push" to JsonArray(apps)))
        return checkNotNull(Recipes.load(JsonObject(json + mapOf("id" to JsonPrimitive("kr.test.apps"), "sources" to sources))))
    }

    private class Line(val app: String, val title: String? = null, val include: List<String>? = null, val exclude: List<String>? = null)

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
    fun ofAnAppOnlyARecipeBringsOnlyWhatTheRecipeReadsGoesAndItIsKnownWhenThatIsNotAll() {
        val books = book(bank)
        val s = settings(useBank())
        val ad = Opened("이벤트", "(광고) 12월 적금 행사 안내", false)
        // The recipe looks for words in the notifications of the one app, and takes every notification of the other.
        val kb = "com.kbstar.kbbank"
        val nh = "nh.smart.banking"
        assertTrue(Sorting.appOnlyByRecipe(s, books, kb))
        assertSame(Sorted.NotKind, Sorting.app(s, books, kb, ad, at))
        assertTrue(Sorting.app(s, books, kb, Opened("KB스타뱅킹", "입금 10,000원", false), at) is Sorted.ByRecipe)
        assertFalse(Sorting.appOnlyByRecipe(s, books, nh))
        assertTrue(Sorting.app(s, books, nh, ad, at) is Sorted.ByRecipe)

        // Chosen by hand as well, or with every app sent, the rest goes as it arrived: all of the app is all of it.
        val byHand = s.copy(apps = Reading(Mode.PICKED, setOf(kb)))
        assertFalse(Sorting.appOnlyByRecipe(byHand, books, kb))
        assertSame(Sorted.ByHand, Sorting.app(byHand, books, kb, ad, at))
        assertFalse(Sorting.appOnlyByRecipe(s.copy(apps = Reading(Mode.ALL)), books, kb))

        // A bank whose row is not chosen is not read by the recipe: its app is not sent, and nothing is said of it.
        val woori = RecipeChoices.choose(bank.recipe, null, setOf("woori"), Way.BOTH, details = true, original = true, once = true, readsTexts = true)
        assertFalse(Sorting.appOnlyByRecipe(settings(woori), books, kb))
        assertTrue(Sorting.appOnlyByRecipe(settings(woori), books, "com.wooribank.smart.npib"))

        // Nor of an app that is not sent, nor before the recipes are read.
        assertFalse(Sorting.appOnlyByRecipe(settings(), books, kb))
        assertFalse(Sorting.appOnlyByRecipe(s.copy(apps = Reading(Mode.OFF)), books, kb))
        assertFalse(Sorting.appOnlyByRecipe(s, null, kb))
    }

    @Test
    fun aLineThatLeavesWordsOutOrReadsOneTitleDoesNotTakeAllOfItsApp() {
        val recipe = passesOnApps(
            Line("com.example.leavesout", exclude = listOf("광고")),
            Line("com.example.onetitle", title = "입출금 알림"),
            // Two lines of one app: the second takes what the first does not want.
            Line("com.example.twolines", include = listOf("입금")),
            Line("com.example.twolines"),
            Line("com.example.plain"),
        )
        val apps = recipe.recipe.sources.push.map { it.app }.toSet()
        val s = settings(RecipeUse(id = recipe.id, way = Way.APPS, apps = apps))
        val books = book(recipe)
        assertTrue(Sorting.appOnlyByRecipe(s, books, "com.example.leavesout"))
        assertSame(Sorted.NotKind, Sorting.app(s, books, "com.example.leavesout", Opened("Shop", "(광고) 오늘만 반값", false), at))
        assertTrue(Sorting.appOnlyByRecipe(s, books, "com.example.onetitle"))
        assertSame(Sorted.NotKind, Sorting.app(s, books, "com.example.onetitle", Opened("이벤트", "오늘만 반값", false), at))
        assertFalse(Sorting.appOnlyByRecipe(s, books, "com.example.twolines"))
        assertTrue(Sorting.app(s, books, "com.example.twolines", Opened("이벤트", "오늘만 반값", false), at) is Sorted.ByRecipe)
        assertFalse(Sorting.appOnlyByRecipe(s, books, "com.example.plain"))
    }

    @Test
    fun whetherAllOfARecipesAppGoesIsToldAsTheSenderDecidesIt() {
        // Every app of every recipe of this repository, brought by its recipe alone. A notification that every filter
        // of the app turns away (none of the words they look for, all of the words they leave out, a title no line
        // names) goes exactly when all of the app is said to go.
        var asked = 0
        for (folder in RepoFiles.recipeFolders) {
            val recipe = RepoFiles.recipe(folder)
            val lines = recipe.recipe.sources.push
            val apps = lines.map { it.app }.toSet()
            val s = settings(RecipeUse(id = recipe.id, way = Way.APPS, apps = apps))
            for (app in apps) {
                val leftOut = lines.filter { it.app == app }.flatMap { it.filter?.exclude.orEmpty() }
                val unwanted = Opened("A title no recipe names", (listOf("zz") + leftOut).joinToString(" "), false)
                val goes = Sorting.app(s, book(recipe), app, unwanted, at) !is Sorted.NotKind
                assertEquals("${recipe.id} · $app", !goes, Sorting.appOnlyByRecipe(s, book(recipe), app))
                asked++
            }
        }
        assertTrue("the recipes of this repository read apps", asked > 0)
    }

    @Test
    fun aHiddenNotificationOfARecipesAppIsPassedOnByThatRecipe() {
        val sorted = Sorting.app(settings(useBank()), book(bank), "com.kbstar.kbbank", Opened("KB스타뱅킹", "hidden", true), at) as Sorted.ByRecipe
        assertEquals(bank.id, sorted.recipe.id)
        assertNull(sorted.details)
        assertTrue(useBank().reads(bank.recipe.sources.push.first { it.app == "com.kbstar.kbbank" }))
    }
}
