package io.github.pickyrelay.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.HomeState
import io.github.pickyrelay.app.Live
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.LocalWorld
import io.github.pickyrelay.app.Needs
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.app.bookNow
import io.github.pickyrelay.app.fromDb
import io.github.pickyrelay.app.rememberAllowed
import io.github.pickyrelay.app.settingsNow
import io.github.pickyrelay.app.statusNow
import io.github.pickyrelay.fake.SampleTime
import io.github.pickyrelay.fake.Samples
import io.github.pickyrelay.fake.rememberSampleRecipes
import io.github.pickyrelay.permission.Permissions
import io.github.pickyrelay.recipe.RecipeChoices
import io.github.pickyrelay.recipe.localized
import io.github.pickyrelay.relay.Chooser
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.send.Fail
import io.github.pickyrelay.send.Hosts
import io.github.pickyrelay.send.ServerTrouble
import io.github.pickyrelay.send.trouble
import io.github.pickyrelay.sms.Texts
import io.github.pickyrelay.store.LogMark
import io.github.pickyrelay.store.LogResult
import io.github.pickyrelay.ui.permission.rememberPermissionGrantAction
import io.github.pickyrelay.ui.kit.BoxTone
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.Times
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.count
import io.github.pickyrelay.ui.kit.currentLocale
import io.github.pickyrelay.ui.kit.fill
import io.github.pickyrelay.ui.kit.rememberNow
import io.github.pickyrelay.ui.kit.rememberTwentyFourHours
import io.github.pickyrelay.ui.kit.richCount
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.ts
import kotlinx.coroutines.launch

/** The sample day: how many alerts came, and how many of them were sent. */
private const val TodayCount = 48
private const val TodaySent = 6

/** While the server is silent, the last two of them wait on the phone. */
private const val TodayWaiting = 2

/** What the sample person has saved on the phone. */
private const val SavedCount = 412
private const val SavedApps = 23

/**
 * Home (10): whether everything is being sent, today at a glance, and the way to every other screen.
 * The same screen shows what needs attention — access turned off (11), a silent server (45), a recipe that
 * asks for more (16) — and the first day, before anything arrived (22, 46) or was turned on (47).
 *
 * @param state which of these the sample shows
 * @param recipes how many recipes the sample person uses
 */
@Composable
fun HomeScreen(state: HomeState = HomeState.Normal, recipes: Int = 1) {
    val live = LocalWorld.current.live
    if (live != null) {
        // The real home finds out by itself what there is to say.
        HomeLive(live)
        return
    }
    val nav = LocalNav.current
    val locale = currentLocale
    val readsTexts = Edition.readsTexts
    var paused by rememberSaveable { mutableStateOf(false) }

    val accessOff = state == HomeState.PermissionOff || state == HomeState.NeverTurnedOn
    val firstDay = state == HomeState.Empty || state == HomeState.NeverTurnedOn
    val attention = accessOff || state == HomeState.ServerSilent
    val toNormal = { nav.restart(Route.Home()) }
    val toPermission = { nav.go(Route.Permission) }

    val header: @Composable () -> Unit = {
        when (state) {
            HomeState.PermissionOff -> HomeHeader(
                title = t(R.string.home_no_apps),
                sub = t(
                    // Without texts there is nothing left that is still being sent.
                    if (readsTexts) R.string.home_no_apps_why else R.string.home_no_both_why,
                    "time" to SampleTime.clock(9, 12, locale),
                ),
                action = t(R.string.home_fix),
                // Will open the phone's settings for notification access.
                onAction = toNormal,
                attention = true,
            )
            HomeState.NeverTurnedOn -> HomeHeader(
                title = t(R.string.home_no_apps),
                sub = t(R.string.home_never_on),
                action = t(R.string.common_turn_on),
                onAction = toPermission,
                attention = true,
            )
            HomeState.ServerSilent -> HomeHeader(
                title = t(R.string.fail_silent),
                sub = count(R.plurals.home_waiting, TodayWaiting, "time" to SampleTime.clock(11, 15, locale)),
                action = t(R.string.log_retry_now),
                onAction = toNormal,
                attention = true,
            )
            else -> HomeHeader(
                title = t(
                    when {
                        paused -> R.string.home_paused
                        firstDay -> R.string.home_first
                        else -> R.string.home_ok
                    },
                ),
                sub = when {
                    paused -> t(R.string.home_paused_sub)
                    firstDay -> t(if (readsTexts) R.string.home_first_sub else R.string.home_first_sub_apps)
                    else -> t(R.string.home_last, "when" to SampleTime.minutesAgo(3, locale))
                },
                action = t(if (paused) R.string.home_resume else R.string.home_pause),
                onAction = { paused = !paused },
                attention = false,
            )
        }
    }

    PickScaffold(
        topColor = if (attention) Pick.colors.orange else Pick.colors.bg,
        topBar = header,
        bodyPadding = PaddingValues(start = 24.dp, top = 20.dp, end = 24.dp, bottom = 24.dp),
        bodyGap = 22.dp,
    ) {
        // The card counts what the changed-recipe screen will ask about, so the two always agree.
        if (state == HomeState.RecipeAsks && recipeUpdateAsks > 0) {
            HomeCard(
                tone = BoxTone.Blue,
                title = count(R.plurals.home_update, recipeUpdateAsks),
                sub = t(R.string.home_update_sub),
                subColor = Pick.colors.blueSub,
                onClick = { nav.go(Route.RecipeUpdate) },
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val waiting = if (state == HomeState.ServerSilent) TodayWaiting else 0
            val sent = TodaySent - waiting
            val kept = TodayCount - TodaySent
            when {
                state == HomeState.NeverTurnedOn -> {
                    Txt(t(R.string.home_off_today), style = TodayStyle)
                    HomeChart(bars = emptyList(), label = t(R.string.home_off_chart))
                }
                firstDay -> {
                    Txt(t(R.string.home_first_today), style = TodayStyle)
                    HomeChart(bars = emptyList(), label = t(R.string.home_first_chart))
                }
                else -> {
                    Txt(todayText(TodayCount, sent), style = TodayStyle)
                    HomeChart(
                        bars = sampleBars(waiting > 0),
                        label = if (waiting > 0) {
                            t(R.string.home_chart_waiting, "n" to TodayCount, "sent" to sent, "waiting" to waiting, "kept" to kept)
                        } else {
                            t(R.string.home_chart, "n" to TodayCount, "sent" to sent, "kept" to kept)
                        },
                    )
                }
            }
            HomeAxis(start = SampleTime.hour(0, locale), noon = SampleTime.hour(12, locale), end = t(R.string.home_now))
        }

        if (state == HomeState.Empty) {
            val how = t(R.string.home_try_how)
            HomeCard(
                tone = BoxTone.Grey,
                title = t(R.string.home_try),
                // Someone who reads app notifications only is also told where to look when nothing arrives.
                sub = if (readsTexts) how else how + " " + t(R.string.home_try_apps),
                subColor = Pick.colors.sub,
                onClick = null,
            )
        }

        val recipeName = rememberSampleRecipes().find("KR", "Bank transactions").name(locale)
        val rows = buildList {
            if (readsTexts) {
                add(HomeRow(t(R.string.common_texts), count(R.plurals.common_senders, if (firstDay) 2 else 3)) { nav.go(Route.Numbers()) })
            }
            add(
                if (accessOff) {
                    HomeRow(t(R.string.common_notifications), t(R.string.home_source_off), problem = true) {
                        if (state == HomeState.NeverTurnedOn) toPermission() else toNormal()
                    }
                } else {
                    HomeRow(t(R.string.common_notifications), count(R.plurals.common_apps, if (readsTexts) 2 else 3)) { nav.go(Route.Keep()) }
                },
            )
            add(
                HomeRow(
                    label = t(R.string.common_recipe),
                    value = if (recipes > 1) t(R.string.home_recipes, "name" to recipeName, "n" to recipes - 1) else recipeName,
                ) { nav.go(Route.MyRecipes()) },
            )
            add(
                if (state == HomeState.ServerSilent) {
                    HomeRow(t(R.string.common_destination), t(R.string.home_dest_silent, "host" to Samples.DESTINATION_HOST), problem = true) {
                        nav.go(Route.Destination(edit = true))
                    }
                } else {
                    HomeRow(t(R.string.common_destination), Samples.DESTINATION_HOST) { nav.go(Route.Destination(edit = true)) }
                },
            )
            add(
                HomeRow(
                    label = t(R.string.common_history),
                    value = when {
                        firstDay -> count(R.plurals.home_tests, 1)
                        state == HomeState.ServerSilent -> t(R.string.home_waiting_count, "n" to TodayWaiting)
                        else -> t(R.string.home_failed, "n" to 1)
                    },
                ) { nav.go(Route.Log) },
            )
        }
        HomeRows(rows)

        when {
            // Nothing can be saved before notification access is on.
            state == HomeState.NeverTurnedOn -> Unit
            firstDay -> HomeCard(
                tone = BoxTone.Yellow,
                title = t(R.string.common_save_first),
                sub = t(R.string.home_save_start),
                titleColor = Pick.colors.onYellow,
                subColor = Pick.colors.yellowSub,
                onClick = { nav.go(Route.Keep(empty = true)) },
            )
            else -> HomeCard(
                tone = BoxTone.Yellow,
                title = count(R.plurals.saved_title, SavedCount),
                sub = count(R.plurals.home_saved_sub, SavedApps),
                titleColor = Pick.colors.onYellow,
                subColor = Pick.colors.yellowSub,
                onClick = { nav.go(Route.Keep()) },
            )
        }
    }
}

private val TodayStyle = ts(17, 500, 1.5)

/** A bar of the chart keeps inside the line: the last alert of the day is drawn just before "now". */
private const val LastBarAt = 99f

/** What home reads from the database: today's alerts, what waits, what is kept, and whether anything ever came. */
private class HomeDay(val marks: List<LogMark>, val waiting: Int, val kept: Int, val keptApps: Int, val any: Boolean)

/**
 * Home in the real app. What it says first, in this order: a reading permission that is off (orange), paused, a
 * server that has taken nothing for ten minutes (orange; a server at home that cannot be reached is only waited
 * for), no server yet, the first alert not yet come, and else that all is well.
 *
 * Paused comes before the silent server, so that "resume" is always there while sending is paused.
 * The "recipe" line names the recipes in use and opens them; without one it says that the person chose by hand.
 * A recipe that would read more after a newer list asks with a card here, and nowhere else (design §16).
 */
@Composable
private fun HomeLive(live: Live) {
    val nav = LocalNav.current
    val world = LocalWorld.current
    val context = LocalContext.current
    val locale = currentLocale
    val twentyFour = rememberTwentyFourHours()
    val settings = live.settingsNow()
    val status = live.statusNow()
    val book = live.bookNow()
    val allowed = rememberAllowed(live)
    val askTexts = rememberPermissionGrantAction(Texts.textPermissions)
    val now by rememberNow()
    val dayStart = Times.startOfDay(now)
    val day = live.fromDb(dayStart) { db ->
        HomeDay(db.logSince(dayStart), db.waiting().first, db.keptCount(), db.keptAppCount(), db.hasLog())
    }
    // "Start saving" was pressed and is being stored.
    var starting by remember { mutableStateOf(false) }
    // Home was reached: the app opens here from now on.
    LaunchedEffect(Unit) { world.markStarted() }
    // The moment before the real app has read what there is: nothing can be said yet.
    if (settings == null || status == null || day == null) {
        PickScaffold {}
        return
    }
    if (day.any) LaunchedEffect(Unit) { world.markArrived() }
    val arrived = world.arrived || day.any

    val needs = Needs.of(settings)
    val missTexts = needs.missingTexts(allowed)
    val missApps = needs.missingApps(allowed)
    val textsOk = needs.texts && allowed.texts
    val appsOk = needs.apps && allowed.apps
    // "Not turned on yet" only while none of what is off was ever on; else it was turned off.
    val neverOn = (!missTexts || !allowed.seen.textsEverOn) && (!missApps || !allowed.seen.appsEverOn)
    val accessOff = missTexts || missApps
    val destination = settings.destination
    val host = destination?.let { Hosts.hostOf(it.url) ?: it.url }
    val last = status.last
    val failingSince = status.failingSince
    // Decided where the quiet notification decides it too, so that the two change together (design §25).
    val trouble = status.trouble(destination?.url, day.waiting, now)
    val stuck = trouble != ServerTrouble.NONE
    // A server at home that cannot be reached from outside: nothing to fix, it is waited for (design §36).
    val away = trouble == ServerTrouble.AWAY
    val orangeServer = stuck && !away && !accessOff && !settings.paused
    val toPermission = { nav.go(Route.Permission) }
    val turnBackOn: () -> Unit = {
        // The first one that is off, as on the permission screen: Android's question for texts, the phone's list
        // for app notifications. Texts that were never on are first told about there (design §41), even when app
        // notifications were on before.
        when {
            missTexts && !allowed.seen.textsEverOn -> toPermission()
            missTexts -> askTexts()
            else -> Permissions.open(context, Permissions.notificationAccessIntent())
        }
    }
    val clockOf: @Composable (Long) -> String = { at ->
        val clock = Times.clock(at, locale, twentyFour)
        if (at >= dayStart) clock else Times.day(at, now, locale) + " " + clock
    }

    val header: @Composable () -> Unit = {
        when {
            accessOff -> HomeHeader(
                title = t(
                    when {
                        missTexts && missApps -> R.string.home_no_both
                        missApps -> R.string.home_no_apps
                        else -> R.string.home_no_texts
                    },
                ),
                sub = if (neverOn) {
                    t(
                        when {
                            textsOk -> R.string.home_never_on_texts_ok
                            appsOk -> R.string.home_never_on_apps_ok
                            else -> R.string.home_never_on
                        },
                    )
                } else {
                    val offAt = listOfNotNull(
                        allowed.seen.textsOffAt.takeIf { missTexts },
                        allowed.seen.appsOffAt.takeIf { missApps },
                    ).minOrNull() ?: now
                    t(
                        when {
                            // What is still read goes on being sent; without it, nothing is.
                            textsOk -> R.string.home_no_apps_why
                            appsOk -> R.string.home_no_texts_why
                            else -> R.string.home_no_both_why
                        },
                        "time" to clockOf(offAt),
                    )
                },
                // Never turned on: the permission screen first, which says what is asked and why (design §41).
                action = t(if (neverOn) R.string.common_turn_on else R.string.home_fix),
                onAction = if (neverOn) toPermission else turnBackOn,
                attention = true,
            )
            settings.paused -> HomeHeader(
                title = t(R.string.home_paused),
                sub = t(R.string.home_paused_sub),
                action = t(R.string.home_resume),
                onAction = { live.pause(false) },
                attention = false,
            )
            orangeServer && last != null && failingSince != null -> HomeHeader(
                title = failTitle(last.fail, last.code),
                sub = count(R.plurals.home_waiting, day.waiting, "time" to clockOf(failingSince)),
                // Trying again does not help an address nothing is sent to: it has to be changed.
                action = t(if (last.fail == Fail.PLAIN) R.string.saved_days_change else R.string.log_retry_now),
                onAction = { if (last.fail == Fail.PLAIN) nav.go(Route.Destination(edit = true)) else live.sendAgainNow() },
                attention = true,
            )
            // Nothing is read at all: nothing was chosen yet, or everything was turned off. No alert will come, so
            // home does not say that it waits for one.
            !needs.texts && !needs.apps -> HomeHeader(
                title = t(R.string.one_nothing),
                sub = t(R.string.pick_sub),
                action = t(R.string.common_custom),
                onAction = { nav.go(Route.Pick) },
                attention = false,
            )
            destination == null -> HomeHeader(
                title = t(withoutServerText(settings)),
                sub = t(R.string.home_no_dest_sub),
                action = t(R.string.home_no_dest_add),
                onAction = { nav.go(Route.Destination(edit = true)) },
                attention = false,
            )
            else -> HomeHeader(
                title = t(
                    when {
                        away -> R.string.home_away
                        // Until the server took something, and until something came: the first one is waited for.
                        !arrived || status.lastOkAt == null -> R.string.home_first
                        else -> R.string.home_ok
                    },
                ),
                sub = when {
                    away -> count(R.plurals.home_away_sub, day.waiting)
                    status.lastOkAt == null -> t(R.string.ready_untested)
                    !arrived -> t(if (needs.texts) R.string.home_first_sub else R.string.home_first_sub_apps)
                    else -> t(R.string.home_last, "when" to Times.passed(status.lastOkAt, now, locale))
                },
                action = t(R.string.home_pause),
                onAction = { live.pause(true) },
                attention = false,
            )
        }
    }

    // The recipes in use that the list still has, and what they would newly read (asked, never read by itself).
    val inUse = if (book == null) emptyList() else settings.recipes.mapNotNull { book[it.id] }
    val asks = if (book == null) 0 else RecipeChoices.pending(settings, book, Edition.readsTexts).sumOf { it.sources.size }

    PickScaffold(
        topColor = if (accessOff || orangeServer) Pick.colors.orange else Pick.colors.bg,
        topBar = header,
        bodyPadding = PaddingValues(start = 24.dp, top = 20.dp, end = 24.dp, bottom = 24.dp),
        bodyGap = 22.dp,
    ) {
        if (asks > 0) {
            HomeCard(
                tone = BoxTone.Blue,
                title = count(R.plurals.home_update, asks),
                sub = t(R.string.home_update_sub),
                subColor = Pick.colors.blueSub,
                onClick = { nav.go(Route.RecipeUpdate) },
            )
        }
        val n = day.marks.size
        val sent = day.marks.count { it.result == LogResult.SENT }
        val waitingToday = day.marks.count { it.result == LogResult.WAITING }
        val kept = n - sent - waitingToday
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            when {
                // Nothing is read yet at all: the day fills once it is turned on.
                n == 0 && accessOff && neverOn && !textsOk && !appsOk -> {
                    Txt(t(R.string.home_off_today), style = TodayStyle)
                    HomeChart(bars = emptyList(), label = t(R.string.home_off_chart))
                }
                n == 0 -> {
                    Txt(t(R.string.home_first_today), style = TodayStyle)
                    HomeChart(bars = emptyList(), label = t(R.string.home_first_chart))
                }
                else -> {
                    Txt(
                        when (sent) {
                            0 -> richCount(R.plurals.home_today_none, n)
                            // Blue: all of it left the phone.
                            n -> richCount(R.plurals.home_today_all, n, strong = SpanStyle(fontWeight = FontWeight.Bold, color = Pick.colors.blue))
                            else -> todayText(n, sent)
                        },
                        style = TodayStyle,
                    )
                    // The day so far, from its start to now.
                    val span = (now - dayStart).coerceAtLeast(60_000L).toFloat()
                    HomeChart(
                        bars = day.marks.map { mark ->
                            HomeBar(
                                at = ((mark.at - dayStart) / span * 100f).coerceIn(0f, LastBarAt),
                                kind = when (mark.result) {
                                    LogResult.SENT -> HomeBar.Kind.Sent
                                    LogResult.WAITING -> HomeBar.Kind.Waiting
                                    LogResult.NOT_SENT -> HomeBar.Kind.Kept
                                },
                            )
                        },
                        label = if (waitingToday > 0) {
                            t(R.string.home_chart_waiting, "n" to n, "sent" to sent, "waiting" to waitingToday, "kept" to kept)
                        } else {
                            t(R.string.home_chart, "n" to n, "sent" to sent, "kept" to kept)
                        },
                    )
                }
            }
            val noon = dayStart + 12 * 60 * 60_000L
            HomeAxis(
                start = Times.hour(dayStart, locale, twentyFour),
                noon = Times.hour(noon, locale, twentyFour),
                end = t(R.string.home_now),
                noonAt = if (now > noon) (noon - dayStart).toFloat() / (now - dayStart) else null,
            )
        }

        val off = t(R.string.common_off)
        val all = t(R.string.common_all)
        val rows = buildList {
            if (Edition.readsTexts) {
                add(
                    if (missTexts) {
                        HomeRow(t(R.string.common_texts), t(R.string.home_source_off), problem = true) {
                            if (allowed.seen.textsEverOn) askTexts() else toPermission()
                        }
                    } else {
                        HomeRow(
                            label = t(R.string.common_texts),
                            value = when (settings.texts.mode) {
                                Mode.OFF -> off
                                Mode.PICKED -> count(R.plurals.common_senders, Chooser.chosenSenders(settings).size)
                                Mode.ALL -> all
                            },
                        ) { nav.go(Route.Numbers()) }
                    },
                )
            }
            add(
                if (missApps) {
                    HomeRow(t(R.string.common_notifications), t(R.string.home_source_off), problem = true) {
                        if (allowed.seen.appsEverOn) Permissions.open(context, Permissions.notificationAccessIntent()) else toPermission()
                    }
                } else {
                    HomeRow(
                        label = t(R.string.common_notifications),
                        value = when (settings.apps.mode) {
                            Mode.OFF -> off
                            Mode.PICKED -> count(R.plurals.common_apps, Chooser.chosenApps(settings).size)
                            Mode.ALL -> all
                        },
                    ) { nav.go(Route.Keep()) }
                },
            )
            // No recipes yet: what is read was chosen by hand, and is changed there.
            add(
                HomeRow(
                    label = t(R.string.common_recipe),
                    value = when (inUse.size) {
                        0 -> t(R.string.common_custom)
                        1 -> localized(inUse[0].recipe.name, locale) ?: inUse[0].id
                        else -> t(R.string.home_recipes, "name" to (localized(inUse[0].recipe.name, locale) ?: inUse[0].id), "n" to inUse.size - 1)
                    },
                ) { nav.go(Route.MyRecipes()) },
            )
            add(
                HomeRow(
                    label = t(R.string.common_destination),
                    value = when {
                        host == null -> t(R.string.home_no_dest_add)
                        orangeServer && last != null -> t(
                            when (last.fail) {
                                Fail.SILENT, Fail.CLOSED -> R.string.home_dest_silent
                                Fail.REFUSED -> R.string.home_dest_refused
                                else -> R.string.home_dest_problem
                            },
                            "host" to host,
                        )
                        else -> host
                    },
                    problem = orangeServer,
                ) { nav.go(Route.Destination(edit = true)) },
            )
            add(
                HomeRow(
                    label = t(R.string.common_history),
                    value = when {
                        orangeServer || away -> t(R.string.home_waiting_count, "n" to day.waiting)
                        // Tried and not taken yet: they go again by themselves.
                        failingSince != null && day.waiting > 0 -> t(R.string.home_failed, "n" to day.waiting)
                        sent == 0 && !arrived && world.tests > 0 -> count(R.plurals.home_tests, world.tests)
                        else -> t(R.string.home_sent_today, "n" to sent)
                    },
                ) { nav.go(Route.Log) },
            )
        }
        HomeRows(rows)

        when {
            day.kept > 0 || settings.keep.on -> HomeCard(
                tone = BoxTone.Yellow,
                title = count(R.plurals.saved_title, day.kept),
                sub = count(R.plurals.home_saved_sub, day.keptApps),
                titleColor = Pick.colors.onYellow,
                subColor = Pick.colors.yellowSub,
                onClick = { nav.go(Route.Keep()) },
            )
            // Nothing can be saved before notification access is on.
            !allowed.apps && !allowed.seen.appsEverOn && needs.apps -> Unit
            else -> HomeCard(
                tone = BoxTone.Yellow,
                title = t(R.string.common_save_first),
                sub = t(R.string.home_save_start),
                titleColor = Pick.colors.onYellow,
                subColor = Pick.colors.yellowSub,
                onClick = {
                    // "Tap to start saving." The list opens once saving is on, so it never shows "not saving" first.
                    if (!starting) {
                        starting = true
                        live.scope.launch {
                            live.change { it.copy(keep = it.keep.copy(on = true)) }.join()
                            starting = false
                            nav.go(Route.Keep())
                        }
                    }
                },
            )
        }
    }
}

/**
 * What home says first while there is no server. App notifications are saved on the phone then, unless the person turned
 * saving off: then nothing is saved either, and nothing may say that it is. The quiet notification says the same
 * (alive/QuietLine).
 */
@StringRes
internal fun withoutServerText(settings: Settings): Int = if (settings.keep.on) R.string.home_no_dest else R.string.one_nothing

/** "Only 6 of today's 48 alerts left this phone": both numbers bold, the one that left the phone in blue. */
@Composable
private fun todayText(n: Int, sent: Int): AnnotatedString {
    val template = t(R.string.home_today)
    val locale = currentLocale
    val bold = SpanStyle(fontWeight = FontWeight.Bold)
    val blue = bold.copy(color = Pick.colors.blue)
    return buildAnnotatedString {
        template.split("**").forEachIndexed { index, part ->
            val text = fill(part, locale, "n" to n, "sent" to sent)
            if (index % 2 == 1) withStyle(if ("{sent}" in part) blue else bold) { append(text) } else append(text)
        }
    }
}
