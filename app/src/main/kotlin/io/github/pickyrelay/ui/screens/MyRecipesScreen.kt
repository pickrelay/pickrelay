package io.github.pickyrelay.ui.screens

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.LocalWorld
import io.github.pickyrelay.app.MyRecipesView
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.fake.SampleRecipe
import io.github.pickyrelay.fake.SampleRecipes
import io.github.pickyrelay.fake.rememberSampleRecipes
import io.github.pickyrelay.ui.kit.count
import io.github.pickyrelay.ui.kit.t
import java.io.Serializable
import java.util.Locale

/** The country of this phone in the sample; the real app takes it from the SIM. */
internal const val MyRecipesHome = "KR"

/** The server of the sample, as the other screens show it. */
internal const val MyRecipesHost = "example.com"

/** What the person chose by hand in the sample: one sender and one app. */
internal const val MyRecipesCustomSenders = 1
internal const val MyRecipesCustomApps = 1

/** The recipe that fits notifications already saved on this phone. */
internal const val MyRecipesFitId = "order"

/** Banks of the sample whose app is read too while the bank recipe reads both texts and app notifications. */
private val MyRecipesBankApps = setOf("nh", "kb", "sh", "kk")

/**
 * What the screens know about a recipe besides its words: what it reads and from where.
 * The name and the description come from [SampleRecipes]: for a recipe of the design matched by country and English
 * name, for one of the real list by its id.
 *
 * @param country null for a recipe that works in every country
 * @param way 0 texts and app notifications, 1 texts only, 2 app notifications only
 * @param sources the apps or senders to choose from; a recipe with [banks] is chosen by its banks instead
 * @param chats the chats have to be chosen first, or every conversation would be sent
 * @param saved in the design: notifications of the first source that are already saved on this phone
 * @param banks the banks of a recipe with the settings of screen 2; empty when the [sources] are ticked one by one
 * @param labels for a recipe of the real list: its sources are named by sender ("sms:…") and app ("push:…"), and
 *   this is how each is shown
 * @param savedBy for a recipe of the real list: the notifications saved on this phone, by source
 */
internal data class MyRecipeKind(
    val id: String,
    val country: String?,
    val nameEn: String,
    val way: Int,
    val sources: List<String>,
    val chats: Boolean = false,
    val saved: Int = 0,
    val banks: List<SampleBank> = emptyList(),
    val labels: Map<String, String>? = null,
    val savedBy: Map<String, Int> = emptyMap(),
) {
    /** The bank recipe has the settings of screen 2 instead of a list of sources. */
    val isBank: Boolean get() = banks.isNotEmpty()

    /** A recipe of the real list, not one of the design. */
    val real: Boolean get() = labels != null

    fun label(source: String): String = labels?.get(source) ?: source

    /** Notifications of [source] that are already saved on this phone. */
    fun savedOf(source: String): Int = when {
        real -> savedBy[source] ?: 0
        source == sources.firstOrNull() -> saved
        else -> 0
    }

    /** The source the cards speak of: the one with the most saved notifications; null when nothing of it is saved. */
    val fit: String? get() = sources.filter { savedOf(it) > 0 }.maxByOrNull { savedOf(it) }
}

internal val MyRecipeKinds = listOf(
    MyRecipeKind("bank", "KR", "Bank transactions", 0, emptyList(), banks = SampleBanks),
    MyRecipeKind("card", "KR", "Card payments", 2, listOf("신한 SOL페이", "KB Pay", "현대카드", "디지로카", "하나Pay", "우리WON카드")),
    MyRecipeKind("order", "KR", "New store orders", 2, listOf("스마트스토어센터", "쿠팡 윙", "11번가 셀러오피스", "에이블리 내마켓관리", "메이크샵", "셀러박스"), saved = 64),
    MyRecipeKind("parcel", "KR", "Parcel deliveries", 0, listOf("CJ대한통운", "롯데택배", "한진택배", "우체국", "로젠택배")),
    MyRecipeKind("msg", null, "Messenger notifications", 2, listOf("카카오톡", "LINE", "WhatsApp", "Telegram", "Signal"), chats = true),
    MyRecipeKind("paypay", "JP", "PayPay money received", 2, listOf("PayPay")),
    MyRecipeKind("line", "JP", "LINE official accounts", 2, listOf("LINE"), chats = true),
    MyRecipeKind("inbank", "IN", "Bank transactions", 1, listOf("HDFC Bank", "ICICI Bank", "State Bank of India", "Axis Bank", "Kotak Mahindra Bank")),
    MyRecipeKind("upi", "IN", "UPI payments received", 2, listOf("Paytm for Business", "PhonePe Business", "Google Pay for Business", "BharatPe for Business", "BHIM SBI Pay")),
    MyRecipeKind("food", "IN", "New food orders", 2, listOf("Zomato Restaurant Partner", "Swiggy Partner App")),
    MyRecipeKind("mpesa", "KE", "M-PESA money received", 1, listOf("M-PESA")),
    MyRecipeKind("bkash", "BD", "bKash and Nagad money received", 1, listOf("bKash", "Nagad", "Rocket")),
    MyRecipeKind("pix", "BR", "Pix payments received", 2, listOf("Nu", "Itaú", "Inter", "Banco do Brasil", "Bradesco", "PicPay")),
    MyRecipeKind("qris", "ID", "QRIS payments received", 2, listOf("GoPay Merchant", "DANA Kasir", "Shopee Partner", "Livin’ Merchant", "BRImerchant")),
    MyRecipeKind("wechat", "CN", "WeChat Pay money received", 2, listOf("WeChat")),
    MyRecipeKind("alipay", "CN", "Alipay money received", 2, listOf("Alipay")),
    MyRecipeKind("banco", "CO", "Bancolombia transactions", 1, listOf("Bancolombia")),
    MyRecipeKind("yape", "PE", "Yape money received", 2, listOf("Yape")),
)

/**
 * What the person chose by hand, for the last line of the list.
 *
 * @param allTexts texts are set to "all": then there are no chosen senders to count; so with [allApps]
 */
internal data class MyRecipesCustom(val senders: Int, val apps: Int, val allTexts: Boolean = false, val allApps: Boolean = false) {
    val nothing: Boolean get() = senders == 0 && apps == 0 && !allTexts && !allApps
}

/**
 * What "my recipes" has to show, apart from the recipes in use: the recipes there are — in words ([recipes]) and in
 * what they read ([kinds]) — and what this phone is. The design's sample ([rememberMyRecipesSample]) or the real
 * recipe list and the person's settings (RecipesLive).
 *
 * @param home the country of this phone
 * @param homeNote how the country was found, as the list of countries says it
 * @param host the server everything goes to; null when there is none yet
 * @param pastToo notifications that are already saved can be sent too when a recipe is added (the question of
 *   screen 42)
 * @param textsOff texts are switched off, so a recipe that reads texts asks once whether to switch them on
 *   (docs/구상.md §13-1); so with [appsOff]
 * @param realCounts how many senders and apps a recipe in use reads, where the real settings know it
 */
@Stable
internal class MyRecipesCatalog(
    val recipes: SampleRecipes,
    val kinds: List<MyRecipeKind>,
    val home: String,
    @param:StringRes val homeNote: Int,
    val host: String?,
    val custom: MyRecipesCustom,
    val pastToo: Boolean,
    val textsOff: Boolean = false,
    val appsOff: Boolean = false,
    private val realCounts: ((MyRecipeEntry) -> Pair<Int, Int>)? = null,
) {
    /** The recipe with this id. One that is not on the list has nothing to read. */
    fun kind(id: String): MyRecipeKind = kinds.firstOrNull { it.id == id } ?: MyRecipeKind(id, null, id, 2, emptyList())

    fun kindOf(recipe: SampleRecipe): MyRecipeKind? {
        val real = recipe.real
        return if (real != null) kinds.firstOrNull { it.id == real.id } else kinds.firstOrNull { !it.real && it.country == recipe.country && it.nameEn == recipe.nameEn }
    }

    /** The words of a recipe. Null when this edition does not offer it. */
    fun recipe(kind: MyRecipeKind): SampleRecipe? =
        if (kind.real) recipes.byId(kind.id) else recipes.of(kind.country ?: home).firstOrNull { it.country == kind.country && it.nameEn == kind.nameEn }

    fun name(kind: MyRecipeKind, locale: Locale): String = recipe(kind)?.name(locale) ?: kind.nameEn

    /**
     * How many senders and apps a recipe in use reads — what is no longer sent once it is removed.
     * Where no texts are read it has no senders.
     */
    fun counts(entry: MyRecipeEntry): Pair<Int, Int> = realCounts?.invoke(entry) ?: myRecipeCounts(entry, kind(entry.id))

    /** A recipe that is not in use and fits notifications already saved on this phone: the first of the list. */
    fun fit(used: (String) -> Boolean): MyRecipeKind? = kinds.firstOrNull { it.fit != null && !used(it.id) && recipe(it) != null }
}

/** The recipes of the design, on the phone of the design. */
@Composable
internal fun rememberMyRecipesSample(): MyRecipesCatalog {
    val recipes = rememberSampleRecipes()
    return remember(recipes) {
        MyRecipesCatalog(
            recipes = recipes,
            kinds = MyRecipeKinds,
            home = MyRecipesHome,
            homeNote = R.string.country_sim,
            host = MyRecipesHost,
            custom = MyRecipesCustom(senders = if (Edition.readsTexts) MyRecipesCustomSenders else 0, apps = MyRecipesCustomApps),
            pastToo = true,
        )
    }
}

/**
 * A recipe in use, or one that is being set up.
 *
 * @param way the bank recipe only: 0 both, 1 texts only, 2 app notifications only
 * @param picked ids of the chosen banks, or the names of the chosen sources
 * @param flags the bank recipe only: 1 details, 2 original text, 4 each transaction once
 * @param sent how many were sent in the last 7 days
 * @param waiting earlier notifications that are being sent now
 * @param quiet it sent before, but nothing in the last 7 days: its bank may have changed the number or the app
 */
internal data class MyRecipeEntry(
    val id: String,
    val way: Int = 0,
    val picked: Set<String> = emptySet(),
    val flags: Int = 7,
    val sent: Int = 0,
    val waiting: Int = 0,
    val quiet: Boolean = false,
) : Serializable

internal enum class MyRecipesNoteKind { Added, Removed, Saved }

/**
 * What the list says after something was added, removed or saved.
 *
 * @param past earlier notifications that are sent too
 * @param senders what a removed recipe was reading and is no longer sent, with [apps]
 * @param stillTexts texts are set to "all", so the texts the removed recipe read are still sent; so with [stillApps]
 * @param stillShared some of what the removed recipe read is also read by another recipe or chosen by hand
 */
internal data class MyRecipesNote(
    val kind: MyRecipesNoteKind,
    val id: String = "",
    val past: Int = 0,
    val senders: Int = 0,
    val apps: Int = 0,
    val stillTexts: Boolean = false,
    val stillApps: Boolean = false,
    val stillShared: Boolean = false,
) : Serializable

/**
 * A question before a recipe is put in use: what it reads is switched off. Asked once, texts first (docs/구상.md §13-1).
 *
 * @param texts texts are off and the recipe reads some; so with [apps]
 * @param open the app whose chats are chosen once the recipe is in use (a messenger), if any
 * @param textsAnswered the question about texts is answered, with [textsOn]
 */
internal data class MyRecipesAsk(
    val entry: MyRecipeEntry,
    val texts: Boolean,
    val apps: Boolean,
    val open: String? = null,
    val textsAnswered: Boolean = false,
    val textsOn: Boolean = false,
) : Serializable {
    /** The question to show now is the one about texts. */
    val aboutTexts: Boolean get() = texts && !textsAnswered
}

/**
 * What the real app does where the design only acts: the recipes in use are part of what the person chose, and
 * adding, changing and removing one changes that (RecipesLive).
 */
internal interface MyRecipesStore {
    /**
     * Puts [entry] in use, new or changed. [textsOn], [appsOn]: the person said to switch on what was off.
     * [done] is called once it is stored, with whether anything changed.
     */
    fun put(entry: MyRecipeEntry, textsOn: Boolean, appsOn: Boolean, done: (changed: Boolean) -> Unit)

    /** Stops using [entry]. [done] gets what the list says about it, and what [undo] needs to bring it back. */
    fun remove(entry: MyRecipeEntry, done: (note: MyRecipesNote, undo: String) -> Unit)

    fun undo(token: String, done: () -> Unit)
}

/** The recipe the sample starts with: the bank recipe with two banks, 34 sent in the last 7 days. */
internal val MyRecipesFirst = MyRecipeEntry(id = "bank", picked = setOf("nh", "wr"), sent = 34)

/** The recipe of the design with this id. */
private fun sampleKind(id: String): MyRecipeKind = MyRecipeKinds.first { it.id == id }

/**
 * What the five views share: the recipes in use, the one being set up, and what the list has to say.
 * The choices of the bank recipe themselves live in a [RecipeSettingsState], as on screen 2.
 */
@Stable
internal class MyRecipesState(
    view: MyRecipesView,
    country: String = MyRecipesHome,
    selected: String = MyRecipesFitId,
    from: MyRecipesView = MyRecipesView.Add,
    mine: List<MyRecipeEntry> = listOf(MyRecipesFirst),
    old: List<MyRecipeEntry>? = null,
    draft: MyRecipeEntry? = when (view) {
        MyRecipesView.New -> myRecipeStart(sampleKind(MyRecipesFitId))
        MyRecipesView.Edit -> MyRecipesFirst
        else -> null
    },
    note: MyRecipesNote? = null,
    undoToken: String? = null,
    ask: MyRecipesAsk? = null,
) {
    var view by mutableStateOf(view)

    /** The country whose recipes the "add" view shows. */
    var country by mutableStateOf(country)

    /** The recipe chosen on the "add" view. */
    var selected by mutableStateOf(selected)

    /** Where "back" leads from a recipe that is being added. */
    var from by mutableStateOf(from)
    var mine by mutableStateOf(mine)

    /** The list before the last removal, for "undo". */
    var old by mutableStateOf(old)

    /** The recipe that is being added or changed. */
    var draft by mutableStateOf(draft)
    var note by mutableStateOf(note)

    /** In the real app: what brings back the recipe that was removed last. */
    var undoToken by mutableStateOf(undoToken)

    /** The question that is asked before the recipe being set up is put in use, if there is one. */
    var ask by mutableStateOf(ask)
        private set

    /** In the real app: the app whose chats are to be chosen now, on its own screen (a messenger that was just added). */
    var open by mutableStateOf<String?>(null)

    /** The real app behind the views; null on a stage, where the views only act. */
    var store: MyRecipesStore? = null

    fun used(id: String): Boolean = mine.any { it.id == id }

    /** Opens the settings of a recipe that is not in use yet. [from] is where "back" leads. */
    fun setUp(kind: MyRecipeKind, from: MyRecipesView, bank: RecipeSettingsState) {
        val entry = myRecipeStart(kind)
        if (kind.isBank) bank.showMyRecipe(entry, kind)
        draft = entry
        this.from = from
        note = null
        ask = null
        view = MyRecipesView.New
    }

    /** Opens the settings of a recipe in use. */
    fun edit(entry: MyRecipeEntry, kind: MyRecipeKind, bank: RecipeSettingsState) {
        if (kind.isBank) bank.showMyRecipe(entry, kind)
        draft = entry
        note = null
        ask = null
        view = MyRecipesView.Edit
    }

    /** Ticks or unticks a source of the recipe that is being set up. */
    fun toggle(source: String) {
        val now = draft ?: return
        draft = now.copy(picked = if (source in now.picked) now.picked - source else now.picked + source)
    }

    /**
     * "Add" or "save" was pressed for [entry]. When what it reads is switched off ([texts], [apps]), the person is
     * asked first whether to switch it on; else it is put in use at once.
     */
    fun commit(entry: MyRecipeEntry, texts: Boolean = false, apps: Boolean = false, open: String? = null) {
        if (texts || apps) ask = MyRecipesAsk(entry, texts = texts, apps = apps, open = open) else finish(entry, textsOn = false, appsOn = false, open = open)
    }

    /** The answer to [ask]: switch it on, or leave it off for now. The recipe is put in use either way. */
    fun answer(on: Boolean) {
        val now = ask ?: return
        when {
            now.aboutTexts && now.apps -> ask = now.copy(textsAnswered = true, textsOn = on)
            now.aboutTexts -> finish(now.entry, textsOn = on, appsOn = false, open = now.open)
            else -> finish(now.entry, textsOn = now.textsOn, appsOn = on, open = now.open)
        }
    }

    private fun finish(entry: MyRecipeEntry, textsOn: Boolean, appsOn: Boolean, open: String?) {
        ask = null
        if (view == MyRecipesView.Edit) save(entry, textsOn, appsOn) else add(entry, textsOn = textsOn, appsOn = appsOn, open = open)
    }

    /** Starts using [entry]. With [past], that many earlier notifications are sent as well. */
    fun add(entry: MyRecipeEntry, past: Int = 0, textsOn: Boolean = false, appsOn: Boolean = false, open: String? = null) {
        val store = store
        if (store == null) {
            keep(entry.copy(sent = 0, waiting = past), MyRecipesNote(MyRecipesNoteKind.Added, entry.id, past = past))
        } else {
            store.put(entry, textsOn, appsOn) {
                said(MyRecipesNote(MyRecipesNoteKind.Added, entry.id))
                this.open = open
            }
        }
    }

    /** Keeps the changes of a recipe in use. Nothing is said when nothing changed. */
    fun save(entry: MyRecipeEntry, textsOn: Boolean = false, appsOn: Boolean = false) {
        val store = store
        if (store == null) {
            val before = mine.firstOrNull { it.id == entry.id }
            keep(entry, if (entry == before) null else MyRecipesNote(MyRecipesNoteKind.Saved))
        } else {
            store.put(entry, textsOn, appsOn) { changed -> said(if (changed) MyRecipesNote(MyRecipesNoteKind.Saved) else null) }
        }
    }

    /**
     * Stops using a recipe at once; the list offers to undo it.
     *
     * @param counts the senders and apps a recipe in use reads, as the design counts them
     */
    fun remove(id: String, counts: (MyRecipeEntry) -> Pair<Int, Int>) {
        val entry = mine.firstOrNull { it.id == id } ?: return
        val store = store
        if (store == null) {
            val (senders, apps) = counts(entry)
            old = mine
            mine = mine.filter { it != entry }
            said(MyRecipesNote(MyRecipesNoteKind.Removed, id, senders = senders, apps = apps))
        } else {
            store.remove(entry) { note, undo ->
                undoToken = undo
                said(note)
            }
        }
    }

    fun undo() {
        val store = store
        if (store == null) {
            mine = old ?: mine
            note = null
        } else {
            val token = undoToken ?: return
            store.undo(token) {
                undoToken = null
                note = null
            }
        }
    }

    /** One view back. From a recipe that is being added, that is where the person came from. */
    fun back() {
        // Back from a question leaves the question, not the recipe.
        if (ask != null) {
            ask = null
            return
        }
        view = when (view) {
            MyRecipesView.Country -> MyRecipesView.Add
            MyRecipesView.New -> from
            else -> MyRecipesView.List
        }
    }

    private fun keep(entry: MyRecipeEntry, note: MyRecipesNote?) {
        mine = if (used(entry.id)) mine.map { if (it.id == entry.id) entry else it } else mine + entry
        said(note)
    }

    /** Back on the list, which says [note]. */
    private fun said(note: MyRecipesNote?) {
        this.note = note
        ask = null
        view = MyRecipesView.List
    }

    companion object {
        val Saver: Saver<MyRecipesState, Any> = Saver(
            save = {
                arrayListOf<Any?>(
                    it.view,
                    it.country,
                    it.selected,
                    it.from,
                    ArrayList(it.mine),
                    it.old?.let { old -> ArrayList(old) },
                    it.draft,
                    it.note,
                    it.undoToken,
                    it.ask,
                )
            },
            restore = { saved ->
                val list = saved as List<*>
                @Suppress("UNCHECKED_CAST")
                MyRecipesState(
                    view = list[0] as MyRecipesView,
                    country = list[1] as String,
                    selected = list[2] as String,
                    from = list[3] as MyRecipesView,
                    mine = list[4] as List<MyRecipeEntry>,
                    old = list[5] as List<MyRecipeEntry>?,
                    draft = list[6] as MyRecipeEntry?,
                    note = list[7] as MyRecipesNote?,
                    undoToken = list[8] as String?,
                    ask = list[9] as MyRecipesAsk?,
                )
            },
        )
    }
}

/**
 * Screens 39 to 43 — "My recipes": the recipes in use (39), adding one (40) after choosing a country (41),
 * setting up a new one (42), and changing or removing one in use (43). The five views share what was
 * added and removed, so they are one screen.
 *
 * @param view the view to start with; after that the person moves between the views here
 * @param recipe in the real app: the recipe whose settings [view] opens
 */
@Composable
fun MyRecipesScreen(view: MyRecipesView = MyRecipesView.List, recipe: String? = null) {
    val live = LocalWorld.current.live
    if (live != null) {
        MyRecipesLive(live, view, recipe)
        return
    }
    val state = rememberSaveable(saver = MyRecipesState.Saver) { MyRecipesState(view) }
    // The bank recipe is set up with the same parts as screen 2, so its choices are kept the same way.
    MyRecipesViews(state, rememberMyRecipesSample(), rememberRecipeSettingsState())
}

/** The five views of "my recipes", on what [catalog] has and [state] holds. */
@Composable
internal fun MyRecipesViews(state: MyRecipesState, catalog: MyRecipesCatalog, bank: RecipeSettingsState) {
    val nav = LocalNav.current

    // Back goes one view back first; from the list it leaves the screen.
    BackHandler(enabled = state.view != MyRecipesView.List || state.ask != null) { state.back() }
    // A messenger was added: its chats are chosen on the app's own screen, over the list.
    val open = state.open
    if (open != null) {
        LaunchedEffect(open) {
            state.open = null
            nav.go(Route.AppDetail(open))
        }
    }

    val draft = state.draft
    when {
        state.view == MyRecipesView.Add -> MyRecipesAddView(state, catalog, bank)
        state.view == MyRecipesView.Country -> CountryPicker(
            recipes = catalog.recipes,
            mine = catalog.home,
            mineNote = catalog.homeNote,
            selected = state.country,
            onBack = { state.back() },
            onPick = {
                state.country = it
                state.view = MyRecipesView.Add
            },
            onCustom = { nav.go(Route.Pick) },
        )
        draft != null && state.view != MyRecipesView.List -> MyRecipesSetupView(state, catalog, bank, draft)
        else -> MyRecipesListView(state, catalog, bank)
    }
}

/**
 * A recipe as it is when its settings open for the first time. In the design the bank recipe starts with two banks;
 * a real one with none, because nothing is read that the person did not choose. Any other recipe starts with its
 * source ticked when that is the only one, or the ones that have notifications saved on this phone.
 */
internal fun myRecipeStart(kind: MyRecipeKind): MyRecipeEntry = MyRecipeEntry(
    id = kind.id,
    way = if (kind.real && kind.isBank) myRecipeBankWay(kind) else 0,
    picked = when {
        kind.isBank -> if (kind.real) emptySet() else setOf("nh", "wr")
        kind.sources.size == 1 -> setOf(kind.sources.first())
        kind.real -> kind.sources.filterTo(LinkedHashSet()) { kind.savedOf(it) > 0 }
        kind.saved > 0 -> setOf(kind.sources.first())
        else -> emptySet()
    },
)

/** The way a real bank recipe starts with: both when its banks have texts and apps, else the one they have. */
internal fun myRecipeBankWay(kind: MyRecipeKind): Int = when {
    Edition.readsTexts && kind.banks.any { it.textsToo } && kind.banks.any { it.appsToo } -> 0
    Edition.readsTexts && kind.banks.any { it.textsToo } -> 1
    else -> 2
}

/** Shows [entry] in the settings of the bank recipe, with "what gets sent" closed. */
internal fun RecipeSettingsState.showMyRecipe(entry: MyRecipeEntry, kind: MyRecipeKind) {
    banks = kind.banks
    way = entry.way
    picked = entry.picked
    moreOpen = false
    sendDetails = entry.flags and 1 != 0
    sendOriginal = entry.flags and 2 != 0
    onlyOnce = entry.flags and 4 != 0
}

/** [entry] with what the settings of the bank recipe show now. */
internal fun RecipeSettingsState.toMyRecipe(entry: MyRecipeEntry): MyRecipeEntry = entry.copy(
    way = way,
    picked = picked,
    flags = (if (sendDetails) 1 else 0) or (if (sendOriginal) 2 else 0) or (if (onlyOnce) 4 else 0),
)

/** The banks a bank recipe reads: one that cannot be read the chosen way does not count. */
internal fun myRecipeBanks(entry: MyRecipeEntry, kind: MyRecipeKind): List<SampleBank> =
    kind.banks.filter { it.id in entry.picked && !(entry.way == 1 && !it.textsToo) && !(entry.way == 2 && !it.appsToo) }

/** What [entry] reads: 0 texts and app notifications, 1 texts only, 2 app notifications only (always, where no texts are read). */
internal fun myRecipeWay(entry: MyRecipeEntry, kind: MyRecipeKind): Int = when {
    !Edition.readsTexts -> 2
    kind.isBank -> entry.way
    // A real recipe is read the way of what the person ticked.
    kind.real -> {
        val texts = entry.picked.any { it.startsWith("sms:") }
        val apps = entry.picked.any { it.startsWith("push:") }
        if (texts && apps) 0 else if (texts) 1 else 2
    }
    else -> kind.way
}

/** How many senders and apps a recipe of the design reads while it is in use. */
internal fun myRecipeCounts(entry: MyRecipeEntry, kind: MyRecipeKind): Pair<Int, Int> {
    val way = if (kind.isBank) entry.way else kind.way
    val banks = myRecipeBanks(entry, kind)
    val chosen = if (kind.isBank) banks.size else kind.sources.count { it in entry.picked }
    val senders = when {
        !Edition.readsTexts || way == 2 -> 0
        kind.isBank -> banks.count { it.textsToo }
        else -> chosen
    }
    val apps = when {
        way == 1 -> 0
        // Without texts the apps of every bank are named, so those are counted.
        kind.isBank && !Edition.readsTexts -> banks.sumOf { it.apps.size }
        way == 2 -> chosen
        kind.isBank -> banks.count { it.id in MyRecipesBankApps }
        // Alerts that also come as texts arrive through one app.
        else -> 1
    }
    return senders to apps
}

/** What a recipe reads, in words: the names of its sources and whether texts, app notifications or both. */
@Composable
internal fun myRecipeReads(entry: MyRecipeEntry, kind: MyRecipeKind): String {
    val banks = myRecipeBanks(entry, kind)
    val names = when {
        !kind.isBank -> kind.sources.filter { it in entry.picked }.map { kind.label(it) }.distinct()
        banks.size == kind.banks.size -> listOf(t(R.string.recipe_banks_all))
        else -> banks.map { it.name }
    }
    val key = when (myRecipeWay(entry, kind)) {
        0 -> R.string.ready_reads_both
        1 -> R.string.ready_reads_texts
        else -> R.string.ready_reads_apps
    }
    return t(key, "names" to names.joinToString(", "))
}

/** Senders and apps as one text, such as "2 senders, 1 app"; a part that is zero is left out. */
@Composable
internal fun myRecipeSourcesText(senders: Int, apps: Int): String {
    val parts = ArrayList<String>(2)
    if (senders > 0) parts += count(R.plurals.common_senders, senders)
    if (apps > 0) parts += count(R.plurals.common_apps, apps)
    return parts.joinToString(", ")
}
