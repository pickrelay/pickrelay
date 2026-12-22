package io.github.pickrelay.relay

import io.github.pickrelay.send.Signing
import org.junit.Assert.assertEquals
import org.junit.Test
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
}
