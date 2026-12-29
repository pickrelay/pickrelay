package io.github.pickyrelay.sms

import io.github.pickyrelay.relay.SenderText
import io.github.pickyrelay.relay.Senders

/**
 * The texts of one sender with their words, for the screen that lists one sender's texts by kind (14).
 *
 * This is the only place where words are opened for a screen, and it is asked only when the person opens that sender.
 * Who sent each text is looked at first ([SmsStore.smsHeadsSince], [SmsStore.mmsSender]), and only the texts of this
 * sender are opened: the words of every other text stay unread. What is read is handed to the screen and kept nowhere.
 */
object SenderTexts {
    /** The most texts that are looked at: the newest ones. The list of senders (screen 7) counts the same ones. */
    const val SMS = 3000
    const val MMS = 300

    /**
     * The texts that came from [sender] since [sinceMs], the newest first. A text that was deleted meanwhile, or whose
     * words the store did not give, is left out. Empty while texts cannot be read.
     */
    fun of(store: SmsStore, sender: String, sinceMs: Long): List<SenderText> {
        val heads = store.smsHeadsSince(sinceMs, SMS).filter { head -> head.address?.let { Senders.same(it, sender) } == true }
        val texts = ArrayList<SenderText>()
        if (heads.isNotEmpty()) {
            val bodies = store.smsBodies(heads.map { it.id }).orEmpty()
            for (head in heads) bodies[head.id]?.let { texts += SenderText(head.date, it) }
        }
        // A long text comes as an MMS. Its sender is asked for one by one, and only its text parts are read.
        for (head in store.mmsHeadsSince(sinceMs, MMS)) {
            if (store.mmsSender(head.id)?.let { Senders.same(it, sender) } != true) continue
            store.mmsTexts(head.id)?.let { texts += SenderText(head.dateSec * 1000, it.text) }
        }
        texts.sortByDescending { it.at }
        return texts
    }
}
