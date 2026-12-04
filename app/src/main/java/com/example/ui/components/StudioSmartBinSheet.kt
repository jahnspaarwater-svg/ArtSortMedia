package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.CollectionWithCount
import com.example.data.MediaFileEntity
import com.example.data.MediaType
import com.example.data.MultiTrackEngine
import com.example.data.StudioClip
import com.example.data.StudioProject
import com.example.data.StudioTrack
import com.example.data.TrackType
import com.example.ui.theme.JetBrainsMonoFamily

/**
 * Smart-Medien-Ordner (Projekt-Bin) for the Multi-Spur-Editor:
 * - Browse ANY workspace media category OR any Playlist/Zielordner created via Floating Buttons!
 * - Each item displays a live Auto-Spur badge (e.g. "→ V1", "→ V2 (PiP)", "→ A1", "→ T1")
 *   based on file type and current Playhead occupancy.
 * - 1 tap inserts the file directly onto the optimal track!
 */
@Composable
fun StudioSmartBinDialog(
    project: StudioProject,
    playheadMs: Long,
    allFiles: List<MediaFileEntity>,
    collections: List<CollectionWithCount>,
    filesByCollectionId: Map<Long, List<MediaFileEntity>>,
    onInsertFile: (MediaFileEntity) -> Unit,
    onInsertQuickText: (String) -> Unit,
    onImportFiles: () -> Unit,
    onDismiss: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    // "ALL", "IMAGE", "VIDEO", "AUDIO", "TEXT", or "COL_<id>"
    var activeSource by remember { mutableStateOf("ALL") }
    var showQuickTextInput by remember { mutableStateOf(false) }
    var quickTextDraft by remember { mutableStateOf("") }

    val displayedFiles = remember(activeSource, allFiles, filesByCollectionId) {
        when {
            activeSource == "ALL" -> allFiles
            activeSource == "IMAGE" -> allFiles.filter { it.mediaType == MediaType.IMAGE }
            activeSource == "VIDEO" -> allFiles.filter { it.mediaType == MediaType.VIDEO }
            activeSource == "AUDIO" -> allFiles.filter { it.mediaType == MediaType.AUDIO }
            activeSource == "TEXT" -> allFiles.filter { it.mediaType == MediaType.TEXT }
            activeSource.startsWith("COL_") -> {
                val colId = activeSource.removePrefix("COL_").toLongOrNull()
                if (colId != null) filesByCollectionId[colId].orEmpty() else emptyList()
            }
            else -> allFiles
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.84f)
                .testTag("studio_smart_bin_dialog"),
            shape = RoundedCornerShape(26.dp),
            color = Color(0xFF0E1320),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.42f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.FolderOpen, null, tint = accent, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Smart-Medien-Ordner",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Antippen wählt automatisch die passende Spur (V1/V2/A/T)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, "Schließen", tint = Color.White)
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Quick action row: + Text-Titel & Import
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showQuickTextInput = !showQuickTextInput },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).testTag("smart_bin_quick_text")
                    ) {
                        Icon(Icons.Filled.TextFields, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Text-Titel", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = onImportFiles,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).testTag("smart_bin_import")
                    ) {
                        Icon(Icons.Filled.UploadFile, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Importieren", style = MaterialTheme.typography.labelMedium)
                    }
                }

                if (showQuickTextInput) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = quickTextDraft,
                            onValueChange = { quickTextDraft = it },
                            placeholder = { Text("Titel / Untertitel eingeben…") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (quickTextDraft.isNotBlank()) {
                                    onInsertQuickText(quickTextDraft.trim())
                                    quickTextDraft = ""
                                    showQuickTextInput = false
                                }
                            }
                        ) { Text("→ T1") }
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Folder / Playlist Source Chips (includes ALL user playlists!)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "ALL" to "Alle (${allFiles.size})",
                        "VIDEO" to "Videos",
                        "IMAGE" to "Bilder",
                        "AUDIO" to "Audio",
                        "TEXT" to "Texte"
                    ).forEach { (key, lbl) ->
                        FilterChip(
                            selected = activeSource == key,
                            onClick = { activeSource = key },
                            label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                    collections.forEach { colItem ->
                        val col = colItem.collection
                        val key = "COL_${col.id}"
                        FilterChip(
                            selected = activeSource == key,
                            onClick = { activeSource = key },
                            leadingIcon = {
                                CollectionBadgeAvatar(
                                    iconKey = col.iconKey,
                                    kind = col.kind,
                                    accentColor = Color(col.colorHex),
                                    isActive = activeSource == key,
                                    size = 18.dp
                                )
                            },
                            label = {
                                Text(
                                    text = "${col.name} (${colItem.itemCount})",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Files list with live Auto-Track prediction pill
                if (displayedFiles.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Noch keine Dateien in diesem Ordner",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        items(displayedFiles, key = { it.id }) { file ->
                            val typeTint = mediaTypeColor(file.mediaType)
                            val dur = file.durationMs.takeIf { it > 0L } ?: if (file.mediaType == MediaType.IMAGE) 4_000L else 5_000L
                            val predictedTrack = MultiTrackEngine.predictTargetTrackLabel(
                                project = project,
                                mediaType = file.mediaType,
                                playheadMs = playheadMs,
                                durationMs = dur
                            )

                            Surface(
                                onClick = { onInsertFile(file) },
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF141B2D),
                                border = BorderStroke(1.dp, typeTint.copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("smart_bin_file_${file.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Thumbnail / Media Type Icon
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(typeTint.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        val thumb = when {
                                            file.mediaType == MediaType.IMAGE -> file.uriString
                                            !file.previewUriString.isNullOrBlank() -> file.previewUriString
                                            else -> null
                                        }
                                        if (thumb != null) {
                                            AsyncImage(
                                                model = Uri.parse(thumb),
                                                contentDescription = file.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Icon(
                                                imageVector = mediaTypeIcon(file.mediaType),
                                                contentDescription = null,
                                                tint = typeTint,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }

                                    Spacer(Modifier.width(10.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = file.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val meta = if (file.durationMs > 0L) {
                                            "${file.mediaType.label} · ${formatDurationMs(file.durationMs)}"
                                        } else {
                                            "${file.mediaType.label} · ${formatFileSize(file.sizeBytes)}"
                                        }
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = JetBrainsMonoFamily,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    // Auto-Track Routing Badge
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = typeTint.copy(alpha = 0.20f),
                                        border = BorderStroke(1.dp, typeTint.copy(alpha = 0.65f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Filled.Add, null, tint = typeTint, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text(
                                                text = predictedTrack,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.Bold,
                                                color = typeTint
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Simple 3-card dialog to add extra Video/Overlay, Text, or Audio tracks dynamically.
 */
@Composable
fun StudioAddTrackDialog(
    onAddTrack: (TrackType) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Weitere Spur hinzufügen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    Triple(TrackType.VIDEO, Icons.Filled.Videocam, "Zusätzliche Video- / Bild-Overlay-Spur (PiP)"),
                    Triple(TrackType.TEXT, Icons.Filled.Description, "Weitere Text-, Titel- oder Untertitel-Spur"),
                    Triple(TrackType.AUDIO, Icons.Filled.AudioFile, "Zusätzliche Musik-, Sprach- oder Effekt-Spur")
                ).forEach { (type, icon, subtitle) ->
                    Surface(
                        onClick = {
                            onAddTrack(type)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF161D2F),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(type.label, style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
                                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}

/**
 * Pro Clip Inspector for fine-tuning selected Video/Image (PiP scale, opacity, color filter, fades, track swap),
 * Text (content, font size, color palette, vertical position, background, fades), or Audio (volume, speed, fades).
 */
@Composable
fun StudioClipInspectorDialog(
    clip: StudioClip,
    compatibleTracks: List<StudioTrack>,
    onApply: (StudioClip) -> Unit,
    onDismiss: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    var trackId by remember(clip.id) { mutableStateOf(clip.trackId) }
    var durationMs by remember(clip.id) { mutableLongStateOf(clip.durationMs) }
    var opacity by remember(clip.id) { mutableFloatStateOf(clip.opacity) }
    var pipScale by remember(clip.id) { mutableFloatStateOf(clip.pipScale) }
    var pipOffsetX by remember(clip.id) { mutableFloatStateOf(clip.pipOffsetX) }
    var pipOffsetY by remember(clip.id) { mutableFloatStateOf(clip.pipOffsetY) }
    var textContent by remember(clip.id) { mutableStateOf(clip.textContent) }
    var textSizeSp by remember(clip.id) { mutableFloatStateOf(clip.textSizeSp) }
    var textBgAlpha by remember(clip.id) { mutableFloatStateOf(clip.textBgAlpha) }
    var textColorHex by remember(clip.id) { mutableLongStateOf(clip.textColorHex) }
    var textPositionY by remember(clip.id) { mutableStateOf(clip.textPositionY) }
    var volume by remember(clip.id) { mutableFloatStateOf(clip.volume) }
    var fadeInMs by remember(clip.id) { mutableLongStateOf(clip.fadeInMs) }
    var fadeOutMs by remember(clip.id) { mutableLongStateOf(clip.fadeOutMs) }
    var speed by remember(clip.id) { mutableFloatStateOf(clip.speed) }
    var colorFilter by remember(clip.id) { mutableStateOf(clip.colorFilter) }

    val textColorChoices = listOf(0xFFFFFFFFL, 0xFFFFD166L, 0xFFFF8A3DL, 0xFF38BDF8L, 0xFF34D399L, 0xFFF472B6L)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Layers, null, tint = accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = clip.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Switch compatible track (e.g. V1 <-> V2, A1 <-> A2)
                if (compatibleTracks.size > 1) {
                    Text("Spur zuweisen", style = MaterialTheme.typography.labelLarge, color = Color.White)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        compatibleTracks.forEach { t ->
                            FilterChip(
                                selected = trackId == t.id,
                                onClick = { trackId = t.id },
                                label = { Text(t.label.substringBefore(' ')) }
                            )
                        }
                    }
                }

                // Duration precision steppers
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Clip-Dauer", style = MaterialTheme.typography.labelLarge, color = Color.White)
                    Text(
                        text = String.format("%.1fs", durationMs / 1000.0),
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = JetBrainsMonoFamily,
                        color = accent
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(-1000L to "-1s", -200L to "-0,2s", 200L to "+0,2s", 1000L to "+1s").forEach { (d, lbl) ->
                        Surface(
                            onClick = { durationMs = (durationMs + d).coerceAtLeast(400L) },
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF1A2236),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(lbl, style = MaterialTheme.typography.labelMedium, color = Color.White)
                            }
                        }
                    }
                }

                when (clip.mediaType) {
                    MediaType.VIDEO, MediaType.IMAGE -> {
                        Text("Farbfilter", style = MaterialTheme.typography.labelLarge, color = Color.White)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            com.example.data.EditFilter.entries.forEach { f ->
                                FilterChip(
                                    selected = colorFilter == f,
                                    onClick = { colorFilter = f },
                                    label = { Text(f.label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        Text(
                            text = "Deckkraft: ${(opacity * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                        Slider(
                            value = opacity,
                            onValueChange = { opacity = it },
                            valueRange = 0.15f..1.0f,
                            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                        )
                        Text(
                            text = "Größe / Bild-im-Bild (PiP): ${(pipScale * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                        Slider(
                            value = pipScale,
                            onValueChange = { pipScale = it },
                            valueRange = 0.25f..1.0f,
                            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = pipScale >= 0.98f,
                                onClick = {
                                    pipScale = 1.0f
                                    pipOffsetX = 0f
                                    pipOffsetY = 0f
                                },
                                label = { Text("Vollbild") }
                            )
                            FilterChip(
                                selected = pipScale < 0.7f,
                                onClick = {
                                    pipScale = 0.45f
                                    pipOffsetX = 0.24f
                                    pipOffsetY = -0.20f
                                },
                                label = { Text("PiP Ecke") }
                            )
                        }
                    }

                    MediaType.TEXT -> {
                        OutlinedTextField(
                            value = textContent,
                            onValueChange = { textContent = it },
                            label = { Text("Text-Overlay Inhalt") },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("Position", style = MaterialTheme.typography.labelMedium, color = Color.White)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("TOP" to "Oben", "CENTER" to "Mitte", "BOTTOM" to "Unten").forEach { (key, lbl) ->
                                FilterChip(
                                    selected = textPositionY == key,
                                    onClick = { textPositionY = key },
                                    label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                        Text("Textfarbe", style = MaterialTheme.typography.labelMedium, color = Color.White)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            textColorChoices.forEach { hex ->
                                val sel = textColorHex == hex
                                Surface(
                                    onClick = { textColorHex = hex },
                                    shape = androidx.compose.foundation.shape.CircleShape,
                                    color = Color(hex),
                                    border = BorderStroke(if (sel) 2.5.dp else 1.dp, if (sel) accent else Color.White.copy(alpha = 0.25f)),
                                    modifier = Modifier.size(26.dp)
                                ) {}
                            }
                        }
                        Text("Schriftgröße: ${textSizeSp.toInt()} sp", style = MaterialTheme.typography.labelMedium, color = Color.White)
                        Slider(value = textSizeSp, onValueChange = { textSizeSp = it }, valueRange = 14f..40f)
                        Text("Hintergrund-Deckkraft: ${(textBgAlpha * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = Color.White)
                        Slider(value = textBgAlpha, onValueChange = { textBgAlpha = it }, valueRange = 0f..0.95f)
                    }

                    MediaType.AUDIO -> {
                        Text("Lautstärke: ${(volume * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = Color.White)
                        Slider(value = volume, onValueChange = { volume = it }, valueRange = 0f..1.5f)
                        Text("Wiedergabe-Tempo: ${speed}×", style = MaterialTheme.typography.labelMedium, color = Color.White)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { sp ->
                                FilterChip(
                                    selected = kotlin.math.abs(speed - sp) < 0.02f,
                                    onClick = { speed = sp },
                                    label = { Text("${sp}×", style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }

                // Shared Smooth Fade-In / Fade-Out for ALL Clip Types (Visual Opacity & Audio Volume)
                Text(
                    text = "Übergang: Fade-In ${String.format("%.1fs", fadeInMs / 1000.0)} · Fade-Out ${String.format("%.1fs", fadeOutMs / 1000.0)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = accent
                )
                Slider(
                    value = fadeInMs.toFloat(),
                    onValueChange = { fadeInMs = ((it / 100f).toInt() * 100L) },
                    valueRange = 0f..2500f,
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                )
                Slider(
                    value = fadeOutMs.toFloat(),
                    onValueChange = { fadeOutMs = ((it / 100f).toInt() * 100L) },
                    valueRange = 0f..2500f,
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onApply(
                        clip.copy(
                            trackId = trackId,
                            durationMs = durationMs,
                            opacity = opacity,
                            pipScale = pipScale,
                            pipOffsetX = pipOffsetX,
                            pipOffsetY = pipOffsetY,
                            textContent = textContent,
                            textSizeSp = textSizeSp,
                            textBgAlpha = textBgAlpha,
                            textColorHex = textColorHex,
                            textPositionY = textPositionY,
                            volume = volume,
                            fadeInMs = fadeInMs,
                            fadeOutMs = fadeOutMs,
                            speed = speed,
                            colorFilter = colorFilter,
                            name = if (clip.mediaType == MediaType.TEXT && textContent.isNotBlank()) {
                                textContent.lines().first().take(22)
                            } else clip.name
                        )
                    )
                    onDismiss()
                }
            ) { Text("Übernehmen") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}
