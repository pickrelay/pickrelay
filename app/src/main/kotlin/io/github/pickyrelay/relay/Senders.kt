package io.github.pickyrelay.relay

import io.github.pickyrelay.recipe.RecipeText

/**
 * Telling whether two senders of texts are the same one. Phones write the same number in different ways:
 * `010-1234-5678`, `01012345678`, `+82 10-1234-5678`. Senders with letters (`EXAMPLESHOP`, `VM-EXBANK-S`) are names.
 */
object Senders {
    /**
     * What a sender is compared by, so a screen can group senders with it: the digits of a number (without the `+` or
     * the `00` in front of an international number), the middle part of a name shaped like an Indian DLT header
     * (`VM-EXBANK-S` gives `exbank`), or else the whole name, trimmed, in small letters. Senders with equal keys are
     * always the same. One number written the international way and the national way has two keys; [same] still
     * finds them the same.
     */
    fun key(address: String): String = read(address).key

    /**
     * Whether [a] and [b] are the same sender.
     *
     * Numbers: spaces, dashes, dots and brackets do not count, and `00` in front counts as `+`. Two numbers written
     * the international way (with `+`) or two written the national way are the same only when their digits are
     * equal. One of each is the same when the international one is a country code followed by the national one, with
     * or without its one leading trunk `0`: `+82 10-1234-5678` and `010-1234-5678`, `+1 202 555 0100` and
     * `202 555 0100`. At least 7 digits must match then, so short codes must be equal. A leading `011` is a Korean
     * mobile number, not the way out of a country.
     *
     * Names: the same when their [key]s are, so `VM-EXBANK-S`, `AD-EXBANK` and `EXBANK` are one sender. In India the
     * two letters in front (the network) and the letter at the end (the kind of text) change from text to text.
     */
    fun same(a: String, b: String): Boolean = same(read(a), read(b))

    /**
     * Whether [address] is a number written the international way, with `+` or `00` in front. A bank's own short
     * number that arrives so may have been sent from abroad in the bank's name.
     */
    fun isInternational(address: String): Boolean = read(address).let { it.number && it.international && it.key.isNotEmpty() }

    /** Whether [sender] is one of [list], as [same] tells. */
    fun inList(sender: String, list: Collection<String>): Boolean {
        val s = read(sender)
        return list.any { same(s, read(it)) }
    }

    /** A sender as compared. [international]: a number written with `+` or `00` in front; [key] is what follows. */
    private class Sender(val key: String, val number: Boolean, val international: Boolean)

    private fun read(address: String): Sender {
        // Character by character (code point), as contracts/recipe/reading.md §3 says: a letter or a digit outside
        // the first 65,536 characters is one character, not two halves.
        val t = RecipeText.trimBlank(address)
        if (t.codePoints().anyMatch { Character.isLetter(it) }) {
            val header = DLT_HEADER.matchEntire(t)?.groupValues?.get(1)
            return Sender((header ?: t).lowercase(), number = false, international = false)
        }
        // Digits of any script count. Spaces, dashes, dots, brackets and other marks do not.
        val digits = StringBuilder()
        var plus = false
        var i = 0
        while (i < t.length) {
            val c = t.codePointAt(i)
            i += Character.charCount(c)
            val d = Character.digit(c, 10)
            if (d >= 0) digits.append('0' + d) else if (c == '+'.code && digits.isEmpty()) plus = true
        }
        if (!plus && digits.startsWith("00")) return Sender(digits.substring(2), number = true, international = true)
        return Sender(digits.toString(), number = true, international = plus)
    }

    private fun same(a: Sender, b: Sender): Boolean = when {
        a.key.isEmpty() || b.key.isEmpty() -> false
        a.key == b.key -> true
        !a.number || !b.number || a.international == b.international -> false
        a.international -> sameAcrossBorder(abroad = a.key, home = b.key)
        else -> sameAcrossBorder(abroad = b.key, home = a.key)
    }

    /**
     * Whether the international number [abroad] (the digits after `+`) is its country code followed by the national
     * number [home], with or without the trunk `0` in front of [home]. A `0` the international number keeps (as in
     * Italy, `+39 06…`) is part of the number.
     */
    private fun sameAcrossBorder(abroad: String, home: String): Boolean {
        val code = countryCodeLength(abroad)
        if (code == 0 || abroad.length - code < MIN_DIGITS) return false
        val rest = abroad.substring(code)
        return rest == home || "0$rest" == home
    }

    /**
     * How many digits in front of [abroad] are its country code; 0 when it cannot start with one. No country code is
     * the start of another (ITU-T E.164): `1` and `7` have one digit, those in [TWO_DIGIT_CODES] two, all others three.
     * So `+82 2…` has the code `82`, never `822`.
     */
    private fun countryCodeLength(abroad: String): Int = when {
        abroad.isEmpty() || abroad[0] == '0' -> 0
        abroad[0] == '1' || abroad[0] == '7' -> 1
        abroad.take(2) in TWO_DIGIT_CODES -> 2
        else -> 3
    }

    /** At least this many digits must match when a number is written once with and once without its country code. */
    private const val MIN_DIGITS = 7

    /** India's sender names (DLT headers): two letters, a dash, the sender's own part, maybe a dash and a letter. */
    private val DLT_HEADER = Regex("[A-Za-z]{2}-([A-Za-z0-9]{3,9})(?:-[STPGstpg])?")

    /** The country codes with two digits (ITU-T E.164). */
    private val TWO_DIGIT_CODES = setOf(
        "20", "27", "30", "31", "32", "33", "34", "36", "39", "40", "41", "43", "44", "45", "46", "47", "48", "49",
        "51", "52", "53", "54", "55", "56", "57", "58", "60", "61", "62", "63", "64", "65", "66", "81", "82", "84",
        "86", "90", "91", "92", "93", "94", "95", "98",
    )
}
