package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppSettings
import com.example.data.MediaCollectionEntity
import com.example.data.MediaFileEntity
import com.example.data.MediaType
import com.example.media.AudioPlaybackState
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Signature HoldableIconButton with visible 0.5s -> 2.0s circular progress ring.
 * Uses rememberUpdatedState so callbacks never go stale!
 */
@Composable
fun HoldableIconButton(
    onTap: () -> Unit,
    onHold: () -> Unit,
    ringColor: Color,
    containerColor: Color,
    size: Dp = 48.dp,
    holdDurationMs: Long = 2000L,
    ringDelayMs: Long = 500L,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val curTap by rememberUpdatedState(onTap)
    val curHold by rememberUpdatedState(onHold)
    var ringProgress by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(containerColor)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var moved = false
                    var holdFired = false
                    var dx = 0f
                    var dy = 0f
                    val job = scope.launch {
                        delay(ringDelayMs)
                        val steps = 30
                        val stepMs = ((holdDurationMs - ringDelayMs).coerceAtLeast(300L)) / steps
                        for (i in 1..steps) {
                            ringProgress = i / steps.toFloat()
                            delay(stepMs)
                        }
                        holdFired = true
                        ringProgress = 0f
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        curHold()
                    }
                    while (true) {
                        val ev = awaitPointerEvent()
                        if (ev.changes.none { it.pressed }) break
                        val ch = ev.changes.firstOrNull() ?: continue
                        val d = ch.position - ch.previousPosition
                        dx += d.x
                        dy += d.y
                        if (hypot(dx, dy) > 22f) {
                            moved = true
                            job.cancel()
                            ringProgress = 0f
                        }
                    }
                    job.cancel()
                    ringProgress = 0f
                    if (!moved && !holdFired) {
                        curTap()
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        content()
        if (ringProgress > 0f) {
            Canvas(modifier = Modifier.fillMaxSize().padding(2.dp)) {
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = 360f * ringProgress,
                    useCenter = false,
                    style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }
    }
}

/**
 * Translucent Song-Info Border/Strip sitting directly above the MusicPlayerBar:
 * - Invisible/minimal by default so the screen stays clean.
 * - Touching directly above the player reveals the translucent song info strip (title, time, index)
 *   WITHOUT revealing Floating Buttons.
 * - Holding directly above the player for 0.5 seconds (500ms) arms & enters Drag-and-Drop mode
 *   for the currently active song (`audioState.activeTrack`), sliding in Floating Buttons so the
 *   user can copy or move the active song straight into any Floating Button / folder.
 */
@Composable
fun AbovePlayerSongInfoStrip(
    audioState: AudioPlaybackState,
    settings: AppSettings,
    visible: Boolean,
    dragController: MediaDragToFloatingController?,
    onRevealStrip: () -> Unit,
    onDragDropAssign: (MediaFileEntity, MediaCollectionEntity, Boolean) -> Unit,
    onDoubleTapOpenThumbnail: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val accent = MaterialTheme.colorScheme.primary

    var stripCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var lastTapUpTimeMs by remember { mutableLongStateOf(0L) }
    val curTrack by rememberUpdatedState(audioState.activeTrack)
    val curDragController by rememberUpdatedState(dragController)
    val curOnReveal by rememberUpdatedState(onRevealStrip)
    val curOnDragDropAssign by rememberUpdatedState(onDragDropAssign)
    val curOnDoubleTap by rememberUpdatedState(onDoubleTapOpenThumbnail)

    val isArmedHere = dragController?.dragSourceIsPlayerStrip == true &&
        dragController.phase == MediaDragPhase.ARMED
    val isDraggingHere = dragController?.dragSourceIsPlayerStrip == true &&
        (dragController.isDragInteractionVisible || dragController.phase == MediaDragPhase.COMMITTING_MOVE)
    val isDirectMoveHidingStrip = isDraggingHere &&
        dragController?.activeTransferMode == MediaDragTransferMode.MOVE_DIRECT

    val showVisualStrip = (visible || isArmedHere || (isDraggingHere && !isDirectMoveHidingStrip)) &&
        !isDirectMoveHidingStrip

    Box(
        modifier = modifier
            .fillMaxWidth(0.90f)
            .height(48.dp)
            .onGloballyPositioned { stripCoords = it }
            .pointerInput(Unit) {
                val magneticSlopPx = with(density) { 42.dp.toPx() }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // Touching directly above the player immediately reveals the translucent song-info strip
                    curOnReveal()

                    var lastPos = down.position
                    var dx = 0f
                    var dy = 0f
                    var armed = false
                    var dragging = false

                    val armJob = scope.launch {
                        delay(500L)
                        val track = curTrack
                        val ctrl = curDragController
                        if (track != null && ctrl != null && hypot(dx, dy) <= 22f) {
                            armed = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            val rootPos = stripCoords?.localToRoot(lastPos) ?: lastPos
                            val stripCenter = stripCoords?.let {
                                it.localToRoot(Offset(it.size.width / 2f, it.size.height / 2f))
                            } ?: rootPos
                            ctrl.armDrag(
                                medium = track,
                                rootPos = rootPos,
                                stageCenter = stripCenter,
                                fromPlayerStrip = true
                            )
                        }
                    }

                    while (true) {
                        val ev = awaitPointerEvent()
                        if (ev.changes.none { it.pressed }) break
                        val ch = ev.changes.firstOrNull() ?: continue
                        val d = ch.position - ch.previousPosition
                        dx += d.x
                        dy += d.y
                        lastPos = ch.position
                        val dist = hypot(dx, dy)

                        if (!armed && dist > 22f) {
                            armJob.cancel()
                        } else if (armed && !dragging && dist > 10f) {
                            val track = curTrack
                            val ctrl = curDragController
                            if (track != null && ctrl != null) {
                                dragging = true
                                ch.consume()
                                val rootPos = stripCoords?.localToRoot(ch.position) ?: ch.position
                                val stripCenter = stripCoords?.let {
                                    it.localToRoot(Offset(it.size.width / 2f, it.size.height / 2f))
                                } ?: rootPos
                                ctrl.beginDragging(
                                    medium = track,
                                    currentRootPos = rootPos,
                                    stageCenter = stripCenter,
                                    magneticSlopPx = magneticSlopPx,
                                    fromPlayerStrip = true
                                )
                            }
                        } else if (dragging) {
                            ch.consume()
                            val rootPos = stripCoords?.localToRoot(ch.position) ?: ch.position
                            curDragController?.updateDrag(rootPos, magneticSlopPx)
                        }
                    }

                    armJob.cancel()
                    val finalDist = hypot(dx, dy)
                    if (dragging) {
                        lastTapUpTimeMs = 0L
                        curDragController?.finishDrag(scope, curOnDragDropAssign)
                    } else if (armed) {
                        lastTapUpTimeMs = 0L
                        curDragController?.cancelArmed()
                    } else if (finalDist <= 22f) {
                        val now = System.currentTimeMillis()
                        if (now - lastTapUpTimeMs in 40L..340L) {
                            lastTapUpTimeMs = 0L
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            curOnDoubleTap()
                        } else {
                            lastTapUpTimeMs = now
                        }
                    } else {
                        lastTapUpTimeMs = 0L
                    }
                }
            }
            .testTag("above_player_song_info_strip"),
        contentAlignment = Alignment.BottomCenter
    ) {
        // Subtle tactile cue when hidden so the user knows the translucent rim above the player is reachable
        if (!showVisualStrip && !isDirectMoveHidingStrip && audioState.activeTrack != null) {
            Box(
                modifier = Modifier
                    .padding(bottom = 4.dp)
                    .width(34.dp)
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(accent.copy(alpha = 0.24f))
            )
        }

        AnimatedVisibility(
            visible = showVisualStrip,
            enter = fadeIn(tween(150)) + slideInVertically(tween(160)) { it / 2 },
            exit = fadeOut(tween(170)) + slideOutVertically(tween(170)) { it / 2 }
        ) {
            val track = audioState.activeTrack
            val isMove = dragController?.activeTransferMode == MediaDragTransferMode.MOVE_DIRECT
            val rimColor = when {
                isArmedHere && isMove -> Color(0xFFF59E0B)
                isArmedHere -> accent
                else -> accent.copy(alpha = 0.42f)
            }
            val stripBgAlpha = when {
                isArmedHere -> 0.74f
                else -> settings.titleStripAlpha.coerceIn(0.32f, 0.62f)
            }
            val dur = audioState.durationMs.coerceAtLeast(0L)
            val pos = audioState.positionMs.coerceIn(0L, dur.coerceAtLeast(1L))
            val idxTxt = if (audioState.queueSize > 0 && audioState.currentIndex >= 0) {
                "${audioState.currentIndex + 1}/${audioState.queueSize}"
            } else null

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF0A0F1D).copy(alpha = stripBgAlpha),
                border = BorderStroke(if (isArmedHere) 1.5.dp else 1.dp, rimColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 2.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(rimColor.copy(alpha = 0.20f))
                            .border(1.dp, rimColor.copy(alpha = 0.75f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                isArmedHere -> Icons.Filled.TouchApp
                                audioState.isPlaying -> Icons.Filled.GraphicEq
                                else -> Icons.Filled.MusicNote
                            },
                            contentDescription = "Aktueller Song",
                            tint = if (isArmedHere) rimColor else accent,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Text(
                            text = track?.name?.substringBeforeLast('.') ?: "Kein Song aktiv",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val metaLine = buildString {
                            if (track != null) {
                                append(formatDurationMs(pos))
                                if (dur > 0L) {
                                    append(" / ")
                                    append(formatDurationMs(dur))
                                }
                                if (idxTxt != null) {
                                    append(" · ")
                                    append(idxTxt)
                                }
                            } else {
                                append("Audio-Wiedergabe bereit")
                            }
                        }
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontFamily = JetBrainsMonoFamily,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (track != null) {
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = rimColor.copy(alpha = if (isArmedHere) 0.28f else 0.14f),
                            border = BorderStroke(0.8.dp, rimColor.copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = when {
                                    isArmedHere -> "Ziehen →"
                                    else -> "2× Cover · 0,5s"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                fontWeight = FontWeight.Bold,
                                color = if (isArmedHere) Color.White else accent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Permanent Bottom Audio Bar ("MusicPlayerBar"):
 * - Stays reachable across Bild / Video / Text so background music never dies.
 * - Horizontal swipe ←/→ (or fast flick): Next / Previous track (with mediaLoop).
 * - Vertical swipe ↑: Opens Audio Level 1 (TrackList) or Level 2 (FileManager).
 * - Vertical swipe ↓ (from NowPlaying): Opens Music Trim Editor.
 * - 2s hold (with 0.5s→2s progress ring on Play/Pause): Opens Settings directly at PLAYER_BARS anchor.
 */
@Composable
fun MusicPlayerBar(
    audioState: AudioPlaybackState,
    settings: AppSettings,
    onTogglePlay: () -> Unit,
    onPrevTrack: () -> Unit,
    onNextTrack: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeatOne: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onSwipeUp: () -> Unit,
    onSwipeDown: () -> Unit,
    onHoldSettings: () -> Unit,
    onUserInteraction: () -> Unit,
    onOpenSettingsClick: (() -> Unit)? = null,
    showEmbeddedTitleStrip: Boolean = false,
    applyNavigationBarsPadding: Boolean = true,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var showVolumePopover by remember { mutableStateOf(false) }

    val curPrev by rememberUpdatedState(onPrevTrack)
    val curNext by rememberUpdatedState(onNextTrack)
    val curUp by rememberUpdatedState(onSwipeUp)
    val curDown by rememberUpdatedState(onSwipeDown)
    val curHold by rememberUpdatedState(onHoldSettings)
    val curInteract by rememberUpdatedState(onUserInteraction)
    val threshold by rememberUpdatedState(settings.swipeThresholdPx.toFloat() * 0.72f)

    val accent = MaterialTheme.colorScheme.primary
    val radius = settings.cornerRadiusDp.dp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (applyNavigationBarsPadding) Modifier.navigationBarsPadding() else Modifier)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    curInteract()
                    val vt = VelocityTracker()
                    vt.addPosition(down.uptimeMillis, down.position)
                    var dx = 0f
                    var dy = 0f
                    var moved = false
                    var holdFired = false
                    val job = scope.launch {
                        delay(2000L)
                        if (!moved) {
                            holdFired = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            curHold()
                        }
                    }
                    while (true) {
                        val ev = awaitPointerEvent()
                        if (ev.changes.none { it.pressed }) break
                        val ch = ev.changes.firstOrNull() ?: continue
                        vt.addPosition(ch.uptimeMillis, ch.position)
                        val d = ch.position - ch.previousPosition
                        dx += d.x
                        dy += d.y
                        if (hypot(dx, dy) > 22f) {
                            moved = true
                            job.cancel()
                        }
                    }
                    job.cancel()
                    if (!holdFired) {
                        val vel = vt.calculateVelocity()
                        val ax = abs(dx)
                        val ay = abs(dy)
                        val vx = abs(vel.x)
                        val vy = abs(vel.y)
                        val fastV = (vy > 820f && ay > 28f)
                        val fastH = (vx > 820f && ax > 28f)
                        when {
                            (ay > threshold || fastV) && ay > ax * 1.15f -> if (dy < 0f) curUp() else curDown()
                            (ax > threshold || fastH) && ax > ay * 1.15f -> if (dx < 0f) curNext() else curPrev()
                        }
                    }
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Optional Volume Popover
        AnimatedVisibility(visible = showVolumePopover) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF131826).copy(alpha = 0.96f),
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .padding(bottom = 6.dp)
                    .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (audioState.volume <= 0.01f) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Lautstärke",
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Slider(
                        value = audioState.volume,
                        onValueChange = {
                            curInteract()
                            onVolumeChange(it)
                        },
                        valueRange = 0f..1f,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${(audioState.volume * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFamily,
                        color = Color.White
                    )
                }
            }
        }

        // Optional Embedded Title Strip above bar (replaced by on-demand AbovePlayerSongInfoStrip)
        if (showEmbeddedTitleStrip && settings.showTitleStrip) {
            Surface(
                shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
                color = Color(0xFF0C101B).copy(alpha = settings.titleStripAlpha),
                modifier = Modifier.fillMaxWidth(0.92f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = audioState.activeTrack?.name?.substringBeforeLast('.') ?: "Kein Audio aktiv",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    val idxTxt = if (audioState.queueSize > 0 && audioState.currentIndex >= 0) {
                        "${audioState.currentIndex + 1}/${audioState.queueSize}"
                    } else "—"
                    Text(
                        text = "$idxTxt · ↑ Liste",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontFamily = JetBrainsMonoFamily
                    )
                }
            }
        }

        // Main Bar Card
        Surface(
            shape = RoundedCornerShape(radius),
            color = Color(0xFF0E1424).copy(alpha = settings.barAlpha),
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, accent.copy(alpha = 0.34f), RoundedCornerShape(radius))
                .testTag("music_player_bar")
        ) {
            Column(
                modifier = Modifier
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                accent.copy(alpha = 0.08f),
                                Color.Transparent
                            )
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (settings.showDragHandle) {
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(3.5.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(Color.White.copy(alpha = 0.30f))
                    )
                    Spacer(Modifier.height(4.dp))
                }

                // Controls row: Shuffle | Prev | Play/Pause (centered) | Next | Repeat | Volume
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { curInteract(); onToggleShuffle() },
                        modifier = Modifier.size(40.dp).testTag("audio_shuffle_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = "Zufallswiedergabe",
                            tint = if (audioState.shuffle) accent else Color.White.copy(alpha = 0.55f),
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    IconButton(
                        onClick = { curInteract(); onPrevTrack() },
                        modifier = Modifier.size(44.dp).testTag("audio_prev_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "Vorheriger Track",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    HoldableIconButton(
                        onTap = { curInteract(); onTogglePlay() },
                        onHold = { curHold() },
                        ringColor = Color.White,
                        containerColor = accent,
                        size = 48.dp,
                        modifier = Modifier.testTag("audio_play_pause_btn")
                    ) {
                        Icon(
                            imageVector = if (audioState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (audioState.isPlaying) "Pause" else "Abspielen",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    IconButton(
                        onClick = { curInteract(); onNextTrack() },
                        modifier = Modifier.size(44.dp).testTag("audio_next_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Nächster Track",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    IconButton(
                        onClick = { curInteract(); onToggleRepeatOne() },
                        modifier = Modifier.size(40.dp).testTag("audio_repeat_btn")
                    ) {
                        Icon(
                            imageVector = if (audioState.repeatOne) Icons.Default.RepeatOne else Icons.Default.Repeat,
                            contentDescription = "Wiederholen",
                            tint = if (audioState.repeatOne) accent else Color.White.copy(alpha = 0.55f),
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    if (onOpenSettingsClick != null) {
                        IconButton(
                            onClick = { curInteract(); onOpenSettingsClick() },
                            modifier = Modifier.size(40.dp).testTag("audio_bar_settings_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Einstellungen",
                                tint = accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    } else {
                        IconButton(
                            onClick = { curInteract(); showVolumePopover = !showVolumePopover },
                            modifier = Modifier.size(40.dp).testTag("audio_volume_btn")
                        ) {
                            Icon(
                                imageVector = if (audioState.volume <= 0.01f) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "Lautstärke",
                                tint = if (showVolumePopover) accent else Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                // Millisecond-accurate Audio Seekbar
                val dur = audioState.durationMs.coerceAtLeast(1L)
                val pos = audioState.positionMs.coerceIn(0L, dur)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatDurationMs(pos),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFamily,
                        color = Color.White.copy(alpha = 0.75f)
                    )
                    Slider(
                        value = pos.toFloat(),
                        onValueChange = {
                            curInteract()
                            onSeek(it.toLong())
                        },
                        valueRange = 0f..dur.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = accent,
                            activeTrackColor = accent,
                            inactiveTrackColor = Color.White.copy(alpha = 0.18f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(26.dp)
                            .padding(horizontal = 6.dp)
                            .testTag("audio_seekbar")
                    )
                    Text(
                        text = formatDurationMs(dur),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFamily,
                        color = Color.White.copy(alpha = 0.75f)
                    )
                }
            }
        }
    }
}

/**
 * Top Context Bar ("MediaTopBar") for Bild / Video / Text:
 * - Bild: Prev · Diashow Start/Stop · Next · Liste
 * - Video: Prev · Play/Pause · Next · Mute · Loop + ms-accurate Video Seekbar
 * - Text: Prev · Liste · Bearbeiten · Schließen · Next
 * - Swipe DOWN -> Level 0 -> 1 (List) -> 2 (Editor); Swipe UP -> back down a level
 * - 2s hold -> Settings at PLAYER_BARS anchor
 */
@Composable
fun MediaTopBar(
    mediaType: MediaType,
    title: String,
    counterLabel: String,
    settings: AppSettings,
    // Image state
    slideshowRunning: Boolean,
    onToggleSlideshow: () -> Unit,
    // Video state
    videoPlaying: Boolean,
    videoMuted: Boolean,
    videoLooping: Boolean,
    videoPosMs: Long,
    videoDurMs: Long,
    onToggleVideoPlay: () -> Unit,
    onToggleVideoMute: () -> Unit,
    onToggleVideoLoop: () -> Unit,
    onSeekVideo: (Long) -> Unit,
    // Common & Text actions
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onOpenList: () -> Unit,
    onOpenEditor: () -> Unit,
    onCloseTextOverlay: () -> Unit,
    onSwipeDown: () -> Unit,
    onSwipeUp: () -> Unit,
    onHoldSettings: () -> Unit,
    onUserInteraction: () -> Unit,
    onTapTitleRename: (() -> Unit)? = null,
    onOpenContextMenu: (() -> Unit)? = null,
    isListLevel: Boolean = false,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    val curDown by rememberUpdatedState(onSwipeDown)
    val curUp by rememberUpdatedState(onSwipeUp)
    val curHold by rememberUpdatedState(onHoldSettings)
    val curInteract by rememberUpdatedState(onUserInteraction)
    val threshold by rememberUpdatedState(settings.swipeThresholdPx.toFloat() * 0.72f)

    val accent = MaterialTheme.colorScheme.primary
    val radius = settings.cornerRadiusDp.dp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .pointerInput(mediaType) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    curInteract()
                    val vt = VelocityTracker()
                    vt.addPosition(down.uptimeMillis, down.position)
                    var dx = 0f
                    var dy = 0f
                    var moved = false
                    var holdFired = false
                    val job = scope.launch {
                        delay(2000L)
                        if (!moved) {
                            holdFired = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            curHold()
                        }
                    }
                    while (true) {
                        val ev = awaitPointerEvent()
                        if (ev.changes.none { it.pressed }) break
                        val ch = ev.changes.firstOrNull() ?: continue
                        vt.addPosition(ch.uptimeMillis, ch.position)
                        val d = ch.position - ch.previousPosition
                        dx += d.x
                        dy += d.y
                        if (hypot(dx, dy) > 22f) {
                            moved = true
                            job.cancel()
                        }
                    }
                    job.cancel()
                    val vy = abs(vt.calculateVelocity().y)
                    val fastV = vy > 820f && abs(dy) > 28f
                    if (!holdFired && (abs(dy) > threshold || fastV) && abs(dy) > abs(dx) * 1.1f) {
                        if (dy > 0f) curDown() else curUp()
                    }
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(radius),
            color = Color(0xFF0E1424).copy(alpha = settings.barAlpha),
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, accent.copy(alpha = 0.34f), RoundedCornerShape(radius))
                .testTag("media_top_bar")
        ) {
            Column(
                modifier = Modifier
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                accent.copy(alpha = 0.08f),
                                Color.Transparent
                            )
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { curInteract(); onPrev() },
                        modifier = Modifier.size(42.dp).testTag("top_bar_prev")
                    ) {
                        Icon(Icons.Default.SkipPrevious, "Zurück", tint = Color.White)
                    }

                    when (mediaType) {
                        MediaType.IMAGE -> {
                            Surface(
                                onClick = { curInteract(); onToggleSlideshow() },
                                shape = RoundedCornerShape(99.dp),
                                color = if (slideshowRunning) accent else Color.White.copy(alpha = 0.12f),
                                modifier = Modifier.testTag("top_bar_slideshow")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (slideshowRunning) Icons.Default.Pause else Icons.Default.Slideshow,
                                        contentDescription = "Diashow",
                                        tint = if (slideshowRunning) MaterialTheme.colorScheme.onPrimary else Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (slideshowRunning) "Diashow läuft" else "Diashow",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (slideshowRunning) MaterialTheme.colorScheme.onPrimary else Color.White,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            IconButton(
                                onClick = { curInteract(); onOpenEditor() },
                                modifier = Modifier.size(40.dp).testTag("top_bar_image_edit")
                            ) {
                                Icon(Icons.Default.Edit, "Bild bearbeiten", tint = accent, modifier = Modifier.size(20.dp))
                            }
                        }

                        MediaType.VIDEO -> {
                            IconButton(
                                onClick = { curInteract(); onToggleVideoMute() },
                                modifier = Modifier.size(40.dp).testTag("top_bar_video_mute")
                            ) {
                                Icon(
                                    imageVector = if (videoMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "Stumm",
                                    tint = if (videoMuted) accent else Color.White.copy(alpha = 0.75f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            HoldableIconButton(
                                onTap = { curInteract(); onToggleVideoPlay() },
                                onHold = { curHold() },
                                ringColor = Color.White,
                                containerColor = accent,
                                size = 44.dp,
                                modifier = Modifier.testTag("top_bar_video_play")
                            ) {
                                Icon(
                                    imageVector = if (videoPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (videoPlaying) "Pause" else "Abspielen",
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                            IconButton(
                                onClick = { curInteract(); onToggleVideoLoop() },
                                modifier = Modifier.size(40.dp).testTag("top_bar_video_loop")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Repeat,
                                    contentDescription = "Loop",
                                    tint = if (videoLooping) accent else Color.White.copy(alpha = 0.55f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        MediaType.TEXT -> {
                            IconButton(
                                onClick = { curInteract(); onOpenEditor() },
                                modifier = Modifier.size(40.dp).testTag("top_bar_text_edit")
                            ) {
                                Icon(Icons.Default.Edit, "Text bearbeiten", tint = accent, modifier = Modifier.size(20.dp))
                            }
                            IconButton(
                                onClick = { curInteract(); onCloseTextOverlay() },
                                modifier = Modifier.size(40.dp).testTag("top_bar_text_close")
                            ) {
                                Icon(Icons.Default.Close, "Text schließen", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }

                        MediaType.AUDIO -> {
                            IconButton(
                                onClick = { curInteract(); onOpenEditor() },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(Icons.Default.Edit, "Audio schneiden", tint = accent, modifier = Modifier.size(20.dp))
                            }
                        }
                    }

                    IconButton(
                        onClick = { curInteract(); onOpenList() },
                        modifier = Modifier.size(40.dp).testTag("top_bar_open_list")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                            contentDescription = "Liste öffnen",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    IconButton(
                        onClick = { curInteract(); onNext() },
                        modifier = Modifier.size(42.dp).testTag("top_bar_next")
                    ) {
                        Icon(Icons.Default.SkipNext, "Weiter", tint = Color.White)
                    }
                }

                // Video ms-accurate Seekbar inside MediaTopBar
                if (mediaType == MediaType.VIDEO) {
                    val dur = videoDurMs.coerceAtLeast(1L)
                    val pos = videoPosMs.coerceIn(0L, dur)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = formatDurationMs(pos),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = Color.White.copy(alpha = 0.75f)
                        )
                        Slider(
                            value = pos.toFloat(),
                            onValueChange = {
                                curInteract()
                                onSeekVideo(it.toLong())
                            },
                            valueRange = 0f..dur.toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = accent,
                                activeTrackColor = accent,
                                inactiveTrackColor = Color.White.copy(alpha = 0.18f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(26.dp)
                                .padding(horizontal = 6.dp)
                                .testTag("video_seekbar")
                        )
                        Text(
                            text = formatDurationMs(dur),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = Color.White.copy(alpha = 0.75f)
                        )
                    }
                }

                if (settings.showDragHandle) {
                    Spacer(Modifier.height(2.dp))
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(Color.White.copy(alpha = 0.28f))
                    )
                }
            }
        }

        // Semi-transparent Title Strip below Top Bar (1-Tap Schnell-Umbenennen + Rechtsklick-Menü ⋮)
        if (settings.showTitleStrip) {
            Surface(
                shape = RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp),
                color = Color(0xFF0C101B).copy(alpha = settings.titleStripAlpha),
                modifier = Modifier.fillMaxWidth(0.92f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = onTapTitleRename != null) {
                                curInteract()
                                onTapTitleRename?.invoke()
                            }
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                            .testTag("title_strip_quick_rename_btn"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = title.ifBlank { mediaType.label },
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (onTapTitleRename != null) {
                            Spacer(Modifier.width(5.dp))
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Schnell umbenennen",
                                tint = accent.copy(alpha = 0.85f),
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isListLevel) "$counterLabel · ↑ Zurück · ↓ Editor" else "$counterLabel · ↓ Liste",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontFamily = JetBrainsMonoFamily
                    )
                    if (onOpenContextMenu != null) {
                        IconButton(
                            onClick = {
                                curInteract()
                                onOpenContextMenu()
                            },
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("top_bar_context_menu_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Kontextmenü öffnen",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
