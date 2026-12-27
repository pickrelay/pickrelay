package io.github.pickyrelay.ui.screens

import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.recipe.Book
import io.github.pickyrelay.recipe.RepoFiles
import io.github.pickyrelay.relay.Way
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

/**
 * The recipes of this repository in the shapes the screens show (ui/screens/RecipesLive), and a choice made on the
 * screens as the recipe in use it becomes. Both editions run it: the Play edition reads no texts, so its recipes have
 * apps only.
 */
class RecipesLiveTest {
    private val book = Book(1, LocalDate.parse("2026-12-22"), RepoFiles.recipeFolders.map(RepoFiles::recipe))
    private val ko = Locale.KOREAN
    private val bank = RepoFiles.bank
    private val messenger = checkNotNull(book["global.messenger.chat"])
    private val card = checkNotNull(book["kr.card.payments"])

    @Test
    fun `the first screen lists a country's recipes and then the ones of every country`() {
        val recipes = liveRecipes(book)
        assertEquals(listOf("kr.bank.transactions", "kr.card.payments", "global.messenger.chat"), recipes.of("KR").map { it.key })
        assertEquals("a country without recipes of its own", listOf("global.messenger.chat"), recipes.of("US").map { it.key })
        assertEquals(listOf("KR"), recipes.countries(ko))

        val first = checkNotNull(recipes.byId("kr.bank.transactions"))
        assertEquals("은행 거래내역 저장", first.name(ko))
        assertEquals("Bank transactions", first.name(Locale.ENGLISH))
        assertTrue("its alerts are sorted into amounts", first.sortsAmounts)
        assertTrue("it has banks to choose", first.isBank)
        assertFalse(first.textsOnly)
        assertTrue("it says what it does", first.description(ko).isNotEmpty())

        val chat = checkNotNull(recipes.byId("global.messenger.chat"))
        assertFalse(chat.sortsAmounts)
        assertFalse(chat.isBank)
    }

    @Test
    fun `the banks of the bank recipe, with what each can read`() {
        val banks = liveBanks(bank.recipe, ko)
        assertEquals(listOf("nh", "nh-local", "kb", "woori", "ibk"), banks.map { it.id })
        assertEquals(listOf("농협은행", "지역 농·축협", "KB국민은행", "우리은행", "IBK기업은행"), banks.map { it.name })
        assertEquals(listOf("NH스마트뱅킹", "NH올원뱅크"), banks[0].apps)
        assertEquals(listOf("NH콕뱅크"), banks[1].apps)
        // Texts are read by the direct edition only; every bank has an app.
        assertTrue(banks.all { it.textsToo == Edition.readsTexts })
        assertTrue(banks.all { it.appsToo })
        // The texts of every bank are sorted into amounts; of the apps, only the ones whose alerts the recipe can read.
        assertTrue(banks.all { it.sorted == Edition.readsTexts })
        assertEquals(listOf(false, true, true, true, false), banks.map { it.appsSorted })
    }

    @Test
    fun `a bank chosen on the screen is read both ways, and shown again as it was chosen`() {
        val kind = liveKind(bank, ko, home = "KR", kept = emptyMap())
        assertTrue(kind.isBank)
        assertEquals("KR", kind.country)
        assertFalse(kind.chats)
        assertEquals("both ways where texts are read, apps only elsewhere", if (Edition.readsTexts) 0 else 2, kind.way)

        val start = myRecipeStart(kind)
        assertEquals("no bank is ticked for the person", emptySet<String>(), start.picked)
        assertEquals(kind.way, start.way)

        val entry = start.copy(picked = setOf("kb"))
        val use = liveUse(bank.recipe, kind, null, entry)
        assertEquals(setOf("kb"), use.rows)
        assertEquals(if (Edition.readsTexts) Way.BOTH else Way.APPS, use.way)
        assertEquals(if (Edition.readsTexts) setOf("15889999", "16449999") else emptySet(), use.senders)
        assertEquals(setOf("com.kbstar.kbbank"), use.apps)
        assertTrue(use.details && use.original && use.once)
        assertEquals(entry, liveEntry(use, kind, sent = 0, ever = false))

        // Every bank ticked means "all banks": one a newer list adds is then asked about.
        val all = liveUse(bank.recipe, kind, null, entry.copy(picked = kind.banks.mapTo(HashSet()) { it.id }))
        assertNull(all.rows)
        assertEquals(kind.banks.mapTo(HashSet()) { it.id }, liveEntry(all, kind, sent = 3, ever = true).picked)
        assertEquals(3, liveEntry(all, kind, sent = 3, ever = true).sent)
    }

    @Test
    fun `apps only reads no texts, and what is sent follows the three switches`() {
        val kind = liveKind(bank, ko, home = "KR", kept = emptyMap())
        val entry = myRecipeStart(kind).copy(way = 2, picked = setOf("nh", "woori"), flags = 2)
        val use = liveUse(bank.recipe, kind, null, entry)
        assertEquals(Way.APPS, use.way)
        assertEquals(emptySet<String>(), use.senders)
        assertEquals(setOf("nh.smart.banking", "com.nonghyup.nhallonebank", "com.wooribank.smart.npib"), use.apps)
        assertFalse(use.details)
        assertTrue(use.original)
        assertFalse(use.once)
        assertEquals(entry, liveEntry(use, kind, sent = 0, ever = false))
    }

    @Test
    fun `a recipe that sent before and nothing this week is said to be quiet`() {
        val kind = liveKind(bank, ko, home = "KR", kept = emptyMap())
        val use = liveUse(bank.recipe, kind, null, myRecipeStart(kind).copy(picked = setOf("kb")))
        assertTrue(liveEntry(use, kind, sent = 0, ever = true).quiet)
        assertFalse("it never sent anything: it only waits for its first", liveEntry(use, kind, sent = 0, ever = false).quiet)
        assertFalse(liveEntry(use, kind, sent = 2, ever = true).quiet)
    }

    @Test
    fun `a messenger has chats to choose, and the app that already sent notifications is ticked`() {
        val kind = liveKind(messenger, ko, home = "KR", kept = mapOf("com.kakao.talk" to 12))
        assertTrue(kind.chats)
        assertFalse(kind.isBank)
        assertNull("it is a recipe of every country", kind.country)
        assertEquals(2, kind.way)
        assertEquals(7, kind.sources.size)
        assertEquals("카카오톡", kind.label("push:com.kakao.talk"))
        assertEquals(12, kind.savedOf("push:com.kakao.talk"))

        val start = myRecipeStart(kind)
        assertEquals(setOf("push:com.kakao.talk"), start.picked)
        val use = liveUse(messenger.recipe, kind, null, start)
        assertEquals(setOf("com.kakao.talk"), use.apps)
        assertEquals(start, liveEntry(use, kind, sent = 0, ever = false))

        // Nothing is known of this phone: no app is ticked for the person, whatever the country.
        assertEquals(emptySet<String>(), myRecipeStart(liveKind(messenger, ko, home = "KR", kept = emptyMap())).picked)
    }

    @Test
    fun `the apps of a messenger recipe start with the ones made in the phone's country, by their names in its language`() {
        val inOrder = listOf(
            "push:com.whatsapp", "push:com.whatsapp.w4b", "push:com.facebook.orca", "push:org.telegram.messenger",
            "push:org.thoughtcrime.securesms", "push:jp.naver.line.android", "push:com.kakao.talk",
        )
        fun kind(home: String, locale: Locale = Locale.ENGLISH) = liveKind(messenger, locale, home = home, kept = emptyMap())

        // A country that made none of them, and a phone that tells no country: the order of the recipe.
        assertEquals(inOrder, kind("GB").sources)
        assertEquals(inOrder, kind("").sources)
        // South Korea: KakaoTalk first, the rest as they were.
        assertEquals(listOf("push:com.kakao.talk") + (inOrder - "push:com.kakao.talk"), kind("KR").sources)
        // Japan: LINE first.
        assertEquals(listOf("push:jp.naver.line.android") + (inOrder - "push:jp.naver.line.android"), kind("JP").sources)
        // The United States: its four first, in the order they have among themselves.
        val american = listOf("push:com.whatsapp", "push:com.whatsapp.w4b", "push:com.facebook.orca", "push:org.thoughtcrime.securesms")
        assertEquals(american + (inOrder - american.toSet()), kind("US").sources)

        // The name follows the language of the phone, not its country; an app with one name has it everywhere.
        assertEquals("KakaoTalk", kind("KR").label("push:com.kakao.talk"))
        assertEquals("카카오톡", kind("US", ko).label("push:com.kakao.talk"))
        assertEquals("카카오톡", kind("US", Locale.forLanguageTag("ko-KR")).label("push:com.kakao.talk"))
        assertEquals("KakaoTalk", kind("JP", Locale.JAPANESE).label("push:com.kakao.talk"))
        assertEquals("WhatsApp", kind("KR", ko).label("push:com.whatsapp"))
        assertEquals("LINE", kind("KR", ko).label("push:jp.naver.line.android"))
    }

    @Test
    fun `a recipe with several apps starts with the ones that already sent notifications`() {
        val none = liveKind(card, ko, home = "KR", kept = emptyMap())
        assertEquals(9, none.sources.size)
        assertEquals("nothing is known of this phone: nothing is ticked", emptySet<String>(), myRecipeStart(none).picked)

        val some = liveKind(card, ko, home = "KR", kept = mapOf("com.kbcard.cxh.appcard" to 4, "com.example.other" to 9))
        val ticked = myRecipeStart(some).picked
        assertEquals(setOf("push:com.kbcard.cxh.appcard"), ticked)
        val use = liveUse(card.recipe, some, null, myRecipeStart(some))
        assertEquals(setOf("com.kbcard.cxh.appcard"), use.apps)
        assertEquals(emptySet<String>(), use.senders)
    }

    @Test
    fun `a recipe of another country is shown under its own country`() {
        val kind = liveKind(bank, ko, home = "US", kept = emptyMap())
        assertEquals("KR", kind.country)
    }
}
