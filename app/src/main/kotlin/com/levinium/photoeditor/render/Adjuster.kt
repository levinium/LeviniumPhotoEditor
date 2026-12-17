package com.levinium.photoeditor.render

import android.graphics.Bitmap
import com.levinium.photoeditor.model.AdjustOp
import com.levinium.photoeditor.model.AdjustParam
import com.levinium.photoeditor.model.ColorMath
import com.levinium.photoeditor.model.R
import kotlin.math.max
import kotlin.math.sqrt

private const val STRIP_ROWS = 64
private const val VIGNETTE_GAIN = 0.85f
private const val VIGNETTE_START = 0.35f
private const val MAX_CHANNEL = 255
private const val CHANNELS = 256
private const val SQRT2 = 1.4142135f
private const val ALPHA_MASK = -0x1000000
private const val RED_SHIFT = 16
private const val GREEN_SHIFT = 8
private const val BYTE = 0xFF

/** Applies an [AdjustOp] to a bitmap in place, one strip of rows at a time to bound memory. */
object Adjuster {

    /**
     * [area] (bitmap pixels) frames the vignette; normally the crop. [checkCancelled] runs
     * between strips so a render that is no longer wanted stops instead of finishing.
     */
    fun apply(bmp: Bitmap, op: AdjustOp, area: R, checkCancelled: () -> Unit = {}) {
        if (op.isIdentity) return
        val pass = Pass(op, area, bmp.width)
        val w = bmp.width
        val rows = IntArray(w * STRIP_ROWS)
        var y0 = 0
        while (y0 < bmp.height) {
            checkCancelled()
            val n = minOf(STRIP_ROWS, bmp.height - y0)
            bmp.getPixels(rows, 0, w, 0, y0, w, n)
            for (j in 0 until n) pass.row(rows, j * w, y0 + j)
            bmp.setPixels(rows, 0, w, 0, y0, w, n)
            y0 += n
        }
    }

    /**
     * Everything one adjustment needs per pixel, computed once. The tone curve and the colour
     * matrix are both folded into nine 256-entry tables (one per matrix cell), so a pixel costs
     * nine lookups and additions, with no multiplication.
     */
    @Suppress("MagicNumber") // 3x3 matrix cells
    private class Pass(op: AdjustOp, area: R, private val width: Int) {
        private val a = op.effective()
        private val tables: Array<FloatArray> = run {
            val lut = ColorMath.toneLut(a)
            val m = ColorMath.colorMatrix(a, op.sepia)
            Array(9) { cell -> FloatArray(CHANNELS) { i -> m[cell] * lut[i] } }
        }
        private val rr = tables[0]
        private val rg = tables[1]
        private val rb = tables[2]
        private val gr = tables[3]
        private val gg = tables[4]
        private val gb = tables[5]
        private val br = tables[6]
        private val bg = tables[7]
        private val bb = tables[8]
        private val vignette = a[AdjustParam.VIGNETTE]
        private val cy = (area.t + area.b) / 2
        private val hh = max(1f, area.height / 2)
        private val dx2: FloatArray = run {
            val cx = (area.l + area.r) / 2
            val hw = max(1f, area.width / 2)
            FloatArray(width) { x -> ((x - cx) / hw).let { it * it } }
        }

        fun row(px: IntArray, offset: Int, y: Int) {
            val dy = (y - cy) / hh
            val dy2 = dy * dy
            if (vignette == 0f) {
                for (x in 0 until width) px[offset + x] = color(px[offset + x])
            } else {
                for (x in 0 until width) px[offset + x] = vignetted(color(px[offset + x]), x, dy2)
            }
        }

        private fun color(c: Int): Int {
            val r = (c shr RED_SHIFT) and BYTE
            val g = (c shr GREEN_SHIFT) and BYTE
            val b = c and BYTE
            return (c and ALPHA_MASK) or
                (clamp(rr[r] + rg[g] + rb[b]) shl RED_SHIFT) or
                (clamp(gr[r] + gg[g] + gb[b]) shl GREEN_SHIFT) or
                clamp(br[r] + bg[g] + bb[b])
        }

        /** Positive vignette darkens the corners; negative fades them to white. */
        private fun vignetted(c: Int, x: Int, dy2: Float): Int {
            val d = sqrt(dx2[x] + dy2) / SQRT2
            val k = vignette * VIGNETTE_GAIN * ColorMath.smoothstep(VIGNETTE_START, 1f, d)
            if (k == 0f) return c
            var r = ((c shr RED_SHIFT) and BYTE).toFloat()
            var g = ((c shr GREEN_SHIFT) and BYTE).toFloat()
            var b = (c and BYTE).toFloat()
            if (k > 0) {
                r *= 1 - k
                g *= 1 - k
                b *= 1 - k
            } else {
                r += (MAX_CHANNEL - r) * -k
                g += (MAX_CHANNEL - g) * -k
                b += (MAX_CHANNEL - b) * -k
            }
            return (c and ALPHA_MASK) or (clamp(r) shl RED_SHIFT) or (clamp(g) shl GREEN_SHIFT) or clamp(b)
        }

        private fun clamp(v: Float): Int {
            val i = (v + 0.5f).toInt()
            return if (i < 0) 0 else if (i > MAX_CHANNEL) MAX_CHANNEL else i
        }
    }
}
