package com.printyuhuan.sillytavern

import android.app.Activity
import android.view.View
import android.view.WindowManager

object FullscreenMode {
    @Suppress("DEPRECATION")
    fun apply(activity: Activity) {
        runCatching {
            val window = activity.window
            window.setFlags(
                WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN,
            )
            window.decorView.systemUiVisibility = window.decorView.systemUiVisibility or
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        }
    }
}
