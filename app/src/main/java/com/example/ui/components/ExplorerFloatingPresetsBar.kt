package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesomeMosaic
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.CropPortrait
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.AppSettings
import com.example.data.CollectionWithCount
import com.example.data.ExplorerFloatingPreset
import com.example.data.MediaCollectionEntity
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Right-edge Floating Stack Host that automatically detects when the user is inside the
 * File Explorer and switches to preconfigured Explorer Floating Presets (while offering a
 * 1-tap "Explorer ⇄ Playlists" switcher pill so playlists remain reachable anytime).
 */
@Composable
fun RightEdgeFloatingStackHost(
    isInFileExplorer: Boolean,
    explorerSelectedCount: Int,
    explorerLibraryViewActive: Boolean,
    playlists: List<CollectionWithCount>,
    activeMediumCollectionIds: Set<Long>,
    playlistSelectedCount: Int,
    settings: AppSettings,
    onPlaylistTap: (MediaCollectionEntity) -> Unit,
    onAddFloatingButton: () -> Unit,
    onHoldPlaylistForSettings: (MediaCollectionEntity) -> Unit,
    onPlaylistOffsetSaved: (Long, Float, Float) -> Unit,
    onTriggerExplorerPreset: (ExplorerFloatingPreset) -> Unit,
    onCreateExplorerFolder: (String) -> Unit,
    onOpenExplorerPresetSettings: () -> Unit,
    onExplorerOffsetSaved: (Float, Float) -> Unit,
    onUserInteraction: () -> Unit,
    dragController: MediaDragToFloatingController? = null,
    modifier: Modifier = Modifier
) {
    // Automatically resets to Explorer Presets whenever the user enters the File Explorer
    var manualPlaylistInExplorer by remember(isInFileExplorer) { mutableStateOf(false) }
    var showQuickFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }

    val forcePlaylistsForDrop = dragController?.isStageDropHighlightActive == true
    val showExplorerPresets = !forcePlaylistsForDrop &&
        isInFileExplorer &&
        settings.explorerAutoFloatingPresets &&
        !manualPlaylistInExplorer

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Context pill when auto-detected inside File Explorer: instant 1-tap Explorer ⇄ Playlists toggle
        if (isInFileExplorer && settings.explorerAutoFloatingPresets && !forcePlaylistsForDrop) {
            ExplorerFloatingModeSwitcherPill(
                inExplorerMode = showExplorerPresets,
                selectedCount = explorerSelectedCount,
                onToggleMode = {
                    onUserInteraction()
                    manualPlaylistInExplorer = !manualPlaylistInExplorer
                }
            )
        }

        if (showExplorerPresets) {
            ExplorerFloatingPresetsBar(
                settings = settings,
                explorerSelectedCount = explorerSelectedCount,
                explorerLibraryViewActive = explorerLibraryViewActive,
                onPresetTap = { preset ->
                    onUserInteraction()
                    if (preset == ExplorerFloatingPreset.NEW_FOLDER) {
                        newFolderName = ""
                        showQuickFolderDialog = true
                    } else {
                        onTriggerExplorerPreset(preset)
                    }
                },
                onHoldForSettings = {
                    onUserInteraction()
                    onOpenExplorerPresetSettings()
                },
                onOffsetSaved = onExplorerOffsetSaved,
                onUserInteraction = onUserInteraction
            )
        } else {
            FloatingPlaylistBar(
                playlists = playlists,
                activeMediumCollectionIds = activeMediumCollectionIds,
                selectedCount = playlistSelectedCount,
                settings = settings,
                onPlaylistTap = onPlaylistTap,
                onAddFloatingButton = onAddFloatingButton,
                onHoldForSettings = onHoldPlaylistForSettings,
                onOffsetSaved = onPlaylistOffsetSaved,
                onUserInteraction = onUserInteraction,
                dragController = dragController
            )
        }
    }

    if (showQuickFolderDialog) {
        AlertDialog(
            onDismissRequest = { showQuickFolderDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.CreateNewFolder, contentDescription = null, tint = Color(0xFF10B981))
                    Spacer(Modifier.width(8.dp))
                    Text("Neuer Ordner")
                }
            },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("Ordnername") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("explorer_quick_folder_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = newFolderName.trim()
                        if (trimmed.isNotEmpty()) {
                            onCreateExplorerFolder(trimmed)
                            showQuickFolderDialog = false
                        }
                    },
                    enabled = newFolderName.trim().isNotEmpty(),
                    modifier = Modifier.testTag("explorer_quick_folder_confirm")
                ) {
                    Text("Erstellen")
                }
            },
            dismissButton = {
                TextButton(onClick = { showQuickFolderDialog = false }) {
                    Text("Abbrechen")
                }
            }
        )
    }
}

@Composable
private fun ExplorerFloatingModeSwitcherPill(
    inExplorerMode: Boolean,
    selectedCount: Int,
    onToggleMode: () -> Unit
) {
    val accent = if (inExplorerMode) Color(0xFF38BDF8) else MaterialTheme.colorScheme.primary
    Surface(
        onClick = onToggleMode,
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0E1422).copy(alpha = 0.92f),
        border = BorderStroke(1.1.dp, accent.copy(alpha = 0.65f)),
        shadowElevation = 6.dp,
        modifier = Modifier
            .padding(end = 10.dp)
            .testTag("explorer_floating_mode_toggle")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (inExplorerMode) Icons.Filled.FolderOpen else Icons.Filled.QueueMusic,
                contentDescription = if (inExplorerMode) "Zu Playlists wechseln" else "Zu Explorer-Presets wechseln",
                tint = accent,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = if (inExplorerMode) {
                    if (selectedCount > 0) "Explorer · $selectedCount" else "Explorer"
                } else {
                    "Playlists"
                },
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1
            )
        }
    }
}

/**
 * Draggable stack of preconfigured Explorer Floating Button Presets.
 * Tap = instant Explorer action · Hold (650ms) = opens Explorer & Presets settings.
 */
@Composable
fun ExplorerFloatingPresetsBar(
    settings: AppSettings,
    explorerSelectedCount: Int,
    explorerLibraryViewActive: Boolean,
    onPresetTap: (ExplorerFloatingPreset) -> Unit,
    onHoldForSettings: () -> Unit,
    onOffsetSaved: (Float, Float) -> Unit,
    onUserInteraction: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val activePresets = remember(settings.explorerFloatingPresetsCsv) {
        ExplorerFloatingPreset.parseCsv(settings.explorerFloatingPresetsCsv)
    }

    var offsetX by remember(settings.explorerFloatingOffsetX) { mutableFloatStateOf(settings.explorerFloatingOffsetX) }
    var offsetY by remember(settings.explorerFloatingOffsetY) { mutableFloatStateOf(settings.explorerFloatingOffsetY) }
    var isDragging by remember { mutableStateOf(false) }

    val dragScale by animateFloatAsState(
        targetValue = if (isDragging) 1.06f else 1.0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "explorer_presets_drag_scale"
    )
    val sizeDp = settings.iconSizeDp.coerceIn(42, 66).dp
    val accent = MaterialTheme.colorScheme.primary

    Column(
        modifier = modifier
            .padding(end = 10.dp)
            .zIndex(if (isDragging) 25f else 0f)
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .scale(dragScale)
            .testTag("explorer_floating_presets_bar"),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        activePresets.forEach { preset ->
            val isHighlighted = when (preset) {
                ExplorerFloatingPreset.ASPECT_PROFILE -> settings.fmGridAspectMode == 3
                ExplorerFloatingPreset.VIEW_MODE -> settings.fmGridView
                ExplorerFloatingPreset.SELECT_ALL -> explorerSelectedCount > 0
                ExplorerFloatingPreset.SPLIT_SCREEN -> settings.fmSplitScreen
                else -> false
            }
            val badgeText = when {
                preset == ExplorerFloatingPreset.SELECT_ALL && explorerSelectedCount > 0 ->
                    explorerSelectedCount.toString()
                preset == ExplorerFloatingPreset.ASPECT_PROFILE ->
                    when (settings.fmGridAspectMode) {
                        3 -> "ORI"
                        1 -> "4:5"
                        2 -> "16:9"
                        else -> "1:1"
                    }
                preset == ExplorerFloatingPreset.VIEW_MODE ->
                    if (explorerLibraryViewActive) "GAL" else if (settings.fmGridView) "GRID" else "LIST"
                else -> null
            }

            val presetColor = Color(preset.colorHex)
            val icon = explorerPresetIcon(
                preset = preset,
                isOriginalAspect = settings.fmGridAspectMode == 3,
                isGridView = settings.fmGridView
            )

            UniversalFloatingOrb(
                icon = icon,
                contentDescription = preset.label,
                accentColor = presetColor,
                sizeDp = sizeDp,
                isHighlighted = isHighlighted,
                isDragging = false,
                badgeText = badgeText,
                badgeBgColor = if (isHighlighted) presetColor else Color(0xFF1E293B),
                badgeTextColor = if (isHighlighted) Color(0xFF0A0D14) else Color.White,
                showLabel = settings.iconShowLabel || isDragging,
                labelText = preset.shortLabel,
                modifier = Modifier
                    .universalFloatingGestures(
                        gestureKey = preset.key,
                        locked = settings.floatingButtonsLocked,
                        hapticEnabled = settings.hapticFeedbackEnabled,
                        holdDurationMs = 650L,
                        dragSlopPx = 18f,
                        onInteraction = onUserInteraction,
                        onDragStart = { isDragging = true },
                        onDragDelta = { dx, dy ->
                            offsetX = (offsetX + dx).coerceIn(-680f, 36f)
                            offsetY = (offsetY + dy).coerceIn(-460f, 460f)
                        },
                        onDragEnd = {
                            isDragging = false
                            val fx = if (settings.floatingSnapToGrid) snapFloatingOffset(offsetX) else offsetX
                            val fy = if (settings.floatingSnapToGrid) snapFloatingOffset(offsetY) else offsetY
                            offsetX = fx
                            offsetY = fy
                            onOffsetSaved(fx, fy)
                        },
                        onTap = { onPresetTap(preset) },
                        onHold = onHoldForSettings
                    )
                    .testTag("explorer_preset_btn_${preset.key.lowercase()}")
            )
        }

        // Compact Gear Button to customize Explorer Presets in Settings directly
        val gearSize = (settings.iconSizeDp * 0.72f).coerceIn(34f, 46f).dp
        Surface(
            onClick = {
                onUserInteraction()
                onHoldForSettings()
            },
            shape = CircleShape,
            color = Color(0xFF141A29).copy(alpha = 0.88f),
            shadowElevation = 5.dp,
            modifier = Modifier
                .size(gearSize)
                .border(1.2.dp, accent.copy(alpha = 0.55f), CircleShape)
                .testTag("explorer_presets_config_btn")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = "Explorer-Presets konfigurieren",
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private fun explorerPresetIcon(
    preset: ExplorerFloatingPreset,
    isOriginalAspect: Boolean,
    isGridView: Boolean
): ImageVector = when (preset) {
    ExplorerFloatingPreset.ASPECT_PROFILE -> if (isOriginalAspect) Icons.Filled.AutoAwesomeMosaic else Icons.Filled.CropPortrait
    ExplorerFloatingPreset.VIEW_MODE -> if (isGridView) Icons.Filled.GridView else Icons.AutoMirrored.Filled.FormatListBulleted
    ExplorerFloatingPreset.SELECT_ALL -> Icons.Filled.SelectAll
    ExplorerFloatingPreset.NEW_FOLDER -> Icons.Filled.CreateNewFolder
    ExplorerFloatingPreset.WEB_CANVAS -> Icons.Filled.Language
    ExplorerFloatingPreset.STORAGE_TOOLS -> Icons.Filled.Storage
    ExplorerFloatingPreset.QUICK_IMPORT -> Icons.Filled.AddPhotoAlternate
    ExplorerFloatingPreset.SPLIT_SCREEN -> Icons.Filled.ViewAgenda
}
