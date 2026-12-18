package com.levinium.photos.io

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

private const val MAX_SIDE = 6000
private const val JPEG_QUALITY = 95
private const val EDITED_DIR = "Edited"

data class LoadedImage(val bitmap: Bitmap, val mime: String, val displayName: String)

/** Reading the picked image, and writing the result: a MediaStore copy, an overwrite or a share. */
object ImageIo {

    fun load(context: Context, uri: Uri): LoadedImage {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri) ?: "image/png"
        val name = queryName(context, uri) ?: "image"
        return LoadedImage(decode(context, uri, MAX_SIDE), mime, name)
    }

    /** The image the right way up, scaled down when its longest side is over [maxSide] pixels. */
    fun decode(context: Context, uri: Uri, maxSide: Int): Bitmap {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return decodeLegacy(context, uri, maxSide)
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            // Software so the renderer can read pixels for blur; hardware bitmaps refuse.
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = false
            val longest = maxOf(info.size.width, info.size.height)
            if (longest > maxSide) {
                val s = maxSide.toFloat() / longest
                decoder.setTargetSize(
                    (info.size.width * s).toInt().coerceAtLeast(1),
                    (info.size.height * s).toInt().coerceAtLeast(1),
                )
            }
        }
    }

    private fun decodeLegacy(context: Context, uri: Uri, maxSide: Int): Bitmap {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val raw = resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, opts) }
            ?: error("Cannot decode image")
        val orientation = resolver.openInputStream(uri).use {
            it?.let { s -> ExifInterface(s).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) } ?: 1
        }
        return upright(raw, orientation)
    }

    private fun upright(raw: Bitmap, orientation: Int): Bitmap {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            else -> return raw
        }
        return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
    }

    private fun queryName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull()

    /** JPEG stays JPEG; everything else (screenshots are PNG) is written as lossless PNG. */
    fun outputMime(sourceMime: String) = if (sourceMime == "image/jpeg") "image/jpeg" else "image/png"

    private fun extension(mime: String) = if (mime == "image/jpeg") "jpg" else "png"

    fun compress(bitmap: Bitmap, mime: String, out: OutputStream) {
        val format = if (mime == "image/jpeg") Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG
        check(bitmap.compress(format, JPEG_QUALITY, out)) { "Could not encode image" }
    }

    fun editedName(sourceName: String, mime: String): String {
        val base = sourceName.substringBeforeLast('.').ifBlank { "image" }
        return "${base}_edited.${extension(mime)}"
    }

    /** Writes a new image to Pictures/Edited and returns its content Uri. */
    fun saveCopy(context: Context, bitmap: Bitmap, sourceName: String, sourceMime: String): Uri {
        val mime = outputMime(sourceMime)
        val name = editedName(sourceName, mime)
        val resolver = context.contentResolver
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, mime)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$EDITED_DIR")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val uri = resolver.insert(collection, values) ?: error("MediaStore refused the new image")
            try {
                resolver.openOutputStream(uri)!!.use { compress(bitmap, mime, it) }
                resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
            uri
        } else {
            saveCopyLegacy(context, bitmap, name, mime)
        }
    }

    @Suppress("DEPRECATION")
    private fun saveCopyLegacy(context: Context, bitmap: Bitmap, name: String, mime: String): Uri {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), EDITED_DIR)
        dir.mkdirs()
        var file = File(dir, name)
        var n = 1
        while (file.exists()) {
            file = File(dir, "${name.substringBeforeLast('.')} ($n).${name.substringAfterLast('.')}")
            n++
        }
        FileOutputStream(file).use { compress(bitmap, mime, it) }
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DATA, file.absolutePath)
            put(MediaStore.Images.Media.DISPLAY_NAME, file.name)
            put(MediaStore.Images.Media.MIME_TYPE, mime)
        }
        return context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: Uri.fromFile(file)
    }

    /** Overwrites [uri] in place, in the source's own format. Throws SecurityException without write access. */
    fun overwrite(context: Context, uri: Uri, bitmap: Bitmap, sourceMime: String) {
        val stream = context.contentResolver.openOutputStream(uri, "wt")
            ?: error("Cannot open the original for writing")
        stream.use { compress(bitmap, outputMime(sourceMime), it) }
    }

    /** Writes the result to the cache and returns a share intent through the FileProvider. */
    fun shareIntent(context: Context, bitmap: Bitmap, sourceName: String, sourceMime: String): Intent {
        val mime = outputMime(sourceMime)
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, editedName(sourceName, mime))
        FileOutputStream(file).use { compress(bitmap, mime, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, null)
    }
}
