package com.levinium.photoeditor.render

import android.graphics.Bitmap
import androidx.core.graphics.scale
import com.levinium.photoeditor.model.AdjustOp
import com.levinium.photoeditor.model.Filter
import com.levinium.photoeditor.model.Geometry
import com.levinium.photoeditor.model.Op
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Smaller copies of the photo the editor works on while it shows changes. */
object Previews {

    /** [full] shrunk to at most [maxSide] on its long side, with the scale it was shrunk by. */
    fun shrink(full: Bitmap, maxSide: Int): Pair<Bitmap, Float> {
        val longest = max(full.width, full.height)
        if (longest <= maxSide) return full to 1f
        val s = maxSide.toFloat() / longest
        val w = max(1, (full.width * s).roundToInt())
        val h = max(1, (full.height * s).roundToInt())
        // Use the proxy's real scale, which rounding makes slightly different from s.
        return full.scale(w, h) to w.toFloat() / full.width
    }

    /** One small render per filter of [src], turned and cropped by [frameOps]. */
    fun filterThumbs(src: Bitmap, frameOps: List<Op>, maxSide: Int): Map<Filter, Bitmap> {
        val s = min(1f, maxSide.toFloat() / max(src.width, src.height))
        val tiny = src.scale(max(1, (src.width * s).roundToInt()), max(1, (src.height * s).roundToInt()))
        val g = Geometry(src.width, src.height, frameOps)
        val c = g.orientedCrop(frameOps)
        return Filter.entries.associateWith { f ->
            val full = Renderer.renderOriented(tiny, frameOps + AdjustOp(0, f), g, s, c)
            val l = (c.l * s).roundToInt().coerceIn(0, full.width - 1)
            val t = (c.t * s).roundToInt().coerceIn(0, full.height - 1)
            val w = (c.width * s).roundToInt().coerceIn(1, full.width - l)
            val h = (c.height * s).roundToInt().coerceIn(1, full.height - t)
            Bitmap.createBitmap(full, l, t, w, h)
        }
    }
}
