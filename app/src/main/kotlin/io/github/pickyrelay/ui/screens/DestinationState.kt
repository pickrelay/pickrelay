package io.github.pickyrelay.ui.screens

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import io.github.pickyrelay.app.DestinationStart
import io.github.pickyrelay.app.Live
import io.github.pickyrelay.fake.Samples
import io.github.pickyrelay.relay.Header as SentHeader
import io.github.pickyrelay.send.Fail
import io.github.pickyrelay.send.Hosts
import io.github.pickyrelay.send.LastFail
import io.github.pickyrelay.send.Signing
import io.github.pickyrelay.send.Tested
import io.github.pickyrelay.send.Webhook

/**
 * Why a test did not arrive, with what the server answered: one of the reasons of send/Webhook, each with its own
 * words (screen texts §3-5). The design draws three of them (36 · 37 · 38); the others look the same.
 *
 * @param code the server's answer; null when there was none
 * @param said the start of what the server wrote in its answer, shown as it came
 * @param waitedSec how long the app waited for an answer
 * @param movedTo the address the server said to send to instead
 */
internal data class TestFailure(
    val fail: Fail,
    val code: Int? = null,
    val said: String? = null,
    val waitedSec: Int? = null,
    val movedTo: String? = null,
)

/** What is wrong with the address before anything is sent. */
internal enum class AddressProblem {
    Empty,
    Format,

    /** http:// to a server outside the home ([Hosts.plainOutside]). */
    Plain,
}

/** A header to send along: its name and its value. */
internal typealias Header = Pair<String, String>

/** The destination as it was saved: what the edit screen compares with. */
internal data class SavedDestination(val url: String, val key: String, val headers: List<Header>)

/**
 * Everything the person does on the destination screen: the address, the secret key, the headers and the test.
 *
 * On a stage (the gallery, the pictures and the tests of the screens) it starts with the samples of the design and
 * the test is acted out, in the order the design gives: "sending" for a moment, then success ([finishTest]), or
 * "can't find that address" for the mistyped sample address. In the real app ([real]) it starts empty, takes the
 * saved server ([load]) and the answer of a real test ([finish]), and makes real keys.
 *
 * @param edit true when the screen is opened from Home to change a destination that is in use (44)
 * @param start the look of the design the stage opens in; the real app has no use for it
 */
@Stable
internal class DestinationState(val edit: Boolean, start: DestinationStart = DestinationStart.Plain, val real: Boolean = false) {
    var url by mutableStateOf(
        when {
            real -> ""
            start == DestinationStart.WrongAddress -> MistypedUrl
            start == DestinationStart.NotEncrypted -> PlainUrl
            else -> Samples.DESTINATION_URL
        },
    )

    /** 0 nothing sent yet, 1 sending, 2 the server got it. */
    var phase by mutableIntStateOf(0)
    var failure by mutableStateOf(
        when {
            real -> null
            start == DestinationStart.WrongAddress -> TestFailure(Fail.ADDRESS)
            start == DestinationStart.NoAnswer -> TestFailure(Fail.SILENT, waitedSec = SampleWaitSeconds)
            start == DestinationStart.Refused -> TestFailure(Fail.REFUSED, code = SampleRefusedCode, said = SampleRefusedWords)
            else -> null
        },
    )
    var problem by mutableStateOf(if (!real && start == DestinationStart.NotEncrypted) AddressProblem.Plain else null)

    /** How long the server took to answer the test that went through, in milliseconds. */
    var tookMs by mutableLongStateOf(SampleTookMs)

    /**
     * What the test that went through told about the key: true when the server refused the same test signed with a
     * wrong key, false when it took that one too, null when it told nothing (there is no key).
     */
    var keyChecked by mutableStateOf<Boolean?>(null)

    var guideOpen by mutableStateOf(false)
    var keyOpen by mutableStateOf(!real && (edit || start == DestinationStart.KeyOpen))
    var headersOpen by mutableStateOf(false)

    var key by mutableStateOf(if (!real && (edit || start == DestinationStart.Refused)) Samples.SECRET_KEY else "")

    /** The key in use was made here, not pasted. */
    var made by mutableStateOf(false)
    var keyShown by mutableStateOf(false)
    var copied by mutableStateOf(false)
    var draft by mutableStateOf("")
    var needKey by mutableStateOf(false)

    /** The key that was replaced or removed just now, kept for "undo". */
    var oldKey by mutableStateOf("")

    var headers by mutableStateOf(emptyList<Header>())
    var headerName by mutableStateOf("")
    var headerValue by mutableStateOf("")
    var needHeader by mutableStateOf(false)

    var saved by mutableStateOf(false)

    /** What was to be saved could not be stored: nothing has changed, and the person may press again. */
    var saveFailed by mutableStateOf(!real && start == DestinationStart.NotSaved)
        private set

    /** The real app is storing what the fields hold ([startStoring]). */
    private var storing = false

    /** On a stage that shows a failed save, the sample address is one that was typed over another. */
    private var was by mutableStateOf(SavedDestination(if (saveFailed) OlderUrl else url, key, headers))

    /** The real app: the saved server was put into the fields ([load]). Nothing to wait for on a stage. */
    var loaded by mutableStateOf(!real)
        private set

    /** The real app: whether a server is saved, and when it last got something (null when never, or not tested). */
    var hasServer by mutableStateOf(!real)
        private set
    var lastOkAt by mutableStateOf<Long?>(null)
        private set

    val changed: Boolean get() = edit && loaded && SavedDestination(url.trim(), key, headers) != was

    /** The server took the test, and also the one signed with a wrong key: it does not check the key. */
    val unchecked: Boolean get() = phase == 2 && keyChecked == false
    val keyTail: String get() = tailOf(key)
    val swapped: Boolean get() = key.isNotEmpty() && oldKey.isNotEmpty()
    val wiped: Boolean get() = key.isEmpty() && oldKey.isNotEmpty()

    /** An http:// address: the screen says that it is not encrypted, and that it is for a server at home only. */
    val unencrypted: Boolean get() = problem == null && PlainHttp.containsMatchIn(url)

    /** The server's name inside the address, shown large when it cannot be found. */
    val host: String get() = url.replace(Regex("^https?://"), "").substringBefore('/')

    /** The key the way a person reads it aloud: in groups of four. */
    val readableKey: String get() = if (GeneratedKey.matches(key)) key.chunked(4).joinToString(" ") else key

    /** Anything that changes what would be sent makes the last test result stale, and what was said about saving. */
    private fun clean() {
        phase = 0
        failure = null
        keyChecked = null
        copied = false
        needKey = false
        saved = false
        saveFailed = false
        storing = false
    }

    /**
     * The real app: puts the saved server into the fields, once, before the person changes anything.
     *
     * @param server the saved server; null when there is none
     * @param failing why nothing reaches it just now, shown the way a failed test is (design §36); null when it works
     * @param lastOkAt when it last got something
     */
    fun load(server: Live.Server?, failing: LastFail?, lastOkAt: Long?) {
        if (loaded) return
        if (server != null) {
            url = server.url
            key = server.key
            headers = server.headers
            // A key or a header that can no longer be read on this phone must be entered again: its part opens.
            if (server.keyLost) {
                keyOpen = true
                needKey = true
            }
            if (server.headersLost) {
                headersOpen = true
                needHeader = true
            }
            // Saved by a build that still sent there, or taken from a settings file: said at once, not after a test.
            if (Hosts.plainOutside(server.url)) {
                problem = AddressProblem.Plain
            } else if (edit && failing != null) {
                failure = TestFailure(failing.fail, failing.code, failing.said, failing.waitedSec, failing.movedTo)
            }
        }
        hasServer = server != null
        this.lastOkAt = lastOkAt
        was = SavedDestination(url.trim(), key, headers)
        loaded = true
    }

    fun typeUrl(value: String) {
        clean()
        problem = null
        // The field shows a long address on several lines, but an address never has a line break in it.
        url = value.filterNot { it == '\n' || it == '\r' }
    }

    fun putKey() {
        val value = draft.trim()
        if (value.isEmpty()) {
            needKey = true
            return
        }
        clean()
        key = value
        made = false
        draft = ""
        oldKey = ""
        keyShown = false
    }

    fun makeKey() {
        val previous = key
        clean()
        key = when {
            real -> Signing.newKey()
            previous == Samples.SECRET_KEY -> Samples.SECOND_SECRET_KEY
            else -> Samples.SECRET_KEY
        }
        made = true
        draft = ""
        oldKey = previous
    }

    fun dropKey() {
        val previous = key
        clean()
        key = ""
        oldKey = previous
        keyShown = false
    }

    fun undoKey() {
        val previous = oldKey
        clean()
        key = previous
        made = false
        oldKey = ""
    }

    fun putHeader() {
        val name = headerName.trim()
        val value = headerValue.trim()
        // Both are needed, and a name or a value that HTTP cannot carry would make every send fail.
        if (name.isEmpty() || value.isEmpty() || !sendable(name, value)) {
            needHeader = true
            return
        }
        clean()
        headers = headers.filterNot { it.first == name } + (name to value)
        headerName = ""
        headerValue = ""
    }

    fun dropHeader(index: Int) {
        clean()
        headers = headers.filterIndexed { i, _ -> i != index }
    }

    /** Checks the address and, when it can be an address, starts the test. */
    fun test() {
        if (phase == 1) return
        var address = url.trim()
        if (address.isEmpty()) {
            clean()
            problem = AddressProblem.Empty
            return
        }
        // An address without "https://" gets it; an address inside the home, or on the phone itself, gets "http://".
        if (!Scheme.containsMatchIn(address)) address = (if (homeAddress(address)) "http://" else "https://") + address
        val origin = address.split('/').take(3).joinToString("/")
        if (!Origin.matches(origin) || address.any { it.isWhitespace() }) {
            clean()
            problem = AddressProblem.Format
            return
        }
        url = address
        if (!mayBeUsed()) return
        clean()
        problem = null
        phase = 1
    }

    /**
     * Whether the address may be tested and saved: not when it is http:// to a server outside the home. Then the
     * screen says so under the address.
     */
    fun mayBeUsed(): Boolean {
        if (!Hosts.plainOutside(url)) return true
        clean()
        problem = AddressProblem.Plain
        return false
    }

    /** On a stage: the acted answer to the test that [test] started. */
    fun finishTest() {
        if (phase != 1) return
        if (url.contains(MistypedName)) {
            phase = 0
            failure = TestFailure(Fail.ADDRESS)
        } else {
            arrived(SampleTookMs, if (key.isNotEmpty()) true else null)
        }
    }

    /** The real app: the answer to the test that [test] started. */
    fun finish(result: Tested) {
        if (phase != 1) return
        when (result) {
            is Tested.Ok -> arrived(result.tookMs, result.checksKey)
            is Tested.Failed -> {
                phase = 0
                val why = result.why
                when (why.fail) {
                    // Not an address after all: said under the address, as before a test.
                    Fail.FORMAT -> problem = AddressProblem.Format
                    Fail.PLAIN -> problem = AddressProblem.Plain
                    // A header that cannot be sent: said where the headers are entered.
                    Fail.HEADER -> {
                        headersOpen = true
                        needHeader = true
                    }
                    else -> failure = TestFailure(why.fail, why.code, why.said, why.waitedSec, why.movedTo)
                }
            }
        }
    }

    private fun arrived(took: Long, checked: Boolean?) {
        phase = 2
        failure = null
        tookMs = took
        keyChecked = checked
        keyOpen = false
        guideOpen = false
        headersOpen = false
    }

    /** The server said to send to another address ([TestFailure.movedTo]): the person takes it. */
    fun useMoved() {
        val to = failure?.movedTo ?: return
        typeUrl(to)
    }

    /** The real app begins to store what the fields hold. False while it does so already: pressing twice is pressing once. */
    fun startStoring(): Boolean {
        if (storing) return false
        storing = true
        saveFailed = false
        return true
    }

    /**
     * The real app: whether what [startStoring] began was [stored].
     *
     * @return true when the screen may go on. Not when it failed, and not when something was changed meanwhile: what the
     *   fields hold is then not what was stored
     */
    fun endStoring(stored: Boolean): Boolean {
        if (!storing) return false
        storing = false
        saveFailed = !stored
        return stored
    }

    /** What the fields hold is stored now (on a stage: acted). */
    fun save() {
        val now = SavedDestination(url.trim(), key, headers)
        // The line under the title tells the same as home will (app/Live.saveServer): the server just got the test, or
        // nothing is known about another server yet.
        if (phase == 2) lastOkAt = System.currentTimeMillis() else if (now != was) lastOkAt = null
        clean()
        problem = null
        saved = true
        was = now
        hasServer = url.isNotBlank()
        oldKey = ""
        keyOpen = false
        headersOpen = false
    }

    companion object {
        /** The sample address with two letters swapped: the test cannot find it. */
        private const val MistypedName = "exmaple"
        private const val MistypedUrl = "https://exmaple.com/hook"

        /** The sample address without encryption. */
        private const val PlainUrl = "http://example.com/hook"

        /** The address that was saved before, where the design's own could not be saved. */
        private const val OlderUrl = "https://example.com/old"

        /** The samples of the design: how long the acted test takes, and what the failures it draws tell. */
        private const val SampleTookMs = 300L
        private const val SampleWaitSeconds = 10
        private const val SampleRefusedCode = 401
        private const val SampleRefusedWords = "invalid signature"

        /** Whether HTTP can carry a header with this name and value (send/Webhook). */
        private fun sendable(name: String, value: String): Boolean =
            Webhook.headers("0", 0L, null, listOf(SentHeader(name, value))) != null

        private val Scheme = Regex("^[a-z][a-z0-9+.-]*://", RegexOption.IGNORE_CASE)
        private val Origin = Regex("^https?://[^\\s/]+$")
        private val PlainHttp = Regex("^http://[^\\s/]")
        private val GeneratedKey = Regex("^[A-Z0-9]{16}$")

        /** An address inside the home or office (send/Hosts), or "localhost", the phone itself. */
        private fun homeAddress(address: String): Boolean = Hosts.hostOf(address)?.let { Hosts.isPhone(it) || Hosts.isHome(it) } == true

        /** The end of a key, enough to tell two keys apart without showing either. */
        fun tailOf(key: String): String = if (key.length > 7) key.takeLast(4) else key.takeLast(1)

        /**
         * How the screen comes back after the phone was turned, or from under another screen.
         *
         * On a stage everything is saved: the key there is a sample. In the real app ([memory] given) the key, the
         * values of the headers and what is typed into their fields never go into saved state: they stay in the app's
         * memory ([Live.memory]). When Android ended the app meanwhile they are gone, and the screen takes the saved
         * server again.
         */
        fun saver(memory: MutableMap<String, Any>?): Saver<DestinationState, Any> = Saver(
            save = { s ->
                val real = memory != null
                if (real) {
                    memory[slot(s.edit)] = Secrets(
                        s.key, s.oldKey, s.draft, s.headers.map { it.second }, s.headerValue, s.was.key, s.was.headers.map { it.second },
                    )
                }
                fun secret(value: String) = if (real) "" else value
                fun flat(headers: List<Header>) = ArrayList(headers.flatMap { listOf(it.first, secret(it.second)) })
                val f = s.failure
                arrayListOf<Any?>(
                    s.edit, s.url, s.phase, f?.fail?.ordinal ?: -1, s.problem?.ordinal ?: -1,
                    s.guideOpen, s.keyOpen, s.headersOpen,
                    secret(s.key), s.made, s.keyShown, s.copied, secret(s.draft), s.needKey, secret(s.oldKey),
                    flat(s.headers), s.headerName, secret(s.headerValue), s.needHeader,
                    s.saved, s.was.url, secret(s.was.key), flat(s.was.headers),
                    f?.code, f?.said, f?.waitedSec, f?.movedTo, s.tookMs, s.keyChecked,
                    real, s.loaded, s.hasServer, s.lastOkAt, s.saveFailed,
                )
            },
            restore = { saved ->
                val v = saved as List<*>
                val real = v[29] as Boolean
                val edit = v[0] as Boolean
                val secrets = if (real) memory?.get(slot(edit)) as? Secrets else null
                DestinationState(edit = edit, real = real).apply {
                    // The real app without its secrets (Android ended the app meanwhile) starts from the saved server.
                    if (real && secrets == null) return@apply
                    url = v[1] as String
                    // A test that was running when the screen went away did not finish.
                    phase = (v[2] as Int).let { if (it == 1) 0 else it }
                    failure = Fail.entries.getOrNull(v[3] as Int)?.let { TestFailure(it, v[23] as Int?, v[24] as String?, v[25] as Int?, v[26] as String?) }
                    problem = AddressProblem.entries.getOrNull(v[4] as Int)
                    guideOpen = v[5] as Boolean
                    keyOpen = v[6] as Boolean
                    headersOpen = v[7] as Boolean
                    key = secrets?.key ?: v[8] as String
                    made = v[9] as Boolean
                    keyShown = v[10] as Boolean
                    copied = v[11] as Boolean
                    draft = secrets?.draft ?: v[12] as String
                    needKey = v[13] as Boolean
                    oldKey = secrets?.oldKey ?: v[14] as String
                    headers = pairs(v[15], secrets?.headerValues)
                    headerName = v[16] as String
                    headerValue = secrets?.headerValue ?: v[17] as String
                    needHeader = v[18] as Boolean
                    this.saved = v[19] as Boolean
                    was = SavedDestination(v[20] as String, secrets?.wasKey ?: v[21] as String, pairs(v[22], secrets?.wasHeaderValues))
                    tookMs = v[27] as Long
                    keyChecked = v[28] as Boolean?
                    loaded = v[30] as Boolean
                    hasServer = v[31] as Boolean
                    lastOkAt = v[32] as Long?
                    // Android may give back what an older version of the app saved: that one had no such value.
                    saveFailed = v.getOrNull(33) == true
                }
            },
        )

        /** What the real app keeps in memory instead of saved state. */
        private class Secrets(
            val key: String,
            val oldKey: String,
            val draft: String,
            val headerValues: List<String>,
            val headerValue: String,
            val wasKey: String,
            val wasHeaderValues: List<String>,
        )

        private fun slot(edit: Boolean) = if (edit) "destination-edit" else "destination"

        /** The headers from their saved names, with the [values] kept in memory when there are any. */
        private fun pairs(flat: Any?, values: List<String>? = null): List<Header> =
            (flat as List<*>).chunked(2).mapIndexed { i, it -> (it[0] as String) to (values?.getOrNull(i) ?: it[1] as String) }
    }
}
