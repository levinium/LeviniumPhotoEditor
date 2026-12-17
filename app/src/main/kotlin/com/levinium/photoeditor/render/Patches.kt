package com.levinium.photoeditor.render

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.levinium.photoeditor.model.EraseOp
import java.io.ByteArrayOutputStream
import java.util.Base64

private const val CACHE_BYTES = 64 * 1024 * 1024
private const val PNG_QUALITY = 100

/** The pictures of [EraseOp]s: stored as base64 PNG, decoded once and kept while there is room. */
object Patches {
    private val decoded = object : LruCache<String, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun bitmap(op: EraseOp): Bitmap = decoded.get(op.png) ?: run {
        val bytes = Base64.getDecoder().decode(op.png)
        val bmp = requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size)) {
            "Erase ${op.id} is not a picture"
        }
        decoded.put(op.png, bmp)
        bmp
    }

    fun encode(patch: Bitmap): String {
        val out = ByteArrayOutputStream()
        patch.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, out)
        val text = Base64.getEncoder().encodeToString(out.toByteArray())
        decoded.put(text, patch)
        return text
    }
}
