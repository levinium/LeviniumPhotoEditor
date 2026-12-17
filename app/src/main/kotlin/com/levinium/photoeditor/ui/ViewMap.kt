package com.levinium.photoeditor.ui

import android.graphics.Matrix
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.levinium.photoeditor.model.Geometry
import com.levinium.photoeditor.model.P
import com.levinium.photoeditor.model.R
import kotlin.math.max
import kotlin.math.min

/**
 * Fits [content] (a rectangle of the oriented image) into a view of [viewW] x [viewH] pixels
 * with at least [margin] pixels free on every side, then applies the user's [zoom] (1 = fit)
 * and [pan] (screen pixels), and maps between screen and oriented pixels.
 */
class ViewMap(
    val content: R,
    viewW: Float,
    viewH: Float,
    margin: Float,
    zoom: Float = 1f,
    pan: Offset = Offset.Zero,
) {
    val fitScale: Float = max(
        0.0001f,
        min((viewW - 2 * margin) / max(1f, content.width), (viewH - 2 * margin) / max(1f, content.height)),
    )
    val scale = fitScale * zoom
    val left = (viewW - content.width * scale) / 2 + pan.x
    val top = (viewH - content.height * scale) / 2 + pan.y

    fun toScreen(p: P) = Offset(left + (p.x - content.l) * scale, top + (p.y - content.t) * scale)

    fun toOriented(s: Offset) = P(content.l + (s.x - left) / scale, content.t + (s.y - top) / scale)

    fun screenRect(r: R) = Rect(toScreen(P(r.l, r.t)), toScreen(P(r.r, r.b)))

    /** Oriented pixels to screen. */
    fun orientedMatrix() = Matrix().apply {
        setTranslate(-content.l, -content.t)
        postScale(scale, scale)
        postTranslate(left, top)
    }

    /** Source pixels to screen, through [geometry]. */
    fun sourceMatrix(geometry: Geometry) = Matrix(geometry.matrix).apply { postConcat(orientedMatrix()) }

    companion object {
        /**
         * Keeps a zoomed image covering the view: an edge can come in no further than the margin,
         * so the edge and its handles always stay reachable. At zoom 1 the pan is always zero.
         */
        fun clampPan(content: R, viewW: Float, viewH: Float, margin: Float, zoom: Float, pan: Offset): Offset {
            val scale = ViewMap(content, viewW, viewH, margin).fitScale * zoom
            val maxX = max(0f, (content.width * scale - (viewW - 2 * margin)) / 2)
            val maxY = max(0f, (content.height * scale - (viewH - 2 * margin)) / 2)
            return Offset(pan.x.coerceIn(-maxX, maxX), pan.y.coerceIn(-maxY, maxY))
        }
    }
}
