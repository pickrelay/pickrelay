package io.github.pickrelay.relay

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
)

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
)

@Serializable
data class Header(val name: String, val value: String)
