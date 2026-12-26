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
