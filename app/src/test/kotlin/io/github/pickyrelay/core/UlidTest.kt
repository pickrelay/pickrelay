package io.github.pickyrelay.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UlidTest {
    private val shape = Regex("^[0-7][0-9A-HJKMNP-TV-Z]{25}$")

    @Test
    fun hasTheShapeTheEventSchemaAsksFor() {
        repeat(200) { assertTrue(shape.matches(Ulid.next())) }
        assertTrue(shape.matches(Ulid.make(0xFFFF_FFFF_FFFFL, ByteArray(10) { -1 })))
    }

    @Test
    fun startsWithTheTimeAndSortsByIt() {
        assertEquals("00000000000000000000000000", Ulid.make(0, ByteArray(10)))
        assertEquals("7"+"Z".repeat(25), Ulid.make(0xFFFF_FFFF_FFFFL, ByteArray(10) { -1 }))
        // 1 ms is the last letter of the time part; the first random byte 0x08 (00001000) gives the letters "10".
        assertEquals("000000000110", Ulid.make(1, ByteArray(10).also { it[0] = 0x08 }).take(12))
        val earlier = Ulid.next(1_797_639_247_000L)
        val later = Ulid.next(1_797_639_247_001L)
        assertTrue(earlier < later)
    }
}
