package io.github.pickrelay.relay

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** What is sent to the server for one alert (contracts/event, schema 1). Its fields are written in this order. */
@Serializable
data class Event(
    val schema: Int = 1,
    val eventId: String,
    val test: Boolean,
    val recipe: RecipeRef?,
    val raw: Raw,
)

@Serializable
data class RecipeRef(val id: String, val version: Int)

/** The alert as it arrived (raw.v1). */
@Serializable
data class Raw(
    val type: String = "raw.v1",
    val source: String,
    val from: String?,
    val app: String?,
    val title: String?,
    val text: String?,
    val receivedAt: String,
    val redacted: Boolean,
)

object Events {
    private val json = Json {
        encodeDefaults = true
        explicitNulls = true
    }
    private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ssXXX")

    fun text(eventId: String, from: String?, text: String, receivedAt: Long, zone: ZoneId, test: Boolean = false): Event =
        Event(
            eventId = eventId, test = test, recipe = null,
            raw = Raw(source = "sms", from = from, app = null, title = null, text = text, receivedAt = time(receivedAt, zone), redacted = false),
        )

    /** [text] is left out when Android hid the content ([redacted]). */
    fun app(
        eventId: String, pkg: String, title: String?, text: String?, receivedAt: Long, redacted: Boolean, zone: ZoneId, test: Boolean = false,
    ): Event = Event(
        eventId = eventId, test = test, recipe = null,
        raw = Raw(
            source = "push", from = null, app = pkg, title = title, text = if (redacted) null else text,
            receivedAt = time(receivedAt, zone), redacted = redacted,
        ),
    )

    /** The bytes that are sent and signed: UTF-8 JSON on one line, without a byte order mark. */
    fun encode(event: Event): ByteArray = json.encodeToString(Event.serializer(), event).encodeToByteArray()

    /** The moment in the phone's time zone with its offset, to the second: 2026-12-19T09:14:07+09:00. */
    fun time(ms: Long, zone: ZoneId): String = Instant.ofEpochMilli(ms).truncatedTo(ChronoUnit.SECONDS).atZone(zone).format(TIME)
}
