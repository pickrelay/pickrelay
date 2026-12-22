package io.github.pickrelay.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import io.github.pickrelay.R
import io.github.pickrelay.app.Edition
import io.github.pickrelay.app.LocalNav
import io.github.pickrelay.app.MyRecipesView
import io.github.pickrelay.app.Route
import io.github.pickrelay.fake.SampleRecipe
import io.github.pickrelay.fake.SampleRecipes
import io.github.pickrelay.fake.rememberSampleRecipes
import io.github.pickrelay.ui.kit.count
import io.github.pickrelay.ui.kit.t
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
 * What the sample knows about a recipe besides its words: what it reads and from where.
 * The name and the description come from [SampleRecipes], matched by country and English name.
 *
 * @param country null for a recipe that works in every country
 * @param way 0 texts and app notifications, 1 texts only, 2 app notifications only
 * @param sources the apps or senders to choose from; the bank recipe has its own list of banks
 * @param chats the chats have to be chosen first, or every conversation would be sent
 * @param saved notifications of the first source that are already saved on this phone
 */
internal data class MyRecipeKind(
    val id: String,
    val country: String?,
    val nameEn: String,
    val way: Int,
    val sources: List<String>,
    val chats: Boolean = false,
    val saved: Int = 0,
) {
    /** The bank recipe has the settings of screen 2 instead of a list of sources. */
    val isBank: Boolean get() = id == "bank"
}

internal val MyRecipeKinds = listOf(
    MyRecipeKind("bank", "KR", "Bank transactions", 0, emptyList()),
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
 * A recipe in use, or one that is being set up.
 *
 * @param way the bank recipe only: 0 both, 1 texts only, 2 app notifications only
 * @param picked ids of the chosen banks, or the names of the chosen sources
 * @param flags the bank recipe only: 1 details, 2 original text, 4 each transaction once
 * @param sent how many were sent in the last 7 days
 * @param waiting earlier notifications that are being sent now
 */
internal data class MyRecipeEntry(
    val id: String,
    val way: Int = 0,
    val picked: Set<String> = emptySet(),
    val flags: Int = 7,
    val sent: Int = 0,
    val waiting: Int = 0,
) : Serializable

internal enum class MyRecipesNoteKind { Added, Removed, Saved }

/**
 * What the list says after something was added, removed or saved.
 *
 * @param past earlier notifications that are sent too
 * @param senders what a removed recipe was reading, with [apps]
 */
internal data class MyRecipesNote(
    val kind: MyRecipesNoteKind,
    val id: String = "",
    val past: Int = 0,
    val senders: Int = 0,
    val apps: Int = 0,
) : Serializable

/** The recipe the sample starts with: the bank recipe with two banks, 34 sent in the last 7 days. */
internal val MyRecipesFirst = MyRecipeEntry(id = "bank", picked = setOf("nh", "wr"), sent = 34)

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
        MyRecipesView.New -> myRecipeStart(myRecipeKind(MyRecipesFitId))
        MyRecipesView.Edit -> MyRecipesFirst
        else -> null
    },
    note: MyRecipesNote? = null,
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

    fun used(id: String): Boolean = mine.any { it.id == id }

    /** Opens the settings of a recipe that is not in use yet. [from] is where "back" leads. */
    fun setUp(kind: MyRecipeKind, from: MyRecipesView, bank: RecipeSettingsState) {
        val entry = myRecipeStart(kind)
        if (kind.isBank) bank.showMyRecipe(entry)
        draft = entry
        this.from = from
        note = null
        view = MyRecipesView.New
    }

    /** Opens the settings of a recipe in use. */
    fun edit(entry: MyRecipeEntry, bank: RecipeSettingsState) {
        if (myRecipeKind(entry.id).isBank) bank.showMyRecipe(entry)
        draft = entry
        note = null
        view = MyRecipesView.Edit
    }

    /** Ticks or unticks a source of the recipe that is being set up. */
    fun toggle(source: String) {
        val now = draft ?: return
        draft = now.copy(picked = if (source in now.picked) now.picked - source else now.picked + source)
    }

    /** Starts using [entry]. With [past], that many earlier notifications are sent as well. */
    fun add(entry: MyRecipeEntry, past: Int = 0) {
        keep(entry.copy(sent = 0, waiting = past), MyRecipesNote(MyRecipesNoteKind.Added, entry.id, past = past))
    }

    /** Keeps the changes of a recipe in use. Nothing is said when nothing changed. */
    fun save(entry: MyRecipeEntry) {
        val before = mine.firstOrNull { it.id == entry.id }
        keep(entry, if (entry == before) null else MyRecipesNote(MyRecipesNoteKind.Saved))
    }

    /** Stops using a recipe at once; the list offers to undo it. */
    fun remove(id: String) {
        val entry = mine.firstOrNull { it.id == id } ?: return
        val (senders, apps) = myRecipeCounts(entry)
        old = mine
        mine = mine.filter { it != entry }
        note = MyRecipesNote(MyRecipesNoteKind.Removed, id, senders = senders, apps = apps)
        view = MyRecipesView.List
    }

    fun undo() {
        mine = old ?: mine
        note = null
    }

    /** One view back. From a recipe that is being added, that is where the person came from. */
    fun back() {
        view = when (view) {
            MyRecipesView.Country -> MyRecipesView.Add
            MyRecipesView.New -> from
            else -> MyRecipesView.List
        }
    }

    private fun keep(entry: MyRecipeEntry, note: MyRecipesNote?) {
        mine = if (used(entry.id)) mine.map { if (it.id == entry.id) entry else it } else mine + entry
        this.note = note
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
 */
@Composable
fun MyRecipesScreen(view: MyRecipesView = MyRecipesView.List) {
    val nav = LocalNav.current
    val recipes = rememberSampleRecipes()
    val state = rememberSaveable(saver = MyRecipesState.Saver) { MyRecipesState(view) }
    // The bank recipe is set up with the same parts as screen 2, so its choices are kept the same way.
    val bank = rememberRecipeSettingsState()

    // Back goes one view back first; from the list it leaves the screen.
    BackHandler(enabled = state.view != MyRecipesView.List) { state.back() }

    val draft = state.draft
    when {
        state.view == MyRecipesView.Add -> MyRecipesAddView(state, recipes, bank)
        state.view == MyRecipesView.Country -> CountryPicker(
            recipes = recipes,
            mine = MyRecipesHome,
            selected = state.country,
            onBack = { state.back() },
            onPick = {
                state.country = it
                state.view = MyRecipesView.Add
            },
            onCustom = { nav.go(Route.Pick) },
        )
        draft != null && state.view != MyRecipesView.List -> MyRecipesSetupView(state, recipes, bank, draft)
        else -> MyRecipesListView(state, recipes, bank)
    }
}

internal fun myRecipeKind(id: String): MyRecipeKind = MyRecipeKinds.firstOrNull { it.id == id } ?: MyRecipeKinds.first()

internal fun myRecipeKindOf(recipe: SampleRecipe): MyRecipeKind? =
    MyRecipeKinds.firstOrNull { it.country == recipe.country && it.nameEn == recipe.nameEn }

/** The words of a recipe. Null when this edition does not offer it. */
internal fun SampleRecipes.myRecipe(kind: MyRecipeKind): SampleRecipe? =
    of(kind.country ?: MyRecipesHome).firstOrNull { it.country == kind.country && it.nameEn == kind.nameEn }

internal fun SampleRecipes.myRecipeName(kind: MyRecipeKind, locale: Locale): String = myRecipe(kind)?.name(locale) ?: kind.nameEn

/**
 * A recipe as it is when its settings open for the first time: the bank recipe with two banks; any other
 * with its first source ticked when that is the only one, or the one with saved notifications.
 */
internal fun myRecipeStart(kind: MyRecipeKind): MyRecipeEntry = MyRecipeEntry(
    id = kind.id,
    picked = when {
        kind.isBank -> setOf("nh", "wr")
        kind.sources.size == 1 || kind.saved > 0 -> setOf(kind.sources.first())
        else -> emptySet()
    },
)

/** Shows [entry] in the settings of the bank recipe, with "what gets sent" closed. */
internal fun RecipeSettingsState.showMyRecipe(entry: MyRecipeEntry) {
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

/** The banks a bank recipe reads: one without text alerts does not count while only texts are read. */
internal fun myRecipeBanks(entry: MyRecipeEntry): List<SampleBank> =
    SampleBanks.filter { it.id in entry.picked && !(entry.way == 1 && !it.textsToo) }

/** What [entry] reads: 0 texts and app notifications, 1 texts only, 2 app notifications only (always, in the Play edition). */
internal fun myRecipeWay(entry: MyRecipeEntry): Int {
    val kind = myRecipeKind(entry.id)
    return when {
        Edition.isPlay -> 2
        kind.isBank -> entry.way
        else -> kind.way
    }
}

/**
 * How many senders and apps a recipe in use reads — what is no longer sent once it is removed.
 * The Play edition reads no texts, so there it has no senders.
 */
internal fun myRecipeCounts(entry: MyRecipeEntry): Pair<Int, Int> {
    val kind = myRecipeKind(entry.id)
    val way = if (kind.isBank) entry.way else kind.way
    val banks = myRecipeBanks(entry)
    val chosen = if (kind.isBank) banks.size else kind.sources.count { it in entry.picked }
    val senders = when {
        Edition.isPlay || way == 2 -> 0
        kind.isBank -> banks.count { it.textsToo }
        else -> chosen
    }
    val apps = when {
        way == 1 -> 0
        // The Play edition names the apps of every bank, so it counts those.
        kind.isBank && Edition.isPlay -> banks.sumOf { it.apps.size }
        way == 2 -> chosen
        kind.isBank -> banks.count { it.id in MyRecipesBankApps }
        // Alerts that also come as texts arrive through one app.
        else -> 1
    }
    return senders to apps
}

/** What a recipe reads, in words: the names of its sources and whether texts, app notifications or both. */
@Composable
internal fun myRecipeReads(entry: MyRecipeEntry): String {
    val kind = myRecipeKind(entry.id)
    val banks = myRecipeBanks(entry)
    val names = when {
        !kind.isBank -> kind.sources.filter { it in entry.picked }
        banks.size == SampleBanks.size -> listOf(t(R.string.recipe_banks_all))
        else -> banks.map { it.name }
    }
    val key = when (myRecipeWay(entry)) {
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
