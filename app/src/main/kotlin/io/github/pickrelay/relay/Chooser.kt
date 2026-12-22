package io.github.pickrelay.relay

/** Where an alert came from. */
enum class Via { TEXT, APP }

/** Why an alert was not sent. */
enum class Skip {
    /** A text from a sender that was not chosen. Its words were not opened. */
    NOT_SENDER,

    /** A notification of an app that was not chosen. */
    NOT_APP,

    /** A notification of an app that was not chosen, whose words Android hid (seen because keeping is on). */
    HIDDEN,

    /** Nothing to send it to: the person started without a server. App notifications are kept if keeping is on. */
    NO_DESTINATION,

    /**
     * It waited on the list, but can never be read on this phone again (the key it was wrapped with is gone), so it
     * left the list unsent.
     */
    UNREADABLE,
}

/**
 * What happens to one alert.
 *
 * @param send it goes on the list to send
 * @param keep (app notifications) it is kept on this phone
 * @param skip why it was not sent; null when it is sent
 */
data class Decision(val send: Boolean, val keep: Boolean, val skip: Skip?)

/**
 * Decides what happens to a text or a notification, from what the person chose. Only the sender or the app is
 * needed: the words are opened after this, and only when the alert is sent or kept.
 */
object Chooser {
    /** Whether texts from [sender] are opened and sent. */
    fun textChosen(settings: Settings, sender: String): Boolean = chosen(settings.texts) { Senders.inList(sender, it) }

    /** Whether notifications of the app [pkg] are sent. */
    fun appChosen(settings: Settings, pkg: String): Boolean = chosen(settings.apps) { pkg in it }

    fun forText(settings: Settings, sender: String): Decision = when {
        !textChosen(settings, sender) -> Decision(send = false, keep = false, skip = Skip.NOT_SENDER)
        // A text stays in the phone's inbox: nothing to keep, it can still be sent once there is a server.
        settings.destination == null -> Decision(send = false, keep = false, skip = Skip.NO_DESTINATION)
        else -> Decision(send = true, keep = false, skip = null)
    }

    fun forApp(settings: Settings, pkg: String): Decision {
        val keep = settings.keep.on
        return when {
            !appChosen(settings, pkg) -> Decision(send = false, keep = keep, skip = Skip.NOT_APP)
            settings.destination == null -> Decision(send = false, keep = keep, skip = Skip.NO_DESTINATION)
            else -> Decision(send = true, keep = keep, skip = null)
        }
    }

    /** Whether any notification needs to be opened at all: one that may be sent, or keeping is on. */
    fun readsApps(settings: Settings): Boolean = settings.apps.mode != Mode.OFF || settings.keep.on

    private inline fun chosen(reading: Reading, inList: (Set<String>) -> Boolean): Boolean = when (reading.mode) {
        Mode.OFF -> false
        Mode.PICKED -> inList(reading.picked)
        Mode.ALL -> !inList(reading.skipped)
    }
}
