package com.example.storage

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lightweight zero-dependency video frame thumbnail loader backed by an in-memory LruCache.
 * Uses ContentResolver.loadThumbnail on API 29+ and MediaMetadataRetriever on older Android versions.
 */
object VideoThumbnailFetcher {
    private val cache = object : LruCache<String, Bitmap>(48) {}

    fun getCached(uri: Uri): Bitmap? = cache.get(uri.toString())?.takeIf { !it.isRecycled }

    suspend fun loadThumbnail(context: Context, uri: Uri, sizePx: Int = 360): Bitmap? =
        withContext(Dispatchers.IO) {
            val key = uri.toString()
            getCached(uri)?.let { return@withContext it }

            val loaded = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    context.contentResolver.loadThumbnail(uri, Size(sizePx, sizePx), null)
                } else {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(context, uri)
                        retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    } finally {
                        runCatching { retriever.release() }
                    }
                }
            }.getOrNull()

            if (loaded != null && !loaded.isRecycled) {
                cache.put(key, loaded)
            }
            loaded
        }
}
