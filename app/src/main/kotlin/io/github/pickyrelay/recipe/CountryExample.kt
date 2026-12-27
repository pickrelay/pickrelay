package io.github.pickyrelay.recipe

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * What an alert about money looks like in one country, as the recipe list tells it (contracts/list.md §2-3): what
 * the screens show before the app has read anything, and the made-up alert a test sends. Everything in it is made up.
 * An example never says what to read or where to send.
 *
 * It comes with the recipe list, not with the app, so that a country is added without a new version of the app. A
 * country without one is shown the app's own example of no country (the screen texts `main_flow_any`,
 * `test_alert_title` and `test_alert_text`).
 *
 * @param sample a few words for the band of the first screen
 * @param sender a number shaped like the ones alerts come from in that country, for the hint of the field where a
 *   sender is typed
 * @param alert one made-up alert: what the preview "what will be sent" shows, and what a test sends
 */
class CountryExample(val sample: String?, val sender: String?, val alert: ExampleAlert?) {
    companion object {
        private val COUNTRY = Regex("[A-Z]{2}")
        private val SENDER = Regex("[A-Za-z0-9][A-Za-z0-9 ._&+-]{0,18}[A-Za-z0-9]")
        private val PACKAGE = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+")
        private const val MAX_NAME = 40
        private const val MAX_TITLE = 100
        private const val MAX_TEXT = 300

        /**
         * The examples a list holds, by country. An entry this app cannot read (a kind of alert a later list added, a
         * field that is not what it must be) is left out whole: that country then has no example. Of an entry only
         * what is named here is read; anything else in it is not looked at.
         */
        fun all(element: JsonElement?): Map<String, CountryExample> {
            val out = LinkedHashMap<String, CountryExample>()
            for ((country, value) in (element as? JsonObject).orEmpty()) {
                if (!COUNTRY.matches(country)) continue
                out[country] = one(value as? JsonObject ?: continue) ?: continue
            }
            return out
        }

        /** The object a field must be when it is there. */
        private object Unreadable

        private fun one(entry: JsonObject): CountryExample? {
            val sample = line(entry, "sample", MAX_NAME).orNull { return null }
            val sender = text(entry, "sender").orNull { return null }?.also { if (!SENDER.matches(it)) return null }
            val alert = when (val written = entry["alert"]) {
                null -> null
                is JsonObject -> alert(written) ?: return null
                else -> return null
            }
            if (sample == null && sender == null && alert == null) return null
            return CountryExample(sample, sender, alert)
        }

        private fun alert(entry: JsonObject): ExampleAlert? {
            val text = line(entry, "text", MAX_TEXT).orNull { return null } ?: return null
            val sorted = when (val written = entry["sorted"]) {
                null -> null
                is JsonObject -> sorted(written) ?: return null
                else -> return null
            }
            return when (text(entry, "source").orNull { return null }) {
                "sms" -> {
                    if (entry["app"] != null || entry["label"] != null || entry["title"] != null) return null
                    val from = text(entry, "from").orNull { return null }?.takeIf(SENDER::matches) ?: return null
                    ExampleAlert.Text(from, text, sorted)
                }
                "push" -> {
                    if (entry["from"] != null) return null
                    val app = text(entry, "app").orNull { return null }?.takeIf(PACKAGE::matches) ?: return null
                    val label = line(entry, "label", MAX_NAME).orNull { return null } ?: return null
                    val title = line(entry, "title", MAX_TITLE).orNull { return null }
                    ExampleAlert.App(app, label, title, text, sorted)
                }
                else -> null
            }
        }

        private fun sorted(entry: JsonObject): ExampleAlert.Sorted? {
            val moneyIn = when (text(entry, "direction").orNull { return null }) {
                "in" -> true
                "out" -> false
                else -> return null
            }
            val amount = line(entry, "amount", MAX_NAME).orNull { return null } ?: return null
            val counterparty = line(entry, "counterparty", MAX_NAME).orNull { return null }
            val institution = line(entry, "institution", MAX_NAME).orNull { return null }
            return ExampleAlert.Sorted(moneyIn, amount, counterparty, institution)
        }

        /** The text of [name]: null when the field is not there, [Unreadable] when it is something else than a text. */
        private fun text(entry: JsonObject, name: String): Any? {
            val value = entry[name] ?: return null
            return (value as? JsonPrimitive)?.takeIf { it.isString }?.content ?: Unreadable
        }

        /** As [text], and one line to show as it is: not blank, not long, nothing in it that breaks the line or hides. */
        private fun line(entry: JsonObject, name: String, most: Int): Any? {
            val value = text(entry, name)
            if (value !is String) return value
            val fits = value.isNotBlank() && value == value.trim() && value.codePointCount(0, value.length) <= most &&
                value.codePoints().noneMatch { Character.isISOControl(it) || it == 0x2028 || it == 0x2029 }
            return if (fits) value else Unreadable
        }

        /** The text that was read, null when the field is not there; [unreadable] when it cannot be read. */
        private inline fun Any?.orNull(unreadable: () -> Nothing): String? = when (this) {
            null -> null
            is String -> this
            else -> unreadable()
        }
    }
}

/** The made-up alert of a country's example. */
sealed interface ExampleAlert {
    val text: String

    /** What the preview shows in the place of the alert as it arrives; null where no recipe sorts it. */
    val sorted: Sorted?

    /** A text of the sender [from], written as a recipe writes senders. */
    class Text(val from: String, override val text: String, override val sorted: Sorted?) : ExampleAlert

    /** A notification of the app [app] (its package name), which the screens call [label]. */
    class App(val app: String, val label: String, val title: String?, override val text: String, override val sorted: Sorted?) : ExampleAlert

    /**
     * The alert as a recipe of that country sorts it, in the words the screen shows.
     *
     * @param moneyIn money came in; else it went out
     * @param amount the amount, letter for letter as the screen shows it
     * @param institution the name of the bank
     */
    class Sorted(val moneyIn: Boolean, val amount: String, val counterparty: String?, val institution: String?)
}
