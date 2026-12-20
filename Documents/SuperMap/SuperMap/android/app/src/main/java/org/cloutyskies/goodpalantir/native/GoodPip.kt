package org.cloutyskies.goodpalantir.native

import android.app.PictureInPictureParams
import androidx.activity.ComponentActivity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.util.Rational

/** Picture-in-Picture helpers shared by News videos and the webcam viewer. */
object GoodPip {
    @Volatile
    var inPip: Boolean = false

    fun enter(activity: ComponentActivity?, aspectWidth: Int = 16, aspectHeight: Int = 9): Boolean {
        if (activity == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        return try {
            activity.enterPictureInPictureMode(
                PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(aspectWidth.coerceAtLeast(1), aspectHeight.coerceAtLeast(1)))
                    .build()
            )
        } catch (_: Exception) {
            false
        }
    }
}

fun Context.findActivity(): ComponentActivity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is ComponentActivity) return current
        current = current.baseContext
    }
    return null
}
