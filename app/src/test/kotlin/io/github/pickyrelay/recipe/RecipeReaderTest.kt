package io.github.pickyrelay.recipe

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/** The parts of reading a text that contracts/recipe/reading.md spells out: one line, numbers, times, the choice of sources. */
class RecipeReaderTest {
    private val seoul = ZoneId.of("Asia/Seoul")
    private val at = RepoFiles.iso("2026-11-28T22:30:00+09:00")

    @Test
    fun aTextBecomesOneLine() {
        assertEquals("농협 입금 1,000원", RecipeText.flatten("  농협\n입금\t\u3000 1,000원\r\n"))
        assertEquals("zero-width characters go", "입금", RecipeText.flatten("입\u200B금\uFEFF\u200C\u200D"))
        assertEquals("a no-break space is a space", "a b", RecipeText.flatten("a\u00A0\u202Fb"))
        assertEquals("every blank of the list", "a b", RecipeText.flatten("a\u0009\u000B\u000C\u001C\u001F\u1680\u2000\u200A\u2028\u2029\u205Fb"))
        assertEquals("a tag stays", "[Web발신] 입금", RecipeText.flatten("[Web발신]\n입금"))
        assertEquals("U+0085 is not in the list of blanks", "a\u0085b", RecipeText.flatten("a\u0085b"))
        assertEquals("", RecipeText.flatten(" \n\t "))
    }

    @Test
    fun numbersAreWrittenAsPlainDecimals() {
        val korea = NumberFormat(group = ",", decimal = null)
        val europe = NumberFormat(group = ".", decimal = ",")
        fun n(text: String, format: NumberFormat? = korea, signed: Boolean = false) = RecipeReader.number(text, format, signed)
        assertEquals("73000", n("73,000"))
        assertEquals("1204500", n(" 1,204,500 "))
        assertEquals("7", n("007"))
        assertEquals("0", n("000"))
        assertEquals("the part after the dot stays as written", "12.50", n("12.50"))
        assertEquals("1234.50", n("1.234,50", europe))
        assertEquals("0.50", n("0,50", europe))
        assertEquals("1000", n("1 000", NumberFormat(group = " ", decimal = null)))
        assertEquals("no format at all", "1500", n("1500", null))
        assertEquals("-5000", n("-5,000", signed = true))
        assertEquals("zero has no sign", "0", n("-0", signed = true))
        assertNull("only a balance may be below zero", n("-5,000"))
        for (bad in listOf("", " ", ",", "12.", ".5", "1.2.3", "１２", "1e3", "12원", "+5", "1".repeat(31))) assertNull(bad, n(bad))
        assertEquals("thirty digits still fit", "1".repeat(30), n("1".repeat(30)))
    }

    @Test
    fun aTextWithoutAYearGetsTheNearestOne() {
        fun time(vararg kv: Pair<String, String>, received: Long = at, zone: ZoneId = seoul) = RecipeReader.moment(mapOf(*kv), zone, received)?.text
        fun md(month: String, day: String, hour: String, minute: String, received: String) =
            time("month" to month, "day" to day, "hour" to hour, "minute" to minute, received = RepoFiles.iso(received))
        assertEquals("2026-11-28T22:10:00+09:00", md("11", "28", "22", "10", "2026-11-28T22:30:00+09:00"))
        assertEquals("sent on 31 December, arrived on 1 January", "2026-12-31T23:59:00+09:00", md("12", "31", "23", "59", "2027-01-01T00:05:00+09:00"))
        assertEquals("sent on 1 January, arrived on 31 December", "2027-01-01T00:01:00+09:00", md("1", "1", "0", "1", "2026-12-31T23:58:00+09:00"))
        assertEquals("15:30 UTC on 31 December is 1 January in Korea", "2027-01-01T00:20:00+09:00", md("01", "01", "00", "20", "2026-12-31T15:30:00Z"))
        // A text that arrives days late is still a real transaction: its own time stands.
        assertEquals("2026-11-20T10:29:00+09:00", md("11", "20", "10", "29", "2026-11-28T22:30:00+09:00"))
        assertEquals("2026-06-01T00:00:00+09:00", md("06", "01", "00", "00", "2026-11-28T22:30:00+09:00"))
        assertEquals("29 February of a leap year", "2028-02-29T10:00:00+09:00", md("02", "29", "10", "00", "2028-02-29T12:00:00+09:00"))
        assertNull("29 February with no leap year near", md("02", "29", "10", "00", "2027-03-01T09:00:00+09:00"))
        assertNull("30 February", md("02", "30", "10", "00", "2027-02-28T10:00:00+09:00"))
        assertNull("31 November", md("11", "31", "10", "00", "2026-11-28T22:30:00+09:00"))
        for ((month, day, hour, minute) in listOf(
            listOf("0", "28", "22", "10"), listOf("13", "28", "22", "10"), listOf("11", "0", "22", "10"), listOf("11", "32", "22", "10"),
            listOf("11", "28", "24", "10"), listOf("11", "28", "22", "60"), listOf("11", "28", "22", "1a"), listOf("11", "28", "", "10"),
            listOf("１１", "28", "22", "10"), listOf("11111", "28", "22", "10"),
        )) {
            assertNull("$month/$day $hour:$minute", md(month, day, hour, minute, "2026-11-28T22:30:00+09:00"))
        }
        assertNull("a rule that reads no hour", time("month" to "11", "day" to "28", "minute" to "10"))
    }

    @Test
    fun aWrittenYearAndSecondsAreTaken() {
        fun time(vararg kv: Pair<String, String>, zone: ZoneId = seoul) = RecipeReader.moment(mapOf(*kv), zone, at)
        val base = arrayOf("month" to "11", "day" to "28", "hour" to "22", "minute" to "15")
        assertEquals("two digits are a year of this century", "2026-11-28T22:15:00+09:00", time("year" to "26", *base)?.text)
        assertEquals("2026-11-28T22:15:00+09:00", time("year" to "2026", *base)?.text)
        assertEquals("a written year is not doubted, even a year off", "2025-11-28T22:15:00+09:00", time("year" to "25", *base)?.text)
        assertEquals("2026-11-28T22:15:07+09:00", time("second" to "07", *base)?.text)
        assertNull("second 60", time("second" to "60", *base))
        assertNull("a year that is no number", time("year" to "2O26", *base))
        assertNull("29 February of a written year without it", time("year" to "26", "month" to "02", "day" to "29", "hour" to "10", "minute" to "00"))
        val moment = checkNotNull(time(*base))
        assertEquals("the same minute in UTC, for the key", "202611281315", moment.utcMinute)
        assertEquals(RepoFiles.iso("2026-11-28T22:15:00+09:00"), moment.ms)
    }

    @Test
    fun theOffsetIsTheOneOfTheZoneAtThatTime() {
        fun time(zone: String, received: String, month: String, day: String, hour: String, minute: String) = RecipeReader.moment(
            mapOf("month" to month, "day" to day, "hour" to hour, "minute" to minute), ZoneId.of(zone), RepoFiles.iso(received),
        )?.text
        assertEquals("no offset is written Z", "2026-01-15T10:00:00Z", time("Europe/London", "2026-01-15T10:00:30Z", "01", "15", "10", "00"))
        assertEquals("2026-07-15T10:00:00+01:00", time("Europe/London", "2026-07-15T09:00:30Z", "07", "15", "10", "00"))
        assertEquals("India is five and a half hours ahead", "2026-07-15T10:00:00+05:30", time("Asia/Kolkata", "2026-07-15T04:31:00Z", "07", "15", "10", "00"))
        // A time the clocks skip, and a time they show twice: the offset from before the change.
        assertEquals("2026-03-08T02:30:00-05:00", time("America/New_York", "2026-03-08T07:31:00Z", "03", "08", "02", "30"))
        assertEquals("2026-11-01T01:30:00-04:00", time("America/New_York", "2026-11-01T05:31:00Z", "11", "01", "01", "30"))
    }

    /** Only the sources the person chose are looked at: the same recipe reads less on a phone that chose less. */
    @Test
    fun onlyChosenSourcesAreRead() {
        val bank = RepoFiles.bank
        val text = "농협 입금150,000원 12/03 09:12 351-****-5678-90 김철수 잔액1,204,500원"
        val sms = Incoming(Channel.SMS, from = "15882100", app = null, title = null, text = text, receivedAt = RepoFiles.iso("2026-12-03T09:12:41+09:00"))
        fun rows(vararg ids: String): (RecipeSource) -> Boolean = { it.institution in ids }
        assertTrue(RecipeReader.read(bank, sms, rows("nh")) is Reading.Details)
        // The number is the same for the bank and its local co-operatives: either row reads it, with the same result.
        val local = RecipeReader.read(bank, sms, rows("nh-local"))
        assertEquals(RepoFiles.sorted((RecipeReader.read(bank, sms, rows("nh")) as Reading.Details).parsed), RepoFiles.sorted((local as Reading.Details).parsed))
        assertEquals("nh", local.parsed.getValue("institution").let { (it as JsonPrimitive).content })
        assertEquals(Reading.None, RecipeReader.read(bank, sms, rows("kb", "woori")))
        assertEquals(Reading.None, RecipeReader.read(bank, sms) { false })
        // A source without texts chosen: the app's notifications are still read.
        val push = Incoming(Channel.PUSH, from = null, app = "nh.smart.nhcok", title = "NH콕뱅크", text = text, receivedAt = sms.receivedAt)
        assertTrue(RecipeReader.read(bank, push) { it is PushSource } is Reading.Details)
        assertEquals(Reading.None, RecipeReader.read(bank, push) { it is SmsSource })
    }

    @Test
    fun whatMarksADetailedReading() {
        val bank = RepoFiles.bank
        val received = RepoFiles.iso("2026-12-03T09:12:41+09:00")
        fun sms(from: String, text: String) = RecipeReader.read(bank, Incoming(Channel.SMS, from, null, null, text, received))
        val plain = sms("1588-2100", "농협 입금150,000원 12/03 09:12 351-****-5678-90 김철수 잔액1,204,500원") as Reading.Details
        assertEquals("e27bfd3715101fa962dc5dc72a63e7b1", plain.dedupeKey)
        assertTrue("a balance makes the key strong", plain.strong)
        assertEquals("{}", plain.parsed.getValue("extra").toString())
        val abroad = sms("+82 1588 2100", "농협 입금150,000원 12/03 09:12 351-****-5678-90 김철수 잔액1,204,500원") as Reading.Details
        assertEquals("true", abroad.parsed.getValue("extra").jsonObject.getValue("foreignSender").toString())
        assertEquals("the same transaction, so the same key", plain.dedupeKey, abroad.dedupeKey)
        val hidden = sms("15882100", "농협 입금150,000원 12/03 09:12 351-****-5678-90 김철수 잔액*******원") as Reading.Details
        assertEquals("null", hidden.parsed.getValue("balance").toString())
        assertEquals("true", hidden.parsed.getValue("extra").jsonObject.getValue("balanceMasked").toString())
        assertTrue("without a balance the key is weak", !hidden.strong)
        // A word the rule must not take: the original text still goes, without details.
        assertEquals(Reading.Original, sms("15882100", "농협 입금취소150,000원 12/03 09:12 351-****-5678-90 김철수 잔액1,204,500원"))
        assertEquals(Reading.Filtered, sms("15882100", "농협 인증번호 000000 3분 안에 입력해 주세요"))
        assertEquals(Reading.None, sms("010-1234-5678", "농협 입금150,000원 12/03 09:12 351-****-5678-90 김철수 잔액1,204,500원"))
    }

    /** A text longer than a bank ever sends is passed on as it is: no rule looks at it. */
    @Test
    fun aVeryLongTextGetsNoDetails() {
        // The rules of the repository take no name longer than 40 characters, so this one is written for the test.
        val rules = RepoFiles.bankJson.getValue("parse").jsonArray
        val loose = JsonObject(
            rules[0].jsonObject + ("pattern" to JsonPrimitive("^농협 입금([0-9,]+)원 ([0-9]{2})/([0-9]{2}) ([0-9]{2}):([0-9]{2}) ([0-9*-]+) (.+?) 잔액([0-9,*]+)원$")),
        )
        val bank = checkNotNull(Recipes.load(JsonObject(RepoFiles.bankJson + ("parse" to JsonArray(listOf(loose))))))
        val deposit = "농협 입금150,000원 12/03 09:12 351-****-5678-90 "
        val tail = " 잔액1,204,500원"
        fun named(length: Int) = deposit + "가".repeat(length - deposit.length - tail.length) + tail
        fun read(text: String) = RecipeReader.read(bank, Incoming(Channel.SMS, "15882100", null, null, text, RepoFiles.iso("2026-12-03T09:12:41+09:00")))
        assertEquals(RecipeText.MAX_LENGTH, named(RecipeText.MAX_LENGTH).length)
        assertTrue(read(named(RecipeText.MAX_LENGTH)) is Reading.Details)
        assertEquals(Reading.Original, read(named(RecipeText.MAX_LENGTH + 1)))
        assertEquals("U+0085 in a text: no rule reads it", Reading.Original, read("농협 입금150,000원 12/03 09:12 351-****-5678-90 김\u0085철수 잔액1,204,500원"))
    }
}
