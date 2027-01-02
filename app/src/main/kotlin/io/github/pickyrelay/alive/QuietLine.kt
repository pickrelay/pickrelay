package io.github.pickyrelay.alive

import android.content.Context
import androidx.annotation.StringRes
import io.github.pickyrelay.R
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.send.Fail
import io.github.pickyrelay.send.SERVER_STUCK_MS
import io.github.pickyrelay.send.SendStatus
import io.github.pickyrelay.send.ServerTrouble
import io.github.pickyrelay.send.trouble
import io.github.pickyrelay.ui.kit.fill
import io.github.pickyrelay.ui.screens.FailCodePlace
import io.github.pickyrelay.ui.screens.failCode
import io.github.pickyrelay.ui.screens.failTitleText
import io.github.pickyrelay.ui.screens.withoutServerText

/**
 * The one line of the quiet notification (design §25). It is always a text home shows too, so the two never say
 * different things; no new notification is ever put up for it, and nothing makes a sound.
 */
internal sealed interface QuietLine {
    /** The words in the language of [ctx], with the places of the text filled in. */
    fun words(ctx: Context): String

    /** A text that has nothing to fill in. */
    data class Plain(@param:StringRes val text: Int) : QuietLine {
        override fun words(ctx: Context): String = ctx.getString(text)
    }

    /** Why the server takes nothing: the title of the failure, as home and the history show it. */
    data class Failure(val fail: Fail, val code: Int?) : QuietLine {
        override fun words(ctx: Context): String =
            fill(ctx.getString(failTitleText(fail)), ctx.resources.configuration.locales[0], FailCodePlace to failCode(code))
    }

    /** A recipe in use would newly read [sources] senders or apps, and waits for the person's answer. */
    data class Asks(val sources: Int) : QuietLine {
        override fun words(ctx: Context): String =
            fill(ctx.resources.getQuantityString(R.plurals.home_update, sources), ctx.resources.configuration.locales[0], "n" to sources)
    }

    /**
     * What the line is decided from. All of it is on this phone: what the person chose, what Android allows right now,
     * how sending went lately, and the recipe list.
     *
     * @param missingTexts texts are to be read, the permission is off, and the first screens (which ask for it) are over
     * @param missingApps app notifications are to be read, the permission is off, and the first screens are over
     * @param status how sending went lately; null when it could not be read
     * @param waiting how many alerts wait on the send list
     * @param asks how many senders and apps the recipes in use would newly read (asked, never read by itself)
     */
    data class Facts(
        val settings: Settings,
        val missingTexts: Boolean = false,
        val missingApps: Boolean = false,
        val status: SendStatus? = null,
        val waiting: Int = 0,
        val asks: Int = 0,
        val now: Long = 0L,
    )

    companion object {
        /** The line while there is nothing the person should know first. */
        val USUAL: QuietLine = Plain(R.string.quiet_on)

        /**
         * The line for [facts] (design §25, and the note of `quiet_on` in the table of screen texts). Usually it says
         * that what the person chose is sent. When there is something to know first, it says what home says about it,
         * in this order:
         *
         * 1. a reading permission that is off;
         * 2. why the server has taken nothing for ten minutes, exactly while home is orange for it (design §36): not
         *    while sending is paused, when nothing is tried, and not for a server at home that is only waited for;
         * 3. a recipe that would read more;
         * 4. paused.
         *
         * Used without a server, it says that alerts are kept on this phone, or that nothing is sent when the person
         * turned keeping off too.
         */
        fun of(facts: Facts): QuietLine {
            val s = facts.settings
            val status = facts.status
            val failure = status?.last
            val stuck = !s.paused && status != null &&
                status.trouble(s.destination?.url, facts.waiting, facts.now) == ServerTrouble.STUCK
            return when {
                facts.missingTexts && facts.missingApps -> Plain(R.string.home_no_both)
                facts.missingApps -> Plain(R.string.home_no_apps)
                facts.missingTexts -> Plain(R.string.home_no_texts)
                stuck && failure != null -> Failure(failure.fail, failure.code)
                facts.asks > 0 -> Asks(facts.asks)
                s.paused -> Plain(R.string.home_paused)
                s.destination == null -> Plain(withoutServerText(s))
                else -> USUAL
            }
        }

        /**
         * When the line for [facts] changes by the clock alone: the moment the server will have taken nothing for ten
         * minutes. Null when no such moment lies ahead. (A change of anything else is followed as it happens.)
         */
        fun changesAt(facts: Facts): Long? {
            val s = facts.settings
            val status = facts.status ?: return null
            val since = status.failingSince ?: return null
            if (s.paused || s.destination == null || status.last == null || facts.waiting <= 0) return null
            return (since + SERVER_STUCK_MS).takeIf { it > facts.now }
        }
    }
}
