package io.github.pickyrelay.sms

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri

/**
 * The phone's message store as the app asks it through Android (`content://sms`), for tests of screens: it answers the
 * queries of [AndroidSmsStore] from [texts], and notes whose words were asked for ([bodyReads]). It holds no MMS.
 *
 * A test registers it for the two authorities the app asks ("sms" and "mms").
 */
class FakeTextProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        val cols = projection?.toList().orEmpty()
        val cursor = MatrixCursor(cols.toTypedArray())
        if (uri.authority != "sms") return cursor
        val where = selection.orEmpty()
        val arg = selectionArgs?.firstOrNull()?.toLongOrNull()
        var rows = texts.filter { t ->
            when {
                // "_id IN (1,2,3)", for the heads followed by "AND type = 1".
                where.startsWith("_id IN") ->
                    t.id in NUMBER.findAll(where.substringAfter('(').substringBefore(')')).map { it.value.toLong() }.toSet() &&
                        (!where.contains("type =") || t.type == SMS_TYPE_INBOX)
                where.startsWith("date >=") -> t.date >= (arg ?: 0L) && t.type == SMS_TYPE_INBOX
                where.startsWith("_id >") -> t.id > (arg ?: 0L) && t.type == SMS_TYPE_INBOX
                else -> true
            }
        }
        val order = sortOrder.orEmpty()
        rows = when {
            order.startsWith("date DESC") -> rows.sortedByDescending { it.date }
            order.startsWith("_id DESC") -> rows.sortedByDescending { it.id }
            else -> rows.sortedBy { it.id }
        }
        LIMIT.find(order)?.let { rows = rows.take(it.groupValues[1].toInt()) }
        for (t in rows) {
            if (StoreColumns.SMS_BODY in cols) bodyReads += t.id
            cursor.addRow(
                cols.map { col ->
                    when (col) {
                        StoreColumns.ID -> t.id
                        StoreColumns.SMS_TYPE -> t.type
                        StoreColumns.SMS_ADDRESS -> t.address
                        StoreColumns.SMS_DATE -> t.date
                        StoreColumns.SMS_BODY -> t.body
                        else -> null
                    }
                },
            )
        }
        return cursor
    }

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        /** The texts in the store. A test fills it, and empties it when it is done. */
        val texts = mutableListOf<FakeSmsStore.Sms>()

        /** Ids of the texts whose words were asked for, in the order asked. */
        val bodyReads = mutableListOf<Long>()

        private val NUMBER = Regex("[0-9]+")
        private val LIMIT = Regex("LIMIT ([0-9]+)")
    }
}
