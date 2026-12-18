package com.levinium.photos.io

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

private const val CACHE_BYTES = 24 * 1024 * 1024
private const val PARALLEL = 4

/** Gallery thumbnails from the media store's own cache, kept in memory while scrolling. */
object Thumbnails {
    private val cache = object : LruCache<String, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    /** At most a few decodes at once, so a fast fling does not queue hundreds. */
    private val gate = Semaphore(PARALLEL)

    // The date is in the key so that an overwritten photo gets a new thumbnail.
    private fun key(image: MediaImage, sizePx: Int) = "${image.id}:${image.dateModified}:$sizePx"

    fun cached(image: MediaImage, sizePx: Int): Bitmap? = cache.get(key(image, sizePx))

    /** A thumbnail of [image] about [sizePx] square; null if the photo cannot be read. */
    suspend fun load(context: Context, image: MediaImage, sizePx: Int): Bitmap? {
        val key = key(image, sizePx)
        cache.get(key)?.let { return it }
        return gate.withPermit {
            withContext(Dispatchers.IO) {
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        context.contentResolver.loadThumbnail(image.uri, Size(sizePx, sizePx), null)
                    } else {
                        @Suppress("DEPRECATION")
                        MediaStore.Images.Thumbnails.getThumbnail(
                            context.contentResolver, image.id, MediaStore.Images.Thumbnails.MINI_KIND, null,
                        )
                    }
                }.getOrNull()?.also { cache.put(key, it) }
            }
        }
    }
}
