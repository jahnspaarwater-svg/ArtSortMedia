package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.CustomPipelineEngine
import com.example.data.CustomWorkflowPipeline
import com.example.data.EditFilter
import com.example.data.ImageLookPreset
import com.example.data.ImageLookPresetEngine
import com.example.data.PipelineExecutionReport
import com.example.data.PipelineStepAction
import com.example.data.WatermarkPosition
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.UUID

@Composable
fun CustomPipelineAndLookDialog(
    targetDir: File,
    savedPipelinesJson: String,
    savedLooksJson: String,
    onSavePipelinesJson: (String) -> Unit,
    onSaveLooksJson: (String) -> Unit,
    onCompleted: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableStateOf(0) } // 0 = Pipeline-Baukasten, 1 = Bild-Look & Wasserzeichen
    var pipelines by remember(savedPipelinesJson) { mutableStateOf(CustomPipelineEngine.decode(savedPipelinesJson)) }
    var looks by remember(savedLooksJson) { mutableStateOf(ImageLookPresetEngine.decodePresets(savedLooksJson)) }

    var isRunning by remember { mutableStateOf(false) }
    var progressFrac by remember { mutableFloatStateOf(0f) }
    var progressLabel by remember { mutableStateOf("") }
    var lastReport by remember { mutableStateOf<PipelineExecutionReport?>(null) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    // Pipeline Builder State
    var newPipeName by remember { mutableStateOf("Mein Foto-Workflow") }
    val selectedSteps = remember {
        mutableStateListOf(
            PipelineStepAction.STRIP_EXIF,
            PipelineStepAction.APPLY_LOOK_WATERMARK,
            PipelineStepAction.ZIP_ARCHIVE
        )
    }
    var builderLookId by remember { mutableStateOf(looks.firstOrNull()?.id ?: "lut_cine") }
    var builderWatermark by remember { mutableStateOf("") }

    // Image Look / Watermark Editor State
    var lookName by remember { mutableStateOf("Studio Look") }
    var lookFilter by remember { mutableStateOf(EditFilter.VIVID) }
    var lookBrightness by remember { mutableFloatStateOf(1.02f) }
    var lookContrast by remember { mutableFloatStateOf(1.12f) }
    var lookSaturation by remember { mutableFloatStateOf(1.08f) }
    var lookWarmth by remember { mutableFloatStateOf(0.05f) }
    var lookWatermark by remember { mutableStateOf("© SwipeDeck") }
    var lookWmAlpha by remember { mutableFloatStateOf(0.45f) }
    var lookWmPos by remember { mutableStateOf(WatermarkPosition.BOTTOM_RIGHT) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 680.dp)
                .testTag("custom_pipeline_look_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AutoFixHigh, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("Pipelines & Bild-Presets", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Zielordner: ${targetDir.name}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Schließen")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        label = { Text("Pipeline-Baukasten") },
                        modifier = Modifier.testTag("pipeline_tab_builder")
                    )
                    FilterChip(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        label = { Text("Bild-Looks & Wasserzeichen") },
                        modifier = Modifier.testTag("pipeline_tab_looks")
                    )
                }

                if (isRunning) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(progressLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        LinearProgressIndicator(progress = { progressFrac }, modifier = Modifier.fillMaxWidth())
                    }
                }

                if (statusBanner != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                    ) {
                        Text(
                            statusBanner!!,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (activeTab == 0) {
                        Text("Gespeicherte 1-Tap-Pipelines", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                        pipelines.forEach { pipe ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(pipe.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                        Row {
                                            IconButton(
                                                enabled = !isRunning,
                                                onClick = {
                                                    scope.launch {
                                                        isRunning = true
                                                        progressFrac = 0f
                                                        val rep = CustomPipelineEngine.executePipeline(
                                                            context = context,
                                                            pipeline = pipe,
                                                            targetDir = targetDir,
                                                            availableLooks = looks
                                                        ) { idx, tot, lbl ->
                                                            progressFrac = (idx.toFloat() / tot.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                            progressLabel = "${idx + 1}/$tot · $lbl"
                                                        }
                                                        isRunning = false
                                                        lastReport = rep
                                                        statusBanner = "„${rep.pipelineName}“ fertig (${rep.outputFiles.size} Ausgabedateien)."
                                                        onCompleted(statusBanner!!)
                                                    }
                                                },
                                                modifier = Modifier.testTag("run_pipeline_${pipe.id}")
                                            ) {
                                                Icon(Icons.Default.PlayArrow, contentDescription = "Pipeline starten", tint = Color(0xFF34D399))
                                            }
                                            IconButton(onClick = {
                                                val updated = pipelines.filterNot { it.id == pipe.id }
                                                pipelines = updated
                                                onSavePipelinesJson(CustomPipelineEngine.encode(updated))
                                            }) {
                                                Icon(Icons.Default.DeleteOutline, contentDescription = "Löschen")
                                            }
                                        }
                                    }
                                    Text(
                                        pipe.steps.joinToString(" → ") { it.shortBadge },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        if (lastReport != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF0A241E),
                                border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.4f))
                            ) {
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("Protokoll: ${lastReport!!.pipelineName}", fontWeight = FontWeight.Bold, color = Color(0xFF34D399), style = MaterialTheme.typography.labelMedium)
                                    lastReport!!.logLines.forEach { line ->
                                        Text("• $line", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                    }
                                }
                            }
                        }

                        HorizontalDivider()
                        Text("Neue Wenn→Dann-Kette bauen", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                        OutlinedTextField(
                            value = newPipeName,
                            onValueChange = { newPipeName = it },
                            label = { Text("Pipeline-Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("Schritte wählen (Reihenfolge = Ausführung):", style = MaterialTheme.typography.labelSmall)
                        PipelineStepAction.entries.forEach { action ->
                            val isSelected = action in selectedSteps
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    if (isSelected) selectedSteps.remove(action) else selectedSteps.add(action)
                                },
                                label = { Text("${if (isSelected) "${selectedSteps.indexOf(action) + 1}. " else ""}${action.label}") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (PipelineStepAction.APPLY_LOOK_WATERMARK in selectedSteps) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                looks.forEach { lk ->
                                    FilterChip(
                                        selected = builderLookId == lk.id,
                                        onClick = { builderLookId = lk.id },
                                        label = { Text(lk.name) }
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = builderWatermark,
                                onValueChange = { builderWatermark = it },
                                label = { Text("Wasserzeichen-Text (optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Button(
                            enabled = selectedSteps.isNotEmpty() && newPipeName.isNotBlank(),
                            onClick = {
                                val created = CustomWorkflowPipeline(
                                    name = newPipeName.trim(),
                                    steps = selectedSteps.toList(),
                                    lookPresetId = builderLookId,
                                    watermarkOverride = builderWatermark.trim()
                                )
                                val next = listOf(created) + pipelines
                                pipelines = next
                                onSavePipelinesJson(CustomPipelineEngine.encode(next))
                                statusBanner = "Pipeline „${created.name}“ gespeichert & im Schnellmenü bereit!"
                            },
                            modifier = Modifier.fillMaxWidth().testTag("save_new_pipeline_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Pipeline speichern")
                        }
                    } else {
                        // Tab 1: Image LUT/Look Presets & Batch Watermark
                        Text("Gespeicherte Bild-Looks (1-Tap Batch auf Ordner)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                        looks.forEach { preset ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(preset.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            "${preset.filter.label} · K ${String.format(Locale.US, "%.2f", preset.contrast)}" +
                                                if (preset.watermarkText.isNotBlank()) " · WM: ${preset.watermarkText}" else "",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Button(
                                        enabled = !isRunning,
                                        onClick = {
                                            val imgs = targetDir.listFiles()?.filter { f ->
                                                f.isFile && f.extension.lowercase(Locale.US) in setOf("jpg", "jpeg", "png", "webp", "bmp")
                                            } ?: emptyList()
                                            if (imgs.isEmpty()) {
                                                statusBanner = "Keine Bilder im Ordner ${targetDir.name} gefunden."
                                                return@Button
                                            }
                                            scope.launch {
                                                isRunning = true
                                                progressFrac = 0f
                                                val outDir = File(targetDir, "Look_Exports")
                                                val out = ImageLookPresetEngine.applyLookToBatch(
                                                    files = imgs,
                                                    preset = preset,
                                                    destDir = outDir
                                                ) { done, tot ->
                                                    progressFrac = (done.toFloat() / tot.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                    progressLabel = "Look ${preset.name}: $done / $tot Bilder"
                                                }
                                                isRunning = false
                                                statusBanner = "${out.size} Bilder mit „${preset.name}“ in Look_Exports gespeichert."
                                                onCompleted(statusBanner!!)
                                            }
                                        },
                                        modifier = Modifier.testTag("apply_look_batch_${preset.id}")
                                    ) {
                                        Text("Batch")
                                    }
                                }
                            }
                        }

                        HorizontalDivider()
                        Text("Neues Look- & Wasserzeichen-Preset", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                        OutlinedTextField(
                            value = lookName,
                            onValueChange = { lookName = it },
                            label = { Text("Preset-Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            EditFilter.entries.forEach { ef ->
                                FilterChip(
                                    selected = lookFilter == ef,
                                    onClick = { lookFilter = ef },
                                    label = { Text(ef.label) }
                                )
                            }
                        }
                        PrecisionScrubSlider("Belichtung", lookBrightness, 0.5f..1.5f, { lookBrightness = it }, unitSuffix = "×", decimals = 2)
                        PrecisionScrubSlider("Kontrast", lookContrast, 0.6f..1.6f, { lookContrast = it }, unitSuffix = "×", decimals = 2)
                        PrecisionScrubSlider("Sättigung", lookSaturation, 0f..1.8f, { lookSaturation = it }, unitSuffix = "×", decimals = 2)
                        PrecisionScrubSlider("Wärme", lookWarmth, -0.35f..0.35f, { lookWarmth = it }, unitSuffix = "", decimals = 2)
                        OutlinedTextField(
                            value = lookWatermark,
                            onValueChange = { lookWatermark = it },
                            label = { Text("Wasserzeichen-Text (leer = aus)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            WatermarkPosition.entries.forEach { pos ->
                                FilterChip(
                                    selected = lookWmPos == pos,
                                    onClick = { lookWmPos = pos },
                                    label = { Text(pos.label) }
                                )
                            }
                        }
                        PrecisionScrubSlider("Wasserzeichen-Deckkraft", lookWmAlpha, 0.1f..0.95f, { lookWmAlpha = it }, unitSuffix = "", decimals = 2)
                        OutlinedButton(
                            onClick = {
                                val created = ImageLookPreset(
                                    id = "lut_${UUID.randomUUID().toString().take(6)}",
                                    name = lookName.trim().ifBlank { "Mein Look" },
                                    filter = lookFilter,
                                    brightness = lookBrightness,
                                    contrast = lookContrast,
                                    saturation = lookSaturation,
                                    warmth = lookWarmth,
                                    watermarkText = lookWatermark.trim(),
                                    watermarkAlpha = lookWmAlpha,
                                    watermarkPosition = lookWmPos
                                )
                                val next = listOf(created) + looks
                                looks = next
                                onSaveLooksJson(ImageLookPresetEngine.encodePresets(next))
                                statusBanner = "Look-Preset „${created.name}“ gespeichert!"
                            },
                            modifier = Modifier.fillMaxWidth().testTag("save_look_preset_btn")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Look-Preset speichern")
                        }
                    }
                }
            }
        }
    }
}
