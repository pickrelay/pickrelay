package io.github.pickyrelay.debug

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.R
import io.github.pickyrelay.shots.Look
import io.github.pickyrelay.shots.Looks
import io.github.pickyrelay.shots.Stage
import io.github.pickyrelay.ui.kit.NavRow
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.currentLocale
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.PickTheme
import io.github.pickyrelay.ui.theme.Type

/**
 * Only in debug builds: a second icon that lists the screens of the design and opens each one the way it was
 * drawn (its state, language, text size, light or dark), with sample data. It is there so that a person can
 * hold a phone next to the pictures of the design. It is not one of the app's own screens.
 */
class GalleryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { Gallery() }
    }
}

@Composable
private fun Gallery() {
    val drawn = Looks.design
    val others = remember {
        Looks.everyScreen.filter { other -> drawn.none { it.route == other.route } }
    }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val look = (drawn + others).firstOrNull { it.name == open }
    if (look != null) {
        // Leaving the first screen of what was opened returns to the list.
        BackHandler { open = null }
        key(look.name) { Stage(look) }
        return
    }

    PickTheme {
        PickScaffold(bodyPadding = PaddingValues(start = 24.dp, top = 28.dp, end = 24.dp, bottom = 24.dp), bodyGap = 20.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Txt(t(R.string.debug_gallery_title), style = Type.title, modifier = Modifier.semantics { heading() })
                Txt(t(R.string.debug_gallery_sub), style = Type.titleSub, color = Pick.colors.sub)
            }
            Column {
                drawn.forEach { GalleryRow(it, onOpen = { open = it.name }) }
            }
            if (others.isNotEmpty()) {
                Column {
                    Txt(
                        t(R.string.debug_gallery_others),
                        style = Type.section,
                        modifier = Modifier.padding(bottom = 4.dp).semantics { heading() },
                    )
                    others.forEach { GalleryRow(it, onOpen = { open = it.name }) }
                }
            }
        }
    }
}

@Composable
private fun GalleryRow(look: Look, onOpen: () -> Unit) {
    val numbered = look.name.firstOrNull()?.isDigit() == true
    val shownIn = currentLocale.language
    val notes = buildList {
        // Only said when the screen opens in another language than the list itself.
        if (look.language != shownIn) add(t(if (look.language == "en") R.string.debug_gallery_english else R.string.debug_gallery_korean))
        if (look.fontScale > 1f) add(t(R.string.debug_gallery_large))
        if (look.dark) add(t(R.string.debug_gallery_dark))
    }
    val name = if (numbered) look.name.substringAfter('-') else look.name
    NavRow(
        label = if (numbered) look.name.substringBefore('-') else "–",
        onClick = onOpen,
        value = if (notes.isEmpty()) name else name + " · " + notes.joinToString(", "),
        labelWidth = 36.dp,
        minHeight = 52.dp,
    )
}
