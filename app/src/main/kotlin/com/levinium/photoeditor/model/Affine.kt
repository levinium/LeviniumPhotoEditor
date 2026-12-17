package com.levinium.photoeditor.model

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private const val HALF_TURN_DEGREES = 180.0

/**
 * A 2D affine transform: x' = a x + b y + tx, y' = c x + d y + ty. The fields line up with
 * android.graphics.Matrix (MSCALE_X, MSKEW_X, MTRANS_X, MSKEW_Y, MSCALE_Y, MTRANS_Y), but this
 * class has no Android types, so unit tests can cover it.
 */
data class Affine(val a: Float, val b: Float, val c: Float, val d: Float, val tx: Float, val ty: Float) {

    fun map(p: P) = P(a * p.x + b * p.y + tx, c * p.x + d * p.y + ty)

    /** The axis-aligned bounds of [r] after the transform. */
    fun mapRect(r: R): R {
        val pts = listOf(P(r.l, r.t), P(r.r, r.t), P(r.r, r.b), P(r.l, r.b)).map(::map)
        return R(pts.minOf { it.x }, pts.minOf { it.y }, pts.maxOf { it.x }, pts.maxOf { it.y })
    }

    /** This transform, then [next]. */
    fun then(next: Affine) = Affine(
        next.a * a + next.b * c, next.a * b + next.b * d,
        next.c * a + next.d * c, next.c * b + next.d * d,
        next.a * tx + next.b * ty + next.tx, next.c * tx + next.d * ty + next.ty,
    )

    fun inverse(): Affine {
        val det = a * d - b * c
        val ia = d / det
        val ib = -b / det
        val ic = -c / det
        val id = a / det
        return Affine(ia, ib, ic, id, -(ia * tx + ib * ty), -(ic * tx + id * ty))
    }

    /** How much lengths grow. */
    val scale get() = sqrt(abs(a * d - b * c))

    /** This transform's linear part times [lin] (a, b, c, d as in [TextOp.lin]). */
    fun timesLinear(lin: List<Float>): List<Float> {
        val (la, lb) = lin.take(2)
        val (lc, ld) = lin.drop(2)
        return listOf(a * la + b * lc, a * lb + b * ld, c * la + d * lc, c * lb + d * ld)
    }

    companion object {
        val IDENTITY = Affine(1f, 0f, 0f, 1f, 0f, 0f)

        /**
         * Turns a [width] x [height] image by [degrees] (clockwise on screen) about its centre and
         * zooms it just enough that it still covers the whole [width] x [height] frame, so no
         * empty corner shows.
         */
        fun straighten(width: Float, height: Float, degrees: Float): Affine {
            if (degrees == 0f) return IDENTITY
            val rad = degrees * PI / HALF_TURN_DEGREES
            val cs = cos(rad).toFloat()
            val sn = sin(rad).toFloat()
            val s = coverScale(width, height, degrees)
            val cx = width / 2
            val cy = height / 2
            return Affine(s * cs, -s * sn, s * sn, s * cs, cx - s * (cs * cx - sn * cy), cy - s * (sn * cx + cs * cy))
        }

        /** The zoom that lets a [width] x [height] image turned by [degrees] cover its own frame. */
        fun coverScale(width: Float, height: Float, degrees: Float): Float {
            val rad = abs(degrees) * PI / HALF_TURN_DEGREES
            val ratio = max(width, height) / max(1f, min(width, height))
            return (cos(rad) + ratio * sin(rad)).toFloat()
        }
    }
}
