package io.github.pickyrelay.send

import kotlinx.serialization.Serializable

/**
 * How sending went lately, for the home screen and the destination screen (design §36). Kept on the phone only.
 *
 * @param failingSince since when nothing has reached the server; null while the last send worked
 */
@Serializable
data class SendStatus(
    val lastOkAt: Long? = null,
    val failingSince: Long? = null,
    val last: LastFail? = null,
)

/** How long nothing must have reached the server before the app says so (design §36). */
const val SERVER_STUCK_MS = 10 * 60_000L

/** What a server that takes nothing means for what the app says (design §36). */
enum class ServerTrouble {
    /** Sending works, or it has not failed for long enough, or nothing waits. */
    NONE,

    /** A server at home that cannot be reached from outside: nothing to fix, it is waited for. */
    AWAY,

    /** Nothing has reached the server for ten minutes, or never will ([Fail.PLAIN]), although something waits. */
    STUCK,
}

/**
 * Whether the server has taken nothing for so long that the person should know: the same answer for home and for the
 * quiet notification, which change together (design §25, §36).
 *
 * @param url the address of the server; null when the person uses the app without one
 * @param waiting how many alerts wait on the send list
 */
fun SendStatus.trouble(url: String?, waiting: Int, now: Long): ServerTrouble {
    val failure = last
    val since = failingSince
    if (url == null || failure == null || since == null || waiting <= 0) return ServerTrouble.NONE
    // Nothing will ever go to this address, however long one waits: said at once.
    if (failure.fail == Fail.PLAIN) return ServerTrouble.STUCK
    if (now - since < SERVER_STUCK_MS) return ServerTrouble.NONE
    // A home address that gave no answer at all: the phone is somewhere else. An answer with a code came from the server.
    return if (Hosts.isHome(Hosts.hostOf(url) ?: url) && failure.code == null) ServerTrouble.AWAY else ServerTrouble.STUCK
}

/** The last failure, with what the screens show about it. */
@Serializable
data class LastFail(
    val at: Long,
    val fail: Fail,
    val code: Int? = null,
    val said: String? = null,
    val waitedSec: Int? = null,
    val movedTo: String? = null,
)
