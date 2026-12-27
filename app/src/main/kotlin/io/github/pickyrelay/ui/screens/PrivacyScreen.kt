package io.github.pickyrelay.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.LocalWorld
import io.github.pickyrelay.fake.SampleTime
import io.github.pickyrelay.permission.Permissions
import io.github.pickyrelay.ui.kit.BoxTone
import io.github.pickyrelay.ui.kit.ExternalLinkIcon
import io.github.pickyrelay.ui.kit.OutlineButton
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.ToneBox
import io.github.pickyrelay.ui.kit.TopBar
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.currentLocale
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts
import okhttp3.HttpUrl
import java.time.LocalDate
import java.util.Locale

/** Where to ask about privacy on the samples of the design. The real app shows the address its build names. */
private const val PolicySampleMail = "help@example.com"

private val PolicyHeadingStyle = ts(18, 700, 1.4)
private val PolicyItemTitleStyle = ts(16, 600, 1.45)
private val PolicyItemTextStyle = ts(15, 400, 1.5)
private val PolicyTextStyle = ts(15, 400, 1.55)

/**
 * Screen 51 — the privacy policy, opened from screen 50. The whole text is inside the app, so it can be read
 * without internet. The colours keep their promise: what leaves the phone is in the blue box, what stays on
 * this phone in the yellow one.
 */
@Composable
fun PrivacyScreen() {
    val live = LocalWorld.current.live
    if (live == null) {
        // The sample of the design: its example address, and a button that only acts.
        PrivacyPage(mail = PolicySampleMail, onWeb = {})
        return
    }
    // The real screen. Where to ask and where the policy is on the web come from the build (the brand's brand.json),
    // as the rows of screen 50 do: what the build does not name is not shown.
    val context = LocalContext.current
    val links = remember(live) { live.relay.aboutLinks }
    fun open(url: HttpUrl) {
        Permissions.open(context, Intent(Intent.ACTION_VIEW, Uri.parse(url.toString())), fallback = null)
    }
    // The page of this edition in the language the app is shown in, where the brand names one.
    PrivacyPage(mail = links.email, onWeb = links.privacyUrl(currentLocale)?.let { url -> { open(url) } })
}

/**
 * The day the policy last changed, written the way [locale] writes a day with its year. [day] is how the table of
 * screen texts names it (`policy_day`: 2026-12-25). The page of the policy on the web reads the same line, so the
 * screen and the page cannot name two days.
 */
internal fun policyDate(day: String, locale: Locale): String {
    val date = runCatching { LocalDate.parse(day) }.getOrNull() ?: return day
    return SampleTime.fullDate(date.year, date.monthValue, date.dayOfMonth, locale)
}

/**
 * The screen as it is drawn, for the samples of the design and for the real app.
 *
 * @param mail where to ask about privacy; null leaves that part out, since it would have nowhere to send the person
 * @param onWeb opens this policy on the web, in the browser; null leaves the button out
 */
@Composable
private fun PrivacyPage(mail: String?, onWeb: (() -> Unit)?) {
    val nav = LocalNav.current
    val locale = currentLocale
    PickScaffold(
        topBar = { TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) },
        bodyPadding = PaddingValues(start = 24.dp, top = 8.dp, end = 24.dp, bottom = 32.dp),
        bodyGap = 24.dp,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(t(R.string.about_privacy), style = Type.title, modifier = Modifier.semantics { heading() })
            Txt(
                t(R.string.policy_date, "date" to policyDate(t(R.string.policy_day), locale)),
                style = Type.titleSub,
                color = Pick.colors.sub,
            )
        }
        Txt(t(R.string.policy_lead), style = ts(17, 600, 1.5))

        ToneBox(BoxTone.Blue, corner = 18.dp, padding = PaddingValues(18.dp), gap = 14.dp) {
            val sub = Pick.colors.blueSub
            PolicyHeading(t(R.string.policy_out))
            PolicyItem(t(R.string.policy_out_chosen), t(R.string.policy_out_chosen_why), textColor = sub)
            PolicyItem(t(R.string.policy_out_give), t(R.string.policy_out_give_why), textColor = sub)
            PolicyItem(t(R.string.policy_out_bug), t(R.string.policy_out_bug_why), textColor = sub)
            PolicyItem(t(R.string.policy_out_ip), t(R.string.policy_out_ip_why), textColor = sub)
        }

        ToneBox(BoxTone.Yellow, corner = 18.dp, padding = PaddingValues(18.dp), gap = 14.dp) {
            val ink = Pick.colors.onYellow
            val sub = Pick.colors.yellowSub
            PolicyHeading(t(R.string.policy_here), color = ink)
            PolicyItem(t(R.string.policy_here_saved), t(R.string.policy_here_saved_why), titleColor = ink, textColor = sub)
            PolicyItem(t(R.string.policy_here_waiting), t(R.string.policy_here_waiting_why), titleColor = ink, textColor = sub)
            PolicyItem(t(R.string.policy_here_rest), t(R.string.policy_here_rest_why), titleColor = ink, textColor = sub)
            Txt(t(R.string.policy_here_safe), style = PolicyItemTextStyle, color = sub)
            // The one thing that is not encrypted comes after the sentence it is the exception to.
            PolicyItem(t(R.string.policy_here_file), t(R.string.policy_here_file_why), titleColor = ink, textColor = sub)
        }

        // The sentence about "All" belongs to what is read: it follows closer than a new part would.
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            PolicySection(t(R.string.policy_reads), gap = 10.dp) {
                // The Play edition never reads texts, so it has no line about them.
                if (Edition.readsTexts) {
                    PolicyItem(
                        t(R.string.common_texts),
                        t(R.string.perm_texts_why) + " " + t(R.string.policy_reads_picking),
                    )
                }
                PolicyItem(
                    t(R.string.common_notifications),
                    t(R.string.perm_apps_why) + " " + t(R.string.policy_reads_saving),
                )
                PolicyItem(t(R.string.policy_reads_sim), t(R.string.policy_reads_sim_why))
            }
            Txt(t(R.string.policy_reads_all), style = PolicyTextStyle)
        }

        PolicySection(t(R.string.policy_else), gap = 8.dp) {
            Txt(t(R.string.policy_else_none), style = PolicyTextStyle)
        }

        PolicySection(t(R.string.policy_delete), gap = 10.dp) {
            PolicyItem(t(R.string.policy_delete_phone), t(R.string.policy_delete_phone_why))
            PolicyItem(t(R.string.policy_delete_server), t(R.string.policy_delete_server_why))
            PolicyItem(t(R.string.policy_delete_give), t(R.string.policy_delete_give_why))
        }

        if (mail != null) {
            PolicySection(t(R.string.policy_ask), gap = 8.dp) {
                Txt(t(R.string.policy_ask_why), style = PolicyTextStyle)
                Txt(mail, style = ts(16, 600, 1.5))
            }
        }

        PolicySection(t(R.string.policy_change), gap = 8.dp) {
            Txt(t(R.string.policy_change_why), style = PolicyTextStyle)
            if (onWeb != null) {
                OutlineButton(
                    text = t(R.string.policy_web),
                    onClick = onWeb,
                    modifier = Modifier.padding(top = 4.dp),
                    minHeight = 48.dp,
                    // 10 between the words and the arrow: the button itself gives 6.
                    trailing = { ExternalLinkIcon(modifier = Modifier.padding(start = 4.dp)) },
                )
            }
        }
    }
}

/** A part of the policy that has no box: its question as a heading, and what answers it. */
@Composable
private fun PolicySection(title: String, gap: Dp, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        PolicyHeading(title)
        content()
    }
}

@Composable
private fun PolicyHeading(text: String, color: Color = Pick.colors.ink) {
    Txt(text, style = PolicyHeadingStyle, color = color, modifier = Modifier.semantics { heading() })
}

/** One thing the policy names, and the sentence that says what happens to it. */
@Composable
private fun PolicyItem(title: String, text: String, titleColor: Color = Pick.colors.ink, textColor: Color = Pick.colors.ink) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Txt(title, style = PolicyItemTitleStyle, color = titleColor)
        Txt(text, style = PolicyItemTextStyle, color = textColor)
    }
}
