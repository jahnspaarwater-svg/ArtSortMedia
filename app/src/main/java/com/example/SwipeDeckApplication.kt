package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.ui.components.VideoThumbnailCache

/**
 * Custom Application providing a RAM-intelligent, fluid Coil ImageLoader:
 * - Caps in-memory decoded bitmaps to 16% of available heap (prevents GC pauses & OOM spikes)
 * - Uses RGB_565 automatically for opaque photos/thumbnails (cuts decoded image RAM in half)
 * - Caches downscaled thumbnails on disk (96 MB LRU) for instant 120fps list scrolling
 * - Applies a gentle 160ms crossfade so thumbnails appear smoothly without visual popping
 * - Automatically trims caches when Android signals memory pressure
 */
class SwipeDeckApplication : Application(), ImageLoaderFactory {

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.16)
                    .strongReferencesEnabled(true)
                    .weakReferencesEnabled(true)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("swipedeck_thumb_cache"))
                    .maxSizeBytes(96L * 1024L * 1024L)
                    .build()
            }
            .allowRgb565(true)
            .crossfade(160)
            .respectCacheHeaders(false)
            .build()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        val loader = runCatching { coil.Coil.imageLoader(this) }.getOrNull() ?: return
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
                level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> {
                loader.memoryCache?.clear()
                VideoThumbnailCache.clear()
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE -> {
                loader.memoryCache?.trimMemory(level)
            }
        }
    }
}
