package io.github.pickyrelay.relay

import android.database.sqlite.SQLiteConstraintException
import io.github.pickyrelay.security.BoxUnavailable
import io.github.pickyrelay.security.PlainSecretBox
import io.github.pickyrelay.security.SecretBox
import io.github.pickyrelay.security.unwrapString
import io.github.pickyrelay.store.JsonFile
import io.github.pickyrelay.store.LogResult
import io.github.pickyrelay.store.LogRow
import io.github.pickyrelay.store.RelayDb
import io.github.pickyrelay.store.Seen
import io.github.pickyrelay.store.StoreJson
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class IntakeTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var db: RelayDb
    private lateinit var settings: JsonFile<Settings>
    private lateinit var intake: Intake
    private val box = FlakyBox()
    private var wakes = 0
    private var keptCalls = 0
    private var now = 1_797_639_247_000L
    private var ids = 0
    private val server = Destination("https://example.com/hook")
    private val day = 24L * 60 * 60 * 1000

    @Before
    fun setUp() {
        db = RelayDb(RuntimeEnvironment.getApplication(), box, null)
        settings = JsonFile(File(tmp.root, "settings.json"), Settings.serializer()) { Settings() }
        intake = Intake(
            db, settings, box, wake = { wakes++ }, clock = { now }, zone = { ZoneOffset.UTC },
            newId = { "01JF8M30000000000000000" + (100 + ids++) }, kept = { keptCalls++ },
        )
    }

    @After
    fun close() = db.close()

    private fun choose(s: Settings) = runBlocking { settings.update { s } }

    private fun text(id: Long, from: String?, body: String?, chosen: Boolean = body != null, mms: Boolean = false, at: Long = now) =
        TextHandIn(mms = mms, id = id, from = from, receivedAt = at, chosen = chosen, body = body)

    private fun waitingBodies() = db.due(Long.MAX_VALUE, 100).map { Json.parseToJsonElement(box.unwrapString(it.body)!!).jsonObject }

    private fun raw(body: JsonObject) = body.getValue("raw").jsonObject

    private fun waitingTexts() = waitingBodies().map { raw(it).getValue("text").jsonPrimitive.content }

    private fun dueTimes() = db.due(Long.MAX_VALUE, 100).map { it.nextAt }

    private fun keptWords(app: String) =
        db.keptOf(app, 100).map { StoreJson.decodeFromString(KeptWords.serializer(), box.unwrapString(it.box)!!) }

    private suspend fun music(words: String, d: Decision) =
        intake.appOpened("com.example.music", "k", now, true, Opened("Song", words, false), d)

    // ── texts ──

    @Test
    fun aTextFromAChosenSenderWaitsToBeSent() = runBlocking {
        choose(Settings(texts = Reading(Mode.PICKED, setOf("1588-0000")), destination = server))
        intake.texts(listOf(text(1, "15880000", "Paid 50.00")))
        val raw = raw(waitingBodies().single())
        assertEquals("sms", raw.getValue("source").jsonPrimitive.content)
        assertEquals("15880000", raw.getValue("from").jsonPrimitive.content)
        assertEquals("Paid 50.00", raw.getValue("text").jsonPrimitive.content)
        val line = db.recentLog(10).single()
        assertEquals(LogResult.WAITING, line.result)
        assertEquals("15880000", line.label)
        assertEquals(Intake.VIA_TEXT, line.via)
        assertEquals(1, wakes)
        assertEquals("nothing kept, no tidy booked", 0, keptCalls)
    }

    @Test
    fun aTextFromAnotherSenderIsOnlyListed() = runBlocking {
        choose(Settings(texts = Reading(Mode.PICKED, setOf("1588-0000")), destination = server))
        intake.texts(listOf(text(1, "01012345678", null)))
        val line = db.recentLog(10).single()
        assertEquals(LogResult.NOT_SENT, line.result)
        assertEquals(Skip.NOT_SENDER.name, line.reason)
        assertEquals("01012345678", line.label)
        assertTrue(waitingBodies().isEmpty())
        assertEquals(0, wakes)
    }

    @Test
    fun aChosenTextWithoutAServerIsOnlyListed() = runBlocking {
        choose(Settings(texts = Reading(Mode.ALL)))
        // Not opened, as the reader does without a server; and opened, but the server was taken away meanwhile.
        intake.texts(listOf(text(1, "15880000", null, chosen = true), text(2, "15880000", "Paid 50.00")))
        assertEquals(listOf(Skip.NO_DESTINATION.name, Skip.NO_DESTINATION.name), db.recentLog(10).map { it.reason })
        assertEquals(listOf(LogResult.NOT_SENT, LogResult.NOT_SENT), db.recentLog(10).map { it.result })
        assertTrue(waitingBodies().isEmpty())
        assertEquals(0, wakes)
    }

    @Test
    fun aTextHandedInAgainIsNotSentAgain() = runBlocking {
        choose(Settings(texts = Reading(Mode.ALL), destination = server))
        val first = text(7, "15880000", "Paid 50.00")
        intake.texts(listOf(first))
        // The same look again (its place was not saved, or the phone started again): nothing new.
        intake.texts(listOf(first))
        assertEquals(1, waitingBodies().size)
        assertEquals(1, db.recentLog(10).size)
        assertEquals(1, wakes)

        // Other texts: another time, the phone's other table, another id.
        intake.texts(listOf(first.copy(receivedAt = now + 1), first.copy(mms = true), first.copy(id = 8)))
        assertEquals(4, waitingBodies().size)
        assertEquals(4, db.recentLog(10).size)
        assertEquals(2, wakes)

        // A text that is only listed is listed once.
        val other = text(9, "01012345678", null)
        intake.texts(listOf(other))
        intake.texts(listOf(other))
        assertEquals(1, db.recentLog(10).count { it.reason == Skip.NOT_SENDER.name })
        assertEquals(2, wakes)
    }

    @Test
    fun theSenderIsWokenOncePerLook() = runBlocking {
        choose(Settings(texts = Reading(Mode.ALL), destination = server))
        intake.texts((1L..5L).map { text(it, "15880000", "Paid $it.00", at = now + it) })
        assertEquals(listOf("Paid 1.00", "Paid 2.00", "Paid 3.00", "Paid 4.00", "Paid 5.00"), waitingTexts())
        assertEquals(1, wakes)
        intake.texts(emptyList())
        intake.texts(listOf(text(6, "01012345678", null)))
        assertEquals("nothing new on the list", 1, wakes)
    }

    @Test
    fun aLookThatFailsHalfwayIsHandedInAgainWithoutSendingTwice() {
        choose(Settings(texts = Reading(Mode.ALL), destination = server))
        val look = listOf(text(1, "15880000", "Paid 1.00"), text(2, "15880000", "Paid 2.00"), text(3, "15880000", "Paid 3.00"))
        box.failsOn = { it.contains("Paid 2.00") }
        assertThrows(BoxUnavailable::class.java) { runBlocking { intake.texts(look) } }
        assertEquals(listOf("Paid 1.00"), waitingTexts())
        assertEquals("the sender is woken for the first one", 1, wakes)

        // The reader did not save its place, so the same look comes again.
        box.failsOn = { false }
        runBlocking { intake.texts(look) }
        assertEquals(listOf("Paid 1.00", "Paid 2.00", "Paid 3.00"), waitingTexts())
        assertEquals(3, db.recentLog(10).size)
        assertEquals(2, wakes)
    }

    // ── app notifications ──

    @Test
    fun theSameNotificationShownAgainIsTakenOnce() = runBlocking {
        val s = Settings(apps = Reading(Mode.PICKED, setOf("com.example.bank")), destination = server)
        choose(s)
        val d = Chooser.forApp(s, "com.example.bank")
        val paid = Opened("Bank", "Paid 5.00", false, shownAt = now)
        assertEquals(Intake.Took(queued = true, kept = false), intake.appOpened("com.example.bank", "k1", now, false, paid, d))
        // Shown again: the reader came back, or the app posted it again without a change. Nothing new is on the list.
        assertEquals(Intake.Took(queued = false, kept = false), intake.appOpened("com.example.bank", "k1", now + 1, false, paid, d))
        assertEquals(1, waitingBodies().size)
        assertEquals(
            Intake.Took(queued = true, kept = false),
            intake.appOpened("com.example.bank", "k1", now + 2, false, paid.copy(text = "Paid 7.00"), d),
        )
        assertEquals(2, waitingBodies().size)
        assertEquals(2, db.recentLog(10).size)
        assertEquals(2, wakes)
        assertEquals("nothing kept, no tidy booked", 0, keptCalls)
    }

    @Test
    fun aNewAlertWithTheSameWordsIsTaken() = runBlocking {
        val s = Settings(apps = Reading(Mode.PICKED, setOf("com.example.bank")), destination = server)
        choose(s)
        val d = Chooser.forApp(s, "com.example.bank")
        val paid = Opened("Bank", "Paid 5.00", false, shownAt = now)
        intake.appOpened("com.example.bank", "k1", now, false, paid, d)
        now += 60_000
        // The same payment again a minute later, under the same key: a new alert, with its own time.
        intake.appOpened("com.example.bank", "k1", now, false, paid.copy(shownAt = now), d)
        assertEquals(listOf("Paid 5.00", "Paid 5.00"), waitingTexts())
        assertEquals(2, db.recentLog(10).size)
    }

    @Test
    fun aNotificationThatKeepsChangingIsSentAtMostOnceAMinute() = runBlocking {
        val s = Settings(apps = Reading(Mode.ALL), keep = Keeping(on = true), destination = server)
        choose(s)
        val d = Chooser.forApp(s, "com.example.music")
        val start = now

        assertEquals(Intake.Took(queued = true, kept = true), music("One", d))
        assertEquals(listOf("One"), waitingTexts())
        assertEquals(listOf(0L), dueTimes())

        // Changed within the minute: it waits as the last look, and goes when the minute is over.
        now = start + 10_000
        assertEquals(Intake.Took(queued = true, kept = true), music("Two", d))
        assertEquals(listOf("One", "Two"), waitingTexts())
        assertEquals(listOf(0L, start + 60_000), dueTimes())
        assertEquals(2, wakes)

        // Changed again: it takes the place of the last look, which keeps its turn and its log line. Kept, but nothing
        // new is on the list.
        now = start + 20_000
        assertEquals(Intake.Took(queued = false, kept = true), music("Three", d))
        assertEquals(listOf("One", "Three"), waitingTexts())
        assertEquals(listOf(0L, start + 60_000), dueTimes())
        assertEquals(2, db.recentLog(10).size)
        assertEquals(2, wakes)

        // Both went. A change within a minute of the last send waits for the next minute.
        db.due(Long.MAX_VALUE, 100).forEach { db.removeFromOutbox(it.id) }
        now = start + 70_000
        music("Four", d)
        assertEquals(listOf("Four"), waitingTexts())
        assertEquals(listOf(start + 120_000), dueTimes())
        assertEquals(3, wakes)

        // A change after a quiet minute goes at once.
        db.due(Long.MAX_VALUE, 100).forEach { db.removeFromOutbox(it.id) }
        now = start + 200_000
        music("Five", d)
        assertEquals(listOf("Five"), waitingTexts())
        assertEquals(listOf(0L), dueTimes())
        assertEquals(4, db.recentLog(10).size)

        // Kept as its last look only.
        assertEquals(listOf(KeptWords("Song", "Five")), keptWords("com.example.music"))
    }

    @Test
    fun aFinalNoticeTakesThePlaceOfTheChangeThatWaitsAndGoesAtOnce() = runBlocking {
        val s = Settings(apps = Reading(Mode.ALL), destination = server)
        choose(s)
        val app = "com.example.download"
        val d = Chooser.forApp(s, app)
        val start = now
        suspend fun progress(words: String) = intake.appOpened(app, "dl", now, true, Opened("Download", words, false), d)

        assertEquals(Intake.Took(queued = true, kept = false), progress("50%"))
        // It went.
        db.due(Long.MAX_VALUE, 100).forEach { db.removeFromOutbox(it.id) }
        db.logSent(db.recentLog(10).single().id, now, 0, 1)
        // Changed within the minute: it waits for the minute.
        now = start + 10_000
        assertEquals(Intake.Took(queued = true, kept = false), progress("80%"))
        assertEquals(listOf(start + 60_000), dueTimes())

        // Done: the app's final notice under the same key, no longer ongoing. It goes at once, and the change that
        // waited never goes after it.
        now = start + 20_000
        val done = intake.appOpened(app, "dl", now, false, Opened("Download", "Done", false), d)
        assertEquals(Intake.Took(queued = true, kept = false), done)
        assertEquals(listOf("Done"), waitingTexts())
        assertEquals(listOf(0L), dueTimes())
        // One line in the log for the change that waited and the final notice.
        val lines = db.recentLog(10)
        assertEquals(2, lines.size)
        assertEquals(db.due(Long.MAX_VALUE, 100).single().eventId, lines.single { it.result == LogResult.WAITING }.eventId)
        assertEquals(3, wakes)
    }

    @Test
    fun aLastSendNotedBeforeTheClockWasSetBackHoldsNothingBack() = runBlocking {
        val s = Settings(apps = Reading(Mode.ALL), destination = server)
        choose(s)
        val d = Chooser.forApp(s, "com.example.music")

        assertEquals(Intake.Took(queued = true, kept = false), music("One", d))
        db.due(Long.MAX_VALUE, 100).forEach { db.removeFromOutbox(it.id) }
        // The phone's clock is set back a day: its last send is noted a day ahead. A change goes at once.
        now -= day
        assertEquals(Intake.Took(queued = true, kept = false), music("Two", d))
        assertEquals(listOf(0L), dueTimes())
        db.due(Long.MAX_VALUE, 100).forEach { db.removeFromOutbox(it.id) }
        // The minute counts from that send, on the clock as it is now.
        now += 10_000
        assertEquals(Intake.Took(queued = true, kept = false), music("Three", d))
        assertEquals(listOf(now - 10_000 + 60_000), dueTimes())
    }

    @Test
    fun keepingOpensOtherAppsButDoesNotSendThem() = runBlocking {
        val s = Settings(apps = Reading(Mode.PICKED, setOf("com.example.bank")), keep = Keeping(on = true), destination = server)
        choose(s)
        val keptOnly = Intake.Took(queued = false, kept = true)
        assertEquals(
            keptOnly,
            intake.appOpened("com.example.game", "g", now, false, Opened("Game", "Come back!", false), Chooser.forApp(s, "com.example.game")),
        )
        assertEquals(
            keptOnly,
            intake.appOpened("com.example.chat", "c", now, false, Opened("Chat", "hidden", true), Chooser.forApp(s, "com.example.chat")),
        )
        assertTrue(waitingBodies().isEmpty())
        assertEquals(listOf(Skip.HIDDEN.name, Skip.NOT_APP.name), db.recentLog(10).sortedBy { it.label }.map { it.reason })
        assertEquals(listOf(KeptWords("Game", "Come back!")), keptWords("com.example.game"))
        assertTrue(db.keptOf("com.example.chat", 10).single().redacted)
        assertEquals(0, wakes)
    }

    @Test
    fun aHiddenNotificationOfAChosenAppGoesWithoutItsText() = runBlocking {
        val s = Settings(apps = Reading(Mode.PICKED, setOf("com.example.chat")), destination = server)
        choose(s)
        val hidden = Opened("Chat", "Sensitive notification content hidden", true)
        intake.appOpened("com.example.chat", "c", now, false, hidden, Chooser.forApp(s, "com.example.chat"))
        val raw = raw(waitingBodies().single())
        assertEquals("null", raw.getValue("text").toString())
        assertEquals("true", raw.getValue("redacted").toString())
        assertTrue(db.recentLog(10).single().redacted)
    }

    @Test
    fun appsNotChosenAreListedWithoutOpening() = runBlocking {
        intake.appNotChosen("com.example.game", now)
        val line = db.recentLog(10).single()
        assertEquals(Skip.NOT_APP.name, line.reason)
        assertEquals("com.example.game", line.label)
        assertEquals(Intake.VIA_APP, line.via)
        assertTrue(db.keptOf("com.example.game", 10).isEmpty())
    }

    @Test
    fun aChosenAppWithoutAServerIsListedAsSuch() = runBlocking {
        val s = Settings(apps = Reading(Mode.PICKED, setOf("com.example.bank")))
        choose(s)
        // Neither sent nor kept: listed with the reason the reader gives, or the one Intake finds.
        intake.appNotChosen("com.example.bank", now, Skip.NO_DESTINATION)
        assertEquals(
            Intake.Took(queued = false, kept = false),
            intake.appOpened("com.example.bank", "k1", now + 1, false, Opened("Bank", "Paid 5.00", false), Chooser.forApp(s, "com.example.bank")),
        )
        assertEquals(listOf(Skip.NO_DESTINATION.name, Skip.NO_DESTINATION.name), db.recentLog(10).map { it.reason })
        assertTrue(waitingBodies().isEmpty())
        assertNull("it was not looked at", db.seen("com.example.bank", "k1"))

        // Kept, it is listed for the same reason.
        val keeping = s.copy(keep = Keeping(on = true))
        choose(keeping)
        intake.appOpened("com.example.bank", "k2", now + 2, false, Opened("Bank", "Paid 6.00", false), Chooser.forApp(keeping, "com.example.bank"))
        assertEquals(Skip.NO_DESTINATION.name, db.recentLog(10).first().reason)
        assertEquals(listOf(KeptWords("Bank", "Paid 6.00")), keptWords("com.example.bank"))
        assertEquals(0, wakes)
    }

    @Test
    fun aLookThatCouldNotBeWrittenIsTakenWhenItComesAgain() {
        val s = Settings(apps = Reading(Mode.ALL), keep = Keeping(on = true), destination = server)
        choose(s)
        val d = Chooser.forApp(s, "com.example.bank")
        val paid = Opened("Bank", "Paid 5.00", false, shownAt = now)
        box.failsOn = { true }
        assertThrows(BoxUnavailable::class.java) { runBlocking { intake.appOpened("com.example.bank", "k1", now, false, paid, d) } }
        assertNull("not noted as seen", db.seen("com.example.bank", "k1"))
        assertEquals(0, db.keptCount())
        assertTrue(db.recentLog(10).isEmpty())
        assertTrue(waitingBodies().isEmpty())
        assertEquals(0, wakes)

        box.failsOn = { false }
        runBlocking { intake.appOpened("com.example.bank", "k1", now, false, paid, d) }
        assertEquals(listOf("Paid 5.00"), waitingTexts())
        assertEquals(1, db.keptCount())
        assertEquals(1, db.recentLog(10).size)
        assertEquals(1, wakes)
    }

    @Test
    fun aLookThatFailsHalfwayLeavesNothingHalfWritten() {
        val s = Settings(apps = Reading(Mode.ALL), keep = Keeping(on = true), destination = server)
        choose(s)
        val d = Chooser.forApp(s, "com.example.bank")
        runBlocking { intake.appOpened("com.example.bank", "k1", now, false, Opened("Bank", "Paid 5.00", false, now), d) }
        // The next look gets the same event id, so its last write fails.
        ids = 0
        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking { intake.appOpened("com.example.bank", "k2", now + 1, false, Opened("Bank", "Paid 6.00", false, now + 1), d) }
        }
        assertNull("not noted as seen", db.seen("com.example.bank", "k2"))
        assertEquals(1, db.keptCount())
        assertEquals(1, db.recentLog(10).size)
        assertEquals(listOf("Paid 5.00"), waitingTexts())
        assertEquals(1, wakes)
    }

    // ── tidying ──

    @Test
    fun tidyDeletesWhatIsOlderThanTheChosenDays() = runBlocking {
        choose(Settings(keep = Keeping(on = true, days = 1)))
        db.keep("com.example.a", null, now - 2 * day, "p:AA==", false, false)
        db.keep("com.example.a", null, now - day / 2, "p:AA==", false, false)
        db.saw("com.example.a", "old", "d1", now - 3 * day, null)
        db.saw("com.example.a", "new", "d2", now - day, null)
        val listed = LogRow(at = now, via = Intake.VIA_TEXT, label = "15880000", result = LogResult.NOT_SENT, reason = Skip.NOT_SENDER.name)
        db.handText("old", now - 8 * day, listed, null)
        db.handText("new", now - 6 * day, listed, null)
        intake.tidy()
        assertEquals(1, db.keptOf("com.example.a", 10).size)
        assertNull(db.seen("com.example.a", "old"))
        assertEquals(Seen("d2", null), db.seen("com.example.a", "new"))
        assertFalse(db.wasHanded("old"))
        assertTrue(db.wasHanded("new"))

        // Kept until the person deletes them; the rest still goes.
        choose(Settings(keep = Keeping(on = true, days = null)))
        now += 100 * day
        intake.tidy()
        assertEquals(1, db.keptOf("com.example.a", 10).size)
        assertNull(db.seen("com.example.a", "new"))
        assertFalse(db.wasHanded("new"))
    }

    @Test
    fun keepingBooksTheDailyTidyOnceAndTidiesWithinTheHour() = runBlocking {
        // No server: notifications are only kept, and nothing ever wakes the sender.
        val s = Settings(apps = Reading(Mode.ALL), keep = Keeping(on = true, days = 1))
        choose(s)
        val d = Chooser.forApp(s, "com.example.chat")
        db.keep("com.example.old", null, now - 2 * day, "p:AA==", false, false)
        intake.appOpened("com.example.chat", "c1", now, false, Opened("Chat", "Hi", false, now), d)
        assertEquals("the daily tidy is booked", 1, keptCalls)
        assertTrue("what is past its days goes at once", db.keptOf("com.example.old", 10).isEmpty())

        db.keep("com.example.old", null, now - 2 * day, "p:AA==", false, false)
        now += 30 * 60 * 1000
        intake.appOpened("com.example.chat", "c2", now, false, Opened("Chat", "Hello", false, now), d)
        assertEquals("booked once", 1, keptCalls)
        assertEquals("not tidied again within the hour", 1, db.keptOf("com.example.old", 10).size)

        now += 31 * 60 * 1000
        intake.appOpened("com.example.chat", "c3", now, false, Opened("Chat", "Hey", false, now), d)
        assertEquals(1, keptCalls)
        assertTrue("tidied again after the hour", db.keptOf("com.example.old", 10).isEmpty())
        assertEquals(3, db.keptOf("com.example.chat", 10).size)
        assertEquals(0, wakes)
    }

    @Test
    fun theDailyTidyStopsOnceNothingIsKeptAndTheNextThingKeptBooksItAgain() = runBlocking {
        val s = Settings(apps = Reading(Mode.ALL), keep = Keeping(on = true, days = 1))
        choose(s)
        val d = Chooser.forApp(s, "com.example.chat")
        var stops = 0
        intake.appOpened("com.example.chat", "c1", now, false, Opened("Chat", "Hi", false, now), d)
        assertEquals(1, keptCalls)

        assertFalse("keeping is on", intake.stopTidyWhenIdle { stops++ })
        choose(s.copy(keep = Keeping(on = false, days = 1)))
        assertFalse("keeping is off, but one is still kept", intake.stopTidyWhenIdle { stops++ })
        assertEquals(0, stops)

        // Its day is over: it goes, and with nothing kept the daily tidy stops.
        now += 2 * day
        intake.tidy()
        assertEquals(0, db.keptCount())
        assertTrue(intake.stopTidyWhenIdle { stops++ })
        assertEquals(1, stops)

        // Keeping is turned on again while the app still runs: the next thing kept books the tidy again, once.
        choose(s)
        intake.appOpened("com.example.chat", "c2", now, false, Opened("Chat", "Hello", false, now), d)
        intake.appOpened("com.example.chat", "c3", now + 1, false, Opened("Chat", "Hey", false, now + 1), d)
        assertEquals(2, keptCalls)
        assertEquals(2, db.keptCount())
    }

    @Test
    fun aBookingThatFailedIsTriedAgainWithTheNextThingKept() = runBlocking {
        val s = Settings(apps = Reading(Mode.ALL), keep = Keeping(on = true))
        choose(s)
        val d = Chooser.forApp(s, "com.example.chat")
        var tries = 0
        val booking = Intake(
            db, settings, box, wake = { wakes++ }, clock = { now }, zone = { ZoneOffset.UTC },
            kept = {
                tries++
                if (tries == 1) throw IllegalStateException("not now")
            },
        )
        booking.appOpened("com.example.chat", "c1", now, false, Opened("Chat", "Hi", false, now), d)
        assertEquals("kept, even though the tidy could not be booked", 1, db.keptCount())
        booking.appOpened("com.example.chat", "c2", now + 1, false, Opened("Chat", "Hello", false, now + 1), d)
        booking.appOpened("com.example.chat", "c3", now + 2, false, Opened("Chat", "Hey", false, now + 2), d)
        assertEquals("tried again once, then booked", 2, tries)
        assertEquals(3, db.keptCount())
    }
}

/** A box that acts like a key store that cannot be used just now, when it wraps what [failsOn] names. */
private class FlakyBox(private val inner: PlainSecretBox = PlainSecretBox()) : SecretBox by inner {
    @Volatile
    var failsOn: (String) -> Boolean = { false }

    override fun wrap(plain: ByteArray): String {
        if (failsOn(plain.toString(Charsets.UTF_8))) throw BoxUnavailable(IllegalStateException("not now"))
        return inner.wrap(plain)
    }
}
