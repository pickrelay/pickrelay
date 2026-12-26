package io.github.pickyrelay.notify

import android.app.Notification
import android.app.Person
import android.content.res.Resources
import io.github.pickyrelay.relay.Destination
import io.github.pickyrelay.relay.Event
import io.github.pickyrelay.relay.Intake
import io.github.pickyrelay.relay.Keeping
import io.github.pickyrelay.relay.KeptWords
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.Opened
import io.github.pickyrelay.relay.Reading
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.relay.Skip
import io.github.pickyrelay.security.PlainSecretBox
import io.github.pickyrelay.security.unwrapString
import io.github.pickyrelay.store.JsonFile
import io.github.pickyrelay.store.LogResult
import io.github.pickyrelay.store.RelayDb
import io.github.pickyrelay.store.StoreJson
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

/**
 * Notifications whose words Android hid from this reader (Android 15 and later): Android's copy carries its own line in
 * place of the words, and that line is the only sign. The tests run as Android 15 with Android's own resources, so the
 * line is the real one. A hidden notification is never dropped: it is sent or kept, marked, and without the words.
 */
@RunWith(RobolectricTestRunner::class)
class RedactionTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val app = RuntimeEnvironment.getApplication()
    private val box = PlainSecretBox()
    private val db = RelayDb(app, box, null)
    private lateinit var settings: JsonFile<Settings>
    private lateinit var engine: NotificationEngine
    private var events = 0

    /** Android's line, as this phone writes it. */
    private val line = systemLine()

    @Before
    fun setUp() {
        settings = JsonFile(File(tmp.root, "settings.json"), Settings.serializer()) { Settings() }
        val position = JsonFile(File(tmp.root, "app-read.json"), AppPosition.serializer()) { AppPosition() }
        val intake = Intake(
            db, settings, box, wake = {}, clock = { NOW }, zone = { ZoneOffset.UTC },
            newId = { "E" + events++ },
        )
        engine = NotificationEngine(intake, position, clock = { NOW })
    }

    @After
    fun close() = db.close()

    // ── the line ──

    @Test
    fun androidsLineIsKnownOnThisPhone() {
        // The English line of Android 15. Android writes it in the phone's language; this test phone has no other.
        assertEquals("Sensitive notification content hidden", line)
        assertEquals(setOf(line), Redaction.lines(app))
    }

    @Test
    fun onlyAndroidsLineItselfMeansTheWordsWereHidden() {
        assertTrue(Redaction.hidden(app, line))
        assertTrue(Redaction.hidden(app, "  $line\n"))
        // Words around it, or other words, are what the app said.
        assertFalse(Redaction.hidden(app, "Your code: $line"))
        assertFalse(Redaction.hidden(app, "Your code is 123456"))
        assertFalse(Redaction.hidden(app, line.uppercase()))
        assertFalse(Redaction.hidden(app, ""))
        assertFalse(Redaction.hidden(app, " "))
        assertFalse(Redaction.hidden(app, null))
    }

    @Test
    fun theFirstTextThatIsTheLineIsGiven() {
        assertEquals(line, Redaction.line(app, null, "Paid 73.00 to Example Shop", line))
        // As it was given: only the check leaves the spaces at the ends aside.
        assertEquals(" $line ", Redaction.line(app, " $line ", line))
        assertNull(Redaction.line(app, "Paid 73.00 to Example Shop", "Your code is 123456"))
        assertNull(Redaction.line(app, null, " "))
        assertNull(Redaction.line(app))
    }

    @Test
    fun linesAreComparedWithoutTheSpacesAtTheEnds() {
        val lines = setOf("Hidden by the phone")
        assertTrue(Redaction.matches("Hidden by the phone", lines))
        assertTrue(Redaction.matches(" Hidden by the phone \n", lines))
        assertFalse(Redaction.matches("hidden by the phone", lines))
        assertFalse(Redaction.matches("Hidden by the phone, really", lines))
        assertFalse(Redaction.matches(null, lines))
        assertFalse(Redaction.matches("", setOf("")))
        // A phone that has no line: nothing counts as hidden.
        assertFalse(Redaction.matches("Hidden by the phone", emptySet()))
    }

    // ── opening a hidden copy ──

    @Test
    fun aHiddenCopyGivesAndroidsLineAndNeverTheOldWords() {
        // Where Android leaves the expanded text out of the hiding, its copy still carries the old one. The text shown
        // is always the line, and that decides.
        val o = NotificationWords.open(app, hiddenCopy())
        assertEquals("Example Bank", o.title)
        assertEquals(line, o.text)
        assertTrue(o.redacted)
        // The copy keeps the notification's own time.
        assertEquals(T0, o.shownAt)
    }

    @Test
    fun aHiddenConversationGivesAndroidsLine() {
        // Android's copy of a conversation: one message, the line, from a person without a name.
        val nobody = Person.Builder().setName("").build()
        val copy = notification {
            setContentTitle("Example Chat")
            setContentText(line)
            setStyle(Notification.MessagingStyle(nobody).addMessage(line, T0, nobody))
        }
        val o = NotificationWords.open(app, copy)
        assertEquals(line, o.text)
        assertTrue(o.redacted)
    }

    @Test
    fun wordsThatOnlySpeakOfHidingAreNotHidden() {
        val o = NotificationWords.open(app, notification { setContentTitle("Example Bank"); setContentText("$line by Example Bank") })
        assertEquals("$line by Example Bank", o.text)
        assertFalse(o.redacted)
    }

    // ── what happens to it ──

    @Test
    fun aChosenAppsHiddenNotificationIsSentWithoutItsText() = runBlocking<Unit> {
        choose(Settings(apps = Reading(Mode.PICKED, setOf(BANK)), destination = SERVER))
        assertEquals(Taken.TO_SEND, engine.onPosted(postedFrom(BANK, hiddenCopy())))
        val body = waitingBodies().single()
        assertFalse(body, body.contains("123456"))
        val raw = Json.decodeFromString(Event.serializer(), body).raw!!
        assertEquals(BANK, raw.app)
        assertEquals("Example Bank", raw.title)
        assertNull(raw.text)
        assertTrue(raw.redacted)
        val logLine = db.recentLog(10).single()
        assertEquals(LogResult.WAITING, logLine.result)
        assertTrue(logLine.redacted)
    }

    @Test
    fun aKeptHiddenNotificationKeepsOnlyAndroidsLine() = runBlocking<Unit> {
        // Kept, not chosen to be sent: the line is kept and marked, the old words never.
        choose(Settings(keep = Keeping(on = true), destination = SERVER))
        assertEquals(Taken.KEPT, engine.onPosted(postedFrom(BANK, hiddenCopy())))
        val kept = db.keptOf(BANK, 10).single()
        assertTrue(kept.redacted)
        val words = box.unwrapString(kept.box)!!
        assertFalse(words, words.contains("123456"))
        assertEquals(KeptWords("Example Bank", line), StoreJson.decodeFromString(KeptWords.serializer(), words))
        val logLine = db.recentLog(10).single()
        assertEquals(LogResult.NOT_SENT, logLine.result)
        assertEquals(Skip.HIDDEN.name, logLine.reason)
        assertTrue(logLine.redacted)
        assertTrue(waitingBodies().isEmpty())
    }

    @Test
    fun twoHiddenAlertsOfOneAppBothReachTheServer() = runBlocking<Unit> {
        // Every hidden copy of an app shows the same title and line, so only each alert's own time tells two apart:
        // a second code is not taken for the first one shown again.
        choose(Settings(apps = Reading(Mode.PICKED, setOf(BANK)), destination = SERVER))
        val first = hidden(BANK, key = "bank|code", at = T0, shownAt = T0)
        assertEquals(Taken.TO_SEND, engine.onPosted(first))
        engine.onPosted(first)
        engine.onPosted(hidden(BANK, key = "bank|code", at = T0 + MINUTE, shownAt = T0 + MINUTE))
        val sent = waitingBodies().map { Json.decodeFromString(Event.serializer(), it).raw!! }
        assertEquals(2, sent.size)
        assertTrue(sent.all { it.redacted && it.text == null })
    }

    @Test
    fun aHiddenConversationShownAgainIsTakenOnce() = runBlocking<Unit> {
        // Android makes its copy anew each time it hands a conversation to the reader, and stamps the one message with
        // the time it made the copy. The notification's own time stays as it was: that one tells the same alert shown
        // again from a new one, not the message's.
        choose(Settings(apps = Reading(Mode.PICKED, setOf(CHAT)), destination = SERVER))
        val nobody = Person.Builder().setName("").build()
        val copyMadeAt = { madeAt: Long ->
            notification {
                setContentTitle("Example Chat")
                setContentText(line)
                setWhen(T0)
                setStyle(Notification.MessagingStyle(nobody).addMessage(line, madeAt, nobody))
            }
        }
        val first = copyMadeAt(T0 + MINUTE)
        val again = copyMadeAt(T0 + 2 * MINUTE)
        assertEquals(T0, NotificationWords.open(app, first).shownAt)
        assertEquals(T0, NotificationWords.open(app, again).shownAt)
        assertEquals(Taken.TO_SEND, engine.onPosted(postedFrom(CHAT, first)))
        assertEquals(Taken.NOTHING, engine.onPosted(postedFrom(CHAT, again)))
        assertEquals(1, waitingBodies().size)
    }

    // ── helpers ──

    private suspend fun choose(s: Settings) {
        settings.update { s }
    }

    /** The bodies waiting to be sent, unwrapped, oldest first. */
    private fun waitingBodies(): List<String> = db.due(Long.MAX_VALUE, 100).map { box.unwrapString(it.body)!! }

    private fun notification(build: Notification.Builder.() -> Unit): Notification =
        Notification.Builder(app, CHANNEL).apply(build).build()

    /**
     * Android's copy of a notification with a one-time code, for a reader it does not trust: the app's name as the
     * title and the line as the text, with the old expanded text still in it.
     */
    private fun hiddenCopy(): Notification = notification {
        setContentTitle("Example Bank")
        setContentText(line)
        setWhen(T0)
        setStyle(Notification.BigTextStyle().bigText("Your code is 123456"))
    }

    /** A notification made by Android's builder, as the reader hands it to the engine. */
    private fun postedFrom(pkg: String, n: Notification) =
        Posted(pkg, "$pkg|1", T0, NotificationWords.ongoing(n), n.category) { NotificationWords.open(app, n) }

    /** A hidden copy as the reader opens it, at its own time [shownAt]. */
    private fun hidden(pkg: String, key: String, at: Long, shownAt: Long) =
        Posted(pkg, key, at, false, null) { Opened("Example Bank", line, redacted = true, shownAt = shownAt) }

    /** Android's own line, found by its name as [Redaction] finds it. */
    private fun systemLine(): String {
        val system = Resources.getSystem()
        return system.getString(system.getIdentifier("redacted_notification_message", "string", "android"))
    }

    private companion object {
        const val NOW = 1_797_639_247_000L
        const val MINUTE = 60_000L
        const val T0 = NOW - 10 * MINUTE
        const val CHANNEL = "alerts"
        const val BANK = "com.example.bank"
        const val CHAT = "com.example.chat"
        val SERVER = Destination("https://example.com/hook")
    }
}
