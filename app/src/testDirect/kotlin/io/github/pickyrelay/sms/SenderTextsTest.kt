package io.github.pickyrelay.sms

import io.github.pickyrelay.relay.SenderText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reading one sender's texts for screen 14: only the words of that sender's texts are opened. */
class SenderTextsTest {
    private val store = FakeSmsStore()
    private val day = 24 * 60 * 60 * 1000L
    private val now = 1_800_000_000_000L
    private val since = now - 30 * day

    private fun text(part: String) = FakeSmsStore.Part("text/plain", part)

    @Test
    fun onlyTheTextsOfThatSenderAreOpenedTheNewestFirst() {
        store.sms += FakeSmsStore.Sms(1, "15882100", "입금 1", now - 3 * day)
        store.sms += FakeSmsStore.Sms(2, "010-1234-5678", "저녁 먹고 들어갈게", now - 2 * day)
        store.sms += FakeSmsStore.Sms(3, "1588-2100", "출금 2", now - day)
        // Too old, and one this phone sent: neither is looked at.
        store.sms += FakeSmsStore.Sms(4, "15882100", "입금 0", now - 31 * day)
        store.sms += FakeSmsStore.Sms(5, "15882100", "보낸 문자", now - day, type = 2)
        // A long text comes as an MMS: from this sender, and from someone else.
        store.mms += FakeSmsStore.Mms(7, "15882100", listOf(text("긴 안내문"), FakeSmsStore.Part("image/jpeg", null)), (now - 2 * day) / 1000)
        store.mms += FakeSmsStore.Mms(8, "01012345678", listOf(text("사진 보낼게")), (now - day) / 1000)

        val texts = SenderTexts.of(store, "15882100", since)
        assertEquals(
            listOf(SenderText(now - day, "출금 2"), SenderText((now - 2 * day) / 1000 * 1000, "긴 안내문"), SenderText(now - 3 * day, "입금 1")),
            texts,
        )
        // Whose words were opened: this sender's, and nobody else's.
        assertEquals(listOf(1L, 3L), store.bodyReads.sorted())
        assertEquals(listOf(7L), store.mmsTextReads)
    }

    @Test
    fun aSenderWithoutTextsOpensNothing() {
        store.sms += FakeSmsStore.Sms(1, "010-1234-5678", "저녁 먹고 들어갈게", now - day)
        assertTrue(SenderTexts.of(store, "15882100", since).isEmpty())
        assertTrue(store.bodyReads.isEmpty())
        assertTrue(store.mmsTextReads.isEmpty())
    }

    @Test
    fun whatTheStoreDoesNotGiveIsLeftOut() {
        store.sms += FakeSmsStore.Sms(1, "15882100", "입금 1", now - day)
        store.mms += FakeSmsStore.Mms(7, "15882100", listOf(text("긴 안내문")), (now - 2 * day) / 1000)
        // The permission was taken away between two questions: no words, and no guess of any.
        store.bodiesUnanswered = true
        store.mmsTextsUnanswered = true
        assertTrue(SenderTexts.of(store, "15882100", since).isEmpty())
    }
}
