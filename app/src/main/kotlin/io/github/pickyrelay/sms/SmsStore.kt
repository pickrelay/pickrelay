package io.github.pickyrelay.sms

/** Header of one received SMS row — **no body**, only the sender and the time. */
data class SmsHead(val id: Long, val type: Int, val address: String?, val date: Long)

/** Header of one received MMS row — no sender, no text. dateSec is in seconds (Telephony.Mms.DATE). */
data class MmsHead(val id: Long, val msgBox: Int, val messageType: Int, val dateSec: Long)

/** Text parts of one MMS — partCount also counts the non-text parts (0 = parts not written yet). */
data class MmsTexts(val partCount: Int, val text: String)

/**
 * Queries on the phone's message store, kept **as narrow as possible** for privacy.
 *  - SMS: one query reads headers (sender, time), another reads bodies, only for ids picked by sender ([smsBodies]).
 *  - MMS: read the sender ([mmsSender]) first and open the text parts ([mmsTexts]) only if it is a picked sender.
 * The caller decides which senders are picked. Images and other binary parts are never read.
 */
interface SmsStore {
    /** Received SMS (type=1) with an id above [lastId], in ascending id order. */
    fun smsHeadsAfter(lastId: Long, limit: Int): List<SmsHead>

    /** Received SMS dated [fromMs] or later, newest first. */
    fun smsHeadsSince(fromMs: Long, limit: Int): List<SmsHead>

    /** Headers of these ids (received SMS only) — rows that are gone are missing from the result. */
    fun smsHeadsByIds(ids: Collection<Long>): List<SmsHead>

    /**
     * Only the bodies of these ids — rows that are gone are missing from the result. Null when the store gave no answer
     * (no cursor, or the permission is off), so that no answer is never taken for rows that are gone.
     */
    fun smsBodies(ids: Collection<Long>): Map<Long, String>?

    /** Inbox MMS (msg_box=1) with an id above [lastId], in ascending id order. */
    fun mmsHeadsAfter(lastId: Long, limit: Int): List<MmsHead>

    /**
     * MMS on the pending list, by id — rows that are gone are missing from the result. Null when the store gave no
     * answer, so that no answer is never taken for rows that are gone (the waiting MMS would leave the list).
     */
    fun mmsHeadsByIds(ids: Collection<Long>): List<MmsHead>?

    /** Inbox MMS dated [fromMs] or later, newest first. */
    fun mmsHeadsSince(fromMs: Long, limit: Int): List<MmsHead>

    /** Sender of a received MMS (addr type 137). Null while it is not written yet. */
    fun mmsSender(id: Long): String?

    /**
     * Only the text parts (text/plain) of an MMS — call it **only after checking the sender**. Null when the store gave
     * no answer, as [smsBodies]: never taken for parts not written yet.
     */
    fun mmsTexts(id: Long): MmsTexts?

    /**
     * The largest SMS id in the store, sent and received rows alike: 0 when the store is empty, null when it could not
     * be asked (no answer, or the permission is off).
     */
    fun maxSmsId(): Long?

    /** The largest MMS id in the store, as [maxSmsId]. */
    fun maxMmsId(): Long?
}

/**
 * Query column names (same strings as Telephony.Sms/Mms); plain values so a test can check header queries have no body.
 */
object StoreColumns {
    const val ID = "_id"
    const val SMS_TYPE = "type"
    const val SMS_ADDRESS = "address"
    const val SMS_DATE = "date"
    const val SMS_BODY = "body"
    const val MMS_BOX = "msg_box"
    const val MMS_TYPE = "m_type"
    const val MMS_DATE = "date"

    /** SMS header — no body column. */
    val SMS_HEAD = arrayOf(ID, SMS_TYPE, SMS_ADDRESS, SMS_DATE)

    /** SMS body — asked only for ids already picked by sender. */
    val SMS_BODY_COLS = arrayOf(ID, SMS_BODY)

    /** MMS header — no subject, no text. */
    val MMS_HEAD = arrayOf(ID, MMS_BOX, MMS_TYPE, MMS_DATE)

    /** MMS sender (addr table) — the address only. */
    val MMS_ADDR = arrayOf("address")

    /** MMS parts (part table) — content type and text only; never file paths or bytes of images etc. */
    val MMS_PART = arrayOf(ID, "ct", "text")

    /** addr type 137 = the sender (From) of a received MMS. */
    const val ADDR_FROM = 137
    const val INSERT_ADDRESS_TOKEN = "insert-address-token"
}
