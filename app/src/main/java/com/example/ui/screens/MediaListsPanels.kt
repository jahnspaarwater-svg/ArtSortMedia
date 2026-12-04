package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.MediaCollectionEntity
import com.example.data.MediaFileEntity
import com.example.data.MediaType
import com.example.media.AudioPlaybackState
import com.example.ui.components.PlaylistMarkersRow
import com.example.ui.components.formatDurationMs
import com.example.ui.components.formatFileSize
import com.example.ui.theme.JetBrainsMonoFamily

/**
 * Audio Level 1 — TrackListPanel:
 * - Tap row: plays track (or toggles mark in Select Mode).
 * - Tap round Track Icon on left: opens Audio Level 0 (NowPlaying) per SCHALTPLAN-EBENEN!
 * - Long-press row (combinedClickable + haptics, fixes M1): enters Select Mode so user can
 *   tap any Floating Playlist Icon on the right edge to batch-assign all marked tracks!
 * - Top button opens Audio Level 2 (Full CX-style FileManagerPanel).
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
    val haptic = LocalHapticFeedback.current
    val accent = MaterialTheme.colorScheme.primary
    val inSelectMode = selectedIds.isNotEmpty()

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.96f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = if (inSelectMode) onClearSelection else onBack,
                    modifier = Modifier.testTag("track_list_back")
                ) {
                    Icon(
                        imageVector = if (inSelectMode) Icons.Default.Close else Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Zurück",
                        tint = Color.White
                    )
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
                            "Rechts auf Playlist-Icon tippen zum Zuordnen"
                        } else {
                            "${tracks.size} Tracks · Icon = NowPlaying · Halten = Markieren"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (inSelectMode) accent else MaterialTheme.colorScheme.onSurfaceVariant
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

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = sideMargin, end = (sideMargin + 66.dp), top = 4.dp, bottom = 148.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(tracks, key = { _, item -> item.id }) { index, track ->
                    val isCurrent = audioState.activeFileId == track.id
                    val isSelected = track.id in selectedIds
                    val markers = collectionsByFileId[track.id].orEmpty()

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = when {
                            isSelected -> accent.copy(alpha = 0.22f)
                            isCurrent -> Color(0xFF172034)
                            else -> Color(0xFF111624)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = if (isSelected || isCurrent) 1.5.dp else 1.dp,
                                color = when {
                                    isSelected -> accent
                                    isCurrent -> accent.copy(alpha = 0.65f)
                                    else -> Color.White.copy(alpha = 0.06f)
                                },
                                shape = RoundedCornerShape(16.dp)
                            )
                            .combinedClickable(
                                onClick = {
                                    if (inSelectMode) onToggleSelect(track.id)
                                    else onPlayTrack(index)
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onToggleSelect(track.id)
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
                                    .background(if (isCurrent) accent.copy(alpha = 0.25f) else Color(0xFF1C2336))
                                    .border(1.dp, if (isCurrent) accent else Color.White.copy(alpha = 0.14f), CircleShape)
                                    .clickable {
                                        if (inSelectMode) onToggleSelect(track.id)
                                        else onOpenNowPlaying(index)
                                    }
                                    .testTag("track_icon_${track.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(Icons.Default.Check, "Ausgewählt", tint = accent)
                                } else if (track.previewUriString != null) {
                                    AsyncImage(
                                        model = Uri.parse(track.previewUriString),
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
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    PlaylistMarkersRow(collections = markers)
                                }
                            }

                            if (isCurrent && audioState.isPlaying) {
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
 * Supports `combinedClickable` long-press multi-select + Floating Playlist batch assign + PlaylistMarkersRow.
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
    onSelectItem: (Int) -> Unit,
    onToggleSelect: (Long) -> Unit,
    onSelectAll: () -> Unit,
    onSelectRange: () -> Unit,
    onClearSelection: () -> Unit,
    onCreateNewNote: (() -> Unit)? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val accent = MaterialTheme.colorScheme.primary
    val inSelectMode = selectedIds.isNotEmpty()

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.96f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = if (inSelectMode) onClearSelection else onBack,
                    modifier = Modifier.testTag("media_list_back")
                ) {
                    Icon(
                        imageVector = if (inSelectMode) Icons.Default.Close else Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Zurück",
                        tint = Color.White
                    )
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
                            "Rechts auf Playlist-Icon tippen zum Zuordnen"
                        } else {
                            "${items.size} Einträge · Lange drücken zum Markieren"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (inSelectMode) accent else MaterialTheme.colorScheme.onSurfaceVariant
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

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = sideMargin, end = (sideMargin + 66.dp), top = 4.dp, bottom = 148.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
                    val isCurrent = index == activeIndex
                    val isSelected = item.id in selectedIds
                    val markers = collectionsByFileId[item.id].orEmpty()

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = when {
                            isSelected -> accent.copy(alpha = 0.22f)
                            isCurrent -> Color(0xFF172034)
                            else -> Color(0xFF111624)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = if (isSelected || isCurrent) 1.5.dp else 1.dp,
                                color = when {
                                    isSelected -> accent
                                    isCurrent -> accent.copy(alpha = 0.65f)
                                    else -> Color.White.copy(alpha = 0.06f)
                                },
                                shape = RoundedCornerShape(16.dp)
                            )
                            .combinedClickable(
                                onClick = {
                                    if (inSelectMode) onToggleSelect(item.id)
                                    else onSelectItem(index)
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onToggleSelect(item.id)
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
                            // Thumbnail / Icon
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF1A2234)),
                                contentAlignment = Alignment.Center
                            ) {
                                when (mediaType) {
                                    MediaType.IMAGE -> {
                                        AsyncImage(
                                            model = Uri.parse(item.uriString),
                                            contentDescription = item.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    MediaType.VIDEO -> {
                                        AsyncImage(
                                            model = Uri.parse(item.previewUriString ?: item.uriString),
                                            contentDescription = item.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.6f)),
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
                                            .background(accent.copy(alpha = 0.52f)),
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
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
