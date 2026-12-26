package io.github.pickyrelay.fake

import io.github.pickyrelay.send.TestSend

/**
 * Made-up examples that the screens show while the app has no engine yet. They are sample data, not screen
 * text: a notification is shown the way its sender wrote it, so these do not follow the app's language.
 */
object Samples {
    /** What an alert about money looks like in this country, in a few words. */
    fun heroLine(country: String): String = when (country) {
        "IN" -> "₹1,500 received"
        else -> "입금 73,000원"
    }

    const val DESTINATION_URL = "https://example.com/hook"

    /** The server's name inside [DESTINATION_URL]: what the screens show for "send to". */
    const val DESTINATION_HOST = "example.com"
    const val SECRET_KEY = "K7QF2M4X9RTD7Q2F"
    const val SECOND_SECRET_KEY = "W3HN8BVC5JZPM4XK"

    /** The raw text of the alert that the previews show. A test send sends this very alert (send/TestSend). */
    const val RAW_TEXT = TestSend.TEST_TEXT
}
