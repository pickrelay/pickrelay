package io.github.pickyrelay.send

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * When a server that takes nothing is something the person should know (design §36): after ten minutes, only while
 * something waits, and not for a server at home that is only waited for. Home and the quiet notification both ask
 * here, so the two change together (design §25).
 */
class SendStatusTest {
    private val server = "https://example.com/hook"

    private fun failing(since: Long = T0, fail: Fail = Fail.SILENT, code: Int? = null) =
        SendStatus(failingSince = since, last = LastFail(at = since, fail = fail, code = code))

    @Test
    fun tenMinutes() = assertEquals(10 * MINUTE, SERVER_STUCK_MS)

    @Test
    fun aServerThatTakesNothingIsToldOfAfterTenMinutes() {
        val s = failing()
        assertEquals(ServerTrouble.NONE, s.trouble(server, waiting = 1, now = T0))
        assertEquals("a moment before", ServerTrouble.NONE, s.trouble(server, 1, T0 + 10 * MINUTE - 1))
        assertEquals("ten minutes", ServerTrouble.STUCK, s.trouble(server, 1, T0 + 10 * MINUTE))
        assertEquals("and as long as it goes on", ServerTrouble.STUCK, s.trouble(server, 3, T0 + 3 * 60 * MINUTE))
    }

    @Test
    fun theTenMinutesCountFromWhenTheFailingBeganNotFromTheLastFailure() {
        // It failed again a minute ago; the failing began eleven minutes ago.
        val s = SendStatus(failingSince = T0, last = LastFail(at = T0 + 10 * MINUTE, fail = Fail.SERVER, code = 500))
        assertEquals(ServerTrouble.STUCK, s.trouble(server, 1, T0 + 11 * MINUTE))
    }

    @Test
    fun onlyWhileSomethingWaitsForAServer() {
        val late = T0 + 11 * MINUTE
        assertEquals("nothing waits any more", ServerTrouble.NONE, failing().trouble(server, 0, late))
        assertEquals("used without a server", ServerTrouble.NONE, failing().trouble(null, 2, late))
        assertEquals("sending works", ServerTrouble.NONE, SendStatus(lastOkAt = T0).trouble(server, 2, late))
        assertEquals("nothing was sent yet", ServerTrouble.NONE, SendStatus().trouble(server, 2, late))
        // A new server was saved: its tries count anew (SendEngine.newServer).
        assertEquals(ServerTrouble.NONE, failing().copy(failingSince = null, last = null).trouble(server, 2, late))
    }

    @Test
    fun aServerAtHomeThatGaveNoAnswerIsOnlyWaitedFor() {
        val late = T0 + 11 * MINUTE
        for (home in listOf("http://192.168.0.10:3000/hook", "http://nas.local/hook", "http://nas/hook", "nas")) {
            assertEquals(home, ServerTrouble.AWAY, failing(fail = Fail.HOME).trouble(home, 1, late))
            assertEquals("$home, whatever kind of silence", ServerTrouble.AWAY, failing(fail = Fail.SILENT).trouble(home, 1, late))
            // An answer with a code came from the server: the phone is at home, and there is something to fix.
            assertEquals("$home answered", ServerTrouble.STUCK, failing(fail = Fail.REFUSED, code = 401).trouble(home, 1, late))
            assertEquals("$home, not ten minutes yet", ServerTrouble.NONE, failing(fail = Fail.HOME).trouble(home, 1, T0 + MINUTE))
            assertEquals("$home, nothing waits", ServerTrouble.NONE, failing(fail = Fail.HOME).trouble(home, 0, late))
        }
        assertEquals("a server on the internet is not waited for like that", ServerTrouble.STUCK, failing().trouble(server, 1, late))
    }

    private companion object {
        const val T0 = 1_797_638_647_000L
        const val MINUTE = 60_000L
    }
}
