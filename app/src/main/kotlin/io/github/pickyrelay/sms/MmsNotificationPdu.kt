package io.github.pickyrelay.sms

/**
 * Reads **only the sender** from an MMS notice (M-Notification.ind PDU, sent by WAP Push), so the receiver can wake
 * the check only for picked senders. Other fields (subject, content location...) are skipped unread (OMA-MMS-ENC).
 * Null if the shape is unknown: the receiver then wakes the check anyway, which opens text only for picked senders.
 *
 * Anyone who can send a WAP push can put any bytes here, and Android hands on a notice its own parser rejects. So every
 * step must move forward and stay inside the PDU: a length below zero, too large, or running past the end makes the
 * notice unreadable (null), and reading always ends.
 */
object MmsNotificationPdu {
    private const val FROM = 0x89
    private const val ADDRESS_PRESENT = 0x80

    /** Value-length: up to 30 is the length itself, 31 means a uintvar length follows. */
    private const val LENGTH_QUOTE = 0x1F

    /** A uintvar has at most 5 bytes of 7 bits each (WAP-230-WSP 8.1.2). */
    private const val UINTVAR_MAX_BYTES = 5

    fun fromAddress(pdu: ByteArray?): String? {
        if (pdu == null || pdu.isEmpty()) return null
        return try {
            var i = 0
            while (i < pdu.size) {
                val field = byteAt(pdu, i)
                if (field == FROM) return readFrom(pdu, i + 1)
                // A header with a text name (rare) has the name first, then its value; a well-known one has one byte.
                val value = if (field < 0x80) skipText(pdu, i) else i + 1
                i = forward(pdu, i, skipValue(pdu, value))
            }
            null
        } catch (e: RuntimeException) {
            // Unreadable, or an index past the end.
            null
        }
    }

    /** From: Value-length (Address-present-token Encoded-string-value | Insert-address-token). */
    private fun readFrom(pdu: ByteArray, start: Int): String? {
        val (len, at) = valueLength(pdu, start)
        if (len < 1) return null
        // Inside the PDU: valueLength checked it.
        val end = at + len
        if (byteAt(pdu, at) != ADDRESS_PRESENT) return null
        var i = at + 1
        if (i >= end) return null
        if (byteAt(pdu, i) <= LENGTH_QUOTE) {
            // Encoded-string-value = Value-length Char-set Text-string
            val (_, after) = valueLength(pdu, i)
            if (after >= end) return null
            i = skipCharset(pdu, after)
        }
        val raw = readText(pdu, i, end) ?: return null
        return raw.substringBefore("/TYPE=").trim().ifEmpty { null }
    }

    private fun skipCharset(pdu: ByteArray, i: Int): Int {
        val b = byteAt(pdu, i)
        return if (b >= 0x80) i + 1 else i + 1 + b // short-integer, or long-integer (short length + bytes)
    }

    /** The zero-terminated text at [start], which must end before [end]. */
    private fun readText(pdu: ByteArray, start: Int, end: Int): String? {
        var i = start
        if (i < end && byteAt(pdu, i) == 0x7F) i++ // quote
        val from = i
        while (i < end && pdu[i].toInt() != 0) i++
        if (i >= end) return null
        return String(pdu, from, i - from, Charsets.UTF_8)
    }

    /** Skips one generic value (OMA-MMS-ENC): a 1-byte short integer, length + value, or zero-terminated text. */
    private fun skipValue(pdu: ByteArray, i: Int): Int {
        val b = byteAt(pdu, i)
        val next = when {
            b >= 0x80 -> i + 1
            b <= LENGTH_QUOTE -> valueLength(pdu, i).let { (len, at) -> at + len }
            else -> skipText(pdu, i)
        }
        return forward(pdu, i, next)
    }

    /** The index after the zero that ends the text at [start]. */
    private fun skipText(pdu: ByteArray, start: Int): Int {
        var i = start
        while (i < pdu.size && pdu[i].toInt() != 0) i++
        if (i >= pdu.size) throw Unreadable()
        return i + 1
    }

    /**
     * Value-length at [i]: 0..30 is the length itself, 31 means a uintvar length follows. Returns (length, value
     * start). The uintvar is added up in a Long, from 5 bytes at most, and the length must fit in what is left of the
     * PDU.
     */
    private fun valueLength(pdu: ByteArray, i: Int): Pair<Int, Int> {
        val b = byteAt(pdu, i)
        var at = i + 1
        val length = when {
            b < LENGTH_QUOTE -> b.toLong()
            b == LENGTH_QUOTE -> {
                var v = 0L
                var count = 0
                while (true) {
                    val x = byteAt(pdu, at++)
                    v = (v shl 7) or (x and 0x7F).toLong()
                    if (x and 0x80 == 0) break
                    if (++count == UINTVAR_MAX_BYTES) throw Unreadable()
                }
                v
            }
            else -> throw Unreadable()
        }
        if (length < 0 || length > pdu.size - at) throw Unreadable()
        return length.toInt() to at
    }

    /** The next place to read: always after [from] and never past the end, so that reading ends. */
    private fun forward(pdu: ByteArray, from: Int, to: Int): Int {
        if (to <= from || to > pdu.size) throw Unreadable()
        return to
    }

    private fun byteAt(pdu: ByteArray, i: Int): Int {
        if (i < 0 || i >= pdu.size) throw Unreadable()
        return pdu[i].toInt() and 0xFF
    }

    /** The notice has a shape this reader does not know: it gives no sender. */
    private class Unreadable : RuntimeException()
}
