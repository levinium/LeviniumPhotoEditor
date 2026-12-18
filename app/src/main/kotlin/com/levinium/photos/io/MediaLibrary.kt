package com.levinium.photos.io

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.text.format.Formatter
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import java.util.Locale

/** One photo in the device's media store. */
data class MediaImage(val id: Long, val uri: Uri, val folderId: Long, val dateModified: Long)

/** A folder holding photos, as the media store groups them (Camera, Screenshots, Download...). */
data class MediaFolder(val id: Long, val name: String, val count: Int, val cover: MediaImage)

/** What the app may see of the photo library. */
enum class MediaAccess {
    /** Every photo. */
    ALL,

    /** Android 14 and later: only the photos the user picked when asked. */
    PARTIAL,

    /** Nothing: the permission was refused or not asked yet. */
    NONE,
}

/** Reads the photo library: every image, newest first, and the folders they are in. */
object MediaLibrary {

    /** The permissions to ask for: Android 14 adds the "Select photos" choice. */
    val permissions: Array<String> = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun access(context: Context): MediaAccess {
        fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                granted(Manifest.permission.READ_MEDIA_IMAGES) -> MediaAccess.ALL
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> MediaAccess.PARTIAL
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU &&
                granted(Manifest.permission.READ_EXTERNAL_STORAGE) -> MediaAccess.ALL
            else -> MediaAccess.NONE
        }
    }

    /** Every image the app can see, newest first, and the names of their folders. */
    fun query(context: Context): Pair<List<MediaImage>, Map<Long, String>> = read(context, trashed = false)

    /** Whether Android keeps deleted photos for a while, so they can be put back. */
    val hasTrash = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    /** The photos in Android's trash, newest first. */
    fun trash(context: Context): List<MediaImage> = if (hasTrash) read(context, trashed = true).first else emptyList()

    private fun read(context: Context, trashed: Boolean): Pair<List<MediaImage>, Map<Long, String>> {
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.DATE_MODIFIED,
        )
        val images = mutableListOf<MediaImage>()
        val names = mutableMapOf<Long, String>()
        val order = "${MediaStore.Images.Media.DATE_MODIFIED} DESC, ${MediaStore.Images.Media._ID} DESC"
        val resolver = context.contentResolver
        val cursor = if (trashed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val which = bundleOf(
                MediaStore.QUERY_ARG_MATCH_TRASHED to MediaStore.MATCH_ONLY,
                ContentResolver.QUERY_ARG_SQL_SORT_ORDER to order,
            )
            resolver.query(collection, projection, which, null)
        } else {
            resolver.query(collection, projection, null, null, order)
        }
        cursor?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val bucketCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_ID)
            val nameCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            val dateCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
            while (c.moveToNext()) {
                val id = c.getLong(idCol)
                val bucket = c.getLong(bucketCol)
                if (bucket !in names) names[bucket] = c.getString(nameCol) ?: "Photos"
                images += MediaImage(id, ContentUris.withAppendedId(collection, id), bucket, c.getLong(dateCol))
            }
        }
        return images to names
    }

    /** What the viewer's Details shows about the photo at [uri]: labels and values. */
    fun details(context: Context, uri: Uri): List<Pair<String, String>> {
        val rows = mutableListOf<Pair<String, String>>()
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                if (!c.moveToFirst()) return@use
                fun text(column: String) = c.getColumnIndex(column).takeIf { it >= 0 }?.let(c::getString)
                text(MediaStore.MediaColumns.DISPLAY_NAME)?.let { rows += "Name" to it }
                text(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)?.let { rows += "Folder" to it }
                text(MediaStore.MediaColumns.SIZE)?.toLongOrNull()?.let {
                    rows += "File size" to Formatter.formatShortFileSize(context, it)
                }
            }
        }
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth > 0) rows += "Dimensions" to "${bounds.outWidth} x ${bounds.outHeight} pixels"
            bounds.outMimeType?.let { rows += "Type" to it.substringAfter('/').uppercase(Locale.ROOT) }
        }
        return rows
    }

    /** The folders of [images] (newest first), each with its count and newest photo as cover. */
    fun folders(images: List<MediaImage>, names: Map<Long, String>): List<MediaFolder> =
        images.groupBy { it.folderId }
            .map { (id, list) -> MediaFolder(id, names[id] ?: "Photos", list.size, list.first()) }
            .sortedByDescending { it.cover.dateModified }
}
