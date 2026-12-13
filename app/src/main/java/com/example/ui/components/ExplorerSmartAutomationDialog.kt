package com.example.ui.components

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
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.data.BatchRenamePreset
import com.example.data.ConverterBatchProgress
import com.example.data.ConverterRunConfig
import com.example.data.DuplicateScanReport
import com.example.data.ExplorerSmartAutomationEngine
import com.example.data.FolderAutopilotRule
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private enum class ExplorerAutoTab(val label: String) {
    DUPLICATES("Duplikate"),
    AUTOPILOT("Autopilot"),
    BATCH_RENAME("Umbenennen")
}

@Composable
fun ExplorerSmartAutomationDialog(
    currentDir: File,
    selectedFiles: List<File>,
    workspaceRoot: File,
    savedFolderRule: FolderAutopilotRule,
    converterConfig: ConverterRunConfig,
    onSaveFolderRule: (File, FolderAutopilotRule) -> Unit,
    onFilesChanged: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableStateOf(ExplorerAutoTab.DUPLICATES) }

    // Tab 1: Duplicate & Burst Photo Scan State
    var scanningDupes by remember { mutableStateOf(false) }
    var dupeReport by remember { mutableStateOf<DuplicateScanReport?>(null) }

    // Tab 2: Folder Autopilot State
    var selectedRule by remember(savedFolderRule) { mutableStateOf(savedFolderRule) }
    var runningAutopilot by remember { mutableStateOf(false) }
    var autopilotProgress by remember { mutableStateOf<ConverterBatchProgress?>(null) }
    var autopilotStatus by remember { mutableStateOf<String?>(null) }

    // Tab 3: Batch Rename State
    val targetRenameFiles = remember(selectedFiles, currentDir) {
        if (selectedFiles.isNotEmpty()) selectedFiles.filter { it.isFile }
        else currentDir.listFiles()?.filter { it.isFile && !it.name.startsWith(".") }.orEmpty()
    }
    var renamePattern by remember { mutableStateOf(BatchRenamePreset.DATE_FOLDER_NUM.pattern) }
    var renamePrefix by remember { mutableStateOf(currentDir.name.ifBlank { "Datei" }) }
    var findText by remember { mutableStateOf("") }
    var replaceText by remember { mutableStateOf("") }
    var applyingRename by remember { mutableStateOf(false) }

    val renamePreview = remember(targetRenameFiles, renamePattern, renamePrefix, findText, replaceText) {
        ExplorerSmartAutomationEngine.previewBatchRename(
            files = targetRenameFiles,
            pattern = renamePattern,
            prefix = renamePrefix,
            findText = findText,
            replaceText = replaceText
        )
    }

    LaunchedEffect(activeTab, currentDir.absolutePath) {
        if (activeTab == ExplorerAutoTab.DUPLICATES && dupeReport == null && !scanningDupes) {
            scanningDupes = true
            dupeReport = ExplorerSmartAutomationEngine.scanDirectoryForDuplicates(currentDir)
            scanningDupes = false
        }
    }

    AlertDialog(
        onDismissRequest = { if (!runningAutopilot && !applyingRename) onDismiss() },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.AutoAwesome, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(22.dp))
                Column {
                    Text("Explorer Smart-Automatik", fontWeight = FontWeight.Bold)
                    Text(
                        text = currentDir.name.ifBlank { "Arbeitsordner" },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8),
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
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ExplorerAutoTab.entries.forEach { tab ->
                        FilterChip(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = {
                                val ic = when (tab) {
                                    ExplorerAutoTab.DUPLICATES -> Icons.Filled.CleaningServices
                                    ExplorerAutoTab.AUTOPILOT -> Icons.Filled.Bolt
                                    ExplorerAutoTab.BATCH_RENAME -> Icons.Filled.DriveFileRenameOutline
                                }
                                Icon(ic, null, modifier = Modifier.size(15.dp))
                            },
                            modifier = Modifier.testTag("explorer_auto_tab_${tab.name.lowercase()}")
                        )
                    }
                }

                when (activeTab) {
                    ExplorerAutoTab.DUPLICATES -> {
                        if (scanningDupes) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Text(
                                    "Prüfe Dateien, Bild-Fingerabdrücke (dHash) & Schärfe…",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        } else {
                            val rep = dupeReport
                            if (rep == null || rep.groups.isEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFF0A1F1B),
                                    border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Alles sauber! ${rep?.scannedCount ?: 0} Dateien geprüft — keine exakten Duplikate oder ähnliche Serienbilder gefunden.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFA7F3D0),
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            } else {
                                val reclaimMb = rep.totalReclaimableBytes / (1024.0 * 1024.0)
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFF1E1328),
                                    border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "${rep.groups.size} Gruppe(n) · ${rep.redundantFiles.size} redundante Dateien (${String.format(Locale.GERMANY, "%.2f", reclaimMb)} MB)",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFFDE68A)
                                        )
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    val (moved, bytes) = ExplorerSmartAutomationEngine.moveFilesToTrash(rep.redundantFiles, workspaceRoot)
                                                    val mbStr = String.format(Locale.GERMANY, "%.2f", bytes / (1024.0 * 1024.0))
                                                    dupeReport = ExplorerSmartAutomationEngine.scanDirectoryForDuplicates(currentDir)
                                                    onFilesChanged("$moved Duplikat(e) sicher in Papierkorb verschoben ($mbStr MB frei)")
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B)),
                                            modifier = Modifier.fillMaxWidth().testTag("explorer_auto_clean_dupes_btn")
                                        ) {
                                            Icon(Icons.Filled.DeleteSweep, null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Redundante in Papierkorb (${rep.redundantFiles.size})", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                rep.groups.take(12).forEach { grp ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFF101828),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                text = grp.title,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (grp.isVisualBurst) Color(0xFF38BDF8) else Color(0xFFF87171)
                                            )
                                            grp.candidates.forEach { cand ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = cand.file.name,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (cand.isRecommendedKeep) Color(0xFF34D399) else Color(0xFFCBD5E1),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(
                                                        text = cand.reasonTag,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontFamily = JetBrainsMonoFamily,
                                                        color = if (cand.isRecommendedKeep) Color(0xFF34D399) else Color(0xFFFBBF24)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    ExplorerAutoTab.AUTOPILOT -> {
                        Text(
                            text = "Ordner-Autopilot: Speichere eine feste 1-Tap-Regel für „${currentDir.name}“ und starte sie jederzeit per Klick.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFCBD5E1)
                        )
                        FolderAutopilotRule.entries.forEach { rule ->
                            val isSel = selectedRule == rule
                            Surface(
                                onClick = {
                                    selectedRule = rule
                                    onSaveFolderRule(currentDir, rule)
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSel) Color(rule.accentHex).copy(alpha = 0.18f) else Color(0xFF101828),
                                border = BorderStroke(
                                    1.dp,
                                    if (isSel) Color(rule.accentHex) else Color.White.copy(alpha = 0.08f)
                                ),
                                modifier = Modifier.fillMaxWidth().testTag("explorer_autopilot_rule_${rule.id.lowercase()}")
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = rule.title,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSel) Color.White else Color(0xFFE2E8F0)
                                    )
                                    Text(
                                        text = rule.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF94A3B8)
                                    )
                                }
                            }
                        }
                        if (runningAutopilot) {
                            val prog = autopilotProgress
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = prog?.let { "Arbeitet parallel: ${it.completed}/${it.total} (${it.activeWorkers} Worker) · ${it.currentName}" }
                                        ?: "Autopilot läuft…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF38BDF8)
                                )
                                if (prog != null && prog.total > 0) {
                                    LinearProgressIndicator(
                                        progress = { (prog.completed.toFloat() / prog.total.toFloat()).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                            }
                        }
                        autopilotStatus?.let { msg ->
                            Text(msg, style = MaterialTheme.typography.labelSmall, color = Color(0xFF34D399))
                        }
                        Button(
                            onClick = {
                                if (selectedRule == FolderAutopilotRule.NONE) return@Button
                                runningAutopilot = true
                                autopilotProgress = null
                                autopilotStatus = null
                                scope.launch {
                                    val summary = ExplorerSmartAutomationEngine.runFolderAutopilot(
                                        context = context,
                                        dir = currentDir,
                                        rule = selectedRule,
                                        workspaceRoot = workspaceRoot,
                                        converterConfig = converterConfig,
                                        onProgress = { p ->
                                            scope.launch(Dispatchers.Main.immediate) { autopilotProgress = p }
                                        }
                                    )
                                    runningAutopilot = false
                                    autopilotStatus = summary
                                    onFilesChanged("Autopilot: $summary")
                                }
                            },
                            enabled = !runningAutopilot && selectedRule != FolderAutopilotRule.NONE,
                            modifier = Modifier.fillMaxWidth().testTag("explorer_autopilot_run_btn")
                        ) {
                            Icon(Icons.Filled.Bolt, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Autopilot jetzt auf Ordner ausführen", fontWeight = FontWeight.Bold)
                        }
                    }

                    ExplorerAutoTab.BATCH_RENAME -> {
                        Text(
                            text = "${targetRenameFiles.size} Datei(en) bereit (${if (selectedFiles.isNotEmpty()) "Auswahl" else "ganzer Ordner"})",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF38BDF8)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            BatchRenamePreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = renamePattern == preset.pattern,
                                    onClick = { renamePattern = preset.pattern },
                                    label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = renamePattern,
                            onValueChange = { renamePattern = it },
                            label = { Text("Muster ({Datum}, {Ordner}, {Nr:03}, {Breite}x{Höhe}, {Clean})") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = findText,
                                onValueChange = { findText = it },
                                label = { Text("Suchen") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = replaceText,
                                onValueChange = { replaceText = it },
                                label = { Text("Ersetzen") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        // Live Preview
                        val changedCount = renamePreview.count { it.changed }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF0A1120),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = "Live-Vorschau ($changedCount Änderungen):",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF94A3B8)
                                )
                                renamePreview.take(6).forEach { item ->
                                    Text(
                                        text = "${item.source.name}  →  ${item.targetName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMonoFamily,
                                        color = if (item.changed) Color(0xFF34D399) else Color(0xFF64748B),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        Button(
                            onClick = {
                                applyingRename = true
                                scope.launch {
                                    val done = ExplorerSmartAutomationEngine.applyBatchRename(renamePreview)
                                    withContext(Dispatchers.Main) {
                                        applyingRename = false
                                        onFilesChanged("$done Datei(en) per Smart-Muster umbenannt")
                                        onDismiss()
                                    }
                                }
                            },
                            enabled = !applyingRename && changedCount > 0,
                            modifier = Modifier.fillMaxWidth().testTag("explorer_batch_rename_apply_btn")
                        ) {
                            Text("$changedCount Datei(en) jetzt umbenennen", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (activeTab == ExplorerAutoTab.DUPLICATES) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            scanningDupes = true
                            dupeReport = ExplorerSmartAutomationEngine.scanDirectoryForDuplicates(currentDir)
                            scanningDupes = false
                        }
                    },
                    enabled = !scanningDupes
                ) {
                    Text("Neu scannen")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !runningAutopilot && !applyingRename) {
                Text("Schließen")
            }
        }
    )
}
