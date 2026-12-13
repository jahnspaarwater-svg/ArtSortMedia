package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HomeRepairService
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.example.data.AssignmentAction
import com.example.data.CollectionWithCount
import com.example.data.MediaCollectionEntity
import com.example.data.MediaType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * TikTok-style draggable Floating Playlist Stack (right edge).
 *
 * CRITICAL (Fixes Bug M9): Every callback (`onPlaylistTap`, `onHoldForSettings`, `onOffsetSaved`)
 * is wrapped in `rememberUpdatedState` inside `pointerInput(playlist.id)` so tapping ALWAYS sees
 * the freshest `currentMediumId` and `selectedIds`!
 */
@Composable
fun FloatingPlaylistBar(
    playlists: List<CollectionWithCount>,
    activeMediumCollectionIds: Set<Long>,
    selectedCount: Int,
    settings: AppSettings,
    onPlaylistTap: (MediaCollectionEntity) -> Unit,
    onAddFloatingButton: () -> Unit,
    onHoldForSettings: (MediaCollectionEntity) -> Unit,
    onOffsetSaved: (playlistId: Long, x: Float, y: Float) -> Unit,
    onUserInteraction: () -> Unit = {},
    dragController: MediaDragToFloatingController? = null,
    modifier: Modifier = Modifier
) {
    val visiblePlaylists = remember(playlists) {
        playlists.filter { it.collection.isPinnedFloating }
    }
    val accent = MaterialTheme.colorScheme.primary
    val addBtnSize = (settings.iconSizeDp * 0.78f).coerceIn(36f, 52f).dp
    val isDragTargetMode = dragController?.isStageDropHighlightActive == true

    Column(
        modifier = modifier.padding(end = 10.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Compact 1-tap Kopie <-> Verschieben Drag Mode Toggle Pill
        if (dragController != null) {
            val isMoveDefault = dragController.defaultMoveMode
            val pillAccent = if (isMoveDefault) Color(0xFFF59E0B) else accent
            Surface(
                onClick = {
                    onUserInteraction()
                    dragController.defaultMoveMode = !dragController.defaultMoveMode
                },
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF0E1422).copy(alpha = 0.92f),
                border = BorderStroke(1.2.dp, pillAccent.copy(alpha = 0.78f)),
                shadowElevation = 6.dp,
                modifier = Modifier.testTag("floating_drag_mode_toggle_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (isMoveDefault) Icons.Filled.DriveFileMove else Icons.Filled.ContentCopy,
                        contentDescription = if (isMoveDefault) "Drag-Modus: Verschieben" else "Drag-Modus: Kopie-Overlay",
                        tint = pillAccent,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = if (isMoveDefault) "Versch." else "Kopie",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }
        }

        visiblePlaylists.forEach { item ->
            val col = item.collection
            val isActive = col.id in activeMediumCollectionIds
            FloatingPlaylistIcon(
                collection = col,
                itemCount = item.itemCount,
                isActive = isActive,
                selectedCount = selectedCount,
                settings = settings,
                dragController = dragController,
                onTap = {
                    onUserInteraction()
                    onPlaylistTap(col)
                },
                onHoldSettings = { onHoldForSettings(col) },
                onDragCommitted = { x, y ->
                    onUserInteraction()
                    onOffsetSaved(col.id, x, y)
                },
                onInteraction = onUserInteraction
            )
        }

        // Quick "+" Floating Button Creator right on the stack (hidden during active drop targeting)
        if (!isDragTargetMode) {
            Surface(
                onClick = {
                    onUserInteraction()
                    onAddFloatingButton()
                },
                shape = CircleShape,
                color = Color(0xFF141A29).copy(alpha = 0.88f),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .size(addBtnSize)
                    .border(1.4.dp, accent.copy(alpha = 0.65f), CircleShape)
                    .testTag("floating_stack_add_btn")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Neuen Floating-Button erstellen",
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingPlaylistIcon(
    collection: MediaCollectionEntity,
    itemCount: Int,
    isActive: Boolean,
    selectedCount: Int,
    settings: AppSettings,
    dragController: MediaDragToFloatingController?,
    onTap: () -> Unit,
    onHoldSettings: () -> Unit,
    onDragCommitted: (Float, Float) -> Unit,
    onInteraction: () -> Unit
) {
    var offsetX by remember(collection.id, collection.offsetX) { mutableFloatStateOf(collection.offsetX) }
    var offsetY by remember(collection.id, collection.offsetY) { mutableFloatStateOf(collection.offsetY) }
    var isDragging by remember { mutableStateOf(false) }

    val isDropTargetMode = dragController?.isStageDropHighlightActive == true
    val isHoveredDropTarget = dragController?.hoveredCollectionId == collection.id && isDropTargetMode
    val isMoveTarget = dragController?.activeTransferMode == MediaDragTransferMode.MOVE_DIRECT ||
        collection.assignmentAction == AssignmentAction.MOVE

    var dropLandedPulse by remember { mutableStateOf(false) }
    val dropNonce = dragController?.dropSuccessNonce ?: 0L
    val lastDroppedId = dragController?.lastDroppedCollectionId
    LaunchedEffect(dropNonce, lastDroppedId) {
        if (dropNonce > 0L && lastDroppedId == collection.id) {
            dropLandedPulse = true
            delay(280L)
            dropLandedPulse = false
        }
    }

    DisposableEffect(collection.id, dragController) {
        onDispose {
            dragController?.unregisterTarget(collection.id)
        }
    }

    val color = remember(collection.colorHex) { Color(collection.colorHex) }
    val sizeDp = settings.iconSizeDp.coerceIn(42, 72).dp
    val targetScale = when {
        dropLandedPulse -> 1.34f
        isHoveredDropTarget -> 1.28f
        isDragging -> 1.12f
        isDropTargetMode -> 1.06f
        else -> 1.0f
    }
    val dragScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 420f),
        label = "drag_scale_${collection.id}"
    )

    val pulseTransition = rememberInfiniteTransition(label = "aura_pulse_${collection.id}")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aura_val"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .zIndex(if (isDragging || isHoveredDropTarget || dropLandedPulse) 25f else 0f)
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .onGloballyPositioned { coords ->
                dragController?.registerTarget(collection, coords.boundsInRoot())
            }
            .universalFloatingGestures(
                gestureKey = collection.id,
                locked = settings.floatingButtonsLocked,
                hapticEnabled = settings.hapticFeedbackEnabled,
                holdDurationMs = 650L,
                onInteraction = onInteraction,
                onDragStart = { isDragging = true },
                onDragDelta = { dx, dy ->
                    offsetX = (offsetX + dx).coerceIn(-680f, 40f)
                    offsetY = (offsetY + dy).coerceIn(-560f, 560f)
                },
                onDragEnd = {
                    isDragging = false
                    if (settings.floatingSnapToGrid) {
                        offsetX = snapFloatingOffset(offsetX)
                        offsetY = snapFloatingOffset(offsetY)
                    }
                    onDragCommitted(offsetX, offsetY)
                },
                onTap = onTap,
                onHold = onHoldSettings
            )
            .testTag("floating_playlist_${collection.id}")
    ) {
        UniversalFloatingDragBadge(
            visible = (isDragging && settings.showDragNameBadge) || isHoveredDropTarget,
            label = if (isHoveredDropTarget) {
                if (isMoveTarget) "↓ ${collection.name} (Versch.)" else "↓ ${collection.name}"
            } else {
                collection.name
            },
            accentColor = color,
            badgeTestTag = "floating_drag_badge_${collection.id}"
        )

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.scale(dragScale)
        ) {
            // Pulsing Aura Ring when active, dragging, drop-targeted, or just received a drop!
            if ((isActive && settings.auraEnabled) || isDragging || isDropTargetMode || dropLandedPulse) {
                val auraAlpha = when {
                    dropLandedPulse -> 0.95f
                    isHoveredDropTarget -> 0.90f
                    isDragging -> 0.72f
                    isDropTargetMode -> (0.48f * pulse).coerceIn(0.22f, 0.65f)
                    else -> (settings.auraIntensity * pulse).coerceIn(0.15f, 0.92f)
                }
                Box(
                    modifier = Modifier
                        .size(sizeDp + if (isHoveredDropTarget || dropLandedPulse) 24.dp else 16.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    color.copy(alpha = auraAlpha),
                                    color.copy(alpha = auraAlpha * 0.35f),
                                    Color.Transparent
                                )
                            )
                        )
                        .then(
                            if (isHoveredDropTarget || dropLandedPulse) {
                                Modifier.border(2.2.dp, color.copy(alpha = 0.95f), CircleShape)
                            } else if (isDropTargetMode) {
                                Modifier.border(1.2.dp, color.copy(alpha = 0.55f * pulse), CircleShape)
                            } else Modifier
                        )
                )
            }

            // Main Circular Floating Button (supports Vector Icons, Custom Cropped Images/Thumbnails, and Emojis!)
            CollectionBadgeAvatar(
                iconKey = collection.iconKey,
                kind = collection.kind,
                accentColor = color,
                isActive = isActive || isDragging || isHoveredDropTarget || dropLandedPulse,
                size = sizeDp,
                contentDescription = collection.name,
                modifier = Modifier.shadow(if (isDragging || isHoveredDropTarget) 14.dp else 8.dp, CircleShape)
            )

            // Counter / Batch badge
            val badgeText = if (selectedCount > 0) "+$selectedCount" else itemCount.toString()
            Surface(
                shape = CircleShape,
                color = if (selectedCount > 0) MaterialTheme.colorScheme.primary else Color(0xFF0B0E16),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .border(1.dp, color.copy(alpha = 0.7f), CircleShape)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = if (selectedCount > 0) MaterialTheme.colorScheme.onPrimary else Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
        }

        if ((settings.iconShowLabel || isDropTargetMode) && !isDragging && !isHoveredDropTarget) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color.Black.copy(alpha = 0.65f),
                modifier = Modifier.padding(top = 3.dp)
            ) {
                Text(
                    text = collection.name,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

/**
 * Compact mini-icon badges shown inside every list row (TrackList, ImageList, VideoList, TextList)
 * rendering the actual assigned Floating Button icon (vector icon, custom photo thumbnail, or emoji)
 * with its collection accent color!
 */
@Composable
fun PlaylistMarkersRow(
    collections: List<MediaCollectionEntity>,
    modifier: Modifier = Modifier
) {
    if (collections.isEmpty()) return
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        collections.take(5).forEach { col ->
            CollectionBadgeAvatar(
                iconKey = col.iconKey,
                kind = col.kind,
                accentColor = Color(col.colorHex),
                isActive = false,
                size = 20.dp,
                contentDescription = col.name
            )
        }
        if (collections.size > 5) {
            Surface(
                shape = RoundedCornerShape(99.dp),
                color = Color(0xFF1B2336),
                border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.16f))
            ) {
                Text(
                    text = "+${collections.size - 5}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
        }
    }
}

/**
 * Draggable Floating Mode Switcher ("Schwebende Medienleiste") for instant switching
 * across Audio (TrackList), Bild, Video, Text Overlay, Parallel 4x Sortier-Deck,
 * File Manager, and Settings.
 */
@Composable
fun FloatingModeSwitcher(
    activeMode: String, // "IMAGE", "VIDEO", "AUDIO", "TEXT", "MD", "DECK", "STUDIO", "FILES", "SETTINGS"
    savedOffsetX: Float,
    savedOffsetY: Float,
    locked: Boolean = false,
    snapToGrid: Boolean = false,
    showDragNameBadge: Boolean = true,
    onSelectMode: (String) -> Unit,
    onOffsetSaved: (Float, Float) -> Unit,
    onUserInteraction: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var dx by remember(savedOffsetX) { mutableFloatStateOf(savedOffsetX) }
    var dy by remember(savedOffsetY) { mutableFloatStateOf(savedOffsetY) }
    var isDragging by remember { mutableStateOf(false) }
    val latestSave by rememberUpdatedState(onOffsetSaved)
    val latestInteraction by rememberUpdatedState(onUserInteraction)
    val latestLocked by rememberUpdatedState(locked)
    val latestSnap by rememberUpdatedState(snapToGrid)
    val accent = MaterialTheme.colorScheme.primary

    Column(
        horizontalAlignment = Alignment.Start,
        modifier = modifier
            .zIndex(if (isDragging) 20f else 0f)
            .offset { IntOffset(dx.roundToInt(), dy.roundToInt()) }
    ) {
        AnimatedVisibility(
            visible = isDragging && showDragNameBadge,
            enter = fadeIn() + scaleIn(initialScale = 0.85f),
            exit = fadeOut() + scaleOut(targetScale = 0.85f)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF0E1320).copy(alpha = 0.96f),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .padding(bottom = 5.dp)
                    .border(1.2.dp, accent.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.OpenWith, null, tint = accent, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Medienleiste", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }

        Surface(
            modifier = Modifier
                .shadow(if (isDragging) 16.dp else 10.dp, RoundedCornerShape(99.dp))
                .border(
                    width = if (isDragging) 1.5.dp else 1.dp,
                    color = accent.copy(alpha = if (isDragging) 0.85f else 0.35f),
                    shape = RoundedCornerShape(99.dp)
                )
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = {
                            if (!latestLocked) {
                                isDragging = true
                                latestInteraction()
                            }
                        },
                        onDragCancel = { isDragging = false },
                        onDragEnd = {
                            if (isDragging) {
                                isDragging = false
                                if (latestSnap) {
                                    dx = snapFloatingOffset(dx)
                                    dy = snapFloatingOffset(dy)
                                }
                                latestSave(dx, dy)
                                latestInteraction()
                            }
                        },
                        onDrag = { change, dragAmount ->
                            if (!latestLocked) {
                                change.consume()
                                latestInteraction()
                                dx = (dx + dragAmount.x).coerceIn(-360f, 360f)
                                dy = (dy + dragAmount.y).coerceIn(-500f, 500f)
                            }
                        }
                    )
                }
                .testTag("floating_mode_switcher"),
            shape = RoundedCornerShape(99.dp),
            color = Color(0xFF101522).copy(alpha = 0.90f)
        ) {
            Column(
                modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val items: List<Triple<String, ImageVector, String>> = listOf(
                    Triple("IMAGE", Icons.Default.Image, "Bilder"),
                    Triple("VIDEO", Icons.Default.Videocam, "Videos"),
                    Triple("AUDIO", Icons.Default.AudioFile, "Audio-Liste"),
                    Triple("TEXT", Icons.Default.Description, "Text-Overlay"),
                    Triple("MD", Icons.Default.EditNote, "Markdown-Workspace"),
                    Triple("DECK", Icons.Default.Dashboard, "4× Sortier-Deck"),
                    Triple("STUDIO", Icons.Default.Layers, "Multi-Spur-Studio"),
                    Triple("WEB", Icons.Default.Language, "Web-Canvas & Offline-Browser"),
                    Triple("KITCHEN", Icons.Default.RestaurantMenu, "Rezepte, Nährwerte & Timer"),
                    Triple("TOOLS", Icons.Default.HomeRepairService, "Alltags-Hub (Einkauf, Budget, Rechner, Reader, Sensoren)"),
                    Triple("FILES", Icons.Default.FolderOpen, "Dateimanager"),
                    Triple("SETTINGS", Icons.Default.Settings, "Einstellungen")
                )
                items.forEach { (key, icon, desc) ->
                    val selected = activeMode == key
                    IconButton(
                        onClick = {
                            latestInteraction()
                            onSelectMode(key)
                        },
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(if (selected) accent.copy(alpha = 0.22f) else Color.Transparent)
                            .testTag("switcher_$key")
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = desc,
                            tint = if (selected) accent else Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
    }
}
