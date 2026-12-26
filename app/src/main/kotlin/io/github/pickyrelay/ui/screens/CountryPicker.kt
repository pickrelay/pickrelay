package io.github.pickyrelay.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.R
import io.github.pickyrelay.fake.SampleRecipes
import io.github.pickyrelay.ui.kit.CheckMark
import io.github.pickyrelay.ui.kit.DownChevron
import io.github.pickyrelay.ui.kit.ForwardChevron
import io.github.pickyrelay.ui.kit.LabelValue
import io.github.pickyrelay.ui.kit.PickInput
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.SearchIcon
import io.github.pickyrelay.ui.kit.TopBar
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.bottomLine
import io.github.pickyrelay.ui.kit.currentLocale
import io.github.pickyrelay.ui.kit.growsTo
import io.github.pickyrelay.ui.kit.pressable
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts
import java.util.Locale

/**
 * Screen 41 — "Which country's recipes?" It is also what the first screen shows when the country is pressed.
 * Only countries that have a recipe are listed; a country can be found by its name in the app's language
 * or in English.
 *
 * @param mine the country of this phone (from the SIM), shown first
 * @param mineNote how that country was found: from the SIM or, without one, from the phone's region
 * @param selected the country whose recipes are shown now
 * @param onCustom "choose it yourself", offered when no country matches
 */
@Composable
fun CountryPicker(
    recipes: SampleRecipes,
    mine: String,
    selected: String,
    onBack: () -> Unit,
    onPick: (String) -> Unit,
    onCustom: () -> Unit,
    @StringRes mineNote: Int = R.string.country_sim,
) {
    val locale = currentLocale
    var query by rememberSaveable { mutableStateOf("") }
    val needle = query.trim().lowercase(locale)
    val found = recipes.countries(locale).filter { code ->
        val names = SampleRecipes.countryName(code, locale) + " " + SampleRecipes.countryName(code, Locale.ENGLISH)
        names.lowercase(locale).contains(needle) || names.lowercase(Locale.ENGLISH).contains(needle)
    }
    val others = found.filter { it != mine }

    PickScaffold(
        topBar = { TopBar(onBack = onBack, backLabel = t(R.string.common_back)) },
        bodyPadding = PaddingValues(start = 24.dp, top = 8.dp, end = 24.dp, bottom = 16.dp),
        bodyGap = 16.dp,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(t(R.string.country_title), style = Type.title, modifier = Modifier.semantics { heading() })
            Txt(t(R.string.country_sub), style = Type.titleSub, color = Pick.colors.sub)
        }
        PickInput(
            value = query,
            onValueChange = { query = it },
            label = t(R.string.country_search),
            placeholder = t(R.string.country_search),
            minHeight = 52.dp,
            leading = { SearchIcon() },
        )
        if (mine in found) {
            Column {
                Txt(t(R.string.country_mine), style = ts(14), color = Pick.colors.sub)
                CountryRow(
                    name = SampleRecipes.countryName(mine, locale),
                    note = t(mineNote),
                    selected = mine == selected,
                    minHeight = 64,
                    onClick = { onPick(mine) },
                )
            }
        }
        if (others.isNotEmpty()) {
            Column {
                Txt(t(R.string.country_others), style = ts(14), color = Pick.colors.sub)
                others.forEach { code ->
                    CountryRow(
                        name = SampleRecipes.countryName(code, locale),
                        note = null,
                        selected = code == selected,
                        minHeight = 48,
                        onClick = { onPick(code) },
                    )
                }
                Txt(
                    t(R.string.country_only),
                    style = ts(14, line = 1.5),
                    color = Pick.colors.sub,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
        }
        if (found.isEmpty()) {
            Column(
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Txt(t(R.string.country_none), style = ts(16, line = 1.5))
                Row(
                    modifier = Modifier.heightIn(min = 48.dp.growsTo(60.dp)).pressable(onClick = onCustom),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Txt(t(R.string.common_custom), style = ts(16, 600), modifier = Modifier.weight(1f, fill = false))
                    ForwardChevron()
                }
            }
        }
    }
}

@Composable
private fun CountryRow(name: String, note: String?, selected: Boolean, minHeight: Int, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minHeight.dp)
            .pressable(onClick = onClick)
            .semantics { this.selected = selected }
            .bottomLine(Pick.colors.line)
            // The line takes the last 1 of the row's height; what is left is shared above and below.
            // With the largest text the design gives the words 10 above and below.
            .padding(top = 8.dp.growsTo(10.dp), bottom = 9.dp.growsTo(11.dp)),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Txt(name, style = ts(16, 500))
            if (note != null) Txt(note, style = ts(14), color = Pick.colors.sub)
        }
        if (selected) CheckMark(color = Pick.colors.ink, size = 14.dp.growsTo(22.dp))
    }
}

/**
 * The line above a list of suggested recipes: what the list is, and at the end the country it is for, which
 * opens the list of countries. When the two do not fit on one line the country goes under the words.
 */
@Composable
internal fun SuggestedRecipesLine(country: String, onPickCountry: () -> Unit) {
    val countryLabel = t(R.string.country_label, "country" to country)
    LabelValue(
        modifier = Modifier.fillMaxWidth(),
        valueAtEnd = true,
        label = { Txt(t(R.string.main_recipes), style = ts(14), color = Pick.colors.sub) },
        value = {
            Row(
                modifier = Modifier
                    .pressable(onClick = onPickCountry)
                    .clearAndSetSemantics { contentDescription = countryLabel }
                    .heightIn(min = 44.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // The arrow keeps its size; a long country name wraps in the room that is left.
                Txt(country, style = ts(14, 600), modifier = Modifier.weight(1f, fill = false))
                DownChevron()
            }
        },
    )
}
