package io.github.pickyrelay.core

import android.util.Log

/**
 * The app's log. It is given what happened and counts only: never the words of a text or a notification, a number,
 * a name, an address or a key. The message is built only when it is written.
 */
object L {
    private const val PREFIX = "PickyRelay."

    fun i(tag: String, message: () -> String) {
        runCatching { Log.i(PREFIX + tag, message()) }
    }

    fun w(tag: String, message: () -> String) {
        runCatching { Log.w(PREFIX + tag, message()) }
    }
}
