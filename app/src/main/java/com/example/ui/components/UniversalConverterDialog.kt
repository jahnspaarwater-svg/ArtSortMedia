package com.example.ui.components

import android.content.Intent
import androidx.core.content.FileProvider
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CompressionSourceItem
import com.example.data.ConversionTarget
import com.example.data.ConverterBatchProgress
import com.example.data.ConverterRunConfig
import com.example.data.SmartPipelinePreset
import com.example.data.UniversalConversionResult
import com.example.data.UniversalFileConverterEngine
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Universal "Datei → Datei" Converter & 1-Tap Smart-Pipelines Dialog.
 * Automatically detects the input file type (Image, PDF, Video, Audio, Markdown/HTML/CSV/JSON, 3D STL/OBJ/STEP)
 * and offers valid target formats + automated multi-step pipelines.
 */
@Composable
fun UniversalFileConverterDialog(
    initialSources: List<CompressionSourceItem>,
    availableCandidates: List<CompressionSourceItem> = emptyList(),
    destDir: File,
    config: ConverterRunConfig = ConverterRunConfig(),
    onCompleted: (UniversalConversionResult) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedSources by remember(initialSources) {
        mutableStateOf(
            if (initialSources.isNotEmpty()) initialSources
            else availableCandidates.take(1)
        )
    }
    var isRunning by remember { mutableStateOf(false) }
    var activeTaskLabel by remember { mutableStateOf("") }
    var batchProgress by remember { mutableStateOf<ConverterBatchProgress?>(null) }
    var resultState by remember { mutableStateOf<UniversalConversionResult?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val primaryCategory = remember(selectedSources) {
        selectedSources.firstOrNull()?.let { UniversalFileConverterEngine.detectCategory(it) }
    }
    val targets = remember(selectedSources) {
        UniversalFileConverterEngine.availableTargetsFor(selectedSources)
    }
    val pipelines = remember(selectedSources) {
        UniversalFileConverterEngine.availablePipelinesFor(selectedSources)
    }

    fun reportProgress(progress: ConverterBatchProgress) {
        scope.launch(Dispatchers.Main.immediate) {
            batchProgress = progress
        }
    }

    fun launchConversion(label: String, block: suspend () -> Result<UniversalConversionResult>) {
        if (isRunning || selectedSources.isEmpty()) return
        isRunning = true
        activeTaskLabel = label
        batchProgress = null
        errorMessage = null
        resultState = null
        scope.launch {
            val res = block()
            isRunning = false
            batchProgress = null
            res.onSuccess { conv ->
                resultState = conv
                onCompleted(conv)
            }.onFailure { err ->
                errorMessage = err.message ?: "Umwandlung fehlgeschlagen."
            }
        }
    }

    fun shareOutputFile(file: File) {
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "*/*"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Umgewandelte Datei teilen"))
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isRunning) onDismiss() },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.SwapHoriz, null, tint = Color(0xFF38BDF8))
                Column {
                    Text("Datei → Datei Konverter", fontWeight = FontWeight.Bold)
                    Text(
                        text = if (selectedSources.isEmpty()) "Datei wählen"
                        else if (selectedSources.size == 1) "${selectedSources.first().name} (${primaryCategory?.label ?: "Datei"})"
                        else "${selectedSources.size} Dateien (${primaryCategory?.label ?: "Auswahl"})",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF38BDF8),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Active Smart-Defaults pill from AppSettings
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF0E1B31),
                    border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val edgeLabel = if (config.maxEdgePx <= 0) "Original" else "${config.maxEdgePx}px"
                    val folderLabel = if (config.useExportsSubfolder) " · Exports/" else ""
                    Text(
                        text = "Defaults: ${config.imageQuality}% · Max $edgeLabel · GIF ${config.gifFrames}F/${config.gifSizePx}px$folderLabel",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFamily,
                        color = Color(0xFF93C5FD),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                // Quick candidate picker when opened from Dashboard or Explorer without selection
                if (initialSources.isEmpty() && availableCandidates.isNotEmpty()) {
                    Text(
                        text = "Quelldatei wählen:",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF94A3B8)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        availableCandidates.take(24).forEach { cand ->
                            val isSel = selectedSources.any { it.id == cand.id }
                            FilterChip(
                                selected = isSel,
                                onClick = {
                                    selectedSources = listOf(cand)
                                    resultState = null
                                    errorMessage = null
                                },
                                label = {
                                    Text(
                                        text = cand.name.take(22),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                }

                // Active progress indicator (with live Parallel Batch Worker Queue bar!)
                if (isRunning) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF102038),
                        border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp, color = Color(0xFF38BDF8))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = batchProgress?.let { "Parallel-Queue: ${it.completed} / ${it.total} (${it.activeWorkers} Worker)" } ?: "Wandle um…",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = batchProgress?.currentName?.ifBlank { activeTaskLabel } ?: activeTaskLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF94A3B8),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            batchProgress?.let { prog ->
                                if (prog.total > 0) {
                                    LinearProgressIndicator(
                                        progress = { (prog.completed.toFloat() / prog.total.toFloat()).coerceIn(0f, 1f) },
                                        color = Color(0xFF38BDF8),
                                        trackColor = Color.White.copy(alpha = 0.12f),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }

                // Result success card with instant 1-tap Share!
                resultState?.let { res ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF0A241E),
                        border = BorderStroke(1.2.dp, Color(0xFF34D399)),
                        modifier = Modifier.fillMaxWidth().testTag("converter_result_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                Icon(Icons.Filled.CheckCircle, null, tint = Color(0xFF34D399), modifier = Modifier.size(18.dp))
                                Text(res.summary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Color(0xFF34D399))
                            }
                            res.outputFiles.take(5).forEach { f ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = f.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMonoFamily,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    TextButton(onClick = { shareOutputFile(f) }) {
                                        Icon(Icons.Filled.Share, null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text("Teilen", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                            Text(
                                text = "Gespeichert in: ${if (config.useExportsSubfolder) "${destDir.name}/Exports" else destDir.name}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }
                }

                // Error banner
                errorMessage?.let { err ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF2B1218),
                        border = BorderStroke(1.dp, Color(0xFFF87171)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFCA5A5),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                // 1-TAP SMART-PIPELINES (Multi-Step Automations)
                if (pipelines.isNotEmpty() && !isRunning) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.AutoAwesome, null, tint = Color(0xFFFBBF24), modifier = Modifier.size(15.dp))
                        Text(
                            text = "Smart-Pipelines (1 Tipp = mehrere Schritte)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFBBF24)
                        )
                    }
                    pipelines.forEach { pipe ->
                        val accent = Color(pipe.accentHex)
                        Surface(
                            onClick = {
                                launchConversion(pipe.title) {
                                    UniversalFileConverterEngine.runPipeline(context, selectedSources, pipe, destDir, config, ::reportProgress)
                                }
                            },
                            shape = RoundedCornerShape(13.dp),
                            color = accent.copy(alpha = 0.14f),
                            border = BorderStroke(1.1.dp, accent.copy(alpha = 0.65f)),
                            modifier = Modifier.fillMaxWidth().testTag("converter_${pipe.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pipe.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Color.White)
                                    Text(pipe.subtitle, style = MaterialTheme.typography.labelSmall, color = Color(0xFFCBD5E1))
                                }
                                Spacer(Modifier.width(8.dp))
                                Surface(shape = RoundedCornerShape(8.dp), color = accent) {
                                    Text(
                                        text = pipe.badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF06101E),
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // DIRECT FILE-TO-FILE FORMAT CONVERSIONS
                if (targets.isNotEmpty() && !isRunning) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Direkt umwandeln in:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFE2E8F0)
                    )
                    targets.forEach { target ->
                        val accent = Color(target.accentHex)
                        Surface(
                            onClick = {
                                launchConversion(target.title) {
                                    UniversalFileConverterEngine.convert(context, selectedSources, target, destDir, config, ::reportProgress)
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF121C30),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.36f)),
                            modifier = Modifier.fillMaxWidth().testTag("converter_target_${target.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(target.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Color.White)
                                    Text(target.subtitle, style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
                                }
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = accent.copy(alpha = 0.18f),
                                    border = BorderStroke(1.dp, accent.copy(alpha = 0.6f))
                                ) {
                                    Text(
                                        text = target.badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = accent,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                } else if (selectedSources.isEmpty()) {
                    Text(
                        text = "Wähle im Datei-Explorer oder in der Bibliothek mindestens eine Datei aus, um passende Zielformate zu sehen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF94A3B8)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = !isRunning) {
                Text("Schließen")
            }
        }
    )
}
