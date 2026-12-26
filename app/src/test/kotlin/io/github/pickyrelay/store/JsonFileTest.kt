package io.github.pickyrelay.store

import io.github.pickyrelay.relay.Destination
import io.github.pickyrelay.relay.Keeping
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.Reading
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.security.BoxUnavailable
import io.github.pickyrelay.security.FakeKeystore
import io.github.pickyrelay.security.KeystoreSecretBox
import io.github.pickyrelay.security.PlainSecretBox
import io.github.pickyrelay.security.SecretBox
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
class JsonFileTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val chosen = Settings(
        texts = Reading(Mode.PICKED, picked = setOf("1588-0000")),
        apps = Reading(Mode.ALL, skipped = setOf("com.example.game")),
        keep = Keeping(on = true, days = null),
        destination = Destination("https://example.com/hook", key = "k1:x", headers = emptyList()),
        paused = true,
    )

    private fun file(f: File, box: SecretBox? = null) = JsonFile(f, Settings.serializer(), box) { Settings() }

    /** The app's box, with a Keystore that lives in memory. */
    private fun keystoreBox(folder: String = "box") = KeystoreSecretBox(File(tmp.root, folder), { 0L }, FakeKeystore())

    /** Runs [block] while [file] cannot be read. Skipped where it can be read all the same: a test run as root. */
    private fun unreadable(file: File, block: () -> Unit) {
        try {
            assumeTrue("the file cannot be made unreadable here", file.setReadable(false) && !file.canRead())
            block()
        } finally {
            file.setReadable(true)
        }
    }

    @Test
    fun choicesSurviveARestartIncludingKeepingForever() = runBlocking {
        val f = File(tmp.root, "settings.json")
        file(f).update { chosen }
        assertEquals(chosen, file(f).read())
    }

    @Test
    fun aMissingOrBrokenFileStartsEmpty() = runBlocking {
        val f = File(tmp.root, "settings.json")
        val missing = file(f)
        assertEquals(Settings(), missing.read())
        assertEquals("kept: there is nothing to read again", Settings(), missing.value)
        f.writeText("{ not json")
        val broken = file(f)
        assertEquals(Settings(), broken.read())
        assertEquals("kept: it can never be read", Settings(), broken.value)
        f.writeText("""{"paused":true,"addedLater":{"x":1}}""")
        assertEquals(Settings(paused = true), file(f).read())
    }

    @Test
    fun aFileThatCannotBeReadNowKeepsNothingAndWritesNothing() {
        val f = File(tmp.root, "settings.json")
        runBlocking { file(f).update { chosen } }
        val saved = f.readBytes()

        val store = file(f)
        unreadable(f) {
            val read = assertThrows(BoxUnavailable::class.java) { runBlocking { store.read() } }
            // The coroutine library may rethrow a copy around the original (stack-trace recovery, on in tests), so the
            // read error is looked for along the causes.
            assertTrue("${read.cause}", generateSequence(read.cause) { it.cause }.any { it is IOException })
            assertThrows(BoxUnavailable::class.java) { runBlocking { store.update { it.copy(paused = false) } } }
            assertNull("nothing was kept", store.value)
        }
        assertArrayEquals("the defaults were not written over the file", saved, f.readBytes())

        assertEquals("it is read once it can be", chosen, runBlocking { store.read() })
        assertEquals(chosen, store.value)
    }

    @Test
    fun aFileWhoseFolderCannotBeSearchedNowIsNotTakenForAMissingOne() {
        val folder = tmp.newFolder("closed")
        val f = File(folder, "settings.json")
        runBlocking { file(f).update { chosen } }
        val store = file(f)
        try {
            val closed = folder.setExecutable(false) && !Files.exists(f.toPath()) && !Files.notExists(f.toPath())
            assumeTrue("the folder cannot be closed here", closed)
            // Whether it is there cannot be told now, and java.io.File says it is not.
            assertFalse(f.exists())
            assertThrows(BoxUnavailable::class.java) { runBlocking { store.read() } }
            assertThrows(BoxUnavailable::class.java) { runBlocking { store.update { it.copy(paused = false) } } }
            assertNull("nothing was kept", store.value)
        } finally {
            folder.setExecutable(true)
        }
        assertEquals(chosen, runBlocking { store.read() })
    }

    @Test
    fun aResetPutsTheDefaultsInWithoutReadingTheFileFirst() {
        val f = File(tmp.root, "settings.json")
        runBlocking { file(f).update { chosen } }
        val saved = f.readBytes()

        val store = file(f)
        // Asked first, under the lock: when the answer is no, the file stays as it is.
        assertFalse(runBlocking { store.reset { false } })
        assertNull(store.value)
        assertArrayEquals(saved, f.readBytes())

        // A file that is not there is not made.
        val none = File(tmp.root, "none.json")
        val missing = file(none)
        assertTrue(runBlocking { missing.reset() })
        assertEquals(Settings(), missing.value)
        assertFalse(none.exists())

        // It works also while the file cannot be read.
        unreadable(f) {
            assertTrue(runBlocking { store.reset() })
        }
        assertEquals(Settings(), store.value)
        assertEquals(Settings(), runBlocking { file(f).read() })
    }

    @Test
    fun changesMadeAtTheSameTimeAreAllKept() = runBlocking {
        for (box in listOf(null, keystoreBox())) {
            val f = File(tmp.root, "settings-${box != null}.json")
            val store = file(f, box)
            (1..50).map { n ->
                async(Dispatchers.Default) {
                    store.update { it.copy(texts = it.texts.copy(picked = it.texts.picked + "sender$n")) }
                }
            }.awaitAll()
            assertEquals(50, file(f, box).read().texts.picked.size)
        }
    }

    @Test
    fun theValueIsWhatWasReadSoFar() = runBlocking {
        val store = file(File(tmp.root, "settings.json"))
        assertNull("nothing read yet", store.value)
        assertEquals(Settings(), store.read())
        assertEquals(Settings(), store.value)
        store.update { it.copy(paused = true) }
        assertEquals(Settings(paused = true), store.value)
    }

    @Test
    fun withABoxTheFileHoldsNoReadableWords() = runBlocking {
        val f = File(tmp.root, "settings.json")
        val box = keystoreBox()
        file(f, box).update { chosen }
        val saved = f.readText()
        assertTrue(saved, saved.matches(Regex("b1:[A-Za-z0-9+/=]+")))
        for (words in listOf("1588-0000", "example.com", "com.example.game", "{")) {
            assertFalse(words, saved.contains(words))
        }
        assertEquals(chosen, file(f, box).read())
    }

    @Test
    fun aFileFromBeforeTheBoxIsReadAndWrappedAtOnce() = runBlocking {
        val f = File(tmp.root, "settings.json")
        f.writeText("""{"paused":true,"texts":{"mode":"PICKED","picked":["1588-0000"]}}""")
        val box = keystoreBox()
        val before = Settings(texts = Reading(Mode.PICKED, picked = setOf("1588-0000")), paused = true)
        assertEquals(before, file(f, box).read())
        val saved = f.readText()
        assertTrue(saved, saved.startsWith("b1:"))
        assertFalse(saved, saved.contains("1588-0000"))
        assertEquals(before, file(f, box).read())
    }

    @Test
    fun aFileWrappedUnderALostKeyStartsEmpty() = runBlocking {
        val f = File(tmp.root, "settings.json")
        file(f, keystoreBox("lost")).update { chosen }
        val box = keystoreBox("new")
        val store = file(f, box)
        assertEquals(Settings(), store.read())
        // It can never be read again, so the next change writes over it.
        store.update { it.copy(paused = true) }
        assertEquals(Settings(paused = true), file(f, box).read())
    }

    @Test
    fun aBoxThatCannotBeUsedNowKeepsNothingAndWritesNothing() {
        val f = File(tmp.root, "settings.json")
        val box = PlainSecretBox()
        runBlocking { file(f, box).update { chosen } }
        val saved = f.readBytes()

        box.unavailable = true
        val store = file(f, box)
        assertThrows(BoxUnavailable::class.java) { runBlocking { store.read() } }
        assertThrows(BoxUnavailable::class.java) { runBlocking { store.update { it.copy(paused = false) } } }
        assertNull("nothing was kept", store.value)
        assertArrayEquals("the defaults were not written over the file", saved, f.readBytes())

        box.unavailable = false
        assertEquals("it is read once the box works", chosen, runBlocking { store.read() })
        assertEquals(chosen, store.value)
    }

    @Test
    fun aChangeThatCannotBeWrappedNowIsNotKept() {
        val f = File(tmp.root, "settings.json")
        val box = PlainSecretBox()
        val store = file(f, box)
        runBlocking { store.update { chosen } }
        val saved = f.readBytes()

        box.unavailable = true
        assertThrows(BoxUnavailable::class.java) { runBlocking { store.update { it.copy(paused = false) } } }
        assertEquals(chosen, store.value)
        assertArrayEquals(saved, f.readBytes())

        box.unavailable = false
        val changed = chosen.copy(paused = false)
        assertEquals(changed, runBlocking { store.update { it.copy(paused = false) } })
        assertEquals(changed, runBlocking { file(f, box).read() })
    }
}
