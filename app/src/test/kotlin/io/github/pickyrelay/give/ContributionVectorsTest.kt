package io.github.pickyrelay.give

import io.github.pickyrelay.recipe.RepoFiles
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.SecureRandom

/**
 * The app and the relay must agree to the letter about what a contribution may hold and which issue it becomes:
 * both are tested with contracts/contribution/vectors.json (the relay in relay/test/contribution.test.mjs).
 */
class ContributionVectorsTest {
    private val vectors = RepoFiles.json(File(RepoFiles.root, "contracts/contribution/vectors.json"))

    private fun text(o: JsonObject, key: String): String? = (o[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content

    /** A contribution the vectors call valid, as the app holds one. */
    private fun contribution(json: JsonObject) = Contribution(
        app = text(json, "app"),
        label = text(json, "label"),
        from = text(json, "from"),
        country = text(json, "country")!!,
        language = text(json, "language")!!,
        samples = json.getValue("samples").jsonArray.map { it.jsonObject }.map { Contribution.Sample(text(it, "title"), text(it, "text")!!) },
        removal = text(json, "removal")!!,
    )

    @Test
    fun whatTheContractCallsValidIsTakenAndBecomesExactlyTheIssueWrittenThere() {
        val valid = vectors.getValue("valid").jsonArray.map { it.jsonObject }
        assertTrue(valid.size >= 15)
        for (vector in valid) {
            val name = text(vector, "name")
            val json = vector.getValue("contribution").jsonObject
            assertNull(name, Contributions.problem(json))
            val c = contribution(json)
            assertEquals(name, text(vector, "title"), Contributions.issueTitle(c))
            assertEquals(name, text(vector, "body"), Contributions.issueBody(c, named = false))
            text(vector, "bodyNamed")?.let { assertEquals(name, it, Contributions.issueBody(c, named = true)) }
            // What the app would send for it is the same contribution again, and passes too.
            assertNull(name, Contributions.problem(c.toJson()))
            assertEquals(name, c, contribution(c.toJson()))
        }
    }

    @Test
    fun whatTheContractCallsInvalidIsRefusedForTheRuleWrittenThere() {
        val invalid = vectors.getValue("invalid").jsonArray.map { it.jsonObject }
        assertTrue(invalid.size >= 40)
        for (vector in invalid) {
            assertEquals(text(vector, "name"), text(vector, "problem"), Contributions.problem(vector.getValue("contribution")))
        }
    }

    @Test
    fun aRemovalMarkIsTheSha256OfItsSecret() {
        for (mark in vectors.getValue("marks").jsonArray.map { it.jsonObject }) {
            val secret = text(mark, "secret")!!
            assertTrue(Contributions.isSecret(secret))
            assertEquals(text(mark, "mark"), Contributions.markOf(secret))
        }
        assertFalse(Contributions.isSecret("short"))
        assertFalse(Contributions.isSecret("A".repeat(44)))
    }

    @Test
    fun aNewSecretIsOneTheRelayTakesAndNeverTheSameTwice() {
        val seen = HashSet<String>()
        repeat(200) {
            val secret = Contributions.newSecret(SecureRandom())
            assertTrue(secret, Contributions.isSecret(secret))
            assertTrue(seen.add(secret))
            assertTrue(Contributions.markOf(secret).matches(Regex("[0-9a-f]{64}")))
        }
    }

    @Test
    fun whatIsSentHasNoFieldTheContractDoesNotName() {
        val push = Contribution("com.example.app", "Example", null, "KR", "ko", listOf(Contribution.Sample(null, "입금 1원")), "0".repeat(64))
        assertEquals(setOf("type", "via", "app", "label", "country", "language", "samples", "removal"), push.toJson().keys)
        assertEquals(
            """{"type":"contribution.v1","via":"push","app":"com.example.app","label":"Example","country":"KR","language":"ko",""" +
                """"samples":[{"title":null,"text":"입금 1원"}],"removal":"${"0".repeat(64)}"}""",
            Json.encodeToString(JsonObject.serializer(), push.toJson()),
        )
        val text = Contribution(null, null, "15882100", "KR", "ko", listOf(Contribution.Sample(null, "입금 1원")), "0".repeat(64))
        assertEquals(setOf("type", "via", "from", "country", "language", "samples", "removal"), text.toJson().keys)
        assertEquals(setOf("text"), text.toJson().getValue("samples").jsonArray[0].jsonObject.keys)
        assertEquals("sms", text.toJson().getValue("via").jsonPrimitive.content)
        assertNull(Contributions.problem(text.toJson()))
    }
}
