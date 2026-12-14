package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material.icons.filled.ViewInAr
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.AppSettings
import com.example.data.DetectedStorageVolume
import com.example.data.DeviceLibraryEngine
import com.example.data.FileOperations
import com.example.data.FsEntry
import com.example.data.LinkedDeviceFolder
import com.example.data.MediaFileEntity
import com.example.data.MediaType
import com.example.ui.components.BatchRenameDialog
import com.example.ui.components.CreateFileInDirDialog
import com.example.ui.components.CxConflictDialog
import com.example.ui.components.CxExplorerDashboard
import com.example.ui.components.CxExplorerTabStrip
import com.example.ui.components.CxPropertiesInspectorDialog
import com.example.ui.components.CxZipBrowserDialog
import com.example.ui.components.ExplorerQuickSettingsDialog
import com.example.ui.components.FileExplorerSplitPaneBody
import com.example.ui.components.GalleryControlsBar
import com.example.ui.components.GalleryFolderGridBody
import com.example.ui.components.GalleryLibraryGridBody
import com.example.data.CompressionSourceItem
import com.example.data.ExifAndPdfToolsEngine
import com.example.data.ImageCompressOptions
import com.example.data.MediaCompressionAndPdfEngine
import com.example.data.PdfExportOptions
import com.example.data.ZipCompressionLevel
import com.example.ui.components.ExifAndGpsDialog
import com.example.ui.components.FileCompressZipDialog
import com.example.ui.components.ImageCompressDialog
import com.example.ui.components.ImagesToPdfDialog
import com.example.ui.components.PdfToolkitDialog
import com.example.ui.components.PlaylistToCopiesDialog
import com.example.ui.components.PlaylistToCopiesOptions
import com.example.ui.components.ZipCreateDialog
import com.example.ui.components.formatFileSize
import com.example.ui.components.mediaTypeColor
import com.example.ui.components.mediaTypeIcon
import com.example.ui.theme.JetBrainsMonoFamily
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ClipboardState(
    val files: List<File> = emptyList(),
    val isCut: Boolean = false
)

data class ExplorerTab(
    val id: String = java.util.UUID.randomUUID().toString(),
    val dir: File,
    val backStack: List<File> = emptyList(),
    val forwardStack: List<File> = emptyList(),
    val showDashboard: Boolean = false
)

data class PendingFileConflict(
    val sources: List<File>,
    val destDir: File,
    val isMove: Boolean,
    val clearClipboardAfter: Boolean,
    val conflicts: List<Pair<File, File>>,
    val currentIndex: Int = 0,
    val decisions: Map<String, com.example.data.FileOperations.FileConflictPolicy> = emptyMap()
)

data class ZipBrowserState(
    val zipFile: File,
    val entries: List<com.example.data.ZipEntryInfo> = emptyList(),
    val currentPrefix: String = "",
    val selectedEntries: Set<String> = emptySet(),
    val isLoading: Boolean = true,
    val error: String? = null
)

data class PropertiesInspectorState(
    val info: com.example.data.FilePropertiesInfo? = null,
    val isLoading: Boolean = true,
    val isComputingHash: Boolean = false
)

data class FileManagerUiState(
    val rootDir: File,
    val currentDir: File,
    val entries: List<FsEntry> = emptyList(),
    val selectedPaths: Set<String> = emptySet(),
    val lastAnchorPathA: String? = null,
    val prevAnchorPathA: String? = null,
    val secondaryDir: File = rootDir,
    val secondaryEntries: List<FsEntry> = emptyList(),
    val secondarySelectedPaths: Set<String> = emptySet(),
    val lastAnchorPathB: String? = null,
    val prevAnchorPathB: String? = null,
    val activePane: Int = 0, // 0 = Pane A, 1 = Pane B
    val tabs: List<ExplorerTab> = listOf(ExplorerTab(dir = currentDir)),
    val activeTabIndex: Int = 0,
    val showDashboard: Boolean = false,
    val dashboardSummary: com.example.data.FileOperations.DashboardSummary = com.example.data.FileOperations.DashboardSummary(),
    val clipboard: ClipboardState = ClipboardState(),
    val pendingConflict: PendingFileConflict? = null,
    val searchQuery: String = "",
    val typeFilter: String = "ALL",
    val deepSearch: Boolean = false,
    val minSizeBytes: Long = 0L,
    val maxAgeDays: Int = 0,
    val dragSelectActive: Boolean = false,
    val zipBrowser: ZipBrowserState? = null,
    val propertiesInspector: PropertiesInspectorState? = null,
    // Gallery Library & Safe Device Storage State
    val libraryViewActive: Boolean = true,
    val libraryAlbumKey: String? = null,
    val librarySelectedIds: Set<Long> = emptySet(),
    val storageVolumes: List<DetectedStorageVolume> = emptyList(),
    val linkedDeviceFolders: List<LinkedDeviceFolder> = emptyList()
)

/**
 * Full CX-style File Manager (Audio Level 2 & Switcher "FILES").
 * Includes dedicated Explorer Settings, Create Any File in current folder, Bookmarks,
 * Trash (.Trash) with Restore/Empty, Batch Rename, M3U→Copies conversion, and Auto-Source Repair.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileManagerPanel(
    state: FileManagerUiState,
    libraryFiles: List<MediaFileEntity>,
    settings: AppSettings,
    onSetLibraryView: (Boolean) -> Unit,
    onSelectLibraryAlbum: (String?) -> Unit,
    onOpenLibraryMediaFile: (MediaFileEntity) -> Unit,
    onToggleLibrarySelectId: (Long) -> Unit,
    onLongPressLibrarySelectId: (Long) -> Unit,
    onClearLibrarySelection: () -> Unit,
    onResyncDeviceFolders: () -> Unit,
    onNavigateToDir: (File) -> Unit,
    onNavigateUp: () -> Unit,
    onOpenFile: (File) -> Unit,
    onLoadCurrentFolderIntoPlayer: () -> Unit,
    onCreateWebCanvasFromCurrentFolder: () -> Unit = {},
    onOpen3DLibrary: () -> Unit = {},
    onOpenUniversalConverter: (List<CompressionSourceItem>) -> Unit = {},
    onSearchChange: (String) -> Unit,
    onTypeFilterChange: (String) -> Unit,
    onToggleGridView: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onUpdateSort: (mode: Int, descending: Boolean, showHidden: Boolean) -> Unit,
    onToggleBookmarkCurrentDir: () -> Unit,
    onToggleSelect: (String) -> Unit,
    onSelectAll: () -> Unit,
    onSelectRange: () -> Unit,
    onInvertSelection: () -> Unit,
    onSelectSameType: () -> Unit,
    onToggleDragSelect: () -> Unit,
    onLongPressRangeInPane: (pane: Int, path: String) -> Unit,
    onSetPathSelectedInPane: (pane: Int, path: String, selected: Boolean) -> Unit,
    onClearSelection: () -> Unit,
    onHistoryBack: () -> Unit,
    onHistoryForward: () -> Unit,
    onNewTab: () -> Unit,
    onSelectTab: (Int) -> Unit,
    onCloseTab: (Int) -> Unit,
    onToggleDashboard: (Boolean) -> Unit,
    onOpenDashboardCategory: (String) -> Unit,
    onToggleDeepSearch: () -> Unit,
    onSetMinSizeBytes: (Long) -> Unit,
    onSetMaxAgeDays: (Int) -> Unit,
    onResetSearchFilters: () -> Unit,
    onResolveConflict: (FileOperations.FileConflictPolicy, Boolean) -> Unit,
    onCancelConflict: () -> Unit,
    onOpenZipBrowser: (File) -> Unit,
    onZipBrowserNavigate: (String) -> Unit,
    onZipBrowserToggleSelect: (String) -> Unit,
    onZipBrowserSelectAllVisible: (Set<String>) -> Unit,
    onZipBrowserExtractSelected: () -> Unit,
    onZipBrowserExtractAll: () -> Unit,
    onCloseZipBrowser: () -> Unit,
    onOpenPropertiesInspector: () -> Unit,
    onComputeInspectorChecksums: () -> Unit,
    onClosePropertiesInspector: () -> Unit,
    onCopyStatus: (String) -> Unit,
    onCopySelected: () -> Unit,
    onCutSelected: () -> Unit,
    onPasteHere: () -> Unit,
    onClearClipboard: () -> Unit,
    onDeleteSelected: () -> Unit,
    onRestoreSelectedFromTrash: () -> Unit,
    onEmptyTrash: () -> Unit,
    onRenameSelected: (File, String) -> Unit,
    onBatchRenameSelected: (prefix: String, findText: String, replaceText: String, addNumbering: Boolean) -> Unit,
    onCreateFolder: (String) -> Unit,
    onCreateNewFile: (name: String, extension: String, content: String, openAfter: Boolean) -> Unit,
    onConvertM3uToCopies: (File, PlaylistToCopiesOptions) -> Unit,
    onRepairM3uFile: (File) -> Unit,
    onRunGlobalAutoRepair: () -> Unit,
    onZipSelected: (archiveName: String) -> Unit,
    onUnzipFile: (File) -> Unit,
    onOpenStorageAndDuplicates: () -> Unit,
    onOpenInMdEditor: (File) -> Unit,
    onSetActivePane: (Int) -> Unit,
    onNavigateToDirInPane: (pane: Int, dir: File) -> Unit,
    onNavigateUpInPane: (pane: Int) -> Unit,
    onToggleSelectInPane: (pane: Int, path: String) -> Unit,
    onCopyAcrossPanes: () -> Unit,
    onMoveAcrossPanes: () -> Unit,
    onSwapPanes: () -> Unit,
    onSyncOtherPane: () -> Unit,
    onShareFile: (File) -> Unit,
    onImportPhotoVideo: () -> Unit,
    onImportDocuments: () -> Unit,
    onImportFolderTree: () -> Unit,
    isRecordingVoiceMemo: Boolean = false,
    onCaptureQuickPhoto: () -> Unit = {},
    onCaptureQuickVideo: () -> Unit = {},
    onToggleVoiceMemo: () -> Unit = {},
    onOpenPermissionsCenter: () -> Unit = {},
    onCompressImages: (List<CompressionSourceItem>, ImageCompressOptions) -> Unit = { _, _ -> },
    onCompressSourcesToZip: (List<CompressionSourceItem>, String, ZipCompressionLevel) -> Unit = { _, _, _ -> },
    onCreatePdfFromImages: (List<CompressionSourceItem>, PdfExportOptions) -> Unit = { _, _ -> },
    onStripExifAndGps: (List<CompressionSourceItem>, Boolean) -> Unit = { _, _ -> },
    onMergePdfs: (List<CompressionSourceItem>, String, Boolean) -> Unit = { _, _, _ -> },
    onExtractPdfPages: (CompressionSourceItem, List<Int>, String, Boolean) -> Unit = { _, _, _, _ -> },
    onExportPdfPagesAsImages: (CompressionSourceItem, List<Int>, Boolean) -> Unit = { _, _, _ -> },
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val accent = MaterialTheme.colorScheme.primary
    val activeDir = if (settings.fmSplitScreen && state.activePane == 1) state.secondaryDir else state.currentDir
    val activeEntries = if (settings.fmSplitScreen && state.activePane == 1) state.secondaryEntries else state.entries
    val activeSelectedPaths = if (settings.fmSplitScreen && state.activePane == 1) state.secondarySelectedPaths else state.selectedPaths
    val inLibraryMode = state.libraryViewActive && !settings.fmSplitScreen && !state.showDashboard
    val inSelectMode = if (inLibraryMode) state.librarySelectedIds.isNotEmpty() else activeSelectedPaths.isNotEmpty()
    val trashDir = remember(state.rootDir) { File(state.rootDir, ".Trash") }
    val isInTrash = activeDir.absolutePath == trashDir.absolutePath
    val activeTab = state.tabs.getOrNull(state.activeTabIndex)
    val inCurrentDirSelectedCount = remember(activeEntries, activeSelectedPaths) {
        val visible = activeEntries.map { it.file.absolutePath }.toSet()
        activeSelectedPaths.count { it in visible }
    }
    val crossFolderCount = (activeSelectedPaths.size - inCurrentDirSelectedCount).coerceAtLeast(0)

    var showSearch by remember { mutableStateOf(state.searchQuery.isNotBlank() || state.deepSearch) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showExplorerSettings by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showCreateFileDialog by remember { mutableStateOf(false) }
    var showZipCreateDialog by remember { mutableStateOf(false) }
    var showRenameDialogFor by remember { mutableStateOf<File?>(null) }
    var showBatchRenameDialog by remember { mutableStateOf(false) }
    var showSmartAutoDialog by remember { mutableStateOf(false) }
    var showPipelineDialog by remember { mutableStateOf(false) }
    val explorerContext = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(state.entries, settings.perfSmartImageCacheMb) {
        val prefetchList = state.entries.filter { !it.isDir }.take(14).map { it.file }
        if (prefetchList.isNotEmpty()) {
            com.example.media.PersistentThumbnailDiskCache.prefetchThumbnails(
                context = explorerContext,
                files = prefetchList,
                targetPx = 256,
                maxDiskBudgetMb = settings.perfSmartImageCacheMb
            )
        }
    }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showEmptyTrashConfirm by remember { mutableStateOf(false) }
    var m3uToConvert by remember { mutableStateOf<File?>(null) }
    var imageCompressTargets by remember { mutableStateOf<List<CompressionSourceItem>?>(null) }
    var zipCompressTargets by remember { mutableStateOf<List<CompressionSourceItem>?>(null) }
    var pdfInitialTargets by remember { mutableStateOf<List<CompressionSourceItem>?>(null) }
    var exifTargets by remember { mutableStateOf<List<CompressionSourceItem>?>(null) }
    var pdfToolkitInitialTargets by remember { mutableStateOf<List<CompressionSourceItem>?>(null) }

    val selectedFiles = remember(activeSelectedPaths) {
        activeSelectedPaths.map { File(it) }.filter { it.exists() }
    }
    val selectedLibraryItems = remember(libraryFiles, state.librarySelectedIds) {
        if (state.librarySelectedIds.isEmpty()) emptyList()
        else libraryFiles.filter { it.id in state.librarySelectedIds }
    }
    val availableLibraryImageSources = remember(libraryFiles) {
        libraryFiles.filter { it.mediaType == MediaType.IMAGE }.map { MediaCompressionAndPdfEngine.fromMediaEntity(it) }
    }

    val bookmarkedPaths = remember(settings.fmBookmarksCsv) {
        settings.fmBookmarksCsv.split("|").map { it.trim() }.filter { it.isNotBlank() }
    }
    val isCurrentBookmarked = activeDir.absolutePath in bookmarkedPaths

    val relativePath = remember(state.rootDir, activeDir, isInTrash) {
        if (isInTrash) "Papierkorb (.Trash)"
        else runCatching {
            val rel = activeDir.relativeTo(state.rootDir).path
            if (rel.isBlank()) "Workspace" else "Workspace/$rel"
        }.getOrDefault(activeDir.name)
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
                    .background(Color(0xFF0B1120).copy(alpha = 0.96f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = {
                        when {
                            inLibraryMode && state.librarySelectedIds.isNotEmpty() -> onClearLibrarySelection()
                            inLibraryMode && state.libraryAlbumKey != null -> onSelectLibraryAlbum(null)
                            inSelectMode -> onClearSelection()
                            !inLibraryMode && activeDir.absolutePath != state.rootDir.absolutePath -> onNavigateUp()
                            else -> onBack()
                        }
                    },
                    shape = CircleShape,
                    color = Color(0xFF131C30),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                    modifier = Modifier.size(38.dp).testTag("fm_back_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (inSelectMode) Icons.Default.Close else Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Zurück",
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            inLibraryMode && state.librarySelectedIds.isNotEmpty() -> "${state.librarySelectedIds.size} markiert"
                            inSelectMode && crossFolderCount > 0 -> "${activeSelectedPaths.size} markiert (+$crossFolderCount woanders)"
                            inSelectMode -> "${activeSelectedPaths.size} markiert"
                            settings.fmSplitScreen -> "Split-Explorer (${if (state.activePane == 0) "A" else "B"})"
                            state.showDashboard -> "CX Startseite"
                            inLibraryMode -> "Galerie-Bibliothek"
                            else -> "Dateimanager"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            state.showDashboard && !settings.fmSplitScreen -> "Workspace Übersicht & Kategorien"
                            inLibraryMode -> {
                                val albumLabel = state.libraryAlbumKey?.removePrefix("Gerät/") ?: "Alle Geräte- & Workspace-Medien"
                                "$albumLabel · ${settings.fmGridColumns}× Grid"
                            }
                            else -> relativePath
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!isInTrash && activeDir.absolutePath != state.rootDir.absolutePath) {
                    IconButton(
                        onClick = onToggleBookmarkCurrentDir,
                        modifier = Modifier.testTag("fm_bookmark_btn")
                    ) {
                        Icon(
                            imageVector = if (isCurrentBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = "Lesezeichen",
                            tint = if (isCurrentBookmarked) accent else Color.White.copy(alpha = 0.75f)
                        )
                    }
                }

                IconButton(
                    onClick = { showSmartAutoDialog = true },
                    modifier = Modifier.testTag("fm_smart_automation_btn")
                ) {
                    Icon(Icons.Default.AutoFixHigh, "Smart-Automatik (Duplikate, Autopilot, Umbenennen)", tint = Color(0xFF34D399))
                }

                IconButton(
                    onClick = { showPipelineDialog = true },
                    modifier = Modifier.testTag("fm_pipeline_builder_btn")
                ) {
                    Icon(Icons.Default.Bolt, "Pipelines & Bild-Look Presets", tint = Color(0xFFFBBF24))
                }

                IconButton(
                    onClick = {
                        showSearch = !showSearch
                        if (!showSearch) onResetSearchFilters()
                    },
                    modifier = Modifier.testTag("fm_search_toggle")
                ) {
                    Icon(Icons.Default.Search, "Suchen", tint = if (showSearch || state.deepSearch) accent else Color.White)
                }

                IconButton(
                    onClick = { onUpdateSettings { it.copy(fmSplitScreen = !it.fmSplitScreen) } },
                    modifier = Modifier.testTag("fm_split_toggle_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.ViewColumn,
                        contentDescription = "Split-Screen umschalten",
                        tint = if (settings.fmSplitScreen) accent else Color.White
                    )
                }

                if (!settings.fmSplitScreen) {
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

                IconButton(
                    onClick = { showExplorerSettings = true },
                    modifier = Modifier.testTag("fm_quick_settings_btn")
                ) {
                    Icon(Icons.Default.Tune, "Explorer-Einstellungen", tint = accent)
                }
            }

            // Browser-Style Explorer Tabs + Back/Forward History + CX Dashboard Home Button
            if (!settings.fmSplitScreen) {
                CxExplorerTabStrip(
                    tabs = state.tabs,
                    activeTabIndex = state.activeTabIndex,
                    rootDir = state.rootDir,
                    showDashboard = state.showDashboard,
                    canGoBack = activeTab?.backStack?.isNotEmpty() == true,
                    canGoForward = activeTab?.forwardStack?.isNotEmpty() == true,
                    onHistoryBack = onHistoryBack,
                    onHistoryForward = onHistoryForward,
                    onToggleDashboard = onToggleDashboard,
                    onSelectTab = onSelectTab,
                    onCloseTab = onCloseTab,
                    onNewTab = onNewTab
                )
            }

            // Optional Search & Deep Search Filter Panel
            if (showSearch && !state.showDashboard) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = onSearchChange,
                        placeholder = {
                            Text(if (state.deepSearch) "Tiefensuche in allen Unterordnern…" else "Im Ordner filtern…")
                        },
                        singleLine = true,
                        trailingIcon = {
                            if (state.searchQuery.isNotEmpty() || state.deepSearch || state.minSizeBytes > 0L || state.maxAgeDays > 0) {
                                IconButton(onClick = onResetSearchFilters) {
                                    Icon(Icons.Default.Close, "Filter zurücksetzen")
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("fm_search_input")
                    )
                    // Deep Search + Size & Recency Filters
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = state.deepSearch,
                            onClick = onToggleDeepSearch,
                            label = { Text("Unterordner", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("fm_deep_search_chip")
                        )
                        listOf(
                            0L to "Alle Größen",
                            1L * 1024L * 1024L to "> 1 MB",
                            10L * 1024L * 1024L to "> 10 MB",
                            50L * 1024L * 1024L to "> 50 MB"
                        ).forEach { (bytes, lbl) ->
                            FilterChip(
                                selected = state.minSizeBytes == bytes && (bytes > 0L || state.minSizeBytes == 0L),
                                onClick = { onSetMinSizeBytes(bytes) },
                                label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                        listOf(
                            0 to "Jedes Datum",
                            1 to "Heute",
                            7 to "7 Tage",
                            30 to "30 Tage"
                        ).forEach { (days, lbl) ->
                            FilterChip(
                                selected = state.maxAgeDays == days,
                                onClick = { onSetMaxAgeDays(days) },
                                label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }

            // Active Deep Search / Smart Category Status Strip
            if (!state.showDashboard && !settings.fmSplitScreen && (state.deepSearch || state.typeFilter in setOf("ARCHIVE", "RECENT", "LARGE"))) {
                val catLabel = when (state.typeFilter) {
                    "IMAGE" -> "Bilder"
                    "VIDEO" -> "Videos"
                    "AUDIO" -> "Audio"
                    "TEXT" -> "Texte & MD"
                    "ARCHIVE" -> "Archive (ZIP)"
                    "M3U" -> "Playlists (.m3u)"
                    "RECENT" -> "Neueste (7 Tage)"
                    "LARGE" -> "Große Dateien (> 5 MB)"
                    else -> "Tiefensuche"
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 3.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.FilterList, null, tint = accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "$catLabel · ${state.entries.size} Treffer",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onResetSearchFilters,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text("Beenden", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            // Gallery Mode & Variable Grid Size Bar (Bibliothek vs Ordner + 1..6 Spalten + 1:1/4:5/16:9)
            if (!settings.fmSplitScreen && !state.showDashboard) {
                GalleryControlsBar(
                    libraryViewActive = state.libraryViewActive,
                    isGridView = settings.fmGridView,
                    columns = settings.fmGridColumns.coerceIn(1, 6),
                    aspectMode = settings.fmGridAspectMode,
                    onSetLibraryView = onSetLibraryView,
                    onSetColumns = { cols -> onUpdateSettings { it.copy(fmGridColumns = cols.coerceIn(1, 6)) } },
                    onCycleAspect = {
                        onUpdateSettings { it.copy(fmGridAspectMode = (it.fmGridAspectMode + 1) % 4) }
                    }
                )
            }

            if (!state.showDashboard || settings.fmSplitScreen) {
            // Quick workspace folder chips + Trash + User Bookmarks (hidden in Library mode which shows visual Album strip)
            if (!inLibraryMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val quickDirs = remember(state.rootDir, bookmarkedPaths) {
                    val base = mutableListOf(
                        "Workspace" to state.rootDir,
                        "Playlists" to File(state.rootDir, "Playlists"),
                        "Bilder" to File(state.rootDir, "Bilder"),
                        "Videos" to File(state.rootDir, "Videos"),
                        "Audio" to File(state.rootDir, "Audio"),
                        "Texte" to File(state.rootDir, "Texte"),
                        "Papierkorb" to File(state.rootDir, ".Trash")
                    )
                    val basePaths = base.map { it.second.absolutePath }.toSet()
                    bookmarkedPaths.forEach { p ->
                        val f = File(p)
                        if (f.exists() && f.isDirectory && f.absolutePath !in basePaths) {
                            base.add("★ ${f.name}" to f)
                        }
                    }
                    base
                }
                quickDirs.forEach { (label, dir) ->
                    val isHere = state.currentDir.absolutePath == dir.absolutePath
                    FilterChip(
                        selected = isHere,
                        onClick = { onNavigateToDir(dir) },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
            }

            // Type Filter Chips (Alle / Audio / Video / Bilder / Texte / .m3u)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "ALL" to "Alle",
                    "3D" to "3D & GIF",
                    "M3U" to ".m3u Playlists",
                    "AUDIO" to "Audio",
                    "VIDEO" to "Videos",
                    "IMAGE" to "Bilder",
                    "TEXT" to "Texte"
                ).forEach { (key, lbl) ->
                    FilterChip(
                        selected = state.typeFilter == key,
                        onClick = { onTypeFilterChange(key) },
                        label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            // Trash Action Banner when inside .Trash
            if (isInTrash) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF23131C),
                    border = BorderStroke(1.dp, Color(0xFFFB7185).copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Papierkorb (${state.entries.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        if (state.entries.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    if (!inSelectMode) onSelectAll()
                                    onRestoreSelectedFromTrash()
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Default.RestoreFromTrash, null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (inSelectMode) "Wiederherstellen" else "Alle retten", style = MaterialTheme.typography.labelSmall)
                            }
                            Button(
                                onClick = { showEmptyTrashConfirm = true },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE11D48)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Default.DeleteSweep, null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Leeren", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            } else if (!inLibraryMode) {
                // Action & Import strip (Ordner laden, + Datei, + Ordner, Quellen prüfen, SAF imports)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    var showNewMenu by remember { mutableStateOf(false) }
                    var showToolsMenu by remember { mutableStateOf(false) }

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
                        onClick = {
                            val preselected = selectedFiles
                                .filter { it.isFile }
                                .map { MediaCompressionAndPdfEngine.fromLocalFile(it) }
                            onOpenUniversalConverter(preselected)
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.72f)),
                        modifier = Modifier.testTag("fm_open_converter_btn")
                    ) {
                        Icon(Icons.Default.SwapHoriz, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Konvertieren", style = MaterialTheme.typography.labelMedium, color = Color(0xFF38BDF8))
                    }

                    OutlinedButton(
                        onClick = onOpen3DLibrary,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        border = BorderStroke(1.dp, Color(0xFF2DD4BF).copy(alpha = 0.65f)),
                        modifier = Modifier.testTag("fm_open_3d_library_btn")
                    ) {
                        Icon(Icons.Default.ViewInAr, null, tint = Color(0xFF2DD4BF), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("3D-Bibliothek", style = MaterialTheme.typography.labelMedium, color = Color(0xFF2DD4BF))
                    }

                    Box {
                        OutlinedButton(
                            onClick = { showNewMenu = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("fm_new_menu_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.NoteAdd, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("+ Neu", style = MaterialTheme.typography.labelMedium)
                        }
                        DropdownMenu(
                            expanded = showNewMenu,
                            onDismissRequest = { showNewMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Neue Datei") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.NoteAdd, null) },
                                onClick = { showNewMenu = false; showCreateFileDialog = true },
                                modifier = Modifier.testTag("fm_new_file_btn")
                            )
                            DropdownMenuItem(
                                text = { Text("Neuer Ordner") },
                                leadingIcon = { Icon(Icons.Default.CreateNewFolder, null) },
                                onClick = { showNewMenu = false; showNewFolderDialog = true },
                                modifier = Modifier.testTag("fm_new_folder_btn")
                            )
                            DropdownMenuItem(
                                text = { Text("Ordner als Web-Canvas") },
                                leadingIcon = { Icon(Icons.Default.Public, null, tint = accent) },
                                onClick = { showNewMenu = false; onCreateWebCanvasFromCurrentFolder() },
                                modifier = Modifier.testTag("fm_web_canvas_folder_btn")
                            )
                        }
                    }

                    Box {
                        OutlinedButton(
                            onClick = { showToolsMenu = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("fm_import_tools_menu_btn")
                        ) {
                            Icon(Icons.Default.Tune, null, tint = accent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Import & Tools", style = MaterialTheme.typography.labelMedium)
                        }
                        DropdownMenu(
                            expanded = showToolsMenu,
                            onDismissRequest = { showToolsMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Fotos & Videos importieren") },
                                leadingIcon = { Icon(Icons.Default.Image, null) },
                                onClick = { showToolsMenu = false; onImportPhotoVideo() },
                                modifier = Modifier.testTag("fm_import_media_btn")
                            )
                            DropdownMenuItem(
                                text = { Text("Dokumente importieren") },
                                leadingIcon = { Icon(Icons.Default.UploadFile, null) },
                                onClick = { showToolsMenu = false; onImportDocuments() },
                                modifier = Modifier.testTag("fm_import_docs_btn")
                            )
                            DropdownMenuItem(
                                text = { Text("Geräte-Ordner einbinden") },
                                leadingIcon = { Icon(Icons.Default.FolderOpen, null) },
                                onClick = { showToolsMenu = false; onImportFolderTree() },
                                modifier = Modifier.testTag("fm_import_tree_btn")
                            )
                            DropdownMenuItem(
                                text = { Text("PDF aus Bildern erstellen") },
                                leadingIcon = { Icon(Icons.Default.PictureAsPdf, null, tint = Color(0xFFFB7185)) },
                                onClick = { showToolsMenu = false; pdfInitialTargets = emptyList() },
                                modifier = Modifier.testTag("fm_pdf_creator_btn")
                            )
                            DropdownMenuItem(
                                text = { Text("PDF-Tools (Merge / Split / Seiten)") },
                                leadingIcon = { Icon(Icons.Default.CallMerge, null, tint = Color(0xFFA78BFA)) },
                                onClick = { showToolsMenu = false; pdfToolkitInitialTargets = emptyList() },
                                modifier = Modifier.testTag("fm_pdf_toolkit_btn")
                            )
                            DropdownMenuItem(
                                text = { Text("Speicher & Duplikate") },
                                leadingIcon = { Icon(Icons.Default.Storage, null, tint = Color(0xFF38BDF8)) },
                                onClick = { showToolsMenu = false; onOpenStorageAndDuplicates() },
                                modifier = Modifier.testTag("fm_storage_tools_btn")
                            )
                            DropdownMenuItem(
                                text = { Text("Quellen prüfen & reparieren") },
                                leadingIcon = { Icon(Icons.Default.AutoFixHigh, null, tint = accent) },
                                onClick = { showToolsMenu = false; onRunGlobalAutoRepair() },
                                modifier = Modifier.testTag("fm_auto_repair_btn")
                            )
                        }
                    }
                }
            }
            }

            // Clipboard Paste Banner
            if (state.clipboard.files.isNotEmpty() && !isInTrash) {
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

            // Library Multi-Select Action Bar (Compress Images, Create PDF, Create ZIP + Two-Finger Menu)
            if (inLibraryMode && state.librarySelectedIds.isNotEmpty()) {
                val selectedLibSources = remember(selectedLibraryItems) {
                    selectedLibraryItems.map { MediaCompressionAndPdfEngine.fromMediaEntity(it) }
                }
                val selectedLibImages = remember(selectedLibSources) {
                    selectedLibSources.filter { it.isImage }
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF141B2D),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.40f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${state.librarySelectedIds.size} Dateien markiert",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "2-Finger-Touch für Umbenennen & #Hashtags",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = accent
                                )
                            }
                            TextButton(onClick = onClearLibrarySelection) {
                                Text("Fertig")
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (selectedLibImages.isNotEmpty()) {
                                CxSelPill(
                                    label = "Bilder kompr. (${selectedLibImages.size})",
                                    icon = Icons.Default.Compress,
                                    active = true,
                                    accent = Color(0xFF34D399),
                                    onClick = { imageCompressTargets = selectedLibImages },
                                    testTag = "lib_compress_images_btn"
                                )
                                CxSelPill(
                                    label = "PDF erstellen (${selectedLibImages.size})",
                                    icon = Icons.Default.PictureAsPdf,
                                    active = true,
                                    accent = Color(0xFFFB7185),
                                    onClick = { pdfInitialTargets = selectedLibImages },
                                    testTag = "lib_create_pdf_btn"
                                )
                                CxSelPill(
                                    label = "EXIF / GPS",
                                    icon = Icons.Default.LocationOff,
                                    active = false,
                                    accent = Color(0xFFF59E0B),
                                    onClick = { exifTargets = selectedLibImages },
                                    testTag = "lib_exif_gps_btn"
                                )
                            }
                            CxSelPill(
                                label = "Umwandeln",
                                icon = Icons.Default.SwapHoriz,
                                active = true,
                                accent = Color(0xFF38BDF8),
                                onClick = { onOpenUniversalConverter(selectedLibSources) },
                                testTag = "lib_convert_files_btn"
                            )
                            CxSelPill(
                                label = "Als ZIP kompr.",
                                icon = Icons.Default.FolderZip,
                                active = false,
                                accent = Color(0xFFFBBF24),
                                onClick = { zipCompressTargets = selectedLibSources },
                                testTag = "lib_compress_zip_btn"
                            )
                        }
                    }
                }
            }

            // CX Selection Power Bar (Folder Mode: Cumulative Range + Drag-Select + Invert + Same-Type + Actions + Properties)
            if (!inLibraryMode && activeSelectedPaths.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF141B2D),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        // Row 1: CX Cumulative Selection Power Helpers
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CxSelPill(
                                label = "Bereich füllen",
                                icon = Icons.Default.UnfoldMore,
                                active = activeSelectedPaths.size >= 2,
                                accent = accent,
                                onClick = onSelectRange,
                                testTag = "fm_select_range_btn"
                            )
                            if (!settings.fmSplitScreen && !settings.fmGridView) {
                                CxSelPill(
                                    label = if (state.dragSelectActive) "Wischen: AN" else "Wisch-Mark.",
                                    icon = Icons.Default.TouchApp,
                                    active = state.dragSelectActive,
                                    accent = Color(0xFF34D399),
                                    onClick = onToggleDragSelect,
                                    testTag = "fm_drag_select_btn"
                                )
                            }
                            CxSelPill(
                                label = "Umkehren",
                                icon = Icons.Default.Flip,
                                active = false,
                                accent = Color(0xFF38BDF8),
                                onClick = onInvertSelection,
                                testTag = "fm_invert_select_btn"
                            )
                            CxSelPill(
                                label = "Gleicher Typ",
                                icon = Icons.Default.FilterList,
                                active = false,
                                accent = Color(0xFFA78BFA),
                                onClick = onSelectSameType,
                                testTag = "fm_same_type_btn"
                            )
                            CxSelPill(
                                label = "Alle",
                                icon = Icons.Default.SelectAll,
                                active = false,
                                accent = accent,
                                onClick = onSelectAll,
                                testTag = "fm_select_all_btn"
                            )
                        }

                        // Subtle CX hint for instant non-resetting multi-block selection
                        Text(
                            text = if (state.dragSelectActive) {
                                "Wisch-Modus aktiv: Finger über die Dateiliste ziehen zum schnellen Markieren"
                            } else {
                                "Tipp: Zweite Datei langdrücken = Bereich ab letztem Anker füllen (vorherige bleiben erhalten)"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = if (state.dragSelectActive) Color(0xFF34D399) else Color.White.copy(alpha = 0.62f)
                        )

                        // Row 2: File Actions (Copy / Cut / ZIP / Rename / Share / Properties / Delete)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isInTrash) {
                                IconButton(onClick = onRestoreSelectedFromTrash, modifier = Modifier.testTag("fm_restore_btn")) {
                                    Icon(Icons.Default.RestoreFromTrash, "Wiederherstellen", tint = Color(0xFF34D399))
                                }
                            } else {
                                IconButton(onClick = onCopySelected, modifier = Modifier.testTag("fm_copy_btn")) {
                                    Icon(Icons.Default.ContentCopy, "Kopieren", tint = Color.White)
                                }
                                IconButton(onClick = onCutSelected, modifier = Modifier.testTag("fm_cut_btn")) {
                                    Icon(Icons.Default.ContentCut, "Ausschneiden", tint = Color.White)
                                }
                                IconButton(
                                    onClick = {
                                        val sources = selectedFiles
                                            .filter { it.isFile }
                                            .map { MediaCompressionAndPdfEngine.fromLocalFile(it) }
                                        onOpenUniversalConverter(sources)
                                    },
                                    modifier = Modifier.testTag("fm_convert_selected_btn")
                                ) {
                                    Icon(Icons.Default.SwapHoriz, "Umwandeln (Datei → Datei)", tint = Color(0xFF38BDF8))
                                }
                                IconButton(
                                    onClick = {
                                        zipCompressTargets = selectedFiles.map { MediaCompressionAndPdfEngine.fromLocalFile(it) }
                                    },
                                    modifier = Modifier.testTag("fm_zip_btn")
                                ) {
                                    Icon(Icons.Default.FolderZip, "Als ZIP komprimieren", tint = Color(0xFFFBBF24))
                                }
                                val selectedFolderImages = selectedFiles
                                    .filter { MediaCompressionAndPdfEngine.isImageFile(it) }
                                    .map { MediaCompressionAndPdfEngine.fromLocalFile(it) }
                                if (selectedFolderImages.isNotEmpty()) {
                                    IconButton(
                                        onClick = { imageCompressTargets = selectedFolderImages },
                                        modifier = Modifier.testTag("fm_compress_images_btn")
                                    ) {
                                        Icon(Icons.Default.Compress, "Bilder komprimieren", tint = Color(0xFF34D399))
                                    }
                                    IconButton(
                                        onClick = { pdfInitialTargets = selectedFolderImages },
                                        modifier = Modifier.testTag("fm_create_pdf_btn")
                                    ) {
                                        Icon(Icons.Default.PictureAsPdf, "PDF aus Bildern", tint = Color(0xFFFB7185))
                                    }
                                    IconButton(
                                        onClick = { exifTargets = selectedFolderImages },
                                        modifier = Modifier.testTag("fm_exif_gps_btn")
                                    ) {
                                        Icon(Icons.Default.LocationOff, "EXIF & GPS bereinigen", tint = Color(0xFFF59E0B))
                                    }
                                }
                                val selectedFolderPdfs = selectedFiles
                                    .filter { it.isFile && it.extension.equals("pdf", ignoreCase = true) }
                                    .map { MediaCompressionAndPdfEngine.fromLocalFile(it) }
                                if (selectedFolderPdfs.isNotEmpty()) {
                                    IconButton(
                                        onClick = { pdfToolkitInitialTargets = selectedFolderPdfs },
                                        modifier = Modifier.testTag("fm_pdf_tools_sel_btn")
                                    ) {
                                        Icon(Icons.Default.CallMerge, "PDF-Werkzeuge (Zusammenführen / Aufteilen / Bilder)", tint = Color(0xFFA78BFA))
                                    }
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
                                } else if (selectedFiles.size >= 2) {
                                    IconButton(
                                        onClick = { showBatchRenameDialog = true },
                                        modifier = Modifier.testTag("fm_batch_rename_btn")
                                    ) {
                                        Icon(Icons.Default.DriveFileRenameOutline, "Stapel-Umbenennen", tint = accent)
                                    }
                                }
                            }
                            IconButton(
                                onClick = onOpenPropertiesInspector,
                                modifier = Modifier.testTag("fm_properties_btn")
                            ) {
                                Icon(Icons.Default.Info, "Eigenschaften & Prüfsumme", tint = Color(0xFF38BDF8))
                            }
                            IconButton(
                                onClick = {
                                    if (settings.fmConfirmDelete || isInTrash) showDeleteConfirm = true
                                    else onDeleteSelected()
                                },
                                modifier = Modifier.testTag("fm_delete_btn")
                            ) {
                                Icon(Icons.Default.Delete, "Löschen", tint = Color(0xFFFB7185))
                            }
                        }
                    }
                }
            }

            // Directory contents (Split-Screen Dual Pane, CX Dashboard, Grid, or Single List with Drag-to-Select)
            if (settings.fmSplitScreen) {
                FileExplorerSplitPaneBody(
                    state = state,
                    settings = settings,
                    onSetActivePane = onSetActivePane,
                    onNavigateToDirInPane = onNavigateToDirInPane,
                    onNavigateUpInPane = onNavigateUpInPane,
                    onToggleSelectInPane = onToggleSelectInPane,
                    onLongPressRangeInPane = onLongPressRangeInPane,
                    onOpenFile = onOpenFile,
                    onOpenInMdEditor = onOpenInMdEditor,
                    onUnzipFile = onUnzipFile,
                    onCopyAcrossPanes = onCopyAcrossPanes,
                    onMoveAcrossPanes = onMoveAcrossPanes,
                    onSwapPanes = onSwapPanes,
                    onSyncOtherPane = onSyncOtherPane,
                    onToggleSplitOrientation = {
                        onUpdateSettings { it.copy(fmSplitVertical = !it.fmSplitVertical) }
                    },
                    modifier = Modifier.weight(1f)
                )
            } else if (state.showDashboard) {
                CxExplorerDashboard(
                    summary = state.dashboardSummary,
                    rootDir = state.rootDir,
                    bookmarkedPaths = bookmarkedPaths,
                    onOpenCategory = onOpenDashboardCategory,
                    onNavigateToDir = onNavigateToDir,
                    onOpenStorageAndDuplicates = onOpenStorageAndDuplicates,
                    modifier = Modifier.weight(1f)
                )
            } else if (inLibraryMode) {
                val albums = remember(libraryFiles) {
                    DeviceLibraryEngine.buildLibraryAlbums(libraryFiles)
                }
                val filteredLibrary = remember(
                    libraryFiles,
                    state.libraryAlbumKey,
                    state.typeFilter,
                    state.searchQuery,
                    settings.fmSortMode,
                    settings.fmSortDescending
                ) {
                    val q = state.searchQuery.trim().lowercase()
                    val base = libraryFiles.filter { f ->
                        val albumMatch = state.libraryAlbumKey == null ||
                            DeviceLibraryEngine.normalizeAlbumKey(f.folderPath) == state.libraryAlbumKey
                        val typeMatch = when (state.typeFilter) {
                            "IMAGE" -> f.mediaType == MediaType.IMAGE
                            "VIDEO" -> f.mediaType == MediaType.VIDEO
                            "AUDIO" -> f.mediaType == MediaType.AUDIO
                            "TEXT" -> f.mediaType == MediaType.TEXT
                            "M3U" -> f.name.endsWith(".m3u", true) || f.name.endsWith(".m3u8", true)
                            else -> true
                        }
                        val queryMatch = q.isEmpty() ||
                            f.name.lowercase().contains(q) ||
                            f.tagsCsv.lowercase().contains(q) ||
                            f.metadataNote.lowercase().contains(q) ||
                            f.folderPath.lowercase().contains(q)
                        albumMatch && typeMatch && queryMatch
                    }
                    val comp: Comparator<MediaFileEntity> = when (settings.fmSortMode) {
                        1 -> compareBy<MediaFileEntity> { it.lastModified }
                        2 -> compareBy<MediaFileEntity> { it.sizeBytes }
                        3 -> compareBy<MediaFileEntity> { it.mediaType.ordinal }.thenBy { it.name.lowercase() }
                        else -> compareBy<MediaFileEntity> { it.name.lowercase() }
                    }
                    if (settings.fmSortDescending) base.sortedWith(comp.reversed()) else base.sortedWith(comp)
                }
                GalleryLibraryGridBody(
                    allLibraryFiles = filteredLibrary,
                    albums = albums,
                    selectedAlbumKey = state.libraryAlbumKey,
                    selectedIds = state.librarySelectedIds,
                    settings = settings,
                    storageVolumes = state.storageVolumes,
                    linkedFolders = state.linkedDeviceFolders,
                    isRecordingVoiceMemo = isRecordingVoiceMemo,
                    onSelectAlbum = onSelectLibraryAlbum,
                    onSetGridColumns = { cols -> onUpdateSettings { it.copy(fmGridColumns = cols.coerceIn(1, 6)) } },
                    onOpenMediaFile = onOpenLibraryMediaFile,
                    onToggleSelectMediaId = onToggleLibrarySelectId,
                    onLongPressSelectMediaId = onLongPressLibrarySelectId,
                    onLinkDeviceFolder = onImportFolderTree,
                    onPickPhotosVideos = onImportPhotoVideo,
                    onResyncDeviceFolders = onResyncDeviceFolders,
                    onCaptureQuickPhoto = onCaptureQuickPhoto,
                    onCaptureQuickVideo = onCaptureQuickVideo,
                    onToggleVoiceMemo = onToggleVoiceMemo,
                    onOpenPermissionsCenter = onOpenPermissionsCenter,
                    modifier = Modifier.weight(1f)
                )
            } else if (state.entries.isEmpty()) {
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
                            text = if (isInTrash) "Papierkorb ist leer" else if (state.deepSearch) "Keine Treffer gefunden" else "Ordner ist leer",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Text(
                            text = if (isInTrash) "Gelöschte Elemente landen hier zur Sicherheit." else "Erstelle Dateien/Ordner, importiere Medien oder prüfe Playlists.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else if (settings.fmGridView) {
                GalleryFolderGridBody(
                    entries = state.entries,
                    selectedPaths = state.selectedPaths,
                    settings = settings,
                    onSetGridColumns = { cols -> onUpdateSettings { it.copy(fmGridColumns = cols.coerceIn(1, 6)) } },
                    onOpenEntry = { entry ->
                        if (entry.isDir) onNavigateToDir(entry.file)
                        else onOpenFile(entry.file)
                    },
                    onToggleSelect = onToggleSelect,
                    onLongPressRange = { path -> onLongPressRangeInPane(0, path) },
                    modifier = Modifier.weight(1f)
                )
            } else {
                val listState = rememberLazyListState()
                val dragModifier = if (state.dragSelectActive) {
                    Modifier.pointerInput(state.entries, state.selectedPaths) {
                        var lastSweptPath: String? = null
                        var paintSelect = true
                        detectVerticalDragGestures(
                            onDragStart = { offset ->
                                val hit = listState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                    offset.y.toInt() in item.offset..(item.offset + item.size)
                                }
                                val entry = hit?.let { state.entries.getOrNull(it.index) }
                                if (entry != null) {
                                    val path = entry.file.absolutePath
                                    paintSelect = path !in state.selectedPaths
                                    lastSweptPath = path
                                    onSetPathSelectedInPane(0, path, paintSelect)
                                }
                            },
                            onVerticalDrag = { change, _ ->
                                change.consume()
                                val y = change.position.y.toInt()
                                val hit = listState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                    y in item.offset..(item.offset + item.size)
                                }
                                val entry = hit?.let { state.entries.getOrNull(it.index) }
                                if (entry != null) {
                                    val path = entry.file.absolutePath
                                    if (path != lastSweptPath) {
                                        lastSweptPath = path
                                        onSetPathSelectedInPane(0, path, paintSelect)
                                    }
                                }
                            },
                            onDragEnd = { lastSweptPath = null },
                            onDragCancel = { lastSweptPath = null }
                        )
                    }
                } else Modifier

                LazyColumn(
                    state = listState,
                    userScrollEnabled = !state.dragSelectActive,
                    modifier = Modifier
                        .weight(1f)
                        .then(dragModifier),
                    contentPadding = PaddingValues(start = 12.dp, end = 78.dp, top = 6.dp, bottom = 148.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(state.entries, key = { it.file.absolutePath }) { entry ->
                        val isSelected = entry.file.absolutePath in state.selectedPaths
                        val ext = entry.file.extension.lowercase()
                        val isM3u = !entry.isDir && (ext == "m3u" || ext == "m3u8")
                        val isZip = !entry.isDir && ext == "zip"
                        val isMdOrText = !entry.isDir && ext in setOf("md", "txt", "json", "csv", "log", "m3u", "m3u8")
                        val subFolderHint = if (state.deepSearch) {
                            runCatching {
                                entry.file.parentFile?.relativeTo(state.rootDir)?.path?.ifBlank { "Workspace" } ?: ""
                            }.getOrDefault("")
                        } else ""
                        FsListRow(
                            entry = entry,
                            settings = settings,
                            isSelected = isSelected,
                            isM3u = isM3u && !isInTrash,
                            isZip = isZip && !isInTrash,
                            isMdOrText = isMdOrText && !isInTrash,
                            subFolderHint = subFolderHint,
                            onConvertM3u = { m3uToConvert = entry.file },
                            onRepairM3u = { onRepairM3uFile(entry.file) },
                            onBrowseZip = { onOpenZipBrowser(entry.file) },
                            onUnzip = { onUnzipFile(entry.file) },
                            onOpenInMdEditor = { onOpenInMdEditor(entry.file) },
                            onClick = {
                                if (inSelectMode) onToggleSelect(entry.file.absolutePath)
                                else if (entry.isDir) onNavigateToDir(entry.file)
                                else onOpenFile(entry.file)
                            },
                            onLongClick = {
                                if (settings.hapticFeedbackEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                if (inSelectMode) onLongPressRangeInPane(0, entry.file.absolutePath)
                                else onToggleSelect(entry.file.absolutePath)
                            }
                        )
                    }
                }
            }
        }
    }

    // Dialog: CX Transfer Conflict Resolution
    state.pendingConflict?.let { conflict ->
        CxConflictDialog(
            conflict = conflict,
            onResolve = onResolveConflict,
            onCancel = onCancelConflict
        )
    }

    // Dialog: CX Interactive ZIP Archive Browser
    state.zipBrowser?.let { zb ->
        CxZipBrowserDialog(
            state = zb,
            onNavigatePrefix = onZipBrowserNavigate,
            onToggleSelect = onZipBrowserToggleSelect,
            onSelectAllVisible = onZipBrowserSelectAllVisible,
            onExtractSelected = onZipBrowserExtractSelected,
            onExtractAll = onZipBrowserExtractAll,
            onDismiss = onCloseZipBrowser
        )
    }

    // Dialog: CX Properties & Media Inspector + MD5/SHA-256 Checksum
    state.propertiesInspector?.let { insp ->
        CxPropertiesInspectorDialog(
            state = insp,
            onComputeChecksums = onComputeInspectorChecksums,
            onCopyText = { label, _ -> onCopyStatus("$label in Zwischenablage kopiert") },
            onDismiss = onClosePropertiesInspector
        )
    }

    // Dialog: Create ANY File in activeDir
    if (showCreateFileDialog) {
        CreateFileInDirDialog(
            currentDirName = activeDir.name,
            onCreate = onCreateNewFile,
            onDismiss = { showCreateFileDialog = false }
        )
    }

    // Dialog: Explorer Quick Settings
    if (showExplorerSettings) {
        ExplorerQuickSettingsDialog(
            settings = settings,
            onUpdateSettings = onUpdateSettings,
            onRunGlobalAutoRepair = onRunGlobalAutoRepair,
            onDismiss = { showExplorerSettings = false }
        )
    }

    // Dialog: Convert M3U File → Real Copies
    m3uToConvert?.let { m3uFile ->
        PlaylistToCopiesDialog(
            sourceTitle = m3uFile.name,
            defaultFolderName = "${m3uFile.nameWithoutExtension}_Kopien",
            defaultDuplicatePolicy = settings.duplicatePolicy,
            defaultAutoRepair = settings.fmAutoRepairSources,
            showSwitchToCopyToggle = false,
            onConfirm = { opts -> onConvertM3uToCopies(m3uFile, opts) },
            onDismiss = { m3uToConvert = null }
        )
    }

    // Dialog: Batch Rename
    if (showBatchRenameDialog && selectedFiles.size >= 2) {
        BatchRenameDialog(
            files = selectedFiles,
            onConfirm = onBatchRenameSelected,
            onDismiss = { showBatchRenameDialog = false }
        )
    }

    // Dialog: Create ZIP Archive from selected items (Legacy fallback)
    if (showZipCreateDialog && selectedFiles.isNotEmpty()) {
        val defaultZip = if (selectedFiles.size == 1) selectedFiles.first().nameWithoutExtension else "${state.currentDir.name}_Archiv"
        ZipCreateDialog(
            selectedCount = selectedFiles.size,
            defaultName = defaultZip,
            onConfirm = onZipSelected,
            onDismiss = { showZipCreateDialog = false }
        )
    }

    // Dialog: Batch Image Compression
    imageCompressTargets?.takeIf { it.isNotEmpty() }?.let { targets ->
        ImageCompressDialog(
            images = targets,
            onConfirm = { opts -> onCompressImages(targets, opts) },
            onDismiss = { imageCompressTargets = null }
        )
    }

    // Dialog: Multi-Level File/Folder ZIP Compression
    zipCompressTargets?.takeIf { it.isNotEmpty() }?.let { targets ->
        val defaultZip = if (targets.size == 1) targets.first().name.substringBeforeLast('.') else "${state.currentDir.name}_Archiv"
        FileCompressZipDialog(
            items = targets,
            defaultName = defaultZip,
            onConfirm = { name, level -> onCompressSourcesToZip(targets, name, level) },
            onDismiss = { zipCompressTargets = null }
        )
    }

    // Dialog: Multi-Image PDF Creator
    pdfInitialTargets?.let { initImages ->
        val defaultPdf = if (initImages.size == 1) initImages.first().name.substringBeforeLast('.') else "Bilder_PDF"
        ImagesToPdfDialog(
            initialImages = initImages,
            availableLibraryImages = availableLibraryImageSources,
            defaultFileName = defaultPdf,
            onConfirm = { ordered, opts -> onCreatePdfFromImages(ordered, opts) },
            onDismiss = { pdfInitialTargets = null }
        )
    }

    // Dialog: EXIF & GPS Privacy Inspector / Stripper
    exifTargets?.takeIf { it.isNotEmpty() }?.let { targets ->
        ExifAndGpsDialog(
            images = targets,
            onStripExif = { overwriteLocal -> onStripExifAndGps(targets, overwriteLocal) },
            onDismiss = { exifTargets = null }
        )
    }

    // Dialog: Native PDF Toolkit (Merge, Split/Extract Pages, PDF -> Images)
    pdfToolkitInitialTargets?.let { initPdfs ->
        val workspacePdfs = remember(state.rootDir, state.entries, initPdfs) {
            ExifAndPdfToolsEngine.findWorkspacePdfs(state.rootDir)
        }
        PdfToolkitDialog(
            initialPdfs = initPdfs,
            workspacePdfs = workspacePdfs,
            onMergePdfs = onMergePdfs,
            onExtractPages = onExtractPdfPages,
            onExportPagesAsImages = onExportPdfPagesAsImages,
            onDismiss = { pdfToolkitInitialTargets = null }
        )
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

    // Dialog: Rename single file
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

    // Dialog: Confirm Delete / Move to Trash
    if (showDeleteConfirm) {
        val permanent = isInTrash || !settings.fmUseTrash
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(if (permanent) "Endgültig löschen?" else "In den Papierkorb?") },
            text = {
                Text(
                    if (permanent) "${activeSelectedPaths.size} ausgewählte Elemente werden dauerhaft entfernt."
                    else "${activeSelectedPaths.size} ausgewählte Elemente werden in den Papierkorb (.Trash) verschoben."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteSelected()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE11D48))
                ) { Text(if (permanent) "Endgültig löschen" else "In Papierkorb") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Abbrechen") }
            }
        )
    }

    if (showEmptyTrashConfirm) {
        AlertDialog(
            onDismissRequest = { showEmptyTrashConfirm = false },
            title = { Text("Papierkorb leeren?") },
            text = { Text("Alle ${state.entries.size} Elemente im Papierkorb werden endgültig gelöscht.") },
            confirmButton = {
                Button(
                    onClick = {
                        showEmptyTrashConfirm = false
                        onEmptyTrash()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE11D48))
                ) { Text("Leeren") }
            },
            dismissButton = {
                TextButton(onClick = { showEmptyTrashConfirm = false }) { Text("Abbrechen") }
            }
        )
    }

    if (showSmartAutoDialog) {
        val rulesMap = remember(settings.explorerFolderRulesJson) {
            com.example.data.ExplorerSmartAutomationEngine.parseFolderRules(settings.explorerFolderRulesJson)
        }
        val currentRule = rulesMap[activeDir.absolutePath] ?: com.example.data.FolderAutopilotRule.NONE
        val selectedFileObjs = remember(activeSelectedPaths) {
            activeSelectedPaths.mapNotNull { path -> File(path).takeIf { it.exists() && it.isFile } }
        }
        val convCfg = remember(settings) {
            com.example.data.ConverterRunConfig(
                imageQuality = settings.converterImageQuality,
                maxEdgePx = settings.converterMaxEdgePx,
                autoStripExif = settings.converterAutoStripExif,
                gifFrames = settings.converterGifFrames,
                gifSizePx = settings.converterGifSizePx,
                useExportsSubfolder = settings.converterUseExportsSubfolder,
                maxParallelWorkers = if (settings.perfEcoRenderMode || settings.perfSmartImageCacheMb <= 64) 2 else 3
            )
        }
        com.example.ui.components.ExplorerSmartAutomationDialog(
            currentDir = activeDir,
            selectedFiles = selectedFileObjs,
            workspaceRoot = state.rootDir,
            savedFolderRule = currentRule,
            converterConfig = convCfg,
            onSaveFolderRule = { dir, rule ->
                val nextMap = rulesMap.toMutableMap()
                if (rule == com.example.data.FolderAutopilotRule.NONE) {
                    nextMap.remove(dir.absolutePath)
                } else {
                    nextMap[dir.absolutePath] = rule
                }
                val encoded = com.example.data.ExplorerSmartAutomationEngine.encodeFolderRules(nextMap)
                onUpdateSettings { it.copy(explorerFolderRulesJson = encoded) }
            },
            onFilesChanged = { msg ->
                onCopyStatus(msg)
                onNavigateToDir(activeDir)
            },
            onDismiss = { showSmartAutoDialog = false }
        )
    }

    if (showPipelineDialog) {
        com.example.ui.components.CustomPipelineAndLookDialog(
            targetDir = activeDir,
            savedPipelinesJson = settings.customPipelinesJson,
            savedLooksJson = settings.imageLookPresetsJson,
            onSavePipelinesJson = { json -> onUpdateSettings { it.copy(customPipelinesJson = json) } },
            onSaveLooksJson = { json -> onUpdateSettings { it.copy(imageLookPresetsJson = json) } },
            onCompleted = { msg ->
                onCopyStatus(msg)
                onNavigateToDir(activeDir)
            },
            onDismiss = { showPipelineDialog = false }
        )
    }
}

private fun displayNameForEntry(entry: FsEntry, showExtensions: Boolean): String {
    if (entry.isDir || showExtensions) return entry.file.name
    val name = entry.file.name
    return if (name.contains('.')) name.substringBeforeLast('.') else name
}

private fun formatShortDate(millis: Long): String {
    return runCatching {
        SimpleDateFormat("dd.MM.yy HH:mm", Locale.GERMAN).format(Date(millis))
    }.getOrDefault("")
}

@Composable
private fun CxSelPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(9.dp),
        color = if (active) accent.copy(alpha = 0.24f) else Color(0xFF0E1422),
        border = BorderStroke(1.dp, if (active) accent else Color.White.copy(alpha = 0.12f)),
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, tint = if (active) accent else Color.White.copy(alpha = 0.85f), modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = if (active) accent else Color.White,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FsListRow(
    entry: FsEntry,
    settings: AppSettings,
    isSelected: Boolean,
    isM3u: Boolean,
    isZip: Boolean,
    isMdOrText: Boolean,
    subFolderHint: String = "",
    onConvertM3u: () -> Unit,
    onRepairM3u: () -> Unit,
    onBrowseZip: () -> Unit,
    onUnzip: () -> Unit,
    onOpenInMdEditor: () -> Unit,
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
        Column(modifier = Modifier.fillMaxWidth()) {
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
                        else -> {
                            ExplorerCachedThumbnail(
                                entry = entry,
                                tint = tint,
                                iconSizeDp = 22.dp,
                                targetPx = 160,
                                cacheBudgetMb = settings.perfSmartImageCacheMb
                            )
                        }
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayNameForEntry(entry, settings.fmShowExtensions),
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val metaParts = buildList {
                        if (subFolderHint.isNotBlank()) {
                            add("$subFolderHint/")
                        }
                        if (entry.isDir) {
                            add("${entry.childCount} Einträge")
                        } else if (settings.fmShowFileSize) {
                            add(formatFileSize(entry.sizeBytes))
                        }
                        if (settings.fmShowFileDate && entry.lastModified > 0L) {
                            add(formatShortDate(entry.lastModified))
                        }
                    }
                    if (metaParts.isNotEmpty()) {
                        Text(
                            text = metaParts.joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Inline 1-tap actions on .m3u, .zip, and Markdown/Text files
            if (isM3u || isZip || isMdOrText) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 66.dp, end = 10.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isMdOrText) {
                        Surface(
                            onClick = onOpenInMdEditor,
                            shape = RoundedCornerShape(9.dp),
                            color = Color(0xFF1A1733),
                            border = BorderStroke(1.dp, Color(0xFFA78BFA).copy(alpha = 0.55f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.EditNote, null, tint = Color(0xFFA78BFA), modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("MD-Tab", style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), color = Color(0xFFA78BFA), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (isZip) {
                        Surface(
                            onClick = onBrowseZip,
                            shape = RoundedCornerShape(9.dp),
                            color = Color(0xFF172236),
                            border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.55f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.FolderZip, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Inhalt", style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold)
                            }
                        }
                        Surface(
                            onClick = onUnzip,
                            shape = RoundedCornerShape(9.dp),
                            color = Color(0xFF241D11),
                            border = BorderStroke(1.dp, Color(0xFFFBBF24).copy(alpha = 0.55f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Unarchive, null, tint = Color(0xFFFBBF24), modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Entpacken", style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), color = Color(0xFFFBBF24), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (isM3u) {
                        Surface(
                            onClick = onConvertM3u,
                            shape = RoundedCornerShape(9.dp),
                            color = accent.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.ContentCopy, null, tint = accent, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("→ Kopien", style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), color = accent, fontWeight = FontWeight.Bold)
                            }
                        }
                        Surface(
                            onClick = onRepairM3u,
                            shape = RoundedCornerShape(9.dp),
                            color = Color(0xFF172236),
                            border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.AutoFixHigh, null, tint = Color(0xFF34D399), modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Quellen finden", style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), color = Color(0xFF34D399), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FsGridTile(
    entry: FsEntry,
    settings: AppSettings,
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
                    else -> {
                        ExplorerCachedThumbnail(
                            entry = entry,
                            tint = tint,
                            iconSizeDp = 28.dp,
                            targetPx = 280,
                            cacheBudgetMb = settings.perfSmartImageCacheMb
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = displayNameForEntry(entry, settings.fmShowExtensions),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (entry.isDir || settings.fmShowFileSize) {
                Text(
                    text = if (entry.isDir) "${entry.childCount} Elem." else formatFileSize(entry.sizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ExplorerCachedThumbnail(
    entry: FsEntry,
    tint: Color,
    iconSizeDp: androidx.compose.ui.unit.Dp,
    targetPx: Int,
    cacheBudgetMb: Int
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val ext = remember(entry.file.name) { entry.file.extension.lowercase(Locale.ROOT) }
    val supportsDiskThumb = remember(ext) {
        ext in setOf("jpg", "jpeg", "png", "webp", "bmp", "heic", "gif", "mp4", "mkv", "mov", "webm", "avi", "m4v", "pdf", "stl")
    }
    if (!supportsDiskThumb) {
        Icon(
            imageVector = entry.mediaType?.let { mediaTypeIcon(it) } ?: Icons.Default.Description,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSizeDp)
        )
        return
    }

    var cachedBmp by remember(entry.file.absolutePath, entry.lastModified, targetPx) {
        mutableStateOf(
            com.example.media.PersistentThumbnailDiskCache.getMemoryCached(entry.file, targetPx)
        )
    }
    androidx.compose.runtime.LaunchedEffect(entry.file.absolutePath, entry.lastModified, targetPx) {
        if (cachedBmp == null) {
            cachedBmp = com.example.media.PersistentThumbnailDiskCache.loadOrGenerateThumbnail(
                context = context,
                file = entry.file,
                targetPx = targetPx,
                maxDiskBudgetMb = cacheBudgetMb
            )
        }
    }

    val bmp = cachedBmp
    if (bmp != null && !bmp.isRecycled) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = entry.file.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    } else if (entry.mediaType == MediaType.IMAGE) {
        AsyncImage(
            model = Uri.fromFile(entry.file),
            contentDescription = entry.file.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    } else {
        Icon(
            imageVector = entry.mediaType?.let { mediaTypeIcon(it) } ?: Icons.Default.Description,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSizeDp)
        )
    }
}
