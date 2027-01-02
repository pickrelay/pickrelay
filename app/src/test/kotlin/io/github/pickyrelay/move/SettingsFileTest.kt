package io.github.pickyrelay.move

import io.github.pickyrelay.recipe.RepoFiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

/**
 * The settings file as contracts/settings.md describes it: the app reads every example the contract calls valid,
 * refuses every one it calls invalid, and a file from someone else never gets further than this.
 */
class SettingsFileTest {
    private val examples = File(RepoFiles.root, "contracts/settings/examples")

    private fun files(kind: String): List<File> =
        checkNotNull(File(examples, kind).listFiles { f -> f.name.endsWith(".json") }) { "no $kind examples" }.sortedBy { it.name }

    private fun read(file: File) = SettingsFiles.read { file.inputStream() }

    private fun read(text: String) = SettingsFiles.read { ByteArrayInputStream(text.toByteArray(Charsets.UTF_8)) }

    private fun ok(read: SettingsFiles.Read): SettingsFile = (read as? SettingsFiles.Read.Ok)?.file ?: throw AssertionError("not taken: $read")

    private fun example(name: String = "everything.json"): SettingsFile = ok(read(File(examples, "valid/$name")))

    private fun written(file: SettingsFile): String = ByteArrayOutputStream().also { SettingsFiles.write(file, it) }.toString(Charsets.UTF_8)

    @Test
    fun everyValidExampleOfTheContractIsRead() {
        val valid = files("valid")
        assertTrue(valid.size >= 6)
        for (file in valid) assertTrue("${file.name} should be read", read(file) is SettingsFiles.Read.Ok)
    }

    @Test
    fun everyInvalidExampleOfTheContractIsRefused() {
        val invalid = files("invalid")
        assertTrue(invalid.size >= 20)
        for (file in invalid) {
            val expected = if (file.name == "type-v2.json") SettingsFiles.Read.Newer else SettingsFiles.Read.Wrong
            assertSame("${file.name} should be refused", expected, read(file))
        }
    }

    @Test
    fun whatIsWrittenIsReadBackTheSame() {
        for (file in files("valid")) {
            val first = ok(read(file))
            assertEquals(file.name, first, ok(read(written(first))))
        }
    }

    @Test
    fun theWholeExampleHoldsEveryPart() {
        val file = example()
        assertEquals("settings.v1", file.type)
        assertEquals("2026-12-23T09:12:00Z", SettingsFiles.madeAt(file).toString())
        assertNotNull(file.app)
        assertNotNull(file.options)
        assertEquals(listOf("15885000"), file.choices?.texts?.picked)
        assertEquals(listOf("kr.bank.transactions", "global.messenger.chat"), file.recipes?.map { it.id })
        assertEquals(mapOf("com.kakao.talk" to listOf("가족")), file.onlyTitles)
        assertEquals(listOf("Authorization", "X-Shop"), file.destination?.headers)
        assertEquals(setOf("Authorization", "X-Shop"), file.secrets?.headers?.keys)
        assertEquals(listOf(null, "15882100"), file.contributions?.map { it.from })
        assertEquals(1, file.saved?.notifications?.size)
        assertEquals(3, file.saved?.history?.size)
        assertNull(SettingsFiles.problem(file))
    }

    @Test
    fun theSenderOfAContributedTextIsWrittenTwiceOrTheFileIsRefused() {
        val file = example()
        val text = checkNotNull(file.contributions).last()
        assertEquals("a version that does not know \"from\" still reads the file", text.from, text.app)
        assertNotNull(SettingsFiles.problem(file.copy(contributions = listOf(text.copy(from = "15885000")))))
        assertNotNull(SettingsFiles.problem(file.copy(contributions = listOf(text.copy(app = "", from = "")))))
        // A notification has no sender, and the file says nothing of one.
        assertEquals(1, Regex("\"from\":\\s*\"15882100\"").findAll(written(file)).count())
    }

    @Test
    fun aFileOfALaterKindIsToldApart() {
        for (type in listOf("settings.v2", "settings.v10", "settings.v999999999")) {
            assertSame(type, SettingsFiles.Read.Newer, read("""{"type":"$type","made":"2031-01-01T00:00:00Z","anything":{"at":"all"}}"""))
        }
        // Not kinds of this file at all.
        for (type in listOf("settings.v0", "settings.v1.1", "settings.v01", "settings.v", "settings", "settings.v1 ", "SETTINGS.V1", "event.v1", "")) {
            assertSame(type, SettingsFiles.Read.Wrong, read("""{"type":"$type","made":"2026-12-23T09:12:00Z"}"""))
        }
    }

    @Test
    fun whatIsNotASettingsFileIsRefused() {
        val others = listOf(
            "", " ", "not json", "[]", "{}", "null", "3", "\"settings.v1\"", "{\"type\":3}", "{\"type\":null}",
            "{\"made\":\"2026-12-23T09:12:00Z\"}",
            "{\"type\":\"settings.v1\"}",
            "{\"type\":\"settings.v1\",\"made\":\"2026-12-23T09:12:00Z\"",
            "{\"type\":\"settings.v1\",\"made\":\"yesterday\"}",
            "{\"type\":\"settings.v1\",\"made\":\"2026-12-23T09:12:00Z\",\"recipes\":{}}",
        )
        for (text in others) assertSame(text, SettingsFiles.Read.Wrong, read(text))
        // Other files of this project.
        assertSame(SettingsFiles.Read.Wrong, read(File(RepoFiles.root, "recipes/list.json")))
        assertSame(SettingsFiles.Read.Wrong, read(File(RepoFiles.root, "recipes/kr/bank/recipe.json")))
        assertSame(SettingsFiles.Read.Wrong, read(File(RepoFiles.root, "brands/default/brand.json")))
        // A picture, or anything else that is no text.
        assertSame(SettingsFiles.Read.Wrong, SettingsFiles.read { ByteArrayInputStream(ByteArray(4096) { (it * 31).toByte() }) })
    }

    @Test
    fun aFileThatCannotBeOpenedOrReadIsRefused() {
        assertSame(SettingsFiles.Read.Wrong, SettingsFiles.read { null })
        assertSame(SettingsFiles.Read.Wrong, SettingsFiles.read { throw IOException("gone") })
        assertSame(SettingsFiles.Read.Wrong, SettingsFiles.read { throw SecurityException("not allowed") })
        val breaks = object : InputStream() {
            override fun read(): Int = throw IOException("the card was taken out")
        }
        assertSame(SettingsFiles.Read.Wrong, SettingsFiles.read { breaks })
    }

    @Test
    fun theFileIsOpenedTwiceAndClosedEachTime() {
        val text = File(examples, "valid/everything.json").readBytes()
        var opened = 0
        var closed = 0
        val read = SettingsFiles.read {
            opened++
            object : ByteArrayInputStream(text) {
                override fun close() {
                    closed++
                }
            }
        }
        assertTrue(read is SettingsFiles.Read.Ok)
        assertEquals(2, opened)
        assertEquals(2, closed)
        // A file of a later kind is not read for what it holds.
        opened = 0
        SettingsFiles.read {
            opened++
            ByteArrayInputStream("""{"type":"settings.v2"}""".toByteArray())
        }
        assertEquals(1, opened)
    }

    @Test
    fun aSecretNeedsTheAddressItBelongsTo() {
        val file = example()
        val place = checkNotNull(file.destination)
        val secrets = checkNotNull(file.secrets)
        assertNull(SettingsFiles.problem(file))
        // The value of a header the address does not name.
        assertEquals("secrets.headers", SettingsFiles.problem(file.copy(secrets = secrets.copy(headers = secrets.headers + ("X-Other" to "1")))))
        // A key for an address that does not sign.
        assertEquals("secrets.key", SettingsFiles.problem(file.copy(destination = place.copy(signed = false))))
        assertEquals("secrets", SettingsFiles.problem(file.copy(destination = null)))
        // Without the secrets the address alone is fine: they are entered again on the other phone.
        assertNull(SettingsFiles.problem(file.copy(secrets = null)))
        assertNull(SettingsFiles.problem(file.copy(secrets = SettingsFile.Secrets(key = null, headers = mapOf("X-Shop" to "12")))))
    }

    @Test
    fun anAddressMustBeOneThePhoneCanSendTo() {
        val file = example().copy(secrets = null)
        val place = checkNotNull(file.destination)
        for (url in listOf("https://example.com", "http://192.168.0.20:8080/hook", "HTTPS://Example.com/a?b=c", "https://user:word@example.com/x")) {
            assertNull(url, SettingsFiles.problem(file.copy(destination = place.copy(url = url))))
        }
        val wrong = listOf(
            "", "example.com", "ftp://example.com/x", "file:///sdcard/x", "content://x/y", "javascript:alert(1)", "https://", "https:///",
            "https://exa mple.com", "https://example.com/a\nb", " https://example.com", "https://example.com/" + "a".repeat(2100),
        )
        for (url in wrong) assertEquals(url, "destination.url", SettingsFiles.problem(file.copy(destination = place.copy(url = url))))
    }

    @Test
    fun aHeaderMustBeOneHttpCanCarry() {
        val file = example().copy(secrets = null)
        val place = checkNotNull(file.destination)
        assertNull(SettingsFiles.problem(file.copy(destination = place.copy(headers = listOf("Authorization:", "x-api-key", "X_1.a~b")))))
        for (name in listOf("", " ", "X Shop", "X-Shop\n", "이름", "X:Y:", "a".repeat(1001))) {
            assertEquals(name, "destination.headers", SettingsFiles.problem(file.copy(destination = place.copy(headers = listOf(name)))))
        }
        assertEquals("destination.headers", SettingsFiles.problem(file.copy(destination = place.copy(headers = listOf("A", "B", "A")))))
        assertEquals("destination.headers", SettingsFiles.problem(file.copy(destination = place.copy(headers = List(51) { "H$it" }))))
        val one = file.copy(destination = place.copy(headers = listOf("X-Shop")))
        assertNull(SettingsFiles.problem(one.copy(secrets = SettingsFile.Secrets(headers = mapOf("X-Shop" to "가게 12\t번")))))
        for (value in listOf("", "12\n34", "12\r", "a\u0000b", "a\u007fb", "v".repeat(8193))) {
            assertEquals("secrets.headers", SettingsFiles.problem(one.copy(secrets = SettingsFile.Secrets(headers = mapOf("X-Shop" to value)))))
        }
    }

    @Test
    fun oddNamesAreTakenAsTheyAre() {
        // A sender is whatever the phone showed: letters, spaces, signs. A file this app wrote is always read back.
        val file = SettingsFile(
            made = "2026-12-23T09:12:00Z",
            choices = SettingsFile.Chosen(
                texts = SettingsFile.Reading(SettingsFile.Mode.PICKED, picked = listOf("KB국민", "+82 2-1234-5678", "#1234", "Info SMS")),
                apps = SettingsFile.Reading(SettingsFile.Mode.ALL, skipped = listOf("android", "com.Example_app.x1")),
            ),
            saved = SettingsFile.Saved(
                history = listOf(SettingsFile.Line(at = 0, via = SettingsFile.Via.TEXT, from = "", result = SettingsFile.Result.NOT_SENT, reason = "something_new")),
            ),
        )
        assertNull(SettingsFiles.problem(file))
        assertEquals(file, ok(read(written(file))))
        // But not nothing, and not endless.
        val texts = checkNotNull(file.choices).texts
        for (sender in listOf("", "   ", "1".repeat(1001))) {
            assertEquals("choices.texts", SettingsFiles.problem(file.copy(choices = SettingsFile.Chosen(texts = texts.copy(picked = listOf(sender))))))
        }
    }

    @Test
    fun whatALaterAppAddsIsSkipped() {
        val later = ok(read(File(examples, "valid/with-what-a-later-app-writes.json")))
        assertEquals(example("without-the-key.json"), later)
    }

    @Test
    fun partsThatAreNotInTheFileAreNotWritten() {
        val text = written(SettingsFile(made = "2026-12-23T09:12:00Z"))
        assertEquals("""{"type":"settings.v1","made":"2026-12-23T09:12:00Z"}""", text)
        // What is in it is written whole, with the values a reader would otherwise have to guess.
        val recipe = written(SettingsFile(made = "2026-12-23T09:12:00Z", recipes = listOf(SettingsFile.Recipe(id = "kr.card.payments"))))
        for (field in listOf("\"rows\":null", "\"way\":\"both\"", "\"senders\":[]", "\"declined\":{", "\"details\":true", "\"original\":true", "\"once\":true")) {
            assertTrue("$field in $recipe", field in recipe)
        }
    }

    @Test
    fun aRecipeAlwaysSendsOneOfTheTwo() {
        val file = example()
        val recipes = checkNotNull(file.recipes)
        assertNull(SettingsFiles.problem(file.copy(recipes = listOf(recipes[0].copy(details = false)))))
        assertNull(SettingsFiles.problem(file.copy(recipes = listOf(recipes[0].copy(original = false)))))
        assertEquals("recipes.parts", SettingsFiles.problem(file.copy(recipes = listOf(recipes[0].copy(details = false, original = false)))))
    }
}
