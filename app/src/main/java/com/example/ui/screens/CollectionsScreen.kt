package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CollectionKind
import com.example.data.CollectionWithCount
import com.example.data.MediaCollectionEntity
import com.example.data.MediaFileEntity
import com.example.ui.components.collectionIcon
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.viewmodel.SwipeDeckUiState

@Composable
fun CollectionsScreen(
    state: SwipeDeckUiState,
    onOpenDetail: (Long?) -> Unit,
    onToggleFloating: (MediaCollectionEntity) -> Unit,
    onDeleteCollection: (MediaCollectionEntity) -> Unit,
    onRemoveFileFromCollection: (Long, Long) -> Unit,
    onOpenCreateCollection: () -> Unit,
    onOpenPreview: (Long) -> Unit,
    onToggleAudio: (MediaFileEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val detailCollection = state.selectedCollectionDetailId?.let { id ->
        state.collections.firstOrNull { it.collection.id == id }
    }

    if (detailCollection != null) {
        BackHandler { onOpenDetail(null) }
        CollectionDetailView(
            collectionWithCount = detailCollection,
            files = state.filesByCollectionId[detailCollection.collection.id].orEmpty(),
            state = state,
            onBack = { onOpenDetail(null) },
            onToggleFloating = { onToggleFloating(detailCollection.collection) },
            onRemoveFile = { fileId ->
                onRemoveFileFromCollection(detailCollection.collection.id, fileId)
            },
            onOpenPreview = onOpenPreview,
            onToggleAudio = onToggleAudio,
            modifier = modifier
        )
    } else {
        CollectionsGridView(
            collections = state.collections,
            onOpenDetail = { onOpenDetail(it) },
            onToggleFloating = onToggleFloating,
            onDeleteCollection = onDeleteCollection,
            onOpenCreateCollection = onOpenCreateCollection,
            modifier = modifier
        )
    }
}

@Composable
private fun CollectionsGridView(
    collections: List<CollectionWithCount>,
    onOpenDetail: (Long) -> Unit,
    onToggleFloating: (MediaCollectionEntity) -> Unit,
    onDeleteCollection: (MediaCollectionEntity) -> Unit,
    onOpenCreateCollection: () -> Unit,
    modifier: Modifier = Modifier
) {
    var kindFilter by remember { mutableStateOf<CollectionKind?>(null) }

    val filtered = remember(collections, kindFilter) {
        if (kindFilter == null) collections else collections.filter { it.collection.kind == kindFilter }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = kindFilter == null,
                    onClick = { kindFilter = null },
                    label = { Text("Alle (${collections.size})", style = MaterialTheme.typography.labelMedium) }
                )
                FilterChip(
                    selected = kindFilter == CollectionKind.FOLDER,
                    onClick = { kindFilter = if (kindFilter == CollectionKind.FOLDER) null else CollectionKind.FOLDER },
                    label = { Text("Ordner", style = MaterialTheme.typography.labelMedium) }
                )
                FilterChip(
                    selected = kindFilter == CollectionKind.PLAYLIST,
                    onClick = { kindFilter = if (kindFilter == CollectionKind.PLAYLIST) null else CollectionKind.PLAYLIST },
                    label = { Text("Playlists", style = MaterialTheme.typography.labelMedium) }
                )
            }

            Button(
                onClick = onOpenCreateCollection,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.testTag("collections_create_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Neu")
            }
        }

        Spacer(Modifier.height(6.dp))

        Text(
            text = "Angeheftete Ordner & Playlists erscheinen als schwebende Ziel-Buttons im Sortier-Deck.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 2.dp)
        )

        Spacer(Modifier.height(10.dp))

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 164.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 20.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(filtered, key = { it.collection.id }) { item ->
                val col = item.collection
                val accent = Color(col.colorHex)

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenDetail(col.id) }
                        .testTag("collection_card_${col.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .background(accent.copy(alpha = 0.2f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = collectionIcon(col.iconKey, col.kind),
                                    contentDescription = col.name,
                                    tint = accent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Row {
                                IconButton(
                                    onClick = { onToggleFloating(col) },
                                    modifier = Modifier
                                        .size(38.dp)
                                        .testTag("pin_floating_${col.id}")
                                ) {
                                    Icon(
                                        imageVector = if (col.isPinnedFloating) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                        contentDescription = if (col.isPinnedFloating) "Aus Floating-Leiste lösen" else "Als Floating-Button anheften",
                                        tint = if (col.isPinnedFloating) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteCollection(col) },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "${col.name} löschen",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = col.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = col.kind.label.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    fontFamily = JetBrainsMonoFamily
                                )
                                Text(
                                    text = "• ${item.itemCount} Dateien",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (col.isPinnedFloating) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = if (col.isPinnedFloating) "Floating-Button aktiv" else "Nur in Übersicht",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (col.isPinnedFloating) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionDetailView(
    collectionWithCount: CollectionWithCount,
    files: List<MediaFileEntity>,
    state: SwipeDeckUiState,
    onBack: () -> Unit,
    onToggleFloating: () -> Unit,
    onRemoveFile: (Long) -> Unit,
    onOpenPreview: (Long) -> Unit,
    onToggleAudio: (MediaFileEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val col = collectionWithCount.collection
    val accent = Color(col.colorHex)

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = accent.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("collection_detail_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Zurück zu Ordner & Playlists"
                    )
                }

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(accent.copy(alpha = 0.25f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = collectionIcon(col.iconKey, col.kind),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = col.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${col.kind.label} · ${files.size} einsortierte Dateien",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(onClick = onToggleFloating) {
                    Icon(
                        imageVector = if (col.isPinnedFloating) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                        contentDescription = "Floating-Button umschalten",
                        tint = if (col.isPinnedFloating) accent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        if (files.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Filled.FolderOpen,
                        contentDescription = null,
                        tint = accent.copy(alpha = 0.55f),
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Noch keine Dateien in „${col.name}“",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Ziehe Karten im Sortier-Deck einfach auf diesen Floating-Button.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 18.dp)
            ) {
                items(files, key = { it.id }) { file ->
                    ExplorerFileCard(
                        file = file,
                        assignedCollections = state.membershipsByFileId[file.id].orEmpty(),
                        isSelected = false,
                        audioState = state.audioState,
                        onClick = { onOpenPreview(file.id) },
                        onToggleSelect = null,
                        onToggleAudio = { onToggleAudio(file) },
                        trailingAction = {
                            IconButton(onClick = { onRemoveFile(file.id) }) {
                                Icon(
                                    imageVector = Icons.Filled.RemoveCircleOutline,
                                    contentDescription = "Aus ${col.name} entfernen",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    )
                }
            }
        }
    }
}
