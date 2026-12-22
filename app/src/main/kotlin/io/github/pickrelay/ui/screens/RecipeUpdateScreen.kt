package io.github.pickrelay.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pickrelay.R
import io.github.pickrelay.app.Edition
import io.github.pickrelay.app.HomeState
import io.github.pickrelay.app.LocalNav
import io.github.pickrelay.fake.SampleTime
import io.github.pickrelay.fake.Samples
import io.github.pickrelay.fake.rememberSampleRecipes
import io.github.pickrelay.ui.kit.BoxTone
import io.github.pickrelay.ui.kit.Divider
import io.github.pickrelay.ui.kit.Expander
import io.github.pickrelay.ui.kit.HalfButton
import io.github.pickrelay.ui.kit.LockIcon
import io.github.pickrelay.ui.kit.PickScaffold
import io.github.pickrelay.ui.kit.PickSwitch
import io.github.pickrelay.ui.kit.PrimaryButton
import io.github.pickrelay.ui.kit.Tone
import io.github.pickrelay.ui.kit.ToneBox
import io.github.pickrelay.ui.kit.TopBar
import io.github.pickrelay.ui.kit.TwoButtons
import io.github.pickrelay.ui.kit.Txt
import io.github.pickrelay.ui.kit.bottomLine
import io.github.pickrelay.ui.kit.count
import io.github.pickrelay.ui.kit.currentLocale
import io.github.pickrelay.ui.kit.dashedBorder
import io.github.pickrelay.ui.kit.lineAtTextSize
import io.github.pickrelay.ui.kit.richCount
import io.github.pickrelay.ui.kit.scaled
import io.github.pickrelay.ui.kit.t
import io.github.pickrelay.ui.theme.Pick
import io.github.pickrelay.ui.theme.Type
import io.github.pickrelay.ui.theme.ts

/** A place the recipe reads already: the notifications of the app [name], or the texts of the bank [name]. */
private data class RecipeUpdateSource(val name: String, val isApp: Boolean)

private val RecipeUpdateReadNow = listOf(
    RecipeUpdateSource("농협은행", isApp = false),
    RecipeUpdateSource("NH스마트뱅킹", isApp = true),
    RecipeUpdateSource("우리은행", isApp = false),
)

/**
 * A place the changed recipe wants to read as well.
 *
 * @param source the app, or the phone number
 * @param bank whose alerts they are
 * @param mine it comes from a format this person contributed; otherwise [confirmedBy] contributions agree on it
 * @param pastTexts texts that already came from a new number before it was allowed
 */
private data class RecipeUpdateRequest(
    val source: String,
    val bank: String,
    val isApp: Boolean,
    val mine: Boolean,
    val confirmedBy: Int = 1,
    val pastTexts: Int = 0,
)

private val RecipeUpdateRequests = listOf(
    RecipeUpdateRequest(source = "NH올원뱅크", bank = "농협은행", isApp = true, mine = true),
    RecipeUpdateRequest(source = "1588-0000", bank = "우리은행", isApp = false, mine = false, confirmedBy = 3, pastTexts = 4),
)

/** What the changed recipe asks to read in this edition: the Play edition reads no texts, so it is never asked about them. */
private fun recipeUpdateRequests() = RecipeUpdateRequests.filter { it.isApp || Edition.readsTexts }

/** How many more places the changed recipe asks to read. The home screen says the same number on its card. */
internal val recipeUpdateAsks: Int
    get() = recipeUpdateRequests().size

// What the new version changed without asking. Both are about texts.
private const val RecipeUpdateFixedFormat = "우리은행 입금 문자"
private const val RecipeUpdateRemovedSenders = 1

/** Where everything is sent. A recipe cannot change it. */
private val RecipeUpdateHost = Samples.DESTINATION_URL.substringAfter("://").substringBefore("/")

/** What the person said about the texts a new number sent before it was allowed. */
private enum class RecipeUpdateAnswer { None, OnlyNew, PastToo }

private enum class RecipeUpdateChipLook { Read, Allowed, NotYet }

private fun Int.hasBit(index: Int): Boolean = (this and (1 shl index)) != 0

/**
 * Screen 17 — "OK to read more?" A recipe that changed wants to read more places. Each new place starts
 * turned off and is allowed on its own; what was read before goes on either way. A new number that already
 * sent texts asks whether those should go out too. The Play edition never reads texts: it shows new apps only.
 */
@Composable
fun RecipeUpdateScreen() {
    val nav = LocalNav.current
    val locale = currentLocale
    val recipe = rememberSampleRecipes().find("KR", "Bank transactions").name(locale)
    val readNow = RecipeUpdateReadNow.filter { it.isApp || Edition.readsTexts }
    val requests = recipeUpdateRequests()
    val quiet = if (Edition.readsTexts) {
        listOf(
            t(R.string.update_quiet_fixed, "what" to RecipeUpdateFixedFormat),
            count(R.plurals.update_quiet_removed, RecipeUpdateRemovedSenders),
        )
    } else {
        emptyList()
    }
    // One bit per new place the person allowed. They all start turned off.
    var allowed by rememberSaveable { mutableIntStateOf(0) }
    var answer by rememberSaveable { mutableStateOf(RecipeUpdateAnswer.None) }
    var quietOpen by rememberSaveable { mutableStateOf(true) }
    var whoOpen by rememberSaveable { mutableStateOf(false) }

    val allowedNow = allowed
    val granted = requests.filterIndexed { index, _ -> allowedNow.hasBit(index) }
    val more = granted.size
    val past = granted.sumOf { it.pastTexts }

    PickScaffold(
        topBar = { TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) },
        bottomBar = {
            if (past > 0 && answer == RecipeUpdateAnswer.None) {
                Txt(
                    richCount(R.plurals.one_sender_past, past),
                    style = ts(15, line = 1.5),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                TwoButtons {
                    HalfButton(text = t(R.string.one_only_new), onClick = { answer = RecipeUpdateAnswer.OnlyNew })
                    HalfButton(text = t(R.string.one_past_too), onClick = { answer = RecipeUpdateAnswer.PastToo }, tone = Tone.Blue)
                }
            } else {
                if (past > 0) {
                    Txt(
                        if (answer == RecipeUpdateAnswer.PastToo) count(R.plurals.one_sender_past_added, past) else t(R.string.recipes_from_now),
                        style = ts(15, line = 1.5),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                PrimaryButton(
                    text = if (more > 0) count(R.plurals.update_more, more) else count(R.plurals.update_keep, readNow.size),
                    // The question is answered, so the home below no longer asks it. Any other home stays as it is.
                    onClick = {
                        nav.backToHome { if (it.state == HomeState.RecipeAsks) it.copy(state = HomeState.Normal) else it }
                    },
                )
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(t(R.string.update_title), style = Type.title, modifier = Modifier.semantics { heading() })
            Txt(
                count(R.plurals.update_sub, requests.size, "recipe" to recipe),
                style = Type.titleSub,
                color = Pick.colors.sub,
            )
        }
        // What is read now and, next to it, what is asked for: dashed until it is allowed.
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Txt(
                count(R.plurals.update_now, readNow.size + more),
                style = Type.section,
                modifier = Modifier.semantics { heading() },
            )
            DonateWrap(gap = 8.dp) {
                readNow.forEach { source ->
                    RecipeUpdateChip(
                        text = if (source.isApp) source.name else t(R.string.update_source_texts, "name" to source.name),
                        look = RecipeUpdateChipLook.Read,
                    )
                }
                requests.forEachIndexed { index, request ->
                    RecipeUpdateChip(
                        text = if (request.isApp) request.source else t(R.string.update_source_number, "name" to request.bank),
                        look = if (allowedNow.hasBit(index)) RecipeUpdateChipLook.Allowed else RecipeUpdateChipLook.NotYet,
                    )
                }
            }
        }
        Column {
            Txt(
                t(R.string.update_new),
                style = Type.section,
                modifier = Modifier.padding(bottom = 2.dp).semantics { heading() },
            )
            requests.forEachIndexed { index, request ->
                RecipeUpdateRequestRow(
                    name = t(if (request.isApp) R.string.update_source_app else R.string.update_source_texts, "name" to request.source),
                    why = if (request.mine) {
                        t(R.string.update_from_me, "name" to request.bank)
                    } else {
                        t(R.string.update_from_many, "name" to request.bank, "n" to request.confirmedBy)
                    },
                    on = allowedNow.hasBit(index),
                    onChange = {
                        // Another choice: what was said about earlier texts no longer fits.
                        answer = RecipeUpdateAnswer.None
                        allowed = allowed xor (1 shl index)
                    },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            LockIcon(color = Pick.colors.ink)
            Txt(
                t(R.string.update_dest, "host" to RecipeUpdateHost),
                style = Type.note,
                color = Pick.colors.sub,
                modifier = Modifier.weight(1f),
            )
        }
        ToneBox(tone = BoxTone.Grey, corner = 14.dp, padding = PaddingValues(horizontal = 16.dp, vertical = 2.dp)) {
            if (quiet.isNotEmpty()) {
                Expander(
                    title = count(R.plurals.update_quiet, quiet.size),
                    open = quietOpen,
                    onToggle = { quietOpen = !quietOpen },
                ) {
                    Column(modifier = Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        quiet.forEach { RecipeUpdateBullet(it) }
                    }
                }
                Divider(color = Pick.colors.stepOff)
            }
            Expander(title = t(R.string.update_who), open = whoOpen, onToggle = { whoOpen = !whoOpen }) {
                Txt(
                    t(R.string.update_who_why, "date" to SampleTime.monthDay(12, 17, locale)),
                    style = Type.note,
                    color = Pick.colors.sub,
                    modifier = Modifier.padding(bottom = 14.dp),
                )
            }
        }
    }
}

/** A place in the row of "what is read": filled when it is read, dashed while it is only asked for. */
@Composable
private fun RecipeUpdateChip(text: String, look: RecipeUpdateChipLook) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .then(
                when (look) {
                    RecipeUpdateChipLook.Read -> Modifier.background(Pick.colors.blueBox, shape)
                    RecipeUpdateChipLook.Allowed -> Modifier.background(Pick.colors.blue, shape)
                    RecipeUpdateChipLook.NotYet -> Modifier.background(Pick.colors.bg, shape).dashedBorder(Pick.colors.fieldLine, corner = 10.dp)
                },
            )
            .defaultMinSize(minHeight = 36.dp)
            // 12 inside an outline of 2. The outline takes room in the design also where it has the chip's colour.
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Txt(
            text,
            style = ts(14, 600),
            color = when (look) {
                RecipeUpdateChipLook.Read -> Pick.colors.ink
                RecipeUpdateChipLook.Allowed -> Pick.colors.onFilled
                RecipeUpdateChipLook.NotYet -> Pick.colors.sub
            },
        )
    }
}

/** A new place to read, with why it can be trusted and the switch that allows it. */
@Composable
private fun RecipeUpdateRequestRow(name: String, why: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .bottomLine(Pick.colors.line)
            .heightIn(min = 76.dp)
            .padding(vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Txt(name, style = ts(17, 600))
            Txt(why, style = Type.note, color = Pick.colors.sub)
        }
        PickSwitch(checked = on, onChange = onChange, label = t(R.string.common_read_label, "name" to name))
    }
}

/** A line of a list, with a dot in front of it. */
@Composable
private fun RecipeUpdateBullet(text: String) {
    // The dot and the room around it grow with the text, so that the dot never crowds the words.
    val grow = 5.scaled / 5.dp
    Row {
        // The dot sits in the middle of the first line, which is 21 high (14 with lines of 1.5).
        Box(Modifier.width(18.dp * grow).height(14.scaled * lineAtTextSize(1.5f)), contentAlignment = Alignment.CenterStart) {
            Box(Modifier.padding(start = 4.5.dp * grow).size(5.dp * grow).background(Pick.colors.sub, CircleShape))
        }
        Txt(text, style = Type.note, color = Pick.colors.sub, modifier = Modifier.weight(1f))
    }
}
