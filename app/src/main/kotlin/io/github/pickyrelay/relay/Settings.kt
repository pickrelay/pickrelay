package io.github.pickyrelay.relay

import kotlinx.serialization.Serializable

/**
 * What the person chose on this phone. It never leaves the phone, except in a settings file the person exports.
 * The key and the values of headers are stored wrapped (security/SecretBox).
 */
@Serializable
data class Settings(
    val texts: Reading = Reading(),
    val apps: Reading = Reading(),
    val keep: Keeping = Keeping(),
    /** Null when the person started without a server: chosen app notifications are then only kept on the phone. */
    val destination: Destination? = null,
    /** Sending stops; what comes in meanwhile waits on the phone and goes when sending is on again. */
    val paused: Boolean = false,
    /**
     * A newer recipe list is downloaded once a day (contracts/list.md §6). Off: the app goes on with the list it has
     * and connects nowhere for it.
     */
    val listAuto: Boolean = true,
    /** The recipes in use, in the order the person added them (docs/구상.md §13-1). */
    val recipes: List<RecipeUse> = emptyList(),
    /**
     * "Send only these notifications" of one app (screen 9): for a package name, the titles whose notifications are
     * sent. An app that is not named here sends all of its notifications; one named with no title sends none yet (a
     * messenger whose chats are still to be chosen).
     */
    val onlyTitles: Map<String, Set<String>> = emptyMap(),
    /**
     * "Send only these texts" of one sender (screen 14): for a sender, the kinds of its texts that are sent
     * ([TextKinds]). A sender that is not named here sends what the way it was chosen says: every text when the person
     * chose it by hand or sends all texts, and what the recipe wants when only a recipe reads it. A sender is named
     * once, however it is written ([kindsOf]).
     */
    val onlyKinds: Map<String, Set<String>> = emptyMap(),
) {
    /** The kinds chosen for [sender] ([onlyKinds]); null when the person chose none for it. */
    fun kindsOf(sender: String): Set<String>? =
        if (onlyKinds.isEmpty()) null else onlyKinds.entries.firstOrNull { Senders.same(sender, it.key) }?.value

    /** These settings with [kinds] chosen for [sender], or with no kinds chosen for it (null). */
    fun withKinds(sender: String, kinds: Set<String>?): Settings {
        val others = onlyKinds.filterKeys { !Senders.same(sender, it) }
        val next = if (kinds == null) others else others + (sender to kinds)
        return if (next == onlyKinds) this else copy(onlyKinds = next)
    }
}

/** Off, only the picked ones, or all of them but the skipped ones. */
@Serializable
enum class Mode { OFF, PICKED, ALL }

/**
 * Which texts or which app notifications are sent.
 *
 * @param picked with [Mode.PICKED]: senders (as the phone shows them) or package names
 * @param skipped with [Mode.ALL]: the ones left out
 */
@Serializable
data class Reading(
    val mode: Mode = Mode.OFF,
    val picked: Set<String> = emptySet(),
    val skipped: Set<String> = emptySet(),
)

/** What a recipe reads: texts and app notifications, or only one of them. */
@Serializable
enum class Way { BOTH, TEXTS, APPS }

/**
 * A recipe the person uses: what of it is read, and what is sent of what it reads.
 *
 * A recipe is a shortcut that fills the chosen lists (docs/구상.md §13-1). Its senders and apps are kept here, apart
 * from the ones chosen by hand, so that taking the recipe away takes away only what it brought. They are sent while
 * texts or app notifications are on ([Mode.PICKED]; with [Mode.ALL] everything goes anyway, and the recipe only adds
 * how it is read). Only what the person agreed to is in [senders] and [apps]: a newer recipe list never adds to them
 * by itself (recipe/RecipeChoices).
 *
 * @param rows the rows of the recipe (banks) the person chose; null for all of them, also the ones a newer list adds.
 *   A recipe without rows has none.
 * @param senders the senders of the recipe whose texts are read, as the recipe writes them
 * @param apps the package names of the recipe's apps whose notifications are read
 * @param declined senders ("sms:…") and apps ("push:…") of the chosen rows the person said no to: not read, and not
 *   asked about again
 * @param details what a rule took out of the text is sent (transaction.v1)
 * @param original the text as it arrived is sent. One of the two is always on; a text no rule could read goes as it
 *   arrived whatever this says, so that something is always sent.
 * @param once the same transaction that comes as a text and as an app notification is sent once
 */
@Serializable
data class RecipeUse(
    val id: String,
    val rows: Set<String>? = null,
    val way: Way = Way.BOTH,
    val senders: Set<String> = emptySet(),
    val apps: Set<String> = emptySet(),
    val declined: Set<String> = emptySet(),
    val details: Boolean = true,
    val original: Boolean = true,
    val once: Boolean = true,
) {
    companion object {
        private const val SENDER = "sms:"
        private const val APP = "push:"

        /** How [declined] writes the sender [from] of a recipe. */
        fun sender(from: String): String = SENDER + from

        /** How [declined] writes the app [pkg] of a recipe. */
        fun app(pkg: String): String = APP + pkg

        /** The sender an entry of [declined] names; null when it names an app. */
        fun senderOf(entry: String): String? = entry.takeIf { it.startsWith(SENDER) }?.removePrefix(SENDER)

        /** The app an entry of [declined] names; null when it names a sender. */
        fun appOf(entry: String): String? = entry.takeIf { it.startsWith(APP) }?.removePrefix(APP)
    }
}

/**
 * Keeping app notifications on this phone, sent or not: they can be looked at and picked later.
 *
 * @param days how long a kept notification stays; null keeps it until the person deletes it
 */
@Serializable
data class Keeping(
    val on: Boolean = false,
    val days: Int? = 7,
)

/**
 * The person's server.
 *
 * @param key the secret key that signs what is sent (contracts/signing.md), wrapped; null for no signature
 * @param headers headers sent as they were entered, the values wrapped
 */
@Serializable
data class Destination(
    val url: String,
    val key: String? = null,
    val headers: List<Header> = emptyList(),
) {
    companion object {
        /**
         * In the place of a wrapped key or header value: one belongs here, but it is not on this phone, because the
         * settings came from a file made without it (screens 20 · 21, move/Mover). It reads like a secret that can no
         * longer be unwrapped: nothing is sent until the person enters it again, and "send to" opens that part.
         */
        const val MISSING = ""
    }
}

@Serializable
data class Header(val name: String, val value: String)
