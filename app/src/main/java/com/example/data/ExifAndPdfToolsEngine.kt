package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.example.ui.components.decodeOrientedBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

data class ExifMetadataSummary(
    val source: CompressionSourceItem,
    val hasGps: Boolean = false,
    val gpsFormatted: String = "",
    val gpsAltitude: String = "",
    val cameraMakeModel: String = "",
    val dateTaken: String = "",
    val exposureSummary: String = "",
    val software: String = "",
    val resolution: String = "",
    val sensitiveTagCount: Int = 0
)

data class ExifStripResult(
    val outputFiles: List<File>,
    val strippedGpsFiles: Int,
    val overwrittenInPlace: Boolean
)

data class PdfPageThumbnail(
    val pageIndex: Int,
    val widthPt: Int,
    val heightPt: Int,
    val bitmap: Bitmap
)

data class PdfMergeResult(
    val pdfFile: File,
    val totalPages: Int,
    val sizeBytes: Long
)

data class PdfImagesExportResult(
    val imageFiles: List<File>,
    val totalBytes: Long
)

/**
 * Real Android SDK engine for:
 * 1. EXIF & GPS Metadata Inspection + Privacy Stripping (safe clean copy or in-place local JPG scrub)
 * 2. Native PDF Toolkit (Merge PDFs, Split / Extract Pages, Render PDF Pages to JPG/PNG, Page Thumbnails)
 */
object ExifAndPdfToolsEngine {

    private val SENSITIVE_EXIF_TAGS = listOf(
        ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE,
        ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_TIMESTAMP,
        ExifInterface.TAG_GPS_DATESTAMP,
        ExifInterface.TAG_GPS_PROCESSING_METHOD,
        ExifInterface.TAG_GPS_AREA_INFORMATION,
        ExifInterface.TAG_GPS_SPEED,
        ExifInterface.TAG_GPS_SPEED_REF,
        ExifInterface.TAG_GPS_IMG_DIRECTION,
        ExifInterface.TAG_GPS_IMG_DIRECTION_REF,
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_SOFTWARE,
        ExifInterface.TAG_ARTIST,
        ExifInterface.TAG_COPYRIGHT,
        ExifInterface.TAG_USER_COMMENT,
        ExifInterface.TAG_IMAGE_DESCRIPTION,
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_SUBSEC_TIME,
        ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
        ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
        ExifInterface.TAG_OFFSET_TIME,
        ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
        "CameraOwnerName",
        "BodySerialNumber",
        "LensMake",
        "LensModel",
        "LensSerialNumber"
    )

    // =========================================================================
    // 1. EXIF & GPS INSPECTOR + PRIVACY STRIPPER
    // =========================================================================

    suspend fun inspectExif(
        context: Context,
        source: CompressionSourceItem
    ): ExifMetadataSummary = withContext(Dispatchers.IO) {
        runCatching {
            val exif = openExifForRead(context, source) ?: return@withContext ExifMetadataSummary(source)
            val latLong = FloatArray(2)
            @Suppress("DEPRECATION")
            val hasGps = exif.getLatLong(latLong)
            val gpsText = if (hasGps) {
                val latDir = if (latLong[0] >= 0f) "N" else "S"
                val lonDir = if (latLong[1] >= 0f) "O" else "W"
                String.format(
                    Locale.US,
                    "%.5f° %s, %.5f° %s",
                    abs(latLong[0]),
                    latDir,
                    abs(latLong[1]),
                    lonDir
                )
            } else ""

            val alt = exif.getAltitude(Double.NaN)
            val altText = if (!alt.isNaN()) "${alt.roundToInt()} m" else ""

            val make = exif.getAttribute(ExifInterface.TAG_MAKE).orEmpty().trim()
            val model = exif.getAttribute(ExifInterface.TAG_MODEL).orEmpty().trim()
            val camera = when {
                make.isNotBlank() && model.startsWith(make, ignoreCase = true) -> model
                make.isNotBlank() && model.isNotBlank() -> "$make $model"
                model.isNotBlank() -> model
                make.isNotBlank() -> make
                else -> ""
            }

            val dateTaken = (exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                ?: exif.getAttribute(ExifInterface.TAG_DATETIME)).orEmpty().trim()
            val software = exif.getAttribute(ExifInterface.TAG_SOFTWARE).orEmpty().trim()

            val w = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
            val h = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)
            val resolution = if (w > 0 && h > 0) "$w × $h px" else ""

            val fNum = exif.getAttribute(ExifInterface.TAG_F_NUMBER)?.toFloatOrNull()
            @Suppress("DEPRECATION")
            val iso = exif.getAttribute("PhotographicSensitivity")
                ?: exif.getAttribute(ExifInterface.TAG_ISO_SPEED_RATINGS)
            val focal = exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, Double.NaN)
            val exposureParts = buildList {
                if (fNum != null && fNum > 0f) add(String.format(Locale.US, "f/%.1f", fNum))
                if (!iso.isNullOrBlank()) add("ISO $iso")
                if (!focal.isNaN() && focal > 0.0) add("${focal.roundToInt()}mm")
            }.joinToString(" · ")

            val sensitiveCount = SENSITIVE_EXIF_TAGS.count { tag ->
                !exif.getAttribute(tag).isNullOrBlank()
            }

            ExifMetadataSummary(
                source = source,
                hasGps = hasGps,
                gpsFormatted = gpsText,
                gpsAltitude = altText,
                cameraMakeModel = camera,
                dateTaken = dateTaken,
                exposureSummary = exposureParts,
                software = software,
                resolution = resolution,
                sensitiveTagCount = sensitiveCount
            )
        }.getOrElse { ExifMetadataSummary(source) }
    }

    /**
     * Strips EXIF, GPS, camera, and timestamp metadata from one or more images.
     * - If [overwriteLocalJpg] is true AND the source is a local writable JPG, strips EXIF tags directly in place.
     * - Otherwise decodes EXIF-oriented pixels and writes a guaranteed metadata-free `_clean.jpg`/`.png` copy.
     */
    suspend fun stripExifAndGps(
        context: Context,
        sources: List<CompressionSourceItem>,
        destDir: File,
        overwriteLocalJpg: Boolean = false
    ): Result<ExifStripResult> = withContext(Dispatchers.IO) {
        runCatching {
            val images = sources.filter { it.isImage }
            require(images.isNotEmpty()) { "Keine Bilder ausgewählt" }
            destDir.mkdirs()

            val outputs = mutableListOf<File>()
            var gpsRemovedCount = 0
            var anyOverwritten = false

            for (item in images) {
                val info = inspectExif(context, item)
                if (info.hasGps) gpsRemovedCount++

                val local = item.localFile
                val isLocalJpg = local != null && local.exists() && local.canWrite() &&
                    local.extension.lowercase() in setOf("jpg", "jpeg")

                if (overwriteLocalJpg && isLocalJpg && local != null) {
                    val exif = ExifInterface(local.absolutePath)
                    SENSITIVE_EXIF_TAGS.forEach { tag ->
                        exif.setAttribute(tag, null)
                    }
                    exif.saveAttributes()
                    outputs += local
                    anyOverwritten = true
                } else {
                    val bmp = decodeOrientedBitmap(context, item.uriString, maxEdgePx = 0) ?: continue
                    try {
                        val isPng = item.name.endsWith(".png", ignoreCase = true)
                        val base = item.name.substringBeforeLast('.').ifBlank { "Foto" }
                        val ext = if (isPng) ".png" else ".jpg"
                        val outFile = FileOperations.uniqueTarget(destDir, "${base}_clean$ext")
                        FileOutputStream(outFile).use { fos ->
                            bmp.compress(
                                if (isPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG,
                                if (isPng) 100 else 95,
                                fos
                            )
                        }
                        outputs += outFile
                    } finally {
                        bmp.recycle()
                    }
                }
            }

            require(outputs.isNotEmpty()) { "Keine Bilder konnten bereinigt werden" }
            ExifStripResult(
                outputFiles = outputs,
                strippedGpsFiles = gpsRemovedCount,
                overwrittenInPlace = anyOverwritten && outputs.size == images.size
            )
        }
    }

    private fun openExifForRead(context: Context, source: CompressionSourceItem): ExifInterface? {
        val local = source.localFile
        if (local != null && local.exists() && local.isFile) {
            return runCatching { ExifInterface(local.absolutePath) }.getOrNull()
        }
        return runCatching {
            context.contentResolver.openInputStream(Uri.parse(source.uriString))?.use { stream ->
                ExifInterface(stream)
            }
        }.getOrNull()
    }

    // =========================================================================
    // 2. NATIVE PDF TOOLKIT (THUMBNAILS, MERGE, SPLIT/EXTRACT, PDF -> IMAGES)
    // =========================================================================

    fun findWorkspacePdfs(workspaceRoot: File): List<CompressionSourceItem> {
        if (!workspaceRoot.exists()) return emptyList()
        return runCatching {
            workspaceRoot.walkTopDown()
                .filter { it.isFile && it.extension.equals("pdf", ignoreCase = true) && !it.absolutePath.contains("/.Trash") }
                .sortedByDescending { it.lastModified() }
                .map { MediaCompressionAndPdfEngine.fromLocalFile(it) }
                .toList()
        }.getOrDefault(emptyList())
    }

    suspend fun renderPdfThumbnails(
        context: Context,
        pdfSource: CompressionSourceItem,
        thumbWidthPx: Int = 220,
        maxPages: Int = 60
    ): Result<List<PdfPageThumbnail>> = withContext(Dispatchers.IO) {
        runCatching {
            val pfd = openPdfDescriptor(context, pdfSource)
                ?: error("PDF konnte nicht geöffnet werden")
            val thumbs = mutableListOf<PdfPageThumbnail>()
            pfd.use { fd ->
                PdfRenderer(fd).use { renderer ->
                    val count = renderer.pageCount.coerceAtMost(maxPages)
                    for (i in 0 until count) {
                        renderer.openPage(i).use { page ->
                            val wPt = page.width.coerceAtLeast(1)
                            val hPt = page.height.coerceAtLeast(1)
                            val scale = thumbWidthPx.toFloat() / wPt.toFloat()
                            val bmpW = thumbWidthPx.coerceAtLeast(60)
                            val bmpH = (hPt * scale).roundToInt().coerceIn(60, 420)
                            val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                            Canvas(bmp).drawColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            thumbs += PdfPageThumbnail(
                                pageIndex = i,
                                widthPt = wPt,
                                heightPt = hPt,
                                bitmap = bmp
                            )
                        }
                    }
                }
            }
            thumbs
        }
    }

    /**
     * Merges 2+ PDF files in [orderedPdfs] order into one multi-page PDF document.
     */
    suspend fun mergePdfs(
        context: Context,
        orderedPdfs: List<CompressionSourceItem>,
        destDir: File,
        outputName: String,
        highQuality: Boolean = true
    ): Result<PdfMergeResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(orderedPdfs.size >= 2) { "Mindestens 2 PDFs zum Zusammenführen wählen" }
            destDir.mkdirs()
            val clean = outputName.trim().ifBlank { "Zusammengefuehrt" }.let {
                if (it.endsWith(".pdf", ignoreCase = true)) it else "$it.pdf"
            }
            val outFile = FileOperations.uniqueTarget(destDir, clean)
            val renderScale = if (highQuality) 2.2f else 1.5f
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

            val outDoc = PdfDocument()
            var totalPages = 0
            try {
                for (src in orderedPdfs) {
                    val pfd = openPdfDescriptor(context, src) ?: continue
                    pfd.use { fd ->
                        PdfRenderer(fd).use { renderer ->
                            for (i in 0 until renderer.pageCount) {
                                renderer.openPage(i).use { srcPage ->
                                    val wPt = srcPage.width.coerceAtLeast(100)
                                    val hPt = srcPage.height.coerceAtLeast(100)
                                    val bmpW = (wPt * renderScale).roundToInt().coerceIn(200, 2200)
                                    val bmpH = (hPt * renderScale).roundToInt().coerceIn(200, 3000)
                                    val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                                    try {
                                        Canvas(bmp).drawColor(Color.WHITE)
                                        srcPage.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                        val pageInfo = PdfDocument.PageInfo.Builder(wPt, hPt, totalPages + 1).create()
                                        val outPage = outDoc.startPage(pageInfo)
                                        outPage.canvas.drawColor(Color.WHITE)
                                        outPage.canvas.drawBitmap(bmp, null, RectF(0f, 0f, wPt.toFloat(), hPt.toFloat()), paint)
                                        outDoc.finishPage(outPage)
                                        totalPages++
                                    } finally {
                                        bmp.recycle()
                                    }
                                }
                            }
                        }
                    }
                }
                require(totalPages > 0) { "Keine gültigen PDF-Seiten gefunden" }
                FileOutputStream(outFile).use { fos -> outDoc.writeTo(fos) }
            } finally {
                outDoc.close()
            }

            PdfMergeResult(
                pdfFile = outFile,
                totalPages = totalPages,
                sizeBytes = outFile.length()
            )
        }
    }

    /**
     * Extracts selected page indices (0-based) from [sourcePdf] into a new PDF file.
     */
    suspend fun extractPdfPages(
        context: Context,
        sourcePdf: CompressionSourceItem,
        selectedPageIndices: List<Int>,
        destDir: File,
        outputName: String,
        highQuality: Boolean = true
    ): Result<PdfMergeResult> = withContext(Dispatchers.IO) {
        runCatching {
            val pagesSorted = selectedPageIndices.distinct().sorted()
            require(pagesSorted.isNotEmpty()) { "Mindestens eine Seite auswählen" }
            destDir.mkdirs()

            val clean = outputName.trim().ifBlank { "${sourcePdf.name.substringBeforeLast('.')}_Auszug" }.let {
                if (it.endsWith(".pdf", ignoreCase = true)) it else "$it.pdf"
            }
            val outFile = FileOperations.uniqueTarget(destDir, clean)
            val renderScale = if (highQuality) 2.2f else 1.5f
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

            val pfd = openPdfDescriptor(context, sourcePdf)
                ?: error("PDF konnte nicht geöffnet werden")
            val outDoc = PdfDocument()
            var written = 0
            try {
                pfd.use { fd ->
                    PdfRenderer(fd).use { renderer ->
                        for (idx in pagesSorted) {
                            if (idx !in 0 until renderer.pageCount) continue
                            renderer.openPage(idx).use { srcPage ->
                                val wPt = srcPage.width.coerceAtLeast(100)
                                val hPt = srcPage.height.coerceAtLeast(100)
                                val bmpW = (wPt * renderScale).roundToInt().coerceIn(200, 2200)
                                val bmpH = (hPt * renderScale).roundToInt().coerceIn(200, 3000)
                                val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                                try {
                                    Canvas(bmp).drawColor(Color.WHITE)
                                    srcPage.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                    val pageInfo = PdfDocument.PageInfo.Builder(wPt, hPt, written + 1).create()
                                    val outPage = outDoc.startPage(pageInfo)
                                    outPage.canvas.drawColor(Color.WHITE)
                                    outPage.canvas.drawBitmap(bmp, null, RectF(0f, 0f, wPt.toFloat(), hPt.toFloat()), paint)
                                    outDoc.finishPage(outPage)
                                    written++
                                } finally {
                                    bmp.recycle()
                                }
                            }
                        }
                    }
                }
                require(written > 0) { "Keine Seiten extrahiert" }
                FileOutputStream(outFile).use { fos -> outDoc.writeTo(fos) }
            } finally {
                outDoc.close()
            }

            PdfMergeResult(
                pdfFile = outFile,
                totalPages = written,
                sizeBytes = outFile.length()
            )
        }
    }

    /**
     * Renders selected pages of [sourcePdf] into high-res JPG or PNG images inside [destDir].
     */
    suspend fun exportPdfPagesAsImages(
        context: Context,
        sourcePdf: CompressionSourceItem,
        selectedPageIndices: List<Int>,
        destDir: File,
        asPng: Boolean = false
    ): Result<PdfImagesExportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val pagesSorted = selectedPageIndices.distinct().sorted()
            require(pagesSorted.isNotEmpty()) { "Mindestens eine Seite auswählen" }
            destDir.mkdirs()

            val pfd = openPdfDescriptor(context, sourcePdf)
                ?: error("PDF konnte nicht geöffnet werden")
            val baseName = sourcePdf.name.substringBeforeLast('.').ifBlank { "PDF" }
            val ext = if (asPng) ".png" else ".jpg"
            val exported = mutableListOf<File>()
            var totalBytes = 0L

            pfd.use { fd ->
                PdfRenderer(fd).use { renderer ->
                    for (idx in pagesSorted) {
                        if (idx !in 0 until renderer.pageCount) continue
                        renderer.openPage(idx).use { page ->
                            val scale = 2.4f
                            val bmpW = (page.width * scale).roundToInt().coerceIn(300, 2200)
                            val bmpH = (page.height * scale).roundToInt().coerceIn(300, 3000)
                            val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                            try {
                                Canvas(bmp).drawColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                val pageNum = String.format(Locale.US, "%02d", idx + 1)
                                val outFile = FileOperations.uniqueTarget(destDir, "${baseName}_Seite_${pageNum}$ext")
                                FileOutputStream(outFile).use { fos ->
                                    bmp.compress(
                                        if (asPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG,
                                        if (asPng) 100 else 92,
                                        fos
                                    )
                                }
                                totalBytes += outFile.length()
                                exported += outFile
                            } finally {
                                bmp.recycle()
                            }
                        }
                    }
                }
            }

            require(exported.isNotEmpty()) { "Keine Seiten exportiert" }
            PdfImagesExportResult(imageFiles = exported, totalBytes = totalBytes)
        }
    }

    private fun openPdfDescriptor(context: Context, source: CompressionSourceItem): ParcelFileDescriptor? {
        val local = source.localFile
        if (local != null && local.exists() && local.isFile) {
            return runCatching { ParcelFileDescriptor.open(local, ParcelFileDescriptor.MODE_READ_ONLY) }.getOrNull()
        }
        return runCatching {
            context.contentResolver.openFileDescriptor(Uri.parse(source.uriString), "r")
        }.getOrNull()
    }
}
