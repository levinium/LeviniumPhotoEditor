package com.levinium.photoeditor.detect

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.core.graphics.createBitmap
import com.levinium.photoeditor.model.FaceBox
import com.levinium.photoeditor.model.FaceDecode
import com.levinium.photoeditor.model.P
import com.levinium.photoeditor.model.R
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.max

private const val MODEL = "models/face_detection_yunet_2023mar.onnx"
/**
 * Faces in a group photo scored 0.93 to 0.95 on the phone; wall panels and a hatch 0.30 to 0.67.
 * Kept lowish: a missed face is worse than a wrong box, which a tap leaves alone.
 */
private const val MIN_SCORE = 0.7f
private const val CHANNELS = 3
private const val FLOAT_BYTES = 4
private const val BYTE = 0xFF
private const val RED_SHIFT = 16
private const val GREEN_SHIFT = 8

/** Long sides past which the picture is also searched in 2 x 2 and 3 x 3 overlapping tiles. */
private const val TILES_2_FROM = 900
private const val TILES_3_FROM = 1800

/** Each tile spans this share of its axis, so neighbours overlap and no face is only ever cut. */
private const val TILE_SHARE_2 = 0.6f
private const val TILE_SHARE_3 = 0.45f
private const val GRID_2 = 2
private const val GRID_3 = 3

/**
 * Finds faces with YuNet (OpenCV Zoo, MIT licence) on ONNX Runtime, on the device. The model
 * sees a 640 x 640 picture, so a large photo is also searched in overlapping tiles, which finds
 * the small faces of a group shot.
 */
class FaceDetector(private val context: Context) : AutoCloseable {
    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private var session: OrtSession? = null

    private fun session(): OrtSession = session ?: run {
        val bytes = context.assets.open(MODEL).use { it.readBytes() }
        env.createSession(bytes, OrtSession.SessionOptions()).also { session = it }
    }

    /** Faces in [bitmap], in its pixels. [checkCancelled] runs between passes. */
    fun detect(bitmap: Bitmap, checkCancelled: () -> Unit = {}): List<FaceBox> {
        val w = bitmap.width.toFloat()
        val h = bitmap.height.toFloat()
        val regions = ArrayList<R>()
        regions += R(0f, 0f, w, h)
        val long = max(w, h)
        if (long >= TILES_2_FROM) regions += tiles(w, h, GRID_2, TILE_SHARE_2)
        if (long >= TILES_3_FROM) regions += tiles(w, h, GRID_3, TILE_SHARE_3)
        val found = ArrayList<FaceBox>()
        for (region in regions) {
            checkCancelled()
            found += detectIn(bitmap, region)
        }
        return FaceDecode.merge(found)
    }

    private fun tiles(w: Float, h: Float, n: Int, share: Float): List<R> {
        val tw = w * share
        val th = h * share
        return (0 until n).flatMap { row ->
            (0 until n).map { col ->
                val l = (w - tw) * col / (n - 1)
                val t = (h - th) * row / (n - 1)
                R(l, t, l + tw, t + th)
            }
        }
    }

    /** Runs the model on [region] of [bitmap], scaled to fit 640 x 640 from the top left. */
    private fun detectIn(bitmap: Bitmap, region: R): List<FaceBox> {
        val size = FaceDecode.INPUT
        val scale = size / max(region.width, region.height)
        val pic = createBitmap(size, size)
        Canvas(pic).drawBitmap(
            bitmap,
            Rect(region.l.toInt(), region.t.toInt(), region.r.toInt(), region.b.toInt()),
            RectF(0f, 0f, region.width * scale, region.height * scale),
            Paint(Paint.FILTER_BITMAP_FLAG),
        )
        val input = toInput(pic)
        pic.recycle()
        val boxes = ArrayList<FaceBox>()
        val shape = longArrayOf(1, CHANNELS.toLong(), size.toLong(), size.toLong())
        OnnxTensor.createTensor(env, input, shape).use { t ->
            session().run(mapOf("input" to t)).use { out ->
                fun values(name: String): FloatArray {
                    val fb = (out.get(name).get() as OnnxTensor).floatBuffer
                    return FloatArray(fb.remaining()).also { fb.get(it) }
                }
                for (s in FaceDecode.STRIDES) {
                    boxes += FaceDecode.decode(s, values("cls_$s"), values("obj_$s"), values("bbox_$s"), MIN_SCORE)
                }
            }
        }
        // Back to the picture's pixels.
        return boxes.map { b ->
            FaceBox(b.rect.divided(scale).offset(P(region.l, region.t)), b.score)
        }
    }

    /** YuNet takes planar BGR in 0 to 255, not normalised. */
    private fun toInput(pic: Bitmap): FloatBuffer {
        val n = pic.width * pic.height
        val px = IntArray(n)
        pic.getPixels(px, 0, pic.width, 0, 0, pic.width, pic.height)
        val buf = ByteBuffer.allocateDirect(n * CHANNELS * FLOAT_BYTES).order(ByteOrder.nativeOrder()).asFloatBuffer()
        for (i in 0 until n) {
            val c = px[i]
            buf.put(i, (c and BYTE).toFloat())
            buf.put(n + i, (c shr GREEN_SHIFT and BYTE).toFloat())
            buf.put(2 * n + i, (c shr RED_SHIFT and BYTE).toFloat())
        }
        return buf
    }

    override fun close() {
        session?.close()
        session = null
    }
}
