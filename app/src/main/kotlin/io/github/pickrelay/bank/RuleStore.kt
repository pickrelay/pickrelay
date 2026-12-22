package io.github.pickrelay.bank

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream

/**
 * Every check before a downloaded rule file is used: signature, then shape and the file's own tests (RuleBook.parse),
 * then the bundled texts that must be dropped (RuleBook.keepsDrops). Any failure gives null, never an exception.
 */
object RuleCheck {
    fun open(body: String, sig: String, keys: List<String> = RuleSignature.PUBLIC_KEYS): RuleBook? = try {
        if (body.length > RuleBook.MAX_BYTES || !RuleSignature.verify(body.toByteArray(Charsets.UTF_8), sig, keys)) null
        else RuleBook.parse(body).takeIf(RuleBook::keepsDrops)
    } catch (e: Exception) {
        null
    } catch (e: StackOverflowError) {
        null
    }
}

/** One downloaded rule file, checked again on every load (if it is broken or altered, the bundled rules are used). */
class RuleStore(private val dir: File, private val keys: List<String> = RuleSignature.PUBLIC_KEYS) {
    @Serializable
    private data class Saved(val body: String, val sig: String)

    private val file get() = File(dir, "rules.json")

    fun load(): RuleBook? = try {
        val f = file
        if (!f.isFile || f.length() > MAX_FILE) null
        else Json.decodeFromString(Saved.serializer(), f.readText()).let { RuleCheck.open(it.body, it.sig, keys) }
    } catch (e: Exception) {
        null
    }

    /** Writes a temporary file in full, then renames it, so the previous file survives if the app dies mid-write. */
    fun save(body: String, sig: String): Boolean = try {
        dir.mkdirs()
        val tmp = File(dir, "rules.tmp")
        FileOutputStream(tmp).use {
            it.write(Json.encodeToString(Saved.serializer(), Saved(body, sig)).toByteArray(Charsets.UTF_8))
            it.fd.sync()
        }
        tmp.renameTo(file)
    } catch (e: Exception) {
        false
    }

    private companion object {
        const val MAX_FILE = 1024L * 1024
    }
}
