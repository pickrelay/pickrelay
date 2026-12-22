package io.github.pickrelay.ui.screens

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import io.github.pickrelay.app.DestinationStart
import io.github.pickrelay.fake.Samples
import io.github.pickrelay.send.Hosts

/** Why a test did not arrive. The design draws these three; the other reasons get their screens with the engine. */
internal enum class TestFailure { Address, Silent, Refused }

/** What is wrong with the address before anything is sent. */
internal enum class AddressProblem { Empty, Format }

/** A header to send along: its name and its value. */
internal typealias Header = Pair<String, String>

/** The destination as it was saved: what the edit screen compares with. */
internal data class SavedDestination(val url: String, val key: String, val headers: List<Header>)

/**
 * Everything the person does on the destination screen: the address, the secret key, the headers and the test.
 * The test is acted out here — nothing is sent while the app has no engine — in the order the design gives:
 * "sending" for a moment, then success, or "can't find that address" for the mistyped sample address.
 *
 * @param edit true when the screen is opened from Home to change a destination that is in use (44)
 */
@Stable
internal class DestinationState(val edit: Boolean, start: DestinationStart = DestinationStart.Plain) {
    var url by mutableStateOf(if (start == DestinationStart.WrongAddress) MistypedUrl else Samples.DESTINATION_URL)

    /** 0 nothing sent yet, 1 sending, 2 the server got it. */
    var phase by mutableIntStateOf(0)
    var failure by mutableStateOf(
        when (start) {
            DestinationStart.WrongAddress -> TestFailure.Address
            DestinationStart.NoAnswer -> TestFailure.Silent
            DestinationStart.Refused -> TestFailure.Refused
            else -> null
        },
    )
    var problem by mutableStateOf<AddressProblem?>(null)

    var guideOpen by mutableStateOf(false)
    var keyOpen by mutableStateOf(edit || start == DestinationStart.KeyOpen)
    var headersOpen by mutableStateOf(false)

    var key by mutableStateOf(if (edit || start == DestinationStart.Refused) Samples.SECRET_KEY else "")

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
    private var was by mutableStateOf(SavedDestination(url, key, headers))

    val changed: Boolean get() = edit && SavedDestination(url.trim(), key, headers) != was
    val keyTail: String get() = tailOf(key)
    val swapped: Boolean get() = key.isNotEmpty() && oldKey.isNotEmpty()
    val wiped: Boolean get() = key.isEmpty() && oldKey.isNotEmpty()

    /** An http:// address is allowed; the screen only says that it is not encrypted. */
    val unencrypted: Boolean get() = problem == null && PlainHttp.containsMatchIn(url)

    /** The server's name inside the address, shown large when it cannot be found. */
    val host: String get() = url.replace(Regex("^https?://"), "").substringBefore('/')

    /** The key the way a person reads it aloud: in groups of four. */
    val readableKey: String get() = if (GeneratedKey.matches(key)) key.chunked(4).joinToString(" ") else key

    /** Anything that changes what would be sent makes the last test result stale. */
    private fun clean() {
        phase = 0
        failure = null
        copied = false
        needKey = false
        saved = false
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
        key = if (previous == Samples.SECRET_KEY) Samples.SECOND_SECRET_KEY else Samples.SECRET_KEY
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
        if (name.isEmpty() || value.isEmpty()) {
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
        clean()
        problem = null
        url = address
        phase = 1
    }

    /** The answer to the test that [test] started. */
    fun finishTest() {
        if (phase != 1) return
        if (url.contains(MistypedName)) {
            phase = 0
            failure = TestFailure.Address
        } else {
            phase = 2
            failure = null
            keyOpen = false
            guideOpen = false
            headersOpen = false
        }
    }

    fun save() {
        clean()
        problem = null
        saved = true
        was = SavedDestination(url.trim(), key, headers)
        oldKey = ""
        keyOpen = false
        headersOpen = false
    }

    companion object {
        /** The sample address with two letters swapped: the test cannot find it. */
        private const val MistypedName = "exmaple"
        private const val MistypedUrl = "https://exmaple.com/hook"

        private val Scheme = Regex("^[a-z][a-z0-9+.-]*://", RegexOption.IGNORE_CASE)
        private val Origin = Regex("^https?://[^\\s/]+$")
        private val PlainHttp = Regex("^http://[^\\s/]")
        private val GeneratedKey = Regex("^[A-Z0-9]{16}$")

        /** An address inside the home or office (send/Hosts), or "localhost", the phone itself. */
        private fun homeAddress(address: String): Boolean = Hosts.hostOf(address)?.let { it == "localhost" || Hosts.isHome(it) } == true

        /** The end of a key, enough to tell two keys apart without showing either. */
        fun tailOf(key: String): String = if (key.length > 7) key.takeLast(4) else key.takeLast(1)

        // The key here is a sample. The real key will be kept encrypted and will not be put into saved state.
        val Saver: Saver<DestinationState, Any> = Saver(
            save = { s ->
                arrayListOf<Any>(
                    s.edit, s.url, s.phase, s.failure?.ordinal ?: -1, s.problem?.ordinal ?: -1,
                    s.guideOpen, s.keyOpen, s.headersOpen,
                    s.key, s.made, s.keyShown, s.copied, s.draft, s.needKey, s.oldKey,
                    ArrayList(s.headers.flatMap { listOf(it.first, it.second) }), s.headerName, s.headerValue, s.needHeader,
                    s.saved, s.was.url, s.was.key, ArrayList(s.was.headers.flatMap { listOf(it.first, it.second) }),
                )
            },
            restore = { saved ->
                val v = saved as List<*>
                DestinationState(edit = v[0] as Boolean).apply {
                    url = v[1] as String
                    // A test that was running when the screen went away did not finish.
                    phase = (v[2] as Int).let { if (it == 1) 0 else it }
                    failure = TestFailure.entries.getOrNull(v[3] as Int)
                    problem = AddressProblem.entries.getOrNull(v[4] as Int)
                    guideOpen = v[5] as Boolean
                    keyOpen = v[6] as Boolean
                    headersOpen = v[7] as Boolean
                    key = v[8] as String
                    made = v[9] as Boolean
                    keyShown = v[10] as Boolean
                    copied = v[11] as Boolean
                    draft = v[12] as String
                    needKey = v[13] as Boolean
                    oldKey = v[14] as String
                    headers = pairs(v[15])
                    headerName = v[16] as String
                    headerValue = v[17] as String
                    needHeader = v[18] as Boolean
                    this.saved = v[19] as Boolean
                    was = SavedDestination(v[20] as String, v[21] as String, pairs(v[22]))
                }
            },
        )

        private fun pairs(flat: Any?): List<Header> = (flat as List<*>).chunked(2).map { (it[0] as String) to (it[1] as String) }
    }
}
