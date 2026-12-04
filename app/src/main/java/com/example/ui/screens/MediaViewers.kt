package com.example.ui.screens

import android.net.Uri
import android.widget.VideoView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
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
import com.example.data.MediaFileEntity
import com.example.media.AudioPlaybackState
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
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    val currentOnNext by rememberUpdatedState(onNext)
    val currentOnPrev by rememberUpdatedState(onPrev)
    val currentOnUp by rememberUpdatedState(onSwipeUpToVideo)
    val currentOnTap by rememberUpdatedState(onTapToggleBars)
    val currentOnHold by rememberUpdatedState(onHoldForEditor)
    val currentOnZoom by rememberUpdatedState(onZoomChanged)
    val threshold by rememberUpdatedState(settings.swipeThresholdPx.toFloat())
    val maxZoom by rememberUpdatedState(settings.imageMaxZoom)

    var scale by remember(image?.id) { mutableFloatStateOf(1f) }
    var panOffset by remember(image?.id) { mutableStateOf(Offset.Zero) }
    var holdProgress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(image?.id) {
        scale = 1f
        panOffset = Offset.Zero
        currentOnZoom(false)
    }

    val stageBg = when (settings.imageBgIndex) {
        2 -> Color.White
        1 -> MaterialTheme.colorScheme.background
        else -> Color.Black
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(stageBg)
            .pointerInput(image?.id) {
                val flingVel = 820f
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    var totalDx = 0f
                    var totalDy = 0f
                    var maxPointers = 1
                    var holdTriggered = false
                    var movedBeyondSlop = false

                    val holdJob: Job = scope.launch {
                        val steps = 40
                        val stepDelay = 2000L / steps
                        for (i in 1..steps) {
                            delay(stepDelay)
                            if (movedBeyondSlop || maxPointers > 1 || scale > 1.05f) {
                                holdProgress = 0f
                                return@launch
                            }
                            if (i > 6) {
                                holdProgress = i.toFloat() / steps.toFloat()
                            }
                        }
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

                        if (pressedCount >= 2 || scale > 1.02f) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            if (zoomChange != 1f || pressedCount >= 2) {
                                movedBeyondSlop = true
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
                            if (hypot(totalDx, totalDy) > 22f) {
                                movedBeyondSlop = true
                                holdJob.cancel()
                                holdProgress = 0f
                            }
                        }
                    }

                    holdJob.cancel()
                    holdProgress = 0f

                    if (!holdTriggered && maxPointers == 1 && scale <= 1.02f) {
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
            AsyncImage(
                model = Uri.parse(image.uriString),
                contentDescription = image.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = panOffset.x
                        translationY = panOffset.y
                    }
            )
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
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    val curOnNext by rememberUpdatedState(onNext)
    val curOnPrev by rememberUpdatedState(onPrev)
    val curOnLeft by rememberUpdatedState(onSwipeLeftToImage)
    val curOnTap by rememberUpdatedState(onTapToggleBars)
    val curOnHold by rememberUpdatedState(onHoldForEditor)
    val curOnZoom by rememberUpdatedState(onZoomChanged)
    val curOnProgress by rememberUpdatedState(onProgressUpdate)
    val curOnCompleted by rememberUpdatedState(onVideoCompleted)
    val threshold by rememberUpdatedState(settings.swipeThresholdPx.toFloat())
    val maxZoom by rememberUpdatedState(settings.imageMaxZoom)

    var scale by remember(video?.id) { mutableFloatStateOf(1f) }
    var panOffset by remember(video?.id) { mutableStateOf(Offset.Zero) }
    var holdProgress by remember { mutableFloatStateOf(0f) }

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

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF04060A))
            .pointerInput(video?.id) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var totalDx = 0f
                    var totalDy = 0f
                    var maxPointers = 1
                    var holdTriggered = false
                    var moved = false

                    val holdJob = scope.launch {
                        val steps = 40
                        val stepDelay = 2000L / steps
                        for (i in 1..steps) {
                            delay(stepDelay)
                            if (moved || maxPointers > 1 || scale > 1.05f) {
                                holdProgress = 0f
                                return@launch
                            }
                            if (i > 6) holdProgress = i.toFloat() / steps.toFloat()
                        }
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

                        if (pressed >= 2 || scale > 1.02f) {
                            val z = event.calculateZoom()
                            val p = event.calculatePan()
                            if (z != 1f || pressed >= 2) {
                                moved = true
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
                            if (hypot(totalDx, totalDy) > 22f) {
                                moved = true
                                holdJob.cancel()
                                holdProgress = 0f
                            }
                        }
                    }

                    holdJob.cancel()
                    holdProgress = 0f

                    if (!holdTriggered && maxPointers == 1 && scale <= 1.02f) {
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
        if (video == null) {
            EmptyStagePlaceholder(
                icon = Icons.Default.Videocam,
                title = "Keine Videos geladen",
                subtitle = "Importiere Videos oder öffne einen Ordner im Dateimanager."
            )
        } else if (!isStoryboardClip) {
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
            // Cinema storyboard video preview for bundled .clip files
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val anim = if (isPlaying) kbScale else 1f
                        scaleX = scale * anim
                        scaleY = scale * anim
                        translationX = panOffset.x
                        translationY = panOffset.y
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
            }
            if (!isPlaying) {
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
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val curPrev by rememberUpdatedState(onPrevTrack)
    val curNext by rememberUpdatedState(onNextTrack)
    val curUp by rememberUpdatedState(onBackToList)
    val curEditor by rememberUpdatedState(onOpenAudioEditor)
    val curTap by rememberUpdatedState(onTapToggleBars)
    val threshold by rememberUpdatedState(settings.swipeThresholdPx.toFloat())
    var holdProgress by remember { mutableFloatStateOf(0f) }

    val waveAnim = rememberInfiniteTransition(label = "now_playing_wave")
    val phase by waveAnim.animateFloat(
        initialValue = 0f,
        targetValue = 6.28318f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
        label = "np_phase"
    )
    val accent = MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0E1320), Color(0xFF07090F), Color(0xFF0B0E17))
                )
            )
            .pointerInput(track?.id) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var dx = 0f
                    var dy = 0f
                    var moved = false
                    var holdDone = false
                    val job = scope.launch {
                        val steps = 40
                        for (i in 1..steps) {
                            delay(50L)
                            if (moved) {
                                holdProgress = 0f
                                return@launch
                            }
                            if (i > 6) holdProgress = i.toFloat() / steps.toFloat()
                        }
                        holdDone = true
                        holdProgress = 0f
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        curEditor()
                    }
                    while (true) {
                        val ev = awaitPointerEvent()
                        if (ev.changes.none { it.pressed }) break
                        val ch = ev.changes.firstOrNull() ?: continue
                        val delta = ch.position - ch.previousPosition
                        dx += delta.x
                        dy += delta.y
                        if (hypot(dx, dy) > 22f) {
                            moved = true
                            job.cancel()
                            holdProgress = 0f
                        }
                    }
                    job.cancel()
                    holdProgress = 0f
                    if (!holdDone) {
                        val ax = abs(dx)
                        val ay = abs(dy)
                        when {
                            ax > threshold && ax > ay * 1.15f -> if (dx < 0f) curNext() else curPrev()
                            ay > threshold && ay > ax * 1.15f -> if (dy < 0f) curUp() else curEditor()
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
                    text = "↑ Trackliste  ·  ↓ Trim-Editor  ·  ← → Track wechseln",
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
 * Default 50% opacity (user configurable). Horizontal swipe from center->edge closes overlay
 * WITHOUT flipping the underlying image/video (fixes B1!).
 */
@Composable
fun TransparentTextOverlay(
    textFile: MediaFileEntity?,
    indexLabel: String,
    settings: AppSettings,
    onEditClick: () -> Unit,
    onOpenTextList: () -> Unit,
    onCloseOverlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val curEdit by rememberUpdatedState(onEditClick)
    val curClose by rememberUpdatedState(onCloseOverlay)
    val threshold by rememberUpdatedState(settings.swipeThresholdPx.toFloat())

    val bgBaseColor = when (settings.textBgColorIndex) {
        1 -> Color(0xFF1F1B15) // Warm Paper Dark
        2 -> Color(0xFF231A10) // Sepia Glass
        3 -> Color(0xFF0E172A) // Midnight Blue
        else -> Color(0xFF0B0E16) // Obsidian
    }
    val cardAlpha = if (settings.textKeepBackground) settings.textFieldAlpha else 0.96f
    var dragAccumX by remember { mutableFloatStateOf(0f) }
    var holdProgress by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (!settings.textKeepBackground) Modifier.background(Color(0xFF090B10))
                else Modifier.background(Color.Black.copy(alpha = 0.14f))
            )
            .pointerInput(textFile?.id) {
                detectHorizontalDragGestures(
                    onDragStart = { dragAccumX = 0f },
                    onDragEnd = {
                        // Horizontal center -> edge swipe closes text overlay cleanly
                        if (abs(dragAccumX) > threshold * 0.85f) {
                            curClose()
                        }
                        dragAccumX = 0f
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        dragAccumX += dragAmount
                    }
                )
            }
            .padding(horizontal = 20.dp, vertical = 88.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(settings.cornerRadiusDp.dp)
                ),
            shape = RoundedCornerShape(settings.cornerRadiusDp.dp),
            color = bgBaseColor.copy(alpha = cardAlpha)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header strip with inline edit, list, and close
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.25f))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = textFile?.name ?: "Kein Textdokument",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$indexLabel · Rand ↑↓ blättern · ←→ schließen",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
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
                    if (textFile != null) {
                        IconButton(
                            onClick = onEditClick,
                            modifier = Modifier.testTag("text_overlay_edit_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Text bearbeiten",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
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

                // Scrollable reading body with 2s hold to edit
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .pointerInput(textFile?.id) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                var moved = false
                                val job = scope.launch {
                                    val steps = 36
                                    for (i in 1..steps) {
                                        delay(55L)
                                        if (moved) {
                                            holdProgress = 0f
                                            return@launch
                                        }
                                        if (i > 6) holdProgress = i.toFloat() / steps.toFloat()
                                    }
                                    holdProgress = 0f
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    if (textFile != null) curEdit()
                                }
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    if (ev.changes.none { it.pressed }) break
                                    val ch = ev.changes.firstOrNull() ?: continue
                                    val d = ch.position - ch.previousPosition
                                    if (hypot(d.x, d.y) > 16f) {
                                        moved = true
                                        job.cancel()
                                        holdProgress = 0f
                                    }
                                }
                                job.cancel()
                                holdProgress = 0f
                            }
                        }
                ) {
                    val lines = remember(textFile?.textPreview) {
                        (textFile?.textPreview ?: "Tippe im Dateimanager auf + Notiz, um Texte anzulegen.").lines()
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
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
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                } else {
                                    MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = (15f * settings.fontScale).sp,
                                        lineHeight = (22f * settings.fontScale).sp,
                                        color = Color(0xFFF3F6FC)
                                    )
                                }
                            )
                        }
                    }

                    if (holdProgress > 0.05f) {
                        HoldEditorRing(
                            progress = holdProgress,
                            label = "Bearbeiten",
                            modifier = Modifier.align(Alignment.Center)
                        )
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
    modifier: Modifier = Modifier
) {
    val curUp by rememberUpdatedState(onVerticalSwipeUp)
    val curDown by rememberUpdatedState(onVerticalSwipeDown)
    val curList by rememberUpdatedState(onTwoFingerList)
    val curInward by rememberUpdatedState(onEdgeInward)
    val curClose by rememberUpdatedState(onEdgeBackClose)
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
                            if (abs(totalDy) > 18f || (curExclude && abs(totalDx) > 18f)) {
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
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = Color.Black.copy(alpha = 0.75f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CircularProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier.size(44.dp),
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 4.dp
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White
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
    Column(
        modifier = Modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
            modifier = Modifier.size(56.dp)
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
