package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CollectionKind
import com.example.data.CollectionWithCount
import com.example.data.DeckViewMode
import com.example.data.ExplorerSortOrder
import com.example.data.MediaCollectionEntity
import com.example.data.MediaFileEntity
import com.example.data.MediaRepository
import com.example.data.MediaType
import com.example.data.SwipeBindingEntity
import com.example.data.SwipeDeckDatabase
import com.example.data.SwipeDirection
import com.example.media.AudioPlaybackState
import com.example.media.AudioPlayerController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MainTab {
    SWIPE,
    EXPLORER,
    COLLECTIONS
}

data class SwipeDeckUiState(
    val activeTab: MainTab = MainTab.SWIPE,
    val isDarkTheme: Boolean = true,
    val deckViewMode: DeckViewMode = DeckViewMode.PARALLEL,
    val focusMediaFilter: MediaType? = null,
    val allFiles: List<MediaFileEntity> = emptyList(),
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
    val audioState: AudioPlaybackState = AudioPlaybackState()
) {
    val previewFile: MediaFileEntity?
        get() = previewFileId?.let { id -> allFiles.firstOrNull { it.id == id } }

    val availableFolders: List<String>
        get() = allFiles.map { it.folderPath }.distinct().sorted()

    val focusDeckQueue: List<MediaFileEntity>
        get() = if (focusMediaFilter == null) {
            unsortedFiles
        } else {
            unsortedFiles.filter { it.mediaType == focusMediaFilter }
        }

    val filteredExplorerFiles: List<MediaFileEntity>
        get() {
            val q = explorerSearchQuery.trim().lowercase()
            return allFiles
                .filter { file ->
                    (explorerMediaFilter == null || file.mediaType == explorerMediaFilter) &&
                        (explorerFolderFilter == null || file.folderPath == explorerFolderFilter) &&
                        (!explorerShowOnlyUnsorted || !file.isSorted) &&
                        (q.isEmpty() ||
                            file.name.lowercase().contains(q) ||
                            file.folderPath.lowercase().contains(q) ||
                            file.textPreview.lowercase().contains(q))
                }
                .let { list ->
                    when (explorerSortOrder) {
                        ExplorerSortOrder.DATE_DESC -> list.sortedByDescending { it.addedAt }
                        ExplorerSortOrder.NAME_ASC -> list.sortedBy { it.name.lowercase() }
                        ExplorerSortOrder.SIZE_DESC -> list.sortedByDescending { it.sizeBytes }
                        ExplorerSortOrder.TYPE -> list.sortedBy { it.mediaType.ordinal }
                    }
                }
        }
}

private data class LocalUiPrefs(
    val activeTab: MainTab = MainTab.SWIPE,
    val isDarkTheme: Boolean = true,
    val deckViewMode: DeckViewMode = DeckViewMode.PARALLEL,
    val focusMediaFilter: MediaType? = null,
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
    val statusMessage: String? = null
)

class SwipeDeckViewModel(application: Application) : AndroidViewModel(application) {

    private val database = SwipeDeckDatabase.getInstance(application)
    private val repository = MediaRepository(application, database.swipeDeckDao())
    private val audioPlayer = AudioPlayerController(application, viewModelScope)

    private val localPrefs = MutableStateFlow(LocalUiPrefs())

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
        audioPlayer.state
    ) { db, prefs, audio ->
        val collectionsById = db.collections.associate { it.collection.id to it.collection }
        val filesById = db.files.associateBy { it.id }

        val membershipsByFile = db.memberships
            .groupBy { it.fileId }
            .mapValues { (_, list) ->
                list.mapNotNull { collectionsById[it.collectionId] }
            }

        val filesByCol = db.memberships
            .groupBy { it.collectionId }
            .mapValues { (_, list) ->
                list.mapNotNull { filesById[it.fileId] }
            }

        val unsorted = db.files.filter { !it.isSorted && !it.isArchived }
        val byType = MediaType.entries.associateWith { type ->
            unsorted.filter { it.mediaType == type }
        }

        val validParallelSelected = prefs.parallelSelectedIds.filter { id ->
            unsorted.any { it.id == id }
        }.toSet()

        SwipeDeckUiState(
            activeTab = prefs.activeTab,
            isDarkTheme = prefs.isDarkTheme,
            deckViewMode = prefs.deckViewMode,
            focusMediaFilter = prefs.focusMediaFilter,
            allFiles = db.files,
            unsortedFiles = unsorted,
            unsortedByType = byType,
            collections = db.collections,
            floatingCollections = db.collections.filter { it.collection.isPinnedFloating },
            membershipsByFileId = membershipsByFile,
            filesByCollectionId = filesByCol,
            swipeBindings = db.bindings.associateBy { it.direction },
            undoStackSize = db.undoCount,
            parallelSelectedIds = validParallelSelected,
            explorerSearchQuery = prefs.explorerSearchQuery,
            explorerMediaFilter = prefs.explorerMediaFilter,
            explorerFolderFilter = prefs.explorerFolderFilter,
            explorerSortOrder = prefs.explorerSortOrder,
            explorerShowOnlyUnsorted = prefs.explorerShowOnlyUnsorted,
            explorerSelectedIds = prefs.explorerSelectedIds,
            selectedCollectionDetailId = prefs.selectedCollectionDetailId,
            previewFileId = prefs.previewFileId,
            showCreateCollectionDialog = prefs.showCreateCollectionDialog,
            showSwipeBindingDialog = prefs.showSwipeBindingDialog,
            showCreateTextDialog = prefs.showCreateTextDialog,
            statusMessage = prefs.statusMessage,
            audioState = audio
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SwipeDeckUiState()
    )

    init {
        viewModelScope.launch {
            repository.initializeWorkspace()
        }
    }

    override fun onCleared() {
        audioPlayer.stop()
        super.onCleared()
    }

    fun selectTab(tab: MainTab) {
        localPrefs.update { it.copy(activeTab = tab, selectedCollectionDetailId = null) }
    }

    fun toggleTheme() {
        localPrefs.update { it.copy(isDarkTheme = !it.isDarkTheme) }
    }

    fun setDeckViewMode(mode: DeckViewMode) {
        localPrefs.update { it.copy(deckViewMode = mode) }
    }

    fun setFocusMediaFilter(type: MediaType?) {
        localPrefs.update { it.copy(focusMediaFilter = type) }
    }

    fun openFocusForType(type: MediaType) {
        localPrefs.update {
            it.copy(
                activeTab = MainTab.SWIPE,
                deckViewMode = DeckViewMode.FOCUS,
                focusMediaFilter = type
            )
        }
    }

    fun toggleParallelSelection(fileId: Long) {
        localPrefs.update { prefs ->
            val updated = if (fileId in prefs.parallelSelectedIds) {
                prefs.parallelSelectedIds - fileId
            } else {
                prefs.parallelSelectedIds + fileId
            }
            prefs.copy(parallelSelectedIds = updated)
        }
    }

    fun clearParallelSelection() {
        localPrefs.update { it.copy(parallelSelectedIds = emptySet()) }
    }

    fun selectAllTopParallelCards() {
        val topIds = uiState.value.unsortedByType.values.mapNotNull { it.firstOrNull()?.id }.toSet()
        localPrefs.update { prefs ->
            if (prefs.parallelSelectedIds == topIds) {
                prefs.copy(parallelSelectedIds = emptySet())
            } else {
                prefs.copy(parallelSelectedIds = topIds)
            }
        }
    }

    fun performDirectionalSwipe(file: MediaFileEntity, direction: SwipeDirection) {
        val state = uiState.value
        val binding = state.swipeBindings[direction]
        val collectionsById = state.collections.associate { it.collection.id to it.collection }

        if (audioPlayer.state.value.activeFileId == file.id) {
            audioPlayer.stop()
        }

        viewModelScope.launch {
            when (binding?.builtInAction) {
                "COLLECTION" -> {
                    val target = binding.collectionId?.let { collectionsById[it] }
                    if (target != null) {
                        repository.assignFilesToCollection(listOf(file.id), target)
                        showStatus("${file.name} → ${target.kind.label} „${target.name}“")
                    } else {
                        repository.requeueToEnd(file.id)
                        showStatus("${file.name} nach hinten geschoben")
                    }
                }
                "ARCHIVE" -> {
                    repository.archiveFiles(listOf(file.id), binding.collectionId)
                    showStatus("${file.name} archiviert")
                }
                "REQUEUE" -> {
                    repository.requeueToEnd(file.id)
                    showStatus("${file.name} für später zurückgestellt")
                }
                else -> {
                    if (direction == SwipeDirection.LEFT) {
                        repository.archiveFiles(listOf(file.id))
                        showStatus("${file.name} übersprungen")
                    } else {
                        repository.requeueToEnd(file.id)
                        showStatus("${file.name} zurückgestellt")
                    }
                }
            }
        }
    }

    fun assignFilesToFloatingCollection(fileIds: List<Long>, collection: MediaCollectionEntity) {
        if (fileIds.isEmpty()) return
        if (audioPlayer.state.value.activeFileId in fileIds) {
            audioPlayer.stop()
        }
        viewModelScope.launch {
            repository.assignFilesToCollection(fileIds, collection)
            localPrefs.update {
                it.copy(
                    parallelSelectedIds = it.parallelSelectedIds - fileIds.toSet(),
                    explorerSelectedIds = it.explorerSelectedIds - fileIds.toSet()
                )
            }
            val label = if (fileIds.size == 1) {
                "In ${collection.kind.label} „${collection.name}“ einsortiert"
            } else {
                "${fileIds.size} Dateien parallel in „${collection.name}“ einsortiert"
            }
            showStatus(label)
        }
    }

    fun undoLastSwipe() {
        viewModelScope.launch {
            val undone = repository.undoLastAction()
            if (undone != null) {
                showStatus("Rückgängig gemacht: $undone")
            }
        }
    }

    fun resetDeckForResorting() {
        viewModelScope.launch {
            repository.resetAllSortedFlags()
            showStatus("Alle Dateien zurück im Sortier-Deck")
        }
    }

    fun sendSelectedExplorerToDeck() {
        val ids = uiState.value.explorerSelectedIds.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repository.requeueFiles(ids)
            localPrefs.update {
                it.copy(
                    explorerSelectedIds = emptySet(),
                    activeTab = MainTab.SWIPE
                )
            }
            showStatus("${ids.size} Dateien ins Sortier-Deck geladen")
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

    fun seekAudio(fileId: Long, positionMs: Long) {
        audioPlayer.seekTo(fileId, positionMs)
    }

    fun stopAudio() {
        audioPlayer.stop()
    }

    // Explorer controls
    fun setExplorerSearch(query: String) {
        localPrefs.update { it.copy(explorerSearchQuery = query) }
    }

    fun setExplorerMediaFilter(type: MediaType?) {
        localPrefs.update { it.copy(explorerMediaFilter = type) }
    }

    fun setExplorerFolderFilter(folder: String?) {
        localPrefs.update { it.copy(explorerFolderFilter = folder) }
    }

    fun setExplorerSortOrder(order: ExplorerSortOrder) {
        localPrefs.update { it.copy(explorerSortOrder = order) }
    }

    fun toggleExplorerOnlyUnsorted() {
        localPrefs.update { it.copy(explorerShowOnlyUnsorted = !it.explorerShowOnlyUnsorted) }
    }

    fun toggleExplorerSelection(fileId: Long) {
        localPrefs.update { prefs ->
            val next = if (fileId in prefs.explorerSelectedIds) {
                prefs.explorerSelectedIds - fileId
            } else {
                prefs.explorerSelectedIds + fileId
            }
            prefs.copy(explorerSelectedIds = next)
        }
    }

    fun clearExplorerSelection() {
        localPrefs.update { it.copy(explorerSelectedIds = emptySet()) }
    }

    fun openPreview(fileId: Long?) {
        localPrefs.update { it.copy(previewFileId = fileId) }
    }

    fun openCollectionDetail(collectionId: Long?) {
        localPrefs.update { it.copy(selectedCollectionDetailId = collectionId) }
    }

    fun setCreateCollectionDialogVisible(visible: Boolean) {
        localPrefs.update { it.copy(showCreateCollectionDialog = visible) }
    }

    fun setSwipeBindingDialogVisible(visible: Boolean) {
        localPrefs.update { it.copy(showSwipeBindingDialog = visible) }
    }

    fun setCreateTextDialogVisible(visible: Boolean) {
        localPrefs.update { it.copy(showCreateTextDialog = visible) }
    }

    fun createCollection(
        name: String,
        kind: CollectionKind,
        colorHex: Long,
        iconKey: String,
        isPinnedFloating: Boolean
    ) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.createCollection(name, kind, colorHex, iconKey, isPinnedFloating)
            localPrefs.update { it.copy(showCreateCollectionDialog = false) }
            showStatus("${kind.label} „${name.trim()}“ erstellt")
        }
    }

    fun toggleCollectionFloating(collection: MediaCollectionEntity) {
        viewModelScope.launch {
            repository.toggleCollectionFloating(collection.id, !collection.isPinnedFloating)
            showStatus(
                if (!collection.isPinnedFloating) "„${collection.name}“ als Floating-Button angeheftet"
                else "„${collection.name}“ aus Floating-Leiste entfernt"
            )
        }
    }

    fun deleteCollection(collection: MediaCollectionEntity) {
        viewModelScope.launch {
            repository.deleteCollection(collection.id)
            localPrefs.update {
                if (it.selectedCollectionDetailId == collection.id) {
                    it.copy(selectedCollectionDetailId = null)
                } else it
            }
            showStatus("${collection.kind.label} „${collection.name}“ gelöscht")
        }
    }

    fun removeFileFromCollection(collectionId: Long, fileId: Long) {
        viewModelScope.launch {
            repository.removeFileFromCollection(collectionId, fileId)
            showStatus("Aus Sammlung entfernt")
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
        if (audioPlayer.state.value.activeFileId == file.id) {
            audioPlayer.stop()
        }
        viewModelScope.launch {
            repository.deleteFile(file.id)
            localPrefs.update {
                it.copy(
                    previewFileId = if (it.previewFileId == file.id) null else it.previewFileId,
                    explorerSelectedIds = it.explorerSelectedIds - file.id,
                    parallelSelectedIds = it.parallelSelectedIds - file.id
                )
            }
            showStatus("„${file.name}“ entfernt")
        }
    }

    fun toggleStar(file: MediaFileEntity) {
        viewModelScope.launch {
            repository.toggleStar(file.id, file.isStarred)
        }
    }

    fun importMediaUris(uris: List<Uri>, folderLabel: String = "Gerät/Medien") {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val count = repository.importDocumentUris(uris, folderLabel)
            showStatus(
                if (count > 0) "$count Dateien importiert und bereit zum Sortieren"
                else "Dateien bereits vorhanden"
            )
        }
    }

    fun importFolderTree(treeUri: Uri?) {
        if (treeUri == null) return
        viewModelScope.launch {
            val count = repository.importDocumentTree(treeUri)
            showStatus(
                if (count > 0) "$count Mediendateien aus Ordner importiert"
                else "Keine neuen Mediendateien im Ordner gefunden"
            )
        }
    }

    fun consumeStatusMessage() {
        localPrefs.update { it.copy(statusMessage = null) }
    }

    private fun showStatus(message: String) {
        localPrefs.update { it.copy(statusMessage = message) }
    }
}

private data class DbSnapshot(
    val files: List<MediaFileEntity>,
    val collections: List<CollectionWithCount>,
    val memberships: List<com.example.data.CollectionMembershipEntity>,
    val bindings: List<SwipeBindingEntity>,
    val undoCount: Int
)
