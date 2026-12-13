package com.example.ui.screens

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.FirstPage
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LastPage
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.data.MediaFileEntity
import com.example.data.MediaType
import com.example.data.WavSynthGenerator
import com.example.media.AudioPlaybackState
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.sin

data class AudioTrimOptions(
    val startMs: Long,
    val endMs: Long,
    val fadeInMs: Long,
    val fadeOutMs: Long,
    val gain: Float,
    val normalize: Boolean = false,
    val reverse: Boolean = false,
    val speed: Float = 1.0f,
    val bassBoost: Float = 0.0f
)

data class VideoTrimOptions(
    val startMs: Long,
    val endMs: Long,
    val muteOutput: Boolean
)

/**
 * Audio- & Video-Schnitt-Studio Pro:
 * - Live embedded video preview (with preview speed 0.5x..2x) OR synced audio preview inside [inMs..outMs]
 * - Zoomable visual timeline (1x / 2x / 4x / 8x) with real WAV waveform or Video filmstrip frames + Quick Markers
 * - Big tactile In / Out / Playhead draggable handles + 1-tap "In hier" / "Out hier" + Loop toggle
 * - ±1.0s, ±0.1s, ±0.05s precision nudge + "An Playhead teilen (2 Kopien)"
 * - Audio Pro DSP: Adjustable Fade-In/Out (0..3s), Gain, Auto-Normalize, Reverse, Speed (0.5x..2x), Bass EQ
 * - Video Pro Tools: Standbild als JPG, Nur Tonspur (.m4a) extrahieren, Stumm-Export, Vorschau-Tempo
 */
@Composable
fun PrecisionTrimEditorPanel(
    media: MediaFileEntity,
    audioState: AudioPlaybackState,
    isSaving: Boolean,
    onAudioTogglePlay: () -> Unit,
    onAudioSeek: (Long) -> Unit,
    onSaveAudioTrim: (AudioTrimOptions) -> Unit,
    onSaveVideoTrim: (VideoTrimOptions) -> Unit,
    onSplitAtPlayhead: ((splitMs: Long) -> Unit)? = null,
    onExtractVideoSnapshot: ((timeMs: Long) -> Unit)? = null,
    onExtractVideoAudio: ((startMs: Long, endMs: Long) -> Unit)? = null,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isAudio = media.mediaType == MediaType.AUDIO
    val isRealVideo = !isAudio && !media.uriString.endsWith(".clip")
    val accent = MaterialTheme.colorScheme.primary

    var totalMs by remember(media.id) { mutableLongStateOf(media.durationMs.coerceAtLeast(3_000L)) }
    var inMs by remember(media.id) { mutableLongStateOf(0L) }
    var outMs by remember(media.id) { mutableLongStateOf(media.durationMs.coerceAtLeast(3_000L)) }
    var playheadMs by remember(media.id) { mutableLongStateOf(0L) }
    var activeMarker by remember(media.id) { mutableIntStateOf(0) } // 0 = Start (In), 1 = Ende (Out)
    var zoomLevel by remember(media.id) { mutableFloatStateOf(1f) } // 1f, 2f, 4f, 8f
    var loopSelection by remember(media.id) { mutableStateOf(true) }
    val markersMs = remember(media.id) { mutableStateListOf<Long>() }

    // Video local player state
    var videoPlaying by remember(media.id) { mutableStateOf(false) }
    var videoViewRef by remember(media.id) { mutableStateOf<VideoView?>(null) }
    var videoMpRef by remember(media.id) { mutableStateOf<MediaPlayer?>(null) }
    var videoMuteExport by remember(media.id) { mutableStateOf(false) }
    var videoPreviewSpeed by remember(media.id) { mutableFloatStateOf(1.0f) }

    // Audio Pro DSP options
    var audioFxTab by remember(media.id) { mutableIntStateOf(0) } // 0 = Pegel & Fades, 1 = Tempo & FX
    var fadeInMs by remember(media.id) { mutableLongStateOf(0L) }
    var fadeOutMs by remember(media.id) { mutableLongStateOf(0L) }
    var audioGain by remember(media.id) { mutableFloatStateOf(1.0f) }
    var audioNormalize by remember(media.id) { mutableStateOf(false) }
    var audioReverse by remember(media.id) { mutableStateOf(false) }
    var audioSpeed by remember(media.id) { mutableFloatStateOf(1.0f) }
    var audioBassBoost by remember(media.id) { mutableFloatStateOf(0.0f) }

    // Real Waveform (for Audio) or Filmstrip frames (for Video)
    var waveformBars by remember(media.id) { mutableStateOf<List<Float>>(emptyList()) }
    var filmstripFrames by remember(media.id) { mutableStateOf<List<Bitmap>>(emptyList()) }

    LaunchedEffect(media.id) {
        if (isAudio) {
            val extracted = withContext(Dispatchers.IO) {
                val uri = Uri.parse(media.uriString)
                val fromFile = if (uri.scheme == "file" && uri.path != null) {
                    WavSynthGenerator.extractWaveformAmplitudes(File(uri.path!!), 96)
                } else emptyList()
                if (fromFile.isNotEmpty()) fromFile
                else {
                    val seed = (media.id * 37L + media.name.hashCode()).toInt()
                    List(96) { i -> (0.22f + 0.72f * abs(sin((i * 0.41 + seed * 0.17).toFloat()))).coerceIn(0.12f, 1f) }
                }
            }
            waveformBars = extracted
        } else if (isRealVideo) {
            val frames = withContext(Dispatchers.IO) {
                val list = mutableListOf<Bitmap>()
                val retriever = MediaMetadataRetriever()
                runCatching {
                    retriever.setDataSource(context, Uri.parse(media.uriString))
                    val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                        ?: totalMs
                    if (dur > 500L) {
                        totalMs = dur
                        if (outMs > dur || outMs == media.durationMs.coerceAtLeast(3_000L)) outMs = dur
                    }
                    val count = 8
                    for (i in 0 until count) {
                        val tUs = ((dur * i) / count) * 1000L
                        val bmp = retriever.getFrameAtTime(tUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        if (bmp != null) {
                            val scaled = Bitmap.createScaledBitmap(bmp, 96, 64, true)
                            if (scaled !== bmp) bmp.recycle()
                            list.add(scaled)
                        }
                    }
                }
                runCatching { retriever.release() }
                list
            }
            filmstripFrames = frames
        }
    }

    DisposableEffect(media.id) {
        onDispose {
            filmstripFrames.forEach { runCatching { it.recycle() } }
            runCatching { videoViewRef?.stopPlayback() }
            videoMpRef = null
        }
    }

    // Apply live Video preview speed / mute when changed
    LaunchedEffect(videoPreviewSpeed, videoMuteExport, videoMpRef) {
        val mp = videoMpRef ?: return@LaunchedEffect
        runCatching {
            val vol = if (videoMuteExport) 0f else 1f
            mp.setVolume(vol, vol)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                mp.playbackParams = mp.playbackParams.setSpeed(videoPreviewSpeed)
            }
        }
    }

    // Sync Audio playhead & optional loop within [inMs..outMs]
    val isAudioPlaying = isAudio && audioState.isPlaying
    LaunchedEffect(isAudio, audioState.positionMs, audioState.durationMs, isAudioPlaying, inMs, outMs, loopSelection) {
        if (isAudio) {
            if (audioState.durationMs > 500L && abs(audioState.durationMs - totalMs) > 400L) {
                totalMs = audioState.durationMs
                if (outMs > totalMs) outMs = totalMs
            }
            playheadMs = audioState.positionMs.coerceIn(0L, totalMs)
            if (isAudioPlaying && audioState.positionMs >= outMs - 60L) {
                if (loopSelection) onAudioSeek(inMs) else onAudioTogglePlay()
            }
        }
    }

    // Sync Video playhead & optional loop within [inMs..outMs]
    LaunchedEffect(videoPlaying, isRealVideo, inMs, outMs, totalMs, loopSelection, videoPreviewSpeed) {
        if (!isAudio && videoPlaying) {
            while (videoPlaying) {
                delay(50L)
                if (isRealVideo) {
                    val v = videoViewRef
                    val cur = runCatching { v?.currentPosition?.toLong() }.getOrNull() ?: playheadMs
                    if (cur >= outMs - 60L) {
                        if (loopSelection) {
                            runCatching { v?.seekTo(inMs.toInt()) }
                            playheadMs = inMs
                        } else {
                            videoPlaying = false
                            runCatching { v?.pause() }
                        }
                    } else {
                        playheadMs = cur.coerceIn(0L, totalMs)
                    }
                } else {
                    val next = playheadMs + (50L * videoPreviewSpeed).toLong()
                    if (next >= outMs) {
                        if (loopSelection) playheadMs = inMs else videoPlaying = false
                    } else {
                        playheadMs = next
                    }
                }
            }
        }
    }

    fun seekPreviewTo(ms: Long) {
        val clamped = ms.coerceIn(0L, totalMs)
        playheadMs = clamped
        if (isAudio) {
            onAudioSeek(clamped)
        } else if (isRealVideo) {
            runCatching { videoViewRef?.seekTo(clamped.toInt()) }
        }
    }

    fun togglePreviewPlay() {
        if (isAudio) {
            if (!audioState.isPlaying && (playheadMs < inMs || playheadMs >= outMs - 100L)) {
                onAudioSeek(inMs)
            }
            onAudioTogglePlay()
        } else {
            if (!videoPlaying && (playheadMs < inMs || playheadMs >= outMs - 100L)) {
                seekPreviewTo(inMs)
            }
            videoPlaying = !videoPlaying
            if (isRealVideo) {
                runCatching {
                    if (videoPlaying) videoViewRef?.start() else videoViewRef?.pause()
                }
            }
        }
    }

    fun nudgeActiveMarker(deltaMs: Long) {
        val minGap = 300L
        if (activeMarker == 0) {
            val nextIn = (inMs + deltaMs).coerceIn(0L, (outMs - minGap).coerceAtLeast(0L))
            inMs = nextIn
            seekPreviewTo(nextIn)
        } else {
            val nextOut = (outMs + deltaMs).coerceIn((inMs + minGap).coerceAtMost(totalMs), totalMs)
            outMs = nextOut
            seekPreviewTo(nextOut)
        }
    }

    val clipDurationMs = (outMs - inMs).coerceAtLeast(0L)
    val effectiveDurationMs = if (isAudio) (clipDurationMs / audioSpeed).toLong().coerceAtLeast(100L) else clipDurationMs
    val isCurrentlyPlaying = if (isAudio) isAudioPlaying else videoPlaying
    val canSplitHere = playheadMs > inMs + 350L && playheadMs < outMs - 350L

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("precision_trim_editor"),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. HEADER BAR
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("trim_editor_close")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Schließen", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isAudio) "Audio-Studio Pro" else "Video-Studio Pro",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "${media.name} · ${formatPreciseTime(effectiveDurationMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontFamily = JetBrainsMonoFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = {
                        inMs = 0L
                        outMs = totalMs
                        fadeInMs = 0L
                        fadeOutMs = 0L
                        audioGain = 1.0f
                        audioNormalize = false
                        audioReverse = false
                        audioSpeed = 1.0f
                        audioBassBoost = 0.0f
                        videoMuteExport = false
                        videoPreviewSpeed = 1.0f
                        zoomLevel = 1f
                        markersMs.clear()
                        seekPreviewTo(0L)
                    },
                    modifier = Modifier.testTag("trim_editor_reset")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Zurücksetzen", tint = Color.White)
                }
                Button(
                    onClick = {
                        if (isAudio) {
                            onSaveAudioTrim(
                                AudioTrimOptions(
                                    startMs = inMs,
                                    endMs = outMs,
                                    fadeInMs = fadeInMs,
                                    fadeOutMs = fadeOutMs,
                                    gain = audioGain,
                                    normalize = audioNormalize,
                                    reverse = audioReverse,
                                    speed = audioSpeed,
                                    bassBoost = audioBassBoost
                                )
                            )
                        } else {
                            onSaveVideoTrim(
                                VideoTrimOptions(
                                    startMs = inMs,
                                    endMs = outMs,
                                    muteOutput = videoMuteExport
                                )
                            )
                        }
                    },
                    enabled = !isSaving && clipDurationMs >= 300L,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("trim_editor_save")
                ) {
                    Icon(Icons.Filled.ContentCut, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(if (isSaving) "…" else "Speichern", style = MaterialTheme.typography.labelLarge)
                }
            }

            // 2. LIVE VIDEO / AUDIO PREVIEW STAGE
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF070A12))
                    .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (isRealVideo) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                setVideoURI(Uri.parse(media.uriString))
                                setOnPreparedListener { mp ->
                                    videoMpRef = mp
                                    if (mp.duration > 500) {
                                        totalMs = mp.duration.toLong()
                                        if (outMs > totalMs) outMs = totalMs
                                    }
                                    mp.setVolume(if (videoMuteExport) 0f else 1f, if (videoMuteExport) 0f else 1f)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                        runCatching { mp.playbackParams = mp.playbackParams.setSpeed(videoPreviewSpeed) }
                                    }
                                    seekTo(inMs.toInt())
                                    if (videoPlaying) start()
                                }
                                videoViewRef = this
                            }
                        },
                        update = { view ->
                            if (videoPlaying && !view.isPlaying) runCatching { view.start() }
                            else if (!videoPlaying && view.isPlaying) runCatching { view.pause() }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    val thumb = media.previewUriString
                    if (thumb != null) {
                        AsyncImage(
                            model = Uri.parse(thumb),
                            contentDescription = media.name,
                            contentScale = ContentScale.Crop,
                            alpha = 0.42f,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.20f))
                                .border(1.5.dp, accent, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isAudio) {
                                    if (isCurrentlyPlaying) Icons.Filled.GraphicEq else Icons.Filled.MusicNote
                                } else Icons.Filled.Videocam,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = formatPreciseTime(playheadMs),
                            style = MaterialTheme.typography.headlineSmall,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        val fxTags = buildList {
                            if (isAudio) {
                                if (audioNormalize) add("NORM")
                                if (audioReverse) add("REV")
                                if (abs(audioSpeed - 1f) > 0.02f) add("${audioSpeed}×")
                                if (abs(audioBassBoost) > 0.05f) add("Bass ${(audioBassBoost * 100).toInt()}%")
                            }
                        }
                        Text(
                            text = if (fxTags.isNotEmpty()) fxTags.joinToString(" · ")
                            else "Ausschnitt: ${formatPreciseTime(inMs)} → ${formatPreciseTime(outMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = accent
                        )
                    }
                }

                // Floating Timecode Pill (top-left)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Text(
                        text = "${formatPreciseTime(playheadMs)} / ${formatPreciseTime(totalMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFamily,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }

                // Floating Clip Length Pill (top-right)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = accent.copy(alpha = 0.90f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    Text(
                        text = "✂ ${formatPreciseTime(effectiveDurationMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            // 3. TRANSPORT + "IN HIER" + PLAY + LOOP + "ENDE -2s" + "OUT HIER"
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                OutlinedButton(
                    onClick = {
                        val nextIn = playheadMs.coerceIn(0L, (outMs - 300L).coerceAtLeast(0L))
                        inMs = nextIn
                        activeMarker = 0
                    },
                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("trim_set_in_here")
                ) {
                    Icon(Icons.Filled.FirstPage, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("Start", style = MaterialTheme.typography.labelMedium)
                }

                // Loop toggle
                Surface(
                    onClick = { loopSelection = !loopSelection },
                    shape = CircleShape,
                    color = if (loopSelection) accent.copy(alpha = 0.22f) else Color(0xFF151C2C),
                    border = BorderStroke(1.dp, if (loopSelection) accent else Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier.size(40.dp).testTag("trim_loop_toggle")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Filled.Loop,
                            contentDescription = "Loop umschalten",
                            tint = if (loopSelection) accent else Color.White.copy(alpha = 0.55f),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                // Play/Pause selection
                Surface(
                    onClick = { togglePreviewPlay() },
                    shape = CircleShape,
                    color = accent,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("trim_play_pause")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isCurrentlyPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isCurrentlyPlaying) "Pause" else "Abspielen",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                // Preview last 2s before Out
                OutlinedButton(
                    onClick = {
                        val previewPos = (outMs - 2000L).coerceAtLeast(inMs)
                        seekPreviewTo(previewPos)
                        if (!isCurrentlyPlaying) togglePreviewPlay()
                    },
                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("trim_preview_end")
                ) {
                    Icon(Icons.Filled.Replay, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("-2s", style = MaterialTheme.typography.labelMedium)
                }

                OutlinedButton(
                    onClick = {
                        val nextOut = playheadMs.coerceIn((inMs + 300L).coerceAtMost(totalMs), totalMs)
                        outMs = nextOut
                        activeMarker = 1
                    },
                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("trim_set_out_here")
                ) {
                    Text("Ende", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.width(2.dp))
                    Icon(Icons.Filled.LastPage, null, modifier = Modifier.size(15.dp))
                }
            }

            // 4. PRECISION TIMELINE + MARKERS + PRO DSP / VIDEO TOOLS DOCK
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF101523),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .padding(11.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Zoom pills + Marker add + Split-at-Playhead
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(1f to "1×", 2f to "2×", 4f to "4×", 8f to "8×").forEach { (z, lbl) ->
                            val sel = zoomLevel == z
                            Surface(
                                onClick = { zoomLevel = z },
                                shape = RoundedCornerShape(8.dp),
                                color = if (sel) accent else Color.White.copy(alpha = 0.08f)
                            ) {
                                Text(
                                    text = lbl,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (sel) MaterialTheme.colorScheme.onPrimary else Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        // Quick Chapter Marker at Playhead
                        Surface(
                            onClick = {
                                if (markersMs.none { abs(it - playheadMs) < 250L }) {
                                    markersMs.add(playheadMs)
                                    markersMs.sort()
                                }
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF1B2438),
                            border = BorderStroke(1.dp, Color(0xFFFBBF24).copy(alpha = 0.5f)),
                            modifier = Modifier.testTag("trim_add_marker")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.BookmarkAdd, null, tint = Color(0xFFFBBF24), modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("Marker", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFBBF24))
                            }
                        }

                        // Split into 2 clips at Playhead
                        if (onSplitAtPlayhead != null) {
                            Surface(
                                onClick = { if (canSplitHere && !isSaving) onSplitAtPlayhead(playheadMs) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (canSplitHere) Color(0xFF1A2838) else Color(0xFF131926),
                                border = BorderStroke(
                                    1.dp,
                                    if (canSplitHere) Color(0xFF38BDF8).copy(alpha = 0.65f) else Color.White.copy(alpha = 0.1f)
                                ),
                                modifier = Modifier.testTag("trim_split_playhead")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Filled.CallSplit,
                                        null,
                                        tint = if (canSplitHere) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.35f),
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        "In 2 teilen",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (canSplitHere) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.35f)
                                    )
                                }
                            }
                        }
                    }

                    // Guided Tip + 1-Tap Quick-Trim Presets
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Filled.Lightbulb, null, tint = Color(0xFFFBBF24), modifier = Modifier.size(13.dp))
                        Text(
                            text = "Griffe = Kürzen · 2 Finger = Zoom · Lang = Marker",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF94A3B8)
                        )
                        Spacer(Modifier.width(4.dp))
                        listOf(
                            "Alles" to { inMs = 0L; outMs = totalMs; seekPreviewTo(0L) },
                            "10s" to { val s = playheadMs.coerceIn(0L, (totalMs - 1000L).coerceAtLeast(0L)); inMs = s; outMs = (s + 10_000L).coerceAtMost(totalMs); seekPreviewTo(s) },
                            "30s" to { val s = playheadMs.coerceIn(0L, (totalMs - 1000L).coerceAtLeast(0L)); inMs = s; outMs = (s + 30_000L).coerceAtMost(totalMs); seekPreviewTo(s) },
                            "Mitte" to { val mid = totalMs / 2L; val half = minOf(5_000L, totalMs / 4L); inMs = (mid - half).coerceAtLeast(0L); outMs = (mid + half).coerceAtMost(totalMs); seekPreviewTo(inMs) }
                        ).forEach { (presetLabel, applyPreset) ->
                            Surface(
                                onClick = applyPreset,
                                shape = RoundedCornerShape(7.dp),
                                color = Color(0xFF19243A),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.28f))
                            ) {
                                Text(
                                    text = presetLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFE2E8F0),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    // Interactive Timeline with Markers, 2-Finger Pinch-Zoom, Double-Tap Zoom & Long-Press Marker
                    PrecisionTrimTimeline(
                        totalMs = totalMs,
                        inMs = inMs,
                        outMs = outMs,
                        playheadMs = playheadMs,
                        zoomLevel = zoomLevel,
                        accent = accent,
                        waveformBars = waveformBars,
                        filmstripFrames = filmstripFrames,
                        markersMs = markersMs,
                        onInChanged = { next ->
                            inMs = next
                            activeMarker = 0
                            seekPreviewTo(next)
                        },
                        onOutChanged = { next ->
                            outMs = next
                            activeMarker = 1
                            seekPreviewTo(next)
                        },
                        onPlayheadChanged = { next -> seekPreviewTo(next) },
                        onZoomChanged = { nextZoom -> zoomLevel = nextZoom.coerceIn(1f, 8f) },
                        onLongPressMarker = { markerMs ->
                            if (markersMs.none { abs(it - markerMs) < 250L }) {
                                markersMs.add(markerMs)
                                markersMs.sort()
                            }
                            seekPreviewTo(markerMs)
                        }
                    )

                    // Quick Jump Marker Chips (when markers exist)
                    if (markersMs.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            markersMs.forEachIndexed { idx, mMs ->
                                Surface(
                                    onClick = { seekPreviewTo(mMs) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFF241E12),
                                    border = BorderStroke(1.dp, Color(0xFFFBBF24).copy(alpha = 0.55f))
                                ) {
                                    Text(
                                        text = "M${idx + 1} ${formatPreciseTime(mMs)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMonoFamily,
                                        color = Color(0xFFFBBF24),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Surface(
                                onClick = { markersMs.clear() },
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White.copy(alpha = 0.06f)
                            ) {
                                Text(
                                    "× Alle",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.65f),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    // Active Marker Toggle (Start vs Ende)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MarkerSelectPill(
                            label = "START (IN)",
                            timeText = formatPreciseTime(inMs),
                            selected = activeMarker == 0,
                            accent = accent,
                            onClick = {
                                activeMarker = 0
                                seekPreviewTo(inMs)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("trim_select_in")
                        )
                        MarkerSelectPill(
                            label = "ENDE (OUT)",
                            timeText = formatPreciseTime(outMs),
                            selected = activeMarker == 1,
                            accent = accent,
                            onClick = {
                                activeMarker = 1
                                seekPreviewTo(outMs)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("trim_select_out")
                        )
                    }

                    // Frame-Precision Nudge Steppers (-1s / -0.1s / -0.05s / +0.05s / +0.1s / +1s)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        listOf(
                            -1000L to "-1s",
                            -100L to "-0,1s",
                            -50L to "-50ms",
                            50L to "+50ms",
                            100L to "+0,1s",
                            1000L to "+1s"
                        ).forEach { (delta, lbl) ->
                            Surface(
                                onClick = { nudgeActiveMarker(delta) },
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF1A2236),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .testTag("trim_nudge_$delta")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = lbl,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // 5. MEDIA-SPECIFIC PRO STUDIO OPTIONS
                    if (isAudio) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = audioFxTab == 0,
                                onClick = { audioFxTab = 0 },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.VolumeUp, null, modifier = Modifier.size(15.dp)) },
                                label = { Text("Pegel & Fades", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = audioFxTab == 1,
                                onClick = { audioFxTab = 1 },
                                leadingIcon = { Icon(Icons.Filled.Tune, null, modifier = Modifier.size(15.dp)) },
                                label = { Text("Tempo, Bass & FX", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (audioFxTab == 0) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                TrimOptionSlider(
                                    label = "Pegel",
                                    valueText = "${(audioGain * 100).toInt()}%",
                                    value = audioGain,
                                    range = 0.3f..1.8f,
                                    accent = accent,
                                    onValueChange = { audioGain = it }
                                )
                                TrimOptionSlider(
                                    label = "Fade-In",
                                    valueText = String.format("%.1fs", fadeInMs / 1000.0),
                                    value = fadeInMs.toFloat(),
                                    range = 0f..3000f,
                                    accent = accent,
                                    onValueChange = { fadeInMs = ((it / 100f).toInt() * 100L) }
                                )
                                TrimOptionSlider(
                                    label = "Fade-Out",
                                    valueText = String.format("%.1fs", fadeOutMs / 1000.0),
                                    value = fadeOutMs.toFloat(),
                                    range = 0f..3000f,
                                    accent = accent,
                                    onValueChange = { fadeOutMs = ((it / 100f).toInt() * 100L) }
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FilterChip(
                                        selected = audioNormalize,
                                        onClick = { audioNormalize = !audioNormalize },
                                        leadingIcon = { Icon(Icons.Filled.GraphicEq, null, modifier = Modifier.size(15.dp)) },
                                        label = { Text("Auto-Normalisieren", style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("audio_normalize_chip")
                                    )
                                    FilterChip(
                                        selected = audioReverse,
                                        onClick = { audioReverse = !audioReverse },
                                        leadingIcon = { Icon(Icons.Filled.SwapHoriz, null, modifier = Modifier.size(15.dp)) },
                                        label = { Text("Rückwärts", style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("audio_reverse_chip")
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.Speed, null, tint = accent, modifier = Modifier.size(15.dp))
                                    Text("Tempo:", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                    listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { sp ->
                                        val sel = abs(audioSpeed - sp) < 0.02f
                                        Surface(
                                            onClick = { audioSpeed = sp },
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (sel) accent else Color(0xFF1A2236)
                                        ) {
                                            Text(
                                                text = "${sp}×",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.Bold,
                                                color = if (sel) MaterialTheme.colorScheme.onPrimary else Color.White,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                                TrimOptionSlider(
                                    label = "Bass EQ",
                                    valueText = "${if (audioBassBoost >= 0) "+" else ""}${(audioBassBoost * 100).toInt()}%",
                                    value = audioBassBoost,
                                    range = -1.0f..1.0f,
                                    accent = accent,
                                    onValueChange = { audioBassBoost = it }
                                )
                            }
                        }
                    } else {
                        // VIDEO PRO TOOLS
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = videoMuteExport,
                                    onClick = { videoMuteExport = !videoMuteExport },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (videoMuteExport) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = if (videoMuteExport) "Stumm" else "Mit Ton",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                )

                                if (onExtractVideoSnapshot != null) {
                                    Surface(
                                        onClick = { if (!isSaving) onExtractVideoSnapshot(playheadMs) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFF152536),
                                        border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.55f)),
                                        modifier = Modifier.testTag("video_snapshot_btn")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Filled.CameraAlt, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Standbild JPG", style = MaterialTheme.typography.labelSmall, color = Color(0xFF38BDF8))
                                        }
                                    }
                                }

                                if (onExtractVideoAudio != null && isRealVideo) {
                                    Surface(
                                        onClick = { if (!isSaving) onExtractVideoAudio(inMs, outMs) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFF122723),
                                        border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.55f)),
                                        modifier = Modifier.testTag("video_extract_audio_btn")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Filled.AudioFile, null, tint = Color(0xFF34D399), modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Ton .m4a", style = MaterialTheme.typography.labelSmall, color = Color(0xFF34D399))
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.Speed, null, tint = accent, modifier = Modifier.size(15.dp))
                                    Text("Vorschau:", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                    listOf(0.5f, 1.0f, 1.5f, 2.0f).forEach { sp ->
                                        val sel = abs(videoPreviewSpeed - sp) < 0.02f
                                        Surface(
                                            onClick = { videoPreviewSpeed = sp },
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (sel) accent else Color(0xFF1A2236)
                                        ) {
                                            Text(
                                                text = "${sp}×",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.Bold,
                                                color = if (sel) MaterialTheme.colorScheme.onPrimary else Color.White,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "Verlustfrei MP4",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrimOptionSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier.width(62.dp)
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
            modifier = Modifier
                .weight(1f)
                .height(26.dp)
        )
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = JetBrainsMonoFamily,
            color = accent,
            modifier = Modifier.width(46.dp)
        )
    }
}

@Composable
private fun MarkerSelectPill(
    label: String,
    timeText: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accent.copy(alpha = 0.22f) else Color(0xFF151C2C),
        border = BorderStroke(
            width = if (selected) 1.6.dp else 1.dp,
            color = if (selected) accent else Color.White.copy(alpha = 0.12f)
        ),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = timeText,
                style = MaterialTheme.typography.labelLarge,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

/**
 * Interactive Zoomable Visual Timeline with Waveform / Filmstrip, draggable In/Out handles, and Playhead.
 */
@Composable
private fun PrecisionTrimTimeline(
    totalMs: Long,
    inMs: Long,
    outMs: Long,
    playheadMs: Long,
    zoomLevel: Float,
    accent: Color,
    waveformBars: List<Float>,
    filmstripFrames: List<Bitmap>,
    markersMs: List<Long>,
    onInChanged: (Long) -> Unit,
    onOutChanged: (Long) -> Unit,
    onPlayheadChanged: (Long) -> Unit,
    onZoomChanged: (Float) -> Unit = {},
    onLongPressMarker: (Long) -> Unit = {}
) {
    val haptic = LocalHapticFeedback.current
    val curTotal by rememberUpdatedState(totalMs.coerceAtLeast(1000L))
    val curIn by rememberUpdatedState(inMs)
    val curOut by rememberUpdatedState(outMs)
    val curPlayhead by rememberUpdatedState(playheadMs)
    val curZoom by rememberUpdatedState(zoomLevel)
    val curOnIn by rememberUpdatedState(onInChanged)
    val curOnOut by rememberUpdatedState(onOutChanged)
    val curOnPlayhead by rememberUpdatedState(onPlayheadChanged)
    val curOnZoom by rememberUpdatedState(onZoomChanged)
    val curOnLongPressMarker by rememberUpdatedState(onLongPressMarker)

    // Compute visible window [windowStartMs .. windowEndMs] centered around active playhead when zoomed
    val windowDurationMs = (curTotal / zoomLevel.coerceAtLeast(1f)).toLong().coerceAtLeast(1000L)
    val halfWin = windowDurationMs / 2L
    val windowStartMs = if (zoomLevel <= 1.01f) 0L
    else (curPlayhead - halfWin).coerceIn(0L, (curTotal - windowDurationMs).coerceAtLeast(0L))
    val windowEndMs = (windowStartMs + windowDurationMs).coerceAtMost(curTotal)

    val curWinStart by rememberUpdatedState(windowStartMs)
    val curWinEnd by rememberUpdatedState(windowEndMs)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(78.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF080C15))
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
            .pointerInput(Unit) {
                var lastTapTime = 0L
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downPos = down.position
                    val downTime = System.currentTimeMillis()
                    val slop = viewConfiguration.touchSlop
                    val longPressMs = 400L

                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val span = (curWinEnd - curWinStart).coerceAtLeast(1L).toFloat()
                    val inX = ((curIn - curWinStart) / span) * w
                    val outX = ((curOut - curWinStart) / span) * w

                    val hitTol = 44.dp.toPx()
                    val distIn = abs(downPos.x - inX)
                    val distOut = abs(downPos.x - outX)
                    // 0 = drag In handle, 1 = drag Out handle, 2 = scrub Playhead
                    val target = when {
                        distIn <= hitTol && distIn <= distOut -> 0
                        distOut <= hitTol -> 1
                        else -> 2
                    }

                    fun posToMs(px: Float): Long {
                        val curSpan = (curWinEnd - curWinStart).coerceAtLeast(1L).toFloat()
                        val frac = (px / w).coerceIn(0f, 1f)
                        return (curWinStart + (frac * curSpan).toLong()).coerceIn(0L, curTotal)
                    }

                    // 0 = pending, 1 = 1-finger drag/trim, 2 = 2-finger pinch/scroll, 3 = long-pressed
                    var mode = 0

                    while (true) {
                        val elapsed = System.currentTimeMillis() - downTime
                        val ev = if (mode == 0 && target == 2 && elapsed < longPressMs) {
                            withTimeoutOrNull(longPressMs - elapsed) { awaitPointerEvent() }
                        } else {
                            awaitPointerEvent()
                        }

                        if (ev == null) {
                            // Long press on timeline -> drop a chapter marker with haptic feedback!
                            mode = 3
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            curOnLongPressMarker(posToMs(downPos.x))
                            continue
                        }

                        val pressed = ev.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        if (pressed.size >= 2) {
                            mode = 2
                            val z = ev.calculateZoom()
                            val p = ev.calculatePan()
                            if (abs(z - 1f) > 0.008f) {
                                curOnZoom((curZoom * z).coerceIn(1f, 8f))
                            }
                            if (abs(p.x) > 1f && curZoom > 1.05f) {
                                val curSpan = (curWinEnd - curWinStart).coerceAtLeast(1L).toFloat()
                                val deltaMs = (-p.x / w * curSpan).toLong()
                                curOnPlayhead((curPlayhead + deltaMs).coerceIn(0L, curTotal))
                            }
                            ev.changes.forEach { it.consume() }
                        } else {
                            val ch = pressed.first()
                            if (mode == 2 || mode == 3) {
                                ch.consume()
                            } else {
                                if (mode == 0 && (target != 2 || abs(ch.position.x - downPos.x) > slop)) {
                                    mode = 1
                                }
                                if (mode == 1) {
                                    ch.consume()
                                    val ms = posToMs(ch.position.x)
                                    when (target) {
                                        0 -> curOnIn(ms.coerceIn(0L, (curOut - 300L).coerceAtLeast(0L)))
                                        1 -> curOnOut(ms.coerceIn((curIn + 300L).coerceAtMost(curTotal), curTotal))
                                        else -> curOnPlayhead(ms)
                                    }
                                }
                            }
                        }
                    }

                    if (mode == 0 && target == 2) {
                        val now = System.currentTimeMillis()
                        if (now - lastTapTime <= 280L) {
                            lastTapTime = 0L
                            curOnPlayhead(posToMs(downPos.x))
                            curOnZoom(if (curZoom > 1.5f) 1f else 4f)
                        } else {
                            lastTapTime = now
                            curOnPlayhead(posToMs(downPos.x))
                        }
                    }
                }
            }
            .testTag("precision_trim_timeline")
    ) {
        // Optional Video Filmstrip Background
        if (filmstripFrames.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxSize()) {
                filmstripFrames.forEach { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }

        // Waveform / Brackets / Dimmed Outside / Handles / Playhead Canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val span = (windowEndMs - windowStartMs).coerceAtLeast(1L).toFloat()

            fun msToX(ms: Long): Float = (((ms - windowStartMs) / span) * w).coerceIn(0f, w)

            val inX = msToX(inMs)
            val outX = msToX(outMs)
            val playX = msToX(playheadMs)

            // Draw real Audio Waveform Bars (or subtle ruler ticks for Video)
            if (waveformBars.isNotEmpty()) {
                val count = waveformBars.size
                val barW = (w / count).coerceAtLeast(2f)
                for (i in 0 until count) {
                    val barTimeMs = (curTotal * i) / count
                    if (barTimeMs < windowStartMs || barTimeMs > windowEndMs) continue
                    val x = msToX(barTimeMs)
                    val amp = waveformBars[i]
                    val barH = (h * 0.70f * amp).coerceAtLeast(6f)
                    val y = (h - barH) / 2f
                    val inside = barTimeMs in inMs..outMs
                    drawRoundRect(
                        color = if (inside) accent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.22f),
                        topLeft = Offset(x, y),
                        size = Size((barW * 0.72f).coerceAtLeast(2f), barH),
                        cornerRadius = CornerRadius(3f, 3f)
                    )
                }
            } else {
                // Ruler ticks
                val ticks = 24
                for (i in 1 until ticks) {
                    val x = (w * i) / ticks
                    val tickH = if (i % 4 == 0) 14f else 7f
                    drawLine(
                        color = Color.White.copy(alpha = 0.35f),
                        start = Offset(x, 0f),
                        end = Offset(x, tickH),
                        strokeWidth = 1.5f
                    )
                }
            }

            // Dimmed outside regions (< In and > Out)
            if (inX > 0f) {
                drawRect(
                    color = Color.Black.copy(alpha = 0.62f),
                    topLeft = Offset.Zero,
                    size = Size(inX, h)
                )
            }
            if (outX < w) {
                drawRect(
                    color = Color.Black.copy(alpha = 0.62f),
                    topLeft = Offset(outX, 0f),
                    size = Size(w - outX, h)
                )
            }

            // Active selection top & bottom rails
            drawRect(
                color = accent,
                topLeft = Offset(inX, 0f),
                size = Size((outX - inX).coerceAtLeast(2f), 4.dp.toPx())
            )
            drawRect(
                color = accent,
                topLeft = Offset(inX, h - 4.dp.toPx()),
                size = Size((outX - inX).coerceAtLeast(2f), 4.dp.toPx())
            )

            // Tactile Left (In) Handle
            val handleW = 14.dp.toPx()
            drawRoundRect(
                color = accent,
                topLeft = Offset((inX - handleW / 2f).coerceIn(0f, w - handleW), 0f),
                size = Size(handleW, h),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
            )
            drawLine(
                color = Color.Black,
                start = Offset((inX).coerceIn(handleW / 2f, w - handleW / 2f), h * 0.30f),
                end = Offset((inX).coerceIn(handleW / 2f, w - handleW / 2f), h * 0.70f),
                strokeWidth = 2.5.dp.toPx()
            )

            // Tactile Right (Out) Handle
            drawRoundRect(
                color = accent,
                topLeft = Offset((outX - handleW / 2f).coerceIn(0f, w - handleW), 0f),
                size = Size(handleW, h),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
            )
            drawLine(
                color = Color.Black,
                start = Offset((outX).coerceIn(handleW / 2f, w - handleW / 2f), h * 0.30f),
                end = Offset((outX).coerceIn(handleW / 2f, w - handleW / 2f), h * 0.70f),
                strokeWidth = 2.5.dp.toPx()
            )

            // Chapter / Quick-Jump Markers
            markersMs.forEach { mMs ->
                if (mMs in windowStartMs..windowEndMs) {
                    val mx = msToX(mMs)
                    drawLine(
                        color = Color(0xFFFBBF24),
                        start = Offset(mx, 0f),
                        end = Offset(mx, h),
                        strokeWidth = 2.dp.toPx()
                    )
                    drawCircle(
                        color = Color(0xFFFBBF24),
                        radius = 4.dp.toPx(),
                        center = Offset(mx, h - 6.dp.toPx())
                    )
                }
            }

            // Live Playhead Needle
            drawLine(
                color = Color.White,
                start = Offset(playX, 0f),
                end = Offset(playX, h),
                strokeWidth = 2.4.dp.toPx()
            )
            drawCircle(
                color = Color.White,
                radius = 5.dp.toPx(),
                center = Offset(playX, 6.dp.toPx())
            )
        }
    }
}

private fun formatPreciseTime(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val mins = (safe / 60_000L).toInt()
    val secs = ((safe % 60_000L) / 1000L).toInt()
    val tenths = ((safe % 1000L) / 100L).toInt()
    return String.format("%02d:%02d.%d", mins, secs, tenths)
}
