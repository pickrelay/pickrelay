package io.github.pickyrelay.ui.permission

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat

/**
 * Runtime permission request flow, for a button that turns a permission on.
 * Shows the permission dialog. If the denial is permanent ("Don't ask again"), opens App info for this app.
 * It reports no result: the screen should re-read the permission state on ON_RESUME, when the user comes back.
 */
@Composable
fun rememberPermissionGrantAction(permissions: List<String>): () -> Unit {
    val ctx = LocalContext.current
    val activity = ctx as? Activity
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val denied = result.filterValues { !it }.keys
        val permanentlyDenied = activity != null && denied.isNotEmpty() &&
            denied.none { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }
        if (permanentlyDenied) {
            runCatching {
                ctx.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }
    return { launcher.launch(permissions.toTypedArray()) }
}
