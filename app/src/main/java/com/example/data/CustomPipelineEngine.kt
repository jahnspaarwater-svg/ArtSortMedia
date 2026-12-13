package com.example.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID

enum class PipelineStepAction(
    val label: String,
    val shortBadge: String,
    val description: String
) {
    DEDUPE_TRASH("Duplikate aussortieren", "Duplikate", "Verschiebt doppelte Fotos sicher in .SwipeDeck_Trash"),
    STRIP_EXIF("EXIF & GPS entfernen", "EXIF-Clean", "Entfernt Kamera- & Standortdaten aus Bildern"),
    APPLY_LOOK_WATERMARK("Look-Preset + Wasserzeichen", "LUT + WM", "Wendet gewähltes Farb-Preset & Wasserzeichen an"),
    CONVERT_WEBP_1600("WebP 1600 px optimieren", "WebP 1600", "Wandelt alle Bilder parallel in kompaktes WebP um"),
    BATCH_RENAME_DATE("Nach Datum umbenennen", "Datum-Name", "Benennt Dateien sauber nach {Datum}_{Nr:03} um"),
    ZIP_ARCHIVE("Als ZIP verpacken", "ZIP", "Packt das Ergebnis in ein sofort teilbares ZIP-Archiv")
}

data class CustomWorkflowPipeline(
    val id: String = "pipe_${UUID.randomUUID().toString().take(8)}",
    val name: String,
    val steps: List<PipelineStepAction>,
    val lookPresetId: String = "lut_cine",
    val watermarkOverride: String = "",
    val pinnedToQuickMenu: Boolean = true
)

data class PipelineExecutionReport(
    val pipelineName: String,
    val completedSteps: Int,
    val logLines: List<String>,
    val outputFiles: List<File>
)

object CustomPipelineEngine {

    fun defaultPipelines(): List<CustomWorkflowPipeline> = listOf(
        CustomWorkflowPipeline(
            id = "pipe_social_clean",
            name = "Social-Ready Foto-Paket",
            steps = listOf(
                PipelineStepAction.DEDUPE_TRASH,
                PipelineStepAction.STRIP_EXIF,
                PipelineStepAction.APPLY_LOOK_WATERMARK,
                PipelineStepAction.ZIP_ARCHIVE
            ),
            lookPresetId = "lut_clarity",
            watermarkOverride = "© SwipeDeck",
            pinnedToQuickMenu = true
        ),
        CustomWorkflowPipeline(
            id = "pipe_web_archive",
            name = "Web-Archiv & Aufräumen",
            steps = listOf(
                PipelineStepAction.DEDUPE_TRASH,
                PipelineStepAction.CONVERT_WEBP_1600,
                PipelineStepAction.BATCH_RENAME_DATE
            ),
            pinnedToQuickMenu = true
        )
    )

    fun encode(list: List<CustomWorkflowPipeline>): String {
        val arr = JSONArray()
        list.forEach { p ->
            val stepsArr = JSONArray()
            p.steps.forEach { stepsArr.put(it.name) }
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("steps", stepsArr)
                    put("lookId", p.lookPresetId)
                    put("wm", p.watermarkOverride)
                    put("pin", p.pinnedToQuickMenu)
                }
            )
        }
        return arr.toString()
    }

    fun decode(json: String): List<CustomWorkflowPipeline> {
        if (json.isBlank()) return defaultPipelines()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val stepsArr = o.optJSONArray("steps")
                    val steps = buildList {
                        if (stepsArr != null) {
                            for (k in 0 until stepsArr.length()) {
                                runCatching { PipelineStepAction.valueOf(stepsArr.optString(k)) }.getOrNull()?.let { add(it) }
                            }
                        }
                    }
                    if (steps.isNotEmpty()) {
                        add(
                            CustomWorkflowPipeline(
                                id = o.optString("id", "pipe_$i"),
                                name = o.optString("name", "Pipeline ${i + 1}"),
                                steps = steps,
                                lookPresetId = o.optString("lookId", "lut_cine"),
                                watermarkOverride = o.optString("wm", ""),
                                pinnedToQuickMenu = o.optBoolean("pin", true)
                            )
                        )
                    }
                }
            }.ifEmpty { defaultPipelines() }
        }.getOrElse { defaultPipelines() }
    }

    /**
     * Executes a user-composed multi-step pipeline on [targetDir] with live progress reporting.
     */
    suspend fun executePipeline(
        context: Context,
        pipeline: CustomWorkflowPipeline,
        targetDir: File,
        availableLooks: List<ImageLookPreset>,
        onStepProgress: (stepIndex: Int, totalSteps: Int, stepLabel: String) -> Unit = { _, _, _ -> }
    ): PipelineExecutionReport = withContext(Dispatchers.IO) {
        val logs = mutableListOf<String>()
        val produced = mutableListOf<File>()
        val total = pipeline.steps.size.coerceAtLeast(1)
        val outDir = File(targetDir, "Pipeline_Exports").apply { mkdirs() }

        fun currentImages(): List<File> =
            targetDir.listFiles()?.filter { f ->
                f.isFile && f.extension.lowercase(Locale.US) in setOf("jpg", "jpeg", "png", "webp", "bmp")
            }?.sortedBy { it.name.lowercase(Locale.GERMAN) } ?: emptyList()

        fun toSources(files: List<File>): List<CompressionSourceItem> = files.map { f ->
            val ext = f.extension.lowercase(Locale.US)
            CompressionSourceItem(
                id = "pipe_${f.absolutePath.hashCode()}",
                name = f.name,
                uriString = android.net.Uri.fromFile(f).toString(),
                sizeBytes = f.length(),
                localFile = f,
                isImage = ext in setOf("jpg", "jpeg", "png", "webp", "bmp", "heic", "gif")
            )
        }

        pipeline.steps.forEachIndexed { idx, step ->
            onStepProgress(idx, total, step.label)
            when (step) {
                PipelineStepAction.DEDUPE_TRASH -> {
                    val scan = ExplorerSmartAutomationEngine.scanDirectoryForDuplicates(targetDir)
                    val toTrash = scan.redundantFiles
                    if (toTrash.isNotEmpty()) {
                        val (moved, _) = ExplorerSmartAutomationEngine.moveFilesToTrash(toTrash, targetDir)
                        logs += "Duplikate: $moved doppelte/unscharfe Dateien in Papierkorb verschoben"
                    } else {
                        logs += "Duplikate: Keine Duplikate gefunden"
                    }
                }

                PipelineStepAction.STRIP_EXIF -> {
                    val imgs = currentImages()
                    val res = UniversalFileConverterEngine.convert(
                        context = context,
                        sources = toSources(imgs),
                        target = ConversionTarget.IMG_STRIP_EXIF,
                        destDir = outDir,
                        config = ConverterRunConfig(imageQuality = 90, maxEdgePx = 0, autoStripExif = true)
                    )
                    res.fold(
                        onSuccess = { r ->
                            produced += r.outputFiles
                            logs += "EXIF entfernt: ${r.outputFiles.size} Bilder bereinigt"
                        },
                        onFailure = { logs += "EXIF-Schritt übersprungen (${it.message})" }
                    )
                }

                PipelineStepAction.APPLY_LOOK_WATERMARK -> {
                    val imgs = currentImages()
                    val baseLook = availableLooks.firstOrNull { it.id == pipeline.lookPresetId }
                        ?: ImageLookPresetEngine.builtInPresets().first()
                    val effectiveLook = if (pipeline.watermarkOverride.isNotBlank()) {
                        baseLook.copy(watermarkText = pipeline.watermarkOverride)
                    } else baseLook
                    val out = ImageLookPresetEngine.applyLookToBatch(
                        files = imgs,
                        preset = effectiveLook,
                        destDir = outDir,
                        quality = 88,
                        maxEdgePx = 2048
                    )
                    produced += out
                    logs += "Look „${effectiveLook.name}“: ${out.size} Bilder gerendert"
                }

                PipelineStepAction.CONVERT_WEBP_1600 -> {
                    val imgs = currentImages()
                    val res = UniversalFileConverterEngine.convert(
                        context = context,
                        sources = toSources(imgs),
                        target = ConversionTarget.IMG_TO_WEBP,
                        destDir = outDir,
                        config = ConverterRunConfig(imageQuality = 85, maxEdgePx = 1600, autoStripExif = true)
                    )
                    res.fold(
                        onSuccess = { r ->
                            produced += r.outputFiles
                            logs += "WebP 1600px: ${r.outputFiles.size} Dateien erstellt"
                        },
                        onFailure = { logs += "WebP fehlgeschlagen: ${it.message}" }
                    )
                }

                PipelineStepAction.BATCH_RENAME_DATE -> {
                    val targetFiles = (produced.takeIf { it.isNotEmpty() } ?: currentImages())
                    if (targetFiles.isNotEmpty()) {
                        val previews = ExplorerSmartAutomationEngine.previewBatchRename(
                            files = targetFiles,
                            pattern = "{Datum}_{Ordner}_{Nr:03}"
                        )
                        val count = ExplorerSmartAutomationEngine.applyBatchRename(previews)
                        logs += "Umbenannt: $count Dateien nach Datum & Nummer"
                    } else {
                        logs += "Umbenennen: Keine Dateien im Ziel"
                    }
                }

                PipelineStepAction.ZIP_ARCHIVE -> {
                    val packList = (produced.filter { it.exists() }.takeIf { it.isNotEmpty() } ?: currentImages())
                    if (packList.isNotEmpty()) {
                        val res = UniversalFileConverterEngine.convert(
                            context = context,
                            sources = toSources(packList),
                            target = ConversionTarget.ANY_TO_ZIP,
                            destDir = outDir
                        )
                        res.fold(
                            onSuccess = { r ->
                                produced += r.outputFiles
                                logs += "ZIP erstellt: ${r.outputFiles.firstOrNull()?.name ?: "Archiv"}"
                            },
                            onFailure = { logs += "ZIP fehlgeschlagen: ${it.message}" }
                        )
                    } else {
                        logs += "ZIP: Keine Dateien zum Verpacken"
                    }
                }
            }
        }
        onStepProgress(total, total, "Fertig")
        PipelineExecutionReport(
            pipelineName = pipeline.name,
            completedSteps = pipeline.steps.size,
            logLines = logs,
            outputFiles = produced.distinctBy { it.absolutePath }
        )
    }
}
