package com.levinium.photos.model

import kotlin.math.max

/** How a photo is zoomed in the viewer: [scale] about the view's centre, then moved by [x], [y] pixels. */
data class Zoom(val scale: Float = 1f, val x: Float = 0f, val y: Float = 0f) {

    /**
     * Zooms by [factor] keeping the point under [focus] still, then moves by [pan]. [focus] is
     * measured from the view's centre. The photo, [photo] in size at scale 1, never leaves a gap
     * inside the [view] that it could fill.
     */
    fun by(factor: Float, focus: P, pan: P, photo: P, view: P): Zoom {
        val next = (scale * factor).coerceIn(1f, MAX)
        val grown = next / scale
        val roomX = max(0f, (photo.x * next - view.x) / 2)
        val roomY = max(0f, (photo.y * next - view.y) / 2)
        return Zoom(
            next,
            (focus.x - (focus.x - x) * grown + pan.x).coerceIn(-roomX, roomX),
            (focus.y - (focus.y - y) * grown + pan.y).coerceIn(-roomY, roomY),
        )
    }

    /** The zoom [t] of the way (0 to 1) from this one to [other]. */
    fun towards(other: Zoom, t: Float) = Zoom(
        scale + (other.scale - scale) * t,
        x + (other.x - x) * t,
        y + (other.y - y) * t,
    )

    companion object {
        const val MAX = 6f
        const val DOUBLE_TAP = 2.5f

        /** The size a photo of [width] by [height] has when it just fits in [view]. */
        fun fitted(width: Int, height: Int, view: P): P {
            if (width == 0 || height == 0) return P(0f, 0f)
            val s = minOf(view.x / width, view.y / height)
            return P(width * s, height * s)
        }
    }
}
