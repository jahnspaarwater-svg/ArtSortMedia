package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AppSettings
import com.example.data.DuplicateGroup
import com.example.data.DuplicatePolicy
import com.example.data.SourceRecoveryReport
import com.example.data.StorageBreakdown
import com.example.ui.theme.JetBrainsMonoFamily
import java.io.File

/**
 * Dialog to create ANY new file (.txt, .md, .m3u, .json, .csv, or custom extension)
 * directly inside the currently open File Explorer directory.
 */
@Composable
fun CreateFileInDirDialog(
    currentDirName: String,
    onCreate: (name: String, extension: String, content: String, openAfter: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val presets = listOf(
        "txt" to "Text (.txt)",
        "md" to "Markdown (.md)",
        "m3u" to "Playlist (.m3u)",
        "json" to "JSON (.json)",
        "csv" to "CSV (.csv)",
        "" to "Eigene"
    )
    var selectedExt by remember { mutableStateOf("txt") }
    var fileName by remember { mutableStateOf("") }
    var initialContent by remember { mutableStateOf("") }
    var openAfter by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Description, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("Neue Datei erstellen", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("in „$currentDirName“", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { (ext, label) ->
                        FilterChip(
                            selected = selectedExt == ext,
                            onClick = { selectedExt = ext },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = {
                        Text(if (selectedExt.isBlank()) "Dateiname inkl. Endung" else "Dateiname (.$selectedExt wird ergänzt)")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("create_file_name_input")
                )

                OutlinedTextField(
                    value = initialContent,
                    onValueChange = { initialContent = it },
                    label = { Text("Startinhalt (optional)") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Direkt danach öffnen", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                    Switch(checked = openAfter, onCheckedChange = { openAfter = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (fileName.isNotBlank()) {
                        onCreate(fileName.trim(), selectedExt, initialContent, openAfter)
                        onDismiss()
                    }
                },
                enabled = fileName.isNotBlank(),
                modifier = Modifier.testTag("create_file_confirm_btn")
            ) { Text("Erstellen") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}

data class PlaylistToCopiesOptions(
    val targetFolderName: String,
    val addTrackNumbers: Boolean,
    val duplicatePolicy: DuplicatePolicy,
    val autoRepairMissing: Boolean,
    val switchPlaylistToCopyMode: Boolean
)

/**
 * Dialog to convert an `.m3u` file OR an App Playlist into a real folder full of copied media files,
 * with built-in automatic missing-source search & repair!
 */
@Composable
fun PlaylistToCopiesDialog(
    sourceTitle: String,
    defaultFolderName: String,
    defaultDuplicatePolicy: DuplicatePolicy,
    defaultAutoRepair: Boolean,
    showSwitchToCopyToggle: Boolean,
    onConfirm: (PlaylistToCopiesOptions) -> Unit,
    onDismiss: () -> Unit
) {
    var folderName by remember(defaultFolderName) { mutableStateOf(defaultFolderName) }
    var addNumbers by remember { mutableStateOf(true) }
    var autoRepair by remember(defaultAutoRepair) { mutableStateOf(defaultAutoRepair) }
    var switchToCopy by remember { mutableStateOf(false) }
    var dupPolicy by remember(defaultDuplicatePolicy) { mutableStateOf(defaultDuplicatePolicy) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.ContentCopy, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("Playlist → Kopien", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(sourceTitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text("Zielordner in Playlists/") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("pl_copy_folder_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Fehlende Quellen automatisch finden", style = MaterialTheme.typography.bodyMedium, color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text("Sucht verschobene/umbenannte Dateien automatisch im Workspace & repariert Pfade", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = autoRepair, onCheckedChange = { autoRepair = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Track-Nummerierung (01_, 02_…)", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                        Text("Behält die Playlist-Reihenfolge im Zielordner bei", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = addNumbers, onCheckedChange = { addNumbers = it })
                }

                if (showSwitchToCopyToggle) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Playlist auf Modus „Kopien“ umstellen", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                            Text("Künftige Zuordnungen kopieren direkt in diesen Ordner", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = switchToCopy, onCheckedChange = { switchToCopy = it })
                    }
                }

                Text("Bei vorhandenen Dateien:", style = MaterialTheme.typography.labelLarge, color = Color.White)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DuplicatePolicy.entries.forEach { pol ->
                        FilterChip(
                            selected = dupPolicy == pol,
                            onClick = { dupPolicy = pol },
                            label = { Text(pol.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (folderName.isNotBlank()) {
                        onConfirm(
                            PlaylistToCopiesOptions(
                                targetFolderName = folderName.trim(),
                                addTrackNumbers = addNumbers,
                                duplicatePolicy = dupPolicy,
                                autoRepairMissing = autoRepair,
                                switchPlaylistToCopyMode = switchToCopy
                            )
                        )
                        onDismiss()
                    }
                },
                enabled = folderName.isNotBlank(),
                modifier = Modifier.testTag("pl_copy_confirm_btn")
            ) { Text("In Kopien umwandeln") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}

/**
 * Batch Rename Dialog for multiple selected files with live preview of the first 3 files.
 */
@Composable
fun BatchRenameDialog(
    files: List<File>,
    onConfirm: (prefix: String, findText: String, replaceText: String, addNumbering: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var prefix by remember { mutableStateOf("") }
    var findText by remember { mutableStateOf("") }
    var replaceText by remember { mutableStateOf("") }
    var addNumbering by remember { mutableStateOf(true) }

    val previewLines = remember(files, prefix, findText, replaceText, addNumbering) {
        files.take(3).mapIndexed { idx, f ->
            val dot = if (!f.isDirectory) f.name.lastIndexOf('.') else -1
            val stem = if (dot > 0) f.name.substring(0, dot) else f.name
            val ext = if (dot > 0) f.name.substring(dot) else ""
            val rep = if (findText.isNotEmpty()) stem.replace(findText, replaceText) else stem
            val num = if (addNumbering) String.format("%02d_", idx + 1) else ""
            "${f.name}  →  $num$prefix$rep$ext"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.DriveFileRenameOutline, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Stapel-Umbenennen (${files.size})")
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = prefix,
                    onValueChange = { prefix = it },
                    label = { Text("Präfix voranstellen (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Fortlaufend nummerieren (01_, 02_…)", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                    Switch(checked = addNumbering, onCheckedChange = { addNumbering = it })
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0B0F1A),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Vorschau:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        previewLines.forEach { line ->
                            Text(
                                text = line,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFamily,
                                color = Color.White.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(prefix, findText, replaceText, addNumbering)
                    onDismiss()
                },
                modifier = Modifier.testTag("batch_rename_confirm_btn")
            ) { Text("Umbenennen") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}

/**
 * In-Explorer Quick Settings Dialog (gives instant access to all dedicated Explorer preferences
 * without leaving the File Manager!).
 */
@Composable
fun ExplorerQuickSettingsDialog(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onRunGlobalAutoRepair: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Tune, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Dateiexplorer-Einstellungen")
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Galerie-Spalten (1–6 · auch per Pinch-Zoom)", style = MaterialTheme.typography.labelLarge, color = Color.White)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    (1..6).forEach { cols ->
                        FilterChip(
                            selected = settings.fmGridColumns == cols,
                            onClick = { onUpdateSettings { it.copy(fmGridColumns = cols) } },
                            label = { Text("${cols}×") }
                        )
                    }
                }
                Text("Kachel-Format", style = MaterialTheme.typography.labelMedium, color = Color(0xFFCBD5E1))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(3 to "Original-Profil", 0 to "1:1 Quadrat", 1 to "4:5 Hoch", 2 to "16:9 Breit").forEach { (mode, lbl) ->
                        FilterChip(
                            selected = settings.fmGridAspectMode == mode,
                            onClick = { onUpdateSettings { it.copy(fmGridAspectMode = mode) } },
                            label = { Text(lbl) }
                        )
                    }
                }

                ExplorerSwitchRow("Auto-Floating-Presets im Explorer", settings.explorerAutoFloatingPresets) { v ->
                    onUpdateSettings { it.copy(explorerAutoFloatingPresets = v) }
                }

                ExplorerSwitchRow("Ordner immer oben", settings.fmFoldersFirst) { v ->
                    onUpdateSettings { it.copy(fmFoldersFirst = v) }
                }
                ExplorerSwitchRow("Dateigröße anzeigen", settings.fmShowFileSize) { v ->
                    onUpdateSettings { it.copy(fmShowFileSize = v) }
                }
                ExplorerSwitchRow("Änderungsdatum anzeigen", settings.fmShowFileDate) { v ->
                    onUpdateSettings { it.copy(fmShowFileDate = v) }
                }
                ExplorerSwitchRow("Dateiendungen anzeigen", settings.fmShowExtensions) { v ->
                    onUpdateSettings { it.copy(fmShowExtensions = v) }
                }
                ExplorerSwitchRow("Papierkorb (.Trash) statt sofort löschen", settings.fmUseTrash) { v ->
                    onUpdateSettings { it.copy(fmUseTrash = v) }
                }
                ExplorerSwitchRow("Vor dem Löschen bestätigen", settings.fmConfirmDelete) { v ->
                    onUpdateSettings { it.copy(fmConfirmDelete = v) }
                }
                ExplorerSwitchRow("Versteckte Dateien anzeigen", settings.fmShowHidden) { v ->
                    onUpdateSettings { it.copy(fmShowHidden = v) }
                }
                ExplorerSwitchRow("Fehlende Quellen automatisch suchen", settings.fmAutoRepairSources) { v ->
                    onUpdateSettings { it.copy(fmAutoRepairSources = v) }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onRunGlobalAutoRepair()
                    },
                    modifier = Modifier.fillMaxWidth().testTag("fm_settings_auto_repair_btn")
                ) {
                    Icon(Icons.Filled.AutoFixHigh, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Alle Quellen & Playlists jetzt prüfen")
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Fertig") }
        }
    )
}

@Composable
private fun ExplorerSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/**
 * Clean German Summary Report Dialog shown after Automatic Missing-Source Repair or Playlist→Copies conversion.
 */
@Composable
fun SourceRecoveryReportDialog(
    report: SourceRecoveryReport,
    onOpenOutputFolder: ((File) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (report.stillMissingCount == 0) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                    contentDescription = null,
                    tint = if (report.stillMissingCount == 0) Color(0xFF34D399) else Color(0xFFFBBF24)
                )
                Spacer(Modifier.width(8.dp))
                Text(report.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Metric Summary Pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ReportStatBox("Geprüft", report.totalChecked.toString(), Color.White, Modifier.weight(1f))
                    if (report.copiedCount > 0 || report.outputFolderPath != null) {
                        ReportStatBox("Kopiert", report.copiedCount.toString(), Color(0xFF34D399), Modifier.weight(1f))
                    }
                    ReportStatBox("Repariert", report.autoRepairedCount.toString(), accent, Modifier.weight(1f))
                    ReportStatBox("Fehlt", report.stillMissingCount.toString(), if (report.stillMissingCount > 0) Color(0xFFF87171) else Color(0xFF94A3B8), Modifier.weight(1f))
                }

                if (report.skippedCount > 0) {
                    Text(
                        text = "${report.skippedCount} bereits vorhandene Dateien übersprungen.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (report.repairedEntries.isNotEmpty()) {
                    Text("Automatisch wiedergefunden & repariert:", style = MaterialTheme.typography.labelLarge, color = accent, fontWeight = FontWeight.Bold)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF0D1422),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            report.repairedEntries.forEach { item ->
                                Text(
                                    text = "✓ $item",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = Color(0xFF34D399)
                                )
                            }
                        }
                    }
                }

                if (report.missingEntries.isNotEmpty()) {
                    Text("Nicht gefunden (evtl. gelöscht):", style = MaterialTheme.typography.labelLarge, color = Color(0xFFF87171), fontWeight = FontWeight.Bold)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF1A1018),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            report.missingEntries.forEach { item ->
                                Text(
                                    text = "• $item",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = Color(0xFFFCA5A5)
                                )
                            }
                        }
                    }
                }

                if (report.repairedEntries.isEmpty() && report.missingEntries.isEmpty()) {
                    Text(
                        text = if (report.outputFolderPath != null) {
                            "Alle Quellen waren gültig und wurden sauber kopiert."
                        } else {
                            "Alle geprüften Mediathek- und Playlist-Quellen sind vollständig intakt!"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF34D399)
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val outPath = report.outputFolderPath
                if (outPath != null && onOpenOutputFolder != null) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenOutputFolder(File(outPath))
                        }
                    ) {
                        Icon(Icons.Filled.FolderOpen, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Ordner öffnen")
                    }
                }
                Button(onClick = onDismiss) { Text("OK") }
            }
        }
    )
}

@Composable
private fun ReportStatBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .background(Color(0xFF131A2B), RoundedCornerShape(10.dp))
            .padding(vertical = 8.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFamily, color = color)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Dialog to pack selected files/folders into a real `.zip` archive in the current folder.
 */
@Composable
fun ZipCreateDialog(
    selectedCount: Int,
    defaultName: String,
    onConfirm: (archiveName: String) -> Unit,
    onDismiss: () -> Unit
) {
    var archiveName by remember(defaultName) { mutableStateOf(defaultName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.FolderZip, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("Als ZIP verpacken", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("$selectedCount Elemente ausgewählt", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        text = {
            OutlinedTextField(
                value = archiveName,
                onValueChange = { archiveName = it },
                label = { Text("Archivname (.zip wird ergänzt)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("zip_archive_name_input")
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    if (archiveName.isNotBlank()) {
                        onConfirm(archiveName.trim())
                        onDismiss()
                    }
                },
                enabled = archiveName.isNotBlank(),
                modifier = Modifier.testTag("zip_create_confirm_btn")
            ) { Text("ZIP erstellen") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}

/**
 * Combined Workspace Storage Breakdown + SHA-256 Duplicate File Finder dialog with 1-tap cleanup.
 */
@Composable
fun StorageAndDuplicatesDialog(
    breakdown: StorageBreakdown?,
    duplicates: List<DuplicateGroup>,
    isLoading: Boolean,
    onRefresh: () -> Unit,
    onMoveDuplicatesToTrash: (List<File>) -> Unit,
    onOpenFile: (File) -> Unit,
    onDismiss: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Speicher, 1 = Duplikate
    val allExtraDuplicates = remember(duplicates) {
        duplicates.flatMap { group -> group.files.drop(1) }
    }
    val totalReclaimable = remember(duplicates) {
        duplicates.sumOf { it.reclaimableBytes }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Storage, null, tint = accent)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Speicher & Duplikate",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onRefresh, enabled = !isLoading, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Filled.Refresh, "Neu scannen", tint = Color.White)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        label = { Text("Speicher") },
                        modifier = Modifier.weight(1f).testTag("tools_tab_storage")
                    )
                    FilterChip(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        label = { Text("Duplikate (${duplicates.size})") },
                        modifier = Modifier.weight(1f).testTag("tools_tab_duplicates")
                    )
                }

                if (isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(color = accent, modifier = Modifier.size(32.dp))
                            Text("Analysiere Workspace (SHA-256)…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else if (activeTab == 0) {
                    val b = breakdown
                    if (b == null || b.totalFiles == 0) {
                        Text("Noch keine Dateien im Workspace vorhanden.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Column(
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Gesamtbelegung", style = MaterialTheme.typography.labelLarge, color = Color.White)
                                Text(
                                    text = "${formatFileSize(b.totalBytes)} · ${b.totalFiles} Dateien",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = accent,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            // Proportional multi-segment storage bar
                            val denom = b.totalBytes.coerceAtLeast(1L).toFloat()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(12.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF1A2236))
                            ) {
                                b.categories.forEach { cat ->
                                    val fraction = (cat.bytes / denom).coerceAtLeast(0.02f)
                                    Box(
                                        modifier = Modifier
                                            .weight(fraction)
                                            .fillMaxHeight()
                                            .background(Color(cat.colorHex))
                                    )
                                }
                            }

                            // Category rows
                            b.categories.forEach { cat ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(cat.colorHex))
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(cat.label, style = MaterialTheme.typography.bodySmall, color = Color.White, modifier = Modifier.weight(1f))
                                    Text(
                                        text = "${cat.count} · ${formatFileSize(cat.bytes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMonoFamily,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (b.largestFiles.isNotEmpty()) {
                                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                                Text("Größte Dateien:", style = MaterialTheme.typography.labelLarge, color = Color.White)
                                b.largestFiles.forEach { file ->
                                    Surface(
                                        shape = RoundedCornerShape(9.dp),
                                        color = Color(0xFF131A2B),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onDismiss()
                                                onOpenFile(file)
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = file.name,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = formatFileSize(file.length()),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = JetBrainsMonoFamily,
                                                color = accent
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Tab 2: SHA-256 Duplicate Finder
                    if (duplicates.isEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.CheckCircle, null, tint = Color(0xFF34D399), modifier = Modifier.size(34.dp))
                            Text("Keine Duplikate gefunden!", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
                            Text("Dein Workspace ist sauber — alle Dateien sind eindeutig.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        Column(
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF23141E),
                                border = BorderStroke(1.dp, Color(0xFFFB7185).copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "${allExtraDuplicates.size} identische Kopien (${formatFileSize(totalReclaimable)} einsparbar)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Button(
                                        onClick = { onMoveDuplicatesToTrash(allExtraDuplicates) },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE11D48)),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.fillMaxWidth().testTag("dup_trash_all_btn")
                                    ) {
                                        Icon(Icons.Filled.Delete, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Alle Duplikate in Papierkorb", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }

                            duplicates.forEach { group ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFF131A2B),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "${group.files.size}× · ${formatFileSize(group.sizeBytes)}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = accent,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "SHA ${group.hashShort}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = JetBrainsMonoFamily,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        group.files.forEachIndexed { idx, f ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = if (idx == 0) "Original" else "Kopie",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (idx == 0) Color(0xFF34D399) else Color(0xFFFB7185),
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = "${f.parentFile?.name ?: ""}/${f.name}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontFamily = JetBrainsMonoFamily,
                                                    color = Color.White.copy(alpha = 0.85f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Schließen") }
        }
    )
}
