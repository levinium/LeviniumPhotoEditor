package com.levinium.photoeditor.model

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Which crop edges a drag moves. All four set means the whole frame moves. */
data class CropHandle(val left: Boolean, val top: Boolean, val right: Boolean, val bottom: Boolean) {
    val isMove get() = left && top && right && bottom

    companion object {
        val MOVE = CropHandle(left = true, top = true, right = true, bottom = true)
    }
}

/**
 * Crop shapes, as long side to short side. Which way round follows the frame: a taller frame
 * gets the portrait shape. [ORIGINAL] takes the image's own shape; [FREE] locks nothing.
 */
enum class CropRatio(val label: String, val long: Float, val short: Float) {
    FREE("Free", 0f, 0f),
    ORIGINAL("Original", 0f, 0f),
    SQUARE("Square", 1f, 1f),
    R4_3("4:3", 4f, 3f),
    R3_2("3:2", 3f, 2f),
    R16_9("16:9", 16f, 9f),
    ;

    /** Width / height for a frame that is [portrait], or null when nothing is locked. */
    fun value(portrait: Boolean, imageWidth: Float, imageHeight: Float): Float? {
        val (lg, sh) = when (this) {
            FREE -> return null
            ORIGINAL -> max(imageWidth, imageHeight) to min(imageWidth, imageHeight)
            else -> long to short
        }
        return if (portrait) sh / lg else lg / sh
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

    /**
     * Like [drag], but the frame keeps [ratio] (width / height). A corner drag keeps the
     * opposite corner where it is and follows whichever of the finger's two directions grows
     * the frame more. An edge drag moves that edge and keeps the frame centred across it.
     */
    fun dragLocked(start: R, handle: CropHandle, dx: Float, dy: Float, bounds: R, minSize: Float, ratio: Float): R {
        val horizontal = handle.left || handle.right
        val vertical = handle.top || handle.bottom
        // Smallest allowed width, so neither side drops below minSize.
        val minW = max(minSize, minSize * ratio)
        return when {
            handle.isMove -> drag(start, handle, dx, dy, bounds, minSize)
            horizontal && vertical -> lockedCorner(start, handle, dx, dy, bounds, minW, ratio)
            vertical -> lockedTopOrBottom(start, handle.top, dy, bounds, minW, ratio)
            else -> lockedSide(start, handle.left, dx, bounds, minW, ratio)
        }
    }

    private fun lockedCorner(
        start: R,
        handle: CropHandle,
        dx: Float,
        dy: Float,
        bounds: R,
        minW: Float,
        ratio: Float,
    ): R {
        val ax = if (handle.left) start.r else start.l
        val ay = if (handle.top) start.b else start.t
        val w0 = if (handle.left) start.r - (start.l + dx) else start.r + dx - start.l
        val h0 = if (handle.top) start.b - (start.t + dy) else start.b + dy - start.t
        val roomW = if (handle.left) ax - bounds.l else bounds.r - ax
        val roomH = if (handle.top) ay - bounds.t else bounds.b - ay
        val w = max(w0, h0 * ratio).clamp(minW, min(roomW, roomH * ratio))
        val h = w / ratio
        val l = if (handle.left) ax - w else ax
        val t = if (handle.top) ay - h else ay
        return R(l, t, l + w, t + h)
    }

    private fun lockedTopOrBottom(start: R, top: Boolean, dy: Float, bounds: R, minW: Float, ratio: Float): R {
        val ay = if (top) start.b else start.t
        val h0 = if (top) start.b - (start.t + dy) else start.b + dy - start.t
        val roomH = if (top) ay - bounds.t else bounds.b - ay
        val h = h0.clamp(minW / ratio, min(roomH, bounds.width / ratio))
        val w = h * ratio
        val l = ((start.l + start.r) / 2 - w / 2).clamp(bounds.l, bounds.r - w)
        val t = if (top) ay - h else ay
        return R(l, t, l + w, t + h)
    }

    private fun lockedSide(start: R, left: Boolean, dx: Float, bounds: R, minW: Float, ratio: Float): R {
        val ax = if (left) start.r else start.l
        val w0 = if (left) start.r - (start.l + dx) else start.r + dx - start.l
        val roomW = if (left) ax - bounds.l else bounds.r - ax
        val w = w0.clamp(minW, min(roomW, bounds.height * ratio))
        val h = w / ratio
        val t = ((start.t + start.b) / 2 - h / 2).clamp(bounds.t, bounds.b - h)
        val l = if (left) ax - w else ax
        return R(l, t, l + w, t + h)
    }

    /**
     * The largest frame of [ratio] (width / height) inside [bounds], centred where [current]
     * is centred, then moved just enough to lie inside [bounds].
     */
    fun fitRatio(current: R, bounds: R, ratio: Float): R {
        val w = min(bounds.width, bounds.height * ratio)
        val h = w / ratio
        val l = ((current.l + current.r) / 2 - w / 2).clamp(bounds.l, bounds.r - w)
        val t = ((current.t + current.b) / 2 - h / 2).clamp(bounds.t, bounds.b - h)
        return R(l, t, l + w, t + h)
    }

    /** coerceIn that tolerates an empty range (it then returns [lo]) instead of throwing. */
    private fun Float.clamp(lo: Float, hi: Float) = if (lo > hi) lo else coerceIn(lo, hi)
}
