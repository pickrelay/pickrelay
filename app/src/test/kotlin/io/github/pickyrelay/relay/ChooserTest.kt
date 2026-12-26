package io.github.pickyrelay.relay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChooserTest {
    private val server = Destination("https://example.com/hook")

    @Test
    fun sameSenderWrittenInDifferentWays() {
        assertTrue(Senders.same("010-1234-5678", "01012345678"))
        assertTrue(Senders.same("+82 10-1234-5678", "010-1234-5678"))
        assertTrue(Senders.same("+1 (202) 555-0147", "202-555-0147"))
        assertTrue(Senders.same("AMAZON", " amazon "))
        assertTrue(Senders.same("1588-2100", "15882100"))
        assertTrue(Senders.same("+82 1588-2100", "1588-2100"))
        assertFalse(Senders.same("15882100", "15882101"))
        assertFalse(Senders.same("1234", "+11234"))
        assertFalse(Senders.same("01012345678", "01012345679"))
        assertFalse(Senders.same("", ""))
        assertFalse(Senders.same("AMAZON", "AMAZON1"))
    }

    @Test
    fun offPickedAndAllForTexts() {
        val picked = Settings(texts = Reading(Mode.PICKED, picked = setOf("1588-2100")), destination = server)
        assertTrue(Chooser.textChosen(picked, "15882100"))
        assertFalse(Chooser.textChosen(picked, "01012345678"))
        assertEquals(Decision(send = true, keep = false, skip = null), Chooser.forText(picked, "15882100"))
        assertEquals(Skip.NOT_SENDER, Chooser.forText(picked, "01012345678").skip)

        val all = Settings(texts = Reading(Mode.ALL, skipped = setOf("010-1234-5678")), destination = server)
        assertTrue(Chooser.textChosen(all, "15882100"))
        assertFalse(Chooser.textChosen(all, "+821012345678"))

        assertFalse(Chooser.textChosen(Settings(texts = Reading(Mode.OFF, picked = setOf("15882100"))), "15882100"))
        assertEquals(Skip.NO_DESTINATION, Chooser.forText(picked.copy(destination = null), "15882100").skip)
    }

    @Test
    fun appsAndKeeping() {
        val s = Settings(apps = Reading(Mode.PICKED, picked = setOf("com.example.bank")), destination = server)
        assertEquals(Decision(true, false, null), Chooser.forApp(s, "com.example.bank"))
        assertEquals(Decision(false, false, Skip.NOT_APP), Chooser.forApp(s, "com.example.game"))
        val keeping = s.copy(keep = Keeping(on = true))
        assertEquals(Decision(false, true, Skip.NOT_APP), Chooser.forApp(keeping, "com.example.game"))
        assertEquals(Decision(false, true, Skip.NO_DESTINATION), Chooser.forApp(keeping.copy(destination = null), "com.example.bank"))
        assertFalse(Chooser.readsApps(Settings()))
        assertTrue(Chooser.readsApps(Settings(keep = Keeping(on = true))))
        assertTrue(Chooser.readsApps(Settings(apps = Reading(Mode.ALL))))
        assertFalse(Chooser.appChosen(Settings(apps = Reading(Mode.ALL, skipped = setOf("com.example.game"))), "com.example.game"))
    }

    @Test
    fun whatARecipeInUseReadsIsChosenWhileOnlyChosenIsOn() {
        val bank = RecipeUse(id = "kr.bank.transactions", senders = setOf("15882100"), apps = setOf("com.example.bank"))
        val picked = Settings(texts = Reading(Mode.PICKED), apps = Reading(Mode.PICKED), recipes = listOf(bank), destination = server)
        assertTrue(Chooser.textChosen(picked, "1588-2100"))
        assertTrue(Chooser.appChosen(picked, "com.example.bank"))
        assertFalse(Chooser.textChosen(picked, "15889999"))
        assertEquals(Decision(send = true, keep = false, skip = null), Chooser.forText(picked, "15882100"))
        // The recipe brought it; the person did not choose it by hand.
        assertFalse(Chooser.textByHand(picked, "15882100"))
        assertFalse(Chooser.appByHand(picked, "com.example.bank"))
        assertTrue(Chooser.textByHand(picked.copy(texts = Reading(Mode.PICKED, setOf("1588-2100"))), "15882100"))

        // Off is off, whatever a recipe reads.
        val off = picked.copy(texts = Reading(Mode.OFF), apps = Reading(Mode.OFF))
        assertFalse(Chooser.textChosen(off, "15882100"))
        assertFalse(Chooser.appChosen(off, "com.example.bank"))
        assertFalse(Chooser.readsApps(off))

        // With all of them read, only the list of the ones left out counts; everything else goes by hand.
        val all = picked.copy(texts = Reading(Mode.ALL, skipped = setOf("1588-2100")), apps = Reading(Mode.ALL))
        assertFalse(Chooser.textChosen(all, "15882100"))
        assertTrue(Chooser.appChosen(all, "com.example.bank"))
        assertTrue(Chooser.appByHand(all, "com.example.bank"))
    }
}
