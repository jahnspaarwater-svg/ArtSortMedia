package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VideoCameraBack
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.CaptureButtonPreset
import com.example.data.CapturePresetAction
import com.example.media.ActiveCaptureMode
import com.example.media.MediaProjectionCaptureState
import com.example.media.VoiceMemoRecordingState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

private val CAPTURE_PRESET_PALETTE = listOf(
    0xFFF43F5EL, // Rose Red
    0xFF38BDF8L, // Sky Cyan
    0xFFA855F7L, // Vivid Purple
    0xFF10B981L, // Emerald
    0xFFF59E0BL, // Amber
    0xFFEC4899L, // Pink
    0xFFFF8A3DL, // Studio Orange
    0xFF6366F1L  // Indigo
)

fun captureActionIcon(action: CapturePresetAction): ImageVector = when (action) {
    CapturePresetAction.SCREEN_VIDEO -> Icons.Default.Videocam
    CapturePresetAction.SCREENSHOT -> Icons.Default.Screenshot
    CapturePresetAction.INTERNAL_AUDIO -> Icons.Default.GraphicEq
    CapturePresetAction.EXTERNAL_MIC -> Icons.Default.Mic
    CapturePresetAction.CAMERA_PHOTO -> Icons.Default.CameraAlt
    CapturePresetAction.CAMERA_VIDEO -> Icons.Default.VideoCameraBack
}

fun capturePresetDetailLine(preset: CaptureButtonPreset): String {
    val parts = buildList {
        add(preset.action.label)
        if (preset.action == CapturePresetAction.SCREEN_VIDEO) {
            add(if (preset.highQuality) "1080p" else "720p")
            add(if (preset.withMicAudio) "Mit Mic" else "Ohne Mic")
        }
        add("${preset.folderName}/")
    }
    return parts.joinToString(" · ")
}

/**
 * Renders an individual, freely draggable Floating Button for every active [CaptureButtonPreset].
 * - Short Tap: Starts that preset's capture IMMEDIATELY without asking.
 * - Hold without releasing: Opens Settings directly into the expanded "Aufnahme-Hub & Presets" section.
 * - Drag (when unlocked): Moves freely & saves position.
 */
@Composable
fun FloatingCapturePresetButtonsLayer(
    presets: List<CaptureButtonPreset>,
    projectionState: MediaProjectionCaptureState,
    micState: VoiceMemoRecordingState,
    buttonAlpha: Float,
    iconSizeDp: Int,
    showLabel: Boolean,
    showDragNameBadge: Boolean,
    locked: Boolean,
    snapToGrid: Boolean,
    holdDurationMs: Long = 550L,
    onTriggerPreset: (CaptureButtonPreset) -> Unit,
    onHoldOpenCaptureSettings: () -> Unit,
    onSaveOffset: (String, Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val activePresets = remember(presets) { presets.filter { it.enabledAsFloatingButton } }
    if (activePresets.isEmpty()) return

    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val safeAlpha = buttonAlpha.coerceIn(0.15f, 1.0f)
    val orbSize = iconSizeDp.coerceIn(44, 64).dp
    val currentOnHoldSettings by rememberUpdatedState(onHoldOpenCaptureSettings)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val maxW = with(density) { maxWidth.toPx() }
        val maxH = with(density) { maxHeight.toPx() }
        val orbPx = with(density) { orbSize.toPx() }

        activePresets.forEachIndexed { idx, preset ->
            val currentTrigger by rememberUpdatedState(onTriggerPreset)
            val currentPreset by rememberUpdatedState(preset)

            val defaultX = with(density) { 14.dp.toPx() }
            val defaultY = (with(density) { 120.dp.toPx() } + idx * (orbPx + with(density) { 14.dp.toPx() }))
                .coerceIn(with(density) { 80.dp.toPx() }, (maxH - with(density) { 160.dp.toPx() }).coerceAtLeast(90f))

            var posX by remember(preset.id) {
                mutableFloatStateOf(if (preset.offsetX > 1f) preset.offsetX else defaultX)
            }
            var posY by remember(preset.id) {
                mutableFloatStateOf(if (preset.offsetY > 1f) preset.offsetY else defaultY)
            }
            var dragging by remember(preset.id) { mutableStateOf(false) }

            LaunchedEffect(preset.offsetX, preset.offsetY) {
                if (!dragging) {
                    posX = if (preset.offsetX > 1f) preset.offsetX else defaultX
                    posY = if (preset.offsetY > 1f) preset.offsetY else defaultY
                }
            }

            val clampedX = posX.coerceIn(8f, (maxW - orbPx - 12f).coerceAtLeast(16f))
            val clampedY = posY.coerceIn(with(density) { 70.dp.toPx() }, (maxH - orbPx - with(density) { 96.dp.toPx() }).coerceAtLeast(80f))

            val isThisRecording = when (preset.action) {
                CapturePresetAction.SCREEN_VIDEO -> projectionState.isRecording && projectionState.mode == ActiveCaptureMode.SCREEN_VIDEO
                CapturePresetAction.INTERNAL_AUDIO -> projectionState.isRecording && projectionState.mode == ActiveCaptureMode.INTERNAL_AUDIO
                CapturePresetAction.EXTERNAL_MIC -> micState.isRecording
                else -> false
            }

            val tintColor = Color(preset.colorHex)
            val pulseAlpha = if (isThisRecording) {
                rememberInfiniteTransition(label = "preset_pulse_${preset.id}").animateFloat(
                    initialValue = 0.45f,
                    targetValue = 1.0f,
                    animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
                    label = "preset_alpha_${preset.id}"
                ).value
            } else 1f

            Column(
                modifier = Modifier
                    .offset { IntOffset(clampedX.roundToInt(), clampedY.roundToInt()) }
                    .alpha(if (dragging) 1f else if (isThisRecording) safeAlpha.coerceAtLeast(0.45f) else safeAlpha)
                    .universalFloatingGestures(
                        gestureKey = "cap_preset_${preset.id}_${maxW.toInt()}_${maxH.toInt()}",
                        locked = locked,
                        hapticEnabled = true,
                        holdDurationMs = holdDurationMs,
                        dragSlopPx = -1f,
                        onDragStart = { dragging = true },
                        onDragDelta = { dx, dy ->
                            posX = (posX + dx).coerceIn(8f, (maxW - orbPx - 12f).coerceAtLeast(16f))
                            posY = (posY + dy).coerceIn(60f, (maxH - orbPx - 96f).coerceAtLeast(80f))
                        },
                        onDragEnd = {
                            dragging = false
                            val finalX = if (snapToGrid) snapFloatingOffset(posX) else posX
                            val finalY = if (snapToGrid) snapFloatingOffset(posY) else posY
                            posX = finalX
                            posY = finalY
                            onSaveOffset(currentPreset.id, finalX, finalY)
                        },
                        onTap = { currentTrigger(currentPreset) },
                        onHold = currentOnHoldSettings
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                UniversalFloatingDragBadge(
                    visible = dragging && showDragNameBadge,
                    label = preset.name,
                    accentColor = tintColor
                )

                Box(
                    modifier = Modifier
                        .size(orbSize)
                        .shadow(if (safeAlpha > 0.5f) 8.dp else 2.dp, CircleShape)
                        .clip(CircleShape)
                        .background(if (isThisRecording) Color(0xF01C0E15) else Color(0xE8131A2B))
                        .border(
                            width = if (isThisRecording) 2.dp else 1.5.dp,
                            color = tintColor.copy(alpha = if (isThisRecording) pulseAlpha else 0.82f),
                            shape = CircleShape
                        )
                        .testTag("capture_preset_fab_${preset.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isThisRecording) Icons.Default.Stop else captureActionIcon(preset.action),
                        contentDescription = "${preset.name} (${preset.action.label})",
                        tint = if (isThisRecording) Color.White else tintColor,
                        modifier = Modifier.size((iconSizeDp.coerceIn(44, 64) * 0.44f).dp)
                    )
                }

                if (showLabel || isThisRecording) {
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = Color(0xCC0D1322)
                    ) {
                        Text(
                            text = if (isThisRecording) "Stopp" else preset.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isThisRecording) tintColor else Color.White.copy(alpha = 0.9f),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Studio Dialog for creating or editing a Capture Preset / individual Floating Capture Button
 * for any supported recording type (Screen Video, Screenshot, Internal Audio, External Mic, Camera Photo/Video).
 */
@Composable
fun CapturePresetDesignerDialog(
    initialPreset: CaptureButtonPreset?,
    onSave: (CaptureButtonPreset) -> Unit,
    onDelete: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val isEditing = initialPreset != null
    var action by remember(initialPreset) {
        mutableStateOf(initialPreset?.action ?: CapturePresetAction.SCREEN_VIDEO)
    }
    var name by remember(initialPreset) {
        mutableStateOf(initialPreset?.name ?: action.label)
    }
    var customNameEdited by remember(initialPreset) { mutableStateOf(initialPreset != null) }
    var colorHex by remember(initialPreset) {
        mutableLongStateOf(initialPreset?.colorHex ?: action.defaultColorHex)
    }
    var enabledAsFloating by remember(initialPreset) {
        mutableStateOf(initialPreset?.enabledAsFloatingButton ?: true)
    }
    var withMicAudio by remember(initialPreset) {
        mutableStateOf(initialPreset?.withMicAudio ?: true)
    }
    var highQuality by remember(initialPreset) {
        mutableStateOf(initialPreset?.highQuality ?: true)
    }
    var folderName by remember(initialPreset) {
        mutableStateOf(initialPreset?.folderName ?: action.defaultFolder)
    }
    var filePrefix by remember(initialPreset) {
        mutableStateOf(initialPreset?.filePrefix ?: action.defaultPrefix)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF111726),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 680.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header + Live Button Preview
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val accent = Color(colorHex)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1A2236))
                            .border(2.dp, accent, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            captureActionIcon(action),
                            contentDescription = action.label,
                            tint = accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isEditing) "Aufnahme-Preset bearbeiten" else "Neues Aufnahme-Preset",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Als eigenen Floating-Button konfigurieren",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.65f)
                        )
                    }
                }

                // 6-Mode Selector Grid (2 columns x 3 rows)
                Text(
                    text = "Aufnahme-Typ",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CapturePresetAction.entries.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { option ->
                                val selected = option == action
                                val optColor = Color(option.defaultColorHex)
                                Surface(
                                    onClick = {
                                        val prevAction = action
                                        action = option
                                        if (!customNameEdited || name == prevAction.label) {
                                            name = option.label
                                        }
                                        if (folderName == prevAction.defaultFolder) {
                                            folderName = option.defaultFolder
                                        }
                                        if (filePrefix == prevAction.defaultPrefix) {
                                            filePrefix = option.defaultPrefix
                                        }
                                        if (!isEditing) {
                                            colorHex = option.defaultColorHex
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) optColor.copy(alpha = 0.22f) else Color(0xFF1A2133),
                                    border = BorderStroke(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) optColor else Color.White.copy(alpha = 0.10f)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("capture_preset_type_${option.name}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        Icon(
                                            captureActionIcon(option),
                                            contentDescription = option.label,
                                            tint = if (selected) optColor else Color.White.copy(alpha = 0.72f),
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Text(
                                            text = option.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Preset Name
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        customNameEdited = true
                    },
                    label = { Text("Button- / Preset-Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("capture_preset_name_input")
                )

                // Folder + Prefix row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = folderName,
                        onValueChange = { folderName = it },
                        label = { Text("Ziel-Ordner") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("capture_preset_folder_input")
                    )
                    OutlinedTextField(
                        value = filePrefix,
                        onValueChange = { filePrefix = it },
                        label = { Text("Datei-Präfix") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("capture_preset_prefix_input")
                    )
                }

                // Screen-Video specific preset options
                if (action == CapturePresetAction.SCREEN_VIDEO) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF171E30),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Mikrofon mit aufnehmen", style = MaterialTheme.typography.labelLarge, color = Color.White)
                                    Text("Kommentar-Ton ins Bildschirmvideo mischen", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f))
                                }
                                Switch(
                                    checked = withMicAudio,
                                    onCheckedChange = { withMicAudio = it },
                                    modifier = Modifier.testTag("capture_preset_mic_switch")
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Hohe Auflösung (1080p HD)", style = MaterialTheme.typography.labelLarge, color = Color.White)
                                    Text(if (highQuality) "Full HD · 8 Mbps" else "Kompakt 720p · 4 Mbps", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f))
                                }
                                Switch(
                                    checked = highQuality,
                                    onCheckedChange = { highQuality = it },
                                    modifier = Modifier.testTag("capture_preset_hq_switch")
                                )
                            }
                        }
                    }
                }

                // Color Swatches
                Text(
                    text = "Button-Farbe",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    CAPTURE_PRESET_PALETTE.forEach { hex ->
                        val picked = hex == colorHex
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    width = if (picked) 2.5.dp else 1.dp,
                                    color = if (picked) Color.White else Color.White.copy(alpha = 0.2f),
                                    shape = CircleShape
                                )
                                .clickable { colorHex = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            if (picked) {
                                Icon(Icons.Default.Check, contentDescription = "Gewählt", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                // Show as own Floating Button toggle
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF171E30),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Als eigenen Floating-Button zeigen",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                            Text(
                                text = "Frei verschiebbar, übernimmt Transparenz & Aufnahme-Schutz",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.6f)
                            )
                        }
                        Switch(
                            checked = enabledAsFloating,
                            onCheckedChange = { enabledAsFloating = it },
                            modifier = Modifier.testTag("capture_preset_floating_switch")
                        )
                    }
                }

                // Footer Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isEditing && onDelete != null && initialPreset != null) {
                        OutlinedButton(
                            onClick = { onDelete(initialPreset.id) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFFF43F5E).copy(alpha = 0.55f)),
                            modifier = Modifier.testTag("capture_preset_delete_btn")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Löschen", tint = Color(0xFFF43F5E), modifier = Modifier.size(18.dp))
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDismiss) {
                        Text("Abbrechen")
                    }
                    Button(
                        onClick = {
                            val cleanName = name.trim().ifBlank { action.label }
                            val cleanFolder = folderName.trim().replace(Regex("[/\\\\:*?\"<>|]"), "_").ifBlank { action.defaultFolder }
                            val cleanPrefix = filePrefix.trim().replace(Regex("[^a-zA-Z0-9_\\-äöüÄÖÜß]"), "_").ifBlank { action.defaultPrefix }
                            val result = CaptureButtonPreset(
                                id = initialPreset?.id ?: "preset_${System.currentTimeMillis()}",
                                name = cleanName,
                                action = action,
                                colorHex = colorHex,
                                enabledAsFloatingButton = enabledAsFloating,
                                withMicAudio = withMicAudio,
                                highQuality = highQuality,
                                folderName = cleanFolder,
                                filePrefix = cleanPrefix,
                                offsetX = initialPreset?.offsetX ?: 0f,
                                offsetY = initialPreset?.offsetY ?: 0f
                            )
                            onSave(result)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("capture_preset_save_btn")
                    ) {
                        Text(if (isEditing) "Speichern" else "Erstellen")
                    }
                }
            }
        }
    }
}
