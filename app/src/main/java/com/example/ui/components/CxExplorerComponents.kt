package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.FileOperations
import com.example.data.ZipEntryInfo
import com.example.ui.screens.ExplorerTab
import com.example.ui.screens.PendingFileConflict
import com.example.ui.screens.PropertiesInspectorState
import com.example.ui.screens.ZipBrowserState
import com.example.ui.theme.JetBrainsMonoFamily
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Browser-style Explorer Tab Strip + Back/Forward History Arrows + CX Dashboard Home Button.
 */
@Composable
fun CxExplorerTabStrip(
    tabs: List<ExplorerTab>,
    activeTabIndex: Int,
    rootDir: File,
    showDashboard: Boolean,
    canGoBack: Boolean,
    canGoForward: Boolean,
    onHistoryBack: () -> Unit,
    onHistoryForward: () -> Unit,
    onToggleDashboard: (Boolean) -> Unit,
    onSelectTab: (Int) -> Unit,
    onCloseTab: (Int) -> Unit,
    onNewTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // History Back / Forward
        IconButton(
            onClick = onHistoryBack,
            enabled = canGoBack,
            modifier = Modifier
                .size(36.dp)
                .testTag("fm_history_back_btn")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Verlauf zurück",
                tint = if (canGoBack) Color.White else Color.White.copy(alpha = 0.25f),
                modifier = Modifier.size(18.dp)
            )
        }
        IconButton(
            onClick = onHistoryForward,
            enabled = canGoForward,
            modifier = Modifier
                .size(36.dp)
                .testTag("fm_history_forward_btn")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Verlauf vorwärts",
                tint = if (canGoForward) Color.White else Color.White.copy(alpha = 0.25f),
                modifier = Modifier.size(18.dp)
            )
        }

        // CX Home Dashboard Button
        Surface(
            onClick = { onToggleDashboard(!showDashboard) },
            shape = RoundedCornerShape(10.dp),
            color = if (showDashboard) accent.copy(alpha = 0.24f) else Color(0xFF141B2D),
            border = BorderStroke(1.dp, if (showDashboard) accent else Color.White.copy(alpha = 0.08f)),
            modifier = Modifier.testTag("fm_dashboard_toggle_btn")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Home,
                    contentDescription = "CX Startseite",
                    tint = if (showDashboard) accent else Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Start",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (showDashboard) accent else Color.White,
                    fontWeight = if (showDashboard) FontWeight.Bold else FontWeight.Medium
                )
            }
        }

        // Scrollable Explorer Tabs
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { idx, tab ->
                val isActive = idx == activeTabIndex
                val label = when {
                    tab.showDashboard -> "Start"
                    tab.dir.absolutePath == rootDir.absolutePath -> "Workspace"
                    tab.dir.name == ".Trash" -> "Papierkorb"
                    else -> tab.dir.name
                }
                Surface(
                    onClick = { onSelectTab(idx) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isActive) Color(0xFF1A233A) else Color(0xFF101522),
                    border = BorderStroke(
                        width = if (isActive) 1.2.dp else 1.dp,
                        color = if (isActive) accent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.07f)
                    ),
                    modifier = Modifier.testTag("fm_tab_$idx")
                ) {
                    Row(
                        modifier = Modifier.padding(
                            start = 9.dp,
                            end = if (tabs.size > 1) 4.dp else 9.dp,
                            top = 5.dp,
                            bottom = 5.dp
                        ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (tab.showDashboard) Icons.Default.Home else Icons.Default.Folder,
                            contentDescription = null,
                            tint = if (isActive) accent else Color.White.copy(alpha = 0.55f),
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isActive) Color.White else Color.White.copy(alpha = 0.7f),
                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(68.dp)
                        )
                        if (tabs.size > 1) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .clickable { onCloseTab(idx) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Tab schließen",
                                    tint = Color.White.copy(alpha = 0.65f),
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // + New Tab Button
        Surface(
            onClick = onNewTab,
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFF141B2D),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
            modifier = Modifier
                .size(34.dp)
                .testTag("fm_new_tab_btn")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Neuer Explorer-Tab",
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * CX File Explorer Start Dashboard: Storage Header, Category Tiles, Smart Filters (Recent/Large),
 * and Quick Workspace Folders + Bookmarks.
 */
@Composable
fun CxExplorerDashboard(
    summary: FileOperations.DashboardSummary,
    rootDir: File,
    bookmarkedPaths: List<String>,
    onOpenCategory: (String) -> Unit,
    onNavigateToDir: (File) -> Unit,
    onOpenStorageAndDuplicates: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 148.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Workspace Storage Hero Card
        Surface(
            onClick = onOpenStorageAndDuplicates,
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF111728),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("cx_dashboard_storage_card")
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(accent.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.SdStorage, null, tint = accent, modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SwipeDeck Workspace",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "${summary.totalFiles} Dateien · ${formatFileSize(summary.totalBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = accent
                        )
                    }
                    Text(
                        text = "Analyse →",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(10.dp))
                // Proportional Multi-Category Storage Bar
                val total = summary.totalBytes.coerceAtLeast(1L).toFloat()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                ) {
                    val segs = listOf(
                        summary.videoBytes to Color(0xFF38BDF8),
                        summary.audioBytes to Color(0xFF34D399),
                        summary.imageBytes to Color(0xFFA78BFA),
                        summary.textBytes to Color(0xFFFBBF24),
                        summary.archiveBytes to Color(0xFFFB7185)
                    ).filter { it.first > 0L }
                    segs.forEach { (bytes, color) ->
                        Box(
                            modifier = Modifier
                                .weight((bytes / total).coerceAtLeast(0.03f))
                                .fillMaxSize()
                                .background(color)
                        )
                    }
                }
            }
        }

        // Category Section
        Text(
            text = "KATEGORIEN",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )

        val tiles = listOf(
            DashboardTileSpec("Bilder", "${summary.imageCount} · ${formatFileSize(summary.imageBytes)}", Icons.Default.Image, Color(0xFFA78BFA), "IMAGE"),
            DashboardTileSpec("Videos", "${summary.videoCount} · ${formatFileSize(summary.videoBytes)}", Icons.Default.VideoFile, Color(0xFF38BDF8), "VIDEO"),
            DashboardTileSpec("Audio", "${summary.audioCount} · ${formatFileSize(summary.audioBytes)}", Icons.Default.AudioFile, Color(0xFF34D399), "AUDIO"),
            DashboardTileSpec("Texte & MD", "${summary.textCount} · ${formatFileSize(summary.textBytes)}", Icons.Default.Description, Color(0xFFFBBF24), "TEXT"),
            DashboardTileSpec("Archive (ZIP)", "${summary.archiveCount} · ${formatFileSize(summary.archiveBytes)}", Icons.Default.FolderZip, Color(0xFFFB7185), "ARCHIVE"),
            DashboardTileSpec("Playlists", "${summary.playlistCount} .m3u Dateien", Icons.AutoMirrored.Filled.QueueMusic, Color(0xFF2DD4BF), "M3U")
        )

        tiles.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { spec ->
                    Surface(
                        onClick = { onOpenCategory(spec.categoryKey) },
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF111624),
                        border = BorderStroke(1.dp, spec.color.copy(alpha = 0.30f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cx_cat_${spec.categoryKey}")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(spec.color.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(spec.icon, null, tint = spec.color, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = spec.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = spec.subtitle,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontFamily = JetBrainsMonoFamily,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Smart Views (Recent & Large Files)
        Text(
            text = "SCHNELLFILTER",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                onClick = { onOpenCategory("RECENT") },
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF131D2E),
                border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.4f)),
                modifier = Modifier
                    .weight(1f)
                    .testTag("cx_cat_RECENT")
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.History, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("Neueste (7 Tage)", style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.Bold)
                        Text("${summary.recentCount} Dateien", style = MaterialTheme.typography.labelSmall, color = Color(0xFF38BDF8))
                    }
                }
            }
            Surface(
                onClick = { onOpenCategory("LARGE") },
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF231722),
                border = BorderStroke(1.dp, Color(0xFFFB7185).copy(alpha = 0.4f)),
                modifier = Modifier
                    .weight(1f)
                    .testTag("cx_cat_LARGE")
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.SdStorage, null, tint = Color(0xFFFB7185), modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("Große (> 5 MB)", style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.Bold)
                        Text("${summary.largeCount} Dateien", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFB7185))
                    }
                }
            }
        }

        // Direct Workspace Folders + Bookmarks
        Text(
            text = "ORDNER & LESEZEICHEN",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )

        val folders = remember(rootDir, bookmarkedPaths) {
            val base = mutableListOf(
                "Workspace (Alle)" to rootDir,
                "Playlists" to File(rootDir, "Playlists"),
                "Videos" to File(rootDir, "Videos"),
                "Audio" to File(rootDir, "Audio"),
                "Bilder" to File(rootDir, "Bilder"),
                "Texte" to File(rootDir, "Texte"),
                "Papierkorb" to File(rootDir, ".Trash")
            )
            val seen = base.map { it.second.absolutePath }.toSet()
            bookmarkedPaths.forEach { p ->
                val f = File(p)
                if (f.exists() && f.isDirectory && f.absolutePath !in seen) {
                    base += "★ ${f.name}" to f
                }
            }
            base
        }

        folders.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { (label, dir) ->
                    Surface(
                        onClick = { onNavigateToDir(dir) },
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF111624),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Folder, null, tint = accent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

private data class DashboardTileSpec(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val color: Color,
    val categoryKey: String
)

/**
 * CX-Style Transfer Conflict Dialog: Overwrite / Rename / Skip + "Apply to all remaining".
 */
@Composable
fun CxConflictDialog(
    conflict: PendingFileConflict,
    onResolve: (FileOperations.FileConflictPolicy, Boolean) -> Unit,
    onCancel: () -> Unit
) {
    val pair = conflict.conflicts.getOrNull(conflict.currentIndex) ?: return
    val (src, existing) = pair
    val remaining = conflict.conflicts.size - conflict.currentIndex
    var applyAll by remember(conflict.currentIndex) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onCancel,
        icon = { Icon(Icons.Default.Warning, null, tint = Color(0xFFFBBF24)) },
        title = {
            Text(
                text = "Datei existiert bereits (${conflict.currentIndex + 1}/${conflict.conflicts.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "„${src.name}“ ist im Zielordner „${conflict.destDir.name}“ schon vorhanden.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ConflictFileCompareCard(label = "Quelle (Neu)", file = src, tint = Color(0xFF38BDF8))
                ConflictFileCompareCard(label = "Vorhandene Datei", file = existing, tint = Color(0xFFFBBF24))

                if (remaining > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { applyAll = !applyAll },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = applyAll, onCheckedChange = { applyAll = it })
                        Text(
                            text = "Für alle $remaining weiteren Konflikte anwenden",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { onResolve(FileOperations.FileConflictPolicy.RENAME, applyAll) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cx_conflict_rename_btn")
                    ) {
                        Text("Umbenennen (als Kopie behalten)")
                    }
                    OutlinedButton(
                        onClick = { onResolve(FileOperations.FileConflictPolicy.OVERWRITE, applyAll) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cx_conflict_overwrite_btn")
                    ) {
                        Text("Überschreiben", color = Color(0xFFFB7185))
                    }
                    OutlinedButton(
                        onClick = { onResolve(FileOperations.FileConflictPolicy.SKIP, applyAll) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cx_conflict_skip_btn")
                    ) {
                        Text("Überspringen")
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onCancel) { Text("Abbrechen") }
        }
    )
}

@Composable
private fun ConflictFileCompareCard(label: String, file: File, tint: Color) {
    val dateStr = remember(file.lastModified()) {
        runCatching { SimpleDateFormat("dd.MM.yy HH:mm", Locale.GERMAN).format(Date(file.lastModified())) }.getOrDefault("")
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF141B2D),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = tint, fontWeight = FontWeight.Bold)
            Text(
                text = if (file.isDirectory) "Ordner · $dateStr" else "${formatFileSize(file.length())} · $dateStr",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = JetBrainsMonoFamily,
                color = Color.White
            )
        }
    }
}

/**
 * Interactive ZIP Archive Browser: Browse inside `.zip` like a folder & extract selected files only.
 */
@Composable
fun CxZipBrowserDialog(
    state: ZipBrowserState,
    onNavigatePrefix: (String) -> Unit,
    onToggleSelect: (String) -> Unit,
    onSelectAllVisible: (Set<String>) -> Unit,
    onExtractSelected: () -> Unit,
    onExtractAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary

    // Build virtual folder listing for currentPrefix
    val visibleItems = remember(state.entries, state.currentPrefix) {
        val prefix = state.currentPrefix
        val folderNames = linkedSetOf<String>()
        val directFiles = mutableListOf<ZipEntryInfo>()

        state.entries.forEach { entry ->
            if (!entry.entryName.startsWith(prefix)) return@forEach
            val rel = entry.entryName.removePrefix(prefix)
            if (rel.isEmpty()) return@forEach
            val slashIdx = rel.indexOf('/')
            if (slashIdx >= 0) {
                val childFolder = rel.substring(0, slashIdx + 1)
                folderNames += (prefix + childFolder)
            } else if (!entry.isDirectory) {
                directFiles += entry
            }
        }
        val folderEntries = folderNames.sorted().map { fullPrefix ->
            ZipEntryInfo(
                entryName = fullPrefix,
                isDirectory = true,
                sizeBytes = 0L,
                compressedBytes = 0L,
                lastModified = 0L
            )
        }
        folderEntries + directFiles.sortedBy { it.entryName.lowercase() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF0E1320),
            border = BorderStroke(1.dp, Color(0xFFFBBF24).copy(alpha = 0.4f)),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 620.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                // Header
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.FolderZip, null, tint = Color(0xFFFBBF24), modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.zipFile.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (state.currentPrefix.isEmpty()) "${state.entries.size} Einträge im Archiv" else "/${state.currentPrefix}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFBBF24),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (state.currentPrefix.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                val trimmed = state.currentPrefix.trimEnd('/')
                                val parent = if (trimmed.contains('/')) trimmed.substringBeforeLast('/') + "/" else ""
                                onNavigatePrefix(parent)
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Ebene hoch", tint = Color.White)
                        }
                    }
                    IconButton(
                        onClick = { onSelectAllVisible(visibleItems.map { it.entryName }.toSet()) },
                        modifier = Modifier.testTag("zip_browser_select_all_btn")
                    ) {
                        Icon(Icons.Default.SelectAll, "Alle markieren", tint = accent)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, "Schließen", tint = Color.White)
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 8.dp))

                when {
                    state.isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = accent)
                        }
                    }
                    state.error != null -> {
                        Text(
                            text = state.error,
                            color = Color(0xFFFB7185),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                    visibleItems.isEmpty() -> {
                        Text(
                            text = "Archiv-Ordner ist leer",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .heightIn(min = 180.dp, max = 380.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            items(visibleItems, key = { it.entryName }) { item ->
                                val selected = item.entryName in state.selectedEntries
                                val displayName = item.entryName.removePrefix(state.currentPrefix).trimEnd('/')
                                Surface(
                                    onClick = {
                                        if (item.isDirectory) onNavigatePrefix(item.entryName)
                                        else onToggleSelect(item.entryName)
                                    },
                                    shape = RoundedCornerShape(11.dp),
                                    color = if (selected) accent.copy(alpha = 0.2f) else Color(0xFF151C2E),
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) accent else Color.White.copy(alpha = 0.06f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (selected) accent else Color.White.copy(alpha = 0.07f))
                                                .clickable { onToggleSelect(item.entryName) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (selected) {
                                                Icon(Icons.Default.Check, null, tint = Color(0xFF090C14), modifier = Modifier.size(16.dp))
                                            } else {
                                                Icon(
                                                    imageVector = if (item.isDirectory) Icons.Default.Folder else Icons.Default.Description,
                                                    contentDescription = null,
                                                    tint = if (item.isDirectory) Color(0xFFFBBF24) else Color.White.copy(alpha = 0.7f),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = displayName,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color.White,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (!item.isDirectory) {
                                                val info = buildString {
                                                    append(formatFileSize(item.sizeBytes))
                                                    if (item.compressedBytes > 0L && item.sizeBytes > 0L) {
                                                        append(" (ZIP: ${formatFileSize(item.compressedBytes)})")
                                                    }
                                                }
                                                Text(
                                                    text = info,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    fontFamily = JetBrainsMonoFamily,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            } else {
                                                Text(
                                                    text = "Ordner antippen zum Öffnen",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    color = Color(0xFFFBBF24).copy(alpha = 0.8f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onExtractAll,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("zip_browser_extract_all_btn")
                    ) {
                        Icon(Icons.Default.Unarchive, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Alles entpacken", style = MaterialTheme.typography.labelMedium)
                    }
                    Button(
                        onClick = onExtractSelected,
                        enabled = state.selectedEntries.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("zip_browser_extract_selected_btn")
                    ) {
                        Text(
                            text = "Auswahl (${state.selectedEntries.size})",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }
}

/**
 * CX Properties & Media Inspector with MD5/SHA-256 Checksum Calculation & Verification.
 */
@Composable
fun CxPropertiesInspectorDialog(
    state: PropertiesInspectorState,
    onComputeChecksums: () -> Unit,
    onCopyText: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val clipboard = LocalClipboardManager.current
    var compareHash by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Info, null, tint = accent) },
        title = {
            Text(
                text = state.info?.title ?: "Eigenschaften",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            if (state.isLoading || state.info == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = accent)
                }
            } else {
                val info = state.info
                val dateStr = remember(info.lastModified) {
                    if (info.lastModified > 0L) {
                        runCatching { SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.GERMAN).format(Date(info.lastModified)) }.getOrDefault("–")
                    } else "–"
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InspectorRow("Typ", info.mimeHint)
                    InspectorRow("Größe", "${formatFileSize(info.totalBytes)} (${info.totalBytes} Bytes)")
                    InspectorRow("Inhalt", "${info.totalFiles} Dateien, ${info.totalFolders} Ordner")
                    InspectorRow("Geändert", dateStr)
                    if (info.mediaResolution.isNotBlank()) {
                        InspectorRow("Auflösung", info.mediaResolution)
                    }
                    if (info.mediaDurationMs > 0L) {
                        val secs = info.mediaDurationMs / 1000L
                        InspectorRow("Dauer", String.format(Locale.US, "%02d:%02d", secs / 60L, secs % 60L))
                    }
                    if (info.mediaBitrateKbps > 0) {
                        InspectorRow("Bitrate", "${info.mediaBitrateKbps} kbps")
                    }

                    // Path card with 1-tap copy
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF141B2D),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Pfad", style = MaterialTheme.typography.labelSmall, color = accent)
                                Text(
                                    text = info.relativePath,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = Color.White
                                )
                            }
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(info.absolutePath))
                                    onCopyText("Pfad", info.absolutePath)
                                }
                            ) {
                                Icon(Icons.Default.ContentCopy, "Pfad kopieren", tint = accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    // Checksums (MD5 & SHA-256) for single files
                    if (info.canHash) {
                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                        if (info.sha256.isEmpty()) {
                            OutlinedButton(
                                onClick = onComputeChecksums,
                                enabled = !state.isComputingHash,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("inspector_compute_hash_btn")
                            ) {
                                if (state.isComputingHash) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Berechne MD5 & SHA-256…")
                                } else {
                                    Icon(Icons.Default.Fingerprint, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Prüfsummen berechnen (MD5 / SHA-256)")
                                }
                            }
                        } else {
                            HashDisplayRow(
                                label = "MD5",
                                value = info.md5,
                                onCopy = {
                                    clipboard.setText(AnnotatedString(info.md5))
                                    onCopyText("MD5", info.md5)
                                }
                            )
                            HashDisplayRow(
                                label = "SHA-256",
                                value = info.sha256,
                                onCopy = {
                                    clipboard.setText(AnnotatedString(info.sha256))
                                    onCopyText("SHA-256", info.sha256)
                                }
                            )
                            OutlinedTextField(
                                value = compareHash,
                                onValueChange = { compareHash = it.trim() },
                                label = { Text("Prüfsumme zum Vergleichen einfügen") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (compareHash.isNotEmpty()) {
                                val matches = compareHash.equals(info.md5, ignoreCase = true) ||
                                    compareHash.equals(info.sha256, ignoreCase = true)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (matches) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                        contentDescription = null,
                                        tint = if (matches) Color(0xFF34D399) else Color(0xFFFB7185),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (matches) "Prüfsumme stimmt exakt überein!" else "Prüfsumme weicht ab",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (matches) Color(0xFF34D399) else Color(0xFFFB7185),
                                        fontWeight = FontWeight.Bold
                                    )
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

@Composable
private fun InspectorRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontFamily = JetBrainsMonoFamily,
            color = Color.White,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun HashDisplayRow(label: String, value: String, onCopy: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF141B2D),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    fontFamily = JetBrainsMonoFamily,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onCopy) {
                Icon(Icons.Default.ContentCopy, "$label kopieren", tint = accent, modifier = Modifier.size(16.dp))
            }
        }
    }
}
