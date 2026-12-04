package com.example.ui.screens

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.ExplorerSortOrder
import com.example.data.MediaCollectionEntity
import com.example.data.MediaFileEntity
import com.example.data.MediaType
import com.example.media.AudioPlaybackState
import com.example.ui.components.collectionIcon
import com.example.ui.components.formatDuration
import com.example.ui.components.formatFileSize
import com.example.ui.components.mediaTypeColor
import com.example.ui.components.mediaTypeIcon
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.AccentCoral
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.viewmodel.SwipeDeckUiState

@Composable
fun FileExplorerScreen(
    state: SwipeDeckUiState,
    onSearchChange: (String) -> Unit,
    onMediaFilterChange: (MediaType?) -> Unit,
    onFolderFilterChange: (String?) -> Unit,
    onSortOrderChange: (ExplorerSortOrder) -> Unit,
    onToggleOnlyUnsorted: () -> Unit,
    onToggleFileSelection: (Long) -> Unit,
    onClearSelection: () -> Unit,
    onSendSelectedToDeck: () -> Unit,
    onAssignSelectedToCollection: (List<Long>, MediaCollectionEntity) -> Unit,
    onOpenPreview: (Long) -> Unit,
    onToggleAudio: (MediaFileEntity) -> Unit,
    onImportPhotosVideos: () -> Unit,
    onImportAnyFiles: () -> Unit,
    onImportFolderTree: () -> Unit,
    onCreateNewTextNote: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showSortMenu by remember { mutableStateOf(false) }
    val filteredFiles = state.filteredExplorerFiles

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp)
    ) {
        // Quick Import & Create Strip
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 4.dp)
        ) {
            item {
                ExplorerActionChip(
                    icon = Icons.Filled.PhotoLibrary,
                    label = "Fotos & Videos",
                    accent = AccentCyan,
                    onClick = onImportPhotosVideos,
                    testTag = "import_photo_video_button"
                )
            }
            item {
                ExplorerActionChip(
                    icon = Icons.Filled.UploadFile,
                    label = "Audio / Text / Datei",
                    accent = AccentEmerald,
                    onClick = onImportAnyFiles,
                    testTag = "import_files_button"
                )
            }
            item {
                ExplorerActionChip(
                    icon = Icons.Filled.CreateNewFolder,
                    label = "Ordner verknüpfen",
                    accent = AccentCoral,
                    onClick = onImportFolderTree,
                    testTag = "import_folder_button"
                )
            }
            item {
                ExplorerActionChip(
                    icon = Icons.AutoMirrored.Filled.NoteAdd,
                    label = "Neue Textdatei",
                    accent = AccentAmber,
                    onClick = onCreateNewTextNote,
                    testTag = "create_text_note_button"
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        // Search + Sort Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = state.explorerSearchQuery,
                onValueChange = onSearchChange,
                placeholder = {
                    Text(
                        "Dateien, Ordner oder Text durchsuchen…",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = "Suchen", modifier = Modifier.size(20.dp))
                },
                trailingIcon = {
                    if (state.explorerSearchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "Suche leeren", modifier = Modifier.size(18.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("explorer_search_input")
            )

            Box {
                Surface(
                    onClick = { showSortMenu = true },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("explorer_sort_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Sort,
                            contentDescription = "Sortierung wählen",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false }
                ) {
                    ExplorerSortOrder.entries.forEach { order ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = order.label,
                                    fontWeight = if (order == state.explorerSortOrder) FontWeight.Bold else FontWeight.Normal,
                                    color = if (order == state.explorerSortOrder) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            onClick = {
                                onSortOrderChange(order)
                                showSortMenu = false
                            }
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Folder Path Breadcrumb Bar
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                FilterChip(
                    selected = state.explorerFolderFilter == null,
                    onClick = { onFolderFilterChange(null) },
                    label = { Text("Alle Pfade", style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(14.dp))
                    }
                )
            }
            items(state.availableFolders) { folder ->
                FilterChip(
                    selected = state.explorerFolderFilter == folder,
                    onClick = {
                        onFolderFilterChange(if (state.explorerFolderFilter == folder) null else folder)
                    },
                    label = { Text(folder, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        // Media Type + Unsorted Filters
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                FilterChip(
                    selected = state.explorerShowOnlyUnsorted,
                    onClick = onToggleOnlyUnsorted,
                    label = { Text("Nur offen", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                )
            }
            items(MediaType.entries) { type ->
                val accent = mediaTypeColor(type)
                FilterChip(
                    selected = state.explorerMediaFilter == type,
                    onClick = {
                        onMediaFilterChange(if (state.explorerMediaFilter == type) null else type)
                    },
                    label = { Text(type.label, style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = {
                        Icon(
                            imageVector = mediaTypeIcon(type),
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accent.copy(alpha = 0.22f)
                    )
                )
            }
        }

        // Multi-Select Batch Action Strip (send to Deck or directly into any Floating Playlist/Ordner)
        AnimatedVisibility(visible = state.explorerSelectedIds.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${state.explorerSelectedIds.size} markiert",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                onClick = onSendSelectedToDeck,
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("explorer_send_to_deck_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Style,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        "Ins Sortier-Deck",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                            Surface(
                                onClick = onClearSelection,
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                                modifier = Modifier.size(30.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.Close, contentDescription = "Auswahl aufheben", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(state.collections, key = { it.collection.id }) { item ->
                            val col = item.collection
                            val accent = Color(col.colorHex)
                            Surface(
                                onClick = {
                                    onAssignSelectedToCollection(state.explorerSelectedIds.toList(), col)
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.65f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = collectionIcon(col.iconKey, col.kind),
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = col.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // File List
        if (filteredFiles.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.FolderOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Keine passenden Dateien",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Passe Filter oder Suche an oder importiere weitere Medien vom Gerät.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(top = 4.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredFiles, key = { it.id }) { file ->
                    ExplorerFileCard(
                        file = file,
                        assignedCollections = state.membershipsByFileId[file.id].orEmpty(),
                        isSelected = file.id in state.explorerSelectedIds,
                        audioState = state.audioState,
                        onClick = { onOpenPreview(file.id) },
                        onToggleSelect = { onToggleFileSelection(file.id) },
                        onToggleAudio = { onToggleAudio(file) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ExplorerActionChip(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier
            .height(40.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(17.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun ExplorerFileCard(
    file: MediaFileEntity,
    assignedCollections: List<MediaCollectionEntity>,
    isSelected: Boolean,
    audioState: AudioPlaybackState,
    onClick: () -> Unit,
    onToggleSelect: (() -> Unit)?,
    onToggleAudio: () -> Unit,
    trailingAction: (@Composable () -> Unit)? = null
) {
    val accent = mediaTypeColor(file.mediaType)
    val isPlayingAudio = audioState.activeFileId == file.id && audioState.isPlaying

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("explorer_file_${file.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Media Thumbnail / Mini Player
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                when (file.mediaType) {
                    MediaType.IMAGE -> {
                        AsyncImage(
                            model = Uri.parse(file.uriString),
                            contentDescription = file.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    MediaType.VIDEO -> {
                        val thumb = file.previewUriString ?: file.uriString
                        AsyncImage(
                            model = Uri.parse(thumb),
                            contentDescription = file.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .background(Color.Black.copy(alpha = 0.6f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.Videocam,
                                contentDescription = null,
                                tint = AccentCoral,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    MediaType.AUDIO -> {
                        IconButton(
                            onClick = onToggleAudio,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Icon(
                                imageVector = if (isPlayingAudio) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (isPlayingAudio) "Audio pausieren" else "Audio abspielen",
                                tint = AccentEmerald,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                    MediaType.TEXT -> {
                        Icon(
                            imageVector = Icons.Filled.Description,
                            contentDescription = null,
                            tint = AccentAmber,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            // Metadata Column
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = file.mediaType.shortLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontFamily = JetBrainsMonoFamily
                    )
                    Text(
                        text = formatFileSize(file.sizeBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = JetBrainsMonoFamily
                    )
                    if (file.durationMs > 0L) {
                        Text(
                            text = "• ${formatDuration(file.durationMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = JetBrainsMonoFamily
                        )
                    }
                    Text(
                        text = "• ${file.folderPath}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Assigned Collection Chips
                if (assignedCollections.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        assignedCollections.take(3).forEach { col ->
                            val colColor = Color(col.colorHex)
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = colColor.copy(alpha = 0.16f),
                                border = BorderStroke(0.8.dp, colColor.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = col.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colColor,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (assignedCollections.size > 3) {
                            Text(
                                text = "+${assignedCollections.size - 3}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else if (!file.isSorted) {
                    Text(
                        text = "Offen im Sortier-Deck",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
                    )
                }
            }

            if (trailingAction != null) {
                trailingAction()
            } else if (onToggleSelect != null) {
                IconButton(
                    onClick = onToggleSelect,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                        contentDescription = "Datei auswählen",
                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
