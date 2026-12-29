package io.github.pickyrelay.edition

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import io.github.pickyrelay.update.DirectUpdates
import io.github.pickyrelay.update.Updates

/**
 * What only one of the two apps does. This edition tells of its own newer versions, and asks right away to lift the
 * battery limit. The Play edition has an object with the same name and the same functions in src/play.
 */
object EditionParts {
    /**
     * What this edition knows and does about newer versions of itself (update/Updates): it tells of one on the About
     * screen and says where to get it.
     */
    fun updates(context: Context): Updates? = DirectUpdates(context)

    /** The daily download brought a recipe list signed by the maintainer: it also says what the newest version is. */
    fun listCame(context: Context, at: Long) = DirectUpdates.listCame(context, at)

    /**
     * Where to lift the battery limit for this app: Android's own question while the limit is on (the same effect as
     * "unrestricted" on many phones), the phone's battery list once it is off. A phone may have neither screen, so
     * the caller opens it with a fallback.
     */
    @SuppressLint("BatteryLife")
    fun batteryIntent(context: Context): Intent {
        val exempt = context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true
        return if (exempt) {
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        } else {
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", context.packageName, null))
        }
    }
}
