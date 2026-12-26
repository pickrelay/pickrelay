package io.github.pickyrelay.relay

import io.github.pickyrelay.recipe.RecipeText
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * What is sent to the server for one alert (contracts/event, schema 1). Its fields are written in this order.
 *
 * @param recipe the recipe that read it; null (written as null) when the person chose the sender or app by hand
 * @param parsed what a rule of the recipe took out of the text (transaction.v1); left out when there is none, or the
 *   person does not send it
 * @param raw the alert as it arrived; left out when the person sends only [parsed]. One of the two is always there.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class Event(
    val schema: Int = 1,
    val eventId: String,
    val test: Boolean,
    val recipe: RecipeRef?,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val parsed: JsonObject? = null,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val raw: Raw? = null,
) {
    init {
        require(parsed != null || raw != null) { "an event carries the details, the original text, or both" }
        require(parsed == null || recipe != null) { "details come from a recipe" }
    }
}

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
        Event(eventId = eventId, test = test, recipe = null, raw = rawText(from, text, receivedAt, zone))

    /** [text] is left out when Android hid the content ([redacted]). */
    fun app(
        eventId: String, pkg: String, title: String?, text: String?, receivedAt: Long, redacted: Boolean, zone: ZoneId, test: Boolean = false,
    ): Event = Event(eventId = eventId, test = test, recipe = null, raw = rawApp(pkg, title, text, receivedAt, redacted, zone))

    /** A text as it arrived. */
    fun rawText(from: String?, text: String, receivedAt: Long, zone: ZoneId): Raw =
        Raw(source = "sms", from = from, app = null, title = null, text = text, receivedAt = time(receivedAt, zone), redacted = false)

    /** An app notification as it arrived; [text] is left out when Android hid the content ([redacted]). */
    fun rawApp(pkg: String, title: String?, text: String?, receivedAt: Long, redacted: Boolean, zone: ZoneId): Raw = Raw(
        source = "push", from = null, app = pkg, title = title, text = if (redacted) null else text,
        receivedAt = time(receivedAt, zone), redacted = redacted,
    )

    /**
     * What a recipe read. [parsed] goes when the person sends the details; [raw] goes when the person sends the
     * original text, and always when there are no details to send in its place.
     */
    fun byRecipe(eventId: String, recipe: RecipeRef, parsed: JsonObject?, raw: Raw, original: Boolean): Event =
        Event(eventId = eventId, test = false, recipe = recipe, parsed = parsed, raw = if (parsed == null || original) raw else null)

    /**
     * The bytes that are sent and signed: UTF-8 JSON on one line, without a byte order mark. Half of a UTF-16 pair
     * without its other half cannot be written in UTF-8: it goes as `?`, the way a recipe reads it
     * (contracts/recipe/reading.md §1).
     */
    fun encode(event: Event): ByteArray = RecipeText.wellFormed(json.encodeToString(Event.serializer(), event)).encodeToByteArray()

    /** The moment in the phone's time zone with its offset, to the second: 2026-12-19T09:14:07+09:00. */
    fun time(ms: Long, zone: ZoneId): String = Instant.ofEpochMilli(ms).truncatedTo(ChronoUnit.SECONDS).atZone(zone).format(TIME)
}
