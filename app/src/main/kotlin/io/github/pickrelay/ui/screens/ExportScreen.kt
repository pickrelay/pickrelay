package io.github.pickrelay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pickrelay.R
import io.github.pickrelay.app.Edition
import io.github.pickrelay.app.LocalNav
import io.github.pickrelay.fake.Samples
import io.github.pickrelay.fake.rememberSampleRecipes
import io.github.pickrelay.ui.kit.BoxTone
import io.github.pickrelay.ui.kit.PickScaffold
import io.github.pickrelay.ui.kit.PrimaryButton
import io.github.pickrelay.ui.kit.TickBox
import io.github.pickrelay.ui.kit.ToneBox
import io.github.pickrelay.ui.kit.TopBar
import io.github.pickrelay.ui.kit.Txt
import io.github.pickrelay.ui.kit.bottomLine
import io.github.pickrelay.ui.kit.count
import io.github.pickrelay.ui.kit.currentLocale
import io.github.pickrelay.ui.kit.t
import io.github.pickrelay.ui.theme.Pick
import io.github.pickrelay.ui.theme.Type
import io.github.pickrelay.ui.theme.ts

// Sample data: what this phone has to put into the file.
private const val ExportSenders = 3
private const val ExportApps = 2
private const val ExportDonations = 3

// The places of two rows in the list: the secret key belongs to the address it is used with.
private const val ExportDestinationRow = 2
private const val ExportKeyRow = 3

/** What is ticked at first: everything except the saved notifications and the history, which are not settings. */
private const val ExportStart = 0b011111

/**
 * Screen 20 — export settings. The person ticks what goes into one file for a new phone and saves it.
 * Nothing is held back: the secret key can go into the file too, and the row says what that means.
 */
@Composable
fun ExportScreen() {
    val nav = LocalNav.current
    val locale = currentLocale
    val recipe = rememberSampleRecipes().find("KR", "Bank transactions").name(locale)
    val host = Samples.DESTINATION_URL.substringAfter("://").substringBefore('/')
    // One bit for every row, in the order of the list.
    var on by rememberSaveable { mutableIntStateOf(ExportStart) }
    var saved by rememberSaveable { mutableStateOf(false) }
    val any = on != 0

    fun flip(index: Int) {
        var next = on xor (1 shl index)
        // Without the address the key is left out too, and the key brings its address along.
        if (index == ExportDestinationRow && next and (1 shl ExportDestinationRow) == 0) next = next and (1 shl ExportKeyRow).inv()
        if (index == ExportKeyRow && next and (1 shl ExportKeyRow) != 0) next = next or (1 shl ExportDestinationRow)
        on = next
        saved = false
    }

    // The Play edition never reads texts, so it has no senders to export.
    val chosen = if (Edition.isPlay) {
        count(R.plurals.common_apps, ExportApps)
    } else {
        count(R.plurals.common_senders, ExportSenders) + ", " + count(R.plurals.common_apps, ExportApps)
    }
    val keyIncluded = on and (1 shl ExportKeyRow) != 0
    val rows = listOf(
        t(R.string.export_choices) to chosen,
        t(R.string.common_recipe) to recipe,
        t(R.string.common_destination) to host,
        t(R.string.common_secret_key) to t(if (keyIncluded) R.string.export_key_in else R.string.export_key_out),
        t(R.string.settings_mine) to t(R.string.common_count, "n" to ExportDonations),
        t(R.string.export_saved) to t(R.string.export_saved_why),
    )

    PickScaffold(
        topBar = { TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) },
        bottomBar = {
            when {
                !any -> PrimaryButton(text = t(R.string.export_need), onClick = {}, enabled = false)
                saved -> PrimaryButton(text = t(R.string.common_done), onClick = { nav.back() })
                // The real app opens the phone's "save a file" screen here.
                else -> PrimaryButton(text = t(R.string.export_save), onClick = { saved = true })
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(t(R.string.export_title), style = Type.title, modifier = Modifier.semantics { heading() })
            Txt(t(R.string.export_sub), style = Type.titleSub, color = Pick.colors.sub)
        }
        Column {
            Txt(
                t(R.string.export_in),
                style = Type.section,
                modifier = Modifier.padding(bottom = 4.dp).semantics { heading() },
            )
            rows.forEachIndexed { index, (name, sub) ->
                ExportRow(name = name, sub = sub, checked = on and (1 shl index) != 0, onChange = { flip(index) })
            }
        }
        if (saved && any) {
            ToneBox(
                tone = BoxTone.Grey,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                corner = 14.dp,
                padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                gap = 2.dp,
            ) {
                Txt(t(R.string.export_done), style = ts(16, 700))
                Txt(t(R.string.export_done_next), style = Type.note, color = Pick.colors.sub)
            }
        }
    }
}

/** Something that can go into the file: a tick box, its name and, under the name, what it holds or what it means. */
@Composable
private fun ExportRow(name: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
            .bottomLine(Pick.colors.line)
            .defaultMinSize(minHeight = 64.dp)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TickBox(checked)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Txt(name, style = ts(16, 600))
            Txt(sub, style = ts(14), color = Pick.colors.sub)
        }
    }
}
