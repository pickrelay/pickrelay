package io.github.pickrelay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.pickrelay.R
import io.github.pickrelay.app.Edition
import io.github.pickrelay.app.LocalNav
import io.github.pickrelay.app.Route
import io.github.pickrelay.fake.SampleTime
import io.github.pickrelay.fake.Samples
import io.github.pickrelay.fake.rememberSampleRecipes
import io.github.pickrelay.ui.kit.BoxTone
import io.github.pickrelay.ui.kit.LabelValue
import io.github.pickrelay.ui.kit.PickScaffold
import io.github.pickrelay.ui.kit.PrimaryButton
import io.github.pickrelay.ui.kit.TextButton
import io.github.pickrelay.ui.kit.ToneBox
import io.github.pickrelay.ui.kit.TopBar
import io.github.pickrelay.ui.kit.Txt
import io.github.pickrelay.ui.kit.bottomLine
import io.github.pickrelay.ui.kit.count
import io.github.pickrelay.ui.kit.currentLocale
import io.github.pickrelay.ui.kit.mustStack
import io.github.pickrelay.ui.kit.t
import io.github.pickrelay.ui.theme.Pick
import io.github.pickrelay.ui.theme.Type
import io.github.pickrelay.ui.theme.ts

// Sample data: what the chosen file holds, and the day it was made.
private const val ImportSenders = 3
private const val ImportApps = 2
private const val ImportDonations = 3
private const val ImportMonth = 12
private const val ImportDay = 19

private val ImportLabelStyle = ts(15)
private val ImportValueStyle = ts(16, 600)

/**
 * Screen 21 — import settings, after the person chose a settings file. The address the file sends to is the
 * largest thing on the screen, because a file from a stranger would send this phone's alerts to that stranger.
 * The person reads the address and says that they know it.
 */
@Composable
fun ImportScreen() {
    val nav = LocalNav.current
    val locale = currentLocale
    val recipe = rememberSampleRecipes().find("KR", "Bank transactions").name(locale)
    val host = Samples.DESTINATION_URL.substringAfter("://").substringBefore('/')
    // Opened from the settings, the phone is already set up: the file replaces what is there.
    val replaces = nav.routes.any { it is Route.Settings }
    val rows = listOfNotNull(
        // The Play edition never reads texts, so senders are not shown and not brought over.
        if (Edition.readsTexts) t(R.string.common_texts) to count(R.plurals.common_senders, ImportSenders) else null,
        t(R.string.common_notifications) to count(R.plurals.common_apps, ImportApps),
        t(R.string.common_recipe) to recipe,
        t(R.string.common_secret_key) to t(R.string.key_state, "key" to Samples.SECRET_KEY.takeLast(4)),
        t(R.string.settings_mine) to t(R.string.common_count, "n" to ImportDonations),
    )

    PickScaffold(
        topBar = { TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) },
        bottomBar = {
            PrimaryButton(text = t(R.string.import_yes), onClick = { nav.go(Route.Permission) })
            // Back to where the person came from: the first screen on a new phone, the settings on a phone in use.
            TextButton(text = t(R.string.import_no), onClick = { if (!nav.back()) nav.restart(Route.Main()) })
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(t(R.string.import_title), style = Type.title, modifier = Modifier.semantics { heading() })
            val made = t(R.string.import_sub, "date" to SampleTime.monthDay(ImportMonth, ImportDay, locale))
            Txt(
                if (replaces) made + " " + t(R.string.import_replace) else made,
                style = Type.titleSub,
                color = Pick.colors.sub,
            )
        }
        ToneBox(
            tone = BoxTone.Blue,
            corner = 18.dp,
            padding = PaddingValues(horizontal = 18.dp, vertical = 20.dp),
            gap = 4.dp,
        ) {
            Txt(t(R.string.import_dest), style = ts(15, 600), color = Pick.colors.blueSub)
            Txt(host, style = ts(32, 700, 1.25, -0.02), color = Pick.colors.blue)
            Txt(Samples.DESTINATION_URL, style = ts(14), color = Pick.colors.blueSub)
        }
        BoxWithConstraints {
            val measurer = rememberTextMeasurer()
            val density = LocalDensity.current
            // The names share one column: as wide as the widest name of the language, at least the design's 84.
            val labelWidth = remember(rows, measurer, density) {
                with(density) {
                    val widest = rows.maxOf { measurer.measure(it.first, ImportLabelStyle, maxLines = 1).size.width }
                    maxOf(84.dp.roundToPx(), widest).toDp()
                }
            }
            val stacked = mustStack(
                pairs = rows,
                firstStyle = ImportLabelStyle,
                secondStyle = ImportValueStyle,
                width = maxWidth,
                firstWidth = labelWidth,
                gap = 12.dp,
            )
            Column {
                rows.forEach { (label, value) ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics(mergeDescendants = true) {}
                            .bottomLine(Pick.colors.line)
                            .defaultMinSize(minHeight = 52.dp)
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        LabelValue(
                            modifier = Modifier.fillMaxWidth(),
                            gap = 12.dp,
                            labelWidth = labelWidth,
                            stacked = stacked,
                            label = { Txt(label, style = ImportLabelStyle, color = Pick.colors.sub) },
                            value = { Txt(value, style = ImportValueStyle) },
                        )
                    }
                }
                // A file made by the edition that reads texts, opened in the Play edition: its senders stay out,
                // and the screen says so under the list. (The design has no picture of this; the place is ours.)
                if (!Edition.readsTexts && ImportSenders > 0) {
                    Txt(
                        count(R.plurals.import_no_texts_play, ImportSenders),
                        style = Type.note,
                        color = Pick.colors.sub,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
        }
        ToneBox(
            tone = BoxTone.Orange,
            corner = 14.dp,
            padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            gap = 2.dp,
        ) {
            Txt(t(R.string.import_warn), style = ts(16, 700), color = Pick.colors.orangeDeep)
            Txt(t(R.string.import_warn_why), style = Type.note, color = Pick.colors.orangeSub)
        }
    }
}
