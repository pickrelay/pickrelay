package io.github.pickrelay.ui.screens

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import io.github.pickrelay.R
import io.github.pickrelay.app.LocalNav
import io.github.pickrelay.app.Route
import io.github.pickrelay.ui.kit.Txt
import io.github.pickrelay.ui.kit.count
import io.github.pickrelay.ui.kit.t
import io.github.pickrelay.ui.theme.Pick
import io.github.pickrelay.ui.theme.Type

/** The sample sender and one text of each kind, written the way the bank writes them. */
private const val NumberDetailName = "농협은행"
private const val NumberDetailNumber = "1588-2100"
private const val NumberDetailTexts = 12
private const val NumberDetailMoneyIn = "농협 입금73,000원 12/18 09:12 352-****-4054-93 홍길동 잔액123,189원"
private const val NumberDetailMoneyOut = "농협 출금12,000원 12/19 14:22 352-****-4054-93 김밥집 잔액111,189원"
private const val NumberDetailCode = "농협 인증번호 000000 3분 안에 입력해 주세요"
private const val NumberDetailOther = "(광고) 12월 적금 행사 안내"

/** The place of the one-time codes among the kinds. */
private const val NumberDetailCodesIndex = 2

/** From Android 17 (API 37) on, the phone hands one-time codes to apps up to three hours late. */
private val NumberDetailCodesLate = Build.VERSION.SDK_INT >= 37

private val NumberDetailWords = DetailChoiceWords(
    all = R.string.one_sender_all,
    allWarn = R.string.one_sender_all_warn,
    some = R.string.one_sender_some,
    someNote = R.string.one_sender_recipe,
    past = R.plurals.one_sender_past,
    fromNow = R.string.one_sender_from_now,
    pastAdded = R.plurals.one_sender_past_added,
)

/**
 * Screen 14 — one sender's texts. The person sends all of them or only some kinds (money in, money out,
 * one-time codes, the rest), sees one text of each kind, and decides whether the texts that already came
 * are sent too. One-time codes are chosen like any other kind: the app does not hold them back.
 *
 * The Play edition has no such screen: it never reads texts.
 */
@Composable
fun NumberDetailScreen() {
    val nav = LocalNav.current
    val groups = listOf(
        DetailChoiceGroup(t(R.string.money_in), 5, NumberDetailMoneyIn),
        DetailChoiceGroup(t(R.string.money_out), 4, NumberDetailMoneyOut),
        DetailChoiceGroup(t(R.string.common_codes), 1, NumberDetailCode),
        DetailChoiceGroup(t(R.string.one_sender_other), 2, NumberDetailOther),
    )
    // What the recipe chose starts switched on: money in and money out.
    val state = rememberDetailChoiceState(picked = listOf(true, true, false, false))
    DetailChoiceScreen(
        title = NumberDetailName,
        sub = count(R.plurals.one_sender_sub, NumberDetailTexts, "number" to NumberDetailNumber),
        words = NumberDetailWords,
        groups = groups,
        total = NumberDetailTexts,
        state = state,
        onBack = { nav.back() },
        // Back to the list of senders this screen was opened from.
        onDone = { if (!nav.back()) nav.go(Route.Numbers()) },
        bodyBottom = 12.dp,
        groupNote = { index ->
            // Nothing the app can change, so it only says why a code may arrive late.
            if (index == NumberDetailCodesIndex && NumberDetailCodesLate && state.isOn(index)) {
                Txt(t(R.string.one_sender_code_late), style = Type.note, color = Pick.colors.sub)
            }
        },
    )
}
