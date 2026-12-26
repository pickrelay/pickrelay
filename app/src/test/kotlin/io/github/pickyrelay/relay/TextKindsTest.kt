package io.github.pickyrelay.relay

import io.github.pickyrelay.recipe.Book
import io.github.pickyrelay.recipe.LoadedRecipe
import io.github.pickyrelay.recipe.RecipeChoices
import io.github.pickyrelay.recipe.Recipes
import io.github.pickyrelay.recipe.RepoFiles
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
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

/**
 * "Send only these texts" of one sender (screen 14): how a text is told to be of a kind, what is stored when the
 * person switches kinds, and that only the kinds that are on are sent. What a recipe sends while the person changed
 * nothing must stay exactly what it was before kinds could be chosen.
 */
class TextKindsTest {
    private val bank = RepoFiles.bank
    private val nh = "15882100"
    private val deposit = "농협 입금150,000원 12/03 09:12 351-****-5678-90 김철수 잔액1,204,500원"
    private val withdrawal = "농협 출금35,000원 12/06 19:20 352-****-1234-56 홍길동 잔액-91,000원"
    private val code = "[Web발신]\n농협 인증번호 [482913] 3분 안에 입력해 주세요"
    private val ad = "(광고) 12월 적금 행사 안내"
    private val at = RepoFiles.iso("2026-12-03T09:12:30+09:00")

    /** The card recipe's file given a sender of texts: with words to look for, or without a filter. */
    private fun withSender(id: String, from: String, include: List<String>?): LoadedRecipe {
        val json = RepoFiles.json(File(RepoFiles.root, "recipes/kr/card/recipe.json"))
        val sender = buildJsonObject {
            put("from", from)
            put("senderMatch", "exact")
            put("label", "보기")
            put("basis", "device")
            if (include != null) put("filter", buildJsonObject { put("include", buildJsonArray { include.forEach { add(JsonPrimitive(it)) } }) })
        }
        val sources = JsonObject(json.getValue("sources").jsonObject + ("sms" to JsonArray(listOf(sender))))
        return checkNotNull(Recipes.load(JsonObject(json + mapOf("id" to JsonPrimitive(id), "sources" to sources))))
    }

    private val parcels = withSender("kr.test.parcels", "15880000", listOf("배송", "도착"))
    private val passesOn = withSender("kr.test.passeson", "15881111", null)

    private fun book(vararg recipes: LoadedRecipe) = Book(1, LocalDate.parse("2026-12-22"), recipes.toList())

    private val books = book(bank, parcels, passesOn)

    private fun useBank(rows: Set<String>? = null) =
        RecipeChoices.choose(bank.recipe, null, rows, Way.BOTH, details = true, original = true, once = true, readsTexts = true)

    private fun use(recipe: LoadedRecipe) = RecipeChoices.chooseSources(recipe.recipe, null, recipe.recipe.sources.sms.map { RecipeChoices.key(it) }.toSet(), readsTexts = true)

    private fun settings(vararg uses: RecipeUse, picked: Set<String> = emptySet()) =
        Settings(texts = Reading(Mode.PICKED, picked), apps = Reading(Mode.PICKED), recipes = uses.toList())

    private fun known(s: Settings, sender: String, b: Book? = books) = TextKinds.known(s, b, sender)

    private fun now(s: Settings, sender: String) = TextKinds.now(s, known(s, sender), sender)

    private fun sorted(s: Settings, sender: String, body: String) = Sorting.text(s, books, sender, body, at)

    // ── telling the kinds ──

    @Test
    fun theBankRecipeNamesItsWordsAsMoneyInAndMoneyOut() {
        assertEquals(mapOf("입금" to Recipes.KIND_IN, "출금" to Recipes.KIND_OUT), bank.kindOfWord)
        // The names the recipe uses are the ones the screens and the settings use.
        assertEquals(TextKinds.IN, Recipes.KIND_IN)
        assertEquals(TextKinds.OUT, Recipes.KIND_OUT)
    }

    @Test
    fun theKindsOfABanksTextsAreTheFourOfTheDesign() {
        val k = known(settings(useBank()), nh)
        assertTrue(k.inUse)
        assertFalse(k.wantsAll)
        assertEquals(listOf(TextKinds.IN, TextKinds.OUT, TextKinds.CODE, TextKinds.OTHER), k.kinds)
        assertEquals(setOf(TextKinds.IN, TextKinds.OUT), k.wanted)
        assertEquals(TextKinds.IN, TextKinds.of(k, deposit))
        assertEquals(TextKinds.OUT, TextKinds.of(k, withdrawal))
        assertEquals(TextKinds.CODE, TextKinds.of(k, code))
        assertEquals(TextKinds.OTHER, TextKinds.of(k, ad))
        assertEquals(TextKinds.OTHER, TextKinds.of(k, ""))
    }

    @Test
    fun theWordThatComesFirstDecides() {
        val k = known(settings(useBank()), nh)
        assertEquals(TextKinds.OUT, TextKinds.of(k, "농협 출금 10,000원 받는 분 입금 확인"))
        assertEquals(TextKinds.IN, TextKinds.of(k, "농협 입금 10,000원 출금 계좌 352"))
        // The words are looked for in the text made one line, as the filter of the recipe does.
        assertEquals(TextKinds.IN, TextKinds.of(k, "[Web발신]\n농협\n입금\n10,000원"))
    }

    @Test
    fun whatTheRecipeWantsStaysItsKindThoughItReadsLikeACode() {
        val k = known(settings(useBank()), nh)
        val both = "농협 입금 50,000원 본인확인 123456"
        // The recipe sends this text today: it must not turn into a kind that is switched off.
        assertEquals(TextKinds.IN, TextKinds.of(k, both))
        assertEquals(TextKinds.CODE, TextKinds.of(k, "농협 본인확인 123456"))
        // To a sender no recipe names, the same text is a code.
        assertEquals(TextKinds.CODE, TextKinds.of(known(settings(), "0212345678"), both))
    }

    @Test
    fun aSenderNoRecipeReadsBorrowsTheWordsOfTheList() {
        // The NH number chosen by hand, with no recipe in use: the list still knows which words tell its texts apart.
        val byHand = settings(picked = setOf("1588-2100"))
        val k = known(byHand, "1588-2100")
        assertFalse(k.inUse)
        assertEquals(listOf(TextKinds.IN, TextKinds.OUT, TextKinds.CODE, TextKinds.OTHER), k.kinds)
        assertTrue("nothing reads it, so no recipe wants anything of it", k.wanted.isEmpty())
        assertEquals(TextKinds.OUT, TextKinds.of(k, withdrawal))
        // The same when the bank recipe is in use, but for another bank.
        val other = known(settings(useBank(setOf("woori")), picked = setOf(nh)), nh)
        assertFalse(other.inUse)
        assertEquals(TextKinds.IN, TextKinds.of(other, deposit))
    }

    @Test
    fun aSenderNoRecipeNamesHasCodesAndTheRest() {
        val k = known(settings(picked = setOf("010-1234-5678")), "010-1234-5678")
        assertEquals(listOf(TextKinds.CODE, TextKinds.OTHER), k.kinds)
        assertEquals(TextKinds.OTHER, TextKinds.of(k, deposit))
        assertEquals(TextKinds.CODE, TextKinds.of(k, code))
        // Without a recipe list nothing is known of any sender.
        assertEquals(listOf(TextKinds.CODE, TextKinds.OTHER), known(settings(useBank()), nh, null).kinds)
    }

    @Test
    fun aWordTheRecipeGivesNoKindIsAKindOfItsOwn() {
        val k = known(settings(use(parcels)), "1588-0000")
        assertEquals(listOf(TextKinds.word("배송"), TextKinds.word("도착"), TextKinds.CODE, TextKinds.OTHER), k.kinds)
        assertEquals("배송", TextKinds.wordOf(k.kinds[0]))
        assertNull(TextKinds.wordOf(TextKinds.IN))
        assertEquals(TextKinds.word("배송"), TextKinds.of(k, "상품이 배송 출발했습니다. 오늘 도착 예정"))
        assertEquals(TextKinds.word("도착"), TextKinds.of(k, "오늘 도착 예정입니다"))
        assertEquals(TextKinds.OTHER, TextKinds.of(k, "고객센터 운영 시간 안내"))
    }

    // ── what is sent right now ──

    @Test
    fun whatGoesNowIsToldAsTheSenderSortsIt() {
        // Not chosen: nothing.
        val none = now(settings(), nh)
        assertFalse(none.all || none.some || none.byRecipe)
        // Only the recipe reads it: what the recipe looks for.
        val byRecipe = now(settings(useBank()), nh)
        assertTrue(byRecipe.byRecipe && byRecipe.some)
        assertEquals(setOf(TextKinds.IN, TextKinds.OUT), byRecipe.kinds)
        // Chosen by hand too: everything.
        val byHand = now(settings(useBank(), picked = setOf(nh)), nh)
        assertTrue(byHand.all)
        assertFalse(byHand.byRecipe || byHand.some)
        // All texts: everything, of a sender no one named too.
        assertTrue(now(Settings(texts = Reading(Mode.ALL)), "0212345678").all)
        assertFalse(now(Settings(texts = Reading(Mode.ALL, skipped = setOf("0212345678"))), "02-1234-5678").all)
        // Kinds the person chose: those, whoever chose the sender.
        val chosen = now(settings(useBank(), picked = setOf(nh)).withKinds("1588-2100", setOf(TextKinds.CODE)), nh)
        assertTrue(chosen.some)
        assertFalse(chosen.all || chosen.byRecipe)
        assertEquals(setOf(TextKinds.CODE), chosen.kinds)
    }

    @Test
    fun aRecipeLineWithoutWordsWantsEveryText() {
        val s = settings(use(passesOn))
        val k = known(s, "15881111")
        assertTrue(k.inUse && k.wantsAll)
        val n = now(s, "15881111")
        assertTrue(n.all && n.byRecipe)
        assertFalse(n.some)
        assertTrue(sorted(s, "15881111", ad) is Sorted.ByRecipe)
    }

    // ── sorting ──

    @Test
    fun withNothingChangedTheRecipeSendsWhatItAlwaysSent() {
        val s = settings(useBank())
        assertNotNull((sorted(s, nh, deposit) as Sorted.ByRecipe).details)
        assertNull((sorted(s, nh, withdrawal) as Sorted.ByRecipe).details)
        assertSame(Sorted.NotKind, sorted(s, nh, code))
        assertSame(Sorted.NotKind, sorted(s, nh, ad))
        // The screen says the same: every text of a kind that is on goes, and none of a kind that is off.
        val k = known(s, nh)
        for (text in listOf(deposit, withdrawal, code, ad)) {
            assertEquals(text, TextKinds.of(k, text) in now(s, nh).kinds, sorted(s, nh, text) !is Sorted.NotKind)
        }
    }

    @Test
    fun onlyTheKindsThatAreOnGo() {
        val onlyIn = settings(useBank()).withKinds(nh, setOf(TextKinds.IN))
        assertNotNull((sorted(onlyIn, "1588-2100", deposit) as Sorted.ByRecipe).details)
        assertSame(Sorted.NotKind, sorted(onlyIn, nh, withdrawal))
        assertSame(Sorted.NotKind, sorted(onlyIn, nh, code))
        assertSame(Sorted.NotKind, sorted(onlyIn, nh, ad))
    }

    @Test
    fun aKindThatIsOnGoesAlsoWhenNoRecipeWantsIt() {
        // One-time codes are chosen like any other kind: the app does not hold them back.
        val withCodes = settings(useBank()).withKinds(nh, setOf(TextKinds.IN, TextKinds.OUT, TextKinds.CODE))
        assertSame(Sorted.ByHand, sorted(withCodes, nh, code))
        assertTrue(sorted(withCodes, nh, deposit) is Sorted.ByRecipe)
        assertSame(Sorted.NotKind, sorted(withCodes, nh, ad))
        val onlyOther = settings(useBank()).withKinds(nh, setOf(TextKinds.OTHER))
        assertSame(Sorted.ByHand, sorted(onlyOther, nh, ad))
        assertSame(Sorted.NotKind, sorted(onlyOther, nh, deposit))
    }

    @Test
    fun kindsHoldForASenderChosenByHandAndWithAllTexts() {
        // By hand, no recipe in use: "money in only" goes as it arrived.
        val byHand = settings(picked = setOf(nh)).withKinds(nh, setOf(TextKinds.IN))
        assertSame(Sorted.ByHand, sorted(byHand, nh, deposit))
        assertSame(Sorted.NotKind, sorted(byHand, nh, withdrawal))
        // All texts: the kinds chosen for one sender still hold for it, and every other sender sends everything.
        val all = Settings(texts = Reading(Mode.ALL)).withKinds(nh, setOf(TextKinds.OUT))
        assertSame(Sorted.NotKind, sorted(all, nh, deposit))
        assertSame(Sorted.ByHand, sorted(all, nh, withdrawal))
        assertSame(Sorted.ByHand, sorted(all, "0212345678", ad))
    }

    @Test
    fun withoutARecipeListNoWordIsKnownAndNothingMoreIsSent() {
        val onlyIn = settings(picked = setOf(nh)).withKinds(nh, setOf(TextKinds.IN))
        // The deposit cannot be told to be one: it is not sent, rather than sent as a kind that is off.
        assertSame(Sorted.NotKind, Sorting.text(onlyIn, null, nh, deposit, at))
    }

    // ── the switches of screen 14 ──

    @Test
    fun aSenderIsNamedOnceHoweverItIsWritten() {
        var s = settings(picked = setOf("010-1234-5678")).withKinds("010-1234-5678", setOf(TextKinds.CODE))
        s = s.withKinds("+82 10-1234-5678", setOf(TextKinds.OTHER))
        assertEquals(mapOf("+82 10-1234-5678" to setOf(TextKinds.OTHER)), s.onlyKinds)
        assertEquals(setOf(TextKinds.OTHER), s.kindsOf("01012345678"))
        assertNull(s.kindsOf("01012345679"))
        assertTrue(s.withKinds("01012345678", null).onlyKinds.isEmpty())
        assertSame(s, s.withKinds("010-9999-9999", null))
    }

    @Test
    fun turningAKindOffKeepsTheRecipeAndRemembersTheKinds() {
        val start = settings(useBank())
        val onlyIn = Choices.senderKinds(start, books, nh, setOf(TextKinds.IN))
        assertEquals(mapOf(nh to setOf(TextKinds.IN)), onlyIn.onlyKinds)
        assertEquals(start.recipes, onlyIn.recipes)
        assertTrue("it is not chosen by hand for that", onlyIn.texts.picked.isEmpty())
        // Back to the very kinds the recipe looks for: the sender is left to its recipe again, as before.
        assertEquals(start, Choices.senderKinds(onlyIn, books, "1588-2100", setOf(TextKinds.IN, TextKinds.OUT)))
    }

    @Test
    fun sendingAllTextsChoosesTheSenderByHand() {
        val start = settings(useBank()).withKinds(nh, setOf(TextKinds.IN))
        val all = Choices.senderKinds(start, books, nh, null)
        assertEquals(setOf(nh), all.texts.picked)
        assertTrue(all.onlyKinds.isEmpty())
        assertTrue(now(all, nh).all)
        assertSame(Sorted.ByHand, sorted(all, nh, ad))
        // The recipe still reads what it can.
        assertTrue(sorted(all, nh, deposit) is Sorted.ByRecipe)
        // Switched off again with what was on before: only what the recipe looks for, and not by hand any more.
        val back = Choices.senderKinds(all, books, nh, setOf(TextKinds.IN, TextKinds.OUT))
        assertEquals(settings(useBank()), back)
    }

    @Test
    fun withEveryKindOffTheSenderIsNoLongerChosen() {
        val start = settings(useBank())
        val none = Choices.senderKinds(start, books, nh, emptySet())
        assertFalse(Chooser.textChosen(none, nh))
        assertTrue(none.onlyKinds.isEmpty())
        val use = none.recipes.single()
        assertFalse(Senders.inList(nh, use.senders))
        assertTrue("the recipe remembers the no, and does not ask about the sender as something new", RecipeUse.sender(nh) in use.declined)
        // Its texts are not opened any more, whatever they say.
        assertFalse(now(none, nh).some)

        // One kind switched on again: the recipe reads the sender again, and only that kind goes.
        val codes = Choices.senderKinds(none, books, nh, setOf(TextKinds.CODE))
        assertTrue(Senders.inList(nh, codes.recipes.single().senders))
        assertEquals(setOf(TextKinds.CODE), codes.kindsOf(nh))
        assertSame(Sorted.ByHand, sorted(codes, nh, code))
        assertSame(Sorted.NotKind, sorted(codes, nh, deposit))
    }

    @Test
    fun aKindOfASenderNobodyChoseChoosesItByHand() {
        val one = Choices.senderKinds(Settings(), books, "02-1234-5678", setOf(TextKinds.OTHER))
        assertEquals(Reading(Mode.PICKED, picked = setOf("02-1234-5678")), one.texts)
        assertEquals(setOf(TextKinds.OTHER), one.kindsOf("0212345678"))
        assertSame(Sorted.ByHand, sorted(one, "0212345678", ad))
        assertSame(Sorted.NotKind, sorted(one, "0212345678", code))
        // And with all of them off it is off the list again.
        assertEquals(Reading(Mode.PICKED), Choices.senderKinds(one, books, "0212345678", emptySet()).texts)
    }

    @Test
    fun withAllTextsKindsAreKeptAndNoKindLeavesTheSenderOut() {
        val all = Settings(texts = Reading(Mode.ALL), recipes = listOf(useBank()))
        val onlyIn = Choices.senderKinds(all, books, nh, setOf(TextKinds.IN, TextKinds.OUT))
        // Not "what the recipe wants": with all texts the sender would send everything again.
        assertEquals(setOf(TextKinds.IN, TextKinds.OUT), onlyIn.kindsOf(nh))
        assertTrue(onlyIn.texts.skipped.isEmpty())
        val none = Choices.senderKinds(onlyIn, books, nh, emptySet())
        assertEquals(setOf(nh), none.texts.skipped)
        assertTrue(none.onlyKinds.isEmpty())
        val back = Choices.senderKinds(none, books, nh, null)
        assertTrue(back.texts.skipped.isEmpty())
        assertTrue(now(back, nh).all)
    }

    @Test
    fun theSwitchOfTheListIsAboutTheWholeSender() {
        val kinds = settings(picked = setOf(nh)).withKinds(nh, setOf(TextKinds.IN))
        // Off: the kinds go with it. On again: every text, as the line says.
        val off = Choices.sender(kinds, "1588-2100", false)
        assertTrue(off.onlyKinds.isEmpty())
        val on = Choices.sender(off, nh, true)
        assertTrue(on.onlyKinds.isEmpty())
        assertTrue(now(on, nh).all)
    }

    // ── kinds stay only with a sender that is chosen ──

    @Test
    fun kindsGoWithTheLastRecipeThatReadTheSender() {
        val s = settings(useBank(), picked = setOf("15885000"))
            .withKinds(nh, setOf(TextKinds.IN))
            .withKinds("15885000", setOf(TextKinds.OUT))
        val removed = RecipeChoices.remove(s, bank.id)
        // The sender chosen by hand keeps its kinds; the one only the recipe read loses them.
        assertEquals(mapOf("15885000" to setOf(TextKinds.OUT)), removed.onlyKinds)
        // Put in use again, the recipe sends what it looks for: the old kinds do not come back.
        val again = RecipeChoices.put(removed, useBank())
        assertNull(again.kindsOf(nh))
        assertEquals(setOf(TextKinds.IN, TextKinds.OUT), now(again, nh).kinds)
    }

    @Test
    fun kindsLeftFromWhenAllTextsWereSentDoNotComeBackWithARecipe() {
        // With all texts, one sender was cut down to codes. Then texts were set to "only chosen", without that sender.
        val left = Settings(texts = Reading(Mode.PICKED), apps = Reading(Mode.PICKED)).copy(onlyKinds = mapOf(nh to setOf(TextKinds.CODE)))
        val withRecipe = RecipeChoices.put(left, useBank())
        assertTrue(withRecipe.onlyKinds.isEmpty())
        assertTrue(now(withRecipe, nh).byRecipe)
        assertSame(Sorted.NotKind, sorted(withRecipe, nh, code))
    }

    @Test
    fun whileTextsAreOffOrAllNoKindsAreForgotten() {
        val kinds = mapOf(nh to setOf(TextKinds.IN))
        val off = Settings(texts = Reading(Mode.OFF, picked = setOf(nh)), onlyKinds = kinds)
        assertSame(off, RecipeChoices.tidyKinds(off))
        val all = Settings(texts = Reading(Mode.ALL), onlyKinds = kinds)
        assertSame(all, RecipeChoices.tidyKinds(all))
        val picked = Settings(texts = Reading(Mode.PICKED, picked = setOf("1588-2100")), onlyKinds = kinds)
        assertSame(picked, RecipeChoices.tidyKinds(picked))
        assertTrue(RecipeChoices.tidyKinds(picked.copy(texts = Reading(Mode.PICKED))).onlyKinds.isEmpty())
    }
}
