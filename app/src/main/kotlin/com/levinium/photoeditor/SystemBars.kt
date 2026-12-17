package com.levinium.photoeditor

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.view.WindowInsets
import android.view.WindowManager
import kotlin.math.min

/**
 * Status and navigation bar heights in pixels on this device, measured in portrait
 * (the orientation screenshots are usually taken in), with the display's portrait width.
 */
data class SystemBarSizes(val statusBar: Int, val navBar: Int, val displayShortSide: Int) {

    /** Scales a bar height to a screenshot whose short side is [imageShortSide] pixels. */
    fun scaled(bar: Int, imageShortSide: Int): Float =
        if (displayShortSide <= 0) bar.toFloat() else bar * imageShortSide.toFloat() / displayShortSide

    companion object {
        fun measure(context: Context): SystemBarSizes {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val wm = context.getSystemService(WindowManager::class.java)
                val metrics = wm.maximumWindowMetrics
                val insets = metrics.windowInsets
                val status = insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars())
                val nav = insets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars())
                val bounds = metrics.bounds
                // In landscape a 3-button bar sits on a side; its thickness is the portrait height.
                val navSize = maxOf(nav.bottom, nav.left, nav.right)
                // The inset is exact; the status_bar_height resource can be taller than the drawn bar.
                val statusSize = status.top.takeIf { it > 0 } ?: resourceSize(context, "status_bar_height")
                return SystemBarSizes(statusSize, navSize, min(bounds.width(), bounds.height()))
            }
            val dm = context.resources.displayMetrics
            return SystemBarSizes(
                resourceSize(context, "status_bar_height"),
                resourceSize(context, "navigation_bar_height"),
                min(dm.widthPixels, dm.heightPixels),
            )
        }

        @SuppressLint("DiscouragedApi", "InternalInsetResource")
        private fun resourceSize(context: Context, name: String): Int {
            val id = context.resources.getIdentifier(name, "dimen", "android")
            return if (id > 0) context.resources.getDimensionPixelSize(id) else 0
        }
    }
}
