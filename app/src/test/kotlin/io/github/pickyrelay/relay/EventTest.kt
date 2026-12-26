package io.github.pickyrelay.relay

import io.github.pickyrelay.send.Signing
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.time.ZoneId
import java.time.ZoneOffset

class EventTest {
    private val seoul = ZoneId.of("Asia/Seoul")

    /** The test case of contracts/signing.md §2, built by the app, gives the same bytes and the same signature. */
    @Test
    fun buildsTheContractsTestBodyByteForByte() {
        val at = java.time.OffsetDateTime.parse("2026-12-19T09:14:07+09:00").toInstant().toEpochMilli()
        val event = Events.text("01JF8M300000000000000TEST1", "15882100", "hello", at, seoul, test = true)
        val body = Events.encode(event)
        val expected = """{"schema":1,"eventId":"01JF8M300000000000000TEST1","test":true,"recipe":null,""" +
            """"raw":{"type":"raw.v1","source":"sms","from":"15882100","app":null,"title":null,"text":"hello",""" +
            """"receivedAt":"2026-12-19T09:14:07+09:00","redacted":false}}"""
        assertEquals(expected, body.decodeToString())
        assertEquals(231, body.size)
        assertEquals(
            "v1=a8b0a42d885b3c257e0e5dc0250feef708399ccbe35c8e5277a908c2c9d865a5",
            Signing.sign("K7QF2M4X9RTD7Q2F", 1797639247, body),
        )
    }

    @Test
    fun aHiddenNotificationGoesWithoutItsText() {
        val e = Events.app("01JF8N5H0V2C4E6G8J0M2P4R6W", "com.example.chat", "Chat", "Sensitive notification content hidden", 0, true, ZoneOffset.UTC)
        val json = Events.encode(e).decodeToString()
        assertEquals(
            """{"schema":1,"eventId":"01JF8N5H0V2C4E6G8J0M2P4R6W","test":false,"recipe":null,"raw":{"type":"raw.v1","source":"push",""" +
                """"from":null,"app":"com.example.chat","title":"Chat","text":null,"receivedAt":"1970-01-01T00:00:00Z","redacted":true}}""",
            json,
        )
    }

    @Test
    fun timesKeepTheOffsetAndDropMilliseconds() {
        assertEquals("2026-12-19T09:14:07+09:00", Events.time(1_797_639_247_999L, seoul))
        assertEquals("2026-12-19T00:14:07Z", Events.time(1_797_639_247_000L, ZoneOffset.UTC))
        assertEquals("2026-12-18T19:14:00-05:00", Events.time(1_797_639_240_000L, ZoneId.of("America/New_York")))
    }

    @Test
    fun keepsLettersOutsideAsciiAsTheyAre() {
        val e = Events.text("01JF8M300000000000000TEST1", null, "농협 입금 \"5만원\"\n끝", 0, ZoneOffset.UTC)
        val json = Events.encode(e).decodeToString()
        assertEquals(true, json.contains(""""from":null"""))
        assertEquals(true, json.contains(""""text":"농협 입금 \"5만원\"\n끝""""))
    }

    /**
     * Half of a UTF-16 pair without its other half cannot be written in UTF-8. It goes as a question mark, which is
     * also how a recipe reads it (contracts/recipe/reading.md §1): what the server gets is what the phone read.
     */
    @Test
    fun halfACharacterGoesAsAQuestionMark() {
        val broken = Events.app("01JF8M300000000000000TEST1", "com.example.bank", "알림\ude42", "입금 \ud83d 1,000원 \ud83d\ude42 끝\ud83d", 0, false, seoul)
        val mended = Events.app("01JF8M300000000000000TEST1", "com.example.bank", "알림?", "입금 ? 1,000원 \ud83d\ude42 끝?", 0, false, seoul)
        val body = Events.encode(broken)
        assertArrayEquals(Events.encode(mended), body)
        // The bytes are UTF-8 that reads back without a loss.
        val text = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(body)).toString()
        assertEquals(true, text.contains(""""title":"알림?""""))
        assertEquals(true, text.contains("\"text\":\"입금 ? 1,000원 \ud83d\ude42 끝?\""))

        val parsed = buildJsonObject {
            put("type", "transaction.v1")
            put("counterparty", "홍\ud83d길동")
        }
        val sent = Events.encode(Events.byRecipe("01JF8M300000000000000TEST1", RecipeRef("kr.bank.transactions", 1), parsed, Events.rawText("1588\ude42", "x", 0, seoul), original = true))
        assertEquals(true, sent.decodeToString().contains(""""counterparty":"홍?길동""""))
        assertEquals(true, sent.decodeToString().contains(""""from":"1588?""""))
    }

    private val details = buildJsonObject {
        put("type", "transaction.v1")
        put("amount", "73000")
    }

    @Test
    fun whatARecipeReadGoesWithItsNameAndItsDetails() {
        val raw = Events.rawText("15882100", "농협 입금73,000원", 0, ZoneOffset.UTC)
        val both = Events.encode(Events.byRecipe("01JF8M300000000000000TEST1", RecipeRef("kr.bank.transactions", 3), details, raw, original = true)).decodeToString()
        assertEquals(
            """{"schema":1,"eventId":"01JF8M300000000000000TEST1","test":false,"recipe":{"id":"kr.bank.transactions","version":3},""" +
                """"parsed":{"type":"transaction.v1","amount":"73000"},"raw":{"type":"raw.v1","source":"sms","from":"15882100","app":null,""" +
                """"title":null,"text":"농협 입금73,000원","receivedAt":"1970-01-01T00:00:00Z","redacted":false}}""",
            both,
        )
    }

    /** A part that is not sent is left out, never written as null (contracts/event). */
    @Test
    fun aPartThatIsNotSentIsLeftOut() {
        val raw = Events.rawText("15882100", "농협 입금73,000원", 0, ZoneOffset.UTC)
        val ref = RecipeRef("kr.bank.transactions", 3)
        val detailsOnly = Events.encode(Events.byRecipe("01JF8M300000000000000TEST1", ref, details, raw, original = false)).decodeToString()
        assertEquals(
            """{"schema":1,"eventId":"01JF8M300000000000000TEST1","test":false,"recipe":{"id":"kr.bank.transactions","version":3},""" +
                """"parsed":{"type":"transaction.v1","amount":"73000"}}""",
            detailsOnly,
        )
        // No details to send: the text as it arrived goes, also when the person turned it off.
        val nothingRead = Events.encode(Events.byRecipe("01JF8M300000000000000TEST1", ref, null, raw, original = false)).decodeToString()
        assertEquals(false, nothingRead.contains("parsed"))
        assertEquals(true, nothingRead.contains(""""raw":{"type":"raw.v1""""))
    }

    @Test
    fun anEventAlwaysCarriesSomethingAndDetailsOnlyWithARecipe() {
        assertEquals(true, runCatching { Event(eventId = "E", test = false, recipe = null) }.exceptionOrNull() is IllegalArgumentException)
        assertEquals(
            true,
            runCatching { Event(eventId = "E", test = false, recipe = null, parsed = details, raw = null) }.exceptionOrNull() is IllegalArgumentException,
        )
    }
}
