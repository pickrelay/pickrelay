package io.github.pickyrelay.send

import android.content.Context
import androidx.core.content.edit

/**
 * How often the app connected to each of the places it talks to, day by day, for the screen that tells it
 * ("where this app connects", design §19). A request is counted when it is made, whether or not it gets an answer.
 *
 * Only a number for each day and place is kept, for a little over a week: never the address, and nothing of what
 * was sent. It is not deleted with "delete everything": what the app did in the last days stays true.
 */
object ConnectionLog {
    /** The only places the app connects to. */
    enum class Place {
        /** The server the person entered: what they chose goes there, and the test of the "send to" screen. */
        SERVER,

        /** Where contributions go: the relay of this build (give/GiveClient). */
        GIVE,

        /** Where the list of recipes is downloaded from (recipe/ListFetch). */
        RECIPES,

        /**
         * GitHub itself, only for a person who posts a contribution under their own GitHub name (give/GiveClient).
         * The screen shows this place to nobody else (docs/화면-설계.md §4, 9).
         */
        GITHUB,
    }

    /** One more connection to [place], now. */
    fun count(context: Context, place: Place, now: Long = System.currentTimeMillis()) = synchronized(this) {
        val store = store(context)
        val today = now / DAY_MS
        val key = key(place, today)
        store.edit {
            putInt(key, store.getInt(key, 0) + 1)
            // Days that no screen counts any more are forgotten.
            for (old in store.all.keys) {
                val day = old.substringAfter(SEPARATOR, "").toLongOrNull() ?: continue
                if (day < today - KEPT_DAYS || day > today + 1) remove(old)
            }
        }
    }

    /** How often the app connected to [place] in the last [days] days, today included. */
    fun lately(context: Context, place: Place, days: Int = DAYS, now: Long = System.currentTimeMillis()): Int = synchronized(this) {
        val store = store(context)
        val today = now / DAY_MS
        (0 until days).sumOf { back -> store.getInt(key(place, today - back), 0) }
    }

    private fun store(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun key(place: Place, day: Long): String = place.name + SEPARATOR + day

    /** The days the screen counts. */
    const val DAYS = 7

    private const val KEPT_DAYS = DAYS + 2
    private const val DAY_MS = 24L * 60 * 60 * 1000
    private const val SEPARATOR = "."
    private const val FILE = "connections"
}
