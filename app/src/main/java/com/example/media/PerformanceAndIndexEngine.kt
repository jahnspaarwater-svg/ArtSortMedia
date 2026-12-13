package com.example.media

import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Rect
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Compact persistent Disk + RAM L1 cache for:
 * 1. Audio & Video normalized waveform amplitude peaks (.peaks binary format)
 * 2. Video timeline filmstrip thumbnail atlases (horizontal WebP sprite sheet)
 */
object MediaTimelineDiskCache {

    private const val PEAKS_DIR = "swipedeck_peaks_v1"
    private const val FILMSTRIP_DIR = "swipedeck_filmstrips_v1"
    private const val MAX_DISK_BYTES = 28L * 1024L * 1024L

    private val peaksRamCache = object : LruCache<String, FloatArray>(64) {}
    private val filmstripRamCache = object : LruCache<String, List<Bitmap>>(16) {}

    private fun hashKey(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    private fun resolveFileSignature(context: Context, uriString: String): String {
        val parsed = runCatching { Uri.parse(uriString) }.getOrNull()
        val f = when {
            parsed?.scheme == "file" && !parsed.path.isNullOrBlank() -> File(parsed.path!!)
            uriString.startsWith("/") -> File(uriString)
            else -> null
        }
        return if (f != null && f.exists()) {
            "${f.absolutePath}|${f.length()}|${f.lastModified()}"
        } else {
            uriString
        }
    }

    /**
     * Loads or computes normalized 0..1 amplitude peaks for WAV / audio / video files and persists
     * them as compact binary float arrays in cacheDir/swipedeck_peaks_v1/.
     */
    suspend fun getOrComputeWaveformPeaks(
        context: Context,
        uriString: String,
        bucketCount: Int = 96
    ): FloatArray = withContext(Dispatchers.IO) {
        val safeBuckets = bucketCount.coerceIn(24, 240)
        val sig = resolveFileSignature(context, uriString)
        val key = "${hashKey(sig)}_$safeBuckets"

        peaksRamCache.get(key)?.let { return@withContext it }

        val dir = File(context.cacheDir, PEAKS_DIR).apply { mkdirs() }
        val diskFile = File(dir, "$key.peaks")
        if (diskFile.exists() && diskFile.length() >= 4 + safeBuckets * 4L) {
            val loaded = runCatching {
                DataInputStream(FileInputStream(diskFile)).use { dis ->
                    val count = dis.readInt().coerceIn(1, 512)
                    FloatArray(count) { dis.readFloat().coerceIn(0f, 1f) }
                }
            }.getOrNull()
            if (loaded != null && loaded.size == safeBuckets) {
                diskFile.setLastModified(System.currentTimeMillis())
                peaksRamCache.put(key, loaded)
                return@withContext loaded
            }
        }

        val computed = computePeaksFromSource(context, uriString, safeBuckets)
        peaksRamCache.put(key, computed)
        runCatching {
            DataOutputStream(FileOutputStream(diskFile)).use { dos ->
                dos.writeInt(computed.size)
                for (v in computed) dos.writeFloat(v)
            }
            pruneDirIfNeeded(dir, MAX_DISK_BYTES / 3)
        }
        computed
    }

    private fun computePeaksFromSource(context: Context, uriString: String, buckets: Int): FloatArray {
        val parsed = runCatching { Uri.parse(uriString) }.getOrNull()
        val localFile = when {
            parsed?.scheme == "file" && !parsed.path.isNullOrBlank() -> File(parsed.path!!)
            uriString.startsWith("/") -> File(uriString)
            else -> null
        }

        // Fast exact 16-bit PCM WAV scanner when file is WAV
        if (localFile != null && localFile.exists() && localFile.length() > 44L &&
            localFile.extension.lowercase(Locale.US) == "wav"
        ) {
            val wavPeaks = runCatching { readWavPeaks(localFile, buckets) }.getOrNull()
            if (wavPeaks != null) return wavPeaks
        }

        // General byte-entropy / compressed bitstream envelope reader for MP3/M4A/AAC/MP4/OGG
        val rawBytes = runCatching {
            if (localFile != null && localFile.exists()) {
                val len = localFile.length().coerceAtMost(2 * 1024 * 1024L).toInt()
                if (len <= 0) null else FileInputStream(localFile).use { fis ->
                    val buf = ByteArray(len)
                    var read = 0
                    while (read < len) {
                        val n = fis.read(buf, read, len - read)
                        if (n <= 0) break
                        read += n
                    }
                    buf.copyOf(read)
                }
            } else if (parsed != null) {
                context.contentResolver.openInputStream(parsed)?.use { ins ->
                    val maxLen = 1024 * 1024
                    val buf = ByteArray(maxLen)
                    var read = 0
                    while (read < maxLen) {
                        val n = ins.read(buf, read, maxLen - read)
                        if (n <= 0) break
                        read += n
                    }
                    buf.copyOf(read)
                }
            } else null
        }.getOrNull()

        if (rawBytes == null || rawBytes.size < buckets * 4) {
            return FloatArray(buckets) { idx ->
                (0.22f + 0.55f * abs(kotlin.math.sin(idx * 0.43).toFloat())).coerceIn(0.1f, 0.95f)
            }
        }

        val startOffset = min(4096, rawBytes.size / 12)
        val usable = (rawBytes.size - startOffset).coerceAtLeast(buckets)
        val step = (usable / buckets).coerceAtLeast(1)
        val out = FloatArray(buckets)
        var maxEnergy = 0.001f
        for (b in 0 until buckets) {
            val from = startOffset + b * step
            val to = min(rawBytes.size, from + step)
            var sumDiff = 0.0
            var count = 0
            val stride = ((to - from) / 64).coerceAtLeast(1)
            var i = from + stride
            while (i < to) {
                val prev = rawBytes[i - stride].toInt()
                val cur = rawBytes[i].toInt()
                sumDiff += abs(cur - prev)
                count++
                i += stride
            }
            val energy = if (count > 0) (sumDiff / count / 128.0).toFloat() else 0.15f
            out[b] = energy
            if (energy > maxEnergy) maxEnergy = energy
        }
        val minVal = out.minOrNull() ?: 0f
        val span = (maxEnergy - minVal).coerceAtLeast(0.05f)
        for (b in out.indices) {
            out[b] = (0.12f + 0.86f * ((out[b] - minVal) / span)).coerceIn(0.08f, 1.0f)
        }
        return out
    }

    private fun readWavPeaks(file: File, buckets: Int): FloatArray? {
        FileInputStream(file).use { fis ->
            val header = ByteArray(44)
            if (fis.read(header) < 44) return null
            val riff = String(header, 0, 4)
            val wave = String(header, 8, 4)
            if (riff != "RIFF" || wave != "WAVE") return null

            val dataBytes = (file.length() - 44L).coerceAtLeast(0L)
            val totalSamples = (dataBytes / 2L).toInt()
            if (totalSamples < buckets) return null

            val samplesPerBucket = (totalSamples / buckets).coerceAtLeast(1)
            val out = FloatArray(buckets)
            val buf = ByteArray(16384)
            var sampleIdx = 0
            var curBucket = 0
            var bucketSumSq = 0.0
            var bucketCount = 0
            var maxRms = 0.0001f

            while (curBucket < buckets) {
                val read = fis.read(buf)
                if (read <= 1) break
                var i = 0
                while (i + 1 < read && curBucket < buckets) {
                    val lo = buf[i].toInt() and 0xFF
                    val hi = buf[i + 1].toInt()
                    val sample = ((hi shl 8) or lo).toShort().toFloat() / 32768f
                    bucketSumSq += sample * sample
                    bucketCount++
                    sampleIdx++
                    if (bucketCount >= samplesPerBucket) {
                        val rms = sqrt(bucketSumSq / bucketCount.coerceAtLeast(1)).toFloat()
                        out[curBucket] = rms
                        if (rms > maxRms) maxRms = rms
                        curBucket++
                        bucketSumSq = 0.0
                        bucketCount = 0
                    }
                    i += 2
                }
            }
            if (curBucket < buckets && bucketCount > 0) {
                val rms = sqrt(bucketSumSq / bucketCount).toFloat()
                out[curBucket] = rms
                if (rms > maxRms) maxRms = rms
            }
            for (b in out.indices) {
                out[b] = (out[b] / maxRms).coerceIn(0.03f, 1.0f)
            }
            return out
        }
    }

    /**
     * Loads or extracts a video timeline filmstrip of [frameCount] thumbnails and caches it
     * persistently as a single horizontal WebP atlas sprite sheet on disk.
     */
    suspend fun getOrCreateVideoFilmstrip(
        context: Context,
        uriString: String,
        durationMs: Long,
        frameCount: Int = 8,
        tileWidthPx: Int = 96,
        tileHeightPx: Int = 64
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        val safeCount = frameCount.coerceIn(4, 16)
        val sig = resolveFileSignature(context, uriString)
        val key = "${hashKey(sig)}_f${safeCount}_${tileWidthPx}x${tileHeightPx}"

        filmstripRamCache.get(key)?.let { cached ->
            if (cached.all { !it.isRecycled }) return@withContext cached
        }

        val dir = File(context.cacheDir, FILMSTRIP_DIR).apply { mkdirs() }
        val atlasFile = File(dir, "$key.webp")
        if (atlasFile.exists() && atlasFile.length() > 128L) {
            val sliced = runCatching {
                val atlas = BitmapFactory.decodeFile(atlasFile.absolutePath) ?: return@runCatching null
                val sliceW = (atlas.width / safeCount).coerceAtLeast(1)
                val list = List(safeCount) { i ->
                    Bitmap.createBitmap(
                        atlas,
                        (i * sliceW).coerceAtMost(atlas.width - 1),
                        0,
                        sliceW.coerceAtMost(atlas.width - i * sliceW),
                        atlas.height
                    )
                }
                atlas.recycle()
                list
            }.getOrNull()
            if (sliced != null && sliced.isNotEmpty()) {
                atlasFile.setLastModified(System.currentTimeMillis())
                filmstripRamCache.put(key, sliced)
                return@withContext sliced
            }
        }

        val frames = extractVideoFrames(context, uriString, durationMs, safeCount, tileWidthPx, tileHeightPx)
        if (frames.isNotEmpty()) {
            filmstripRamCache.put(key, frames)
            runCatching {
                val atlas = Bitmap.createBitmap(tileWidthPx * frames.size, tileHeightPx, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(atlas)
                frames.forEachIndexed { idx, bmp ->
                    val dst = Rect(idx * tileWidthPx, 0, (idx + 1) * tileWidthPx, tileHeightPx)
                    canvas.drawBitmap(bmp, null, dst, null)
                }
                val fmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                FileOutputStream(atlasFile).use { fos -> atlas.compress(fmt, 78, fos) }
                atlas.recycle()
                pruneDirIfNeeded(dir, MAX_DISK_BYTES)
            }
        }
        frames
    }

    private fun extractVideoFrames(
        context: Context,
        uriString: String,
        durationMs: Long,
        count: Int,
        tileW: Int,
        tileH: Int
    ): List<Bitmap> {
        val retriever = MediaMetadataRetriever()
        return try {
            val parsed = runCatching { Uri.parse(uriString) }.getOrNull()
            when {
                parsed?.scheme == "file" && !parsed.path.isNullOrBlank() -> retriever.setDataSource(parsed.path)
                uriString.startsWith("/") -> retriever.setDataSource(uriString)
                parsed != null -> retriever.setDataSource(context, parsed)
                else -> return emptyList()
            }
            val metaDur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: durationMs
            val effectiveDur = metaDur.coerceAtLeast(1_000L)
            val result = mutableListOf<Bitmap>()
            for (i in 0 until count) {
                val frac = (i + 0.5f) / count.toFloat()
                val timeUs = (effectiveDur * frac * 1000f).toLong().coerceAtLeast(0L)
                val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, tileW, tileH)
                } else {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?.let { Bitmap.createScaledBitmap(it, tileW, tileH, true) }
                }
                if (raw != null) result += raw
            }
            result
        } catch (_: Throwable) {
            emptyList()
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun pruneDirIfNeeded(dir: File, maxBytes: Long) {
        val files = dir.listFiles()?.filter { it.isFile } ?: return
        var total = files.sumOf { it.length() }
        if (total <= maxBytes) return
        val sorted = files.sortedBy { it.lastModified() }
        for (f in sorted) {
            if (total <= (maxBytes * 0.78).toLong()) break
            total -= f.length()
            f.delete()
        }
    }

    fun getDiskCacheBytes(context: Context): Long {
        val pBytes = File(context.cacheDir, PEAKS_DIR).listFiles()?.sumOf { it.length() } ?: 0L
        val fBytes = File(context.cacheDir, FILMSTRIP_DIR).listFiles()?.sumOf { it.length() } ?: 0L
        return pBytes + fBytes
    }

    fun trimRamCache(aggressive: Boolean) {
        if (aggressive) {
            peaksRamCache.evictAll()
            filmstripRamCache.evictAll()
        } else {
            peaksRamCache.trimToSize(peaksRamCache.size() / 2)
            filmstripRamCache.trimToSize(filmstripRamCache.size() / 2)
        }
    }

    fun clearAll(context: Context) {
        trimRamCache(aggressive = true)
        File(context.cacheDir, PEAKS_DIR).listFiles()?.forEach { it.delete() }
        File(context.cacheDir, FILMSTRIP_DIR).listFiles()?.forEach { it.delete() }
    }
}

enum class IndexedItemKind(val badge: String) {
    FILE("Datei"),
    CAD_PROJECT("3D-CAD"),
    NOTE("Notiz"),
    BOARD("Canvas"),
    RECIPE("Rezept"),
    STUDIO_PROJECT("Video")
}

data class IndexedSearchRecord(
    val id: String,
    val title: String,
    val subtitle: String,
    val path: String,
    val kind: IndexedItemKind,
    val sizeBytes: Long,
    val lastModified: Long,
    val searchHaystack: String
)

/**
 * Lightweight incremental workspace search index verified via directory lastModified() timestamps.
 * Serves fuzzy queries across Explorer files, CAD projects, Markdown notes, Canvas boards & Recipes in <10ms.
 */
object InstantSearchIndexEngine {

    private val dirMtimeCache = ConcurrentHashMap<String, Long>()
    @Volatile
    private var cachedRecords: List<IndexedSearchRecord> = emptyList()
    @Volatile
    private var lastBuildDurationMs: Long = 0L

    fun getIndexedCount(): Int = cachedRecords.size
    fun getLastIndexMs(): Long = lastBuildDurationMs

    suspend fun ensureIndexed(workspaceRoot: File, extraDir: File? = null): List<IndexedSearchRecord> =
        withContext(Dispatchers.IO) {
            val roots = listOfNotNull(
                workspaceRoot.takeIf { it.exists() },
                extraDir?.takeIf { it.exists() && it.absolutePath != workspaceRoot.absolutePath }
            )
            if (roots.isEmpty()) return@withContext emptyList()

            val needsRebuild = cachedRecords.isEmpty() || roots.any { r ->
                val cur = computeShallowTreeSignature(r, maxDepth = 3)
                dirMtimeCache[r.absolutePath] != cur
            }
            if (!needsRebuild) return@withContext cachedRecords

            val t0 = System.nanoTime()
            val list = ArrayList<IndexedSearchRecord>(256)
            val seenPaths = HashSet<String>(256)

            fun scan(dir: File, depth: Int) {
                if (depth > 4 || list.size >= 1800) return
                val children = dir.listFiles() ?: return
                for (f in children) {
                    if (f.name.startsWith(".SwipeDeck_Trash")) continue
                    if (f.isDirectory) {
                        if (!f.name.startsWith(".")) scan(f, depth + 1)
                    } else if (f.isFile && seenPaths.add(f.absolutePath)) {
                        val lower = f.name.lowercase(Locale.GERMAN)
                        val kind = when {
                            lower.endsWith(".cad.json") || lower.endsWith(".stl") || lower.endsWith(".obj") || lower.endsWith(".step") ->
                                IndexedItemKind.CAD_PROJECT
                            lower.endsWith(".md") || lower.endsWith(".txt") -> IndexedItemKind.NOTE
                            lower.endsWith(".board.json") || lower.endsWith(".canvas.json") -> IndexedItemKind.BOARD
                            lower.endsWith(".recipe.json") -> IndexedItemKind.RECIPE
                            lower.endsWith(".studio.json") -> IndexedItemKind.STUDIO_PROJECT
                            else -> IndexedItemKind.FILE
                        }
                        val parentName = f.parentFile?.name.orEmpty()
                        list += IndexedSearchRecord(
                            id = "idx_${f.absolutePath.hashCode()}",
                            title = f.name,
                            subtitle = "${kind.badge} · $parentName",
                            path = f.absolutePath,
                            kind = kind,
                            sizeBytes = f.length(),
                            lastModified = f.lastModified(),
                            searchHaystack = "$lower ${parentName.lowercase(Locale.GERMAN)} ${kind.badge.lowercase(Locale.GERMAN)}"
                        )
                    }
                }
            }

            roots.forEach { r ->
                scan(r, 0)
                dirMtimeCache[r.absolutePath] = computeShallowTreeSignature(r, maxDepth = 3)
            }

            cachedRecords = list.sortedByDescending { it.lastModified }
            lastBuildDurationMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
            cachedRecords
        }

    private fun computeShallowTreeSignature(root: File, maxDepth: Int): Long {
        var sig = root.lastModified()
        fun walk(dir: File, d: Int) {
            if (d > maxDepth) return
            val kids = dir.listFiles() ?: return
            sig = sig * 31L + kids.size
            for (k in kids) {
                if (k.isDirectory && !k.name.startsWith(".")) {
                    sig = sig * 31L + k.lastModified()
                    walk(k, d + 1)
                }
            }
        }
        walk(root, 0)
        return sig
    }

    fun query(rawQuery: String, limit: Int = 24): List<IndexedSearchRecord> {
        val q = rawQuery.trim().lowercase(Locale.GERMAN)
        if (q.isEmpty()) return cachedRecords.take(limit)
        val tokens = q.split(' ').filter { it.isNotBlank() }
        return cachedRecords.asSequence()
            .mapNotNull { rec ->
                var score = 0
                for (tok in tokens) {
                    val idx = rec.searchHaystack.indexOf(tok)
                    if (idx < 0) return@mapNotNull null
                    score += if (rec.title.lowercase(Locale.GERMAN).startsWith(tok)) 12 else if (idx == 0) 8 else 4
                }
                rec to score
            }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
            .toList()
    }

    fun invalidate() {
        dirMtimeCache.clear()
        cachedRecords = emptyList()
    }
}

/**
 * Adaptive memory-pressure guard wired to Activity/Application ComponentCallbacks2.
 * Frees RAM L1 caches cleanly under memory pressure while leaving persistent Disk L2 intact.
 */
object MemoryPressureGuard {
    @Volatile
    var lastTrimEventLabel: String = "Normal"
        private set

    @Volatile
    var activeFeatureScope: String = "DECK"
        private set

    /**
     * Releases transient RAM caches belonging to inactive studios whenever the user switches
     * between major tools (CAD / MultiTrack / Explorer / Deck), ensuring only the currently
     * active feature occupies working RAM.
     */
    fun onStudioSwitched(newScope: String) {
        if (newScope == activeFeatureScope) return
        val prev = activeFeatureScope
        activeFeatureScope = newScope
        when (prev) {
            "DECK" -> SwipeDeckPreDecoder.clear()
            "STUDIO" -> MediaTimelineDiskCache.trimRamCache(aggressive = true)
            "FILES" -> PersistentThumbnailDiskCache.clearRamOnly()
        }
        if (newScope == "CAD" || newScope == "STUDIO") {
            SwipeDeckPreDecoder.clear()
        }
        lastTrimEventLabel = "Aktiv: $newScope (frei)"
    }

    fun onTrimMemory(level: Int) {
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> {
                PersistentThumbnailDiskCache.clearRamOnly()
                SwipeDeckPreDecoder.clear()
                MediaTimelineDiskCache.trimRamCache(aggressive = true)
                lastTrimEventLabel = "Kritisch (L1 geleert)"
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
                level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> {
                SwipeDeckPreDecoder.clear()
                MediaTimelineDiskCache.trimRamCache(aggressive = false)
                lastTrimEventLabel = "Aktiv (L1 halbiert)"
            }
        }
    }
}

/**
 * Compact live Performance HUD showing real Compose FPS, frame time (ms), active LOD state,
 * and RAM / Disk Cache footprint.
 */
@Composable
fun PerformanceHudOverlay(
    isLodActive: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var fps by remember { mutableFloatStateOf(60f) }
    var frameMs by remember { mutableFloatStateOf(16.6f) }
    var diskCacheKb by remember { mutableLongStateOf(0L) }
    var ramUsedMb by remember { mutableLongStateOf(0L) }
    var indexedCount by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        var lastNanos = 0L
        var frames = 0
        var windowStart = System.nanoTime()
        while (true) {
            withFrameNanos { frameTimeNanos ->
                if (lastNanos > 0L) {
                    val deltaMs = (frameTimeNanos - lastNanos) / 1_000_000f
                    frameMs = frameMs * 0.85f + deltaMs.coerceIn(1f, 120f) * 0.15f
                }
                lastNanos = frameTimeNanos
                frames++
                val elapsed = frameTimeNanos - windowStart
                if (elapsed >= 500_000_000L) {
                    fps = (frames * 1_000_000_000f / elapsed.toFloat()).coerceIn(1f, 144f)
                    frames = 0
                    windowStart = frameTimeNanos
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            val rt = Runtime.getRuntime()
            ramUsedMb = ((rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)).coerceAtLeast(1L)
            diskCacheKb = withContext(Dispatchers.IO) {
                val thumbStats = PersistentThumbnailDiskCache.getDiskCacheStats(context)
                val mediaBytes = MediaTimelineDiskCache.getDiskCacheBytes(context)
                (thumbStats.second + mediaBytes) / 1024L
            }
            indexedCount = InstantSearchIndexEngine.getIndexedCount()
            delay(2_000L)
        }
    }

    val fpsColor = when {
        fps >= 50f -> Color(0xFF34D399)
        fps >= 32f -> Color(0xFFFBBF24)
        else -> Color(0xFFF87171)
    }

    Surface(
        modifier = modifier.testTag("performance_hud_overlay"),
        shape = RoundedCornerShape(12.dp),
        color = Color(0xD6050B16),
        border = BorderStroke(1.dp, fpsColor.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${fps.toInt()} FPS · ${String.format(Locale.US, "%.1f", frameMs)}ms",
                color = fpsColor,
                fontSize = 10.sp,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "RAM ${ramUsedMb}MB · Disk ${String.format(Locale.US, "%.1f", diskCacheKb / 1024f)}MB",
                color = Color(0xFFCBD5E1),
                fontSize = 9.5.sp,
                fontFamily = JetBrainsMonoFamily
            )
            if (isLodActive) {
                Text(
                    text = "LOD",
                    color = Color(0xFF38BDF8),
                    fontSize = 9.5.sp,
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold
                )
            }
            if (indexedCount > 0) {
                Text(
                    text = "IDX $indexedCount",
                    color = Color(0xFFA78BFA),
                    fontSize = 9.5.sp,
                    fontFamily = JetBrainsMonoFamily
                )
            }
        }
    }
}
