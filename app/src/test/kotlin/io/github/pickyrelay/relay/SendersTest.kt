package io.github.pickyrelay.relay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Telling senders apart. All numbers and names are invented. */
class SendersTest {
    /** [a] and [b] are the same sender, asked both ways round. */
    private fun same(a: String, b: String) {
        assertTrue("$a = $b", Senders.same(a, b))
        assertTrue("$b = $a", Senders.same(b, a))
    }

    /** [a] and [b] are different senders, asked both ways round. */
    private fun different(a: String, b: String) {
        assertFalse("$a != $b", Senders.same(a, b))
        assertFalse("$b != $a", Senders.same(b, a))
    }

    @Test
    fun oneNumberWrittenTheInternationalAndTheNationalWay() {
        same("+82 10-1234-5678", "010-1234-5678")
        same("+1 202 555 0100", "202 555 0100")
        same("+1 (202) 555-0100", "202.555.0100")
        same("+82 1588-0000", "1588-0000")
        same("+82 2-1234-5678", "02-1234-5678")
        // 00 in front counts as +.
        same("0082 10-1234-5678", "010-1234-5678")
        same("0082 10-1234-5678", "+82 10-1234-5678")
        // Some countries keep the 0 in the international way too.
        same("+39 06 1234 5678", "06 1234 5678")
        same("+44 (0)20 7946 0000", "020 7946 0000")
    }

    @Test
    fun theSameDigitsWithOtherMarks() {
        same("010-1234-5678", "01012345678")
        same("(02) 1234.5678", "02-1234-5678")
        same("1588-0000", "15880000")
        same(" +82 10 1234 5678 ", "+821012345678")
    }

    @Test
    fun twoNationalOrTwoInternationalNumbersNeedEqualDigits() {
        different("1588-0000", "031-588-0000")
        different("1588-0000", "010-1588-0000")
        different("1588-0000", "1588-0001")
        different("02-1234-5678", "032-1234-5678")
        different("02-123-4567", "010-2123-4567")
        different("010-1234-5678", "010-1234-5679")
        different("010-1234-5678", "10-1234-5678")
        different("+82 10-1234-5678", "+86 10-1234-5678")
    }

    @Test
    fun whatIsInFrontMustBeACountryCode() {
        // 822 and 447 are not country codes: 82 and 44 are, and the digits after them differ.
        different("+82 2-1234-5678", "1234-5678")
        different("+44 7700 900000", "700 900000")
        // A 0 that the international way keeps is part of the number.
        different("+39 06 1234 5678", "612 345 678")
    }

    @Test
    fun shortCodesMustBeEqual() {
        different("1234", "+11234")
        different("123456", "+82 123456")
        different("+44 123456", "123456")
        same("12345", "12345")
    }

    @Test
    fun aLeading011IsAKoreanMobileNumber() {
        same("011-1234-5678", "+82 11-1234-5678")
        different("011-1234-5678", "+1 234-5678")
        assertEquals("01112345678", Senders.key("011-1234-5678"))
    }

    @Test
    fun indianHeadersAreComparedByTheirMiddlePart() {
        same("VM-EXBANK-S", "AD-EXBANK")
        same("AD-EXBANK", "EXBANK")
        same("VM-EXBANK-S", "EXBANK")
        same("jd-exbank-t", "VM-EXBANK-S")
        same("VM-EXBANK-S", "vm-exbank-p")
        different("VM-EXBANK-S", "VM-EXSHOP-S")
        // Not the shape of a header: the name is compared whole.
        different("VM-EXBANK-X", "EXBANK")
        different("EXBANK", "EXBANK1")
    }

    @Test
    fun otherNamesCompareWholeTrimmedAndCaseIgnored() {
        same("EXAMPLESHOP", " exampleshop ")
        different("EXAMPLESHOP", "EXAMPLESHOP1")
        different("Example Shop", "ExampleShop")
        different("", "")
        different("  ", "-")
    }

    @Test
    fun digitsOfOtherScriptsCount() {
        val arabicIndic = "\u0660\u0661\u0660-\u0661\u0662\u0663\u0664-\u0665\u0666\u0667\u0668"
        same(arabicIndic, "010-1234-5678")
        same(arabicIndic, "+82 10-1234-5678")
        assertEquals("01012345678", Senders.key(arabicIndic))
    }

    @Test
    fun theKeyGroupsSenders() {
        assertEquals("01012345678", Senders.key("010-1234-5678"))
        assertEquals("821012345678", Senders.key("+82 10-1234-5678"))
        assertEquals("821012345678", Senders.key("0082 10-1234-5678"))
        assertEquals("exbank", Senders.key("VM-EXBANK-S"))
        assertEquals("exbank", Senders.key("AD-EXBANK"))
        assertEquals("exbank", Senders.key("EXBANK"))
        assertEquals("exampleshop", Senders.key(" ExampleShop "))

        val senders = listOf(
            "010-1234-5678", "01012345678", "+82 10-1234-5678", "0082 10 1234 5678", "1588-0000", "15880000",
            "+1234", "1234", "VM-EXBANK-S", "AD-EXBANK", "EXBANK", "exbank", "EXAMPLESHOP", " exampleshop ",
        )
        for (a in senders) for (b in senders) {
            if (Senders.key(a) == Senders.key(b)) same(a, b)
        }
    }

    @Test
    fun inListFindsAnyWayOfWritingTheSender() {
        assertTrue(Senders.inList("+82 10-1234-5678", listOf("1588-0000", "010-1234-5678")))
        assertTrue(Senders.inList("AD-EXBANK-S", setOf("VM-EXBANK")))
        assertFalse(Senders.inList("010-1588-0000", listOf("1588-0000")))
        assertFalse(Senders.inList("1588-0000", emptyList()))
    }
}
