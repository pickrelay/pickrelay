package io.github.pickyrelay.ui.screens

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the "send to" screen knows about saving, and how it comes back after the phone was turned. */
class DestinationStateTest {
    private val memory = mutableMapOf<String, Any>()
    private val saver: Saver<DestinationState, Any> = DestinationState.saver(memory)

    private fun opened() = DestinationState(edit = true, real = true).apply {
        load(server = null, failing = null, lastOkAt = null)
        typeUrl("https://example.com/hook")
    }

    private fun saved(state: DestinationState): List<*> = with(saver) { SaverScope { true }.save(state) } as List<*>

    private fun restored(saved: List<*>): DestinationState = checkNotNull(saver.restore(saved))

    @Test
    fun whatCouldNotBeStoredIsToldUntilSomethingIsDoneAboutIt() {
        val state = opened()
        assertTrue(state.startStoring())
        assertFalse("pressing twice is pressing once", state.startStoring())
        assertFalse("the screen stays", state.endStoring(stored = false))
        assertTrue(state.saveFailed)
        assertTrue("there is still something to save", state.changed)

        // Pressed again: what was said is gone until it is known how it went.
        assertTrue(state.startStoring())
        assertFalse(state.saveFailed)
        assertTrue(state.endStoring(stored = true))
        state.save()
        assertTrue(state.saved)
        assertFalse(state.changed || state.saveFailed)

        // Something else is typed: nothing is said about saving any more.
        state.startStoring()
        state.endStoring(stored = false)
        state.typeUrl("https://example.com/other")
        assertFalse(state.saveFailed)
    }

    @Test
    fun whatIsTypedWhileItIsStoredIsNotTakenForStored() {
        val state = opened()
        state.startStoring()
        state.typeUrl("https://example.com/other")
        assertFalse("what was stored is not what the fields hold", state.endStoring(stored = true))
        assertTrue(state.changed)
        assertFalse(state.saved || state.saveFailed)
        assertTrue("and it can be saved", state.startStoring())
    }

    @Test
    fun turningThePhoneKeepsWhatWasSaid() {
        val state = opened()
        state.startStoring()
        state.endStoring(stored = false)
        val back = restored(saved(state))
        assertTrue(back.saveFailed)
        assertEquals(state.url, back.url)
        // Turned while it was being stored: the button can be pressed again.
        state.startStoring()
        assertTrue(restored(saved(state)).startStoring())
    }

    /** Android keeps what a screen saved over an update of the app: what came last in the list is not there then. */
    @Test
    fun whatAnOlderVersionSavedIsStillRead() {
        val state = opened()
        val older = saved(state).dropLast(1)
        assertEquals("the version before this one saved 33 values", 33, older.size)
        val back = restored(older)
        assertNotNull(back)
        assertEquals("https://example.com/hook", back.url)
        assertFalse(back.saveFailed)
    }
}
