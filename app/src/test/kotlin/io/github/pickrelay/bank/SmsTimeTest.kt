package io.github.pickrelay.bank

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Test

class SmsTimeTest {
    /**
     * Cases from bank-vectors/year.json, shaped `{"cases": [{"id", "sms": {"year" (missing when the text prints
     * none), "month", "day", "hour", "minute"}, "receivedAt", "expect"}]}`, where `expect` is the smsTime, or null
     * when the time must be refused.
     */
    @Test
    fun vectors() {
        val data = Vectors.load("year")
        assumeTrue("bank-vectors/year.json is not in this repository yet", data != null)
        for (c in Json.parseToJsonElement(data!!).jsonObject.getValue("cases").jsonArray.map { it.jsonObject }) {
            val s = c.getValue("sms").jsonObject
            val got = SmsTime.resolve(
                s.numberOrNull("year"), s.number("month"), s.number("day"), s.number("hour"), s.number("minute"),
                Vectors.iso(c.string("receivedAt")),
            )
            assertEquals(c.string("id"), c.stringOrNull("expect"), got?.smsTime)
        }
    }

    /** The same rules on invented cases: the nearest year, a printed year, the 36-hour limit, dates that do not exist. */
    @Test
    fun resolvesTheTimeInTheText() {
        val at = Vectors.iso("2026-11-28T22:30:00+09:00")
        // No year in the text: the year that puts it nearest to when it arrived, in Korea time
        assertEquals(SmsTime.Resolved("202611282210", Vectors.iso("2026-11-28T22:10:00+09:00")), SmsTime.resolve(null, 11, 28, 22, 10, at))
        assertEquals("sent Dec 31, arrived Jan 1", "202612312359", SmsTime.resolve(null, 12, 31, 23, 59, Vectors.iso("2027-01-01T00:05:00+09:00"))?.smsTime)
        assertEquals("sent Jan 1, arrived Dec 31", "202701010001", SmsTime.resolve(null, 1, 1, 0, 1, Vectors.iso("2026-12-31T23:58:00+09:00"))?.smsTime)
        // 15:30 UTC on Dec 31 is already Jan 1 in Korea, and the time in the text is Korea time
        assertEquals(
            SmsTime.Resolved("202701010020", Vectors.iso("2027-01-01T00:20:00+09:00")),
            SmsTime.resolve(null, 1, 1, 0, 20, Vectors.iso("2026-12-31T15:30:00Z")),
        )
        // A printed year is taken as it is, also across the turn of the year, and within the same 36 hours
        assertEquals("202611282215", SmsTime.resolve(2026, 11, 28, 22, 15, at)?.smsTime)
        assertNull("printed year a year off", SmsTime.resolve(2025, 11, 28, 22, 15, at))
        assertEquals("202612312350", SmsTime.resolve(2026, 12, 31, 23, 50, Vectors.iso("2027-01-01T00:10:00+09:00"))?.smsTime)
        assertEquals("202611271030", SmsTime.resolve(2026, 11, 27, 10, 30, at)?.smsTime)
        assertNull("printed year, 36 hours and a minute off", SmsTime.resolve(2026, 11, 27, 10, 29, at))
        // Up to 36 hours either side of the time it arrived, and not a minute more
        assertEquals("202611271030", SmsTime.resolve(null, 11, 27, 10, 30, at)?.smsTime)
        assertNull(SmsTime.resolve(null, 11, 27, 10, 29, at))
        assertEquals("202611301030", SmsTime.resolve(null, 11, 30, 10, 30, at)?.smsTime)
        assertNull(SmsTime.resolve(null, 11, 30, 10, 31, at))
        // Feb 29 only in a leap year
        assertEquals("202802291000", SmsTime.resolve(null, 2, 29, 10, 0, Vectors.iso("2028-02-29T12:00:00+09:00"))?.smsTime)
        for ((why, r) in listOf(
            "Feb 30" to SmsTime.resolve(null, 2, 30, 10, 0, Vectors.iso("2027-02-28T10:00:00+09:00")),
            "Feb 29 near a year without it" to SmsTime.resolve(null, 2, 29, 10, 0, Vectors.iso("2027-03-01T09:00:00+09:00")),
            "printed year without Feb 29" to SmsTime.resolve(2026, 2, 29, 10, 0, Vectors.iso("2026-03-01T09:00:00+09:00")),
            "Nov 31" to SmsTime.resolve(null, 11, 31, 10, 0, at),
            "month 0" to SmsTime.resolve(null, 0, 28, 22, 10, at),
            "month 13" to SmsTime.resolve(null, 13, 28, 22, 10, at),
            "day 0" to SmsTime.resolve(null, 11, 0, 22, 10, at),
            "day 32" to SmsTime.resolve(null, 11, 32, 22, 10, at),
            "hour 24" to SmsTime.resolve(null, 11, 28, 24, 10, at),
            "hour -1" to SmsTime.resolve(null, 11, 28, -1, 10, at),
            "minute 60" to SmsTime.resolve(null, 11, 28, 22, 60, at),
            "minute -1" to SmsTime.resolve(null, 11, 28, 22, -1, at),
        )) {
            assertNull(why, r)
        }
    }

    @Test
    fun hourAndDayKeysAreKst() {
        val utcLate = Vectors.iso("2026-12-31T15:30:00Z") // 00:30 on Jan 1, 2027 in Korea
        assertEquals("2027010100", SmsTime.hourKey(utcLate))
        assertEquals("20270101", SmsTime.dayKey(utcLate))
        val utcBefore = Vectors.iso("2026-12-31T14:59:00Z") // 23:59 on Dec 31 in Korea
        assertEquals("2026123123", SmsTime.hourKey(utcBefore))
        assertEquals("20261231", SmsTime.dayKey(utcBefore))
    }

    private fun JsonObject.string(key: String): String = getValue(key).jsonPrimitive.content
    private fun JsonObject.stringOrNull(key: String): String? = this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.content
    private fun JsonObject.number(key: String): Int = getValue(key).jsonPrimitive.int
    private fun JsonObject.numberOrNull(key: String): Int? = this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.int
}
