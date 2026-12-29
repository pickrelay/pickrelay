package io.github.pickyrelay.sms

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The list of MMS still being written: kept with the time each was first seen and the time it was received, for a day
 * at most (a chosen sender's MMS that waits for its content, a week), and capped.
 */
class MmsPendingTest {
    @Test
    fun keepsTheFirstSeenTimeAndLetsGoOfWhatNoLongerWaitsOrWaitedADay() {
        val prev = listOf(PendingMms(1, firstSeenAt = 1_000), PendingMms(2, firstSeenAt = 2_000))

        val next = nextPendingMms(prev, waiting = setOf(1, 3), failed = emptySet(), now = 5_000)
        assertEquals("2 no longer waits; 3 is new", listOf(PendingMms(1, 1_000), PendingMms(3, 5_000)), next)

        val almostADay = nextPendingMms(next, waiting = setOf(1), failed = emptySet(), now = 1_000 + MmsPendingRules.MAX_AGE_MS - 1)
        assertEquals(listOf(PendingMms(1, 1_000)), almostADay)

        val aDay = nextPendingMms(next, waiting = setOf(1), failed = emptySet(), now = 1_000 + MmsPendingRules.MAX_AGE_MS)
        assertEquals(emptyList<PendingMms>(), aDay)
    }

    /**
     * A phone that is roaming or has its mobile data off may download an MMS only days after its notice came: a chosen
     * sender's MMS that waits for its content waits a week. Every other one leaves after a day.
     */
    @Test
    fun aChosenNoticeWaitsAWeekForItsDownload() {
        val prev = listOf(PendingMms(1, firstSeenAt = 1_000), PendingMms(2, firstSeenAt = 1_000))
        // 1 is a chosen sender's notice that waits for its download; 2 waits for anything else.
        fun next(from: List<PendingMms>, waiting: Set<Long>, now: Long) =
            nextPendingMms(from, waiting, emptySet(), now, waitingChosen = setOf(1))

        val aDay = next(prev, setOf(1, 2), now = 1_000 + MmsPendingRules.MAX_AGE_MS)
        assertEquals("only the chosen notice still waits", listOf(PendingMms(1, 1_000)), aDay)

        val almostAWeek = next(aDay, setOf(1), now = 1_000 + MmsPendingRules.CHOSEN_MAX_AGE_MS - 1)
        assertEquals(listOf(PendingMms(1, 1_000)), almostAWeek)

        val aWeek = next(aDay, setOf(1), now = 1_000 + MmsPendingRules.CHOSEN_MAX_AGE_MS)
        assertEquals(emptyList<PendingMms>(), aWeek)

        val noLongerChosen = nextPendingMms(aDay, setOf(1), emptySet(), now = 1_000 + 2 * MmsPendingRules.MAX_AGE_MS)
        assertEquals("one that no longer waits for a chosen sender's content leaves after a day", emptyList<PendingMms>(), noLongerChosen)
    }

    @Test
    fun notesTheTimeEachWasReceivedOnceTheStoreGivesItAndKeepsIt() {
        val prev = listOf(PendingMms(1, firstSeenAt = 1_000, receivedAt = 500), PendingMms(2, firstSeenAt = 1_000))
        val times = mapOf(1L to 900L, 2L to 0L, 3L to 4_000L, 4L to -1L)

        val next = nextPendingMms(prev, setOf(1, 2, 3, 4), emptySet(), now = 5_000, receivedTimes = times)

        assertEquals(
            "a time noted is kept; 0 and below are no time",
            listOf(
                PendingMms(1, firstSeenAt = 1_000, receivedAt = 500),
                PendingMms(2, firstSeenAt = 1_000),
                PendingMms(3, firstSeenAt = 5_000, receivedAt = 4_000),
                PendingMms(4, firstSeenAt = 5_000),
            ),
            next,
        )

        val later = nextPendingMms(next, setOf(1, 2, 3, 4), emptySet(), now = 6_000, receivedTimes = mapOf(2L to 1_500L))
        assertEquals("one without a time gets it once its row has one", 1_500L, later.single { it.id == 2L }.receivedAt)
        assertEquals(listOf(500L, 1_500L, 4_000L, 0L), later.map { it.receivedAt })
    }

    @Test
    fun keepsAtMostTheCapDroppingTheOldestIds() {
        val ids = (1L..(MmsPendingRules.MAX_COUNT + 20)).toSet()

        val next = nextPendingMms(emptyList(), ids, emptySet(), now = 0)

        assertEquals(MmsPendingRules.MAX_COUNT, next.size)
        assertEquals(21L, next.first().id)
        assertEquals(ids.max(), next.last().id)
    }

    /**
     * A notice that waits only to be listed (its words are not wanted) is the cheapest to let go: it gets its line as
     * it leaves. Over the cap these leave first, whatever their ids, and then the lowest ids.
     */
    @Test
    fun overTheCapTheOnesOnlyToBeListedLeaveFirst() {
        val ids = (1L..(MmsPendingRules.MAX_COUNT + 20)).toSet()
        val listOnly = setOf(50L, 60L, MmsPendingRules.MAX_COUNT + 20L)

        val next = nextPendingMms(emptyList(), ids, emptySet(), now = 0, listOnly = listOnly)

        assertEquals(MmsPendingRules.MAX_COUNT, next.size)
        assertEquals("the ones only to be listed left", emptyList<Long>(), next.map { it.id }.filter { it in listOnly })
        assertEquals("then the lowest ids", 18L, next.first().id)
        assertEquals("still by id", next.sortedBy { it.id }, next)

        val few = nextPendingMms(emptyList(), setOf(1, 2, 3), emptySet(), now = 0, listOnly = setOf(2))
        assertEquals("under the cap they all stay", listOf(1L, 2L, 3L), few.map { it.id })
    }
}
