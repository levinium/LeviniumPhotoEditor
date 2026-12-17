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
 * with at least [margin] pixels free on every side, and maps between screen and oriented pixels.
 */
class ViewMap(val content: R, viewW: Float, viewH: Float, margin: Float) {
    val scale: Float = max(
        0.0001f,
        min((viewW - 2 * margin) / max(1f, content.width), (viewH - 2 * margin) / max(1f, content.height)),
    )
    val left = (viewW - content.width * scale) / 2
    val top = (viewH - content.height * scale) / 2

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
}
