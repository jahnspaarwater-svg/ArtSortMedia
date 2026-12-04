package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.FilterBAndW
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.EditFilter
import com.example.data.MediaFileEntity
import com.example.data.MediaType
import com.example.ui.components.formatDurationMs

/**
 * Non-destructive Image Editor (Bild Level 2 / 2s center hold).
 * Supports 90° rotation, color filters, and brightness with swipeable tool carousel.
 * Always saves as a new copy (`_editN.jpg`) — never overwrites the original!
 */
@Composable
fun ImageEditPanel(
    image: MediaFileEntity,
    isSaving: Boolean,
    onSaveCopy: (rotation: Float, filter: EditFilter, brightness: Float) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var rotation by remember(image.id) { mutableFloatStateOf(0f) }
    var filter by remember(image.id) { mutableStateOf(EditFilter.NONE) }
    var brightness by remember(image.id) { mutableFloatStateOf(1.0f) }
    var activeToolTab by remember { mutableIntStateOf(0) } // 0=Drehen, 1=Filter, 2=Helligkeit

    val liveColorFilter = remember(filter, brightness) {
        val m = ColorMatrix()
        when (filter) {
            EditFilter.NONE -> Unit
            EditFilter.GRAYSCALE -> m.setToSaturation(0f)
            EditFilter.SEPIA -> m.set(
                ColorMatrix(
                    floatArrayOf(
                        0.393f, 0.769f, 0.189f, 0f, 0f,
                        0.349f, 0.686f, 0.168f, 0f, 0f,
                        0.272f, 0.534f, 0.131f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            EditFilter.INVERT -> m.set(
                ColorMatrix(
                    floatArrayOf(
                        -1f, 0f, 0f, 0f, 255f,
                        0f, -1f, 0f, 0f, 255f,
                        0f, 0f, -1f, 0f, 255f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
        val b = brightness.coerceIn(0.4f, 1.6f)
        val bright = ColorMatrix(
            floatArrayOf(
                b, 0f, 0f, 0f, 0f,
                0f, b, 0f, 0f, 0f,
                0f, 0f, b, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        m.timesAssign(bright)
        ColorFilter.colorMatrix(m)
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = Color(0xFF090B10)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("image_editor_close")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Schließen")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Bild-Editor (Kopie)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = image.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = {
                        rotation = 0f
                        filter = EditFilter.NONE
                        brightness = 1f
                    },
                    modifier = Modifier.testTag("image_editor_reset")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Zurücksetzen")
                }
                Spacer(Modifier.width(4.dp))
                Button(
                    onClick = { onSaveCopy(rotation, filter, brightness) },
                    enabled = !isSaving,
                    modifier = Modifier.testTag("image_editor_save")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isSaving) "Speichert…" else "Kopie")
                }
            }

            // Live preview canvas
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(16.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF05070B)),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = image.uriString,
                    contentDescription = image.name,
                    contentScale = ContentScale.Fit,
                    colorFilter = liveColorFilter,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationZ = rotation }
                )
            }

            // Swipeable tool dock
            var dragAccum by remember { mutableFloatStateOf(0f) }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (dragAccum < -60f) activeToolTab = (activeToolTab + 1) % 3
                                else if (dragAccum > 60f) activeToolTab = (activeToolTab + 2) % 3
                                dragAccum = 0f
                            },
                            onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount }
                        )
                    },
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            Triple(0, "Drehen", Icons.AutoMirrored.Filled.RotateRight),
                            Triple(1, "Filter", Icons.Default.FilterBAndW),
                            Triple(2, "Helligkeit", Icons.Default.Brightness6)
                        ).forEach { (idx, label, icon) ->
                            FilterChip(
                                selected = activeToolTab == idx,
                                onClick = { activeToolTab = idx },
                                label = { Text(label) },
                                leadingIcon = { Icon(icon, null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    when (activeToolTab) {
                        0 -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { rotation = (rotation - 90f + 360f) % 360f },
                                    modifier = Modifier.testTag("image_rotate_left")
                                ) {
                                    Text("-90° Links")
                                }
                                Text(
                                    text = "${rotation.toInt()}°",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Button(
                                    onClick = { rotation = (rotation + 90f) % 360f },
                                    modifier = Modifier.testTag("image_rotate_right")
                                ) {
                                    Text("+90° Rechts")
                                }
                            }
                        }
                        1 -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                EditFilter.entries.forEach { f ->
                                    val selected = filter == f
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { filter = f }
                                            .border(
                                                width = if (selected) 2.dp else 1.dp,
                                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                                shape = RoundedCornerShape(14.dp)
                                            ),
                                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = f.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        2 -> {
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Helligkeit", style = MaterialTheme.typography.labelMedium)
                                    Text(
                                        "${(brightness * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Slider(
                                    value = brightness,
                                    onValueChange = { brightness = it },
                                    valueRange = 0.4f..1.6f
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
 * Non-destructive Audio & Video Trim Editor.
 * Saves `_trimN.wav` (real PCM slice) or `_trimN.mp4/.clip` without touching the original.
 */
@Composable
fun TrimEditorPanel(
    media: MediaFileEntity,
    isSaving: Boolean,
    onPreviewSeek: (Long) -> Unit,
    onSaveTrimCopy: (startMs: Long, endMs: Long) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val totalMs = media.durationMs.coerceAtLeast(4_000L)
    var range by remember(media.id) { mutableStateOf(0f..totalMs.toFloat()) }
    val isAudio = media.mediaType == MediaType.AUDIO

    Surface(
        modifier = modifier.fillMaxSize(),
        color = Color(0xFF0A0D14)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("trim_editor_close")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Schließen")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isAudio) "Audio-Trim-Editor" else "Video-Trim-Editor",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = media.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    onClick = { onSaveTrimCopy(range.start.toLong(), range.endInclusive.toLong()) },
                    enabled = !isSaving && (range.endInclusive - range.start) >= 500f,
                    modifier = Modifier.testTag("trim_editor_save")
                ) {
                    Icon(Icons.Default.ContentCut, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isSaving) "Schneidet…" else "Kopie speichern")
                }
            }

            Spacer(Modifier.height(20.dp))

            // Visual preview card
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer),
                contentAlignment = Alignment.Center
            ) {
                val thumbUri = media.previewUriString
                if (thumbUri != null) {
                    AsyncImage(
                        model = thumbUri,
                        contentDescription = media.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        alpha = 0.55f
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
                            .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isAudio) Icons.Default.MusicNote else Icons.Default.Videocam,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "${formatDurationMs(range.start.toLong())}  →  ${formatDurationMs(range.endInclusive.toLong())}",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Ausschnitt: ${formatDurationMs((range.endInclusive - range.start).toLong())} von ${formatDurationMs(totalMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(16.dp))
                    OutlinedButton(
                        onClick = { onPreviewSeek(range.start.toLong()) },
                        modifier = Modifier.testTag("trim_preview_start")
                    ) {
                        Icon(Icons.Default.PlayArrow, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Ab Startpunkt anhören")
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            // RangeSlider dock
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Start: ${formatDurationMs(range.start.toLong())}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Ende: ${formatDurationMs(range.endInclusive.toLong())}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    RangeSlider(
                        value = range,
                        onValueChange = { next ->
                            if (next.endInclusive - next.start >= 500f) {
                                range = next
                            }
                        },
                        valueRange = 0f..totalMs.toFloat(),
                        modifier = Modifier.testTag("trim_range_slider")
                    )
                    Text(
                        text = "Originaldatei bleibt unverändert — Ergebnis wird als neue _trim-Kopie abgelegt.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * Fullscreen in-place Text/Markdown Editor (blocks all background swipe/edge gestures while open).
 */
@Composable
fun TextFullscreenEditor(
    file: MediaFileEntity,
    onSave: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var content by remember(file.id) { mutableStateOf(file.textPreview) }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = Color(0xFF0B0E16)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("text_editor_close")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Abbrechen")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = file.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Direktbearbeitung · Gesten pausiert",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Button(
                    onClick = { onSave(content) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.testTag("text_editor_save")
                ) {
                    Icon(Icons.Default.Check, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Speichern")
                }
            }

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("text_editor_field"),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color(0xFFF1F5F9)),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = Color(0xFF111624),
                    unfocusedContainerColor = Color(0xFF111624)
                ),
                shape = RoundedCornerShape(18.dp)
            )
        }
    }
}
