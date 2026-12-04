package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.AppSettings
import com.example.data.FsEntry
import com.example.data.MediaType
import com.example.ui.components.formatFileSize
import com.example.ui.components.mediaTypeColor
import com.example.ui.components.mediaTypeIcon
import com.example.ui.theme.JetBrainsMonoFamily
import java.io.File

data class ClipboardState(
    val files: List<File> = emptyList(),
    val isCut: Boolean = false
)

data class FileManagerUiState(
    val rootDir: File,
    val currentDir: File,
    val entries: List<FsEntry> = emptyList(),
    val selectedPaths: Set<String> = emptySet(),
    val clipboard: ClipboardState = ClipboardState(),
    val searchQuery: String = ""
)

/**
 * Full CX-style File Manager (Audio Level 2 & Switcher "FILES").
 * Real disk operations inside app workspace + Playlist folders + zero-permission SAF/PhotoPicker imports.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileManagerPanel(
    state: FileManagerUiState,
    settings: AppSettings,
    onNavigateToDir: (File) -> Unit,
    onNavigateUp: () -> Unit,
    onOpenFile: (File) -> Unit,
    onLoadCurrentFolderIntoPlayer: () -> Unit,
    onSearchChange: (String) -> Unit,
    onToggleGridView: () -> Unit,
    onUpdateSort: (mode: Int, descending: Boolean, showHidden: Boolean) -> Unit,
    onToggleSelect: (String) -> Unit,
    onSelectAll: () -> Unit,
    onSelectRange: () -> Unit,
    onClearSelection: () -> Unit,
    onCopySelected: () -> Unit,
    onCutSelected: () -> Unit,
    onPasteHere: () -> Unit,
    onClearClipboard: () -> Unit,
    onDeleteSelected: () -> Unit,
    onRenameSelected: (File, String) -> Unit,
    onCreateFolder: (String) -> Unit,
    onCreateNote: () -> Unit,
    onShareFile: (File) -> Unit,
    onImportPhotoVideo: () -> Unit,
    onImportDocuments: () -> Unit,
    onImportFolderTree: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val accent = MaterialTheme.colorScheme.primary
    val inSelectMode = state.selectedPaths.isNotEmpty()

    var showSearch by remember { mutableStateOf(state.searchQuery.isNotBlank()) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showRenameDialogFor by remember { mutableStateOf<File?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val selectedFiles = remember(state.entries, state.selectedPaths) {
        state.entries.filter { it.file.absolutePath in state.selectedPaths }.map { it.file }
    }

    val relativePath = remember(state.rootDir, state.currentDir) {
        runCatching {
            val rel = state.currentDir.relativeTo(state.rootDir).path
            if (rel.isBlank()) "Workspace" else "Workspace/$rel"
        }.getOrDefault(state.currentDir.name)
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = Color(0xFF090C14)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        when {
                            inSelectMode -> onClearSelection()
                            state.currentDir.absolutePath != state.rootDir.absolutePath -> onNavigateUp()
                            else -> onBack()
                        }
                    },
                    modifier = Modifier.testTag("fm_back_btn")
                ) {
                    Icon(
                        imageVector = if (inSelectMode) Icons.Default.Close else Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Zurück",
                        tint = Color.White
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (inSelectMode) "${state.selectedPaths.size} markiert" else "Dateimanager",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = relativePath,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = {
                        showSearch = !showSearch
                        if (!showSearch) onSearchChange("")
                    },
                    modifier = Modifier.testTag("fm_search_toggle")
                ) {
                    Icon(Icons.Default.Search, "Suchen", tint = if (showSearch) accent else Color.White)
                }

                IconButton(
                    onClick = onToggleGridView,
                    modifier = Modifier.testTag("fm_grid_toggle")
                ) {
                    Icon(
                        imageVector = if (settings.fmGridView) Icons.Default.ViewList else Icons.Default.GridView,
                        contentDescription = "Ansicht umschalten",
                        tint = Color.White
                    )
                }

                Box {
                    IconButton(
                        onClick = { showSortMenu = true },
                        modifier = Modifier.testTag("fm_sort_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Sort, "Sortieren", tint = Color.White)
                    }
                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false }
                    ) {
                        listOf(0 to "Name", 1 to "Datum", 2 to "Größe", 3 to "Typ").forEach { (mode, label) ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (settings.fmSortMode == mode) "✓ $label" else label,
                                        fontWeight = if (settings.fmSortMode == mode) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    onUpdateSort(mode, settings.fmSortDescending, settings.fmShowHidden)
                                    showSortMenu = false
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(if (settings.fmSortDescending) "Reihenfolge: Absteigend" else "Reihenfolge: Aufsteigend") },
                            onClick = {
                                onUpdateSort(settings.fmSortMode, !settings.fmSortDescending, settings.fmShowHidden)
                                showSortMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (settings.fmShowHidden) "Versteckte: AN" else "Versteckte: AUS") },
                            onClick = {
                                onUpdateSort(settings.fmSortMode, settings.fmSortDescending, !settings.fmShowHidden)
                                showSortMenu = false
                            }
                        )
                    }
                }
            }

            // Optional search box
            if (showSearch) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Dateien & Ordner filtern…") },
                    singleLine = true,
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Default.Close, "Leeren")
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .testTag("fm_search_input")
                )
            }

            // Quick workspace folder chips (includes real Playlists folder!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val quickDirs = remember(state.rootDir) {
                    listOf(
                        "Workspace" to state.rootDir,
                        "Playlists" to File(state.rootDir, "Playlists"),
                        "Bilder" to File(state.rootDir, "Bilder"),
                        "Videos" to File(state.rootDir, "Videos"),
                        "Audio" to File(state.rootDir, "Audio"),
                        "Texte" to File(state.rootDir, "Texte")
                    )
                }
                quickDirs.forEach { (label, dir) ->
                    val isHere = state.currentDir.absolutePath == dir.absolutePath
                    FilterChip(
                        selected = isHere,
                        onClick = { onNavigateToDir(dir) },
                        label = { Text(label) }
                    )
                }
            }

            // Action & Import strip (Ordner laden, + Ordner, + Notiz, SAF imports)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onLoadCurrentFolderIntoPlayer,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("fm_load_folder_btn")
                ) {
                    Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Ordner laden", style = MaterialTheme.typography.labelMedium)
                }

                OutlinedButton(
                    onClick = { showNewFolderDialog = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("fm_new_folder_btn")
                ) {
                    Icon(Icons.Default.CreateNewFolder, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Ordner", style = MaterialTheme.typography.labelMedium)
                }

                OutlinedButton(
                    onClick = onCreateNote,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("fm_new_note_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.NoteAdd, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Notiz", style = MaterialTheme.typography.labelMedium)
                }

                OutlinedButton(
                    onClick = onImportPhotoVideo,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("fm_import_media_btn")
                ) {
                    Icon(Icons.Default.Image, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Fotos/Videos", style = MaterialTheme.typography.labelMedium)
                }

                OutlinedButton(
                    onClick = onImportDocuments,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("fm_import_docs_btn")
                ) {
                    Icon(Icons.Default.UploadFile, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Dateien", style = MaterialTheme.typography.labelMedium)
                }

                OutlinedButton(
                    onClick = onImportFolderTree,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("fm_import_tree_btn")
                ) {
                    Icon(Icons.Default.FolderOpen, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Geräte-Ordner", style = MaterialTheme.typography.labelMedium)
                }
            }

            // Clipboard Paste Banner
            if (state.clipboard.files.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = accent.copy(alpha = 0.16f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${state.clipboard.files.size} ${if (state.clipboard.isCut) "ausgeschnitten" else "kopiert"}",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onClearClipboard) {
                            Text("Abbrechen")
                        }
                        Button(
                            onClick = onPasteHere,
                            modifier = Modifier.testTag("fm_paste_btn")
                        ) {
                            Icon(Icons.Default.ContentPaste, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Hier einfügen")
                        }
                    }
                }
            }

            // Selection Action Bar (Copy / Cut / Rename / Share / Delete)
            if (inSelectMode) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF141B2D),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onSelectAll, modifier = Modifier.testTag("fm_select_all_btn")) {
                            Icon(Icons.Default.SelectAll, "Alle markieren", tint = accent)
                        }
                        if (state.selectedPaths.size >= 2) {
                            IconButton(onClick = onSelectRange, modifier = Modifier.testTag("fm_select_range_btn")) {
                                Icon(Icons.Default.UnfoldMore, "Bereich wählen", tint = accent)
                            }
                        }
                        IconButton(onClick = onCopySelected, modifier = Modifier.testTag("fm_copy_btn")) {
                            Icon(Icons.Default.ContentCopy, "Kopieren", tint = Color.White)
                        }
                        IconButton(onClick = onCutSelected, modifier = Modifier.testTag("fm_cut_btn")) {
                            Icon(Icons.Default.ContentCut, "Ausschneiden", tint = Color.White)
                        }
                        if (selectedFiles.size == 1) {
                            IconButton(
                                onClick = { showRenameDialogFor = selectedFiles.first() },
                                modifier = Modifier.testTag("fm_rename_btn")
                            ) {
                                Icon(Icons.Default.DriveFileRenameOutline, "Umbenennen", tint = Color.White)
                            }
                            if (!selectedFiles.first().isDirectory) {
                                IconButton(
                                    onClick = { onShareFile(selectedFiles.first()) },
                                    modifier = Modifier.testTag("fm_share_btn")
                                ) {
                                    Icon(Icons.Default.Share, "Teilen", tint = Color.White)
                                }
                            }
                        }
                        IconButton(
                            onClick = {
                                if (settings.fmConfirmDelete) showDeleteConfirm = true
                                else onDeleteSelected()
                            },
                            modifier = Modifier.testTag("fm_delete_btn")
                        ) {
                            Icon(Icons.Default.Delete, "Löschen", tint = Color(0xFFFB7185))
                        }
                    }
                }
            }

            // Directory contents (Grid or List)
            if (state.entries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Ordner ist leer",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Text(
                            text = "Erstelle einen Ordner, importiere Dateien oder speichere Playlists.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else if (settings.fmGridView) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 112.dp),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 12.dp, end = 78.dp, top = 8.dp, bottom = 148.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.entries, key = { it.file.absolutePath }) { entry ->
                        val isSelected = entry.file.absolutePath in state.selectedPaths
                        FsGridTile(
                            entry = entry,
                            isSelected = isSelected,
                            onClick = {
                                if (inSelectMode) onToggleSelect(entry.file.absolutePath)
                                else if (entry.isDir) onNavigateToDir(entry.file)
                                else onOpenFile(entry.file)
                            },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onToggleSelect(entry.file.absolutePath)
                            }
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 12.dp, end = 78.dp, top = 6.dp, bottom = 148.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(state.entries, key = { it.file.absolutePath }) { entry ->
                        val isSelected = entry.file.absolutePath in state.selectedPaths
                        FsListRow(
                            entry = entry,
                            isSelected = isSelected,
                            onClick = {
                                if (inSelectMode) onToggleSelect(entry.file.absolutePath)
                                else if (entry.isDir) onNavigateToDir(entry.file)
                                else onOpenFile(entry.file)
                            },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onToggleSelect(entry.file.absolutePath)
                            }
                        )
                    }
                }
            }
        }
    }

    // Dialog: New Folder
    if (showNewFolderDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("Neuer Ordner") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Ordnername") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onCreateFolder(name)
                            showNewFolderDialog = false
                        }
                    }
                ) { Text("Erstellen") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("Abbrechen") }
            }
        )
    }

    // Dialog: Rename
    showRenameDialogFor?.let { file ->
        var nextName by remember(file) { mutableStateOf(file.name) }
        AlertDialog(
            onDismissRequest = { showRenameDialogFor = null },
            title = { Text("Umbenennen") },
            text = {
                OutlinedTextField(
                    value = nextName,
                    onValueChange = { nextName = it },
                    label = { Text("Neuer Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (nextName.isNotBlank()) {
                            onRenameSelected(file, nextName)
                            showRenameDialogFor = null
                        }
                    }
                ) { Text("Speichern") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialogFor = null }) { Text("Abbrechen") }
            }
        )
    }

    // Dialog: Confirm Delete
    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Wirklich löschen?") },
            text = { Text("${state.selectedPaths.size} ausgewählte Elemente werden dauerhaft entfernt.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteSelected()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE11D48))
                ) { Text("Löschen") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Abbrechen") }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FsListRow(
    entry: FsEntry,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val tint = if (entry.isDir) accent else entry.mediaType?.let { mediaTypeColor(it) } ?: Color(0xFF94A3B8)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) accent.copy(alpha = 0.22f) else Color(0xFF111624),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) accent else Color.White.copy(alpha = 0.06f),
                shape = RoundedCornerShape(14.dp)
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isSelected -> Icon(Icons.Default.Check, null, tint = accent)
                    entry.isDir -> Icon(Icons.Default.Folder, null, tint = accent, modifier = Modifier.size(24.dp))
                    entry.mediaType == MediaType.IMAGE -> {
                        AsyncImage(
                            model = Uri.fromFile(entry.file),
                            contentDescription = entry.file.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    else -> {
                        Icon(
                            imageVector = entry.mediaType?.let { mediaTypeIcon(it) } ?: Icons.Default.Description,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.file.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (entry.isDir) "${entry.childCount} Einträge" else formatFileSize(entry.sizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FsGridTile(
    entry: FsEntry,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val tint = if (entry.isDir) accent else entry.mediaType?.let { mediaTypeColor(it) } ?: Color(0xFF94A3B8)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) accent.copy(alpha = 0.24f) else Color(0xFF111624),
        modifier = Modifier
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) accent else Color.White.copy(alpha = 0.06f),
                shape = RoundedCornerShape(14.dp)
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isSelected -> Icon(Icons.Default.Check, null, tint = accent, modifier = Modifier.size(30.dp))
                    entry.isDir -> Icon(Icons.Default.Folder, null, tint = accent, modifier = Modifier.size(34.dp))
                    entry.mediaType == MediaType.IMAGE -> {
                        AsyncImage(
                            model = Uri.fromFile(entry.file),
                            contentDescription = entry.file.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    else -> {
                        Icon(
                            imageVector = entry.mediaType?.let { mediaTypeIcon(it) } ?: Icons.Default.Description,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = entry.file.name,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (entry.isDir) "${entry.childCount} Elem." else formatFileSize(entry.sizeBytes),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
