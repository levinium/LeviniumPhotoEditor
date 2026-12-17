package com.levinium.photoeditor.model

import android.graphics.Matrix
import android.graphics.RectF

/**
 * The orientation the geometry ops produce: [matrix] maps source pixels to oriented pixels,
 * and the oriented image is [width] x [height].
 *
 * Op coordinates are straightened source pixels: [imageMatrix] (straighten, then [matrix]) draws
 * the photo itself, and [matrix] maps everything placed on it.
 */
class Geometry(val srcWidth: Int, val srcHeight: Int, ops: List<Op>) {
    val matrix = Matrix()
    val inverse = Matrix()
    var width = srcWidth
        private set
    var height = srcHeight
        private set

    /** Source pixels of the photo to oriented pixels. */
    val imageMatrix = Matrix()

    /** True when the orientation mirrors the image, which reverses the sense of a turn. */
    val mirrored: Boolean

    init {
        for (op in ops) {
            when (op) {
                is RotateOp -> rotate(op.clockwise)
                is FlipOp -> flip(op.horizontal)
                else -> Unit
            }
        }
        matrix.invert(inverse)
        val s = Affine.straighten(srcWidth.toFloat(), srcHeight.toFloat(), ops.straightenDegrees())
        imageMatrix.setValues(floatArrayOf(s.a, s.b, s.tx, s.c, s.d, s.ty, 0f, 0f, 1f))
        imageMatrix.postConcat(matrix)
        val v = FloatArray(9)
        matrix.getValues(v)
        mirrored = v[Matrix.MSCALE_X] * v[Matrix.MSCALE_Y] - v[Matrix.MSKEW_X] * v[Matrix.MSKEW_Y] < 0
    }

    private fun rotate(clockwise: Boolean) {
        if (clockwise) {
            // (x, y) -> (h - y, x)
            matrix.postRotate(90f)
            matrix.postTranslate(height.toFloat(), 0f)
        } else {
            // (x, y) -> (y, w - x)
            matrix.postRotate(-90f)
            matrix.postTranslate(0f, width.toFloat())
        }
        val w = width
        width = height
        height = w
    }

    private fun flip(horizontal: Boolean) {
        if (horizontal) {
            matrix.postScale(-1f, 1f)
            matrix.postTranslate(width.toFloat(), 0f)
        } else {
            matrix.postScale(1f, -1f)
            matrix.postTranslate(0f, height.toFloat())
        }
    }

    fun toOriented(r: R): R = mapRect(matrix, r)
    fun toSource(r: R): R = mapRect(inverse, r)

    fun toSource(p: P): P {
        val pts = floatArrayOf(p.x, p.y)
        inverse.mapPoints(pts)
        return P(pts[0], pts[1])
    }

    fun toOriented(p: P): P {
        val pts = floatArrayOf(p.x, p.y)
        matrix.mapPoints(pts)
        return P(pts[0], pts[1])
    }

    /** Maps a displacement (not a position) from oriented to source space. */
    fun vectorToSource(v: P): P {
        val pts = floatArrayOf(v.x, v.y)
        inverse.mapVectors(pts)
        return P(pts[0], pts[1])
    }

    /** The linear part of the oriented-to-source transform, for upright text. */
    fun inverseLinear(): List<Float> {
        val v = FloatArray(9)
        inverse.getValues(v)
        return listOf(v[Matrix.MSCALE_X], v[Matrix.MSKEW_X], v[Matrix.MSKEW_Y], v[Matrix.MSCALE_Y])
    }

    /** The crop in oriented pixels; the whole image when there is no crop. */
    fun orientedCrop(ops: List<Op>): R {
        val full = R(0f, 0f, width.toFloat(), height.toFloat())
        val crop = ops.lastOrNull { it is CropOp } as CropOp? ?: return full
        val o = toOriented(crop.rect)
        val clipped = R(
            o.l.coerceIn(0f, full.r), o.t.coerceIn(0f, full.b),
            o.r.coerceIn(0f, full.r), o.b.coerceIn(0f, full.b),
        )
        return if (clipped.width < 1f || clipped.height < 1f) full else clipped
    }

    private fun mapRect(m: Matrix, r: R): R {
        val rf = RectF(r.l, r.t, r.r, r.b)
        m.mapRect(rf)
        return R(rf.left, rf.top, rf.right, rf.bottom)
    }
}
