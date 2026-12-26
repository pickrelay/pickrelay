package io.github.pickyrelay.relay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The "send" switches of the lists of senders and apps: what they store, and that [Chooser] reads it back the same. */
class ChoicesTest {
    private val picked = Settings(texts = Reading(Mode.PICKED), apps = Reading(Mode.PICKED))
    private val all = Settings(texts = Reading(Mode.ALL), apps = Reading(Mode.ALL))

    @Test
    fun withOnlyChosenASwitchPutsTheSenderOnTheListAndTakesItOff() {
        val on = Choices.sender(picked, "1588-2100", true)
        assertEquals(setOf("1588-2100"), on.texts.picked)
        assertTrue(Chooser.textChosen(on, "15882100"))
        val off = Choices.sender(on, "15882100", false)
        assertTrue(off.texts.picked.isEmpty())
        assertFalse(Chooser.textChosen(off, "1588-2100"))
    }

    @Test
    fun aSenderIsStoredOnceHoweverItIsWritten() {
        var s = Choices.sender(picked, "010-1234-5678", true)
        s = Choices.sender(s, "+82 10-1234-5678", true)
        s = Choices.sender(s, " 01012345678 ", true)
        assertEquals(setOf("010-1234-5678"), s.texts.picked)
        // Turning it off in another spelling takes the stored one off.
        assertTrue(Choices.sender(s, "+821012345678", false).texts.picked.isEmpty())
    }

    @Test
    fun withAllASwitchLeavesTheSenderOutAndTakesItBackIn() {
        val off = Choices.sender(all, "EXAMPLESHOP", false)
        assertEquals(setOf("EXAMPLESHOP"), off.texts.skipped)
        assertFalse(Chooser.textChosen(off, "exampleshop"))
        assertTrue(Chooser.textChosen(off, "15882100"))
        val on = Choices.sender(off, "ExampleShop", true)
        assertTrue(on.texts.skipped.isEmpty())
        assertTrue(Chooser.textChosen(on, "EXAMPLESHOP"))
    }

    @Test
    fun choosingOneWhileTextsAreOffTurnsThemOnAsOnlyChosen() {
        val s = Choices.sender(Settings(), "15882100", true)
        assertEquals(Mode.PICKED, s.texts.mode)
        assertEquals(setOf("15882100"), s.texts.picked)
        // Turning one off while they are off leaves them off.
        assertEquals(Mode.OFF, Choices.sender(Settings(), "15882100", false).texts.mode)
    }

    @Test
    fun whatChangesNothingGivesTheSameSettingsBack() {
        assertSame(picked, Choices.sender(picked, "15882100", false))
        assertSame(picked, Choices.sender(picked, "   ", true))
        assertSame(all, Choices.sender(all, "15882100", true))
        assertSame(picked, Choices.app(picked, "com.example.bank", false))
        assertSame(all, Choices.app(all, "com.example.bank", true))
    }

    @Test
    fun appsFollowTheSameRules() {
        val on = Choices.app(picked, "com.example.bank", true)
        assertEquals(setOf("com.example.bank"), on.apps.picked)
        assertTrue(Chooser.appChosen(on, "com.example.bank"))
        assertFalse(Chooser.appChosen(Choices.app(on, "com.example.bank", false), "com.example.bank"))

        val off = Choices.app(all, "com.example.chat", false)
        assertEquals(setOf("com.example.chat"), off.apps.skipped)
        assertFalse(Chooser.appChosen(off, "com.example.chat"))
        assertTrue(Chooser.appChosen(off, "com.example.bank"))

        val first = Choices.app(Settings(), "com.example.bank", true)
        assertEquals(Mode.PICKED, first.apps.mode)
        assertTrue(Chooser.appChosen(first, "com.example.bank"))
    }

    @Test
    fun theOtherChoicesStayAsTheyAre() {
        val start = picked.copy(keep = Keeping(on = true, days = 30), paused = true)
        val changed = Choices.app(Choices.sender(start, "15882100", true), "com.example.bank", true)
        assertEquals(start.keep, changed.keep)
        assertEquals(start.destination, changed.destination)
        assertTrue(changed.paused)
    }

    @Test
    fun recentSendersAreCountedTheMostTextsFirst() {
        val senders = RecentSenders.group(
            listOf(
                "15882100" to 100L,
                "010-1234-5678" to 300L,
                "1588-2100" to 400L,
                "+82 10-1234-5678" to 200L,
                "15882100" to 250L,
                "EXAMPLESHOP" to 500L,
                "  " to 600L,
            ),
        )
        assertEquals(
            listOf(
                // Three texts; shown as its newest text writes it.
                RecentSender("1588-2100", 3, 400L),
                // One number written the national way and the international way.
                RecentSender("010-1234-5678", 2, 300L),
                RecentSender("EXAMPLESHOP", 1, 500L),
            ),
            senders,
        )
    }

    @Test
    fun withTheSameCountTheNewestComesFirst() {
        val senders = RecentSenders.group(listOf("1111111" to 1L, "2222222" to 3L, "3333333" to 2L))
        assertEquals(listOf("2222222", "3333333", "1111111"), senders.map { it.sender })
        assertTrue(RecentSenders.group(emptyList()).isEmpty())
    }

    @Test
    fun aLineARecipeBroughtIsSwitchedLikeAnyOther() {
        val bank = RecipeUse(id = "kr.bank.transactions", senders = setOf("15882100", "15889999"), apps = setOf("com.example.bank"))
        val s = picked.copy(recipes = listOf(bank))
        assertTrue(Chooser.textChosen(s, "1588-2100"))

        // Off: the recipe reads it no more, and remembers that the person said no.
        val off = Choices.sender(s, "1588-2100", send = false)
        assertFalse(Chooser.textChosen(off, "15882100"))
        assertTrue(Chooser.textChosen(off, "15889999"))
        assertEquals(setOf("15889999"), off.recipes.single().senders)
        assertEquals(setOf("sms:15882100"), off.recipes.single().declined)
        assertSame(off, Choices.sender(off, "15882100", send = false))

        // On again: the recipe reads it again, and it is not put on the list chosen by hand.
        val on = Choices.sender(off, "1588 2100", send = true)
        assertTrue(Chooser.textChosen(on, "15882100"))
        assertEquals(setOf("15889999", "15882100"), on.recipes.single().senders)
        assertTrue(on.recipes.single().declined.isEmpty())
        assertTrue(on.texts.picked.isEmpty())

        // Apps follow the same rules.
        val appOff = Choices.app(s, "com.example.bank", send = false)
        assertFalse(Chooser.appChosen(appOff, "com.example.bank"))
        assertEquals(setOf("push:com.example.bank"), appOff.recipes.single().declined)
        val appOn = Choices.app(appOff, "com.example.bank", send = true)
        assertEquals(s, appOn)
    }

    @Test
    fun aLineChosenByHandAndByARecipeGoesOffInBoth() {
        val bank = RecipeUse(id = "kr.bank.transactions", senders = setOf("15882100"))
        val s = Settings(texts = Reading(Mode.PICKED, setOf("1588-2100")), recipes = listOf(bank))
        val off = Choices.sender(s, "15882100", send = false)
        assertFalse(Chooser.textChosen(off, "15882100"))
        assertTrue(off.texts.picked.isEmpty())
    }

    @Test
    fun withAllARecipesLineIsOnlyLeftOut() {
        val bank = RecipeUse(id = "kr.bank.transactions", senders = setOf("15882100"))
        val s = all.copy(recipes = listOf(bank))
        val off = Choices.sender(s, "15882100", send = false)
        assertFalse(Chooser.textChosen(off, "15882100"))
        assertEquals("the recipe keeps it for when only chosen ones are read", listOf(bank), off.recipes)
        assertEquals(s, Choices.sender(off, "15882100", send = true))
    }

    @Test
    fun turningOnARecipesLineWhileTextsAreOffTurnsThemOn() {
        val bank = RecipeUse(id = "kr.bank.transactions", senders = setOf("15882100"))
        val off = Settings(recipes = listOf(bank))
        val on = Choices.sender(off, "15882100", send = true)
        assertEquals(Mode.PICKED, on.texts.mode)
        assertTrue("the recipe reads it: nothing is added by hand", on.texts.picked.isEmpty())
        assertTrue(Chooser.textChosen(on, "15882100"))
    }

    // ── the titles of one app (screen 9) ──

    private val shop = "com.example.shop"

    @Test
    fun theTitlesOfAnAppAreChosenTogetherWithTheApp() {
        // Nothing of the app is sent. One title is switched on: the app is chosen by hand, with only that title.
        val one = Choices.appTitles(picked, shop, setOf("Order"))
        assertTrue(Chooser.appChosen(one, shop))
        assertEquals(setOf(shop), one.apps.picked)
        assertEquals(mapOf(shop to setOf("Order")), one.onlyTitles)
        assertEquals(mapOf(shop to setOf("Order", "Parcel")), Choices.appTitles(one, shop, setOf("Order", "Parcel")).onlyTitles)

        // All of it: no titles are kept for it.
        val whole = Choices.appTitles(one, shop, null)
        assertTrue(Chooser.appByHand(whole, shop))
        assertTrue(whole.onlyTitles.isEmpty())
        assertSame(whole, Choices.appTitles(whole, shop, null))

        // None of it: as its switch turned off. No empty choice is left behind, so its switch sends all of it again.
        val none = Choices.appTitles(one, shop, emptySet())
        assertFalse(Chooser.appChosen(none, shop))
        assertEquals(picked, none)
        assertSame(none, Choices.appTitles(none, shop, emptySet()))
        assertEquals(whole, Choices.app(none, shop, send = true))
    }

    @Test
    fun choosingTitlesOfAnAppThatIsNotSentTurnsItOnAsItsSwitchDoes() {
        // App notifications are off: the first choice turns them on as "only chosen".
        val off = Settings()
        assertEquals(Choices.app(off, shop, send = true), Choices.appTitles(off, shop, null))
        assertEquals(Reading(Mode.PICKED, picked = setOf(shop)), Choices.appTitles(off, shop, setOf("Order")).apps)
        // Titles left from an earlier choice are not what is chosen now.
        val stale = off.copy(onlyTitles = mapOf(shop to setOf("Old")))
        assertTrue(Choices.appTitles(stale, shop, null).onlyTitles.isEmpty())
        assertEquals(mapOf(shop to setOf("Order")), Choices.appTitles(stale, shop, setOf("Order")).onlyTitles)
        assertEquals(off, Choices.appTitles(stale, shop, emptySet()))

        // With "all" the app comes off the ones left out, and none of it puts it there again.
        val left = all.copy(apps = Reading(Mode.ALL, skipped = setOf(shop)))
        val back = Choices.appTitles(left, shop, setOf("Order"))
        assertTrue(back.apps.skipped.isEmpty())
        assertEquals(mapOf(shop to setOf("Order")), back.onlyTitles)
        assertEquals(left, Choices.appTitles(back, shop, emptySet()))
    }

    @Test
    fun anAppARecipeReadsKeepsTheEmptyChoice() {
        val talk = "com.example.talk"
        val messenger = RecipeUse(id = "global.messenger.chat", apps = setOf(talk))
        val s = picked.copy(recipes = listOf(messenger), onlyTitles = mapOf(talk to setOf("Parcel")))

        // The last chat is switched off: the messenger waits for its chats again, and its recipe still reads it.
        val none = Choices.appTitles(s, talk, emptySet())
        assertEquals(mapOf(talk to emptySet<String>()), none.onlyTitles)
        assertEquals(listOf(messenger), none.recipes)
        assertTrue(Chooser.appChosen(none, talk))

        // All of it: the titles go, and it is still the recipe that reads it.
        val whole = Choices.appTitles(s, talk, null)
        assertTrue(whole.onlyTitles.isEmpty())
        assertEquals(listOf(messenger), whole.recipes)
        assertFalse(Chooser.appByHand(whole, talk))

        // An app the recipe was told not to read is no longer the recipe's: none of it is simply off.
        val declined = Choices.app(s, talk, send = false)
        val one = Choices.appTitles(declined, talk, setOf("Parcel"))
        assertEquals("on again, the recipe reads it again", s, one)
        assertEquals(declined.copy(onlyTitles = emptyMap()), Choices.appTitles(declined, talk, emptySet()))
    }
}
