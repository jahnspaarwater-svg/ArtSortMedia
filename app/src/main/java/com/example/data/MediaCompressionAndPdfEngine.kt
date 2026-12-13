package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import com.example.ui.components.decodeOrientedBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Unified input reference supporting both local [File] entries and content:// [MediaFileEntity] records.
 */
data class CompressionSourceItem(
    val id: String,
    val name: String,
    val uriString: String,
    val sizeBytes: Long = 0L,
    val localFile: File? = null,
    val isImage: Boolean = false
)

enum class CompressImageFormat(val label: String, val ext: String, val mime: String) {
    JPEG("JPG", ".jpg", "image/jpeg"),
    WEBP("WebP", ".webp", "image/webp")
}

data class ImageCompressOptions(
    val quality: Int = 72,
    val maxEdgePx: Int = 1920,
    val format: CompressImageFormat = CompressImageFormat.JPEG
)

data class BatchImageCompressResult(
    val createdFiles: List<File>,
    val totalBeforeBytes: Long,
    val totalAfterBytes: Long,
    val failedCount: Int
) {
    val savedPercent: Int
        get() = if (totalBeforeBytes <= 0L) 0
        else (((totalBeforeBytes - totalAfterBytes).toDouble() / totalBeforeBytes.toDouble()) * 100.0)
            .roundToInt()
            .coerceIn(-99, 99)
}

enum class ZipCompressionLevel(val label: String, val deflaterLevel: Int) {
    FAST("Schnell", Deflater.BEST_SPEED),
    BALANCED("Standard", Deflater.DEFAULT_COMPRESSION),
    MAX("Maximal", Deflater.BEST_COMPRESSION)
}

data class ZipCompressResult(
    val zipFile: File,
    val itemCount: Int,
    val totalBeforeBytes: Long,
    val zipBytes: Long
) {
    val savedPercent: Int
        get() = if (totalBeforeBytes <= 0L) 0
        else (((totalBeforeBytes - zipBytes).toDouble() / totalBeforeBytes.toDouble()) * 100.0)
            .roundToInt()
            .coerceIn(-99, 99)
}

enum class PdfPageSize(val label: String, val widthPt: Int, val heightPt: Int) {
    A4_PORTRAIT("A4 Hoch", 595, 842),
    A4_LANDSCAPE("A4 Quer", 842, 595),
    FIT_IMAGE("Bildgröße", 0, 0)
}

data class PdfExportOptions(
    val fileName: String = "Bilder_Dokument",
    val pageSize: PdfPageSize = PdfPageSize.A4_PORTRAIT,
    val marginPt: Int = 28,
    val highQuality: Boolean = true,
    val addPageNumbers: Boolean = true
)

data class PdfCreateResult(
    val pdfFile: File,
    val pageCount: Int,
    val sizeBytes: Long
)

/**
 * Off-main-thread real Android engine for:
 * 1. Batch Image Compression (EXIF-safe resize + JPG/WebP quality compression)
 * 2. File & Folder ZIP Compression (supports both local Files & content:// Device Library items)
 * 3. Multi-Image PDF Creation via native [PdfDocument]
 */
object MediaCompressionAndPdfEngine {

    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "bmp", "gif", "heic", "heif")

    fun isImageFile(file: File): Boolean =
        file.isFile && file.extension.lowercase() in IMAGE_EXTENSIONS

    fun fromLocalFile(file: File): CompressionSourceItem = CompressionSourceItem(
        id = file.absolutePath,
        name = file.name,
        uriString = Uri.fromFile(file).toString(),
        sizeBytes = if (file.isFile) file.length() else computeDirSize(file),
        localFile = file,
        isImage = isImageFile(file)
    )

    fun fromMediaEntity(entity: MediaFileEntity): CompressionSourceItem {
        val uri = Uri.parse(entity.uriString)
        val local = if (uri.scheme == "file" && uri.path != null) File(uri.path!!).takeIf { it.exists() } else null
        return CompressionSourceItem(
            id = "media_${entity.id}",
            name = entity.name,
            uriString = entity.uriString,
            sizeBytes = entity.sizeBytes.coerceAtLeast(local?.length() ?: 0L),
            localFile = local,
            isImage = entity.mediaType == MediaType.IMAGE
        )
    }

    /**
     * Compresses one or more images into [destDir] as non-destructive `_komp` copies.
     */
    suspend fun compressImages(
        context: Context,
        sources: List<CompressionSourceItem>,
        destDir: File,
        options: ImageCompressOptions
    ): Result<BatchImageCompressResult> = withContext(Dispatchers.IO) {
        runCatching {
            val images = sources.filter { it.isImage }
            require(images.isNotEmpty()) { "Keine Bilder ausgewählt" }
            destDir.mkdirs()

            val created = mutableListOf<File>()
            var totalBefore = 0L
            var totalAfter = 0L
            var failed = 0
            val quality = options.quality.coerceIn(15, 98)

            @Suppress("DEPRECATION")
            val compressFormat = when (options.format) {
                CompressImageFormat.JPEG -> Bitmap.CompressFormat.JPEG
                CompressImageFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    Bitmap.CompressFormat.WEBP
                }
            }

            for (item in images) {
                val beforeSize = querySourceSize(context, item)
                val bmp = decodeOrientedBitmap(
                    context = context,
                    uriString = item.uriString,
                    maxEdgePx = options.maxEdgePx
                )
                if (bmp == null) {
                    failed++
                    continue
                }
                try {
                    val base = item.name.substringBeforeLast('.').ifBlank { "Bild" }
                    val outFile = FileOperations.uniqueTarget(destDir, "${base}_komp${options.format.ext}")
                    // For JPEG, flatten transparency onto white background so PNGs don't turn black
                    val exportBmp = if (options.format == CompressImageFormat.JPEG && bmp.hasAlpha()) {
                        val flat = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
                        val c = Canvas(flat)
                        c.drawColor(Color.WHITE)
                        c.drawBitmap(bmp, 0f, 0f, null)
                        flat
                    } else {
                        bmp
                    }
                    try {
                        FileOutputStream(outFile).use { fos ->
                            exportBmp.compress(compressFormat, quality, fos)
                        }
                    } finally {
                        if (exportBmp !== bmp) exportBmp.recycle()
                    }
                    totalBefore += beforeSize
                    totalAfter += outFile.length()
                    created += outFile
                } finally {
                    bmp.recycle()
                }
            }

            require(created.isNotEmpty()) { "Bilder konnten nicht komprimiert werden" }
            BatchImageCompressResult(
                createdFiles = created,
                totalBeforeBytes = totalBefore,
                totalAfterBytes = totalAfter,
                failedCount = failed
            )
        }
    }

    /**
     * Compresses any mix of local files, folders, and content:// library items into a `.zip` archive
     * with selectable compression level.
     */
    suspend fun compressSourcesToZip(
        context: Context,
        sources: List<CompressionSourceItem>,
        destDir: File,
        archiveName: String,
        level: ZipCompressionLevel = ZipCompressionLevel.BALANCED
    ): Result<ZipCompressResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(sources.isNotEmpty()) { "Keine Dateien ausgewählt" }
            destDir.mkdirs()

            val clean = archiveName.trim().ifBlank { "Archiv" }.let {
                if (it.endsWith(".zip", ignoreCase = true)) it else "$it.zip"
            }
            val zipFile = FileOperations.uniqueTarget(destDir, clean)
            val usedEntryNames = hashSetOf<String>()
            var totalBefore = 0L
            var packedCount = 0
            val buf = ByteArray(16384)

            fun uniqueEntryName(raw: String): String {
                val safe = raw.trimStart('/').replace("..", "_")
                if (usedEntryNames.add(safe)) return safe
                val dot = safe.lastIndexOf('.')
                val base = if (dot > 0) safe.substring(0, dot) else safe
                val ext = if (dot > 0) safe.substring(dot) else ""
                var idx = 2
                while (true) {
                    val candidate = "${base}_$idx$ext"
                    if (usedEntryNames.add(candidate)) return candidate
                    idx++
                }
            }

            ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
                zos.setLevel(level.deflaterLevel)

                fun addLocalFile(file: File, entryPath: String) {
                    if (!file.exists() || !file.isFile || file.absolutePath == zipFile.absolutePath) return
                    val entryName = uniqueEntryName(entryPath)
                    zos.putNextEntry(ZipEntry(entryName))
                    BufferedInputStream(FileInputStream(file)).use { bis ->
                        var read: Int
                        while (bis.read(buf).also { read = it } != -1) {
                            zos.write(buf, 0, read)
                        }
                    }
                    zos.closeEntry()
                    totalBefore += file.length()
                    packedCount++
                }

                for (src in sources) {
                    val local = src.localFile
                    if (local != null && local.exists()) {
                        if (local.isDirectory) {
                            val rootParent = local.parentFile ?: local
                            local.walkTopDown().forEach { child ->
                                if (child.isFile && child.absolutePath != zipFile.absolutePath) {
                                    val rel = child.relativeTo(rootParent).path.replace(File.separatorChar, '/')
                                    addLocalFile(child, rel)
                                }
                            }
                        } else {
                            addLocalFile(local, local.name)
                        }
                    } else {
                        val uri = Uri.parse(src.uriString)
                        val entryName = uniqueEntryName(src.name.ifBlank { "datei_${packedCount + 1}" })
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            zos.putNextEntry(ZipEntry(entryName))
                            var written = 0L
                            var read: Int
                            while (stream.read(buf).also { read = it } != -1) {
                                zos.write(buf, 0, read)
                                written += read
                            }
                            zos.closeEntry()
                            totalBefore += written
                            packedCount++
                        }
                    }
                }
            }

            require(packedCount > 0) { "Keine lesbaren Dateien zum Komprimieren gefunden" }
            ZipCompressResult(
                zipFile = zipFile,
                itemCount = packedCount,
                totalBeforeBytes = totalBefore,
                zipBytes = zipFile.length()
            )
        }
    }

    /**
     * Generates a multi-page PDF document from [orderedImages] using Android's native [PdfDocument].
     */
    suspend fun createPdfFromImages(
        context: Context,
        orderedImages: List<CompressionSourceItem>,
        destDir: File,
        options: PdfExportOptions
    ): Result<PdfCreateResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(orderedImages.isNotEmpty()) { "Mindestens ein Bild auswählen" }
            destDir.mkdirs()

            val cleanName = options.fileName.trim().ifBlank { "Bilder_Dokument" }.let {
                if (it.endsWith(".pdf", ignoreCase = true)) it else "$it.pdf"
            }
            val pdfFile = FileOperations.uniqueTarget(destDir, cleanName)
            val maxEdge = if (options.highQuality) 2048 else 1280
            val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val pageNumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(150, 90, 95, 110)
                textSize = 10f
                textAlign = Paint.Align.CENTER
            }

            val document = PdfDocument()
            var writtenPages = 0
            try {
                val totalPages = orderedImages.size
                orderedImages.forEachIndexed { idx, item ->
                    val bmp = decodeOrientedBitmap(
                        context = context,
                        uriString = item.uriString,
                        maxEdgePx = maxEdge
                    ) ?: return@forEachIndexed

                    try {
                        val (pageW, pageH) = if (options.pageSize == PdfPageSize.FIT_IMAGE) {
                            // Fit page dimensions cleanly around 595pt width keeping exact image aspect
                            val targetW = 595
                            val aspect = bmp.height.toFloat() / bmp.width.toFloat().coerceAtLeast(1f)
                            val targetH = (targetW * aspect).roundToInt().coerceIn(180, 1600)
                            targetW to targetH
                        } else {
                            options.pageSize.widthPt to options.pageSize.heightPt
                        }

                        val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, writtenPages + 1).create()
                        val page = document.startPage(pageInfo)
                        val canvas = page.canvas
                        canvas.drawColor(Color.WHITE)

                        val margin = if (options.pageSize == PdfPageSize.FIT_IMAGE) 0f else options.marginPt.toFloat()
                        val footerSpace = if (options.addPageNumbers && options.pageSize != PdfPageSize.FIT_IMAGE) 18f else 0f
                        val availW = (pageW - margin * 2f).coerceAtLeast(40f)
                        val availH = (pageH - margin * 2f - footerSpace).coerceAtLeast(40f)

                        val scale = min(
                            availW / bmp.width.toFloat().coerceAtLeast(1f),
                            availH / bmp.height.toFloat().coerceAtLeast(1f)
                        )
                        val drawW = bmp.width * scale
                        val drawH = bmp.height * scale
                        val left = margin + (availW - drawW) / 2f
                        val top = margin + (availH - drawH) / 2f

                        canvas.drawBitmap(bmp, null, RectF(left, top, left + drawW, top + drawH), imgPaint)

                        if (options.addPageNumbers && options.pageSize != PdfPageSize.FIT_IMAGE) {
                            canvas.drawText(
                                "${idx + 1} / $totalPages",
                                pageW / 2f,
                                pageH - 12f,
                                pageNumPaint
                            )
                        }

                        document.finishPage(page)
                        writtenPages++
                    } finally {
                        bmp.recycle()
                    }
                }

                require(writtenPages > 0) { "Keine gültigen Bilder für das PDF gefunden" }
                FileOutputStream(pdfFile).use { fos ->
                    document.writeTo(fos)
                }
            } finally {
                document.close()
            }

            PdfCreateResult(
                pdfFile = pdfFile,
                pageCount = writtenPages,
                sizeBytes = pdfFile.length()
            )
        }
    }

    private fun querySourceSize(context: Context, item: CompressionSourceItem): Long {
        if (item.sizeBytes > 0L) return item.sizeBytes
        item.localFile?.takeIf { it.isFile }?.let { return it.length() }
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(Uri.parse(item.uriString), "r")?.use { afd ->
                afd.length.coerceAtLeast(0L)
            } ?: 0L
        }.getOrDefault(0L)
    }

    private fun computeDirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return runCatching {
            dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
    }
}
