package io.github.pickyrelay.fake

import android.icu.text.DateFormat
import android.icu.text.DisplayContext
import android.icu.text.RelativeDateTimeFormatter
import android.icu.text.RelativeDateTimeFormatter.AbsoluteUnit
import android.icu.text.RelativeDateTimeFormatter.Direction
import android.icu.text.RelativeDateTimeFormatter.RelativeUnit
import android.icu.util.Calendar
import android.icu.util.ULocale
import java.util.Locale

/**
 * Times and dates of the sample data, written the way the app's language writes them ("3분 전", "3 minutes ago").
 * The screens never write such words themselves: they give numbers and get the words from here.
 */
object SampleTime {
    private fun relative(locale: Locale, capital: Boolean): RelativeDateTimeFormatter =
        RelativeDateTimeFormatter.getInstance(
            ULocale.forLocale(locale),
            null,
            RelativeDateTimeFormatter.Style.LONG,
            if (capital) DisplayContext.CAPITALIZATION_FOR_BEGINNING_OF_SENTENCE else DisplayContext.CAPITALIZATION_NONE,
        )

    /** "3분 전" / "3 minutes ago". */
    fun minutesAgo(n: Int, locale: Locale, capital: Boolean = false): String =
        relative(locale, capital).format(n.toDouble(), Direction.LAST, RelativeUnit.MINUTES)

    /** "3시간 전" / "3 hours ago". */
    fun hoursAgo(n: Int, locale: Locale, capital: Boolean = false): String =
        relative(locale, capital).format(n.toDouble(), Direction.LAST, RelativeUnit.HOURS)

    /** "오늘" / "today" ("Today" with [capital]). */
    fun today(locale: Locale, capital: Boolean = false): String = relative(locale, capital).format(Direction.THIS, AbsoluteUnit.DAY)

    /** "어제" / "yesterday" ("Yesterday" with [capital]). */
    fun yesterday(locale: Locale, capital: Boolean = false): String = relative(locale, capital).format(Direction.LAST, AbsoluteUnit.DAY)

    /**
     * A time of day: "14:22" in Korean, "2:22 PM" in English — as the design draws them.
     * The real app will follow the phone's 12 or 24 hour setting.
     */
    fun clock(hour: Int, minute: Int, locale: Locale): String =
        if (locale.language == "ko") String.format(Locale.ROOT, "%02d:%02d", hour, minute) else format("jm", at(2026, 12, 20, hour, minute), locale)

    /** A full hour under the chart: "0시" / "12 AM". */
    fun hour(hour: Int, locale: Locale): String = format(if (locale.language == "ko") "H" else "j", at(2026, 12, 20, hour, 0), locale)

    /** "12월 19일" / "December 19". */
    fun monthDay(month: Int, day: Int, locale: Locale): String = format("MMMMd", at(2026, month, day, 12, 0), locale)

    /** "2026년 12월 20일" / "December 20, 2026". */
    fun fullDate(year: Int, month: Int, day: Int, locale: Locale): String = format("yMMMMd", at(year, month, day, 12, 0), locale)

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int): Calendar =
        Calendar.getInstance(ULocale.ROOT).apply {
            clear()
            set(year, month - 1, day, hour, minute)
        }

    private fun format(skeleton: String, calendar: Calendar, locale: Locale): String =
        DateFormat.getInstanceForSkeleton(skeleton, locale).apply { this.calendar = calendar.clone() as Calendar }.format(calendar.time)
}
