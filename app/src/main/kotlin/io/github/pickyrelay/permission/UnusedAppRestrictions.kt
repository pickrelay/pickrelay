package io.github.pickyrelay.permission

import android.content.Context
import android.content.Intent
import androidx.core.content.IntentCompat
import androidx.core.content.PackageManagerCompat
import androidx.core.content.UnusedAppRestrictionsConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Unused app restrictions: Android 11+ (and Android 6 to 10 through Google Play services) removes the permissions
 * of an app that has not been used for a few months.
 * An app like this is normally left unopened for months after setup; if Android removes its permissions
 * in the meantime, it **stops silently**.
 * [restricted] tells whether the restriction is on, and [settingsIntent] leads to the screen that turns it off.
 */
object UnusedAppRestrictions {
    /** true = on (the permissions will be removed some day) · false = off (safe) · null = unknown. */
    suspend fun restricted(ctx: Context): Boolean? = withContext(Dispatchers.IO) {
        runCatching {
            when (PackageManagerCompat.getUnusedAppRestrictionsStatus(ctx).get(5, TimeUnit.SECONDS)) {
                UnusedAppRestrictionsConstants.DISABLED -> false
                UnusedAppRestrictionsConstants.API_30_BACKPORT,
                UnusedAppRestrictionsConstants.API_30,
                UnusedAppRestrictionsConstants.API_31,
                -> true
                else -> null
            }
        }.getOrNull()
    }

    /** The screen to turn it off (the unused-app setting, in App info on Android 11+), or null if not supported. */
    fun settingsIntent(ctx: Context): Intent? =
        runCatching { IntentCompat.createManageUnusedAppRestrictionsIntent(ctx, ctx.packageName) }.getOrNull()
}
