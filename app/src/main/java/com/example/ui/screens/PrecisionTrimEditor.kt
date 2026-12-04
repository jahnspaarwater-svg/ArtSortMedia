package com.example.ui.screens

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.FirstPage
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LastPage
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
    val gain: Float
)

data class VideoTrimOptions(
    val startMs: Long,
    val endMs: Long,
    val muteOutput: Boolean
)

/**
 * Simple & Ultra-Precise Audio / Video Studio Editor:
 * - Live embedded video preview OR live synced audio loop playback inside [inMs..outMs]
 * - Zoomable visual timeline (1x / 2x / 4x / 8x) with real WAV waveform or Video filmstrip frames
 * - Big tactile In / Out / Playhead draggable handles + 1-tap "In hier" / "Out hier"
 * - ±1s and ±0.1s (100ms) precision nudge buttons + "Ende prüfen (-2s)" shortcut
 * - Audio Fade-In / Fade-Out / Lautstärke-Boost; Video Mute-Export toggle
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

    // Video local player state
    var videoPlaying by remember(media.id) { mutableStateOf(false) }
    var videoViewRef by remember(media.id) { mutableStateOf<VideoView?>(null) }
    var videoMuteExport by remember(media.id) { mutableStateOf(false) }

    // Audio options
    var fadeInEnabled by remember(media.id) { mutableStateOf(false) }
    var fadeOutEnabled by remember(media.id) { mutableStateOf(false) }
    var audioGain by remember(media.id) { mutableFloatStateOf(1.0f) }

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
        }
    }

    // Sync Audio playhead & auto-loop within [inMs..outMs]
    val isAudioPlaying = isAudio && audioState.isPlaying
    LaunchedEffect(isAudio, audioState.positionMs, audioState.durationMs, isAudioPlaying, inMs, outMs) {
        if (isAudio) {
            if (audioState.durationMs > 500L && abs(audioState.durationMs - totalMs) > 400L) {
                totalMs = audioState.durationMs
                if (outMs > totalMs) outMs = totalMs
            }
            playheadMs = audioState.positionMs.coerceIn(0L, totalMs)
            if (isAudioPlaying && audioState.positionMs >= outMs - 60L) {
                onAudioSeek(inMs)
            }
        }
    }

    // Sync Video playhead & auto-loop within [inMs..outMs]
    LaunchedEffect(videoPlaying, isRealVideo, inMs, outMs, totalMs) {
        if (!isAudio && videoPlaying) {
            while (videoPlaying) {
                delay(50L)
                if (isRealVideo) {
                    val v = videoViewRef
                    val cur = runCatching { v?.currentPosition?.toLong() }.getOrNull() ?: playheadMs
                    if (cur >= outMs - 60L) {
                        runCatching { v?.seekTo(inMs.toInt()) }
                        playheadMs = inMs
                    } else {
                        playheadMs = cur.coerceIn(0L, totalMs)
                    }
                } else {
                    val next = playheadMs + 50L
                    playheadMs = if (next >= outMs) inMs else next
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
    val isCurrentlyPlaying = if (isAudio) isAudioPlaying else videoPlaying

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
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                        text = if (isAudio) "Audio-Schnitt-Studio" else "Video-Schnitt-Studio",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "${media.name} · Länge ${formatPreciseTime(clipDurationMs)}",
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
                        fadeInEnabled = false
                        fadeOutEnabled = false
                        audioGain = 1.0f
                        videoMuteExport = false
                        zoomLevel = 1f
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
                                    fadeInMs = if (fadeInEnabled) 500L else 0L,
                                    fadeOutMs = if (fadeOutEnabled) 500L else 0L,
                                    gain = audioGain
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
                    Text(if (isSaving) "…" else "Kopie", style = MaterialTheme.typography.labelLarge)
                }
            }

            // 2. LIVE VIDEO / AUDIO PREVIEW STAGE
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF070A12))
                    .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (isRealVideo) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                setVideoURI(Uri.parse(media.uriString))
                                setOnPreparedListener { mp ->
                                    if (mp.duration > 500) {
                                        totalMs = mp.duration.toLong()
                                        if (outMs > totalMs) outMs = totalMs
                                    }
                                    mp.setVolume(if (videoMuteExport) 0f else 1f, if (videoMuteExport) 0f else 1f)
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
                            alpha = 0.45f,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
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
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = formatPreciseTime(playheadMs),
                            style = MaterialTheme.typography.headlineMedium,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Ausschnitt: ${formatPreciseTime(inMs)} → ${formatPreciseTime(outMs)}",
                            style = MaterialTheme.typography.labelMedium,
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
                        .padding(10.dp)
                ) {
                    Text(
                        text = "${formatPreciseTime(playheadMs)} / ${formatPreciseTime(totalMs)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = JetBrainsMonoFamily,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }

                // Floating Clip Length Pill (top-right)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = accent.copy(alpha = 0.90f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                ) {
                    Text(
                        text = "✂ ${formatPreciseTime(clipDurationMs)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            // 3. TRANSPORT + 1-TAP "IN HIER" / "OUT HIER" + "ENDE -2s"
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
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("trim_set_in_here")
                ) {
                    Icon(Icons.Filled.FirstPage, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("In hier", style = MaterialTheme.typography.labelMedium)
                }

                // Play/Pause selection loop
                Surface(
                    onClick = { togglePreviewPlay() },
                    shape = CircleShape,
                    color = accent,
                    modifier = Modifier
                        .size(50.dp)
                        .testTag("trim_play_pause")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isCurrentlyPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isCurrentlyPlaying) "Pause" else "Abspielen",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                // Classic Studio shortcut: Preview last 2s before Out!
                OutlinedButton(
                    onClick = {
                        val previewPos = (outMs - 2000L).coerceAtLeast(inMs)
                        seekPreviewTo(previewPos)
                        if (!isCurrentlyPlaying) togglePreviewPlay()
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("trim_preview_end")
                ) {
                    Icon(Icons.Filled.Replay, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Ende", style = MaterialTheme.typography.labelMedium)
                }

                OutlinedButton(
                    onClick = {
                        val nextOut = playheadMs.coerceIn((inMs + 300L).coerceAtMost(totalMs), totalMs)
                        outMs = nextOut
                        activeMarker = 1
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("trim_set_out_here")
                ) {
                    Text("Out hier", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.width(3.dp))
                    Icon(Icons.Filled.LastPage, null, modifier = Modifier.size(16.dp))
                }
            }

            // 4. PRECISION ZOOMABLE WAVEFORM / FILMSTRIP TIMELINE
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF101523),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Zoom pills + Active Marker selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                        }
                        Text(
                            text = "Griffe oder Playhead ziehen",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    PrecisionTrimTimeline(
                        totalMs = totalMs,
                        inMs = inMs,
                        outMs = outMs,
                        playheadMs = playheadMs,
                        zoomLevel = zoomLevel,
                        accent = accent,
                        waveformBars = waveformBars,
                        filmstripFrames = filmstripFrames,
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
                        onPlayheadChanged = { next ->
                            seekPreviewTo(next)
                        }
                    )

                    // Active Marker Toggle (Start vs Ende) + Millisecond Nudge Steppers (-1s / -0.1s / +0.1s / +1s)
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

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            -1000L to "-1,0s",
                            -100L to "-0,1s",
                            100L to "+0,1s",
                            1000L to "+1,0s"
                        ).forEach { (delta, lbl) ->
                            Surface(
                                onClick = { nudgeActiveMarker(delta) },
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF1A2236),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.30f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .testTag("trim_nudge_$delta")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = lbl,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }

                    // 5. MEDIA-SPECIFIC STUDIO QUICK OPTIONS (Audio Fade & Gain / Video Mute Export)
                    if (isAudio) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = fadeInEnabled,
                                onClick = { fadeInEnabled = !fadeInEnabled },
                                label = { Text("Fade-In 0,5s", style = MaterialTheme.typography.labelSmall) }
                            )
                            FilterChip(
                                selected = fadeOutEnabled,
                                onClick = { fadeOutEnabled = !fadeOutEnabled },
                                label = { Text("Fade-Out 0,5s", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, null, tint = accent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Pegel ${(audioGain * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFamily,
                                color = Color.White,
                                modifier = Modifier.width(74.dp)
                            )
                            Slider(
                                value = audioGain,
                                onValueChange = { audioGain = it },
                                valueRange = 0.4f..1.6f,
                                colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(26.dp)
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            FilterChip(
                                selected = videoMuteExport,
                                onClick = { videoMuteExport = !videoMuteExport },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (videoMuteExport) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = if (videoMuteExport) "Ton wird entfernt" else "Originalton behalten",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                            Text(
                                text = "Verlustfreier MP4-Schnitt",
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
    onInChanged: (Long) -> Unit,
    onOutChanged: (Long) -> Unit,
    onPlayheadChanged: (Long) -> Unit
) {
    val curTotal by rememberUpdatedState(totalMs.coerceAtLeast(1000L))
    val curIn by rememberUpdatedState(inMs)
    val curOut by rememberUpdatedState(outMs)
    val curPlayhead by rememberUpdatedState(playheadMs)
    val curOnIn by rememberUpdatedState(onInChanged)
    val curOnOut by rememberUpdatedState(onOutChanged)
    val curOnPlayhead by rememberUpdatedState(onPlayheadChanged)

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
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val span = (curWinEnd - curWinStart).coerceAtLeast(1L).toFloat()
                    val inX = ((curIn - curWinStart) / span) * w
                    val outX = ((curOut - curWinStart) / span) * w

                    val hitTol = 44.dp.toPx()
                    val distIn = abs(down.position.x - inX)
                    val distOut = abs(down.position.x - outX)
                    // 0 = drag In handle, 1 = drag Out handle, 2 = scrub Playhead
                    val target = when {
                        distIn <= hitTol && distIn <= distOut -> 0
                        distOut <= hitTol -> 1
                        else -> 2
                    }

                    fun posToMs(px: Float): Long {
                        val frac = (px / w).coerceIn(0f, 1f)
                        return (curWinStart + (frac * span).toLong()).coerceIn(0L, curTotal)
                    }

                    if (target == 2) {
                        curOnPlayhead(posToMs(down.position.x))
                    }

                    while (true) {
                        val ev = awaitPointerEvent()
                        if (ev.changes.none { it.pressed }) break
                        val ch = ev.changes.firstOrNull() ?: continue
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
