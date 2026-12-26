package io.github.pickyrelay.give

import io.github.pickyrelay.recipe.Book
import io.github.pickyrelay.recipe.RepoFiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class GivingTest {
    /** The recipes of the repository: banks, cards, and the messenger recipe that reads KakaoTalk. */
    private val book = Book(1, LocalDate.parse("2026-12-22"), RepoFiles.recipeFolders.map(RepoFiles::recipe))

    private val bankApp = book.recipes.first { it.id == "kr.bank.transactions" }.recipe.sources.push.first().app
    private val messenger = book.recipes.first { it.recipe.category == "messages" }.recipe.sources.push.first().app

    @Test
    fun aConversationWithPeopleIsNeverOffered() {
        // The app said it is one.
        assertEquals(GiveNo.CHAT, Giving.refusal(book, "com.example.chat", "Dana", "See you at seven", chat = true))
        assertEquals(GiveNo.CHAT, Giving.refusal(null, "com.example.chat", "Dana", "See you at seven", chat = true))
        // A recipe for conversations reads the app: whatever the app says about one notification.
        assertEquals(GiveNo.CHAT, Giving.refusal(book, messenger, "CJ대한통운", "상품이 도착할 예정입니다", chat = false))
        assertEquals(GiveNo.CHAT, Giving.refusal(book, messenger, null, "상품이 도착할 예정입니다", chat = true))
    }

    @Test
    fun whatIsNoConversationIsOffered() {
        assertNull(Giving.refusal(book, "com.example.shop", "Order", "Your order has shipped", chat = false))
        assertNull(Giving.refusal(null, "com.example.shop", "Order", "Your order has shipped", chat = false))
        // A bank's app that files its notices under messages: a recipe of another kind reads it, so it is none.
        assertNull(Giving.refusal(book, bankApp, "입금", "입금 58,214원 잔액 901,337원", chat = true))
    }

    @Test
    fun anAppShowsConversationsWhenARecipeOrTheAppItselfSaysSo() {
        // A messenger that a recipe for conversations reads, whatever one of its notifications came as.
        assertTrue(Giving.showsConversations(book, messenger, chat = false))
        // An app of a recipe of another kind: a bank that files its notices under messages shows none.
        assertFalse(Giving.showsConversations(book, bankApp, chat = true))
        // No recipe reads it: the app itself says it.
        assertTrue(Giving.showsConversations(book, "com.example.chat", chat = true))
        assertFalse(Giving.showsConversations(book, "com.example.shop", chat = false))
        assertTrue(Giving.showsConversations(null, "com.example.chat", chat = true))
        assertFalse(Giving.showsConversations(null, messenger, chat = false))
    }

    @Test
    fun aChannelARecipeNamesByItsTitleIsOffered() {
        // No recipe names a title today; this is one that does, in a messenger app.
        val json = RepoFiles.json(java.io.File(RepoFiles.root, "recipes/global/messenger/recipe.json"))
        val text = json.toString().replaceFirst("\"title\":null", "\"title\":\"Example Parcel\"")
        assertTrue("the messenger recipe names every title", text != json.toString())
        val named = checkNotNull(io.github.pickyrelay.recipe.Recipes.load(kotlinx.serialization.json.Json.parseToJsonElement(text) as kotlinx.serialization.json.JsonObject))
        val withChannel = Book(2, LocalDate.parse("2026-12-23"), listOf(named))
        assertNull(Giving.refusal(withChannel, messenger, "Example Parcel", "Your parcel arrives today", chat = true))
        assertEquals(GiveNo.CHAT, Giving.refusal(withChannel, messenger, "Dana", "See you at seven", chat = true))
        assertEquals(GiveNo.CHAT, Giving.refusal(withChannel, messenger, null, "See you at seven", chat = false))
    }

    @Test
    fun aOneTimeCodeIsNeverOffered() {
        assertEquals(GiveNo.CODE, Giving.refusal(book, "com.example.shop", "Example", "[Example] 인증번호 [482913]를 입력해 주세요", chat = false))
        assertEquals(GiveNo.CODE, Giving.refusal(book, bankApp, "인증번호 안내", "482913", chat = false))
        assertTrue(Giving.isOneTimeCode(null, "Your verification code is 4829"))
        assertTrue(Giving.isOneTimeCode("OTP", "Use 48291377 to sign in"))
        assertTrue(Giving.isOneTimeCode(null, "G-482913 is your Example security code"))
        // A code is named but none is there; digits are there but no code is named; too few or too many digits.
        assertFalse(Giving.isOneTimeCode(null, "OTP 등록이 완료되었습니다"))
        assertFalse(Giving.isOneTimeCode(null, "입금 58,214원 승인번호 30418822"))
        assertFalse(Giving.isOneTimeCode(null, "인증번호 123"))
        assertFalse(Giving.isOneTimeCode(null, "인증번호 123456789"))
        // A conversation is told first.
        assertEquals(GiveNo.CHAT, Giving.refusal(book, "com.example.chat", "Dana", "인증번호 482913", chat = true))
    }

    @Test
    fun whatARecipeReadsAsANameIsAHint() {
        // The first test text of the bank recipe that a rule reads with a counterparty.
        val cases = RepoFiles.cases(java.io.File(RepoFiles.root, "recipes/kr/bank/tests.json"))
        val push = cases.firstOrNull { it.incoming.app != null && it.parsed?.get("counterparty") != null }
        if (push == null) {
            // The bank recipe reads no app notification with details yet: nothing is read, so there are no hints.
            assertEquals(emptyList<String>(), Giving.hints(book, bankApp, "입금", "입금 58,214원 홍길동 잔액 901,337원", 0))
            return
        }
        val hints = Giving.hints(book, push.incoming.app!!, push.incoming.title, push.incoming.text!!, push.incoming.receivedAt)
        assertEquals(listOf((push.parsed!!["counterparty"] as kotlinx.serialization.json.JsonPrimitive).content), hints)
    }

    @Test
    fun noHintsWithoutARecipeThatReadsIt() {
        assertEquals(emptyList<String>(), Giving.hints(null, "com.example.shop", "Order", "Your order has shipped", 0))
        assertEquals(emptyList<String>(), Giving.hints(book, "com.example.shop", "Order", "Your order has shipped", 0))
    }

    @Test
    fun theCountryComesFromTheRecipesThenThePhone() {
        assertEquals("KR", Giving.country(book, bankApp, phone = "US"))
        assertEquals("JP", Giving.country(book, "com.example.shop", phone = "jp"))
        assertEquals("US", Giving.country(null, "com.example.shop", phone = "US"))
        assertEquals("ZZ", Giving.country(null, "com.example.shop", phone = "419"))
        assertEquals("ZZ", Giving.country(null, "com.example.shop", phone = null))
        // The messenger recipe is for every country: it says nothing about this one.
        assertEquals("DE", Giving.country(book, messenger, phone = "DE"))
    }

    @Test
    fun theLanguageComesFromTheLettersThenThePhone() {
        assertEquals("ko", Giving.language("입금 58,214원", Locale.US))
        assertEquals("ja", Giving.language("お届け予定です", Locale.US))
        assertEquals("en", Giving.language("Your order has shipped", Locale.US))
        assertEquals("de", Giving.language("12:30", Locale.GERMANY))
        assertEquals("und", Giving.language("12:30", Locale.ROOT))
    }
}
