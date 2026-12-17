package com.levinium.photoeditor.detect

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val MODEL = "models/migan_pipeline_v2.onnx"
private const val CHANNELS = 3
private const val BYTE = 0xFF
private const val RED_SHIFT = 16
private const val GREEN_SHIFT = 8
private const val OPAQUE = 0xFF shl 24
private const val HALF = 0x80

/**
 * Fills in part of a picture from what is around it, with MI-GAN (Picsart AI Research, MIT
 * licence) on ONNX Runtime, on the device. The model file is the authors' whole pipeline: it
 * crops around the hole, works at 512 x 512 and pastes the result back, so any size goes in.
 */
class Eraser(private val context: Context) : AutoCloseable {
    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private var session: OrtSession? = null

    private fun session(): OrtSession = session ?: run {
        val bytes = context.assets.open(MODEL).use { it.readBytes() }
        env.createSession(bytes, OrtSession.SessionOptions()).also { session = it }
    }

    /** [image] with the dark part of [mask] (same size; white is kept) filled in. */
    fun fill(image: Bitmap, mask: Bitmap): Bitmap {
        val w = image.width
        val h = image.height
        val n = w * h
        val px = IntArray(n)
        image.getPixels(px, 0, w, 0, 0, w, h)
        val mk = IntArray(n)
        mask.getPixels(mk, 0, w, 0, 0, w, h)
        val rgb = ByteBuffer.allocateDirect(n * CHANNELS).order(ByteOrder.nativeOrder())
        val keep = ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder())
        for (i in 0 until n) {
            val c = px[i]
            rgb.put(i, (c shr RED_SHIFT and BYTE).toByte())
            rgb.put(n + i, (c shr GREEN_SHIFT and BYTE).toByte())
            rgb.put(2 * n + i, (c and BYTE).toByte())
            keep.put(i, if (mk[i] and BYTE >= HALF) BYTE.toByte() else 0)
        }
        val out = run(rgb, keep, w, h)
        return createBitmap(w, h).apply { setPixels(out, 0, w, 0, 0, w, h) }
    }

    /** Runs the model on planar RGB and a keep-mask; returns ARGB pixels. */
    private fun run(rgb: ByteBuffer, keep: ByteBuffer, w: Int, h: Int): IntArray {
        val n = w * h
        val shape = longArrayOf(1, CHANNELS.toLong(), h.toLong(), w.toLong())
        val maskShape = longArrayOf(1, 1, h.toLong(), w.toLong())
        val image = OnnxTensor.createTensor(env, rgb, shape, OnnxJavaType.UINT8)
        val mask = OnnxTensor.createTensor(env, keep, maskShape, OnnxJavaType.UINT8)
        try {
            session().run(mapOf("image" to image, "mask" to mask)).use { res ->
                val b = (res.get(0) as OnnxTensor).byteBuffer
                return IntArray(n) { i ->
                    val r = b.get(i).toInt() and BYTE
                    val g = b.get(n + i).toInt() and BYTE
                    val bl = b.get(2 * n + i).toInt() and BYTE
                    OPAQUE or (r shl RED_SHIFT) or (g shl GREEN_SHIFT) or bl
                }
            }
        } finally {
            image.close()
            mask.close()
        }
    }

    override fun close() {
        session?.close()
        session = null
    }
}
