package io.github.pickrelay.bank

/**
 * The part of a message a rule reads. An SMS has only the text ([TEXT]); for bank app notifications each rule picks
 * one (`input` in the rule file).
 */
enum class RuleInput(val code: String) {
    /** SMS text, or a notification's expanded text (its short text if there is none). All bundled rules read this. */
    TEXT("text"),
    /** The notification's short text, when it differs from the expanded text */
    SHORT("short"),
    TITLE("title"),
    /** The title, then the text on the next line */
    TITLE_TEXT("title+text"),
    /** The lines of a multi-line notification (InboxStyle) */
    LINES("lines"),
    ;

    companion object {
        fun of(code: String): RuleInput? = entries.firstOrNull { it.code == code }
    }
}

/** One bank message. An SMS has only [text]. */
data class BankText(val text: String, val title: String = "", val short: String = "", val lines: String = "") {
    fun part(input: RuleInput): String = when (input) {
        RuleInput.TEXT -> text
        RuleInput.SHORT -> short
        RuleInput.TITLE -> title
        RuleInput.TITLE_TEXT -> if (title.isBlank() || text.isBlank()) "" else "$title\n$text"
        RuleInput.LINES -> lines
    }

    /** All parts that have text, one per line, for checks that drop the whole message (such as `[국제발신]`). */
    val all: String get() = listOf(title, text, short, lines).filter { it.isNotBlank() }.joinToString("\n")

    val isBlank: Boolean get() = all.isEmpty()
}
