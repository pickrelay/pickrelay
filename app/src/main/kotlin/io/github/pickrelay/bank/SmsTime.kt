package io.github.pickrelay.bank

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/**
 * The time in a message → smsTime (YYYYMMDDHHmm, Korea time).
 *  - Banks that print no year: the year closest to when the phone received it, in Korea time (Dec 31 night ↔ Jan 1).
 *  - Banks that print the year (IBK): that year.
 *  - Either way, null if it is more than 36 hours from the received time or the date does not exist (Feb 30 etc.);
 *    [BankRules] then drops the message ([DropWhy.TIME]).
 */
object SmsTime {
    val KST: ZoneOffset = ZoneOffset.ofHours(9)
    const val MAX_SKEW_MS = 36L * 60 * 60 * 1000

    private val MINUTE = DateTimeFormatter.ofPattern("yyyyMMddHHmm")
    private val HOUR = DateTimeFormatter.ofPattern("yyyyMMddHH")
    private val DAY = DateTimeFormatter.ofPattern("yyyyMMdd")

    data class Resolved(val smsTime: String, val epochMs: Long)

    fun resolve(year: Int?, month: Int, day: Int, hour: Int, minute: Int, receivedAtMs: Long): Resolved? {
        if (month !in 1..12 || day !in 1..31 || hour !in 0..23 || minute !in 0..59) return null
        val years = if (year != null) {
            listOf(year)
        } else {
            val y = Instant.ofEpochMilli(receivedAtMs).atOffset(KST).year
            listOf(y - 1, y, y + 1)
        }
        val best = years.mapNotNull { y -> dateTime(y, month, day, hour, minute) }
            .map { it to it.toInstant(KST).toEpochMilli() }
            .minByOrNull { abs(it.second - receivedAtMs) } ?: return null
        if (abs(best.second - receivedAtMs) > MAX_SKEW_MS) return null
        return Resolved(MINUTE.format(best.first), best.second)
    }

    /** The hour in Korea time (yyyyMMddHH). */
    fun hourKey(ms: Long): String = HOUR.format(Instant.ofEpochMilli(ms).atOffset(KST))

    /** The date in Korea time (yyyyMMdd). */
    fun dayKey(ms: Long): String = DAY.format(Instant.ofEpochMilli(ms).atOffset(KST))

    private fun dateTime(y: Int, mo: Int, d: Int, h: Int, mi: Int): LocalDateTime? = try {
        LocalDateTime.of(y, mo, d, h, mi)
    } catch (e: DateTimeException) {
        null
    }
}
