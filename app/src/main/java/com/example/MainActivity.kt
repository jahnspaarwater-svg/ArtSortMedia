package com.example

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.MediaType
import com.example.data.SettingsAnchor
import com.example.ui.components.BatchRenameFilesDialog
import com.example.ui.components.CreateTextFileDialog
import com.example.ui.components.FileContextDropdownOverlay
import com.example.ui.components.FileMetadataTagsDialog
import com.example.ui.components.FilePreviewDialog
import com.example.ui.components.FloatingButtonDesignerDialog
import com.example.ui.components.FloatingModeSwitcher
import com.example.ui.components.FloatingPlaylistBar
import com.example.ui.components.MediaTopBar
import com.example.ui.components.MusicPlayerBar
import com.example.ui.components.QuickRenameAndAssignDialog
import com.example.ui.components.SourceRecoveryReportDialog
import com.example.ui.components.StorageAndDuplicatesDialog
import com.example.ui.components.SwipeBindingConfigDialog
import com.example.ui.components.twoFingerContextMenu
import com.example.ui.screens.ConfirmDeleteCopyDialog
import com.example.ui.screens.FileManagerPanel
import com.example.ui.screens.FirstAssignActionDialog
import com.example.ui.screens.ImageEditPanel
import com.example.ui.screens.ImageStageViewer
import com.example.ui.screens.MarkdownWorkspaceScreen
import com.example.ui.screens.MediaListPanel
import com.example.ui.screens.MultiTrackStudioScreen
import com.example.ui.screens.NowPlayingStage
import com.example.ui.screens.PlaylistManagerPanel
import com.example.ui.screens.PrecisionTrimEditorPanel
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SwipeDeckScreen
import com.example.ui.screens.TextEdgeStrip
import com.example.ui.screens.TrackListPanel
import com.example.ui.screens.TransparentTextOverlay
import com.example.ui.screens.VideoStageViewer
import com.example.ui.theme.SwipeDeckTheme
import com.example.viewmodel.HybridContext
import com.example.viewmodel.SwipeDeckViewModel
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: SwipeDeckViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()

            // Keep screen on when requested in settings
            DisposableEffect(settings.keepScreenOn) {
                if (settings.keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            SwipeDeckTheme(
                accentColorHex = settings.accentColorHex,
                cornerRadiusDp = settings.cornerRadiusDp,
                oledBlack = settings.themeOledBlack
            ) {
                HybridStudioRoot(viewModel = vm)
            }
        }
    }
}

@Composable
private fun HybridStudioRoot(viewModel: SwipeDeckViewModel) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val fmState by viewModel.fmState.collectAsStateWithLifecycle()
    val studioProject by viewModel.studioProject.collectAsStateWithLifecycle()
    val studioHistoryFlags by viewModel.studioHistoryFlags.collectAsStateWithLifecycle()
    val studioExporting by viewModel.studioExporting.collectAsStateWithLifecycle()
    val studioSavedProjectFiles by viewModel.studioSavedProjectFiles.collectAsStateWithLifecycle()
    val recoveryReport by viewModel.recoveryReport.collectAsStateWithLifecycle()
    val mdOpenTabIds by viewModel.mdOpenTabIds.collectAsStateWithLifecycle()
    val mdActiveTabId by viewModel.mdActiveTabId.collectAsStateWithLifecycle()
    val toolsDialogOpen by viewModel.toolsDialogOpen.collectAsStateWithLifecycle()
    val toolsLoading by viewModel.toolsLoading.collectAsStateWithLifecycle()
    val storageBreakdown by viewModel.storageBreakdown.collectAsStateWithLifecycle()
    val duplicateGroups by viewModel.duplicateGroups.collectAsStateWithLifecycle()
    val contextMenuRequest by viewModel.contextMenuRequest.collectAsStateWithLifecycle()
    val quickRenameTarget by viewModel.quickRenameTarget.collectAsStateWithLifecycle()
    val batchRenameTargets by viewModel.batchRenameTargets.collectAsStateWithLifecycle()
    val metadataDialogTargets by viewModel.metadataDialogTargets.collectAsStateWithLifecycle()
    val allLibraryHashtags by viewModel.allLibraryHashtags.collectAsStateWithLifecycle()
    val recentRenamePrefixes by viewModel.recentRenamePrefixes.collectAsStateWithLifecycle()
    val clipboardManager = LocalClipboardManager.current
    val st = state.stage

    // Zero-permission Photo Picker & SAF Launchers
    val pickVisualMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 30)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importMediaUris(uris, "Gerät/Galerie")
    }
    val openDocumentsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importMediaUris(uris, "Gerät/Dokumente")
    }
    val openFolderTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        viewModel.importFolderTree(uri)
    }
    val exportProfileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) viewModel.exportProfileJsonToUri(uri)
    }
    val importProfileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importProfileJsonFromUri(uri)
    }

    // Back gesture hierarchy (with optional Double-Back to exit protection)
    var lastBackPressMs by remember { mutableLongStateOf(0L) }
    BackHandler(enabled = true) {
        val handled = viewModel.handleSystemBack()
        if (!handled) {
            if (settings.confirmBeforeExit) {
                val now = System.currentTimeMillis()
                if (now - lastBackPressMs < 2000L) {
                    (context as? ComponentActivity)?.finish()
                } else {
                    lastBackPressMs = now
                    viewModel.showStatus("Nochmals Zurück zum Beenden drücken")
                }
            } else {
                (context as? ComponentActivity)?.finish()
            }
        }
    }

    // Granular Auto-Hide timer for Level 0 (respects autoHideEnabled + 2..30s delay!)
    LaunchedEffect(
        settings.autoHideEnabled,
        st.barsVisible,
        st.interactionNonce,
        st.level,
        st.context,
        st.textOverlayOpen,
        settings.autoHideSeconds
    ) {
        if (!settings.autoHideEnabled) {
            if (!st.barsVisible) viewModel.notifyUserInteraction()
            return@LaunchedEffect
        }
        if (st.barsVisible && st.level == 0 && !st.textOverlayOpen && !st.settingsOpen && !st.playlistManagerOpen && st.context != HybridContext.DECK) {
            delay(settings.autoHideSeconds * 1000L)
            viewModel.hideBarsByAutoHide()
        }
    }

    // Diashow timer when running on Bild Level 0
    LaunchedEffect(st.slideshowRunning, st.context, st.level, settings.slideshowIntervalSeconds) {
        if (st.slideshowRunning && st.context == HybridContext.IMAGE && st.level == 0) {
            while (true) {
                delay(settings.slideshowIntervalSeconds * 1000L)
                viewModel.nextImage()
            }
        }
    }

    // Auto-dismiss visible Toast feedback pill
    LaunchedEffect(state.statusMessage) {
        if (state.statusMessage != null) {
            delay(2600L)
            viewModel.consumeStatusMessage()
        }
    }

    val isEditingText = st.textEditorOpen
    val isInStudio = st.context == HybridContext.STUDIO
    val isInSpecialOverlay = st.settingsOpen || st.playlistManagerOpen || st.audioEditorOpen || isEditingText || isInStudio ||
        ((st.context == HybridContext.IMAGE || st.context == HybridContext.VIDEO) && st.level == 2)

    val listSideMarginDp = (settings.trackListMarginCm * 48f).coerceAtLeast(8f).dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .twoFingerContextMenu(
                enabled = settings.twoFingerContextMenuEnabled && !st.settingsOpen && !st.playlistManagerOpen,
                onTrigger = viewModel::onTwoFingerTapAt
            )
    ) {
        // =====================================================================
        // 1. PRIMARY STAGE LAYER (Bild / Video / Audio / 4x Sortier-Deck)
        // =====================================================================
        when (st.context) {
            HybridContext.IMAGE -> {
                when (st.level) {
                    0 -> {
                        val img = state.currentImage
                        val counter = if (state.images.isNotEmpty()) "${st.imageIndex + 1}/${state.images.size}" else "0/0"
                        ImageStageViewer(
                            image = img,
                            indexText = counter,
                            settings = settings,
                            onNext = viewModel::nextImage,
                            onPrev = viewModel::prevImage,
                            onSwipeUpToVideo = { viewModel.switchToMode("VIDEO") },
                            onTapToggleBars = viewModel::toggleBarsVisibility,
                            onHoldForEditor = viewModel::openEditorForCurrent,
                            onZoomChanged = viewModel::setZoomed
                        )
                    }
                    1 -> {
                        MediaListPanel(
                            mediaType = MediaType.IMAGE,
                            items = state.images,
                            activeIndex = st.imageIndex,
                            collectionsByFileId = state.membershipsByFileId,
                            selectedIds = st.listSelectedIds,
                            sideMargin = listSideMarginDp,
                            onSelectItem = viewModel::selectImageAt,
                            onToggleSelect = viewModel::toggleListSelection,
                            onSelectAll = { viewModel.selectAllInList(state.images.map { it.id }) },
                            onSelectRange = { viewModel.selectRangeInList(state.images.map { it.id }) },
                            onClearSelection = viewModel::clearListSelection,
                            onBack = { viewModel.onTopBarSwipeUp() }
                        )
                    }
                    else -> {
                        val img = state.currentImage
                        if (img != null) {
                            ImageEditPanel(
                                image = img,
                                isSaving = st.isEditorSaving,
                                onSaveCopy = viewModel::saveEditedImageCopy,
                                onClose = { viewModel.onTopBarSwipeUp() }
                            )
                        }
                    }
                }
            }

            HybridContext.VIDEO -> {
                when (st.level) {
                    0 -> {
                        VideoStageViewer(
                            video = state.currentVideo,
                            isPlaying = st.videoPlaying,
                            isMuted = st.videoMuted,
                            isLooping = st.videoLooping,
                            seekRequestMs = st.videoSeekRequestMs,
                            settings = settings,
                            onProgressUpdate = viewModel::updateVideoProgress,
                            onSeekConsumed = viewModel::consumeVideoSeekRequest,
                            onVideoCompleted = { if (!st.videoLooping) viewModel.nextVideo() },
                            onNext = viewModel::nextVideo,
                            onPrev = viewModel::prevVideo,
                            onSwipeLeftToImage = { viewModel.switchToMode("IMAGE") },
                            onTapToggleBars = viewModel::toggleBarsVisibility,
                            onHoldForEditor = viewModel::openEditorForCurrent,
                            onZoomChanged = viewModel::setZoomed
                        )
                    }
                    1 -> {
                        MediaListPanel(
                            mediaType = MediaType.VIDEO,
                            items = state.videos,
                            activeIndex = st.videoIndex,
                            collectionsByFileId = state.membershipsByFileId,
                            selectedIds = st.listSelectedIds,
                            sideMargin = listSideMarginDp,
                            onSelectItem = viewModel::selectVideoAt,
                            onToggleSelect = viewModel::toggleListSelection,
                            onSelectAll = { viewModel.selectAllInList(state.videos.map { it.id }) },
                            onSelectRange = { viewModel.selectRangeInList(state.videos.map { it.id }) },
                            onClearSelection = viewModel::clearListSelection,
                            onBack = { viewModel.onTopBarSwipeUp() }
                        )
                    }
                    else -> {
                        val vid = state.currentVideo
                        if (vid != null) {
                            PrecisionTrimEditorPanel(
                                media = vid,
                                audioState = state.audioState,
                                isSaving = st.isEditorSaving,
                                onAudioTogglePlay = viewModel::toggleAudioPlayPause,
                                onAudioSeek = viewModel::seekAudioGlobal,
                                onSaveAudioTrim = viewModel::saveTrimmedAudioCopy,
                                onSaveVideoTrim = viewModel::saveTrimmedVideoCopy,
                                onSplitAtPlayhead = { splitMs -> viewModel.splitCurrentMediaAtPlayhead(isAudio = false, splitMs = splitMs) },
                                onExtractVideoSnapshot = viewModel::extractCurrentVideoSnapshot,
                                onExtractVideoAudio = viewModel::extractCurrentVideoAudio,
                                onClose = { viewModel.onTopBarSwipeUp() }
                            )
                        }
                    }
                }
            }

            HybridContext.AUDIO -> {
                when (st.level) {
                    0 -> {
                        NowPlayingStage(
                            track = state.currentAudio,
                            audioState = state.audioState,
                            settings = settings,
                            onPrevTrack = viewModel::prevAudioTrack,
                            onNextTrack = viewModel::nextAudioTrack,
                            onBackToList = viewModel::openAudioTrackList,
                            onOpenAudioEditor = viewModel::openAudioEditor,
                            onSwapThumbnail = viewModel::swapCurrentAudioThumbnail,
                            onTapToggleBars = viewModel::toggleBarsVisibility
                        )
                    }
                    1 -> {
                        TrackListPanel(
                            tracks = state.audios,
                            audioState = state.audioState,
                            collectionsByFileId = state.membershipsByFileId,
                            selectedIds = st.listSelectedIds,
                            sideMargin = listSideMarginDp,
                            onPlayTrack = viewModel::playAudioTrackAt,
                            onOpenNowPlaying = viewModel::openNowPlayingForTrack,
                            onToggleSelect = viewModel::toggleListSelection,
                            onSelectAll = { viewModel.selectAllInList(state.audios.map { it.id }) },
                            onSelectRange = { viewModel.selectRangeInList(state.audios.map { it.id }) },
                            onClearSelection = viewModel::clearListSelection,
                            onOpenFileManager = viewModel::openFileManager,
                            onBack = { viewModel.switchToMode("IMAGE") }
                        )
                    }
                    else -> {
                        FileManagerPanel(
                            state = fmState,
                            settings = settings,
                            onNavigateToDir = viewModel::fmNavigateTo,
                            onNavigateUp = viewModel::fmNavigateUp,
                            onOpenFile = viewModel::fmOpenFile,
                            onLoadCurrentFolderIntoPlayer = viewModel::fmLoadCurrentFolderIntoPlayer,
                            onSearchChange = viewModel::fmSetSearch,
                            onTypeFilterChange = viewModel::fmSetTypeFilter,
                            onToggleGridView = { viewModel.updateSettings { it.copy(fmGridView = !it.fmGridView) } },
                            onUpdateSettings = viewModel::updateSettings,
                            onUpdateSort = { mode, desc, hidden ->
                                viewModel.updateSettings { it.copy(fmSortMode = mode, fmSortDescending = desc, fmShowHidden = hidden) }
                            },
                            onToggleBookmarkCurrentDir = viewModel::fmToggleBookmarkCurrentDir,
                            onToggleSelect = viewModel::fmToggleSelect,
                            onSelectAll = viewModel::fmSelectAll,
                            onSelectRange = viewModel::fmSelectRange,
                            onInvertSelection = viewModel::fmInvertSelection,
                            onSelectSameType = viewModel::fmSelectSameType,
                            onToggleDragSelect = viewModel::fmToggleDragSelect,
                            onLongPressRangeInPane = viewModel::fmLongPressRangeTo,
                            onSetPathSelectedInPane = viewModel::fmSetPathSelectedInPane,
                            onClearSelection = viewModel::fmClearSelection,
                            onHistoryBack = viewModel::fmHistoryBack,
                            onHistoryForward = viewModel::fmHistoryForward,
                            onNewTab = { viewModel.fmNewTab(openDashboard = true) },
                            onSelectTab = viewModel::fmSelectTab,
                            onCloseTab = viewModel::fmCloseTab,
                            onToggleDashboard = viewModel::fmToggleDashboard,
                            onOpenDashboardCategory = viewModel::fmOpenDashboardCategory,
                            onToggleDeepSearch = viewModel::fmToggleDeepSearch,
                            onSetMinSizeBytes = viewModel::fmSetMinSizeBytes,
                            onSetMaxAgeDays = viewModel::fmSetMaxAgeDays,
                            onResetSearchFilters = viewModel::fmResetSearchFilters,
                            onResolveConflict = viewModel::fmResolveConflict,
                            onCancelConflict = viewModel::fmCancelConflict,
                            onOpenZipBrowser = viewModel::fmOpenZipBrowser,
                            onZipBrowserNavigate = viewModel::fmZipBrowserNavigate,
                            onZipBrowserToggleSelect = viewModel::fmZipBrowserToggleSelect,
                            onZipBrowserSelectAllVisible = viewModel::fmZipBrowserSelectAllInPrefix,
                            onZipBrowserExtractSelected = viewModel::fmZipBrowserExtractSelected,
                            onZipBrowserExtractAll = viewModel::fmZipBrowserExtractAll,
                            onCloseZipBrowser = viewModel::fmCloseZipBrowser,
                            onOpenPropertiesInspector = { viewModel.fmOpenPropertiesInspector() },
                            onComputeInspectorChecksums = viewModel::fmComputeInspectorChecksums,
                            onClosePropertiesInspector = viewModel::fmClosePropertiesInspector,
                            onCopyStatus = viewModel::showStatus,
                            onCopySelected = viewModel::fmCopySelected,
                            onCutSelected = viewModel::fmCutSelected,
                            onPasteHere = viewModel::fmPasteHere,
                            onClearClipboard = viewModel::fmClearClipboard,
                            onDeleteSelected = viewModel::fmDeleteSelected,
                            onRestoreSelectedFromTrash = viewModel::fmRestoreSelectedFromTrash,
                            onEmptyTrash = viewModel::fmEmptyTrash,
                            onRenameSelected = viewModel::fmRename,
                            onBatchRenameSelected = viewModel::fmBatchRenameSelected,
                            onCreateFolder = viewModel::fmCreateFolder,
                            onCreateNewFile = viewModel::fmCreateNewFile,
                            onConvertM3uToCopies = viewModel::fmConvertM3uToCopies,
                            onRepairM3uFile = viewModel::fmRepairM3uFile,
                            onRunGlobalAutoRepair = viewModel::runGlobalAutoSourceRepair,
                            onZipSelected = viewModel::fmZipSelected,
                            onUnzipFile = viewModel::fmUnzipFile,
                            onOpenStorageAndDuplicates = viewModel::openStorageAndDuplicatesTool,
                            onOpenInMdEditor = viewModel::openDiskFileInMdWorkspace,
                            onSetActivePane = viewModel::fmSetActivePane,
                            onNavigateToDirInPane = { pane, dir -> viewModel.fmNavigateToInPane(pane, dir) },
                            onNavigateUpInPane = viewModel::fmNavigateUpInPane,
                            onToggleSelectInPane = viewModel::fmToggleSelectInPane,
                            onCopyAcrossPanes = viewModel::fmCopyAcrossPanes,
                            onMoveAcrossPanes = viewModel::fmMoveAcrossPanes,
                            onSwapPanes = viewModel::fmSwapPanes,
                            onSyncOtherPane = viewModel::fmSyncOtherPane,
                            onShareFile = { file ->
                                viewModel.buildShareIntent(file)?.let { intent ->
                                    runCatching { context.startActivity(android.content.Intent.createChooser(intent, "Teilen")) }
                                }
                            },
                            onImportPhotoVideo = {
                                pickVisualMediaLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            },
                            onImportDocuments = {
                                openDocumentsLauncher.launch(arrayOf("audio/*", "video/*", "image/*", "text/*", "application/json"))
                            },
                            onImportFolderTree = { openFolderTreeLauncher.launch(null) },
                            onBack = viewModel::openAudioTrackList
                        )
                    }
                }
            }

            HybridContext.DECK -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(bottom = 116.dp)
                ) {
                    SwipeDeckScreen(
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
                        onOpenSwipeConfig = { viewModel.setSwipeBindingDialogVisible(true) },
                        onOpenCreateCollection = { viewModel.setCreateCollectionDialogVisible(true) },
                        onImportFilesClick = {
                            openDocumentsLauncher.launch(arrayOf("audio/*", "video/*", "image/*", "text/*", "application/json"))
                        },
                        onToggleAudio = viewModel::toggleAudioPlayback,
                        onSeekAudio = viewModel::seekAudio
                    )
                }
            }

            HybridContext.STUDIO -> {
                MultiTrackStudioScreen(
                    project = studioProject,
                    canUndo = studioHistoryFlags.first,
                    canRedo = studioHistoryFlags.second,
                    isExporting = studioExporting,
                    allFiles = state.allFiles,
                    collections = state.collections,
                    filesByCollectionId = state.filesByCollectionId,
                    savedProjectFiles = studioSavedProjectFiles,
                    onInsertFile = viewModel::studioInsertFile,
                    onInsertQuickText = viewModel::studioInsertQuickText,
                    onAddTrack = viewModel::studioAddTrack,
                    onRemoveTrack = viewModel::studioRemoveTrack,
                    onToggleTrackMute = viewModel::studioToggleTrackMute,
                    onToggleTrackHidden = viewModel::studioToggleTrackHidden,
                    onToggleTrackLock = viewModel::studioToggleTrackLock,
                    onToggleTrackSolo = viewModel::studioToggleTrackSolo,
                    onApplyAutoDucking = viewModel::studioApplyAutoDucking,
                    onSplitClip = viewModel::studioSplitClip,
                    onDuplicateClip = viewModel::studioDuplicateClip,
                    onDeleteClip = viewModel::studioDeleteClip,
                    onMoveClip = viewModel::studioMoveClip,
                    onMoveClipWithSnap = viewModel::studioMoveClipWithSnap,
                    onTrimClip = viewModel::studioTrimClip,
                    onUpdateClip = viewModel::studioUpdateClip,
                    onRenameProject = viewModel::studioRenameProject,
                    onUndo = viewModel::studioUndo,
                    onRedo = viewModel::studioRedo,
                    onSaveProject = viewModel::studioSaveProject,
                    onLoadProjectFile = viewModel::studioLoadProjectFile,
                    onNewProject = viewModel::studioCreateNewProject,
                    onExportAudioMix = viewModel::studioExportAudioMix,
                    onExportCompositeFrame = viewModel::studioExportCompositeFrame,
                    onImportFiles = {
                        openDocumentsLauncher.launch(arrayOf("audio/*", "video/*", "image/*", "text/*", "application/json"))
                    },
                    onBack = { viewModel.switchToMode("IMAGE") }
                )
            }
        }

        // =====================================================================
        // 2. TRANSPARENT TEXT OVERLAY (Einheit B — over running Image / Video!)
        // =====================================================================
        if (st.textOverlayOpen && !isInSpecialOverlay) {
            if (st.textListOpen) {
                MediaListPanel(
                    mediaType = MediaType.TEXT,
                    items = state.texts,
                    activeIndex = st.textIndex,
                    collectionsByFileId = state.membershipsByFileId,
                    selectedIds = st.listSelectedIds,
                    sideMargin = listSideMarginDp,
                    onSelectItem = viewModel::selectTextAt,
                    onToggleSelect = viewModel::toggleListSelection,
                    onSelectAll = { viewModel.selectAllInList(state.texts.map { it.id }) },
                    onSelectRange = { viewModel.selectRangeInList(state.texts.map { it.id }) },
                    onClearSelection = viewModel::clearListSelection,
                    onCreateNewNote = { viewModel.setCreateTextDialogVisible(true) },
                    onBack = { viewModel.onTopBarSwipeUp() }
                )
            } else {
                val txtCounter = if (state.texts.isNotEmpty()) "${st.textIndex + 1}/${state.texts.size}" else "0/0"
                TransparentTextOverlay(
                    textFile = state.currentText,
                    indexLabel = txtCounter,
                    settings = settings,
                    onEditClick = viewModel::openTextEditor,
                    onOpenTextList = viewModel::openTextList,
                    onCloseOverlay = viewModel::closeTextOverlay
                )
            }
        }

        // =====================================================================
        // 3. GLOBAL VERTICAL TEXT EDGE STRIPS (Left & Right Middle — NOT Corners)
        // =====================================================================
        if (!isInSpecialOverlay && !st.isZoomed && st.context != HybridContext.DECK) {
            TextEdgeStrip(
                isRightEdge = false,
                textOverlayOpen = st.textOverlayOpen,
                twoFingerEnabled = settings.textTwoFingerListGesture,
                excludeSystemGesture = settings.blockSystemBackEdge,
                swipeThresholdPx = settings.swipeThresholdPx.toFloat(),
                onVerticalSwipeUp = viewModel::onEdgeSwipeUp,
                onVerticalSwipeDown = viewModel::onEdgeSwipeDown,
                onTwoFingerList = viewModel::openTextList,
                onEdgeInward = viewModel::onEdgeInwardStep,
                onEdgeBackClose = viewModel::closeTextOverlay,
                modifier = Modifier.align(Alignment.CenterStart)
            )
            TextEdgeStrip(
                isRightEdge = true,
                textOverlayOpen = st.textOverlayOpen,
                twoFingerEnabled = settings.textTwoFingerListGesture,
                excludeSystemGesture = settings.blockSystemBackEdge,
                swipeThresholdPx = settings.swipeThresholdPx.toFloat(),
                onVerticalSwipeUp = viewModel::onEdgeSwipeUp,
                onVerticalSwipeDown = viewModel::onEdgeSwipeDown,
                onTwoFingerList = viewModel::openTextList,
                onEdgeInward = viewModel::onEdgeInwardStep,
                onEdgeBackClose = viewModel::closeTextOverlay,
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }

        // =====================================================================
        // GRANULAR AUTO-HIDE STATE (Per-Target Visibility + Smooth Idle Opacity)
        // =====================================================================
        val isIdleLevel0 = settings.autoHideEnabled && !st.barsVisible &&
            st.level == 0 && !st.textOverlayOpen && st.context != HybridContext.DECK
        val idleVanish = settings.autoHideIdleOpacity <= 0.02f

        val playerBarsIdle = isIdleLevel0 && settings.autoHidePlayerBars
        val floatingIdle = isIdleLevel0 && settings.autoHideFloatingButtons
        val switcherIdle = isIdleLevel0 && settings.autoHideModeSwitcher

        val playerBarsAlpha by animateFloatAsState(
            targetValue = if (playerBarsIdle) settings.autoHideIdleOpacity else 1f,
            animationSpec = tween(260),
            label = "bars_idle_alpha"
        )
        val floatingAlpha by animateFloatAsState(
            targetValue = if (floatingIdle) settings.autoHideIdleOpacity else 1f,
            animationSpec = tween(260),
            label = "floating_idle_alpha"
        )
        val switcherAlpha by animateFloatAsState(
            targetValue = if (switcherIdle) settings.autoHideIdleOpacity else 1f,
            animationSpec = tween(260),
            label = "switcher_idle_alpha"
        )

        // =====================================================================
        // 4. TOP CONTEXT BAR (Bild / Video / Text — respects autoHidePlayerBars)
        // =====================================================================
        val showTopBar = !isInSpecialOverlay && !st.isZoomed &&
            (!playerBarsIdle || !idleVanish) &&
            ((st.context == HybridContext.IMAGE || st.context == HybridContext.VIDEO) && st.level == 0 ||
                (st.textOverlayOpen && !st.textListOpen))

        AnimatedVisibility(
            visible = showTopBar,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .alpha(playerBarsAlpha)
        ) {
            val activeTopType = when {
                st.textOverlayOpen -> MediaType.TEXT
                st.context == HybridContext.VIDEO -> MediaType.VIDEO
                else -> MediaType.IMAGE
            }
            val topTitle = when (activeTopType) {
                MediaType.TEXT -> state.currentText?.name ?: "Text"
                MediaType.VIDEO -> state.currentVideo?.name ?: "Video"
                else -> state.currentImage?.name ?: "Bild"
            }
            val topCounter = when (activeTopType) {
                MediaType.TEXT -> if (state.texts.isNotEmpty()) "${st.textIndex + 1}/${state.texts.size}" else "0/0"
                MediaType.VIDEO -> if (state.videos.isNotEmpty()) "${st.videoIndex + 1}/${state.videos.size}" else "0/0"
                else -> if (state.images.isNotEmpty()) "${st.imageIndex + 1}/${state.images.size}" else "0/0"
            }
            MediaTopBar(
                mediaType = activeTopType,
                title = topTitle,
                counterLabel = topCounter,
                settings = settings,
                slideshowRunning = st.slideshowRunning,
                onToggleSlideshow = viewModel::toggleSlideshow,
                videoPlaying = st.videoPlaying,
                videoMuted = st.videoMuted,
                videoLooping = st.videoLooping,
                videoPosMs = st.videoPosMs,
                videoDurMs = st.videoDurMs,
                onToggleVideoPlay = viewModel::toggleVideoPlay,
                onToggleVideoMute = viewModel::toggleVideoMute,
                onToggleVideoLoop = viewModel::toggleVideoLoop,
                onSeekVideo = viewModel::requestVideoSeek,
                onPrev = {
                    when (activeTopType) {
                        MediaType.TEXT -> viewModel.prevText()
                        MediaType.VIDEO -> viewModel.prevVideo()
                        else -> viewModel.prevImage()
                    }
                },
                onNext = {
                    when (activeTopType) {
                        MediaType.TEXT -> viewModel.nextText()
                        MediaType.VIDEO -> viewModel.nextVideo()
                        else -> viewModel.nextImage()
                    }
                },
                onOpenList = viewModel::openMediaListForCurrent,
                onOpenEditor = viewModel::openEditorForCurrent,
                onCloseTextOverlay = viewModel::closeTextOverlay,
                onSwipeDown = viewModel::onTopBarSwipeDown,
                onSwipeUp = viewModel::onTopBarSwipeUp,
                onHoldSettings = { viewModel.openSettings(SettingsAnchor.PLAYER_BARS) },
                onUserInteraction = viewModel::notifyUserInteraction,
                onTapTitleRename = viewModel::openQuickRenameForCurrent,
                onOpenContextMenu = { viewModel.openContextMenuForCurrent() }
            )
        }

        // =====================================================================
        // 5. TIKTOK-STYLE FLOATING PLAYLIST BUTTONS STACK (Right Edge + Aura)
        // =====================================================================
        val showFloatingPlaylists = !isInSpecialOverlay && !st.isZoomed && st.context != HybridContext.DECK &&
            (!floatingIdle || !idleVanish)

        val activeMediumCols = state.activeMediumForFloating?.let { m ->
            state.membershipsByFileId[m.id].orEmpty().map { it.id }.toSet()
        }.orEmpty()

        AnimatedVisibility(
            visible = showFloatingPlaylists,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 6.dp)
                .alpha(floatingAlpha)
        ) {
            FloatingPlaylistBar(
                playlists = state.collections,
                activeMediumCollectionIds = activeMediumCols,
                selectedCount = if (st.level >= 1 || st.textListOpen) st.listSelectedIds.size else 0,
                settings = settings,
                onPlaylistTap = viewModel::onFloatingPlaylistTapped,
                onAddFloatingButton = { viewModel.setCreateCollectionDialogVisible(true) },
                onHoldForSettings = { viewModel.openSettings(SettingsAnchor.PLAYLISTS) },
                onOffsetSaved = viewModel::saveFloatingPlaylistOffset,
                onUserInteraction = viewModel::notifyUserInteraction
            )
        }

        // =====================================================================
        // 6. OPTIONAL FLOATING MODE SWITCHER (Left Edge, draggable)
        // =====================================================================
        val showSwitcher = settings.showMediaSwitcherBar && !isInSpecialOverlay && !st.isZoomed &&
            (!switcherIdle || !idleVanish)

        val switcherActiveKey = when {
            st.settingsOpen -> "SETTINGS"
            st.textEditorOpen -> "MD"
            st.context == HybridContext.STUDIO -> "STUDIO"
            st.context == HybridContext.AUDIO && st.level == 2 -> "FILES"
            st.textOverlayOpen -> "TEXT"
            st.context == HybridContext.VIDEO -> "VIDEO"
            st.context == HybridContext.AUDIO -> "AUDIO"
            st.context == HybridContext.DECK -> "DECK"
            else -> "IMAGE"
        }

        AnimatedVisibility(
            visible = showSwitcher,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 10.dp)
                .alpha(switcherAlpha)
        ) {
            FloatingModeSwitcher(
                activeMode = switcherActiveKey,
                savedOffsetX = settings.switcherOffsetX,
                savedOffsetY = settings.switcherOffsetY,
                locked = settings.floatingButtonsLocked,
                snapToGrid = settings.floatingSnapToGrid,
                showDragNameBadge = settings.showDragNameBadge,
                onSelectMode = viewModel::switchToMode,
                onOffsetSaved = viewModel::saveSwitcherOffset,
                onUserInteraction = viewModel::notifyUserInteraction
            )
        }

        // =====================================================================
        // 7. PERMANENT BOTTOM MUSIC PLAYER BAR (Always reachable!)
        // =====================================================================
        val showMusicBar = !isInSpecialOverlay && !st.isZoomed &&
            (!playerBarsIdle || !idleVanish)

        AnimatedVisibility(
            visible = showMusicBar,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .alpha(playerBarsAlpha)
        ) {
            MusicPlayerBar(
                audioState = state.audioState,
                settings = settings,
                onTogglePlay = viewModel::toggleAudioPlayPause,
                onPrevTrack = viewModel::prevAudioTrack,
                onNextTrack = viewModel::nextAudioTrack,
                onSeek = viewModel::seekAudioGlobal,
                onToggleShuffle = viewModel::toggleAudioShuffle,
                onToggleRepeatOne = viewModel::toggleAudioRepeatOne,
                onVolumeChange = viewModel::setAudioVolume,
                onSwipeUp = viewModel::onMusicBarSwipeUp,
                onSwipeDown = viewModel::onMusicBarSwipeDown,
                onHoldSettings = { viewModel.openSettings(SettingsAnchor.PLAYER_BARS) },
                onUserInteraction = viewModel::notifyUserInteraction,
                onOpenSettingsClick = if (st.context == HybridContext.AUDIO && st.level == 2) {
                    { viewModel.openSettings(SettingsAnchor.TOP) }
                } else null
            )
        }

        // =====================================================================
        // 8. FULLSCREEN OVERLAYS: AUDIO EDITOR / TEXT EDITOR / SETTINGS / PLAYLISTS
        // =====================================================================
        if (st.audioEditorOpen) {
            state.currentAudio?.let { track ->
                PrecisionTrimEditorPanel(
                    media = track,
                    audioState = state.audioState,
                    isSaving = st.isEditorSaving,
                    onAudioTogglePlay = viewModel::toggleAudioPlayPause,
                    onAudioSeek = viewModel::seekAudioGlobal,
                    onSaveAudioTrim = viewModel::saveTrimmedAudioCopy,
                    onSaveVideoTrim = viewModel::saveTrimmedVideoCopy,
                    onSplitAtPlayhead = { splitMs -> viewModel.splitCurrentMediaAtPlayhead(isAudio = true, splitMs = splitMs) },
                    onClose = viewModel::closeAudioEditor
                )
            }
        }

        if (st.textEditorOpen) {
            val openTabs = mdOpenTabIds.mapNotNull { tabId ->
                state.texts.firstOrNull { it.id == tabId }
            }
            MarkdownWorkspaceScreen(
                openTabs = openTabs,
                activeTabId = mdActiveTabId,
                allTextFiles = state.texts,
                onSelectTab = viewModel::selectMdTab,
                onCloseTab = viewModel::closeMdTab,
                onOpenExistingFile = viewModel::openFileInMdWorkspace,
                onCreateNewNote = viewModel::createMdNoteInWorkspace,
                onSaveTab = viewModel::saveMdTabContent,
                onOpenOrCreateWikiLink = viewModel::openOrCreateWikiLink,
                onOpenExplorer = {
                    viewModel.closeTextEditor()
                    viewModel.openFileManager()
                },
                onClose = viewModel::closeTextEditor
            )
        }

        if (st.settingsOpen && !st.playlistManagerOpen) {
            SettingsScreen(
                settings = settings,
                anchor = st.settingsAnchor,
                onUpdateSettings = viewModel::updateSettings,
                onOpenPlaylistManager = viewModel::openPlaylistManager,
                onResetFloatingPositions = viewModel::resetAllFloatingButtonPositions,
                onRunGlobalAutoRepair = viewModel::runGlobalAutoSourceRepair,
                onExportProfileJson = { exportProfileLauncher.launch("swipedeck_profil.json") },
                onImportProfileJson = { importProfileLauncher.launch(arrayOf("application/json", "text/plain")) },
                onBack = viewModel::closeSettings
            )
        }

        if (st.playlistManagerOpen) {
            PlaylistManagerPanel(
                playlists = state.collections,
                mediaThumbnails = state.images + state.videos,
                settings = settings,
                onSaveButtonDraft = viewModel::saveFloatingButtonDraft,
                onToggleFloating = viewModel::togglePlaylistFloating,
                onChangeAction = viewModel::updatePlaylistAction,
                onUpdateFolder = viewModel::updatePlaylistFolder,
                onUpdateColor = viewModel::updatePlaylistColor,
                onConvertPlaylistToCopies = viewModel::convertPlaylistCollectionToCopies,
                onRunGlobalAutoRepair = viewModel::runGlobalAutoSourceRepair,
                onDeletePlaylist = viewModel::deletePlaylistById,
                onBack = viewModel::closePlaylistManager
            )
        }

        // =====================================================================
        // 8b. TWO-FINGER / RIGHT-CLICK CONTEXT MENU OVERLAY
        // =====================================================================
        val ctxAssignedIds = contextMenuRequest?.file?.let { f ->
            state.membershipsByFileId[f.id].orEmpty().map { it.id }.toSet()
        }.orEmpty()

        FileContextDropdownOverlay(
            request = contextMenuRequest,
            settings = settings,
            collections = state.collections,
            assignedCollectionIds = ctxAssignedIds,
            onDismiss = viewModel::dismissContextMenu,
            onRenameFiles = viewModel::openRenameForFiles,
            onEditMetadataTags = viewModel::openMetadataDialogForFiles,
            onConfigureContextMenu = { viewModel.openSettings(SettingsAnchor.CONTEXT_MENU) },
            onAssignCollection = viewModel::contextAssignFilesToCollection,
            onJumpToFolder = viewModel::jumpToFileFolderInExplorer,
            onOpenInEditor = viewModel::openFileInMatchingEditor,
            onOpenLinkedNote = viewModel::openOrCreateLinkedNoteForMedia,
            onInsertIntoStudio = viewModel::insertFileIntoStudioAndOpen,
            onDuplicateFile = viewModel::duplicateFileInLibrary,
            onToggleStar = { file ->
                if (file.id > 0L) {
                    viewModel.toggleStar(file)
                    viewModel.showStatus(if (file.isStarred) "Favorit entfernt" else "Als Favorit markiert ★")
                }
            },
            onCopyNameOrPath = { file, copyPath ->
                val text = if (copyPath) file.folderPath.ifBlank { file.uriString } else file.name
                clipboardManager.setText(AnnotatedString(text))
                viewModel.showStatus(if (copyPath) "Pfad kopiert" else "Dateiname kopiert: ${file.name}")
            },
            onShareFile = { file ->
                val shareIntent = viewModel.buildShareIntentForMedia(file)
                if (shareIntent != null) {
                    runCatching {
                        context.startActivity(Intent.createChooser(shareIntent, "Teilen: ${file.name}"))
                    }.onFailure {
                        viewModel.showStatus("Teilen fehlgeschlagen")
                    }
                } else {
                    viewModel.showStatus("Datei liegt nicht lokal zum Teilen vor")
                }
            },
            onShowProperties = viewModel::openPropertiesForMediaFile,
            onDeleteOrTrash = viewModel::trashOrDeleteMediaFiles
        )

        // =====================================================================
        // 9. VISIBLE TOAST / STATUS PILL OVERLAY
        // =====================================================================
        AnimatedVisibility(
            visible = state.statusMessage != null,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(99.dp),
                color = Color(0xFF141A29).copy(alpha = 0.96f),
                shadowElevation = 10.dp
            ) {
                Text(
                    text = state.statusMessage.orEmpty(),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp)
                )
            }
        }
    }

    // =========================================================================
    // 10. DIALOGS (Z1 First Assign, Z4 Confirm Delete Copy, Deck Dialogs)
    // =========================================================================
    st.pendingFirstAssign?.let { pending ->
        FirstAssignActionDialog(
            playlist = pending.playlist,
            itemCount = pending.fileIds.size,
            onSelectAction = viewModel::confirmFirstAssignAction,
            onDismiss = viewModel::dismissFirstAssignDialog
        )
    }

    st.pendingDeleteCopy?.let { pending ->
        ConfirmDeleteCopyDialog(
            fileName = pending.file.name,
            playlistName = pending.playlist.name,
            onKeepCopy = { viewModel.confirmUnassignDeleteCopy(deleteCopy = false) },
            onDeleteCopy = { viewModel.confirmUnassignDeleteCopy(deleteCopy = true) },
            onDismiss = viewModel::dismissDeleteCopyDialog
        )
    }

    if (state.showCreateCollectionDialog) {
        FloatingButtonDesignerDialog(
            initialCollection = null,
            mediaThumbnails = state.images + state.videos,
            onDismiss = { viewModel.setCreateCollectionDialogVisible(false) },
            onConfirm = { draft ->
                viewModel.saveFloatingButtonDraft(draft)
                viewModel.setCreateCollectionDialogVisible(false)
            }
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

    state.previewFile?.let { file ->
        FilePreviewDialog(
            file = file,
            allCollections = state.collections,
            assignedCollections = state.membershipsByFileId[file.id].orEmpty(),
            audioState = state.audioState,
            onDismiss = { viewModel.openPreview(null) },
            onToggleAudio = { viewModel.toggleAudioPlayback(file) },
            onSeekAudio = { pos -> viewModel.seekAudio(file.id, pos) },
            onAssignToCollection = { col -> viewModel.assignFilesToFloatingCollection(listOf(file.id), col) },
            onRemoveFromCollection = { colId -> viewModel.removeFileFromCollection(colId, file.id) },
            onToggleStar = { viewModel.toggleStar(file) },
            onSaveText = { updated -> viewModel.saveTextDocument(file, updated) },
            onRenameFile = { newName -> viewModel.renameFile(file, newName) },
            onDeleteFile = { viewModel.deleteFile(file) }
        )
    }

    recoveryReport?.let { report ->
        SourceRecoveryReportDialog(
            report = report,
            onOpenOutputFolder = { dir -> viewModel.openFolderInExplorer(dir) },
            onDismiss = viewModel::dismissRecoveryReport
        )
    }

    if (toolsDialogOpen) {
        StorageAndDuplicatesDialog(
            breakdown = storageBreakdown,
            duplicates = duplicateGroups,
            isLoading = toolsLoading,
            onRefresh = viewModel::refreshStorageAndDuplicatesTool,
            onMoveDuplicatesToTrash = viewModel::fmMoveDuplicatesToTrash,
            onOpenFile = { file -> viewModel.fmOpenFile(file) },
            onDismiss = viewModel::closeStorageAndDuplicatesTool
        )
    }

    quickRenameTarget?.let { targetFile ->
        QuickRenameAndAssignDialog(
            file = targetFile,
            collections = state.collections,
            recentPrefixes = recentRenamePrefixes,
            onConfirmRenameOnly = { newName ->
                viewModel.confirmQuickRename(targetFile, newName, assignTarget = null)
            },
            onConfirmRenameAndAssign = { newName, collection ->
                viewModel.confirmQuickRename(targetFile, newName, assignTarget = collection)
            },
            onDismiss = viewModel::dismissQuickRename
        )
    }

    if (batchRenameTargets.isNotEmpty()) {
        BatchRenameFilesDialog(
            files = batchRenameTargets,
            onConfirm = { prefix, suffix, findText, replaceText, addCounter ->
                viewModel.confirmBatchRename(
                    files = batchRenameTargets,
                    prefix = prefix,
                    suffix = suffix,
                    findText = findText,
                    replaceText = replaceText,
                    addCounter = addCounter
                )
            },
            onDismiss = viewModel::dismissBatchRename
        )
    }

    if (metadataDialogTargets.isNotEmpty()) {
        FileMetadataTagsDialog(
            files = metadataDialogTargets,
            librarySuggestions = allLibraryHashtags,
            onConfirm = { tags, tagMode, noteText, noteMode, ratingOverride, writeIntoDiskFiles ->
                viewModel.applyMetadataToFiles(
                    files = metadataDialogTargets,
                    tags = tags,
                    tagMode = tagMode,
                    noteText = noteText,
                    noteMode = noteMode,
                    ratingOverride = ratingOverride,
                    writeIntoDiskFiles = writeIntoDiskFiles
                )
            },
            onDismiss = viewModel::dismissMetadataDialog
        )
    }
}
