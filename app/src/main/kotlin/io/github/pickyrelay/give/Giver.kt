package io.github.pickyrelay.give

import io.github.pickyrelay.core.L
import io.github.pickyrelay.security.BoxUnavailable
import io.github.pickyrelay.store.JsonFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.security.SecureRandom

/**
 * What the person is about to post, exactly as the preview shows it.
 *
 * @param app the package name of the app; null for a text
 * @param label the app's name. For a text, whose sender it is: only the list on this phone says it, it is not posted
 * @param title the title after masking; null when the notification has none
 * @param text the words after masking
 * @param source when the phone got the notification it was made from; the list remembers it, so the same
 *   notification is not offered twice. It never leaves the phone
 * @param from the sender of a text, as it is posted; null for a notification
 */
data class Draft(
    val app: String?,
    val label: String,
    val country: String,
    val language: String,
    val title: String?,
    val text: String,
    val source: Long? = null,
    val from: String? = null,
)

/** Why nothing was posted. */
enum class GiveFail {
    /** The phone has no internet. */
    OFFLINE,

    /** The place did not take it now. */
    BUSY,

    /** The code was not approved while it worked. */
    LATE,
}

/** Where posting one contribution stands. */
sealed interface GiveState {
    /** Nothing is going on: the preview waits for a button. */
    data object Idle : GiveState

    data object Sending : GiveState

    /**
     * GitHub waits for the person to approve the app with [code].
     *
     * @param minutes how long the code works from when it was made
     */
    data class Code(val code: String, val minutes: Int) : GiveState

    data class Sent(val issue: Int) : GiveState

    data class Failed(val why: GiveFail) : GiveState
}

/**
 * Posts a contribution and remembers it in "my contributions". One at a time: while one is on its way, another is
 * not started. It goes on when the screen is left, so that coming back from the browser finds it where it is.
 *
 * @param place where this build's contributions go; asked each time
 * @param client talks to the relay and to GitHub; asked each time
 * @param given the list of "my contributions"
 * @param scope outlives the screens
 */
class Giver(
    private val place: () -> GivePlace,
    private val client: () -> GiveClient,
    private val given: () -> JsonFile<GivenList>,
    private val scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
    private val elapsed: () -> Long = { System.nanoTime() / 1_000_000 },
    private val random: SecureRandom = SecureRandom(),
) {
    private val current = MutableStateFlow<GiveState>(GiveState.Idle)
    private var job: Job? = null

    /** Goes up when the phone is told to forget everything: what was on its way then is not remembered. */
    @Volatile
    private var epoch = 0

    val state: StateFlow<GiveState> get() = current

    /** "Post without my name": through the relay. */
    fun post(draft: Draft) = start {
        val made = contribution(draft) ?: return@start GiveState.Failed(GiveFail.BUSY)
        val (contribution, secret) = made
        send(draft, secret, named = false) { client().post(place(), contribution) }
    }

    /**
     * "Post with my GitHub name": GitHub makes a code, the person approves the app with it in the browser, and the
     * app then opens the issue as that person. The token GitHub gives is used for that one request and dropped.
     */
    fun postNamed(draft: Draft) = start {
        val made = contribution(draft) ?: return@start GiveState.Failed(GiveFail.BUSY)
        val (contribution, secret) = made
        val place = place()
        val code = io { client().deviceCode(place) } ?: return@start failed(io { client().failed() })
        current.value = GiveState.Code(code.user, (code.lastsMs / 60_000).toInt().coerceAtLeast(1))
        val until = elapsed() + code.lastsMs
        var every = code.everyMs
        while (true) {
            delay(every)
            if (elapsed() >= until) return@start GiveState.Failed(GiveFail.LATE)
            when (val approval = io { client().approval(place, code) }) {
                is Approval.Yes -> {
                    current.value = GiveState.Sending
                    return@start send(draft, secret, named = true) { client().postNamed(place, approval.token, contribution) }
                }
                Approval.NotYet -> Unit
                Approval.Slower -> every += SLOWER_MS
                Approval.Late -> return@start GiveState.Failed(GiveFail.LATE)
                // The person said no on GitHub: back to the preview, with nothing to tell them.
                Approval.No -> return@start GiveState.Idle
                // While the person is in the browser the phone may lose its connection for a moment: asked again.
                Approval.Offline, Approval.Busy -> Unit
            }
        }
        @Suppress("UNREACHABLE_CODE")
        GiveState.Idle
    }

    /**
     * "Cancel" while the code waits, or leaving a result behind: back to the preview. A contribution that is being
     * posted this very moment is still posted and remembered: once it is public, the list must know it.
     */
    fun reset() {
        job?.cancel()
        job = null
        current.value = GiveState.Idle
    }

    /**
     * "Delete everything": as [reset], and what is being posted this very moment is not remembered either. The
     * person asked for a phone that remembers nothing.
     */
    fun forget() {
        epoch++
        reset()
    }

    /**
     * "Ask to remove it". The answer is remembered in the list; false when it could not be asked now.
     */
    suspend fun askRemoval(issue: Int): Boolean = withContext(NonCancellable) {
        try {
            val item = given().read().items.firstOrNull { it.issue == issue } ?: return@withContext false
            when (io { client().askRemoval(place(), item.issue, item.secret) }) {
                GiveResult.Asked -> given().update { list -> list.change(issue) { it.copy(removalAsked = true) } }
                GiveResult.Gone -> given().update { list -> list.change(issue) { it.copy(removalAsked = true, gone = true) } }
                else -> return@withContext false
            }
            true
        } catch (e: BoxUnavailable) {
            false
        } catch (e: IOException) {
            false
        }
    }

    private fun GivenList.change(issue: Int, how: (Given) -> Given): GivenList =
        copy(items = items.map { if (it.issue == issue) how(it) else it })

    private fun start(work: suspend () -> GiveState) {
        if (job?.isActive == true) return
        current.value = GiveState.Sending
        job = scope.launch {
            val result = try {
                work()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                L.w(TAG) { "not posted: ${e.javaClass.simpleName}" }
                GiveState.Failed(GiveFail.BUSY)
            }
            // Given up meanwhile (reset): the preview is already back, and stays.
            ensureActive()
            current.value = result
        }
    }

    /**
     * Posts and remembers as one step that is never given up half-way: a request that left the phone may have made
     * the contribution public, and then the list must hold its secret, or its removal could never be asked for.
     */
    private suspend fun send(draft: Draft, secret: String, named: Boolean, post: () -> GiveResult): GiveState {
        val started = epoch
        return withContext(NonCancellable) { finish(draft, secret, named, io(post), started) }
    }

    /**
     * The contribution of [draft] with a new removal secret; null when it is not one the relay would take. That
     * cannot happen with what the preview makes; it is checked all the same, so nothing else ever leaves.
     */
    private fun contribution(draft: Draft): Pair<Contribution, String>? {
        if (!place().takes) return null
        val secret = Contributions.newSecret(random)
        val contribution = Contribution(
            app = draft.app, label = draft.label.takeIf { draft.app != null }, from = draft.from, country = draft.country, language = draft.language,
            samples = listOf(Contribution.Sample(draft.title, draft.text)), removal = Contributions.markOf(secret),
        )
        val problem = Contributions.problem(contribution.toJson())
        if (problem != null) {
            L.w(TAG) { "not a contribution: $problem" }
            return null
        }
        return contribution to secret
    }

    private fun failed(result: GiveResult): GiveState =
        GiveState.Failed(if (result == GiveResult.Offline) GiveFail.OFFLINE else GiveFail.BUSY)

    /** Remembers what was posted. It is public from now on, so the list gets it even when the screen is gone. */
    private suspend fun finish(draft: Draft, secret: String, named: Boolean, result: GiveResult, started: Int): GiveState {
        val posted = result as? GiveResult.Posted ?: return failed(result)
        val item = Given(
            issue = posted.issue, at = now(), app = draft.app ?: draft.from.orEmpty(), name = draft.label, title = draft.title, text = draft.text,
            named = named, secret = secret, source = draft.source, from = draft.from,
        )
        try {
            // Asked under the lock of the file: "delete everything" and this never cross.
            given().update { list -> if (epoch != started) list else list.copy(items = listOf(item) + list.items.filter { it.issue != item.issue }) }
        } catch (e: BoxUnavailable) {
            L.w(TAG) { "posted, but not remembered: ${e.javaClass.simpleName}" }
        } catch (e: IOException) {
            L.w(TAG) { "posted, but not remembered: ${e.javaClass.simpleName}" }
        }
        return GiveState.Sent(posted.issue)
    }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    private companion object {
        const val TAG = "Giver"

        /** How much longer to wait between two questions when GitHub says the app asks too often. */
        const val SLOWER_MS = 5_000L
    }
}
