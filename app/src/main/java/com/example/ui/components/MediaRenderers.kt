package com.example.ui.components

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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.data.CollectionKind
import com.example.data.MediaFileEntity
import com.example.data.MediaType
import com.example.media.AudioPlaybackState
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.AccentCoral
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin

fun mediaTypeColor(type: MediaType): Color = when (type) {
    MediaType.IMAGE -> AccentCyan
    MediaType.VIDEO -> AccentCoral
    MediaType.AUDIO -> AccentEmerald
    MediaType.TEXT -> AccentAmber
}

fun mediaTypeIcon(type: MediaType): ImageVector = when (type) {
    MediaType.IMAGE -> Icons.Filled.Image
    MediaType.VIDEO -> Icons.Filled.Videocam
    MediaType.AUDIO -> Icons.Filled.AudioFile
    MediaType.TEXT -> Icons.Filled.Description
}

fun collectionIcon(iconKey: String, kind: CollectionKind): ImageVector = when (iconKey) {
    "heart" -> Icons.Filled.Favorite
    "star" -> Icons.Filled.Star
    "music" -> Icons.Filled.MusicNote
    "movie" -> Icons.Filled.Movie
    "photo" -> Icons.Filled.Image
    "notes" -> Icons.Filled.Description
    "archive" -> Icons.Filled.Archive
    "bolt" -> Icons.Filled.Bolt
    "playlist" -> Icons.AutoMirrored.Filled.QueueMusic
    "folder" -> Icons.Filled.Folder
    else -> if (kind == CollectionKind.PLAYLIST) Icons.AutoMirrored.Filled.QueueMusic else Icons.Filled.Folder
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format("%.1f GB", gb)
        mb >= 1.0 -> String.format("%.1f MB", mb)
        kb >= 1.0 -> String.format("%.0f KB", kb)
        else -> "$bytes B"
    }
}

fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = (ms / 1000L).toInt()
    val min = totalSec / 60
    val sec = totalSec % 60
    return String.format("%d:%02d", min, sec)
}

fun formatDurationMs(ms: Long): String = formatDuration(ms)

@Composable
fun MediaTypeBadge(
    type: MediaType,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val accent = mediaTypeColor(type)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = accent.copy(alpha = 0.18f),
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 7.dp else 10.dp,
                vertical = if (compact) 3.dp else 4.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = mediaTypeIcon(type),
                contentDescription = type.label,
                tint = accent,
                modifier = Modifier.size(if (compact) 12.dp else 14.dp)
            )
            Text(
                text = type.shortLabel,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun MultimediaCardBody(
    file: MediaFileEntity,
    audioState: AudioPlaybackState,
    onToggleAudio: () -> Unit,
    onSeekAudio: (Long) -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    when (file.mediaType) {
        MediaType.IMAGE -> ImageCardPreview(file = file, modifier = modifier)
        MediaType.VIDEO -> VideoCardPreview(
            file = file,
            audioState = audioState,
            onToggleAudio = onToggleAudio,
            compact = compact,
            modifier = modifier
        )
        MediaType.AUDIO -> AudioCardPreview(
            file = file,
            audioState = audioState,
            onToggleAudio = onToggleAudio,
            onSeekAudio = onSeekAudio,
            compact = compact,
            modifier = modifier
        )
        MediaType.TEXT -> TextCardPreview(
            file = file,
            compact = compact,
            modifier = modifier
        )
    }
}

@Composable
private fun ImageCardPreview(
    file: MediaFileEntity,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0D14))
    ) {
        AsyncImage(
            model = Uri.parse(file.uriString),
            contentDescription = file.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.25f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.72f)
                        )
                    )
                )
        )
    }
}

@Composable
private fun VideoCardPreview(
    file: MediaFileEntity,
    audioState: AudioPlaybackState,
    onToggleAudio: () -> Unit,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    val isRealVideoUri = !file.uriString.endsWith(".clip")
    var isLocalVideoPlaying by remember(file.id) { mutableStateOf(false) }
    val isClipAudioPlaying = audioState.activeFileId == file.id && audioState.isPlaying
    val isPlaying = if (isRealVideoUri) isLocalVideoPlaying else isClipAudioPlaying

    var simulatedProgress by remember(file.id) { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying, file.id) {
        if (!isRealVideoUri && isPlaying) {
            while (true) {
                delay(80L)
                simulatedProgress = (simulatedProgress + 0.012f) % 1f
            }
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "video_ken_burns")
    val panScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ken_burns_scale"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0B0D14))
    ) {
        if (isRealVideoUri && isLocalVideoPlaying) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setVideoURI(Uri.parse(file.uriString))
                        setOnPreparedListener { mp ->
                            mp.isLooping = true
                            start()
                        }
                    }
                },
                update = { view ->
                    if (isLocalVideoPlaying && !view.isPlaying) {
                        runCatching { view.start() }
                    } else if (!isLocalVideoPlaying && view.isPlaying) {
                        runCatching { view.pause() }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val posterUri = file.previewUriString ?: file.uriString
            AsyncImage(
                model = Uri.parse(posterUri),
                contentDescription = file.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val s = if (isPlaying) panScale else 1f
                        scaleX = s
                        scaleY = s
                    }
            )
        }

        // Studio cinema scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.28f),
                            Color.Black.copy(alpha = 0.12f),
                            Color.Black.copy(alpha = 0.80f)
                        )
                    )
                )
        )

        // Play / Pause control centered
        Surface(
            onClick = {
                if (isRealVideoUri) {
                    isLocalVideoPlaying = !isLocalVideoPlaying
                } else {
                    onToggleAudio()
                }
            },
            shape = CircleShape,
            color = AccentCoral.copy(alpha = if (isPlaying) 0.45f else 0.90f),
            modifier = Modifier
                .align(Alignment.Center)
                .size(if (compact) 42.dp else 60.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Video pausieren" else "Video abspielen",
                    tint = Color.White,
                    modifier = Modifier.size(if (compact) 22.dp else 32.dp)
                )
            }
        }

        // Timeline scrubber bar at top-bottom edge above caption
        if (file.durationMs > 0L) {
            val progress = if (isRealVideoUri) {
                if (isPlaying) 0.35f else 0f
            } else {
                if (audioState.activeFileId == file.id && audioState.durationMs > 0L) {
                    (audioState.positionMs.toFloat() / audioState.durationMs.toFloat()).coerceIn(0f, 1f)
                } else simulatedProgress
            }
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(if (compact) 8.dp else 12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Black.copy(alpha = 0.65f)
                ) {
                    Text(
                        text = formatDuration(file.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }

            if (isPlaying) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = if (compact) 38.dp else 66.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(Color.White.copy(alpha = 0.25f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress.coerceIn(0.03f, 1f))
                            .height(3.dp)
                            .background(AccentCoral)
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioCardPreview(
    file: MediaFileEntity,
    audioState: AudioPlaybackState,
    onToggleAudio: () -> Unit,
    onSeekAudio: (Long) -> Unit,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    val isThisActive = audioState.activeFileId == file.id
    val isPlaying = isThisActive && audioState.isPlaying
    val currentPos = if (isThisActive) audioState.positionMs else 0L
    val totalDuration = (if (isThisActive && audioState.durationMs > 0L) audioState.durationMs else file.durationMs)
        .coerceAtLeast(1000L)

    val infiniteTransition = rememberInfiniteTransition(label = "audio_wave")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.28318f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    val seed = remember(file.id) { (file.id * 31L + file.name.hashCode()).toInt() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF0A2420),
                        Color(0xFF101926),
                        Color(0xFF0B141D)
                    )
                )
            )
            .padding(if (compact) 10.dp else 18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = if (compact) 28.dp else 54.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!compact) {
                Icon(
                    imageVector = Icons.Filled.GraphicEq,
                    contentDescription = null,
                    tint = AccentEmerald.copy(alpha = 0.6f),
                    modifier = Modifier.size(28.dp)
                )
                Spacer(Modifier.height(10.dp))
            }

            // Live Waveform Visualizer Canvas
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (compact) 46.dp else 88.dp)
            ) {
                val barCount = if (compact) 20 else 34
                val gap = 4.dp.toPx()
                val barWidth = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(2f)
                val progressFraction = (currentPos.toFloat() / totalDuration.toFloat()).coerceIn(0f, 1f)

                for (i in 0 until barCount) {
                    val baseAmp = 0.25f + 0.65f * abs(sin((i * 0.72 + seed * 0.13).toFloat()))
                    val liveMod = if (isPlaying) {
                        0.55f + 0.45f * abs(sin(phase + i * 0.48f))
                    } else 0.78f
                    val barHeight = (size.height * baseAmp * liveMod).coerceAtLeast(6.dp.toPx())
                    val x = i * (barWidth + gap)
                    val y = (size.height - barHeight) / 2f
                    val isPlayed = i.toFloat() / barCount <= progressFraction

                    drawRoundRect(
                        color = if (isPlayed || isPlaying) AccentEmerald else AccentEmerald.copy(alpha = 0.30f),
                        topLeft = Offset(x, y),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                }
            }

            Spacer(Modifier.height(if (compact) 8.dp else 16.dp))

            // Play/Pause button + Time
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = onToggleAudio,
                    shape = CircleShape,
                    color = AccentEmerald,
                    modifier = Modifier.size(if (compact) 38.dp else 52.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "Audio pausieren" else "Audio abspielen",
                            tint = Color(0xFF042218),
                            modifier = Modifier.size(if (compact) 20.dp else 28.dp)
                        )
                    }
                }
                Text(
                    text = "${formatDuration(currentPos)} / ${formatDuration(totalDuration)}",
                    style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                    color = AccentEmerald,
                    fontFamily = JetBrainsMonoFamily
                )
            }

            if (!compact) {
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = currentPos.toFloat().coerceIn(0f, totalDuration.toFloat()),
                    onValueChange = { onSeekAudio(it.toLong()) },
                    valueRange = 0f..totalDuration.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = AccentEmerald,
                        activeTrackColor = AccentEmerald,
                        inactiveTrackColor = AccentEmerald.copy(alpha = 0.22f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun TextCardPreview(
    file: MediaFileEntity,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    val lines = remember(file.textPreview) {
        file.textPreview.ifBlank { "Leeres Textdokument" }.lines()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF1F1B12),
                        Color(0xFF161924),
                        Color(0xFF121520)
                    )
                )
            )
            .padding(
                start = if (compact) 10.dp else 18.dp,
                end = if (compact) 10.dp else 18.dp,
                top = if (compact) 34.dp else 52.dp,
                bottom = if (compact) 38.dp else 72.dp
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black.copy(alpha = 0.30f))
                .border(1.dp, AccentAmber.copy(alpha = 0.24f), RoundedCornerShape(14.dp))
                .padding(if (compact) 9.dp else 14.dp)
                .then(if (!compact) Modifier.verticalScroll(rememberScrollState()) else Modifier),
            verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 6.dp)
        ) {
            val visibleLines = if (compact) lines.take(6) else lines.take(24)
            visibleLines.forEachIndexed { idx, line ->
                val isHeading = line.trimStart().startsWith("#") || line.trim().startsWith("SZENE") || line.trim().startsWith("PACKLISTE")
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    if (!compact) {
                        Text(
                            text = String.format("%02d", idx + 1),
                            style = MaterialTheme.typography.labelSmall,
                            color = AccentAmber.copy(alpha = 0.45f),
                            fontFamily = JetBrainsMonoFamily
                        )
                    }
                    Text(
                        text = line.ifEmpty { " " },
                        style = if (isHeading) {
                            MaterialTheme.typography.titleSmall.copy(
                                fontSize = if (compact) 11.sp else 14.sp,
                                color = AccentAmber
                            )
                        } else {
                            MaterialTheme.typography.bodySmall.copy(
                                fontSize = if (compact) 10.5.sp else 13.sp,
                                color = Color(0xFFE7ECF5)
                            )
                        },
                        maxLines = if (compact) 2 else Int.MAX_VALUE,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
