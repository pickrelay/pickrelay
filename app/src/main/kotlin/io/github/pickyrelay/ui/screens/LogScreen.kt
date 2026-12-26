package io.github.pickyrelay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.LocalWorld
import io.github.pickyrelay.fake.SampleTime
import io.github.pickyrelay.ui.kit.BoxTone
import io.github.pickyrelay.ui.kit.HalfButton
import io.github.pickyrelay.ui.kit.OutlineButton
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.Segmented
import io.github.pickyrelay.ui.kit.TextButton
import io.github.pickyrelay.ui.kit.Tone
import io.github.pickyrelay.ui.kit.ToneBox
import io.github.pickyrelay.ui.kit.TopBar
import io.github.pickyrelay.ui.kit.TwoButtons
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.bottomLine
import io.github.pickyrelay.ui.kit.count
import io.github.pickyrelay.ui.kit.currentLocale
import io.github.pickyrelay.ui.kit.pressable
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts
import java.util.Locale

/** What became of an alert: the word at the end of its row. */
internal enum class LogShown { NotSent, Sent, Failed }

/** Why it went that way: the sentence a row shows when it is opened. */
private enum class LogReason { Got, GotBoth, Silent, NotSender, Hidden, NotKind }

/**
 * An alert of the sample history.
 *
 * @param name the name a recipe knows, an app's name, or a number as it is
 * @param app the app the notification came through, when [name] is a title inside that app
 * @param seconds how long the server took to answer
 */
private class LogSample(
    val today: Boolean,
    val hour: Int,
    val minute: Int,
    val name: String,
    val byText: Boolean,
    val reason: LogReason,
    val app: String? = null,
    val seconds: Double = 0.0,
) {
    /**
     * The Play edition reads no texts. Its sample history holds the same alerts, come as notifications of the
     * banks' apps, and leaves out the plain phone number, which only a text can come from.
     */
    val shownHere: Boolean get() = Edition.readsTexts || reason != LogReason.NotSender
    val cameByText: Boolean get() = byText && Edition.readsTexts

    /** The one that failed counts as sent once "send again now" was pressed. */
    fun result(fixed: Boolean): LogShown = when (reason) {
        LogReason.Got, LogReason.GotBoth -> LogShown.Sent
        LogReason.Silent -> if (fixed) LogShown.Sent else LogShown.Failed
        LogReason.NotSender, LogReason.Hidden, LogReason.NotKind -> LogShown.NotSent
    }
}

private val LogSamples = listOf(
    LogSample(today = true, hour = 14, minute = 22, name = "농협은행", byText = true, reason = LogReason.GotBoth, seconds = 0.3),
    LogSample(today = true, hour = 13, minute = 58, name = "우리은행", byText = true, reason = LogReason.Silent),
    LogSample(today = true, hour = 13, minute = 40, name = "010-0000-0000", byText = true, reason = LogReason.NotSender),
    LogSample(today = true, hour = 11, minute = 7, name = "토스", byText = false, reason = LogReason.Hidden),
    LogSample(today = false, hour = 18, minute = 31, name = "CJ대한통운", byText = false, reason = LogReason.Got, app = "카카오톡", seconds = 0.4),
    LogSample(today = false, hour = 9, minute = 15, name = "농협은행", byText = true, reason = LogReason.NotKind),
)

/** The place of the alert that failed and waits to be sent again. */
private const val LogWaitingIndex = 1

/** How often the failed one was tried, and in how many minutes it is tried again. */
private const val LogTries = 3
private const val LogRetryMinutes = 5

private val LogTimeStyle = ts(14)
private val LogNameStyle = ts(16, 600)
private val LogViaStyle = ts(14)
private val LogResultStyle = ts(14, 600)

/** A sample alert as the list shows it now. [index] is its place in the sample list. */
private class LogRow(val index: Int, val sample: LogSample, val result: LogShown)

/**
 * One alert as a row of the list.
 *
 * @param id tells the rows apart
 * @param name who it came from: a number as it is, or an app's name
 * @param via how it came: as a text, as an app notification, or through which app
 * @param retry "send again now" is offered when the row is open
 * @param opens a press opens the row to say why
 */
internal class LogLine(
    val id: Long,
    val time: String,
    val name: String,
    val via: String,
    val result: LogShown,
    val retry: Boolean = result == LogShown.Failed,
    val opens: Boolean = true,
)

/** The alerts of one day under its name ("Today", "Yesterday", "December 18"), the newest first. */
internal class LogDay(val title: String, val lines: List<LogLine>)

/**
 * Screen 12 — "History": what came in, day by day, and whether it was sent. A row opens to say why, and a
 * failed one can be sent again at once. Everything can be deleted except what still waits to be sent.
 */
@Composable
fun LogScreen() {
    val live = LocalWorld.current.live
    if (live != null) {
        LogLive(live)
        return
    }
    val locale = currentLocale
    // 0 all, 1 sent, 2 not sent (a failed one is not sent either).
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // The place of the row that shows its reason, -1 when none does. The failed one is open at the start.
    var open by rememberSaveable { mutableIntStateOf(LogWaitingIndex) }
    var fixed by rememberSaveable { mutableStateOf(false) }
    // 0 nothing deleted, 1 all deleted but the one that waits, 2 all deleted.
    var gone by rememberSaveable { mutableIntStateOf(0) }

    val left = LogSamples.mapIndexedNotNull { index, sample ->
        val kept = gone == 0 || (gone == 1 && index == LogWaitingIndex)
        if (kept && sample.shownHere) LogRow(index, sample, sample.result(fixed)) else null
    }
    val rows = left.filter { tab == 0 || (it.result == LogShown.Sent) == (tab == 1) }
    val waiting = left.count { it.result == LogShown.Failed }
    val times = remember(locale) { LogSamples.map { SampleTime.clock(it.hour, it.minute, locale) } }
    val viaText = t(R.string.log_via_text)
    val viaApp = t(R.string.log_via_app)
    val viaOf = { sample: LogSample -> sample.app ?: if (sample.cameByText) viaText else viaApp }

    LogView(
        days = listOf(true, false).mapNotNull { today ->
            val ofDay = rows.filter { it.sample.today == today }
            if (ofDay.isEmpty()) {
                null
            } else {
                LogDay(
                    title = if (today) SampleTime.today(locale, capital = true) else SampleTime.yesterday(locale, capital = true),
                    lines = ofDay.map { LogLine(it.index.toLong(), times[it.index], it.sample.name, viaOf(it.sample), it.result) },
                )
            }
        },
        tab = tab,
        onTab = {
            tab = it
            open = -1
        },
        open = open.toLong(),
        onToggle = { id -> open = if (open.toLong() == id) -1 else id.toInt() },
        onRetry = { fixed = true },
        why = { line -> logWhy(LogSamples[line.id.toInt()], line.result) },
        deletable = left.any { it.result != LogShown.Failed },
        waiting = waiting,
        onDeleteAll = {
            // What still waits stays in the list and keeps trying.
            gone = if (waiting > 0) 1 else 2
            tab = 0
            open = -1
        },
        emptyText = if (rows.isNotEmpty()) null else t(if (left.isNotEmpty()) R.string.log_none else R.string.log_deleted),
        // Whether the name fits between the time and the result is decided once, for every row the list can
        // have (not only the ones the chosen tab shows), so that the rows look alike and do not change with the tab.
        allTimes = times,
        allNames = LogSamples.map { it.name },
        allVias = LogSamples.map(viaOf),
    )
}

/**
 * The history as it is drawn, for the samples and for the real log alike.
 *
 * @param days what the chosen tab shows, the newest day first
 * @param tab 0 all, 1 sent, 2 not sent (a failed one is not sent either)
 * @param open the [LogLine.id] of the row that shows its reason; none when no row has it
 * @param why the sentence an open row shows
 * @param deletable there is something "delete all" would delete
 * @param waiting how many still wait to be sent: they stay when all is deleted
 * @param emptyText what to say when [days] is empty; null to say nothing
 * @param allTimes the times, names and ways of every row the list can have: the rows are shaped by the widest
 */
@Composable
internal fun LogView(
    days: List<LogDay>,
    tab: Int,
    onTab: (Int) -> Unit,
    open: Long,
    onToggle: (Long) -> Unit,
    onRetry: (LogLine) -> Unit,
    why: @Composable (LogLine) -> String,
    deletable: Boolean,
    waiting: Int,
    onDeleteAll: () -> Unit,
    emptyText: String?,
    allTimes: List<String>,
    allNames: List<String>,
    allVias: List<String>,
    scrollState: ScrollState = rememberScrollState(),
) {
    val nav = LocalNav.current
    var asking by rememberSaveable { mutableStateOf(false) }
    val timeWidth = logTimeWidth(allTimes)

    // Deleting cannot be undone, so it is asked once, at the bottom.
    val askBar: @Composable ColumnScope.() -> Unit = {
        Column(modifier = Modifier.padding(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Txt(
                t(R.string.log_delete_ask),
                style = ts(15, 600, 1.5),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (waiting > 0) {
                Txt(count(R.plurals.log_delete_wait, waiting), style = ts(14, line = 1.5), color = Pick.colors.sub)
            }
        }
        TwoButtons {
            HalfButton(text = t(R.string.common_cancel), onClick = { asking = false })
            HalfButton(
                text = t(R.string.common_delete_all),
                onClick = {
                    asking = false
                    onDeleteAll()
                },
                tone = Tone.Orange,
            )
        }
    }

    PickScaffold(
        topBar = {
            TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) {
                if (deletable && !asking) {
                    TextButton(
                        text = t(R.string.common_delete_all),
                        onClick = { asking = true },
                        // Its text ends where the content ends; the touch area reaches 8 further.
                        modifier = Modifier.offset(x = 8.dp),
                        style = ts(15, 600),
                        fill = false,
                    )
                }
            }
        },
        bottomBar = if (asking) askBar else null,
        scrollState = scrollState,
    ) {
        Txt(t(R.string.common_history), style = Type.title, modifier = Modifier.semantics { heading() })
        Segmented(
            options = listOf(t(R.string.common_all), t(R.string.log_sent), t(R.string.log_not_sent)),
            selected = tab,
            onSelect = onTab,
        )
        val results = listOf(t(R.string.log_not_sent), t(R.string.log_sent), t(R.string.log_failed))
        BoxWithConstraints {
            val stacked = logRowsStack(names = allNames, vias = allVias, results = results, width = maxWidth - timeWidth - 24.dp)
            Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
                days.forEach { day ->
                    key(day.title) {
                        Column {
                            Txt(
                                day.title,
                                style = ts(15, 600, 1.5),
                                modifier = Modifier.padding(bottom = 4.dp).semantics { heading() },
                            )
                            day.lines.forEach { line ->
                                key(line.id) {
                                    LogEntryRow(
                                        line = line,
                                        timeWidth = timeWidth,
                                        stacked = stacked,
                                        open = open == line.id && line.opens,
                                        onToggle = { onToggle(line.id) },
                                        onRetry = { onRetry(line) },
                                        why = why,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (emptyText != null) {
            Txt(emptyText, style = Type.body, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
}

/**
 * One alert: when it came, from whom, how it came, and what became of it. Pressed, it shows why — in the
 * colour of the result — and a failed one offers to send it again now.
 *
 * @param timeWidth the width of the time column, the same for every row so that the names line up
 * @param stacked the name has no room between the time and the result (large text): the time and the
 * result share the first line, and the name and how it came take the whole width under them
 */
@Composable
private fun LogEntryRow(
    line: LogLine,
    timeWidth: Dp,
    stacked: Boolean,
    open: Boolean,
    onToggle: () -> Unit,
    onRetry: () -> Unit,
    why: @Composable (LogLine) -> String,
) {
    val time = line.time
    val via = line.via
    val state = t(
        when (line.result) {
            LogShown.NotSent -> R.string.log_not_sent
            LogShown.Sent -> R.string.log_sent
            LogShown.Failed -> R.string.log_failed
        },
    )
    val stateColor = when (line.result) {
        LogShown.NotSent -> Pick.colors.sub
        LogShown.Sent -> Pick.colors.blue
        LogShown.Failed -> Pick.colors.orange
    }
    val boxTone = when (line.result) {
        LogShown.NotSent -> BoxTone.Grey
        LogShown.Sent -> BoxTone.Blue
        LogShown.Failed -> BoxTone.Orange
    }
    Column(
        // 1 under the row for the divider, which takes room in the design.
        modifier = Modifier.fillMaxWidth().bottomLine(Pick.colors.line).padding(bottom = 1.dp),
    ) {
        val rowModifier = Modifier
            .fillMaxWidth()
            // A row that has nothing more to say is not pressed.
            .then(
                if (line.opens) {
                    Modifier
                        .pressable(onClick = onToggle)
                        .semantics {
                            if (open) collapse { onToggle(); true } else expand { onToggle(); true }
                        }
                } else {
                    Modifier
                },
            )
            .heightIn(min = 72.dp)
            .padding(vertical = 14.dp)
        if (stacked) {
            Column(modifier = rowModifier, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Txt(time, style = LogTimeStyle, color = Pick.colors.sub, modifier = Modifier.weight(1f))
                    Txt(state, style = LogResultStyle, color = stateColor)
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Txt(line.name, style = LogNameStyle)
                    Txt(via, style = LogViaStyle, color = Pick.colors.sub)
                }
            }
        } else {
            Row(
                modifier = rowModifier,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Txt(time, style = LogTimeStyle, color = Pick.colors.sub, modifier = Modifier.width(timeWidth))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Txt(line.name, style = LogNameStyle)
                    Txt(via, style = LogViaStyle, color = Pick.colors.sub)
                }
                Txt(state, style = LogResultStyle, color = stateColor)
            }
        }
        if (open) {
            ToneBox(
                tone = boxTone,
                modifier = Modifier.padding(bottom = 14.dp),
                corner = 12.dp,
                padding = PaddingValues(14.dp),
                gap = 10.dp,
            ) {
                Txt(
                    why(line),
                    style = ts(14, line = 1.55),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                if (line.retry) {
                    // Filled blue: pressing it sends something out of the phone.
                    OutlineButton(
                        text = t(R.string.log_retry_now),
                        onClick = onRetry,
                        color = Pick.colors.onFilled,
                        borderColor = Pick.colors.blue,
                        background = Pick.colors.blue,
                    )
                }
            }
        }
    }
}

/** The sentence that says why an alert was sent, was not sent, or failed. */
@Composable
private fun logWhy(sample: LogSample, result: LogShown): String {
    val locale = currentLocale
    return when (sample.reason) {
        LogReason.Got -> t(R.string.log_got, "sec" to logSeconds(sample.seconds, locale))
        LogReason.GotBoth ->
            t(R.string.log_got, "sec" to logSeconds(sample.seconds, locale)) + " " + t(R.string.log_got_both)
        LogReason.Silent ->
            if (result == LogShown.Sent) {
                t(R.string.log_got_again)
            } else {
                t(R.string.log_silent) + " " +
                    count(R.plurals.log_retry, LogTries, "min" to LogRetryMinutes) + " " +
                    t(R.string.log_marked)
            }
        LogReason.NotSender -> t(R.string.log_not_sender)
        LogReason.Hidden -> t(R.string.log_hidden)
        LogReason.NotKind -> t(R.string.log_not_kind)
    }
}

/** Seconds with one decimal, written the way the language writes numbers: "0.3". */
internal fun logSeconds(seconds: Double, locale: Locale): String = String.format(locale, "%.1f", seconds)

/**
 * The width of the time column: as wide as the widest time of the list ("11:07 AM"), and at least 48.
 * Measured, so that a time is never cut and the names of all rows start at the same place.
 */
@Composable
private fun logTimeWidth(times: List<String>): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(times, density) {
        with(density) {
            val widest = times.maxOfOrNull { measurer.measure(it, LogTimeStyle, maxLines = 1).size.width } ?: 0
            maxOf(48.dp.roundToPx(), widest).toDp()
        }
    }
}

/**
 * Whether the rows put the name under the time: true when a name, or the line that says how it came, does
 * not fit on one line between the time and the widest result.
 *
 * @param width the width a row has for the name and the result, without the time and the room around the name
 */
@Composable
private fun logRowsStack(names: List<String>, vias: List<String>, results: List<String>, width: Dp): Boolean {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(names, vias, results, width, density) {
        with(density) {
            val name = names.maxOfOrNull { measurer.measure(it, LogNameStyle, maxLines = 1).size.width } ?: 0
            val via = vias.maxOfOrNull { measurer.measure(it, LogViaStyle, maxLines = 1).size.width } ?: 0
            val result = results.maxOfOrNull { measurer.measure(it, LogResultStyle, maxLines = 1).size.width } ?: 0
            maxOf(name, via) + result > width.roundToPx()
        }
    }
}
