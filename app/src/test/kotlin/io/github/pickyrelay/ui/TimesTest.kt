package io.github.pickyrelay.ui

import io.github.pickyrelay.ui.kit.Times
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/** The times and dates the real app writes, in the two languages it has. */
@RunWith(RobolectricTestRunner::class)
class TimesTest {
    private val seoul = ZoneId.of("Asia/Seoul")
    private val ko = Locale.forLanguageTag("ko")
    private val en = Locale.forLanguageTag("en")
    private val minute = 60_000L
    private val hour = 60 * minute
    private val now = at(2026, 12, 20, 15, 0)

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, seoul).toInstant().toEpochMilli()

    /** Newer language data puts a narrow no-break space before "PM": to the eye it is a space. */
    private fun String.plain(): String = replace('\u202f', ' ').replace('\u00a0', ' ')

    @Test
    fun howLongAgo() {
        assertEquals("방금", Times.ago(now - 30_000, now, ko, "방금", seoul))
        assertEquals("the clock was set back", "방금", Times.ago(now + 5 * minute, now, ko, "방금", seoul))
        assertEquals("3분 전", Times.ago(now - 3 * minute - 5_000, now, ko, "방금", seoul))
        assertEquals("2시간 전", Times.ago(now - 2 * hour - minute, now, ko, "방금", seoul))
        assertEquals("어제", Times.ago(at(2026, 12, 19, 10, 0), now, ko, "방금", seoul))
        assertEquals("12월 18일", Times.ago(at(2026, 12, 18, 10, 0), now, ko, "방금", seoul))

        assertEquals("3 minutes ago", Times.ago(now - 3 * minute, now, en, "just now", seoul))
        assertEquals("1 hour ago", Times.ago(now - hour, now, en, "just now", seoul))
        assertEquals("yesterday", Times.ago(at(2026, 12, 19, 10, 0), now, en, "just now", seoul))
        assertEquals("December 18", Times.ago(at(2026, 12, 18, 10, 0), now, en, "just now", seoul))
    }

    @Test
    fun howLongAgoAsACount() {
        assertEquals("never 'just now': a sentence goes on after it", "1분 전", Times.passed(now - 10_000, now, ko))
        assertEquals("3분 전", Times.passed(now - 3 * minute, now, ko))
        assertEquals("5시간 전", Times.passed(now - 5 * hour - 20 * minute, now, ko))
        assertEquals("2일 전", Times.passed(now - 49 * hour, now, ko))
        assertEquals("1 minute ago", Times.passed(now, now, en))
        assertEquals("2 days ago", Times.passed(now - 49 * hour, now, en))
    }

    @Test
    fun theDay() {
        assertEquals("오늘", Times.day(at(2026, 12, 20, 0, 0), now, ko, seoul))
        assertEquals("어제", Times.day(at(2026, 12, 19, 23, 59), now, ko, seoul))
        assertEquals("12월 18일", Times.day(at(2026, 12, 18, 12, 0), now, ko, seoul))
        assertEquals("2025년 12월 31일", Times.day(at(2025, 12, 31, 12, 0), now, ko, seoul))
        // The title of a day in a list begins with a capital where the language has them.
        assertEquals("Today", Times.day(now, now, en, seoul, capital = true))
        assertEquals("Yesterday", Times.day(at(2026, 12, 19, 1, 0), now, en, seoul, capital = true))
        assertEquals("December 31, 2025", Times.day(at(2025, 12, 31, 12, 0), now, en, seoul, capital = true))
    }

    @Test
    fun theDayIsThatOfThePhonesClock() {
        // One moment, two days: late evening in Seoul is the morning of the same day in New York.
        val newYork = ZoneId.of("America/New_York")
        val moment = at(2026, 12, 20, 0, 30)
        assertEquals("오늘", Times.day(moment, moment + hour, ko, seoul))
        assertEquals(at(2026, 12, 20, 0, 0), Times.startOfDay(moment, seoul))
        assertEquals(ZonedDateTime.of(2026, 12, 19, 0, 0, 0, 0, newYork).toInstant().toEpochMilli(), Times.startOfDay(moment, newYork))
    }

    @Test
    fun theTimeFollowsThePhonesSetting() {
        val t = at(2026, 12, 20, 14, 22)
        assertEquals("14:22", Times.clock(t, ko, twentyFour = true, zone = seoul))
        assertEquals("오후 2:22", Times.clock(t, ko, twentyFour = false, zone = seoul).plain())
        assertEquals("14:22", Times.clock(t, en, twentyFour = true, zone = seoul))
        assertEquals("2:22 PM", Times.clock(t, en, twentyFour = false, zone = seoul).plain())
        assertEquals("09:05", Times.clock(at(2026, 12, 20, 9, 5), ko, twentyFour = true, zone = seoul))
    }

    @Test
    fun theHoursUnderTheChart() {
        val midnight = at(2026, 12, 20, 0, 0)
        val noon = at(2026, 12, 20, 12, 0)
        // As the design draws them, whatever the phone's setting.
        for (twentyFour in listOf(true, false)) {
            assertEquals("0시", Times.hour(midnight, ko, twentyFour, seoul))
            assertEquals("12시", Times.hour(noon, ko, twentyFour, seoul))
        }
        assertEquals("12 AM", Times.hour(midnight, en, twentyFour = false, zone = seoul).plain())
        assertEquals("12 PM", Times.hour(noon, en, twentyFour = false, zone = seoul).plain())
        assertEquals("00:00", Times.hour(midnight, en, twentyFour = true, zone = seoul))
        assertEquals("12:00", Times.hour(noon, en, twentyFour = true, zone = seoul))
    }

    @Test
    fun thePartOfTheDay() {
        assertEquals(0f, Times.partOfDay(at(2026, 12, 20, 0, 0), seoul), 0.0001f)
        assertEquals(0.5f, Times.partOfDay(at(2026, 12, 20, 12, 0), seoul), 0.0001f)
        assertEquals(0.75f, Times.partOfDay(at(2026, 12, 20, 18, 0), seoul), 0.0001f)
    }
}
