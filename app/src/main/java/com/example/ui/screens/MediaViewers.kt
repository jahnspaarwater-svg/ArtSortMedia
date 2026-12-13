package com.example.ui.screens

import android.net.Uri
import android.widget.VideoView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.data.AppSettings
import com.example.data.MediaCollectionEntity
import com.example.data.MediaFileEntity
import com.example.media.AudioPlaybackState
import com.example.ui.components.MediaDragToFloatingController
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Bild Level 0 — Fullscreen image stage with Pinch-Zoom ONLY (no double-tap zoom per R2),
 * horizontal flip (with loop), vertical swipe up -> Video, tap -> toggle bars,
 * and 2s center hold with progress ring -> Image Editor.
 */
@Composable
fun ImageStageViewer(
    image: MediaFileEntity?,
    indexText: String,
    settings: AppSettings,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onSwipeUpToVideo: () -> Unit,
    onTapToggleBars: () -> Unit,
    onHoldForEditor: () -> Unit,
    onZoomChanged: (Boolean) -> Unit,
    dragController: MediaDragToFloatingController? = null,
    onDragDropAssign: (MediaFileEntity, MediaCollectionEntity, Boolean) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val magneticSlopPx = with(density) { 30.dp.toPx() }

    val currentOnNext by rememberUpdatedState(onNext)
    val currentOnPrev by rememberUpdatedState(onPrev)
    val currentOnUp by rememberUpdatedState(onSwipeUpToVideo)
    val currentOnTap by rememberUpdatedState(onTapToggleBars)
    val currentOnHold by rememberUpdatedState(onHoldForEditor)
    val currentOnZoom by rememberUpdatedState(onZoomChanged)
    val currentDragController by rememberUpdatedState(dragController)
    val currentOnDragDropAssign by rememberUpdatedState(onDragDropAssign)
    val currentImage by rememberUpdatedState(image)
    val threshold by rememberUpdatedState(settings.swipeThresholdPx.toFloat())
    val maxZoom by rememberUpdatedState(settings.imageMaxZoom)

    var scale by remember(image?.id) { mutableFloatStateOf(1f) }
    var panOffset by remember(image?.id) { mutableStateOf(Offset.Zero) }
    var holdProgress by remember { mutableFloatStateOf(0f) }
    var stageCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    LaunchedEffect(image?.id) {
        scale = 1f
        panOffset = Offset.Zero
        currentOnZoom(false)
    }

    val directMoveActive = dragController?.isDirectMoveControllingStage(image?.id) == true
    val hiddenForMoveCommit = dragController?.isStageHiddenForMove(image?.id) == true
    val stageBg = when {
        directMoveActive || hiddenForMoveCommit -> Color(0xFF04060A)
        settings.imageBgIndex == 2 -> Color.White
        settings.imageBgIndex == 1 -> MaterialTheme.colorScheme.background
        else -> Color.Black
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(stageBg)
            .onGloballyPositioned { stageCoords = it }
            .pointerInput(image?.id) {
                val flingVel = 820f
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    val downPos = down.position
                    var totalDx = 0f
                    var totalDy = 0f
                    var maxPointers = 1
                    var holdTriggered = false
                    var movedBeyondSlop = false
                    var dragArmed = false
                    var dragStarted = false

                    val holdJob: Job = scope.launch {
                        val startMs = System.currentTimeMillis()
                        val editorHoldMs = 2000L
                        val dragArmMs = 500L
                        while (true) {
                            delay(24L)
                            if (movedBeyondSlop || dragStarted || maxPointers > 1 || scale > 1.05f) {
                                holdProgress = 0f
                                return@launch
                            }
                            val elapsed = System.currentTimeMillis() - startMs
                            if (elapsed >= dragArmMs && !dragArmed) {
                                val media = currentImage
                                val dc = currentDragController
                                if (media != null && dc != null) {
                                    dragArmed = true
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val coords = stageCoords
                                    val rootPos = coords?.localToRoot(downPos) ?: downPos
                                    val center = coords?.boundsInRoot()?.center
                                        ?: Offset(size.width / 2f, size.height / 2f)
                                    dc.armDrag(media, rootPos, center)
                                }
                            }
                            if (elapsed >= 600L) {
                                holdProgress = ((elapsed - dragArmMs).toFloat() / (editorHoldMs - dragArmMs).toFloat()).coerceIn(0f, 1f)
                            }
                            if (elapsed >= editorHoldMs) break
                        }
                        dragArmed = false
                        currentDragController?.cancelArmed()
                        holdTriggered = true
                        holdProgress = 0f
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentOnHold()
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount > maxPointers) maxPointers = pressedCount

                        if (pressedCount == 0) break

                        if (dragStarted) {
                            val change = event.changes.firstOrNull() ?: continue
                            val coords = stageCoords
                            val rootPos = coords?.localToRoot(change.position) ?: change.position
                            currentDragController?.updateDrag(rootPos, magneticSlopPx)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                            continue
                        }

                        if (pressedCount >= 2 || scale > 1.02f) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            if (zoomChange != 1f || pressedCount >= 2) {
                                movedBeyondSlop = true
                                dragArmed = false
                                currentDragController?.cancelArmed()
                                holdJob.cancel()
                                holdProgress = 0f
                                val nextScale = (scale * zoomChange).coerceIn(1f, maxZoom)
                                scale = nextScale
                                if (nextScale <= 1.02f) {
                                    scale = 1f
                                    panOffset = Offset.Zero
                                    currentOnZoom(false)
                                } else {
                                    val maxX = size.width * (nextScale - 1f) / 2f
                                    val maxY = size.height * (nextScale - 1f) / 2f
                                    panOffset = Offset(
                                        x = (panOffset.x + panChange.x).coerceIn(-maxX, maxX),
                                        y = (panOffset.y + panChange.y).coerceIn(-maxY, maxY)
                                    )
                                    currentOnZoom(true)
                                }
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } else if (scale > 1.02f) {
                                movedBeyondSlop = true
                                dragArmed = false
                                currentDragController?.cancelArmed()
                                holdJob.cancel()
                                holdProgress = 0f
                                val maxX = size.width * (scale - 1f) / 2f
                                val maxY = size.height * (scale - 1f) / 2f
                                panOffset = Offset(
                                    x = (panOffset.x + panChange.x).coerceIn(-maxX, maxX),
                                    y = (panOffset.y + panChange.y).coerceIn(-maxY, maxY)
                                )
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } else {
                            val change = event.changes.firstOrNull() ?: continue
                            val delta = change.position - change.previousPosition
                            totalDx += delta.x
                            totalDy += delta.y
                            tracker.addPosition(change.uptimeMillis, change.position)
                            val dist = hypot(totalDx, totalDy)
                            if (dragArmed && dist > 10f) {
                                dragStarted = true
                                movedBeyondSlop = true
                                holdJob.cancel()
                                holdProgress = 0f
                                val media = currentImage
                                val coords = stageCoords
                                val rootPos = coords?.localToRoot(change.position) ?: change.position
                                val center = coords?.boundsInRoot()?.center
                                    ?: Offset(size.width / 2f, size.height / 2f)
                                if (media != null) {
                                    currentDragController?.beginDragging(media, rootPos, center, magneticSlopPx)
                                }
                                change.consume()
                            } else if (!dragArmed && dist > 22f) {
                                movedBeyondSlop = true
                                holdJob.cancel()
                                holdProgress = 0f
                            }
                        }
                    }

                    holdJob.cancel()
                    holdProgress = 0f

                    if (dragStarted) {
                        currentDragController?.finishDrag(scope, currentOnDragDropAssign)
                    } else if (dragArmed) {
                        currentDragController?.cancelArmed()
                    } else if (!holdTriggered && maxPointers == 1 && scale <= 1.02f) {
                        val vel = tracker.calculateVelocity()
                        val absX = abs(totalDx)
                        val absY = abs(totalDy)
                        when {
                            (absX > threshold || abs(vel.x) > flingVel) && absX >= absY -> {
                                if (totalDx < 0f || vel.x < -flingVel) currentOnNext() else currentOnPrev()
                            }
                            (absY > threshold || abs(vel.y) > flingVel) && absY > absX && (totalDy < 0f || vel.y < -flingVel) -> {
                                currentOnUp()
                            }
                            !movedBeyondSlop -> {
                                currentOnTap()
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (image == null) {
            EmptyStagePlaceholder(
                icon = Icons.Default.Image,
                title = "Keine Bilder im Ordner",
                subtitle = "Importiere Bilder im Dateimanager oder wechsle den Ordner."
            )
        } else {
            val predecoded = remember(image.uriString) {
                com.example.media.SwipeDeckPreDecoder.getPredecoded(image.uriString)
            }
            val stageCenter = stageCoords?.boundsInRoot()?.center ?: Offset.Zero
            val moveDelta = if (directMoveActive && dragController != null) {
                dragController.animCurrentPos - stageCenter
            } else Offset.Zero
            val moveScale = if (directMoveActive && dragController != null) dragController.animScale else scale
            val moveAlpha = when {
                hiddenForMoveCommit -> 0f
                directMoveActive && dragController != null -> dragController.animAlpha.coerceIn(0f, 1f)
                else -> 1f
            }
            val moveCornerDp = if (directMoveActive && dragController != null) {
                (dragController.animCornerFraction * 28f).dp
            } else 0.dp

            val mediaModifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = moveScale
                    scaleY = moveScale
                    translationX = if (directMoveActive) moveDelta.x else panOffset.x
                    translationY = if (directMoveActive) moveDelta.y else panOffset.y
                    alpha = moveAlpha
                    if (directMoveActive && moveCornerDp.value > 1f) {
                        shape = RoundedCornerShape(moveCornerDp)
                        clip = true
                        shadowElevation = 24f
                    }
                }

            if (predecoded != null) {
                androidx.compose.foundation.Image(
                    bitmap = predecoded,
                    contentDescription = image.name,
                    contentScale = ContentScale.Fit,
                    modifier = mediaModifier
                )
            } else {
                AsyncImage(
                    model = Uri.parse(image.uriString),
                    contentDescription = image.name,
                    contentScale = ContentScale.Fit,
                    modifier = mediaModifier
                )
            }
        }

        if (holdProgress > 0.05f) {
            HoldEditorRing(progress = holdProgress, label = "Bild-Editor")
        }

        // Subtle zoom pill when zoomed
        if (scale > 1.05f) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 56.dp)
                    .clickable {
                        scale = 1f
                        panOffset = Offset.Zero
                        currentOnZoom(false)
                    },
                shape = RoundedCornerShape(99.dp),
                color = Color.Black.copy(alpha = 0.65f)
            ) {
                Text(
                    text = "${String.format("%.1f", scale)}× · Tippen zum Zurücksetzen",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
        }
    }
}

/**
 * Video Level 0 — TikTok-style vertical swipe stage (↑/↓ flips videos with loop),
 * horizontal swipe ← -> Bild, Pinch-Zoom, real VideoView + storyboard fallback,
 * ms-accurate progress reporting to MediaTopBar, and 2s center hold -> Video Trim Editor.
 */
@Composable
fun VideoStageViewer(
    video: MediaFileEntity?,
    isPlaying: Boolean,
    isMuted: Boolean,
    isLooping: Boolean,
    seekRequestMs: Long?,
    settings: AppSettings,
    onProgressUpdate: (posMs: Long, durMs: Long) -> Unit,
    onSeekConsumed: () -> Unit,
    onVideoCompleted: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onSwipeLeftToImage: () -> Unit,
    onTapToggleBars: () -> Unit,
    onHoldForEditor: () -> Unit,
    onZoomChanged: (Boolean) -> Unit,
    dragController: MediaDragToFloatingController? = null,
    onDragDropAssign: (MediaFileEntity, MediaCollectionEntity, Boolean) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val magneticSlopPx = with(density) { 30.dp.toPx() }

    val curOnNext by rememberUpdatedState(onNext)
    val curOnPrev by rememberUpdatedState(onPrev)
    val curOnLeft by rememberUpdatedState(onSwipeLeftToImage)
    val curOnTap by rememberUpdatedState(onTapToggleBars)
    val curOnHold by rememberUpdatedState(onHoldForEditor)
    val curOnZoom by rememberUpdatedState(onZoomChanged)
    val curOnProgress by rememberUpdatedState(onProgressUpdate)
    val curOnCompleted by rememberUpdatedState(onVideoCompleted)
    val curDragController by rememberUpdatedState(dragController)
    val curOnDragDropAssign by rememberUpdatedState(onDragDropAssign)
    val curVideo by rememberUpdatedState(video)
    val threshold by rememberUpdatedState(settings.swipeThresholdPx.toFloat())
    val maxZoom by rememberUpdatedState(settings.imageMaxZoom)

    var scale by remember(video?.id) { mutableFloatStateOf(1f) }
    var panOffset by remember(video?.id) { mutableStateOf(Offset.Zero) }
    var holdProgress by remember { mutableFloatStateOf(0f) }
    var stageCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    val isStoryboardClip = video?.uriString?.endsWith(".clip") == true
    var storyboardPosMs by remember(video?.id) { mutableLongStateOf(0L) }
    val storyboardDurMs = (video?.durationMs ?: 12_000L).coerceAtLeast(3_000L)

    var videoViewRef by remember(video?.id) { mutableStateOf<VideoView?>(null) }
    var mediaPlayerRef by remember(video?.id) { mutableStateOf<android.media.MediaPlayer?>(null) }

    LaunchedEffect(video?.id) {
        scale = 1f
        panOffset = Offset.Zero
        storyboardPosMs = 0L
        curOnZoom(false)
        curOnProgress(0L, storyboardDurMs)
    }

    // Handle external seek requests from MediaTopBar seekbar
    LaunchedEffect(seekRequestMs) {
        val target = seekRequestMs ?: return@LaunchedEffect
        if (isStoryboardClip) {
            storyboardPosMs = target.coerceIn(0L, storyboardDurMs)
            curOnProgress(storyboardPosMs, storyboardDurMs)
        } else {
            runCatching { videoViewRef?.seekTo(target.toInt()) }
        }
        onSeekConsumed()
    }

    // Apply mute/loop dynamically to MediaPlayer
    LaunchedEffect(isMuted, isLooping, mediaPlayerRef) {
        mediaPlayerRef?.let { mp ->
            runCatching {
                val vol = if (isMuted) 0f else 1f
                mp.setVolume(vol, vol)
                mp.isLooping = isLooping
            }
        }
    }

    // Progress loop for both real VideoView and storyboard clips
    LaunchedEffect(video?.id, isPlaying, isLooping, isStoryboardClip) {
        if (video == null) return@LaunchedEffect
        while (true) {
            delay(100L)
            if (isStoryboardClip) {
                if (isPlaying) {
                    val next = storyboardPosMs + 100L
                    if (next >= storyboardDurMs) {
                        if (isLooping) {
                            storyboardPosMs = 0L
                        } else {
                            storyboardPosMs = storyboardDurMs
                            curOnProgress(storyboardPosMs, storyboardDurMs)
                            curOnCompleted()
                            break
                        }
                    } else {
                        storyboardPosMs = next
                    }
                }
                curOnProgress(storyboardPosMs, storyboardDurMs)
            } else {
                val vv = videoViewRef
                if (vv != null && runCatching { vv.duration > 0 }.getOrDefault(false)) {
                    val pos = runCatching { vv.currentPosition.toLong() }.getOrDefault(0L)
                    val dur = runCatching { vv.duration.toLong() }.getOrDefault(storyboardDurMs)
                    curOnProgress(pos, dur.coerceAtLeast(1L))
                }
            }
        }
    }

    val kenBurns = rememberInfiniteTransition(label = "video_stage_kb")
    val kbScale by kenBurns.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(7200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "kb_scale"
    )

    val directMoveActive = dragController?.isDirectMoveControllingStage(video?.id) == true
    val hiddenForMoveCommit = dragController?.isStageHiddenForMove(video?.id) == true

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF04060A))
            .onGloballyPositioned { stageCoords = it }
            .pointerInput(video?.id) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downPos = down.position
                    var totalDx = 0f
                    var totalDy = 0f
                    var maxPointers = 1
                    var holdTriggered = false
                    var moved = false
                    var dragArmed = false
                    var dragStarted = false

                    val holdJob = scope.launch {
                        val startMs = System.currentTimeMillis()
                        val editorHoldMs = 2000L
                        val dragArmMs = 500L
                        while (true) {
                            delay(24L)
                            if (moved || dragStarted || maxPointers > 1 || scale > 1.05f) {
                                holdProgress = 0f
                                return@launch
                            }
                            val elapsed = System.currentTimeMillis() - startMs
                            if (elapsed >= dragArmMs && !dragArmed) {
                                val media = curVideo
                                val dc = curDragController
                                if (media != null && dc != null) {
                                    dragArmed = true
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val coords = stageCoords
                                    val rootPos = coords?.localToRoot(downPos) ?: downPos
                                    val center = coords?.boundsInRoot()?.center
                                        ?: Offset(size.width / 2f, size.height / 2f)
                                    dc.armDrag(media, rootPos, center)
                                }
                            }
                            if (elapsed >= 600L) {
                                holdProgress = ((elapsed - dragArmMs).toFloat() / (editorHoldMs - dragArmMs).toFloat()).coerceIn(0f, 1f)
                            }
                            if (elapsed >= editorHoldMs) break
                        }
                        dragArmed = false
                        curDragController?.cancelArmed()
                        holdTriggered = true
                        holdProgress = 0f
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        curOnHold()
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        if (pressed > maxPointers) maxPointers = pressed
                        if (pressed == 0) break

                        if (dragStarted) {
                            val ch = event.changes.firstOrNull() ?: continue
                            val coords = stageCoords
                            val rootPos = coords?.localToRoot(ch.position) ?: ch.position
                            curDragController?.updateDrag(rootPos, magneticSlopPx)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                            continue
                        }

                        if (pressed >= 2 || scale > 1.02f) {
                            val z = event.calculateZoom()
                            val p = event.calculatePan()
                            if (z != 1f || pressed >= 2) {
                                moved = true
                                dragArmed = false
                                curDragController?.cancelArmed()
                                holdJob.cancel()
                                holdProgress = 0f
                                val nextScale = (scale * z).coerceIn(1f, maxZoom)
                                scale = nextScale
                                if (nextScale <= 1.02f) {
                                    scale = 1f
                                    panOffset = Offset.Zero
                                    curOnZoom(false)
                                } else {
                                    val maxX = size.width * (nextScale - 1f) / 2f
                                    val maxY = size.height * (nextScale - 1f) / 2f
                                    panOffset = Offset(
                                        (panOffset.x + p.x).coerceIn(-maxX, maxX),
                                        (panOffset.y + p.y).coerceIn(-maxY, maxY)
                                    )
                                    curOnZoom(true)
                                }
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } else if (scale > 1.02f) {
                                moved = true
                                dragArmed = false
                                curDragController?.cancelArmed()
                                holdJob.cancel()
                                holdProgress = 0f
                                val maxX = size.width * (scale - 1f) / 2f
                                val maxY = size.height * (scale - 1f) / 2f
                                panOffset = Offset(
                                    (panOffset.x + p.x).coerceIn(-maxX, maxX),
                                    (panOffset.y + p.y).coerceIn(-maxY, maxY)
                                )
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } else {
                            val ch = event.changes.firstOrNull() ?: continue
                            val d = ch.position - ch.previousPosition
                            totalDx += d.x
                            totalDy += d.y
                            val dist = hypot(totalDx, totalDy)
                            if (dragArmed && dist > 10f) {
                                dragStarted = true
                                moved = true
                                holdJob.cancel()
                                holdProgress = 0f
                                val media = curVideo
                                val coords = stageCoords
                                val rootPos = coords?.localToRoot(ch.position) ?: ch.position
                                val center = coords?.boundsInRoot()?.center
                                    ?: Offset(size.width / 2f, size.height / 2f)
                                if (media != null) {
                                    curDragController?.beginDragging(media, rootPos, center, magneticSlopPx)
                                }
                                ch.consume()
                            } else if (!dragArmed && dist > 22f) {
                                moved = true
                                holdJob.cancel()
                                holdProgress = 0f
                            }
                        }
                    }

                    holdJob.cancel()
                    holdProgress = 0f

                    if (dragStarted) {
                        curDragController?.finishDrag(scope, curOnDragDropAssign)
                    } else if (dragArmed) {
                        curDragController?.cancelArmed()
                    } else if (!holdTriggered && maxPointers == 1 && scale <= 1.02f) {
                        val absX = abs(totalDx)
                        val absY = abs(totalDy)
                        when {
                            // Vertical TikTok swipe flips videos
                            absY > threshold && absY > absX * 1.15f -> {
                                if (totalDy < 0f) curOnNext() else curOnPrev()
                            }
                            // Horizontal swipe switches to Bild
                            absX > threshold && absX > absY * 1.2f && totalDx > 0f -> {
                                curOnLeft()
                            }
                            !moved -> curOnTap()
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val stageCenter = stageCoords?.boundsInRoot()?.center ?: Offset.Zero
        val moveDelta = if (directMoveActive && dragController != null) {
            dragController.animCurrentPos - stageCenter
        } else Offset.Zero
        val moveScale = if (directMoveActive && dragController != null) dragController.animScale else scale
        val moveAlpha = when {
            hiddenForMoveCommit -> 0f
            directMoveActive && dragController != null -> dragController.animAlpha.coerceIn(0f, 1f)
            else -> 1f
        }
        val moveCornerDp = if (directMoveActive && dragController != null) {
            (dragController.animCornerFraction * 28f).dp
        } else 0.dp

        if (video == null) {
            EmptyStagePlaceholder(
                icon = Icons.Default.Videocam,
                title = "Keine Videos geladen",
                subtitle = "Importiere Videos oder öffne einen Ordner im Dateimanager."
            )
        } else if (!isStoryboardClip && !directMoveActive && !hiddenForMoveCommit) {
            DisposableEffect(video.id) {
                onDispose {
                    runCatching { videoViewRef?.stopPlayback() }
                    videoViewRef = null
                    mediaPlayerRef = null
                }
            }
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setVideoURI(Uri.parse(video.uriString))
                        setOnPreparedListener { mp ->
                            mediaPlayerRef = mp
                            mp.isLooping = isLooping
                            val vol = if (isMuted) 0f else 1f
                            mp.setVolume(vol, vol)
                            curOnProgress(0L, mp.duration.toLong().coerceAtLeast(1L))
                            if (isPlaying) start()
                        }
                        setOnCompletionListener {
                            if (!isLooping) curOnCompleted()
                        }
                        videoViewRef = this
                    }
                },
                update = { view ->
                    if (isPlaying && !view.isPlaying) {
                        runCatching { view.start() }
                    } else if (!isPlaying && view.isPlaying) {
                        runCatching { view.pause() }
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = panOffset.x
                        translationY = panOffset.y
                    }
            )
        } else {
            // Storyboard clip OR smooth GPU-shrinking frame during Direct Move (avoids SurfaceView clipping artifacts)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val anim = if (isStoryboardClip && isPlaying && !directMoveActive) kbScale else 1f
                        scaleX = moveScale * anim
                        scaleY = moveScale * anim
                        translationX = if (directMoveActive) moveDelta.x else panOffset.x
                        translationY = if (directMoveActive) moveDelta.y else panOffset.y
                        alpha = moveAlpha
                        if (directMoveActive && moveCornerDp.value > 1f) {
                            shape = RoundedCornerShape(moveCornerDp)
                            clip = true
                            shadowElevation = 24f
                        }
                    }
            ) {
                AsyncImage(
                    model = Uri.parse(video.previewUriString ?: video.uriString),
                    contentDescription = video.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.25f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.45f)
                                )
                            )
                        )
                )
                if (directMoveActive) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.52f))
                            .border(1.5.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Videocam,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            }
            if (!isPlaying && !directMoveActive && !hiddenForMoveCommit) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Pausiert",
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }
        }

        if (holdProgress > 0.05f) {
            HoldEditorRing(progress = holdProgress, label = "Video-Editor")
        }
    }
}

/**
 * Audio Level 0 (NowPlaying) — ONLY opened by tapping a track's round icon in TrackListPanel!
 * Supports toggleable & swappable Audio Thumbnail, live waveform, horizontal swipe for prev/next,
 * swipe up -> TrackList, swipe down / 2s hold -> Audio Trim Editor.
 */
@Composable
fun NowPlayingStage(
    track: MediaFileEntity?,
    audioState: AudioPlaybackState,
    settings: AppSettings,
    onPrevTrack: () -> Unit,
    onNextTrack: () -> Unit,
    onBackToList: () -> Unit,
    onOpenAudioEditor: () -> Unit,
    onSwapThumbnail: () -> Unit,
    onTapToggleBars: () -> Unit,
    dragController: MediaDragToFloatingController? = null,
    onDragDropAssign: (MediaFileEntity, MediaCollectionEntity, Boolean) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val magneticSlopPx = with(density) { 30.dp.toPx() }

    val curPrev by rememberUpdatedState(onPrevTrack)
    val curNext by rememberUpdatedState(onNextTrack)
    val curUp by rememberUpdatedState(onBackToList)
    val curEditor by rememberUpdatedState(onOpenAudioEditor)
    val curTap by rememberUpdatedState(onTapToggleBars)
    val curDragController by rememberUpdatedState(dragController)
    val curOnDragDropAssign by rememberUpdatedState(onDragDropAssign)
    val curTrack by rememberUpdatedState(track)
    val threshold by rememberUpdatedState(settings.swipeThresholdPx.toFloat())
    var holdProgress by remember { mutableFloatStateOf(0f) }
    var stageCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    val waveAnim = rememberInfiniteTransition(label = "now_playing_wave")
    val phase by waveAnim.animateFloat(
        initialValue = 0f,
        targetValue = 6.28318f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
        label = "np_phase"
    )
    val accent = MaterialTheme.colorScheme.primary

    val directMoveActive = dragController?.isDirectMoveControllingStage(track?.id) == true
    val hiddenForMoveCommit = dragController?.isStageHiddenForMove(track?.id) == true
    val stageCenter = stageCoords?.boundsInRoot()?.center ?: Offset.Zero
    val moveDelta = if (directMoveActive && dragController != null) {
        dragController.animCurrentPos - stageCenter
    } else Offset.Zero
    val moveScale = if (directMoveActive && dragController != null) dragController.animScale else 1f
    val moveAlpha = when {
        hiddenForMoveCommit -> 0f
        directMoveActive && dragController != null -> dragController.animAlpha.coerceIn(0f, 1f)
        else -> 1f
    }
    val moveCornerDp = if (directMoveActive && dragController != null) {
        (dragController.animCornerFraction * 28f).dp
    } else 0.dp

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (directMoveActive || hiddenForMoveCommit) {
                    Modifier.background(Color(0xFF04060A))
                } else {
                    Modifier.background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF0E1320), Color(0xFF07090F), Color(0xFF0B0E17))
                        )
                    )
                }
            )
            .onGloballyPositioned { stageCoords = it }
            .pointerInput(track?.id) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downPos = down.position
                    val vt = androidx.compose.ui.input.pointer.util.VelocityTracker()
                    vt.addPosition(down.uptimeMillis, down.position)
                    var dx = 0f
                    var dy = 0f
                    var moved = false
                    var holdDone = false
                    var dragArmed = false
                    var dragStarted = false

                    val job = scope.launch {
                        val startMs = System.currentTimeMillis()
                        val editorHoldMs = 2000L
                        val dragArmMs = 500L
                        while (true) {
                            delay(24L)
                            if (moved || dragStarted) {
                                holdProgress = 0f
                                return@launch
                            }
                            val elapsed = System.currentTimeMillis() - startMs
                            if (elapsed >= dragArmMs && !dragArmed) {
                                val media = curTrack
                                val dc = curDragController
                                if (media != null && dc != null) {
                                    dragArmed = true
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val coords = stageCoords
                                    val rootPos = coords?.localToRoot(downPos) ?: downPos
                                    val center = coords?.boundsInRoot()?.center
                                        ?: Offset(size.width / 2f, size.height / 2f)
                                    dc.armDrag(media, rootPos, center)
                                }
                            }
                            if (elapsed >= 600L) {
                                holdProgress = ((elapsed - dragArmMs).toFloat() / (editorHoldMs - dragArmMs).toFloat()).coerceIn(0f, 1f)
                            }
                            if (elapsed >= editorHoldMs) break
                        }
                        dragArmed = false
                        curDragController?.cancelArmed()
                        holdDone = true
                        holdProgress = 0f
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        curEditor()
                    }
                    while (true) {
                        val ev = awaitPointerEvent()
                        if (ev.changes.none { it.pressed }) break
                        val ch = ev.changes.firstOrNull() ?: continue
                        vt.addPosition(ch.uptimeMillis, ch.position)

                        if (dragStarted) {
                            val coords = stageCoords
                            val rootPos = coords?.localToRoot(ch.position) ?: ch.position
                            curDragController?.updateDrag(rootPos, magneticSlopPx)
                            ev.changes.forEach { if (it.positionChanged()) it.consume() }
                            continue
                        }

                        val delta = ch.position - ch.previousPosition
                        dx += delta.x
                        dy += delta.y
                        val dist = hypot(dx, dy)
                        if (dragArmed && dist > 10f) {
                            dragStarted = true
                            moved = true
                            job.cancel()
                            holdProgress = 0f
                            val media = curTrack
                            val coords = stageCoords
                            val rootPos = coords?.localToRoot(ch.position) ?: ch.position
                            val center = coords?.boundsInRoot()?.center
                                ?: Offset(size.width / 2f, size.height / 2f)
                            if (media != null) {
                                curDragController?.beginDragging(media, rootPos, center, magneticSlopPx)
                            }
                            ch.consume()
                        } else if (!dragArmed && dist > 22f) {
                            moved = true
                            job.cancel()
                            holdProgress = 0f
                        }
                    }
                    job.cancel()
                    holdProgress = 0f
                    if (dragStarted) {
                        curDragController?.finishDrag(scope, curOnDragDropAssign)
                    } else if (dragArmed) {
                        curDragController?.cancelArmed()
                    } else if (!holdDone) {
                        val vel = vt.calculateVelocity()
                        val ax = abs(dx)
                        val ay = abs(dy)
                        val fastV = abs(vel.y) > 720f && ay > 32f
                        val fastH = abs(vel.x) > 720f && ax > 32f
                        when {
                            (ax > threshold || fastH) && ax > ay * 1.15f -> if (dx < 0f) curNext() else curPrev()
                            (ay > threshold || fastV) && ay > ax * 1.15f -> if (dy < 0f) curUp() else curEditor()
                            !moved -> curTap()
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (track == null) {
            EmptyStagePlaceholder(
                icon = Icons.Default.MusicNote,
                title = "Kein Audio-Track aktiv",
                subtitle = "Wische unten nach oben, um die Trackliste zu öffnen."
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = moveScale
                        scaleY = moveScale
                        translationX = moveDelta.x
                        translationY = moveDelta.y
                        alpha = moveAlpha
                        if (directMoveActive && moveCornerDp.value > 1f) {
                            shape = RoundedCornerShape(moveCornerDp)
                            clip = true
                            shadowElevation = 24f
                        }
                    }
                    .then(
                        if (directMoveActive) Modifier.background(Color(0xFF0E1320))
                        else Modifier
                    )
                    .padding(horizontal = 28.dp, vertical = 96.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (settings.showAudioThumbnail) {
                    Box(
                        modifier = Modifier
                            .size(230.dp)
                            .clip(RoundedCornerShape(settings.cornerRadiusDp.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .border(1.5.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(settings.cornerRadiusDp.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (track.previewUriString != null) {
                            AsyncImage(
                                model = Uri.parse(track.previewUriString),
                                contentDescription = track.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.GraphicEq,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(72.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    FilledTonalButton(
                        onClick = onSwapThumbnail,
                        modifier = Modifier.testTag("swap_audio_thumbnail_button")
                    ) {
                        Icon(Icons.Default.SwapHoriz, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Thumbnail tauschen", style = MaterialTheme.typography.labelMedium)
                    }
                    Spacer(Modifier.height(22.dp))
                }

                // Live waveform bars
                val seed = remember(track.id) { (track.id * 31L + track.name.hashCode()).toInt() }
                val progress = (audioState.positionMs.toFloat() / audioState.durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp)
                ) {
                    val bars = 36
                    val gap = 4.dp.toPx()
                    val bw = ((size.width - gap * (bars - 1)) / bars).coerceAtLeast(2f)
                    for (i in 0 until bars) {
                        val base = 0.22f + 0.68f * abs(sin((i * 0.65 + seed * 0.11).toFloat()))
                        val mod = if (audioState.isPlaying) 0.55f + 0.45f * abs(sin(phase + i * 0.45f)) else 0.72f
                        val bh = (size.height * base * mod).coerceAtLeast(6.dp.toPx())
                        val played = i.toFloat() / bars <= progress
                        drawRoundRect(
                            color = if (played || audioState.isPlaying) accent else accent.copy(alpha = 0.28f),
                            topLeft = Offset(i * (bw + gap), (size.height - bh) / 2f),
                            size = Size(bw, bh),
                            cornerRadius = CornerRadius(bw / 2f, bw / 2f)
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))

                Text(
                    text = track.name.substringBeforeLast('.'),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = track.textPreview.ifBlank { "Audio-Track · ${formatDurationMs(track.durationMs)}" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 2
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "↓ Song-Editor  ·  ↑ Zurück  ·  ← → Track  ·  0,5s Drag",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent.copy(alpha = 0.75f)
                )
            }
        }

        if (holdProgress > 0.05f) {
            HoldEditorRing(progress = holdProgress, label = "Audio-Editor")
        }
    }
}

/**
 * Einheit B — Transparent Text Overlay floating cleanly over live Image or Video.
 * Supports:
 * - Center-Swipe Focus (`centerSwipeFocused`): moves vertical text flipping (↑/↓) from the
 *   side edge right onto the center of the card so Floating Buttons stay hidden while swiping!
 * - Horizontal center->edge swipe closes overlay cleanly without flipping underlying image/video.
 * - 0.5s hold + drag: activates Drag-and-Drop onto Floating Buttons (the ONLY time Floating Buttons appear in Text Mode!).
 * - 2.0s still hold: opens Text Editor.
 */
@Composable
fun TransparentTextOverlay(
    textFile: MediaFileEntity?,
    indexLabel: String,
    settings: AppSettings,
    centerSwipeFocused: Boolean = true,
    onToggleCenterSwipeFocus: () -> Unit = {},
    onNextText: () -> Unit = {},
    onPrevText: () -> Unit = {},
    onSaveInlineText: (MediaFileEntity, String) -> Unit = { _, _ -> },
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit = {},
    onEditClick: () -> Unit,
    onOpenTextList: () -> Unit,
    onCloseOverlay: () -> Unit,
    dragController: MediaDragToFloatingController? = null,
    onDragDropAssign: (MediaFileEntity, MediaCollectionEntity, Boolean) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val magneticSlopPx = with(density) { 30.dp.toPx() }

    val curEdit by rememberUpdatedState(onEditClick)
    val curClose by rememberUpdatedState(onCloseOverlay)
    val curNextText by rememberUpdatedState(onNextText)
    val curPrevText by rememberUpdatedState(onPrevText)
    val curCenterFocus by rememberUpdatedState(centerSwipeFocused)
    val curDragController by rememberUpdatedState(dragController)
    val curOnDragDropAssign by rememberUpdatedState(onDragDropAssign)
    val curTextFile by rememberUpdatedState(textFile)
    val threshold by rememberUpdatedState(settings.swipeThresholdPx.toFloat())

    var isInlineEditing by remember(textFile?.id) { mutableStateOf(false) }
    var draftText by remember(textFile?.id, textFile?.textPreview) {
        mutableStateOf(textFile?.textPreview ?: "")
    }
    var showTransparencyControls by remember { mutableStateOf(false) }
    var textOpacity by remember { mutableFloatStateOf(1.0f) }
    var backdropDimAlpha by remember { mutableFloatStateOf(0.14f) }

    val bgBaseColor = when (settings.textBgColorIndex) {
        1 -> Color(0xFF1F1B15) // Warm Paper Dark
        2 -> Color(0xFF231A10) // Sepia Glass
        3 -> Color(0xFF0E172A) // Midnight Blue
        4 -> Color(0xFF000000) // Pure Glass Black
        else -> Color(0xFF0B0E16) // Obsidian
    }
    val cardAlpha = if (settings.textKeepBackground) settings.textFieldAlpha.coerceIn(0f, 1f) else 0.96f
    var holdProgress by remember { mutableFloatStateOf(0f) }
    var stageCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    val directMoveActive = dragController?.isDirectMoveControllingStage(textFile?.id) == true
    val hiddenForMoveCommit = dragController?.isStageHiddenForMove(textFile?.id) == true
    val stageCenter = stageCoords?.boundsInRoot()?.center ?: Offset.Zero
    val moveDelta = if (directMoveActive && dragController != null) {
        dragController.animCurrentPos - stageCenter
    } else Offset.Zero
    val moveScale = if (directMoveActive && dragController != null) dragController.animScale else 1f
    val moveAlpha = when {
        hiddenForMoveCommit -> 0f
        directMoveActive && dragController != null -> dragController.animAlpha.coerceIn(0f, 1f)
        else -> 1f
    }
    val accent = MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { stageCoords = it }
            .then(
                when {
                    directMoveActive || hiddenForMoveCommit -> Modifier.background(Color(0xFF04060A))
                    !settings.textKeepBackground -> Modifier.background(Color(0xFF090B10))
                    else -> Modifier.background(Color.Black.copy(alpha = backdropDimAlpha.coerceIn(0f, 0.75f)))
                }
            )
            .padding(horizontal = 20.dp, vertical = 88.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = moveScale
                    scaleY = moveScale
                    translationX = moveDelta.x
                    translationY = moveDelta.y
                    alpha = moveAlpha
                }
                .border(
                    width = 1.dp,
                    color = accent.copy(alpha = (0.18f + cardAlpha * 0.4f).coerceIn(0.18f, 0.65f)),
                    shape = RoundedCornerShape(settings.cornerRadiusDp.dp)
                ),
            shape = RoundedCornerShape(settings.cornerRadiusDp.dp),
            color = bgBaseColor.copy(alpha = cardAlpha)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header strip with Transparency Tuner, Center-Swipe Focus pill, Inline Edit, List, and Close
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = (0.18f + cardAlpha * 0.25f).coerceIn(0.18f, 0.55f)))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = textFile?.name ?: "Kein Textdokument",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = textOpacity.coerceIn(0.45f, 1f)),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                isInlineEditing -> "Transparent-Bearbeitung · Tippe ✓ zum Speichern"
                                centerSwipeFocused -> "$indexLabel · Mitte ↑↓ · 0,5s Drag"
                                else -> "$indexLabel · Rand ↑↓ · Scroll · 0,5s Drag"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!isInlineEditing) {
                        Surface(
                            onClick = onToggleCenterSwipeFocus,
                            shape = RoundedCornerShape(10.dp),
                            color = if (centerSwipeFocused) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f),
                            modifier = Modifier
                                .padding(end = 2.dp)
                                .border(
                                    1.dp,
                                    if (centerSwipeFocused) accent.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.22f),
                                    RoundedCornerShape(10.dp)
                                )
                                .testTag("text_overlay_center_swipe_toggle")
                        ) {
                            Text(
                                text = if (centerSwipeFocused) "Mitte" else "Scroll",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                fontWeight = FontWeight.Bold,
                                color = if (centerSwipeFocused) accent else Color.White,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = { showTransparencyControls = !showTransparencyControls },
                        modifier = Modifier.testTag("text_overlay_transparency_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Transparenz & Stil einstellen",
                            tint = if (showTransparencyControls) accent else Color.White
                        )
                    }
                    if (textFile != null) {
                        IconButton(
                            onClick = {
                                if (isInlineEditing) {
                                    onSaveInlineText(textFile, draftText)
                                    isInlineEditing = false
                                } else {
                                    draftText = textFile.textPreview
                                    isInlineEditing = true
                                }
                            },
                            modifier = Modifier.testTag("text_overlay_edit_btn")
                        ) {
                            Icon(
                                imageVector = if (isInlineEditing) Icons.Default.Check else Icons.Default.Edit,
                                contentDescription = if (isInlineEditing) "Transparent-Text speichern" else "Transparent bearbeiten",
                                tint = accent
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenTextList,
                        modifier = Modifier.testTag("text_overlay_list_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                            contentDescription = "Textliste",
                            tint = Color.White
                        )
                    }
                    IconButton(
                        onClick = onCloseOverlay,
                        modifier = Modifier.testTag("text_overlay_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Overlay schließen",
                            tint = Color.White
                        )
                    }
                }

                // Live Customizable Transparency & Visual Controls Drawer (works during Reading AND Inline Editing!)
                if (showTransparencyControls) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0A0E18).copy(alpha = 0.86f))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Feld-Transparenz: ${(settings.textFieldAlpha * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                            Surface(
                                onClick = {
                                    onUpdateSettings { it.copy(textKeepBackground = !it.textKeepBackground) }
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = if (settings.textKeepBackground) accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.10f),
                                modifier = Modifier
                                    .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                    .testTag("text_overlay_keep_bg_toggle")
                            ) {
                                Text(
                                    text = if (settings.textKeepBackground) "Über Medium" else "Vollbild-Deckend",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Slider(
                            value = settings.textFieldAlpha.coerceIn(0f, 1f),
                            onValueChange = { alpha ->
                                onUpdateSettings { it.copy(textFieldAlpha = alpha, textKeepBackground = true) }
                            },
                            valueRange = 0f..1f,
                            modifier = Modifier.testTag("text_overlay_alpha_slider")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Text-Deckkraft: ${(textOpacity * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                                Slider(
                                    value = textOpacity,
                                    onValueChange = { textOpacity = it },
                                    valueRange = 0.35f..1.0f,
                                    modifier = Modifier.testTag("text_overlay_text_opacity_slider")
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Medium abdunkeln: ${(backdropDimAlpha * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                                Slider(
                                    value = backdropDimAlpha,
                                    onValueChange = { backdropDimAlpha = it },
                                    valueRange = 0f..0.75f,
                                    modifier = Modifier.testTag("text_overlay_backdrop_dim_slider")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Schrift: ${String.format("%.2f", settings.fontScale)}×",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(
                                    0 to "Obsidian",
                                    1 to "Warm",
                                    2 to "Sepia",
                                    3 to "Nacht",
                                    4 to "Glas"
                                ).forEach { (idx, lbl) ->
                                    val selected = settings.textBgColorIndex == idx
                                    Surface(
                                        onClick = {
                                            onUpdateSettings {
                                                if (idx == 4) {
                                                    it.copy(textBgColorIndex = 4, textFieldAlpha = 0.08f, textKeepBackground = true)
                                                } else {
                                                    it.copy(textBgColorIndex = idx)
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (selected) accent.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f),
                                        modifier = Modifier.border(
                                            1.dp,
                                            if (selected) accent else Color.White.copy(alpha = 0.2f),
                                            RoundedCornerShape(8.dp)
                                        )
                                    ) {
                                        Text(
                                            text = lbl,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                        Slider(
                            value = settings.fontScale.coerceIn(0.75f, 1.8f),
                            onValueChange = { fs -> onUpdateSettings { it.copy(fontScale = fs) } },
                            valueRange = 0.75f..1.8f,
                            modifier = Modifier.testTag("text_overlay_font_scale_slider")
                        )
                    }
                }

                if (isInlineEditing && textFile != null) {
                    // Direct Inline Transparent Editor over the live Image / Video!
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(18.dp)
                        ) {
                            BasicTextField(
                                value = draftText,
                                onValueChange = { draftText = it },
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = (15f * settings.fontScale).sp,
                                    lineHeight = (22f * settings.fontScale).sp,
                                    color = Color(0xFFF3F6FC).copy(alpha = textOpacity.coerceIn(0.35f, 1f))
                                ),
                                cursorBrush = SolidColor(accent),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("text_overlay_inline_editor_field")
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.34f))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(
                                onClick = {
                                    draftText = textFile.textPreview
                                    isInlineEditing = false
                                },
                                modifier = Modifier.testTag("text_overlay_inline_cancel")
                            ) {
                                Text("Abbrechen", color = Color.White.copy(alpha = 0.8f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = {
                                        onSaveInlineText(textFile, draftText)
                                        isInlineEditing = false
                                        onEditClick()
                                    },
                                    modifier = Modifier.testTag("text_overlay_open_pro_editor")
                                ) {
                                    Text("Pro-Editor", color = accent)
                                }
                                FilledTonalButton(
                                    onClick = {
                                        onSaveInlineText(textFile, draftText)
                                        isInlineEditing = false
                                    },
                                    modifier = Modifier.testTag("text_overlay_inline_save")
                                ) {
                                    Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Speichern")
                                }
                            }
                        }
                    }
                } else {
                    // Body: supports Center-Focused Text Swipe (↑↓ flip, ←→ close), 0.5s Drag-and-Drop, and 2.0s hold -> Inline Transparent Edit
                    val scrollState = rememberScrollState()
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .pointerInput(textFile?.id, centerSwipeFocused) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val downPos = down.position
                                    var totalDx = 0f
                                    var totalDy = 0f
                                    var moved = false
                                    var holdTriggered = false
                                    var dragArmed = false
                                    var dragStarted = false

                                    val job = scope.launch {
                                        val startMs = System.currentTimeMillis()
                                        val editorHoldMs = 2000L
                                        val dragArmMs = 500L
                                        while (true) {
                                            delay(24L)
                                            if (moved || dragStarted) {
                                                holdProgress = 0f
                                                return@launch
                                            }
                                            val elapsed = System.currentTimeMillis() - startMs
                                            if (elapsed >= dragArmMs && !dragArmed) {
                                                val media = curTextFile
                                                val dc = curDragController
                                                if (media != null && dc != null) {
                                                    dragArmed = true
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    val coords = stageCoords
                                                    val rootPos = coords?.localToRoot(downPos) ?: downPos
                                                    val center = coords?.boundsInRoot()?.center
                                                        ?: Offset(size.width / 2f, size.height / 2f)
                                                    dc.armDrag(media, rootPos, center)
                                                }
                                            }
                                            if (elapsed >= 600L) {
                                                holdProgress = ((elapsed - dragArmMs).toFloat() / (editorHoldMs - dragArmMs).toFloat()).coerceIn(0f, 1f)
                                            }
                                            if (elapsed >= editorHoldMs) break
                                        }
                                        dragArmed = false
                                        curDragController?.cancelArmed()
                                        holdTriggered = true
                                        holdProgress = 0f
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        val tf = curTextFile
                                        if (tf != null) {
                                            draftText = tf.textPreview
                                            isInlineEditing = true
                                        } else {
                                            curEdit()
                                        }
                                    }

                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        if (ev.changes.none { it.pressed }) break
                                        val ch = ev.changes.firstOrNull() ?: continue

                                        if (dragStarted) {
                                            val coords = stageCoords
                                            val rootPos = coords?.localToRoot(ch.position) ?: ch.position
                                            curDragController?.updateDrag(rootPos, magneticSlopPx)
                                            ev.changes.forEach { if (it.positionChanged()) it.consume() }
                                            continue
                                        }

                                        val d = ch.position - ch.previousPosition
                                        totalDx += d.x
                                        totalDy += d.y
                                        val dist = hypot(totalDx, totalDy)
                                        if (dragArmed && dist > 10f) {
                                            dragStarted = true
                                            moved = true
                                            job.cancel()
                                            holdProgress = 0f
                                            val media = curTextFile
                                            val coords = stageCoords
                                            val rootPos = coords?.localToRoot(ch.position) ?: ch.position
                                            val center = coords?.boundsInRoot()?.center
                                                ?: Offset(size.width / 2f, size.height / 2f)
                                            if (media != null) {
                                                curDragController?.beginDragging(media, rootPos, center, magneticSlopPx)
                                            }
                                            ch.consume()
                                        } else if (!dragArmed && dist > 18f) {
                                            moved = true
                                            job.cancel()
                                            holdProgress = 0f
                                            // Consume swipes in Center-Swipe Focus mode (and horizontal close swipes)
                                            if (curCenterFocus || abs(totalDx) > abs(totalDy) * 1.15f) {
                                                ch.consume()
                                            }
                                        }
                                    }

                                    job.cancel()
                                    holdProgress = 0f

                                    if (dragStarted) {
                                        curDragController?.finishDrag(scope, curOnDragDropAssign)
                                    } else if (dragArmed) {
                                        curDragController?.cancelArmed()
                                    } else if (!holdTriggered) {
                                        val ax = abs(totalDx)
                                        val ay = abs(totalDy)
                                        when {
                                            // Center-focused vertical swipe flips texts cleanly without touching side edge!
                                            curCenterFocus && ay > threshold * 0.72f && ay > ax * 1.1f -> {
                                                if (totalDy < 0f) curNextText() else curPrevText()
                                            }
                                            // Horizontal swipe closes text overlay cleanly
                                            ax > threshold * 0.85f && ax > ay * 1.15f -> {
                                                curClose()
                                            }
                                        }
                                    }
                                }
                            }
                    ) {
                        val lines = remember(textFile?.textPreview) {
                            (textFile?.textPreview ?: "Tippe im Dateimanager auf + Notiz, um Texte anzulegen.").lines()
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(if (centerSwipeFocused) Modifier else Modifier.verticalScroll(scrollState))
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            lines.forEach { line ->
                                val isHeading = line.trimStart().startsWith("#") ||
                                    line.trimStart().startsWith("SZENE") ||
                                    line.trimStart().startsWith("PACKLISTE")
                                Text(
                                    text = line.ifEmpty { " " },
                                    style = if (isHeading) {
                                        MaterialTheme.typography.titleMedium.copy(
                                            fontSize = (17f * settings.fontScale).sp,
                                            fontWeight = FontWeight.Bold,
                                            color = accent.copy(alpha = textOpacity.coerceIn(0.35f, 1f))
                                        )
                                    } else {
                                        MaterialTheme.typography.bodyLarge.copy(
                                            fontSize = (15f * settings.fontScale).sp,
                                            lineHeight = (22f * settings.fontScale).sp,
                                            color = Color(0xFFF3F6FC).copy(alpha = textOpacity.coerceIn(0.35f, 1f))
                                        )
                                    }
                                )
                            }
                        }

                        if (holdProgress > 0.05f) {
                            HoldEditorRing(
                                progress = holdProgress,
                                label = "Transparent bearbeiten",
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Global Vertical Edge Strip (left & right middle ~38dp x 60% height — NEVER corners!).
 * - 1-finger vertical swipe ↑/↓: opens Transparent Text Overlay (or flips next/prev text if already open)
 * - 2-finger vertical spread: opens Text List (Level 1)
 * - Horizontal inward swipe when overlay open: closes overlay
 */
@Composable
fun TextEdgeStrip(
    isRightEdge: Boolean,
    textOverlayOpen: Boolean,
    twoFingerEnabled: Boolean,
    excludeSystemGesture: Boolean,
    swipeThresholdPx: Float,
    onVerticalSwipeUp: () -> Unit,
    onVerticalSwipeDown: () -> Unit,
    onTwoFingerList: () -> Unit,
    onEdgeInward: () -> Unit,
    onEdgeBackClose: () -> Unit,
    onFocusTextCenterSwipe: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val curUp by rememberUpdatedState(onVerticalSwipeUp)
    val curDown by rememberUpdatedState(onVerticalSwipeDown)
    val curList by rememberUpdatedState(onTwoFingerList)
    val curInward by rememberUpdatedState(onEdgeInward)
    val curClose by rememberUpdatedState(onEdgeBackClose)
    val curFocusCenter by rememberUpdatedState(onFocusTextCenterSwipe)
    val curOverlay by rememberUpdatedState(textOverlayOpen)
    val curTwoFinger by rememberUpdatedState(twoFingerEnabled)
    val curExclude by rememberUpdatedState(excludeSystemGesture)
    val threshold by rememberUpdatedState(swipeThresholdPx)

    Box(
        modifier = modifier
            .width(38.dp)
            .fillMaxHeight(0.60f)
            .then(if (excludeSystemGesture) Modifier.systemGestureExclusion() else Modifier)
            .pointerInput(isRightEdge) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var totalDx = 0f
                    var totalDy = 0f
                    var maxPointers = 1
                    var twoFingerTriggered = false
                    var initialSpanY = -1f

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.size > maxPointers) maxPointers = pressed.size
                        if (pressed.isEmpty()) break

                        if (pressed.size >= 2 && curTwoFinger) {
                            val spanY = abs(pressed[0].position.y - pressed[1].position.y)
                            if (initialSpanY < 0f) initialSpanY = spanY
                            if (!twoFingerTriggered && abs(spanY - initialSpanY) > 60f) {
                                twoFingerTriggered = true
                                curList()
                            }
                            event.changes.forEach { it.consume() }
                        } else if (pressed.size == 1) {
                            val ch = pressed.first()
                            val d = ch.position - ch.previousPosition
                            totalDx += d.x
                            totalDy += d.y
                            if (abs(totalDy) > 18f || (curExclude && abs(totalDx) > 18f) || (curOverlay && abs(totalDx) > 18f)) {
                                ch.consume()
                            }
                        }
                    }

                    if (!twoFingerTriggered && maxPointers == 1) {
                        val ax = abs(totalDx)
                        val ay = abs(totalDy)
                        val inward = if (isRightEdge) -totalDx else totalDx
                        when {
                            ay > threshold * 0.7f && ay > ax * 1.1f -> {
                                if (totalDy < 0f) curUp() else curDown()
                            }
                            // In Text Mode: pulling from side edge inward toward center focuses Center Text Swipe!
                            curOverlay && inward > threshold * 0.55f && ax > ay * 1.1f -> {
                                curFocusCenter()
                            }
                            curExclude && inward > threshold * 0.7f && ax > ay * 1.1f -> {
                                curInward()
                            }
                            curOverlay && ax > threshold * 0.7f && ax > ay * 1.1f -> {
                                curClose()
                            }
                        }
                    }
                }
            },
        contentAlignment = if (isRightEdge) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        // Subtle tactile edge indicator pill
        Box(
            modifier = Modifier
                .padding(horizontal = 3.dp)
                .width(3.dp)
                .height(48.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(
                    if (textOverlayOpen) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                    else Color.White.copy(alpha = 0.16f)
                )
        )
    }
}

@Composable
private fun HoldEditorRing(
    progress: Float,
    label: String,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    val clamped = progress.coerceIn(0f, 1f)
    val remainingSec = ((1f - clamped) * 1.5f).coerceAtLeast(0f)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF0A101E).copy(alpha = 0.88f),
        border = BorderStroke(1.3.dp, accent.copy(alpha = 0.65f)),
        shadowElevation = 18.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { clamped },
                    modifier = Modifier.size(52.dp),
                    color = accent,
                    trackColor = accent.copy(alpha = 0.16f),
                    strokeWidth = 4.5.dp
                )
                Text(
                    text = String.format(java.util.Locale.GERMAN, "%.1fs", remainingSec),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                text = "2s halten zum Öffnen",
                style = MaterialTheme.typography.labelSmall,
                color = accent.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
private fun EmptyStagePlaceholder(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    val accent = MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = Color(0xFF0C1222).copy(alpha = 0.82f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
        modifier = Modifier.padding(horizontal = 28.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 28.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(accent.copy(alpha = 0.26f), accent.copy(alpha = 0.05f))
                        )
                    )
                    .border(1.2.dp, accent.copy(alpha = 0.50f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(34.dp)
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF9FB0C9),
                textAlign = TextAlign.Center
            )
        }
    }
}
