package io.github.pickyrelay.security

import android.os.Build
import android.security.keystore.KeyPermanentlyInvalidatedException
import io.github.pickyrelay.core.randomBytes
import io.github.pickyrelay.core.toHex
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.InvalidKeyException
import java.security.KeyStoreException
import java.security.MessageDigest
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import java.util.Base64
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import android.security.KeyStoreException as KeystoreError

/** A Keystore for the JVM tests: AES keys in memory under their names, which a test can lose, swap or make fail. */
internal class FakeKeystore : KeystoreKey {
    /** The keys under their names. */
    val keys: MutableMap<String, SecretKey> = ConcurrentHashMap()

    /** Thrown by [find]: a Keystore that cannot be asked, or that says the key is gone. */
    @Volatile
    var findFails: Exception? = null

    /** [find] says there is no key, though there is: what Android 8 to 11 say when the Keystore cannot be reached. */
    @Volatile
    var findGivesNull = false

    /** Thrown by [make]. */
    @Volatile
    var makeFails: Exception? = null

    @Volatile
    var finds = 0
        private set

    private val names = CopyOnWriteArrayList<String>()

    /** The names [make] made a key under, in order. */
    val made: List<String> get() = names.toList()

    val makes: Int get() = names.size

    @Synchronized
    override fun find(alias: String): SecretKey? {
        finds++
        findFails?.let { throw it }
        return if (findGivesNull) null else keys[alias]
    }

    @Synchronized
    override fun make(alias: String): SecretKey {
        makeFails?.let { throw it }
        names += alias
        return newKey().also { keys[alias] = it }
    }

    companion object {
        fun newKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    }
}

@RunWith(RobolectricTestRunner::class)
class SecretBoxTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val keystore = FakeKeystore()
    private var now = 1_797_639_247_000L
    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = tmp.newFolder("box")
    }

    /**
     * A new box on the same folder and Keystore: what the app has after a restart, and a new load. [sdk] is the
     * Android version it acts as; the phone in these tests is Android 15.
     */
    private fun box(sdk: Int = Build.VERSION.SDK_INT) = KeystoreSecretBox(dir, { now }, keystore, sdk)

    private fun file(name: String) = File(dir, name)

    private fun sealed(wrapped: String): ByteArray = Base64.getDecoder().decode(wrapped.removePrefix("b1:"))

    /** The Keystore name of the master that sealed the data key in the key file [name]. */
    private fun masterIn(name: String): String {
        val parts = file(name).readText().split(':')
        return if (parts[0] == "m1") V1 else parts[1]
    }

    /** The note of a key that may be lost: since when, and how many loads saw it. Null when there is none. */
    private fun note(): Pair<Long, Int>? {
        val f = file("box-suspect")
        if (!f.exists()) return null
        val (since, loads) = f.readText().trim().split(' ')
        return since.toLong() to loads.toInt()
    }

    /** Every file in the box's folder with what it holds, but the note of a key that may be lost. */
    private fun files(): Map<String, List<Byte>> =
        dir.listFiles().orEmpty().filter { it.name != "box-suspect" }.associate { it.name to it.readBytes().toList() }

    /**
     * Runs [block] while [folder] cannot be searched, so whether [inside] is there cannot be told. Skipped where it
     * can be told all the same: a test run as root.
     */
    private fun closed(folder: File, inside: File, block: () -> Unit) {
        try {
            val path = inside.toPath()
            val closed = folder.setExecutable(false) && !Files.exists(path) && !Files.notExists(path)
            assumeTrue("the folder cannot be closed here", closed)
            block()
        } finally {
            folder.setExecutable(true)
        }
    }

    /** Runs [block] while nothing in [folder] can be made or deleted. Skipped where it can all the same: root. */
    private fun readOnly(folder: File, block: () -> Unit) {
        try {
            assumeTrue("the folder cannot be made read-only here", folder.setWritable(false) && !folder.canWrite())
            block()
        } finally {
            folder.setWritable(true)
        }
    }

    /**
     * Moves the box's file [name] into a folder of its own, with a link to it in its place, so that closing that
     * folder hides this file alone. Returns the folder. Skipped where links cannot be made.
     */
    private fun linked(name: String): File {
        val folder = tmp.newFolder()
        val moved = File(folder, name)
        assertTrue(file(name).renameTo(moved))
        val made = runCatching { Files.createSymbolicLink(file(name).toPath(), moved.toPath()) }.isSuccess
        assumeTrue("links cannot be made here", made)
        return folder
    }

    @Test
    fun wrapsAndUnwraps() {
        val box = box()
        val words = "입금 50,000원 / Paid 12.00"
        val wrapped = box.wrapString(words)
        assertTrue(wrapped, wrapped.startsWith("b1:"))
        assertFalse(wrapped, wrapped.contains("50,000"))
        assertEquals(words, box.unwrapString(wrapped))
        assertEquals("after a restart", words, box().unwrapString(wrapped))
        assertNull(box.unwrapString(null))
        assertArrayEquals(ByteArray(0), box.unwrap(box.wrap(ByteArray(0))))
    }

    @Test
    fun aNewNonceEveryTime() {
        val box = box()
        val a = box.wrapString("the same words")
        val b = box.wrapString("the same words")
        assertNotEquals(a, b)
        assertFalse(sealed(a).copyOf(12).contentEquals(sealed(b).copyOf(12)))
        assertEquals("the same words", box.unwrapString(b))
    }

    @Test
    fun aChangedOrForeignStringGivesNull() {
        val box = box()
        val bytes = sealed(box.wrapString("words"))
        // A changed nonce, word or tag.
        for (i in listOf(0, 12, bytes.size - 1)) {
            val changed = bytes.copyOf().also { it[i] = (it[i].toInt() xor 1).toByte() }
            assertNull("byte $i changed", box.unwrap("b1:" + Base64.getEncoder().encodeToString(changed)))
        }
        val foreign = KeystoreSecretBox(tmp.newFolder("other"), { now }, FakeKeystore()).wrapString("words")
        assertNull("another phone's box", box.unwrapString(foreign))
        val tooShort = "b1:" + Base64.getEncoder().encodeToString(ByteArray(27))
        for (s in listOf("", "words", "p:d29yZHM=", "k1:YWJj:ZGVm", "b1:", "b1:not base64!", tooShort)) {
            assertNull(s, box.unwrap(s))
        }
    }

    @Test
    fun theDigestIsStableAndKeyed() {
        val box = box()
        val words = "123456 is your code"
        val d = box.digestString(words)
        assertTrue(d, d.matches(Regex("[0-9a-f]{32}")))
        assertEquals(d, box.digestString(words))
        assertEquals("after a restart", d, box().digestString(words))
        assertNotEquals(d, box.digestString("123457 is your code"))
        val unkeyed = MessageDigest.getInstance("SHA-256").digest(words.toByteArray()).copyOf(16).toHex()
        assertNotEquals("not a plain hash that guesses can be checked against", unkeyed, d)
        val other = KeystoreSecretBox(tmp.newFolder("other"), { now }, FakeKeystore())
        assertNotEquals("another phone's key", d, other.digestString(words))
    }

    @Test
    fun theKeystoreIsUsedOncePerProcess() {
        val box = box()
        repeat(20) { n -> assertEquals("words $n", box.unwrapString(box.wrapString("words $n"))) }
        box.digestString("words")
        assertEquals("the first master has the first name", listOf(V1), keystore.made)
        assertEquals(0, keystore.finds)
        val stored = file("box-key").readText()
        assertTrue(stored, stored.startsWith("m2:$V1:"))

        val restarted = box()
        repeat(20) { restarted.wrapString("more words") }
        assertEquals("a restart opens the stored key once", 1, keystore.finds)
        assertEquals(1, keystore.makes)
        assertEquals(stored, file("box-key").readText())
        assertNull(restarted.lostAt())
        assertNull(note())
    }

    @Test
    fun aKeystoreThatLostItsKeyMakesANewOneAndSaysWhen() {
        val before = box().wrapString("words")
        val oldKeyFile = file("box-key").readBytes()
        // The Keystore lost its key, and says it has none (on Android 12 and later, only a lost key is answered so).
        // The app's files are still there.
        keystore.keys.remove(V1)
        now += 60_000
        val box = box()
        assertNull("not found out yet", box.lostAt())

        assertNull(box.unwrapString(before))
        assertEquals(now, box.lostAt())
        assertEquals(now.toString(), file("box-lost").readText())
        assertArrayEquals(oldKeyFile, file("box-key.old").readBytes())
        assertEquals("the new master has a name of its own", listOf(V1, V2), keystore.made)
        assertEquals(V2, masterIn("box-key"))
        assertEquals(V1, masterIn("box-key.old"))

        val after = box.wrapString("new words")
        val restarted = box()
        assertEquals("the loss outlives a restart", now, restarted.lostAt())
        assertEquals("new words", restarted.unwrapString(after))

        restarted.forgetLoss()
        assertNull(restarted.lostAt())
        assertFalse(file("box-lost").exists())
        assertNull(box().lostAt())
        assertEquals(2, keystore.makes)
    }

    @Test
    fun fromAndroid12AKeyNotFoundIsALossAtOnce() {
        box().wrapString("words")
        val names = mutableListOf(V1)
        for (sdk in listOf(31, 32, 33, 35)) {
            val stored = file("box-key").readBytes()
            keystore.keys.remove(names.last())
            now += 60_000
            val box = box(sdk)
            val wrapped = box.wrapString("words")
            assertEquals("$sdk", now, box.lostAt())
            assertArrayEquals("$sdk", stored, file("box-key.old").readBytes())
            assertEquals("$sdk: the old key file keeps its master's name", names.last(), masterIn("box-key.old"))
            names += "$V1.${names.size + 1}"
            assertEquals("$sdk: a name no key file holds", names.last(), masterIn("box-key"))
            assertEquals("$sdk", "words", box(sdk).unwrapString(wrapped))
            assertNull("$sdk", note())
            box.forgetLoss()
        }
        assertEquals(names, keystore.made)
    }

    @Test
    fun beforeAndroid13AnUnrecoverableKeyIsOnlySuspected() {
        val wrapped = box().wrapString("words")
        val before = files()
        val master = keystore.keys.getValue(V1)
        // What Android 8 to 12 make of most failures of the Keystore, a restart of it among them.
        val failure = UnrecoverableKeyException("Failed to obtain information about key")
        keystore.findFails = failure
        for ((n, sdk) in listOf(26, 30, 31, 32).withIndex()) {
            val box = box(sdk)
            val thrown = assertThrows("$sdk", BoxUnavailable::class.java) { box.wrapString("more words") }
            assertSame("$sdk", failure, thrown.cause)
            assertThrows("$sdk", BoxUnavailable::class.java) { box.unwrapString(wrapped) }
            assertThrows("$sdk", BoxUnavailable::class.java) { box.digestString("words") }
            assertNull("$sdk", box.lostAt())
            assertEquals("$sdk: every file as it was", before, files())
            assertEquals("$sdk: the note counts loads, not uses", now to n + 1, note())
        }
        assertEquals("no master was made again", listOf(V1), keystore.made)
        assertSame(master, keystore.keys[V1])

        keystore.findFails = null
        assertEquals("the Keystore works again", "words", box(26).unwrapString(wrapped))
        assertNull("a load that opens the key deletes the note", note())
        assertEquals(before, files())
    }

    @Test
    fun beforeAndroid12AKeyNotFoundIsOnlySuspected() {
        val wrapped = box().wrapString("words")
        val before = files()
        // Android 8 to 11 say there is no key also when the Keystore could not be reached.
        keystore.findGivesNull = true
        for (sdk in 26..30) assertOnlySuspected("$sdk", box(sdk))
        assertEquals(now to 5, note())
        assertEquals(listOf(V1), keystore.made)

        keystore.findGivesNull = false
        assertEquals("words", box(30).unwrapString(wrapped))
        assertNull(note())
        assertEquals(before, files())
    }

    @Test
    fun whatOnceCountedAsALossIsOnlySuspected() {
        val wrapped = box().wrapString("words")
        val before = files()
        val master = keystore.keys.getValue(V1)
        val answers = listOf<Pair<String, () -> Unit>>(
            "an unrecoverable key" to {
                keystore.findFails = UnrecoverableKeyException("Failed to obtain information about key")
            },
            "a key invalidated for good" to { keystore.findFails = KeyPermanentlyInvalidatedException() },
            "a Keystore error that says nothing more" to {
                keystore.findFails = unrecoverable(keystoreError(PERMISSION_DENIED))
            },
            "another key under the master's name" to { keystore.keys[V1] = FakeKeystore.newKey() },
        )
        for ((why, answer) in answers) {
            answer()
            assertOnlySuspected(why, box())
            assertEquals(why, now to 1, note())

            keystore.findFails = null
            keystore.keys[V1] = master
            assertEquals(why, "words", box().unwrapString(wrapped))
            assertNull(why, note())
        }
        assertEquals(before, files())
        assertEquals(listOf(V1), keystore.made)
    }

    @Test
    fun fromAndroid13TheKeystoreErrorDecides() {
        val wrapped = box().wrapString("words")
        val before = files()

        // A failure of the system, as when the Keystore restarts: from Android 13 the error says so, and the box only
        // waits, with not even a doubt. Android 12 gives it as an unrecoverable key, so there it is a doubt.
        keystore.findFails = unrecoverable(keystoreError(SYSTEM_ERROR))
        for (sdk in listOf(33, 35)) {
            val box = box(sdk)
            assertThrows("$sdk", BoxUnavailable::class.java) { box.wrapString("more words") }
            assertNull("$sdk", box.lostAt())
            assertEquals("$sdk", before, files())
            assertNull("$sdk: not even a doubt", note())
        }
        assertOnlySuspected("Android 12", box(32))
        keystore.findFails = null
        assertEquals("words", box(33).unwrapString(wrapped))
        assertNull(note())

        // A key the Keystore says is broken: a loss at once from Android 13, only a doubt before.
        keystore.findFails = unrecoverable(keystoreError(VALUE_CORRUPTED))
        assertOnlySuspected("Android 12", box(32))
        now += MINUTE
        val lost = box(33)
        assertNull(lost.unwrapString(wrapped))
        assertEquals(now, lost.lostAt())
        assertEquals(listOf(V1, V2), keystore.made)
        assertEquals(V1, masterIn("box-key.old"))
        assertEquals(V2, masterIn("box-key"))
        assertNull("the loss ends the doubt", note())
    }

    @Test
    fun aSuspicionIsALossOnlyAfterADayAndThreeLoads() {
        box().wrapString("words")
        keystore.findFails = UnrecoverableKeyException("Failed to obtain information about key")
        val since = now
        val first = box(30)
        repeat(5) { assertOnlySuspected("one load, used again and again", first) }
        assertEquals("a load counts once", since to 1, note())
        now += 2 * DAY
        assertOnlySuspected("two loads over two days are not enough", box(30))
        assertEquals(since to 2, note())

        val stored = file("box-key").readBytes()
        val third = box(30)
        val wrapped = third.wrapString("words")
        assertEquals("the third load, after a day: a loss", now, third.lostAt())
        assertArrayEquals(stored, file("box-key.old").readBytes())
        assertEquals(listOf(V1, V2), keystore.made)
        assertNull("the loss ends the doubt", note())
        keystore.findFails = null
        assertEquals("words", box(30).unwrapString(wrapped))
        third.forgetLoss()

        // Five loads in an hour are not enough either. This time another key is under the master's name.
        keystore.keys[V2] = FakeKeystore.newKey()
        val again = now
        repeat(5) {
            assertOnlySuspected("five loads in an hour", box())
            now += 15 * MINUTE
        }
        assertEquals(again to 5, note())
        now = again + DAY - 1
        assertOnlySuspected("a moment short of a day", box())
        assertEquals(again to 6, note())
        now = again + DAY
        box().wrapString("words")
        assertEquals("a day after the first of them: a loss", now, box().lostAt())
        assertEquals(listOf(V1, V2, V3), keystore.made)
        assertNull(note())
    }

    @Test
    fun aLoadThatOpensTheKeyEndsTheSuspicion() {
        val wrapped = box().wrapString("words")
        keystore.findGivesNull = true
        val since = now
        assertOnlySuspected("the first load", box(26))
        now += 2 * DAY
        assertOnlySuspected("the second load", box(26))
        assertEquals(since to 2, note())

        keystore.findGivesNull = false
        assertEquals("words", box(26).unwrapString(wrapped))
        assertNull(note())

        // A new doubt starts from nothing: the loads and the days before it do not count.
        keystore.findGivesNull = true
        now += MINUTE
        assertOnlySuspected("a load after the note was deleted", box(26))
        assertEquals(now to 1, note())
        assertEquals(listOf(V1), keystore.made)
    }

    @Test
    fun aSuspicionTakenAsALossThatCannotBeHandledNowChangesNothing() {
        box().wrapString("words")
        keystore.findFails = UnrecoverableKeyException("Failed to obtain information about key")
        assertOnlySuspected("the first load", box(31))
        assertOnlySuspected("the second load", box(31))
        now += DAY
        val before = files()
        val noted = note()
        keystore.makeFails = ProviderException("busy")
        val box = box(31)
        assertThrows(BoxUnavailable::class.java) { box.wrapString("words") }
        assertEquals("all the Keystore work comes first", before, files())
        assertEquals(noted, note())
        assertNull(box.lostAt())

        keystore.makeFails = null
        box.wrapString("words")
        assertEquals(now, box.lostAt())
        assertEquals(listOf(V1, V2), keystore.made)
        assertNull(note())
    }

    @Test
    fun aMisjudgedLossKeepsTheOldMasterAndItsKeyFile() {
        // An old phone whose Keystore could not be reached for a day: it said there was no key, though there was.
        val before = box(26).wrapString("words")
        val oldKeyFile = file("box-key").readBytes()
        val oldMaster = keystore.keys.getValue(V1)
        keystore.findGivesNull = true
        assertOnlySuspected("the first load", box(26))
        now += DAY
        assertOnlySuspected("the second load", box(26))
        val box = box(26)
        assertNull("the third load, after a day, takes the key as lost", box.unwrapString(before))
        assertEquals(now, box.lostAt())

        assertEquals("the old master was not made again", listOf(V1, V2), keystore.made)
        assertSame("the old master is still in the Keystore", oldMaster, keystore.keys[V1])
        assertArrayEquals(oldKeyFile, file("box-key.old").readBytes())
        assertEquals(V1, masterIn("box-key.old"))
        assertEquals(V2, masterIn("box-key"))
        assertEquals("a later version can still open what was wrapped before", "words", openWith("box-key.old", before))

        // A second loss: the next name, and the old key file now names the second master.
        keystore.findGivesNull = false
        keystore.keys.remove(V2)
        box().wrapString("words")
        assertEquals(listOf(V1, V2, V3), keystore.made)
        assertEquals(V2, masterIn("box-key.old"))
        assertEquals(V3, masterIn("box-key"))
        assertSame(oldMaster, keystore.keys[V1])
    }

    @Test
    fun aKeyFileFromBeforeMastersHadNamesIsTheFirstMasters() {
        // `m1:` + the nonce + the data key, sealed by the master under the first name.
        val master = FakeKeystore.newKey().also { keystore.keys[V1] = it }
        val data = randomBytes(32)
        val nonce = randomBytes(12)
        val b64 = Base64.getEncoder()
        val sealedKey = gcm(Cipher.ENCRYPT_MODE, master, nonce).doFinal(data)
        val legacy = "m1:${b64.encodeToString(nonce)}:${b64.encodeToString(sealedKey)}"
        file("box-key").writeText(legacy)
        // Words wrapped with that data key, as the box wraps them.
        val wordsNonce = randomBytes(12)
        val words = gcm(Cipher.ENCRYPT_MODE, SecretKeySpec(data, "AES"), wordsNonce).doFinal("words".toByteArray())
        val wrapped = "b1:" + b64.encodeToString(wordsNonce + words)

        val box = box()
        assertEquals("words", box.unwrapString(wrapped))
        assertEquals("more words", box().unwrapString(box.wrapString("more words")))
        assertNull(box.lostAt())
        assertEquals("no master was made", 0, keystore.makes)
        assertEquals("the key file is read as it is", legacy, file("box-key").readText())

        // Lost: the new master takes the next name, and the old key file keeps the first.
        keystore.keys.remove(V1)
        box().wrapString("words")
        assertEquals(listOf(V2), keystore.made)
        assertEquals(legacy, file("box-key.old").readText())
        assertEquals(V2, masterIn("box-key"))
    }

    @Test
    fun aBrokenKeyFileIsALossAtOnce() {
        box().wrapString("words")
        file("box-key").writeText("m1:broken")
        assertLoss("a broken key file")

        file("box-key").writeText("")
        assertLoss("an empty key file")

        val parts = file("box-key").readText().split(':')
        file("box-key").writeText("m2:another.name:${parts[2]}:${parts[3]}")
        assertLoss("a key file that names no master of the box")
    }

    /** A new box finds the stored key lost for good: it makes a new one, keeps the old file aside and says when. */
    private fun assertLoss(why: String) {
        val stored = file("box-key").readBytes()
        val makes = keystore.makes
        now += 1_000
        val box = box()
        val wrapped = box.wrapString("words")
        assertEquals(why, now, box.lostAt())
        assertEquals(why, makes + 1, keystore.makes)
        assertArrayEquals(why, stored, file("box-key.old").readBytes())
        assertEquals(why, "words", box().unwrapString(wrapped))
        assertNull(why, note())
        box.forgetLoss()
    }

    /** [box] may have lost its key: every use throws, and no file changes but the note. */
    private fun assertOnlySuspected(why: String, box: KeystoreSecretBox) {
        val before = files()
        assertThrows(why, BoxUnavailable::class.java) { box.wrapString("words") }
        assertThrows(why, BoxUnavailable::class.java) { box.digestString("words") }
        assertNull(why, box.lostAt())
        assertEquals(why, before, files())
        assertTrue(why, file("box-suspect").exists())
    }

    @Test
    fun aKeystoreThatCannotBeUsedNowThrowsAndChangesNothing() {
        val wrapped = box().wrapString("words")
        val before = files()
        val failures = listOf(
            KeyStoreException("busy"),
            ProviderException("busy"),
            InvalidKeyException("busy"),
            IllegalStateException("busy"),
        )
        for (sdk in listOf(26, 31, 35)) {
            for (failure in failures) {
                val why = "$sdk ${failure.javaClass.simpleName}"
                keystore.findFails = failure
                val box = box(sdk)
                assertThrows(why, BoxUnavailable::class.java) { box.wrapString("more words") }
                assertThrows(why, BoxUnavailable::class.java) { box.unwrapString(wrapped) }
                assertThrows(why, BoxUnavailable::class.java) { box.digestString("words") }
                assertNull("$why: not wrapped by this box, so no key is needed", box.unwrap("p:d29yZHM="))
                assertNull(why, box.lostAt())
                assertEquals(why, before, files())
                assertNull("$why: not even a doubt", note())

                keystore.findFails = null
                assertEquals("$why is not kept: the box works again", "words", box.unwrapString(wrapped))
            }
        }
        assertEquals(1, keystore.makes)
    }

    @Test
    fun aKeystoreThatCannotMakeAKeyNowWritesNothing() {
        keystore.makeFails = ProviderException("busy")
        val box = box()
        assertThrows(BoxUnavailable::class.java) { box.wrapString("words") }
        assertFalse(file("box-key").exists())

        keystore.makeFails = null
        assertEquals("words", box.unwrapString(box.wrapString("words")))
        assertNull(box.lostAt())
    }

    @Test
    fun aLossThatCannotBeHandledNowChangesNothing() {
        box().wrapString("words")
        val stored = file("box-key").readBytes()
        keystore.keys.remove(V1)
        keystore.makeFails = ProviderException("busy")
        val box = box()
        assertThrows(BoxUnavailable::class.java) { box.wrapString("more words") }
        assertArrayEquals(stored, file("box-key").readBytes())
        assertFalse(file("box-key.old").exists())
        assertFalse(file("box-lost").exists())
        assertNull(box.lostAt())

        keystore.makeFails = null
        box.wrapString("more words")
        assertEquals(now, box.lostAt())
    }

    @Test
    fun aKeyFileThatCannotBeReadNowThrows() {
        // A folder in its place: reading it fails.
        assertTrue(file("box-key").mkdirs())
        val box = box()
        assertThrows(BoxUnavailable::class.java) { box.wrapString("words") }
        assertTrue(file("box-key").isDirectory)
        assertEquals(0, keystore.makes)
        assertNull(box.lostAt())
    }

    @Test
    fun aKeyFileThatCannotBeToldNowIsNeverTakenForAMissingOne() {
        // The key was made in an earlier run: the Keystore holds its master, and this run has made no key.
        val earlier = FakeKeystore()
        val first = KeystoreSecretBox(dir, { now }, earlier)
        val wrapped = first.wrapString("words")
        val digest = first.digestString("words")
        keystore.keys.putAll(earlier.keys)
        val master = keystore.keys.getValue(V1)
        val before = files()

        val box = box()
        closed(dir, file("box-key")) {
            // Whether the key file is there cannot be told now, and java.io.File says it is not.
            assertFalse(file("box-key").exists())
            assertThrows(BoxUnavailable::class.java) { box.wrapString("more words") }
            assertThrows(BoxUnavailable::class.java) { box.unwrapString(wrapped) }
            assertThrows(BoxUnavailable::class.java) { box.digestString("words") }
            assertNull(box.lostAt())
        }
        assertEquals("no key was made", emptyList<String>(), keystore.made)
        assertSame(master, keystore.keys[V1])
        assertEquals("every file as it was", before, files())
        assertNull(note())

        // Once the folder can be searched again, the key from before opens.
        assertEquals("words", box.unwrapString(wrapped))
        assertEquals(digest, box.digestString("words"))
        assertNull(box.lostAt())
        assertEquals(emptyList<String>(), keystore.made)
        assertEquals(before, files())
    }

    @Test
    fun anOldKeyFileThatCannotBeToldNowHoldsALossBack() {
        // A loss, then one that may have been misjudged (from Android 13 the Keystore said the key was broken, though
        // it is still there): the old key file names the second master, which stays in the Keystore.
        box().wrapString("words")
        keystore.keys.remove(V1)
        box().wrapString("words")
        keystore.findFails = unrecoverable(keystoreError(VALUE_CORRUPTED))
        box().wrapString("words")
        keystore.findFails = null
        assertEquals(V2, masterIn("box-key.old"))
        val kept = keystore.keys.getValue(V2)
        // Then the key file breaks: the next loss can keep away only from the name in the old key file.
        file("box-key").writeText("m1:broken")
        now += MINUTE
        val folder = linked("box-key.old")
        val before = files()

        val box = box()
        closed(folder, file("box-key.old")) {
            // Whether the old key file is there cannot be told now, and java.io.File says it is not.
            assertFalse(file("box-key.old").exists())
            assertThrows(BoxUnavailable::class.java) { box.wrapString("words") }
        }
        assertEquals("no master was made, least of all the old key file's", listOf(V1, V2, V3), keystore.made)
        assertSame(kept, keystore.keys[V2])
        assertEquals("every file as it was", before, files())

        // Once it can be told, the loss: the new master is one past the old key file's. The broken key file's own
        // master is made again, as no name can be read from it and nothing it sealed can be opened.
        val wrapped = box.wrapString("words")
        assertEquals(now, box.lostAt())
        assertEquals(V3, masterIn("box-key"))
        assertEquals(listOf(V1, V2, V3, V3), keystore.made)
        assertSame("the old key file's master was never made again", kept, keystore.keys[V2])
        assertEquals("words", box().unwrapString(wrapped))
    }

    @Test
    fun aNoteThatCannotBeToldNowIsNeitherCountedNorStartedAgain() {
        box().wrapString("words")
        keystore.findFails = UnrecoverableKeyException("Failed to obtain information about key")
        val since = now
        assertOnlySuspected("the first load", box(30))
        now += DAY
        val folder = linked("box-suspect")

        val box = box(30)
        closed(folder, file("box-suspect")) {
            assertThrows(BoxUnavailable::class.java) { box.wrapString("words") }
        }
        assertEquals("the doubt goes on as it was", since to 1, note())

        assertOnlySuspected("once the note can be told, this load is counted", box)
        assertEquals(since to 2, note())
        assertEquals(listOf(V1), keystore.made)
    }

    @Test
    fun aNoteThatCannotBeDeletedNowNeverMakesALossComeSooner() {
        val wrapped = box().wrapString("words")
        val failure = UnrecoverableKeyException("Failed to obtain information about key")
        keystore.findFails = failure
        val since = now
        assertOnlySuspected("the first load", box(30))
        now += DAY
        assertOnlySuspected("the second load", box(30))

        // The Keystore works again, but the note cannot be deleted just now: the box waits until the doubt can end.
        keystore.findFails = null
        val box = box(30)
        readOnly(dir) {
            assertThrows(BoxUnavailable::class.java) { box.unwrapString(wrapped) }
        }
        assertEquals(since to 2, note())

        // The Keystore fails again. The key opened after the note was written, so for this box that doubt is over and
        // a new one starts: as the third load of the old one, a day after it began, it would take the key as lost.
        keystore.findFails = failure
        assertOnlySuspected("a new doubt", box)
        assertEquals(now to 1, note())
        assertEquals(listOf(V1), keystore.made)

        keystore.findFails = null
        assertEquals("words", box.unwrapString(wrapped))
        assertNull(note())
    }

    @Test
    fun aMarkOfALossThatCannotBeToldNowIsSaidOnceItCanBe() {
        box().wrapString("words")
        keystore.keys.remove(V1)
        box().wrapString("words")
        val at = now
        val box = box()
        closed(dir, file("box-lost")) {
            assertNull("nothing is said or kept yet", box.lostAt())
        }
        assertEquals("asked again, the loss is said", at, box.lostAt())

        // A mark that cannot be deleted just now stays, and the next start says the loss again.
        closed(dir, file("box-lost")) {
            box.forgetLoss()
            assertNull(box.lostAt())
        }
        assertEquals(at, box().lostAt())
        box().forgetLoss()
        assertNull(box().lostAt())
        assertFalse(file("box-lost").exists())
    }

    @Test
    fun aLossCutShortIsFoundAgain() {
        // The phone stopped halfway through a loss: the Keystore has the new master and the time is written, but the
        // old key file is still in its place.
        box().wrapString("words")
        keystore.keys.remove(V1)
        keystore.keys[V2] = FakeKeystore.newKey()
        file("box-lost").writeText("1234")
        val box = box()
        assertEquals(1234L, box.lostAt())

        box.wrapString("words")
        assertEquals(now, box.lostAt())
        assertEquals("the unfinished master is made again", listOf(V1, V2), keystore.made)
        assertEquals(V2, masterIn("box-key"))
        assertEquals("words", box().unwrapString(box.wrapString("words")))
    }

    @Test
    fun manyThreadsAtOnceMakeOneKey() {
        val box = box()
        val pool = Executors.newFixedThreadPool(8)
        try {
            val results = (1..200).map { n -> pool.submit(Callable { box.unwrapString(box.wrapString("words $n")) }) }
            assertEquals((1..200).map { "words $it" }, results.map { it.get() })
        } finally {
            pool.shutdown()
        }
        assertEquals(1, keystore.makes)
    }

    @Test
    fun whatTheKeystoreSays() {
        // What once counted as a lost key: a Keystore that fails just now says it too.
        val lostOnce = listOf(UnrecoverableKeyException(), KeyPermanentlyInvalidatedException(), AEADBadTagException())
        val forNow = listOf(KeyStoreException(), ProviderException(), InvalidKeyException(), IOException())
        for (sdk in listOf(26, 30, 31, 32, 33, 35)) {
            for (e in lostOnce) {
                assertEquals("$sdk ${e.javaClass.simpleName}", KeystoreVerdict.SUSPECTED, verdictOn(e, sdk))
            }
            for (e in forNow + IllegalStateException()) {
                assertEquals("$sdk ${e.javaClass.simpleName}", KeystoreVerdict.UNAVAILABLE, verdictOn(e, sdk))
            }
        }
        for (sdk in 26..30) assertEquals("$sdk: no key", KeystoreVerdict.SUSPECTED, verdictOnNoKey(sdk))
        for (sdk in listOf(31, 32, 33, 35)) assertEquals("$sdk: no key", KeystoreVerdict.LOST, verdictOnNoKey(sdk))

        // From Android 13 the Keystore's own error says more.
        val notFound = unrecoverable(keystoreError(KEY_NOT_FOUND))
        assertEquals(KeystoreVerdict.LOST, verdictOn(notFound, 35))
        assertEquals("not before Android 13", KeystoreVerdict.SUSPECTED, verdictOn(notFound, 32))
        assertEquals(KeystoreVerdict.LOST, verdictOn(InvalidKeyException(keystoreError(VALUE_CORRUPTED)), 33))
        val systemError = unrecoverable(keystoreError(SYSTEM_ERROR))
        assertEquals(KeystoreVerdict.UNAVAILABLE, verdictOn(systemError, 35))
        assertEquals(KeystoreVerdict.SUSPECTED, verdictOn(systemError, 30))
        // An error it says nothing more about: suspected when it once counted as a loss, as before Android 13.
        assertEquals(KeystoreVerdict.SUSPECTED, verdictOn(unrecoverable(keystoreError(PERMISSION_DENIED)), 35))
        val badTag = AEADBadTagException().initCause(keystoreError(VERIFICATION_FAILED))
        assertEquals(KeystoreVerdict.SUSPECTED, verdictOn(badTag, 35))
        assertEquals(KeystoreVerdict.UNAVAILABLE, verdictOn(InvalidKeyException(keystoreError(PERMISSION_DENIED)), 35))
    }

    @Test
    fun thePlainBoxForTests() {
        val box = PlainSecretBox()
        assertEquals("p:d29yZHM=", box.wrapString("words"))
        assertEquals("words", box.unwrapString("p:d29yZHM="))
        assertNull(box.unwrap("b1:d29yZHM="))
        val d = box.digestString("words")
        assertTrue(d, d.matches(Regex("[0-9a-f]{32}")))
        assertEquals(d, PlainSecretBox().digestString("words"))
        assertNotEquals(d, box.digestString("other words"))

        assertNull(box.lostAt())
        box.lost = 1234L
        assertEquals(1234L, box.lostAt())
        box.forgetLoss()
        assertNull(box.lostAt())

        box.unavailable = true
        assertThrows(BoxUnavailable::class.java) { box.wrapString("words") }
        assertThrows(BoxUnavailable::class.java) { box.unwrapString("p:d29yZHM=") }
        assertThrows(BoxUnavailable::class.java) { box.digestString("words") }
    }

    /** What a later version could do: open [wrapped] with the key file [name] and the master it names. */
    private fun openWith(name: String, wrapped: String): String {
        val d = Base64.getDecoder()
        val (nonce, sealedKey) = file(name).readText().split(':').takeLast(2).map { d.decode(it) }
        val data = gcm(Cipher.DECRYPT_MODE, keystore.keys.getValue(masterIn(name)), nonce).doFinal(sealedKey)
        val bytes = sealed(wrapped)
        val words = gcm(Cipher.DECRYPT_MODE, SecretKeySpec(data, "AES"), bytes.copyOf(12))
            .doFinal(bytes, 12, bytes.size - 12)
        return words.decodeToString()
    }

    private fun gcm(mode: Int, key: SecretKey, nonce: ByteArray): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply { init(mode, key, GCMParameterSpec(128, nonce)) }

    private fun unrecoverable(cause: Throwable): UnrecoverableKeyException =
        UnrecoverableKeyException("Failed to obtain information about key").apply { initCause(cause) }

    /**
     * The error Android 13 and later put under the Keystore's exceptions, made from one of the Keystore's own codes.
     * Its constructor is not in the SDK, so it is found by its parameters (the tests act as Android 15).
     */
    private fun keystoreError(code: Int): KeystoreError =
        KeystoreError::class.java.getConstructor(Int::class.java, String::class.java).newInstance(code, "test")

    private companion object {
        const val V1 = "pickyrelay.box.v1"
        const val V2 = "pickyrelay.box.v1.2"
        const val V3 = "pickyrelay.box.v1.3"
        const val MINUTE = 60_000L
        const val DAY = 24 * 60 * MINUTE

        // The Keystore's own codes (its response codes, and KeyMint's error codes below zero).
        const val SYSTEM_ERROR = 4
        const val PERMISSION_DENIED = 6
        const val KEY_NOT_FOUND = 7
        const val VALUE_CORRUPTED = 8
        const val VERIFICATION_FAILED = -30
    }
}
