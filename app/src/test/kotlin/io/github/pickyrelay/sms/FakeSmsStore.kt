package io.github.pickyrelay.sms

/**
 * The phone's message store, for tests. It notes every question it is asked, so a test can tell whose words were
 * opened: the bodies of SMS ([bodyReads]) and the text parts of MMS ([mmsTextReads]).
 *
 * Its answers follow the queries of [AndroidSmsStore]: the head questions see only received SMS (type 1) and inbox MMS
 * (msg_box 1), the largest ids count every row (sent ones too) and are 0 for an empty store, asking by id for no ids
 * asks nothing, and a question for the words that gets no answer answers null.
 */
class FakeSmsStore : SmsStore {
    data class Sms(val id: Long, val address: String?, val body: String, val date: Long, val type: Int = SMS_TYPE_INBOX)

    /** One part of an MMS: [mime] is its content type, [text] the words of a text part. */
    data class Part(val mime: String, val text: String?)

    /**
     * An MMS as the messaging app writes it, in steps: the row comes first, the sender and the parts later, so a test
     * can fill them in between two looks.
     */
    data class Mms(
        val id: Long,
        var sender: String?,
        var parts: List<Part>,
        val dateSec: Long,
        var messageType: Int = FakeSmsStore.RETRIEVED,
        val box: Int = MMS_BOX_INBOX,
    )

    val sms = mutableListOf<Sms>()
    val mms = mutableListOf<Mms>()

    /** Ids of the SMS whose body was asked for, in the order asked. A question left unanswered is not counted. */
    val bodyReads = mutableListOf<Long>()

    /** Ids of the MMS whose text parts were asked for, in the order asked. A question left unanswered is not counted. */
    val mmsTextReads = mutableListOf<Long>()

    /** Ids of the MMS whose sender was asked for. */
    val mmsSenderReads = mutableListOf<Long>()

    /** Questions for the heads of SMS or MMS. */
    var headReads = 0
        private set

    /** Every question, of any kind. */
    var asked = 0
        private set

    /** The store cannot be asked for its largest SMS id, as when the query gets no answer: [maxSmsId] answers null. */
    var smsMaxUnknown = false

    /** The same for the largest MMS id: [maxMmsId] answers null. */
    var mmsMaxUnknown = false

    /**
     * The store gives no answer when asked for SMS bodies, as when the permission is taken away between two questions:
     * [smsBodies] answers null and gives no words.
     */
    var bodiesUnanswered = false

    /** The same for the text parts of MMS: [mmsTexts] answers null. */
    var mmsTextsUnanswered = false

    /** The store gives no answer when asked again for the MMS on the pending list: [mmsHeadsByIds] answers null. */
    var pendingHeadsUnanswered = false

    /** Runs before every question for new SMS heads, so a test can change something in the middle of a look. */
    var beforeSmsHeads: (() -> Unit)? = null

    /**
     * The messaging app downloads the MMS of the notice [noticeId] as AOSP-line apps and Android's MMS service do: the
     * download is written as a new row [asId], from the notice's sender, and the notice is deleted. Some apps keep the
     * notice's time for it ([dateSec] left out), others write the time of the download.
     */
    fun downloadAsNewRow(noticeId: Long, asId: Long, parts: List<Part>, dateSec: Long? = null): Mms {
        val notice = mms.single { it.id == noticeId }
        mms.remove(notice)
        return Mms(asId, notice.sender, parts, dateSec ?: notice.dateSec).also { mms += it }
    }

    override fun smsHeadsAfter(lastId: Long, limit: Int): List<SmsHead> {
        beforeSmsHeads?.invoke()
        headAsked()
        return sms.filter { it.id > lastId && it.type == SMS_TYPE_INBOX }.sortedBy { it.id }.take(limit).map { smsHead(it) }
    }

    override fun smsHeadsSince(fromMs: Long, limit: Int): List<SmsHead> {
        headAsked()
        return sms.filter { it.date >= fromMs && it.type == SMS_TYPE_INBOX }
            .sortedByDescending { it.date }
            .take(limit)
            .map { smsHead(it) }
    }

    override fun smsHeadsByIds(ids: Collection<Long>): List<SmsHead> {
        if (ids.isEmpty()) return emptyList()
        headAsked()
        return sms.filter { it.id in ids && it.type == SMS_TYPE_INBOX }.sortedBy { it.id }.map { smsHead(it) }
    }

    override fun smsBodies(ids: Collection<Long>): Map<Long, String>? {
        if (ids.isEmpty()) return emptyMap()
        asked++
        if (bodiesUnanswered) return null
        bodyReads += ids
        return sms.filter { it.id in ids }.associate { it.id to it.body }
    }

    override fun mmsHeadsAfter(lastId: Long, limit: Int): List<MmsHead> {
        headAsked()
        return mms.filter { it.id > lastId && it.box == MMS_BOX_INBOX }.sortedBy { it.id }.take(limit).map { mmsHead(it) }
    }

    override fun mmsHeadsByIds(ids: Collection<Long>): List<MmsHead>? {
        if (ids.isEmpty()) return emptyList()
        headAsked()
        if (pendingHeadsUnanswered) return null
        return mms.filter { it.id in ids }.sortedBy { it.id }.map { mmsHead(it) }
    }

    override fun mmsHeadsSince(fromMs: Long, limit: Int): List<MmsHead> {
        headAsked()
        return mms.filter { it.dateSec * 1000 >= fromMs && it.box == MMS_BOX_INBOX }
            .sortedByDescending { it.dateSec }
            .take(limit)
            .map { mmsHead(it) }
    }

    override fun mmsSender(id: Long): String? {
        asked++
        mmsSenderReads += id
        return mms.firstOrNull { it.id == id }?.sender
    }

    override fun mmsTexts(id: Long): MmsTexts? {
        asked++
        if (mmsTextsUnanswered) return null
        mmsTextReads += id
        // As in AndroidSmsStore: the layout part (SMIL) is not counted; pictures are counted but never read.
        val parts = mms.firstOrNull { it.id == id }?.parts.orEmpty().filterNot { it.mime == SMIL }
        return MmsTexts(parts.size, parts.filter { it.mime.startsWith("text/plain") }.mapNotNull { it.text }.joinToString("\n"))
    }

    override fun maxSmsId(): Long? {
        asked++
        return if (smsMaxUnknown) null else sms.maxOfOrNull { it.id } ?: 0L
    }

    override fun maxMmsId(): Long? {
        asked++
        return if (mmsMaxUnknown) null else mms.maxOfOrNull { it.id } ?: 0L
    }

    private fun headAsked() {
        asked++
        headReads++
    }

    private fun smsHead(s: Sms) = SmsHead(s.id, s.type, s.address, s.date)

    private fun mmsHead(m: Mms) = MmsHead(m.id, m.box, m.messageType, m.dateSec)

    companion object {
        /** SMS type 2: a text this phone sent. */
        const val SENT = 2

        /** m_type 132: an MMS whose content was downloaded (M-Retrieve.conf). */
        const val RETRIEVED = 132

        /** The layout part that most MMS carry. */
        const val SMIL = "application/smil"
    }
}
