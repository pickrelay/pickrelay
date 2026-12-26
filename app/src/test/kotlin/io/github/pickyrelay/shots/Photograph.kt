package io.github.pickyrelay.shots

import android.app.Activity
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import org.robolectric.shadows.ShadowLooper

/**
 * A picture of what the window of [activity] shows, pixel for pixel. The test machine has no screen: the
 * window is drawn the way a phone draws it (see robolectric.pixelCopyRenderMode in the build file).
 */
fun photograph(activity: Activity): Bitmap {
    val view = activity.window.decorView
    val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
    var result = -1
    PixelCopy.request(activity.window, bitmap, { result = it }, Handler(Looper.getMainLooper()))
    ShadowLooper.idleMainLooper()
    check(result == PixelCopy.SUCCESS) { "Could not take the picture (PixelCopy result $result)" }
    return bitmap
}
