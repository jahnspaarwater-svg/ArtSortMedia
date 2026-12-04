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
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.OpenWith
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
    onHoldForSettings: () -> Unit,
    onOffsetSaved: (playlistId: Long, x: Float, y: Float) -> Unit,
    onUserInteraction: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val visiblePlaylists = remember(playlists) {
        playlists.filter { it.collection.isPinnedFloating }
    }
    val accent = MaterialTheme.colorScheme.primary
    val addBtnSize = (settings.iconSizeDp * 0.78f).coerceIn(36f, 52f).dp

    Column(
        modifier = modifier.padding(end = 10.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        visiblePlaylists.forEach { item ->
            val col = item.collection
            val isActive = col.id in activeMediumCollectionIds
            FloatingPlaylistIcon(
                collection = col,
                itemCount = item.itemCount,
                isActive = isActive,
                selectedCount = selectedCount,
                settings = settings,
                onTap = {
                    onUserInteraction()
                    onPlaylistTap(col)
                },
                onHoldSettings = onHoldForSettings,
                onDragCommitted = { x, y ->
                    onUserInteraction()
                    onOffsetSaved(col.id, x, y)
                },
                onInteraction = onUserInteraction
            )
        }

        // Quick "+" Floating Button Creator right on the stack!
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

private fun snapOffset(value: Float, step: Float = 24f): Float =
    (value / step).roundToInt() * step

@Composable
private fun FloatingPlaylistIcon(
    collection: MediaCollectionEntity,
    itemCount: Int,
    isActive: Boolean,
    selectedCount: Int,
    settings: AppSettings,
    onTap: () -> Unit,
    onHoldSettings: () -> Unit,
    onDragCommitted: (Float, Float) -> Unit,
    onInteraction: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    // Prevent stale closures (Bug M9 fix!)
    val latestOnTap by rememberUpdatedState(onTap)
    val latestOnHold by rememberUpdatedState(onHoldSettings)
    val latestOnDragEnd by rememberUpdatedState(onDragCommitted)
    val latestOnInteraction by rememberUpdatedState(onInteraction)
    val latestLocked by rememberUpdatedState(settings.floatingButtonsLocked)
    val latestSnap by rememberUpdatedState(settings.floatingSnapToGrid)
    val latestHaptic by rememberUpdatedState(settings.hapticFeedbackEnabled)

    var offsetX by remember(collection.id, collection.offsetX) { mutableFloatStateOf(collection.offsetX) }
    var offsetY by remember(collection.id, collection.offsetY) { mutableFloatStateOf(collection.offsetY) }
    var isDragging by remember { mutableStateOf(false) }

    val color = remember(collection.colorHex) { Color(collection.colorHex) }
    val sizeDp = settings.iconSizeDp.coerceIn(42, 72).dp
    val dragScale by animateFloatAsState(
        targetValue = if (isDragging) 1.12f else 1.0f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 420f),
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
            .zIndex(if (isDragging) 20f else 0f)
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .pointerInput(collection.id) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    latestOnInteraction()
                    var moved = false
                    var holdFired = false
                    var totalDist = 0f

                    val holdJob = scope.launch {
                        delay(1800L)
                        if (!moved) {
                            holdFired = true
                            if (latestHaptic) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            latestOnHold()
                        }
                    }

                    while (true) {
                        val ev = awaitPointerEvent()
                        if (ev.changes.none { it.pressed }) break
                        val ch = ev.changes.firstOrNull() ?: continue
                        val d = ch.position - ch.previousPosition
                        totalDist += hypot(d.x, d.y)
                        if (!latestLocked && totalDist > 16f) {
                            if (!moved) {
                                moved = true
                                isDragging = true
                                holdJob.cancel()
                                if (latestHaptic) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            latestOnInteraction()
                            offsetX = (offsetX + d.x).coerceIn(-680f, 40f)
                            offsetY = (offsetY + d.y).coerceIn(-560f, 560f)
                            ch.consume()
                        }
                    }

                    holdJob.cancel()
                    isDragging = false
                    if (moved) {
                        if (latestSnap) {
                            offsetX = snapOffset(offsetX)
                            offsetY = snapOffset(offsetY)
                        }
                        latestOnDragEnd(offsetX, offsetY)
                    } else if (!holdFired) {
                        if (latestHaptic) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        latestOnTap()
                    }
                }
            }
            .testTag("floating_playlist_${collection.id}")
    ) {
        // Live Drag Name Badge (always shown while dragging when enabled, even if permanent labels are OFF!)
        AnimatedVisibility(
            visible = isDragging && settings.showDragNameBadge,
            enter = fadeIn() + scaleIn(initialScale = 0.85f),
            exit = fadeOut() + scaleOut(targetScale = 0.85f)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF0E1320).copy(alpha = 0.96f),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .padding(bottom = 5.dp)
                    .border(1.2.dp, color.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                    .testTag("floating_drag_badge_${collection.id}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.OpenWith,
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = collection.name,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.scale(dragScale)
        ) {
            // Pulsing Aura Ring when active medium belongs to this playlist (or while dragging!)
            if ((isActive && settings.auraEnabled) || isDragging) {
                val auraAlpha = if (isDragging) 0.72f else (settings.auraIntensity * pulse).coerceIn(0.15f, 0.92f)
                Box(
                    modifier = Modifier
                        .size(sizeDp + 16.dp)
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
                )
            }

            // Main Circular Floating Button (supports Vector Icons, Custom Cropped Images/Thumbnails, and Emojis!)
            CollectionBadgeAvatar(
                iconKey = collection.iconKey,
                kind = collection.kind,
                accentColor = color,
                isActive = isActive || isDragging,
                size = sizeDp,
                contentDescription = collection.name,
                modifier = Modifier.shadow(if (isDragging) 14.dp else 8.dp, CircleShape)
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

        if (settings.iconShowLabel && !isDragging) {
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
 * Compact colored playlist dots / heart markers shown inside every list row
 * (TrackList, ImageList, VideoList, TextList) so playlist assignments are always visible!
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
            val tint = Color(col.colorHex)
            if (col.isFavorites) {
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = col.name,
                    tint = tint,
                    modifier = Modifier.size(13.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(tint)
                )
            }
        }
        if (collections.size > 5) {
            Text(
                text = "+${collections.size - 5}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
                                    dx = snapOffset(dx)
                                    dy = snapOffset(dy)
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
