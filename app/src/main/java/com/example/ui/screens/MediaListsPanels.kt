package com.example.ui.screens

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.MediaCollectionEntity
import com.example.data.MediaFileEntity
import com.example.data.MediaType
import com.example.media.AudioPlaybackState
import com.example.ui.components.CollectionBadgeAvatar
import com.example.ui.components.PlaylistMarkersRow
import com.example.ui.components.formatDurationMs
import com.example.ui.components.formatFileSize
import com.example.ui.theme.JetBrainsMonoFamily
import kotlin.math.abs

private enum class MediaListSortMode(val label: String) {
    DEFAULT("Standard"),
    NAME("A–Z"),
    RECENT("Neueste"),
    ASSIGNED("Mit Icon");

    fun next(): MediaListSortMode = entries[(ordinal + 1) % entries.size]
}

private data class IndexedMediaItem(
    val originalIndex: Int,
    val entity: MediaFileEntity
)

/**
 * Sleek horizontal Mini-Icon Quick-Filter + 1-Tap Sort bar shared by Audio, Image, Video, and Text lists.
 * Shows actual collection mini-icons so users can filter any list by assigned Floating-Button folders in 1 tap.
 */
@Composable
private fun ListFilterAndSortStrip(
    items: List<MediaFileEntity>,
    collectionsByFileId: Map<Long, List<MediaCollectionEntity>>,
    selectedCollectionId: Long?,
    sortMode: MediaListSortMode,
    accent: Color,
    testTagPrefix: String,
    onSelectCollectionId: (Long?) -> Unit,
    onCycleSortMode: () -> Unit
) {
    val assignedCollections = remember(items, collectionsByFileId) {
        val counts = LinkedHashMap<Long, Pair<MediaCollectionEntity, Int>>()
        items.forEach { file ->
            collectionsByFileId[file.id].orEmpty().forEach { col ->
                val cur = counts[col.id]
                counts[col.id] = col to ((cur?.second ?: 0) + 1)
            }
        }
        counts.values.toList()
    }

    if (items.size <= 1 && assignedCollections.isEmpty()) return

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // 1-Tap Sort Pill
        Surface(
            onClick = onCycleSortMode,
            shape = RoundedCornerShape(99.dp),
            color = if (sortMode != MediaListSortMode.DEFAULT) accent.copy(alpha = 0.20f) else Color(0xFF131B2E),
            border = BorderStroke(
                1.dp,
                if (sortMode != MediaListSortMode.DEFAULT) accent.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.10f)
            ),
            modifier = Modifier.testTag("${testTagPrefix}_sort_btn")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Sort,
                    contentDescription = "Sortierung wechseln",
                    tint = if (sortMode != MediaListSortMode.DEFAULT) accent else Color(0xFF94A3B8),
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = sortMode.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (sortMode != MediaListSortMode.DEFAULT) Color.White else Color(0xFFCBD5E1)
                )
            }
        }

        // Mini-Icon Collection Filter Chips (only shown when at least one item has an assigned icon)
        if (assignedCollections.isNotEmpty()) {
            Surface(
                onClick = { onSelectCollectionId(null) },
                shape = RoundedCornerShape(99.dp),
                color = if (selectedCollectionId == null) accent.copy(alpha = 0.22f) else Color(0xFF11182A),
                border = BorderStroke(
                    1.dp,
                    if (selectedCollectionId == null) accent.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.08f)
                ),
                modifier = Modifier.testTag("${testTagPrefix}_filter_all")
            ) {
                Text(
                    text = "Alle (${items.size})",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (selectedCollectionId == null) FontWeight.Bold else FontWeight.Medium,
                    color = if (selectedCollectionId == null) Color.White else Color(0xFF94A3B8),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            assignedCollections.forEach { (col, count) ->
                val active = selectedCollectionId == col.id
                val colTint = Color(col.colorHex)
                Surface(
                    onClick = { onSelectCollectionId(if (active) null else col.id) },
                    shape = RoundedCornerShape(99.dp),
                    color = if (active) colTint.copy(alpha = 0.24f) else Color(0xFF11182A),
                    border = BorderStroke(
                        width = if (active) 1.3.dp else 1.dp,
                        color = if (active) colTint else colTint.copy(alpha = 0.32f)
                    ),
                    modifier = Modifier.testTag("${testTagPrefix}_filter_col_${col.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(start = 5.dp, end = 9.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        CollectionBadgeAvatar(
                            iconKey = col.iconKey,
                            kind = col.kind,
                            accentColor = colTint,
                            isActive = active,
                            size = 18.dp,
                            contentDescription = col.name
                        )
                        Text(
                            text = "${col.name} ($count)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) Color.White else Color(0xFFCBD5E1),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

private fun filterAndSortMedia(
    items: List<MediaFileEntity>,
    collectionsByFileId: Map<Long, List<MediaCollectionEntity>>,
    selectedCollectionId: Long?,
    sortMode: MediaListSortMode
): List<IndexedMediaItem> {
    val base = items.mapIndexedNotNull { idx, item ->
        if (selectedCollectionId == null) {
            IndexedMediaItem(idx, item)
        } else {
            val cols = collectionsByFileId[item.id].orEmpty()
            if (cols.any { it.id == selectedCollectionId }) IndexedMediaItem(idx, item) else null
        }
    }
    return when (sortMode) {
        MediaListSortMode.DEFAULT -> base
        MediaListSortMode.NAME -> base.sortedBy { it.entity.name.lowercase() }
        MediaListSortMode.RECENT -> base.sortedByDescending { it.entity.addedAt }
        MediaListSortMode.ASSIGNED -> base.sortedByDescending {
            collectionsByFileId[it.entity.id]?.size ?: 0
        }
    }
}

/**
 * Audio Level 1 — TrackListPanel:
 * - Tap row: plays track (or toggles mark in Select Mode).
 * - Tap round Track Icon on left: opens Audio Level 0 (NowPlaying) per SCHALTPLAN-EBENEN!
 * - Long-press row (combinedClickable + haptics): enters Select Mode; long-press on a selected item exits Select Mode cleanly!
 * - Mini-Icon Quick-Filter & 1-Tap Sort bar right below header.
 * - RAM-optimized 160x160 Coil thumbnail decoding for silky scrolling.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrackListPanel(
    tracks: List<MediaFileEntity>,
    audioState: AudioPlaybackState,
    collectionsByFileId: Map<Long, List<MediaCollectionEntity>>,
    selectedIds: Set<Long>,
    sideMargin: Dp = 12.dp,
    onPlayTrack: (Int) -> Unit,
    onOpenNowPlaying: (Int) -> Unit,
    onToggleSelect: (Long) -> Unit,
    onSelectAll: () -> Unit,
    onSelectRange: () -> Unit,
    onClearSelection: () -> Unit,
    onOpenFileManager: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val accent = MaterialTheme.colorScheme.primary
    val inSelectMode = selectedIds.isNotEmpty()
    val listState = rememberLazyListState()
    val curOnBack by rememberUpdatedState(onBack)
    val pullDownReturnPx = with(density) { 108.dp.toPx() }

    var filterCollectionId by remember { mutableStateOf<Long?>(null) }
    var sortMode by remember { mutableStateOf(MediaListSortMode.DEFAULT) }

    val visibleTracks = remember(tracks, collectionsByFileId, filterCollectionId, sortMode) {
        filterAndSortMedia(tracks, collectionsByFileId, filterCollectionId, sortMode)
    }

    val topPullReturnConnection = remember(pullDownReturnPx) {
        var accumulatedPullDown = 0f
        var fired = false
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < 0f) {
                    accumulatedPullDown = 0f
                    fired = false
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source == NestedScrollSource.UserInput &&
                    available.y > 0f &&
                    listState.firstVisibleItemIndex == 0 &&
                    listState.firstVisibleItemScrollOffset == 0
                ) {
                    accumulatedPullDown += available.y
                    if (!fired && accumulatedPullDown >= pullDownReturnPx) {
                        fired = true
                        accumulatedPullDown = 0f
                        curOnBack()
                    }
                } else if (available.y <= 0f) {
                    accumulatedPullDown = 0f
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                accumulatedPullDown = 0f
                fired = false
                return Velocity.Zero
            }
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = Color(0xFF070B14).copy(alpha = 0.97f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            accent.copy(alpha = 0.08f),
                            Color.Transparent,
                            Color(0xFF050810)
                        )
                    )
                )
                .statusBarsPadding()
        ) {
            // Header (also accepts a direct swipe-down gesture to return cleanly to the previous mode)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        val thresholdPx = 64.dp.toPx()
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var dx = 0f
                            var dy = 0f
                            while (true) {
                                val ev = awaitPointerEvent()
                                if (ev.changes.none { it.pressed }) break
                                val ch = ev.changes.firstOrNull() ?: continue
                                val d = ch.position - ch.previousPosition
                                dx += d.x
                                dy += d.y
                            }
                            if (dy > thresholdPx && dy > abs(dx) * 1.25f) {
                                curOnBack()
                            }
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = if (inSelectMode) onClearSelection else onBack,
                    shape = CircleShape,
                    color = Color(0xFF131C30),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                    modifier = Modifier.size(40.dp).testTag("track_list_back")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (inSelectMode) Icons.Default.Close else Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Zurück",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (inSelectMode) "${selectedIds.size} ausgewählt" else "Audio-Trackliste",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = if (inSelectMode) {
                            "Halten auf Auswahl = Beenden · Rechts = Playlist"
                        } else {
                            "${visibleTracks.size} von ${tracks.size} Tracks · ↓ Zurück · Halten = Markieren"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (inSelectMode) accent else Color(0xFF94A3B8)
                    )
                }
                if (inSelectMode) {
                    if (selectedIds.size >= 2) {
                        IconButton(onClick = onSelectRange, modifier = Modifier.testTag("track_select_range")) {
                            Icon(Icons.Default.UnfoldMore, "Bereich wählen", tint = accent)
                        }
                    }
                    IconButton(onClick = onSelectAll, modifier = Modifier.testTag("track_select_all")) {
                        Icon(Icons.Default.SelectAll, "Alle auswählen", tint = accent)
                    }
                } else {
                    FilledTonalButton(
                        onClick = onOpenFileManager,
                        modifier = Modifier.testTag("track_open_file_manager")
                    ) {
                        Icon(Icons.Default.FolderOpen, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Dateimanager", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            ListFilterAndSortStrip(
                items = tracks,
                collectionsByFileId = collectionsByFileId,
                selectedCollectionId = filterCollectionId,
                sortMode = sortMode,
                accent = accent,
                testTagPrefix = "track_list",
                onSelectCollectionId = { filterCollectionId = it },
                onCycleSortMode = { sortMode = sortMode.next() }
            )

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .nestedScroll(topPullReturnConnection),
                contentPadding = PaddingValues(start = sideMargin, end = (sideMargin + 66.dp), top = 6.dp, bottom = 148.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = visibleTracks,
                    key = { it.entity.id },
                    contentType = { "audio_track_row" }
                ) { indexed ->
                    val track = indexed.entity
                    val origIndex = indexed.originalIndex
                    val isCurrent = audioState.activeFileId == track.id
                    val isSelected = track.id in selectedIds
                    val markers = collectionsByFileId[track.id].orEmpty()

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = when {
                            isSelected -> accent.copy(alpha = 0.22f)
                            isCurrent -> Color(0xFF152036)
                            else -> Color(0xFF0E1525)
                        },
                        shadowElevation = if (isCurrent || isSelected) 6.dp else 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem()
                            .border(
                                width = if (isSelected || isCurrent) 1.4.dp else 1.dp,
                                color = when {
                                    isSelected -> accent
                                    isCurrent -> accent.copy(alpha = 0.65f)
                                    else -> Color.White.copy(alpha = 0.07f)
                                },
                                shape = RoundedCornerShape(16.dp)
                            )
                            .combinedClickable(
                                onClick = {
                                    if (inSelectMode) onToggleSelect(track.id)
                                    else onPlayTrack(origIndex)
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    if (inSelectMode && isSelected) onClearSelection()
                                    else onToggleSelect(track.id)
                                }
                            )
                            .testTag("track_row_${track.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Round Track Icon — Tap opens Audio Level 0 (NowPlaying)!
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(if (isCurrent) accent.copy(alpha = 0.25f) else Color(0xFF182238))
                                    .border(1.dp, if (isCurrent) accent else Color.White.copy(alpha = 0.14f), CircleShape)
                                    .combinedClickable(
                                        onClick = {
                                            if (inSelectMode) onToggleSelect(track.id)
                                            else onOpenNowPlaying(origIndex)
                                        },
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            if (inSelectMode && isSelected) onClearSelection()
                                            else onToggleSelect(track.id)
                                        }
                                    )
                                    .testTag("track_icon_${track.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(Icons.Default.Check, "Ausgewählt", tint = accent)
                                } else if (track.previewUriString != null) {
                                    val thumbReq = remember(track.previewUriString) {
                                        ImageRequest.Builder(context)
                                            .data(Uri.parse(track.previewUriString))
                                            .size(160, 160)
                                            .crossfade(true)
                                            .build()
                                    }
                                    AsyncImage(
                                        model = thumbReq,
                                        contentDescription = "NowPlaying öffnen",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (isCurrent && audioState.isPlaying) Icons.Default.GraphicEq else Icons.Default.MusicNote,
                                        contentDescription = "NowPlaying öffnen",
                                        tint = if (isCurrent) accent else Color.White.copy(alpha = 0.8f)
                                    )
                                }
                            }

                            Spacer(Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.name.substringBeforeLast('.'),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isCurrent) accent else Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(3.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = formatDurationMs(track.durationMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMonoFamily,
                                        color = Color(0xFF94A3B8)
                                    )
                                    PlaylistMarkersRow(collections = markers)
                                }
                            }

                            AnimatedVisibility(
                                visible = isCurrent && audioState.isPlaying,
                                enter = fadeIn(tween(180)),
                                exit = fadeOut(tween(150))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.GraphicEq,
                                    contentDescription = "Spielt",
                                    tint = accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Shared Level 1 List Panel for Bild / Video / Text.
 * Supports:
 * - Mini-Icon Quick-Filter & 1-Tap Sort bar
 * - Unified long-press multi-select (long-press again on selected item exits selection mode cleanly!)
 * - RAM-optimized 160x160 Coil thumbnails
 * - Swipe UP to return, Swipe DOWN to open Editor
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaListPanel(
    mediaType: MediaType,
    items: List<MediaFileEntity>,
    activeIndex: Int,
    collectionsByFileId: Map<Long, List<MediaCollectionEntity>>,
    selectedIds: Set<Long>,
    sideMargin: Dp = 12.dp,
    topBarClearance: Dp = 0.dp,
    onSelectItem: (Int) -> Unit,
    onToggleSelect: (Long) -> Unit,
    onSelectAll: () -> Unit,
    onSelectRange: () -> Unit,
    onClearSelection: () -> Unit,
    onCreateNewNote: (() -> Unit)? = null,
    onOpenEditor: (() -> Unit)? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val accent = MaterialTheme.colorScheme.primary
    val inSelectMode = selectedIds.isNotEmpty()
    val curOnBack by rememberUpdatedState(onBack)
    val curOnOpenEditor by rememberUpdatedState(onOpenEditor)

    var filterCollectionId by remember(mediaType) { mutableStateOf<Long?>(null) }
    var sortMode by remember(mediaType) { mutableStateOf(MediaListSortMode.DEFAULT) }

    val visibleItems = remember(items, collectionsByFileId, filterCollectionId, sortMode) {
        filterAndSortMedia(items, collectionsByFileId, filterCollectionId, sortMode)
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = Color(0xFF070B14).copy(alpha = 0.97f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            accent.copy(alpha = 0.08f),
                            Color.Transparent,
                            Color(0xFF050810)
                        )
                    )
                )
                .statusBarsPadding()
        ) {
            if (topBarClearance > 0.dp) {
                Spacer(Modifier.height(topBarClearance))
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        val thresholdPx = 60.dp.toPx()
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var dx = 0f
                            var dy = 0f
                            while (true) {
                                val ev = awaitPointerEvent()
                                if (ev.changes.none { it.pressed }) break
                                val ch = ev.changes.firstOrNull() ?: continue
                                val d = ch.position - ch.previousPosition
                                dx += d.x
                                dy += d.y
                            }
                            if (abs(dy) > thresholdPx && abs(dy) > abs(dx) * 1.25f) {
                                if (dy < 0f) curOnBack()
                                else curOnOpenEditor?.invoke()
                            }
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = if (inSelectMode) onClearSelection else onBack,
                    shape = CircleShape,
                    color = Color(0xFF131C30),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                    modifier = Modifier.size(40.dp).testTag("media_list_back")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (inSelectMode) Icons.Default.Close else Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Zurück",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (inSelectMode) "${selectedIds.size} ausgewählt" else "${mediaType.label}-Liste",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = if (inSelectMode) {
                            "Halten auf Auswahl = Beenden · Rechts = Playlist"
                        } else {
                            "${visibleItems.size} von ${items.size} · ↑ Zurück · ↓ Editor · Halten = Markieren"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (inSelectMode) accent else Color(0xFF94A3B8)
                    )
                }
                if (inSelectMode) {
                    if (selectedIds.size >= 2) {
                        IconButton(onClick = onSelectRange, modifier = Modifier.testTag("media_select_range")) {
                            Icon(Icons.Default.UnfoldMore, "Bereich wählen", tint = accent)
                        }
                    }
                    IconButton(onClick = onSelectAll, modifier = Modifier.testTag("media_select_all")) {
                        Icon(Icons.Default.SelectAll, "Alle auswählen", tint = accent)
                    }
                } else if (mediaType == MediaType.TEXT && onCreateNewNote != null) {
                    FilledTonalButton(
                        onClick = onCreateNewNote,
                        modifier = Modifier.testTag("text_list_new_note")
                    ) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Notiz")
                    }
                }
            }

            ListFilterAndSortStrip(
                items = items,
                collectionsByFileId = collectionsByFileId,
                selectedCollectionId = filterCollectionId,
                sortMode = sortMode,
                accent = accent,
                testTagPrefix = "media_list_${mediaType.name.lowercase()}",
                onSelectCollectionId = { filterCollectionId = it },
                onCycleSortMode = { sortMode = sortMode.next() }
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = sideMargin, end = (sideMargin + 66.dp), top = 6.dp, bottom = 148.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = visibleItems,
                    key = { it.entity.id },
                    contentType = { mediaType.name }
                ) { indexed ->
                    val item = indexed.entity
                    val origIndex = indexed.originalIndex
                    val isCurrent = origIndex == activeIndex
                    val isSelected = item.id in selectedIds
                    val markers = collectionsByFileId[item.id].orEmpty()

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = when {
                            isSelected -> accent.copy(alpha = 0.22f)
                            isCurrent -> Color(0xFF152036)
                            else -> Color(0xFF0E1525)
                        },
                        shadowElevation = if (isCurrent || isSelected) 6.dp else 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem()
                            .border(
                                width = if (isSelected || isCurrent) 1.4.dp else 1.dp,
                                color = when {
                                    isSelected -> accent
                                    isCurrent -> accent.copy(alpha = 0.65f)
                                    else -> Color.White.copy(alpha = 0.07f)
                                },
                                shape = RoundedCornerShape(16.dp)
                            )
                            .combinedClickable(
                                onClick = {
                                    if (inSelectMode) onToggleSelect(item.id)
                                    else onSelectItem(origIndex)
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    if (inSelectMode && isSelected) onClearSelection()
                                    else onToggleSelect(item.id)
                                }
                            )
                            .testTag("media_row_${item.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // RAM-optimized 160x160 Thumbnail / Icon
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF182238)),
                                contentAlignment = Alignment.Center
                            ) {
                                when (mediaType) {
                                    MediaType.IMAGE -> {
                                        val req = remember(item.uriString) {
                                            ImageRequest.Builder(context)
                                                .data(Uri.parse(item.uriString))
                                                .size(160, 160)
                                                .crossfade(true)
                                                .build()
                                        }
                                        AsyncImage(
                                            model = req,
                                            contentDescription = item.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    MediaType.VIDEO -> {
                                        val req = remember(item.previewUriString, item.uriString) {
                                            ImageRequest.Builder(context)
                                                .data(Uri.parse(item.previewUriString ?: item.uriString))
                                                .size(160, 160)
                                                .crossfade(true)
                                                .build()
                                        }
                                        AsyncImage(
                                            model = req,
                                            contentDescription = item.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.62f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    else -> {
                                        Icon(
                                            imageVector = Icons.Default.Description,
                                            contentDescription = null,
                                            tint = accent,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(accent.copy(alpha = 0.56f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Check, "Ausgewählt", tint = Color.Black)
                                    }
                                }
                            }

                            Spacer(Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isCurrent) accent else Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(3.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val meta = if (mediaType == MediaType.VIDEO && item.durationMs > 0L) {
                                        "${formatDurationMs(item.durationMs)} · ${formatFileSize(item.sizeBytes)}"
                                    } else {
                                        formatFileSize(item.sizeBytes)
                                    }
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMonoFamily,
                                        color = Color(0xFF94A3B8)
                                    )
                                    PlaylistMarkersRow(collections = markers)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
