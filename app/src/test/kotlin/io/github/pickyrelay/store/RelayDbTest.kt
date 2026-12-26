package io.github.pickyrelay.store

import android.database.Cursor
import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabase
import io.github.pickyrelay.relay.Skip
import io.github.pickyrelay.security.PlainSecretBox
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class RelayDbTest {
    private val db = RelayDb(RuntimeEnvironment.getApplication(), PlainSecretBox(), null)

    private fun line(at: Long, label: String = "15880000") = LogRow(at = at, via = "TEXT", label = label, result = LogResult.WAITING)

    private fun appLine(at: Long, app: String) = LogRow(at = at, via = "APP", label = app, result = LogResult.WAITING)

    @After
    fun close() = db.close()

    @Test
    fun waitingItemsComeInOrderAndOnlyWhenDue() {
        db.addWaiting(line(1), "E1", "p:AQ==", 1)
        db.addWaiting(line(2), "E2", "p:Ag==", 2)
        assertEquals(listOf("E1", "E2"), db.due(0, 10).map { it.eventId })
        assertEquals(listOf("E1"), db.due(0, 1).map { it.eventId })

        val first = db.due(0, 10).first()
        db.failed(first.id, 1, 1_000, 5, "SERVER")
        assertEquals(listOf("E2"), db.due(999, 10).map { it.eventId })
        assertEquals(listOf("E1", "E2"), db.due(1_000, 10).map { it.eventId })
        assertEquals(2 to 5L, db.waiting())

        db.noTurnBefore(5_000)
        assertTrue(db.due(4_999, 10).isEmpty())
        assertEquals(5_000L, db.nextTurn())
        db.allDueNow()
        assertEquals(2, db.due(0, 10).size)

        db.removeFromOutbox(first.id)
        assertEquals(listOf("E2"), db.due(0, 10).map { it.eventId })
        assertEquals(1 to null, db.waiting())
        db.removeFromOutbox(db.due(0, 10).first().id)
        assertNull(db.nextTurn())
    }

    @Test
    fun theLogLineFollowsItsItem() {
        val logId = db.addWaiting(line(10), "E1", "p:AQ==", 10)
        val row = db.recentLog(10).single()
        assertEquals(logId, row.id)
        assertEquals(LogResult.WAITING, row.result)
        assertEquals("E1", row.eventId)

        db.logWaiting(logId, 2, 70_000, "SILENT")
        db.recentLog(10).single().let {
            assertEquals(2, it.attempts)
            assertEquals(70_000L, it.nextAt)
            assertEquals("SILENT", it.error)
        }
        db.logSent(logId, 90_000, 89_990, 3)
        db.recentLog(10).single().let {
            assertEquals(LogResult.SENT, it.result)
            assertEquals(90_000L, it.sentAt)
            assertEquals(89_990L, it.tookMs)
            assertNull(it.nextAt)
            assertNull(it.error)
        }
    }

    @Test
    fun theSameEventCannotWaitTwiceAndLeavesNoLine() {
        db.addWaiting(line(1), "E1", "p:AQ==", 1)
        assertThrows(SQLiteConstraintException::class.java) { db.addWaiting(line(2), "E1", "p:AQ==", 2) }
        assertEquals(1, db.recentLog(10).size)
    }

    @Test
    fun clearingTheLogKeepsWhatStillWaits() {
        db.addLog(line(1).copy(result = LogResult.NOT_SENT, reason = "NOT_SENDER"))
        val sentLog = db.addWaiting(line(2), "E1", "p:AQ==", 2)
        db.addWaiting(line(3, "01012345678"), "E2", "p:Ag==", 3)
        db.removeFromOutbox(db.due(0, 10).first { it.eventId == "E1" }.id)
        db.logSent(sentLog, 4, 2, 1)
        db.clearLog(countedFrom = 0)
        val left = db.recentLog(10)
        assertEquals(listOf("E2"), left.map { it.eventId })
        assertEquals(1, db.waiting().first)
    }

    @Test
    fun aClearedLogIsStillCountedButTellsNothingElse() {
        db.addLog(line(1, "01011112222").copy(result = LogResult.NOT_SENT, reason = "NOT_SENDER"))
        val sentLog = db.addWaiting(line(5, "15881111"), "E1", "p:AQ==", 5)
        db.removeFromOutbox(db.due(0, 10).single().id)
        db.logSent(sentLog, 6, 1, 2)
        db.addLog(appLine(7, "com.example.shop").copy(result = LogResult.NOT_SENT, reason = "HIDDEN", redacted = true))
        val waits = db.addWaiting(line(8, "15882222"), "E2", "p:Ag==", 8)
        assertTrue(db.hasLog())

        // Counted from 5 on: the line of 1 is deleted, the ones of 5 and 7 are cleared, the one that waits stays.
        db.clearLog(countedFrom = 5)

        assertEquals(listOf(waits), db.recentLog(10).map { it.id })
        assertEquals(
            listOf(LogMark(5, "TEXT", LogResult.SENT), LogMark(7, "APP", LogResult.NOT_SENT), LogMark(8, "TEXT", LogResult.WAITING)),
            db.logSince(0),
        )
        assertEquals(listOf(LogMark(7, "APP", LogResult.NOT_SENT), LogMark(8, "TEXT", LogResult.WAITING)), db.logSince(6))
        // Nothing of a cleared line is left but its time, how it came and what became of it.
        val cleared = strings("SELECT label || '|' || COALESCE(reason, '') || '|' || redacted || '|' || COALESCE(event_id, '') || '|' || attempts || '|' || COALESCE(sent_at, '') || '|' || COALESCE(took_ms, '') FROM log WHERE cleared = 1 ORDER BY at")
        assertEquals(listOf("||0||0||", "||0||0||"), cleared)

        // The one that waited goes through: its line is listed as any other, and is cleared with the next clearing.
        db.removeFromOutbox(db.due(Long.MAX_VALUE, 10).single().id)
        db.logSent(waits, 9, 1, 1)
        assertEquals(LogResult.SENT, db.recentLog(10).single().result)
        db.clearLog(countedFrom = 5)
        assertTrue(db.recentLog(10).isEmpty())
        assertEquals(3, db.logSince(0).size)
        assertTrue("something came once", db.hasLog())

        // Cleared lines go when nothing counts them any more.
        assertEquals(1, db.dropClearedBefore(7))
        assertEquals(listOf(7L, 8L), db.logSince(0).map { it.at })
        assertEquals(2, db.dropClearedBefore(Long.MAX_VALUE))
        assertFalse(db.hasLog())
    }

    @Test
    fun dropClearedLeavesTheListedLinesAlone() {
        db.addLog(line(1).copy(result = LogResult.NOT_SENT, reason = "NOT_SENDER"))
        assertEquals(0, db.dropClearedBefore(Long.MAX_VALUE))
        assertEquals(1, db.recentLog(10).size)
    }

    @Test
    fun everyWriteIsToldToTheScreens() {
        val before = db.changes.value
        db.addLog(line(1).copy(result = LogResult.NOT_SENT))
        val afterOne = db.changes.value
        assertTrue(afterOne > before)
        db.clearLog(countedFrom = 0)
        assertTrue(db.changes.value > afterOne)
        // Reading tells nothing.
        val quiet = db.changes.value
        db.recentLog(10)
        db.logSince(0)
        db.waiting()
        assertEquals(quiet, db.changes.value)
    }

    @Test
    fun recentLogIsNewestFirst() {
        db.addLog(line(5).copy(result = LogResult.NOT_SENT))
        db.addLog(line(9).copy(result = LogResult.NOT_SENT))
        db.addLog(line(7).copy(result = LogResult.NOT_SENT))
        assertEquals(listOf(9L, 7L, 5L), db.recentLog(10).map { it.at })
        assertEquals(listOf(9L), db.recentLog(1).map { it.at })
    }

    @Test
    fun labelsComeBackAsTheyWereGiven() {
        db.addLog(line(1, "01012345678").copy(result = LogResult.NOT_SENT))
        db.addWaiting(appLine(2, "com.example.bank"), "E1", "p:AQ==", 2)
        db.addLog(line(3, "").copy(result = LogResult.NOT_SENT))
        assertEquals(listOf("", "com.example.bank", "01012345678"), db.recentLog(10).map { it.label })
    }

    @Test
    fun aLabelThatCanNoLongerBeReadComesBackEmpty() {
        db.addLog(line(1, "01012345678").copy(result = LogResult.NOT_SENT))
        // As if the key it was wrapped with were gone.
        db.writableDatabase.execSQL("UPDATE log SET label = 'k1:gone'")
        val row = db.recentLog(10).single()
        assertEquals("", row.label)
        assertEquals(LogResult.NOT_SENT, row.result)
    }

    @Test
    fun sendersAppsAndKeysAreNeverStoredReadable() {
        db.addLog(line(1, "01012345678").copy(result = LogResult.NOT_SENT))
        db.keep("com.example.bank", "bank-key", 2, "p:AA==", redacted = false, ongoing = false)
        db.saw("com.example.chat", "chat-key", "d1", 3, null)
        db.look(
            "com.example.music", "music-key", "d2", at = 4, sentAt = 64, keep = KeepLook(4, "p:AQ==", false, true),
            log = appLine(4, "com.example.music"), send = ToSend("E1", "p:Ag==", 4, dueAt = 64, lastLook = true),
        )
        db.handText("t1", 5, line(5, "15880000").copy(result = LogResult.NOT_SENT, reason = "NOT_SENDER"), null)

        val stored = everyStoredText()
        for (plain in listOf("01012345678", "15880000", "com.example", "bank-key", "chat-key", "music-key")) {
            assertTrue("$plain is stored readable", stored.none { it.contains(plain) })
        }
        // The app still finds and shows them.
        assertEquals(listOf("15880000", "com.example.music", "01012345678"), db.recentLog(10).map { it.label })
        assertEquals("com.example.bank", db.keptOf("com.example.bank", 10).single().app)
        assertEquals(Seen("d1", null), db.seen("com.example.chat", "chat-key"))
        assertEquals(Seen("d2", 64L), db.seen("com.example.music", "music-key"))
        assertEquals(4L, db.lastKept("com.example.music", "music-key")?.at)
        assertEquals(64L, db.due(Long.MAX_VALUE, 10).single().nextAt)
    }

    @Test
    fun keptNotifications() {
        val a = db.keep("com.example.music", "k1", 100, "p:AA==", redacted = false, ongoing = true)
        db.keep("com.example.music", "k1", 200, "p:AQ==", redacted = false, ongoing = true)
        db.keep("com.example.bank", null, 300, "p:Ag==", redacted = true, ongoing = false)
        assertEquals(200L, db.lastKept("com.example.music", "k1")?.at)
        db.replaceKept(a, 400, "p:Aw==", redacted = true)
        assertEquals(listOf(400L, 200L), db.keptOf("com.example.music", 10).map { it.at })
        assertEquals("p:Aw==", db.keptOf("com.example.music", 10).first().box)
        assertEquals("com.example.music", db.keptOf("com.example.music", 10).first().app)
        assertEquals(true, db.keptOf("com.example.bank", 10).single().redacted)
        assertEquals(3, db.keptCount())
        assertEquals(1, db.dropKeptBefore(250))
        assertEquals(listOf(400L), db.keptOf("com.example.music", 10).map { it.at })
        assertEquals(1, db.keptOf("com.example.bank", 10).size)
        assertEquals(1, db.dropKeptBefore(350))
        assertEquals(0, db.keptOf("com.example.bank", 10).size)
        assertEquals(1, db.keptCount())
    }

    @Test
    fun theAppsThatHaveKeptNotifications() {
        db.keep("com.example.music", "k1", 100, "p:AA==", redacted = false, ongoing = false)
        db.keep("com.example.music", "k2", 200, "p:AQ==", redacted = true, ongoing = false)
        db.keep("com.example.bank", null, 300, "p:Ag==", redacted = false, ongoing = false)
        // The one with the most first: how many, when the newest came, and how many came without their words.
        assertEquals(listOf(KeptApp("com.example.music", 2, 200, 1), KeptApp("com.example.bank", 1, 300, 0)), db.keptApps())
        assertEquals(2, db.keptAppCount())
        assertEquals(3, db.keptCount())

        assertEquals(3, db.clearKept())
        assertTrue(db.keptApps().isEmpty())
        assertEquals(0, db.keptAppCount())
        assertEquals(0, db.keptCount())
    }

    @Test
    fun wipingLeavesNothing() {
        db.addWaiting(line(1), "E1", "p:AQ==", 1)
        db.addLog(line(2).copy(result = LogResult.NOT_SENT, reason = "NOT_SENDER"))
        db.keep("com.example.bank", "k", 3, "p:Ag==", redacted = false, ongoing = false)
        assertEquals(RelayDb.Handed.QUEUED, db.handText("t1", 100, line(10), ToSend("E3", "p:Aw==", 10)))
        val before = db.changes.value

        db.wipe()

        assertEquals(0 to null, db.waiting())
        assertTrue(db.recentLog(10).isEmpty())
        assertTrue(db.logSince(0).isEmpty())
        assertFalse(db.hasLog())
        assertEquals(0, db.keptCount())
        assertFalse(db.wasHanded("t1"))
        assertTrue(everyStoredText().isEmpty())
        assertTrue("the screens are told", db.changes.value > before)
    }

    @Test
    fun onlyAnOngoingKeptLookIsReplaced() {
        db.keep("com.example.fit", "k", 100, "p:AA==", redacted = false, ongoing = true)
        // The app's final notice under the key of its progress: it is not a look to replace.
        val done = db.keep("com.example.fit", "k", 200, "p:AQ==", redacted = false, ongoing = false)
        assertEquals(100L, db.lastKept("com.example.fit", "k")?.at)
        assertNull("another app's key is another key", db.lastKept("com.example.other", "k"))

        db.replaceKept(done, 300, "p:Ag==", redacted = false)
        assertTrue("a replaced look is ongoing from then on", db.keptOf("com.example.fit", 10).single { it.id == done }.ongoing)
        assertEquals(done, db.lastKept("com.example.fit", "k")?.id)
    }

    @Test
    fun looksAtNotifications() {
        assertNull(db.seen("com.example.chat", "k"))
        db.saw("com.example.chat", "k", "d1", 100, null)
        assertEquals(Seen("d1", null), db.seen("com.example.chat", "k"))
        assertNull("the same key of another app", db.seen("com.example.mail", "k"))
        db.saw("com.example.chat", "k", "d2", 200, 200)
        assertEquals(Seen("d2", 200L), db.seen("com.example.chat", "k"))
        db.forgetSeenBefore(150)
        assertEquals(Seen("d2", 200L), db.seen("com.example.chat", "k"))
        db.forgetSeenBefore(201)
        assertNull(db.seen("com.example.chat", "k"))
    }

    @Test
    fun aLookIsWrittenWholeOrNotAtAll() {
        val app = "com.example.bank"
        fun sent(key: String, at: Long, eventId: String) = db.look(
            app, key, "d$at", at = at, sentAt = at, keep = KeepLook(at, "p:AA==", false, false),
            log = appLine(at, app), send = ToSend(eventId, "p:AQ==", at),
        )
        assertTrue(sent("k1", 10, "E1"))
        assertEquals(Seen("d10", 10L), db.seen(app, "k1"))
        assertEquals(1, db.keptOf(app, 10).size)
        assertEquals(listOf("E1"), db.due(10, 10).map { it.eventId })
        assertEquals(LogResult.WAITING, db.recentLog(10).single().result)

        // The same event id again: the last part fails, and nothing of this look stays.
        assertThrows(SQLiteConstraintException::class.java) { sent("k2", 20, "E1") }
        assertNull(db.seen(app, "k2"))
        assertEquals(1, db.keptOf(app, 10).size)
        assertEquals(1, db.recentLog(10).size)
        assertEquals(1, db.waiting().first)

        // Kept only, with its line; and a look that is not listed again.
        val listed = appLine(30, app).copy(result = LogResult.NOT_SENT, reason = "NOT_APP")
        assertFalse(db.look(app, "k3", "d3", at = 30, sentAt = null, keep = KeepLook(30, "p:BA==", false, true), log = listed, send = null))
        assertFalse(db.look(app, "k3", "d4", at = 40, sentAt = null, keep = KeepLook(40, "p:BQ==", false, true), log = null, send = null))
        assertEquals(Seen("d4", null), db.seen(app, "k3"))
        assertEquals(listOf(40L, 10L), db.keptOf(app, 10).map { it.at })
        assertEquals(2, db.recentLog(10).size)
    }

    @Test
    fun aLastLookTakesThePlaceOfOneNotTriedYet() {
        val app = "com.example.music"
        fun last(at: Long, eventId: String, body: String, due: Long) = db.look(
            app, "k", "d$at", at = at, sentAt = due, keep = null,
            log = appLine(at, app), send = ToSend(eventId, body, at, dueAt = due, lastLook = true),
        )

        assertTrue("a new one goes on the list", last(10, "E1", "p:AQ==", 60))
        assertFalse("the next one takes its place", last(20, "E2", "p:Ag==", 120))
        val row = db.due(Long.MAX_VALUE, 10).single()
        assertEquals("E2", row.eventId)
        assertEquals("p:Ag==", row.body)
        assertEquals("its due time stays", 60L, row.nextAt)
        assertEquals(20L, row.receivedAt)
        val line = db.recentLog(10).single()
        assertEquals("its log line stays, pointing at the new one", "E2", line.eventId)
        assertEquals(10L, line.at)
        assertEquals(row.logId, line.id)
        assertEquals("its due time is noted as the last send", Seen("d20", 60L), db.seen(app, "k"))

        // Tried once and failed: it is no longer replaced (the server may have it), so the next look is a new one.
        db.failed(row.id, 1, 200, 60, "SILENT")
        assertTrue(last(70, "E3", "p:Aw==", 120))
        assertEquals(listOf("E2", "E3"), db.due(Long.MAX_VALUE, 10).map { it.eventId })
        assertEquals(Seen("d70", 120L), db.seen(app, "k"))

        // Its turn came (a round may be sending it right now): not replaced either.
        assertTrue(last(130, "E4", "p:BA==", 180))
        assertEquals(listOf("E2", "E3", "E4"), db.due(Long.MAX_VALUE, 10).map { it.eventId })
        assertEquals(3, db.recentLog(10).size)
    }

    @Test
    fun aFinalNoticeTakesThePlaceOfALastLookThatWaitsAndGoesAtOnce() {
        val app = "com.example.download"
        fun last(at: Long, eventId: String, due: Long) = db.look(
            app, "k", "d$at", at = at, sentAt = due, keep = null,
            log = appLine(at, app), send = ToSend(eventId, "p:AQ==", at, dueAt = due, lastLook = true),
        )

        assertTrue(last(10, "E1", 60))
        // The download is done: the app's final notice under the same key, no longer ongoing. The stale look never
        // goes after it.
        val notice = ToSend("E2", "p:Ag==", 20)
        assertTrue("the sender books its turn", db.look(app, "k", "d20", at = 20, sentAt = 20, keep = null, log = appLine(20, app), send = notice))
        val row = db.due(Long.MAX_VALUE, 10).single()
        assertEquals("E2", row.eventId)
        assertEquals("p:Ag==", row.body)
        assertEquals("it goes at once", 0L, row.nextAt)
        val line = db.recentLog(10).single()
        assertEquals("one line for the change that waited and the final notice", "E2", line.eventId)
        assertEquals(row.logId, line.id)
        assertEquals(Seen("d20", 20L), db.seen(app, "k"))

        // The final notice is no last look that waits: a change after it goes on the list as a new one.
        assertTrue(last(30, "E3", 80))
        assertEquals(listOf("E2", "E3"), db.due(Long.MAX_VALUE, 10).map { it.eventId })
        assertEquals(2, db.recentLog(10).size)
    }

    @Test
    fun noTurnIsFurtherAheadThanTheLatest() {
        db.addWaiting(line(1), "E1", "p:AQ==", 1)
        db.addWaiting(line(2), "E2", "p:Ag==", 2)
        db.addWaiting(line(3), "E3", "p:Aw==", 3)
        val (e1, e2) = db.due(0, 10)
        db.failed(e1.id, 1, 5_000, 1, "SERVER")
        db.failed(e2.id, 1, 90_000, 2, "SERVER")
        // Set before the clock was set back: E2's turn is further ahead than any wait, and comes now.
        db.noTurnAfter(61_000, 1_000)
        val rows = db.due(Long.MAX_VALUE, 10)
        assertEquals(listOf("E1", "E2", "E3"), rows.map { it.eventId })
        assertEquals(listOf(5_000L, 1_000L, 0L), rows.map { it.nextAt })
        assertEquals("the tries are still counted", listOf(1, 1, 0), rows.map { it.attempts })
    }

    @Test
    fun everyTurnBeforeTheTimeAllWaitUntilComesAtItAndNoneSooner() {
        db.addWaiting(line(1), "E1", "p:AQ==", 1)
        db.addWaiting(line(2), "E2", "p:Ag==", 2)
        db.addWaiting(line(3), "E3", "p:Aw==", 3)
        db.addWaiting(line(4), "E4", "p:BA==", 4)
        val (_, e2, e3, e4) = db.due(0, 10)
        // E1's turn has come. E2's comes before the time, and so does E3's, which waits alone; E4's comes after it.
        db.failed(e2.id, 1, 3_000, 2, "SERVER")
        db.failed(e3.id, 2, 8_999, 3, "SILENT", heldAt = 100)
        db.failed(e4.id, 1, 9_001, 4, "SERVER")

        db.noTurnBefore(9_000)

        val rows = db.due(Long.MAX_VALUE, 10)
        assertEquals(
            listOf("E1" to 9_000L, "E2" to 9_000L, "E4" to 9_001L, "E3" to 9_000L),
            rows.map { it.eventId to it.nextAt },
        )
        assertEquals("the tries are still counted", listOf(0, 1, 1, 2), rows.map { it.attempts })
        assertEquals("E3 still waits alone", listOf(0L, 0L, 0L, 100L), rows.map { it.heldAt })
    }

    @Test
    fun theOnesWhoseTurnComesJustBeforeThatOfOneHeldAloneWaitForIt() {
        val turns = listOf(0L, 10_000, 10_001, 179_999, 180_000, 180_001, 299_999, 300_000, 300_001)
        for (i in turns.indices) db.addWaiting(line(i + 1L), "E${i + 1}", "p:AQ==", i + 1L)
        for ((row, turn) in db.due(0, 20).zip(turns)) db.failed(row.id, 1, turn, 1, "SERVER")

        // At 10_000, one is held alone with its next turn at 300_000. The ones whose turn comes less than two minutes
        // before that wait for it; the ones whose turn comes two minutes or more before it, or at it or after it, keep
        // theirs.
        db.joinTurn(300_000, now = 10_000, within = 120_000)
        assertEquals(
            listOf(0L, 10_000, 10_001, 179_999, 180_000, 300_000, 300_000, 300_000, 300_001),
            db.due(Long.MAX_VALUE, 20).map { it.nextAt },
        )
        // With a turn less than two minutes away, the ones whose turn has come are still not moved: a round may still
        // try them.
        db.joinTurn(60_000, now = 10_000, within = 120_000)
        assertEquals(
            listOf(0L, 10_000, 60_000, 179_999, 180_000, 300_000, 300_000, 300_000, 300_001),
            db.due(Long.MAX_VALUE, 20).map { it.nextAt },
        )
    }

    @Test
    fun theOnesHeldAloneComeAfterTheOthersInTheOrderTheyWereHeld() {
        db.addWaiting(line(1), "E1", "p:AQ==", 1)
        db.addWaiting(line(2), "E2", "p:Ag==", 2)
        db.addWaiting(line(3), "E3", "p:Aw==", 3)
        val (e1, e2) = db.due(0, 10)
        // E2 got no answer while the others could still be tried: it waits alone, after the others. Then E1 too, and it
        // goes after E2, which was held before it.
        db.failed(e2.id, 2, 0, 2, "SILENT", heldAt = 100)
        db.failed(e1.id, 2, 0, 1, "SILENT", heldAt = 200)
        assertEquals(listOf("E3" to 0L, "E2" to 100L, "E1" to 200L), db.due(0, 10).map { it.eventId to it.heldAt })
        assertEquals(listOf("E3"), db.due(0, 1).map { it.eventId })

        // Held alone again, E2 goes last: the ones held alone take turns.
        db.failed(e2.id, 3, 0, 2, "SERVER", heldAt = 300)
        assertEquals(listOf("E3", "E1", "E2"), db.due(0, 10).map { it.eventId })
        // A failure noted without saying whether it waits alone leaves that as it was.
        db.failed(e1.id, 3, 0, 1, "SILENT")
        assertEquals(listOf("E3" to 0L, "E1" to 200L, "E2" to 300L), db.due(0, 10).map { it.eventId to it.heldAt })
        // Waiting with the others, or getting their turn at once, does not change it either.
        db.noTurnBefore(5_000)
        assertEquals(listOf("E3", "E1", "E2"), db.due(5_000, 10).map { it.eventId })
        db.allDueNow()
        assertEquals(listOf("E3", "E1", "E2"), db.due(0, 10).map { it.eventId })

        // The server answered E1: it goes in its own place again. Only the ones whose turn came are listed.
        db.failed(e1.id, 4, 0, 1, "SERVER", heldAt = 0)
        db.failed(e2.id, 4, 9_000, 2, "SILENT")
        assertEquals(listOf("E1" to 0L, "E3" to 0L), db.due(5_000, 10).map { it.eventId to it.heldAt })
        assertEquals(listOf("E1", "E3", "E2"), db.due(9_000, 10).map { it.eventId })
    }

    @Test
    fun oneHeldAloneIsNotedAfterTheOnesHeldBeforeItWhateverTheClockSays() {
        db.addWaiting(line(1), "E1", "p:AQ==", 1)
        db.addWaiting(line(2), "E2", "p:Ag==", 2)
        db.addWaiting(line(3), "E3", "p:Aw==", 3)
        val (e1, e2, e3) = db.due(0, 10)
        db.failed(e1.id, 2, 0, 1, "SILENT", heldAt = 5_000)
        db.failed(e2.id, 2, 0, 2, "SILENT", heldAt = 6_000)
        // The phone's clock was set back: E1 is held alone again at an earlier time, and still goes after E2.
        db.failed(e1.id, 3, 0, 1, "SILENT", heldAt = 1_000)
        assertEquals(listOf("E3" to 0L, "E2" to 6_000L, "E1" to 6_001L), db.due(0, 10).map { it.eventId to it.heldAt })
        // Held within the same millisecond as the one before: it goes after that one.
        db.failed(e3.id, 2, 0, 3, "SILENT", heldAt = 6_001)
        assertEquals(listOf("E2" to 6_000L, "E1" to 6_001L, "E3" to 6_002L), db.due(0, 10).map { it.eventId to it.heldAt })
        // When none waits alone, the time is noted as it is.
        db.newServer()
        db.failed(e1.id, 1, 0, 1, "SILENT", heldAt = 1_000)
        assertEquals(listOf("E2" to 0L, "E3" to 0L, "E1" to 1_000L), db.due(0, 10).map { it.eventId to it.heldAt })
    }

    @Test
    fun oneHeldAloneAfterItsFailureKeepsItsTriesAndTurnAndGoesAfterTheOnesHeldBefore() {
        db.addWaiting(line(1), "E1", "p:AQ==", 1)
        db.addWaiting(line(2), "E2", "p:Ag==", 2)
        db.addWaiting(line(3), "E3", "p:Aw==", 3)
        val (e1, e2, e3) = db.due(0, 10)
        db.failed(e1.id, 3, 9_000, 1, "SERVER")
        db.failed(e2.id, 2, 0, 2, "SILENT", heldAt = 5_000)
        // The server answered E1 with an error, and the request right after it got no answer: E1 waits alone from now
        // on, after E2, held before it. Its tries, its turn and its error stay.
        db.holdAlone(e1.id, 5_000)
        db.due(Long.MAX_VALUE, 10).let { rows ->
            assertEquals(listOf("E3" to 0L, "E2" to 5_000L, "E1" to 5_001L), rows.map { it.eventId to it.heldAt })
            assertEquals(listOf(0, 2, 3), rows.map { it.attempts })
            assertEquals(listOf(0L, 0L, 9_000L), rows.map { it.nextAt })
            assertEquals(listOf(null, 2L, 1L), rows.map { it.firstFailAt })
        }
        assertEquals(listOf("SERVER", "SILENT", null), strings("SELECT last_error FROM outbox ORDER BY id"))
        // Held after the phone's clock was set back: still after the one held last.
        db.holdAlone(e3.id, 1_000)
        assertEquals(
            listOf("E2" to 5_000L, "E1" to 5_001L, "E3" to 5_002L),
            db.due(Long.MAX_VALUE, 10).map { it.eventId to it.heldAt },
        )
        // When none waits alone, the time is noted as it is.
        db.newServer()
        db.holdAlone(e2.id, 7_000)
        assertEquals(listOf("E1" to 0L, "E3" to 0L, "E2" to 7_000L), db.due(0, 10).map { it.eventId to it.heldAt })
    }

    @Test
    fun aNewServerStartsTheCountingAgain() {
        val logId = db.addWaiting(line(1), "E1", "p:AQ==", 1)
        db.addWaiting(line(2), "E2", "p:Ag==", 2)
        val sent = db.addWaiting(line(3), "E3", "p:Aw==", 3)
        val first = db.due(0, 10).first { it.eventId == "E1" }
        db.failed(first.id, 9, 5_000, 1, "SILENT", heldAt = 4_000)
        db.logWaiting(logId, 9, 5_000, "SILENT")
        db.removeFromOutbox(db.due(0, 10).first { it.eventId == "E3" }.id)
        db.logSent(sent, 4, 1, 1)

        db.newServer()

        val rows = db.due(0, 10)
        assertEquals("none waits alone any more", listOf("E1", "E2"), rows.map { it.eventId })
        assertEquals(listOf(0L, 0L), rows.map { it.heldAt })
        assertEquals(listOf(0, 0), rows.map { it.attempts })
        assertEquals(listOf<Long?>(null, null), rows.map { it.firstFailAt })
        assertEquals(2 to null, db.waiting())
        assertEquals(listOf<String?>(null, null), strings("SELECT last_error FROM outbox"))
        db.recentLog(10).single { it.id == logId }.let {
            assertEquals(LogResult.WAITING, it.result)
            assertEquals(0, it.attempts)
            assertNull(it.nextAt)
            assertNull(it.error)
        }
        assertEquals("what was sent stays as it was", LogResult.SENT, db.recentLog(10).single { it.id == sent }.result)
    }

    @Test
    fun oneThatCanNeverBeReadLeavesTheList() {
        val logId = db.addWaiting(line(1), "E1", "p:AQ==", 1)
        db.addWaiting(line(2), "E2", "p:Ag==", 2)
        val row = db.due(0, 10).first { it.eventId == "E1" }
        db.failed(row.id, 0, 3_600_000, 1, "unreadable")
        db.logWaiting(logId, 0, 3_600_000, "unreadable")

        db.dropUnreadable(row.id)

        assertEquals(listOf("E2"), db.due(Long.MAX_VALUE, 10).map { it.eventId })
        assertEquals(1 to null, db.waiting())
        db.recentLog(10).single { it.id == logId }.let {
            assertEquals(LogResult.NOT_SENT, it.result)
            assertEquals(Skip.UNREADABLE.name, it.reason)
            assertNull(it.nextAt)
            assertNull(it.error)
        }
        // Its line waits no more: clearing the log takes it too.
        db.clearLog(countedFrom = 0)
        assertEquals(listOf("E2"), db.recentLog(10).map { it.eventId })
    }

    @Test
    fun aTextIsHandedInOnce() {
        assertFalse(db.wasHanded("t1"))
        assertEquals(RelayDb.Handed.QUEUED, db.handText("t1", 100, line(10), ToSend("E1", "p:AQ==", 10)))
        assertTrue(db.wasHanded("t1"))
        assertEquals("the second time writes nothing", RelayDb.Handed.BEFORE, db.handText("t1", 200, line(10), ToSend("E2", "p:Ag==", 10)))
        assertEquals(listOf("E1"), db.due(Long.MAX_VALUE, 10).map { it.eventId })
        assertEquals(LogResult.WAITING, db.recentLog(10).single().result)

        assertEquals(RelayDb.Handed.LISTED, db.handText("t2", 300, line(20).copy(result = LogResult.NOT_SENT, reason = "NOT_SENDER"), null))
        assertEquals(listOf(LogResult.NOT_SENT, LogResult.WAITING), db.recentLog(10).map { it.result })

        // A hand-in that fails leaves no mark, so the text is handed in again.
        assertThrows(SQLiteConstraintException::class.java) { db.handText("t3", 400, line(30), ToSend("E1", "p:Aw==", 30)) }
        assertFalse(db.wasHanded("t3"))
        assertEquals(2, db.recentLog(10).size)

        db.forgetHandedBefore(250)
        assertFalse(db.wasHanded("t1"))
        assertTrue(db.wasHanded("t2"))
    }

    @Test
    fun theSameTransactionIsATwinOnlyWhenItCameTheOtherWayMoreOften() {
        fun text(mark: String, eventId: String, key: String = "K", at: Long = 100, since: Long = 0) =
            db.handText(mark, at, line(at), ToSend(eventId, "p:AQ==", at), Once(key, text = true, since = since))

        fun alert(nkey: String, eventId: String, key: String = "K", at: Long = 100, since: Long = 0) = db.look(
            "com.example.bank", nkey, "d$eventId", at = at, sentAt = at, keep = null, log = appLine(at, "com.example.bank"),
            send = ToSend(eventId, "p:AQ==", at), once = Once(key, text = false, since = since),
        )

        assertEquals(RelayDb.Handed.QUEUED, text("t1", "E1"))
        assertFalse("the notification is the twin of the text", alert("n1", "E2"))
        assertEquals(listOf("E1"), db.due(Long.MAX_VALUE, 10).map { it.eventId })
        db.recentLog(10).first { it.via == "APP" }.let {
            assertEquals(LogResult.NOT_SENT, it.result)
            assertEquals(Skip.DUPLICATE.name, it.reason)
            assertNull(it.eventId)
        }
        assertEquals("the twin is noted as seen, so the same look is not listed again", Seen("dE2", 100L), db.seen("com.example.bank", "n1"))

        // The same way again is another alert, and then the other way has a twin again.
        assertTrue(alert("n2", "E3"))
        assertEquals("texts 1, notifications 2: this text is the twin of the second notification", RelayDb.Handed.LISTED, text("t2", "E4"))
        assertEquals(RelayDb.Handed.QUEUED, text("t3", "E5"))
        assertEquals(listOf("E1", "E3", "E5"), db.due(Long.MAX_VALUE, 10).map { it.eventId })

        // Another transaction has its own count.
        assertTrue(alert("n3", "E6", key = "K2"))
        assertEquals(RelayDb.Handed.LISTED, text("t4", "E7", key = "K2"))

        // A mark from before "since" counts no more: the count starts again, also when it was not tidied away yet.
        assertEquals(RelayDb.Handed.QUEUED, text("t5", "E8", key = "K2", at = 10_000, since = 5_000))
        assertFalse(alert("n4", "E9", key = "K2", at = 10_001, since = 5_000))

        db.forgetOnceBefore(5_000)
        assertEquals(listOf("K2"), strings("SELECT k FROM once"))
        // A text handed in before writes nothing and counts nothing.
        assertEquals(RelayDb.Handed.BEFORE, text("t5", "E10", key = "K2", at = 10_002, since = 5_000))
        assertTrue("texts 1, notifications 1: this notification is one more", alert("n5", "E11", key = "K2", at = 10_003, since = 5_000))
    }

    @Test
    fun aTwinThatFailsToBeWrittenIsNotCounted() {
        val once = Once("K", text = true, since = 0)
        assertEquals(RelayDb.Handed.QUEUED, db.handText("t1", 100, line(100), ToSend("E1", "p:AQ==", 100), once))
        // The same event id again: the hand-in fails as a whole, and its count with it.
        assertThrows(SQLiteConstraintException::class.java) { db.handText("t2", 100, line(100), ToSend("E1", "p:AQ==", 100), once) }
        assertEquals(listOf("1"), strings("SELECT texts FROM once"))
    }

    @Test
    fun countsWhatARecipeSentAlsoAfterTheLogWasDeleted() {
        val bank = "kr.bank.transactions"
        val first = db.addWaiting(line(1_000).copy(recipe = bank, details = true), "E1", "p:AQ==", 1_000)
        assertEquals(RelayDb.Handed.QUEUED, db.handText("t1", 2_000, line(2_000).copy(recipe = bank, details = true, original = false), ToSend("E2", "p:AQ==", 2_000)))
        db.addLog(line(3_000).copy(recipe = bank, result = LogResult.NOT_SENT, reason = Skip.DUPLICATE.name))
        db.addLog(line(4_000).copy(result = LogResult.SENT))
        assertEquals("nothing was sent yet", 0, db.sentByRecipe(bank, 0))

        db.logSent(first, 5_000, 10, 1)
        db.logSent(db.recentLog(10).first { it.eventId == "E2" }.id, 5_000, 10, 1)
        assertEquals(2, db.sentByRecipe(bank, 0))
        assertEquals(1, db.sentByRecipe(bank, 1_500))
        assertEquals(0, db.sentByRecipe("kr.card.payments", 0))
        // What was sent of a line is told; the recipe itself is stored as a digest and never comes back.
        db.recentLog(10).first { it.eventId == "E2" }.let {
            assertTrue(it.details)
            assertFalse(it.original)
            assertNull(it.recipe)
        }
        db.recentLog(10).first { it.eventId == "E1" }.let { assertTrue(it.details && it.original) }
        assertFalse("the id of a recipe is not stored as it is", everyStoredText().any { bank in it })

        // Both waiting ones are gone from the list to send; deleting the log keeps what the counts need.
        for (row in db.due(Long.MAX_VALUE, 10)) db.removeFromOutbox(row.id)
        db.clearLog(countedFrom = 0)
        assertTrue(db.recentLog(10).isEmpty())
        assertEquals(2, db.sentByRecipe(bank, 0))
    }

    /** A database made by the first version of the tables gets what recipes need, and keeps what it holds. */
    @Test
    fun anOlderDatabaseIsBroughtUpToDate() {
        val app = RuntimeEnvironment.getApplication()
        val file = app.getDatabasePath("older.db").also { it.parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            old.execSQL(
                """CREATE TABLE outbox(id INTEGER PRIMARY KEY AUTOINCREMENT, event_id TEXT NOT NULL UNIQUE, body TEXT NOT NULL,
                    received_at INTEGER NOT NULL, attempts INTEGER NOT NULL DEFAULT 0, next_at INTEGER NOT NULL DEFAULT 0, first_fail_at INTEGER,
                    last_error TEXT, log_id INTEGER, nkey TEXT, held INTEGER NOT NULL DEFAULT 0)""",
            )
            old.execSQL(
                """CREATE TABLE log(id INTEGER PRIMARY KEY AUTOINCREMENT, at INTEGER NOT NULL, via TEXT NOT NULL, label TEXT NOT NULL,
                    result TEXT NOT NULL, reason TEXT, redacted INTEGER NOT NULL DEFAULT 0, event_id TEXT, attempts INTEGER NOT NULL DEFAULT 0,
                    next_at INTEGER, sent_at INTEGER, took_ms INTEGER, error TEXT, cleared INTEGER NOT NULL DEFAULT 0)""",
            )
            old.execSQL(
                """CREATE TABLE kept(id INTEGER PRIMARY KEY AUTOINCREMENT, app_digest TEXT NOT NULL, app TEXT NOT NULL, nkey TEXT,
                    at INTEGER NOT NULL, box TEXT NOT NULL, redacted INTEGER NOT NULL DEFAULT 0, ongoing INTEGER NOT NULL DEFAULT 0)""",
            )
            old.execSQL("CREATE TABLE seen(nkey TEXT PRIMARY KEY, digest TEXT NOT NULL, at INTEGER NOT NULL, sent_at INTEGER)")
            old.execSQL("CREATE TABLE handed(h TEXT PRIMARY KEY, at INTEGER NOT NULL)")
            old.execSQL("INSERT INTO log(at, via, label, result) VALUES(10, 'TEXT', 'p:MTU4ODAwMDA=', 'SENT')")
            old.version = 1
        }
        val upgraded = RelayDb(app, PlainSecretBox(), file.path)
        try {
            upgraded.recentLog(10).single().let {
                assertEquals(LogResult.SENT, it.result)
                assertFalse("an old line was sent as it arrived", it.details)
                assertTrue(it.original)
            }
            val once = Once("K", text = true, since = 0)
            assertEquals(RelayDb.Handed.QUEUED, upgraded.handText("t1", 100, line(100).copy(recipe = "kr.bank.transactions", details = true), ToSend("E1", "p:AQ==", 100), once))
            assertEquals(0, upgraded.sentByRecipe("kr.bank.transactions", 0))
            upgraded.wipe()
            assertTrue(upgraded.recentLog(10).isEmpty())
        } finally {
            upgraded.close()
            file.delete()
        }
    }

    /** Every text value of every table, as stored. */
    private fun everyStoredText(): List<String> = listOf("outbox", "log", "kept", "seen", "handed", "once").flatMap { table ->
        db.readableDatabase.rawQuery("SELECT * FROM $table", null).use { c ->
            val out = mutableListOf<String>()
            while (c.moveToNext()) {
                for (i in 0 until c.columnCount) if (c.getType(i) == Cursor.FIELD_TYPE_STRING) out += c.getString(i)
            }
            out
        }
    }

    private fun strings(sql: String): List<String?> = db.readableDatabase.rawQuery(sql, null).use { c ->
        val out = mutableListOf<String?>()
        while (c.moveToNext()) out += if (c.isNull(0)) null else c.getString(0)
        out
    }
}
