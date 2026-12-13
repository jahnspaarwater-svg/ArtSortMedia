package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.data.MediaFileEntity
import com.example.data.MediaType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Persistent Disk LRU Thumbnail Cache (WebP) + Fast Memory LruCache for:
 * - Images (sampled decode)
 * - Videos (MediaMetadataRetriever scaled frame)
 * - PDFs (PdfRenderer page 0)
 * - 3D Models (STL fast projected silhouette preview)
 *
 * Keeps Explorer folders with hundreds of rich media files opening instantaneously.
 */
object PersistentThumbnailDiskCache {

    private const val CACHE_DIR_NAME = "swipedeck_thumbs_v1"

    private val ramCache = object : LruCache<String, Bitmap>(14 * 1024) { // 14 MB KB-units
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    private fun cacheDir(context: Context): File =
        File(context.cacheDir, CACHE_DIR_NAME).apply { if (!exists()) mkdirs() }

    private fun cacheKey(file: File, targetPx: Int): String {
        val raw = "${file.absolutePath}|${file.lastModified()}|${file.length()}|$targetPx"
        val digest = MessageDigest.getInstance("SHA-1").digest(raw.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun getMemoryCached(file: File, targetPx: Int = 256): Bitmap? {
        val bmp = ramCache.get(cacheKey(file, targetPx))
        return if (bmp != null && !bmp.isRecycled) bmp else null
    }

    suspend fun loadOrGenerateThumbnail(
        context: Context,
        file: File,
        targetPx: Int = 256,
        maxDiskBudgetMb: Int = 96
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (!file.exists() || !file.isFile) return@withContext null
        val key = cacheKey(file, targetPx)

        // 1. RAM L1 Hit
        ramCache.get(key)?.takeIf { !it.isRecycled }?.let { return@withContext it }

        // 2. Persistent Disk L2 Hit
        val dir = cacheDir(context)
        val diskFile = File(dir, "$key.webp")
        if (diskFile.exists() && diskFile.length() > 64L) {
            val decoded = runCatching { BitmapFactory.decodeFile(diskFile.absolutePath) }.getOrNull()
            if (decoded != null) {
                diskFile.setLastModified(System.currentTimeMillis()) // Touch LRU timestamp
                ramCache.put(key, decoded)
                return@withContext decoded
            }
        }

        // 3. Generate based on file extension
        val ext = file.extension.lowercase(Locale.ROOT)
        val generated: Bitmap = when (ext) {
            "jpg", "jpeg", "png", "webp", "bmp", "heic", "gif" -> decodeSampledImage(file, targetPx)
            "mp4", "mkv", "mov", "webm", "avi", "m4v" -> decodeVideoFrame(file, targetPx)
            "pdf" -> renderPdfCover(file, targetPx)
            "stl" -> renderStlPreview(file, targetPx)
            else -> null
        } ?: return@withContext null

        // 4. Persist to Disk L2 (WebP) & populate RAM L1
        runCatching {
            val fmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            FileOutputStream(diskFile).use { out ->
                generated.compress(fmt, 80, out)
            }
            trimDiskCacheIfNeeded(dir, maxBytes = maxDiskBudgetMb.coerceIn(32, 256) * 1024L * 1024L)
        }
        ramCache.put(key, generated)
        generated
    }

    fun getDiskCacheStats(context: Context): Pair<Int, Long> {
        val files = cacheDir(context).listFiles() ?: return 0 to 0L
        return files.size to files.sumOf { it.length() }
    }

    fun clearRamOnly() {
        ramCache.evictAll()
    }

    fun clearAll(context: Context) {
        ramCache.evictAll()
        cacheDir(context).listFiles()?.forEach { runCatching { it.delete() } }
    }

    suspend fun prefetchThumbnails(
        context: Context,
        files: List<File>,
        targetPx: Int = 256,
        maxDiskBudgetMb: Int = 96
    ) = withContext(Dispatchers.IO) {
        files.take(12).forEach { file ->
            if (file.isFile && getMemoryCached(file, targetPx) == null) {
                loadOrGenerateThumbnail(context, file, targetPx, maxDiskBudgetMb)
            }
        }
    }

    private fun trimDiskCacheIfNeeded(dir: File, maxBytes: Long) {
        val files = dir.listFiles() ?: return
        var total = files.sumOf { it.length() }
        if (total <= maxBytes) return
        val target = (maxBytes * 0.80).toLong()
        files.sortedBy { it.lastModified() }.forEach { f ->
            if (total <= target) return
            val sz = f.length()
            if (f.delete()) total -= sz
        }
    }

    private fun decodeSampledImage(file: File, targetPx: Int): Bitmap? = runCatching {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
        val maxSide = max(opts.outWidth, opts.outHeight)
        var sample = 1
        while (maxSide / (sample * 2) >= targetPx) sample *= 2
        val raw = BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample }
        ) ?: return null
        scaleDownIfNeeded(raw, targetPx)
    }.getOrNull()

    private fun decodeVideoFrame(file: File, targetPx: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val bmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    1_000_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    targetPx,
                    targetPx
                ) ?: retriever.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, targetPx, targetPx)
            } else {
                retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
            bmp?.let { scaleDownIfNeeded(it, targetPx) }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun renderPdfCover(file: File, targetPx: Int): Bitmap? {
        return try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (renderer.pageCount <= 0) return null
                    renderer.openPage(0).use { page ->
                        val ratio = page.width.toFloat() / page.height.coerceAtLeast(1).toFloat()
                        val w = if (ratio >= 1f) targetPx else (targetPx * ratio).toInt().coerceAtLeast(48)
                        val h = if (ratio >= 1f) (targetPx / ratio).toInt().coerceAtLeast(48) else targetPx
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    }
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun renderStlPreview(file: File, targetPx: Int): Bitmap? = runCatching {
        val bytes = file.readBytes()
        if (bytes.size < 84) return null
        val triCount = ByteBuffer.wrap(bytes, 80, 4).order(ByteOrder.LITTLE_ENDIAN).int
        val expectedBytes = 84L + triCount.toLong() * 50L
        if (triCount <= 0 || expectedBytes > bytes.size.toLong() + 16L) return null

        val stride = max(1, triCount / 900) // Sample up to ~900 triangles for instant crisp preview
        val pts = ArrayList<FloatArray>(min(triCount, 900) * 3)
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var idx = 0
        while (idx < triCount) {
            val base = 84 + idx * 50 + 12
            if (base + 36 > bytes.size) break
            for (v in 0 until 3) {
                val x = buf.getFloat(base + v * 12)
                val y = buf.getFloat(base + v * 12 + 4)
                val z = buf.getFloat(base + v * 12 + 8)
                val px = (x - y) * 0.866f
                val py = (x + y) * 0.45f - z * 0.92f
                if (px < minX) minX = px
                if (px > maxX) maxX = px
                if (py < minY) minY = py
                if (py > maxY) maxY = py
                pts += floatArrayOf(px, py)
            }
            idx += stride
        }
        if (pts.size < 3) return null

        val bmp = Bitmap.createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.parseColor("#0B1324"))
        val span = max(maxX - minX, maxY - minY).coerceAtLeast(0.01f)
        val scale = (targetPx * 0.78f) / span
        val cx = (minX + maxX) * 0.5f
        val cy = (minY + maxY) * 0.5f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2DD4BF")
            strokeWidth = 1.4f
            alpha = 185
        }
        var i = 0
        while (i + 2 < pts.size) {
            val x0 = targetPx * 0.5f + (pts[i][0] - cx) * scale
            val y0 = targetPx * 0.5f + (pts[i][1] - cy) * scale
            val x1 = targetPx * 0.5f + (pts[i + 1][0] - cx) * scale
            val y1 = targetPx * 0.5f + (pts[i + 1][1] - cy) * scale
            val x2 = targetPx * 0.5f + (pts[i + 2][0] - cx) * scale
            val y2 = targetPx * 0.5f + (pts[i + 2][1] - cy) * scale
            canvas.drawLine(x0, y0, x1, y1, paint)
            canvas.drawLine(x1, y1, x2, y2, paint)
            canvas.drawLine(x2, y2, x0, y0, paint)
            i += 3
        }
        bmp
    }.getOrNull()

    private fun scaleDownIfNeeded(raw: Bitmap, targetPx: Int): Bitmap {
        val maxSide = max(raw.width, raw.height)
        if (maxSide <= targetPx) return raw
        val ratio = targetPx.toFloat() / maxSide.toFloat()
        val w = (raw.width * ratio).toInt().coerceAtLeast(1)
        val h = (raw.height * ratio).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(raw, w, h, true)
        if (scaled !== raw) raw.recycle()
        return scaled
    }
}

/**
 * SwipeDeck Smart Pre-Decoder:
 * Quietly pre-decodes neighboring media frames (+1, -1, +2) into a bounded memory LRU cache
 * so fast swiping across photos and video previews renders in 0ms without stutter.
 */
object SwipeDeckPreDecoder {
    private val predecodeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val decodedImages = object : LruCache<String, ImageBitmap>(18 * 1024) { // ~18 MB
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            ((value.width * value.height * 4) / 1024).coerceAtLeast(1)
    }

    fun getPredecoded(uriString: String): ImageBitmap? = decodedImages.get(uriString)

    fun preloadNeighbors(
        context: Context,
        items: List<MediaFileEntity>,
        currentIndex: Int,
        maxEdgePx: Int = 1280
    ) {
        if (items.isEmpty()) return
        val neighborOffsets = listOf(1, -1, 2)
        neighborOffsets.forEach { offset ->
            val idx = currentIndex + offset
            if (idx !in items.indices) return@forEach
            val item = items[idx]
            if (item.mediaType != MediaType.IMAGE && item.mediaType != MediaType.VIDEO) return@forEach
            val key = item.uriString
            if (decodedImages.get(key) != null) return@forEach
            val parsedUri = runCatching { Uri.parse(key) }.getOrNull() ?: return@forEach

            predecodeScope.launch {
                val bmp = when (item.mediaType) {
                    MediaType.IMAGE -> decodeImageUri(context, parsedUri, maxEdgePx)
                    MediaType.VIDEO -> decodeVideoPosterUri(context, parsedUri, 720)
                    else -> null
                }
                if (bmp != null) {
                    decodedImages.put(key, bmp.asImageBitmap())
                }
            }
        }
    }

    fun clear() {
        decodedImages.evictAll()
    }

    private fun decodeImageUri(context: Context, uri: Uri, maxEdgePx: Int): Bitmap? = runCatching {
        val path = if (uri.scheme == "file") uri.path else null
        if (path != null && File(path).exists()) {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, opts)
            val maxSide = max(opts.outWidth, opts.outHeight).coerceAtLeast(1)
            var sample = 1
            while (maxSide / (sample * 2) >= maxEdgePx) sample *= 2
            BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
        } else {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            val maxSide = max(opts.outWidth, opts.outHeight).coerceAtLeast(1)
            var sample = 1
            while (maxSide / (sample * 2) >= maxEdgePx) sample *= 2
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            }
        }
    }.getOrNull()

    private fun decodeVideoPosterUri(context: Context, uri: Uri, targetPx: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, targetPx, targetPx)
            } else {
                retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
}
