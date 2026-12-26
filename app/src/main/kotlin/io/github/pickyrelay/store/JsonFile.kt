package io.github.pickyrelay.store

import androidx.core.util.AtomicFile
import io.github.pickyrelay.core.L
import io.github.pickyrelay.security.BoxUnavailable
import io.github.pickyrelay.security.SecretBox
import io.github.pickyrelay.security.unwrapString
import io.github.pickyrelay.security.wrapString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.nio.file.Files

/**
 * How the app writes its small JSON files: a field a newer version added is skipped, not an error, and a missing one
 * takes its default. Nulls are written out, because some of them are a choice (keeping notifications "forever").
 */
val StoreJson: Json = Json {
    ignoreUnknownKeys = true
}

/**
 * A small JSON file that is read once and then changed in one step at a time. A write goes to a new file that
 * replaces the old one only when complete, so a phone that dies in the middle keeps the last good version.
 *
 * A file that cannot be read just now (reading it fails, or whether it exists cannot even be told) is never taken for
 * a missing one: [read] and [update] throw [BoxUnavailable] with the cause and keep nothing, so the next call reads it
 * again, and an [update] never writes the defaults over a file that is only unreadable for now. Only [reset] puts them
 * in without reading it, for a caller that means to forget what it holds.
 *
 * @param box when given, the whole file is stored wrapped (security/SecretBox), so nothing in it is readable on the
 *   disk. A plain JSON file from before the box is still read, and written again wrapped. When the box cannot be used
 *   just now, [read] and [update] throw [BoxUnavailable] and keep nothing, as for a file that cannot be read just now.
 * @param empty the value when the file does not exist yet, or holds what can never be read: it cannot be decoded, or
 *   it was wrapped under a key this phone no longer has
 */
class JsonFile<T : Any>(
    private val file: File,
    private val serializer: KSerializer<T>,
    private val box: SecretBox? = null,
    private val empty: () -> T,
) {
    private val lock = Mutex()
    private val state = MutableStateFlow<T?>(null)

    /** The current value; it starts after the first [read]. */
    val flow: Flow<T> get() = state.filterNotNull()

    /** The value read so far; null before the first [read] (for callers that cannot suspend). */
    val value: T? get() = state.value

    suspend fun read(): T = state.value ?: lock.withLock { loaded() }

    /** [transform] gets the latest value and returns the new one, so that no change made meanwhile is lost. */
    suspend fun update(transform: (T) -> T): T = lock.withLock {
        val old = loaded()
        val new = transform(old)
        if (new != old) {
            // Written and taken into memory as one step: a caller cancelled during the write must not leave the file
            // holding the new value while every reader in this process still gets the old one.
            withContext(NonCancellable) {
                write(new)
                state.value = new
            }
        }
        new
    }

    /**
     * Puts the defaults ([empty]) in the file without reading it first, so that forgetting works also while the file
     * cannot be read just now. A file that does not exist is left so, as reading it gives the defaults too. [whether]
     * is asked first, under the same lock as every change ([update]): false leaves the file as it is, and is returned.
     * Throws as a write in [update] does, and then keeps nothing.
     */
    suspend fun reset(whether: () -> Boolean = { true }): Boolean = lock.withLock {
        if (!whether()) return@withLock false
        val fresh = empty()
        when {
            state.value == fresh -> Unit
            // Nothing to write over: reading it would give the defaults too.
            state.value == null && withContext(Dispatchers.IO) { Files.notExists(file.toPath()) } -> state.value = fresh
            // Written and taken into memory as one step, as in update.
            else -> withContext(NonCancellable) {
                write(fresh)
                state.value = fresh
            }
        }
        true
    }

    private suspend fun loaded(): T {
        state.value?.let { return it }
        // A BoxUnavailable (a box or a file that cannot be used just now) goes up from here before anything is kept.
        val found = withContext(Dispatchers.IO) { load() }
        if (found.plain) wrapOldFile(found.value)
        state.value = found.value
        return found.value
    }

    /** What [load] found. [plain]: a JSON file from before the box, to be written again wrapped. */
    private class Found<V>(val value: V, val plain: Boolean = false)

    private fun load(): Found<T> {
        val atomic = AtomicFile(file)
        val path = atomic.baseFile.toPath()
        // Only a file that surely does not exist is new: File.exists() answers false also when it cannot tell.
        if (Files.notExists(path)) return Found(empty())
        if (!Files.exists(path)) throw BoxUnavailable(IOException("cannot tell whether the file exists"))
        val text = try {
            atomic.readFully().decodeToString()
        } catch (e: IOException) {
            // Not taken for an empty file: the next read tries again.
            throw BoxUnavailable(e)
        }
        val opened = box?.unwrapString(text.trim())
        val plain = box != null && opened == null
        return try {
            Found(StoreJson.decodeFromString(serializer, opened ?: text), plain)
        } catch (e: IllegalArgumentException) {
            // A SerializationException is one too.
            startEmpty(if (plain) "not wrapped by this phone's key" else "cannot be decoded")
        }
    }

    private fun startEmpty(why: String): Found<T> {
        L.w(TAG) { "${file.name} $why, starting empty" }
        return Found(empty())
    }

    /** A plain file from before the box is written again, wrapped. If that cannot be done now, the next change does. */
    private suspend fun wrapOldFile(value: T) {
        try {
            write(value)
        } catch (e: BoxUnavailable) {
            L.w(TAG) { "${file.name} stays unwrapped for now: ${e.javaClass.simpleName}" }
        } catch (e: IOException) {
            L.w(TAG) { "${file.name} stays unwrapped for now: ${e.javaClass.simpleName}" }
        }
    }

    private suspend fun write(value: T) = withContext(Dispatchers.IO) {
        val json = StoreJson.encodeToString(serializer, value)
        // Wrapped before the file is opened: a box that cannot be used now leaves the file as it was.
        val bytes = (box?.wrapString(json) ?: json).encodeToByteArray()
        file.parentFile?.mkdirs()
        val atomic = AtomicFile(file)
        val out = atomic.startWrite()
        try {
            out.write(bytes)
            atomic.finishWrite(out)
        } catch (e: IOException) {
            atomic.failWrite(out)
            throw e
        }
    }

    private companion object {
        const val TAG = "JsonFile"
    }
}
