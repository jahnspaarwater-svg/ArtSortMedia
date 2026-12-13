package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.DeckViewMode
import com.example.data.MediaCollectionEntity
import com.example.data.MediaFileEntity
import com.example.data.MediaType
import com.example.data.SwipeBindingEntity
import com.example.data.SwipeDirection
import com.example.media.AudioPlaybackState
import com.example.ui.components.FloatingTargetDock
import com.example.ui.components.MediaTypeBadge
import com.example.ui.components.MultimediaCardBody
import com.example.ui.components.formatFileSize
import com.example.ui.components.mediaTypeColor
import com.example.ui.components.mediaTypeIcon
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.AccentCoral
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.viewmodel.SwipeDeckUiState
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun SwipeDeckScreen(
    state: SwipeDeckUiState,
    onSetDeckMode: (DeckViewMode) -> Unit,
    onSetFocusFilter: (MediaType?) -> Unit,
    onOpenFocusForType: (MediaType) -> Unit,
    onDirectionalSwipe: (MediaFileEntity, SwipeDirection) -> Unit,
    onAssignFilesToCollection: (List<Long>, MediaCollectionEntity) -> Unit,
    onToggleParallelSelection: (Long) -> Unit,
    onSelectAllTopParallel: () -> Unit,
    onUndo: () -> Unit,
    onResetDeck: () -> Unit,
    onOpenPreview: (Long) -> Unit,
    onToggleAudio: (MediaFileEntity) -> Unit,
    onSeekAudio: (Long, Long) -> Unit,
    onOpenCreateCollection: () -> Unit,
    onOpenSwipeConfig: () -> Unit,
    onImportFilesClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Track global bounds of each Floating Collection Button for magnetic drag-and-drop
    val targetBounds = remember { mutableStateMapOf<Long, Rect>() }
    var hoveredCollectionId by remember { mutableStateOf<Long?>(null) }
    var activeDraggingFileId by remember { mutableStateOf<Long?>(null) }
    var activeParallelLane by remember { mutableStateOf(MediaType.IMAGE) }

    val collectionsById = remember(state.collections) {
        state.collections.associate { it.collection.id to it.collection }
    }

    // Smart Pre-Decoding: pre-decode upcoming swipe cards (+1, +2) silently on Dispatchers.IO
    val deckContext = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(state.focusDeckQueue.firstOrNull()?.id, state.unsortedFiles.firstOrNull()?.id) {
        val queue = if (state.focusDeckQueue.isNotEmpty()) state.focusDeckQueue else state.unsortedFiles
        if (queue.isNotEmpty()) {
            com.example.media.SwipeDeckPreDecoder.preloadNeighbors(
                context = deckContext,
                items = queue,
                currentIndex = 0
            )
        }
    }

    fun findHoveredCollection(rootPoint: Offset): Long? {
        // Generous 28px magnetic hit halo around each floating target pill
        return targetBounds.entries.firstOrNull { (_, rect) ->
            rect.inflate(28f).contains(rootPoint)
        }?.key
    }

    val activeTargetHint = when {
        state.deckViewMode == DeckViewMode.PARALLEL && state.parallelSelectedIds.isNotEmpty() ->
            "${state.parallelSelectedIds.size} parallel gewählt → antippen"
        state.deckViewMode == DeckViewMode.PARALLEL ->
            "Aktiv: ${activeParallelLane.label} · Ziehen oder tippen"
        state.focusDeckQueue.isNotEmpty() ->
            "Top-Karte: ${state.focusDeckQueue.first().name}"
        else -> "Keine offenen Karten"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp)
    ) {
        // Top Deck Control Bar
        DeckControlsHeader(
            deckMode = state.deckViewMode,
            unsortedCount = state.unsortedFiles.size,
            undoCount = state.undoStackSize,
            parallelSelectedCount = state.parallelSelectedIds.size,
            onSetDeckMode = onSetDeckMode,
            onUndo = onUndo,
            onOpenSwipeConfig = onOpenSwipeConfig,
            onSelectAllTopParallel = onSelectAllTopParallel
        )

        Spacer(Modifier.height(8.dp))

        // Main Deck Area (Parallel 4x Side-by-Side OR Full Focus Stack)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (state.unsortedFiles.isEmpty()) {
                EmptyDeckState(
                    onResetDeck = onResetDeck,
                    onImportFilesClick = onImportFilesClick
                )
            } else if (state.deckViewMode == DeckViewMode.PARALLEL) {
                ParallelMultimediaDeckGrid(
                    unsortedByType = state.unsortedByType,
                    activeLane = activeParallelLane,
                    selectedIds = state.parallelSelectedIds,
                    audioState = state.audioState,
                    swipeBindings = state.swipeBindings,
                    collectionsById = collectionsById,
                    activeDraggingFileId = activeDraggingFileId,
                    hoveredCollectionId = hoveredCollectionId,
                    onActivateLane = { activeParallelLane = it },
                    onExpandLaneToFocus = onOpenFocusForType,
                    onToggleSelect = onToggleParallelSelection,
                    onOpenPreview = onOpenPreview,
                    onToggleAudio = onToggleAudio,
                    onSeekAudio = onSeekAudio,
                    onDragStart = { fileId -> activeDraggingFileId = fileId },
                    onDragMoveRoot = { rootPoint ->
                        hoveredCollectionId = findHoveredCollection(rootPoint)
                    },
                    onDragEnd = { file, direction ->
                        val dropTargetId = hoveredCollectionId
                        hoveredCollectionId = null
                        activeDraggingFileId = null
                        if (dropTargetId != null) {
                            val targetCol = collectionsById[dropTargetId]
                            if (targetCol != null) {
                                // If the dragged card is part of a parallel multi-selection, sort all of them!
                                val idsToSort = if (file.id in state.parallelSelectedIds && state.parallelSelectedIds.size > 1) {
                                    state.parallelSelectedIds.toList()
                                } else {
                                    listOf(file.id)
                                }
                                onAssignFilesToCollection(idsToSort, targetCol)
                            }
                        } else if (direction != null) {
                            onDirectionalSwipe(file, direction)
                        }
                    }
                )
            } else {
                FocusTinderDeckView(
                    queue = state.focusDeckQueue,
                    selectedFilter = state.focusMediaFilter,
                    unsortedByType = state.unsortedByType,
                    audioState = state.audioState,
                    swipeBindings = state.swipeBindings,
                    collectionsById = collectionsById,
                    hoveredCollectionId = hoveredCollectionId,
                    onSelectFilter = onSetFocusFilter,
                    onOpenPreview = onOpenPreview,
                    onToggleAudio = onToggleAudio,
                    onSeekAudio = onSeekAudio,
                    onDragStart = { fileId -> activeDraggingFileId = fileId },
                    onDragMoveRoot = { rootPoint ->
                        hoveredCollectionId = findHoveredCollection(rootPoint)
                    },
                    onDragEnd = { file, direction ->
                        val dropTargetId = hoveredCollectionId
                        hoveredCollectionId = null
                        activeDraggingFileId = null
                        if (dropTargetId != null) {
                            collectionsById[dropTargetId]?.let { targetCol ->
                                onAssignFilesToCollection(listOf(file.id), targetCol)
                            }
                        } else if (direction != null) {
                            onDirectionalSwipe(file, direction)
                        }
                    },
                    onQuickAction = onDirectionalSwipe
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Floating Playlists & Folders Dock
        FloatingTargetDock(
            collections = state.floatingCollections.ifEmpty { state.collections },
            hoveredCollectionId = hoveredCollectionId,
            activeTargetHint = activeTargetHint,
            isDraggingCard = activeDraggingFileId != null,
            onCollectionBoundsChanged = { id, rect -> targetBounds[id] = rect },
            onCollectionClick = { targetCollection ->
                val targetIds = when {
                    state.deckViewMode == DeckViewMode.PARALLEL && state.parallelSelectedIds.isNotEmpty() ->
                        state.parallelSelectedIds.toList()
                    state.deckViewMode == DeckViewMode.PARALLEL -> {
                        val activeTop = state.unsortedByType[activeParallelLane]?.firstOrNull()
                            ?: state.unsortedFiles.firstOrNull()
                        listOfNotNull(activeTop?.id)
                    }
                    else -> listOfNotNull(state.focusDeckQueue.firstOrNull()?.id)
                }
                if (targetIds.isNotEmpty()) {
                    onAssignFilesToCollection(targetIds, targetCollection)
                }
            },
            onCreateCollectionClick = onOpenCreateCollection,
            modifier = Modifier.padding(bottom = 8.dp)
        )
    }
}

@Composable
private fun DeckControlsHeader(
    deckMode: DeckViewMode,
    unsortedCount: Int,
    undoCount: Int,
    parallelSelectedCount: Int,
    onSetDeckMode: (DeckViewMode) -> Unit,
    onUndo: () -> Unit,
    onOpenSwipeConfig: () -> Unit,
    onSelectAllTopParallel: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Segmented Parallel / Focus switcher
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Row(
                modifier = Modifier.padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                ModePillButton(
                    label = "Parallel 4×",
                    icon = Icons.Filled.GridView,
                    selected = deckMode == DeckViewMode.PARALLEL,
                    onClick = { onSetDeckMode(DeckViewMode.PARALLEL) },
                    testTag = "mode_parallel_button"
                )
                ModePillButton(
                    label = "Fokus ($unsortedCount)",
                    icon = Icons.Filled.Style,
                    selected = deckMode == DeckViewMode.FOCUS,
                    onClick = { onSetDeckMode(DeckViewMode.FOCUS) },
                    testTag = "mode_focus_button"
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (deckMode == DeckViewMode.PARALLEL) {
                Surface(
                    onClick = onSelectAllTopParallel,
                    shape = RoundedCornerShape(12.dp),
                    color = if (parallelSelectedCount > 0) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier
                        .height(40.dp)
                        .testTag("parallel_select_all_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DoneAll,
                            contentDescription = "Alle 4 parallel auswählen",
                            tint = if (parallelSelectedCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (parallelSelectedCount > 0) "${parallelSelectedCount}×" else "4×",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Surface(
                onClick = onUndo,
                enabled = undoCount > 0,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .size(40.dp)
                    .testTag("undo_swipe_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Undo,
                        contentDescription = "Letzten Swipe rückgängig machen",
                        tint = if (undoCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Surface(
                onClick = onOpenSwipeConfig,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .size(40.dp)
                    .testTag("swipe_config_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = "Swipe-Richtungen konfigurieren",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ModePillButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(13.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        modifier = Modifier
            .height(34.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ParallelMultimediaDeckGrid(
    unsortedByType: Map<MediaType, List<MediaFileEntity>>,
    activeLane: MediaType,
    selectedIds: Set<Long>,
    audioState: AudioPlaybackState,
    swipeBindings: Map<SwipeDirection, SwipeBindingEntity>,
    collectionsById: Map<Long, MediaCollectionEntity>,
    activeDraggingFileId: Long?,
    hoveredCollectionId: Long?,
    onActivateLane: (MediaType) -> Unit,
    onExpandLaneToFocus: (MediaType) -> Unit,
    onToggleSelect: (Long) -> Unit,
    onOpenPreview: (Long) -> Unit,
    onToggleAudio: (MediaFileEntity) -> Unit,
    onSeekAudio: (Long, Long) -> Unit,
    onDragStart: (Long) -> Unit,
    onDragMoveRoot: (Offset) -> Unit,
    onDragEnd: (MediaFileEntity, SwipeDirection?) -> Unit
) {
    val allTypes = listOf(MediaType.IMAGE, MediaType.VIDEO, MediaType.AUDIO, MediaType.TEXT)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 680.dp

        if (isWide) {
            // 4 parallel side-by-side columns on tablets/landscape!
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                allTypes.forEach { type ->
                    val topFile = unsortedByType[type]?.firstOrNull()
                    val isDraggingThisLane = topFile != null && activeDraggingFileId == topFile.id
                    ParallelMediaLane(
                        type = type,
                        files = unsortedByType[type].orEmpty(),
                        isActiveLane = activeLane == type,
                        selectedIds = selectedIds,
                        audioState = audioState,
                        swipeBindings = swipeBindings,
                        collectionsById = collectionsById,
                        hoveredCollectionId = hoveredCollectionId,
                        onActivate = { onActivateLane(type) },
                        onExpandToFocus = { onExpandLaneToFocus(type) },
                        onToggleSelect = onToggleSelect,
                        onOpenPreview = onOpenPreview,
                        onToggleAudio = onToggleAudio,
                        onSeekAudio = onSeekAudio,
                        onDragStart = onDragStart,
                        onDragMoveRoot = onDragMoveRoot,
                        onDragEnd = onDragEnd,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .zIndex(if (isDraggingThisLane) 20f else 1f)
                    )
                }
            }
        } else {
            // 2x2 parallel split-quadrant layout on mobile portrait (all 4 media types live at once!)
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val topRowDragging = listOf(MediaType.IMAGE, MediaType.VIDEO).any {
                    unsortedByType[it]?.firstOrNull()?.id == activeDraggingFileId && activeDraggingFileId != null
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .zIndex(if (topRowDragging) 20f else 1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(MediaType.IMAGE, MediaType.VIDEO).forEach { type ->
                        val topFile = unsortedByType[type]?.firstOrNull()
                        val isDraggingThisLane = topFile != null && activeDraggingFileId == topFile.id
                        ParallelMediaLane(
                            type = type,
                            files = unsortedByType[type].orEmpty(),
                            isActiveLane = activeLane == type,
                            selectedIds = selectedIds,
                            audioState = audioState,
                            swipeBindings = swipeBindings,
                            collectionsById = collectionsById,
                            hoveredCollectionId = hoveredCollectionId,
                            onActivate = { onActivateLane(type) },
                            onExpandToFocus = { onExpandLaneToFocus(type) },
                            onToggleSelect = onToggleSelect,
                            onOpenPreview = onOpenPreview,
                            onToggleAudio = onToggleAudio,
                            onSeekAudio = onSeekAudio,
                            onDragStart = onDragStart,
                            onDragMoveRoot = onDragMoveRoot,
                            onDragEnd = onDragEnd,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .zIndex(if (isDraggingThisLane) 25f else 1f)
                        )
                    }
                }

                val bottomRowDragging = listOf(MediaType.AUDIO, MediaType.TEXT).any {
                    unsortedByType[it]?.firstOrNull()?.id == activeDraggingFileId && activeDraggingFileId != null
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .zIndex(if (bottomRowDragging) 20f else 1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(MediaType.AUDIO, MediaType.TEXT).forEach { type ->
                        val topFile = unsortedByType[type]?.firstOrNull()
                        val isDraggingThisLane = topFile != null && activeDraggingFileId == topFile.id
                        ParallelMediaLane(
                            type = type,
                            files = unsortedByType[type].orEmpty(),
                            isActiveLane = activeLane == type,
                            selectedIds = selectedIds,
                            audioState = audioState,
                            swipeBindings = swipeBindings,
                            collectionsById = collectionsById,
                            hoveredCollectionId = hoveredCollectionId,
                            onActivate = { onActivateLane(type) },
                            onExpandToFocus = { onExpandLaneToFocus(type) },
                            onToggleSelect = onToggleSelect,
                            onOpenPreview = onOpenPreview,
                            onToggleAudio = onToggleAudio,
                            onSeekAudio = onSeekAudio,
                            onDragStart = onDragStart,
                            onDragMoveRoot = onDragMoveRoot,
                            onDragEnd = onDragEnd,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .zIndex(if (isDraggingThisLane) 25f else 1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ParallelMediaLane(
    type: MediaType,
    files: List<MediaFileEntity>,
    isActiveLane: Boolean,
    selectedIds: Set<Long>,
    audioState: AudioPlaybackState,
    swipeBindings: Map<SwipeDirection, SwipeBindingEntity>,
    collectionsById: Map<Long, MediaCollectionEntity>,
    hoveredCollectionId: Long?,
    onActivate: () -> Unit,
    onExpandToFocus: () -> Unit,
    onToggleSelect: (Long) -> Unit,
    onOpenPreview: (Long) -> Unit,
    onToggleAudio: (MediaFileEntity) -> Unit,
    onSeekAudio: (Long, Long) -> Unit,
    onDragStart: (Long) -> Unit,
    onDragMoveRoot: (Offset) -> Unit,
    onDragEnd: (MediaFileEntity, SwipeDirection?) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = mediaTypeColor(type)

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
            .border(
                width = if (isActiveLane) 1.5.dp else 1.dp,
                color = if (isActiveLane) accent.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                shape = RoundedCornerShape(18.dp)
            )
            .padding(6.dp)
    ) {
        // Lane Mini Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onActivate)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = mediaTypeIcon(type),
                    contentDescription = type.label,
                    tint = accent,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = type.label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${files.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = JetBrainsMonoFamily
                )
            }

            Icon(
                imageVector = Icons.Filled.OpenInFull,
                contentDescription = "${type.label} im Fokus-Modus öffnen",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(16.dp)
                    .clickable(onClick = onExpandToFocus)
            )
        }

        Spacer(Modifier.height(4.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (files.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = accent.copy(alpha = 0.55f),
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Fertig!",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                // Background peeking card
                val second = files.getOrNull(1)
                if (second != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.2f)),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .graphicsLayer {
                                scaleX = 0.94f
                                scaleY = 0.94f
                                translationY = 10f
                                alpha = 0.65f
                            }
                    ) {}
                }

                // Active top draggable Tinder card
                val topFile = files.first()
                key(topFile.id) {
                    DraggableSwipeMediaCard(
                        file = topFile,
                        compact = true,
                        isSelectedForBatch = topFile.id in selectedIds,
                        audioState = audioState,
                        swipeBindings = swipeBindings,
                        collectionsById = collectionsById,
                        hoveredCollection = hoveredCollectionId?.let { collectionsById[it] },
                        onTapCard = {
                            onActivate()
                            onOpenPreview(topFile.id)
                        },
                        onToggleBatchSelect = {
                            onActivate()
                            onToggleSelect(topFile.id)
                        },
                        onToggleAudio = { onToggleAudio(topFile) },
                        onSeekAudio = { pos -> onSeekAudio(topFile.id, pos) },
                        onDragStart = {
                            onActivate()
                            onDragStart(topFile.id)
                        },
                        onDragMoveRoot = onDragMoveRoot,
                        onDragEnd = { direction -> onDragEnd(topFile, direction) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FocusTinderDeckView(
    queue: List<MediaFileEntity>,
    selectedFilter: MediaType?,
    unsortedByType: Map<MediaType, List<MediaFileEntity>>,
    audioState: AudioPlaybackState,
    swipeBindings: Map<SwipeDirection, SwipeBindingEntity>,
    collectionsById: Map<Long, MediaCollectionEntity>,
    hoveredCollectionId: Long?,
    onSelectFilter: (MediaType?) -> Unit,
    onOpenPreview: (Long) -> Unit,
    onToggleAudio: (MediaFileEntity) -> Unit,
    onSeekAudio: (Long, Long) -> Unit,
    onDragStart: (Long) -> Unit,
    onDragMoveRoot: (Offset) -> Unit,
    onDragEnd: (MediaFileEntity, SwipeDirection?) -> Unit,
    onQuickAction: (MediaFileEntity, SwipeDirection) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Media filter chips
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(vertical = 2.dp)
        ) {
            item {
                val totalUnsorted = unsortedByType.values.sumOf { it.size }
                FilterChip(
                    selected = selectedFilter == null,
                    onClick = { onSelectFilter(null) },
                    label = { Text("Alle ($totalUnsorted)", style = MaterialTheme.typography.labelMedium) }
                )
            }
            items(MediaType.entries) { type ->
                val count = unsortedByType[type]?.size ?: 0
                val accent = mediaTypeColor(type)
                FilterChip(
                    selected = selectedFilter == type,
                    onClick = { onSelectFilter(if (selectedFilter == type) null else type) },
                    label = { Text("${type.label} ($count)", style = MaterialTheme.typography.labelMedium) },
                    leadingIcon = {
                        Icon(
                            imageVector = mediaTypeIcon(type),
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accent.copy(alpha = 0.22f),
                        selectedLabelColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        if (queue.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = AccentEmerald,
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Filter-Stapel komplett sortiert",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { onSelectFilter(null) }) {
                        Text("Alle Medientypen zeigen")
                    }
                }
            }
        } else {
            val topFile = queue.first()

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                // 3rd peeking card
                queue.getOrNull(2)?.let {
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = 0.88f
                                scaleY = 0.88f
                                translationY = 34f
                                alpha = 0.4f
                            }
                    ) {}
                }

                // 2nd peeking card
                queue.getOrNull(1)?.let { second ->
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, mediaTypeColor(second.mediaType).copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = 0.94f
                                scaleY = 0.94f
                                translationY = 18f
                                alpha = 0.72f
                            }
                    ) {}
                }

                // Active Top Card
                key(topFile.id) {
                    DraggableSwipeMediaCard(
                        file = topFile,
                        compact = false,
                        isSelectedForBatch = false,
                        audioState = audioState,
                        swipeBindings = swipeBindings,
                        collectionsById = collectionsById,
                        hoveredCollection = hoveredCollectionId?.let { collectionsById[it] },
                        onTapCard = { onOpenPreview(topFile.id) },
                        onToggleBatchSelect = null,
                        onToggleAudio = { onToggleAudio(topFile) },
                        onSeekAudio = { pos -> onSeekAudio(topFile.id, pos) },
                        onDragStart = { onDragStart(topFile.id) },
                        onDragMoveRoot = onDragMoveRoot,
                        onDragEnd = { dir -> onDragEnd(topFile, dir) }
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // 4-Way Tinder Action Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SwipeActionButton(
                    icon = Icons.Filled.Close,
                    label = bindingLabel(SwipeDirection.LEFT, swipeBindings, collectionsById),
                    tint = AccentCoral,
                    onClick = { onQuickAction(topFile, SwipeDirection.LEFT) },
                    testTag = "swipe_left_action"
                )
                SwipeActionButton(
                    icon = Icons.Filled.ArrowDownward,
                    label = bindingLabel(SwipeDirection.DOWN, swipeBindings, collectionsById),
                    tint = AccentAmber,
                    onClick = { onQuickAction(topFile, SwipeDirection.DOWN) },
                    testTag = "swipe_down_action"
                )
                SwipeActionButton(
                    icon = Icons.Filled.ArrowUpward,
                    label = bindingLabel(SwipeDirection.UP, swipeBindings, collectionsById),
                    tint = AccentCyan,
                    onClick = { onQuickAction(topFile, SwipeDirection.UP) },
                    testTag = "swipe_up_action"
                )
                SwipeActionButton(
                    icon = Icons.Filled.Favorite,
                    label = bindingLabel(SwipeDirection.RIGHT, swipeBindings, collectionsById),
                    tint = AccentEmerald,
                    onClick = { onQuickAction(topFile, SwipeDirection.RIGHT) },
                    testTag = "swipe_right_action"
                )
            }
        }
    }
}

@Composable
private fun SwipeActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = tint.copy(alpha = 0.16f),
            border = BorderStroke(1.5.dp, tint.copy(alpha = 0.65f)),
            modifier = Modifier
                .size(48.dp)
                .testTag(testTag)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(72.dp),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun DraggableSwipeMediaCard(
    file: MediaFileEntity,
    compact: Boolean,
    isSelectedForBatch: Boolean,
    audioState: AudioPlaybackState,
    swipeBindings: Map<SwipeDirection, SwipeBindingEntity>,
    collectionsById: Map<Long, MediaCollectionEntity>,
    hoveredCollection: MediaCollectionEntity?,
    onTapCard: () -> Unit,
    onToggleBatchSelect: (() -> Unit)?,
    onToggleAudio: () -> Unit,
    onSeekAudio: (Long) -> Unit,
    onDragStart: () -> Unit,
    onDragMoveRoot: (Offset) -> Unit,
    onDragEnd: (SwipeDirection?) -> Unit
) {
    val scope = rememberCoroutineScope()
    val offsetAnim = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    var cardRootOrigin by remember { mutableStateOf(Offset.Zero) }
    var isDragging by remember { mutableStateOf(false) }

    val accent = mediaTypeColor(file.mediaType)
    val swipeThreshold = if (compact) 110f else 170f

    val currentOffset = offsetAnim.value
    val activeDirection: SwipeDirection? = when {
        abs(currentOffset.x) > abs(currentOffset.y) && abs(currentOffset.x) > swipeThreshold * 0.45f ->
            if (currentOffset.x > 0) SwipeDirection.RIGHT else SwipeDirection.LEFT
        abs(currentOffset.y) >= abs(currentOffset.x) && abs(currentOffset.y) > swipeThreshold * 0.45f ->
            if (currentOffset.y < 0) SwipeDirection.UP else SwipeDirection.DOWN
        else -> null
    }

    val rotationDegrees = (currentOffset.x / 24f).coerceIn(-16f, 16f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(if (isDragging) 40f else 2f)
            .onGloballyPositioned { coords ->
                if (!isDragging) {
                    cardRootOrigin = coords.positionInRoot()
                }
            }
            .offset {
                IntOffset(
                    currentOffset.x.roundToInt(),
                    currentOffset.y.roundToInt()
                )
            }
            .graphicsLayer {
                rotationZ = rotationDegrees
                val dragScale = if (isDragging && hoveredCollection != null) 0.86f else 1f
                scaleX = dragScale
                scaleY = dragScale
            }
            .pointerInput(file.id) {
                var pointerInCard = Offset.Zero
                detectDragGestures(
                    onDragStart = { startPos ->
                        pointerInCard = startPos
                        isDragging = true
                        onDragStart()
                    },
                    onDragCancel = {
                        isDragging = false
                        onDragEnd(null)
                        scope.launch {
                            offsetAnim.animateTo(Offset.Zero, spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium))
                        }
                    },
                    onDragEnd = {
                        val endOffset = offsetAnim.value
                        val committedDirection = when {
                            hoveredCollection != null -> null
                            abs(endOffset.x) > abs(endOffset.y) && abs(endOffset.x) > swipeThreshold ->
                                if (endOffset.x > 0) SwipeDirection.RIGHT else SwipeDirection.LEFT
                            abs(endOffset.y) >= abs(endOffset.x) && abs(endOffset.y) > swipeThreshold ->
                                if (endOffset.y < 0) SwipeDirection.UP else SwipeDirection.DOWN
                            else -> null
                        }
                        isDragging = false

                        if (hoveredCollection != null) {
                            onDragEnd(null)
                        } else if (committedDirection != null) {
                            scope.launch {
                                val flyTarget = when (committedDirection) {
                                    SwipeDirection.RIGHT -> Offset(900f, endOffset.y)
                                    SwipeDirection.LEFT -> Offset(-900f, endOffset.y)
                                    SwipeDirection.UP -> Offset(endOffset.x, -900f)
                                    SwipeDirection.DOWN -> Offset(endOffset.x, 900f)
                                }
                                offsetAnim.animateTo(flyTarget, spring(stiffness = Spring.StiffnessMedium))
                                onDragEnd(committedDirection)
                            }
                        } else {
                            onDragEnd(null)
                            scope.launch {
                                offsetAnim.animateTo(
                                    Offset.Zero,
                                    spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium)
                                )
                            }
                        }
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val next = offsetAnim.value + dragAmount
                        scope.launch { offsetAnim.snapTo(next) }
                        val rootPointer = cardRootOrigin + pointerInCard + next
                        onDragMoveRoot(rootPointer)
                    }
                )
            }
            .testTag("swipe_card_${file.id}")
    ) {
        Surface(
            shape = RoundedCornerShape(if (compact) 15.dp else 26.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            shadowElevation = if (isDragging) 18.dp else 6.dp,
            border = BorderStroke(
                width = when {
                    isSelectedForBatch -> 2.5.dp
                    hoveredCollection != null && isDragging -> 2.5.dp
                    else -> 1.dp
                },
                color = when {
                    hoveredCollection != null && isDragging -> Color(hoveredCollection.colorHex)
                    isSelectedForBatch -> MaterialTheme.colorScheme.primary
                    else -> accent.copy(alpha = 0.45f)
                }
            ),
            modifier = Modifier
                .fillMaxSize()
                .clickable(onClick = onTapCard)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Rich Multimedia Preview
                MultimediaCardBody(
                    file = file,
                    audioState = audioState,
                    onToggleAudio = onToggleAudio,
                    onSeekAudio = onSeekAudio,
                    compact = compact
                )

                // Top Row: MediaType Badge + Parallel Batch Select Toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopStart)
                        .padding(if (compact) 6.dp else 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MediaTypeBadge(type = file.mediaType, compact = compact)

                    if (onToggleBatchSelect != null) {
                        Surface(
                            onClick = onToggleBatchSelect,
                            shape = CircleShape,
                            color = if (isSelectedForBatch) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.55f),
                            modifier = Modifier
                                .size(30.dp)
                                .testTag("select_parallel_${file.id}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isSelectedForBatch) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                    contentDescription = "Für parallele Sortierung markieren",
                                    tint = if (isSelectedForBatch) MaterialTheme.colorScheme.onPrimary else Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Bottom Metadata Overlay
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomStart)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                            )
                        )
                        .padding(horizontal = if (compact) 8.dp else 16.dp, vertical = if (compact) 6.dp else 14.dp)
                ) {
                    Text(
                        text = file.name,
                        style = if (compact) MaterialTheme.typography.labelLarge.copy(fontSize = 11.5.sp) else MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = formatFileSize(file.sizeBytes),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.78f),
                            fontFamily = JetBrainsMonoFamily
                        )
                        if (!compact) {
                            Text(
                                text = "• ${file.folderPath}",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Live Swipe / Magnetic Floating Drop Stamp Overlay
                AnimatedVisibility(
                    visible = isDragging && (hoveredCollection != null || activeDirection != null),
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    val (stampText, stampColor) = if (hoveredCollection != null) {
                        "↓ ${hoveredCollection.name}" to Color(hoveredCollection.colorHex)
                    } else if (activeDirection != null) {
                        val label = bindingLabel(activeDirection, swipeBindings, collectionsById)
                        val color = bindingColor(activeDirection, swipeBindings, collectionsById)
                        label.uppercase() to color
                    } else {
                        "" to Color.Transparent
                    }

                    if (stampText.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = stampColor.copy(alpha = 0.90f),
                            border = BorderStroke(2.dp, Color.White.copy(alpha = 0.9f)),
                            shadowElevation = 8.dp
                        ) {
                            Text(
                                text = stampText,
                                style = if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleMedium,
                                color = Color(0xFF0A0D14),
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyDeckState(
    onResetDeck: () -> Unit,
    onImportFilesClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = CircleShape,
            color = AccentEmerald.copy(alpha = 0.16f),
            modifier = Modifier.size(80.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = AccentEmerald,
                    modifier = Modifier.size(44.dp)
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Alles einsortiert!",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Alle Bilder, Videos, Audio-Tracks und Texte wurden verteilt. Importiere neue Dateien oder starte einen neuen Durchlauf.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onImportFilesClick,
                modifier = Modifier.testTag("empty_deck_import_button")
            ) {
                Icon(Icons.Filled.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Dateien laden")
            }
            OutlinedButton(
                onClick = onResetDeck,
                modifier = Modifier.testTag("empty_deck_reset_button")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Neu sortieren")
            }
        }
    }
}

private fun bindingLabel(
    direction: SwipeDirection,
    bindings: Map<SwipeDirection, SwipeBindingEntity>,
    collectionsById: Map<Long, MediaCollectionEntity>
): String {
    val binding = bindings[direction]
    return when (binding?.builtInAction) {
        "COLLECTION" -> binding.collectionId?.let { collectionsById[it]?.name } ?: direction.label
        "ARCHIVE" -> "Archiv"
        "REQUEUE" -> "Später"
        else -> direction.label
    }
}

private fun bindingColor(
    direction: SwipeDirection,
    bindings: Map<SwipeDirection, SwipeBindingEntity>,
    collectionsById: Map<Long, MediaCollectionEntity>
): Color {
    val binding = bindings[direction]
    if (binding?.builtInAction == "COLLECTION") {
        val hex = binding.collectionId?.let { collectionsById[it]?.colorHex }
        if (hex != null) return Color(hex)
    }
    return when (direction) {
        SwipeDirection.RIGHT -> AccentEmerald
        SwipeDirection.LEFT -> AccentCoral
        SwipeDirection.UP -> AccentCyan
        SwipeDirection.DOWN -> AccentAmber
    }
}
