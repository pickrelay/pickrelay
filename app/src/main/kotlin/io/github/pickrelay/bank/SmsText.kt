package io.github.pickrelay.bank

/** Tidies message text for the rules, so line breaks and spaces that differ between banks read the same. */
object SmsText {
    /** A text longer than this is not a bank alert and is not given to the rules (this also bounds regex time). */
    const val MAX_LENGTH = 1000

    private val INTERNATIONAL = Regex("""\[\s*(국제|국외)\s*발신\s*]""")
    private val FOREIGN_MARK = Regex("""(국제|국외|해외)\s*발신""")
    private val WEB_TAG = Regex("""\[\s*[Ww][Ee][Bb]\s*발신\s*]""")

    /** `[국제발신]`·`[국외발신]`: may be a text from abroad posing as a bank, so the whole message is dropped. */
    fun isInternational(raw: String): Boolean = INTERNATIONAL.containsMatchIn(raw)

    /**
     * Whether the body has a foreign-sender mark (국제·국외·해외 발신) anywhere, with or without brackets or a space
     * between (checked after [flatten]). The message is not dropped; only the deposit is marked
     * ([ParsedDeposit.foreign]). A bracketed `[국제발신]`·`[국외발신]` never gets this far: [isInternational] drops it first.
     */
    fun hasForeignMark(raw: String): Boolean = FOREIGN_MARK.containsMatchIn(flatten(raw))

    /**
     * One line of text: removes `[Web발신]`, turns each run of line breaks, tabs, U+3000 (ideographic space) and
     * no-break spaces into one space, and trims both ends. Zero-width characters (U+200B and the like) are removed.
     * A name that a bank message pads with U+3000 comes out as just the name.
     */
    fun flatten(raw: String): String {
        val noTag = WEB_TAG.replace(raw, " ")
        val sb = StringBuilder(noTag.length)
        var pendingSpace = false
        for (ch in noTag) {
            when {
                // Zero-width space, non-joiner and joiner, and the byte order mark
                ch == '\u200B' || ch == '\u200C' || ch == '\u200D' || ch == '\uFEFF' -> Unit
                // No-break, ideographic, figure and narrow no-break spaces
                Character.isWhitespace(ch) || ch == '\u00A0' || ch == '\u3000' || ch == '\u2007' || ch == '\u202F' ->
                    pendingSpace = sb.isNotEmpty()
                else -> {
                    if (pendingSpace) sb.append(' ')
                    pendingSpace = false
                    sb.append(ch)
                }
            }
        }
        return sb.toString()
    }
}
