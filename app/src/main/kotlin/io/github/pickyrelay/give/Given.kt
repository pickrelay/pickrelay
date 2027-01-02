package io.github.pickyrelay.give

import kotlinx.serialization.Serializable

/**
 * A format this person contributed, as the phone remembers it. The list is on this phone only (stored wrapped: it
 * tells which apps the person has), and "delete everything" deletes it; what was posted stays public.
 *
 * @param issue the number of the public GitHub issue
 * @param at when it was posted
 * @param app the package name of the app; for a text its sender, the same as [from]
 * @param name the app's name as it was posted; for a text whose sender it is, as the phone showed it
 * @param title the title that was posted; null when the notification had none
 * @param text the words that were posted, hidden words as ○○○
 * @param named it was posted under the person's own GitHub name
 * @param secret the removal secret; only its mark is public (contracts/contribution.md §6)
 * @param removalAsked the person asked to have it removed
 * @param gone the relay said a maintainer already deleted the issue
 * @param source when the phone got the notification it was made from: that one is not offered again. Null for a text
 * @param from the sender of a text, as it was posted; null for a notification
 */
@Serializable
data class Given(
    val issue: Int,
    val at: Long,
    val app: String,
    val name: String,
    val title: String? = null,
    val text: String,
    val named: Boolean = false,
    val secret: String,
    val removalAsked: Boolean = false,
    val gone: Boolean = false,
    val source: Long? = null,
    val from: String? = null,
)

/** The newest first. */
@Serializable
data class GivenList(val items: List<Given> = emptyList())
