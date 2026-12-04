package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
    onHoldForSettings: () -> Unit,
    onOffsetSaved: (playlistId: Long, x: Float, y: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val visiblePlaylists = remember(playlists) {
        playlists.filter { it.collection.isPinnedFloating }
    }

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
                onTap = { onPlaylistTap(col) },
                onHoldSettings = onHoldForSettings,
                onDragCommitted = { x, y -> onOffsetSaved(col.id, x, y) }
            )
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
    onTap: () -> Unit,
    onHoldSettings: () -> Unit,
    onDragCommitted: (Float, Float) -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    // Prevent stale closures (Bug M9 fix!)
    val latestOnTap by rememberUpdatedState(onTap)
    val latestOnHold by rememberUpdatedState(onHoldSettings)
    val latestOnDragEnd by rememberUpdatedState(onDragCommitted)

    var offsetX by remember(collection.id, collection.offsetX) { mutableFloatStateOf(collection.offsetX) }
    var offsetY by remember(collection.id, collection.offsetY) { mutableFloatStateOf(collection.offsetY) }

    val color = remember(collection.colorHex) { Color(collection.colorHex) }
    val sizeDp = settings.iconSizeDp.coerceIn(42, 72).dp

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
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .pointerInput(collection.id) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var moved = false
                    var holdFired = false
                    var totalDist = 0f

                    val holdJob = scope.launch {
                        delay(1800L)
                        if (!moved) {
                            holdFired = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            latestOnHold()
                        }
                    }

                    while (true) {
                        val ev = awaitPointerEvent()
                        if (ev.changes.none { it.pressed }) break
                        val ch = ev.changes.firstOrNull() ?: continue
                        val d = ch.position - ch.previousPosition
                        totalDist += hypot(d.x, d.y)
                        if (totalDist > 16f) {
                            moved = true
                            holdJob.cancel()
                            offsetX = (offsetX + d.x).coerceIn(-680f, 40f)
                            offsetY = (offsetY + d.y).coerceIn(-560f, 560f)
                            ch.consume()
                        }
                    }

                    holdJob.cancel()
                    if (moved) {
                        latestOnDragEnd(offsetX, offsetY)
                    } else if (!holdFired) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        latestOnTap()
                    }
                }
            }
            .testTag("floating_playlist_${collection.id}")
    ) {
        Box(contentAlignment = Alignment.Center) {
            // Pulsing Aura Ring when active medium belongs to this playlist
            if (isActive && settings.auraEnabled) {
                val auraAlpha = (settings.auraIntensity * pulse).coerceIn(0.15f, 0.92f)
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

            // Main Circular Floating Button
            Box(
                modifier = Modifier
                    .size(sizeDp)
                    .shadow(8.dp, CircleShape)
                    .clip(CircleShape)
                    .background(
                        if (isActive) color.copy(alpha = 0.92f)
                        else Color(0xFF141A29).copy(alpha = 0.88f)
                    )
                    .border(
                        width = if (isActive) 2.2.dp else 1.4.dp,
                        color = if (isActive) Color.White.copy(alpha = 0.85f) else color.copy(alpha = 0.80f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = collectionIcon(collection.iconKey, collection.kind),
                    contentDescription = collection.name,
                    tint = if (isActive) Color.White else color,
                    modifier = Modifier.size((settings.iconSizeDp * 0.46f).dp)
                )
            }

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

        if (settings.iconShowLabel) {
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
    activeMode: String, // "IMAGE", "VIDEO", "AUDIO", "TEXT", "DECK", "FILES", "SETTINGS"
    savedOffsetX: Float,
    savedOffsetY: Float,
    onSelectMode: (String) -> Unit,
    onOffsetSaved: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var dx by remember(savedOffsetX) { mutableFloatStateOf(savedOffsetX) }
    var dy by remember(savedOffsetY) { mutableFloatStateOf(savedOffsetY) }
    val latestSave by rememberUpdatedState(onOffsetSaved)
    val accent = MaterialTheme.colorScheme.primary

    Surface(
        modifier = modifier
            .offset { IntOffset(dx.roundToInt(), dy.roundToInt()) }
            .shadow(10.dp, RoundedCornerShape(99.dp))
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(99.dp))
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = { latestSave(dx, dy) },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dx = (dx + dragAmount.x).coerceIn(-360f, 360f)
                        dy = (dy + dragAmount.y).coerceIn(-500f, 500f)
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
                Triple("DECK", Icons.Default.Dashboard, "4× Sortier-Deck"),
                Triple("FILES", Icons.Default.FolderOpen, "Dateimanager"),
                Triple("SETTINGS", Icons.Default.Settings, "Einstellungen")
            )
            items.forEach { (key, icon, desc) ->
                val selected = activeMode == key
                IconButton(
                    onClick = { onSelectMode(key) },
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
