package io.github.pickyrelay.send

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The app signs exactly as contracts/signing.md says: every case of contracts/signing/vectors.json. */
class SigningTest {
    @Test
    fun everyVectorOfTheContract() {
        val file = listOf(File("../contracts/signing/vectors.json"), File("contracts/signing/vectors.json")).first { it.exists() }
        val vectors = Json.parseToJsonElement(file.readText()).jsonObject.getValue("vectors").jsonArray
        assertTrue(vectors.size >= 7)
        for (v in vectors) {
            val o = v.jsonObject
            val name = o.getValue("name").jsonPrimitive.content
            val key = o.getValue("key").jsonPrimitive.content
            val ts = o.getValue("timestamp").jsonPrimitive.content.toLong()
            val body = o.getValue("body").jsonPrimitive.content.toByteArray(Charsets.UTF_8)
            assertEquals(name, o.getValue("signature").jsonPrimitive.content, Signing.sign(key, ts, body))
        }
    }

    @Test
    fun aKeyOfOnlyBlanksIsNoKey() {
        assertFalse(Signing.usable(null))
        assertFalse(Signing.usable(" \t\r\n "))
        assertTrue(Signing.usable("\u00a0"))
        assertTrue(Signing.usable("K7QF 2M4X"))
    }
}
