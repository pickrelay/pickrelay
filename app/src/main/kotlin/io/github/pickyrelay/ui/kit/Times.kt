package io.github.pickyrelay.ui.kit

import android.icu.text.DateFormat
import android.icu.text.DisplayContext
import android.icu.text.RelativeDateTimeFormatter
import android.icu.text.RelativeDateTimeFormatter.AbsoluteUnit
import android.icu.text.RelativeDateTimeFormatter.Direction
import android.icu.text.RelativeDateTimeFormatter.RelativeUnit
import android.icu.util.TimeZone
import android.icu.util.ULocale
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * Times and dates of the real app, written the way the app's language writes them ("3분 전", "어제", "오후 2:22").
 * The screens never write such words themselves: they give a moment and get the words from here. The samples of the
 * design have their own (fake/SampleTime).
 */
object Times {
    private const val MINUTE = 60_000L
    private const val HOUR = 60 * MINUTE
    private const val DAY = 24 * HOUR

    private fun relative(locale: Locale, capital: Boolean): RelativeDateTimeFormatter =
        RelativeDateTimeFormatter.getInstance(
            ULocale.forLocale(locale),
            null,
            RelativeDateTimeFormatter.Style.LONG,
            if (capital) DisplayContext.CAPITALIZATION_FOR_BEGINNING_OF_SENTENCE else DisplayContext.CAPITALIZATION_NONE,
        )

    /**
     * How long ago [at] was: [justNow] within a minute (and for a moment that lies ahead, after the phone's clock was
     * set back), then "3분 전", "2시간 전", and from a day on the day itself ([day]).
     */
    fun ago(at: Long, now: Long, locale: Locale, justNow: String, zone: ZoneId = ZoneId.systemDefault(), capital: Boolean = false): String {
        val passed = now - at
        return when {
            passed < MINUTE -> justNow
            passed < HOUR -> relative(locale, capital).format((passed / MINUTE).toDouble(), Direction.LAST, RelativeUnit.MINUTES)
            passed < DAY -> relative(locale, capital).format((passed / HOUR).toDouble(), Direction.LAST, RelativeUnit.HOURS)
            else -> day(at, now, locale, zone, capital)
        }
    }

    /**
     * How long ago [at] was, always as a count: "1분 전" at the least, "3시간 전", "2일 전". For a sentence that goes on
     * after it ("마지막으로 3분 전에 보냈어요"), where "just now" or "yesterday" would not fit.
     */
    fun passed(at: Long, now: Long, locale: Locale, capital: Boolean = false): String {
        val passed = now - at
        val words = relative(locale, capital)
        return when {
            passed < HOUR -> words.format((passed / MINUTE).coerceAtLeast(1).toDouble(), Direction.LAST, RelativeUnit.MINUTES)
            passed < DAY -> words.format((passed / HOUR).toDouble(), Direction.LAST, RelativeUnit.HOURS)
            else -> words.format((passed / DAY).toDouble(), Direction.LAST, RelativeUnit.DAYS)
        }
    }

    /** The day of [at]: "오늘", "어제", or its date ("12월 18일", with the year when it is not this year's). */
    fun day(at: Long, now: Long, locale: Locale, zone: ZoneId = ZoneId.systemDefault(), capital: Boolean = false): String {
        val then = dateOf(at, zone)
        val today = dateOf(now, zone)
        return when {
            then == today -> relative(locale, capital).format(Direction.THIS, AbsoluteUnit.DAY)
            then == today.minusDays(1) -> relative(locale, capital).format(Direction.LAST, AbsoluteUnit.DAY)
            then.year == today.year -> format("MMMMd", at, locale, zone)
            else -> format("yMMMMd", at, locale, zone)
        }
    }

    /** The day [date] as its date: "12월 17일", with the year when it is not this year's. */
    fun date(date: LocalDate, now: Long, locale: Locale, zone: ZoneId = ZoneId.systemDefault()): String {
        val at = date.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        return format(if (date.year == dateOf(now, zone).year) "MMMMd" else "yMMMMd", at, locale, zone)
    }

    /** The time of day of [at], in 12 or 24 hours as the phone is set: "14:22", "오후 2:22", "2:22 PM". */
    fun clock(at: Long, locale: Locale, twentyFour: Boolean, zone: ZoneId = ZoneId.systemDefault()): String =
        format(if (twentyFour) "Hm" else "hm", at, locale, zone)

    /**
     * The full hour of [at] under a chart: "0시" and "12시" in a language that names the hour (as the design draws
     * them, whatever the phone's setting: nothing is shorter), else as the phone is set: "12 AM" or "00:00".
     */
    fun hour(at: Long, locale: Locale, twentyFour: Boolean, zone: ZoneId = ZoneId.systemDefault()): String {
        val named = format("H", at, locale, zone)
        return when {
            named.any { it.isLetter() } -> named
            twentyFour -> format("Hm", at, locale, zone)
            else -> format("h", at, locale, zone)
        }
    }

    /** When the day of [at] began on this phone's clock. */
    fun startOfDay(at: Long, zone: ZoneId = ZoneId.systemDefault()): Long = dateOf(at, zone).atStartOfDay(zone).toInstant().toEpochMilli()

    /** Which part of its day had passed at [at]: 0 at its start, 1 at its end. */
    fun partOfDay(at: Long, zone: ZoneId = ZoneId.systemDefault()): Float {
        val start = startOfDay(at, zone)
        val end = dateOf(at, zone).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return ((at - start).toFloat() / (end - start)).coerceIn(0f, 1f)
    }

    private fun dateOf(at: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()

    private fun format(skeleton: String, at: Long, locale: Locale, zone: ZoneId): String =
        DateFormat.getInstanceForSkeleton(skeleton, locale).apply { timeZone = TimeZone.getTimeZone(zone.id) }.format(Date(at))
}

/** Whether the phone is set to show times in 24 hours ("14:22") rather than 12 ("오후 2:22"). */
@Composable
fun rememberTwentyFourHours(): Boolean {
    val context = LocalContext.current
    return remember(context) { android.text.format.DateFormat.is24HourFormat(context) }
}

/**
 * The time now, read again every [everyMs]: what a screen writes as "3 minutes ago" or draws at "now" moves on while
 * it is looked at.
 */
@Composable
fun rememberNow(everyMs: Long = 30_000L): State<Long> {
    val now = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(everyMs) {
        while (true) {
            delay(everyMs)
            now.longValue = System.currentTimeMillis()
        }
    }
    return now
}
