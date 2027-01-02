package io.github.pickyrelay.alive

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import io.github.pickyrelay.R
import io.github.pickyrelay.relay.Destination
import io.github.pickyrelay.relay.Keeping
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.Reading
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.send.Fail
import io.github.pickyrelay.send.LastFail
import io.github.pickyrelay.send.SERVER_STUCK_MS
import io.github.pickyrelay.send.SendStatus
import io.github.pickyrelay.ui.screens.failTitleText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.util.Locale

/**
 * The one line of the quiet notification (design §25, and the note of `quiet_on` in the table of screen texts):
 * usually that what the person chose is sent, and what the person should know first in the order that was decided: a
 * reading permission that is off, why the server takes nothing, a recipe that would read more, paused. Every line is a
 * text home shows too. Both editions run these tests.
 */
@RunWith(RobolectricTestRunner::class)
class QuietLineTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val server = Destination("https://example.com/hook")
    private val reading = Settings(apps = Reading(Mode.ALL), destination = server)
    private val late = T0 + 11 * MINUTE

    private fun plain(@StringRes text: Int): QuietLine = QuietLine.Plain(text)

    private fun failing(since: Long = T0, fail: Fail = Fail.SILENT, code: Int? = null) =
        SendStatus(failingSince = since, last = LastFail(at = since, fail = fail, code = code))

    private fun line(
        settings: Settings = reading,
        missingTexts: Boolean = false,
        missingApps: Boolean = false,
        status: SendStatus? = SendStatus(),
        waiting: Int = 0,
        asks: Int = 0,
        now: Long = late,
    ): QuietLine = QuietLine.of(QuietLine.Facts(settings, missingTexts, missingApps, status, waiting, asks, now))

    private fun inLanguage(tag: String): Context =
        app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) })

    private val english: Context by lazy { inLanguage("en-US") }
    private val korean: Context by lazy { inLanguage("ko-KR") }

    // ── which line ──

    @Test
    fun usuallyItSaysThatWhatWasChosenIsSent() {
        assertEquals(QuietLine.USUAL, line())
        assertEquals(plain(R.string.quiet_on), QuietLine.USUAL)
        assertEquals("sending works", QuietLine.USUAL, line(status = SendStatus(lastOkAt = late - MINUTE)))
        assertEquals("how sending went cannot be read just now", QuietLine.USUAL, line(status = null))
    }

    @Test
    fun withoutAServerItSaysThatAlertsStayOnThisPhone() {
        val kept = Settings(apps = Reading(Mode.ALL), keep = Keeping(on = true))
        assertEquals(plain(R.string.home_no_dest), line(kept))
        assertEquals("paused comes first", plain(R.string.home_paused), line(kept.copy(paused = true)))
    }

    @Test
    fun withoutAServerNothingIsSaidToBeKeptWhileKeepingIsOff() {
        val nothing = Settings(apps = Reading(Mode.ALL))
        assertFalse("keeping starts turned off", nothing.keep.on)
        assertEquals(plain(R.string.one_nothing), line(nothing))
        assertEquals("paused comes first", plain(R.string.home_paused), line(nothing.copy(paused = true)))
        // With a server it makes no difference: what was chosen is sent.
        assertEquals(QuietLine.USUAL, line(nothing.copy(destination = server)))
    }

    @Test
    fun whatThePersonShouldKnowFirstComesInTheOrderThatWasDecided() {
        // Everything at once while sending is on: a permission is off, the server takes nothing, a recipe asks.
        assertEquals(plain(R.string.home_no_apps), line(missingApps = true, status = failing(), waiting = 2, asks = 2))
        assertEquals(QuietLine.Failure(Fail.SILENT, null), line(status = failing(), waiting = 2, asks = 2))
        assertEquals(QuietLine.Asks(2), line(asks = 2))
        assertEquals(QuietLine.USUAL, line())

        // And while sending is paused: paused is the last of them.
        val paused = reading.copy(paused = true)
        assertEquals(plain(R.string.home_no_apps), line(paused, missingApps = true, status = failing(), waiting = 2, asks = 2))
        assertEquals(QuietLine.Asks(2), line(paused, status = failing(), waiting = 2, asks = 2))
        assertEquals(plain(R.string.home_paused), line(paused, status = failing(), waiting = 2))
        assertEquals(plain(R.string.home_paused), line(paused))

        // Used without a server, the same order; "kept on this phone" stands where "sending" does.
        val kept = Settings(apps = Reading(Mode.ALL), keep = Keeping(on = true))
        assertEquals(plain(R.string.home_no_apps), line(kept, missingApps = true, asks = 1))
        assertEquals(QuietLine.Asks(1), line(kept, asks = 1))
        assertEquals(plain(R.string.home_no_dest), line(kept))
    }

    @Test
    fun aPermissionThatIsOffSaysWhichOne() {
        assertEquals(plain(R.string.home_no_texts), line(missingTexts = true))
        assertEquals(plain(R.string.home_no_apps), line(missingApps = true))
        assertEquals("both, as home says it", plain(R.string.home_no_both), line(missingTexts = true, missingApps = true))
    }

    @Test
    fun theServerIsToldOfExactlyWhileHomeIsOrangeForIt() {
        val stuck = QuietLine.Failure(Fail.REFUSED, 401)
        val refused = failing(fail = Fail.REFUSED, code = 401)
        assertEquals(stuck, line(status = refused, waiting = 1))
        assertEquals("ten minutes exactly", stuck, line(status = refused, waiting = 1, now = T0 + SERVER_STUCK_MS))
        assertEquals("not yet ten minutes: only the history tells", QuietLine.USUAL, line(status = refused, waiting = 1, now = T0 + SERVER_STUCK_MS - 1))
        assertEquals("nothing waits any more", QuietLine.USUAL, line(status = refused, waiting = 0))
        // Paused: nothing is tried, so what failed before the pause is not told as if it went on.
        assertEquals(plain(R.string.home_paused), line(reading.copy(paused = true), status = refused, waiting = 1))
        val without = reading.copy(destination = null, keep = Keeping(on = true))
        assertEquals("the server was taken away", plain(R.string.home_no_dest), line(without, status = refused, waiting = 1))
    }

    @Test
    fun aServerAtHomeThatIsOnlyWaitedForChangesNothing() {
        val home = reading.copy(destination = Destination("http://192.168.0.10:3000/hook"))
        // The phone is somewhere else: home is not orange for that, and the line stays as it is.
        assertEquals(QuietLine.USUAL, line(home, status = failing(fail = Fail.HOME), waiting = 3))
        assertEquals("what comes next in the order is still told", QuietLine.Asks(1), line(home, status = failing(fail = Fail.HOME), waiting = 3, asks = 1))
        // It answered, so the phone is at home and there is something to fix.
        assertEquals(QuietLine.Failure(Fail.PATH, 404), line(home, status = failing(fail = Fail.PATH, code = 404), waiting = 3))
    }

    // ── its words ──

    @Test
    fun theWordsAreTheOnesHomeShows() {
        assertEquals("Sending only what you chose", QuietLine.USUAL.words(english))
        assertEquals("고른 것만 보내고 있어요", QuietLine.USUAL.words(korean))
        val plain = listOf(
            R.string.home_no_texts, R.string.home_no_apps, R.string.home_no_both, R.string.home_paused, R.string.home_no_dest, R.string.one_nothing,
        )
        for (text in plain) {
            for (ctx in listOf(english, korean)) assertEquals(ctx.getString(text), plain(text).words(ctx))
        }
        assertEquals("앱 알림을 못 읽고 있어요", plain(R.string.home_no_apps).words(korean))
        assertEquals("잠시 멈췄어요", plain(R.string.home_paused).words(korean))
        assertEquals("이 폰에 모아 두고 있어요", plain(R.string.home_no_dest).words(korean))
        assertEquals("아무것도 보내지 않아요.", plain(R.string.one_nothing).words(korean))
    }

    @Test
    fun whyTheServerTakesNothingIsSaidWithTheTitleOfTheFailure() {
        assertEquals("Your server isn’t answering", QuietLine.Failure(Fail.SILENT, null).words(english))
        assertEquals("서버가 답하지 않아요", QuietLine.Failure(Fail.SILENT, null).words(korean))
        assertEquals("The Google Sheet is locked", QuietLine.Failure(Fail.SHEET, 401).words(english))
        assertEquals("구글 시트가 잠겨 있어요", QuietLine.Failure(Fail.SHEET, 401).words(korean))
        // The one title with a place to fill: the server's code, as it is.
        assertEquals("Your server replied with 418", QuietLine.Failure(Fail.OTHER, 418).words(english))
        assertEquals("서버가 418번으로 답했어요", QuietLine.Failure(Fail.OTHER, 418).words(korean))
        assertEquals("never grouped like an amount", "Your server replied with 1234", QuietLine.Failure(Fail.OTHER, 1234).words(english))
    }

    @Test
    fun everyFailureHasWordsWithNoPlaceLeftOpen() {
        for (fail in Fail.entries) for (ctx in listOf(english, korean)) {
            val words = QuietLine.Failure(fail, 418).words(ctx)
            assertTrue("$fail", words.isNotBlank())
            assertFalse("$fail: $words", words.contains('{'))
            assertEquals("$fail", ctx.getString(failTitleText(fail)).replace("{code}", "418"), words)
        }
    }

    @Test
    fun aRecipeThatWouldReadMoreSaysHowManyPlaces() {
        assertEquals("A recipe wants to read 1 more source", QuietLine.Asks(1).words(english))
        assertEquals("A recipe wants to read 2 more sources", QuietLine.Asks(2).words(english))
        assertEquals("레시피가 1곳을 더 읽으려 해요", QuietLine.Asks(1).words(korean))
        assertEquals("레시피가 12곳을 더 읽으려 해요", QuietLine.Asks(12).words(korean))
    }

    @Test
    fun theLinesSayDifferentThings() {
        val lines = listOf(
            QuietLine.USUAL, plain(R.string.home_no_texts), plain(R.string.home_no_apps), plain(R.string.home_no_both),
            plain(R.string.home_paused), plain(R.string.home_no_dest), QuietLine.Asks(2), QuietLine.Failure(Fail.SILENT, null),
        )
        for (ctx in listOf(english, korean)) {
            val words = lines.map { it.words(ctx) }
            assertTrue(words.none { it.isBlank() })
            assertEquals(lines.size, words.toSet().size)
        }
    }

    // ── when the clock alone changes it ──

    @Test
    fun theLineChangesByTheClockOnlyWhenTheTenMinutesAreStillAhead() {
        fun at(settings: Settings = reading, status: SendStatus? = failing(), waiting: Int = 1, now: Long = T0 + MINUTE) =
            QuietLine.changesAt(QuietLine.Facts(settings, status = status, waiting = waiting, now = now))

        assertEquals(T0 + SERVER_STUCK_MS, at())
        assertEquals("a moment before it", T0 + SERVER_STUCK_MS, at(now = T0 + SERVER_STUCK_MS - 1))
        assertNull("it has come: the line says so already", at(now = T0 + SERVER_STUCK_MS))
        assertNull(at(now = late))
        assertNull("sending works", at(status = SendStatus(lastOkAt = T0)))
        assertNull("how sending went cannot be read just now", at(status = null))
        assertNull("nothing waits", at(waiting = 0))
        assertNull("paused: the line stays", at(reading.copy(paused = true)))
        assertNull("no server", at(reading.copy(destination = null)))
    }

    private companion object {
        const val T0 = 1_797_638_647_000L
        const val MINUTE = 60_000L
    }
}
