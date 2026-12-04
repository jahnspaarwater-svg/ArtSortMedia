package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Splitscreen
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.AppSettings
import com.example.data.FsEntry
import com.example.data.MediaType
import com.example.ui.screens.FileManagerUiState
import com.example.ui.theme.JetBrainsMonoFamily
import java.io.File

/**
 * Total-Commander / CX-Pro style Dual-Pane Split-Screen File Explorer view:
 * - Two independent directories (Pane A & Pane B) with active focus border
 * - 1-tap Cross-Pane Copy ("→ Kopieren") & Move ("→ Verschieben") into the opposite pane
 * - Swap panes ("⇄") and Sync other pane ("=")
 * - Adaptive Side-by-Side (Row) or Stacked (Column) orientation with manual toggle
 */
@Composable
fun FileExplorerSplitPaneBody(
    state: FileManagerUiState,
    settings: AppSettings,
    onSetActivePane: (Int) -> Unit,
    onNavigateToDirInPane: (pane: Int, dir: File) -> Unit,
    onNavigateUpInPane: (pane: Int) -> Unit,
    onToggleSelectInPane: (pane: Int, path: String) -> Unit,
    onLongPressRangeInPane: (pane: Int, path: String) -> Unit,
    onOpenFile: (File) -> Unit,
    onOpenInMdEditor: (File) -> Unit,
    onUnzipFile: (File) -> Unit,
    onCopyAcrossPanes: () -> Unit,
    onMoveAcrossPanes: () -> Unit,
    onSwapPanes: () -> Unit,
    onSyncOtherPane: () -> Unit,
    onToggleSplitOrientation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    val activeSelectedCount = if (state.activePane == 0) state.selectedPaths.size else state.secondarySelectedPaths.size
    val targetDirName = if (state.activePane == 0) state.secondaryDir.name else state.currentDir.name

    Column(modifier = modifier.fillMaxSize()) {
        // Split-Screen Command Strip (Copy → Other, Move → Other, Swap, Sync, Orientation)
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF121828),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.32f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onCopyAcrossPanes,
                    enabled = activeSelectedCount > 0,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("fm_split_copy_btn")
                ) {
                    Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (activeSelectedCount > 0) "$activeSelectedCount → $targetDirName" else "→ Kopieren",
                        style = MaterialTheme.typography.labelSmall
                    )
                }

                OutlinedButton(
                    onClick = onMoveAcrossPanes,
                    enabled = activeSelectedCount > 0,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("fm_split_move_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.DriveFileMove, null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("→ Verschieben", style = MaterialTheme.typography.labelSmall)
                }

                OutlinedButton(
                    onClick = onSwapPanes,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("fm_split_swap_btn")
                ) {
                    Icon(Icons.Default.SwapHoriz, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Tauschen", style = MaterialTheme.typography.labelSmall)
                }

                OutlinedButton(
                    onClick = onSyncOtherPane,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("fm_split_sync_btn")
                ) {
                    Icon(Icons.Default.SyncAlt, null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Angleichen", style = MaterialTheme.typography.labelSmall)
                }

                IconButton(
                    onClick = onToggleSplitOrientation,
                    modifier = Modifier
                        .size(34.dp)
                        .testTag("fm_split_orientation_btn")
                ) {
                    Icon(
                        imageVector = if (settings.fmSplitVertical) Icons.Default.ViewColumn else Icons.Default.Splitscreen,
                        contentDescription = "Split-Ausrichtung wechseln",
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Responsive Dual-Pane Canvas (Side-by-Side on wide screens or when vertical=false; Stacked when vertical=true)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            // Respect user's explicit fmSplitVertical toggle (false = side-by-side, true = top/bottom)
            val stacked = settings.fmSplitVertical

            if (stacked) {
                Column(modifier = Modifier.fillMaxSize()) {
                    ExplorerSingleSplitPane(
                        paneIndex = 0,
                        badge = "A",
                        rootDir = state.rootDir,
                        dir = state.currentDir,
                        entries = state.entries,
                        selectedPaths = state.selectedPaths,
                        isActive = state.activePane == 0,
                        settings = settings,
                        onFocus = { onSetActivePane(0) },
                        onNavigateTo = { onNavigateToDirInPane(0, it) },
                        onNavigateUp = { onNavigateUpInPane(0) },
                        onToggleSelect = { onToggleSelectInPane(0, it) },
                        onLongPressRange = { onLongPressRangeInPane(0, it) },
                        onOpenFile = onOpenFile,
                        onOpenInMdEditor = onOpenInMdEditor,
                        onUnzipFile = onUnzipFile,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                    HorizontalDivider(
                        color = accent.copy(alpha = 0.35f),
                        thickness = 1.5.dp,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                    ExplorerSingleSplitPane(
                        paneIndex = 1,
                        badge = "B",
                        rootDir = state.rootDir,
                        dir = state.secondaryDir,
                        entries = state.secondaryEntries,
                        selectedPaths = state.secondarySelectedPaths,
                        isActive = state.activePane == 1,
                        settings = settings,
                        onFocus = { onSetActivePane(1) },
                        onNavigateTo = { onNavigateToDirInPane(1, it) },
                        onNavigateUp = { onNavigateUpInPane(1) },
                        onToggleSelect = { onToggleSelectInPane(1, it) },
                        onLongPressRange = { onLongPressRangeInPane(1, it) },
                        onOpenFile = onOpenFile,
                        onOpenInMdEditor = onOpenInMdEditor,
                        onUnzipFile = onUnzipFile,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                }
            } else {
                Row(modifier = Modifier.fillMaxSize()) {
                    ExplorerSingleSplitPane(
                        paneIndex = 0,
                        badge = "A",
                        rootDir = state.rootDir,
                        dir = state.currentDir,
                        entries = state.entries,
                        selectedPaths = state.selectedPaths,
                        isActive = state.activePane == 0,
                        settings = settings,
                        onFocus = { onSetActivePane(0) },
                        onNavigateTo = { onNavigateToDirInPane(0, it) },
                        onNavigateUp = { onNavigateUpInPane(0) },
                        onToggleSelect = { onToggleSelectInPane(0, it) },
                        onLongPressRange = { onLongPressRangeInPane(0, it) },
                        onOpenFile = onOpenFile,
                        onOpenInMdEditor = onOpenInMdEditor,
                        onUnzipFile = onUnzipFile,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    VerticalDivider(
                        color = accent.copy(alpha = 0.35f),
                        thickness = 1.5.dp,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    ExplorerSingleSplitPane(
                        paneIndex = 1,
                        badge = "B",
                        rootDir = state.rootDir,
                        dir = state.secondaryDir,
                        entries = state.secondaryEntries,
                        selectedPaths = state.secondarySelectedPaths,
                        isActive = state.activePane == 1,
                        settings = settings,
                        onFocus = { onSetActivePane(1) },
                        onNavigateTo = { onNavigateToDirInPane(1, it) },
                        onNavigateUp = { onNavigateUpInPane(1) },
                        onToggleSelect = { onToggleSelectInPane(1, it) },
                        onLongPressRange = { onLongPressRangeInPane(1, it) },
                        onOpenFile = onOpenFile,
                        onOpenInMdEditor = onOpenInMdEditor,
                        onUnzipFile = onUnzipFile,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExplorerSingleSplitPane(
    paneIndex: Int,
    badge: String,
    rootDir: File,
    dir: File,
    entries: List<FsEntry>,
    selectedPaths: Set<String>,
    isActive: Boolean,
    settings: AppSettings,
    onFocus: () -> Unit,
    onNavigateTo: (File) -> Unit,
    onNavigateUp: () -> Unit,
    onToggleSelect: (String) -> Unit,
    onLongPressRange: (String) -> Unit,
    onOpenFile: (File) -> Unit,
    onOpenInMdEditor: (File) -> Unit,
    onUnzipFile: (File) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    val haptic = LocalHapticFeedback.current
    val inSelectMode = selectedPaths.isNotEmpty()
    val atRoot = dir.absolutePath == rootDir.absolutePath

    val relLabel = remember(rootDir, dir) {
        if (dir.name == ".Trash") "Papierkorb"
        else runCatching {
            val rel = dir.relativeTo(rootDir).path
            if (rel.isBlank()) "Workspace" else rel
        }.getOrDefault(dir.name)
    }

    val quickDirs = remember(rootDir) {
        listOf(
            "Root" to rootDir,
            "Playlists" to File(rootDir, "Playlists"),
            "Bilder" to File(rootDir, "Bilder"),
            "Videos" to File(rootDir, "Videos"),
            "Audio" to File(rootDir, "Audio"),
            "Texte" to File(rootDir, "Texte")
        )
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0C101B),
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) accent else Color.White.copy(alpha = 0.08f)
        ),
        modifier = modifier
            .clickable { onFocus() }
            .testTag("fm_split_pane_$paneIndex")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Pane Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (isActive) accent.copy(alpha = 0.14f) else Color(0xFF101524))
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (isActive) accent else Color(0xFF1F293D)
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isActive) MaterialTheme.colorScheme.onPrimary else Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                if (!atRoot) {
                    IconButton(
                        onClick = {
                            onFocus()
                            onNavigateUp()
                        },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Ebene hoch",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = relLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (inSelectMode) {
                    Text(
                        text = "${selectedPaths.size}✓",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Compact Quick-Folder Row per Pane
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                quickDirs.forEach { (lbl, target) ->
                    val here = dir.absolutePath == target.absolutePath
                    Surface(
                        onClick = {
                            onFocus()
                            onNavigateTo(target)
                        },
                        shape = RoundedCornerShape(7.dp),
                        color = if (here) accent.copy(alpha = 0.22f) else Color(0xFF141B2D),
                        border = BorderStroke(1.dp, if (here) accent else Color.White.copy(alpha = 0.06f))
                    ) {
                        Text(
                            text = lbl,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = if (here) accent else Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Pane File List
            if (entries.isEmpty()) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.FolderOpen, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.height(4.dp))
                        Text("Leer", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 2.dp, bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(entries, key = { "${paneIndex}_${it.file.absolutePath}" }) { entry ->
                        val isSel = entry.file.absolutePath in selectedPaths
                        val tint = if (entry.isDir) accent else entry.mediaType?.let { mediaTypeColor(it) } ?: Color(0xFF94A3B8)
                        val ext = entry.file.extension.lowercase()
                        val isMd = !entry.isDir && ext in setOf("md", "txt", "json", "csv", "m3u")
                        val isZip = !entry.isDir && ext == "zip"

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSel) accent.copy(alpha = 0.22f) else Color(0xFF121828),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = if (isSel) 1.2.dp else 0.8.dp,
                                    color = if (isSel) accent else Color.White.copy(alpha = 0.05f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .combinedClickable(
                                    onClick = {
                                        onFocus()
                                        if (inSelectMode) onToggleSelect(entry.file.absolutePath)
                                        else if (entry.isDir) onNavigateTo(entry.file)
                                        else onOpenFile(entry.file)
                                    },
                                    onLongClick = {
                                        onFocus()
                                        if (settings.hapticFeedbackEnabled) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        }
                                        if (inSelectMode) onLongPressRange(entry.file.absolutePath)
                                        else onToggleSelect(entry.file.absolutePath)
                                    }
                                )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 7.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(tint.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    when {
                                        isSel -> Icon(Icons.Default.Check, null, tint = accent, modifier = Modifier.size(16.dp))
                                        entry.isDir -> Icon(Icons.Default.Folder, null, tint = accent, modifier = Modifier.size(17.dp))
                                        entry.mediaType == MediaType.IMAGE -> {
                                            AsyncImage(
                                                model = Uri.fromFile(entry.file),
                                                contentDescription = entry.file.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                        else -> Icon(
                                            imageVector = entry.mediaType?.let { mediaTypeIcon(it) } ?: Icons.Default.Description,
                                            contentDescription = null,
                                            tint = tint,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(7.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    val label = if (entry.isDir || settings.fmShowExtensions) entry.file.name
                                    else entry.file.name.substringBeforeLast('.')
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (entry.isDir) "${entry.childCount} Elem." else formatFileSize(entry.sizeBytes),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        fontFamily = JetBrainsMonoFamily,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isMd) {
                                    IconButton(
                                        onClick = { onOpenInMdEditor(entry.file) },
                                        modifier = Modifier.size(26.dp)
                                    ) {
                                        Icon(Icons.Default.EditNote, "MD-Tab", tint = Color(0xFFA78BFA), modifier = Modifier.size(15.dp))
                                    }
                                } else if (isZip) {
                                    IconButton(
                                        onClick = { onUnzipFile(entry.file) },
                                        modifier = Modifier.size(26.dp)
                                    ) {
                                        Icon(Icons.Default.Unarchive, "Entpacken", tint = Color(0xFFFBBF24), modifier = Modifier.size(15.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
