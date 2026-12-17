package com.levinium.photoeditor.model

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Where the object eraser looks, in whole source pixels. No Android types, so tests can cover it. */
object EraseMath {
    /** The model fills in from what it sees around the hole; it works at 512 x 512. */
    const val MIN_CONTEXT = 512

    /** Larger areas are scaled down to this long side before the model sees them. */
    const val MAX_INPUT = 1536

    /**
     * Holes are scaled down to this long side too. A hole 384 px across in the model's input
     * (a Large stroke over a ball near the horizon) came back with an orange shape invented in
     * it; 320 and 256 filled it cleanly.
     */
    const val MAX_HOLE = 256

    /**
     * The part of a [w] x [h] photo shown to the model for [hole]: the hole with its own size
     * around it on every side, grown to [minSide] where the photo allows, moved inside the photo.
     */
    fun context(hole: R, w: Int, h: Int, minSide: Int = MIN_CONTEXT): R {
        // Half that was tried on the phone: no sharper, and it drew a row of dark dots.
        val pad = max(hole.width, hole.height)
        val (l, r) = span(hole.l - pad, hole.r + pad, minSide, w)
        val (t, b) = span(hole.t - pad, hole.b + pad, minSide, h)
        return R(l, t, r, b)
    }

    /** [a]..[b] grown about its middle to [minLen], then moved and cut to fit 0..[limit]. */
    private fun span(a: Float, b: Float, minLen: Int, limit: Int): Pair<Float, Float> {
        var lo = a
        var hi = b
        if (hi - lo < minLen) {
            val mid = (lo + hi) / 2
            lo = mid - minLen / 2f
            hi = mid + minLen / 2f
        }
        if (lo < 0f) {
            hi -= lo
            lo = 0f
        }
        if (hi > limit) {
            lo -= hi - limit
            hi = limit.toFloat()
        }
        return floor(max(0f, lo)) to ceil(min(limit.toFloat(), hi))
    }

    /**
     * The scale that brings [area] down to [maxSide] and [hole] down to [maxHole] on their long
     * sides; 1 when both fit.
     */
    fun inputScale(area: R, hole: R, maxSide: Int = MAX_INPUT, maxHole: Int = MAX_HOLE): Float =
        minOf(1f, maxSide / max(area.width, area.height), maxHole / max(hole.width, hole.height))
}
