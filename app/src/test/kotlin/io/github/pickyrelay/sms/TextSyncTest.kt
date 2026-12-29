package io.github.pickyrelay.sms

import io.github.pickyrelay.relay.Intake
import io.github.pickyrelay.relay.Senders
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.relay.Skip
import io.github.pickyrelay.security.BoxUnavailable
import io.github.pickyrelay.security.PlainSecretBox
import io.github.pickyrelay.security.SecretBox
import io.github.pickyrelay.security.unwrapString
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
import io.github.pickyrelay.sms.TextFixtures.all
import io.github.pickyrelay.sms.TextFixtures.off
import io.github.pickyrelay.sms.TextFixtures.picked
import io.github.pickyrelay.sms.TextFixtures.sec
import io.github.pickyrelay.sms.TextFixtures.words
import io.github.pickyrelay.store.JsonFile
import io.github.pickyrelay.store.LogResult
import io.github.pickyrelay.store.RelayDb
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowLog
import java.io.File
import java.time.ZoneOffset

/**
 * One look for new texts, from the message store to the list to send: a chosen sender's text waits to be sent, another
 * sender's text gets a line in the log only, and the place where reading got to is saved. Texts that were in the inbox
 * before reading started, or that came while texts were off, are never sent, also when they come back under new ids;
 * nor are texts sent once, when they come back. A look that is repeated lists and sends nothing twice, and one MMS gets
 * one line.
 */
@RunWith(RobolectricTestRunner::class)
class TextSyncTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val store = FakeSmsStore()
    private val box = FlakyBox()
    private lateinit var db: RelayDb
    private lateinit var settings: JsonFile<Settings>
    private lateinit var position: JsonFile<TextPosition>
    private lateinit var intake: Intake
    private lateinit var sync: TextSync
    private var permitted = true
    private var now = NOW
    private var wakes = 0
    private var events = 0

    @Before
    fun setUp() {
        db = RelayDb(RuntimeEnvironment.getApplication(), box, null)
        settings = JsonFile(File(tmp.root, "settings.json"), Settings.serializer()) { Settings() }
        position = JsonFile(placeFile(), TextPosition.serializer()) { TextPosition() }
        intake = Intake(db, settings, box, wake = { wakes++ }, clock = { now }, zone = { ZoneOffset.UTC }, newId = { "E${events++}" })
        sync = TextSync(store, intake, position, canRead = { permitted }, clock = { now })
    }

    @After
    fun close() = db.close()

    private fun placeFile() = File(tmp.root, "text-read.json")

    private fun choose(s: Settings) = runBlocking { settings.update { s } }

    private fun look(): TextSync.Round = runBlocking { sync.once() }

    private fun place(): TextPosition = runBlocking { position.read() }

    /** Reading started at [at], after these ids. */
    private fun startAfter(sms: Long, mms: Long = 0, at: Long = NOW) = runBlocking {
        position.update { TextPosition(started = true, startedAt = at, lastSmsId = sms, lastMmsId = mms) }
    }

    /** What waits to be sent, in the order it goes: the raw part of each event. */
    private fun waiting(): List<JsonObject> = db.due(Long.MAX_VALUE, 1_000).map {
        Json.parseToJsonElement(box.unwrapString(it.body)!!).jsonObject.getValue("raw").jsonObject
    }

    private fun waitingWords() = waiting().map { it.getValue("text").jsonPrimitive.content }

    /** The log, oldest line first. */
    private fun log() = db.recentLog(1_000).reversed()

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
    fun theFirstLookStartsAfterTheNewestTextSoNoHistoryIsSent() {
        choose(picked(SHORT))
        store.sms += Sms(1, SHORT, "Old words", NOW - 3_000)
        store.sms += Sms(2, SHORT, "Older than reading", NOW - 2_000)
        store.sms += Sms(3, STRANGER, "Sent from this phone", NOW - 1_000, type = FakeSmsStore.SENT)
        store.mms += Mms(7, SHORT, listOf(words("An old MMS")), sec(NOW - 1_000))

        assertEquals(TextSync.Round(looked = true), look())

        assertEquals(TextPosition(started = true, startedAt = NOW, lastSmsId = 3, lastMmsId = 7), place())
        assertFalse("no newest time is known yet, and none is written", placeFile().readText().contains("newestAt"))
        assertEquals("the texts already there are not even looked at", 0, store.headReads)
        assertTrue(store.bodyReads.isEmpty())
        assertTrue(store.mmsTextReads.isEmpty())
        assertTrue(waiting().isEmpty())
        assertTrue(log().isEmpty())

        store.sms += Sms(4, SHORT, "New words", NOW)
        look()

        assertEquals(listOf("New words"), waitingWords())
        assertEquals(listOf(4L), store.bodyReads)
    }

    @Test
    fun aChosenSendersTextWaitsToBeSentAndAnotherSendersIsOnlyListed() {
        choose(picked(SHORT, MOBILE))
        startAfter(10)
        store.sms += Sms(11, STRANGER, "Private words", NOW - 4_000)
        store.sms += Sms(12, "15880000", "Paid 12.00 at the shop", NOW - 3_000)
        // Nothing chosen is held back, codes included.
        store.sms += Sms(13, MOBILE_WORLD, "Your code is 123456", NOW - 2_000)
        store.sms += Sms(14, SHORT_NEAR, "Almost the same number", NOW - 1_000)

        val round = look()

        assertTrue(round.looked)
        assertTrue(round.sawChosen)
        assertFalse(round.more)
        assertEquals("only the chosen senders' words were opened", listOf(12L, 13L), store.bodyReads)
        assertEquals(listOf("Paid 12.00 at the shop", "Your code is 123456"), waitingWords())
        assertEquals(listOf("15880000", MOBILE_WORLD), waiting().map { it.getValue("from").jsonPrimitive.content })
        assertEquals(listOf("sms", "sms"), waiting().map { it.getValue("source").jsonPrimitive.content })
        val lines = log()
        assertEquals(listOf(STRANGER, "15880000", MOBILE_WORLD, SHORT_NEAR), lines.map { it.label })
        assertEquals(listOf(LogResult.NOT_SENT, LogResult.WAITING, LogResult.WAITING, LogResult.NOT_SENT), lines.map { it.result })
        assertEquals(listOf(Skip.NOT_SENDER.name, null, null, Skip.NOT_SENDER.name), lines.map { it.reason })
        assertEquals(14L, place().lastSmsId)
        assertTrue("the sender was woken", wakes > 0)
    }

    @Test
    fun allSendsEveryoneButTheSkipped() {
        choose(all(STRANGER))
        startAfter(0)
        store.sms += Sms(1, STRANGER, "Private words", NOW - 4_000)
        store.sms += Sms(2, SHORT_NEAR, "A number nobody picked", NOW - 3_000)
        store.sms += Sms(3, NAMED, "A sender with a name", NOW - 2_000)
        store.sms += Sms(4, null, "No sender written", NOW - 1_000)

        look()

        assertEquals(listOf(2L, 3L, 4L), store.bodyReads)
        assertEquals(listOf("A number nobody picked", "A sender with a name", "No sender written"), waitingWords())
        assertNull("a text without a sender goes out without one", waiting().last().getValue("from").jsonPrimitive.contentOrNull)
        val notSent = log().single { it.result == LogResult.NOT_SENT }
        assertEquals(STRANGER, notSent.label)
        assertEquals(Skip.NOT_SENDER.name, notSent.reason)
    }

    @Test
    fun textsOffReadNothingAndForgetThePlace() {
        choose(picked(SHORT))
        startAfter(5, mms = 2, at = NOW - DAY)
        store.sms += Sms(6, SHORT, "Came while texts were off", NOW - 1_000)

        choose(off())
        assertEquals(TextSync.Round(looked = false), look())
        assertEquals("the store is not asked anything", 0, store.asked)
        assertEquals(TextPosition(), place())

        // On again: the first look starts after the newest text, so what came while texts were off is not sent, and
        // reading starts anew at this look's time.
        choose(picked(SHORT))
        look()
        assertEquals(TextPosition(started = true, startedAt = NOW, lastSmsId = 6, lastMmsId = 0), place())

        store.sms += Sms(7, SHORT, "Came after texts were on again", NOW)
        look()

        assertEquals(listOf("Came after texts were on again"), waitingWords())
        assertEquals(listOf(7L), store.bodyReads)
        assertEquals("the text that came while off has no line either", 1, log().size)
    }

    @Test
    fun textsOffForgetAPlaceThatCannotBeReadJustNow() {
        // Reading started a day ago, in an earlier run of the app: this one has not read the place yet.
        val started = TextPosition(started = true, startedAt = NOW - DAY, lastSmsId = 5)
        runBlocking { JsonFile(placeFile(), TextPosition.serializer()) { TextPosition() }.update { started } }
        store.sms += Sms(6, SHORT, "Came while texts were off", NOW - 1_000)

        choose(off())
        // Forgotten all the same, without reading it first: the look does not fail.
        unreadable(placeFile()) { assertEquals(TextSync.Round(looked = false), look()) }
        assertEquals("the store is not asked anything", 0, store.asked)
        assertEquals(TextPosition(), place())
        val saved = runBlocking { JsonFile(placeFile(), TextPosition.serializer()) { TextPosition() }.read() }
        assertEquals("on the disk too", TextPosition(), saved)

        // On again: the first look starts after the newest text, so what came while texts were off is not sent.
        choose(picked(SHORT))
        look()
        assertEquals(TextPosition(started = true, startedAt = NOW, lastSmsId = 6), place())

        store.sms += Sms(7, SHORT, "Came after texts were on again", NOW)
        look()

        assertEquals(listOf("Came after texts were on again"), waitingWords())
        assertEquals(listOf(7L), store.bodyReads)
    }

    @Test
    fun aMissingPermissionReadsNothingAndKeepsThePlace() {
        choose(picked(SHORT))
        startAfter(5)
        permitted = false
        store.sms += Sms(6, SHORT, "Came while the permission was off", NOW)

        assertEquals(TextSync.Round(looked = false), look())
        assertEquals("the store is not asked anything", 0, store.asked)
        assertEquals(TextPosition(started = true, startedAt = NOW, lastSmsId = 5), place())
        assertTrue(waiting().isEmpty())

        permitted = true
        look()

        assertEquals("what came meanwhile is read once the permission is back", listOf("Came while the permission was off"), waitingWords())
    }

    @Test
    fun theFirstLookWaitsForThePermission() {
        choose(picked(SHORT))
        permitted = false
        store.sms += Sms(1, SHORT, "In the inbox before the permission", NOW - 1_000)

        assertEquals(TextSync.Round(looked = false), look())
        assertEquals("reading has not started", TextPosition(), place())

        permitted = true
        look()

        assertEquals(TextPosition(started = true, startedAt = NOW, lastSmsId = 1), place())
        assertTrue("what was in the inbox before is history", waiting().isEmpty())
    }

    @Test
    fun theFirstLookWaitsWhileTheNewestTextIsUnknown() {
        choose(picked(SHORT))
        store.sms += Sms(1, SHORT, "In the inbox before reading started", NOW - 2_000)
        store.mms += Mms(2, SHORT, listOf(words("An MMS from before")), sec(NOW - 1_000))

        store.smsMaxUnknown = true
        assertEquals("texts are on and can be read: the watch goes on", TextSync.Round(looked = true), look())
        assertEquals("reading has not started", TextPosition(), place())

        store.smsMaxUnknown = false
        store.mmsMaxUnknown = true
        look()
        assertEquals("either one unknown is enough to wait", TextPosition(), place())
        assertEquals("nothing was read meanwhile", 0, store.headReads)

        store.mmsMaxUnknown = false
        look()
        assertEquals(TextPosition(started = true, startedAt = NOW, lastSmsId = 1, lastMmsId = 2), place())

        store.sms += Sms(3, SHORT, "New words", NOW)
        look()

        assertEquals("what was in the inbox before is history", listOf("New words"), waitingWords())
        assertTrue(store.mmsTextReads.isEmpty())
    }

    @Test
    fun anMmsWaitsForItsSenderAndIsSentOnceItIsWritten() {
        choose(picked(SHORT))
        startAfter(0, mms = 2)
        val parcel = Mms(3, null, listOf(LAYOUT, words("Your parcel is at the door"), PHOTO), sec(NOW))
        store.mms += parcel
        store.mms += Mms(4, STRANGER, listOf(words("A private MMS"), PHOTO), sec(NOW))

        val first = look()

        assertTrue("an MMS seen a moment ago is worth another look soon", first.waitingFresh)
        assertFalse("a sender not written yet is not counted as chosen", first.sawChosen)
        assertEquals(listOf(PendingMms(3, firstSeenAt = NOW, receivedAt = NOW)), place().pendingMms)
        assertTrue(store.mmsTextReads.isEmpty())
        assertTrue(waiting().isEmpty())
        assertEquals("another sender's MMS is listed at once", listOf(STRANGER), log().map { it.label })

        parcel.sender = SHORT
        now += 3_000
        val second = look()

        assertTrue(second.sawChosen)
        assertFalse(second.waitingFresh)
        assertEquals(listOf("Your parcel is at the door"), waitingWords())
        assertEquals(SHORT, waiting().single().getValue("from").jsonPrimitive.content)
        assertEquals("only the chosen sender's MMS was opened", listOf(3L), store.mmsTextReads)
        assertTrue(place().pendingMms.isEmpty())
    }

    @Test
    fun inAllAnMmsThatNeverGetsASenderIsSentWithoutOneAfterADay() {
        choose(all())
        startAfter(0)
        store.mms += Mms(1, null, listOf(LAYOUT, words("Your parcel is at the door"), PHOTO), sec(NOW))

        look()
        now += MmsPendingRules.FRESH_MS
        look()

        assertTrue("it waits for its sender", waiting().isEmpty())
        assertTrue(log().isEmpty())
        assertTrue(store.mmsTextReads.isEmpty())

        now = NOW + MmsPendingRules.MAX_AGE_MS
        look()

        assertEquals("it is not dropped", listOf("Your parcel is at the door"), waitingWords())
        assertNull("it goes out without a sender", waiting().single().getValue("from").jsonPrimitive.contentOrNull)
        assertEquals(listOf(LogResult.WAITING), log().map { it.result })
        assertTrue(place().pendingMms.isEmpty())
    }

    @Test
    fun whenPickingAnMmsThatNeverGetsASenderIsListedAfterADay() {
        choose(picked(SHORT))
        startAfter(0)
        store.mms += Mms(1, null, listOf(words("Words nobody may open")), sec(NOW))

        look()
        assertTrue(log().isEmpty())

        now = NOW + MmsPendingRules.MAX_AGE_MS
        look()

        val line = log().single()
        assertEquals("a text without a sender is not chosen when picking", LogResult.NOT_SENT, line.result)
        assertEquals(Skip.NOT_SENDER.name, line.reason)
        assertTrue(waiting().isEmpty())
        assertTrue(store.mmsTextReads.isEmpty())
        assertTrue(place().pendingMms.isEmpty())
    }

    @Test
    fun thePlaceHoldsOnlyIdsAndTimes() {
        choose(picked(SHORT))
        startAfter(0)
        store.sms += Sms(1, SHORT, "Words that stay in the inbox", NOW)
        store.mms += Mms(2, null, listOf(words("Words of an MMS still being written")), sec(NOW))

        look()

        val saved = placeFile().readText()
        for (secret in listOf("words", SHORT, Senders.key(SHORT))) assertFalse(saved, saved.contains(secret, ignoreCase = true))
        val reopened = runBlocking { JsonFile(placeFile(), TextPosition.serializer()) { TextPosition() }.read() }
        assertEquals(
            "the place outlives the app's process",
            TextPosition(
                started = true,
                startedAt = NOW,
                newestAt = NOW,
                lastSmsId = 1,
                lastMmsId = 2,
                pendingMms = listOf(PendingMms(2, firstSeenAt = NOW, receivedAt = NOW)),
            ),
            reopened,
        )
    }

    /** The time a waiting MMS was received is written to the place only when the store gave one. */
    @Test
    fun thePlaceNotesWhenAWaitingMmsWasReceivedOnlyWhenItIsKnown() {
        choose(picked(SHORT))
        startAfter(0)
        store.mms += Mms(1, null, listOf(words("Words of an MMS still being written")), sec(NOW))
        store.mms += Mms(2, null, listOf(words("Words of an MMS without a time")), 0)

        look()

        val saved = Json.parseToJsonElement(placeFile().readText()).jsonObject.getValue("pendingMms").jsonArray.map { it.jsonObject }
        assertEquals(listOf("1", "2"), saved.map { it.getValue("id").jsonPrimitive.content })
        assertEquals("0 is not written", listOf(NOW.toString(), null), saved.map { it["receivedAt"]?.jsonPrimitive?.content })
        assertEquals(listOf(PendingMms(1, firstSeenAt = NOW, receivedAt = NOW), PendingMms(2, firstSeenAt = NOW)), place().pendingMms)
    }

    /** A place saved by an older build noted no time for the MMS that waits: the next look notes it from its row. */
    @Test
    fun aPlaceSavedByAnOlderBuildGetsTheTimeItsWaitingMmsWasReceived() {
        choose(picked(SHORT))
        placeFile().writeText("""{"started":true,"startedAt":$NOW,"lastMmsId":1,"pendingMms":[{"id":1,"firstSeenAt":$NOW}]}""")
        store.mms += Mms(1, null, listOf(words("Words of an MMS still being written")), sec(NOW))
        now += MINUTE

        look()

        assertEquals(listOf(PendingMms(1, firstSeenAt = NOW, receivedAt = NOW)), place().pendingMms)
        assertTrue(store.mmsTextReads.isEmpty())
    }

    @Test
    fun aLookThatReachesTheLimitSaysSoAndNothingIsSentTwice() {
        choose(picked(SHORT))
        startAfter(0)
        val count = TextReader.SMS_LIMIT + 1
        for (id in 1..count) store.sms += Sms(id.toLong(), SHORT, "Text $id", NOW - (count - id) * 1_000L)

        val first = look()

        assertTrue(first.more)
        assertEquals(TextReader.SMS_LIMIT, waiting().size)

        val second = look()

        assertFalse(second.more)
        assertEquals((1..count).map { "Text $it" }, waitingWords())
    }

    @Test
    fun anIdGivenAgainAfterTheNewestTextsWereDeletedIsRead() {
        choose(picked(SHORT))
        for (id in 1L..10L) store.sms += Sms(id, SHORT, "Text $id", NOW - 60_000 + id)
        look() // reading starts after text 10
        store.sms.removeAll { it.id >= 9 } // the person deleted the two newest texts
        look()
        assertEquals("the place follows the store down", 8L, place().lastSmsId)

        // The store gives the next text the id of a deleted one again.
        store.sms += Sms(9, SHORT, "Came after the deletion", NOW)
        look()

        assertEquals(listOf("Came after the deletion"), waitingWords())
        assertEquals("the older texts were not opened again", listOf(9L), store.bodyReads)
    }

    @Test
    fun afterEveryTextWasDeletedReadingGoesOnBeforeTheIdsPassTheOldPlace() {
        choose(picked(SHORT))
        for (id in 1L..10L) store.sms += Sms(id, SHORT, "Text $id", NOW - 60_000 + id)
        look() // reading starts after text 10
        store.sms.clear() // the person deleted every text: the store starts again at id 1
        look()
        store.sms += Sms(1, SHORT, "First after the deletion", NOW - 1_000)
        look()
        store.sms += Sms(2, SHORT, "Second after the deletion", NOW)
        look()

        assertEquals(listOf("First after the deletion", "Second after the deletion"), waitingWords())
    }

    /** Nothing chosen is dropped, also right after every text was deleted. */
    @Test
    fun afterEveryTextWasDeletedTheNextChosenTextIsSent() {
        choose(picked(SHORT))
        for (id in 1L..10L) store.sms += Sms(id, SHORT, "Text $id", NOW - 60_000 + id)
        look()
        store.sms.clear()
        look()
        store.sms += Sms(1, SHORT, "First after the deletion", NOW)
        look()

        assertEquals(listOf("First after the deletion"), waitingWords())
    }

    @Test
    fun anUnknownLargestIdKeepsThePlace() {
        choose(picked(SHORT))
        startAfter(10, mms = 4)
        // Texts 9 and 10 were deleted, but nothing tells so while the store cannot be asked for its largest ids.
        for (id in 1L..8L) store.sms += Sms(id, SHORT, "Text $id", NOW - 10_000 + id)
        store.smsMaxUnknown = true
        store.mmsMaxUnknown = true

        look()

        assertEquals(TextPosition(started = true, startedAt = NOW, lastSmsId = 10, lastMmsId = 4), place())
        assertTrue("the texts before the place are not opened again", store.bodyReads.isEmpty())
        assertTrue(waiting().isEmpty())

        store.sms += Sms(11, SHORT, "Above the place", NOW)
        look()

        assertEquals("what is above the place is read as always", listOf("Above the place"), waitingWords())
        assertEquals(listOf(11L), store.bodyReads)
    }

    @Test
    fun textsAreHandedInOldestFirst() {
        choose(picked(SHORT, MOBILE))
        startAfter(0)
        store.sms += Sms(1, SHORT, "Third", NOW - 1_000)
        store.sms += Sms(2, MOBILE, "First", NOW - 5_000)
        store.mms += Mms(1, SHORT, listOf(words("Second")), sec(NOW - 3_000))

        look()

        assertEquals(listOf("First", "Second", "Third"), waitingWords())
    }

    @Test
    fun aLookRepeatedBeforeThePlaceWasSavedListsAndSendsNothingTwice() {
        choose(picked(SHORT))
        startAfter(0)
        store.sms += Sms(1, SHORT, "Paid 12.00", NOW - 2_000)
        store.sms += Sms(2, STRANGER, "Private words", NOW - 1_000)
        store.mms += Mms(1, SHORT, listOf(words("Your parcel is at the door")), sec(NOW))
        look()

        // The app stopped after the hand-in, before the new place was saved: the next look finds the same texts again.
        startAfter(0)
        look()

        assertEquals(listOf("Paid 12.00", "Your parcel is at the door"), waitingWords())
        assertEquals("one line for each text", listOf(SHORT, STRANGER, SHORT), log().map { it.label })
        assertEquals(TextPosition(started = true, startedAt = NOW, newestAt = NOW, lastSmsId = 2, lastMmsId = 1), place())
    }

    @Test
    fun aHandInThatFailsKeepsThePlaceAndTheNextLookSendsEachTextOnce() {
        choose(picked(SHORT))
        startAfter(0)
        store.sms += Sms(1, SHORT, "Paid 12.00", NOW - 2_000)
        store.sms += Sms(2, SHORT, "Paid 34.00", NOW - 1_000)
        // The phone's key store cannot wrap the second text just now: the hand-in stops there.
        box.failsOn = "34.00"

        assertThrows(BoxUnavailable::class.java) { look() }

        assertEquals("the place is saved only after the hand-in", TextPosition(started = true, startedAt = NOW), place())
        assertEquals("what was handed in before the failure stays", listOf("Paid 12.00"), waitingWords())
        assertEquals("the sender was woken for it", 1, wakes)

        box.failsOn = null
        look()

        assertEquals("each text goes once", listOf("Paid 12.00", "Paid 34.00"), waitingWords())
        assertEquals("one line for each text", listOf(LogResult.WAITING, LogResult.WAITING), log().map { it.result })
        assertEquals(2L, place().lastSmsId)
        assertEquals(2, wakes)
    }

    @Test
    fun aReusedIdWithANewTimeIsANewText() {
        choose(picked(SHORT))
        startAfter(0)
        for (id in 1L..3L) store.sms += Sms(id, SHORT, "Text $id", NOW - 60_000 + id)
        look()
        // The person deletes the newest text, and the store gives its id to the next one.
        store.sms.removeAll { it.id == 3L }
        look()
        store.sms += Sms(3, SHORT, "A new text under an old id", NOW)
        look()

        assertEquals(listOf("Text 1", "Text 2", "Text 3", "A new text under an old id"), waitingWords())
    }

    @Test
    fun theSenderIsWokenOncePerLook() {
        choose(picked(SHORT))
        startAfter(0)
        for (id in 1L..3L) store.sms += Sms(id, SHORT, "Paid $id.00", NOW - 10_000 + id)
        store.sms += Sms(4, STRANGER, "Private words", NOW)

        look()

        assertEquals(3, waiting().size)
        assertEquals("three texts went on the list in one look", 1, wakes)

        store.sms += Sms(5, STRANGER, "More private words", NOW + 1_000)
        look()
        look()

        assertEquals("nothing went on the list since", 1, wakes)
    }

    @Test
    fun aPlaceForgottenDuringALookStaysForgotten() {
        choose(picked(SHORT))
        startAfter(0)
        store.sms += Sms(1, SHORT, "Words", NOW)
        // Texts are turned off while the look reads the store.
        store.beforeSmsHeads = { runBlocking { sync.forget() } }

        look()

        assertEquals("the next look starts from the newest text again", TextPosition(), place())
    }

    @Test
    fun withoutAServerAChosenTextIsListedAndNothingWaits() {
        choose(picked(SHORT, server = null))
        startAfter(0)
        store.sms += Sms(1, SHORT, "Words", NOW)

        look()

        val line = log().single()
        assertEquals(LogResult.NOT_SENT, line.result)
        assertEquals(Skip.NO_DESTINATION.name, line.reason)
        assertTrue(waiting().isEmpty())
        assertEquals(0, wakes)
    }

    /** Words are opened only for what is sent or kept; a text is never kept, and with no server nothing is sent. */
    @Test
    fun withoutAServerAChosenSendersWordsStayClosed() {
        choose(picked(SHORT, server = null))
        startAfter(0)
        store.sms += Sms(1, SHORT, "Words", NOW - 1_000)
        store.mms += Mms(1, SHORT, listOf(words("More words")), sec(NOW))

        look()

        assertTrue(store.bodyReads.isEmpty())
        assertTrue(store.mmsTextReads.isEmpty())
        assertEquals(listOf(Skip.NO_DESTINATION.name, Skip.NO_DESTINATION.name), log().map { it.reason })
        assertTrue(waiting().isEmpty())
        assertEquals(0, wakes)
    }

    @Test
    fun theAppLogGetsCountsOnly() {
        choose(picked(SHORT))
        startAfter(0)
        store.sms += Sms(1, SHORT, "Paid 12.00 at the shop", NOW - 1_000)
        store.sms += Sms(2, STRANGER, "Private words", NOW)
        // An old text passed over gets a count too, nothing more.
        store.sms += Sms(3, SHORT, "Paid 56.00 last month", NOW - 30 * DAY)

        look()

        assertTrue("the look wrote what it did", ShadowLog.getLogsForTag("PickyRelay.TextSync").isNotEmpty())
        val lines = ShadowLog.getLogs().filter { it.tag?.startsWith("PickyRelay.") == true }.mapNotNull { it.msg }
        for (line in lines) {
            for (secret in listOf("Paid", "Private", SHORT, Senders.key(SHORT), STRANGER, Senders.key(STRANGER))) {
                assertFalse(line, line.contains(secret))
            }
        }
    }

    /** Old texts can come back under new ids above the place: a backup restored into the store, say. */
    @Test
    fun aRestoredOldTextUnderANewIdIsNotSent() {
        choose(picked(SHORT))
        startAfter(10, mms = 4)
        store.sms += Sms(11, SHORT, "Paid 12.00 last month", NOW - 30 * DAY)
        store.sms += Sms(12, STRANGER, "Private words from last month", NOW - 30 * DAY)
        store.mms += Mms(5, SHORT, listOf(words("An MMS from last month")), sec(NOW - 30 * DAY))
        store.sms += Sms(13, SHORT, "Paid 34.00", NOW + 1_000)
        now += 2_000

        look()

        assertEquals(listOf("Paid 34.00"), waitingWords())
        assertEquals("the old texts are not listed either", listOf(SHORT), log().map { it.label })
        assertEquals("their words were never opened", listOf(13L), store.bodyReads)
        assertTrue(store.mmsTextReads.isEmpty())
        assertEquals(
            "the place moves past them",
            TextPosition(started = true, startedAt = NOW, newestAt = NOW + 1_000, lastSmsId = 13, lastMmsId = 5),
            place(),
        )
    }

    @Test
    fun afterEveryTextWasDeletedANewTextIsSentAndARestoredOldOneIsNot() {
        choose(picked(SHORT))
        for (id in 1L..10L) store.sms += Sms(id, SHORT, "Text $id", NOW - 30 * DAY + id)
        look() // reading starts after text 10
        store.sms.clear() // the person deleted every text: the place is trusted down to 0
        now += HOUR
        look()
        assertEquals(0L, place().lastSmsId)

        // A backup brings the old texts back under ids from 1 on, and then a new text comes.
        for (id in 1L..10L) store.sms += Sms(id, SHORT, "Text $id", NOW - 30 * DAY + id)
        store.sms += Sms(11, SHORT, "Came after the deletion", now)
        now += 1_000
        look()

        assertEquals(listOf("Came after the deletion"), waitingWords())
        assertEquals("the old texts were not opened", listOf(11L), store.bodyReads)
        assertEquals(11L, place().lastSmsId)
    }

    @Test
    fun textsAPhoneHidAtFirstAreNotSentWhenTheyShow() {
        choose(picked(SHORT))
        // The phone's privacy controls hide every row although the permission is granted: the store looks empty, and
        // reading starts at 0.
        look()
        assertEquals(TextPosition(started = true, startedAt = NOW), place())

        // Later the rows show: the whole inbox, above the place.
        for (id in 1L..5L) store.sms += Sms(id, SHORT, "From the inbox $id", NOW - 10 * DAY + id)
        store.sms += Sms(6, SHORT, "Paid 12.00", NOW + 1_000)
        now += 2_000
        look()

        assertEquals(listOf("Paid 12.00"), waitingWords())
        assertEquals(listOf(6L), store.bodyReads)
        assertEquals("none of the inbox is listed either", 1, log().size)
    }

    @Test
    fun textsThatCameWhileThePermissionWasMissingAreSentHoursLater() {
        choose(picked(SHORT))
        startAfter(5)
        permitted = false
        store.sms += Sms(6, SHORT, "Came while the permission was off", NOW + HOUR)
        store.sms += Sms(7, SHORT, "Came later still", NOW + 2 * HOUR)
        now = NOW + 5 * HOUR
        look()

        permitted = true
        look()

        assertEquals(
            "they came after reading started, however long ago",
            listOf("Came while the permission was off", "Came later still"),
            waitingWords(),
        )
        assertEquals(NOW, place().startedAt)
    }

    @Test
    fun aTextFromWithinTheHourBeforeReadingStartedIsStillSent() {
        choose(picked(SHORT))
        look() // reading starts now, on an empty store
        // Texts written to the store after reading started, with a time from before it (the phone's clock was set back
        // a little and forward again, say): within the hour they are sent.
        store.sms += Sms(1, SHORT, "Within the hour", NOW - HOUR)
        store.sms += Sms(2, SHORT, "Over the hour", NOW - HOUR - 1)
        now += 1_000
        look()

        assertEquals(listOf("Within the hour"), waitingWords())
        assertEquals(listOf(1L), store.bodyReads)
        assertEquals("the place moves past both", 2L, place().lastSmsId)
    }

    @Test
    fun aClockSetBackALotHealsAtTheNextText() {
        choose(picked(SHORT))
        startAfter(0)
        store.sms += Sms(1, SHORT, "Paid 12.00", NOW + HOUR)
        now = NOW + HOUR + MINUTE
        look()
        // The phone's clock is set back by a day: the texts that come now carry times from before reading started, and
        // from well before the newest text read.
        now = NOW - DAY
        store.sms += Sms(2, SHORT, "Came after the clock was set back", now - 1_000)
        look()

        assertEquals(listOf("Paid 12.00", "Came after the clock was set back"), waitingWords())
        assertEquals("the start goes down to the text that showed it", NOW - DAY - 1_000, place().startedAt)
        assertEquals("and so does the newest time", NOW - DAY - 1_000, place().newestAt)

        // A text read hours after it came, by the same clock (the permission was off meanwhile, say).
        store.sms += Sms(3, SHORT, "Read hours later", now + HOUR)
        now += 5 * HOUR
        look()

        assertEquals(listOf("Paid 12.00", "Came after the clock was set back", "Read hours later"), waitingWords())
    }

    /**
     * A phone may start with its clock far back, before it has the network's time. A look then that finds no new text
     * changes nothing, so the texts read before stay passed over when they come back.
     */
    @Test
    fun aLookWithAnEarlyClockAndNoNewTextChangesNothing() {
        choose(picked(SHORT))
        startAfter(0)
        store.sms += Sms(1, SHORT, "Paid 12.00", NOW + HOUR)
        store.sms += Sms(2, STRANGER, "Private words", NOW + 3 * HOUR)
        now = NOW + 3 * HOUR + MINUTE
        look()
        val before = place()

        now = NOW - 365 * DAY
        look()

        assertEquals(before, place())

        // The clock is right again, and a backup brings the first text back under a new id.
        now = NOW + DAY
        store.sms += Sms(3, SHORT, "Paid 12.00", NOW + HOUR)
        look()

        assertEquals("it is not sent again", listOf("Paid 12.00"), waitingWords())
        assertEquals(listOf(1L), store.bodyReads)
        assertEquals(2, log().size)
    }

    /**
     * Texts sent once can come back above the place under new ids, after every text was deleted and a backup restored.
     * They came after reading started, so the start does not hold them back: the newest text the place moved past does.
     */
    @Test
    fun sentTextsRestoredUnderNewIdsAreNotSentAgain() {
        choose(picked(SHORT))
        startAfter(0)
        store.sms += Sms(1, SHORT, "Paid 12.00", NOW + HOUR)
        store.sms += Sms(2, SHORT, "Paid 34.00", NOW + 2 * HOUR)
        now = NOW + 2 * HOUR + MINUTE
        look()
        store.sms += Sms(3, STRANGER, "Private words", NOW + 4 * HOUR)
        now = NOW + 4 * HOUR + MINUTE
        look()
        assertEquals(listOf("Paid 12.00", "Paid 34.00"), waitingWords())

        // The person deletes every text, and a look trusts the place down to 0. Then a backup made before the last text
        // came is restored: the store gives the rows new ids.
        store.sms.clear()
        now = NOW + DAY
        look()
        assertEquals(0L, place().lastSmsId)
        store.sms += Sms(4, SHORT, "Paid 12.00", NOW + HOUR)
        store.sms += Sms(5, SHORT, "Paid 34.00", NOW + 2 * HOUR)
        now += MINUTE
        look()

        assertEquals("none is sent again", listOf("Paid 12.00", "Paid 34.00"), waitingWords())
        assertEquals("nor listed again", 3, log().size)
        assertEquals("their words were not opened", listOf(1L, 2L), store.bodyReads)
        assertEquals(5L, place().lastSmsId)

        // A text that comes after them is sent.
        store.sms += Sms(6, SHORT, "Paid 56.00", now)
        now += MINUTE
        look()

        assertEquals(listOf("Paid 12.00", "Paid 34.00", "Paid 56.00"), waitingWords())
    }

    /** A backup restored over the texts still there adds the missing ones back above the place, under new ids. */
    @Test
    fun aPartialRestoreAboveThePlaceIsNotSent() {
        choose(picked(SHORT))
        startAfter(0)
        store.sms += Sms(1, SHORT, "Paid 12.00", NOW + HOUR)
        store.sms += Sms(2, SHORT, "Paid 34.00", NOW + 2 * HOUR)
        store.sms += Sms(3, STRANGER, "Private words", NOW + 4 * HOUR)
        now = NOW + 4 * HOUR + MINUTE
        look()

        store.sms.removeAll { it.id <= 2 }
        store.sms += Sms(4, SHORT, "Paid 12.00", NOW + HOUR)
        store.sms += Sms(5, SHORT, "Paid 34.00", NOW + 2 * HOUR)
        now += HOUR
        look()

        assertEquals("none is sent again", listOf("Paid 12.00", "Paid 34.00"), waitingWords())
        assertEquals(listOf(1L, 2L), store.bodyReads)
        assertEquals(3, log().size)
        assertEquals(5L, place().lastSmsId)
    }

    /**
     * The marks of texts handed in are tidied away after a week. Rows that come back under their old ids then are still
     * not sent: the newest text the place moved past holds them back.
     */
    @Test
    fun textsBackUnderTheirOldIdsAfterTheMarksWereTidiedAreNotSent() {
        choose(picked(SHORT))
        startAfter(0)
        store.sms += Sms(1, SHORT, "Paid 12.00", NOW + HOUR)
        store.sms += Sms(2, SHORT, "Paid 34.00", NOW + 2 * HOUR)
        store.sms += Sms(3, STRANGER, "Private words", NOW + 4 * HOUR)
        now = NOW + 4 * HOUR + MINUTE
        look()
        val inbox = store.sms.toList()
        // The person deletes every text, and a look trusts the place down to 0.
        store.sms.clear()
        now = NOW + DAY
        look()

        // More than a week later the marks are tidied away, and a backup brings the first two back under their old ids.
        now = NOW + 8 * DAY
        runBlocking { intake.tidy() }
        store.sms += inbox.take(2)
        look()

        assertEquals("none is sent again", listOf("Paid 12.00", "Paid 34.00"), waitingWords())
        assertEquals("their words were not opened", listOf(1L, 2L), store.bodyReads)
        assertEquals(3, log().size)
        assertEquals(2L, place().lastSmsId)
    }

    @Test
    fun aTextWrittenLateWithinTheHourBeforeTheNewestIsStillSent() {
        choose(picked(SHORT))
        startAfter(0)
        store.sms += Sms(1, STRANGER, "Private words", NOW + 4 * HOUR)
        now = NOW + 4 * HOUR + MINUTE
        look()
        // Written to the store after the newest text was read, with a time from before it: within the hour it is sent.
        store.sms += Sms(2, SHORT, "Within the hour", NOW + 3 * HOUR)
        store.sms += Sms(3, SHORT, "Over the hour", NOW + 3 * HOUR - 1)
        now += MINUTE
        look()

        assertEquals(listOf("Within the hour"), waitingWords())
        assertEquals(listOf(2L), store.bodyReads)
        assertEquals("the place moves past both", 3L, place().lastSmsId)
    }

    /** One MMS gets one line: a notice whose words are not wanted waits for its download, and only that is listed. */
    @Test
    fun anotherSendersMmsGetsOneLineWhenItsDownloadReplacesTheNotice() {
        choose(picked(SHORT))
        startAfter(0)
        store.mms += Mms(1, STRANGER, emptyList(), sec(NOW), messageType = MMS_TYPE_NOTIFICATION_IND)
        look()
        assertTrue("the notice is not listed yet", log().isEmpty())

        // The messaging app writes the download as a new row and deletes the notice.
        store.downloadAsNewRow(1, asId = 2, parts = listOf(words("A private MMS"), PHOTO))
        now += 3_000
        look()
        now += 3_000
        look()

        val line = log().single()
        assertEquals(STRANGER, line.label)
        assertEquals(Skip.NOT_SENDER.name, line.reason)
        assertTrue(store.mmsTextReads.isEmpty())
        assertTrue(place().pendingMms.isEmpty())
    }

    @Test
    fun anotherSendersNoticeNeverDownloadedGetsOneLineWhenItLeaves() {
        choose(picked(SHORT))
        startAfter(0)
        store.mms += Mms(1, STRANGER, emptyList(), sec(NOW), messageType = MMS_TYPE_NOTIFICATION_IND)
        look()
        now += MmsPendingRules.FRESH_MS
        look()
        assertTrue(log().isEmpty())

        now = NOW + MmsPendingRules.MAX_AGE_MS
        look()
        look()

        val line = log().single()
        assertEquals(STRANGER, line.label)
        assertEquals(Skip.NOT_SENDER.name, line.reason)
        assertTrue(place().pendingMms.isEmpty())
        assertTrue(store.mmsTextReads.isEmpty())
    }

    @Test
    fun anotherSendersNoticeDownloadedInItsOwnRowGetsOneLine() {
        choose(picked(SHORT))
        startAfter(0)
        val m = Mms(1, STRANGER, emptyList(), sec(NOW), messageType = MMS_TYPE_NOTIFICATION_IND)
        store.mms += m
        look()

        m.messageType = FakeSmsStore.RETRIEVED
        m.parts = listOf(words("A private MMS"))
        now += 3_000
        look()
        look()

        assertEquals(listOf(STRANGER), log().map { it.label })
        assertTrue(store.mmsTextReads.isEmpty())
        assertTrue(place().pendingMms.isEmpty())
    }

    @Test
    fun withoutAServerAChosenSendersMmsGetsOneLine() {
        choose(picked(SHORT, server = null))
        startAfter(0)
        store.mms += Mms(1, SHORT, emptyList(), sec(NOW), messageType = MMS_TYPE_NOTIFICATION_IND)
        look()
        assertTrue(log().isEmpty())

        store.downloadAsNewRow(1, asId = 2, parts = listOf(LAYOUT, words("Your parcel is at the door")))
        now += 3_000
        look()

        val line = log().single()
        assertEquals(SHORT, line.label)
        assertEquals(LogResult.NOT_SENT, line.result)
        assertEquals(Skip.NO_DESTINATION.name, line.reason)
        assertTrue(waiting().isEmpty())
        assertTrue(store.mmsTextReads.isEmpty())
        assertEquals(0, wakes)
    }

    /** Some messaging apps write the download as a new row that keeps the notice's time. */
    @Test
    fun aChosenMmsDownloadedHoursLaterIsSent() {
        choose(picked(SHORT))
        startAfter(0)
        store.mms += Mms(1, SHORT, emptyList(), sec(NOW), messageType = MMS_TYPE_NOTIFICATION_IND)
        look()
        // Other texts are read meanwhile.
        store.sms += Sms(1, STRANGER, "Private words", NOW + 3 * HOUR)
        now = NOW + 3 * HOUR
        look()

        store.downloadAsNewRow(1, asId = 2, parts = listOf(LAYOUT, words("Your parcel is at the door")))
        now = NOW + 4 * HOUR
        look()

        assertEquals(listOf("Your parcel is at the door"), waitingWords())
        assertEquals(SHORT, waiting().single().getValue("from").jsonPrimitive.content)
        assertTrue(place().pendingMms.isEmpty())
    }

    /**
     * A phone that is roaming or has its mobile data off may download an MMS only days after its notice came. A chosen
     * sender's notice waits for it longer than a day: its download is sent, also as a new row that keeps the notice's
     * time while the texts read since moved far past it.
     */
    @Test
    fun aChosenMmsDownloadedDaysLaterIsSent() {
        choose(picked(SHORT))
        startAfter(0)
        store.mms += Mms(1, SHORT, emptyList(), sec(NOW), messageType = MMS_TYPE_NOTIFICATION_IND)
        look()
        // Other texts are read meanwhile, for longer than the other MMS wait.
        for (day in 1L..2L) {
            store.sms += Sms(day, STRANGER, "Private words $day", NOW + day * DAY)
            now = NOW + day * DAY
            look()
        }
        assertEquals("the notice still waits", listOf(1L), place().pendingMms.map { it.id })
        assertEquals(NOW + 2 * DAY, place().newestAt)

        store.downloadAsNewRow(1, asId = 2, parts = listOf(LAYOUT, words("Your parcel is at the door")))
        now += HOUR
        look()

        assertEquals(listOf("Your parcel is at the door"), waitingWords())
        assertEquals(SHORT, waiting().single().getValue("from").jsonPrimitive.content)
        assertEquals("one line for the MMS", listOf(LogResult.WAITING), log().filter { it.label == SHORT }.map { it.result })
        assertTrue(place().pendingMms.isEmpty())
    }

    @Test
    fun aChosenMmsDownloadedDaysLaterInItsOwnRowIsSent() {
        choose(picked(SHORT))
        startAfter(0)
        val m = Mms(1, SHORT, emptyList(), sec(NOW), messageType = MMS_TYPE_NOTIFICATION_IND)
        store.mms += m
        look()
        store.sms += Sms(1, STRANGER, "Private words", NOW + DAY)
        now = NOW + DAY
        look()

        // Two days after the notice came, the messaging app downloads the content into the notice's own row.
        m.messageType = FakeSmsStore.RETRIEVED
        m.parts = listOf(LAYOUT, words("Your parcel is at the door"))
        now = NOW + 2 * DAY
        look()

        assertEquals(listOf("Your parcel is at the door"), waitingWords())
        assertEquals(listOf(1L), store.mmsTextReads)
        assertTrue(place().pendingMms.isEmpty())
    }

    /**
     * A notice first seen hours after it came, as the permission was off meanwhile: its download that keeps the
     * notice's time is sent, although the texts read with the notice moved the newest time past it.
     */
    @Test
    fun theDownloadOfANoticeFirstSeenHoursAfterItCameIsSent() {
        choose(picked(SHORT))
        startAfter(0)
        permitted = false
        store.mms += Mms(1, SHORT, emptyList(), sec(NOW + HOUR), messageType = MMS_TYPE_NOTIFICATION_IND)
        store.sms += Sms(1, STRANGER, "Private words", NOW + 3 * HOUR)
        now = NOW + 3 * HOUR + MINUTE
        look()
        permitted = true
        look()
        assertEquals(listOf(1L), place().pendingMms.map { it.id })

        store.downloadAsNewRow(1, asId = 2, parts = listOf(LAYOUT, words("Your parcel is at the door")))
        now = NOW + 4 * HOUR
        look()

        assertEquals(listOf("Your parcel is at the door"), waitingWords())
        assertTrue(place().pendingMms.isEmpty())
    }

    @Test
    fun aPlaceSavedByAnOlderBuildTakesTheTimeOfTheLookThatReadsIt() {
        choose(picked(SHORT))
        // An older build noted no start time.
        placeFile().writeText("""{"started":true,"lastSmsId":5}""")
        store.sms += Sms(6, SHORT, "Restored from last month", NOW - 30 * DAY)
        store.sms += Sms(7, SHORT, "Paid 12.00", NOW - 1_000)

        look()

        assertEquals(listOf("Paid 12.00"), waitingWords())
        assertEquals(TextPosition(started = true, startedAt = NOW, newestAt = NOW - 1_000, lastSmsId = 7), place())

        // The time is kept: a text that came after it is sent, however much later it is read.
        store.sms += Sms(8, SHORT, "Paid 34.00", NOW + HOUR)
        now = NOW + DAY
        look()

        assertEquals(listOf("Paid 12.00", "Paid 34.00"), waitingWords())
        assertEquals(NOW, place().startedAt)
    }

    @Test
    fun aPlaceSavedByAnOlderBuildKeepsTheTimeItTookWhenTheLookFails() {
        choose(picked(SHORT))
        placeFile().writeText("""{"started":true,"lastSmsId":5}""")
        store.sms += Sms(6, SHORT, "Paid 12.00", NOW - 1_000)
        store.bodiesUnanswered = true

        assertThrows(StoreUnanswered::class.java) { look() }

        val saved = runBlocking { JsonFile(placeFile(), TextPosition.serializer()) { TextPosition() }.read() }
        assertEquals("the time is saved before anything is read", TextPosition(started = true, startedAt = NOW, lastSmsId = 5), saved)

        // The look that tries again comes hours later: the text came before it, but not before reading started.
        store.bodiesUnanswered = false
        now = NOW + 3 * HOUR
        look()

        assertEquals(listOf("Paid 12.00"), waitingWords())
        assertEquals(NOW, place().startedAt)
    }

    /** Nothing chosen is dropped because the store left the question for its words unanswered. */
    @Test
    fun noAnswerForTheWordsKeepsThePlaceAndTheNextLookSendsTheText() {
        choose(picked(SHORT))
        startAfter(0)
        store.sms += Sms(1, SHORT, "Paid 12.00", NOW - 2_000)
        store.sms += Sms(2, STRANGER, "Private words", NOW - 1_000)
        // The permission is taken away between the question for the heads and the one for the words, say.
        store.bodiesUnanswered = true

        assertThrows(StoreUnanswered::class.java) { look() }

        assertEquals("the place stays", TextPosition(started = true, startedAt = NOW), place())
        assertTrue(waiting().isEmpty())
        assertTrue("nothing was handed in, not even another sender's line", log().isEmpty())

        store.bodiesUnanswered = false
        look()

        assertEquals(listOf("Paid 12.00"), waitingWords())
        assertEquals(listOf(SHORT, STRANGER), log().map { it.label })
        assertEquals(2L, place().lastSmsId)
    }

    @Test
    fun noAnswerForAnMmsWordsKeepsThePlaceAndTheNextLookSendsIt() {
        choose(picked(SHORT))
        startAfter(0)
        store.mms += Mms(1, SHORT, listOf(LAYOUT, words("Your parcel is at the door")), sec(NOW))
        store.mmsTextsUnanswered = true

        assertThrows(StoreUnanswered::class.java) { look() }

        assertEquals("the place stays", TextPosition(started = true, startedAt = NOW), place())
        assertTrue(waiting().isEmpty())

        store.mmsTextsUnanswered = false
        look()

        assertEquals(listOf("Your parcel is at the door"), waitingWords())
        assertEquals(1L, place().lastMmsId)
        assertTrue(place().pendingMms.isEmpty())
    }

    /** The box of the tests, which can act out a key store that cannot be used just now for words that hold [failsOn]. */
    private class FlakyBox(private val inner: SecretBox = PlainSecretBox()) : SecretBox by inner {
        @Volatile
        var failsOn: String? = null

        override fun wrap(plain: ByteArray): String {
            val word = failsOn
            if (word != null && plain.toString(Charsets.UTF_8).contains(word)) throw BoxUnavailable(IllegalStateException("not now"))
            return inner.wrap(plain)
        }
    }
}
