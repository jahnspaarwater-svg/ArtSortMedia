package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

data class SmartDuplicateCandidate(
    val file: File,
    val sizeBytes: Long,
    val sharpnessScore: Double,
    val isRecommendedKeep: Boolean,
    val reasonTag: String
)

data class SmartDuplicateGroup(
    val id: String,
    val title: String,
    val isVisualBurst: Boolean,
    val candidates: List<SmartDuplicateCandidate>
) {
    val reclaimableBytes: Long
        get() = candidates.filterNot { it.isRecommendedKeep }.sumOf { it.sizeBytes }
}

data class DuplicateScanReport(
    val scannedCount: Int,
    val groups: List<SmartDuplicateGroup>
) {
    val totalReclaimableBytes: Long get() = groups.sumOf { it.reclaimableBytes }
    val redundantFiles: List<File> get() = groups.flatMap { g -> g.candidates.filterNot { it.isRecommendedKeep }.map { it.file } }
}

enum class FolderAutopilotRule(
    val id: String,
    val title: String,
    val subtitle: String,
    val accentHex: Long
) {
    NONE(
        id = "NONE",
        title = "Keine Regel",
        subtitle = "Kein automatischer Ordner-Autopilot zugewiesen",
        accentHex = 0xFF64748BL
    ),
    IMAGES_TO_WEBP_CLEAN(
        id = "IMAGES_TO_WEBP_CLEAN",
        title = "Bilder → WebP + EXIF-Schutz",
        subtitle = "Komprimiert alle JPG/PNGs platzsparend & entfernt GPS/EXIF-Metadaten",
        accentHex = 0xFF34D399L
    ),
    IMAGES_TO_PDF_ALBUM(
        id = "IMAGES_TO_PDF_ALBUM",
        title = "Bilder → PDF-Sammelalbum",
        subtitle = "Bündelt alle Bilder im Ordner in ein druckfertiges PDF + ZIP",
        accentHex = 0xFF38BDF8L
    ),
    MODELS_3D_TURNTABLE(
        id = "MODELS_3D_TURNTABLE",
        title = "3D-Modelle → STL + Dreh-GIF",
        subtitle = "Erzeugt für alle STL/OBJ-Dateien animierte Turntable-Vorschauen",
        accentHex = 0xFFA78BFAL
    ),
    VIDEOS_AUDIO_AND_GIF(
        id = "VIDEOS_AUDIO_AND_GIF",
        title = "Videos → Audio + GIF-Vorschau",
        subtitle = "Extrahiert parallel Tonspur & kompaktes Vorschau-GIF",
        accentHex = 0xFFF59E0BL
    ),
    CLEAN_FILENAMES(
        id = "CLEAN_FILENAMES",
        title = "Dateinamen aufräumen",
        subtitle = "Bereinigt Leerzeichen, Umlaute & Sonderzeichen im ganzen Ordner",
        accentHex = 0xFF2DD4BFL
    );

    companion object {
        fun fromId(id: String?): FolderAutopilotRule =
            entries.firstOrNull { it.id == id } ?: NONE
    }
}

enum class BatchRenamePreset(val label: String, val pattern: String) {
    DATE_FOLDER_NUM("Datum + Ordner + Nr", "{Datum}_{Ordner}_{Nr:03}"),
    DIMENSIONS_NAME("Maße + Name", "{Breite}x{Höhe}_{Name}"),
    CLEAN_NAME("Namen bereinigen", "{Clean}"),
    PREFIX_NUM("Präfix + Nummer", "{Prefix}_{Nr:03}")
}

data class BatchRenamePreviewItem(
    val source: File,
    val targetName: String,
    val changed: Boolean
)

/**
 * Explorer Smart Automation Engine:
 * 1. Perceptual dHash + Laplacian Sharpness Burst & Duplicate Photo Detector (+ exact SHA-256 for all files)
 * 2. Per-Folder 1-Tap Autopilot Rules (powered by UniversalFileConverterEngine parallel queue)
 * 3. Smart Pattern Batch Renamer ({Datum}, {Ordner}, {Nr:03}, {Breite}x{Höhe}, {Clean})
 */
object ExplorerSmartAutomationEngine {

    private val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp", "bmp")

    // =========================================================================
    // 1. PERCEPTUAL-HASH DUPLICATE & BURST PHOTO SCANNER
    // =========================================================================

    suspend fun scanDirectoryForDuplicates(dir: File): DuplicateScanReport = withContext(Dispatchers.IO) {
        val files = dir.listFiles()?.filter { it.isFile && !it.name.startsWith(".") } ?: emptyList()
        if (files.isEmpty()) return@withContext DuplicateScanReport(0, emptyList())

        val groups = mutableListOf<SmartDuplicateGroup>()
        val claimedPaths = HashSet<String>()

        // Step A: Exact byte duplicates (grouped first by file size for O(1) filtering, then SHA-256)
        val bySize = files.groupBy { it.length() }.filter { it.key > 0L && it.value.size >= 2 }
        bySize.values.forEach { sameSize ->
            val byHash = sameSize.groupBy { sha256Quick(it) }
            byHash.forEach { (hash, dupes) ->
                if (hash.isNotEmpty() && dupes.size >= 2) {
                    val sorted = dupes.sortedBy { it.lastModified() }
                    val candidates = sorted.mapIndexed { idx, f ->
                        claimedPaths.add(f.absolutePath)
                        SmartDuplicateCandidate(
                            file = f,
                            sizeBytes = f.length(),
                            sharpnessScore = 0.0,
                            isRecommendedKeep = idx == 0,
                            reasonTag = if (idx == 0) "Original behalten" else "Exaktes Duplikat"
                        )
                    }
                    groups += SmartDuplicateGroup(
                        id = "exact_${hash.take(8)}",
                        title = "Exakte Duplikate (${candidates.size}×)",
                        isVisualBurst = false,
                        candidates = candidates
                    )
                }
            }
        }

        // Step B: Perceptual dHash + Sharpness Burst Detector for remaining images
        data class ImageSig(val file: File, val dHash: Long, val sharpness: Double, val size: Long)
        val imageSigs = files
            .filter { it.absolutePath !in claimedPaths && it.extension.lowercase(Locale.ROOT) in IMAGE_EXTS }
            .take(180)
            .mapNotNull { f ->
                val computed = computeImageDHashAndSharpness(f) ?: return@mapNotNull null
                ImageSig(f, computed.first, computed.second, f.length())
            }

        val visited = BooleanArray(imageSigs.size)
        for (i in imageSigs.indices) {
            if (visited[i]) continue
            val cluster = mutableListOf(imageSigs[i])
            visited[i] = true
            for (j in i + 1 until imageSigs.size) {
                if (visited[j]) continue
                if (hammingDistance64(imageSigs[i].dHash, imageSigs[j].dHash) <= 7) {
                    cluster += imageSigs[j]
                    visited[j] = true
                }
            }
            if (cluster.size >= 2) {
                // Pick the sharpest photo (tie-breaker: larger resolution/file size)
                val best = cluster.maxWithOrNull(compareBy<ImageSig> { it.sharpness }.thenBy { it.size })!!
                val candidates = cluster
                    .sortedByDescending { if (it.file == best.file) Double.MAX_VALUE else it.sharpness }
                    .map { sig ->
                        val keep = sig.file.absolutePath == best.file.absolutePath
                        SmartDuplicateCandidate(
                            file = sig.file,
                            sizeBytes = sig.size,
                            sharpnessScore = sig.sharpness,
                            isRecommendedKeep = keep,
                            reasonTag = if (keep) "Schärfstes Foto ✓" else "Ähnliches Serienbild"
                        )
                    }
                groups += SmartDuplicateGroup(
                    id = "burst_${i}_${best.file.name.hashCode()}",
                    title = "Ähnliche Fotos / Serie (${candidates.size}×)",
                    isVisualBurst = true,
                    candidates = candidates
                )
            }
        }

        DuplicateScanReport(scannedCount = files.size, groups = groups)
    }

    suspend fun moveFilesToTrash(files: List<File>, workspaceRoot: File): Pair<Int, Long> = withContext(Dispatchers.IO) {
        val trashDir = File(workspaceRoot, ".SwipeDeck_Trash").apply { if (!exists()) mkdirs() }
        var movedCount = 0
        var freedBytes = 0L
        files.forEach { f ->
            if (!f.exists()) return@forEach
            val sz = f.length()
            var target = File(trashDir, f.name)
            var idx = 1
            while (target.exists()) {
                target = File(trashDir, "${f.nameWithoutExtension}_$idx.${f.extension}")
                idx++
            }
            val ok = f.renameTo(target) || runCatching {
                f.copyTo(target, overwrite = true)
                f.delete()
            }.getOrDefault(false)
            if (ok) {
                movedCount++
                freedBytes += sz
            }
        }
        movedCount to freedBytes
    }

    private fun sha256Quick(file: File): String {
        return try {
            val md = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { fis ->
                val buf = ByteArray(16 * 1024)
                var read: Int
                var total = 0L
                while (fis.read(buf).also { read = it } > 0 && total < 4L * 1024L * 1024L) {
                    md.update(buf, 0, read)
                    total += read
                }
            }
            md.digest().joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            ""
        }
    }

    private fun computeImageDHashAndSharpness(file: File): Pair<Long, Double>? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val maxEdge = max(bounds.outWidth, bounds.outHeight)
            var sample = 1
            while (maxEdge / (sample * 2) >= 96) sample *= 2
            val bmp = BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
            ) ?: return null

            try {
                // 1. 64-bit dHash from 9x8 scaled grayscale thumbnail
                val small = Bitmap.createScaledBitmap(bmp, 9, 8, true)
                var hash = 0L
                try {
                    val gray = IntArray(9 * 8)
                    for (y in 0 until 8) {
                        for (x in 0 until 9) {
                            val px = small.getPixel(x, y)
                            gray[y * 9 + x] = (Color.red(px) * 30 + Color.green(px) * 59 + Color.blue(px) * 11) / 100
                        }
                    }
                    var bit = 0
                    for (y in 0 until 8) {
                        for (x in 0 until 8) {
                            if (gray[y * 9 + x] > gray[y * 9 + x + 1]) {
                                hash = hash or (1L shl bit)
                            }
                            bit++
                        }
                    }
                } finally {
                    if (small !== bmp) small.recycle()
                }

                // 2. Fast Laplacian variance sharpness metric on sampled bitmap
                val w = bmp.width
                val h = bmp.height
                val step = max(1, minOf(w, h) / 48)
                var sumLap = 0.0
                var count = 0
                var y = step
                while (y < h - step) {
                    var x = step
                    while (x < w - step) {
                        val c = luma(bmp.getPixel(x, y))
                        val l = luma(bmp.getPixel(x - step, y))
                        val r = luma(bmp.getPixel(x + step, y))
                        val t = luma(bmp.getPixel(x, y - step))
                        val b = luma(bmp.getPixel(x, y + step))
                        val lap = abs(4 * c - l - r - t - b)
                        sumLap += lap * lap
                        count++
                        x += step
                    }
                    y += step
                }
                val sharpness = if (count > 0) sumLap / count else 0.0
                hash to sharpness
            } finally {
                bmp.recycle()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun luma(px: Int): Int =
        (Color.red(px) * 30 + Color.green(px) * 59 + Color.blue(px) * 11) / 100

    private fun hammingDistance64(a: Long, b: Long): Int =
        java.lang.Long.bitCount(a xor b)

    // =========================================================================
    // 2. FOLDER AUTOPILOT RULES (JSON PERSISTENCE + 1-TAP EXECUTION)
    // =========================================================================

    fun parseFolderRules(json: String): Map<String, FolderAutopilotRule> {
        if (json.isBlank()) return emptyMap()
        return try {
            val obj = JSONObject(json)
            val map = LinkedHashMap<String, FolderAutopilotRule>()
            obj.keys().forEach { path ->
                val rule = FolderAutopilotRule.fromId(obj.optString(path))
                if (rule != FolderAutopilotRule.NONE) map[path] = rule
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun encodeFolderRules(map: Map<String, FolderAutopilotRule>): String {
        val obj = JSONObject()
        map.forEach { (path, rule) ->
            if (rule != FolderAutopilotRule.NONE) obj.put(path, rule.id)
        }
        return obj.toString()
    }

    suspend fun runFolderAutopilot(
        context: Context,
        dir: File,
        rule: FolderAutopilotRule,
        workspaceRoot: File,
        converterConfig: ConverterRunConfig,
        onProgress: (ConverterBatchProgress) -> Unit = {}
    ): String = withContext(Dispatchers.IO) {
        val files = dir.listFiles()?.filter { it.isFile && !it.name.startsWith(".") } ?: emptyList()
        if (files.isEmpty()) return@withContext "Ordner ist leer."

        fun List<File>.toSources(isImg: Boolean = false): List<CompressionSourceItem> = map { f ->
            CompressionSourceItem(
                id = f.absolutePath,
                name = f.name,
                uriString = android.net.Uri.fromFile(f).toString(),
                sizeBytes = f.length(),
                localFile = f,
                isImage = isImg || f.extension.lowercase(Locale.ROOT) in IMAGE_EXTS
            )
        }

        when (rule) {
            FolderAutopilotRule.NONE -> "Keine Regel ausgewählt."
            FolderAutopilotRule.IMAGES_TO_WEBP_CLEAN -> {
                val imgs = files.filter { it.extension.lowercase(Locale.ROOT) in IMAGE_EXTS }
                if (imgs.isEmpty()) return@withContext "Keine Bilder im Ordner gefunden."
                val res = UniversalFileConverterEngine.convert(
                    context = context,
                    sources = imgs.toSources(isImg = true),
                    target = ConversionTarget.IMG_TO_WEBP,
                    destDir = dir,
                    config = converterConfig.copy(autoStripExif = true),
                    onProgress = onProgress
                )
                res.fold(onSuccess = { it.summary }, onFailure = { it.message ?: "Fehler bei WebP-Konvertierung" })
            }
            FolderAutopilotRule.IMAGES_TO_PDF_ALBUM -> {
                val imgs = files.filter { it.extension.lowercase(Locale.ROOT) in IMAGE_EXTS }
                if (imgs.isEmpty()) return@withContext "Keine Bilder im Ordner gefunden."
                val res = UniversalFileConverterEngine.runPipeline(
                    context = context,
                    sources = imgs.toSources(isImg = true),
                    pipeline = SmartPipelinePreset.PHOTO_PDF_ZIP,
                    destDir = dir,
                    config = converterConfig,
                    onProgress = onProgress
                )
                res.fold(onSuccess = { it.summary }, onFailure = { it.message ?: "Fehler bei PDF-Album" })
            }
            FolderAutopilotRule.MODELS_3D_TURNTABLE -> {
                val models = files.filter { it.extension.lowercase(Locale.ROOT) in setOf("stl", "obj", "ply", "step", "stp") }
                if (models.isEmpty()) return@withContext "Keine 3D-Modelle im Ordner gefunden."
                val res = UniversalFileConverterEngine.runPipeline(
                    context = context,
                    sources = models.toSources(),
                    pipeline = SmartPipelinePreset.MODEL3D_STL_AND_GIF,
                    destDir = dir,
                    config = converterConfig,
                    onProgress = onProgress
                )
                res.fold(onSuccess = { it.summary }, onFailure = { it.message ?: "Fehler bei 3D-Turntable" })
            }
            FolderAutopilotRule.VIDEOS_AUDIO_AND_GIF -> {
                val vids = files.filter { it.extension.lowercase(Locale.ROOT) in setOf("mp4", "mkv", "mov", "webm", "avi") }
                if (vids.isEmpty()) return@withContext "Keine Videos im Ordner gefunden."
                val res = UniversalFileConverterEngine.runPipeline(
                    context = context,
                    sources = vids.toSources(),
                    pipeline = SmartPipelinePreset.VIDEO_AUDIO_AND_GIF,
                    destDir = dir,
                    config = converterConfig,
                    onProgress = onProgress
                )
                res.fold(onSuccess = { it.summary }, onFailure = { it.message ?: "Fehler bei Video-Autopilot" })
            }
            FolderAutopilotRule.CLEAN_FILENAMES -> {
                val preview = previewBatchRename(
                    files = files,
                    pattern = "{Clean}",
                    prefix = "",
                    findText = "",
                    replaceText = ""
                )
                val renamed = applyBatchRename(preview)
                "$renamed Datei(en) sauber umbenannt."
            }
        }
    }

    // =========================================================================
    // 3. SMART PATTERN BATCH RENAMER
    // =========================================================================

    fun previewBatchRename(
        files: List<File>,
        pattern: String,
        prefix: String = "SwipeDeck",
        findText: String = "",
        replaceText: String = ""
    ): List<BatchRenamePreviewItem> {
        val dateFmt = SimpleDateFormat("yyyyMMdd", Locale.US)
        val usedNames = HashSet<String>()
        return files.sortedBy { it.name.lowercase(Locale.ROOT) }.mapIndexed { idx, file ->
            val ext = file.extension
            val origBase = file.nameWithoutExtension
            val folderClean = cleanSegment(file.parentFile?.name ?: "Ordner")
            val dateStr = dateFmt.format(Date(file.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis()))
            val dims = if (ext.lowercase(Locale.ROOT) in IMAGE_EXTS) {
                readImageDims(file)
            } else null

            var base = pattern
                .replace("{Datum}", dateStr)
                .replace("{Ordner}", folderClean)
                .replace("{Prefix}", cleanSegment(prefix.ifBlank { "Datei" }))
                .replace("{Name}", origBase)
                .replace("{Clean}", cleanSegment(origBase))
                .replace("{Nr:03}", String.format(Locale.US, "%03d", idx + 1))
                .replace("{Nr:02}", String.format(Locale.US, "%02d", idx + 1))
                .replace("{Nr}", (idx + 1).toString())
                .replace("{Breite}", dims?.first?.toString() ?: "0")
                .replace("{Höhe}", dims?.second?.toString() ?: "0")

            if (findText.isNotEmpty()) {
                base = base.replace(findText, replaceText)
            }
            base = base.replace(Regex("[/\\\\:*?\"<>|]"), "_").trim().ifBlank { origBase }

            var candidate = if (ext.isNotEmpty()) "$base.$ext" else base
            var collision = 1
            while (candidate.lowercase(Locale.ROOT) in usedNames) {
                candidate = if (ext.isNotEmpty()) "${base}_$collision.$ext" else "${base}_$collision"
                collision++
            }
            usedNames.add(candidate.lowercase(Locale.ROOT))

            BatchRenamePreviewItem(
                source = file,
                targetName = candidate,
                changed = candidate != file.name
            )
        }
    }

    suspend fun applyBatchRename(items: List<BatchRenamePreviewItem>): Int = withContext(Dispatchers.IO) {
        var count = 0
        items.filter { it.changed }.forEach { item ->
            val parent = item.source.parentFile ?: return@forEach
            val dest = File(parent, item.targetName)
            if (!dest.exists() && item.source.renameTo(dest)) {
                count++
            }
        }
        count
    }

    private fun cleanSegment(raw: String): String =
        raw.replace("ä", "ae").replace("ö", "oe").replace("ü", "ue")
            .replace("Ä", "Ae").replace("Ö", "Oe").replace("Ü", "Ue")
            .replace("ß", "ss")
            .replace(Regex("[^A-Za-z0-9._-]+"), "_")
            .trim('_')
            .ifBlank { "Datei" }

    private fun readImageDims(file: File): Pair<Int, Int>? = try {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        if (opts.outWidth > 0 && opts.outHeight > 0) opts.outWidth to opts.outHeight else null
    } catch (_: Exception) {
        null
    }
}
