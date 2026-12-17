package com.levinium.photoeditor.detect

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.core.graphics.createBitmap
import com.levinium.photoeditor.model.EraseMath
import com.levinium.photoeditor.model.EraseOp
import com.levinium.photoeditor.model.Op
import com.levinium.photoeditor.model.P
import com.levinium.photoeditor.model.R
import com.levinium.photoeditor.render.Patches
import com.levinium.photoeditor.render.Renderer
import kotlin.math.max
import kotlin.math.min

private const val ERASE_FEATHER = 3f
private const val DOT_LINE = 0.01f
private const val GROW = 1.25f

/**
 * Turns a brush stroke into an [EraseOp]: shows the model the stroke's surroundings in the
 * full-resolution photo (earlier erases included), and keeps only the filled-in stroke, with a
 * soft edge, as the patch. Runs off the main thread.
 */
class ObjectEraser(context: Context) : AutoCloseable {
    private val model = Eraser(context)

    /**
     * The erase of a stroke through [points], [brush] wide, in source pixels before straightening;
     * null when it misses the photo. The op's id is 0.
     */
    fun patch(src: Bitmap, base: List<Op>, points: List<P>, brush: Float): EraseOp? {
        // A stroke painted just over an object's edge leaves its rim, which the model then
        // continues into the hole: erase a little more than was painted.
        val width = brush * GROW
        val half = width / 2
        val hole = R(
            max(0f, points.minOf { it.x } - half), max(0f, points.minOf { it.y } - half),
            min(src.width.toFloat(), points.maxOf { it.x } + half),
            min(src.height.toFloat(), points.maxOf { it.y } + half),
        )
        if (hole.width < 1f || hole.height < 1f) return null
        val area = EraseMath.context(hole, src.width, src.height)
        val s = EraseMath.inputScale(area, hole)
        val photo = Renderer.photoArea(src, base, area, s)
        val path = Path()
        points.forEachIndexed { i, p ->
            val x = (p.x - area.l) * s
            val y = (p.y - area.t) * s
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        // A tap is a dot: a round cap on a line too short to see.
        if (points.size == 1) path.rLineTo(DOT_LINE, 0f)
        val mask = createBitmap(photo.width, photo.height)
        Canvas(mask).apply {
            drawColor(Color.WHITE)
            drawPath(path, brushPaint(Color.BLACK, width * s, antiAlias = false))
        }
        val filled = model.fill(photo, mask)
        // The patch: the filled hole with a soft edge, transparent around it.
        val l = max(0, ((hole.l - area.l) * s - 2 * ERASE_FEATHER).toInt())
        val t = max(0, ((hole.t - area.t) * s - 2 * ERASE_FEATHER).toInt())
        val r = min(photo.width, ((hole.r - area.l) * s + 2 * ERASE_FEATHER).toInt() + 1)
        val b = min(photo.height, ((hole.b - area.t) * s + 2 * ERASE_FEATHER).toInt() + 1)
        val patch = createBitmap(r - l, b - t)
        Canvas(patch).apply {
            translate(-l.toFloat(), -t.toFloat())
            drawPath(path, brushPaint(Color.WHITE, width * s + ERASE_FEATHER, antiAlias = true).apply {
                maskFilter = BlurMaskFilter(ERASE_FEATHER, BlurMaskFilter.Blur.NORMAL)
            })
            drawBitmap(filled, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN) })
        }
        val rect = R(area.l + l / s, area.t + t / s, area.l + r / s, area.t + b / s)
        return EraseOp(0, rect, Patches.encode(patch))
    }

    override fun close() = model.close()

    private fun brushPaint(color: Int, width: Float, antiAlias: Boolean) = Paint().apply {
        isAntiAlias = antiAlias
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = width
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

}
