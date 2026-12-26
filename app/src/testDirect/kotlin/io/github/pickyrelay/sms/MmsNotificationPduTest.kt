package io.github.pickyrelay.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Only the sender is read from an MMS notice: the receiver uses it to choose how the look runs. A notice it cannot
 * read gives no sender, never an error, and reading always ends: anyone who can send a WAP push chooses these bytes.
 */
class MmsNotificationPduTest {
    private fun text(s: String) = s.toByteArray(Charsets.US_ASCII) + 0

    private fun bytes(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }

    private fun fromAddress(pdu: ByteArray) = MmsNotificationPdu.fromAddress(pdu)

    /** An MMS notice (M-Notification.ind) as the network sends it; [from] is the value of its From field. */
    private fun notice(from: ByteArray?, extra: ByteArray = byteArrayOf()): ByteArray {
        val out = mutableListOf<Byte>()
        fun add(vararg b: Int) = b.forEach { out += it.toByte() }
        add(0x8C, 0x82) // X-Mms-Message-Type: m-notification-ind
        add(0x98); out += text("T12345").toList() // X-Mms-Transaction-ID
        add(0x8D, 0x92) // X-Mms-MMS-Version: 1.2
        out += extra.toList()
        if (from != null) {
            add(0x89) // From
            out += from.toList()
        }
        add(0x8A, 0x80) // X-Mms-Message-Class: personal
        add(0x8E, 0x02, 0x10, 0x00) // X-Mms-Message-Size: a long integer of 2 bytes
        add(0x88, 0x05, 0x81, 0x03, 0x01, 0x51, 0x80) // X-Mms-Expiry: relative
        add(0x83); out += text("http://mmsc.example/abc").toList() // X-Mms-Content-Location
        return out.toByteArray()
    }

    /** From: Value-length, Address-present-token, the address as plain text. */
    private fun plainFrom(address: String): ByteArray {
        val t = text(address)
        return byteArrayOf((1 + t.size).toByte(), 0x80.toByte()) + t
    }

    @Test
    fun readsAPlainFrom() {
        assertEquals("15880000", MmsNotificationPdu.fromAddress(notice(plainFrom("15880000/TYPE=PLMN"))))
        assertEquals("+821012345678", MmsNotificationPdu.fromAddress(notice(plainFrom("+821012345678/TYPE=PLMN"))))
    }

    @Test
    fun readsAFromWithACharset() {
        val t = text("15880001/TYPE=PLMN")
        val encoded = byteArrayOf((1 + t.size).toByte(), 0xEA.toByte()) + t // Value-length, charset UTF-8 (106 = 0x6A | 0x80)
        val from = byteArrayOf((1 + encoded.size).toByte(), 0x80.toByte()) + encoded
        assertEquals("15880001", MmsNotificationPdu.fromAddress(notice(from)))
    }

    @Test
    fun readsALongFromWithAUintvarLength() {
        val address = "someone.with.a.long.name@mms.example.com"
        val t = text(address)
        // Longer than 30 bytes: the length is written as 0x1F and a uintvar.
        val from = byteArrayOf(0x1F, (1 + t.size).toByte(), 0x80.toByte()) + t
        assertEquals(address, MmsNotificationPdu.fromAddress(notice(from)))
    }

    @Test
    fun skipsAHeaderWithATextName() {
        val extra = text("X-Example-Header") + text("some value")
        assertEquals("15880000", MmsNotificationPdu.fromAddress(notice(plainFrom("15880000/TYPE=PLMN"), extra)))
    }

    @Test
    fun noSenderWhenNoneIsWrittenOrTheNoticeIsUnreadable() {
        assertNull("the network fills the sender in later", MmsNotificationPdu.fromAddress(notice(byteArrayOf(0x01, 0x81.toByte()))))
        assertNull("no From field", MmsNotificationPdu.fromAddress(notice(null)))
        assertNull("a length that is not one", MmsNotificationPdu.fromAddress(byteArrayOf(0x89.toByte(), 0x7F)))
        assertNull(MmsNotificationPdu.fromAddress(byteArrayOf()))
        assertNull(MmsNotificationPdu.fromAddress(null))
    }

    @Test
    fun aNoticeCutShortGivesNoSender() {
        val whole = notice(plainFrom("15880000/TYPE=PLMN"))
        val fromAt = whole.indexOf(0x89.toByte())
        assertNull("cut inside the sender", MmsNotificationPdu.fromAddress(whole.copyOf(fromAt + 5)))
        assertNull("cut inside a field before it", MmsNotificationPdu.fromAddress(whole.copyOf(5)))
    }

    /**
     * Seven bytes: a header whose uintvar length comes to -7 in a 32-bit integer. Reading went back to the start of the
     * notice, again and again, and the receiver never finished.
     */
    @Test(timeout = 2_000)
    fun aLengthThatOverflowsGivesNoSenderAtOnce() {
        assertNull(fromAddress(bytes(0x8C, 0x1F, 0x8F, 0xFF, 0xFF, 0xFF, 0x79)))
    }

    @Test(timeout = 2_000)
    fun aLengthTooLargeOrBelowZeroGivesNoSender() {
        assertNull("2^31, below zero in a 32-bit integer", fromAddress(bytes(0x8C, 0x1F, 0x88, 0x80, 0x80, 0x80, 0x00)))
        assertNull("-1 in a 32-bit integer", fromAddress(bytes(0x8C, 0x1F, 0x8F, 0xFF, 0xFF, 0xFF, 0x7F)))
        assertNull("the largest uintvar of 5 bytes", fromAddress(bytes(0x8C, 0x1F, 0xFF, 0xFF, 0xFF, 0xFF, 0x7F)))
        // Read on past 5 bytes, this length would be 0 and the sender after it would be read.
        val sixBytes = bytes(0x8C, 0x1F, 0x80, 0x80, 0x80, 0x80, 0x80, 0x00, 0x89) + plainFrom("15880000/TYPE=PLMN")
        assertNull("a uintvar of more than 5 bytes", fromAddress(sixBytes))
        assertNull("a uintvar that never ends", fromAddress(bytes(0x8C, 0x1F, 0xFF, 0xFF, 0xFF)))
        assertNull("in the sender's own length", fromAddress(bytes(0x89, 0x1F, 0x8F, 0xFF, 0xFF, 0xFF, 0x79)))
        // Value-length -7 (in a 32-bit integer), charset UTF-8, the address.
        val words = bytes(0x1F, 0x8F, 0xFF, 0xFF, 0xFF, 0x79, 0xEA) + text("15880000")
        val from = byteArrayOf((1 + words.size).toByte(), 0x80.toByte()) + words
        assertNull("in the length of the sender's words", fromAddress(notice(from)))
        // The same header again and again, with plenty of bytes after the length: it still does not fit.
        val header = bytes(0x8C, 0x1F, 0x8F, 0xFF, 0xFF, 0xFF, 0x79)
        assertNull("with plenty left", fromAddress(ByteArray(4_000) { header[it % header.size] }))
    }

    @Test(timeout = 2_000)
    fun aLengthThatRunsPastTheEndGivesNoSender() {
        assertNull("a header's value", fromAddress(bytes(0x8C, 0x05, 0x01, 0x02)))
        assertNull("a long value", fromAddress(bytes(0x8C, 0x1F, 0x20) + ByteArray(31)))
        val t = text("15880000/TYPE=PLMN")
        // One byte more than the address and its token.
        assertNull("the sender", fromAddress(bytes(0x89, 2 + t.size, 0x80) + t))
        assertNull("a header's text that never ends", fromAddress(bytes(0x8C, 0x82, 0x98, 0x54, 0x31)))
    }

    @Test
    fun aLengthThatFillsWhatIsLeftIsRead() {
        // A header written with a uintvar length (Subject: Value-length, charset UTF-8, text), then the sender.
        val subject = text("A subject longer than thirty bytes, so its length is a uintvar")
        val value = byteArrayOf(0xEA.toByte()) + subject
        val extra = byteArrayOf(0x96.toByte(), 0x1F, value.size.toByte()) + value
        assertEquals("15880000", fromAddress(notice(plainFrom("15880000/TYPE=PLMN"), extra)))
        // A sender that ends the notice, its length exactly what is left.
        assertEquals("15880000", fromAddress(bytes(0x8C, 0x82, 0x89) + plainFrom("15880000/TYPE=PLMN")))
    }
}
