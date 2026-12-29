package io.github.pickyrelay.ui.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.Live
import io.github.pickyrelay.app.LocalWorld
import io.github.pickyrelay.app.appNamer
import io.github.pickyrelay.app.fromDb
import io.github.pickyrelay.app.settingsNow
import io.github.pickyrelay.app.statusNow
import io.github.pickyrelay.relay.Intake
import io.github.pickyrelay.relay.Skip
import io.github.pickyrelay.send.Fail
import io.github.pickyrelay.send.LastFail
import io.github.pickyrelay.store.LogResult
import io.github.pickyrelay.store.LogRow
import io.github.pickyrelay.ui.kit.Times
import io.github.pickyrelay.ui.kit.count
import io.github.pickyrelay.ui.kit.currentLocale
import io.github.pickyrelay.ui.kit.rememberNow
import io.github.pickyrelay.ui.kit.rememberTwentyFourHours
import io.github.pickyrelay.ui.kit.t
import kotlinx.coroutines.flow.filter

/** How many lines of the log are read at first, and how many more each time the end of the list is reached. */
private const val LogPage = 200

/** How near the end of the list (in pixels) the next lines are read. */
private const val LogMoreWithin = 600

/** What the history reads: its newest lines, how many still wait to be sent, and whether anything ever came. */
private class LogRead(val rows: List<LogRow>, val waiting: Int, val any: Boolean)

/**
 * The history of the real app: the log as the reading and sending parts wrote it (store/RelayDb), the newest first.
 * Only who it came from, when and what became of it: the words of a text or notification are never in the log.
 *
 * One that waits is "failed" once the server was tried for it, or while nothing reaches the server at all (the phone
 * is offline, for example); one that was not tried yet for another reason is not sent yet (sending is paused, or it
 * goes this moment).
 */
@Composable
internal fun LogLive(live: Live) {
    val world = LocalWorld.current
    val locale = currentLocale
    val twentyFour = rememberTwentyFourHours()
    val now by rememberNow()
    val settings = live.settingsNow()
    val status = live.statusNow()
    val nameOf = live.appNamer()
    val scroll = rememberScrollState()
    // 0 all, 1 sent, 2 not sent (a failed one is not sent either).
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // The row that shows its reason, -1 when none does.
    var open by rememberSaveable { mutableLongStateOf(-1L) }
    var limit by rememberSaveable { mutableIntStateOf(LogPage) }
    val read = live.fromDb(limit) { db -> LogRead(db.recentLog(limit), db.waiting().first, db.hasLog()) }

    // The end of the list is near, and there may be older lines: they are read too.
    val full = read != null && read.rows.size >= limit
    LaunchedEffect(scroll, full) {
        if (full) {
            snapshotFlow { scroll.maxValue > 0 && scroll.value >= scroll.maxValue - LogMoreWithin }
                .filter { it }
                .collect { limit += LogPage }
        }
    }

    val paused = settings?.paused == true
    val last = status?.last?.takeIf { status.failingSince != null }
    val today = Times.startOfDay(now)
    val region = locale.country
    val viaText = t(R.string.log_via_text)
    val viaApp = t(R.string.log_via_app)
    val rows = read?.rows.orEmpty()
    val lines = remember(rows, paused, last != null, locale, twentyFour, nameOf, viaText, viaApp) {
        rows.map { row ->
            val byText = row.via == Intake.VIA_TEXT
            val via = if (byText) viaText else viaApp
            val shown = when (row.result) {
                LogResult.SENT -> LogShown.Sent
                LogResult.NOT_SENT -> LogShown.NotSent
                LogResult.WAITING -> if (row.attempts > 0 || (last != null && !paused)) LogShown.Failed else LogShown.NotSent
            }
            LogLine(
                id = row.id,
                time = Times.clock(row.at, locale, twentyFour),
                name = when {
                    // No sender, or one that can no longer be read on this phone: only how it came is known.
                    row.label.isEmpty() -> via
                    byText -> senderShown(row.label, region)
                    else -> nameOf(row.label)
                },
                via = via,
                result = shown,
                // While sending is paused nothing goes: "resume" is on home.
                retry = shown == LogShown.Failed && !paused,
                opens = row.result != LogResult.NOT_SENT || whyNot(row.reason) != null,
            )
        }
    }
    val byId = remember(rows) { rows.associateBy { it.id } }
    val shown = lines.filter { tab == 0 || (it.result == LogShown.Sent) == (tab == 1) }
    val days = remember(shown, rows, today, locale) {
        shown.groupBy { Times.startOfDay(byId.getValue(it.id).at) }
            .map { (start, ofDay) -> LogDay(Times.day(start, today, locale, capital = true), ofDay) }
    }

    LogView(
        days = days,
        tab = tab,
        onTab = {
            tab = it
            open = -1L
        },
        open = open,
        onToggle = { id -> open = if (open == id) -1L else id },
        onRetry = { live.sendAgainNow() },
        why = { line -> byId[line.id]?.let { whyOf(it, line.result, paused, last, now) }.orEmpty() },
        deletable = rows.any { it.result != LogResult.WAITING },
        waiting = read?.waiting ?: 0,
        onDeleteAll = {
            live.clearLog()
            tab = 0
            open = -1L
            limit = LogPage
        },
        emptyText = when {
            read == null || days.isNotEmpty() -> null
            rows.isNotEmpty() -> t(R.string.log_none)
            // Something came once, and nothing is listed: it was deleted.
            read.any || world.arrived -> t(R.string.log_deleted)
            else -> t(R.string.log_empty)
        },
        allTimes = remember(lines) { lines.map { it.time }.distinct() },
        allNames = remember(lines) { lines.map { it.name }.distinct() },
        allVias = remember(viaText, viaApp) { if (Edition.readsTexts) listOf(viaText, viaApp) else listOf(viaApp) },
        scrollState = scroll,
    )
}

/**
 * The text that says why one was not sent. Every reason has words: a reason added to [Skip] without a line here does
 * not compile. Null only for a reason this version of the app does not know (a line written by a newer one).
 */
internal fun whyNot(reason: String?): Int? = when (Skip.entries.firstOrNull { it.name == reason }) {
    Skip.NOT_SENDER -> R.string.log_not_sender
    Skip.NOT_APP -> R.string.log_not_app
    Skip.HIDDEN -> R.string.log_hidden
    // "Add a server to start sending."
    Skip.NO_DESTINATION -> R.string.home_no_dest_sub
    Skip.NOT_KIND -> R.string.log_not_kind
    // The design has no sentence for it yet: the name of the recipe's setting, "each transaction only once".
    Skip.DUPLICATE -> R.string.recipe_once
    Skip.UNREADABLE -> R.string.log_unreadable
    null -> null
}

/**
 * The sentence an open row shows.
 *
 * @param last the failure that keeps everything from the server now; null while sending works
 */
@Composable
private fun whyOf(row: LogRow, shown: LogShown, paused: Boolean, last: LastFail?, now: Long): String {
    val locale = currentLocale
    return when (row.result) {
        LogResult.SENT -> {
            val got = if (row.attempts > 1) {
                t(R.string.log_got_again)
            } else {
                t(R.string.log_got, "sec" to logSeconds((row.tookMs ?: 0L) / 1000.0, locale))
            }
            when {
                // Android gave it without its words, and so it went.
                row.redacted -> got + " " + t(R.string.log_hidden_sent)
                row.details && row.original -> got + " " + t(R.string.log_got_both)
                else -> got
            }
        }
        LogResult.NOT_SENT -> whyNot(row.reason)?.let { t(it) }.orEmpty()
        LogResult.WAITING -> {
            // Its own last try, or what keeps everything from the server now.
            val own = row.error?.let { name -> Fail.entries.firstOrNull { it.name == name } }
            val fail = own ?: last?.fail?.takeIf { shown == LogShown.Failed }
            val failed = when (fail) {
                null -> null
                Fail.SILENT -> t(R.string.log_silent)
                else -> sentence(failTitle(fail, if (own == null) last?.code else null))
            }
            val next = when {
                paused -> t(R.string.home_paused_sub)
                row.attempts > 0 -> {
                    val minutes = (((row.nextAt ?: now) - now + MINUTE_MS - 1) / MINUTE_MS).coerceAtLeast(1L).toInt()
                    count(R.plurals.log_retry, row.attempts, "min" to minutes) + " " + t(R.string.log_marked)
                }
                else -> t(R.string.log_marked)
            }
            listOfNotNull(failed, next).joinToString(" ")
        }
    }
}

/** A title as a sentence among others: with a full stop, when it has no end mark of its own. */
private fun sentence(title: String): String = if (title.isEmpty() || title.last() in ".!?。") title else "$title."

private const val MINUTE_MS = 60_000L
