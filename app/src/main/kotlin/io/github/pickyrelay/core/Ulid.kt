package io.github.pickyrelay.core

import java.security.SecureRandom

/**
 * ULIDs for `eventId` (contracts/event): 26 letters, the first ten from the time in milliseconds, the rest random.
 * They sort by time, which keeps a server's list in the order things arrived.
 */
object Ulid {
    private const val LETTERS = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    private val random = SecureRandom()

    fun next(now: Long = System.currentTimeMillis()): String = make(now, ByteArray(10).also(random::nextBytes))

    /** [time] must fit in 48 bits (until the year 10889); [randomness] is 10 bytes. */
    fun make(time: Long, randomness: ByteArray): String {
        require(time in 0..0xFFFF_FFFF_FFFFL) { "time out of range" }
        require(randomness.size == 10) { "needs 10 random bytes" }
        val out = CharArray(26)
        var t = time
        for (i in 9 downTo 0) {
            out[i] = LETTERS[(t and 31).toInt()]
            t = t shr 5
        }
        var acc = 0L
        var bits = 0
        var at = 10
        for (b in randomness) {
            acc = (acc shl 8) or (b.toLong() and 0xFF)
            bits += 8
            while (bits >= 5) {
                bits -= 5
                out[at++] = LETTERS[((acc shr bits) and 31).toInt()]
            }
            acc = acc and ((1L shl bits) - 1)
        }
        return String(out)
    }
}
