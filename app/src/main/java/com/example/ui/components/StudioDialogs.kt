package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.CollectionKind
import com.example.data.CollectionWithCount
import com.example.data.MediaCollectionEntity
import com.example.data.MediaFileEntity
import com.example.data.MediaType
import com.example.data.SwipeBindingEntity
import com.example.data.SwipeDirection
import com.example.media.AudioPlaybackState
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.CollectionColorPalette
import com.example.ui.theme.JetBrainsMonoFamily

private val AvailableIconKeys = listOf(
    "folder", "playlist", "heart", "music", "movie", "photo", "notes", "star", "bolt", "archive"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilePreviewDialog(
    file: MediaFileEntity,
    allCollections: List<CollectionWithCount>,
    assignedCollections: List<MediaCollectionEntity>,
    audioState: AudioPlaybackState,
    onDismiss: () -> Unit,
    onToggleAudio: () -> Unit,
    onSeekAudio: (Long) -> Unit,
    onAssignToCollection: (MediaCollectionEntity) -> Unit,
    onRemoveFromCollection: (Long) -> Unit,
    onToggleStar: () -> Unit,
    onSaveText: (String) -> Unit,
    onRenameFile: (String) -> Unit,
    onDeleteFile: () -> Unit
) {
    var isEditingText by remember(file.id) { mutableStateOf(false) }
    var draftText by remember(file.id, file.textPreview) { mutableStateOf(file.textPreview) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameDraft by remember(file.id, file.name) { mutableStateOf(file.name) }

    val assignedIds = remember(assignedCollections) { assignedCollections.map { it.id }.toSet() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f)
                .testTag("file_preview_dialog"),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = file.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${file.folderPath} · ${formatFileSize(file.sizeBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = JetBrainsMonoFamily
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onToggleStar) {
                            Icon(
                                imageVector = if (file.isStarred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = "Favorit markieren",
                                tint = if (file.isStarred) AccentAmber else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { showRenameDialog = true }) {
                            Icon(Icons.Filled.Edit, contentDescription = "Umbenennen")
                        }
                        IconButton(onClick = onDeleteFile) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Datei entfernen")
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "Schließen")
                        }
                    }
                }

                // Media Preview or Live Text Editor
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .clip(RoundedCornerShape(18.dp))
                ) {
                    if (file.mediaType == MediaType.TEXT && isEditingText) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            OutlinedTextField(
                                value = draftText,
                                onValueChange = { draftText = it },
                                label = { Text("Textinhalt bearbeiten") },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = {
                                    draftText = file.textPreview
                                    isEditingText = false
                                }) {
                                    Text("Abbrechen")
                                }
                                Spacer(Modifier.width(8.dp))
                                Button(onClick = {
                                    onSaveText(draftText)
                                    isEditingText = false
                                }) {
                                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Speichern")
                                }
                            }
                        }
                    } else {
                        MultimediaCardBody(
                            file = file,
                            audioState = audioState,
                            onToggleAudio = onToggleAudio,
                            onSeekAudio = onSeekAudio,
                            compact = false
                        )
                        if (file.mediaType == MediaType.TEXT) {
                            Surface(
                                onClick = { isEditingText = true },
                                shape = RoundedCornerShape(12.dp),
                                color = AccentAmber,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Edit,
                                        contentDescription = "Bearbeiten",
                                        tint = Color(0xFF1A1405),
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        "Bearbeiten",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color(0xFF1A1405)
                                    )
                                }
                            }
                        }
                    }
                }

                // Collection Assignment Chips
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Ordner & Playlists zuordnen",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        allCollections.forEach { item ->
                            val col = item.collection
                            val isMember = col.id in assignedIds
                            val accent = Color(col.colorHex)
                            Surface(
                                onClick = {
                                    if (isMember) onRemoveFromCollection(col.id)
                                    else onAssignToCollection(col)
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isMember) accent.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(
                                    width = if (isMember) 1.5.dp else 1.dp,
                                    color = if (isMember) accent else MaterialTheme.colorScheme.outline
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isMember) Icons.Filled.Check else Icons.Filled.Add,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = col.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Datei umbenennen") },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    singleLine = true,
                    label = { Text("Dateiname") }
                )
            },
            confirmButton = {
                Button(onClick = {
                    onRenameFile(renameDraft)
                    showRenameDialog = false
                }) {
                    Text("Speichern")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Abbrechen")
                }
            }
        )
    }
}

@Composable
fun CreateCollectionDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, kind: CollectionKind, colorHex: Long, iconKey: String, isPinnedFloating: Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(CollectionKind.PLAYLIST) }
    var selectedColor by remember { mutableLongStateOf(CollectionColorPalette.first()) }
    var selectedIcon by remember { mutableStateOf("playlist") }
    var pinFloating by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Neuer Ordner / Playlist") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    placeholder = { Text("z. B. Sommer-Reels, Lo-Fi Mix") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_collection_name_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = kind == CollectionKind.FOLDER,
                        onClick = {
                            kind = CollectionKind.FOLDER
                            if (selectedIcon == "playlist") selectedIcon = "folder"
                        },
                        label = { Text("Ordner") }
                    )
                    FilterChip(
                        selected = kind == CollectionKind.PLAYLIST,
                        onClick = {
                            kind = CollectionKind.PLAYLIST
                            if (selectedIcon == "folder") selectedIcon = "playlist"
                        },
                        label = { Text("Playlist") }
                    )
                }

                Text("Akzentfarbe", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CollectionColorPalette) { hex ->
                        val c = Color(hex)
                        val selected = selectedColor == hex
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(
                                    width = if (selected) 3.dp else 0.dp,
                                    color = if (selected) Color.White else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { selectedColor = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = Color(0xFF0A0D14), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                Text("Symbol", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AvailableIconKeys) { key ->
                        val selected = selectedIcon == key
                        val accent = Color(selectedColor)
                        Surface(
                            onClick = { selectedIcon = key },
                            shape = CircleShape,
                            color = if (selected) accent.copy(alpha = 0.28f) else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, if (selected) accent else MaterialTheme.colorScheme.outline),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = collectionIcon(key, kind),
                                    contentDescription = key,
                                    tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Als Floating-Button anheften", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Direkt im Sortier-Deck per Ziehen & Tippen erreichbar",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = pinFloating, onCheckedChange = { pinFloating = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name, kind, selectedColor, selectedIcon, pinFloating) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("confirm_create_collection_button")
            ) {
                Text("Erstellen")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Abbrechen")
            }
        }
    )
}

@Composable
fun SwipeBindingConfigDialog(
    bindings: Map<SwipeDirection, SwipeBindingEntity>,
    collections: List<CollectionWithCount>,
    onUpdateBinding: (SwipeDirection, Long?, String) -> Unit,
    onDismiss: () -> Unit
) {
    val colById = remember(collections) { collections.associate { it.collection.id to it.collection } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("4-Wege Swipe-Ziele konfigurieren") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Weise jeder Tinder-Wischrichtung einen beliebigen Ordner, eine Playlist oder eine Aktion zu.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                SwipeDirection.entries.forEach { dir ->
                    var expanded by remember(dir) { mutableStateOf(false) }
                    val current = bindings[dir]
                    val currentText = when (current?.builtInAction) {
                        "COLLECTION" -> current.collectionId?.let { colById[it]?.name } ?: "Ordner wählen"
                        "ARCHIVE" -> "Archivieren / Überspringen"
                        "REQUEUE" -> "Später (ans Ende)"
                        else -> "Später"
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Swipe ${dir.label}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Box {
                            OutlinedButton(onClick = { expanded = true }) {
                                Text(currentText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            DropdownMenu(
                                expanded = expanded,
                                onDismissRequest = { expanded = false }
                            ) {
                                collections.forEach { item ->
                                    val col = item.collection
                                    DropdownMenuItem(
                                        text = { Text("${col.kind.label}: ${col.name}") },
                                        onClick = {
                                            onUpdateBinding(dir, col.id, "COLLECTION")
                                            expanded = false
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Aktion: Archivieren / Überspringen") },
                                    onClick = {
                                        onUpdateBinding(dir, null, "ARCHIVE")
                                        expanded = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Aktion: Später (ans Ende)") },
                                    onClick = {
                                        onUpdateBinding(dir, null, "REQUEUE")
                                        expanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Fertig")
            }
        }
    )
}

@Composable
fun CreateTextFileDialog(
    onDismiss: () -> Unit,
    onCreate: (fileName: String, content: String) -> Unit
) {
    var fileName by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Neue Textdatei erstellen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text("Dateiname (z. B. Idee.md)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Inhalt") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(fileName, content) },
                enabled = fileName.isNotBlank()
            ) {
                Text("Speichern")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Abbrechen")
            }
        }
    )
}
