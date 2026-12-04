package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppSettings
import com.example.data.AssignmentAction
import com.example.data.CollectionKind
import com.example.data.CollectionWithCount
import com.example.data.DeckViewMode
import com.example.data.EditFilter
import com.example.data.ExplorerSortOrder
import com.example.data.FileOperations
import com.example.data.MediaCollectionEntity
import com.example.data.MediaFileEntity
import com.example.data.MediaRepository
import com.example.data.MediaType
import com.example.data.SettingsAnchor
import com.example.data.SettingsRepository
import com.example.data.SwipeBindingEntity
import com.example.data.SwipeDeckDatabase
import com.example.data.SwipeDirection
import com.example.media.AudioPlaybackState
import com.example.media.AudioPlayerController
import com.example.ui.screens.ClipboardState
import com.example.ui.screens.FileManagerUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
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
    DECK // Optional 4x Parallel Tinder Sortier-Deck
}

data class PendingFirstAssign(
    val playlist: MediaCollectionEntity,
    val fileIds: List<Long>
)

data class PendingDeleteCopy(
    val playlist: MediaCollectionEntity,
    val file: MediaFileEntity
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

class SwipeDeckViewModel(application: Application) : AndroidViewModel(application) {

    private val database = SwipeDeckDatabase.getInstance(application)
    private val repository = MediaRepository(application, database.swipeDeckDao())
    private val settingsRepo = SettingsRepository(application)
    private val audioPlayer = AudioPlayerController(application, viewModelScope)

    private val localPrefs = MutableStateFlow(LocalUiPrefs())
    private val stageFlow = MutableStateFlow(HybridStageState())

    val settings: StateFlow<AppSettings> = settingsRepo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AppSettings()
    )

    private val workspaceRoot: File = FileOperations.workspaceRoot(application)
    private val _fmState = MutableStateFlow(FileManagerUiState(rootDir = workspaceRoot, currentDir = workspaceRoot))
    val fmState: StateFlow<FileManagerUiState> = _fmState.asStateFlow()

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
            refreshFileManager()
        }
        // Keep AudioPlayerController queue synced with live Audio library
        viewModelScope.launch {
            repository.allFiles.collect { files ->
                val audioTracks = files.filter { it.mediaType == MediaType.AUDIO }
                audioPlayer.updateQueue(audioTracks)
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
        }
    }

    override fun onCleared() {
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

    fun switchToMode(modeKey: String) {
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
        if (st.context == HybridContext.AUDIO && st.level == 0) {
            openAudioEditor()
        } else if (st.context == HybridContext.AUDIO && st.level > 0) {
            stageFlow.update { it.copy(level = (it.level - 1).coerceAtLeast(0), listSelectedIds = emptySet()) }
        }
    }

    fun openAudioTrackList() {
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

    /** Audio Level 0 (NowPlaying) — opened ONLY via tapping a track's round icon! */
    fun openNowPlayingForTrack(index: Int) {
        audioPlayer.playTrackAt(index)
        stageFlow.update {
            it.copy(
                context = HybridContext.AUDIO,
                level = 0,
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
        stageFlow.update { st ->
            when {
                st.textOverlayOpen -> st.copy(textListOpen = true)
                st.context == HybridContext.IMAGE || st.context == HybridContext.VIDEO -> {
                    st.copy(level = (st.level + 1).coerceAtMost(2), listSelectedIds = emptySet(), barsVisible = true)
                }
                else -> st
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
            st.textOverlayOpen -> stageFlow.update { it.copy(textEditorOpen = true) }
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
        if (uiState.value.currentText != null) {
            stageFlow.update { it.copy(textOverlayOpen = true, textEditorOpen = true) }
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
        val isListMultiSelect = st.listSelectedIds.isNotEmpty() && (st.level >= 1 || st.textListOpen)

        if (isListMultiSelect) {
            val targetIds = st.listSelectedIds.toList()
            val alreadyMemberIds = targetIds.filter { id ->
                state.membershipsByFileId[id].orEmpty().any { it.id == playlist.id }
            }
            if (alreadyMemberIds.size == targetIds.size) {
                // Smart Multi-Select Toggle: ALL selected items are already in this playlist -> unassign all!
                viewModelScope.launch {
                    targetIds.forEach { id ->
                        repository.unassignFileFromCollection(id, playlist, deleteCopyIfPresent = false)
                    }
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

    fun saveFloatingPlaylistOffset(playlistId: Long, x: Float, y: Float) {
        viewModelScope.launch {
            repository.updateCollectionOffset(playlistId, x, y)
        }
    }

    fun saveSwitcherOffset(x: Float, y: Float) {
        updateSettings { it.copy(switcherOffsetX = x, switcherOffsetY = y) }
    }

    // =========================================================================
    // NON-DESTRUCTIVE EDITORS (Image / Audio / Video / Text)
    // =========================================================================

    fun saveEditedImageCopy(rotation: Float, filter: EditFilter, brightness: Float) {
        val image = uiState.value.currentImage ?: return
        stageFlow.update { it.copy(isEditorSaving = true) }
        viewModelScope.launch {
            val res = repository.saveEditedImageCopy(image, rotation, filter, brightness)
            stageFlow.update { it.copy(isEditorSaving = false, level = 0) }
            res.onSuccess { saved ->
                showStatus("Kopie gespeichert: ${saved.name}")
                refreshFileManager()
            }.onFailure { err ->
                showStatus("Speichern fehlgeschlagen: ${err.message}")
            }
        }
    }

    fun saveTrimmedAudioCopy(startMs: Long, endMs: Long) {
        val track = uiState.value.currentAudio ?: return
        stageFlow.update { it.copy(isEditorSaving = true) }
        viewModelScope.launch {
            val res = repository.saveTrimmedAudioCopy(track, startMs, endMs)
            stageFlow.update { it.copy(isEditorSaving = false, audioEditorOpen = false) }
            res.onSuccess { saved ->
                showStatus("Audio-Kopie gespeichert: ${saved.name}")
                refreshFileManager()
            }.onFailure { err ->
                showStatus("Audio-Trim fehlgeschlagen: ${err.message}")
            }
        }
    }

    fun saveTrimmedVideoCopy(startMs: Long, endMs: Long) {
        val video = uiState.value.currentVideo ?: return
        stageFlow.update { it.copy(isEditorSaving = true) }
        viewModelScope.launch {
            val res = repository.saveTrimmedVideoCopy(video, startMs, endMs)
            stageFlow.update { it.copy(isEditorSaving = false, level = 0) }
            res.onSuccess { saved ->
                showStatus("Video-Kopie gespeichert: ${saved.name}")
                refreshFileManager()
            }.onFailure { err ->
                showStatus("Video-Trim fehlgeschlagen: ${err.message}")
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
    // FULL FILE MANAGER ("Vollmanager wie CX")
    // =========================================================================

    fun refreshFileManager() {
        viewModelScope.launch {
            val cur = _fmState.value
            val s = settings.value
            val entries = FileOperations.listEntries(
                dir = cur.currentDir,
                sortMode = s.fmSortMode,
                descending = s.fmSortDescending,
                showHidden = s.fmShowHidden,
                query = cur.searchQuery
            )
            _fmState.update { it.copy(entries = entries) }
        }
    }

    fun fmNavigateTo(dir: File) {
        if (!dir.exists()) dir.mkdirs()
        _fmState.update { it.copy(currentDir = dir, selectedPaths = emptySet()) }
        refreshFileManager()
    }

    fun fmNavigateUp() {
        val cur = _fmState.value.currentDir
        val parent = cur.parentFile
        if (parent != null && parent.absolutePath.startsWith(workspaceRoot.absolutePath)) {
            fmNavigateTo(parent)
        } else {
            fmNavigateTo(workspaceRoot)
        }
    }

    fun fmSetSearch(q: String) {
        _fmState.update { it.copy(searchQuery = q) }
        refreshFileManager()
    }

    fun fmToggleSelect(path: String) {
        _fmState.update { st ->
            val next = if (path in st.selectedPaths) st.selectedPaths - path else st.selectedPaths + path
            st.copy(selectedPaths = next)
        }
    }

    fun fmSelectAll() {
        _fmState.update { st ->
            val allPaths = st.entries.map { it.file.absolutePath }.toSet()
            val next = if (st.selectedPaths.size == allPaths.size) emptySet() else allPaths
            st.copy(selectedPaths = next)
        }
    }

    fun fmSelectRange() {
        _fmState.update { st ->
            if (st.selectedPaths.size < 2) return@update st
            val ordered = st.entries.map { it.file.absolutePath }
            val indices = ordered.mapIndexedNotNull { idx, p -> if (p in st.selectedPaths) idx else null }
            if (indices.size < 2) return@update st
            val rangePaths = ordered.subList(indices.first(), indices.last() + 1).toSet()
            st.copy(selectedPaths = st.selectedPaths + rangePaths)
        }
    }

    fun fmClearSelection() {
        _fmState.update { it.copy(selectedPaths = emptySet()) }
    }

    fun fmCopySelected() {
        val files = _fmState.value.entries.filter { it.file.absolutePath in _fmState.value.selectedPaths }.map { it.file }
        if (files.isEmpty()) return
        _fmState.update { it.copy(clipboard = ClipboardState(files, isCut = false), selectedPaths = emptySet()) }
        showStatus("${files.size} zum Kopieren gemerkt")
    }

    fun fmCutSelected() {
        val files = _fmState.value.entries.filter { it.file.absolutePath in _fmState.value.selectedPaths }.map { it.file }
        if (files.isEmpty()) return
        _fmState.update { it.copy(clipboard = ClipboardState(files, isCut = true), selectedPaths = emptySet()) }
        showStatus("${files.size} zum Verschieben gemerkt")
    }

    fun fmClearClipboard() {
        _fmState.update { it.copy(clipboard = ClipboardState()) }
    }

    fun fmPasteHere() {
        val cb = _fmState.value.clipboard
        val dest = _fmState.value.currentDir
        if (cb.files.isEmpty()) return
        viewModelScope.launch {
            val res = if (cb.isCut) {
                FileOperations.moveFiles(cb.files, dest)
            } else {
                FileOperations.copyFiles(cb.files, dest)
            }
            _fmState.update { it.copy(clipboard = ClipboardState()) }
            repository.scanDirectoryIntoLibrary(dest)
            refreshFileManager()
            showStatus(res.message)
        }
    }

    fun fmDeleteSelected() {
        val files = _fmState.value.entries.filter { it.file.absolutePath in _fmState.value.selectedPaths }.map { it.file }
        if (files.isEmpty()) return
        viewModelScope.launch {
            val res = FileOperations.deleteFiles(files)
            repository.syncDeletedFilesFromDisk(files)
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

    fun fmCreateFolder(name: String) {
        viewModelScope.launch {
            val res = FileOperations.createFolder(_fmState.value.currentDir, name)
            res.onSuccess {
                refreshFileManager()
                showStatus("Ordner „${it.name}“ erstellt")
            }.onFailure {
                showStatus(it.message ?: "Ordner konnte nicht erstellt werden")
            }
        }
    }

    fun fmOpenFile(file: File) {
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
                if (_fmState.value.selectedPaths.isNotEmpty()) {
                    fmClearSelection(); true
                } else if (_fmState.value.currentDir.absolutePath != workspaceRoot.absolutePath) {
                    fmNavigateUp(); true
                } else {
                    stageFlow.update { it.copy(level = 1) }; true
                }
            }
            st.level > 0 -> { stageFlow.update { it.copy(level = it.level - 1) }; true }
            st.context == HybridContext.DECK || st.context == HybridContext.AUDIO -> {
                switchToMode("IMAGE"); true
            }
            else -> false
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
            repository.renameFile(file.id, newName)
            showStatus("Umbenannt in „$newName“")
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
            showStatus(if (count > 0) "$count Mediendateien aus Ordner importiert" else "Keine neuen Dateien gefunden")
        }
    }

    fun removeFileFromCollection(collectionId: Long, fileId: Long) {
        viewModelScope.launch {
            repository.removeFileFromCollection(collectionId, fileId)
            showStatus("Aus Sammlung entfernt")
        }
    }

    fun consumeStatusMessage() = localPrefs.update { it.copy(statusMessage = null) }
    private fun showStatus(message: String) = localPrefs.update { it.copy(statusMessage = message) }
}
