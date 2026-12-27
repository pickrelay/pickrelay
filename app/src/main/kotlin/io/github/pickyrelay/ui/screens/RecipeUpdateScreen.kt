package io.github.pickyrelay.ui.screens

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.HomeState
import io.github.pickyrelay.app.Live
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.LocalWorld
import io.github.pickyrelay.app.bookNow
import io.github.pickyrelay.app.givenNow
import io.github.pickyrelay.app.settingsNow
import io.github.pickyrelay.fake.SampleTime
import io.github.pickyrelay.fake.Samples
import io.github.pickyrelay.fake.rememberSampleRecipes
import io.github.pickyrelay.recipe.ContributionState
import io.github.pickyrelay.recipe.PushSource
import io.github.pickyrelay.recipe.RecipeChoices
import io.github.pickyrelay.recipe.RecipeSource
import io.github.pickyrelay.recipe.SmsSource
import io.github.pickyrelay.recipe.localized
import io.github.pickyrelay.recipe.name
import io.github.pickyrelay.relay.Senders
import io.github.pickyrelay.send.Hosts
import io.github.pickyrelay.ui.kit.BoxTone
import io.github.pickyrelay.ui.kit.Divider
import io.github.pickyrelay.ui.kit.Expander
import io.github.pickyrelay.ui.kit.HalfButton
import io.github.pickyrelay.ui.kit.LockIcon
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.PickSwitch
import io.github.pickyrelay.ui.kit.PrimaryButton
import io.github.pickyrelay.ui.kit.Times
import io.github.pickyrelay.ui.kit.Tone
import io.github.pickyrelay.ui.kit.ToneBox
import io.github.pickyrelay.ui.kit.TopBar
import io.github.pickyrelay.ui.kit.TwoButtons
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.bottomLine
import io.github.pickyrelay.ui.kit.count
import io.github.pickyrelay.ui.kit.currentLocale
import io.github.pickyrelay.ui.kit.dashedBorder
import io.github.pickyrelay.ui.kit.lineAtTextSize
import io.github.pickyrelay.ui.kit.rememberNow
import io.github.pickyrelay.ui.kit.richCount
import io.github.pickyrelay.ui.kit.scaled
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts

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
 * A place the changed recipe asks to read, in the words of the screen.
 *
 * @param chip its name in the row of what is read
 * @param name its name next to its switch
 * @param why what is said under the name
 * @param pastTexts texts that already came from a new number before it was allowed
 */
private class RecipeUpdateAsk(val chip: String, val name: String, val why: String, val pastTexts: Int = 0)

/**
 * Screen 17 — "OK to read more?" A recipe that changed wants to read more places. Each new place starts
 * turned off and is allowed on its own; what was read before goes on either way. A new number that already
 * sent texts asks whether those should go out too. The Play edition never reads texts: it shows new apps only.
 */
@Composable
fun RecipeUpdateScreen() {
    val live = LocalWorld.current.live
    if (live != null) {
        RecipeUpdateLive(live)
        return
    }
    val nav = LocalNav.current
    val locale = currentLocale
    val readNow = RecipeUpdateReadNow.filter { it.isApp || Edition.readsTexts }
    val requests = recipeUpdateRequests()
    val asks = ArrayList<RecipeUpdateAsk>()
    for (request in requests) {
        asks += RecipeUpdateAsk(
            chip = if (request.isApp) request.source else t(R.string.update_source_number, "name" to request.bank),
            name = t(if (request.isApp) R.string.update_source_app else R.string.update_source_texts, "name" to request.source),
            why = if (request.mine) {
                t(R.string.update_from_me, "name" to request.bank)
            } else {
                t(R.string.update_from_many, "name" to request.bank, "n" to request.confirmedBy)
            },
            pastTexts = request.pastTexts,
        )
    }
    val chips = ArrayList<String>()
    for (source in readNow) chips += if (source.isApp) source.name else t(R.string.update_source_texts, "name" to source.name)
    RecipeUpdateView(
        recipe = rememberSampleRecipes().find("KR", "Bank transactions").name(locale),
        readNow = chips,
        asks = asks,
        host = RecipeUpdateHost,
        quiet = if (Edition.readsTexts) {
            listOf(
                t(R.string.update_quiet_fixed, "what" to RecipeUpdateFixedFormat),
                count(R.plurals.update_quiet_removed, RecipeUpdateRemovedSenders),
            )
        } else {
            emptyList()
        },
        signedOn = SampleTime.monthDay(12, 17, locale),
        // The question is answered, so the home below no longer asks it. Any other home stays as it is.
        onDone = { nav.backToHome { if (it.state == HomeState.RecipeAsks) it.copy(state = HomeState.Normal) else it } },
    )
}

/**
 * The same screen in the real app, for the first recipe in use that would read more after its list changed
 * (recipe/RecipeChoices.pending). The answer is stored at once: what was allowed is read from now on, what was not is
 * not asked about again. Another recipe that asks comes next; after the last one the screen gives way to home.
 *
 * Why a new place can be trusted is told when the list tells it (contracts/list.md §2-1): it comes from a format
 * this very person contributed, or two or more contributions confirmed it. What changed without asking is not told
 * yet: the app keeps no record of the list it had before. Texts that came before a number was allowed are not sent.
 */
@Composable
private fun RecipeUpdateLive(live: Live) {
    val nav = LocalNav.current
    val locale = currentLocale
    val settings = live.settingsNow()
    val book = live.bookNow()
    val given = live.givenNow()
    val now by rememberNow()
    // The moment before the real app has read what was chosen: nothing can be said yet.
    if (settings == null || book == null) {
        PickScaffold(topBar = { TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) }) {}
        return
    }
    val pending = RecipeChoices.pending(settings, book, Edition.readsTexts).firstOrNull()
    if (pending == null) {
        // Everything is answered: home has nothing left to ask.
        LaunchedEffect(Unit) { nav.backToHome() }
        PickScaffold(topBar = { TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) }) {}
        return
    }
    val recipe = pending.recipe.recipe
    val use = pending.use
    val bankOf: (RecipeSource) -> String = { source ->
        source.institution?.let { id -> recipe.institutions.firstOrNull { it.id == id } }?.let { localized(it.name, locale) } ?: source.name(locale)
    }
    // What it reads now: the texts of a bank count once, whatever its numbers; every app by its name.
    val chips = LinkedHashSet<String>()
    if (Edition.readsTexts) {
        for (source in recipe.sources.sms) {
            if (!RecipeChoices.reads(use, source)) continue
            // A number two banks share is named by the banks the person chose.
            if (use.rows != null && source.institution != null && source.institution !in use.rows) continue
            chips += t(R.string.update_source_texts, "name" to bankOf(source))
        }
    }
    for (source in recipe.sources.push) if (RecipeChoices.reads(use, source)) chips += source.name(locale)
    val asks = ArrayList<RecipeUpdateAsk>()
    for (source in pending.sources) {
        val bank = bankOf(source)
        // The contributions the list says this place of this recipe comes from, by the number of their issue.
        val from = book.contributions.filterValues { told ->
            told.recipe == recipe.id && (told.stage == ContributionState.Stage.ADDED || told.stage == ContributionState.Stage.KNOWN) &&
                when (source) {
                    is PushSource -> told.app == source.app
                    is SmsSource -> told.from != null && Senders.same(told.from, source.from)
                }
        }.keys
        val why = when {
            given?.items.orEmpty().any { it.issue in from } -> t(R.string.update_from_me, "name" to bank)
            from.size >= 2 -> t(R.string.update_from_many, "name" to bank, "n" to from.size)
            else -> bank
        }
        asks += when (source) {
            is PushSource -> RecipeUpdateAsk(
                chip = source.name(locale),
                name = t(R.string.update_source_app, "name" to source.name(locale)),
                why = why,
            )
            is SmsSource -> RecipeUpdateAsk(
                chip = t(R.string.update_source_number, "name" to bank),
                name = t(R.string.update_source_texts, "name" to senderShown(source.from, locale.country)),
                why = why,
            )
        }
    }
    val asked = pending.sources.map(RecipeChoices::key)
    // Another recipe's question starts with nothing allowed.
    key(use.id) {
        RecipeUpdateView(
            recipe = localized(recipe.name, locale) ?: recipe.id,
            readNow = chips.toList(),
            asks = asks,
            host = settings.destination?.let { Hosts.hostOf(it.url) ?: it.url },
            quiet = emptyList(),
            signedOn = Times.date(book.published, now, locale),
            onDone = { allowed ->
                val yes = asked.filterIndexedTo(HashSet()) { index, _ -> allowed.hasBit(index) }
                live.change { RecipeChoices.answer(it, use.id, asked.toSet(), yes) }
            },
        )
    }
}

/**
 * What screen 17 shows, for the design's sample and for the real app.
 *
 * @param recipe the name of the recipe that asks
 * @param readNow what it reads already, each as its chip says it
 * @param asks what it asks to read as well
 * @param host where everything goes; null when no server is set (then nothing is said about it)
 * @param quiet what the new version changed without asking, in sentences
 * @param signedOn the day the maintainer checked the list
 * @param onDone the person answered: one bit for every place of [asks] that is allowed
 */
@Composable
private fun RecipeUpdateView(
    recipe: String,
    readNow: List<String>,
    asks: List<RecipeUpdateAsk>,
    host: String?,
    quiet: List<String>,
    signedOn: String,
    onDone: (allowed: Int) -> Unit,
) {
    val nav = LocalNav.current
    // One bit per new place the person allowed. They all start turned off.
    var allowed by rememberSaveable { mutableIntStateOf(0) }
    var answer by rememberSaveable { mutableStateOf(RecipeUpdateAnswer.None) }
    var quietOpen by rememberSaveable { mutableStateOf(true) }
    var whoOpen by rememberSaveable { mutableStateOf(false) }
    val allowedNow = allowed
    val granted = asks.filterIndexed { index, _ -> allowedNow.hasBit(index) }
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
                    onClick = { onDone(allowedNow) },
                )
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(t(R.string.update_title), style = Type.title, modifier = Modifier.semantics { heading() })
            Txt(
                count(R.plurals.update_sub, asks.size, "recipe" to recipe),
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
                readNow.forEach { source -> RecipeUpdateChip(text = source, look = RecipeUpdateChipLook.Read) }
                asks.forEachIndexed { index, ask ->
                    RecipeUpdateChip(
                        text = ask.chip,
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
            asks.forEachIndexed { index, ask ->
                RecipeUpdateRequestRow(
                    name = ask.name,
                    why = ask.why,
                    on = allowedNow.hasBit(index),
                    onChange = {
                        // Another choice: what was said about earlier texts no longer fits.
                        answer = RecipeUpdateAnswer.None
                        allowed = allowed xor (1 shl index)
                    },
                )
            }
        }
        // A recipe only says what to read. Where it goes stays what the person set. (Nothing to say before there is a server.)
        if (host != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                LockIcon(color = Pick.colors.ink)
                Txt(
                    t(R.string.update_dest, "host" to host),
                    style = Type.note,
                    color = Pick.colors.sub,
                    modifier = Modifier.weight(1f),
                )
            }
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
                    t(R.string.update_who_why, "date" to signedOn),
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
