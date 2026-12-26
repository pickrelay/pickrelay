package io.github.pickyrelay.sms

import io.github.pickyrelay.relay.Destination
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.Reading
import io.github.pickyrelay.relay.Settings

/** Senders, words and choices for the text tests. All invented: no real person, number or company. */
object TextFixtures {
    /** "Now" in the tests. It falls on a whole second, so an MMS date (kept in seconds) gives it back exactly. */
    const val NOW = 1_797_639_247_000L

    /** A minute, an hour and a day, in milliseconds. */
    const val MINUTE = 60L * 1000
    const val HOUR = 60 * MINUTE
    const val DAY = 24 * HOUR

    /** A short number of the kind companies send from. The person picked it. */
    const val SHORT = "1588-0000"

    /** Almost the same short number, not picked: a sender must be the same one, not look alike. */
    const val SHORT_NEAR = "1588-0001"

    /** A mobile number the person picked. */
    const val MOBILE = "010-1234-5678"

    /** The same mobile number with the country code in front, as some phones write it. */
    const val MOBILE_WORLD = "+82 10-1234-5678"

    /** Mobile numbers nobody picked (made up). */
    const val STRANGER = "010-0000-1111"
    const val STRANGER_2 = "010-0000-2222"

    /** A sender that shows a name instead of a number. */
    const val NAMED = "EXAMPLESHOP"

    /** The person's server. Nothing is sent in these tests: what waits to be sent is read from the database. */
    val SERVER = Destination("https://example.com/hook")

    /** Texts on, only from [senders]. */
    fun picked(vararg senders: String, server: Destination? = SERVER) =
        Settings(texts = Reading(Mode.PICKED, picked = senders.toSet()), destination = server)

    /** Texts on, from every sender but [skipped]. */
    fun all(vararg skipped: String, server: Destination? = SERVER) =
        Settings(texts = Reading(Mode.ALL, skipped = skipped.toSet()), destination = server)

    /** Texts off. */
    fun off() = Settings(texts = Reading(Mode.OFF), destination = SERVER)

    /** A text part of an MMS. */
    fun words(text: String) = FakeSmsStore.Part("text/plain", text)

    /** A picture in an MMS: it counts as content and is never read. */
    val PHOTO = FakeSmsStore.Part("image/jpeg", null)

    /** The layout part (SMIL) of an MMS: not content. */
    val LAYOUT = FakeSmsStore.Part(FakeSmsStore.SMIL, "<smil><body><par><text src=\"text_0.txt\"/></par></body></smil>")

    /** An MMS date for the moment [ms]: the store keeps MMS dates in seconds. */
    fun sec(ms: Long): Long = ms / 1000
}
