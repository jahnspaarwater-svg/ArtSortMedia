package com.example.data

import android.content.Context
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Lightweight, zero-bitmap-allocation cache that probes the true natural aspect ratio
 * (width / height, respecting EXIF orientation for photos and video rotation metadata
 * for videos) so portrait images/videos render in their authentic tall profile right next
 * to landscape or square media in the Gallery and File Explorer.
 */
object MediaAspectRatioCache {
    private const val MIN_RATIO = 0.48f
    private const val MAX_RATIO = 2.15f

    private val cache = LruCache<String, Float>(600)

    fun peek(uriString: String): Float? = cache.get(uriString)

    fun clear() {
        cache.evictAll()
    }

    suspend fun resolveAspectRatio(
        context: Context,
        uriString: String,
        isVideo: Boolean,
        fallback: Float = 1f
    ): Float {
        cache.get(uriString)?.let { return it }
        val resolved = withContext(Dispatchers.IO) {
            runCatching {
                if (isVideo) probeVideoAspectRatio(context, uriString)
                else probeImageAspectRatio(context, uriString)
            }.getOrNull()
        }
        val finalRatio = (resolved ?: fallback).coerceIn(MIN_RATIO, MAX_RATIO)
        if (resolved != null) {
            cache.put(uriString, finalRatio)
        }
        return finalRatio
    }

    private fun probeImageAspectRatio(context: Context, uriString: String): Float? {
        val uri = Uri.parse(uriString)
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }

        val localPath = if (uri.scheme == "file") uri.path else if (uriString.startsWith("/")) uriString else null
        var orientation = ExifInterface.ORIENTATION_NORMAL

        if (!localPath.isNullOrBlank() && File(localPath).exists()) {
            BitmapFactory.decodeFile(localPath, opts)
            orientation = runCatching {
                ExifInterface(localPath).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        } else {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
            orientation = runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        }

        val rawW = opts.outWidth
        val rawH = opts.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        val swapped = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
            orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
            orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
            orientation == ExifInterface.ORIENTATION_TRANSVERSE

        val w = if (swapped) rawH else rawW
        val h = if (swapped) rawW else rawH
        return w.toFloat() / h.toFloat()
    }

    private fun probeVideoAspectRatio(context: Context, uriString: String): Float? {
        val retriever = MediaMetadataRetriever()
        return try {
            val uri = Uri.parse(uriString)
            val localPath = if (uri.scheme == "file") uri.path else if (uriString.startsWith("/")) uriString else null
            if (!localPath.isNullOrBlank() && File(localPath).exists()) {
                retriever.setDataSource(localPath)
            } else {
                retriever.setDataSource(context, uri)
            }
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            if (rawW <= 0 || rawH <= 0) return null
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val swapped = rot == 90 || rot == 270
            val w = if (swapped) rawH else rawW
            val h = if (swapped) rawW else rawH
            w.toFloat() / h.toFloat()
        } finally {
            runCatching { retriever.release() }
        }
    }
}

/**
 * Composable helper that immediately returns the cached natural aspect ratio (if known)
 * and resolves uncached entries asynchronously on Dispatchers.IO without blocking layout.
 */
@Composable
fun rememberMediaAspectRatio(
    uriString: String?,
    isVideo: Boolean,
    enabled: Boolean = true,
    fallback: Float = 1f
): Float {
    val context = LocalContext.current
    val cached = if (enabled && !uriString.isNullOrBlank()) MediaAspectRatioCache.peek(uriString) else null
    val ratio by produceState(
        initialValue = cached ?: fallback,
        key1 = uriString,
        key2 = isVideo,
        key3 = enabled
    ) {
        if (!enabled || uriString.isNullOrBlank()) {
            value = fallback
            return@produceState
        }
        MediaAspectRatioCache.peek(uriString)?.let {
            value = it
            return@produceState
        }
        value = MediaAspectRatioCache.resolveAspectRatio(
            context = context,
            uriString = uriString,
            isVideo = isVideo,
            fallback = fallback
        )
    }
    return ratio
}
