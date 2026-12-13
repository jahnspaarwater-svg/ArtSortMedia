package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.util.Base64
import com.example.ui.components.decodeOrientedBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class ConverterSourceCategory(val label: String) {
    IMAGE("Bild"),
    PDF("PDF"),
    VIDEO("Video"),
    AUDIO("Audio"),
    DOCUMENT("Text / Code"),
    MODEL_3D("3D-Modell"),
    OTHER("Datei")
}

enum class ConversionTarget(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val accentHex: Long
) {
    // Image targets
    IMG_TO_PNG("img_png", "PNG (Verlustfrei)", "Klare Kanten & Transparenz", "PNG", 0xFF38BDF8L),
    IMG_TO_JPG("img_jpg", "JPG (Kompakt 88%)", "Universell & platzsparend", "JPG", 0xFF34D399L),
    IMG_TO_WEBP("img_webp", "WebP (Modern & klein)", "Bis zu 50% kleiner bei Top-Qualität", "WEBP", 0xFFA78BFAL),
    IMG_TO_PDF("img_pdf", "PDF-Dokument (A4)", "Druckfertige PDF-Seite(n)", "PDF", 0xFFFB7185L),
    IMG_TO_SVG("img_svg", "SVG-Vektor-Wrapper", "Skalierbar für Web & Canvas", "SVG", 0xFF2DD4BFL),
    IMG_STRIP_EXIF("img_clean", "Ohne EXIF & GPS", "Entfernt Standort & Kameradaten", "PRIVAT", 0xFFF59E0BL),

    // PDF targets
    PDF_TO_PNG("pdf_png", "PDF-Seiten → PNG", "Jede Seite als scharfes Bild", "PNG", 0xFF38BDF8L),
    PDF_TO_JPG("pdf_jpg", "PDF-Seiten → JPG", "Kompakte Einzelbilder pro Seite", "JPG", 0xFF34D399L),

    // Video targets
    VIDEO_TO_AUDIO_M4A("vid_m4a", "Tonspur extrahieren (.m4a)", "Original-Audio ohne Qualitätsverlust", "M4A", 0xFF34D399L),
    VIDEO_TO_GIF("vid_gif", "Animiertes Vorschau-GIF", "12 Frames direkt aus dem Video", "GIF", 0xFFC084FCL),
    VIDEO_TO_THUMB_PNG("vid_thumb", "Titelbild / Standbild", "Scharfes PNG-Frame bei 25%", "PNG", 0xFF38BDF8L),
    VIDEO_TO_STORYBOARD("vid_frames", "Storyboard (6 Einzelbilder)", "6 gleichmäßige JPG-Momente", "6× JPG", 0xFFF59E0BL),

    // Audio targets
    AUDIO_TO_M4A("aud_m4a", "M4A-Container remuxen", "Kompatibles M4A ohne Neu-Kodierung", "M4A", 0xFF34D399L),
    AUDIO_TO_WAVEFORM_PNG("aud_wave", "Wellenform-Bild (PNG)", "Schicke Visualisierung zum Teilen", "PNG", 0xFF38BDF8L),

    // Document / Text / Data targets
    DOC_TO_PDF("doc_pdf", "PDF-Dokument (A4)", "Sauber umbrochenes A4-PDF", "PDF", 0xFFFB7185L),
    DOC_TO_HTML("doc_html", "HTML-Webseite", "Gestylte eigenständige Webseite", "HTML", 0xFF38BDF8L),
    DOC_TO_TXT("doc_txt", "Klartext (.txt)", "Ohne Markdown-/HTML-Steuerzeichen", "TXT", 0xFF94A3B8L),
    DOC_TO_MD("doc_md", "Markdown (.md)", "Strukturierte Notiz / Tabelle", "MD", 0xFFA78BFAL),
    CSV_TO_JSON("csv_json", "CSV → JSON", "Tabellenzeilen als JSON-Array", "JSON", 0xFF34D399L),
    JSON_TO_CSV("json_csv", "JSON → CSV", "JSON-Liste als Excel-kompatible CSV", "CSV", 0xFFF59E0BL),

    // 3D Model targets
    MODEL_TO_STL("m3d_stl", "STL (3D-Druck)", "Fertiges Mesh für Slicer & Drucker", "STL", 0xFF34D399L),
    MODEL_TO_OBJ("m3d_obj", "OBJ (3D-Mesh)", "Für Blender, Unity & 3D-Apps", "OBJ", 0xFFF472B6L),
    MODEL_TO_STEP("m3d_step", "STEP (CAD-Standard)", "ISO-10303-21 B-Rep CAD-Datei", "STEP", 0xFF38BDF8L),
    MODEL_TO_GIF360("m3d_gif", "360° Dreh-GIF", "Animierte Rundum-Vorschau", "GIF", 0xFFC084FCL),
    MODEL_TO_PNG("m3d_png", "Isometrische Vorschau", "Scharfes 3D-Renderbild (PNG)", "PNG", 0xFF2DD4BFL),
    MODEL_TO_SVG("m3d_svg", "2D-Schnittzeichnung (SVG)", "Vektor-Umriss für Laser & Plotter", "SVG", 0xFFE2E8F0L),

    // Universal
    ANY_TO_ZIP("any_zip", "ZIP-Archiv erstellen", "Alles sicher kompakt verpackt", "ZIP", 0xFFFBBF24L)
}

enum class SmartPipelinePreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val accentHex: Long,
    val supportedCategories: Set<ConverterSourceCategory>
) {
    PHOTO_PRIVACY_WEBP(
        id = "pipe_photo_privacy_webp",
        title = "Foto → Privat & WebP",
        subtitle = "EXIF/GPS entfernen + kompakt als WebP speichern",
        badge = "2 Schritte",
        accentHex = 0xFF34D399L,
        supportedCategories = setOf(ConverterSourceCategory.IMAGE)
    ),
    PHOTO_PDF_ZIP(
        id = "pipe_photo_pdf_zip",
        title = "Foto(s) → A4-PDF + ZIP",
        subtitle = "Erstellt A4-PDF und verpackt Originale als ZIP",
        badge = "2 Schritte",
        accentHex = 0xFFFB7185L,
        supportedCategories = setOf(ConverterSourceCategory.IMAGE)
    ),
    VIDEO_AUDIO_AND_GIF(
        id = "pipe_video_audio_gif",
        title = "Video → Audio + Vorschau-GIF",
        subtitle = "Extrahiert M4A-Tonspur & animiertes Vorschau-GIF",
        badge = "2 Schritte",
        accentHex = 0xFFC084FCL,
        supportedCategories = setOf(ConverterSourceCategory.VIDEO)
    ),
    MODEL3D_STL_AND_GIF(
        id = "pipe_3d_stl_gif",
        title = "3D → STL + 360°-GIF",
        subtitle = "Exportiert 3D-Druck-STL + Dreh-GIF für 3D-Bibliothek",
        badge = "2 Schritte",
        accentHex = 0xFF2DD4BFL,
        supportedCategories = setOf(ConverterSourceCategory.MODEL_3D)
    ),
    DOC_PDF_AND_HTML(
        id = "pipe_doc_pdf_html",
        title = "Text/MD → PDF + HTML",
        subtitle = "Erstellt gleichzeitig druckfertiges PDF & Webseite",
        badge = "2 Schritte",
        accentHex = 0xFF38BDF8L,
        supportedCategories = setOf(ConverterSourceCategory.DOCUMENT)
    )
}

data class ConverterRunConfig(
    val imageQuality: Int = 85,
    val maxEdgePx: Int = 2048,
    val autoStripExif: Boolean = true,
    val gifFrames: Int = 18,
    val gifSizePx: Int = 420,
    val useExportsSubfolder: Boolean = false,
    val maxParallelWorkers: Int = 3
)

data class ConverterBatchProgress(
    val completed: Int,
    val total: Int,
    val currentName: String,
    val activeWorkers: Int
)

data class UniversalConversionResult(
    val outputFiles: List<File>,
    val summary: String
)

/**
 * Real on-device Universal File-to-File Converter & Smart-Pipelines Engine.
 * Unifies Images, PDFs, Videos, Audio, Documents (MD/TXT/HTML/JSON/CSV), and 3D CAD Models (STL/OBJ/STEP/CAD).
 */
object UniversalFileConverterEngine {

    private val targetFileLock = Any()

    private fun reserveUniqueTarget(destDir: File, fileName: String): File = synchronized(targetFileLock) {
        val f = FileOperations.uniqueTarget(destDir, fileName)
        runCatching { f.createNewFile() }
        f
    }

    private suspend fun <T, R> runParallelBatch(
        items: List<T>,
        maxWorkers: Int,
        nameOf: (T) -> String,
        onProgress: (ConverterBatchProgress) -> Unit,
        transform: (T) -> R?
    ): List<R> = coroutineScope {
        val total = items.size
        if (total == 0) return@coroutineScope emptyList()
        val cpuCap = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
        val workers = maxWorkers.coerceIn(1, min(cpuCap, total))
        val semaphore = Semaphore(workers)
        val completed = AtomicInteger(0)
        onProgress(ConverterBatchProgress(0, total, nameOf(items.first()), workers))
        items.map { item ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    val result = transform(item)
                    val done = completed.incrementAndGet()
                    onProgress(ConverterBatchProgress(done, total, nameOf(item), workers))
                    result
                }
            }
        }.awaitAll().filterNotNull()
    }

    private val IMG_EXTS = setOf("jpg", "jpeg", "png", "webp", "bmp", "gif", "heic", "heif")
    private val VID_EXTS = setOf("mp4", "mkv", "mov", "webm", "3gp", "m4v")
    private val AUD_EXTS = setOf("mp3", "wav", "m4a", "aac", "ogg", "flac", "opus")
    private val DOC_EXTS = setOf("md", "markdown", "txt", "html", "htm", "json", "csv", "xml", "log", "kt", "js", "css")
    private val MODEL_EXTS = setOf("stl", "obj", "step", "stp")

    fun detectCategory(item: CompressionSourceItem): ConverterSourceCategory {
        val lower = item.name.lowercase()
        if (lower.endsWith(".cad.json")) return ConverterSourceCategory.MODEL_3D
        val ext = lower.substringAfterLast('.', "")
        return when {
            ext in MODEL_EXTS -> ConverterSourceCategory.MODEL_3D
            ext == "pdf" -> ConverterSourceCategory.PDF
            ext in IMG_EXTS || item.isImage -> ConverterSourceCategory.IMAGE
            ext in VID_EXTS -> ConverterSourceCategory.VIDEO
            ext in AUD_EXTS -> ConverterSourceCategory.AUDIO
            ext in DOC_EXTS -> ConverterSourceCategory.DOCUMENT
            else -> ConverterSourceCategory.OTHER
        }
    }

    fun availableTargetsFor(sources: List<CompressionSourceItem>): List<ConversionTarget> {
        if (sources.isEmpty()) return emptyList()
        val primary = sources.first()
        val cat = detectCategory(primary)
        val ext = primary.name.lowercase().substringAfterLast('.', "")
        return when (cat) {
            ConverterSourceCategory.IMAGE -> listOf(
                ConversionTarget.IMG_TO_WEBP,
                ConversionTarget.IMG_TO_PNG,
                ConversionTarget.IMG_TO_JPG,
                ConversionTarget.IMG_TO_PDF,
                ConversionTarget.IMG_TO_SVG,
                ConversionTarget.IMG_STRIP_EXIF,
                ConversionTarget.ANY_TO_ZIP
            )
            ConverterSourceCategory.PDF -> listOf(
                ConversionTarget.PDF_TO_PNG,
                ConversionTarget.PDF_TO_JPG,
                ConversionTarget.ANY_TO_ZIP
            )
            ConverterSourceCategory.VIDEO -> listOf(
                ConversionTarget.VIDEO_TO_AUDIO_M4A,
                ConversionTarget.VIDEO_TO_GIF,
                ConversionTarget.VIDEO_TO_THUMB_PNG,
                ConversionTarget.VIDEO_TO_STORYBOARD,
                ConversionTarget.ANY_TO_ZIP
            )
            ConverterSourceCategory.AUDIO -> listOf(
                ConversionTarget.AUDIO_TO_WAVEFORM_PNG,
                ConversionTarget.AUDIO_TO_M4A,
                ConversionTarget.ANY_TO_ZIP
            )
            ConverterSourceCategory.DOCUMENT -> buildList {
                add(ConversionTarget.DOC_TO_PDF)
                add(ConversionTarget.DOC_TO_HTML)
                if (ext != "txt") add(ConversionTarget.DOC_TO_TXT)
                if (ext != "md") add(ConversionTarget.DOC_TO_MD)
                if (ext == "csv") add(ConversionTarget.CSV_TO_JSON)
                if (ext == "json") add(ConversionTarget.JSON_TO_CSV)
                add(ConversionTarget.ANY_TO_ZIP)
            }
            ConverterSourceCategory.MODEL_3D -> listOf(
                ConversionTarget.MODEL_TO_STL,
                ConversionTarget.MODEL_TO_OBJ,
                ConversionTarget.MODEL_TO_STEP,
                ConversionTarget.MODEL_TO_GIF360,
                ConversionTarget.MODEL_TO_PNG,
                ConversionTarget.MODEL_TO_SVG,
                ConversionTarget.ANY_TO_ZIP
            )
            ConverterSourceCategory.OTHER -> listOf(
                ConversionTarget.DOC_TO_TXT,
                ConversionTarget.ANY_TO_ZIP
            )
        }
    }

    fun availablePipelinesFor(sources: List<CompressionSourceItem>): List<SmartPipelinePreset> {
        if (sources.isEmpty()) return emptyList()
        val cat = detectCategory(sources.first())
        return SmartPipelinePreset.entries.filter { cat in it.supportedCategories }
    }

    suspend fun convert(
        context: Context,
        sources: List<CompressionSourceItem>,
        target: ConversionTarget,
        destDir: File,
        config: ConverterRunConfig = ConverterRunConfig(),
        onProgress: (ConverterBatchProgress) -> Unit = {}
    ): Result<UniversalConversionResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(sources.isNotEmpty()) { "Keine Quelldatei ausgewählt." }
            val effectiveDir = if (config.useExportsSubfolder) {
                File(destDir, "Exports").apply { mkdirs() }
            } else {
                destDir.apply { mkdirs() }
            }
            val safeQuality = config.imageQuality.coerceIn(50, 100)
            val safeMaxEdge = if (config.maxEdgePx <= 0) 4096 else config.maxEdgePx.coerceIn(512, 4096)

            when (target) {
                ConversionTarget.IMG_TO_PNG -> convertImagesToFormat(context, sources, effectiveDir, Bitmap.CompressFormat.PNG, ".png", 100, safeMaxEdge, config.maxParallelWorkers, onProgress)
                ConversionTarget.IMG_TO_JPG -> convertImagesToFormat(context, sources, effectiveDir, Bitmap.CompressFormat.JPEG, ".jpg", safeQuality, safeMaxEdge, config.maxParallelWorkers, onProgress)
                ConversionTarget.IMG_TO_WEBP -> {
                    @Suppress("DEPRECATION")
                    val fmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
                    convertImagesToFormat(context, sources, effectiveDir, fmt, ".webp", safeQuality, safeMaxEdge, config.maxParallelWorkers, onProgress)
                }
                ConversionTarget.IMG_TO_PDF -> {
                    onProgress(ConverterBatchProgress(0, 1, sources.first().name, 1))
                    val base = sources.first().name.substringBeforeLast('.').ifBlank { "Bilder" }
                    val res = MediaCompressionAndPdfEngine.createPdfFromImages(
                        context = context,
                        orderedImages = sources.map { it.copy(isImage = true) },
                        destDir = effectiveDir,
                        options = PdfExportOptions(fileName = base)
                    ).getOrThrow()
                    onProgress(ConverterBatchProgress(1, 1, res.pdfFile.name, 1))
                    UniversalConversionResult(listOf(res.pdfFile), "PDF erstellt (${res.pageCount} Seite(n))")
                }
                ConversionTarget.IMG_TO_SVG -> convertImagesToSvg(context, sources, effectiveDir, config.maxParallelWorkers, onProgress)
                ConversionTarget.IMG_STRIP_EXIF -> {
                    val res = ExifAndPdfToolsEngine.stripExifAndGps(
                        context = context,
                        sources = sources.map { it.copy(isImage = true) },
                        destDir = effectiveDir,
                        overwriteLocalJpg = false
                    ).getOrThrow()
                    UniversalConversionResult(res.outputFiles, "${res.outputFiles.size} Bild(er) ohne EXIF/GPS gespeichert")
                }
                ConversionTarget.PDF_TO_PNG -> {
                    val thumbs = ExifAndPdfToolsEngine.renderPdfThumbnails(context, sources.first(), maxPages = 40)
                        .getOrDefault(emptyList())
                    val pageIndices = thumbs.map { it.pageIndex }.ifEmpty { listOf(0) }
                    thumbs.forEach { runCatching { if (!it.bitmap.isRecycled) it.bitmap.recycle() } }
                    val res = ExifAndPdfToolsEngine.exportPdfPagesAsImages(
                        context = context,
                        sourcePdf = sources.first(),
                        selectedPageIndices = pageIndices,
                        destDir = effectiveDir,
                        asPng = true
                    ).getOrThrow()
                    UniversalConversionResult(res.imageFiles, "${res.imageFiles.size} PDF-Seite(n) als PNG gespeichert")
                }
                ConversionTarget.PDF_TO_JPG -> {
                    val thumbs = ExifAndPdfToolsEngine.renderPdfThumbnails(context, sources.first(), maxPages = 40)
                        .getOrDefault(emptyList())
                    val pageIndices = thumbs.map { it.pageIndex }.ifEmpty { listOf(0) }
                    thumbs.forEach { runCatching { if (!it.bitmap.isRecycled) it.bitmap.recycle() } }
                    val res = ExifAndPdfToolsEngine.exportPdfPagesAsImages(
                        context = context,
                        sourcePdf = sources.first(),
                        selectedPageIndices = pageIndices,
                        destDir = effectiveDir,
                        asPng = false
                    ).getOrThrow()
                    UniversalConversionResult(res.imageFiles, "${res.imageFiles.size} PDF-Seite(n) als JPG gespeichert")
                }
                ConversionTarget.VIDEO_TO_AUDIO_M4A -> extractAudioTrackToM4a(context, sources.first(), effectiveDir)
                ConversionTarget.VIDEO_TO_GIF -> convertVideoToGif(context, sources.first(), effectiveDir, config)
                ConversionTarget.VIDEO_TO_THUMB_PNG -> extractVideoThumbnail(context, sources.first(), effectiveDir)
                ConversionTarget.VIDEO_TO_STORYBOARD -> extractVideoStoryboard(context, sources.first(), effectiveDir, safeQuality)
                ConversionTarget.AUDIO_TO_M4A -> extractAudioTrackToM4a(context, sources.first(), effectiveDir)
                ConversionTarget.AUDIO_TO_WAVEFORM_PNG -> renderAudioWaveformPng(context, sources.first(), effectiveDir)
                ConversionTarget.DOC_TO_PDF -> convertTextToPdf(context, sources.first(), effectiveDir)
                ConversionTarget.DOC_TO_HTML -> convertTextToHtml(context, sources.first(), effectiveDir)
                ConversionTarget.DOC_TO_TXT -> convertTextToPlainTxt(context, sources.first(), effectiveDir)
                ConversionTarget.DOC_TO_MD -> convertTextToMarkdown(context, sources.first(), effectiveDir)
                ConversionTarget.CSV_TO_JSON -> convertCsvToJson(context, sources.first(), effectiveDir)
                ConversionTarget.JSON_TO_CSV -> convertJsonToCsv(context, sources.first(), effectiveDir)
                ConversionTarget.MODEL_TO_STL -> convert3DModel(context, sources.first(), effectiveDir, "stl", config)
                ConversionTarget.MODEL_TO_OBJ -> convert3DModel(context, sources.first(), effectiveDir, "obj", config)
                ConversionTarget.MODEL_TO_STEP -> convert3DModel(context, sources.first(), effectiveDir, "step", config)
                ConversionTarget.MODEL_TO_GIF360 -> convert3DModel(context, sources.first(), effectiveDir, "gif", config)
                ConversionTarget.MODEL_TO_PNG -> convert3DModel(context, sources.first(), effectiveDir, "png", config)
                ConversionTarget.MODEL_TO_SVG -> convert3DModel(context, sources.first(), effectiveDir, "svg", config)
                ConversionTarget.ANY_TO_ZIP -> {
                    val base = sources.first().name.substringBeforeLast('.').ifBlank { "Archiv" }
                    val res = MediaCompressionAndPdfEngine.compressSourcesToZip(
                        context = context,
                        sources = sources,
                        destDir = effectiveDir,
                        archiveName = base,
                        level = ZipCompressionLevel.BALANCED
                    ).getOrThrow()
                    UniversalConversionResult(listOf(res.zipFile), "ZIP erstellt (${res.itemCount} Datei(en))")
                }
            }
        }
    }

    suspend fun runPipeline(
        context: Context,
        sources: List<CompressionSourceItem>,
        pipeline: SmartPipelinePreset,
        destDir: File,
        config: ConverterRunConfig = ConverterRunConfig(),
        onProgress: (ConverterBatchProgress) -> Unit = {}
    ): Result<UniversalConversionResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(sources.isNotEmpty()) { "Keine Quelldatei ausgewählt." }
            val effectiveDir = if (config.useExportsSubfolder) {
                File(destDir, "Exports").apply { mkdirs() }
            } else {
                destDir.apply { mkdirs() }
            }
            val directConfig = config.copy(useExportsSubfolder = false)
            val allOut = mutableListOf<File>()
            when (pipeline) {
                SmartPipelinePreset.PHOTO_PRIVACY_WEBP -> {
                    onProgress(ConverterBatchProgress(0, sources.size * 2, "EXIF/GPS entfernen…", config.maxParallelWorkers.coerceIn(1, 3)))
                    val clean = ExifAndPdfToolsEngine.stripExifAndGps(
                        context = context,
                        sources = sources.map { it.copy(isImage = true) },
                        destDir = effectiveDir,
                        overwriteLocalJpg = false
                    ).getOrThrow()
                    val cleanSources = clean.outputFiles.map { MediaCompressionAndPdfEngine.fromLocalFile(it) }
                    val webp = convert(context, cleanSources, ConversionTarget.IMG_TO_WEBP, effectiveDir, directConfig) { p ->
                        onProgress(p.copy(completed = sources.size + p.completed, total = sources.size * 2))
                    }.getOrThrow()
                    clean.outputFiles.forEach { runCatching { it.delete() } }
                    allOut.addAll(webp.outputFiles)
                    UniversalConversionResult(allOut, "Pipeline fertig: ${allOut.size} privates WebP ohne EXIF/GPS")
                }
                SmartPipelinePreset.PHOTO_PDF_ZIP -> coroutineScope {
                    onProgress(ConverterBatchProgress(0, 2, "PDF & ZIP parallel…", 2))
                    val pdfJob = async { convert(context, sources, ConversionTarget.IMG_TO_PDF, effectiveDir, directConfig).getOrThrow() }
                    val zipJob = async { convert(context, sources, ConversionTarget.ANY_TO_ZIP, effectiveDir, directConfig).getOrThrow() }
                    val pdf = pdfJob.await()
                    onProgress(ConverterBatchProgress(1, 2, "ZIP abschließen…", 2))
                    val zip = zipJob.await()
                    onProgress(ConverterBatchProgress(2, 2, "Fertig", 2))
                    allOut.addAll(pdf.outputFiles)
                    allOut.addAll(zip.outputFiles)
                    UniversalConversionResult(allOut, "Pipeline fertig: PDF + ZIP parallel erstellt")
                }
                SmartPipelinePreset.VIDEO_AUDIO_AND_GIF -> coroutineScope {
                    onProgress(ConverterBatchProgress(0, 2, "GIF & Audio parallel…", 2))
                    val gifJob = async { convert(context, sources, ConversionTarget.VIDEO_TO_GIF, effectiveDir, directConfig).getOrThrow() }
                    val audioJob = async { runCatching { convert(context, sources, ConversionTarget.VIDEO_TO_AUDIO_M4A, effectiveDir, directConfig).getOrThrow() }.getOrNull() }
                    val gif = gifJob.await()
                    onProgress(ConverterBatchProgress(1, 2, "Audio abschließen…", 2))
                    val audio = audioJob.await()
                    onProgress(ConverterBatchProgress(2, 2, "Fertig", 2))
                    allOut.addAll(gif.outputFiles)
                    if (audio != null) allOut.addAll(audio.outputFiles)
                    val note = if (audio != null) "Audio (.m4a) + Vorschau-GIF parallel erstellt" else "Vorschau-GIF erstellt (keine kompatible Tonspur)"
                    UniversalConversionResult(allOut, "Pipeline fertig: $note")
                }
                SmartPipelinePreset.MODEL3D_STL_AND_GIF -> coroutineScope {
                    onProgress(ConverterBatchProgress(0, 2, "STL & 360°-GIF parallel…", 2))
                    val stlJob = async { convert(context, sources, ConversionTarget.MODEL_TO_STL, effectiveDir, directConfig).getOrThrow() }
                    val gifJob = async { convert(context, sources, ConversionTarget.MODEL_TO_GIF360, effectiveDir, directConfig).getOrThrow() }
                    val stl = stlJob.await()
                    onProgress(ConverterBatchProgress(1, 2, "360°-GIF abschließen…", 2))
                    val gif = gifJob.await()
                    onProgress(ConverterBatchProgress(2, 2, "Fertig", 2))
                    allOut.addAll(stl.outputFiles)
                    allOut.addAll(gif.outputFiles)
                    UniversalConversionResult(allOut, "Pipeline fertig: STL + 360°-GIF parallel erstellt")
                }
                SmartPipelinePreset.DOC_PDF_AND_HTML -> coroutineScope {
                    onProgress(ConverterBatchProgress(0, 2, "PDF & HTML parallel…", 2))
                    val pdfJob = async { convert(context, sources, ConversionTarget.DOC_TO_PDF, effectiveDir, directConfig).getOrThrow() }
                    val htmlJob = async { convert(context, sources, ConversionTarget.DOC_TO_HTML, effectiveDir, directConfig).getOrThrow() }
                    val pdf = pdfJob.await()
                    val html = htmlJob.await()
                    onProgress(ConverterBatchProgress(2, 2, "Fertig", 2))
                    allOut.addAll(pdf.outputFiles)
                    allOut.addAll(html.outputFiles)
                    UniversalConversionResult(allOut, "Pipeline fertig: A4-PDF + HTML parallel erstellt")
                }
            }
        }
    }

    // =========================================================================
    // IMAGE CONVERSIONS (Parallel Coroutine Worker Batch Queue)
    // =========================================================================

    private suspend fun convertImagesToFormat(
        context: Context,
        sources: List<CompressionSourceItem>,
        destDir: File,
        format: Bitmap.CompressFormat,
        ext: String,
        quality: Int,
        maxEdgePx: Int = 2048,
        maxWorkers: Int = 3,
        onProgress: (ConverterBatchProgress) -> Unit = {}
    ): UniversalConversionResult {
        val outFiles = runParallelBatch(
            items = sources,
            maxWorkers = maxWorkers,
            nameOf = { it.name },
            onProgress = onProgress
        ) { src ->
            val bmp = decodeOrientedBitmap(context, src.uriString, maxEdgePx = maxEdgePx) ?: return@runParallelBatch null
            try {
                val base = src.name.substringBeforeLast('.').ifBlank { "Bild" }
                val out = reserveUniqueTarget(destDir, "${base}${ext}")
                val toSave = if (format == Bitmap.CompressFormat.JPEG && bmp.hasAlpha()) {
                    Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888).also { flat ->
                        val c = Canvas(flat)
                        c.drawColor(Color.WHITE)
                        c.drawBitmap(bmp, 0f, 0f, null)
                    }
                } else bmp
                try {
                    FileOutputStream(out).use { fos ->
                        toSave.compress(format, quality, fos)
                        fos.flush()
                    }
                    out
                } finally {
                    if (toSave !== bmp) toSave.recycle()
                }
            } finally {
                bmp.recycle()
            }
        }
        require(outFiles.isNotEmpty()) { "Bild konnte nicht decodiert werden." }
        return UniversalConversionResult(outFiles, "${outFiles.size} Bild(er) in ${ext.uppercase()} umgewandelt")
    }

    private suspend fun convertImagesToSvg(
        context: Context,
        sources: List<CompressionSourceItem>,
        destDir: File,
        maxWorkers: Int = 3,
        onProgress: (ConverterBatchProgress) -> Unit = {}
    ): UniversalConversionResult {
        val outFiles = runParallelBatch(
            items = sources,
            maxWorkers = maxWorkers,
            nameOf = { it.name },
            onProgress = onProgress
        ) { src ->
            val bmp = decodeOrientedBitmap(context, src.uriString, maxEdgePx = 1024) ?: return@runParallelBatch null
            try {
                val baos = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.PNG, 92, baos)
                val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                val svg = """<?xml version="1.0" encoding="UTF-8"?>
<svg xmlns="http://www.w3.org/2000/svg" width="${bmp.width}" height="${bmp.height}" viewBox="0 0 ${bmp.width} ${bmp.height}">
  <image width="${bmp.width}" height="${bmp.height}" href="data:image/png;base64,$b64" />
</svg>
"""
                val base = src.name.substringBeforeLast('.').ifBlank { "Bild" }
                val out = reserveUniqueTarget(destDir, "${base}.svg")
                out.writeText(svg, Charsets.UTF_8)
                out
            } finally {
                bmp.recycle()
            }
        }
        require(outFiles.isNotEmpty()) { "SVG konnte nicht erstellt werden." }
        return UniversalConversionResult(outFiles, "${outFiles.size} SVG-Datei(en) erstellt")
    }

    // =========================================================================
    // VIDEO & AUDIO CONVERSIONS
    // =========================================================================

    private fun openRetriever(context: Context, src: CompressionSourceItem): MediaMetadataRetriever {
        val r = MediaMetadataRetriever()
        if (src.localFile != null && src.localFile.exists()) {
            r.setDataSource(src.localFile.absolutePath)
        } else {
            r.setDataSource(context, Uri.parse(src.uriString))
        }
        return r
    }

    private fun extractVideoThumbnail(
        context: Context,
        src: CompressionSourceItem,
        destDir: File
    ): UniversalConversionResult {
        val retriever = openRetriever(context, src)
        return try {
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 4000L
            val timeUs = (durMs * 250L).coerceAtLeast(0L)
            val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L)
                ?: error("Kein Videobild gefunden.")
            try {
                val base = src.name.substringBeforeLast('.').ifBlank { "Video" }
                val out = FileOperations.uniqueTarget(destDir, "${base}_titelbild.png")
                FileOutputStream(out).use { fos ->
                    frame.compress(Bitmap.CompressFormat.PNG, 100, fos)
                    fos.flush()
                }
                UniversalConversionResult(listOf(out), "Standbild gespeichert (${frame.width}×${frame.height})")
            } finally {
                frame.recycle()
            }
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun extractVideoStoryboard(
        context: Context,
        src: CompressionSourceItem,
        destDir: File,
        quality: Int = 85
    ): UniversalConversionResult {
        val retriever = openRetriever(context, src)
        return try {
            val durMs = (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 6000L).coerceAtLeast(600L)
            val base = src.name.substringBeforeLast('.').ifBlank { "Video" }
            val created = mutableListOf<File>()
            for (i in 0 until 6) {
                val frac = (i + 0.5) / 6.0
                val timeUs = (durMs * 1000.0 * frac).toLong()
                val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: continue
                try {
                    val out = FileOperations.uniqueTarget(destDir, "${base}_frame_${i + 1}.jpg")
                    FileOutputStream(out).use { fos ->
                        frame.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(50, 100), fos)
                        fos.flush()
                    }
                    created.add(out)
                } finally {
                    frame.recycle()
                }
            }
            require(created.isNotEmpty()) { "Keine Videobilder extrahierbar." }
            UniversalConversionResult(created, "${created.size} Storyboard-Bilder gespeichert")
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun convertVideoToGif(
        context: Context,
        src: CompressionSourceItem,
        destDir: File,
        config: ConverterRunConfig = ConverterRunConfig()
    ): UniversalConversionResult {
        val retriever = openRetriever(context, src)
        val frames = mutableListOf<Bitmap>()
        return try {
            val durMs = (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 4000L).coerceAtLeast(500L)
            val sampleCount = config.gifFrames.coerceIn(8, 36)
            val targetMaxEdge = config.gifSizePx.coerceIn(220, 640)
            for (i in 0 until sampleCount) {
                val timeUs = ((durMs * 1000.0) * (i.toDouble() / sampleCount.toDouble())).toLong()
                val raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: continue
                val scale = targetMaxEdge.toFloat() / max(raw.width, raw.height).coerceAtLeast(1).toFloat()
                val sw = (raw.width * min(1f, scale)).roundToInt().coerceAtLeast(32)
                val sh = (raw.height * min(1f, scale)).roundToInt().coerceAtLeast(32)
                val scaled = Bitmap.createScaledBitmap(raw, sw, sh, true)
                if (scaled !== raw) raw.recycle()
                frames.add(scaled)
            }
            require(frames.isNotEmpty()) { "Keine Frames für GIF gefunden." }
            val base = src.name.substringBeforeLast('.').ifBlank { "Video" }
            val out = FileOperations.uniqueTarget(destDir, "${base}.gif")
            val gif = Model3DPreviewAndGifEngine.encodeBitmapsToAnimatedGif(frames, out, delayCs = 12)
                ?: error("GIF-Export fehlgeschlagen.")
            UniversalConversionResult(listOf(gif), "Animiertes GIF (${frames.size} Frames, ${targetMaxEdge}px) erstellt")
        } finally {
            frames.forEach { runCatching { if (!it.isRecycled) it.recycle() } }
            runCatching { retriever.release() }
        }
    }

    private fun extractAudioTrackToM4a(
        context: Context,
        src: CompressionSourceItem,
        destDir: File
    ): UniversalConversionResult {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            if (src.localFile != null && src.localFile.exists()) {
                extractor.setDataSource(src.localFile.absolutePath)
            } else {
                extractor.setDataSource(context, Uri.parse(src.uriString), null)
            }
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }
            require(audioTrackIndex >= 0 && audioFormat != null) { "Keine Tonspur gefunden." }
            extractor.selectTrack(audioTrackIndex)
            val base = src.name.substringBeforeLast('.').ifBlank { "Audio" }
            val out = FileOperations.uniqueTarget(destDir, "${base}_audio.m4a")
            muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val dstTrack = muxer.addTrack(audioFormat)
            muxer.start()

            val buffer = ByteBuffer.allocate(256 * 1024)
            val info = MediaCodec.BufferInfo()
            while (true) {
                info.offset = 0
                info.size = extractor.readSampleData(buffer, 0)
                if (info.size < 0) break
                info.presentationTimeUs = extractor.sampleTime
                @Suppress("DEPRECATION")
                info.flags = if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) MediaCodec.BUFFER_FLAG_SYNC_FRAME else 0
                muxer.writeSampleData(dstTrack, buffer, info)
                extractor.advance()
            }
            muxer.stop()
            return UniversalConversionResult(listOf(out), "Tonspur als ${out.name} extrahiert")
        } finally {
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun renderAudioWaveformPng(
        context: Context,
        src: CompressionSourceItem,
        destDir: File
    ): UniversalConversionResult {
        val rawBytes = readSourceBytes(context, src, maxBytes = 512 * 1024)
        require(rawBytes.isNotEmpty()) { "Audio-Datei leer oder unlesbar." }
        val w = 1080
        val h = 420
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        return try {
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.rgb(10, 16, 30))
            val bars = 72
            val startOffset = min(4096, rawBytes.size / 6)
            val usable = (rawBytes.size - startOffset).coerceAtLeast(bars)
            val chunk = (usable / bars).coerceAtLeast(1)
            val paintBar = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(56, 189, 248)
                strokeCap = Paint.Cap.ROUND
                strokeWidth = 8f
            }
            val cy = h * 0.56f
            val maxAmp = h * 0.34f
            for (i in 0 until bars) {
                var sum = 0L
                val from = startOffset + i * chunk
                val to = min(rawBytes.size, from + chunk)
                for (j in from until to) {
                    sum += abs(rawBytes[j].toInt())
                }
                val norm = ((sum.toFloat() / (to - from).coerceAtLeast(1)) / 95f).coerceIn(0.08f, 1.0f)
                val x = 64f + i * ((w - 128f) / (bars - 1))
                val amp = norm * maxAmp
                paintBar.color = if (i % 2 == 0) Color.rgb(56, 189, 248) else Color.rgb(52, 211, 153)
                canvas.drawLine(x, cy - amp, x, cy + amp, paintBar)
            }
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 32f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText(src.name.take(42), 54f, 64f, titlePaint)
            val base = src.name.substringBeforeLast('.').ifBlank { "Audio" }
            val out = FileOperations.uniqueTarget(destDir, "${base}_waveform.png")
            FileOutputStream(out).use { fos ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
                fos.flush()
            }
            UniversalConversionResult(listOf(out), "Wellenform-Bild erstellt")
        } finally {
            bmp.recycle()
        }
    }

    // =========================================================================
    // DOCUMENT / TEXT / MARKDOWN / HTML / CSV / JSON CONVERSIONS
    // =========================================================================

    private fun readSourceText(context: Context, src: CompressionSourceItem): String {
        val bytes = readSourceBytes(context, src, maxBytes = 2 * 1024 * 1024)
        return bytes.toString(Charsets.UTF_8)
    }

    private fun readSourceBytes(context: Context, src: CompressionSourceItem, maxBytes: Int): ByteArray {
        val stream = if (src.localFile != null && src.localFile.exists()) {
            src.localFile.inputStream()
        } else {
            context.contentResolver.openInputStream(Uri.parse(src.uriString))
        } ?: return ByteArray(0)
        return stream.use { input ->
            val baos = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (total < maxBytes) {
                val n = input.read(buf, 0, min(buf.size, maxBytes - total))
                if (n <= 0) break
                baos.write(buf, 0, n)
                total += n
            }
            baos.toByteArray()
        }
    }

    private fun convertTextToPdf(
        context: Context,
        src: CompressionSourceItem,
        destDir: File
    ): UniversalConversionResult {
        val rawText = readSourceText(context, src)
        require(rawText.isNotBlank()) { "Datei enthält keinen lesbaren Text." }
        val base = src.name.substringBeforeLast('.').ifBlank { "Dokument" }
        val out = FileOperations.uniqueTarget(destDir, "${base}.pdf")

        val doc = PdfDocument()
        try {
            val pageW = 595
            val pageH = 842
            val margin = 44f
            val maxTextW = pageW - margin * 2
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 23, 42)
                textSize = 15f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(30, 41, 59)
                textSize = 10.5f
            }
            val wrappedLines = mutableListOf<String>()
            rawText.replace("\r\n", "\n").split("\n").forEach { para ->
                if (para.isBlank()) {
                    wrappedLines.add("")
                } else {
                    var rem = para
                    while (rem.isNotEmpty()) {
                        val count = bodyPaint.breakText(rem, true, maxTextW, null).coerceAtLeast(1)
                        wrappedLines.add(rem.substring(0, count))
                        rem = rem.substring(count)
                    }
                }
            }
            val linesPerPage = 46
            val totalPages = ((wrappedLines.size + linesPerPage - 1) / linesPerPage).coerceAtLeast(1)
            for (p in 0 until totalPages) {
                val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, p + 1).create()
                val page = doc.startPage(pageInfo)
                val c = page.canvas
                c.drawColor(Color.WHITE)
                var y = margin + 12f
                if (p == 0) {
                    c.drawText(base, margin, y, titlePaint)
                    y += 24f
                }
                val startIdx = p * linesPerPage
                val endIdx = min(wrappedLines.size, startIdx + linesPerPage)
                for (i in startIdx until endIdx) {
                    c.drawText(wrappedLines[i], margin, y, bodyPaint)
                    y += 15.5f
                }
                doc.finishPage(page)
            }
            FileOutputStream(out).use { fos ->
                doc.writeTo(fos)
                fos.flush()
            }
            return UniversalConversionResult(listOf(out), "A4-PDF erstellt ($totalPages Seite(n))")
        } finally {
            doc.close()
        }
    }

    private fun convertTextToHtml(
        context: Context,
        src: CompressionSourceItem,
        destDir: File
    ): UniversalConversionResult {
        val raw = readSourceText(context, src)
        val base = src.name.substringBeforeLast('.').ifBlank { "Dokument" }
        val bodyHtml = buildString {
            raw.replace("\r\n", "\n").split("\n").forEach { line ->
                val esc = escapeHtml(line)
                when {
                    line.startsWith("### ") -> appendLine("<h3>${escapeHtml(line.removePrefix("### "))}</h3>")
                    line.startsWith("## ") -> appendLine("<h2>${escapeHtml(line.removePrefix("## "))}</h2>")
                    line.startsWith("# ") -> appendLine("<h1>${escapeHtml(line.removePrefix("# "))}</h1>")
                    line.startsWith("- ") || line.startsWith("* ") -> appendLine("<li>${escapeHtml(line.drop(2))}</li>")
                    line.isBlank() -> appendLine("<br/>")
                    else -> appendLine("<p>$esc</p>")
                }
            }
        }
        val html = """<!DOCTYPE html>
<html lang="de"><head><meta charset="UTF-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>${escapeHtml(base)}</title>
<style>body{font-family:system-ui,-apple-system,sans-serif;max-width:780px;margin:28px auto;padding:0 18px;background:#0b1220;color:#e2e8f0;line-height:1.6}h1,h2,h3{color:#38bdf8}li{margin-left:18px}</style>
</head><body>$bodyHtml</body></html>"""
        val out = FileOperations.uniqueTarget(destDir, "${base}.html")
        out.writeText(html, Charsets.UTF_8)
        return UniversalConversionResult(listOf(out), "HTML-Webseite erstellt")
    }

    private fun convertTextToPlainTxt(
        context: Context,
        src: CompressionSourceItem,
        destDir: File
    ): UniversalConversionResult {
        val raw = readSourceText(context, src)
        val clean = raw
            .replace(Regex("<[^>]+>"), "")
            .replace(Regex("^#+\\s*", RegexOption.MULTILINE), "")
            .replace("**", "")
            .replace("__", "")
            .replace("`", "")
        val base = src.name.substringBeforeLast('.').ifBlank { "Text" }
        val out = FileOperations.uniqueTarget(destDir, "${base}.txt")
        out.writeText(clean, Charsets.UTF_8)
        return UniversalConversionResult(listOf(out), "Klartext (.txt) erstellt")
    }

    private fun convertTextToMarkdown(
        context: Context,
        src: CompressionSourceItem,
        destDir: File
    ): UniversalConversionResult {
        val raw = readSourceText(context, src).trim()
        val base = src.name.substringBeforeLast('.').ifBlank { "Notiz" }
        val ext = src.name.lowercase().substringAfterLast('.', "")
        val md = if (ext == "csv") {
            val lines = raw.lines().filter { it.isNotBlank() }
            if (lines.isEmpty()) "# $base\n"
            else {
                val sep = if (lines.first().contains(';')) ';' else ','
                val header = lines.first().split(sep).map { it.trim() }
                buildString {
                    appendLine("# $base\n")
                    appendLine("| " + header.joinToString(" | ") + " |")
                    appendLine("| " + header.joinToString(" | ") { "---" } + " |")
                    lines.drop(1).forEach { row ->
                        val cols = row.split(sep).map { it.trim() }
                        appendLine("| " + cols.joinToString(" | ") + " |")
                    }
                }
            }
        } else {
            "# $base\n\n$raw\n"
        }
        val out = FileOperations.uniqueTarget(destDir, "${base}.md")
        out.writeText(md, Charsets.UTF_8)
        return UniversalConversionResult(listOf(out), "Markdown (.md) erstellt")
    }

    private fun convertCsvToJson(
        context: Context,
        src: CompressionSourceItem,
        destDir: File
    ): UniversalConversionResult {
        val lines = readSourceText(context, src).lines().filter { it.isNotBlank() }
        require(lines.size >= 2) { "CSV benötigt mindestens Kopfzeile und 1 Datenzeile." }
        val sep = if (lines.first().contains(';')) ';' else ','
        val headers = lines.first().split(sep).map { it.trim().trim('"') }
        val arr = JSONArray()
        lines.drop(1).forEach { row ->
            val vals = row.split(sep).map { it.trim().trim('"') }
            val obj = JSONObject()
            headers.forEachIndexed { idx, key ->
                obj.put(key.ifBlank { "col_$idx" }, vals.getOrElse(idx) { "" })
            }
            arr.put(obj)
        }
        val base = src.name.substringBeforeLast('.').ifBlank { "Daten" }
        val out = FileOperations.uniqueTarget(destDir, "${base}.json")
        out.writeText(arr.toString(2), Charsets.UTF_8)
        return UniversalConversionResult(listOf(out), "JSON erstellt (${arr.length()} Einträge)")
    }

    private fun convertJsonToCsv(
        context: Context,
        src: CompressionSourceItem,
        destDir: File
    ): UniversalConversionResult {
        val raw = readSourceText(context, src).trim()
        val arr = if (raw.startsWith("[")) JSONArray(raw) else JSONArray().put(JSONObject(raw))
        require(arr.length() > 0) { "JSON enthält keine Objekte." }
        val keys = linkedSetOf<String>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            o.keys().forEach { keys.add(it) }
        }
        require(keys.isNotEmpty()) { "Keine Tabellen-Spalten im JSON gefunden." }
        val keyList = keys.toList()
        val sb = StringBuilder()
        sb.appendLine(keyList.joinToString(";"))
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            sb.appendLine(keyList.joinToString(";") { k ->
                val v = o.opt(k)?.toString().orEmpty().replace("\n", " ").replace(";", ",")
                v
            })
        }
        val base = src.name.substringBeforeLast('.').ifBlank { "Daten" }
        val out = FileOperations.uniqueTarget(destDir, "${base}.csv")
        out.writeText(sb.toString(), Charsets.UTF_8)
        return UniversalConversionResult(listOf(out), "CSV erstellt (${arr.length()} Zeilen)")
    }

    // =========================================================================
    // 3D MODEL CONVERSIONS (STL <-> OBJ <-> STEP <-> 360° GIF <-> PNG <-> SVG)
    // =========================================================================

    private fun convert3DModel(
        context: Context,
        src: CompressionSourceItem,
        destDir: File,
        targetExt: String,
        config: ConverterRunConfig = ConverterRunConfig()
    ): UniversalConversionResult {
        val localFile = src.localFile ?: run {
            val tmp = File(context.cacheDir, src.name)
            tmp.writeBytes(readSourceBytes(context, src, maxBytes = 12 * 1024 * 1024))
            tmp
        }
        val base = src.name.removeSuffix(".cad.json").substringBeforeLast('.').ifBlank { "Modell" }
        val shapes = Model3DPreviewAndGifEngine.importAny3DFileToCadShapes(localFile)
        val mesh = Model3DPreviewAndGifEngine.loadMeshFromFile(localFile, maxPreviewTriangles = 2400)
        val project = if (shapes.isNotEmpty()) CadProject(name = base, shapes = shapes) else null

        return when (targetExt) {
            "gif" -> {
                val m = mesh ?: error("3D-Mesh konnte nicht gelesen werden.")
                val out = FileOperations.uniqueTarget(destDir, "${base}_360.gif")
                val gif = Model3DPreviewAndGifEngine.export3DPreviewGif(
                    mesh = m,
                    outFile = out,
                    frameCount = config.gifFrames.coerceIn(12, 36),
                    sizePx = config.gifSizePx.coerceIn(220, 560)
                ) ?: error("360°-GIF fehlgeschlagen.")
                UniversalConversionResult(listOf(gif), "360° Dreh-GIF (${config.gifFrames}F) erstellt")
            }
            "png" -> {
                val m = mesh ?: error("3D-Mesh konnte nicht gelesen werden.")
                val out = FileOperations.uniqueTarget(destDir, "${base}_3d.png")
                val png = Model3DPreviewAndGifEngine.renderMeshPreviewPng(m, out, sizePx = 720)
                    ?: error("3D-Vorschau fehlgeschlagen.")
                UniversalConversionResult(listOf(png), "Isometrische 3D-Vorschau (PNG) erstellt")
            }
            "stl" -> {
                val out = if (project != null) {
                    val tempFile = CadShapeEngine.exportToStl(destDir, project)
                    val target = FileOperations.uniqueTarget(destDir, "${base}.stl")
                    tempFile.copyTo(target, overwrite = true)
                    if (tempFile.absolutePath != target.absolutePath) runCatching { tempFile.delete() }
                    target
                } else {
                    val m = mesh ?: error("3D-Mesh leer.")
                    writeMeshToStl(m, FileOperations.uniqueTarget(destDir, "${base}.stl"))
                }
                UniversalConversionResult(listOf(out), "STL für 3D-Druck erstellt")
            }
            "obj" -> {
                val out = if (project != null) {
                    val tempFile = CadShapeEngine.exportToObj(destDir, project)
                    val target = FileOperations.uniqueTarget(destDir, "${base}.obj")
                    tempFile.copyTo(target, overwrite = true)
                    if (tempFile.absolutePath != target.absolutePath) runCatching { tempFile.delete() }
                    target
                } else {
                    val m = mesh ?: error("3D-Mesh leer.")
                    writeMeshToObj(m, FileOperations.uniqueTarget(destDir, "${base}.obj"))
                }
                UniversalConversionResult(listOf(out), "OBJ 3D-Mesh erstellt")
            }
            "step" -> {
                val proj = project ?: error("STEP-Konvertierung erfordert CAD-/Mesh-Profil.")
                val tempFile = CadShapeEngine.exportToStep(destDir, proj)
                val target = FileOperations.uniqueTarget(destDir, "${base}.step")
                tempFile.copyTo(target, overwrite = true)
                if (tempFile.absolutePath != target.absolutePath) runCatching { tempFile.delete() }
                UniversalConversionResult(listOf(target), "STEP (ISO-10303-21) erstellt")
            }
            "svg" -> {
                val proj = project ?: error("SVG-Schnitt erfordert CAD-Profil.")
                val tempFile = CadShapeEngine.exportToSvg(destDir, proj)
                val target = FileOperations.uniqueTarget(destDir, "${base}.svg")
                tempFile.copyTo(target, overwrite = true)
                if (tempFile.absolutePath != target.absolutePath) runCatching { tempFile.delete() }
                UniversalConversionResult(listOf(target), "2D-SVG Schnittzeichnung erstellt")
            }
            else -> error("Unbekanntes 3D-Zielformat.")
        }
    }

    private fun writeMeshToStl(mesh: Model3DMesh, out: File): File {
        val sb = StringBuilder()
        sb.appendLine("solid converted_mesh")
        val sx = max(mesh.widthMm, 10f) * 0.5f
        val sy = max(mesh.heightMm, 10f) * 0.5f
        val sz = max(mesh.depthMm, 10f) * 0.5f
        mesh.triangles.forEach { t ->
            sb.appendLine("  facet normal 0 0 1")
            sb.appendLine("    outer loop")
            sb.appendLine(String.format(Locale.US, "      vertex %.3f %.3f %.3f", t.a.x * sx, t.a.y * sy, t.a.z * sz))
            sb.appendLine(String.format(Locale.US, "      vertex %.3f %.3f %.3f", t.b.x * sx, t.b.y * sy, t.b.z * sz))
            sb.appendLine(String.format(Locale.US, "      vertex %.3f %.3f %.3f", t.c.x * sx, t.c.y * sy, t.c.z * sz))
            sb.appendLine("    endloop")
            sb.appendLine("  endfacet")
        }
        sb.appendLine("endsolid converted_mesh")
        out.writeText(sb.toString(), Charsets.UTF_8)
        return out
    }

    private fun writeMeshToObj(mesh: Model3DMesh, out: File): File {
        val sb = StringBuilder()
        sb.appendLine("# SwipeDeck Universal Converter OBJ")
        val sx = max(mesh.widthMm, 10f) * 0.5f
        val sy = max(mesh.heightMm, 10f) * 0.5f
        val sz = max(mesh.depthMm, 10f) * 0.5f
        var idx = 1
        mesh.triangles.forEach { t ->
            sb.appendLine(String.format(Locale.US, "v %.3f %.3f %.3f", t.a.x * sx, t.a.y * sy, t.a.z * sz))
            sb.appendLine(String.format(Locale.US, "v %.3f %.3f %.3f", t.b.x * sx, t.b.y * sy, t.b.z * sz))
            sb.appendLine(String.format(Locale.US, "v %.3f %.3f %.3f", t.c.x * sx, t.c.y * sy, t.c.z * sz))
            sb.appendLine("f $idx ${idx + 1} ${idx + 2}")
            idx += 3
        }
        out.writeText(sb.toString(), Charsets.UTF_8)
        return out
    }

    private fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
}
