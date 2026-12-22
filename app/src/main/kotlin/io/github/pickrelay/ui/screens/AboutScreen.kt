package io.github.pickrelay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.pickrelay.BuildConfig
import io.github.pickrelay.R
import io.github.pickrelay.app.Edition
import io.github.pickrelay.app.LocalNav
import io.github.pickrelay.app.Route
import io.github.pickrelay.fake.SampleTime
import io.github.pickrelay.ui.kit.BoxTone
import io.github.pickrelay.ui.kit.BrandIcon
import io.github.pickrelay.ui.kit.DownChevron
import io.github.pickrelay.ui.kit.ExternalLinkIcon
import io.github.pickrelay.ui.kit.ForwardChevron
import io.github.pickrelay.ui.kit.OutlineButton
import io.github.pickrelay.ui.kit.PickScaffold
import io.github.pickrelay.ui.kit.PrimaryButton
import io.github.pickrelay.ui.kit.ToneBox
import io.github.pickrelay.ui.kit.TopBar
import io.github.pickrelay.ui.kit.Txt
import io.github.pickrelay.ui.kit.WordsAndButton
import io.github.pickrelay.ui.kit.bottomLine
import io.github.pickrelay.ui.kit.currentLocale
import io.github.pickrelay.ui.kit.iconGrowth
import io.github.pickrelay.ui.kit.mustStack
import io.github.pickrelay.ui.kit.pressable
import io.github.pickrelay.ui.kit.scaled
import io.github.pickrelay.ui.kit.t
import io.github.pickrelay.ui.kit.wordsNeedOwnLine
import io.github.pickrelay.ui.theme.Pick
import io.github.pickrelay.ui.theme.Type
import io.github.pickrelay.ui.theme.ts
import kotlinx.coroutines.delay

/** The newer version the sample check finds, and the one line about what changed that comes with it. */
private const val AboutNewVersion = "1.1.0"
private const val AboutNewVersionNote = "모은 알림을 앱 이름으로 찾을 수 있어요."

/** Where the code lives and where this copy of the app came from. A name, so it is not translated. */
private const val AboutHost = "GitHub"

/** How many hours ago the sample says the last check was. */
private const val AboutCheckedHours = 3

/** How long the sample check takes. */
private const val AboutCheckMillis = 900L

private val AboutStatusStyle = ts(17, 700, 1.4)
private val AboutRowLabelStyle = ts(16, 600)
private val AboutRowValueStyle = ts(15)
private val AboutLicenseNameStyle = ts(15)
private val AboutLicenseIdStyle = ts(14)

/**
 * Screen 50 — "About PickRelay", opened from the bottom of the settings: the version, whether a newer one
 * exists, the privacy policy (51), the open code, a way to report a problem, and the open-source licences.
 */
@Composable
fun AboutScreen() {
    val nav = LocalNav.current
    var fresh by rememberSaveable { mutableStateOf(false) }
    var busy by rememberSaveable { mutableStateOf(false) }
    var licensesOpen by rememberSaveable { mutableStateOf(false) }

    // The sample check always finds a newer version after a moment.
    LaunchedEffect(busy) {
        if (busy) {
            delay(AboutCheckMillis)
            busy = false
            fresh = true
        }
    }

    PickScaffold(topBar = { TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) }) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            BrandIcon(64.dp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Txt(t(R.string.app_name), style = Type.title, modifier = Modifier.semantics { heading() })
                Txt(
                    t(R.string.settings_version, "version" to BuildConfig.VERSION_NAME),
                    style = Type.titleSub,
                    color = Pick.colors.sub,
                )
            }
        }
        Txt(t(R.string.about_what), style = ts(16, 400, 1.55))

        if (Edition.isPlay) {
            // An app from Google Play is updated by Google Play only: nothing to check, no button.
            ToneBox(BoxTone.Grey) {
                Txt(t(R.string.about_play), style = ts(15, line = 1.5))
            }
        } else {
            AboutUpdateBox(fresh = fresh, busy = busy, onCheck = { if (!busy) busy = true })
        }

        BoxWithConstraints {
            val rowWidth = maxWidth
            val licenseCount = t(R.string.head_count, "n" to LicenseEntries.size)
            // The drawing at the end of a row takes up to 14, and 12 of room before it.
            val stacked = mustStack(
                pairs = listOf(
                    t(R.string.about_code) to AboutHost,
                    t(R.string.about_bug) to AboutHost,
                    t(R.string.about_licenses) to licenseCount,
                ),
                firstStyle = AboutRowLabelStyle,
                secondStyle = AboutRowValueStyle,
                width = rowWidth - 14.dp * iconGrowth - 12.dp,
            ) ||
                // The line under "report a problem" shares its column with the value: it keeps at least
                // twelve of its letters (14) a line, or the values of the list go under the labels.
                wordsNeedOwnLine(
                    buttons = listOf(AboutHost),
                    buttonStyle = AboutRowValueStyle,
                    wordsMin = 14.scaled * 12,
                    width = rowWidth - 14.dp * iconGrowth - 12.dp,
                    buttonPadding = 0.dp,
                )
            Column {
                AboutRow(label = t(R.string.about_privacy), onClick = { nav.go(Route.Privacy) }) { ForwardChevron() }
                // Will open the project's code on GitHub in the browser.
                AboutRow(label = t(R.string.about_code), value = AboutHost, stacked = stacked, onClick = {}) {
                    ExternalLinkIcon()
                }
                // Will open GitHub's page for a new report, with the phone model, the app version and the
                // Android version filled in. Nothing is sent before the person posts it there.
                AboutRow(
                    label = t(R.string.about_bug),
                    sub = t(R.string.about_bug_why),
                    value = AboutHost,
                    stacked = stacked,
                    minHeight = 74.dp,
                    onClick = {},
                ) {
                    ExternalLinkIcon()
                }
                AboutRow(
                    label = t(R.string.about_licenses),
                    value = licenseCount,
                    stacked = stacked,
                    onClick = { licensesOpen = !licensesOpen },
                    modifier = Modifier.semantics {
                        if (licensesOpen) collapse { licensesOpen = false; true } else expand { licensesOpen = true; true }
                    },
                ) {
                    DownChevron(open = licensesOpen)
                }
                if (licensesOpen) AboutLicenseList(rowWidth = rowWidth, onOpen = { nav.go(Route.License(it)) })
            }
        }
    }
}

/**
 * The box that says whether a newer version exists. The app only tells: it never downloads or installs a
 * version itself. "Get it" opens the place this copy of the app came from.
 */
@Composable
private fun AboutUpdateBox(fresh: Boolean, busy: Boolean, onCheck: () -> Unit) {
    val locale = currentLocale
    ToneBox(BoxTone.Grey, gap = 14.dp) {
        if (!fresh) {
            WordsAndButton(
                // Nine letters of the size of the first line (17).
                wordsMin = 17.scaled * 9,
                words = {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Txt(t(R.string.about_latest), style = AboutStatusStyle)
                        Txt(
                            t(R.string.about_checked, "when" to SampleTime.hoursAgo(AboutCheckedHours, locale)),
                            style = Type.note,
                            color = Pick.colors.sub,
                        )
                    }
                },
                button = {
                    OutlineButton(
                        text = t(if (busy) R.string.about_checking else R.string.about_check),
                        onClick = onCheck,
                        background = Pick.colors.bg,
                        minHeight = 48.dp,
                    )
                },
            )
        } else {
            Column(
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Txt(t(R.string.about_new, "version" to AboutNewVersion), style = AboutStatusStyle)
                Txt(AboutNewVersionNote, style = ts(15, line = 1.5))
            }
            // Will open, in the browser, the place this copy of the app came from (GitHub or F-Droid).
            PrimaryButton(
                text = t(R.string.about_get, "store" to AboutHost),
                onClick = {},
                minHeight = 52.dp,
                style = ts(16, 600),
            )
            Txt(t(R.string.about_keep), style = Type.note, color = Pick.colors.sub)
        }
    }
}

/**
 * One row of the list: a label, perhaps a line under it and a short value, and a small drawing at the end
 * that says what pressing does (opens a screen, opens outside the app, opens in place).
 *
 * @param stacked the value goes under the label; decided once for all rows of the list
 */
@Composable
private fun AboutRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sub: String? = null,
    value: String? = null,
    stacked: Boolean = false,
    minHeight: Dp = 53.dp,
    end: @Composable () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .pressable(onClick = onClick)
            .bottomLine(Pick.colors.line)
            .heightIn(min = minHeight)
            // 9 above and below the words, and 1 more below for the line, which takes room in the design.
            .padding(top = 9.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Txt(label, style = AboutRowLabelStyle)
            if (sub != null) Txt(sub, style = Type.note, color = Pick.colors.sub)
            if (stacked && value != null) Txt(value, style = AboutRowValueStyle, color = Pick.colors.sub)
        }
        if (!stacked && value != null) Txt(value, style = AboutRowValueStyle, color = Pick.colors.sub)
        end()
    }
}

/**
 * What the app is made of and under which licence, shown when the row above it is opened. Pressing one shows
 * the whole text of its licence: the licences ask that their text comes with the app.
 *
 * @param rowWidth the width of the list, to decide whether the licences go under the names
 */
@Composable
private fun AboutLicenseList(rowWidth: Dp, onOpen: (Int) -> Unit) {
    val appName = t(R.string.app_name)
    val names = LicenseEntries.map { it.name ?: appName }
    // The grey box keeps 14 at each side; the arrow takes 10, and 12 of room before it.
    val stacked = mustStack(
        pairs = LicenseEntries.mapIndexed { index, entry -> names[index] to entry.id },
        firstStyle = AboutLicenseNameStyle,
        secondStyle = AboutLicenseIdStyle,
        width = rowWidth - 28.dp - 10.dp * iconGrowth - 12.dp,
    )
    ToneBox(
        tone = BoxTone.Grey,
        modifier = Modifier.padding(vertical = 10.dp),
        corner = 12.dp,
        padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
    ) {
        LicenseEntries.forEachIndexed { index, entry ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressable(onClick = { onOpen(index) })
                    .heightIn(min = 48.dp)
                    .padding(vertical = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (stacked) {
                    Column(modifier = Modifier.weight(1f)) {
                        Txt(names[index], style = AboutLicenseNameStyle)
                        Txt(entry.id, style = AboutLicenseIdStyle, color = Pick.colors.sub)
                    }
                } else {
                    Txt(names[index], style = AboutLicenseNameStyle, modifier = Modifier.weight(1f))
                    Txt(entry.id, style = AboutLicenseIdStyle, color = Pick.colors.sub)
                }
                ForwardChevron()
            }
        }
    }
}
