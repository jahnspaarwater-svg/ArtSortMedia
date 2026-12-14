package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppSettings
import com.example.data.AssignmentAction
import com.example.data.BatchNoteMode
import com.example.data.BatchTagMode
import com.example.data.CadProject
import com.example.data.CadShapeEngine
import com.example.data.CadShapeItem
import com.example.data.QrColorEngine
import com.example.data.QrHistoryEntry
import com.example.data.CollectionKind
import com.example.data.CollectionWithCount
import com.example.data.DeckViewMode
import com.example.data.DeviceLibraryEngine
import com.example.data.DuplicateGroup
import com.example.data.EditFilter
import com.example.data.EverydayHubTab
import com.example.data.EverydayToolsEngine
import com.example.data.EverydayToolsState
import com.example.data.ExplorerSortOrder
import com.example.data.FileMetadataEngine
import com.example.data.FileOperations
import com.example.data.ShoppingItem
import com.example.data.ImageEditOptions
import com.example.data.InfinityCanvasEngine
import com.example.data.InfinityCanvasProject
import com.example.data.MediaCollectionEntity
import com.example.media.AudioSpatialToolboxEngine
import com.example.media.SpatialConfig
import com.example.data.MediaFileEntity
import com.example.data.MediaRepository
import com.example.data.MediaType
import com.example.data.MultiTrackEngine
import com.example.data.SettingsAnchor
import com.example.data.SettingsRepository
import com.example.data.SourceRecoveryReport
import com.example.data.StorageBreakdown
import com.example.data.StudioClip
import com.example.data.StudioProject
import com.example.data.SwipeBindingEntity
import com.example.data.SwipeDeckDatabase
import com.example.data.SwipeDirection
import com.example.data.RecipeDocument
import com.example.data.RecipeNutritionEngine
import com.example.data.TrackType
import com.example.data.WebCanvasBlock
import com.example.data.WebCanvasBlockType
import com.example.data.WebCanvasDocument
import com.example.data.WebCanvasEngine
import com.example.data.WeeklyFoodPrepPlan
import com.example.data.WorkspaceToolsEngine
import androidx.compose.ui.geometry.Offset
import com.example.media.AppMemoryModule
import com.example.media.AudioPlaybackState
import com.example.media.AudioPlayerController
import com.example.media.KitchenTimerAlarmState
import com.example.media.KitchenTimerAndAlarmEngine
import com.example.media.MemoryReleaseController
import com.example.media.PlaybackNotificationHelper
import com.example.media.QuickCameraCaptureHelper
import com.example.media.RamTelemetryState
import com.example.media.VoiceMemoRecorder
import com.example.media.VoiceMemoRecordingState
import com.example.ui.components.ActiveContextMenuRequest
import com.example.ui.components.DashboardRecentItem
import com.example.ui.components.FloatingButtonDraft
import com.example.ui.components.PlaylistToCopiesOptions
import com.example.ui.screens.AudioTrimOptions
import com.example.ui.screens.ClipboardState
import com.example.ui.screens.ExplorerTab
import com.example.ui.screens.FileManagerUiState
import com.example.ui.screens.KitchenStudioTab
import com.example.ui.screens.PendingFileConflict
import com.example.ui.screens.PropertiesInspectorState
import com.example.ui.screens.VideoTrimOptions
import com.example.ui.screens.ZipBrowserState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class MainTab { SWIPE, EXPLORER, COLLECTIONS }

enum class HybridContext {
    IMAGE,
    VIDEO,
    AUDIO,
    DECK, // Optional 4x Parallel Tinder Sortier-Deck
    STUDIO // Multi-Spur Studio Timeline (Video/Bild/Audio/Text)
}

data class PendingFirstAssign(
    val playlist: MediaCollectionEntity,
    val fileIds: List<Long>
)

data class PendingDeleteCopy(
    val playlist: MediaCollectionEntity,
    val file: MediaFileEntity
)

data class WebCanvasReturnSession(
    val canvasId: String,
    val editingBlockId: String? = null,
    val fromVideoStudio: Boolean = false
)

data class StageReturnTarget(
    val context: HybridContext = HybridContext.IMAGE,
    val level: Int = 0,
    val textOverlayOpen: Boolean = false,
    val textListOpen: Boolean = false
)

data class HybridStageState(
    val context: HybridContext = HybridContext.IMAGE,
    val level: Int = 0, // 0=Viewer/NowPlaying, 1=List, 2=Editor(Image/Video) or FileManager(Audio)
    val imageIndex: Int = 0,
    val videoIndex: Int = 0,
    val textIndex: Int = 0,
    val textOverlayOpen: Boolean = false,
    val textListOpen: Boolean = false,
    val textEditorOpen: Boolean = false,
    val audioEditorOpen: Boolean = false,
    val settingsOpen: Boolean = false,
    val settingsAnchor: SettingsAnchor = SettingsAnchor.TOP,
    val playlistManagerOpen: Boolean = false,
    val barsVisible: Boolean = true,
    val isZoomed: Boolean = false,
    val slideshowRunning: Boolean = false,
    val videoPlaying: Boolean = true,
    val videoMuted: Boolean = false,
    val videoLooping: Boolean = true,
    val videoPosMs: Long = 0L,
    val videoDurMs: Long = 12_000L,
    val videoSeekRequestMs: Long? = null,
    val listSelectedIds: Set<Long> = emptySet(),
    val isEditorSaving: Boolean = false,
    val pendingFirstAssign: PendingFirstAssign? = null,
    val pendingDeleteCopy: PendingDeleteCopy? = null,
    val interactionNonce: Long = 0L
)

data class SwipeDeckUiState(
    val activeTab: MainTab = MainTab.SWIPE,
    val isDarkTheme: Boolean = true,
    val deckViewMode: DeckViewMode = DeckViewMode.PARALLEL,
    val focusMediaFilter: MediaType? = null,
    val allFiles: List<MediaFileEntity> = emptyList(),
    val images: List<MediaFileEntity> = emptyList(),
    val videos: List<MediaFileEntity> = emptyList(),
    val audios: List<MediaFileEntity> = emptyList(),
    val texts: List<MediaFileEntity> = emptyList(),
    val unsortedFiles: List<MediaFileEntity> = emptyList(),
    val unsortedByType: Map<MediaType, List<MediaFileEntity>> = emptyMap(),
    val collections: List<CollectionWithCount> = emptyList(),
    val floatingCollections: List<CollectionWithCount> = emptyList(),
    val membershipsByFileId: Map<Long, List<MediaCollectionEntity>> = emptyMap(),
    val filesByCollectionId: Map<Long, List<MediaFileEntity>> = emptyMap(),
    val swipeBindings: Map<SwipeDirection, SwipeBindingEntity> = emptyMap(),
    val undoStackSize: Int = 0,
    val parallelSelectedIds: Set<Long> = emptySet(),
    val explorerSearchQuery: String = "",
    val explorerMediaFilter: MediaType? = null,
    val explorerFolderFilter: String? = null,
    val explorerSortOrder: ExplorerSortOrder = ExplorerSortOrder.DATE_DESC,
    val explorerShowOnlyUnsorted: Boolean = false,
    val explorerSelectedIds: Set<Long> = emptySet(),
    val selectedCollectionDetailId: Long? = null,
    val previewFileId: Long? = null,
    val showCreateCollectionDialog: Boolean = false,
    val showSwipeBindingDialog: Boolean = false,
    val showCreateTextDialog: Boolean = false,
    val statusMessage: String? = null,
    val audioState: AudioPlaybackState = AudioPlaybackState(),
    val stage: HybridStageState = HybridStageState()
) {
    val previewFile: MediaFileEntity?
        get() = previewFileId?.let { id -> allFiles.firstOrNull { it.id == id } }

    val focusDeckQueue: List<MediaFileEntity>
        get() = if (focusMediaFilter == null) unsortedFiles
        else unsortedFiles.filter { it.mediaType == focusMediaFilter }

    val currentImage: MediaFileEntity?
        get() = images.getOrNull(stage.imageIndex.coerceIn(0, (images.size - 1).coerceAtLeast(0)))

    val currentVideo: MediaFileEntity?
        get() = videos.getOrNull(stage.videoIndex.coerceIn(0, (videos.size - 1).coerceAtLeast(0)))

    val currentText: MediaFileEntity?
        get() = texts.getOrNull(stage.textIndex.coerceIn(0, (texts.size - 1).coerceAtLeast(0)))

    val currentAudio: MediaFileEntity?
        get() = audioState.activeTrack ?: audios.firstOrNull()

    /**
     * Resolves the currently focused medium for Neutralmodus Floating Playlist Button taps
     * and Aura highlighting (Text Overlay takes precedence if open!).
     */
    val activeMediumForFloating: MediaFileEntity?
        get() = when {
            stage.textOverlayOpen -> currentText
            stage.context == HybridContext.IMAGE -> currentImage
            stage.context == HybridContext.VIDEO -> currentVideo
            stage.context == HybridContext.AUDIO -> currentAudio
            else -> currentImage ?: currentAudio
        }
}

private data class LocalUiPrefs(
    val activeTab: MainTab = MainTab.SWIPE,
    val deckViewMode: DeckViewMode = DeckViewMode.PARALLEL,
    val focusMediaFilter: MediaType? = null,
    val parallelSelectedIds: Set<Long> = emptySet(),
    val selectedCollectionDetailId: Long? = null,
    val previewFileId: Long? = null,
    val showCreateCollectionDialog: Boolean = false,
    val showSwipeBindingDialog: Boolean = false,
    val showCreateTextDialog: Boolean = false,
    val statusMessage: String? = null
)

private data class DbSnapshot(
    val files: List<MediaFileEntity>,
    val collections: List<CollectionWithCount>,
    val memberships: List<com.example.data.CollectionMembershipEntity>,
    val bindings: List<SwipeBindingEntity>,
    val undoCount: Int
)

data class DragDropUndoAction(
    val id: Long = System.nanoTime(),
    val medium: MediaFileEntity,
    val playlist: MediaCollectionEntity,
    val moveMode: Boolean,
    val summary: String
)

data class DragDropUndoAction(
    val id: Long = System.nanoTime(),
    val medium: MediaFileEntity,
    val playlist: MediaCollectionEntity,
    val moveMode: Boolean,
    val summary: String
)

class SwipeDeckViewModel(application: Application) : AndroidViewModel(application) {

    private val database = SwipeDeckDatabase.getInstance(application)
    private val repository = MediaRepository(application, database.swipeDeckDao())
    private val settingsRepo = SettingsRepository(application)
    private val audioPlayer = AudioPlayerController(application, viewModelScope)

    private val localPrefs = MutableStateFlow(LocalUiPrefs())
    private val stageFlow = MutableStateFlow(HybridStageState())
    private var returnTargetBeforeAudioList = StageReturnTarget()
    private var returnTargetBeforeNowPlaying = StageReturnTarget()

    private val _pendingDragDropUndo = MutableStateFlow<DragDropUndoAction?>(null)
    val pendingDragDropUndo: StateFlow<DragDropUndoAction?> = _pendingDragDropUndo.asStateFlow()

    private val _pendingDragDropUndo = MutableStateFlow<DragDropUndoAction?>(null)
    val pendingDragDropUndo: StateFlow<DragDropUndoAction?> = _pendingDragDropUndo.asStateFlow()

    val settings: StateFlow<AppSettings> = settingsRepo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AppSettings()
    )

    private val workspaceRoot: File = FileOperations.workspaceRoot(application)
    private val _fmState = MutableStateFlow(
        FileManagerUiState(
            rootDir = workspaceRoot,
            currentDir = workspaceRoot,
            secondaryDir = File(workspaceRoot, "Playlists").apply { mkdirs() }
        )
    )
    val fmState: StateFlow<FileManagerUiState> = _fmState.asStateFlow()

    // Multi-Spur Studio State + Undo/Redo stacks
    private val _studioProject = MutableStateFlow(StudioProject())
    val studioProject: StateFlow<StudioProject> = _studioProject.asStateFlow()
    private val studioUndoStack = ArrayDeque<StudioProject>()
    private val studioRedoStack = ArrayDeque<StudioProject>()
    private val _studioHistoryFlags = MutableStateFlow(false to false)
    val studioHistoryFlags: StateFlow<Pair<Boolean, Boolean>> = _studioHistoryFlags.asStateFlow()
    private val _studioExporting = MutableStateFlow(false)
    val studioExporting: StateFlow<Boolean> = _studioExporting.asStateFlow()
    private val _studioSavedProjectFiles = MutableStateFlow<List<File>>(emptyList())
    val studioSavedProjectFiles: StateFlow<List<File>> = _studioSavedProjectFiles.asStateFlow()

    // Active report dialog for Automatic Missing-Source Repair & Playlist-to-Copies
    private val _recoveryReport = MutableStateFlow<SourceRecoveryReport?>(null)
    val recoveryReport: StateFlow<SourceRecoveryReport?> = _recoveryReport.asStateFlow()

    // Obsidian-style Markdown Workspace Multi-Tab State
    private val _mdOpenTabIds = MutableStateFlow<List<Long>>(emptyList())
    val mdOpenTabIds: StateFlow<List<Long>> = _mdOpenTabIds.asStateFlow()
    private val _mdActiveTabId = MutableStateFlow<Long?>(null)
    val mdActiveTabId: StateFlow<Long?> = _mdActiveTabId.asStateFlow()

    // Explorer Power Tools: Storage Breakdown + SHA-256 Duplicate Finder
    private val _toolsDialogOpen = MutableStateFlow(false)
    val toolsDialogOpen: StateFlow<Boolean> = _toolsDialogOpen.asStateFlow()
    private val _toolsLoading = MutableStateFlow(false)
    val toolsLoading: StateFlow<Boolean> = _toolsLoading.asStateFlow()
    private val _storageBreakdown = MutableStateFlow<StorageBreakdown?>(null)
    val storageBreakdown: StateFlow<StorageBreakdown?> = _storageBreakdown.asStateFlow()
    private val _duplicateGroups = MutableStateFlow<List<DuplicateGroup>>(emptyList())
    val duplicateGroups: StateFlow<List<DuplicateGroup>> = _duplicateGroups.asStateFlow()

    // Two-Finger-Touch ("Rechtsklick") Context Menu, Quick/Batch Rename & Metadata/Hashtags State
    private val _contextMenuRequest = MutableStateFlow<ActiveContextMenuRequest?>(null)
    val contextMenuRequest: StateFlow<ActiveContextMenuRequest?> = _contextMenuRequest.asStateFlow()
    private val _quickRenameTarget = MutableStateFlow<MediaFileEntity?>(null)
    val quickRenameTarget: StateFlow<MediaFileEntity?> = _quickRenameTarget.asStateFlow()
    private val _batchRenameTargets = MutableStateFlow<List<MediaFileEntity>>(emptyList())
    val batchRenameTargets: StateFlow<List<MediaFileEntity>> = _batchRenameTargets.asStateFlow()
    private val _metadataDialogTargets = MutableStateFlow<List<MediaFileEntity>>(emptyList())
    val metadataDialogTargets: StateFlow<List<MediaFileEntity>> = _metadataDialogTargets.asStateFlow()
    private val _recentRenamePrefixes = MutableStateFlow<List<String>>(emptyList())
    val recentRenamePrefixes: StateFlow<List<String>> = _recentRenamePrefixes.asStateFlow()

    // Real Voice Memo Recorder (MediaRecorder AAC .m4a)
    private val voiceMemoRecorder = VoiceMemoRecorder(application.applicationContext, viewModelScope)
    val voiceMemoState: StateFlow<VoiceMemoRecordingState> = voiceMemoRecorder.state

    // Floating Playlist Hold Dropdown + Standardized Web-Canvas Studio + Offline HTML/ZIM Browser
    private val _heldFloatingPlaylist = MutableStateFlow<MediaCollectionEntity?>(null)
    val heldFloatingPlaylist: StateFlow<MediaCollectionEntity?> = _heldFloatingPlaylist.asStateFlow()
    private val _activeWebCanvas = MutableStateFlow<WebCanvasDocument?>(null)
    val activeWebCanvas: StateFlow<WebCanvasDocument?> = _activeWebCanvas.asStateFlow()
    private val _pausedWebCanvasForEditing = MutableStateFlow<WebCanvasDocument?>(null)
    private val _webCanvasReturnSession = MutableStateFlow<WebCanvasReturnSession?>(null)
    val webCanvasReturnSession: StateFlow<WebCanvasReturnSession?> = _webCanvasReturnSession.asStateFlow()
    private val _offlineBrowserFile = MutableStateFlow<File?>(null)
    val offlineBrowserFile: StateFlow<File?> = _offlineBrowserFile.asStateFlow()
    private val _savedOfflineWebFiles = MutableStateFlow<List<File>>(emptyList())
    val savedOfflineWebFiles: StateFlow<List<File>> = _savedOfflineWebFiles.asStateFlow()
    val workspaceRootDir: File get() = workspaceRoot

    // Recipe Nutrition Calculator, Weekly Food-Prep, Parallel Multi-Timer/Alarm & Dynamic RAM Manager
    private val timerAlarmEngine = KitchenTimerAndAlarmEngine(
        context = application.applicationContext,
        scope = viewModelScope,
        storageDir = RecipeNutritionEngine.recipesDir(workspaceRoot)
    )
    val timerAlarmState: StateFlow<KitchenTimerAlarmState> = timerAlarmEngine.state

    private val memoryController = MemoryReleaseController(application.applicationContext)
    val ramTelemetry: StateFlow<RamTelemetryState> = memoryController.telemetry

    private val _kitchenStudioOpen = MutableStateFlow(false)
    val kitchenStudioOpen: StateFlow<Boolean> = _kitchenStudioOpen.asStateFlow()
    private val _kitchenStudioInitialTab = MutableStateFlow(KitchenStudioTab.RECIPE)
    val kitchenStudioInitialTab: StateFlow<KitchenStudioTab> = _kitchenStudioInitialTab.asStateFlow()
    private val _activeRecipe = MutableStateFlow(RecipeNutritionEngine.createStarterRecipe())
    val activeRecipe: StateFlow<RecipeDocument> = _activeRecipe.asStateFlow()
    private val _savedRecipes = MutableStateFlow<List<RecipeDocument>>(emptyList())
    val savedRecipes: StateFlow<List<RecipeDocument>> = _savedRecipes.asStateFlow()
    private val _weeklyFoodPrepPlan = MutableStateFlow(WeeklyFoodPrepPlan())
    val weeklyFoodPrepPlan: StateFlow<WeeklyFoodPrepPlan> = _weeklyFoodPrepPlan.asStateFlow()

    private val _everydayHubOpen = MutableStateFlow(false)
    val everydayHubOpen: StateFlow<Boolean> = _everydayHubOpen.asStateFlow()
    private val _everydayHubInitialTab = MutableStateFlow(EverydayHubTab.SHOPPING_TODO)
    val everydayHubInitialTab: StateFlow<EverydayHubTab> = _everydayHubInitialTab.asStateFlow()
    private val _everydayToolsState = MutableStateFlow(EverydayToolsState())
    val everydayToolsState: StateFlow<EverydayToolsState> = _everydayToolsState.asStateFlow()

    private val _appDashboardOpen = MutableStateFlow(false)
    val appDashboardOpen: StateFlow<Boolean> = _appDashboardOpen.asStateFlow()

    private val _cadStudioOpen = MutableStateFlow(false)
    val cadStudioOpen: StateFlow<Boolean> = _cadStudioOpen.asStateFlow()
    private val _activeCadProject = MutableStateFlow(CadProject())
    val activeCadProject: StateFlow<CadProject> = _activeCadProject.asStateFlow()
    private val _savedCadProjects = MutableStateFlow<List<CadProject>>(emptyList())
    val savedCadProjects: StateFlow<List<CadProject>> = _savedCadProjects.asStateFlow()

    private val _audioToolboxOpen = MutableStateFlow(false)
    val audioToolboxOpen: StateFlow<Boolean> = _audioToolboxOpen.asStateFlow()

    private val _infinityCanvasOpen = MutableStateFlow(false)
    val infinityCanvasOpen: StateFlow<Boolean> = _infinityCanvasOpen.asStateFlow()
    private val _activeInfinityProject = MutableStateFlow(InfinityCanvasProject())
    val activeInfinityProject: StateFlow<InfinityCanvasProject> = _activeInfinityProject.asStateFlow()
    private val _savedInfinityProjects = MutableStateFlow<List<InfinityCanvasProject>>(emptyList())
    val savedInfinityProjects: StateFlow<List<InfinityCanvasProject>> = _savedInfinityProjects.asStateFlow()

    private val _qrColorStudioOpen = MutableStateFlow(false)
    val qrColorStudioOpen: StateFlow<Boolean> = _qrColorStudioOpen.asStateFlow()
    private val _qrHistory = MutableStateFlow<List<QrHistoryEntry>>(emptyList())
    val qrHistory: StateFlow<List<QrHistoryEntry>> = _qrHistory.asStateFlow()
    private val _recentDashboardItems = MutableStateFlow<List<DashboardRecentItem>>(emptyList())
    val recentDashboardItems: StateFlow<List<DashboardRecentItem>> = _recentDashboardItems.asStateFlow()
    private val _allDashboardSearchItems = MutableStateFlow<List<DashboardRecentItem>>(emptyList())
    val allDashboardSearchItems: StateFlow<List<DashboardRecentItem>> = _allDashboardSearchItems.asStateFlow()

    private val _active3DViewerFile = MutableStateFlow<File?>(null)
    val active3DViewerFile: StateFlow<File?> = _active3DViewerFile.asStateFlow()
    private val _library3DOpen = MutableStateFlow(false)
    val library3DOpen: StateFlow<Boolean> = _library3DOpen.asStateFlow()
    private val _library3DLaunchedFromCad = MutableStateFlow(false)
    val library3DLaunchedFromCad: StateFlow<Boolean> = _library3DLaunchedFromCad.asStateFlow()
    private val _library3DItems = MutableStateFlow<List<com.example.data.Library3DItem>>(emptyList())
    val library3DItems: StateFlow<List<com.example.data.Library3DItem>> = _library3DItems.asStateFlow()

    private val _universalConverterSources = MutableStateFlow<List<com.example.data.CompressionSourceItem>?>(null)
    val universalConverterSources: StateFlow<List<com.example.data.CompressionSourceItem>?> = _universalConverterSources.asStateFlow()

    val allLibraryHashtags: StateFlow<List<String>> = repository.allFiles
        .map { files ->
            files.flatMap { FileMetadataEngine.parseTagsCsv(it.tagsCsv) }
                .groupingBy { it.lowercase() }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .map { entry ->
                    files.asSequence()
                        .flatMap { FileMetadataEngine.parseTagsCsv(it.tagsCsv).asSequence() }
                        .firstOrNull { it.equals(entry.key, ignoreCase = true) }
                        ?: entry.key
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val dbSnapshotFlow = combine(
        repository.allFiles,
        repository.collectionsWithCounts,
        repository.allMemberships,
        repository.swipeBindings,
        repository.swipeHistory
    ) { files, collections, memberships, bindings, history ->
        DbSnapshot(files, collections, memberships, bindings, history.size)
    }

    val uiState: StateFlow<SwipeDeckUiState> = combine(
        dbSnapshotFlow,
        localPrefs,
        audioPlayer.state,
        stageFlow
    ) { db, prefs, audio, stage ->
        val collectionsById = db.collections.associate { it.collection.id to it.collection }
        val filesById = db.files.associateBy { it.id }

        val membershipsByFile = db.memberships
            .groupBy { it.fileId }
            .mapValues { (_, list) -> list.mapNotNull { collectionsById[it.collectionId] } }

        val filesByCol = db.memberships
            .groupBy { it.collectionId }
            .mapValues { (_, list) -> list.mapNotNull { filesById[it.fileId] } }

        val images = db.files.filter { it.mediaType == MediaType.IMAGE }
        val videos = db.files.filter { it.mediaType == MediaType.VIDEO }
        val audios = db.files.filter { it.mediaType == MediaType.AUDIO }
        val texts = db.files.filter { it.mediaType == MediaType.TEXT }

        val unsorted = db.files.filter { !it.isSorted && !it.isArchived }
        val byType = MediaType.entries.associateWith { type -> unsorted.filter { it.mediaType == type } }
        val validParallelSelected = prefs.parallelSelectedIds.filter { id -> unsorted.any { it.id == id } }.toSet()

        SwipeDeckUiState(
            activeTab = prefs.activeTab,
            isDarkTheme = true,
            deckViewMode = prefs.deckViewMode,
            focusMediaFilter = prefs.focusMediaFilter,
            allFiles = db.files,
            images = images,
            videos = videos,
            audios = audios,
            texts = texts,
            unsortedFiles = unsorted,
            unsortedByType = byType,
            collections = db.collections,
            floatingCollections = db.collections.filter { it.collection.isPinnedFloating },
            membershipsByFileId = membershipsByFile,
            filesByCollectionId = filesByCol,
            swipeBindings = db.bindings.associateBy { it.direction },
            undoStackSize = db.undoCount,
            parallelSelectedIds = validParallelSelected,
            selectedCollectionDetailId = prefs.selectedCollectionDetailId,
            previewFileId = prefs.previewFileId,
            showCreateCollectionDialog = prefs.showCreateCollectionDialog,
            showSwipeBindingDialog = prefs.showSwipeBindingDialog,
            showCreateTextDialog = prefs.showCreateTextDialog,
            statusMessage = prefs.statusMessage,
            audioState = audio,
            stage = stage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SwipeDeckUiState()
    )

    init {
        viewModelScope.launch {
            repository.initializeWorkspace()
            refreshDeviceLibraries(resyncSaf = true)
            refreshFileManager()
            val loadedStudio = withContext(Dispatchers.IO) {
                MultiTrackEngine.loadLatestProject(workspaceRoot)
            }
            _studioProject.value = loadedStudio
        }
        // Keep AudioPlayerController queue synced with live Audio library
        viewModelScope.launch {
            repository.allFiles.collect { files ->
                val audioTracks = files.filter { it.mediaType == MediaType.AUDIO }
                audioPlayer.updateQueue(audioTracks)
            }
        }
        // Sync Lockscreen / Notification Shade Audio Playback Controls when POST_NOTIFICATIONS is granted
        PlaybackNotificationHelper.onActionDispatched = { action ->
            when (action) {
                PlaybackNotificationHelper.ACTION_TOGGLE_PLAY -> audioPlayer.togglePlayPause()
                PlaybackNotificationHelper.ACTION_PREV -> audioPlayer.previous()
                PlaybackNotificationHelper.ACTION_NEXT -> audioPlayer.next()
                PlaybackNotificationHelper.ACTION_STOP -> audioPlayer.stop()
            }
        }
        viewModelScope.launch {
            var lastNotifiedKey: Triple<Long?, Boolean, String?>? = null
            audioPlayer.state.collect { audioSt ->
                val key = Triple(audioSt.activeFileId, audioSt.isPlaying, audioSt.activeTrack?.name)
                if (key != lastNotifiedKey) {
                    lastNotifiedKey = key
                    PlaybackNotificationHelper.updatePlaybackNotification(getApplication(), audioSt)
                }
            }
        }
        // Sync settings defaults into AudioPlayerController and Stage
        viewModelScope.launch {
            settingsRepo.settingsFlow.collect { s ->
                audioPlayer.applySettingsDefaults(s.playbackSpeed, s.defaultShuffle, s.defaultRepeatOne, s.mediaLoop)
                stageFlow.update { st ->
                    st.copy(
                        videoMuted = if (st.videoPosMs == 0L) s.muteVideosDefault else st.videoMuted,
                        videoLooping = s.videoLoopDefault
                    )
                }
                refreshFileManager()
            }
            refreshStudioProjectList()
        }
        // Proactive Intelligent RAM Guard: keeps heap smooth during long media/studio sessions
        viewModelScope.launch {
            while (true) {
                kotlinx.coroutines.delay(25_000L)
                memoryController.checkHeapPressureAndTrim(thresholdRatio = 0.72f) {
                    releaseAllTransientCaches()
                }
            }
        }
    }

    override fun onCleared() {
        timerAlarmEngine.release()
        voiceMemoRecorder.cancelRecording()
        PlaybackNotificationHelper.onActionDispatched = null
        PlaybackNotificationHelper.cancel(getApplication())
        audioPlayer.stop()
        super.onCleared()
    }

    // =========================================================================
    // HYBRID MEDIA PLAYER NAVIGATION & GESTURE ENGINE
    // =========================================================================

    fun notifyUserInteraction() {
        stageFlow.update { it.copy(barsVisible = true, interactionNonce = System.nanoTime()) }
    }

    fun toggleBarsVisibility() {
        stageFlow.update { it.copy(barsVisible = !it.barsVisible, interactionNonce = System.nanoTime()) }
    }

    fun hideBarsByAutoHide() {
        stageFlow.update { st ->
            if (st.level == 0 && !st.textOverlayOpen && !st.settingsOpen && !st.playlistManagerOpen && st.context != HybridContext.DECK) {
                st.copy(barsVisible = false)
            } else st
        }
    }

    fun setZoomed(zoomed: Boolean) {
        stageFlow.update { it.copy(isZoomed = zoomed, barsVisible = if (zoomed) false else it.barsVisible) }
    }

    fun openAppDashboard() {
        _appDashboardOpen.value = true
        refreshRecentDashboardItems()
    }

    fun closeAppDashboard() {
        _appDashboardOpen.value = false
    }

    fun toggleAppDashboard() {
        val next = !_appDashboardOpen.value
        _appDashboardOpen.value = next
        if (next) refreshRecentDashboardItems()
    }

    fun refreshRecentDashboardItems() {
        viewModelScope.launch {
            val allItems = withContext(Dispatchers.IO) {
                val collected = mutableListOf<Pair<Long, DashboardRecentItem>>()
                fun scanDir(sub: String, routeKey: String, tag: String, extFilter: (String) -> Boolean) {
                    val dir = File(workspaceRoot, sub)
                    if (!dir.exists()) return
                    dir.listFiles().orEmpty()
                        .filter { it.isFile && extFilter(it.name.lowercase()) }
                        .sortedByDescending { it.lastModified() }
                        .take(30)
                        .forEach { f ->
                            val cleanTitle = f.name
                                .removeSuffix(".cad.json")
                                .removeSuffix(".infcanvas.json")
                                .substringBeforeLast('.')
                                .take(32)
                            collected.add(
                                f.lastModified() to DashboardRecentItem(
                                    id = "${routeKey}_${f.absolutePath.hashCode()}",
                                    title = cleanTitle.ifBlank { f.name },
                                    subtitle = "$tag · ${f.extension.uppercase()}",
                                    routeKey = routeKey,
                                    filePath = f.absolutePath
                                )
                            )
                        }
                }
                scanDir("CAD", "CAD", "CAD Projekt") { it.endsWith(".cad.json") || it.endsWith(".stl") || it.endsWith(".step") || it.endsWith(".obj") || it.endsWith(".svg") }
                scanDir("InfinityCanvas", "INFINITY_CANVAS", "Infinity Canvas") { it.endsWith(".infcanvas.json") || it.endsWith(".mp4") || it.endsWith(".png") }
                scanDir("AudioSpatial", "AUDIO_TOOLBOX", "3D/8D Audio") { it.endsWith(".wav") }
                scanDir("QR_Studio", "QR_COLOR", "QR-Studio") { it.endsWith(".png") }
                scanDir("WebCanvas", "WEB", "Web-Canvas") { it.endsWith(".html") }
                scanDir("Recipes", "KITCHEN_RECIPE", "Rezept") { it.endsWith(".md") || it.endsWith(".json") }
                scanDir("Notes", "MD", "Markdown-Notiz") { it.endsWith(".md") || it.endsWith(".txt") }
                scanDir("Alltag", "TOOLS_BUDGET", "Alltags-Hub") { it.endsWith(".md") || it.endsWith(".json") }
                collected.sortedByDescending { it.first }.map { it.second }.take(120)
            }
            _allDashboardSearchItems.value = allItems
            _recentDashboardItems.value = allItems.take(10)
        }
    }

    fun openRecentDashboardItem(item: DashboardRecentItem) {
        _appDashboardOpen.value = false
        when (item.routeKey) {
            "CAD" -> {
                openCadStudio()
                if (item.filePath.endsWith(".cad.json")) {
                    viewModelScope.launch {
                        val all = withContext(Dispatchers.IO) { CadShapeEngine.loadAllProjects(workspaceRoot) }
                        val match = all.firstOrNull {
                            File(CadShapeEngine.cadDir(workspaceRoot), "${it.name}.cad.json").absolutePath == item.filePath ||
                                it.name.equals(item.title, ignoreCase = true)
                        }
                        if (match != null) _activeCadProject.value = match
                    }
                }
            }
            "INFINITY_CANVAS" -> {
                openInfinityCanvas()
                if (item.filePath.endsWith(".infcanvas.json")) {
                    viewModelScope.launch {
                        val all = withContext(Dispatchers.IO) { InfinityCanvasEngine.loadAllProjects(workspaceRoot) }
                        val match = all.firstOrNull { it.name.equals(item.title, ignoreCase = true) }
                        if (match != null) _activeInfinityProject.value = match
                    }
                }
            }
            else -> switchToMode(item.routeKey)
        }
    }

    fun exportWorkspaceBackupZip() {
        viewModelScope.launch {
            showStatus("Erstelle Workspace ZIP-Backup…")
            val result = withContext(Dispatchers.IO) {
                runCatching { QrColorEngine.exportWorkspaceBackupZip(workspaceRoot) }.getOrNull()
            }
            if (result != null) {
                val (zipFile, count) = result
                refreshFileManager()
                showStatus("ZIP-Backup gespeichert: Backups/${zipFile.name} ($count Dateien)")
            } else {
                showStatus("Backup konnte nicht erstellt werden.")
            }
        }
    }

    fun restoreWorkspaceBackupZip(uri: Uri) {
        viewModelScope.launch {
            showStatus("Stelle Workspace aus ZIP-Backup wieder her…")
            val restoredCount = withContext(Dispatchers.IO) {
                runCatching {
                    QrColorEngine.restoreWorkspaceBackupZip(getApplication(), uri, workspaceRoot)
                }.getOrDefault(-1)
            }
            if (restoredCount > 0) {
                _savedCadProjects.value = withContext(Dispatchers.IO) { CadShapeEngine.loadAllProjects(workspaceRoot) }
                _savedInfinityProjects.value = withContext(Dispatchers.IO) { InfinityCanvasEngine.loadAllProjects(workspaceRoot) }
                _qrHistory.value = withContext(Dispatchers.IO) { QrColorEngine.loadQrHistory(workspaceRoot) }
                refreshFileManager()
                refreshRecentDashboardItems()
                showStatus("$restoredCount Dateien sicher aus ZIP-Backup wiederhergestellt!")
            } else if (restoredCount == 0) {
                showStatus("Keine gültigen Workspace-Dateien in dieser ZIP gefunden.")
            } else {
                showStatus("ZIP-Backup konnte nicht gelesen werden.")
            }
        }
    }

    fun toggleDashboardPinnedRoute(routeKey: String) {
        updateSettings { cur ->
            val list = cur.pinnedDashboardRoutesCsv
                .split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toMutableList()
            if (list.contains(routeKey)) {
                list.remove(routeKey)
            } else {
                list.add(0, routeKey)
            }
            cur.copy(pinnedDashboardRoutesCsv = list.distinct().take(8).joinToString(","))
        }
    }

    fun toggleUniversalFloatingRoute(routeKey: String) {
        val meta = com.example.ui.components.universalRouteMeta(routeKey)
        var added = false
        updateSettings { cur ->
            val current = com.example.ui.components.UniversalFloatingShortcut
                .parseJson(cur.universalFloatingButtonsJson)
                .toMutableList()
            val idx = current.indexOfFirst { it.routeKey == routeKey }
            if (idx >= 0) {
                current.removeAt(idx)
                added = false
            } else {
                current.add(
                    com.example.ui.components.UniversalFloatingShortcut(
                        routeKey = routeKey,
                        label = meta.shortLabel,
                        colorHex = meta.colorHex
                    )
                )
                added = true
            }
            cur.copy(
                universalFloatingButtonsJson = com.example.ui.components.UniversalFloatingShortcut.toJson(current)
            )
        }
        showStatus(
            if (added) "Floating-Button angeheftet: ${meta.shortLabel}"
            else "Floating-Button entfernt: ${meta.shortLabel}"
        )
    }

    fun saveUniversalFloatingOffset(routeKey: String, x: Float, y: Float) {
        updateSettings { cur ->
            val updated = com.example.ui.components.UniversalFloatingShortcut
                .parseJson(cur.universalFloatingButtonsJson)
                .map { item ->
                    if (item.routeKey == routeKey) item.copy(offsetX = x, offsetY = y) else item
                }
            cur.copy(
                universalFloatingButtonsJson = com.example.ui.components.UniversalFloatingShortcut.toJson(updated)
            )
        }
    }

    fun toggleFloatingRadialGroup() {
        val next = !settings.value.floatingRadialGroupEnabled
        updateSettings { it.copy(floatingRadialGroupEnabled = next) }
        showStatus(
            if (next) "Smart Radial-Orb aktiv (bündelt ab 3 Buttons automatisch)"
            else "Smart Radial-Orb deaktiviert (einzelne Buttons)"
        )
    }

    fun applyFloatingProfilePreset(profileId: String) {
        val routes = when (profileId) {
            "CAD_3D" -> listOf("CAD", "LIBRARY_3D", "FILES", "QR_COLOR")
            "CREATIVE" -> listOf("INFINITY_CANVAS", "AUDIO_TOOLBOX", "STUDIO", "QR_COLOR")
            "EVERYDAY" -> listOf("KITCHEN_TIMERS", "KITCHEN_RECIPE", "TOOLS_SHOPPING", "TOOLS_CALC")
            else -> emptyList()
        }
        val items = routes.map { key ->
            val meta = com.example.ui.components.universalRouteMeta(key)
            com.example.ui.components.UniversalFloatingShortcut(
                routeKey = key,
                label = meta.shortLabel,
                colorHex = meta.colorHex
            )
        }
        updateSettings { cur ->
            cur.copy(
                universalFloatingButtonsJson = com.example.ui.components.UniversalFloatingShortcut.toJson(items),
                floatingRadialGroupEnabled = if (items.size >= 3) true else cur.floatingRadialGroupEnabled
            )
        }
        val label = when (profileId) {
            "CAD_3D" -> "3D & CAD (Smart-Orb)"
            "CREATIVE" -> "Kreativ ∞ (Smart-Orb)"
            "EVERYDAY" -> "Küche & Alltag (Smart-Orb)"
            else -> "Minimal (alle ausgeblendet)"
        }
        showStatus("Smart-Profil aktiviert: $label")
    }

    fun switchToMode(modeKey: String) {
        _appDashboardOpen.value = false
        _kitchenStudioOpen.value = false
        _everydayHubOpen.value = false
        _cadStudioOpen.value = false
        _audioToolboxOpen.value = false
        _infinityCanvasOpen.value = false
        _qrColorStudioOpen.value = false
        _activeWebCanvas.value = null
        _offlineBrowserFile.value = null
        val s = settings.value
        when (modeKey) {
            "IMAGE" -> stageFlow.update {
                it.copy(
                    context = HybridContext.IMAGE,
                    level = 0,
                    textOverlayOpen = false,
                    textListOpen = false,
                    textEditorOpen = false,
                    audioEditorOpen = false,
                    settingsOpen = false,
                    playlistManagerOpen = false,
                    listSelectedIds = emptySet(),
                    barsVisible = true,
                    interactionNonce = System.nanoTime()
                )
            }
            "VIDEO" -> {
                if (s.pauseMusicInVideo) audioPlayer.pauseIfPlaying()
                stageFlow.update {
                    it.copy(
                        context = HybridContext.VIDEO,
                        level = 0,
                        videoPlaying = true,
                        textOverlayOpen = false,
                        textListOpen = false,
                        textEditorOpen = false,
                        audioEditorOpen = false,
                        settingsOpen = false,
                        playlistManagerOpen = false,
                        listSelectedIds = emptySet(),
                        barsVisible = true,
                        interactionNonce = System.nanoTime()
                    )
                }
            }
            "AUDIO" -> openAudioTrackList()
            "TEXT" -> {
                if (s.pauseVideoOnTextOverlay) stageFlow.update { it.copy(videoPlaying = false) }
                stageFlow.update {
                    it.copy(
                        textOverlayOpen = true,
                        textListOpen = false,
                        textEditorOpen = false,
                        settingsOpen = false,
                        playlistManagerOpen = false,
                        barsVisible = true,
                        interactionNonce = System.nanoTime()
                    )
                }
            }
            "DECK" -> stageFlow.update {
                it.copy(
                    context = HybridContext.DECK,
                    level = 0,
                    textOverlayOpen = false,
                    textListOpen = false,
                    textEditorOpen = false,
                    audioEditorOpen = false,
                    settingsOpen = false,
                    playlistManagerOpen = false,
                    barsVisible = true
                )
            }
            "STUDIO" -> {
                audioPlayer.pauseIfPlaying()
                stageFlow.update {
                    it.copy(
                        context = HybridContext.STUDIO,
                        level = 0,
                        videoPlaying = false,
                        slideshowRunning = false,
                        textOverlayOpen = false,
                        textListOpen = false,
                        textEditorOpen = false,
                        audioEditorOpen = false,
                        settingsOpen = false,
                        playlistManagerOpen = false,
                        listSelectedIds = emptySet(),
                        barsVisible = true
                    )
                }
            }
            "MD" -> openMarkdownWorkspace()
            "CAD" -> openCadStudio()
            "LIBRARY_3D" -> open3DLibrary(fromCad = false)
            "CONVERTER" -> openUniversalConverter(emptyList())
            "AUDIO_TOOLBOX" -> openAudioToolbox()
            "INFINITY_CANVAS" -> openInfinityCanvas()
            "QR_COLOR" -> openQrColorStudio()
            "WEB" -> openEmptyWebCanvas()
            "WEB_BROWSER" -> openWebCanvasOrBrowserQuick()
            "KITCHEN", "KITCHEN_RECIPE" -> openKitchenStudio(KitchenStudioTab.RECIPE)
            "KITCHEN_PREP" -> openKitchenStudio(KitchenStudioTab.FOOD_PREP)
            "KITCHEN_TIMERS" -> openKitchenStudio(KitchenStudioTab.TIMERS)
            "TOOLS", "TOOLS_SHOPPING" -> openEverydayHub(EverydayHubTab.SHOPPING_TODO)
            "TOOLS_BUDGET" -> openEverydayHub(EverydayHubTab.BUDGET)
            "TOOLS_CALC" -> openEverydayHub(EverydayHubTab.CALCULATOR)
            "TOOLS_READER" -> openEverydayHub(EverydayHubTab.READER)
            "TOOLS_SENSORS" -> openEverydayHub(EverydayHubTab.SENSORS)
            "PLAYLISTS" -> openPlaylistManager()
            "CAPTURE_SETTINGS" -> openSettings(SettingsAnchor.CAPTURE_HUB)
            "FILES" -> openFileManager()
            "SETTINGS" -> openSettings(SettingsAnchor.TOP)
        }
    }

    /**
     * Swipe UP on bottom MusicPlayerBar:
     * - From Bild/Video/Text/Deck or Audio Level 0 -> opens Audio Level 1 (TrackListPanel), NEVER NowPlaying!
     * - From Audio Level 1 (TrackListPanel) -> opens Audio Level 2 (FileManagerPanel)!
     */
    fun onMusicBarSwipeUp() {
        val st = stageFlow.value
        if (st.context == HybridContext.AUDIO && st.level == 1 && !st.textOverlayOpen) {
            openFileManager()
        } else {
            openAudioTrackList()
        }
    }

    fun onMusicBarSwipeDown() {
        val st = stageFlow.value
        when {
            st.context == HybridContext.AUDIO && st.level == 0 -> openAudioEditor()
            st.context == HybridContext.AUDIO && st.level == 1 -> returnFromAudioTrackList()
            st.context == HybridContext.AUDIO && st.level > 1 -> {
                stageFlow.update { it.copy(level = (it.level - 1).coerceAtLeast(1), listSelectedIds = emptySet()) }
            }
            st.textListOpen -> {
                stageFlow.update { it.copy(textListOpen = false, listSelectedIds = emptySet(), barsVisible = true) }
            }
            (st.context == HybridContext.IMAGE || st.context == HybridContext.VIDEO) && st.level == 1 -> {
                stageFlow.update { it.copy(level = 0, listSelectedIds = emptySet(), barsVisible = true) }
            }
        }
    }

    fun openAudioTrackList() {
        val prev = stageFlow.value
        if (prev.context != HybridContext.AUDIO || prev.textOverlayOpen) {
            returnTargetBeforeAudioList = StageReturnTarget(
                context = prev.context,
                level = prev.level,
                textOverlayOpen = prev.textOverlayOpen,
                textListOpen = prev.textListOpen
            )
        }
        if (settings.value.pauseVideoOnTrackList) {
            stageFlow.update { it.copy(videoPlaying = false) }
        }
        stageFlow.update {
            it.copy(
                context = HybridContext.AUDIO,
                level = 1,
                textOverlayOpen = false,
                textListOpen = false,
                textEditorOpen = false,
                audioEditorOpen = false,
                settingsOpen = false,
                playlistManagerOpen = false,
                listSelectedIds = emptySet(),
                barsVisible = true,
                interactionNonce = System.nanoTime()
            )
        }
    }

    /** Returns directly from Audio TrackList (Level 1) to the exact mode the user came from. */
    fun returnFromAudioTrackList() {
        val target = returnTargetBeforeAudioList
        val safeContext = if (target.context == HybridContext.AUDIO) HybridContext.IMAGE else target.context
        val safeLevel = if (target.context == HybridContext.AUDIO) 0 else target.level.coerceIn(0, 1)
        stageFlow.update {
            it.copy(
                context = safeContext,
                level = safeLevel,
                textOverlayOpen = target.textOverlayOpen,
                textListOpen = target.textListOpen,
                textEditorOpen = false,
                audioEditorOpen = false,
                listSelectedIds = emptySet(),
                barsVisible = true,
                interactionNonce = System.nanoTime()
            )
        }
    }

    /**
     * Opens Audio Level 0 (Thumbnail / NowPlaying Mode) — triggered via Double-Tap on the
     * transparent Song-Info strip directly above the player!
     * Remembers the previous mode so swiping back never loses context.
     */
    fun openNowPlayingThumbnailMode() {
        val prev = stageFlow.value
        if (prev.context != HybridContext.AUDIO || prev.level != 0 || prev.textOverlayOpen) {
            returnTargetBeforeNowPlaying = StageReturnTarget(
                context = prev.context,
                level = prev.level,
                textOverlayOpen = prev.textOverlayOpen,
                textListOpen = prev.textListOpen
            )
        }
        stageFlow.update {
            it.copy(
                context = HybridContext.AUDIO,
                level = 0,
                textOverlayOpen = false,
                textListOpen = false,
                textEditorOpen = false,
                audioEditorOpen = false,
                settingsOpen = false,
                playlistManagerOpen = false,
                listSelectedIds = emptySet(),
                barsVisible = true,
                interactionNonce = System.nanoTime()
            )
        }
    }

    /** Audio Level 0 (NowPlaying) — opened via tapping a track's round icon in TrackListPanel. */
    fun openNowPlayingForTrack(index: Int) {
        val prev = stageFlow.value
        if (prev.context != HybridContext.AUDIO || prev.level != 0 || prev.textOverlayOpen) {
            returnTargetBeforeNowPlaying = StageReturnTarget(
                context = prev.context,
                level = prev.level,
                textOverlayOpen = prev.textOverlayOpen,
                textListOpen = prev.textListOpen
            )
        }
        audioPlayer.playTrackAt(index)
        stageFlow.update {
            it.copy(
                context = HybridContext.AUDIO,
                level = 0,
                textOverlayOpen = false,
                textListOpen = false,
                audioEditorOpen = false,
                listSelectedIds = emptySet(),
                barsVisible = true,
                interactionNonce = System.nanoTime()
            )
        }
    }

    /** Returns from Audio Thumbnail / NowPlaying Mode directly back to where it was opened from. */
    fun returnFromNowPlaying() {
        val target = returnTargetBeforeNowPlaying
        stageFlow.update {
            it.copy(
                context = target.context,
                level = target.level,
                textOverlayOpen = target.textOverlayOpen,
                textListOpen = target.textListOpen,
                textEditorOpen = false,
                audioEditorOpen = false,
                listSelectedIds = emptySet(),
                barsVisible = true,
                interactionNonce = System.nanoTime()
            )
        }
    }

    fun openFileManager() {
        stageFlow.update {
            it.copy(
                context = HybridContext.AUDIO,
                level = 2,
                textOverlayOpen = false,
                textListOpen = false,
                textEditorOpen = false,
                audioEditorOpen = false,
                settingsOpen = false,
                playlistManagerOpen = false,
                listSelectedIds = emptySet(),
                barsVisible = true
            )
        }
        refreshFileManager()
    }

    fun onTopBarSwipeDown() {
        val st = stageFlow.value
        when {
            st.textOverlayOpen && st.textListOpen -> openTextEditor()
            st.textOverlayOpen -> stageFlow.update {
                it.copy(textListOpen = true, listSelectedIds = emptySet(), barsVisible = true)
            }
            st.context == HybridContext.IMAGE || st.context == HybridContext.VIDEO -> {
                val nextLevel = (st.level + 1).coerceAtMost(2)
                stageFlow.update {
                    it.copy(
                        level = nextLevel,
                        slideshowRunning = if (nextLevel == 2) false else it.slideshowRunning,
                        videoPlaying = if (nextLevel == 2) false else it.videoPlaying,
                        listSelectedIds = emptySet(),
                        barsVisible = true,
                        interactionNonce = System.nanoTime()
                    )
                }
            }
        }
    }

    fun onTopBarSwipeUp() {
        stageFlow.update { st ->
            when {
                st.textListOpen -> st.copy(textListOpen = false, listSelectedIds = emptySet())
                st.textOverlayOpen -> st.copy(textOverlayOpen = false)
                st.level > 0 -> st.copy(level = st.level - 1, listSelectedIds = emptySet())
                else -> st
            }
        }
    }

    fun openMediaListForCurrent() {
        stageFlow.update { st ->
            if (st.textOverlayOpen) st.copy(textListOpen = true, listSelectedIds = emptySet())
            else st.copy(level = 1, listSelectedIds = emptySet(), barsVisible = true)
        }
    }

    fun openEditorForCurrent() {
        val st = stageFlow.value
        when {
            st.textOverlayOpen -> openTextEditor()
            st.context == HybridContext.AUDIO -> openAudioEditor()
            st.context == HybridContext.IMAGE || st.context == HybridContext.VIDEO -> {
                stageFlow.update { it.copy(level = 2, slideshowRunning = false, videoPlaying = false) }
            }
            else -> Unit
        }
    }

    fun openAudioEditor() {
        if (uiState.value.currentAudio != null) {
            stageFlow.update { it.copy(audioEditorOpen = true) }
        }
    }

    fun closeAudioEditor() {
        stageFlow.update { it.copy(audioEditorOpen = false) }
    }

    // Image / Video / Text flipping with mediaLoop wrap
    fun nextImage() {
        val count = uiState.value.images.size
        if (count == 0) return
        val loop = settings.value.mediaLoop
        stageFlow.update { st ->
            val next = if (st.imageIndex + 1 < count) st.imageIndex + 1 else if (loop) 0 else st.imageIndex
            st.copy(imageIndex = next, interactionNonce = System.nanoTime())
        }
    }

    fun prevImage() {
        val count = uiState.value.images.size
        if (count == 0) return
        val loop = settings.value.mediaLoop
        stageFlow.update { st ->
            val prev = if (st.imageIndex > 0) st.imageIndex - 1 else if (loop) count - 1 else 0
            st.copy(imageIndex = prev, interactionNonce = System.nanoTime())
        }
    }

    fun selectImageAt(index: Int) {
        stageFlow.update { it.copy(context = HybridContext.IMAGE, level = 0, imageIndex = index, listSelectedIds = emptySet()) }
    }

    fun toggleSlideshow() {
        stageFlow.update { it.copy(slideshowRunning = !it.slideshowRunning, interactionNonce = System.nanoTime()) }
    }

    fun nextVideo() {
        val count = uiState.value.videos.size
        if (count == 0) return
        val loop = settings.value.mediaLoop
        stageFlow.update { st ->
            val next = if (st.videoIndex + 1 < count) st.videoIndex + 1 else if (loop) 0 else st.videoIndex
            st.copy(videoIndex = next, videoPlaying = true, videoPosMs = 0L, interactionNonce = System.nanoTime())
        }
    }

    fun prevVideo() {
        val count = uiState.value.videos.size
        if (count == 0) return
        val loop = settings.value.mediaLoop
        stageFlow.update { st ->
            val prev = if (st.videoIndex > 0) st.videoIndex - 1 else if (loop) count - 1 else 0
            st.copy(videoIndex = prev, videoPlaying = true, videoPosMs = 0L, interactionNonce = System.nanoTime())
        }
    }

    fun selectVideoAt(index: Int) {
        stageFlow.update { it.copy(context = HybridContext.VIDEO, level = 0, videoIndex = index, videoPlaying = true, listSelectedIds = emptySet()) }
    }

    fun toggleVideoPlay() {
        stageFlow.update { it.copy(videoPlaying = !it.videoPlaying, interactionNonce = System.nanoTime()) }
    }

    fun toggleVideoMute() {
        stageFlow.update { it.copy(videoMuted = !it.videoMuted, interactionNonce = System.nanoTime()) }
    }

    fun toggleVideoLoop() {
        stageFlow.update { it.copy(videoLooping = !it.videoLooping, interactionNonce = System.nanoTime()) }
    }

    fun updateVideoProgress(posMs: Long, durMs: Long) {
        stageFlow.update { it.copy(videoPosMs = posMs, videoDurMs = durMs.coerceAtLeast(1L)) }
    }

    fun requestVideoSeek(posMs: Long) {
        stageFlow.update { it.copy(videoSeekRequestMs = posMs, videoPosMs = posMs, interactionNonce = System.nanoTime()) }
    }

    fun consumeVideoSeekRequest() {
        stageFlow.update { it.copy(videoSeekRequestMs = null) }
    }

    // Text Edge Strip & Overlay (Einheit B)
    fun onEdgeSwipeUp() {
        val st = stageFlow.value
        if (!st.textOverlayOpen) {
            switchToMode("TEXT")
        } else {
            nextText()
        }
    }

    fun onEdgeSwipeDown() {
        val st = stageFlow.value
        if (!st.textOverlayOpen) {
            switchToMode("TEXT")
        } else {
            prevText()
        }
    }

    /**
     * 2-step edge->inward gesture when blockSystemBackEdge is enabled:
     * Step 1 (Viewer/Text Overlay) -> opens Text List; Step 2 (already in Text List) -> opens Text Editor.
     */
    fun onEdgeInwardStep() {
        val st = stageFlow.value
        if (!st.textListOpen) {
            openTextList()
        } else {
            openTextEditor()
        }
    }

    fun openTextList() {
        stageFlow.update { it.copy(textOverlayOpen = true, textListOpen = true, listSelectedIds = emptySet()) }
    }

    fun closeTextOverlay() {
        stageFlow.update { it.copy(textOverlayOpen = false, textListOpen = false, textEditorOpen = false, listSelectedIds = emptySet()) }
    }

    fun openTextEditor() {
        val current = uiState.value.currentText ?: uiState.value.texts.firstOrNull()
        if (current != null) {
            _mdOpenTabIds.update { existing -> if (current.id in existing) existing else existing + current.id }
            _mdActiveTabId.value = current.id
        }
        stageFlow.update { it.copy(textEditorOpen = true, settingsOpen = false, playlistManagerOpen = false) }
    }

    fun openMarkdownWorkspace() {
        val texts = uiState.value.texts
        if (_mdOpenTabIds.value.isEmpty() && texts.isNotEmpty()) {
            val seed = uiState.value.currentText ?: texts.first()
            _mdOpenTabIds.value = listOf(seed.id)
            _mdActiveTabId.value = seed.id
        } else if (_mdActiveTabId.value == null && _mdOpenTabIds.value.isNotEmpty()) {
            _mdActiveTabId.value = _mdOpenTabIds.value.first()
        }
        stageFlow.update {
            it.copy(
                textEditorOpen = true,
                settingsOpen = false,
                playlistManagerOpen = false,
                audioEditorOpen = false
            )
        }
    }

    fun openFileInMdWorkspace(file: MediaFileEntity) {
        _mdOpenTabIds.update { ids -> if (file.id in ids) ids else ids + file.id }
        _mdActiveTabId.value = file.id
        stageFlow.update {
            it.copy(
                textEditorOpen = true,
                settingsOpen = false,
                playlistManagerOpen = false
            )
        }
    }

    fun openDiskFileInMdWorkspace(file: File) {
        viewModelScope.launch {
            file.parentFile?.let { repository.scanDirectoryIntoLibrary(it) }
            val uriStr = Uri.fromFile(file).toString()
            val all = repository.allFiles.first()
            val existing = all.firstOrNull { it.uriString == uriStr }
            if (existing != null) {
                openFileInMdWorkspace(existing)
            } else {
                // Non-standard text file (e.g. .m3u / .json / .csv) -> read & create/sync in library
                val raw = withContext(Dispatchers.IO) { runCatching { file.readText() }.getOrDefault("") }
                val newId = repository.createLocalTextFile(file.name, raw, file.parentFile?.name ?: "Texte")
                val refreshed = repository.allFiles.first().firstOrNull { it.id == newId }
                if (refreshed != null) {
                    openFileInMdWorkspace(refreshed)
                } else {
                    showStatus("Konnte „${file.name}“ nicht im MD-Editor öffnen")
                }
            }
        }
    }

    fun selectMdTab(fileId: Long) {
        _mdActiveTabId.value = fileId
    }

    fun closeMdTab(fileId: Long) {
        val nextIds = _mdOpenTabIds.value.filterNot { it == fileId }
        _mdOpenTabIds.value = nextIds
        if (_mdActiveTabId.value == fileId) {
            _mdActiveTabId.value = nextIds.lastOrNull()
        }
    }

    fun saveMdTabContent(fileId: Long, content: String) {
        val target = uiState.value.texts.firstOrNull { it.id == fileId } ?: return
        viewModelScope.launch {
            repository.updateTextDocument(target, content)
            showStatus("Gespeichert: ${target.name}")
            refreshFileManager()
            maybeReturnEditedMediaToWebCanvas(target.copy(textPreview = content), autoReturn = true)
        }
    }

    fun createMdNoteInWorkspace(title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        val fileName = if (clean.contains('.')) clean else "$clean.md"
        val stem = fileName.substringBeforeLast('.')
        viewModelScope.launch {
            val newId = repository.createLocalTextFile(
                fileName = fileName,
                content = "# $stem\n\n- [ ] Erste Aufgabe\n",
                folderName = "Texte"
            )
            _mdOpenTabIds.update { ids -> if (newId in ids) ids else ids + newId }
            _mdActiveTabId.value = newId
            stageFlow.update { it.copy(textEditorOpen = true) }
            refreshFileManager()
            showStatus("Notiz „$fileName“ erstellt")
        }
    }

    fun openOrCreateWikiLink(title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        val existing = uiState.value.texts.firstOrNull { file ->
            file.name.equals(clean, ignoreCase = true) ||
                file.name.substringBeforeLast('.').equals(clean, ignoreCase = true)
        }
        if (existing != null) {
            openFileInMdWorkspace(existing)
        } else {
            createMdNoteInWorkspace(clean)
        }
    }

    fun closeTextEditor() {
        stageFlow.update { it.copy(textEditorOpen = false) }
    }

    fun nextText() {
        val count = uiState.value.texts.size
        if (count == 0) return
        val loop = settings.value.mediaLoop
        stageFlow.update { st ->
            val next = if (st.textIndex + 1 < count) st.textIndex + 1 else if (loop) 0 else st.textIndex
            st.copy(textIndex = next, interactionNonce = System.nanoTime())
        }
    }

    fun prevText() {
        val count = uiState.value.texts.size
        if (count == 0) return
        val loop = settings.value.mediaLoop
        stageFlow.update { st ->
            val prev = if (st.textIndex > 0) st.textIndex - 1 else if (loop) count - 1 else 0
            st.copy(textIndex = prev, interactionNonce = System.nanoTime())
        }
    }

    fun selectTextAt(index: Int) {
        stageFlow.update { it.copy(textOverlayOpen = true, textListOpen = false, textIndex = index, listSelectedIds = emptySet()) }
    }

    // Audio controls
    fun toggleAudioPlayPause() = audioPlayer.togglePlayPause()
    fun playAudioTrackAt(index: Int) = audioPlayer.playTrackAt(index)
    fun nextAudioTrack() = audioPlayer.next(settings.value.mediaLoop)
    fun prevAudioTrack() = audioPlayer.previous(settings.value.mediaLoop)
    fun seekAudioGlobal(ms: Long) = audioPlayer.seekTo(ms)
    fun toggleAudioShuffle() = audioPlayer.toggleShuffle()
    fun toggleAudioRepeatOne() = audioPlayer.toggleRepeatOne()
    fun setAudioVolume(v: Float) = audioPlayer.setVolume(v)

    fun swapCurrentAudioThumbnail() {
        val track = uiState.value.currentAudio ?: return
        val images = uiState.value.images
        if (images.isEmpty()) {
            showStatus("Keine Bilder zum Tauschen vorhanden")
            return
        }
        val currentIdx = images.indexOfFirst { it.uriString == track.previewUriString }
        val nextImg = images[(currentIdx + 1) % images.size]
        viewModelScope.launch {
            repository.setAudioCustomThumbnail(track.id, nextImg.uriString)
            showStatus("Audio-Thumbnail getauscht: ${nextImg.name.substringBeforeLast('.')}")
        }
    }

    // List Multi-Select (Listenmodus)
    fun toggleListSelection(fileId: Long) {
        stageFlow.update { st ->
            val next = if (fileId in st.listSelectedIds) st.listSelectedIds - fileId else st.listSelectedIds + fileId
            st.copy(listSelectedIds = next)
        }
    }

    fun selectAllInList(ids: List<Long>) {
        stageFlow.update { st ->
            if (st.listSelectedIds.size == ids.size) st.copy(listSelectedIds = emptySet())
            else st.copy(listSelectedIds = ids.toSet())
        }
    }

    fun selectRangeInList(orderedIds: List<Long>) {
        stageFlow.update { st ->
            if (st.listSelectedIds.size < 2) return@update st
            val indices = orderedIds.mapIndexedNotNull { idx, id -> if (id in st.listSelectedIds) idx else null }
            if (indices.size < 2) return@update st
            val rangeIds = orderedIds.subList(indices.first(), indices.last() + 1).toSet()
            st.copy(listSelectedIds = st.listSelectedIds + rangeIds)
        }
    }

    fun clearListSelection() {
        stageFlow.update { it.copy(listSelectedIds = emptySet()) }
    }

    // =========================================================================
    // FLOATING PLAYLIST BUTTONS ENGINE (Fixes Z1-Z6, M4, M9 + Smart Multi-Toggle)
    // =========================================================================

    fun onFloatingPlaylistTapped(playlist: MediaCollectionEntity) {
        val state = uiState.value
        val st = state.stage
        val fm = _fmState.value
        val isLibraryMultiSelect = st.context == HybridContext.AUDIO &&
            st.level == 2 &&
            fm.libraryViewActive &&
            !settings.value.fmSplitScreen &&
            !fm.showDashboard &&
            fm.librarySelectedIds.isNotEmpty()
        val isListMultiSelect = isLibraryMultiSelect || (st.listSelectedIds.isNotEmpty() && (st.level >= 1 || st.textListOpen))

        if (isListMultiSelect) {
            val targetIds = if (isLibraryMultiSelect) fm.librarySelectedIds.toList() else st.listSelectedIds.toList()
            val alreadyMemberIds = targetIds.filter { id ->
                state.membershipsByFileId[id].orEmpty().any { it.id == playlist.id }
            }
            if (alreadyMemberIds.size == targetIds.size) {
                // Smart Multi-Select Toggle: ALL selected items are already in this playlist -> unassign all!
                viewModelScope.launch {
                    targetIds.forEach { id ->
                        repository.unassignFileFromCollection(id, playlist, deleteCopyIfPresent = false)
                    }
                    if (isLibraryMultiSelect) fmClearLibrarySelection()
                    showStatus("${targetIds.size} aus „${playlist.name}“ entfernt")
                    refreshFileManager()
                }
                return
            }
            val missingIds = targetIds.filter { it !in alreadyMemberIds }
            if (playlist.assignmentAction == AssignmentAction.UNSET) {
                stageFlow.update { it.copy(pendingFirstAssign = PendingFirstAssign(playlist, missingIds)) }
            } else {
                executeBatchAssign(missingIds, playlist)
                if (isLibraryMultiSelect) fmClearLibrarySelection()
            }
            return
        }

        // Neutralmodus: toggle assignment on current active medium!
        val activeMedia = state.activeMediumForFloating ?: run {
            showStatus("Kein aktives Medium zum Zuordnen")
            return
        }
        val alreadyIn = state.membershipsByFileId[activeMedia.id].orEmpty().any { it.id == playlist.id }
        if (alreadyIn) {
            // Check Z4: if COPY exists on disk, ask before deleting copy!
            if (repository.copyExistsInPlaylist(activeMedia, playlist)) {
                stageFlow.update { it.copy(pendingDeleteCopy = PendingDeleteCopy(playlist, activeMedia)) }
            } else {
                viewModelScope.launch {
                    val msg = repository.unassignFileFromCollection(activeMedia.id, playlist, deleteCopyIfPresent = false)
                    showStatus(msg)
                    refreshFileManager()
                }
            }
        } else {
            // Check Z1: if UNSET, ask which AssignmentAction this playlist should use!
            if (playlist.assignmentAction == AssignmentAction.UNSET) {
                stageFlow.update { it.copy(pendingFirstAssign = PendingFirstAssign(playlist, listOf(activeMedia.id))) }
            } else {
                executeBatchAssign(listOf(activeMedia.id), playlist)
            }
        }
    }

    fun confirmFirstAssignAction(action: AssignmentAction) {
        val pending = stageFlow.value.pendingFirstAssign ?: return
        stageFlow.update { it.copy(pendingFirstAssign = null) }
        viewModelScope.launch {
            repository.updateCollectionAction(pending.playlist.id, action)
            val updatedPlaylist = pending.playlist.copy(assignmentAction = action)
            val s = settings.value
            val msg = repository.assignFilesToCollection(
                fileIds = pending.fileIds,
                collection = updatedPlaylist,
                duplicatePolicy = s.duplicatePolicy,
                m3uRelative = s.m3uRelative,
                markAsSorted = false
            )
            showStatus(msg)
            refreshFileManager()
        }
    }

    fun dismissFirstAssignDialog() {
        stageFlow.update { it.copy(pendingFirstAssign = null) }
    }

    fun confirmUnassignDeleteCopy(deleteCopy: Boolean) {
        val pending = stageFlow.value.pendingDeleteCopy ?: return
        stageFlow.update { it.copy(pendingDeleteCopy = null) }
        viewModelScope.launch {
            val msg = repository.unassignFileFromCollection(pending.file.id, pending.playlist, deleteCopyIfPresent = deleteCopy)
            showStatus(msg)
            refreshFileManager()
        }
    }

    fun dismissDeleteCopyDialog() {
        stageFlow.update { it.copy(pendingDeleteCopy = null) }
    }

    private fun executeBatchAssign(fileIds: List<Long>, playlist: MediaCollectionEntity) {
        val s = settings.value
        viewModelScope.launch {
            val msg = repository.assignFilesToCollection(
                fileIds = fileIds,
                collection = playlist,
                duplicatePolicy = s.duplicatePolicy,
                m3uRelative = s.m3uRelative,
                markAsSorted = false
            )
            showStatus(msg)
            refreshFileManager()
        }
    }

    /**
     * Intuitive 0.5s Touch-Drag -> Drop onto a Floating Playlist / Folder Button.
     * - moveMode = false (Copy/Assign): keeps current photo/video visible and assigns/copies to target.
     * - moveMode = true (Direct Move): moves the file directly into the target folder and advances
     *   cleanly to the next photo/video after the shrinking drop animation completes.
     */
    fun assignMediumByDragDrop(
        medium: MediaFileEntity,
        playlist: MediaCollectionEntity,
        moveMode: Boolean
    ) {
        val s = settings.value
        val effectivePlaylist = when {
            moveMode -> playlist.copy(assignmentAction = AssignmentAction.MOVE)
            playlist.assignmentAction == AssignmentAction.UNSET -> playlist.copy(assignmentAction = AssignmentAction.COPY)
            else -> playlist
        }

        viewModelScope.launch {
            val msg = repository.assignFilesToCollection(
                fileIds = listOf(medium.id),
                collection = effectivePlaylist,
                duplicatePolicy = s.duplicatePolicy,
                m3uRelative = s.m3uRelative,
                markAsSorted = moveMode
            )
            showStatus(msg)
            _pendingDragDropUndo.value = DragDropUndoAction(
                medium = medium,
                playlist = effectivePlaylist,
                moveMode = moveMode,
                summary = if (moveMode) {
                    "„${medium.name.substringBeforeLast('.')}“ → „${playlist.name}“ verschoben"
                } else {
                    "„${medium.name.substringBeforeLast('.')}“ in „${playlist.name}“ hinzugefügt"
                }
            )
            refreshFileManager()

            if (moveMode) {
                when (medium.mediaType) {
                    MediaType.IMAGE -> nextImage()
                    MediaType.VIDEO -> nextVideo()
                    MediaType.AUDIO -> nextAudioTrack()
                    MediaType.TEXT -> nextText()
                }
            }
        }
    }

    fun dismissDragDropUndo() {
        _pendingDragDropUndo.value = null
    }

    fun undoLastDragDropAction() {
        val action = _pendingDragDropUndo.value ?: return
        _pendingDragDropUndo.value = null
        viewModelScope.launch {
            val res = repository.unassignFileFromCollection(
                fileId = action.medium.id,
                collection = action.playlist,
                deleteCopyIfPresent = !action.moveMode
            )
            refreshFileManager()
            showStatus("Rückgängig: $res")
        }
    }

    fun saveFloatingPlaylistOffset(playlistId: Long, x: Float, y: Float) {
        viewModelScope.launch {
            repository.updateCollectionOffset(playlistId, x, y)
        }
    }

    fun saveSwitcherOffset(x: Float, y: Float) {
        updateSettings { it.copy(switcherOffsetX = x, switcherOffsetY = y) }
    }

    fun saveCaptureHubOffset(x: Float, y: Float) {
        updateSettings { it.copy(captureHubOffsetX = x, captureHubOffsetY = y) }
    }

    fun resetAllFloatingButtonPositions() {
        viewModelScope.launch {
            uiState.value.collections.forEach { item ->
                repository.updateCollectionOffset(item.collection.id, 0f, 0f)
            }
            updateSettings { cur ->
                val resetPresets = com.example.data.CapturePresetCodec
                    .decode(cur.capturePresetsJson)
                    .map { it.copy(offsetX = 0f, offsetY = 0f) }
                cur.copy(
                    switcherOffsetX = 0f,
                    switcherOffsetY = 0f,
                    captureHubOffsetX = 0f,
                    captureHubOffsetY = 0f,
                    capturePresetsJson = com.example.data.CapturePresetCodec.encode(resetPresets)
                )
            }
            showStatus("Alle Floating-Button-Positionen zurückgesetzt")
        }
    }

    fun saveCapturePreset(preset: com.example.data.CaptureButtonPreset) {
        updateSettings { cur ->
            val list = com.example.data.CapturePresetCodec.decode(cur.capturePresetsJson).toMutableList()
            val idx = list.indexOfFirst { it.id == preset.id }
            if (idx >= 0) list[idx] = preset else list.add(preset)
            cur.copy(capturePresetsJson = com.example.data.CapturePresetCodec.encode(list))
        }
        showStatus("Aufnahme-Preset gespeichert: ${preset.name}")
    }

    fun deleteCapturePreset(presetId: String) {
        updateSettings { cur ->
            val list = com.example.data.CapturePresetCodec.decode(cur.capturePresetsJson)
                .filterNot { it.id == presetId }
            cur.copy(capturePresetsJson = com.example.data.CapturePresetCodec.encode(list))
        }
        showStatus("Aufnahme-Preset gelöscht")
    }

    fun toggleCapturePresetFloating(presetId: String, enabled: Boolean) {
        updateSettings { cur ->
            val list = com.example.data.CapturePresetCodec.decode(cur.capturePresetsJson).map { p ->
                if (p.id == presetId) p.copy(enabledAsFloatingButton = enabled) else p
            }
            cur.copy(capturePresetsJson = com.example.data.CapturePresetCodec.encode(list))
        }
    }

    fun saveCapturePresetOffset(presetId: String, x: Float, y: Float) {
        updateSettings { cur ->
            val list = com.example.data.CapturePresetCodec.decode(cur.capturePresetsJson).map { p ->
                if (p.id == presetId) p.copy(offsetX = x, offsetY = y) else p
            }
            cur.copy(capturePresetsJson = com.example.data.CapturePresetCodec.encode(list))
        }
    }

    // =========================================================================
    // NON-DESTRUCTIVE EDITORS (Image / Audio / Video / Text)
    // =========================================================================

    fun saveEditedImageCopy(options: ImageEditOptions) {
        val image = uiState.value.currentImage ?: return
        stageFlow.update { it.copy(isEditorSaving = true) }
        viewModelScope.launch {
            val res = repository.saveEditedImageCopy(image, options)
            stageFlow.update { it.copy(isEditorSaving = false, level = 0) }
            res.onSuccess { saved ->
                showStatus("Kopie gespeichert: ${saved.name}")
                refreshFileManager()
                maybeReturnEditedMediaToWebCanvas(saved, autoReturn = true)
            }.onFailure { err ->
                showStatus("Speichern fehlgeschlagen: ${err.message}")
            }
        }
    }

    fun saveTrimmedAudioCopy(options: AudioTrimOptions) {
        val track = uiState.value.currentAudio ?: return
        stageFlow.update { it.copy(isEditorSaving = true) }
        viewModelScope.launch {
            val res = repository.saveTrimmedAudioCopy(
                source = track,
                startMs = options.startMs,
                endMs = options.endMs,
                fadeInMs = options.fadeInMs,
                fadeOutMs = options.fadeOutMs,
                gain = options.gain,
                normalize = options.normalize,
                reverse = options.reverse,
                speed = options.speed,
                bassBoost = options.bassBoost
            )
            stageFlow.update { it.copy(isEditorSaving = false, audioEditorOpen = false) }
            res.onSuccess { saved ->
                showStatus("Audio-Kopie gespeichert: ${saved.name}")
                refreshFileManager()
                maybeReturnEditedMediaToWebCanvas(saved, autoReturn = true)
            }.onFailure { err ->
                showStatus("Audio-Trim fehlgeschlagen: ${err.message}")
            }
        }
    }

    fun saveTrimmedVideoCopy(options: VideoTrimOptions) {
        val video = uiState.value.currentVideo ?: return
        stageFlow.update { it.copy(isEditorSaving = true) }
        viewModelScope.launch {
            val res = repository.saveTrimmedVideoCopy(
                source = video,
                startMs = options.startMs,
                endMs = options.endMs,
                muteOutput = options.muteOutput
            )
            stageFlow.update { it.copy(isEditorSaving = false, level = 0) }
            res.onSuccess { saved ->
                showStatus("Video-Kopie gespeichert: ${saved.name}")
                refreshFileManager()
                maybeReturnEditedMediaToWebCanvas(saved, autoReturn = true)
            }.onFailure { err ->
                showStatus("Video-Trim fehlgeschlagen: ${err.message}")
            }
        }
    }

    fun splitCurrentMediaAtPlayhead(isAudio: Boolean, splitMs: Long) {
        val source = if (isAudio) uiState.value.currentAudio else uiState.value.currentVideo
        if (source == null) return
        stageFlow.update { it.copy(isEditorSaving = true) }
        viewModelScope.launch {
            val res = repository.splitMediaAtPlayhead(source, splitMs)
            stageFlow.update { it.copy(isEditorSaving = false) }
            res.onSuccess { (part1, part2) ->
                showStatus("In 2 Teile geteilt: ${part1.name} & ${part2.name}")
                refreshFileManager()
            }.onFailure { err ->
                showStatus("Teilen fehlgeschlagen: ${err.message}")
            }
        }
    }

    fun extractCurrentVideoSnapshot(timeMs: Long) {
        val video = uiState.value.currentVideo ?: return
        stageFlow.update { it.copy(isEditorSaving = true) }
        viewModelScope.launch {
            val res = repository.saveVideoFrameSnapshot(video, timeMs)
            stageFlow.update { it.copy(isEditorSaving = false) }
            res.onSuccess { saved ->
                showStatus("Standbild gespeichert: ${saved.name}")
                refreshFileManager()
            }.onFailure { err ->
                showStatus("Standbild fehlgeschlagen: ${err.message}")
            }
        }
    }

    fun extractCurrentVideoAudio(startMs: Long, endMs: Long) {
        val video = uiState.value.currentVideo ?: return
        stageFlow.update { it.copy(isEditorSaving = true) }
        viewModelScope.launch {
            val res = repository.extractAudioFromVideo(video, startMs, endMs)
            stageFlow.update { it.copy(isEditorSaving = false) }
            res.onSuccess { saved ->
                showStatus("Tonspur extrahiert: ${saved.name}")
                refreshFileManager()
            }.onFailure { err ->
                showStatus(err.message ?: "Tonspur-Extraktion fehlgeschlagen")
            }
        }
    }

    fun saveTextDocumentInPlace(newContent: String) {
        val file = uiState.value.currentText ?: return
        viewModelScope.launch {
            repository.updateTextDocument(file, newContent)
            stageFlow.update { it.copy(textEditorOpen = false) }
            showStatus("Gespeichert: ${file.name}")
            refreshFileManager()
        }
    }

    // =========================================================================
    // FULL FILE MANAGER ("CX Pro" + Cumulative Selection + Tabs + Dashboard + Split)
    // =========================================================================

    private fun isSecondaryActive(): Boolean = settings.value.fmSplitScreen && _fmState.value.activePane == 1
    private fun activeFmDir(): File = if (isSecondaryActive()) _fmState.value.secondaryDir else _fmState.value.currentDir
    private fun activeFmSelectedFiles(): List<File> {
        val st = _fmState.value
        val paths = if (isSecondaryActive()) st.secondarySelectedPaths else st.selectedPaths
        return paths.map { File(it) }.filter { it.exists() }
    }

    fun refreshFileManager() {
        viewModelScope.launch {
            val cur = _fmState.value
            val s = settings.value
            val useDeep = cur.deepSearch ||
                cur.minSizeBytes > 0L ||
                cur.maxAgeDays > 0 ||
                cur.typeFilter in setOf("ARCHIVE", "RECENT", "LARGE")
            val entries = if (useDeep) {
                FileOperations.deepSearchEntries(
                    searchRoot = cur.currentDir,
                    sortMode = s.fmSortMode,
                    descending = s.fmSortDescending,
                    showHidden = s.fmShowHidden,
                    query = cur.searchQuery,
                    typeFilter = cur.typeFilter,
                    minSizeBytes = cur.minSizeBytes,
                    maxAgeDays = cur.maxAgeDays
                )
            } else {
                FileOperations.listEntries(
                    dir = cur.currentDir,
                    sortMode = s.fmSortMode,
                    descending = s.fmSortDescending,
                    showHidden = s.fmShowHidden,
                    query = cur.searchQuery,
                    foldersFirst = s.fmFoldersFirst,
                    typeFilter = cur.typeFilter
                )
            }
            val secEntries = FileOperations.listEntries(
                dir = cur.secondaryDir,
                sortMode = s.fmSortMode,
                descending = s.fmSortDescending,
                showHidden = s.fmShowHidden,
                query = cur.searchQuery,
                foldersFirst = s.fmFoldersFirst,
                typeFilter = cur.typeFilter
            )
            val summary = if (cur.showDashboard) {
                FileOperations.computeDashboardSummary(workspaceRoot)
            } else cur.dashboardSummary
            _fmState.update { it.copy(entries = entries, secondaryEntries = secEntries, dashboardSummary = summary) }
        }
    }

    // --- Device Storage Detection & Unified Gallery Library View ---

    fun refreshDeviceLibraries(resyncSaf: Boolean = false) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val volumes = withContext(Dispatchers.IO) { DeviceLibraryEngine.detectStorageVolumes(ctx) }
            val linked = withContext(Dispatchers.IO) { DeviceLibraryEngine.getPersistedDeviceFolders(ctx) }
            _fmState.update { it.copy(storageVolumes = volumes, linkedDeviceFolders = linked) }
            if (resyncSaf && linked.isNotEmpty()) {
                repository.resyncPersistedDeviceTrees()
            }
        }
    }

    fun fmResyncDeviceFolders() {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val added = repository.resyncPersistedDeviceTrees()
            val volumes = withContext(Dispatchers.IO) { DeviceLibraryEngine.detectStorageVolumes(ctx) }
            val linked = withContext(Dispatchers.IO) { DeviceLibraryEngine.getPersistedDeviceFolders(ctx) }
            _fmState.update { it.copy(storageVolumes = volumes, linkedDeviceFolders = linked) }
            refreshFileManager()
            val msg = when {
                linked.isEmpty() -> "Speicher aktualisiert • Tippe auf „+ Geräte-Ordner“, um DCIM/Downloads dauerhaft einzubinden"
                added > 0 -> "$added neue Dateien aus ${linked.size} verknüpften Ordnern geladen"
                else -> "${linked.size} verknüpfte Geräte-Ordner sind aktuell"
            }
            showStatus(msg)
        }
    }

    fun fmSetLibraryView(active: Boolean) {
        _fmState.update {
            it.copy(
                libraryViewActive = active,
                showDashboard = false,
                librarySelectedIds = if (!active) emptySet() else it.librarySelectedIds
            )
        }
        if (active) {
            refreshDeviceLibraries(resyncSaf = false)
        } else {
            refreshFileManager()
        }
    }

    fun fmSelectLibraryAlbum(albumKey: String?) {
        _fmState.update { it.copy(libraryAlbumKey = albumKey, libraryViewActive = true, showDashboard = false) }
    }

    fun fmToggleLibrarySelectId(fileId: Long) {
        _fmState.update { st ->
            val next = if (fileId in st.librarySelectedIds) st.librarySelectedIds - fileId else st.librarySelectedIds + fileId
            st.copy(librarySelectedIds = next)
        }
    }

    fun fmLongPressLibrarySelectId(fileId: Long) {
        fmToggleLibrarySelectId(fileId)
    }

    fun fmClearLibrarySelection() {
        _fmState.update { it.copy(librarySelectedIds = emptySet()) }
    }

    fun fmOpenLibraryMediaFile(file: MediaFileEntity) {
        val state = uiState.value
        when (file.mediaType) {
            MediaType.IMAGE -> {
                val idx = state.images.indexOfFirst { it.id == file.id }
                if (idx >= 0) {
                    stageFlow.update {
                        it.copy(
                            context = HybridContext.IMAGE,
                            level = 0,
                            imageIndex = idx,
                            slideshowRunning = false,
                            textOverlayOpen = false,
                            textEditorOpen = false,
                            audioEditorOpen = false,
                            settingsOpen = false,
                            playlistManagerOpen = false
                        )
                    }
                }
            }
            MediaType.VIDEO -> {
                val idx = state.videos.indexOfFirst { it.id == file.id }
                if (idx >= 0) {
                    stageFlow.update {
                        it.copy(
                            context = HybridContext.VIDEO,
                            level = 0,
                            videoIndex = idx,
                            videoPlaying = true,
                            textOverlayOpen = false,
                            textEditorOpen = false,
                            audioEditorOpen = false,
                            settingsOpen = false,
                            playlistManagerOpen = false
                        )
                    }
                }
            }
            MediaType.AUDIO -> {
                val idx = state.audios.indexOfFirst { it.id == file.id }
                if (idx >= 0) {
                    audioPlayer.playTrackAt(idx)
                    stageFlow.update {
                        it.copy(
                            context = HybridContext.AUDIO,
                            level = 0,
                            textOverlayOpen = false,
                            textEditorOpen = false,
                            audioEditorOpen = false,
                            settingsOpen = false,
                            playlistManagerOpen = false
                        )
                    }
                }
            }
            MediaType.TEXT -> {
                if (file.id > 0L) openFileInMdWorkspace(file)
                else Uri.parse(file.uriString).path?.let { openDiskFileInMdWorkspace(File(it)) }
            }
        }
    }

    fun fmSetActivePane(pane: Int) {
        _fmState.update { it.copy(activePane = pane.coerceIn(0, 1)) }
    }

    fun fmNavigateToInPane(pane: Int, dir: File, pushHistory: Boolean = true) {
        if (!dir.exists()) dir.mkdirs()
        _fmState.update { st ->
            if (pane == 1) {
                st.copy(
                    secondaryDir = dir,
                    lastAnchorPathB = null,
                    prevAnchorPathB = null,
                    activePane = 1
                )
            } else {
                val tabs = st.tabs.toMutableList()
                val idx = st.activeTabIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
                if (tabs.isNotEmpty()) {
                    val curTab = tabs[idx]
                    val nextBack = if (pushHistory && !curTab.showDashboard && curTab.dir.absolutePath != dir.absolutePath) {
                        (curTab.backStack + curTab.dir).takeLast(24)
                    } else curTab.backStack
                    val nextFwd = if (pushHistory) emptyList() else curTab.forwardStack
                    tabs[idx] = curTab.copy(
                        dir = dir,
                        backStack = nextBack,
                        forwardStack = nextFwd,
                        showDashboard = false
                    )
                }
                // Cross-folder selection basket is preserved! Only reset folder-local anchors.
                st.copy(
                    currentDir = dir,
                    tabs = tabs,
                    showDashboard = false,
                    libraryViewActive = false,
                    lastAnchorPathA = null,
                    prevAnchorPathA = null,
                    activePane = 0,
                    deepSearch = if (pushHistory && st.typeFilter in setOf("ARCHIVE", "RECENT", "LARGE")) false else st.deepSearch,
                    typeFilter = if (pushHistory && st.typeFilter in setOf("ARCHIVE", "RECENT", "LARGE")) "ALL" else st.typeFilter
                )
            }
        }
        refreshFileManager()
    }

    fun fmNavigateUpInPane(pane: Int) {
        val cur = if (pane == 1) _fmState.value.secondaryDir else _fmState.value.currentDir
        val parent = cur.parentFile
        val target = if (parent != null && parent.absolutePath.startsWith(workspaceRoot.absolutePath)) parent else workspaceRoot
        fmNavigateToInPane(pane, target, pushHistory = true)
    }

    // --- Explorer Tabs & Browser-Style History ---

    fun fmHistoryBack() {
        var navigated = false
        _fmState.update { st ->
            val tabs = st.tabs.toMutableList()
            val idx = st.activeTabIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
            val curTab = tabs.getOrNull(idx) ?: return@update st
            if (curTab.backStack.isEmpty()) return@update st
            val prevDir = curTab.backStack.last()
            val newBack = curTab.backStack.dropLast(1)
            val newFwd = (curTab.forwardStack + curTab.dir).takeLast(24)
            tabs[idx] = curTab.copy(dir = prevDir, backStack = newBack, forwardStack = newFwd, showDashboard = false)
            navigated = true
            st.copy(
                currentDir = prevDir,
                tabs = tabs,
                showDashboard = false,
                lastAnchorPathA = null,
                prevAnchorPathA = null
            )
        }
        if (navigated) refreshFileManager()
    }

    fun fmHistoryForward() {
        var navigated = false
        _fmState.update { st ->
            val tabs = st.tabs.toMutableList()
            val idx = st.activeTabIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
            val curTab = tabs.getOrNull(idx) ?: return@update st
            if (curTab.forwardStack.isEmpty()) return@update st
            val nextDir = curTab.forwardStack.last()
            val newFwd = curTab.forwardStack.dropLast(1)
            val newBack = (curTab.backStack + curTab.dir).takeLast(24)
            tabs[idx] = curTab.copy(dir = nextDir, backStack = newBack, forwardStack = newFwd, showDashboard = false)
            navigated = true
            st.copy(
                currentDir = nextDir,
                tabs = tabs,
                showDashboard = false,
                lastAnchorPathA = null,
                prevAnchorPathA = null
            )
        }
        if (navigated) refreshFileManager()
    }

    fun fmNewTab(openDashboard: Boolean = true) {
        _fmState.update { st ->
            val newTab = ExplorerTab(dir = workspaceRoot, showDashboard = openDashboard)
            val nextTabs = st.tabs + newTab
            st.copy(
                tabs = nextTabs,
                activeTabIndex = nextTabs.lastIndex,
                currentDir = workspaceRoot,
                showDashboard = openDashboard,
                lastAnchorPathA = null,
                prevAnchorPathA = null
            )
        }
        refreshFileManager()
    }

    fun fmSelectTab(index: Int) {
        _fmState.update { st ->
            val targetIdx = index.coerceIn(0, (st.tabs.size - 1).coerceAtLeast(0))
            val tab = st.tabs.getOrNull(targetIdx) ?: return@update st
            st.copy(
                activeTabIndex = targetIdx,
                currentDir = tab.dir,
                showDashboard = tab.showDashboard,
                lastAnchorPathA = null,
                prevAnchorPathA = null,
                activePane = 0
            )
        }
        refreshFileManager()
    }

    fun fmCloseTab(index: Int) {
        _fmState.update { st ->
            if (st.tabs.size <= 1) return@update st
            val nextTabs = st.tabs.filterIndexed { i, _ -> i != index }
            val nextIdx = (if (st.activeTabIndex >= index) st.activeTabIndex - 1 else st.activeTabIndex)
                .coerceIn(0, nextTabs.lastIndex)
            val tab = nextTabs[nextIdx]
            st.copy(
                tabs = nextTabs,
                activeTabIndex = nextIdx,
                currentDir = tab.dir,
                showDashboard = tab.showDashboard,
                lastAnchorPathA = null,
                prevAnchorPathA = null
            )
        }
        refreshFileManager()
    }

    // --- CX Start Dashboard ---

    fun fmToggleDashboard(show: Boolean) {
        _fmState.update { st ->
            val tabs = st.tabs.toMutableList()
            val idx = st.activeTabIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
            if (tabs.isNotEmpty()) {
                tabs[idx] = tabs[idx].copy(showDashboard = show)
            }
            st.copy(showDashboard = show, tabs = tabs, activePane = 0)
        }
        refreshFileManager()
    }

    fun fmOpenDashboardCategory(categoryKey: String) {
        val openAsGalleryLibrary = categoryKey in setOf("IMAGE", "VIDEO", "AUDIO", "TEXT")
        _fmState.update { st ->
            val tabs = st.tabs.toMutableList()
            val idx = st.activeTabIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
            if (tabs.isNotEmpty()) {
                tabs[idx] = tabs[idx].copy(dir = workspaceRoot, showDashboard = false)
            }
            st.copy(
                currentDir = workspaceRoot,
                tabs = tabs,
                showDashboard = false,
                libraryViewActive = openAsGalleryLibrary,
                libraryAlbumKey = null,
                deepSearch = !openAsGalleryLibrary,
                typeFilter = categoryKey,
                minSizeBytes = 0L,
                maxAgeDays = 0,
                searchQuery = "",
                activePane = 0
            )
        }
        refreshFileManager()
    }

    // --- Cumulative CX Multi-Block Selection, Long-Press Range, Drag-Select, Invert, Same-Type ---

    fun fmToggleSelectInPane(pane: Int, path: String) {
        _fmState.update { st ->
            if (pane == 1) {
                val removing = path in st.secondarySelectedPaths
                val next = if (removing) st.secondarySelectedPaths - path else st.secondarySelectedPaths + path
                st.copy(
                    secondarySelectedPaths = next,
                    prevAnchorPathB = if (!removing && st.lastAnchorPathB != path) st.lastAnchorPathB else st.prevAnchorPathB,
                    lastAnchorPathB = if (!removing) path else st.lastAnchorPathB,
                    activePane = 1
                )
            } else {
                val removing = path in st.selectedPaths
                val next = if (removing) st.selectedPaths - path else st.selectedPaths + path
                st.copy(
                    selectedPaths = next,
                    prevAnchorPathA = if (!removing && st.lastAnchorPathA != path) st.lastAnchorPathA else st.prevAnchorPathA,
                    lastAnchorPathA = if (!removing) path else st.lastAnchorPathA,
                    activePane = 0
                )
            }
        }
    }

    /**
     * CX-style cumulative Range Fill:
     * Fills ONLY between the two most recently marked anchors [prevAnchor..lastAnchor],
     * keeping all previously marked blocks untouched without merging gaps!
     */
    fun fmSelectRange() {
        val sec = isSecondaryActive()
        var addedCount = 0
        var totalCount = 0
        _fmState.update { st ->
            val currentSel = if (sec) st.secondarySelectedPaths else st.selectedPaths
            val entries = if (sec) st.secondaryEntries else st.entries
            val ordered = entries.map { it.file.absolutePath }
            val a1 = if (sec) st.prevAnchorPathB else st.prevAnchorPathA
            val a2 = if (sec) st.lastAnchorPathB else st.lastAnchorPathA

            val idx1 = a1?.let { ordered.indexOf(it) } ?: -1
            val idx2 = a2?.let { ordered.indexOf(it) } ?: -1

            val (startIdx, endIdx) = when {
                idx1 >= 0 && idx2 >= 0 -> minOf(idx1, idx2) to maxOf(idx1, idx2)
                else -> {
                    // Fallback: last 2 selected items visible in this folder
                    val vis = ordered.mapIndexedNotNull { idx, p -> if (p in currentSel) idx else null }
                    if (vis.size < 2) return@update st
                    val lastTwo = vis.takeLast(2)
                    lastTwo[0] to lastTwo[1]
                }
            }
            val block = ordered.subList(startIdx, endIdx + 1).toSet()
            val merged = currentSel + block
            addedCount = merged.size - currentSel.size
            totalCount = merged.size
            if (sec) st.copy(secondarySelectedPaths = merged)
            else st.copy(selectedPaths = merged)
        }
        if (totalCount > 0) {
            showStatus(if (addedCount > 0) "Bereich +$addedCount ergänzt (Gesamt: $totalCount)" else "Bereich bereits markiert (Gesamt: $totalCount)")
        }
    }

    /**
     * CX Power Shortcut: When already in selection mode, long-pressing another item immediately
     * fills the range from [lastAnchor] to [targetPath] cumulatively without resetting prior blocks.
     */
    fun fmLongPressRangeTo(pane: Int, targetPath: String) {
        var addedCount = 0
        var totalCount = 0
        _fmState.update { st ->
            val isSec = pane == 1
            val currentSel = if (isSec) st.secondarySelectedPaths else st.selectedPaths
            val entries = if (isSec) st.secondaryEntries else st.entries
            val lastAnchor = if (isSec) st.lastAnchorPathB else st.lastAnchorPathA

            if (currentSel.isEmpty() || lastAnchor == null || lastAnchor == targetPath) {
                val next = currentSel + targetPath
                totalCount = next.size
                return@update if (isSec) {
                    st.copy(secondarySelectedPaths = next, prevAnchorPathB = lastAnchor, lastAnchorPathB = targetPath, activePane = 1)
                } else {
                    st.copy(selectedPaths = next, prevAnchorPathA = lastAnchor, lastAnchorPathA = targetPath, activePane = 0)
                }
            }

            val ordered = entries.map { it.file.absolutePath }
            val i1 = ordered.indexOf(lastAnchor)
            val i2 = ordered.indexOf(targetPath)
            val block = if (i1 >= 0 && i2 >= 0) {
                ordered.subList(minOf(i1, i2), maxOf(i1, i2) + 1).toSet()
            } else {
                setOf(targetPath)
            }
            val merged = currentSel + block
            addedCount = merged.size - currentSel.size
            totalCount = merged.size
            if (isSec) {
                st.copy(secondarySelectedPaths = merged, prevAnchorPathB = lastAnchor, lastAnchorPathB = targetPath, activePane = 1)
            } else {
                st.copy(selectedPaths = merged, prevAnchorPathA = lastAnchor, lastAnchorPathA = targetPath, activePane = 0)
            }
        }
        if (addedCount > 1) {
            showStatus("Schnellbereich +$addedCount markiert (Gesamt: $totalCount)")
        }
    }

    fun fmSetPathSelectedInPane(pane: Int, path: String, selected: Boolean) {
        _fmState.update { st ->
            if (pane == 1) {
                val next = if (selected) st.secondarySelectedPaths + path else st.secondarySelectedPaths - path
                st.copy(
                    secondarySelectedPaths = next,
                    lastAnchorPathB = if (selected) path else st.lastAnchorPathB,
                    activePane = 1
                )
            } else {
                val next = if (selected) st.selectedPaths + path else st.selectedPaths - path
                st.copy(
                    selectedPaths = next,
                    lastAnchorPathA = if (selected) path else st.lastAnchorPathA,
                    activePane = 0
                )
            }
        }
    }

    fun fmToggleDragSelect() {
        _fmState.update { it.copy(dragSelectActive = !it.dragSelectActive) }
    }

    fun fmInvertSelection() {
        val sec = isSecondaryActive()
        var count = 0
        _fmState.update { st ->
            val currentSel = if (sec) st.secondarySelectedPaths else st.selectedPaths
            val entries = if (sec) st.secondaryEntries else st.entries
            val folderPaths = entries.map { it.file.absolutePath }.toSet()
            val outsideFolder = currentSel - folderPaths
            val invertedInside = folderPaths.filter { it !in currentSel }.toSet()
            val next = outsideFolder + invertedInside
            count = next.size
            if (sec) st.copy(secondarySelectedPaths = next) else st.copy(selectedPaths = next)
        }
        showStatus("Auswahl umgekehrt ($count markiert)")
    }

    fun fmSelectSameType() {
        val sec = isSecondaryActive()
        var added = 0
        var total = 0
        _fmState.update { st ->
            val currentSel = if (sec) st.secondarySelectedPaths else st.selectedPaths
            val entries = if (sec) st.secondaryEntries else st.entries
            val selectedExts = currentSel.mapNotNull { p ->
                val f = File(p)
                if (f.isDirectory) "__DIR__" else f.extension.lowercase().ifBlank { null }
            }.toSet()
            if (selectedExts.isEmpty()) return@update st
            val matches = entries.filter { entry ->
                val key = if (entry.isDir) "__DIR__" else entry.file.extension.lowercase()
                key in selectedExts
            }.map { it.file.absolutePath }.toSet()
            val merged = currentSel + matches
            added = merged.size - currentSel.size
            total = merged.size
            if (sec) st.copy(secondarySelectedPaths = merged) else st.copy(selectedPaths = merged)
        }
        showStatus("Gleicher Typ +$added markiert (Gesamt: $total)")
    }

    // --- Conflict-Safe Transfers (Split Pane + Clipboard Paste) ---

    private fun startTransferWithConflictCheck(
        sources: List<File>,
        destDir: File,
        isMove: Boolean,
        clearClipboardAfter: Boolean
    ) {
        if (sources.isEmpty()) return
        val conflicts = FileOperations.findTransferConflicts(sources, destDir, isMove)
        if (conflicts.isEmpty()) {
            executeTransferImmediate(sources, destDir, isMove, emptyMap(), clearClipboardAfter)
        } else {
            _fmState.update {
                it.copy(
                    pendingConflict = PendingFileConflict(
                        sources = sources,
                        destDir = destDir,
                        isMove = isMove,
                        clearClipboardAfter = clearClipboardAfter,
                        conflicts = conflicts,
                        currentIndex = 0,
                        decisions = emptyMap()
                    )
                )
            }
        }
    }

    fun fmResolveConflict(policy: FileOperations.FileConflictPolicy, applyToAll: Boolean) {
        val pending = _fmState.value.pendingConflict ?: return
        val nextDecisions = pending.decisions.toMutableMap()
        if (applyToAll) {
            for (i in pending.currentIndex until pending.conflicts.size) {
                nextDecisions[pending.conflicts[i].first.absolutePath] = policy
            }
            _fmState.update { it.copy(pendingConflict = null) }
            executeTransferImmediate(pending.sources, pending.destDir, pending.isMove, nextDecisions, pending.clearClipboardAfter)
        } else {
            val currentSrc = pending.conflicts[pending.currentIndex].first
            nextDecisions[currentSrc.absolutePath] = policy
            val nextIdx = pending.currentIndex + 1
            if (nextIdx >= pending.conflicts.size) {
                _fmState.update { it.copy(pendingConflict = null) }
                executeTransferImmediate(pending.sources, pending.destDir, pending.isMove, nextDecisions, pending.clearClipboardAfter)
            } else {
                _fmState.update {
                    it.copy(pendingConflict = pending.copy(currentIndex = nextIdx, decisions = nextDecisions))
                }
            }
        }
    }

    fun fmCancelConflict() {
        _fmState.update { it.copy(pendingConflict = null) }
        showStatus("Übertragung abgebrochen")
    }

    private fun executeTransferImmediate(
        sources: List<File>,
        destDir: File,
        isMove: Boolean,
        decisions: Map<String, FileOperations.FileConflictPolicy>,
        clearClipboardAfter: Boolean
    ) {
        viewModelScope.launch {
            val res = FileOperations.executeTransferWithPolicies(
                sources = sources,
                destDir = destDir,
                isMove = isMove,
                policies = decisions
            )
            if (isMove) repository.syncDeletedFilesFromDisk(sources)
            repository.scanDirectoryIntoLibrary(destDir)
            _fmState.update { st ->
                st.copy(
                    clipboard = if (clearClipboardAfter) ClipboardState() else st.clipboard,
                    selectedPaths = emptySet(),
                    secondarySelectedPaths = emptySet(),
                    lastAnchorPathA = null,
                    prevAnchorPathA = null,
                    lastAnchorPathB = null,
                    prevAnchorPathB = null,
                    dragSelectActive = false
                )
            }
            refreshFileManager()
            showStatus("${res.message} → ${destDir.name}/")
        }
    }

    fun fmCopyAcrossPanes() {
        val st = _fmState.value
        val files = activeFmSelectedFiles()
        if (files.isEmpty()) return
        val targetDir = if (st.activePane == 1) st.currentDir else st.secondaryDir
        startTransferWithConflictCheck(files, targetDir, isMove = false, clearClipboardAfter = false)
    }

    fun fmMoveAcrossPanes() {
        val st = _fmState.value
        val files = activeFmSelectedFiles()
        if (files.isEmpty()) return
        val targetDir = if (st.activePane == 1) st.currentDir else st.secondaryDir
        startTransferWithConflictCheck(files, targetDir, isMove = true, clearClipboardAfter = false)
    }

    fun fmSwapPanes() {
        _fmState.update { st ->
            st.copy(
                currentDir = st.secondaryDir,
                secondaryDir = st.currentDir,
                lastAnchorPathA = null,
                prevAnchorPathA = null,
                lastAnchorPathB = null,
                prevAnchorPathB = null
            )
        }
        refreshFileManager()
        showStatus("Split-Ordner getauscht")
    }

    fun fmSyncOtherPane() {
        _fmState.update { st ->
            if (st.activePane == 1) st.copy(currentDir = st.secondaryDir)
            else st.copy(secondaryDir = st.currentDir)
        }
        refreshFileManager()
        showStatus("Beide Fenster auf gleichen Ordner gesetzt")
    }

    fun fmNavigateTo(dir: File) {
        fmNavigateToInPane(if (isSecondaryActive()) 1 else 0, dir, pushHistory = true)
    }

    fun fmNavigateUp() {
        fmNavigateUpInPane(if (isSecondaryActive()) 1 else 0)
    }

    fun fmSetSearch(q: String) {
        _fmState.update { it.copy(searchQuery = q) }
        refreshFileManager()
    }

    fun fmSetTypeFilter(filter: String) {
        _fmState.update { it.copy(typeFilter = filter) }
        refreshFileManager()
    }

    fun fmToggleDeepSearch() {
        _fmState.update { it.copy(deepSearch = !it.deepSearch) }
        refreshFileManager()
    }

    fun fmSetMinSizeBytes(bytes: Long) {
        _fmState.update { it.copy(minSizeBytes = bytes, deepSearch = if (bytes > 0L) true else it.deepSearch) }
        refreshFileManager()
    }

    fun fmSetMaxAgeDays(days: Int) {
        _fmState.update { it.copy(maxAgeDays = days, deepSearch = if (days > 0) true else it.deepSearch) }
        refreshFileManager()
    }

    fun fmResetSearchFilters() {
        _fmState.update {
            it.copy(searchQuery = "", typeFilter = "ALL", deepSearch = false, minSizeBytes = 0L, maxAgeDays = 0)
        }
        refreshFileManager()
    }

    fun fmToggleBookmarkCurrentDir() {
        val curPath = activeFmDir().absolutePath
        val existing = settings.value.fmBookmarksCsv.split("|").map { it.trim() }.filter { it.isNotBlank() }.toMutableList()
        val added = if (curPath in existing) {
            existing.remove(curPath)
            false
        } else {
            existing.add(curPath)
            true
        }
        updateSettings { it.copy(fmBookmarksCsv = existing.joinToString("|")) }
        showStatus(if (added) "Ordner als Lesezeichen angepinnt" else "Lesezeichen entfernt")
    }

    fun fmToggleSelect(path: String) {
        fmToggleSelectInPane(if (isSecondaryActive()) 1 else 0, path)
    }

    fun fmSelectAll() {
        val sec = isSecondaryActive()
        _fmState.update { st ->
            if (sec) {
                val allInDir = st.secondaryEntries.map { it.file.absolutePath }.toSet()
                val allAlreadySelected = allInDir.isNotEmpty() && allInDir.all { it in st.secondarySelectedPaths }
                val next = if (allAlreadySelected) st.secondarySelectedPaths - allInDir else st.secondarySelectedPaths + allInDir
                st.copy(secondarySelectedPaths = next)
            } else {
                val allInDir = st.entries.map { it.file.absolutePath }.toSet()
                val allAlreadySelected = allInDir.isNotEmpty() && allInDir.all { it in st.selectedPaths }
                val next = if (allAlreadySelected) st.selectedPaths - allInDir else st.selectedPaths + allInDir
                st.copy(selectedPaths = next)
            }
        }
    }

    fun fmClearSelection() {
        _fmState.update {
            it.copy(
                selectedPaths = emptySet(),
                secondarySelectedPaths = emptySet(),
                lastAnchorPathA = null,
                prevAnchorPathA = null,
                lastAnchorPathB = null,
                prevAnchorPathB = null,
                dragSelectActive = false
            )
        }
    }

    fun fmCopySelected() {
        val files = activeFmSelectedFiles()
        if (files.isEmpty()) return
        _fmState.update {
            it.copy(
                clipboard = ClipboardState(files, isCut = false),
                selectedPaths = emptySet(),
                secondarySelectedPaths = emptySet(),
                lastAnchorPathA = null,
                prevAnchorPathA = null,
                lastAnchorPathB = null,
                prevAnchorPathB = null,
                dragSelectActive = false
            )
        }
        showStatus("${files.size} zum Kopieren gemerkt")
    }

    fun fmCutSelected() {
        val files = activeFmSelectedFiles()
        if (files.isEmpty()) return
        _fmState.update {
            it.copy(
                clipboard = ClipboardState(files, isCut = true),
                selectedPaths = emptySet(),
                secondarySelectedPaths = emptySet(),
                lastAnchorPathA = null,
                prevAnchorPathA = null,
                lastAnchorPathB = null,
                prevAnchorPathB = null,
                dragSelectActive = false
            )
        }
        showStatus("${files.size} zum Verschieben gemerkt")
    }

    fun fmClearClipboard() {
        _fmState.update { it.copy(clipboard = ClipboardState()) }
    }

    fun fmPasteHere() {
        val cb = _fmState.value.clipboard
        val dest = activeFmDir()
        if (cb.files.isEmpty()) return
        startTransferWithConflictCheck(cb.files, dest, isMove = cb.isCut, clearClipboardAfter = true)
    }

    // --- ZIP Archive Browser (Open ZIP like a folder + Selective Extract) ---

    fun fmOpenZipBrowser(zipFile: File) {
        _fmState.update {
            it.copy(zipBrowser = ZipBrowserState(zipFile = zipFile, isLoading = true))
        }
        viewModelScope.launch {
            val res = WorkspaceToolsEngine.listZipEntries(zipFile)
            res.onSuccess { list ->
                _fmState.update { st ->
                    st.copy(
                        zipBrowser = st.zipBrowser?.copy(
                            entries = list,
                            isLoading = false,
                            error = null
                        )
                    )
                }
            }.onFailure { err ->
                _fmState.update { st ->
                    st.copy(
                        zipBrowser = st.zipBrowser?.copy(
                            isLoading = false,
                            error = err.message ?: "ZIP konnte nicht gelesen werden"
                        )
                    )
                }
            }
        }
    }

    fun fmZipBrowserNavigate(prefix: String) {
        _fmState.update { st ->
            st.copy(zipBrowser = st.zipBrowser?.copy(currentPrefix = prefix))
        }
    }

    fun fmZipBrowserToggleSelect(entryName: String) {
        _fmState.update { st ->
            val zb = st.zipBrowser ?: return@update st
            val next = if (entryName in zb.selectedEntries) zb.selectedEntries - entryName else zb.selectedEntries + entryName
            st.copy(zipBrowser = zb.copy(selectedEntries = next))
        }
    }

    fun fmZipBrowserSelectAllInPrefix(visibleNames: Set<String>) {
        _fmState.update { st ->
            val zb = st.zipBrowser ?: return@update st
            val allSelected = visibleNames.isNotEmpty() && visibleNames.all { it in zb.selectedEntries }
            val next = if (allSelected) zb.selectedEntries - visibleNames else zb.selectedEntries + visibleNames
            st.copy(zipBrowser = zb.copy(selectedEntries = next))
        }
    }

    fun fmZipBrowserExtractSelected() {
        val zb = _fmState.value.zipBrowser ?: return
        if (zb.selectedEntries.isEmpty()) return
        val targetDir = zb.zipFile.parentFile ?: activeFmDir()
        viewModelScope.launch {
            val res = WorkspaceToolsEngine.extractSelectedZipEntries(zb.zipFile, zb.selectedEntries, targetDir)
            res.onSuccess { (outDir, count) ->
                repository.scanDirectoryIntoLibrary(outDir)
                _fmState.update { it.copy(zipBrowser = null) }
                refreshFileManager()
                showStatus("Selektiv entpackt: $count Dateien → ${outDir.name}/")
            }.onFailure { err ->
                showStatus("Entpacken fehlgeschlagen: ${err.message}")
            }
        }
    }

    fun fmZipBrowserExtractAll() {
        val zb = _fmState.value.zipBrowser ?: return
        _fmState.update { it.copy(zipBrowser = null) }
        fmUnzipFile(zb.zipFile)
    }

    fun fmCloseZipBrowser() {
        _fmState.update { it.copy(zipBrowser = null) }
    }

    // --- Properties & Media Inspector + MD5/SHA-256 Checksum ---

    fun fmOpenPropertiesInspector(files: List<File> = activeFmSelectedFiles()) {
        val targets = files.ifEmpty { listOf(activeFmDir()) }
        _fmState.update { it.copy(propertiesInspector = PropertiesInspectorState(isLoading = true)) }
        viewModelScope.launch {
            val info = WorkspaceToolsEngine.inspectFiles(targets, workspaceRoot)
            _fmState.update {
                it.copy(propertiesInspector = PropertiesInspectorState(info = info, isLoading = false))
            }
        }
    }

    fun fmComputeInspectorChecksums() {
        val cur = _fmState.value.propertiesInspector ?: return
        val file = cur.info?.files?.singleOrNull()?.takeIf { it.isFile } ?: return
        _fmState.update {
            it.copy(propertiesInspector = cur.copy(isComputingHash = true))
        }
        viewModelScope.launch {
            val (md5, sha256) = WorkspaceToolsEngine.computeChecksums(file)
            _fmState.update { st ->
                val p = st.propertiesInspector ?: return@update st
                st.copy(
                    propertiesInspector = p.copy(
                        info = p.info?.copy(md5 = md5, sha256 = sha256),
                        isComputingHash = false
                    )
                )
            }
        }
    }

    fun fmClosePropertiesInspector() {
        _fmState.update { it.copy(propertiesInspector = null) }
    }

    fun fmDeleteSelected() {
        val files = activeFmSelectedFiles()
        if (files.isEmpty()) return
        val inTrash = activeFmDir().name == ".Trash"
        val useTrash = settings.value.fmUseTrash && !inTrash
        viewModelScope.launch {
            val res = if (useTrash) {
                FileOperations.moveToTrash(getApplication(), files)
            } else {
                FileOperations.deleteFiles(files)
            }
            repository.syncDeletedFilesFromDisk(files)
            _fmState.update {
                it.copy(
                    selectedPaths = emptySet(),
                    secondarySelectedPaths = emptySet(),
                    lastAnchorPathA = null,
                    prevAnchorPathA = null,
                    lastAnchorPathB = null,
                    prevAnchorPathB = null,
                    dragSelectActive = false
                )
            }
            refreshFileManager()
            showStatus(res.message)
        }
    }

    fun fmRestoreSelectedFromTrash() {
        val files = _fmState.value.entries.filter { it.file.absolutePath in _fmState.value.selectedPaths }.map { it.file }
        if (files.isEmpty()) return
        viewModelScope.launch {
            val res = FileOperations.restoreFromTrash(getApplication(), files)
            repository.scanDirectoryIntoLibrary(workspaceRoot)
            listOf("Bilder", "Videos", "Audio", "Texte", "Playlists").forEach { sub ->
                repository.scanDirectoryIntoLibrary(File(workspaceRoot, sub))
            }
            _fmState.update { it.copy(selectedPaths = emptySet()) }
            refreshFileManager()
            showStatus(res.message)
        }
    }

    fun fmEmptyTrash() {
        viewModelScope.launch {
            val res = FileOperations.emptyTrash(getApplication())
            _fmState.update { it.copy(selectedPaths = emptySet()) }
            refreshFileManager()
            showStatus(res.message)
        }
    }

    fun fmRename(file: File, newName: String) {
        viewModelScope.launch {
            val res = FileOperations.renameFile(file, newName)
            res.onSuccess { renamed ->
                repository.syncDeletedFilesFromDisk(listOf(file))
                renamed.parentFile?.let { repository.scanDirectoryIntoLibrary(it) }
                _fmState.update { it.copy(selectedPaths = emptySet()) }
                refreshFileManager()
                showStatus("Umbenannt in „${renamed.name}“")
            }.onFailure { err ->
                showStatus(err.message ?: "Umbenennen fehlgeschlagen")
            }
        }
    }

    fun fmBatchRenameSelected(prefix: String, findText: String, replaceText: String, addNumbering: Boolean) {
        val files = activeFmSelectedFiles()
        val targetDir = activeFmDir()
        if (files.size < 2) return
        viewModelScope.launch {
            val res = FileOperations.batchRenameFiles(files, prefix, findText, replaceText, addNumbering)
            repository.syncDeletedFilesFromDisk(files)
            repository.scanDirectoryIntoLibrary(targetDir)
            if (isSecondaryActive()) {
                _fmState.update { it.copy(secondarySelectedPaths = emptySet()) }
            } else {
                _fmState.update { it.copy(selectedPaths = emptySet()) }
            }
            refreshFileManager()
            showStatus(res.message)
        }
    }

    fun fmCreateFolder(name: String) {
        val targetDir = activeFmDir()
        viewModelScope.launch {
            val res = FileOperations.createFolder(targetDir, name)
            res.onSuccess {
                refreshFileManager()
                showStatus("Ordner „${it.name}“ erstellt")
            }.onFailure {
                showStatus(it.message ?: "Ordner konnte nicht erstellt werden")
            }
        }
    }

    fun fmCreateNewFile(name: String, extension: String, content: String, openAfter: Boolean) {
        val targetDir = activeFmDir()
        viewModelScope.launch {
            val res = FileOperations.createNewFile(targetDir, name, extension, content)
            res.onSuccess { created ->
                repository.scanDirectoryIntoLibrary(targetDir)
                refreshFileManager()
                showStatus("Datei „${created.name}“ erstellt")
                if (openAfter) {
                    fmOpenFile(created)
                }
            }.onFailure {
                showStatus(it.message ?: "Datei konnte nicht erstellt werden")
            }
        }
    }

    fun fmConvertM3uToCopies(m3uFile: File, opts: PlaylistToCopiesOptions) {
        viewModelScope.launch {
            val destDir = FileOperations.playlistFolderFor(getApplication(), opts.targetFolderName)
            val report = repository.convertM3uToCopies(
                m3uFile = m3uFile,
                destDir = destDir,
                addTrackNumbers = opts.addTrackNumbers,
                duplicatePolicy = opts.duplicatePolicy,
                autoRepairMissing = opts.autoRepairMissing,
                m3uRelative = settings.value.m3uRelative
            )
            refreshFileManager()
            _recoveryReport.value = report
        }
    }

    fun convertPlaylistCollectionToCopies(collection: MediaCollectionEntity, opts: PlaylistToCopiesOptions) {
        val members = uiState.value.filesByCollectionId[collection.id].orEmpty()
        viewModelScope.launch {
            val destDir = FileOperations.playlistFolderFor(getApplication(), opts.targetFolderName)
            val report = repository.convertCollectionToCopies(
                collection = collection,
                members = members,
                destDir = destDir,
                addTrackNumbers = opts.addTrackNumbers,
                duplicatePolicy = opts.duplicatePolicy,
                autoRepairMissing = opts.autoRepairMissing,
                switchPlaylistToCopyMode = opts.switchPlaylistToCopyMode
            )
            refreshFileManager()
            _recoveryReport.value = report
        }
    }

    fun fmRepairM3uFile(m3uFile: File) {
        viewModelScope.launch {
            val report = repository.repairM3uFile(m3uFile, settings.value.m3uRelative)
            refreshFileManager()
            _recoveryReport.value = report
        }
    }

    fun runGlobalAutoSourceRepair() {
        viewModelScope.launch {
            val report = repository.repairAllSources(settings.value.m3uRelative)
            refreshFileManager()
            _recoveryReport.value = report
        }
    }

    fun dismissRecoveryReport() {
        _recoveryReport.value = null
    }

    fun openFolderInExplorer(dir: File) {
        openFileManager()
        fmNavigateTo(dir)
    }

    // =========================================================================
    // EXPLORER POWER TOOLS: ZIP PACK/UNPACK + STORAGE ANALYZER + DUPLICATES
    // =========================================================================

    fun fmZipSelected(archiveName: String) {
        val selected = activeFmSelectedFiles()
        val destDir = activeFmDir()
        if (selected.isEmpty()) return
        viewModelScope.launch {
            val res = WorkspaceToolsEngine.zipFiles(selected, destDir, archiveName)
            if (isSecondaryActive()) {
                _fmState.update { it.copy(secondarySelectedPaths = emptySet()) }
            } else {
                _fmState.update { it.copy(selectedPaths = emptySet()) }
            }
            refreshFileManager()
            res.onSuccess { zip ->
                showStatus("ZIP erstellt: ${zip.name}")
            }.onFailure { err ->
                showStatus("ZIP fehlgeschlagen: ${err.message}")
            }
        }
    }

    fun fmUnzipFile(zipFile: File) {
        val parent = zipFile.parentFile ?: _fmState.value.currentDir
        viewModelScope.launch {
            val res = WorkspaceToolsEngine.unzipArchive(zipFile, parent)
            res.onSuccess { (outDir, count) ->
                repository.scanDirectoryIntoLibrary(outDir)
                refreshFileManager()
                showStatus("Entpackt: $count Dateien → ${outDir.name}/")
            }.onFailure { err ->
                showStatus("Entpacken fehlgeschlagen: ${err.message}")
            }
        }
    }

    fun openStorageAndDuplicatesTool() {
        _toolsDialogOpen.value = true
        refreshStorageAndDuplicatesTool()
    }

    fun refreshStorageAndDuplicatesTool() {
        viewModelScope.launch {
            _toolsLoading.value = true
            val breakdown = WorkspaceToolsEngine.analyzeStorage(workspaceRoot)
            val dupes = WorkspaceToolsEngine.findDuplicates(workspaceRoot)
            _storageBreakdown.value = breakdown
            _duplicateGroups.value = dupes
            _toolsLoading.value = false
        }
    }

    fun closeStorageAndDuplicatesTool() {
        _toolsDialogOpen.value = false
    }

    fun fmMoveDuplicatesToTrash(files: List<File>) {
        if (files.isEmpty()) return
        viewModelScope.launch {
            val res = FileOperations.moveToTrash(getApplication(), files)
            repository.syncDeletedFilesFromDisk(files)
            refreshFileManager()
            refreshStorageAndDuplicatesTool()
            showStatus(res.message)
        }
    }

    fun fmOpenFile(file: File) {
        val lowerName = file.name.lowercase()
        if (lowerName.endsWith(".dxf")) {
            viewModelScope.launch(Dispatchers.IO) {
                val raw = runCatching { file.readText() }.getOrDefault("")
                val imported = com.example.data.CadProEngineeringEngine.importDxfToCadShapes(raw, extrudeDepthMm = 8.0f)
                withContext(Dispatchers.Main) {
                    if (imported.isNotEmpty()) {
                        val cur = _activeCadProject.value
                        _activeCadProject.value = cur.copy(
                            name = file.nameWithoutExtension.take(24).ifBlank { cur.name },
                            shapes = cur.shapes + imported,
                            updatedAt = System.currentTimeMillis()
                        )
                        openCadStudio()
                        showStatus("DXF „${file.name}“ (${imported.size} Konturen) im 3D-CAD extrudiert")
                    } else {
                        showStatus("DXF enthielt keine lesbaren 2D-Konturen")
                    }
                }
            }
            return
        }
        if (lowerName.endsWith(".cad.json")) {
            val loaded = com.example.data.CadShapeEngine.loadProjectFile(file)
            if (loaded != null) {
                _activeCadProject.value = loaded
                openCadStudio()
                showStatus("3D-CAD Projekt geladen: ${loaded.name}")
                return
            }
        }
        if (lowerName.endsWith(".studio.json")) {
            studioLoadProjectFile(file)
            switchToMode("STUDIO")
            return
        }
        if (com.example.data.Model3DPreviewAndGifEngine.is3DModelFile(file)) {
            open3DModelViewer(file)
            return
        }
        if (file.isFile && file.extension.lowercase() in setOf("html", "htm", "xhtml", "svg", "zim")) {
            openHtmlInOfflineBrowser(file)
            return
        }
        if (file.isFile && file.extension.equals("md", ignoreCase = true)) {
            val parsedRecipe = RecipeNutritionEngine.parseRecipeFromMarkdown(workspaceRoot, file)
            if (parsedRecipe != null) {
                _activeRecipe.value = parsedRecipe
                openKitchenStudio(KitchenStudioTab.RECIPE)
                showStatus("Rezept geladen: ${parsedRecipe.title}")
                return
            }
            openDiskFileInMdWorkspace(file)
            return
        }
        if (file.isFile && file.extension.equals("zip", ignoreCase = true)) {
            fmOpenZipBrowser(file)
            return
        }
        if (file.isFile && file.extension.equals("pdf", ignoreCase = true)) {
            val ctx = getApplication<Application>()
            runCatching {
                val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/pdf")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                ctx.startActivity(Intent.createChooser(viewIntent, "PDF öffnen").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            }.onFailure {
                showStatus("PDF gespeichert: ${file.name}")
            }
            return
        }
        viewModelScope.launch {
            file.parentFile?.let { repository.scanDirectoryIntoLibrary(it) }
            val uriStr = Uri.fromFile(file).toString()
            val all = repository.allFiles.first()
            val entity = all.firstOrNull { it.uriString == uriStr }
            if (entity == null) {
                showStatus("Dateityp „${file.extension}“ wird nicht direkt wiedergegeben")
                return@launch
            }
            when (entity.mediaType) {
                MediaType.IMAGE -> {
                    val idx = all.filter { it.mediaType == MediaType.IMAGE }.indexOfFirst { it.id == entity.id }.coerceAtLeast(0)
                    selectImageAt(idx)
                }
                MediaType.VIDEO -> {
                    val idx = all.filter { it.mediaType == MediaType.VIDEO }.indexOfFirst { it.id == entity.id }.coerceAtLeast(0)
                    selectVideoAt(idx)
                }
                MediaType.AUDIO -> {
                    val idx = all.filter { it.mediaType == MediaType.AUDIO }.indexOfFirst { it.id == entity.id }.coerceAtLeast(0)
                    openNowPlayingForTrack(idx)
                }
                MediaType.TEXT -> {
                    val idx = all.filter { it.mediaType == MediaType.TEXT }.indexOfFirst { it.id == entity.id }.coerceAtLeast(0)
                    selectTextAt(idx)
                }
            }
        }
    }

    fun fmLoadCurrentFolderIntoPlayer() {
        val dir = _fmState.value.currentDir
        viewModelScope.launch {
            val loaded = repository.scanDirectoryIntoLibrary(dir)
            if (loaded.isEmpty()) {
                showStatus("Keine Mediendateien in „${dir.name}“ gefunden")
                return@launch
            }
            val first = loaded.first()
            showStatus("${loaded.size} Dateien aus „${dir.name}“ geladen")
            when (first.mediaType) {
                MediaType.AUDIO -> openAudioTrackList()
                MediaType.IMAGE -> switchToMode("IMAGE")
                MediaType.VIDEO -> switchToMode("VIDEO")
                MediaType.TEXT -> switchToMode("TEXT")
            }
        }
    }

    fun buildShareIntent(file: File): Intent? {
        return runCatching {
            val ctx = getApplication<Application>()
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
            Intent(Intent.ACTION_SEND).apply {
                type = "*/*"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }.getOrNull()
    }

    // =========================================================================
    // SETTINGS, PROFILES (JSON), AND PLAYLIST MANAGER
    // =========================================================================

    fun openSettings(anchor: SettingsAnchor) {
        stageFlow.update {
            it.copy(
                settingsOpen = true,
                settingsAnchor = anchor,
                playlistManagerOpen = false
            )
        }
    }

    fun closeSettings() {
        stageFlow.update { it.copy(settingsOpen = false) }
    }

    fun openPlaylistManager() {
        stageFlow.update { it.copy(playlistManagerOpen = true) }
    }

    fun closePlaylistManager() {
        stageFlow.update { it.copy(playlistManagerOpen = false) }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            settingsRepo.update(transform, settings.value)
        }
    }

    fun exportProfileJsonToUri(uri: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val json = settingsRepo.exportToJson(
                        settings.value,
                        uiState.value.collections.map { it.collection }
                    )
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray())
                    }
                    true
                }.getOrDefault(false)
            }
            showStatus(if (ok) "Profil erfolgreich als JSON exportiert" else "Export fehlgeschlagen")
        }
    }

    fun importProfileJsonFromUri(uri: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val text = getApplication<Application>().contentResolver.openInputStream(uri)
                        ?.bufferedReader()?.use { it.readText() } ?: return@runCatching false
                    settingsRepo.importFromJson(text, settings.value)
                }.getOrDefault(false)
            }
            showStatus(if (ok) "Profil erfolgreich geladen" else "Ungültige JSON-Profildatei")
        }
    }

    fun saveFloatingButtonDraft(draft: FloatingButtonDraft) {
        viewModelScope.launch {
            val bakedKey = draft.customImageCrop?.let { crop ->
                repository.bakeCustomButtonIcon(
                    sourceUriString = crop.sourceUriString,
                    scale = crop.scale,
                    panXFraction = crop.panXFraction,
                    panYFraction = crop.panYFraction
                )
            }
            val finalIconKey = bakedKey ?: draft.iconKey

            val existing = draft.existingId?.let { id ->
                uiState.value.collections.firstOrNull { it.collection.id == id }?.collection
            }
            if (existing != null) {
                repository.updateCollection(
                    existing.copy(
                        name = draft.name,
                        kind = draft.kind,
                        colorHex = draft.colorHex,
                        iconKey = finalIconKey,
                        assignmentAction = draft.assignmentAction,
                        isPinnedFloating = draft.isPinnedFloating
                    )
                )
                refreshFileManager()
                showStatus("Button „${draft.name}“ gespeichert")
            } else {
                repository.createCollection(
                    name = draft.name,
                    kind = draft.kind,
                    colorHex = draft.colorHex,
                    iconKey = finalIconKey,
                    isPinnedFloating = draft.isPinnedFloating,
                    assignmentAction = draft.assignmentAction
                )
                refreshFileManager()
                showStatus("Floating-Button „${draft.name}“ angelegt")
            }
        }
    }

    fun createPlaylist(
        name: String,
        kind: CollectionKind,
        colorHex: Long,
        iconKey: String,
        action: AssignmentAction
    ) {
        viewModelScope.launch {
            repository.createCollection(name, kind, colorHex, iconKey, isPinnedFloating = true, assignmentAction = action)
            refreshFileManager()
            showStatus("${kind.label} „$name“ angelegt")
        }
    }

    fun togglePlaylistFloating(collectionId: Long, enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleCollectionFloating(collectionId, enabled)
        }
    }

    fun updatePlaylistAction(collectionId: Long, action: AssignmentAction) {
        viewModelScope.launch {
            repository.updateCollectionAction(collectionId, action)
            showStatus("Ablage-Art geändert: ${action.label}")
        }
    }

    fun updatePlaylistFolder(collectionId: Long, folderPath: String) {
        viewModelScope.launch {
            repository.updateCollectionFolder(collectionId, folderPath)
            refreshFileManager()
            showStatus("Zielordner gespeichert")
        }
    }

    fun updatePlaylistColor(collectionId: Long, colorHex: Long) {
        viewModelScope.launch {
            repository.updateCollectionColor(collectionId, colorHex)
        }
    }

    fun deletePlaylistById(collectionId: Long) {
        viewModelScope.launch {
            val deleted = repository.deleteCollection(collectionId)
            showStatus(if (deleted) "Playlist gelöscht" else "Favoriten kann nicht gelöscht werden")
        }
    }

    // =========================================================================
    // BACK HANDLER HIERARCHY (Matches SCHALTPLAN-EBENEN cleanly)
    // =========================================================================

    fun handleSystemBack(): Boolean {
        val st = stageFlow.value
        return when {
            _heldFloatingPlaylist.value != null -> { dismissFloatingPlaylistDropdown(); true }
            _appDashboardOpen.value -> { closeAppDashboard(); true }
            _qrColorStudioOpen.value -> { closeQrColorStudio(); true }
            _infinityCanvasOpen.value -> { closeInfinityCanvas(); true }
            _audioToolboxOpen.value -> { closeAudioToolbox(); true }
            _cadStudioOpen.value -> { closeCadStudio(); true }
            _everydayHubOpen.value -> { closeEverydayHub(); true }
            _kitchenStudioOpen.value -> { closeKitchenStudio(); true }
            _offlineBrowserFile.value != null -> { closeOfflineBrowser(); true }
            _activeWebCanvas.value != null -> { closeWebCanvas(); true }
            _contextMenuRequest.value != null -> { dismissContextMenu(); true }
            _metadataDialogTargets.value.isNotEmpty() -> { dismissMetadataDialog(); true }
            _batchRenameTargets.value.isNotEmpty() -> { dismissBatchRename(); true }
            _quickRenameTarget.value != null -> { dismissQuickRename(); true }
            st.pendingFirstAssign != null -> { dismissFirstAssignDialog(); true }
            st.pendingDeleteCopy != null -> { dismissDeleteCopyDialog(); true }
            st.playlistManagerOpen -> { closePlaylistManager(); true }
            st.settingsOpen -> { closeSettings(); true }
            st.textEditorOpen -> { closeTextEditor(); true }
            st.audioEditorOpen -> { closeAudioEditor(); true }
            st.listSelectedIds.isNotEmpty() -> { clearListSelection(); true }
            st.textListOpen -> { stageFlow.update { it.copy(textListOpen = false) }; true }
            st.textOverlayOpen -> { closeTextOverlay(); true }
            st.context == HybridContext.AUDIO && st.level == 2 -> {
                val fm = _fmState.value
                when {
                    fm.librarySelectedIds.isNotEmpty() -> { fmClearLibrarySelection(); true }
                    fm.libraryViewActive && fm.libraryAlbumKey != null -> { fmSelectLibraryAlbum(null); true }
                    fm.selectedPaths.isNotEmpty() -> { fmClearSelection(); true }
                    !fm.libraryViewActive && fm.currentDir.absolutePath != workspaceRoot.absolutePath -> {
                        fmNavigateUp(); true
                    }
                    else -> {
                        stageFlow.update { it.copy(level = 1) }; true
                    }
                }
            }
            st.context == HybridContext.AUDIO && st.level == 1 -> {
                returnFromAudioTrackList(); true
            }
            st.context == HybridContext.AUDIO && st.level == 0 -> {
                returnFromNowPlaying(); true
            }
            st.level > 0 -> { stageFlow.update { it.copy(level = it.level - 1) }; true }
            st.context == HybridContext.DECK || st.context == HybridContext.STUDIO -> {
                switchToMode("IMAGE"); true
            }
            else -> false
        }
    }

    // =========================================================================
    // MULTI-SPUR STUDIO EDITOR ENGINE (Video + Bild + Audio + Text + Auto-Spur)
    // =========================================================================

    private fun commitStudioEdit(next: StudioProject) {
        val prev = _studioProject.value
        if (prev == next) return
        studioUndoStack.addLast(prev)
        if (studioUndoStack.size > 30) studioUndoStack.removeFirst()
        studioRedoStack.clear()
        _studioProject.value = next
        _studioHistoryFlags.value = studioUndoStack.isNotEmpty() to studioRedoStack.isNotEmpty()
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { MultiTrackEngine.saveProjectToDisk(workspaceRoot, next) }
        }
    }

    fun studioInsertFile(file: MediaFileEntity, playheadMs: Long): String {
        val result = MultiTrackEngine.insertFileSmart(_studioProject.value, file, playheadMs)
        commitStudioEdit(result.project)
        val extraHint = if (result.createdNewTrack) " (neue Spur erstellt)" else ""
        showStatus("„${file.name.substringBeforeLast('.')}“ → ${result.targetTrackLabel}$extraHint")
        return result.insertedClip.id
    }

    fun studioInsertQuickText(text: String, playheadMs: Long): String {
        val result = MultiTrackEngine.insertQuickText(_studioProject.value, text, playheadMs)
        commitStudioEdit(result.project)
        showStatus("Text-Titel → ${result.targetTrackLabel}")
        return result.insertedClip.id
    }

    fun studioAddTrack(type: TrackType) {
        commitStudioEdit(MultiTrackEngine.addTrack(_studioProject.value, type))
        showStatus("${type.label}-Spur hinzugefügt")
    }

    fun studioRemoveTrack(trackId: String) {
        commitStudioEdit(MultiTrackEngine.removeTrack(_studioProject.value, trackId))
        showStatus("Spur entfernt")
    }

    fun studioToggleTrackMute(trackId: String) {
        commitStudioEdit(MultiTrackEngine.toggleTrackMute(_studioProject.value, trackId))
    }

    fun studioToggleTrackHidden(trackId: String) {
        commitStudioEdit(MultiTrackEngine.toggleTrackHidden(_studioProject.value, trackId))
    }

    fun studioToggleTrackLock(trackId: String) {
        commitStudioEdit(MultiTrackEngine.toggleTrackLock(_studioProject.value, trackId))
    }

    fun studioToggleTrackSolo(trackId: String) {
        commitStudioEdit(MultiTrackEngine.toggleTrackSolo(_studioProject.value, trackId))
    }

    fun studioApplyAutoDucking() {
        val (updated, duckedCount) = MultiTrackEngine.applyAutoDucking(_studioProject.value)
        if (duckedCount > 0) {
            commitStudioEdit(updated)
            showStatus("Auto-Ducking: $duckedCount Musik-Clips auf 35% abgesenkt")
        } else {
            showStatus("Mindestens 2 Audio-Spuren mit Clips für Auto-Ducking nötig")
        }
    }

    fun studioSplitClip(clipId: String, playheadMs: Long) {
        val updated = MultiTrackEngine.splitClipAt(_studioProject.value, clipId, playheadMs)
        if (updated != _studioProject.value) {
            commitStudioEdit(updated)
            showStatus("Clip am Playhead geteilt")
        } else {
            showStatus("Playhead innerhalb eines entsperrten Clips positionieren")
        }
    }

    fun studioDuplicateClip(clipId: String): String? {
        val (updated, newId) = MultiTrackEngine.duplicateClip(_studioProject.value, clipId)
        if (newId != null) {
            commitStudioEdit(updated)
            showStatus("Clip dupliziert")
        }
        return newId
    }

    fun studioDeleteClip(clipId: String) {
        val updated = MultiTrackEngine.deleteClip(_studioProject.value, clipId)
        if (updated != _studioProject.value) {
            commitStudioEdit(updated)
            showStatus("Clip gelöscht")
        } else {
            showStatus("Spur ist gesperrt")
        }
    }

    fun studioMoveClip(clipId: String, newStartMs: Long, targetTrackId: String?) {
        commitStudioEdit(MultiTrackEngine.moveClip(_studioProject.value, clipId, newStartMs, targetTrackId))
    }

    fun studioMoveClipWithSnap(clipId: String, newStartMs: Long, targetTrackId: String?, magneticSnap: Boolean) {
        commitStudioEdit(MultiTrackEngine.moveClip(_studioProject.value, clipId, newStartMs, targetTrackId, magneticSnap))
    }

    fun studioTrimClip(clipId: String, newStartMs: Long, newDurationMs: Long) {
        commitStudioEdit(MultiTrackEngine.trimClip(_studioProject.value, clipId, newStartMs, newDurationMs))
    }

    fun studioUpdateClip(updatedClip: StudioClip) {
        commitStudioEdit(MultiTrackEngine.updateClip(_studioProject.value, updatedClip.id) { updatedClip })
    }

    fun studioRenameProject(newTitle: String) {
        commitStudioEdit(_studioProject.value.copy(title = newTitle))
        showStatus("Projekt umbenannt: „$newTitle“")
    }

    fun studioUndo() {
        val prev = studioUndoStack.removeLastOrNull() ?: return
        studioRedoStack.addLast(_studioProject.value)
        _studioProject.value = prev
        _studioHistoryFlags.value = studioUndoStack.isNotEmpty() to studioRedoStack.isNotEmpty()
        showStatus("Studio: Rückgängig")
    }

    fun studioRedo() {
        val next = studioRedoStack.removeLastOrNull() ?: return
        studioUndoStack.addLast(_studioProject.value)
        _studioProject.value = next
        _studioHistoryFlags.value = studioUndoStack.isNotEmpty() to studioRedoStack.isNotEmpty()
        showStatus("Studio: Wiederholt")
    }

    fun refreshStudioProjectList() {
        viewModelScope.launch {
            val files = withContext(Dispatchers.IO) {
                MultiTrackEngine.listSavedProjects(workspaceRoot)
            }
            _studioSavedProjectFiles.value = files
        }
    }

    fun studioLoadProjectFile(file: File) {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) { MultiTrackEngine.loadProjectFile(file) }
            if (loaded != null) {
                studioUndoStack.clear()
                studioRedoStack.clear()
                _studioHistoryFlags.value = false to false
                _studioProject.value = loaded
                showStatus("Projekt geladen: „${loaded.title}“")
            } else {
                showStatus("Projektdatei konnte nicht geladen werden")
            }
        }
    }

    fun studioCreateNewProject(title: String) {
        studioUndoStack.clear()
        studioRedoStack.clear()
        _studioHistoryFlags.value = false to false
        val fresh = StudioProject(title = title.ifBlank { "Neues Studio-Projekt" })
        _studioProject.value = fresh
        studioSaveProject()
    }

    fun studioSaveProject() {
        val proj = _studioProject.value
        viewModelScope.launch {
            val savedFile = withContext(Dispatchers.IO) {
                runCatching { MultiTrackEngine.saveProjectToDisk(workspaceRoot, proj) }.getOrNull()
            }
            if (savedFile != null) {
                refreshStudioProjectList()
                refreshFileManager()
                showStatus("Gespeichert: StudioProjekte/${savedFile.name}")
            } else {
                showStatus("Projekt konnte nicht gespeichert werden")
            }
        }
    }

    fun studioExportAudioMix() {
        val proj = _studioProject.value
        _studioExporting.value = true
        viewModelScope.launch {
            val res = repository.exportStudioAudioMix(proj)
            _studioExporting.value = false
            res.onSuccess { saved ->
                refreshFileManager()
                if (_webCanvasReturnSession.value?.fromVideoStudio == true) {
                    maybeReturnEditedMediaToWebCanvas(saved, autoReturn = true)
                } else {
                    showStatus("Audio-Mix exportiert: ${saved.name}")
                }
            }.onFailure { err ->
                showStatus(err.message ?: "Audio-Mix fehlgeschlagen")
            }
        }
    }

    fun studioExportCompositeFrame(playheadMs: Long) {
        val proj = _studioProject.value
        _studioExporting.value = true
        viewModelScope.launch {
            val res = repository.exportStudioCompositeFrame(proj, playheadMs)
            _studioExporting.value = false
            res.onSuccess { saved ->
                refreshFileManager()
                if (_webCanvasReturnSession.value?.fromVideoStudio == true) {
                    maybeReturnEditedMediaToWebCanvas(saved, autoReturn = true)
                } else {
                    showStatus("Standbild exportiert: ${saved.name}")
                }
            }.onFailure { err ->
                showStatus(err.message ?: "Standbild-Export fehlgeschlagen")
            }
        }
    }

    // =========================================================================
    // PARALLEL 4x SWIPE DECK & LEGACY HELPERS (Preserved seamlessly!)
    // =========================================================================

    fun setDeckViewMode(mode: DeckViewMode) = localPrefs.update { it.copy(deckViewMode = mode) }
    fun setFocusMediaFilter(type: MediaType?) = localPrefs.update { it.copy(focusMediaFilter = type) }
    fun openFocusForType(type: MediaType) = localPrefs.update { it.copy(deckViewMode = DeckViewMode.FOCUS, focusMediaFilter = type) }
    fun toggleParallelSelection(fileId: Long) = localPrefs.update { p ->
        p.copy(parallelSelectedIds = if (fileId in p.parallelSelectedIds) p.parallelSelectedIds - fileId else p.parallelSelectedIds + fileId)
    }
    fun selectAllTopParallelCards() {
        val topIds = uiState.value.unsortedByType.values.mapNotNull { it.firstOrNull()?.id }.toSet()
        localPrefs.update { p -> p.copy(parallelSelectedIds = if (p.parallelSelectedIds == topIds) emptySet() else topIds) }
    }
    fun openPreview(fileId: Long?) = localPrefs.update { it.copy(previewFileId = fileId) }
    fun setCreateCollectionDialogVisible(visible: Boolean) = localPrefs.update { it.copy(showCreateCollectionDialog = visible) }
    fun setSwipeBindingDialogVisible(visible: Boolean) = localPrefs.update { it.copy(showSwipeBindingDialog = visible) }
    fun setCreateTextDialogVisible(visible: Boolean) = localPrefs.update { it.copy(showCreateTextDialog = visible) }

    fun performDirectionalSwipe(file: MediaFileEntity, direction: SwipeDirection) {
        val state = uiState.value
        val binding = state.swipeBindings[direction]
        val collectionsById = state.collections.associate { it.collection.id to it.collection }
        val s = settings.value
        viewModelScope.launch {
            when (binding?.builtInAction) {
                "COLLECTION" -> {
                    val target = binding.collectionId?.let { collectionsById[it] }
                    if (target != null) {
                        val msg = repository.assignFilesToCollection(listOf(file.id), target, s.duplicatePolicy, s.m3uRelative, markAsSorted = true)
                        showStatus("${file.name} -> $msg")
                    } else {
                        repository.requeueToEnd(file.id)
                        showStatus("${file.name} zurückgestellt")
                    }
                }
                "ARCHIVE" -> {
                    repository.archiveFiles(listOf(file.id), binding.collectionId)
                    showStatus("${file.name} archiviert")
                }
                else -> {
                    repository.requeueToEnd(file.id)
                    showStatus("${file.name} zurückgestellt")
                }
            }
        }
    }

    fun assignFilesToFloatingCollection(fileIds: List<Long>, collection: MediaCollectionEntity) {
        if (fileIds.isEmpty()) return
        val s = settings.value
        viewModelScope.launch {
            val msg = repository.assignFilesToCollection(fileIds, collection, s.duplicatePolicy, s.m3uRelative, markAsSorted = true)
            localPrefs.update { it.copy(parallelSelectedIds = it.parallelSelectedIds - fileIds.toSet()) }
            showStatus(msg)
            refreshFileManager()
        }
    }

    fun undoLastSwipe() {
        viewModelScope.launch {
            val undone = repository.undoLastAction()
            if (undone != null) showStatus("Rückgängig: $undone")
        }
    }

    fun resetDeckForResorting() {
        viewModelScope.launch {
            repository.resetAllSortedFlags()
            showStatus("Alle Dateien zurück im 4× Sortier-Deck")
        }
    }

    fun toggleAudioPlayback(file: MediaFileEntity) {
        val playableUri = when (file.mediaType) {
            MediaType.AUDIO -> file.uriString
            MediaType.VIDEO -> file.companionAudioUri ?: file.uriString
            else -> return
        }
        audioPlayer.togglePlay(file.id, playableUri, file.durationMs)
    }

    fun seekAudio(fileId: Long, positionMs: Long) = audioPlayer.seekTo(fileId, positionMs)

    fun createCollection(name: String, kind: CollectionKind, colorHex: Long, iconKey: String, isPinnedFloating: Boolean) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.createCollection(name, kind, colorHex, iconKey, isPinnedFloating, AssignmentAction.UNSET)
            localPrefs.update { it.copy(showCreateCollectionDialog = false) }
            refreshFileManager()
            showStatus("${kind.label} „${name.trim()}“ erstellt")
        }
    }

    fun updateSwipeBinding(direction: SwipeDirection, collectionId: Long?, builtInAction: String) {
        viewModelScope.launch {
            repository.updateSwipeBinding(direction, collectionId, builtInAction)
            showStatus("Swipe ${direction.label} aktualisiert")
        }
    }

    fun createTextNote(fileName: String, content: String) {
        if (fileName.isBlank()) return
        viewModelScope.launch {
            repository.createLocalTextFile(fileName, content)
            localPrefs.update { it.copy(showCreateTextDialog = false) }
            refreshFileManager()
            showStatus("Textdatei „$fileName“ erstellt")
        }
    }

    fun saveTextDocument(file: MediaFileEntity, updatedText: String) {
        viewModelScope.launch {
            repository.updateTextDocument(file, updatedText)
            showStatus("Änderungen in „${file.name}“ gespeichert")
        }
    }

    fun renameFile(file: MediaFileEntity, newName: String) {
        viewModelScope.launch {
            repository.renameFile(file.id, newName).onSuccess { updated ->
                showStatus("Umbenannt in „${updated.name}“")
                refreshFileManager()
            }.onFailure { err ->
                showStatus("Umbenennen fehlgeschlagen: ${err.message}")
            }
        }
    }

    // =========================================================================
    // TWO-FINGER-TOUCH ("RECHTSKLICK") CONTEXT MENU & QUICK PRE-SORT RENAME
    // =========================================================================

    fun onTwoFingerTapAt(anchorOffset: Offset) {
        if (!settings.value.twoFingerContextMenuEnabled) return
        val state = uiState.value
        val st = state.stage
        // Skip if a full-screen editor or settings overlay is covering the stage
        if (st.settingsOpen || st.playlistManagerOpen || st.audioEditorOpen || st.textEditorOpen || st.context == HybridContext.STUDIO) {
            return
        }
        if ((st.context == HybridContext.IMAGE || st.context == HybridContext.VIDEO) && st.level == 2) {
            return
        }

        // 1. File Explorer (CX Pro): Gallery Library OR Folder Mode
        if (st.context == HybridContext.AUDIO && st.level == 2) {
            val fm = _fmState.value
            if (fm.libraryViewActive && !settings.value.fmSplitScreen && !fm.showDashboard) {
                val selectedLib = state.allFiles.filter { it.id in fm.librarySelectedIds }
                if (selectedLib.isEmpty()) {
                    showStatus("Zuerst eine oder mehrere Dateien in der Galerie markieren, dann 2-Finger-Touch")
                    return
                }
                _contextMenuRequest.value = ActiveContextMenuRequest(
                    files = selectedLib,
                    anchorOffset = anchorOffset
                )
                return
            }
            val selectedDiskFiles = activeFmSelectedFiles().filter { it.isFile }
            if (selectedDiskFiles.isEmpty()) {
                showStatus("Zuerst eine oder mehrere Dateien markieren, dann 2-Finger-Touch")
                return
            }
            val matchedEntities = selectedDiskFiles.map { diskTarget ->
                val uriStr = Uri.fromFile(diskTarget).toString()
                state.allFiles.firstOrNull { it.uriString == uriStr }
                    ?: MediaFileEntity(
                        id = -kotlin.math.abs(diskTarget.absolutePath.hashCode().toLong()).coerceAtLeast(1L),
                        uriString = uriStr,
                        name = diskTarget.name,
                        mediaType = FileOperations.classifyFile(diskTarget) ?: MediaType.TEXT,
                        mimeType = "*/*",
                        sizeBytes = diskTarget.length(),
                        folderPath = diskTarget.parentFile?.absolutePath ?: workspaceRoot.absolutePath,
                        lastModified = diskTarget.lastModified()
                    )
            }
            _contextMenuRequest.value = ActiveContextMenuRequest(
                files = matchedEntities,
                anchorOffset = anchorOffset
            )
            return
        }

        // 2. Media Lists (with multi-select support!)
        if (st.level == 1 || st.textListOpen) {
            if (st.listSelectedIds.isNotEmpty()) {
                val selectedEntities = state.allFiles.filter { it.id in st.listSelectedIds }
                if (selectedEntities.isNotEmpty()) {
                    _contextMenuRequest.value = ActiveContextMenuRequest(
                        files = selectedEntities,
                        anchorOffset = anchorOffset
                    )
                    return
                }
            }
        }

        // 3. 4x Parallel Swipe Deck / Focus Deck (supports multiple selected cards!)
        if (st.context == HybridContext.DECK) {
            val selectedCards = state.parallelSelectedIds.mapNotNull { selId ->
                state.allFiles.firstOrNull { it.id == selId }
            }
            val deckTargets = if (selectedCards.isNotEmpty()) {
                selectedCards
            } else {
                listOfNotNull(
                    state.focusMediaFilter?.let { filter ->
                        state.unsortedByType[filter]?.firstOrNull()
                    } ?: state.unsortedFiles.firstOrNull()
                        ?: state.activeMediumForFloating
                )
            }
            if (deckTargets.isNotEmpty()) {
                _contextMenuRequest.value = ActiveContextMenuRequest(
                    files = deckTargets,
                    anchorOffset = anchorOffset
                )
            } else {
                showStatus("Keine aktive Datei für das Kontextmenü")
            }
            return
        }

        // 4. Fullscreen Viewer (Bild / Video / Audio NowPlaying / Text Overlay)
        val activeFile = state.activeMediumForFloating
        if (activeFile != null) {
            _contextMenuRequest.value = ActiveContextMenuRequest(
                files = listOf(activeFile),
                anchorOffset = anchorOffset
            )
        } else {
            showStatus("Keine aktive Datei ausgewählt")
        }
    }

    fun openContextMenuForFile(
        file: MediaFileEntity,
        anchorOffset: Offset = Offset.Zero
    ) {
        _contextMenuRequest.value = ActiveContextMenuRequest(listOf(file), anchorOffset)
    }

    fun openContextMenuForCurrent(anchorOffset: Offset = Offset.Zero) {
        val active = uiState.value.activeMediumForFloating ?: run {
            showStatus("Keine aktive Datei ausgewählt")
            return
        }
        _contextMenuRequest.value = ActiveContextMenuRequest(listOf(active), anchorOffset)
    }

    fun dismissContextMenu() {
        _contextMenuRequest.value = null
    }

    fun openRenameForFiles(files: List<MediaFileEntity>) {
        _contextMenuRequest.value = null
        if (files.isEmpty()) return
        if (files.size == 1) {
            _quickRenameTarget.value = files.first()
        } else {
            _batchRenameTargets.value = files
        }
    }

    fun openQuickRenameForFile(file: MediaFileEntity) {
        _contextMenuRequest.value = null
        _quickRenameTarget.value = file
    }

    fun openQuickRenameForCurrent() {
        val active = uiState.value.activeMediumForFloating ?: return
        _quickRenameTarget.value = active
    }

    fun dismissQuickRename() {
        _quickRenameTarget.value = null
    }

    fun dismissBatchRename() {
        _batchRenameTargets.value = emptyList()
    }

    fun confirmBatchRename(
        files: List<MediaFileEntity>,
        prefix: String,
        suffix: String,
        findText: String,
        replaceText: String,
        addCounter: Boolean
    ) {
        _batchRenameTargets.value = emptyList()
        if (files.isEmpty()) return
        viewModelScope.launch {
            var renamedCount = 0
            files.forEachIndexed { idx, file ->
                val hasExt = file.name.contains('.') && !file.name.startsWith('.')
                val ext = if (hasExt) "." + file.name.substringAfterLast('.') else ""
                var stem = if (hasExt) file.name.substringBeforeLast('.') else file.name
                if (findText.isNotEmpty()) {
                    stem = stem.replace(findText, replaceText, ignoreCase = false)
                }
                val counterStr = if (addCounter) "_%02d".format(idx + 1) else ""
                val cleanStem = "$prefix$stem$suffix$counterStr"
                    .trim()
                    .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                    .ifBlank { stem }
                val nextName = "$cleanStem$ext"
                if (nextName == file.name) return@forEachIndexed

                val ok = if (file.id > 0L) {
                    repository.renameFile(file.id, nextName).isSuccess
                } else {
                    val src = FileMetadataEngine.resolveDiskFile(file.uriString)
                    if (src != null) {
                        val res = FileOperations.renameFile(src, nextName)
                        res.onSuccess { renamed -> FileMetadataEngine.renameSidecarKey(src, renamed) }
                        res.isSuccess
                    } else false
                }
                if (ok) renamedCount++
            }
            refreshFileManager()
            showStatus("$renamedCount von ${files.size} Dateien umbenannt")
        }
    }

    fun openMetadataDialogForFiles(files: List<MediaFileEntity>) {
        _contextMenuRequest.value = null
        if (files.isEmpty()) return
        // Refresh from latest uiState snapshot so tags/notes are always current
        val byId = uiState.value.allFiles.associateBy { it.id }
        val resolved = files.map { f -> if (f.id > 0L) (byId[f.id] ?: f) else f }
        _metadataDialogTargets.value = resolved
    }

    fun dismissMetadataDialog() {
        _metadataDialogTargets.value = emptyList()
    }

    fun applyMetadataToFiles(
        files: List<MediaFileEntity>,
        tags: List<String>,
        tagMode: BatchTagMode,
        noteText: String,
        noteMode: BatchNoteMode,
        ratingOverride: Int?,
        writeIntoDiskFiles: Boolean
    ) {
        _metadataDialogTargets.value = emptyList()
        if (files.isEmpty()) return
        viewModelScope.launch {
            val (updated, diskWritten) = repository.applyMetadataToFiles(
                files = files,
                inputTags = tags,
                tagMode = tagMode,
                inputNote = noteText,
                noteMode = noteMode,
                ratingOverride = ratingOverride,
                writeIntoDiskFiles = writeIntoDiskFiles
            )
            val diskInfo = if (writeIntoDiskFiles && diskWritten > 0) " (inkl. Datei-Metadaten)" else ""
            showStatus(
                if (updated == 1) "Metadaten & #Tags gespeichert$diskInfo"
                else "Metadaten & #Tags in $updated Dateien gespeichert$diskInfo"
            )
        }
    }

    fun confirmQuickRename(
        file: MediaFileEntity,
        newFullName: String,
        assignTarget: MediaCollectionEntity? = null
    ) {
        _quickRenameTarget.value = null
        val stem = newFullName.substringBeforeLast('.').trim()
        val prefixCandidate = stem.substringBefore('_').substringBefore(' ').trim()
        if (prefixCandidate.length in 2..16 && !prefixCandidate.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) {
            _recentRenamePrefixes.update { prev ->
                (listOf(prefixCandidate) + prev.filterNot { it.equals(prefixCandidate, ignoreCase = true) }).take(6)
            }
        }
        viewModelScope.launch {
            val res = if (file.id > 0L) {
                repository.renameFile(file.id, newFullName)
            } else {
                // Disk-only explorer file
                val src = Uri.parse(file.uriString).path?.let { File(it) }
                if (src != null && src.exists()) {
                    FileOperations.renameFile(src, newFullName).map { renamed ->
                        file.copy(name = renamed.name, uriString = Uri.fromFile(renamed).toString())
                    }
                } else Result.failure(IllegalStateException("Datei nicht gefunden"))
            }
            res.onSuccess { renamed ->
                refreshFileManager()
                if (assignTarget != null && renamed.id > 0L) {
                    if (assignTarget.assignmentAction == AssignmentAction.UNSET) {
                        stageFlow.update { it.copy(pendingFirstAssign = PendingFirstAssign(assignTarget, listOf(renamed.id))) }
                        showStatus("Umbenannt in „${renamed.name}“ — Zuordnungsart wählen")
                    } else {
                        val s = settings.value
                        val msg = repository.assignFilesToCollection(
                            fileIds = listOf(renamed.id),
                            collection = assignTarget,
                            duplicatePolicy = s.duplicatePolicy,
                            m3uRelative = s.m3uRelative,
                            markAsSorted = stageFlow.value.context == HybridContext.DECK
                        )
                        refreshFileManager()
                        showStatus("„${renamed.name}“ → $msg")
                    }
                } else {
                    showStatus("Umbenannt in „${renamed.name}“")
                }
            }.onFailure { err ->
                showStatus("Umbenennen fehlgeschlagen: ${err.message}")
            }
        }
    }

    fun contextAssignFilesToCollection(files: List<MediaFileEntity>, playlist: MediaCollectionEntity) {
        val validIds = files.map { it.id }.filter { it > 0L }
        if (validIds.isEmpty()) {
            showStatus("Dateien zuerst in die Mediathek scannen")
            return
        }
        if (validIds.size == 1) {
            val file = files.first { it.id > 0L }
            val alreadyIn = uiState.value.membershipsByFileId[file.id].orEmpty().any { it.id == playlist.id }
            if (alreadyIn) {
                if (repository.copyExistsInPlaylist(file, playlist)) {
                    stageFlow.update { it.copy(pendingDeleteCopy = PendingDeleteCopy(playlist, file)) }
                } else {
                    viewModelScope.launch {
                        val msg = repository.unassignFileFromCollection(file.id, playlist, deleteCopyIfPresent = false)
                        showStatus(msg)
                        refreshFileManager()
                    }
                }
                return
            }
        }
        if (playlist.assignmentAction == AssignmentAction.UNSET) {
            stageFlow.update { it.copy(pendingFirstAssign = PendingFirstAssign(playlist, validIds)) }
        } else {
            executeBatchAssign(validIds, playlist)
        }
    }

    fun jumpToFileFolderInExplorer(file: MediaFileEntity) {
        val uri = Uri.parse(file.uriString)
        val diskFile = if (uri.scheme == "file" && !uri.path.isNullOrBlank()) File(uri.path!!) else null
        val targetDir = diskFile?.parentFile?.takeIf { it.exists() && it.isDirectory }
            ?: File(file.folderPath).takeIf { it.exists() && it.isDirectory }
            ?: workspaceRoot
        openFileManager()
        fmNavigateToInPane(0, targetDir, pushHistory = true)
        if (diskFile != null && diskFile.exists()) {
            _fmState.update { it.copy(selectedPaths = setOf(diskFile.absolutePath), activePane = 0) }
        }
        showStatus("Ordner geöffnet: ${targetDir.name}")
    }

    fun openFileInMatchingEditor(file: MediaFileEntity) {
        val state = uiState.value
        when (file.mediaType) {
            MediaType.IMAGE -> {
                val idx = state.images.indexOfFirst { it.id == file.id }
                if (idx >= 0) {
                    stageFlow.update {
                        it.copy(
                            context = HybridContext.IMAGE,
                            level = 2,
                            imageIndex = idx,
                            slideshowRunning = false,
                            textOverlayOpen = false,
                            textEditorOpen = false,
                            audioEditorOpen = false,
                            settingsOpen = false
                        )
                    }
                }
            }
            MediaType.VIDEO -> {
                val idx = state.videos.indexOfFirst { it.id == file.id }
                if (idx >= 0) {
                    stageFlow.update {
                        it.copy(
                            context = HybridContext.VIDEO,
                            level = 2,
                            videoIndex = idx,
                            videoPlaying = false,
                            textOverlayOpen = false,
                            textEditorOpen = false,
                            audioEditorOpen = false,
                            settingsOpen = false
                        )
                    }
                }
            }
            MediaType.AUDIO -> {
                val idx = state.audios.indexOfFirst { it.id == file.id }
                if (idx >= 0) {
                    audioPlayer.playTrackAt(idx)
                    stageFlow.update { it.copy(audioEditorOpen = true, textEditorOpen = false, settingsOpen = false) }
                }
            }
            MediaType.TEXT -> {
                if (file.id > 0L) openFileInMdWorkspace(file)
                else Uri.parse(file.uriString).path?.let { openDiskFileInMdWorkspace(File(it)) }
            }
        }
    }

    fun openOrCreateLinkedNoteForMedia(file: MediaFileEntity) {
        val stem = "${file.name.substringBeforeLast('.')}_Notiz"
        val existing = uiState.value.texts.firstOrNull {
            it.name.substringBeforeLast('.').equals(stem, ignoreCase = true)
        }
        if (existing != null) {
            openFileInMdWorkspace(existing)
            showStatus("Verknüpfte Notiz geöffnet: ${existing.name}")
            return
        }
        val folderName = File(file.folderPath).name.ifBlank { "Workspace" }
        val body = buildString {
            appendLine("# ${file.name.substringBeforeLast('.')}")
            appendLine()
            appendLine("- **Datei:** `${file.name}`")
            appendLine("- **Typ:** ${file.mediaType.label}")
            appendLine("- **Ordner:** $folderName")
            appendLine()
            appendLine("## Gedanken & Ideen")
            appendLine("- ")
        }
        viewModelScope.launch {
            val newId = repository.createLocalTextFile("$stem.md", body, "Texte")
            _mdOpenTabIds.update { ids -> if (newId in ids) ids else ids + newId }
            _mdActiveTabId.value = newId
            stageFlow.update { it.copy(textEditorOpen = true, settingsOpen = false, playlistManagerOpen = false) }
            refreshFileManager()
            showStatus("Gedanken-Notiz „$stem.md“ erstellt")
        }
    }

    fun insertFileIntoStudioAndOpen(file: MediaFileEntity) {
        studioInsertFile(file, 0L)
        switchToMode("STUDIO")
    }

    fun duplicateFileInLibrary(file: MediaFileEntity) {
        viewModelScope.launch {
            repository.duplicateMediaFile(file).onSuccess { copy ->
                refreshFileManager()
                showStatus("Dupliziert: ${copy.name}")
            }.onFailure { err ->
                showStatus("Duplizieren fehlgeschlagen: ${err.message}")
            }
        }
    }

    fun openPropertiesForMediaFile(file: MediaFileEntity) {
        val uri = Uri.parse(file.uriString)
        val diskFile = if (uri.scheme == "file" && !uri.path.isNullOrBlank()) File(uri.path!!) else null
        if (diskFile == null || !diskFile.exists()) {
            showStatus("${file.name} · ${file.mediaType.label} · ${file.sizeBytes / 1024} KB")
            return
        }
        openFileManager()
        diskFile.parentFile?.let { fmNavigateToInPane(0, it, pushHistory = true) }
        fmOpenPropertiesInspector(listOf(diskFile))
    }

    fun buildShareIntentForMedia(file: MediaFileEntity): Intent? {
        val uri = Uri.parse(file.uriString)
        val diskFile = if (uri.scheme == "file" && !uri.path.isNullOrBlank()) File(uri.path!!) else null
        return if (diskFile != null && diskFile.exists()) buildShareIntent(diskFile) else null
    }

    fun trashOrDeleteMediaFiles(files: List<MediaFileEntity>) {
        if (files.isEmpty()) return
        val activeId = audioPlayer.state.value.activeFileId
        if (files.any { it.id == activeId }) audioPlayer.stop()
        viewModelScope.launch {
            val useTrash = settings.value.fmUseTrash
            val diskTargets = files.mapNotNull { FileMetadataEngine.resolveDiskFile(it.uriString) }
            if (useTrash && diskTargets.isNotEmpty()) {
                FileOperations.moveToTrash(getApplication(), diskTargets)
            }
            files.forEach { f ->
                if (f.id > 0L) repository.deleteFile(f.id)
            }
            refreshFileManager()
            val label = if (files.size == 1) files.first().name else "${files.size} Dateien"
            showStatus(if (useTrash && diskTargets.isNotEmpty()) "In Papierkorb verschoben: $label" else "Entfernt: $label")
        }
    }

    fun deleteFile(file: MediaFileEntity) {
        if (audioPlayer.state.value.activeFileId == file.id) audioPlayer.stop()
        viewModelScope.launch {
            repository.deleteFile(file.id)
            localPrefs.update { it.copy(previewFileId = if (it.previewFileId == file.id) null else it.previewFileId) }
            showStatus("„${file.name}“ entfernt")
        }
    }

    fun toggleStar(file: MediaFileEntity) {
        viewModelScope.launch { repository.toggleStar(file.id, file.isStarred) }
    }

    fun importMediaUris(uris: List<Uri>, folderLabel: String = "Gerät/Medien") {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val count = repository.importDocumentUris(uris, folderLabel)
            showStatus(if (count > 0) "$count Dateien importiert" else "Dateien bereits vorhanden")
        }
    }

    fun importFolderTree(treeUri: Uri?) {
        if (treeUri == null) return
        viewModelScope.launch {
            val count = repository.importDocumentTree(treeUri)
            refreshDeviceLibraries(resyncSaf = false)
            _fmState.update { it.copy(libraryViewActive = true, showDashboard = false) }
            showStatus(
                if (count > 0) "Ordner dauerhaft verknüpft • $count Mediendateien geladen"
                else "Ordner dauerhaft verknüpft (alle Dateien bereits in der Bibliothek)"
            )
        }
    }

    fun removeFileFromCollection(collectionId: Long, fileId: Long) {
        viewModelScope.launch {
            repository.removeFileFromCollection(collectionId, fileId)
            showStatus("Aus Sammlung entfernt")
        }
    }

    // =========================================================================
    // VOICE MEMO RECORDING, QUICK CAMERA CAPTURE, NOTIFICATIONS & SHARE-IN
    // =========================================================================

    fun startVoiceMemoRecording(
        folderName: String = "Audio",
        filePrefix: String = "Sprachmemo"
    ) {
        audioPlayer.pauseIfPlaying()
        val audioDir = File(workspaceRoot, folderName.ifBlank { "Audio" })
        voiceMemoRecorder.startRecording(audioDir, filePrefix = filePrefix.ifBlank { "Sprachmemo" })
            .onSuccess { file ->
                showStatus("Aufnahme läuft: ${file.name}")
            }
            .onFailure { err ->
                showStatus(err.message ?: "Sprachaufnahme konnte nicht gestartet werden")
            }
    }

    fun stopAndSaveVoiceMemo() {
        val savedFile = voiceMemoRecorder.stopAndSave()
        if (savedFile == null) {
            showStatus("Aufnahme zu kurz – nicht gespeichert")
            return
        }
        viewModelScope.launch {
            val registered = repository.registerCapturedMediaFile(savedFile)
            refreshFileManager()
            showStatus(
                if (registered != null) "Sprachmemo gespeichert: ${registered.name}"
                else "Sprachmemo gespeichert: ${savedFile.name}"
            )
        }
    }

    fun cancelVoiceMemoRecording() {
        voiceMemoRecorder.cancelRecording()
        showStatus("Sprachaufnahme abgebrochen")
    }

    fun createQuickPhotoCaptureTarget(
        folderName: String = "Bilder",
        filePrefix: String = "Foto"
    ): Pair<File, Uri> =
        QuickCameraCaptureHelper.createPhotoTarget(
            getApplication(),
            File(workspaceRoot, folderName.ifBlank { "Bilder" }),
            filePrefix = filePrefix.ifBlank { "Foto" }
        )

    fun createQuickVideoCaptureTarget(
        folderName: String = "Videos",
        filePrefix: String = "Video"
    ): Pair<File, Uri> =
        QuickCameraCaptureHelper.createVideoTarget(
            getApplication(),
            File(workspaceRoot, folderName.ifBlank { "Videos" }),
            filePrefix = filePrefix.ifBlank { "Video" }
        )

    fun onQuickCameraCaptured(file: File, isVideo: Boolean) {
        viewModelScope.launch {
            val registered = repository.registerCapturedMediaFile(file)
            refreshFileManager()
            _fmState.update { it.copy(libraryViewActive = true, showDashboard = false) }
            val label = if (isVideo) "Video" else "Foto"
            showStatus(
                if (registered != null) "$label aufgenommen: ${registered.name}"
                else "$label konnte nicht gespeichert werden"
            )
        }
    }

    fun refreshPlaybackNotificationNow() {
        PlaybackNotificationHelper.updatePlaybackNotification(getApplication(), audioPlayer.state.value)
    }

    fun handleSharedFromOtherApp(
        uris: List<Uri>,
        sharedText: String?,
        sharedSubject: String?
    ) {
        viewModelScope.launch {
            var importedCount = 0
            if (uris.isNotEmpty()) {
                importedCount += repository.importDocumentUris(uris, "Geteilt")
            }
            var createdNote: MediaFileEntity? = null
            if (!sharedText.isNullOrBlank()) {
                createdNote = repository.importSharedTextNote(sharedText, sharedSubject)
                if (createdNote != null) importedCount++
            }
            refreshFileManager()
            if (uris.isEmpty() && createdNote != null) {
                openFileInMdWorkspace(createdNote)
                showStatus("Geteilter Text gespeichert: ${createdNote.name}")
            } else if (importedCount > 0) {
                openFileManager()
                _fmState.update { it.copy(libraryViewActive = true, showDashboard = false) }
                showStatus("$importedCount geteilte Dateien in SwipeDeck importiert")
            } else if (uris.isNotEmpty()) {
                openFileManager()
                showStatus("Geteilte Dateien sind bereits in deiner Bibliothek")
            }
        }
    }

    // =========================================================================
    // IMAGE COMPRESSION, FILE/ZIP COMPRESSION, MULTI-IMAGE PDF & CAPTURE HUB
    // =========================================================================

    fun compressImagesToWorkspace(
        sources: List<com.example.data.CompressionSourceItem>,
        options: com.example.data.ImageCompressOptions
    ) {
        if (sources.isEmpty()) return
        val destDir = if (_fmState.value.libraryViewActive) {
            File(workspaceRoot, "Bilder").apply { mkdirs() }
        } else {
            activeFmDir()
        }
        showStatus("Komprimiere ${sources.size} ${if (sources.size == 1) "Bild" else "Bilder"}…")
        viewModelScope.launch {
            val res = com.example.data.MediaCompressionAndPdfEngine.compressImages(
                context = getApplication(),
                sources = sources,
                destDir = destDir,
                options = options
            )
            res.onSuccess { out ->
                out.createdFiles.forEach { repository.registerCapturedMediaFile(it) }
                _fmState.update {
                    it.copy(
                        selectedPaths = emptySet(),
                        secondarySelectedPaths = emptySet(),
                        librarySelectedIds = emptySet()
                    )
                }
                refreshFileManager()
                val beforeStr = com.example.ui.components.formatFileSize(out.totalBeforeBytes)
                val afterStr = com.example.ui.components.formatFileSize(out.totalAfterBytes)
                val pct = if (out.savedPercent > 0) " (-${out.savedPercent}%)" else ""
                showStatus("${out.createdFiles.size} Bilder komprimiert: $beforeStr → $afterStr$pct")
            }.onFailure { err ->
                showStatus("Bild-Komprimierung fehlgeschlagen: ${err.message}")
            }
        }
    }

    fun compressSourcesToZip(
        sources: List<com.example.data.CompressionSourceItem>,
        archiveName: String,
        level: com.example.data.ZipCompressionLevel
    ) {
        if (sources.isEmpty()) return
        val destDir = if (_fmState.value.libraryViewActive) {
            File(workspaceRoot, "Archive").apply { mkdirs() }
        } else {
            activeFmDir()
        }
        showStatus("Erstelle ZIP-Archiv…")
        viewModelScope.launch {
            val res = com.example.data.MediaCompressionAndPdfEngine.compressSourcesToZip(
                context = getApplication(),
                sources = sources,
                destDir = destDir,
                archiveName = archiveName,
                level = level
            )
            _fmState.update {
                it.copy(
                    selectedPaths = emptySet(),
                    secondarySelectedPaths = emptySet(),
                    librarySelectedIds = emptySet()
                )
            }
            refreshFileManager()
            res.onSuccess { out ->
                val beforeStr = com.example.ui.components.formatFileSize(out.totalBeforeBytes)
                val zipStr = com.example.ui.components.formatFileSize(out.zipBytes)
                val pct = if (out.savedPercent > 0) " (-${out.savedPercent}%)" else ""
                showStatus("ZIP erstellt: ${out.zipFile.name} ($beforeStr → $zipStr$pct)")
            }.onFailure { err ->
                showStatus("ZIP fehlgeschlagen: ${err.message}")
            }
        }
    }

    fun createPdfFromImages(
        orderedImages: List<com.example.data.CompressionSourceItem>,
        options: com.example.data.PdfExportOptions
    ) {
        if (orderedImages.isEmpty()) return
        val destDir = if (_fmState.value.libraryViewActive) {
            File(workspaceRoot, "Dokumente").apply { mkdirs() }
        } else {
            activeFmDir()
        }
        showStatus("Erstelle PDF mit ${orderedImages.size} Seiten…")
        viewModelScope.launch {
            val res = com.example.data.MediaCompressionAndPdfEngine.createPdfFromImages(
                context = getApplication(),
                orderedImages = orderedImages,
                destDir = destDir,
                options = options
            )
            _fmState.update {
                it.copy(
                    selectedPaths = emptySet(),
                    secondarySelectedPaths = emptySet(),
                    librarySelectedIds = emptySet()
                )
            }
            refreshFileManager()
            res.onSuccess { out ->
                val sizeStr = com.example.ui.components.formatFileSize(out.sizeBytes)
                showStatus("PDF erstellt: ${out.pdfFile.name} (${out.pageCount} Seiten · $sizeStr)")
            }.onFailure { err ->
                showStatus("PDF-Erstellung fehlgeschlagen: ${err.message}")
            }
        }
    }

    fun getCaptureSubfolder(folderName: String): File =
        File(workspaceRoot, folderName).apply { mkdirs() }

    fun onMediaCaptureSaved(file: File, mode: com.example.media.ActiveCaptureMode) {
        viewModelScope.launch {
            val registered = repository.registerCapturedMediaFile(file)
            refreshFileManager()
            val label = when (mode) {
                com.example.media.ActiveCaptureMode.SCREEN_VIDEO -> "Bildschirmaufnahme"
                com.example.media.ActiveCaptureMode.INTERNAL_AUDIO -> "Internes Audio"
                else -> "Aufnahme"
            }
            showStatus("$label gespeichert: ${registered?.name ?: file.name}")
        }
    }

    fun onScreenshotCaptured(file: File) {
        viewModelScope.launch {
            val registered = repository.registerCapturedMediaFile(file)
            refreshFileManager()
            showStatus("Screenshot gespeichert: ${registered?.name ?: file.name}")
        }
    }

    fun stripExifAndGpsFromImages(
        sources: List<com.example.data.CompressionSourceItem>,
        overwriteLocalJpg: Boolean
    ) {
        if (sources.isEmpty()) return
        val destDir = if (_fmState.value.libraryViewActive) {
            File(workspaceRoot, "Bilder").apply { mkdirs() }
        } else {
            activeFmDir()
        }
        showStatus("Entferne EXIF- & GPS-Daten…")
        viewModelScope.launch {
            val res = com.example.data.ExifAndPdfToolsEngine.stripExifAndGps(
                context = getApplication(),
                sources = sources,
                destDir = destDir,
                overwriteLocalJpg = overwriteLocalJpg
            )
            res.onSuccess { out ->
                if (!out.overwrittenInPlace) {
                    out.outputFiles.forEach { repository.registerCapturedMediaFile(it) }
                }
                _fmState.update {
                    it.copy(
                        selectedPaths = emptySet(),
                        secondarySelectedPaths = emptySet(),
                        librarySelectedIds = emptySet()
                    )
                }
                refreshFileManager()
                val gpsNote = if (out.strippedGpsFiles > 0) " (${out.strippedGpsFiles}× GPS entfernt)" else ""
                val modeNote = if (out.overwrittenInPlace) "direkt bereinigt" else "sauber gespeichert"
                showStatus("${out.outputFiles.size} ${if (out.outputFiles.size == 1) "Bild" else "Bilder"} $modeNote$gpsNote")
            }.onFailure { err ->
                showStatus("EXIF-Bereinigung fehlgeschlagen: ${err.message}")
            }
        }
    }

    fun mergePdfFiles(
        orderedPdfs: List<com.example.data.CompressionSourceItem>,
        outputName: String,
        highQuality: Boolean
    ) {
        if (orderedPdfs.size < 2) return
        val destDir = if (_fmState.value.libraryViewActive) {
            File(workspaceRoot, "Dokumente").apply { mkdirs() }
        } else {
            activeFmDir()
        }
        showStatus("Führe ${orderedPdfs.size} PDFs zusammen…")
        viewModelScope.launch {
            val res = com.example.data.ExifAndPdfToolsEngine.mergePdfs(
                context = getApplication(),
                orderedPdfs = orderedPdfs,
                destDir = destDir,
                outputName = outputName,
                highQuality = highQuality
            )
            _fmState.update { it.copy(selectedPaths = emptySet(), secondarySelectedPaths = emptySet()) }
            refreshFileManager()
            res.onSuccess { out ->
                val sz = com.example.ui.components.formatFileSize(out.sizeBytes)
                showStatus("PDF zusammengeführt: ${out.pdfFile.name} (${out.totalPages} Seiten · $sz)")
            }.onFailure { err ->
                showStatus("PDF zusammenführen fehlgeschlagen: ${err.message}")
            }
        }
    }

    fun extractPdfPagesToNewPdf(
        sourcePdf: com.example.data.CompressionSourceItem,
        pageIndices: List<Int>,
        outputName: String,
        highQuality: Boolean
    ) {
        if (pageIndices.isEmpty()) return
        val destDir = if (_fmState.value.libraryViewActive) {
            File(workspaceRoot, "Dokumente").apply { mkdirs() }
        } else {
            activeFmDir()
        }
        showStatus("Extrahiere ${pageIndices.size} Seiten…")
        viewModelScope.launch {
            val res = com.example.data.ExifAndPdfToolsEngine.extractPdfPages(
                context = getApplication(),
                sourcePdf = sourcePdf,
                selectedPageIndices = pageIndices,
                destDir = destDir,
                outputName = outputName,
                highQuality = highQuality
            )
            _fmState.update { it.copy(selectedPaths = emptySet(), secondarySelectedPaths = emptySet()) }
            refreshFileManager()
            res.onSuccess { out ->
                val sz = com.example.ui.components.formatFileSize(out.sizeBytes)
                showStatus("PDF erstellt: ${out.pdfFile.name} (${out.totalPages} Seiten · $sz)")
            }.onFailure { err ->
                showStatus("PDF aufteilen fehlgeschlagen: ${err.message}")
            }
        }
    }

    fun exportPdfPagesAsImages(
        sourcePdf: com.example.data.CompressionSourceItem,
        pageIndices: List<Int>,
        asPng: Boolean
    ) {
        if (pageIndices.isEmpty()) return
        val destDir = File(workspaceRoot, "Bilder").apply { mkdirs() }
        showStatus("Exportiere ${pageIndices.size} PDF-Seiten als Bilder…")
        viewModelScope.launch {
            val res = com.example.data.ExifAndPdfToolsEngine.exportPdfPagesAsImages(
                context = getApplication(),
                sourcePdf = sourcePdf,
                selectedPageIndices = pageIndices,
                destDir = destDir,
                asPng = asPng
            )
            res.onSuccess { out ->
                out.imageFiles.forEach { repository.registerCapturedMediaFile(it) }
                _fmState.update { it.copy(selectedPaths = emptySet(), secondarySelectedPaths = emptySet()) }
                refreshFileManager()
                val sz = com.example.ui.components.formatFileSize(out.totalBytes)
                showStatus("${out.imageFiles.size} Seiten als Bilder in Bilder/ gespeichert ($sz)")
            }.onFailure { err ->
                showStatus("PDF-Bildexport fehlgeschlagen: ${err.message}")
            }
        }
    }

    // =========================================================================
    // STANDARDIZED OFFLINE WEB-CANVAS STUDIO & OFFLINE HTML/ZIM BROWSER
    // =========================================================================

    fun openFloatingPlaylistDropdown(collection: MediaCollectionEntity) {
        _heldFloatingPlaylist.value = collection
    }

    fun dismissFloatingPlaylistDropdown() {
        _heldFloatingPlaylist.value = null
    }

    fun hasSavedCanvasForPlaylist(collection: MediaCollectionEntity): Boolean {
        val folder = collection.folderPath.takeIf { it.isNotBlank() }?.let { File(it) }
        return WebCanvasEngine.findExistingCanvasHtml(workspaceRoot, collection.name, folder) != null
    }

    fun refreshSavedOfflineWebFiles() {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) {
                WebCanvasEngine.listOfflineWebFiles(workspaceRoot)
            }
            _savedOfflineWebFiles.value = list
        }
    }

    fun openWebCanvasOrBrowserQuick() {
        viewModelScope.launch {
            val existingCanvas = _activeWebCanvas.value ?: _pausedWebCanvasForEditing.value
            if (existingCanvas != null) {
                _activeWebCanvas.value = existingCanvas
                _pausedWebCanvasForEditing.value = null
                _webCanvasReturnSession.value = null
                return@launch
            }
            val savedFiles = withContext(Dispatchers.IO) {
                WebCanvasEngine.listOfflineWebFiles(workspaceRoot)
            }
            _savedOfflineWebFiles.value = savedFiles
            val latest = savedFiles.firstOrNull()
            if (latest != null) {
                _offlineBrowserFile.value = latest
            } else {
                openEmptyWebCanvas()
            }
        }
    }

    fun openEmptyWebCanvas(title: String = "Mein Rezept & Medien-Canvas") {
        viewModelScope.launch {
            val doc = withContext(Dispatchers.IO) {
                WebCanvasEngine.createCanvasFromMedia(
                    context = getApplication(),
                    workspaceRoot = workspaceRoot,
                    title = title,
                    sourceLabel = "Standard Offline-Canvas",
                    mediaFiles = emptyList()
                )
            }
            _heldFloatingPlaylist.value = null
            _offlineBrowserFile.value = null
            _activeWebCanvas.value = doc
            refreshSavedOfflineWebFiles()
        }
    }

    fun openPlaylistInWebCanvas(collection: MediaCollectionEntity) {
        _heldFloatingPlaylist.value = null
        val files = uiState.value.filesByCollectionId[collection.id].orEmpty()
        viewModelScope.launch {
            val doc = withContext(Dispatchers.IO) {
                val folder = collection.folderPath.takeIf { it.isNotBlank() }?.let { File(it) }
                val existingHtml = WebCanvasEngine.findExistingCanvasHtml(workspaceRoot, collection.name, folder)
                if (existingHtml != null) {
                    WebCanvasEngine.parseDocumentFromHtml(workspaceRoot, existingHtml)
                } else null
            } ?: withContext(Dispatchers.IO) {
                val folder = collection.folderPath.takeIf { it.isNotBlank() }?.let { File(it) }
                val created = WebCanvasEngine.createCanvasFromMedia(
                    context = getApplication(),
                    workspaceRoot = workspaceRoot,
                    title = collection.name,
                    sourceLabel = "Playlist: ${collection.name}",
                    mediaFiles = files,
                    preferredFolder = folder
                )
                WebCanvasEngine.saveDocumentAsOfflineHtml(workspaceRoot, created)
                created
            }
            _offlineBrowserFile.value = null
            _activeWebCanvas.value = doc
            refreshSavedOfflineWebFiles()
            refreshFileManager()
            showStatus("Web-Canvas geöffnet: ${doc.title}")
        }
    }

    fun openPlaylistInOfflineBrowser(collection: MediaCollectionEntity) {
        _heldFloatingPlaylist.value = null
        val files = uiState.value.filesByCollectionId[collection.id].orEmpty()
        viewModelScope.launch {
            val htmlFile = withContext(Dispatchers.IO) {
                val folder = collection.folderPath.takeIf { it.isNotBlank() }?.let { File(it) }
                val existing = WebCanvasEngine.findExistingCanvasHtml(workspaceRoot, collection.name, folder)
                if (existing != null) {
                    existing
                } else {
                    val created = WebCanvasEngine.createCanvasFromMedia(
                        context = getApplication(),
                        workspaceRoot = workspaceRoot,
                        title = collection.name,
                        sourceLabel = "Playlist: ${collection.name}",
                        mediaFiles = files,
                        preferredFolder = folder
                    )
                    WebCanvasEngine.saveDocumentAsOfflineHtml(workspaceRoot, created).getOrNull()
                }
            }
            if (htmlFile != null) {
                _activeWebCanvas.value = null
                _offlineBrowserFile.value = htmlFile
                refreshSavedOfflineWebFiles()
                refreshFileManager()
            } else {
                showStatus("Offline-Website konnte nicht erstellt werden")
            }
        }
    }

    fun openPlaylistInVideoStudio(collection: MediaCollectionEntity) {
        _heldFloatingPlaylist.value = null
        val files = uiState.value.filesByCollectionId[collection.id].orEmpty()
        if (files.isEmpty()) {
            showStatus("„${collection.name}“ enthält noch keine Medien für das Studio")
            return
        }
        loadMediaListIntoVideoStudio(
            projectTitle = collection.name,
            mediaFiles = files,
            returnToActiveCanvas = false
        )
    }

    fun openCurrentFolderInWebCanvas() {
        val dir = _fmState.value.currentDir
        viewModelScope.launch {
            val scanned = repository.scanDirectoryIntoLibrary(dir)
            val doc = withContext(Dispatchers.IO) {
                val existing = WebCanvasEngine.findExistingCanvasHtml(workspaceRoot, dir.name, dir)
                if (existing != null) {
                    WebCanvasEngine.parseDocumentFromHtml(workspaceRoot, existing)
                } else {
                    val created = WebCanvasEngine.createCanvasFromMedia(
                        context = getApplication(),
                        workspaceRoot = workspaceRoot,
                        title = dir.name.ifBlank { "Ordner-Canvas" },
                        sourceLabel = "Ordner: ${dir.name}",
                        mediaFiles = scanned,
                        preferredFolder = dir
                    )
                    WebCanvasEngine.saveDocumentAsOfflineHtml(workspaceRoot, created)
                    created
                }
            }
            if (doc != null) {
                _offlineBrowserFile.value = null
                _activeWebCanvas.value = doc
                refreshSavedOfflineWebFiles()
                refreshFileManager()
                showStatus("Ordner-Canvas geöffnet: ${doc.title} (${doc.blocks.size} Elemente)")
            }
        }
    }

    fun updateActiveWebCanvas(updated: WebCanvasDocument) {
        _activeWebCanvas.value = updated.copy(updatedAt = System.currentTimeMillis())
    }

    fun saveActiveWebCanvas() {
        val doc = _activeWebCanvas.value ?: return
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                WebCanvasEngine.saveDocumentAsOfflineHtml(workspaceRoot, doc)
            }
            res.onSuccess { savedFile ->
                _activeWebCanvas.value = doc.copy(htmlFilePath = savedFile.absolutePath)
                refreshSavedOfflineWebFiles()
                refreshFileManager()
                showStatus("Offline-Website gespeichert: ${savedFile.name}")
            }.onFailure { err ->
                showStatus("HTML-Speichern fehlgeschlagen: ${err.message}")
            }
        }
    }

    fun previewActiveWebCanvasInBrowser() {
        val doc = _activeWebCanvas.value ?: return
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                WebCanvasEngine.saveDocumentAsOfflineHtml(workspaceRoot, doc)
            }
            res.onSuccess { savedFile ->
                _activeWebCanvas.value = doc.copy(htmlFilePath = savedFile.absolutePath)
                _offlineBrowserFile.value = savedFile
                refreshSavedOfflineWebFiles()
                refreshFileManager()
            }.onFailure { err ->
                showStatus("Vorschau fehlgeschlagen: ${err.message}")
            }
        }
    }

    fun closeWebCanvas() {
        val doc = _activeWebCanvas.value
        if (doc != null && doc.blocks.isNotEmpty()) {
            viewModelScope.launch(Dispatchers.IO) {
                WebCanvasEngine.saveDocumentAsOfflineHtml(workspaceRoot, doc)
                refreshSavedOfflineWebFiles()
            }
        }
        _activeWebCanvas.value = null
        _pausedWebCanvasForEditing.value = null
        _webCanvasReturnSession.value = null
    }

    fun openHtmlInOfflineBrowser(file: File) {
        refreshSavedOfflineWebFiles()
        _offlineBrowserFile.value = file
    }

    fun closeOfflineBrowser() {
        _offlineBrowserFile.value = null
    }

    fun editHtmlFileInWebCanvas(file: File) {
        viewModelScope.launch {
            val parsed = withContext(Dispatchers.IO) {
                WebCanvasEngine.parseDocumentFromHtml(workspaceRoot, file)
            }
            if (parsed != null) {
                _offlineBrowserFile.value = null
                _activeWebCanvas.value = parsed
                showStatus("Web-Canvas geladen: ${parsed.title}")
            } else {
                showStatus("Diese HTML-Datei enthält keine SwipeDeck-Canvas-Daten")
            }
        }
    }

    fun addLibraryFileToActiveWebCanvas(entity: MediaFileEntity) {
        val current = _activeWebCanvas.value ?: return
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                WebCanvasEngine.appendOrReplaceMediaBlock(
                    context = getApplication(),
                    workspaceRoot = workspaceRoot,
                    doc = current,
                    entity = entity
                )
            }
            _activeWebCanvas.value = updated
            showStatus("Zum Web-Canvas hinzugefügt: ${entity.name}")
        }
    }

    /**
     * Opens a Canvas block in its native built-in SwipeDeck editor (Image Editor, Audio/Video Trimmer,
     * or Markdown Workspace) and remembers the active Web-Canvas so saving returns the edited result
     * directly onto the Canvas!
     */
    fun editWebCanvasBlockInAppEditor(block: WebCanvasBlock) {
        val currentDoc = _activeWebCanvas.value ?: return
        val allFiles = uiState.value.allFiles
        val resolvedEntity = block.sourceMediaId?.let { id -> allFiles.firstOrNull { it.id == id } }
            ?: allFiles.firstOrNull { it.uriString == block.uriString }

        if (resolvedEntity == null) {
            showStatus("Originaldatei nicht in der Bibliothek gefunden")
            return
        }

        _pausedWebCanvasForEditing.value = currentDoc
        _webCanvasReturnSession.value = WebCanvasReturnSession(
            canvasId = currentDoc.id,
            editingBlockId = block.id,
            fromVideoStudio = false
        )
        _activeWebCanvas.value = null

        when (resolvedEntity.mediaType) {
            MediaType.IMAGE -> {
                val idx = uiState.value.images.indexOfFirst { it.id == resolvedEntity.id }.coerceAtLeast(0)
                stageFlow.update {
                    it.copy(
                        context = HybridContext.IMAGE,
                        level = 2,
                        imageIndex = idx,
                        textOverlayOpen = false,
                        settingsOpen = false,
                        playlistManagerOpen = false
                    )
                }
            }
            MediaType.VIDEO -> {
                val idx = uiState.value.videos.indexOfFirst { it.id == resolvedEntity.id }.coerceAtLeast(0)
                stageFlow.update {
                    it.copy(
                        context = HybridContext.VIDEO,
                        level = 2,
                        videoIndex = idx,
                        videoPlaying = false,
                        textOverlayOpen = false,
                        settingsOpen = false,
                        playlistManagerOpen = false
                    )
                }
            }
            MediaType.AUDIO -> {
                val idx = uiState.value.audios.indexOfFirst { it.id == resolvedEntity.id }.coerceAtLeast(0)
                playAudioTrackAt(idx)
                stageFlow.update {
                    it.copy(
                        context = HybridContext.AUDIO,
                        audioEditorOpen = true,
                        settingsOpen = false,
                        playlistManagerOpen = false
                    )
                }
            }
            MediaType.TEXT -> {
                openFileInMdWorkspace(resolvedEntity)
            }
        }
    }

    /**
     * Loads selected or all Web-Canvas media blocks into MultiTrackStudioScreen so they can be
     * edited/combined together; exporting from Studio automatically adds the result back onto the Web-Canvas!
     */
    fun sendWebCanvasBlocksToVideoStudio(blocks: List<WebCanvasBlock>) {
        val currentDoc = _activeWebCanvas.value ?: return
        val allFiles = uiState.value.allFiles
        val resolvedMedia = blocks.mapNotNull { blk ->
            blk.sourceMediaId?.let { id -> allFiles.firstOrNull { it.id == id } }
                ?: allFiles.firstOrNull { it.uriString == blk.uriString }
        }.distinctBy { it.id }

        _pausedWebCanvasForEditing.value = currentDoc
        _webCanvasReturnSession.value = WebCanvasReturnSession(
            canvasId = currentDoc.id,
            editingBlockId = null,
            fromVideoStudio = true
        )
        _activeWebCanvas.value = null

        loadMediaListIntoVideoStudio(
            projectTitle = "${currentDoc.title} (Studio)",
            mediaFiles = resolvedMedia,
            returnToActiveCanvas = true,
            extraTextBlocks = blocks.filter { it.type == WebCanvasBlockType.TEXT && it.sourceMediaId == null }
        )
    }

    private fun loadMediaListIntoVideoStudio(
        projectTitle: String,
        mediaFiles: List<MediaFileEntity>,
        returnToActiveCanvas: Boolean,
        extraTextBlocks: List<WebCanvasBlock> = emptyList()
    ) {
        var proj = StudioProject(title = projectTitle.ifBlank { "Studio-Projekt" })
        var cursorMs = 0L
        mediaFiles.forEach { file ->
            val res = MultiTrackEngine.insertFileSmart(proj, file, cursorMs)
            proj = res.project
            if (file.mediaType != MediaType.AUDIO) {
                cursorMs += (res.insertedClip.durationMs).coerceIn(2500L, 8000L)
            }
        }
        extraTextBlocks.take(3).forEachIndexed { idx, txt ->
            val label = txt.title.ifBlank { txt.textContent.take(36) }
            if (label.isNotBlank()) {
                val res = MultiTrackEngine.insertQuickText(proj, label, idx * 3500L)
                proj = res.project
            }
        }
        studioUndoStack.clear()
        studioRedoStack.clear()
        _studioHistoryFlags.value = false to false
        _studioProject.value = proj
        switchToMode("STUDIO")
        val suffix = if (returnToActiveCanvas) " · Export landet automatisch im Web-Canvas" else ""
        showStatus("${mediaFiles.size} Medien im Video-Editor geladen$suffix")
    }

    fun returnFromStudioToWebCanvas() {
        val paused = _pausedWebCanvasForEditing.value ?: return
        _activeWebCanvas.value = paused
        _pausedWebCanvasForEditing.value = null
        _webCanvasReturnSession.value = null
        stageFlow.update {
            it.copy(
                audioEditorOpen = false,
                textEditorOpen = false,
                level = 0
            )
        }
    }

    private fun maybeReturnEditedMediaToWebCanvas(saved: MediaFileEntity, autoReturn: Boolean) {
        val session = _webCanvasReturnSession.value ?: return
        val pausedDoc = _pausedWebCanvasForEditing.value ?: return
        if (pausedDoc.id != session.canvasId) return

        viewModelScope.launch {
            val updatedDoc = withContext(Dispatchers.IO) {
                val next = WebCanvasEngine.appendOrReplaceMediaBlock(
                    context = getApplication(),
                    workspaceRoot = workspaceRoot,
                    doc = pausedDoc,
                    entity = saved,
                    replaceBlockId = if (session.fromVideoStudio) null else session.editingBlockId
                )
                WebCanvasEngine.saveDocumentAsOfflineHtml(workspaceRoot, next)
                next
            }
            if (autoReturn) {
                _activeWebCanvas.value = updatedDoc
                _pausedWebCanvasForEditing.value = null
                _webCanvasReturnSession.value = null
                stageFlow.update {
                    it.copy(
                        audioEditorOpen = false,
                        textEditorOpen = false,
                        level = 0
                    )
                }
                refreshSavedOfflineWebFiles()
                showStatus("Zum Web-Canvas hinzugefügt & gespeichert: ${saved.name}")
            } else {
                _pausedWebCanvasForEditing.value = updatedDoc
            }
        }
    }

    // =========================================================================
    // RECIPE NUTRITION, WEEKLY FOOD-PREP, PARALLEL TIMERS & DYNAMIC RAM MANAGER
    // =========================================================================

    fun openKitchenStudio(tab: KitchenStudioTab = KitchenStudioTab.RECIPE) {
        _kitchenStudioInitialTab.value = tab
        _kitchenStudioOpen.value = true
        viewModelScope.launch {
            val (recipes, plan) = withContext(Dispatchers.IO) {
                RecipeNutritionEngine.loadAllSavedRecipes(workspaceRoot) to
                    RecipeNutritionEngine.loadWeeklyPrepPlan(workspaceRoot)
            }
            _savedRecipes.value = recipes
            _weeklyFoodPrepPlan.value = plan
        }
    }

    fun closeKitchenStudio() {
        _kitchenStudioOpen.value = false
        // Release heavy recipe list cache immediately when leaving Kitchen Studio
        _savedRecipes.value = emptyList()
    }

    fun updateActiveRecipe(updated: RecipeDocument) {
        _activeRecipe.value = updated.copy(updatedAt = System.currentTimeMillis())
    }

    fun selectSavedRecipe(recipe: RecipeDocument) {
        _activeRecipe.value = recipe
    }

    fun createNewRecipe() {
        _activeRecipe.value = RecipeDocument(
            title = "Neues Rezept",
            baseServings = 2,
            targetPersons = 2,
            prepDays = 3,
            mealsPerDay = 1,
            shelfLifeDays = 4
        )
    }

    fun saveActiveRecipeAsMarkdown() {
        val rec = _activeRecipe.value
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                RecipeNutritionEngine.saveRecipeAsMarkdown(getApplication(), workspaceRoot, rec)
            }
            res.onSuccess { mdFile ->
                _activeRecipe.value = rec.copy(mdFilePath = mdFile.absolutePath)
                repository.registerCapturedMediaFile(mdFile)
                _savedRecipes.value = withContext(Dispatchers.IO) {
                    RecipeNutritionEngine.loadAllSavedRecipes(workspaceRoot)
                }
                refreshFileManager()
                showStatus("Rezept als .md gespeichert: Rezepte/${mdFile.name}")
            }.onFailure { err ->
                showStatus("Rezept-Export fehlgeschlagen: ${err.message}")
            }
        }
    }

    fun sendActiveRecipeToWebCanvas() {
        val rec = _activeRecipe.value
        val existingCanvas = _activeWebCanvas.value
        viewModelScope.launch {
            val (canvasDoc, htmlFile) = withContext(Dispatchers.IO) {
                // Save .md alongside so recipe stays reusable in Food-Prep & Markdown too!
                RecipeNutritionEngine.saveRecipeAsMarkdown(getApplication(), workspaceRoot, rec)
                RecipeNutritionEngine.buildWebCanvasFromRecipe(
                    context = getApplication(),
                    workspaceRoot = workspaceRoot,
                    recipe = rec,
                    existingCanvas = existingCanvas
                )
            }
            _kitchenStudioOpen.value = false
            _offlineBrowserFile.value = null
            _activeWebCanvas.value = canvasDoc
            refreshSavedOfflineWebFiles()
            refreshFileManager()
            val fileName = htmlFile?.name ?: "${WebCanvasEngine.slugify(rec.title)}.html"
            showStatus("Rezept + Nährwerte auf Web-Canvas (.html): $fileName")
        }
    }

    fun updateWeeklyFoodPrepPlan(plan: WeeklyFoodPrepPlan) {
        _weeklyFoodPrepPlan.value = plan
        viewModelScope.launch(Dispatchers.IO) {
            RecipeNutritionEngine.saveWeeklyPrepPlan(workspaceRoot, plan)
        }
    }

    fun exportWeeklyShoppingMarkdown(markdownContent: String) {
        viewModelScope.launch {
            val savedFile = withContext(Dispatchers.IO) {
                val file = File(RecipeNutritionEngine.recipesDir(workspaceRoot), "Einkaufsliste_Woche.md")
                file.writeText(markdownContent, Charsets.UTF_8)
                file
            }
            repository.registerCapturedMediaFile(savedFile)
            refreshFileManager()
            showStatus("Einkaufsliste gespeichert: Rezepte/${savedFile.name}")
        }
    }

    // Parallel Multi-Activity Timers & Integrated Alarm Clock
    fun addParallelTimer(label: String, durationSeconds: Long, colorHex: Long = 0xFF38BDF8L) {
        timerAlarmEngine.addAndStartTimer(label, durationSeconds, colorHex, autoStart = true)
        showStatus("Timer gestartet: $label (${KitchenTimerAndAlarmEngine.formatDurationMs(durationSeconds * 1000L)})")
    }

    fun toggleParallelTimer(timerId: String) = timerAlarmEngine.toggleTimerRunning(timerId)
    fun extendParallelTimer(timerId: String, extraSeconds: Long) = timerAlarmEngine.extendTimer(timerId, extraSeconds)
    fun resetParallelTimer(timerId: String) = timerAlarmEngine.resetTimer(timerId)
    fun removeParallelTimer(timerId: String) = timerAlarmEngine.removeTimer(timerId)

    fun addKitchenAlarm(label: String, hour: Int, minute: Int, repeatDays: Set<Int>) {
        timerAlarmEngine.addAlarm(label, hour, minute, repeatDays)
        showStatus("Wecker gestellt: ${KitchenTimerAndAlarmEngine.formatClockTime(hour, minute)} Uhr")
    }

    fun toggleKitchenAlarm(alarmId: String) = timerAlarmEngine.toggleAlarmEnabled(alarmId)
    fun removeKitchenAlarm(alarmId: String) = timerAlarmEngine.removeAlarm(alarmId)
    fun stopActiveTimerOrAlarm() = timerAlarmEngine.stopActiveAlert()
    fun snoozeActiveTimerOrAlarm() = timerAlarmEngine.snoozeActiveAlert(minutes = 5)

    // Module-Aware Automatic RAM Release
    fun notifyActiveMemoryModule(module: AppMemoryModule) {
        memoryController.onModuleChanged(module) { previous, next ->
            evictInactiveModuleCaches(previous, next)
        }
    }

    fun onSystemTrimMemory(level: Int) {
        memoryController.onSystemTrimMemory(level) {
            releaseAllTransientCaches()
        }
    }

    fun optimizeRamNow() {
        val freedKb = memoryController.forceOptimizeRamNow {
            releaseAllTransientCaches()
        }
        val label = if (freedKb >= 1024) "${"%.1f".format(freedKb / 1024f)} MB" else "$freedKb KB"
        showStatus("RAM optimiert ($label Cache freigegeben)")
    }

    private fun evictInactiveModuleCaches(previous: AppMemoryModule, next: AppMemoryModule) {
        if (previous == AppMemoryModule.FILE_EXPLORER && next != AppMemoryModule.FILE_EXPLORER) {
            _storageBreakdown.value = null
            _duplicateGroups.value = emptyList()
            _fmState.update { it.copy(zipBrowser = null, propertiesInspector = null) }
        }
        if (previous == AppMemoryModule.VIDEO_STUDIO && next != AppMemoryModule.VIDEO_STUDIO) {
            while (studioUndoStack.size > 5) studioUndoStack.removeFirst()
            studioRedoStack.clear()
            _studioHistoryFlags.value = studioUndoStack.isNotEmpty() to false
            _studioSavedProjectFiles.value = emptyList()
        }
        if (previous == AppMemoryModule.KITCHEN_RECIPES && next != AppMemoryModule.KITCHEN_RECIPES) {
            _savedRecipes.value = emptyList()
        }
        if (previous == AppMemoryModule.EVERYDAY_TOOLS && next != AppMemoryModule.EVERYDAY_TOOLS) {
            _everydayToolsState.value = EverydayToolsState()
        }
        if (previous == AppMemoryModule.CAD_STUDIO && next != AppMemoryModule.CAD_STUDIO) {
            _savedCadProjects.value = emptyList()
        }
        if (previous == AppMemoryModule.INFINITY_CANVAS && next != AppMemoryModule.INFINITY_CANVAS) {
            _savedInfinityProjects.value = emptyList()
        }
        if (previous == AppMemoryModule.OFFLINE_BROWSER && next != AppMemoryModule.OFFLINE_BROWSER && next != AppMemoryModule.WEB_CANVAS) {
            _savedOfflineWebFiles.value = emptyList()
        }
    }

    private fun releaseAllTransientCaches() {
        _storageBreakdown.value = null
        _duplicateGroups.value = emptyList()
        while (studioUndoStack.size > 3) studioUndoStack.removeFirst()
        studioRedoStack.clear()
        _studioHistoryFlags.value = studioUndoStack.isNotEmpty() to false
        if (!_kitchenStudioOpen.value) _savedRecipes.value = emptyList()
        if (!_everydayHubOpen.value) _everydayToolsState.value = EverydayToolsState()
        if (!_cadStudioOpen.value) _savedCadProjects.value = emptyList()
        if (!_infinityCanvasOpen.value) _savedInfinityProjects.value = emptyList()
        if (_offlineBrowserFile.value == null && _activeWebCanvas.value == null) {
            _savedOfflineWebFiles.value = emptyList()
        }
    }

    // =========================================================================
    // BASIC CAD STUDIO (2D BLUEPRINT, 3D ISOMETRY, SVG, STL & STEP AP214 EXPORT)
    // =========================================================================

    fun openCadStudio() {
        _cadStudioOpen.value = true
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                CadShapeEngine.loadAllProjects(workspaceRoot)
            }
            _savedCadProjects.value = saved
        }
    }

    fun closeCadStudio() {
        _cadStudioOpen.value = false
        _savedCadProjects.value = emptyList()
    }

    fun updateCadProject(updated: CadProject) {
        _activeCadProject.value = updated
    }

    fun selectSavedCadProject(project: CadProject) {
        _activeCadProject.value = project
    }

    private fun autoUpdatePreviewGifInBackground(
        companionFile: File,
        title: String,
        shapes: List<CadShapeItem>
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val mesh = com.example.data.Model3DPreviewAndGifEngine.buildMeshFromCadShapes(
                title = title,
                shapes = shapes,
                maxPreviewTriangles = 900
            ) ?: return@launch
            val outGif = com.example.data.Model3DPreviewAndGifEngine.previewGifFileFor(companionFile)
            val gifFile = com.example.data.Model3DPreviewAndGifEngine.export3DPreviewGif(mesh, outGif)
            if (gifFile != null) {
                repository.registerCapturedMediaFile(gifFile)
                withContext(Dispatchers.Main) {
                    refresh3DLibrary()
                }
            }
        }
    }

    fun saveActiveCadProject() {
        val proj = _activeCadProject.value
        viewModelScope.launch {
            val savedFile = withContext(Dispatchers.IO) {
                CadShapeEngine.saveProject(workspaceRoot, proj)
            }
            _savedCadProjects.value = withContext(Dispatchers.IO) {
                CadShapeEngine.loadAllProjects(workspaceRoot)
            }
            refreshFileManager()
            autoUpdatePreviewGifInBackground(savedFile, proj.name, proj.shapes)
            showStatus("CAD-Projekt + Auto-Vorschau gespeichert: CAD/${savedFile.name}")
        }
    }

    fun exportActiveCadToSvg(
        shapesOverride: List<CadShapeItem> = _activeCadProject.value.shapes,
        nameSuffix: String = "",
        unitSymbol: String = "mm"
    ) {
        val proj = _activeCadProject.value
        viewModelScope.launch {
            val exportName = if (nameSuffix.isBlank()) proj.name else "${proj.name}_$nameSuffix"
            val svgFile = withContext(Dispatchers.IO) {
                CadShapeEngine.exportShapesToSvg(workspaceRoot, exportName, shapesOverride, unitSymbol)
            }
            repository.registerCapturedMediaFile(svgFile)
            refreshFileManager()
            showStatus("2D-SVG ($unitSymbol) exportiert: CAD/${svgFile.name}")
        }
    }

    fun exportActiveCadToStl(
        shapesOverride: List<CadShapeItem> = _activeCadProject.value.shapes,
        nameSuffix: String = ""
    ) {
        val proj = _activeCadProject.value
        viewModelScope.launch {
            val stlFile = withContext(Dispatchers.IO) {
                CadShapeEngine.exportToStl(workspaceRoot, proj, shapesOverride, nameSuffix)
            }
            repository.registerCapturedMediaFile(stlFile)
            refreshFileManager()
            autoUpdatePreviewGifInBackground(stlFile, proj.name, shapesOverride)
            showStatus("3D-Druck-STL (0,01mm + Auto-GIF) exportiert: CAD/${stlFile.name}")
        }
    }

    fun exportActiveCadToStep(
        shapesOverride: List<CadShapeItem> = _activeCadProject.value.shapes,
        nameSuffix: String = ""
    ) {
        val proj = _activeCadProject.value
        viewModelScope.launch {
            val stepFile = withContext(Dispatchers.IO) {
                CadShapeEngine.exportToStep(workspaceRoot, proj, shapesOverride, nameSuffix)
            }
            repository.registerCapturedMediaFile(stepFile)
            refreshFileManager()
            autoUpdatePreviewGifInBackground(stepFile, proj.name, shapesOverride)
            showStatus("ISO-10303 STEP AP214 (+ Auto-GIF) exportiert: CAD/${stepFile.name}")
        }
    }

    fun exportActiveCadToObj(
        shapesOverride: List<CadShapeItem> = _activeCadProject.value.shapes,
        nameSuffix: String = ""
    ) {
        val proj = _activeCadProject.value
        viewModelScope.launch {
            val objFile = withContext(Dispatchers.IO) {
                CadShapeEngine.exportToObj(workspaceRoot, proj, shapesOverride, nameSuffix)
            }
            repository.registerCapturedMediaFile(objFile)
            refreshFileManager()
            autoUpdatePreviewGifInBackground(objFile, proj.name, shapesOverride)
            showStatus("Farbiges 3D-OBJ + MTL (+ Auto-GIF) exportiert: CAD/${objFile.name}")
        }
    }

    fun exportActiveCad360Mp4(
        shapesOverride: List<CadShapeItem> = _activeCadProject.value.shapes,
        nameSuffix: String = ""
    ) {
        val proj = _activeCadProject.value
        val exportShapes = shapesOverride.ifEmpty { proj.shapes }
        viewModelScope.launch {
            showStatus("Rendere 360°-Turntable MP4-Video…")
            val mp4File = withContext(Dispatchers.IO) {
                val mesh = com.example.data.Model3DPreviewAndGifEngine.buildMeshFromCadShapes(
                    title = proj.name,
                    shapes = exportShapes,
                    maxPreviewTriangles = 1500
                ) ?: return@withContext null
                val safeName = proj.name.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "CAD" }
                val suffix = if (nameSuffix.isBlank()) "" else "_$nameSuffix"
                val outMp4 = File(CadShapeEngine.cadDir(workspaceRoot), "${safeName}${suffix}_360.mp4")
                com.example.media.SmartMediaBridge.export3DMeshTurntableMp4(mesh, outMp4)
            }
            if (mp4File != null) {
                repository.registerCapturedMediaFile(mp4File)
                refreshFileManager()
                showStatus("360° MP4-Video gespeichert: CAD/${mp4File.name}")
            } else {
                showStatus("360° MP4-Video konnte nicht erstellt werden.")
            }
        }
    }

    fun shareActiveCadStl(
        shapesOverride: List<CadShapeItem> = _activeCadProject.value.shapes,
        nameSuffix: String = ""
    ) {
        val proj = _activeCadProject.value
        viewModelScope.launch {
            val stlFile = withContext(Dispatchers.IO) {
                CadShapeEngine.exportToStl(workspaceRoot, proj, shapesOverride.ifEmpty { proj.shapes }, nameSuffix)
            }
            val ok = com.example.media.SmartMediaBridge.shareFile(getApplication(), stlFile, "3D-Modell teilen")
            if (!ok) showStatus("Teilen nicht möglich: ${stlFile.name}")
        }
    }

    fun export3DFileTurntableMp4(file: File) {
        viewModelScope.launch {
            showStatus("Rendere 360° MP4-Video für ${file.name}…")
            val mp4File = withContext(Dispatchers.IO) {
                val mesh = com.example.data.Model3DPreviewAndGifEngine.loadMeshFromFile(file, maxPreviewTriangles = 1500)
                    ?: return@withContext null
                val base = file.name.removeSuffix(".cad.json").substringBeforeLast('.').ifBlank { "Model3D" }
                val outMp4 = File(file.parentFile ?: CadShapeEngine.cadDir(workspaceRoot), "${base}_360.mp4")
                com.example.media.SmartMediaBridge.export3DMeshTurntableMp4(mesh, outMp4)
            }
            if (mp4File != null) {
                repository.registerCapturedMediaFile(mp4File)
                refreshFileManager()
                showStatus("360° MP4 gespeichert: ${mp4File.name}")
            } else {
                showStatus("360° MP4 konnte nicht gerendert werden.")
            }
        }
    }

    fun shareWorkspaceFile(file: File) {
        val ok = com.example.media.SmartMediaBridge.shareFile(getApplication(), file, "Datei teilen")
        if (!ok) showStatus("Datei konnte nicht geteilt werden.")
    }

    fun exportAudioSpectrumMp4(title: String, monoPcm: FloatArray?) {
        viewModelScope.launch {
            showStatus("Rendere animiertes Audio-Spektrum MP4…")
            val mp4File = withContext(Dispatchers.IO) {
                val shortPcm = if (monoPcm != null && monoPcm.isNotEmpty()) {
                    ShortArray(monoPcm.size) { i ->
                        (monoPcm[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                    }
                } else {
                    ShortArray(0)
                }
                val safe = title.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "Spatial_Audio" }
                val outDir = File(workspaceRoot, "Videos").apply { if (!exists()) mkdirs() }
                val outMp4 = File(outDir, "${safe}_Spektrum_${System.currentTimeMillis() % 10000}.mp4")
                com.example.media.SmartMediaBridge.exportAudioSpectrumVideoMp4(title, shortPcm, outMp4)
            }
            if (mp4File != null) {
                repository.registerCapturedMediaFile(mp4File)
                refreshFileManager()
                showStatus("Spektrum-Video gespeichert: Videos/${mp4File.name}")
            } else {
                showStatus("Spektrum-MP4 konnte nicht erstellt werden.")
            }
        }
    }

    // =========================================================================
    // 3D-DATEI-VIEWER, 3D-BIBLIOTHEK & 360°-VORSCHAU-GIF ROUNDTRIP (EXPLORER ↔ CAD)
    // =========================================================================

    fun open3DModelViewer(file: File) {
        _active3DViewerFile.value = file
    }

    fun close3DModelViewer() {
        _active3DViewerFile.value = null
    }

    fun open3DLibrary(fromCad: Boolean = false) {
        _library3DLaunchedFromCad.value = fromCad
        _library3DOpen.value = true
        refresh3DLibrary()
    }

    fun close3DLibrary() {
        _library3DOpen.value = false
    }

    fun refresh3DLibrary() {
        viewModelScope.launch {
            val scanned = withContext(Dispatchers.IO) {
                com.example.data.Model3DPreviewAndGifEngine.scanWorkspace3DLibrary(workspaceRoot)
            }
            _library3DItems.value = scanned
        }
    }

    // =========================================================================
    // UNIVERSELLER DATEI-KONVERTER (DATEI -> DATEI) & SMART-PIPELINES
    // =========================================================================

    fun openUniversalConverter(sources: List<com.example.data.CompressionSourceItem> = emptyList()) {
        _universalConverterSources.value = sources
    }

    fun openUniversalConverterForMedia(files: List<MediaFileEntity>) {
        val sources = files.map { com.example.data.MediaCompressionAndPdfEngine.fromMediaEntity(it) }
        _universalConverterSources.value = sources
    }

    fun closeUniversalConverter() {
        _universalConverterSources.value = null
    }

    fun onUniversalConversionCompleted(result: com.example.data.UniversalConversionResult) {
        refreshFileManager()
        refresh3DLibrary()
        showStatus(result.summary)
    }

    fun insert3DFileIntoCad(file: File, replaceProject: Boolean = false) {
        viewModelScope.launch {
            if (replaceProject && file.name.lowercase().endsWith(".cad.json")) {
                val loaded = withContext(Dispatchers.IO) { CadShapeEngine.loadProjectFile(file) }
                if (loaded != null) {
                    _activeCadProject.value = loaded
                    _active3DViewerFile.value = null
                    _library3DOpen.value = false
                    openCadStudio()
                    showStatus("CAD-Projekt aus Bibliothek geladen: ${loaded.name}")
                    return@launch
                }
            }
            val importedShapes = withContext(Dispatchers.IO) {
                com.example.data.Model3DPreviewAndGifEngine.importAny3DFileToCadShapes(file)
            }
            if (importedShapes.isEmpty()) {
                showStatus("3D-Datei konnte nicht in den CAD-Editor importiert werden.")
                return@launch
            }
            val cur = _activeCadProject.value
            val appSet = settings.value
            val next = if (replaceProject) {
                val placed = if (appSet.cadAutoGroundOnImport) {
                    CadShapeEngine.smartPlaceInsertedShapes(emptyList(), importedShapes)
                } else {
                    importedShapes
                }
                cur.copy(
                    name = file.name.removeSuffix(".cad.json").substringBeforeLast('.').ifBlank { cur.name },
                    shapes = placed,
                    gridSnapMm = appSet.cadDefaultGridStepMm,
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                val smartPlaced = if (appSet.cadAutoGroundOnImport) {
                    CadShapeEngine.smartPlaceInsertedShapes(cur.shapes, importedShapes)
                } else {
                    importedShapes
                }
                cur.copy(
                    shapes = cur.shapes + smartPlaced,
                    gridSnapMm = appSet.cadDefaultGridStepMm,
                    updatedAt = System.currentTimeMillis()
                )
            }
            _activeCadProject.value = next
            _active3DViewerFile.value = null
            _library3DOpen.value = false
            openCadStudio()
            val groundNote = if (appSet.cadAutoGroundOnImport) " automatisch bei Z=0" else ""
            showStatus("${importedShapes.size} 3D-Element(e) aus „${file.name}“$groundNote eingefügt!")
        }
    }

    fun export3DFilePreviewGif(file: File) {
        viewModelScope.launch {
            showStatus("Rendere animierte 360°-Vorschau-GIF für ${file.name}…")
            val gifFile = withContext(Dispatchers.IO) {
                val mesh = com.example.data.Model3DPreviewAndGifEngine.loadMeshFromFile(file, maxPreviewTriangles = 1200)
                    ?: return@withContext null
                val outGif = com.example.data.Model3DPreviewAndGifEngine.previewGifFileFor(file)
                com.example.data.Model3DPreviewAndGifEngine.export3DPreviewGif(mesh, outGif)
            }
            if (gifFile != null) {
                repository.registerCapturedMediaFile(gifFile)
                refreshFileManager()
                refresh3DLibrary()
                showStatus("360°-Vorschau-GIF gespeichert: ${gifFile.name}")
            } else {
                showStatus("Vorschau-GIF konnte nicht erstellt werden.")
            }
        }
    }

    fun exportActiveCadBackToLibrary(shapes: List<CadShapeItem>, unitSuffix: String = "") {
        val proj = _activeCadProject.value
        val exportShapes = shapes.ifEmpty { proj.shapes }
        viewModelScope.launch {
            showStatus("Exportiere 3D-Modell + animierte 360°-GIF in Bibliothek…")
            val (cadFile, stlFile, gifFile) = withContext(Dispatchers.IO) {
                val savedCad = CadShapeEngine.saveProject(workspaceRoot, proj)
                val savedStl = CadShapeEngine.exportToStl(workspaceRoot, proj, exportShapes, unitSuffix)
                val mesh = com.example.data.Model3DPreviewAndGifEngine.buildMeshFromCadShapes(proj.name, exportShapes, maxPreviewTriangles = 1200)
                val savedGif = if (mesh != null) {
                    val outGif = com.example.data.Model3DPreviewAndGifEngine.previewGifFileFor(savedStl)
                    com.example.data.Model3DPreviewAndGifEngine.export3DPreviewGif(mesh, outGif)
                } else null
                Triple(savedCad, savedStl, savedGif)
            }
            repository.registerCapturedMediaFile(stlFile)
            if (gifFile != null) repository.registerCapturedMediaFile(gifFile)
            _savedCadProjects.value = withContext(Dispatchers.IO) { CadShapeEngine.loadAllProjects(workspaceRoot) }
            refreshFileManager()
            refresh3DLibrary()
            refreshRecentDashboardItems()
            showStatus("Zurück in 3D-Bibliothek exportiert: ${cadFile.name}, ${stlFile.name} & 360°-GIF!")
        }
    }

    fun sendActiveCadToWebCanvas(
        shapesOverride: List<CadShapeItem>,
        nameSuffix: String,
        unitSymbol: String
    ) {
        val proj = _activeCadProject.value
        viewModelScope.launch {
            val exportName = if (nameSuffix.isBlank()) proj.name else "${proj.name}_$nameSuffix"
            val svgFile = withContext(Dispatchers.IO) {
                CadShapeEngine.exportShapesToSvg(workspaceRoot, exportName, shapesOverride, unitSymbol)
            }
            val entity = repository.registerCapturedMediaFile(svgFile)
            refreshFileManager()
            if (entity != null) {
                _cadStudioOpen.value = false
                openOrAppendFileInWebCanvas("CAD · ${proj.name}", entity)
            } else {
                showStatus("CAD-SVG gespeichert: CAD/${svgFile.name}")
            }
        }
    }

    // =========================================================================
    // 3D / 8D SPATIAL AUDIO & AUDIO-WERKZEUGKASTEN (FULL-SONG STREAMING WAV)
    // =========================================================================

    fun openAudioToolbox() {
        audioPlayer.pauseIfPlaying()
        _audioToolboxOpen.value = true
    }

    fun closeAudioToolbox() {
        _audioToolboxOpen.value = false
    }

    fun exportSpatialAudioWav(
        baseName: String,
        trackUri: Uri?,
        sourceMono: FloatArray?,
        config: SpatialConfig
    ) {
        viewModelScope.launch {
            val label = if (config.mode8D) "8D" else "3D"
            showStatus(if (trackUri != null) "Streame kompletten Song als $label-WAV…" else "Rendere $label-WAV…")
            val wavFile = withContext(Dispatchers.IO) {
                if (trackUri != null) {
                    AudioSpatialToolboxEngine.exportFullAudioUriStreamingWav(
                        context = getApplication(),
                        workspaceRoot = workspaceRoot,
                        uri = trackUri,
                        baseName = baseName,
                        config = config
                    ) ?: AudioSpatialToolboxEngine.exportSpatialWav(workspaceRoot, baseName, sourceMono, config)
                } else {
                    AudioSpatialToolboxEngine.exportSpatialWav(workspaceRoot, baseName, sourceMono, config)
                }
            }
            repository.registerCapturedMediaFile(wavFile)
            refreshFileManager()
            showStatus("Spatial-Audio gespeichert: AudioSpatial/${wavFile.name}")
        }
    }

    fun sendSpatialWavToVideoStudio(
        baseName: String,
        trackUri: Uri?,
        sourceMono: FloatArray?,
        config: SpatialConfig
    ) {
        viewModelScope.launch {
            showStatus("Rendere 8D/3D-Audio für Video-Studio…")
            val wavFile = withContext(Dispatchers.IO) {
                if (trackUri != null) {
                    AudioSpatialToolboxEngine.exportFullAudioUriStreamingWav(
                        context = getApplication(),
                        workspaceRoot = workspaceRoot,
                        uri = trackUri,
                        baseName = baseName,
                        config = config
                    ) ?: AudioSpatialToolboxEngine.exportSpatialWav(workspaceRoot, baseName, sourceMono, config)
                } else {
                    AudioSpatialToolboxEngine.exportSpatialWav(workspaceRoot, baseName, sourceMono, config)
                }
            }
            val entity = repository.registerCapturedMediaFile(wavFile)
            refreshFileManager()
            if (entity != null) {
                _audioToolboxOpen.value = false
                studioInsertFile(entity, 0L)
                switchToMode("STUDIO")
                showStatus("8D/3D-Spur direkt ins Multi-Spur-Studio geladen!")
            } else {
                showStatus("Spatial-Audio gespeichert: AudioSpatial/${wavFile.name}")
            }
        }
    }

    // =========================================================================
    // INFINITY CANVAS (UNENDLICHES BILD-IN-BILD ZOOM-MALEN)
    // =========================================================================

    fun openInfinityCanvas() {
        _infinityCanvasOpen.value = true
        viewModelScope.launch {
            val all = withContext(Dispatchers.IO) {
                InfinityCanvasEngine.loadAllProjects(workspaceRoot)
            }
            _savedInfinityProjects.value = all
            if (all.isNotEmpty() && _activeInfinityProject.value.nodes.size <= 3 && _activeInfinityProject.value.name == "Unendlichkeit_01") {
                _activeInfinityProject.value = all.first()
            }
        }
    }

    fun closeInfinityCanvas() {
        _infinityCanvasOpen.value = false
        _savedInfinityProjects.value = emptyList()
    }

    fun updateInfinityProject(updated: InfinityCanvasProject) {
        _activeInfinityProject.value = updated
    }

    fun selectSavedInfinityProject(project: InfinityCanvasProject) {
        _activeInfinityProject.value = project
        showStatus("Projekt geladen: ${project.name}")
    }

    fun createNewInfinityProject(name: String) {
        _activeInfinityProject.value = InfinityCanvasEngine.createEmptyProject(name)
        showStatus("Neues Infinity-Projekt: $name")
    }

    fun saveActiveInfinityProject() {
        val proj = _activeInfinityProject.value
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                InfinityCanvasEngine.saveProject(workspaceRoot, proj)
            }
            _savedInfinityProjects.value = withContext(Dispatchers.IO) {
                InfinityCanvasEngine.loadAllProjects(workspaceRoot)
            }
            refreshFileManager()
            showStatus("Infinity Canvas gespeichert: InfinityCanvas/${saved.name}")
        }
    }

    fun exportActiveInfinityPng(activeNodeId: String, depth: Int) {
        val proj = _activeInfinityProject.value
        viewModelScope.launch {
            val pngFile = withContext(Dispatchers.IO) {
                InfinityCanvasEngine.exportCurrentViewPng(workspaceRoot, proj, activeNodeId, depth, getApplication())
            }
            repository.registerCapturedMediaFile(pngFile)
            refreshFileManager()
            showStatus("Infinity PNG exportiert: InfinityCanvas/${pngFile.name}")
        }
    }

    fun exportInfinityAutoDiveVideo(sendToStudio: Boolean) {
        val proj = _activeInfinityProject.value
        viewModelScope.launch {
            showStatus("Rendere ∞ Reise als 6s H.264 MP4-Video…")
            val mp4File = withContext(Dispatchers.IO) {
                InfinityCanvasEngine.exportAutoDiveVideoMp4(workspaceRoot, proj, getApplication())
            }
            if (mp4File == null) {
                showStatus("MP4-Video konnte auf diesem Gerät nicht kodiert werden.")
                return@launch
            }
            val entity = repository.registerCapturedMediaFile(mp4File)
            refreshFileManager()
            if (sendToStudio && entity != null) {
                _infinityCanvasOpen.value = false
                studioInsertFile(entity, 0L)
                switchToMode("STUDIO")
                showStatus("∞ Reise-Video direkt ins Multi-Spur-Studio geladen!")
            } else {
                showStatus("∞ Reise MP4 gespeichert: InfinityCanvas/${mp4File.name}")
            }
        }
    }

    fun exportInfinityTimelapseVideo(activeNodeId: String, sendToStudio: Boolean) {
        val proj = _activeInfinityProject.value
        viewModelScope.launch {
            showStatus("Rendere Mal-Zeitraffer als H.264 MP4-Video…")
            val mp4File = withContext(Dispatchers.IO) {
                InfinityCanvasEngine.exportTimelapseVideoMp4(workspaceRoot, proj, activeNodeId, getApplication())
            }
            if (mp4File == null) {
                showStatus("Zeitraffer-Video konnte nicht erstellt werden (mindestens ein Strich nötig).")
                return@launch
            }
            val entity = repository.registerCapturedMediaFile(mp4File)
            refreshFileManager()
            if (sendToStudio && entity != null) {
                _infinityCanvasOpen.value = false
                studioInsertFile(entity, 0L)
                switchToMode("STUDIO")
                showStatus("Zeitraffer-Video direkt ins Multi-Spur-Studio geladen!")
            } else {
                showStatus("Zeitraffer MP4 gespeichert: InfinityCanvas/${mp4File.name}")
            }
        }
    }

    fun sendActiveInfinityToWebCanvas(activeNodeId: String, depth: Int) {
        val proj = _activeInfinityProject.value
        viewModelScope.launch {
            val pngFile = withContext(Dispatchers.IO) {
                InfinityCanvasEngine.exportCurrentViewPng(workspaceRoot, proj, activeNodeId, depth, getApplication())
            }
            val entity = repository.registerCapturedMediaFile(pngFile)
            refreshFileManager()
            if (entity != null) {
                _infinityCanvasOpen.value = false
                openOrAppendFileInWebCanvas("Infinity · ${proj.name}", entity)
            } else {
                showStatus("Infinity PNG gespeichert: InfinityCanvas/${pngFile.name}")
            }
        }
    }

    // =========================================================================
    // OFFLINE QR-CODE & FARBPALETTEN-STUDIO + CROSS-MODULE WEB-CANVAS BRIDGE
    // =========================================================================

    fun openQrColorStudio() {
        _qrColorStudioOpen.value = true
        viewModelScope.launch {
            _qrHistory.value = withContext(Dispatchers.IO) {
                QrColorEngine.loadQrHistory(workspaceRoot)
            }
        }
    }

    fun closeQrColorStudio() {
        _qrColorStudioOpen.value = false
    }

    fun exportQrPng(label: String, payload: String, fgArgb: Int, bgArgb: Int) {
        viewModelScope.launch {
            val (pngFile, history) = withContext(Dispatchers.IO) {
                val f = QrColorEngine.exportQrPng(workspaceRoot, label, payload, fgArgb, bgArgb)
                val h = QrColorEngine.saveQrHistoryEntry(
                    workspaceRoot,
                    QrHistoryEntry(label = label, payload = payload, fgArgb = fgArgb, bgArgb = bgArgb)
                )
                f to h
            }
            _qrHistory.value = history
            repository.registerCapturedMediaFile(pngFile)
            refreshFileManager()
            showStatus("QR-Code PNG gespeichert: QR_Studio/${pngFile.name}")
        }
    }

    fun exportQrCardPng(title: String, subtitle: String, payload: String, fgArgb: Int, bgArgb: Int) {
        viewModelScope.launch {
            val (cardFile, history) = withContext(Dispatchers.IO) {
                val f = QrColorEngine.exportQrCardPng(workspaceRoot, title, subtitle, payload, fgArgb, bgArgb)
                val h = QrColorEngine.saveQrHistoryEntry(
                    workspaceRoot,
                    QrHistoryEntry(label = title.ifBlank { "QR-Karte" }, payload = payload, fgArgb = fgArgb, bgArgb = bgArgb)
                )
                f to h
            }
            _qrHistory.value = history
            repository.registerCapturedMediaFile(cardFile)
            refreshFileManager()
            showStatus("QR Druck-Karte gespeichert: QR_Studio/${cardFile.name}")
        }
    }

    fun applyAppAccentColor(colorHex: Long) {
        updateSettings { it.copy(accentColorHex = colorHex) }
        showStatus("App-Akzentfarbe live aktualisiert!")
    }

    fun sendQrToWebCanvas(label: String, payload: String, fgArgb: Int, bgArgb: Int) {
        viewModelScope.launch {
            val pngFile = withContext(Dispatchers.IO) {
                QrColorEngine.exportQrPng(workspaceRoot, label, payload, fgArgb, bgArgb)
            }
            val entity = repository.registerCapturedMediaFile(pngFile)
            refreshFileManager()
            if (entity != null) {
                _qrColorStudioOpen.value = false
                openOrAppendFileInWebCanvas("QR · $label", entity)
            }
        }
    }

    private suspend fun openOrAppendFileInWebCanvas(title: String, entity: MediaFileEntity) {
        val current = _activeWebCanvas.value
        val doc = withContext(Dispatchers.IO) {
            if (current != null) {
                WebCanvasEngine.appendOrReplaceMediaBlock(getApplication(), workspaceRoot, current, entity)
            } else {
                WebCanvasEngine.createCanvasFromMedia(
                    context = getApplication(),
                    workspaceRoot = workspaceRoot,
                    title = title,
                    sourceLabel = "Studio-Bridge",
                    mediaFiles = listOf(entity)
                )
            }
        }
        _heldFloatingPlaylist.value = null
        _offlineBrowserFile.value = null
        _activeWebCanvas.value = doc
        refreshSavedOfflineWebFiles()
        showStatus("Direkt im Web-Canvas geöffnet: ${entity.name}")
    }

    // =========================================================================
    // ALLTAGS-HUB (EINKAUFSLISTE, TO-DO, HAUSHALTSBUCH, RECHNER, READER, SENSOREN)
    // =========================================================================

    fun openEverydayHub(tab: EverydayHubTab = EverydayHubTab.SHOPPING_TODO) {
        _everydayHubInitialTab.value = tab
        _everydayHubOpen.value = true
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                EverydayToolsEngine.loadState(workspaceRoot)
            }
            _everydayToolsState.value = loaded
        }
    }

    fun closeEverydayHub() {
        _everydayHubOpen.value = false
        _everydayToolsState.value = EverydayToolsState()
    }

    fun updateEverydayToolsState(transform: (EverydayToolsState) -> EverydayToolsState) {
        val next = transform(_everydayToolsState.value)
        _everydayToolsState.value = next
        viewModelScope.launch(Dispatchers.IO) {
            EverydayToolsEngine.saveState(workspaceRoot, next)
        }
    }

    fun importActiveRecipeToShoppingList() {
        val rec = _activeRecipe.value
        val calc = RecipeNutritionEngine.calculate(rec)
        if (calc.breakdowns.isEmpty()) {
            showStatus("Aktuelles Rezept enthält noch keine Zutaten")
            return
        }
        val newItems = calc.breakdowns.map { b ->
            val qtyStr = "${EverydayToolsEngine.formatCalcNumber(b.scaledAmount)} ${b.ingredient.unit.label}"
            ShoppingItem(
                name = b.ingredient.name,
                quantity = qtyStr,
                category = EverydayToolsEngine.guessShoppingCategory(b.ingredient.name)
            )
        }
        updateEverydayToolsState { cur ->
            val existingNames = cur.shoppingItems.map { it.name.lowercase() }.toSet()
            val toAdd = newItems.filter { it.name.lowercase() !in existingNames }
            cur.copy(shoppingItems = toAdd + cur.shoppingItems)
        }
        showStatus("${newItems.size} Zutaten aus „${rec.title}“ auf die Einkaufsliste übernommen")
    }

    fun exportEverydayBudgetMarkdown() {
        val cur = _everydayToolsState.value
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) {
                EverydayToolsEngine.exportBudgetMarkdown(workspaceRoot, cur)
            }
            repository.registerCapturedMediaFile(file)
            refreshFileManager()
            showStatus("Haushaltsbuch gespeichert: Alltag/${file.name}")
        }
    }

    // =========================================================================
    // CROSS-STUDIO BRIDGES (INFINITY -> CAD, QR -> 3D STL, CAD BOM MD+PDF)
    // =========================================================================

    fun sendInfinityNodeToCad3D(node: com.example.data.InfinityCanvasNode) {
        viewModelScope.launch {
            val cadShapes = withContext(Dispatchers.Default) {
                com.example.data.CrossStudioBridgeEngine.infinityNodeToCadShapes(
                    node = node,
                    targetMaxSpanMm = 80.0f,
                    extrudeDepthMm = 8.0f
                )
            }
            if (cadShapes.isEmpty()) {
                showStatus("Zeichne zuerst mindestens einen Strich im Infinity Canvas.")
                return@launch
            }
            val cleanName = node.title.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "Infinity_Skizze" }
            val nextProj = CadProject(
                name = "${cleanName}_3D",
                gridSnapMm = settings.value.cadDefaultGridStepMm,
                snapEnabled = true,
                shapes = cadShapes
            )
            _activeCadProject.value = nextProj
            _infinityCanvasOpen.value = false
            _cadStudioOpen.value = true
            showStatus("${cadShapes.size} Skizzen-Profile mit 0,01mm direkt ins 3D-CAD extrudiert!")
        }
    }

    fun exportQr3DReliefStl(
        label: String,
        payload: String,
        plateSizeMm: Float,
        reliefMm: Float,
        addKeychain: Boolean
    ) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                val matrix = QrColorEngine.generateQrMatrix(payload)
                val outDir = CadShapeEngine.cadDir(workspaceRoot)
                com.example.data.CrossStudioBridgeEngine.exportQrReliefStl(
                    qrMatrix = matrix,
                    label = label,
                    outDir = outDir,
                    plateSizeMm = plateSizeMm,
                    baseThicknessMm = 2.40f,
                    reliefHeightMm = reliefMm,
                    addKeychainTab = addKeychain
                )
            }
            repository.registerCapturedMediaFile(res.stlFile)
            refreshFileManager()
            showStatus("3D-QR STL gespeichert: CAD/${res.stlFile.name} (${res.triangleCount} Dreiecke · ${CadShapeEngine.formatMm(res.plateWidthMm)}mm)")
        }
    }

    fun exportActiveCadBom(shapes: List<CadShapeItem>, material: CadShapeEngine.CadMaterial) {
        val proj = _activeCadProject.value
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                val outDir = CadShapeEngine.cadDir(workspaceRoot)
                com.example.data.CrossStudioBridgeEngine.exportCadBomDocuments(
                    project = proj,
                    shapes = shapes,
                    material = material,
                    outDir = outDir
                )
            }
            repository.registerCapturedMediaFile(res.markdownFile)
            repository.registerCapturedMediaFile(res.pdfFile)
            refreshFileManager()
            val warnText = if (res.thinWallCount > 0) " · ⚠ ${res.thinWallCount} dünne Wand" else " · Druck-Check OK"
            showStatus("BOM exportiert: ${res.pdfFile.name} & .md (${res.totalParts} Teile, ${String.format(java.util.Locale.GERMANY, "%.1f", res.totalWeightGrams)}g)$warnText")
        }
    }

    fun consumeStatusMessage() = localPrefs.update { it.copy(statusMessage = null) }
    fun showStatus(message: String) = localPrefs.update { it.copy(statusMessage = message) }
}
