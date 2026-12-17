package com.levinium.photoeditor.model

import kotlin.math.abs

/** Which crop edges a drag moves. All four set means the whole frame moves. */
data class CropHandle(val left: Boolean, val top: Boolean, val right: Boolean, val bottom: Boolean) {
    val isMove get() = left && top && right && bottom

    companion object {
        val MOVE = CropHandle(left = true, top = true, right = true, bottom = true)
    }
}

object CropMath {

    /**
     * Picks the handle for a touch at ([x], [y]) against the crop frame [frame], all in screen
     * pixels. A touch within [slop] of an edge takes that edge (two edges at a corner). A touch
     * inside the frame moves it. A touch anywhere outside the frame takes the edges it lies
     * beyond, so a drag that starts below the image still moves the bottom edge.
     */
    fun hit(frame: R, x: Float, y: Float, slop: Float): CropHandle {
        val inX = y >= frame.t - slop && y <= frame.b + slop
        val inY = x >= frame.l - slop && x <= frame.r + slop
        var nearL = inX && abs(x - frame.l) <= slop
        var nearR = inX && abs(x - frame.r) <= slop
        var nearT = inY && abs(y - frame.t) <= slop
        var nearB = inY && abs(y - frame.b) <= slop
        // A small frame puts both opposite edges in reach: the closer one wins.
        if (nearL && nearR) {
            if (abs(x - frame.l) <= abs(x - frame.r)) nearR = false else nearL = false
        }
        if (nearT && nearB) {
            if (abs(y - frame.t) <= abs(y - frame.b)) nearB = false else nearT = false
        }
        if (nearL || nearR || nearT || nearB) return CropHandle(nearL, nearT, nearR, nearB)
        if (frame.contains(P(x, y))) return CropHandle.MOVE
        return CropHandle(left = (x < frame.l), top = (y < frame.t), right = (x > frame.r), bottom = (y > frame.b))
    }

    /**
     * Applies a drag of ([dx], [dy]) oriented pixels to [start] through [handle], keeping the
     * frame inside [bounds] and at least [minSize] on each side.
     */
    fun drag(start: R, handle: CropHandle, dx: Float, dy: Float, bounds: R, minSize: Float): R {
        if (handle.isMove) {
            val mx = dx.clamp(bounds.l - start.l, bounds.r - start.r)
            val my = dy.clamp(bounds.t - start.t, bounds.b - start.b)
            return start.offset(P(mx, my))
        }
        var l = start.l
        var t = start.t
        var r = start.r
        var b = start.b
        if (handle.left) l = (start.l + dx).clamp(bounds.l, r - minSize)
        if (handle.right) r = (start.r + dx).clamp(l + minSize, bounds.r)
        if (handle.top) t = (start.t + dy).clamp(bounds.t, b - minSize)
        if (handle.bottom) b = (start.b + dy).clamp(t + minSize, bounds.b)
        return R(l, t, r, b)
    }

    /** coerceIn that tolerates an empty range (it then returns [lo]) instead of throwing. */
    private fun Float.clamp(lo: Float, hi: Float) = if (lo > hi) lo else coerceIn(lo, hi)
}
