package io.github.pickyrelay.sms

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.Telephony
import io.github.pickyrelay.sms.StoreColumns.ADDR_FROM
import io.github.pickyrelay.sms.StoreColumns.ID
import io.github.pickyrelay.sms.StoreColumns.INSERT_ADDRESS_TOKEN
import io.github.pickyrelay.sms.StoreColumns.MMS_BOX
import io.github.pickyrelay.sms.StoreColumns.MMS_DATE
import io.github.pickyrelay.sms.StoreColumns.SMS_DATE
import io.github.pickyrelay.sms.StoreColumns.SMS_TYPE

/**
 * [SmsStore] on the phone's message store (ContentResolver) — each query asks only for the columns in [StoreColumns].
 * If the SMS permission is off (SecurityException) or the store gives no answer, the questions for the words
 * ([smsBodies], [mmsTexts]) and for the largest ids answer null, so that no answer is never taken for a text without
 * words or an empty store; the other questions give empty results. The next check simply looks again.
 */
class AndroidSmsStore(private val ctx: Context) : SmsStore {

    override fun smsHeadsAfter(lastId: Long, limit: Int): List<SmsHead> =
        smsHeads("$ID > ? AND $SMS_TYPE = $SMS_TYPE_INBOX", arrayOf(lastId.toString()), "$ID ASC LIMIT $limit")

    override fun smsHeadsSince(fromMs: Long, limit: Int): List<SmsHead> =
        smsHeads("$SMS_DATE >= ? AND $SMS_TYPE = $SMS_TYPE_INBOX", arrayOf(fromMs.toString()), "$SMS_DATE DESC LIMIT $limit")

    override fun smsHeadsByIds(ids: Collection<Long>): List<SmsHead> =
        if (ids.isEmpty()) emptyList() else smsHeads("$ID IN (${ids.joinToString(",")}) AND $SMS_TYPE = $SMS_TYPE_INBOX", null, "$ID ASC")

    override fun smsBodies(ids: Collection<Long>): Map<Long, String>? {
        val out = HashMap<Long, String>()
        for (chunk in ids.distinct().chunked(200)) {
            val answered = query(Telephony.Sms.CONTENT_URI, StoreColumns.SMS_BODY_COLS, "$ID IN (${chunk.joinToString(",")})", null, null) { c ->
                out[c.getLong(0)] = c.getString(1).orEmpty()
            }
            if (!answered) return null
        }
        return out
    }

    override fun mmsHeadsAfter(lastId: Long, limit: Int): List<MmsHead> =
        mmsHeads("$ID > ? AND $MMS_BOX = $MMS_BOX_INBOX", arrayOf(lastId.toString()), "$ID ASC LIMIT $limit")

    override fun mmsHeadsByIds(ids: Collection<Long>): List<MmsHead>? {
        if (ids.isEmpty()) return emptyList()
        val out = mutableListOf<MmsHead>()
        val answered = query(Telephony.Mms.CONTENT_URI, StoreColumns.MMS_HEAD, "$ID IN (${ids.joinToString(",")})", null, "$ID ASC") { c ->
            out += MmsHead(id = c.getLong(0), msgBox = c.getInt(1), messageType = c.getInt(2), dateSec = c.getLong(3))
        }
        return if (answered) out else null
    }

    override fun mmsHeadsSince(fromMs: Long, limit: Int): List<MmsHead> =
        mmsHeads("$MMS_DATE >= ? AND $MMS_BOX = $MMS_BOX_INBOX", arrayOf((fromMs / 1000).toString()), "$MMS_DATE DESC LIMIT $limit")

    override fun mmsSender(id: Long): String? {
        var found: String? = null
        query(Uri.parse("content://mms/$id/addr"), StoreColumns.MMS_ADDR, "type=$ADDR_FROM", null, "$ID ASC") { c ->
            val a = c.getString(0)?.trim()
            if (found == null && !a.isNullOrEmpty() && a != INSERT_ADDRESS_TOKEN) found = a
        }
        return found
    }

    override fun mmsTexts(id: Long): MmsTexts? {
        var count = 0
        val texts = mutableListOf<String>()
        val answered = query(Uri.parse("content://mms/part"), StoreColumns.MMS_PART, "mid = ?", arrayOf(id.toString()), "$ID ASC") { c ->
            val mime = c.getString(1)?.lowercase() ?: return@query
            if (mime == "application/smil") return@query
            count++
            if (mime.startsWith("text/plain")) c.getString(2)?.let { texts += it }
        }
        return if (answered) MmsTexts(count, texts.joinToString("\n")) else null
    }

    override fun maxSmsId(): Long? = maxId(Telephony.Sms.CONTENT_URI)
    override fun maxMmsId(): Long? = maxId(Telephony.Mms.CONTENT_URI)

    /** 0 for an empty table; null when there was no answer, so that a failure is never taken for an empty store. */
    private fun maxId(uri: Uri): Long? {
        val cursor = ask(uri, arrayOf(ID), null, null, "$ID DESC LIMIT 1") ?: return null
        return cursor.use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }
    }

    private fun smsHeads(selection: String, args: Array<String>?, order: String): List<SmsHead> {
        val out = mutableListOf<SmsHead>()
        query(Telephony.Sms.CONTENT_URI, StoreColumns.SMS_HEAD, selection, args, order) { c ->
            out += SmsHead(id = c.getLong(0), type = c.getInt(1), address = c.getString(2), date = c.getLong(3))
        }
        return out
    }

    private fun mmsHeads(selection: String, args: Array<String>?, order: String): List<MmsHead> {
        val out = mutableListOf<MmsHead>()
        query(Telephony.Mms.CONTENT_URI, StoreColumns.MMS_HEAD, selection, args, order) { c ->
            out += MmsHead(id = c.getLong(0), msgBox = c.getInt(1), messageType = c.getInt(2), dateSec = c.getLong(3))
        }
        return out
    }

    /** Runs [row] on every row of the answer; false when there was no answer ([ask]). */
    private inline fun query(uri: Uri, cols: Array<String>, selection: String?, args: Array<String>?, order: String?, row: (Cursor) -> Unit): Boolean {
        val cursor = ask(uri, cols, selection, args, order) ?: return false
        cursor.use { c -> while (c.moveToNext()) row(c) }
        return true
    }

    /** The answer to one query, or null when there is none: the store gave no cursor, or the SMS permission is off. */
    private fun ask(uri: Uri, cols: Array<String>, selection: String?, args: Array<String>?, order: String?): Cursor? = try {
        ctx.contentResolver.query(uri, cols, selection, args, order)
    } catch (e: SecurityException) {
        null // SMS permission is off — no rows; telling the user is not this class's job
    }
}
