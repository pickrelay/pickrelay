package io.github.pickrelay.ui.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.pickrelay.R
import io.github.pickrelay.app.LocalNav
import io.github.pickrelay.app.Route
import io.github.pickrelay.ui.kit.NavRow
import io.github.pickrelay.ui.kit.count
import io.github.pickrelay.ui.kit.t
import io.github.pickrelay.ui.theme.Pick
import io.github.pickrelay.ui.theme.ts

/** The sample app, how many of its notifications are saved, and one notification of each title. */
private const val AppDetailName = "카카오톡"
private const val AppDetailSaved = 186

private val AppDetailGroups = listOf(
    DetailChoiceGroup("CJ대한통운", 8, "고객님의 상품이 오늘 14~16시에 도착할 예정입니다."),
    DetailChoiceGroup("김민지", 74, "내일 몇 시에 볼까?"),
    DetailChoiceGroup("우리 가족", 61, "저녁 먹고 들어갈게"),
    DetailChoiceGroup("토요 등산 모임", 43, "이번 주는 쉬어 갑니다"),
)

private val AppDetailWords = DetailChoiceWords(
    all = R.string.one_app_all,
    allWarn = R.string.one_app_all_warn,
    some = R.string.one_app_some,
    someNote = null,
    past = R.plurals.one_app_past,
    fromNow = R.string.one_app_from_now,
    pastAdded = R.plurals.one_app_past_added,
)

/**
 * Screen 9 — one app's saved notifications, by title. The person sends all of them or only the titles they
 * switch on, sees one notification of each title, and decides whether the saved ones are sent too.
 * From here the shape of a notification can be contributed.
 */
@Composable
fun AppDetailScreen() {
    val nav = LocalNav.current
    // Only the delivery company's notifications start switched on.
    val state = rememberDetailChoiceState(picked = listOf(true, false, false, false))
    DetailChoiceScreen(
        title = AppDetailName,
        sub = count(R.plurals.one_app_sub, AppDetailSaved),
        words = AppDetailWords,
        groups = AppDetailGroups,
        total = AppDetailSaved,
        state = state,
        onBack = { nav.back() },
        // Back to where this screen was opened from: the saved notifications, or a recipe being set up.
        onDone = { if (!nav.back()) nav.go(Route.Keep()) },
        bodyBottom = 16.dp,
        footer = {
            NavRow(
                label = t(R.string.one_app_contribute),
                onClick = { nav.go(Route.Donate) },
                modifier = Modifier.padding(top = 8.dp),
                minHeight = 52.dp,
                labelStyle = ts(16, 600),
                labelColor = Pick.colors.ink,
                divider = false,
            )
        },
    )
}
