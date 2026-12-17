package com.levinium.photoeditor.model

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** A face the detector found: [rect] in the pixels of the picture it ran on, [score] 0 to 1. */
data class FaceBox(val rect: R, val score: Float)

/**
 * Turns YuNet's raw output into face boxes. YuNet predicts, for every cell of a grid laid over
 * its square input at strides 8, 16 and 32, a class score, an objectness score and a box: the
 * centre as an offset within the cell and the size as a log of cells. No Android types, so unit
 * tests can cover it.
 */
object FaceDecode {
    const val INPUT = 640
    /** The cell sizes of YuNet's three grids. */
    @Suppress("MagicNumber")
    val STRIDES = intArrayOf(8, 16, 32)
    private const val BOX_VALUES = 4
    private const val W = 2
    private const val H = 3

    /** The boxes of one stride scoring at least [minScore]. */
    fun decode(stride: Int, cls: FloatArray, obj: FloatArray, bbox: FloatArray, minScore: Float): List<FaceBox> {
        val cols = INPUT / stride
        val out = ArrayList<FaceBox>()
        for (i in cls.indices) {
            val score = sqrt(cls[i].coerceIn(0f, 1f) * obj[i].coerceIn(0f, 1f))
            if (score < minScore) continue
            val b = i * BOX_VALUES
            val cx = (i % cols + bbox[b]) * stride
            val cy = (i / cols + bbox[b + 1]) * stride
            val w = exp(bbox[b + W]) * stride
            val h = exp(bbox[b + H]) * stride
            out += FaceBox(R(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2), score)
        }
        return out
    }

    /**
     * Keeps the best of boxes that show the same face: a box goes when it overlaps a better one
     * by more than [maxIou] (intersection over union), or lies mostly inside it, as a face cut
     * by a tile edge does.
     */
    fun merge(boxes: List<FaceBox>, maxIou: Float = MAX_IOU, maxInside: Float = MAX_INSIDE): List<FaceBox> {
        val kept = ArrayList<FaceBox>()
        for (box in boxes.sortedByDescending { it.score }) {
            val same = kept.any { k ->
                val inter = intersection(box.rect, k.rect)
                inter / (area(box.rect) + area(k.rect) - inter) > maxIou ||
                    inter / min(area(box.rect), area(k.rect)) > maxInside
            }
            if (!same) kept += box
        }
        return kept
    }

    private const val MAX_IOU = 0.3f
    private const val MAX_INSIDE = 0.6f

    private fun area(r: R) = max(0f, r.width) * max(0f, r.height)

    private fun intersection(a: R, b: R) =
        max(0f, min(a.r, b.r) - max(a.l, b.l)) * max(0f, min(a.b, b.b) - max(a.t, b.t))
}
