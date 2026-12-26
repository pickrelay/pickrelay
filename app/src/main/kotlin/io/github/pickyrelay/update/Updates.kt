package io.github.pickyrelay.update

import io.github.pickyrelay.recipe.Book
import io.github.pickyrelay.recipe.Release
import kotlinx.coroutines.flow.StateFlow

/**
 * What the app knows and does about newer versions of itself (design §54, §55). Only the direct edition has it
 * (edition/EditionParts): an app from Google Play is updated by Google Play alone, so the Play edition holds no code
 * that looks for a version or leads to one.
 *
 * The app only tells. It never downloads or installs a version, and it shows no notification about one. The newest
 * version comes in the signed recipe list (contracts/list.md §2-2), so looking for it connects to no place the app
 * does not connect to anyway. Where a version is fetched from is written in the app, never in the list.
 */
interface Updates {
    /**
     * Where a new version is fetched from; null when this build names no place. Then nothing is told about versions:
     * there would be nowhere to send the person.
     */
    val place: UpdatePlace?

    /** Whether this build can look for a new version at all: it does when it downloads recipe lists. */
    val checks: Boolean

    /** Counts up when what [news] tells may have changed. */
    val changes: StateFlow<Int>

    /** What is known right now, given the recipe list in use. */
    fun news(book: Book): UpdateNews

    /**
     * Looks now, because the person asked ("check now"): the recipe list is downloaded once. False when no list
     * signed by the maintainer came.
     */
    suspend fun checkNow(): Boolean
}

/**
 * Where a new version is fetched from, by how this copy of the app was installed.
 *
 * @param store the name of the place on the button ("GitHub", "F-Droid"); a name, never translated
 * @param url the address the browser opens
 */
class UpdatePlace(val store: String, val url: String)

/**
 * @param newer the version to tell the person of; null when none newer than this app is known
 * @param checkedAt when a list signed by the maintainer last came; null when none came yet
 */
class UpdateNews(val newer: Release?, val checkedAt: Long?)
