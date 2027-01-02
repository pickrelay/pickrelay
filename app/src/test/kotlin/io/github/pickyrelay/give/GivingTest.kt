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

    // ── a pasted text ──

    /** The number of NH, which the bank recipe names. */
    private val nh = "15882100"
    private val deposit = "[Web발신]\n농협 입금150,000원\n12/03 09:12 351-****-5678-90 김철수 잔액1,204,500원"
    private val day = java.time.Instant.parse("2026-12-03T00:12:41Z").toEpochMilli()

    private fun ofText(pasted: String, sender: String = nh, phone: String? = "KR", book: Book? = this.book) =
        Giving.ofText(book, sender, "농협은행", pasted, phone, day, Locale.KOREA, java.util.Random(7))

    @Test
    fun aSenderIsPostedAsARecipeWritesItOrAsItsDigits() {
        assertEquals(nh, Giving.sender(book, "1588-2100", "KR"))
        assertEquals(nh, Giving.sender(book, "+82 1588-2100", "US"))
        // No recipe names these: a business number of Korea on a phone of Korea, a short number, a name.
        assertEquals("16007777", Giving.sender(book, "1600-7777", "KR"))
        assertEquals("16007777", Giving.sender(null, "1600-7777", "KR"))
        assertEquals("32665", Giving.sender(book, "32665", "US"))
        assertEquals("EXAMPLEBANK", Giving.sender(book, "EXAMPLEBANK", "GB"))
    }

    @Test
    fun onlyASenderARecipeNamesIsKnown() {
        assertTrue(Giving.knows(book, "1588-2100") && Giving.knows(book, "+82 1588-2100"))
        for (other in listOf("1600-7777", "32665", "EXAMPLEBANK")) assertFalse(other, Giving.knows(book, other))
        assertFalse(Giving.knows(null, "1588-2100"))
    }

    @Test
    fun aNumberThatMayBeAPersonsIsNotTaken() {
        for (number in listOf("010-1234-5678", "01012345678", "+82 10-1234-5678", "02-123-4567", "202 555 0100", "+1 202 555 0100", "")) {
            assertNull(number, Giving.sender(book, number, "KR"))
        }
        // Eight digits are a business number in Korea only; abroad it may be anyone's. Nor is it known where the
        // country code of a number ends that came the international way and that no recipe names.
        assertNull(Giving.sender(book, "1600-7777", "US"))
        assertNull(Giving.sender(book, "+82 1600-7777", "KR"))
        assertEquals(GiveNo.PERSON, (ofText(deposit, sender = "010-1234-5678") as Giving.TextOffer.Refused).why)
    }

    @Test
    fun aPastedTextIsMaskedAndMakesAContributionOfAText() {
        val made = (ofText(deposit, sender = "1588-2100") as Giving.TextOffer.Ready).preview
        assertNull(made.app)
        assertEquals(nh, made.from)
        assertEquals(emptyList<Masking.Word>(), made.head)
        assertNull("nothing on this phone is remembered as its source", made.source)
        val name = made.body.single { it.text == "김철수" }
        assertTrue("the name in it starts hidden", name.hidden && !name.locked)
        // What is posted without a further press.
        val draft = made.draft({ made.head[it].hidden }, { made.body[it].hidden })
        assertEquals(nh, draft.from)
        assertNull(draft.app)
        assertNull(draft.title)
        assertEquals("KR" to "ko", draft.country to draft.language)
        assertTrue(draft.text, draft.text.startsWith("[Web발신]\n농협 입금") && "○○○" in draft.text)
        for (real in listOf("150,000", "12/03", "5678-90", "김철수", "1,204,500")) assertFalse("$real is still there", real in draft.text)
    }

    @Test
    fun aPastedCodeOrNothingIsNotTaken() {
        assertEquals(GiveNo.CODE, (ofText("농협 인증번호 [482913] 3분 안에 입력해 주세요") as Giving.TextOffer.Refused).why)
        assertEquals(Giving.TextOffer.Empty, ofText(" \n "))
    }
}
