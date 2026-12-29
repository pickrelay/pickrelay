package io.github.pickyrelay.ui.screens

import android.content.Context
import android.content.res.Resources
import android.telephony.TelephonyManager
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.Live
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.MyRecipesView
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.app.bookNow
import io.github.pickyrelay.app.fromDb
import io.github.pickyrelay.app.settingsNow
import io.github.pickyrelay.fake.SampleRecipe
import io.github.pickyrelay.fake.SampleRecipes
import io.github.pickyrelay.recipe.Book
import io.github.pickyrelay.recipe.LoadedRecipe
import io.github.pickyrelay.recipe.PushSource
import io.github.pickyrelay.recipe.Readiness
import io.github.pickyrelay.recipe.Recipe
import io.github.pickyrelay.recipe.RecipeChoices
import io.github.pickyrelay.recipe.RecipeSource
import io.github.pickyrelay.recipe.Recipes
import io.github.pickyrelay.recipe.localized
import io.github.pickyrelay.recipe.name
import io.github.pickyrelay.relay.Chooser
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.RecipeUse
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.relay.Way
import io.github.pickyrelay.send.Hosts
import io.github.pickyrelay.store.StoreJson
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.Times
import io.github.pickyrelay.ui.kit.currentLocale
import io.github.pickyrelay.ui.kit.rememberNow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.util.Locale

/*
 * The recipe screens in the real app. The screens were drawn on the design's sample; here the real recipe list (the
 * one built into the app, or a newer signed one) and what the person chose take the sample's place, in the shapes
 * the screens show, and what the buttons do changes the person's settings (recipe/RecipeChoices).
 */

/** The category of a recipe that reads messengers: its chats are chosen first, or every conversation would be sent. */
private const val CHATS = "messages"

private const val DAY_MS = 24L * 60 * 60 * 1000

// ── this phone ──

/** The country of this phone, and how it was found: as the list of countries says it. */
internal class HomeCountry(val code: String, @param:StringRes val note: Int)

/**
 * The country whose recipes come first: the SIM's or, without a SIM, the region the phone is set to (docs/구상.md
 * §13-2). Neither needs a permission. It leaves the phone in one case only: a format the person contributes names
 * its country (give/Giving.country), which the preview shows before anything is posted.
 */
internal fun homeCountry(context: Context): HomeCountry {
    val sim = try {
        context.getSystemService(TelephonyManager::class.java)?.simCountryIso
    } catch (e: RuntimeException) {
        null
    }
    val fromSim = sim?.trim()?.uppercase(Locale.ROOT).orEmpty()
    if (fromSim.length == 2) return HomeCountry(fromSim, R.string.country_sim)
    // The phone's own setting, not the language chosen for this app.
    val region = Resources.getSystem().configuration.locales[0].country.uppercase(Locale.ROOT)
    return HomeCountry(region, R.string.country_region)
}

@Composable
internal fun rememberHomeCountry(): HomeCountry {
    val context = LocalContext.current.applicationContext
    return remember(context) { homeCountry(context) }
}

// ── the recipe list, in the shapes of the screens ──

/** The recipes this edition offers: one that reads only texts is not offered where texts are never read. */
internal fun Book.offered(): List<LoadedRecipe> =
    recipes.filter { it.recipe.sources.push.isNotEmpty() || (Edition.readsTexts && it.recipe.sources.sms.isNotEmpty()) }

/** The recipes of the real list as the first screen, "add a recipe" and the list of countries show them. */
internal fun liveRecipes(book: Book): SampleRecipes = SampleRecipes(
    book.offered().flatMap { loaded ->
        val recipe = loaded.recipe
        val real = SampleRecipe.Real(
            id = recipe.id,
            names = recipe.name,
            // An edition that reads no texts has words of its own where the recipe's speak of texts.
            descriptions = (if (Edition.readsTexts) null else recipe.descriptionApps) ?: recipe.description.orEmpty(),
            sortsAmounts = loaded.readsDetails,
            rows = recipe.institutions.isNotEmpty(),
            textsOnly = recipe.sources.push.isEmpty(),
        )
        // A recipe of several countries is listed in each of them; one of no country, in all.
        val countries: List<String?> = if (recipe.country.isEmpty()) listOf(null) else recipe.country
        countries.map { country ->
            SampleRecipe(
                country = country,
                nameEn = recipe.name["en"] ?: recipe.id,
                nameKo = recipe.name["ko"] ?: recipe.name["en"] ?: recipe.id,
                descriptionEn = "",
                descriptionKo = "",
                real = real,
            )
        }
    },
)

/** Whether the alerts of [source] are turned into amounts and names, and not only passed on as they arrive. */
private fun sorts(recipe: Recipe, source: RecipeSource): Boolean =
    recipe.output != Recipes.RAW && (source.readiness ?: recipe.readiness) != Readiness.RAW

/** The rows of a recipe as banks to choose: the ones this edition can read something of, in the recipe's order. */
internal fun liveBanks(recipe: Recipe, locale: Locale): List<SampleBank> = recipe.institutions.mapNotNull { row ->
    val texts = if (Edition.readsTexts) recipe.sources.sms.filter { it.institution == row.id } else emptyList()
    val apps = recipe.sources.push.filter { it.institution == row.id }
    if (texts.isEmpty() && apps.isEmpty()) return@mapNotNull null
    SampleBank(
        id = row.id,
        name = localized(row.name, locale) ?: row.id,
        sorted = texts.any { sorts(recipe, it) },
        apps = apps.map { it.name(locale) }.distinct(),
        textsToo = texts.isNotEmpty(),
        appsSorted = apps.any { sorts(recipe, it) },
        appsToo = apps.isNotEmpty(),
    )
}

/**
 * What a recipe of the real list reads, as the screens need it.
 *
 * @param home the country of this phone: a recipe of several countries counts as its own when this is one of them
 * @param kept how many notifications of each app are saved on this phone, by package name
 * @param phone the country the phone itself tells, empty when it tells none: the apps made there are listed first.
 *   It differs from [home] where a phone that tells no country is shown the recipes of the first country that has any
 */
internal fun liveKind(loaded: LoadedRecipe, locale: Locale, home: String, kept: Map<String, Int>, phone: String = home): MyRecipeKind {
    val recipe = loaded.recipe
    val ways = RecipeChoices.ways(recipe, Edition.readsTexts)
    // An app made in the country of this phone comes first (KakaoTalk in Korea, LINE in Japan); the rest keep the
    // order of the recipe. Only the order of the list changes: nothing is ticked for the person.
    val all = RecipeChoices.offered(recipe, null, Way.BOTH, Edition.readsTexts)
        .sortedBy { if (phone.isNotEmpty() && (it as? PushSource)?.home == phone) 0 else 1 }
    val labels = LinkedHashMap<String, String>()
    for (source in all) labels.getOrPut(RecipeChoices.key(source)) { source.name(locale) }
    val saved = HashMap<String, Int>()
    for (source in all) if (source is PushSource) kept[source.app]?.takeIf { it > 0 }?.let { saved[RecipeChoices.key(source)] = it }
    return MyRecipeKind(
        id = recipe.id,
        country = when {
            recipe.country.isEmpty() -> null
            home in recipe.country -> home
            else -> recipe.country.first()
        },
        nameEn = recipe.name["en"] ?: recipe.id,
        way = when {
            ways.size > 1 -> 0
            ways.first() == Way.TEXTS -> 1
            else -> 2
        },
        sources = labels.keys.toList(),
        chats = recipe.category == CHATS,
        banks = liveBanks(recipe, locale),
        labels = labels,
        savedBy = saved,
    )
}

// ── a recipe in use, between the settings and the screens ──

/** A recipe in use as the screens show it. [sent]: in the last 7 days; [ever]: whether it ever sent anything. */
internal fun liveEntry(use: RecipeUse, kind: MyRecipeKind, sent: Int, ever: Boolean): MyRecipeEntry = MyRecipeEntry(
    id = use.id,
    way = if (kind.isBank) use.way.ordinal else 0,
    picked = if (kind.isBank) {
        use.rows ?: kind.banks.mapTo(LinkedHashSet()) { it.id }
    } else {
        use.senders.mapTo(LinkedHashSet()) { RecipeUse.sender(it) } + use.apps.map { RecipeUse.app(it) }
    },
    flags = (if (use.details) 1 else 0) or (if (use.original) 2 else 0) or (if (use.once) 4 else 0),
    sent = sent,
    quiet = sent == 0 && ever,
)

/**
 * What the person set on the screens ([entry]) as a recipe in use. Every bank ticked means "all banks": then a bank
 * a newer list adds is asked about (never read by itself).
 *
 * @param before the recipe as it is in use now; null when it is new
 */
internal fun liveUse(recipe: Recipe, kind: MyRecipeKind, before: RecipeUse?, entry: MyRecipeEntry): RecipeUse {
    if (!kind.isBank) return RecipeChoices.chooseSources(recipe, before, entry.picked, Edition.readsTexts)
    val way = if (!Edition.readsTexts) Way.APPS else Way.entries[entry.way.coerceIn(0, 2)]
    val rows = myRecipeBanks(entry, kind).mapTo(LinkedHashSet()) { it.id }
    return RecipeChoices.choose(
        recipe = recipe,
        before = before,
        rows = if (rows.size == kind.banks.size) null else rows,
        way = way,
        details = entry.flags and 1 != 0,
        original = entry.flags and 2 != 0,
        once = entry.flags and 4 != 0,
        readsTexts = Edition.readsTexts,
    )
}

/** [settings] with [use] in use, as the screens put it there. */
private fun putUse(settings: Settings, kind: MyRecipeKind, use: RecipeUse, textsOn: Boolean, appsOn: Boolean): Settings {
    var next = RecipeChoices.put(settings, use, textsOn = textsOn, appsOn = appsOn)
    if (kind.chats) {
        // A messenger sends nothing until its chats are chosen (screen 9), unless the person sends that app by hand already.
        var titles = next.onlyTitles
        for (app in use.apps) if (app !in titles && !Chooser.appByHand(next, app)) titles = titles + (app to emptySet())
        if (titles !== next.onlyTitles) next = next.copy(onlyTitles = titles)
    }
    return next
}

// ── screen 2 in the real app ──

/**
 * The settings of the recipe chosen on the first screen, step 1 of 4. A recipe with banks has the settings of screen
 * 2; any other the list of what it can read, as where a recipe is added later (screen 42). "Next" puts it in use:
 * what it reads is switched on without asking, because nothing was chosen before, and it is the only recipe until
 * the first screens are through (going back and choosing another one changes the choice).
 */
@Composable
internal fun RecipeFirstLive(live: Live, id: String?) {
    val nav = LocalNav.current
    val locale = currentLocale
    val book = live.bookNow()
    val settings = live.settingsNow()
    if (book == null || settings == null) {
        PickScaffold {}
        return
    }
    val loaded = id?.let { book[it] }
    if (loaded == null) {
        // The recipe is not on the list (any more): back to where one is chosen.
        LaunchedEffect(Unit) { if (!nav.back()) nav.restart(Route.Main()) }
        PickScaffold {}
        return
    }
    val home = rememberHomeCountry().code
    val kind = remember(loaded, locale, home) { liveKind(loaded, locale, home = home, kept = emptyMap()) }
    val name = localized(loaded.recipe.name, locale) ?: loaded.id
    val before = settings.recipes.firstOrNull { it.id == loaded.id }
    val start = remember(loaded) { before?.let { liveEntry(it, kind, sent = 0, ever = false) } ?: myRecipeStart(kind) }

    fun put(entry: MyRecipeEntry) {
        live.change { now ->
            val use = liveUse(loaded.recipe, kind, now.recipes.firstOrNull { it.id == loaded.id }, entry)
            val alone = now.recipes.filter { it.id != loaded.id }.fold(now) { s, other -> RecipeChoices.remove(s, other.id) }
            putUse(alone, kind, use, textsOn = true, appsOn = true)
        }
        nav.go(Route.Destination())
    }

    if (kind.isBank) {
        val state = rememberSaveable(saver = RecipeSettingsState.Saver) {
            RecipeSettingsState(picked = emptySet(), banks = kind.banks).apply { showMyRecipe(start, kind) }
        }
        // The banks are not kept with the choices: after the screen was made again they are told again.
        if (state.banks != kind.banks) state.banks = kind.banks
        RecipeFirstBanks(title = name, state = state, onNext = { put(state.toMyRecipe(start)) })
    } else {
        var picked by rememberSaveable { mutableStateOf(ArrayList(start.picked)) }
        val words = remember(book) { liveRecipes(book) }
        RecipeFirstSources(
            title = name,
            description = words.byId(loaded.id)?.description(locale).orEmpty(),
            kind = kind,
            picked = picked.toSet(),
            onToggle = { source -> picked = ArrayList(if (source in picked) picked - source else picked + source) },
            onNext = { put(start.copy(picked = picked.toSet())) },
        )
    }
}

// ── screens 39 to 43 in the real app ──

/** What the list of recipes reads from the database. */
private class RecipeNumbers(val sent: Map<String, Int>, val ever: Set<String>, val kept: Map<String, Int>)

/** A recipe that was removed, kept by the screen so that "undo" can bring it back as it was. */
@Serializable
private class RemovedRecipe(val index: Int, val use: RecipeUse, val titles: List<String>)

/**
 * "My recipes" on the real recipe list and the person's settings. The recipes in use are the ones of the settings;
 * adding, saving and removing changes the settings, and the list shows them once they are stored.
 *
 * @param recipe the recipe whose settings [view] opens: one in use to change it, another to set it up
 */
@Composable
internal fun MyRecipesLive(live: Live, view: MyRecipesView, recipe: String?) {
    val locale = currentLocale
    val settings = live.settingsNow()
    val book = live.bookNow()
    val home = rememberHomeCountry()
    val now by rememberNow()
    // Today and the six days before it.
    val weekStart = Times.startOfDay(now) - 6 * DAY_MS
    val ids = settings?.recipes?.map { it.id }.orEmpty()
    val numbers = live.fromDb(ids, weekStart) { db ->
        RecipeNumbers(
            sent = ids.associateWith { db.sentByRecipe(it, weekStart) },
            ever = ids.filterTo(HashSet()) { db.sentByRecipe(it, 0L) > 0 },
            kept = db.keptApps().associate { it.app to it.count },
        )
    }
    // The moment before the real app has read what there is: nothing can be said yet.
    if (settings == null || book == null || numbers == null) {
        PickScaffold {}
        return
    }
    val recipes = remember(book) { liveRecipes(book) }
    // A phone that tells no country starts with the first country that has recipes; no country is called its own.
    val country = home.code.ifEmpty { recipes.countries(locale).firstOrNull().orEmpty() }
    val kinds = remember(book, locale, country, numbers.kept, home) {
        book.offered().map { liveKind(it, locale, country, numbers.kept, phone = home.code) }
    }
    val catalog = remember(recipes, kinds, home, settings) {
        val byId = kinds.associateBy { it.id }
        MyRecipesCatalog(
            recipes = recipes,
            kinds = kinds,
            home = home.code,
            homeNote = home.note,
            host = settings.destination?.let { Hosts.hostOf(it.url) ?: it.url },
            custom = MyRecipesCustom(
                senders = if (Edition.readsTexts && settings.texts.mode == Mode.PICKED) settings.texts.picked.size else 0,
                apps = if (settings.apps.mode == Mode.PICKED) settings.apps.picked.size else 0,
                allTexts = Edition.readsTexts && settings.texts.mode == Mode.ALL,
                allApps = settings.apps.mode == Mode.ALL,
            ),
            // Sending what was saved before is not built yet: a recipe sends what arrives from now on.
            pastToo = false,
            textsOff = Edition.readsTexts && settings.texts.mode == Mode.OFF,
            appsOff = settings.apps.mode == Mode.OFF,
            realCounts = { entry ->
                val kind = byId[entry.id]
                val loaded = book[entry.id]
                if (kind == null || loaded == null) 0 to 0 else liveUse(loaded.recipe, kind, null, entry).let { it.senders.size to it.apps.size }
            },
        )
    }
    val entries = remember(settings.recipes, kinds, numbers) {
        settings.recipes.mapNotNull { use ->
            val kind = kinds.firstOrNull { it.id == use.id } ?: return@mapNotNull null
            liveEntry(use, kind, sent = numbers.sent[use.id] ?: 0, ever = use.id in numbers.ever)
        }
    }

    val bank = rememberSaveable(saver = RecipeSettingsState.Saver) { RecipeSettingsState(picked = emptySet()) }
    val state = rememberSaveable(saver = MyRecipesState.Saver) {
        val kind = recipe?.let { id -> kinds.firstOrNull { it.id == id } }
        val used = entries.firstOrNull { it.id == recipe }
        val opens = kind != null && (view == MyRecipesView.New || view == MyRecipesView.Edit)
        val draft = if (opens) used ?: myRecipeStart(kind!!) else null
        if (draft != null && kind!!.isBank) bank.showMyRecipe(draft, kind)
        MyRecipesState(
            view = when {
                draft == null -> if (view == MyRecipesView.New || view == MyRecipesView.Edit) MyRecipesView.List else view
                used != null -> MyRecipesView.Edit
                else -> MyRecipesView.New
            },
            country = country,
            selected = "",
            from = MyRecipesView.List,
            mine = entries,
            draft = draft,
        )
    }
    state.store = remember(live, book, kinds) { LiveRecipesStore(live, book, kinds) }
    if (state.mine != entries) state.mine = entries
    MyRecipesViews(state, catalog, bank)
}

/** Adding, saving, removing and bringing back a recipe, in the person's settings. */
private class LiveRecipesStore(private val live: Live, private val book: Book, private val kinds: List<MyRecipeKind>) : MyRecipesStore {
    override fun put(entry: MyRecipeEntry, textsOn: Boolean, appsOn: Boolean, done: (changed: Boolean) -> Unit) {
        val recipe = book[entry.id]?.recipe ?: return
        val kind = kinds.firstOrNull { it.id == entry.id } ?: return
        live.scope.launch {
            var changed = false
            live.change { settings ->
                val use = liveUse(recipe, kind, settings.recipes.firstOrNull { it.id == entry.id }, entry)
                val next = putUse(settings, kind, use, textsOn = textsOn, appsOn = appsOn)
                changed = next != settings
                next
            }.join()
            done(changed)
        }
    }

    override fun remove(entry: MyRecipeEntry, done: (note: MyRecipesNote, undo: String) -> Unit) {
        live.scope.launch {
            var note: MyRecipesNote? = null
            var removed: RemovedRecipe? = null
            live.change { settings ->
                val index = settings.recipes.indexOfFirst { it.id == entry.id }
                if (index < 0) return@change settings
                val use = settings.recipes[index]
                val next = RecipeChoices.remove(settings, use.id)
                // What it read and is no longer sent, and what is still sent for another reason.
                val textsGo = use.senders.filter { Chooser.textChosen(settings, it) }
                val appsGo = use.apps.filter { Chooser.appChosen(settings, it) }
                val textsStay = textsGo.filter { Chooser.textChosen(next, it) }
                val appsStay = appsGo.filter { Chooser.appChosen(next, it) }
                note = MyRecipesNote(
                    kind = MyRecipesNoteKind.Removed,
                    id = use.id,
                    senders = textsGo.size - textsStay.size,
                    apps = appsGo.size - appsStay.size,
                    stillTexts = textsStay.isNotEmpty() && next.texts.mode == Mode.ALL,
                    stillApps = appsStay.isNotEmpty() && next.apps.mode == Mode.ALL,
                    stillShared = (textsStay.isNotEmpty() && next.texts.mode == Mode.PICKED) || (appsStay.isNotEmpty() && next.apps.mode == Mode.PICKED),
                )
                removed = RemovedRecipe(index, use, titles = settings.onlyTitles.keys.filter { it !in next.onlyTitles })
                next
            }.join()
            val said = note
            val gone = removed
            if (said != null && gone != null) done(said, StoreJson.encodeToString(RemovedRecipe.serializer(), gone))
        }
    }

    override fun undo(token: String, done: () -> Unit) {
        val removed = try {
            StoreJson.decodeFromString(RemovedRecipe.serializer(), token)
        } catch (e: IllegalArgumentException) {
            null
        }
        live.scope.launch {
            if (removed != null) {
                live.change { settings ->
                    if (settings.recipes.any { it.id == removed.use.id }) return@change settings
                    val recipes = settings.recipes.toMutableList().apply { add(removed.index.coerceIn(0, size), removed.use) }
                    // The chats of a messenger were still to be chosen: they are again.
                    var titles = settings.onlyTitles
                    for (app in removed.titles) if (app !in titles) titles = titles + (app to emptySet())
                    settings.copy(recipes = recipes, onlyTitles = titles)
                }.join()
            }
            done()
        }
    }
}
