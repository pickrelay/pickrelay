package io.github.pickrelay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.pickrelay.R
import io.github.pickrelay.app.Edition
import io.github.pickrelay.app.HomeState
import io.github.pickrelay.app.LocalNav
import io.github.pickrelay.app.Route
import io.github.pickrelay.fake.SampleTime
import io.github.pickrelay.fake.Samples
import io.github.pickrelay.fake.rememberSampleRecipes
import io.github.pickrelay.ui.kit.BoxTone
import io.github.pickrelay.ui.kit.PickScaffold
import io.github.pickrelay.ui.kit.Txt
import io.github.pickrelay.ui.kit.count
import io.github.pickrelay.ui.kit.currentLocale
import io.github.pickrelay.ui.kit.fill
import io.github.pickrelay.ui.kit.t
import io.github.pickrelay.ui.theme.Pick
import io.github.pickrelay.ui.theme.ts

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
