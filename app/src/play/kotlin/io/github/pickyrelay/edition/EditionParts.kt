package io.github.pickyrelay.edition

import android.content.Context
import android.content.Intent
import android.provider.Settings
import io.github.pickyrelay.update.Updates

/**
 * What only one of the two apps does. The Play edition leaves its updates to Google Play, and opens the phone's battery
 * list instead of asking right away (the direct ask is only for some kinds of apps on Play, design §45).
 * The direct edition has an object with the same name and the same functions in src/direct.
 */
object EditionParts {
    /**
     * Nothing: an app from Google Play is updated by Google Play alone, so this edition neither looks for a newer
     * version nor leads to one (design §55).
     */
    fun updates(context: Context): Updates? = null

    /** The daily download brought a recipe list. Nothing to note here: this edition tells of no versions. */
    fun listCame(context: Context, at: Long) = Unit

    /** Where to lift the battery limit for this app. */
    fun batteryIntent(context: Context): Intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
}
