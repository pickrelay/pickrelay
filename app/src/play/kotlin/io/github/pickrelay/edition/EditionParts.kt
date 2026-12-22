package io.github.pickrelay.edition

import android.content.Context
import android.content.Intent
import android.provider.Settings

/**
 * What only one of the two apps does. The Play edition never reads texts, and opens the phone's battery list
 * instead of asking right away (the direct ask is only for some kinds of apps on Play, design §45).
 * The direct edition has an object with the same name and the same functions in src/direct.
 */
object EditionParts {
    /** The permissions texts need. None: this edition never reads texts. */
    val textPermissions: List<String> = emptyList()

    /** Starts or stops watching for new texts. Nothing to do here. */
    fun watchTexts(context: Context) = Unit

    /** Whether texts can be read. Never in this edition. */
    fun canReadTexts(context: Context): Boolean = false

    /** Where to lift the battery limit for this app. */
    fun batteryIntent(context: Context): Intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
}
