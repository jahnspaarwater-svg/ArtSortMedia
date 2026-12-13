package com.example.media

import android.content.ComponentCallbacks2
import android.content.Context
import coil.imageLoader
import com.example.data.MediaAspectRatioCache
import com.example.ui.components.VideoThumbnailCache
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.roundToInt

enum class AppMemoryModule(val label: String, val needsImageBitmapCache: Boolean) {
    IMAGE_VIEWER("Bild-Viewer", true),
    VIDEO_VIEWER("Video-Player", true),
    AUDIO_PLAYER("Audio-Player", false),
    DECK_4X("4× Sortier-Deck", true),
    FILE_EXPLORER("Dateimanager", true),
    MARKDOWN("Markdown-Editor", false),
    VIDEO_STUDIO("Multi-Spur-Studio", true),
    WEB_CANVAS("Web-Canvas", true),
    OFFLINE_BROWSER("Offline-Browser", false),
    KITCHEN_RECIPES("Rezepte & Timer", false),
    EVERYDAY_TOOLS("Alltags-Hub", false),
    CAD_STUDIO("Infinity CAD", false),
    AUDIO_TOOLBOX("3D/8D Audio & Tools", false),
    INFINITY_CANVAS("Infinity Canvas", false),
    QR_COLOR_STUDIO("QR & Farb-Studio", false),
    SETTINGS("Einstellungen", false)
}

data class RamTelemetryState(
    val activeModule: AppMemoryModule = AppMemoryModule.IMAGE_VIEWER,
    val usedHeapMb: Int = 0,
    val maxHeapMb: Int = 256,
    val lastReleasedKb: Int = 0,
    val lastCleanupReason: String = "Aktiv",
    val cleanupCount: Int = 0
)

/**
 * Dynamic Module-Aware RAM Manager:
 * - Automatically releases heavy bitmap caches, closed overlay caches, and idle buffers
 *   whenever the user switches into a different functional module (e.g. from 4x Image Deck
 *   or Video Studio into Audio, Markdown, Offline Browser, or Kitchen/Timer mode).
 * - Responds to Android OS `onTrimMemory(level)` signals cleanly.
 */
class MemoryReleaseController(private val appContext: Context) {

    private val _telemetry = MutableStateFlow(readCurrentTelemetry(AppMemoryModule.IMAGE_VIEWER, 0, "Bereit"))
    val telemetry: StateFlow<RamTelemetryState> = _telemetry.asStateFlow()

    private var lastModule: AppMemoryModule = AppMemoryModule.IMAGE_VIEWER

    fun onModuleChanged(
        newModule: AppMemoryModule,
        releaseInactiveCaches: (previous: AppMemoryModule, next: AppMemoryModule) -> Unit = { _, _ -> }
    ) {
        val prev = lastModule
        if (prev == newModule) {
            refreshTelemetryOnly(newModule)
            return
        }
        lastModule = newModule

        val beforeBytes = usedHeapBytes()

        // Evict heavy module-specific state in ViewModel
        releaseInactiveCaches(prev, newModule)

        // When leaving an image-heavy module for a non-image module (or switching into WebView),
        // actively free Coil's in-memory decoded Bitmap cache immediately!
        val coilCache = runCatching { appContext.imageLoader.memoryCache }.getOrNull()
        val freedCoilBytes = if (!newModule.needsImageBitmapCache && coilCache != null) {
            val sizeBefore = coilCache.size
            coilCache.clear()
            VideoThumbnailCache.clear()
            sizeBefore
        } else if (prev.needsImageBitmapCache && newModule.needsImageBitmapCache && coilCache != null && coilCache.size > coilCache.maxSize / 2) {
            // Trim half of the previous module's bitmaps when jumping between two visual modules
            val sizeBefore = coilCache.size
            coilCache.trimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE)
            (sizeBefore - coilCache.size).coerceAtLeast(0)
        } else {
            0
        }

        val afterBytes = usedHeapBytes()
        val totalFreedKb = (((beforeBytes - afterBytes).coerceAtLeast(0L) + freedCoilBytes) / 1024L).toInt()

        _telemetry.update { cur ->
            readCurrentTelemetry(
                module = newModule,
                freedKb = totalFreedKb,
                reason = "Modulwechsel: ${prev.label} → ${newModule.label}"
            ).copy(cleanupCount = cur.cleanupCount + if (totalFreedKb > 0) 1 else 0)
        }
    }

    fun onSystemTrimMemory(
        level: Int,
        releaseInactiveCaches: () -> Unit = {}
    ) {
        val coilCache = runCatching { appContext.imageLoader.memoryCache }.getOrNull()
        val beforeCoil = coilCache?.size ?: 0
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> {
                coilCache?.clear()
                releaseInactiveCaches()
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> {
                coilCache?.clear()
                releaseInactiveCaches()
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE -> {
                coilCache?.trimMemory(level)
            }
        }
        val afterCoil = coilCache?.size ?: 0
        val freedKb = ((beforeCoil - afterCoil).coerceAtLeast(0) / 1024)
        _telemetry.update { cur ->
            readCurrentTelemetry(
                module = lastModule,
                freedKb = freedKb,
                reason = "System-RAM-Optimierung (Level $level)"
            ).copy(cleanupCount = cur.cleanupCount + 1)
        }
    }

    fun forceOptimizeRamNow(releaseAllInactiveCaches: () -> Unit): Int {
        val beforeBytes = usedHeapBytes()
        val coilCache = runCatching { appContext.imageLoader.memoryCache }.getOrNull()
        val coilBefore = coilCache?.size ?: 0
        coilCache?.clear()
        VideoThumbnailCache.clear()
        MediaAspectRatioCache.clear()
        releaseAllInactiveCaches()
        val afterBytes = usedHeapBytes()
        val freedKb = (((beforeBytes - afterBytes).coerceAtLeast(0L) + coilBefore) / 1024L).toInt()
        _telemetry.update { cur ->
            readCurrentTelemetry(
                module = lastModule,
                freedKb = freedKb,
                reason = "Manuelle RAM-Freigabe"
            ).copy(cleanupCount = cur.cleanupCount + 1)
        }
        return freedKb
    }

    /**
     * Proactive Heap-Pressure Guard:
     * Automatically trims decoded image caches and transient studio buffers whenever
     * live heap occupancy rises above 72%, preventing GC stutters before they happen.
     */
    fun checkHeapPressureAndTrim(
        thresholdRatio: Float = 0.72f,
        releaseInactiveCaches: () -> Unit = {}
    ): Boolean {
        val rt = Runtime.getRuntime()
        val maxBytes = rt.maxMemory().coerceAtLeast(1L)
        val usedBytes = (rt.totalMemory() - rt.freeMemory()).coerceAtLeast(0L)
        val ratio = usedBytes.toFloat() / maxBytes.toFloat()
        if (ratio < thresholdRatio) {
            refreshTelemetryOnly(lastModule)
            return false
        }
        val coilCache = runCatching { appContext.imageLoader.memoryCache }.getOrNull()
        val beforeCoil = coilCache?.size ?: 0
        if (ratio >= 0.84f) {
            coilCache?.clear()
            VideoThumbnailCache.clear()
            MediaAspectRatioCache.clear()
        } else {
            coilCache?.trimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE)
            VideoThumbnailCache.clear()
        }
        releaseInactiveCaches()
        val afterCoil = coilCache?.size ?: 0
        val freedKb = ((beforeCoil - afterCoil).coerceAtLeast(0) / 1024)
        _telemetry.update { cur ->
            readCurrentTelemetry(
                module = lastModule,
                freedKb = freedKb,
                reason = "Auto-RAM-Schutz (${(ratio * 100).roundToInt()}%)"
            ).copy(cleanupCount = cur.cleanupCount + 1)
        }
        return true
    }

    fun refreshTelemetryOnly(module: AppMemoryModule = lastModule) {
        _telemetry.update { cur ->
            readCurrentTelemetry(module, cur.lastReleasedKb, cur.lastCleanupReason)
                .copy(cleanupCount = cur.cleanupCount)
        }
    }

    private fun usedHeapBytes(): Long {
        val rt = Runtime.getRuntime()
        return (rt.totalMemory() - rt.freeMemory()).coerceAtLeast(0L)
    }

    private fun readCurrentTelemetry(module: AppMemoryModule, freedKb: Int, reason: String): RamTelemetryState {
        val rt = Runtime.getRuntime()
        val usedMb = ((rt.totalMemory() - rt.freeMemory()).toDouble() / (1024.0 * 1024.0)).roundToInt().coerceAtLeast(1)
        val maxMb = (rt.maxMemory().toDouble() / (1024.0 * 1024.0)).roundToInt().coerceAtLeast(64)
        return RamTelemetryState(
            activeModule = module,
            usedHeapMb = usedMb,
            maxHeapMb = maxMb,
            lastReleasedKb = freedKb,
            lastCleanupReason = reason
        )
    }
}
