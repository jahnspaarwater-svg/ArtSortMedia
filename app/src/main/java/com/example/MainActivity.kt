package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.components.CreateCollectionDialog
import com.example.ui.components.CreateTextFileDialog
import com.example.ui.components.FilePreviewDialog
import com.example.ui.components.SwipeBindingConfigDialog
import com.example.ui.screens.CollectionsScreen
import com.example.ui.screens.FileExplorerScreen
import com.example.ui.screens.SwipeDeckScreen
import com.example.ui.theme.AccentCoral
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentViolet
import com.example.ui.theme.SwipeDeckTheme
import com.example.viewmodel.MainTab
import com.example.viewmodel.SwipeDeckUiState
import com.example.viewmodel.SwipeDeckViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            val viewModel: SwipeDeckViewModel = viewModel()
            val state by viewModel.uiState.collectAsStateWithLifecycle()

            SwipeDeckTheme(darkTheme = state.isDarkTheme) {
                SwipeDeckRootApp(
                    state = state,
                    viewModel = viewModel
                )
            }
        }
    }
}

@Composable
private fun SwipeDeckRootApp(
    state: SwipeDeckUiState,
    viewModel: SwipeDeckViewModel
) {
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(message = msg, duration = SnackbarDuration.Short)
            viewModel.consumeStatusMessage()
        }
    }

    // Zero-permission Google Play-compliant Android Pickers
    val visualMediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importMediaUris(uris, folderLabel = "Gerät/Galerie")
        }
    }

    val multiDocumentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importMediaUris(uris, folderLabel = "Gerät/Dokumente")
        }
    }

    val folderTreePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        viewModel.importFolderTree(treeUri)
    }

    val launchVisualPicker = {
        visualMediaPicker.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
        )
    }

    val launchAllDocumentsPicker = {
        multiDocumentPicker.launch(
            arrayOf("image/*", "video/*", "audio/*", "text/*", "application/json")
        )
    }

    val launchFolderPicker = {
        folderTreePicker.launch(null)
    }

    if (state.activeTab != MainTab.SWIPE && state.selectedCollectionDetailId == null) {
        BackHandler {
            viewModel.selectTab(MainTab.SWIPE)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
    ) {
        val useNavigationRail = maxWidth >= 720.dp

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                SwipeDeckTopBar(
                    unsortedCount = state.unsortedFiles.size,
                    isDarkTheme = state.isDarkTheme,
                    onQuickImport = launchAllDocumentsPicker,
                    onToggleTheme = viewModel::toggleTheme
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    SwipeDeckBottomBar(
                        activeTab = state.activeTab,
                        unsortedCount = state.unsortedFiles.size,
                        totalFilesCount = state.allFiles.size,
                        collectionsCount = state.collections.size,
                        onSelectTab = viewModel::selectTab
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    SwipeDeckNavRail(
                        activeTab = state.activeTab,
                        unsortedCount = state.unsortedFiles.size,
                        onSelectTab = viewModel::selectTab
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    when (state.activeTab) {
                        MainTab.SWIPE -> SwipeDeckScreen(
                            state = state,
                            onSetDeckMode = viewModel::setDeckViewMode,
                            onSetFocusFilter = viewModel::setFocusMediaFilter,
                            onOpenFocusForType = viewModel::openFocusForType,
                            onDirectionalSwipe = viewModel::performDirectionalSwipe,
                            onAssignFilesToCollection = viewModel::assignFilesToFloatingCollection,
                            onToggleParallelSelection = viewModel::toggleParallelSelection,
                            onSelectAllTopParallel = viewModel::selectAllTopParallelCards,
                            onUndo = viewModel::undoLastSwipe,
                            onResetDeck = viewModel::resetDeckForResorting,
                            onOpenPreview = viewModel::openPreview,
                            onToggleAudio = viewModel::toggleAudioPlayback,
                            onSeekAudio = viewModel::seekAudio,
                            onOpenCreateCollection = { viewModel.setCreateCollectionDialogVisible(true) },
                            onOpenSwipeConfig = { viewModel.setSwipeBindingDialogVisible(true) },
                            onImportFilesClick = launchAllDocumentsPicker
                        )

                        MainTab.EXPLORER -> FileExplorerScreen(
                            state = state,
                            onSearchChange = viewModel::setExplorerSearch,
                            onMediaFilterChange = viewModel::setExplorerMediaFilter,
                            onFolderFilterChange = viewModel::setExplorerFolderFilter,
                            onSortOrderChange = viewModel::setExplorerSortOrder,
                            onToggleOnlyUnsorted = viewModel::toggleExplorerOnlyUnsorted,
                            onToggleFileSelection = viewModel::toggleExplorerSelection,
                            onClearSelection = viewModel::clearExplorerSelection,
                            onSendSelectedToDeck = viewModel::sendSelectedExplorerToDeck,
                            onAssignSelectedToCollection = viewModel::assignFilesToFloatingCollection,
                            onOpenPreview = viewModel::openPreview,
                            onToggleAudio = viewModel::toggleAudioPlayback,
                            onImportPhotosVideos = launchVisualPicker,
                            onImportAnyFiles = launchAllDocumentsPicker,
                            onImportFolderTree = launchFolderPicker,
                            onCreateNewTextNote = { viewModel.setCreateTextDialogVisible(true) }
                        )

                        MainTab.COLLECTIONS -> CollectionsScreen(
                            state = state,
                            onOpenDetail = viewModel::openCollectionDetail,
                            onToggleFloating = viewModel::toggleCollectionFloating,
                            onDeleteCollection = viewModel::deleteCollection,
                            onRemoveFileFromCollection = viewModel::removeFileFromCollection,
                            onOpenCreateCollection = { viewModel.setCreateCollectionDialogVisible(true) },
                            onOpenPreview = viewModel::openPreview,
                            onToggleAudio = viewModel::toggleAudioPlayback
                        )
                    }
                }
            }
        }
    }

    // Full-screen Multimedia Preview / Editor Modal
    state.previewFile?.let { file ->
        FilePreviewDialog(
            file = file,
            allCollections = state.collections,
            assignedCollections = state.membershipsByFileId[file.id].orEmpty(),
            audioState = state.audioState,
            onDismiss = { viewModel.openPreview(null) },
            onToggleAudio = { viewModel.toggleAudioPlayback(file) },
            onSeekAudio = { pos -> viewModel.seekAudio(file.id, pos) },
            onAssignToCollection = { col ->
                viewModel.assignFilesToFloatingCollection(listOf(file.id), col)
            },
            onRemoveFromCollection = { colId ->
                viewModel.removeFileFromCollection(colId, file.id)
            },
            onToggleStar = { viewModel.toggleStar(file) },
            onSaveText = { updated -> viewModel.saveTextDocument(file, updated) },
            onRenameFile = { newName -> viewModel.renameFile(file, newName) },
            onDeleteFile = { viewModel.deleteFile(file) }
        )
    }

    if (state.showCreateCollectionDialog) {
        CreateCollectionDialog(
            onDismiss = { viewModel.setCreateCollectionDialogVisible(false) },
            onCreate = viewModel::createCollection
        )
    }

    if (state.showSwipeBindingDialog) {
        SwipeBindingConfigDialog(
            bindings = state.swipeBindings,
            collections = state.collections,
            onUpdateBinding = viewModel::updateSwipeBinding,
            onDismiss = { viewModel.setSwipeBindingDialogVisible(false) }
        )
    }

    if (state.showCreateTextDialog) {
        CreateTextFileDialog(
            onDismiss = { viewModel.setCreateTextDialogVisible(false) },
            onCreate = viewModel::createTextNote
        )
    }
}

@Composable
private fun SwipeDeckTopBar(
    unsortedCount: Int,
    isDarkTheme: Boolean,
    onQuickImport: () -> Unit,
    onToggleTheme: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Signature studio emblem dot stack
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(
                        Brush.linearGradient(listOf(AccentCyan, AccentViolet, AccentCoral)),
                        RoundedCornerShape(10.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Style,
                    contentDescription = null,
                    tint = Color(0xFF0B0E16),
                    modifier = Modifier.size(19.dp)
                )
            }

            Column {
                Text(
                    text = "SwipeDeck",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (unsortedCount > 0) "$unsortedCount Dateien bereit zum Sortieren" else "Alle Medien sortiert",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(
                onClick = onQuickImport,
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.testTag("topbar_import_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.UploadFile,
                        contentDescription = "Dateien importieren",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = "Import",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            IconButton(
                onClick = onToggleTheme,
                modifier = Modifier.testTag("toggle_theme_button")
            ) {
                Icon(
                    imageVector = if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                    contentDescription = if (isDarkTheme) "Helles Design aktivieren" else "Dunkles Design aktivieren",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SwipeDeckBottomBar(
    activeTab: MainTab,
    unsortedCount: Int,
    totalFilesCount: Int,
    collectionsCount: Int,
    onSelectTab: (MainTab) -> Unit
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp
    ) {
        NavigationBarItem(
            selected = activeTab == MainTab.SWIPE,
            onClick = { onSelectTab(MainTab.SWIPE) },
            icon = {
                BadgedBox(
                    badge = {
                        if (unsortedCount > 0) {
                            Badge { Text("$unsortedCount") }
                        }
                    }
                ) {
                    Icon(
                        imageVector = if (activeTab == MainTab.SWIPE) Icons.Filled.Style else Icons.Outlined.Style,
                        contentDescription = "Sortier-Deck"
                    )
                }
            },
            label = { Text("Sortier-Deck") },
            modifier = Modifier.testTag("nav_tab_swipe")
        )

        NavigationBarItem(
            selected = activeTab == MainTab.EXPLORER,
            onClick = { onSelectTab(MainTab.EXPLORER) },
            icon = {
                Icon(
                    imageVector = if (activeTab == MainTab.EXPLORER) Icons.Filled.FolderCopy else Icons.Outlined.FolderCopy,
                    contentDescription = "Dateiexplorer"
                )
            },
            label = { Text("Explorer ($totalFilesCount)") },
            modifier = Modifier.testTag("nav_tab_explorer")
        )

        NavigationBarItem(
            selected = activeTab == MainTab.COLLECTIONS,
            onClick = { onSelectTab(MainTab.COLLECTIONS) },
            icon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.LibraryBooks,
                    contentDescription = "Ordner & Listen"
                )
            },
            label = { Text("Ordner ($collectionsCount)") },
            modifier = Modifier.testTag("nav_tab_collections")
        )
    }
}

@Composable
private fun SwipeDeckNavRail(
    activeTab: MainTab,
    unsortedCount: Int,
    onSelectTab: (MainTab) -> Unit
) {
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        NavigationRailItem(
            selected = activeTab == MainTab.SWIPE,
            onClick = { onSelectTab(MainTab.SWIPE) },
            icon = {
                BadgedBox(
                    badge = { if (unsortedCount > 0) Badge { Text("$unsortedCount") } }
                ) {
                    Icon(Icons.Filled.Style, contentDescription = "Sortier-Deck")
                }
            },
            label = { Text("Deck") }
        )
        NavigationRailItem(
            selected = activeTab == MainTab.EXPLORER,
            onClick = { onSelectTab(MainTab.EXPLORER) },
            icon = { Icon(Icons.Filled.FolderCopy, contentDescription = "Dateiexplorer") },
            label = { Text("Explorer") }
        )
        NavigationRailItem(
            selected = activeTab == MainTab.COLLECTIONS,
            onClick = { onSelectTab(MainTab.COLLECTIONS) },
            icon = { Icon(Icons.AutoMirrored.Filled.LibraryBooks, contentDescription = "Ordner & Listen") },
            label = { Text("Ordner") }
        )
    }
}
