package io.github.pickyrelay.security

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import androidx.annotation.RequiresApi
import io.github.pickyrelay.core.L
import io.github.pickyrelay.core.toHex
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.SecureRandom
import java.security.UnrecoverableKeyException
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.BadPaddingException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import android.security.KeyStoreException as KeystoreError

/**
 * Wraps secrets and private words before they are stored: the files and the database hold only wrapped strings, and
 * digests that cannot be turned back into words.
 */
interface SecretBox {
    /** Throws [BoxUnavailable] when the phone's key store cannot be used just now. */
    fun wrap(plain: ByteArray): String

    /**
     * Null when it can never be read on this phone (a wrong or lost key, or not a wrapped string).
     * Throws [BoxUnavailable] when the phone's key store cannot be used just now: try again later.
     */
    fun unwrap(wrapped: String): ByteArray?

    /**
     * A keyed digest: HMAC-SHA256 under a key only this phone has, first 16 bytes as 32 lowercase hex characters.
     * Equal inputs give equal digests on this phone, so equal values can be found without storing them readable.
     * Throws [BoxUnavailable] when the phone's key store cannot be used just now.
     */
    fun digest(plain: ByteArray): String

    /**
     * When this phone's key was taken as lost and a new one made (what was wrapped before can no longer be read, and
     * the server's key and header values must be entered again); null while the key is fine, and while that cannot be
     * told just now (ask again later).
     */
    fun lostAt(): Long?

    /** The person entered the key and headers again: [lostAt] is null again. */
    fun forgetLoss()
}

/**
 * The phone's key store cannot be used just now, or its key may be lost and the box waits to be sure. Nothing was
 * wrapped or opened, and no key was changed: try again later.
 *
 * A stored file that cannot be read just now says the same (the box's own files, and those of
 * [io.github.pickyrelay.store.JsonFile]: reading one failed, or whether it exists could not be told), with the cause.
 * Nothing was read or kept, and it was not taken for a missing file: try again later, never start over.
 */
class BoxUnavailable(cause: Throwable) : Exception(cause)

/**
 * The app's box: envelope encryption with the Android Keystore.
 *
 * What is stored is wrapped with a random 32-byte data key (AES-256-GCM, with a new random nonce every time). The data
 * key itself is stored in [dir], the app's private folder that is never backed up, wrapped by an AES-256-GCM key in
 * the Android Keystore that never leaves the phone (the master). Why the envelope: the Keystore is slow and fails now
 * and then, so it is used once per process, to open the data key, which then stays in memory. Wrapping each alert
 * after that is fast and never touches the Keystore. The master does not ask for the screen lock: texts and
 * notifications are stored and sent in the background while the phone is locked.
 *
 * Digests use a second key made from the data key, so guessed words cannot be checked against them without it.
 *
 * Opening the data key ends in one of four ways ([verdictOn], [verdictOnNoKey]):
 * - It opens.
 * - The Keystore cannot be used just now: every use throws [BoxUnavailable] and nothing on the disk changes; the next
 *   use tries again.
 * - The key is lost for good: the key file is broken, or the Keystore says so in a way only a lost key does. A new
 *   master and a new data key are made, what was wrapped before can no longer be read, and [lostAt] says when this
 *   happened until [forgetLoss].
 * - The key may be lost: the Keystore's answer is one it also gives when it fails just now (on Android 12 and older
 *   most of its failures look like a lost key). Every use throws [BoxUnavailable], and the only change is a note
 *   (`box-suspect`) of when the doubt was first seen and how many loads saw it. A load is a box that tries to open the
 *   key, however often it is used: the app makes one per process. The doubt is taken as a loss only once it has lasted
 *   a day and three loads saw it. A load that opens the key deletes the note; while it cannot, every use throws
 *   [BoxUnavailable], and that box never counts the note again.
 *
 * Each master has a Keystore name of its own, written in the key file: `pickyrelay.box.v1` first, then
 * `pickyrelay.box.v1.2`, `.3` and so on. A new master never takes a name that a key file still names, because making a
 * key under a name replaces the key there. So a loss leaves the old master in the Keystore, and the old key file is
 * kept as `box-key.old` with its master's name: if the loss was misjudged, a later version can still open what was
 * wrapped before. Make one box for a folder: the app makes one per process.
 *
 * A file of the box is taken for a missing one only when it surely is not there. java.io.File.exists() answers false
 * also when it cannot tell (a folder that cannot be searched just now, an I/O error), and a key file taken for a
 * missing one would make a new key in place of the one in use. While that cannot be told, every use throws
 * [BoxUnavailable] and nothing changes, and [lostAt] gives null until it can be told.
 */
class KeystoreSecretBox internal constructor(
    private val dir: File,
    private val clock: () -> Long,
    private val keystore: KeystoreKey,
    /** The phone's Android version (API level): what the Keystore's answers mean depends on it. */
    private val sdk: Int = Build.VERSION.SDK_INT,
) : SecretBox {
    constructor(dir: File, clock: () -> Long = System::currentTimeMillis) : this(dir, clock, AndroidKeystoreKey)

    private val random = SecureRandom()

    @Volatile
    private var opened: Keys? = null

    private val lostLock = Any()
    private var lostRead = false
    private var lost: Long? = null

    /** When the doubt this box counted itself in began (it counts once, however often it is used). Under [LOADING]. */
    private var countedIn: Long? = null

    /**
     * The key opened, or a new one was made, but the note could not be deleted: the doubt it tells of is over, so this
     * box never counts it, and a doubt it sees later starts again. Under [LOADING].
     */
    private var noteOver = false

    override fun wrap(plain: ByteArray): String {
        val k = keys()
        val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
        val sealed = try {
            aesGcm(Cipher.ENCRYPT_MODE, k.wrap, nonce, NONCE_BYTES).doFinal(plain)
        } catch (e: GeneralSecurityException) {
            throw BoxUnavailable(e)
        }
        return WRAPPED + Base64.getEncoder().encodeToString(nonce + sealed)
    }

    override fun unwrap(wrapped: String): ByteArray? {
        if (!wrapped.startsWith(WRAPPED)) return null
        val bytes = try {
            Base64.getDecoder().decode(wrapped.substring(WRAPPED.length))
        } catch (e: IllegalArgumentException) {
            return null
        }
        if (bytes.size < NONCE_BYTES + MAC_BYTES) return null
        val k = keys()
        return try {
            val c = aesGcm(Cipher.DECRYPT_MODE, k.wrap, bytes, NONCE_BYTES)
            c.doFinal(bytes, NONCE_BYTES, bytes.size - NONCE_BYTES)
        } catch (e: BadPaddingException) {
            // AEADBadTagException: another key wrapped it, or it was changed. It can never be read here.
            null
        } catch (e: GeneralSecurityException) {
            throw BoxUnavailable(e)
        }
    }

    override fun digest(plain: ByteArray): String {
        val k = keys()
        return try {
            hmac(k.digest, plain).copyOf(DIGEST_BYTES).toHex()
        } catch (e: GeneralSecurityException) {
            throw BoxUnavailable(e)
        }
    }

    override fun lostAt(): Long? = synchronized(lostLock) {
        if (!lostRead) {
            val mark = File(dir, LOST_FILE)
            // While whether the mark is there cannot be told, nothing is said or kept: the next call asks again.
            val marked = there(mark) ?: return@synchronized null
            lost = if (marked) readLost(mark) else null
            lostRead = true
        }
        lost
    }

    override fun forgetLoss() {
        synchronized(lostLock) {
            try {
                // Tried even when java.io.File cannot tell that the mark is there: false only when it surely is not.
                Files.deleteIfExists(File(dir, LOST_FILE).toPath())
            } catch (e: IOException) {
                // The mark stays, and the next start says the loss again.
                L.w(TAG) { "the mark of a lost key could not be deleted: ${e.javaClass.simpleName}" }
            }
            lost = null
            lostRead = true
        }
    }

    /** When the key was lost, by its mark [f], which is there: a mark that cannot be read still says it was lost. */
    private fun readLost(f: File): Long = runCatching { f.readText().trim().toLong() }.getOrElse { f.lastModified() }

    private fun keys(): Keys = opened ?: synchronized(LOADING) { opened ?: load().also { opened = it } }

    /**
     * Opens the stored data key, or makes one (the first time, or after a loss). The only use of the Keystore. Throws
     * [BoxUnavailable] when the Keystore cannot be used just now, when the key may be lost but is not taken as lost
     * yet, and when a file of the box cannot be read just now, or whether it is there cannot be told.
     */
    private fun load(): Keys = try {
        val file = File(dir, KEY_FILE)
        if (missing(file)) {
            start(old = null)
        } else {
            val stored = file.readBytes()
            when (val opening = open(stored)) {
                is Opening.Opened -> {
                    endSuspicion()
                    Keys(opening.data)
                }
                Opening.Lost -> start(old = stored)
                is Opening.Suspected -> if (takenAsLost()) start(old = stored) else throw BoxUnavailable(opening.cause)
            }
        }
    } catch (e: BoxUnavailable) {
        throw e
    } catch (e: Exception) {
        L.w(TAG) { "the key store or a file of the box cannot be used just now: ${e.javaClass.simpleName}" }
        throw BoxUnavailable(e)
    }

    /** What the key file [stored] and the Keystore say. Throws when the Keystore cannot be used just now. */
    private fun open(stored: ByteArray): Opening {
        val key = keyFile(stored) ?: return gone("the key file is broken")
        val master = try {
            keystore.find(aliasOf(key.master))
        } catch (e: Exception) {
            return judged(verdictOn(e, sdk), e)
        }
        if (master == null) return judged(verdictOnNoKey(sdk), KeyNotFound())
        return try {
            Opening.Opened(aesGcm(Cipher.DECRYPT_MODE, master, key.nonce, key.nonce.size).doFinal(key.sealed))
        } catch (e: Exception) {
            judged(verdictOn(e, sdk), e)
        }
    }

    /** What the Keystore's answer [cause] means by its [verdict]. Thrown again when the Keystore cannot be used now. */
    private fun judged(verdict: KeystoreVerdict, cause: Exception): Opening = when (verdict) {
        KeystoreVerdict.UNAVAILABLE -> throw cause
        KeystoreVerdict.SUSPECTED -> Opening.Suspected(cause)
        KeystoreVerdict.LOST -> gone("the key can never be opened again: ${cause.javaClass.simpleName}")
    }

    /** Logs why the stored key can never be opened again. */
    private fun gone(why: String): Opening {
        L.w(TAG) { why }
        return Opening.Lost
    }

    /**
     * This load met a key that may be lost. True when the doubt is now taken as a loss: it has lasted [SUSPECT_MS] and
     * [SUSPECT_LOADS] loads saw it. Otherwise the note [SUSPECT_FILE] counts this load (once, however often this box
     * is used), and nothing else changes. A note that cannot be decoded starts the doubt again, and so does one this
     * box saw end ([noteOver]): neither makes a loss come sooner. A note that cannot be read just now, or whose
     * presence cannot be told, throws: this load is not counted, and the doubt goes on as it was.
     */
    private fun takenAsLost(): Boolean {
        val now = clock()
        val note = if (noteOver) null else readSuspicion()
        val since = note?.since ?: now
        val counted = note != null && countedIn == since
        val loads = (note?.loads ?: 0) + if (counted) 0 else 1
        if (now - since >= SUSPECT_MS && loads >= SUSPECT_LOADS) {
            L.w(TAG) { "the key is taken as lost after a day of doubt; loads that saw it: $loads" }
            return true
        }
        if (!counted) {
            writeAtomically(File(dir, SUSPECT_FILE), "$since $loads".toByteArray(Charsets.UTF_8))
            countedIn = since
            noteOver = false
        }
        L.w(TAG) { "the key may be lost; loads that saw it: $loads" }
        return false
    }

    /**
     * The note holds when the doubt was first seen and how many loads saw it: `<since> <loads>`. Null when there is
     * none, or it holds something else.
     */
    private fun readSuspicion(): Suspicion? {
        val f = File(dir, SUSPECT_FILE)
        if (missing(f)) return null
        val parts = f.readText().trim().split(' ')
        val since = parts.getOrNull(0)?.toLongOrNull()
        val loads = parts.getOrNull(1)?.toIntOrNull()
        return if (parts.size == 2 && since != null && loads != null && loads > 0) Suspicion(since, loads) else null
    }

    /**
     * The key opened, or a new one was made: the doubt is over, and its note is deleted. A note left there would count
     * toward a later doubt and make that loss come sooner, so one that cannot be deleted just now, or not told to be
     * gone, throws, and this box never counts it ([noteOver]).
     */
    private fun endSuspicion() {
        try {
            Files.deleteIfExists(File(dir, SUSPECT_FILE).toPath())
        } catch (e: IOException) {
            noteOver = true
            throw e
        }
        noteOver = false
        countedIn = null
    }

    /**
     * The key file holds `m2:` + its master's Keystore name + `:` + the nonce + `:` + the sealed data key, both in
     * base64. A key file from before each master had a name of its own holds `m1:` + the nonce + `:` + the sealed data
     * key, sealed by the first master. Null when it holds neither.
     */
    private fun keyFile(stored: ByteArray): KeyFile? {
        val parts = stored.decodeToString().trim().split(':')
        val master = when {
            parts.size == 3 && parts[0] == FIRST_KEY_FILE_FORMAT -> 1
            parts.size == 4 && parts[0] == KEY_FILE_FORMAT -> masterNamed(parts[1]) ?: return null
            else -> return null
        }
        val d = Base64.getDecoder()
        val nonce = runCatching { d.decode(parts[parts.size - 2]) }.getOrNull() ?: return null
        val sealed = runCatching { d.decode(parts.last()) }.getOrNull() ?: return null
        if (nonce.size != NONCE_BYTES || sealed.size != DATA_KEY_BYTES + MAC_BYTES) return null
        return KeyFile(master, nonce, sealed)
    }

    /**
     * Makes a new master under a name of its own and a new data key, and stores the data key wrapped. [old] is the key
     * file that can never be opened again (a loss), or null the first time.
     */
    private fun start(old: ByteArray?): Keys {
        // All the Keystore work comes first: a Keystore that fails just now leaves the disk as it was.
        val alias = aliasOf(newMaster(old))
        val master = keystore.make(alias)
        val data = ByteArray(DATA_KEY_BYTES).also(random::nextBytes)
        val c = Cipher.getInstance(TRANSFORM)
        c.init(Cipher.ENCRYPT_MODE, master)
        val nonce = c.iv
        val sealed = c.doFinal(data)
        // A key file that the next start could not read would make it lose the key again: write none.
        check(nonce.size == NONCE_BYTES && sealed.size == DATA_KEY_BYTES + MAC_BYTES) { "unexpected sizes" }
        dir.mkdirs()
        if (old != null) {
            // The time is written first: a phone that stops halfway still finds the loss at its next start.
            val at = clock()
            writeAtomically(File(dir, LOST_FILE), at.toString().toByteArray(Charsets.UTF_8))
            // The old key file names its master, which stays in the Keystore.
            writeAtomically(File(dir, OLD_KEY_FILE), old)
            synchronized(lostLock) {
                lost = at
                lostRead = true
            }
            L.w(TAG) { "a new key was made in place of the lost one" }
        }
        val b64 = Base64.getEncoder()
        val file = "$KEY_FILE_FORMAT:$alias:${b64.encodeToString(nonce)}:${b64.encodeToString(sealed)}"
        writeAtomically(File(dir, KEY_FILE), file.toByteArray(Charsets.UTF_8))
        endSuspicion()
        return Keys(data)
    }

    /**
     * The number of a new master: one past every master a key file names (the stored one and the old one), so a
     * master they may still need is never replaced. Making a key under a name replaces the key there, and Android 8 to
     * 11 delete it first, even when making the new one then fails. 1 the first time; 2 or more after a loss. Throws
     * when whether the old key file is there cannot be told just now: the name in it could be taken.
     */
    private fun newMaster(old: ByteArray?): Int {
        val older = File(dir, OLD_KEY_FILE).takeUnless { missing(it) }?.readBytes()
        val named = listOfNotNull(old, older).mapNotNull { keyFile(it)?.master }
        return maxOf(named.maxOrNull() ?: 0, if (old != null) 1 else 0) + 1
    }

    /** Whether [f] is there; null when that cannot be told now (a folder that cannot be searched, an I/O error). */
    private fun there(f: File): Boolean? {
        val path = f.toPath()
        return when {
            Files.notExists(path) -> false
            Files.exists(path) -> true
            else -> null
        }
    }

    /**
     * Whether the box's file [f] surely is not there. Throws when that cannot be told just now: java.io.File.exists()
     * answers false then too, and a file of the box taken for a missing one could make a key in place of one in use.
     */
    private fun missing(f: File): Boolean =
        !(there(f) ?: throw IOException("cannot tell whether a file of the box is there"))

    /** Writes [bytes] to a new file that takes the place of [target] only when complete. */
    private fun writeAtomically(target: File, bytes: ByteArray) {
        val next = File(target.path + ".new")
        FileOutputStream(next).use { out ->
            out.write(bytes)
            out.fd.sync()
        }
        if (!next.renameTo(target)) throw IOException("the file could not be replaced")
    }

    /** The data key, and the key for digests made from it: they stay in memory for the life of the process. */
    private class Keys(data: ByteArray) {
        val wrap: SecretKey = SecretKeySpec(data, "AES")
        val digest: SecretKey = SecretKeySpec(hmac(SecretKeySpec(data, HMAC), DIGEST_LABEL), HMAC)
    }

    /** A key file: the number of the master that sealed the data key, the nonce, and the sealed data key. */
    private class KeyFile(val master: Int, val nonce: ByteArray, val sealed: ByteArray)

    /** What the key file and the Keystore said. */
    private sealed interface Opening {
        /** The data key. */
        class Opened(val data: ByteArray) : Opening

        /** It can never be opened again. */
        data object Lost : Opening

        /** It may never be opened again, but a Keystore that fails just now also says [cause]. */
        class Suspected(val cause: Exception) : Opening
    }

    /** A key that may be lost: when the doubt was first seen, and how many loads saw it. */
    private class Suspicion(val since: Long, val loads: Int)

    /** The Keystore has no key under the name in the key file. */
    private class KeyNotFound : Exception("no key under the name in the key file")

    private companion object {
        const val TAG = "SecretBox"

        /** The first master's Keystore name. Later ones add `.2`, `.3` and so on. */
        const val ALIAS = "pickyrelay.box.v1"
        const val KEY_FILE = "box-key"
        const val OLD_KEY_FILE = "box-key.old"
        const val LOST_FILE = "box-lost"
        const val SUSPECT_FILE = "box-suspect"

        /** A key file that names its master. */
        const val KEY_FILE_FORMAT = "m2"

        /** A key file from before each master had a name of its own: the first master sealed it. */
        const val FIRST_KEY_FILE_FORMAT = "m1"

        /** A key that may be lost is taken as lost only once the doubt has lasted a day, and three loads saw it. */
        const val SUSPECT_MS = 24 * 60 * 60 * 1000L
        const val SUSPECT_LOADS = 3
        const val WRAPPED = "b1:"
        const val NONCE_BYTES = 12
        const val MAC_BYTES = 16
        const val DATA_KEY_BYTES = 32
        const val DIGEST_BYTES = 16
        val DIGEST_LABEL = "pickyrelay digest v1".toByteArray(Charsets.UTF_8)

        /** One lock for the whole process, so two boxes on one folder never make two keys. */
        val LOADING = Any()

        /** The Keystore name of master [n]: [ALIAS] for the first, [ALIAS] + `.n` for later ones. */
        fun aliasOf(n: Int): String = if (n == 1) ALIAS else "$ALIAS.$n"

        /** The number of the master named [alias]; null when it is no master's name. */
        fun masterNamed(alias: String): Int? {
            if (alias == ALIAS) return 1
            if (!alias.startsWith("$ALIAS.")) return null
            val n = alias.substring(ALIAS.length + 1).toIntOrNull() ?: return null
            return n.takeIf { it >= 2 && aliasOf(it) == alias }
        }
    }
}

/**
 * The Android Keystore part of [KeystoreSecretBox]: the AES-256-GCM keys (masters) that wrap the data key, each under
 * a name of its own. It is an interface so the JVM tests, which have no Android Keystore, can use a fake.
 */
internal interface KeystoreKey {
    /**
     * The key under [alias], or null when the Keystore has none there. Android 8 to 11 also give null when the Keystore
     * could not be reached. Throws when the Keystore cannot be asked.
     */
    fun find(alias: String): SecretKey?

    /** Makes a new key under [alias], in place of any key there was (Android 8 to 11 delete that one first). */
    fun make(alias: String): SecretKey
}

/**
 * The masters in the Android Keystore. They do not ask for the screen lock, and need a new random nonce for every
 * use.
 */
private object AndroidKeystoreKey : KeystoreKey {
    private const val KEYSTORE = "AndroidKeyStore"

    override fun find(alias: String): SecretKey? =
        KeyStore.getInstance(KEYSTORE).apply { load(null) }.getKey(alias, null) as? SecretKey

    override fun make(alias: String): SecretKey {
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return gen.generateKey()
    }
}

/** What a Keystore answer that is not the key means for the stored data key. */
internal enum class KeystoreVerdict {
    /** The Keystore cannot be used just now: try again later, and change nothing. */
    UNAVAILABLE,

    /** The key may be lost, but a Keystore that fails just now gives the same answer: wait and see. */
    SUSPECTED,

    /** The key can never be opened again. */
    LOST,
}

/**
 * What [e], met while opening the stored data key on Android [sdk] (an API level), says about the master.
 *
 * Only from Android 13 (API 33) does the Keystore say for certain that a key is gone ([KeystoreSays]). Android 8 to 11
 * (API 26-30) turn every failure of the Keystore, a restart of it among them, into [UnrecoverableKeyException], and
 * Android 12 (API 31-32) every failure but a key not found. So what once counted as a lost key
 * ([UnrecoverableKeyException], [KeyPermanentlyInvalidatedException], [AEADBadTagException]) is only suspected, unless
 * the Keystore says more. Anything else is a Keystore that cannot be used just now.
 */
internal fun verdictOn(e: Throwable, sdk: Int = Build.VERSION.SDK_INT): KeystoreVerdict {
    // Both checks: the tests set other levels, and a phone older than Android 13 must never load KeystoreSays.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && sdk >= Build.VERSION_CODES.TIRAMISU) {
        KeystoreSays.lostForGood(e)?.let { return if (it) KeystoreVerdict.LOST else KeystoreVerdict.UNAVAILABLE }
    }
    val lostOnce = e is UnrecoverableKeyException || e is KeyPermanentlyInvalidatedException || e is AEADBadTagException
    return if (lostOnce) KeystoreVerdict.SUSPECTED else KeystoreVerdict.UNAVAILABLE
}

/**
 * What a Keystore with no key under the name in the key file means on Android [sdk]. From Android 12 (API 31) it
 * answers so only for a key that is not there. Android 8 to 11 answer so also when the Keystore could not be reached.
 */
internal fun verdictOnNoKey(sdk: Int = Build.VERSION.SDK_INT): KeystoreVerdict =
    if (sdk >= Build.VERSION_CODES.S) KeystoreVerdict.LOST else KeystoreVerdict.SUSPECTED

/**
 * From Android 13 a Keystore error says whether it is about the key or about the system. It is in a class of its own:
 * the error's class exists from Android 13 only, and on an older phone a class that names a class the phone lacks is
 * checked again when it is loaded and may run slower. Older phones never load this one, so the functions every alert
 * uses ([wrapString], [digestString]) are not slowed.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object KeystoreSays {
    /**
     * True: the key is gone or broken. False: the system failed, and may work later (the Keystore also reports such
     * failures as a key it could not load). Null: [e] holds no such error, or it does not say.
     */
    fun lostForGood(e: Throwable): Boolean? {
        var c: Throwable? = e
        var depth = 0
        while (c != null && depth++ < 10) {
            if (c is KeystoreError) {
                return when {
                    c.isSystemError || c.isTransientFailure -> false
                    c.numericErrorCode == KeystoreError.ERROR_KEY_DOES_NOT_EXIST -> true
                    c.numericErrorCode == KeystoreError.ERROR_KEY_CORRUPTED -> true
                    else -> null
                }
            }
            c = c.cause
        }
        return null
    }
}

/** For tests only: base64 without a key, and digests under a fixed key. The app never uses it. */
class PlainSecretBox : SecretBox {
    /** What [lostAt] gives: a test sets it to act out a phone whose key was lost. */
    @Volatile
    var lost: Long? = null

    /** A test sets it to act out a key store that cannot be used just now: wrap, unwrap and digest throw. */
    @Volatile
    var unavailable: Boolean = false

    override fun wrap(plain: ByteArray): String {
        ready()
        return PREFIX + Base64.getEncoder().encodeToString(plain)
    }

    override fun unwrap(wrapped: String): ByteArray? {
        ready()
        if (!wrapped.startsWith(PREFIX)) return null
        return runCatching { Base64.getDecoder().decode(wrapped.removePrefix(PREFIX)) }.getOrNull()
    }

    override fun digest(plain: ByteArray): String {
        ready()
        return hmac(TEST_KEY, plain).copyOf(16).toHex()
    }

    override fun lostAt(): Long? = lost

    override fun forgetLoss() {
        lost = null
    }

    private fun ready() {
        if (unavailable) throw BoxUnavailable(IllegalStateException("unavailable in this test"))
    }

    private companion object {
        const val PREFIX = "p:"
        val TEST_KEY: SecretKey = SecretKeySpec("pickyrelay test digest key".toByteArray(Charsets.UTF_8), HMAC)
    }
}

fun SecretBox.wrapString(s: String): String = wrap(s.toByteArray(Charsets.UTF_8))

fun SecretBox.unwrapString(w: String?): String? = w?.let { unwrap(it) }?.toString(Charsets.UTF_8)

fun SecretBox.digestString(s: String): String = digest(s.toByteArray(Charsets.UTF_8))

private const val TRANSFORM = "AES/GCM/NoPadding"
private const val MAC_BITS = 128
private const val HMAC = "HmacSHA256"

private fun aesGcm(mode: Int, key: SecretKey, nonce: ByteArray, nonceBytes: Int): Cipher =
    Cipher.getInstance(TRANSFORM).apply { init(mode, key, GCMParameterSpec(MAC_BITS, nonce, 0, nonceBytes)) }

private fun hmac(key: SecretKey, data: ByteArray): ByteArray = Mac.getInstance(HMAC).run {
    init(key)
    doFinal(data)
}
