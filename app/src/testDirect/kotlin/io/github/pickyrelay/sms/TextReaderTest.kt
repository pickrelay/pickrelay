package io.github.pickyrelay.sms

import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.sms.FakeSmsStore.Mms
import io.github.pickyrelay.sms.FakeSmsStore.Sms
import io.github.pickyrelay.sms.TextFixtures.DAY
import io.github.pickyrelay.sms.TextFixtures.HOUR
import io.github.pickyrelay.sms.TextFixtures.LAYOUT
import io.github.pickyrelay.sms.TextFixtures.MINUTE
import io.github.pickyrelay.sms.TextFixtures.MOBILE
import io.github.pickyrelay.sms.TextFixtures.MOBILE_WORLD
import io.github.pickyrelay.sms.TextFixtures.NAMED
import io.github.pickyrelay.sms.TextFixtures.NOW
import io.github.pickyrelay.sms.TextFixtures.PHOTO
import io.github.pickyrelay.sms.TextFixtures.SHORT
import io.github.pickyrelay.sms.TextFixtures.SHORT_NEAR
import io.github.pickyrelay.sms.TextFixtures.STRANGER
import io.github.pickyrelay.sms.TextFixtures.STRANGER_2
import io.github.pickyrelay.sms.TextFixtures.all
import io.github.pickyrelay.sms.TextFixtures.off
import io.github.pickyrelay.sms.TextFixtures.picked
import io.github.pickyrelay.sms.TextFixtures.sec
import io.github.pickyrelay.sms.TextFixtures.words
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * One look at the message store opens words only for chosen senders, and only while a server is set. Another sender's
 * text comes back with its sender and time only, for the log, and its words are never asked for, not on a later look
 * either. A text received well before reading started, or well before the newest text the place moved past, is passed
 * over, whatever its id. One MMS gets one line, also when its download replaces its notice.
 */
class TextReaderTest {
    private val store = FakeSmsStore()
    private val reader = TextReader(store)

    /** Reading started at [NOW], at the beginning of this store. */
    private val start = TextPosition(started = true, startedAt = NOW)

    private fun read(settings: Settings, from: TextPosition = start, at: Long = NOW) = reader.readNew(from, settings, at)

    private fun ReadRound.openedWords() = texts.filterIsInstance<NewText.Opened>().map { it.body }

    @Test
    fun smsWordsAreOpenedOnlyForChosenSenders() {
        store.sms += Sms(1, STRANGER, "Private words", NOW - 4_000)
        store.sms += Sms(2, "15880000", "Paid 12.00", NOW - 3_000)
        store.sms += Sms(3, SHORT_NEAR, "Almost the same number", NOW - 2_000)
        store.sms += Sms(4, MOBILE_WORLD, "See you at seven", NOW - 1_000)

        val r = read(picked(SHORT, MOBILE))

        assertEquals(listOf(2L, 4L), store.bodyReads)
        assertEquals(
            listOf(
                NewText.NotChosen(1, mms = false, sender = STRANGER, receivedAt = NOW - 4_000),
                NewText.Opened(2, mms = false, sender = "15880000", body = "Paid 12.00", receivedAt = NOW - 3_000),
                NewText.NotChosen(3, mms = false, sender = SHORT_NEAR, receivedAt = NOW - 2_000),
                NewText.Opened(4, mms = false, sender = MOBILE_WORLD, body = "See you at seven", receivedAt = NOW - 1_000),
            ),
            r.texts,
        )
        assertEquals(4L, r.position.lastSmsId)
        assertTrue(r.position.started)
        assertTrue(r.sawChosen)
        assertFalse(r.more)
    }

    @Test
    fun noWordsAreAskedForWhenNoSenderIsChosen() {
        store.sms += Sms(5, STRANGER, "Hello", NOW)

        val r = read(picked(SHORT), start.copy(lastSmsId = 4))

        assertTrue(store.bodyReads.isEmpty())
        assertFalse("only rows of chosen senders count (SyncWait)", r.sawChosen)
        assertEquals("the place moves past other senders' texts too", 5L, r.position.lastSmsId)
        assertEquals(listOf(NewText.NotChosen(5, mms = false, sender = STRANGER, receivedAt = NOW)), r.texts)
    }

    @Test
    fun allOpensEveryoneButTheSkipped() {
        store.sms += Sms(1, STRANGER, "Private words", NOW - 3_000)
        store.sms += Sms(2, NAMED, "From a sender with a name", NOW - 2_000)
        store.sms += Sms(3, null, "From no written sender", NOW - 1_000)
        store.sms += Sms(4, " ", "From a blank sender", NOW)

        val r = read(all(STRANGER))

        assertEquals(listOf(2L, 3L, 4L), store.bodyReads)
        assertEquals(listOf(1L), r.texts.filterIsInstance<NewText.NotChosen>().map { it.id })
        assertEquals("a blank sender is no sender", listOf(NAMED, null, null), r.texts.filterIsInstance<NewText.Opened>().map { it.sender })
    }

    @Test
    fun whenPickingATextWithoutASenderIsOnlyListed() {
        store.sms += Sms(1, null, "No sender written", NOW)

        val r = read(picked(SHORT))

        assertTrue(store.bodyReads.isEmpty())
        assertEquals(listOf(NewText.NotChosen(1, mms = false, sender = null, receivedAt = NOW)), r.texts)
    }

    @Test
    fun textsOffOpenNothing() {
        store.sms += Sms(1, SHORT, "Words", NOW)
        store.mms += Mms(2, SHORT, listOf(words("More words")), sec(NOW))

        val r = read(off())

        assertTrue(store.bodyReads.isEmpty())
        assertTrue(store.mmsTextReads.isEmpty())
        assertFalse(r.sawChosen)
        assertTrue(r.texts.none { it is NewText.Opened })
    }

    @Test
    fun anotherSendersMmsWordsAreNeverOpened() {
        store.mms += Mms(10, STRANGER, listOf(LAYOUT, words("A private MMS"), PHOTO), sec(NOW))
        store.mms += Mms(11, SHORT, listOf(words("Paid 12.00")), sec(NOW))
        store.mms += Mms(12, STRANGER_2, emptyList(), sec(NOW), messageType = MMS_TYPE_NOTIFICATION_IND)

        val r = read(picked(SHORT))

        assertEquals(listOf(11L), store.mmsTextReads)
        assertEquals(listOf("Paid 12.00"), r.openedWords())
        assertEquals("listed as soon as the sender is known", listOf(10L), r.texts.filterIsInstance<NewText.NotChosen>().map { it.id })
        assertEquals("a notice waits for its download, unlisted", listOf(12L), r.position.pendingMms.map { it.id })
        assertFalse("nothing of it is sent, so the look does not wait for it", r.waitingFresh)

        val next = read(picked(SHORT), r.position, NOW + 1_000)

        assertEquals("nor are they opened on the next look", listOf(11L), store.mmsTextReads)
        assertTrue(next.texts.isEmpty())
    }

    @Test
    fun anotherSendersNoticeIsListedOnceWhenItsDownloadReplacesIt() {
        store.mms += Mms(12, STRANGER, emptyList(), sec(NOW), messageType = MMS_TYPE_NOTIFICATION_IND)

        val first = read(picked(SHORT))

        assertTrue("not listed yet", first.texts.isEmpty())
        assertEquals(listOf(12L), first.position.pendingMms.map { it.id })
        assertFalse("nothing of it is sent: not counted as a chosen text seen", first.sawChosen)
        assertFalse(first.waitingFresh)

        // The messaging app writes the download as a new row and deletes the notice.
        store.downloadAsNewRow(12, asId = 13, parts = listOf(words("A private MMS"), PHOTO))
        val second = read(picked(SHORT), first.position, NOW + 3_000)

        assertEquals(
            "the download is listed, and the notice leaves without a line",
            listOf(NewText.NotChosen(13, mms = true, sender = STRANGER, receivedAt = NOW)),
            second.texts,
        )
        assertTrue(second.position.pendingMms.isEmpty())
        assertTrue("its words were never opened", store.mmsTextReads.isEmpty())
    }

    @Test
    fun anotherSendersNoticeDownloadedInItsOwnRowIsListedOnce() {
        val m = Mms(12, STRANGER, emptyList(), sec(NOW), messageType = MMS_TYPE_NOTIFICATION_IND)
        store.mms += m
        val first = read(picked(SHORT))
        assertTrue(first.texts.isEmpty())

        m.messageType = FakeSmsStore.RETRIEVED
        m.parts = listOf(words("A private MMS"))
        val second = read(picked(SHORT), first.position, NOW + 3_000)

        assertEquals(listOf(NewText.NotChosen(12, mms = true, sender = STRANGER, receivedAt = NOW)), second.texts)
        assertTrue(second.position.pendingMms.isEmpty())
        assertTrue(store.mmsTextReads.isEmpty())
    }

    @Test
    fun aNoticeNeverDownloadedIsListedWhenItLeavesTheList() {
        store.mms += Mms(12, STRANGER, emptyList(), sec(NOW), messageType = MMS_TYPE_NOTIFICATION_IND)
        val first = read(picked(SHORT))

        val almostADay = read(picked(SHORT), first.position, NOW + MmsPendingRules.MAX_AGE_MS - 1)
        assertTrue(almostADay.texts.isEmpty())
        assertEquals(listOf(12L), almostADay.position.pendingMms.map { it.id })

        val aDay = read(picked(SHORT), almostADay.position, NOW + MmsPendingRules.MAX_AGE_MS)

        assertEquals(listOf(NewText.NotChosen(12, mms = true, sender = STRANGER, receivedAt = NOW)), aDay.texts)
        assertTrue(aDay.position.pendingMms.isEmpty())
        assertTrue(store.mmsTextReads.isEmpty())
    }

    @Test
    fun aNoticeOnlyToBeListedLeavesAFullListFirst() {
        for (id in 1L..MmsPendingRules.MAX_COUNT) store.mms += Mms(id, null, listOf(words("MMS $id")), sec(NOW))
        val first = read(picked(SHORT))

        val notice = MmsPendingRules.MAX_COUNT + 1L
        store.mms += Mms(notice, STRANGER, emptyList(), sec(NOW), messageType = MMS_TYPE_NOTIFICATION_IND)
        val second = read(picked(SHORT), first.position, NOW + 1_000)

        assertEquals(
            "it gets its line as it leaves",
            listOf(NewText.NotChosen(notice, mms = true, sender = STRANGER, receivedAt = NOW)),
            second.texts,
        )
        assertEquals("the ones whose sender may still be chosen stay", (1L..MmsPendingRules.MAX_COUNT).toList(), second.position.pendingMms.map { it.id })
    }

    @Test
    fun anMmsWaitsForItsSenderBeforeItsWordsAreOpened() {
        val m = Mms(20, null, listOf(words("Paid 12.00")), sec(NOW))
        store.mms += m

        val first = read(picked(SHORT))

        assertTrue(store.mmsTextReads.isEmpty())
        assertEquals(listOf(PendingMms(20, firstSeenAt = NOW, receivedAt = NOW)), first.position.pendingMms)
        assertTrue(first.waitingFresh)
        assertFalse("a sender not written yet is not counted as chosen", first.sawChosen)
        assertTrue(first.texts.isEmpty())

        m.sender = SHORT
        val second = read(picked(SHORT), first.position, NOW + 3_000)

        assertEquals(listOf(20L), store.mmsTextReads)
        assertEquals(listOf(NewText.Opened(20, mms = true, sender = SHORT, body = "Paid 12.00", receivedAt = NOW)), second.texts)
        assertTrue(second.position.pendingMms.isEmpty())
    }

    @Test
    fun aWaitingMmsFromAnotherSenderIsListedWithoutOpening() {
        val m = Mms(21, null, listOf(words("A private MMS")), sec(NOW))
        store.mms += m
        val first = read(picked(SHORT))

        m.sender = STRANGER
        val second = read(picked(SHORT), first.position, NOW + 3_000)

        assertTrue(store.mmsTextReads.isEmpty())
        assertTrue(second.position.pendingMms.isEmpty())
        assertEquals(listOf(NewText.NotChosen(21, mms = true, sender = STRANGER, receivedAt = NOW)), second.texts)
    }

    @Test
    fun aChosenMmsNoticeWaitsForItsContent() {
        val m = Mms(30, SHORT, emptyList(), sec(NOW), messageType = MMS_TYPE_NOTIFICATION_IND)
        store.mms += m

        val first = read(picked(SHORT))

        assertTrue(store.mmsTextReads.isEmpty())
        assertEquals(listOf(30L), first.position.pendingMms.map { it.id })
        assertTrue("waiting for a chosen sender's MMS counts as seeing it", first.sawChosen)
        assertTrue(first.texts.isEmpty())

        // The messaging app downloads the content.
        m.messageType = FakeSmsStore.RETRIEVED
        m.parts = listOf(LAYOUT, words("Paid 12.00"))
        val second = read(picked(SHORT), first.position, NOW + 3_000)

        assertEquals(listOf(30L), store.mmsTextReads)
        assertEquals(listOf("Paid 12.00"), second.openedWords())
        assertTrue(second.position.pendingMms.isEmpty())
    }

    @Test
    fun aChosenMmsWithoutItsPartsYetWaits() {
        val m = Mms(31, SHORT, listOf(LAYOUT), sec(NOW))
        store.mms += m

        val first = read(picked(SHORT))

        assertEquals(listOf(31L), first.position.pendingMms.map { it.id })
        assertTrue(first.sawChosen)
        assertTrue(first.texts.isEmpty())

        m.parts = listOf(LAYOUT, words("Paid 12.00"), PHOTO)
        val second = read(picked(SHORT), first.position, NOW + 3_000)

        assertEquals(listOf("Paid 12.00"), second.openedWords())
        assertTrue(second.position.pendingMms.isEmpty())
    }

    /**
     * A wake-up for a text that may be from a chosen sender looks again a few times while it sees none of theirs
     * ([SyncWait]). A chosen sender's MMS that waits since an earlier look is not that text: a notice may wait days for
     * its download, and every such wake-up meanwhile would stop looking at once.
     */
    @Test
    fun aChosenMmsThatWaitsSinceAnEarlierLookIsNotCountedAsSeenAgain() {
        store.mms += Mms(30, SHORT, emptyList(), sec(NOW), messageType = MMS_TYPE_NOTIFICATION_IND)
        val m = Mms(31, SHORT, listOf(LAYOUT), sec(NOW))
        store.mms += m
        val first = read(picked(SHORT))
        assertTrue("new rows of a chosen sender count, also while they are being written", first.sawChosen)

        val later = read(picked(SHORT), first.position, NOW + HOUR)

        assertEquals("both still wait", listOf(30L, 31L), later.position.pendingMms.map { it.id })
        assertFalse(later.sawChosen)

        m.parts = listOf(LAYOUT, words("Paid 12.00"))
        val written = read(picked(SHORT), later.position, NOW + 2 * HOUR)

        assertEquals(listOf("Paid 12.00"), written.openedWords())
        assertTrue("one that waited and is ready now counts", written.sawChosen)
        assertEquals("the notice still waits", listOf(30L), written.position.pendingMms.map { it.id })
    }

    @Test
    fun aWaitingMmsHoldsTheLookForAMinuteAndIsListedWithoutASenderAfterADay() {
        store.mms += Mms(40, null, listOf(words("Words nobody may open")), sec(NOW))

        val first = read(picked(SHORT))
        assertTrue(first.waitingFresh)
        assertTrue(first.texts.isEmpty())

        val minuteLater = read(picked(SHORT), first.position, NOW + MmsPendingRules.FRESH_MS)
        assertFalse("after a minute the look no longer waits for it", minuteLater.waitingFresh)
        assertEquals("but every look still checks it", listOf(40L), minuteLater.position.pendingMms.map { it.id })
        assertTrue(minuteLater.texts.isEmpty())

        val dayLater = read(picked(SHORT), minuteLater.position, NOW + MmsPendingRules.MAX_AGE_MS)
        assertTrue(dayLater.position.pendingMms.isEmpty())
        assertEquals(
            "when picking, a text without a sender is not chosen: it is listed, not dropped",
            listOf(NewText.NotChosen(40, mms = true, sender = null, receivedAt = NOW)),
            dayLater.texts,
        )
        assertTrue(store.mmsTextReads.isEmpty())
    }

    @Test
    fun inAllAnMmsThatNeverGetsASenderIsHandedOnWithoutOneAfterADay() {
        store.mms += Mms(42, null, listOf(LAYOUT, words("Paid 12.00")), sec(NOW))

        val first = read(all())

        assertTrue(first.texts.isEmpty())
        assertTrue("its words stay closed while its sender may still come", store.mmsTextReads.isEmpty())

        val dayLaterNoServer = read(all(server = null), first.position, NOW + MmsPendingRules.MAX_AGE_MS)

        assertEquals(listOf(NewText.NoServer(42, mms = true, sender = null, receivedAt = NOW)), dayLaterNoServer.texts)
        assertTrue("with no server its words are not opened", store.mmsTextReads.isEmpty())

        val dayLater = read(all(), first.position, NOW + MmsPendingRules.MAX_AGE_MS)

        assertEquals(listOf(NewText.Opened(42, mms = true, sender = null, body = "Paid 12.00", receivedAt = NOW)), dayLater.texts)
        assertEquals(listOf(42L), store.mmsTextReads)
        assertTrue(dayLater.position.pendingMms.isEmpty())
    }

    @Test
    fun anMmsPushedOffAFullListIsListedWithoutASender() {
        for (id in 1L..MmsPendingRules.MAX_COUNT) store.mms += Mms(id, null, listOf(words("MMS $id")), sec(NOW))
        val first = read(picked(SHORT))
        assertEquals(MmsPendingRules.MAX_COUNT, first.position.pendingMms.size)
        assertTrue(first.texts.isEmpty())

        // One more comes while the list is full: the one with the lowest id leaves it, listed rather than dropped.
        store.mms += Mms(MmsPendingRules.MAX_COUNT + 1L, null, listOf(words("One more")), sec(NOW))
        val second = read(picked(SHORT), first.position, NOW + 1_000)

        assertEquals(MmsPendingRules.MAX_COUNT, second.position.pendingMms.size)
        assertEquals(listOf(NewText.NotChosen(1, mms = true, sender = null, receivedAt = NOW)), second.texts)
        assertTrue(store.mmsTextReads.isEmpty())
    }

    @Test
    fun withoutAServerAChosenSendersWordsStayClosed() {
        store.sms += Sms(1, SHORT, "Words", NOW - 3_000)
        store.sms += Sms(2, STRANGER, "Private words", NOW - 2_000)
        store.mms += Mms(3, SHORT, emptyList(), sec(NOW - 1_000), messageType = MMS_TYPE_NOTIFICATION_IND)
        store.mms += Mms(4, SHORT, listOf(LAYOUT, words("More words")), sec(NOW))

        val r = read(picked(SHORT, server = null))

        assertTrue(store.bodyReads.isEmpty())
        assertTrue(store.mmsTextReads.isEmpty())
        assertEquals(
            listOf(
                NewText.NoServer(1, mms = false, sender = SHORT, receivedAt = NOW - 3_000),
                NewText.NotChosen(2, mms = false, sender = STRANGER, receivedAt = NOW - 2_000),
                NewText.NoServer(4, mms = true, sender = SHORT, receivedAt = NOW),
            ),
            r.texts,
        )
        assertEquals(
            "an MMS notice does not wait for content whose words are not needed, only for its download, unlisted",
            listOf(3L),
            r.position.pendingMms.map { it.id },
        )
        assertFalse(r.waitingFresh)
        assertTrue(r.sawChosen)
    }

    @Test
    fun aChosenMmsNoticeWaitsUnlistedOnceThereIsNoServer() {
        store.mms += Mms(32, SHORT, emptyList(), sec(NOW), messageType = MMS_TYPE_NOTIFICATION_IND)
        val first = read(picked(SHORT))
        assertEquals(listOf(32L), first.position.pendingMms.map { it.id })

        val second = read(picked(SHORT, server = null), first.position, NOW + 3_000)

        assertTrue("its content is not needed now, but its download is listed, not the notice", second.texts.isEmpty())
        assertEquals(listOf(32L), second.position.pendingMms.map { it.id })
        assertFalse("nothing of it is sent: not counted as a chosen text seen", second.sawChosen)
        assertFalse(second.waitingFresh)

        // The messaging app writes the download as a new row and deletes the notice.
        store.downloadAsNewRow(32, asId = 33, parts = listOf(LAYOUT, words("Paid 12.00")))
        val third = read(picked(SHORT, server = null), second.position, NOW + 6_000)

        assertEquals(listOf(NewText.NoServer(33, mms = true, sender = SHORT, receivedAt = NOW)), third.texts)
        assertTrue(third.position.pendingMms.isEmpty())
        assertTrue(store.mmsTextReads.isEmpty())
    }

    @Test
    fun withoutAServerAChosenNoticeNeverDownloadedIsListedWhenItLeavesTheList() {
        store.mms += Mms(32, SHORT, emptyList(), sec(NOW), messageType = MMS_TYPE_NOTIFICATION_IND)
        val first = read(picked(SHORT, server = null))
        assertTrue(first.texts.isEmpty())

        val aDay = read(picked(SHORT, server = null), first.position, NOW + MmsPendingRules.MAX_AGE_MS)

        assertEquals(listOf(NewText.NoServer(32, mms = true, sender = SHORT, receivedAt = NOW)), aDay.texts)
        assertTrue(aDay.position.pendingMms.isEmpty())
        assertTrue(store.mmsTextReads.isEmpty())
    }

    @Test
    fun aDeletedWaitingMmsLeavesTheList() {
        store.mms += Mms(41, null, emptyList(), sec(NOW))
        val first = read(picked(SHORT))

        store.mms.clear()
        val second = read(picked(SHORT), first.position, NOW + 3_000)

        assertTrue(second.position.pendingMms.isEmpty())
        assertTrue(second.texts.isEmpty())
    }

    @Test
    fun textsComeOldestFirst() {
        store.sms += Sms(1, SHORT, "Third", NOW - 1_000)
        store.sms += Sms(2, STRANGER, "Not opened", NOW)
        store.sms += Sms(3, SHORT, "First", NOW - 5_000)
        store.mms += Mms(1, SHORT, listOf(words("Second")), sec(NOW - 3_000))

        val r = read(picked(SHORT))

        assertEquals(listOf(NOW - 5_000, NOW - 3_000, NOW - 1_000, NOW), r.texts.map { it.receivedAt })
        assertEquals(listOf("First", "Second", "Third"), r.openedWords())
        assertTrue(r.texts.last() is NewText.NotChosen)
    }

    @Test
    fun aLookReadsAtMostTheSmsLimitAndSaysThereIsMore() {
        val count = TextReader.SMS_LIMIT + 1
        for (id in 1..count) store.sms += Sms(id.toLong(), SHORT, "Text $id", NOW)

        val first = read(picked(SHORT))

        assertTrue(first.more)
        assertEquals(TextReader.SMS_LIMIT, first.texts.size)
        assertEquals(TextReader.SMS_LIMIT.toLong(), first.position.lastSmsId)
        assertEquals((1L..TextReader.SMS_LIMIT).toList(), store.bodyReads)

        val second = read(picked(SHORT), first.position)

        assertFalse(second.more)
        assertEquals(listOf("Text $count"), second.openedWords())
    }

    @Test
    fun aLookReadsAtMostTheMmsLimitAndSaysThereIsMore() {
        val count = TextReader.MMS_LIMIT + 1
        for (id in 1..count) store.mms += Mms(id.toLong(), STRANGER, listOf(words("MMS $id")), sec(NOW))

        val first = read(picked(SHORT))

        assertTrue(first.more)
        assertEquals(TextReader.MMS_LIMIT, first.texts.size)
        assertEquals(TextReader.MMS_LIMIT.toLong(), first.position.lastMmsId)

        val second = read(picked(SHORT), first.position)

        assertFalse(second.more)
        assertEquals(listOf(count.toLong()), second.texts.map { it.id })
        assertTrue("another sender's MMS is never opened", store.mmsTextReads.isEmpty())
    }

    @Test
    fun afterTheNewestTextsWereDeletedTheirIdsAreReadAgain() {
        for (id in 1L..8L) store.sms += Sms(id, SHORT, "Old $id", NOW - 60_000)
        for (id in 1L..4L) store.mms += Mms(id, SHORT, listOf(words("Old MMS $id")), sec(NOW - 60_000))
        // The place is after SMS 10 and MMS 6, which the person has deleted since.
        val gone = read(picked(SHORT), start.copy(lastSmsId = 10, lastMmsId = 6))

        assertTrue(gone.texts.isEmpty())
        assertEquals("the place follows the store down", 8L, gone.position.lastSmsId)
        assertEquals(4L, gone.position.lastMmsId)

        // The store may give the next texts the ids of the deleted ones.
        store.sms += Sms(9, SHORT, "New words", NOW)
        store.mms += Mms(5, SHORT, listOf(words("New MMS")), sec(NOW))
        val r = read(picked(SHORT), gone.position)

        assertEquals(listOf("New words", "New MMS"), r.openedWords())
        assertEquals("the older texts are not opened again", listOf(9L), store.bodyReads)
        assertEquals(listOf(5L), store.mmsTextReads)
    }

    @Test
    fun anUnknownLargestIdKeepsThePlace() {
        for (id in 1L..7L) store.sms += Sms(id, SHORT, "Text $id", NOW)
        for (id in 1L..3L) store.mms += Mms(id, SHORT, listOf(words("MMS $id")), sec(NOW))
        store.smsMaxUnknown = true
        store.mmsMaxUnknown = true

        val r = read(picked(SHORT), start.copy(lastSmsId = 5, lastMmsId = 2))

        assertEquals("the texts before the place are not opened again", listOf(6L, 7L), store.bodyReads)
        assertEquals(listOf(3L), store.mmsTextReads)
        assertEquals(7L, r.position.lastSmsId)
        assertEquals(3L, r.position.lastMmsId)

        // A place above every text stays: while the store cannot be asked, nothing tells that those texts were deleted.
        val high = read(picked(SHORT), start.copy(lastSmsId = 10, lastMmsId = 6))

        assertTrue(high.texts.isEmpty())
        assertEquals(10L, high.position.lastSmsId)
        assertEquals(6L, high.position.lastMmsId)
    }

    @Test
    fun anEmptyStoreStartsReadingAgainFromTheFirstNewText() {
        // The place is after SMS 10 and MMS 6, and the person has deleted every text since.
        val empty = read(picked(SHORT), start.copy(lastSmsId = 10, lastMmsId = 6))

        assertTrue(empty.texts.isEmpty())
        assertEquals(0L, empty.position.lastSmsId)
        assertEquals(0L, empty.position.lastMmsId)

        // The store starts its ids again at 1.
        store.sms += Sms(1, SHORT, "First after the deletion", NOW - 1_000)
        store.mms += Mms(1, SHORT, listOf(words("First MMS after the deletion")), sec(NOW))
        val r = read(picked(SHORT), empty.position)

        assertEquals(listOf("First after the deletion", "First MMS after the deletion"), r.openedWords())
    }

    @Test
    fun aTextFromBeforeReadingStartedIsPassedOverUnopened() {
        // A backup restored into the store puts last month's texts above the place, under new ids.
        store.sms += Sms(1, SHORT, "Paid 12.00 last month", NOW - 30 * DAY)
        store.sms += Sms(2, STRANGER, "Private words from last month", NOW - 30 * DAY)
        store.sms += Sms(3, SHORT, "Paid 34.00", NOW - 1_000)
        store.mms += Mms(1, SHORT, listOf(words("An MMS from last month")), sec(NOW - 30 * DAY))
        store.mms += Mms(2, SHORT, listOf(words("A new MMS")), sec(NOW))

        val r = read(picked(SHORT), at = NOW + 1_000)

        assertEquals("the old texts are not listed either", listOf(3L, 2L), r.texts.map { it.id })
        assertEquals(listOf("Paid 34.00", "A new MMS"), r.openedWords())
        assertEquals("their words are never asked for", listOf(3L), store.bodyReads)
        assertEquals(listOf(2L), store.mmsTextReads)
        assertEquals("nor is an old MMS's sender", listOf(2L), store.mmsSenderReads)
        assertEquals(3, r.old)
        assertEquals("the place moves past them", 3L, r.position.lastSmsId)
        assertEquals(2L, r.position.lastMmsId)
        assertTrue(r.position.pendingMms.isEmpty())
    }

    @Test
    fun oldTextsOfAChosenSenderAreNotCountedAsSeen() {
        store.sms += Sms(1, SHORT, "Paid 12.00 last month", NOW - 30 * DAY)
        store.mms += Mms(1, SHORT, listOf(words("An MMS from last month")), sec(NOW - 30 * DAY))

        val r = read(picked(SHORT))

        assertTrue(r.texts.isEmpty())
        assertFalse("a look that waits for a chosen sender's new text goes on waiting", r.sawChosen)
        assertFalse(r.waitingFresh)
        assertEquals(2, r.old)
    }

    @Test
    fun anHourOfSlackIsLeftBeforeTheStart() {
        store.sms += Sms(1, SHORT, "Just over the hour", NOW - HOUR - 1)
        store.sms += Sms(2, SHORT, "Just within the hour", NOW - HOUR)
        store.mms += Mms(1, SHORT, listOf(words("An MMS just over the hour")), sec(NOW - HOUR) - 1)
        store.mms += Mms(2, SHORT, listOf(words("An MMS just within the hour")), sec(NOW - HOUR))

        val r = read(picked(SHORT), at = NOW + 1_000)

        assertEquals(listOf("Just within the hour", "An MMS just within the hour"), r.openedWords())
        assertEquals(listOf(2L), store.bodyReads)
        assertEquals(listOf(2L), store.mmsTextReads)
        assertEquals(2, r.old)
    }

    @Test
    fun aClockSetBackTakesTheGuardsDownWithTheNextText() {
        // The phone's clock was set back by a day after the place moved past a text of NOW: the texts that come now have
        // times from before.
        val from = start.copy(newestAt = NOW)
        store.sms += Sms(1, SHORT, "Came after the clock was set back", NOW - DAY - 1_000)
        store.sms += Sms(2, SHORT, "And another", NOW - DAY - 500)
        // A text from long before, back from a backup at the same time: it did not come under this clock.
        store.sms += Sms(3, SHORT, "Paid 12.00 last month", NOW - 30 * DAY)

        val r = read(picked(SHORT), from, NOW - DAY)

        assertEquals(listOf("Came after the clock was set back", "And another"), r.openedWords())
        assertEquals("the start goes down to the earliest text that came under the clock", NOW - DAY - 1_000, r.position.startedAt)
        assertEquals("the newest time goes down too, then up to the newest text read", NOW - DAY - 500, r.position.newestAt)
        assertEquals(1, r.old)

        val later = read(picked(SHORT), r.position, NOW + DAY)

        assertEquals("and never back up", NOW - DAY - 1_000, later.position.startedAt)
    }

    /**
     * A phone may start with its clock far back, before it has the network's time. Only a new text that came under such
     * a clock takes the guards down: a look without one changes nothing, nor does a text dated ahead of that clock.
     */
    @Test
    fun anEarlyClockAloneTakesNothingDown() {
        val from = start.copy(newestAt = NOW + HOUR)

        val nothingNew = read(picked(SHORT), from, NOW - 365 * DAY)

        assertEquals(from, nothingNew.position)

        // A text back from a backup shows up under that clock: its time is ahead of the clock, so it did not come under it.
        store.sms += Sms(1, SHORT, "Back from a backup", NOW - 2 * HOUR)
        val restored = read(picked(SHORT), from, NOW - 365 * DAY)

        assertTrue(restored.texts.isEmpty())
        assertTrue(store.bodyReads.isEmpty())
        assertEquals(1, restored.old)
        assertEquals(from.copy(lastSmsId = 1), restored.position)
    }

    @Test
    fun thePlaceNotesTheNewestTimeReadButNeverAheadOfTheClock() {
        store.sms += Sms(1, STRANGER, "Private words", NOW - 2_000)
        store.mms += Mms(1, STRANGER, listOf(words("A private MMS")), sec(NOW - 1_000))

        val r = read(picked(SHORT))

        assertEquals(NOW - 1_000, r.position.newestAt)

        // A text dated ahead of the look's clock.
        store.sms += Sms(2, STRANGER, "From ahead", NOW + DAY)
        val ahead = read(picked(SHORT), r.position, NOW + 1_000)

        assertEquals(NOW + 1_000, ahead.position.newestAt)

        // An older text never takes it back down.
        store.sms += Sms(3, STRANGER, "Written late", NOW - HOUR / 2)
        val older = read(picked(SHORT), ahead.position, NOW + 2_000)

        assertEquals(listOf(3L), older.texts.map { it.id })
        assertEquals(NOW + 1_000, older.position.newestAt)
    }

    /**
     * Texts read before can come back above the place under new ids, after reading started: a backup restored, say. A
     * new row received more than an hour before the newest text the place already moved past is passed over.
     */
    @Test
    fun aTextWellBeforeTheNewestReadIsPassedOverUnopened() {
        val from = start.copy(newestAt = NOW + 3 * HOUR, lastSmsId = 5, lastMmsId = 5)
        store.sms += Sms(6, SHORT, "Back from a backup", NOW + HOUR)
        store.sms += Sms(7, SHORT, "Just within the hour", NOW + 2 * HOUR)
        store.mms += Mms(6, SHORT, listOf(words("An MMS back from a backup")), sec(NOW + HOUR))
        store.mms += Mms(7, SHORT, listOf(words("An MMS just within the hour")), sec(NOW + 2 * HOUR))

        val r = read(picked(SHORT), from, NOW + 4 * HOUR)

        assertEquals(listOf("Just within the hour", "An MMS just within the hour"), r.openedWords())
        assertEquals(listOf(7L), store.bodyReads)
        assertEquals(listOf(7L), store.mmsTextReads)
        assertEquals("nor is the old MMS's sender read", listOf(7L), store.mmsSenderReads)
        assertEquals(2, r.old)
        assertEquals("the place moves past them", 7L, r.position.lastSmsId)
        assertEquals(7L, r.position.lastMmsId)
        assertEquals(NOW + 3 * HOUR, r.position.newestAt)
    }

    @Test
    fun anMmsOnThePendingListIsNotHeldBackByTheNewestTime() {
        // It waits for its sender since it came; the texts read since moved the newest time on.
        store.mms += Mms(5, SHORT, listOf(words("Paid 12.00")), sec(NOW + HOUR))
        val from = start.copy(newestAt = NOW + 5 * HOUR, lastMmsId = 5, pendingMms = listOf(PendingMms(5, firstSeenAt = NOW + HOUR)))

        val r = read(picked(SHORT), from, NOW + 5 * HOUR)

        assertEquals(listOf(NewText.Opened(5, mms = true, sender = SHORT, body = "Paid 12.00", receivedAt = NOW + HOUR)), r.texts)
        assertEquals(0, r.old)
    }

    @Test
    fun theDownloadOfAWaitingMmsIsReadHoursLater() {
        store.mms += Mms(5, SHORT, emptyList(), sec(NOW + HOUR), messageType = MMS_TYPE_NOTIFICATION_IND)
        val first = read(picked(SHORT), start, NOW + HOUR)
        assertEquals(listOf(PendingMms(5, firstSeenAt = NOW + HOUR, receivedAt = NOW + HOUR)), first.position.pendingMms)

        // The texts read since move the newest time on.
        store.sms += Sms(1, STRANGER, "Private words", NOW + 5 * HOUR)
        val second = read(picked(SHORT), first.position, NOW + 5 * HOUR)
        assertEquals(NOW + 5 * HOUR, second.position.newestAt)

        // The download comes as a new row and keeps the notice's time, as some messaging apps write it.
        store.downloadAsNewRow(5, asId = 6, parts = listOf(LAYOUT, words("Paid 12.00")))
        val third = read(picked(SHORT), second.position, NOW + 6 * HOUR)

        assertEquals(listOf(NewText.Opened(6, mms = true, sender = SHORT, body = "Paid 12.00", receivedAt = NOW + HOUR)), third.texts)
        assertTrue(third.position.pendingMms.isEmpty())
        assertEquals(0, third.old)
    }

    /**
     * Only a new MMS row from about the time of one waiting may be its download: here the time it was first seen, as no
     * time it was received is noted. Any other, a backup restored while a notice waits, say, is held to the newest time
     * as always.
     */
    @Test
    fun whileAnMmsWaitsARestoredMmsIsStillPassedOver() {
        // A notice waits for its download since NOW + HOUR; the texts read since moved the newest time on.
        store.mms += Mms(5, STRANGER, emptyList(), sec(NOW + HOUR), messageType = MMS_TYPE_NOTIFICATION_IND)
        val from = start.copy(newestAt = NOW + 5 * HOUR, lastMmsId = 5, pendingMms = listOf(PendingMms(5, firstSeenAt = NOW + HOUR)))
        // A backup brings back an MMS of a chosen sender, read before, from hours after the notice came.
        store.mms += Mms(6, SHORT, listOf(words("Paid 12.00")), sec(NOW + 3 * HOUR))

        val r = read(picked(SHORT), from, NOW + 6 * HOUR)

        assertTrue("it is not sent again", r.texts.isEmpty())
        assertTrue(store.mmsTextReads.isEmpty())
        assertEquals("only the waiting notice's sender is read", listOf(5L), store.mmsSenderReads)
        assertEquals(1, r.old)
        assertEquals("the notice still waits", listOf(5L), r.position.pendingMms.map { it.id })
    }

    /**
     * Once the time a waiting notice was received is known, only a new MMS row from about that time may be its
     * download: a restored MMS from about the first sight of the notice is held to the newest time as always.
     */
    @Test
    fun whileANoticeWaitsARestoredMmsFromAboutItsFirstSightIsStillPassedOver() {
        // A notice received at NOW + HOUR, first seen at NOW + 3 * HOUR; the texts read since moved the newest time on.
        store.mms += Mms(5, SHORT, emptyList(), sec(NOW + HOUR), messageType = MMS_TYPE_NOTIFICATION_IND)
        val notice = PendingMms(5, firstSeenAt = NOW + 3 * HOUR, receivedAt = NOW + HOUR)
        val from = start.copy(newestAt = NOW + 5 * HOUR, lastMmsId = 5, pendingMms = listOf(notice))
        // A backup brings back an MMS of a chosen sender, read before, from about the time the notice was first seen.
        store.mms += Mms(6, SHORT, listOf(words("Paid 12.00")), sec(NOW + 3 * HOUR))

        val r = read(picked(SHORT), from, NOW + 6 * HOUR)

        assertTrue("it is not sent again", r.texts.isEmpty())
        assertTrue(store.mmsTextReads.isEmpty())
        assertEquals(1, r.old)
        assertEquals("the notice still waits, with both its times", listOf(notice), r.position.pendingMms)
    }

    /**
     * A phone that is roaming or has its mobile data off may download an MMS only days after its notice came. A chosen
     * sender's notice waits for it longer than a day, and its download is read when it comes, also as a new row that
     * keeps the notice's time while the texts read since moved the newest time far past it.
     */
    @Test
    fun aChosenNoticeDownloadedDaysLaterAsANewRowIsRead() {
        store.mms += Mms(30, SHORT, emptyList(), sec(NOW), messageType = MMS_TYPE_NOTIFICATION_IND)
        val first = read(picked(SHORT))
        assertEquals(listOf(PendingMms(30, firstSeenAt = NOW, receivedAt = NOW)), first.position.pendingMms)

        // Other texts are read meanwhile.
        store.sms += Sms(1, STRANGER, "Private words", NOW + DAY)
        val aDay = read(picked(SHORT), first.position, NOW + MmsPendingRules.MAX_AGE_MS)
        store.sms += Sms(2, STRANGER, "More private words", NOW + 2 * DAY)
        val twoDays = read(picked(SHORT), aDay.position, NOW + 2 * DAY)
        assertEquals("it still waits for its download", listOf(30L), twoDays.position.pendingMms.map { it.id })
        assertEquals(NOW + 2 * DAY, twoDays.position.newestAt)

        // The download comes as a new row and keeps the notice's time.
        store.downloadAsNewRow(30, asId = 31, parts = listOf(LAYOUT, words("Paid 12.00")))
        val downloaded = read(picked(SHORT), twoDays.position, NOW + 2 * DAY + HOUR)

        assertEquals(listOf(NewText.Opened(31, mms = true, sender = SHORT, body = "Paid 12.00", receivedAt = NOW)), downloaded.texts)
        assertTrue(downloaded.sawChosen)
        assertTrue(downloaded.position.pendingMms.isEmpty())
        assertEquals(0, downloaded.old)
    }

    @Test
    fun aChosenNoticeDownloadedDaysLaterInItsOwnRowIsRead() {
        val m = Mms(30, SHORT, emptyList(), sec(NOW), messageType = MMS_TYPE_NOTIFICATION_IND)
        store.mms += m
        val first = read(picked(SHORT))
        store.sms += Sms(1, STRANGER, "Private words", NOW + DAY)
        val aDay = read(picked(SHORT), first.position, NOW + MmsPendingRules.MAX_AGE_MS)
        assertEquals("it still waits for its download", listOf(30L), aDay.position.pendingMms.map { it.id })

        // Two days after the notice came, the messaging app downloads the content into the notice's own row.
        m.messageType = FakeSmsStore.RETRIEVED
        m.parts = listOf(LAYOUT, words("Paid 12.00"))
        val twoDays = read(picked(SHORT), aDay.position, NOW + 2 * DAY)

        assertEquals(listOf(NewText.Opened(30, mms = true, sender = SHORT, body = "Paid 12.00", receivedAt = NOW)), twoDays.texts)
        assertTrue(twoDays.position.pendingMms.isEmpty())
        assertEquals(0, twoDays.old)
    }

    /**
     * A notice first seen hours after it came (the permission was off meanwhile, say), in the same look as texts that
     * moved the newest time past it: its download that keeps the notice's time is still read, as it is matched with
     * the time the notice was received, not with the first sight of it.
     */
    @Test
    fun theDownloadOfANoticeFirstSeenHoursAfterItCameIsRead() {
        store.mms += Mms(5, SHORT, emptyList(), sec(NOW + HOUR), messageType = MMS_TYPE_NOTIFICATION_IND)
        store.sms += Sms(1, STRANGER, "Private words", NOW + 3 * HOUR)
        val first = read(picked(SHORT), start, NOW + 3 * HOUR + MINUTE)
        assertEquals(listOf(PendingMms(5, firstSeenAt = NOW + 3 * HOUR + MINUTE, receivedAt = NOW + HOUR)), first.position.pendingMms)
        assertEquals(NOW + 3 * HOUR, first.position.newestAt)

        store.downloadAsNewRow(5, asId = 6, parts = listOf(LAYOUT, words("Paid 12.00")))
        val second = read(picked(SHORT), first.position, NOW + 4 * HOUR)

        assertEquals(listOf(NewText.Opened(6, mms = true, sender = SHORT, body = "Paid 12.00", receivedAt = NOW + HOUR)), second.texts)
        assertTrue(second.position.pendingMms.isEmpty())
        assertEquals(0, second.old)
    }

    /**
     * A chosen notice never downloaded leaves the list after a week, its words never asked for. It gets no line: none
     * says yet that a chosen text's content never came. An MMS whose sender is not written leaves after a day and is
     * handed on without a sender: only a chosen sender's MMS waits a week.
     */
    @Test
    fun aChosenNoticeNeverDownloadedLeavesTheListAfterAWeek() {
        store.mms += Mms(30, SHORT, emptyList(), sec(NOW), messageType = MMS_TYPE_NOTIFICATION_IND)
        store.mms += Mms(31, null, listOf(words("Words nobody may open")), sec(NOW))
        val first = read(picked(SHORT))
        assertEquals(listOf(30L, 31L), first.position.pendingMms.map { it.id })

        val aDay = read(picked(SHORT), first.position, NOW + MmsPendingRules.MAX_AGE_MS)
        assertEquals("only the chosen notice waits longer", listOf(30L), aDay.position.pendingMms.map { it.id })
        assertEquals(listOf(NewText.NotChosen(31, mms = true, sender = null, receivedAt = NOW)), aDay.texts)

        val almostAWeek = read(picked(SHORT), aDay.position, NOW + MmsPendingRules.CHOSEN_MAX_AGE_MS - 1)
        assertEquals(listOf(30L), almostAWeek.position.pendingMms.map { it.id })

        val aWeek = read(picked(SHORT), almostAWeek.position, NOW + MmsPendingRules.CHOSEN_MAX_AGE_MS)

        assertTrue(aWeek.position.pendingMms.isEmpty())
        assertTrue("a known limit: it leaves without a line", aWeek.texts.isEmpty())
        assertTrue("no words were asked for", store.mmsTextReads.isEmpty())
    }

    /**
     * A download into the notice's own row may be written in steps: the row says it is downloaded before its parts are
     * written. A look that comes in between, days after the notice was first seen, still waits for the parts.
     */
    @Test
    fun aChosenNoticeDownloadedDaysLaterInItsOwnRowIsReadAlsoWhenALookComesMidWrite() {
        val m = Mms(30, SHORT, emptyList(), sec(NOW), messageType = MMS_TYPE_NOTIFICATION_IND)
        store.mms += m
        val first = read(picked(SHORT))
        val aDay = read(picked(SHORT), first.position, NOW + MmsPendingRules.MAX_AGE_MS)

        // Two days after the notice came: the row says it is downloaded, its parts are not written yet.
        m.messageType = FakeSmsStore.RETRIEVED
        m.parts = listOf(LAYOUT)
        val midWrite = read(picked(SHORT), aDay.position, NOW + 2 * DAY)
        assertTrue(midWrite.texts.isEmpty())
        assertEquals("it still waits for its parts", listOf(30L), midWrite.position.pendingMms.map { it.id })

        m.parts = listOf(LAYOUT, words("Paid 12.00"))
        val written = read(picked(SHORT), midWrite.position, NOW + 2 * DAY + 3_000)

        assertEquals(listOf(NewText.Opened(30, mms = true, sender = SHORT, body = "Paid 12.00", receivedAt = NOW)), written.texts)
        assertTrue(written.position.pendingMms.isEmpty())
        assertEquals(0, written.old)
    }

    @Test
    fun aLimitThatCutsATableShortKeepsTheNewestTimeBelowItsRows() {
        // More SMS than one look reads, from before the MMS that is read in the same look.
        for (id in 1..TextReader.SMS_LIMIT + 1) store.sms += Sms(id.toLong(), SHORT, "Text $id", NOW + id * 1_000L)
        store.mms += Mms(1, STRANGER, listOf(words("A private MMS")), sec(NOW + 3 * HOUR))

        val first = read(picked(SHORT), at = NOW + 3 * HOUR)

        assertTrue(first.more)
        assertEquals("not above the last SMS read", NOW + TextReader.SMS_LIMIT * 1_000L, first.position.newestAt)

        val second = read(picked(SHORT), first.position, NOW + 3 * HOUR)

        assertEquals("the SMS still waiting are read", listOf("Text ${TextReader.SMS_LIMIT + 1}"), second.openedWords())
        assertEquals(0, second.old)
    }

    @Test
    fun aTextWithoutATimeIsNotHeldBack() {
        store.sms += Sms(1, SHORT, "No time written", 0)
        store.sms += Sms(2, SHORT, "A time below zero", -1)
        store.mms += Mms(1, SHORT, listOf(words("An MMS without a time")), 0)

        val r = read(picked(SHORT))

        assertEquals(listOf("A time below zero", "No time written", "An MMS without a time"), r.openedWords())
        assertEquals("it keeps the time the store gave", listOf(-1L, 0L, 0L), r.texts.map { it.receivedAt })
        assertEquals(0, r.old)
    }

    @Test
    fun anMmsOnThePendingListIsHeldToTheSameRuleWhenItIsHandedIn() {
        // It went on the list before reading had a start time (a place saved by an older build), and its sender is
        // written now.
        store.mms += Mms(5, SHORT, listOf(words("Words from before reading started")), sec(NOW - 3 * HOUR))
        val from = start.copy(lastMmsId = 5, pendingMms = listOf(PendingMms(5, firstSeenAt = NOW - 3 * HOUR)))

        val r = read(picked(SHORT), from, NOW + 1_000)

        assertTrue(r.texts.isEmpty())
        assertTrue("its sender and words stay unread", store.mmsSenderReads.isEmpty())
        assertTrue(store.mmsTextReads.isEmpty())
        assertTrue("it leaves the list", r.position.pendingMms.isEmpty())
        assertEquals(1, r.old)
    }

    @Test
    fun noAnswerForSmsWordsEndsTheLook() {
        store.sms += Sms(1, SHORT, "Paid 12.00", NOW - 1_000)
        store.sms += Sms(2, STRANGER, "Private words", NOW)
        // The permission is taken away between the question for the heads and the one for the words, say.
        store.bodiesUnanswered = true

        assertThrows("never taken for rows that are gone", StoreUnanswered::class.java) { read(picked(SHORT)) }

        store.bodiesUnanswered = false
        val r = read(picked(SHORT))

        assertEquals("the next look asks again", listOf("Paid 12.00"), r.openedWords())
    }

    @Test
    fun noAnswerForMmsWordsEndsTheLook() {
        store.mms += Mms(1, SHORT, listOf(LAYOUT, words("Paid 12.00")), sec(NOW))
        store.mmsTextsUnanswered = true

        assertThrows("never taken for parts not written yet", StoreUnanswered::class.java) { read(picked(SHORT)) }

        store.mmsTextsUnanswered = false
        val r = read(picked(SHORT))

        assertEquals(listOf("Paid 12.00"), r.openedWords())
        assertTrue(r.position.pendingMms.isEmpty())
    }

    @Test
    fun noAnswerForTheWordsOfAnMmsThatNeverGotASenderEndsTheLook() {
        store.mms += Mms(42, null, listOf(LAYOUT, words("Paid 12.00")), sec(NOW))
        val first = read(all())
        store.mmsTextsUnanswered = true

        assertThrows("never handed on without its words", StoreUnanswered::class.java) {
            read(all(), first.position, NOW + MmsPendingRules.MAX_AGE_MS)
        }

        store.mmsTextsUnanswered = false
        val dayLater = read(all(), first.position, NOW + MmsPendingRules.MAX_AGE_MS)

        assertEquals(listOf(NewText.Opened(42, mms = true, sender = null, body = "Paid 12.00", receivedAt = NOW)), dayLater.texts)
    }

    @Test
    fun noAnswerForTheWaitingMmsEndsTheLookAndKeepsThemWaiting() {
        store.mms += Mms(42, null, listOf(LAYOUT, words("Paid 12.00")), sec(NOW))
        val first = read(all())
        assertEquals(listOf(42L), first.position.pendingMms.map { it.id })
        store.pendingHeadsUnanswered = true

        assertThrows("never taken for rows that are gone", StoreUnanswered::class.java) {
            read(all(), first.position, NOW + 60_000)
        }

        store.pendingHeadsUnanswered = false
        store.mms.single().sender = SHORT
        val next = read(all(), first.position, NOW + 60_000)

        assertEquals(listOf(NewText.Opened(42, mms = true, sender = SHORT, body = "Paid 12.00", receivedAt = NOW)), next.texts)
        assertTrue(next.position.pendingMms.isEmpty())
    }

    @Test
    fun headQuestionsAskForNoWords() {
        assertFalse(StoreColumns.SMS_HEAD.contains(StoreColumns.SMS_BODY))
        assertFalse(StoreColumns.MMS_HEAD.any { it in setOf("sub", "text", "body") })
        assertEquals(listOf("address"), StoreColumns.MMS_ADDR.toList())
        assertFalse("never a file path or the bytes of a picture", StoreColumns.MMS_PART.any { it == "_data" })
    }
}
