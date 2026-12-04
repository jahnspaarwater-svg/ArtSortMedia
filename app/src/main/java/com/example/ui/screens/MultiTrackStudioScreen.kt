package com.example.ui.screens

import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.data.CollectionWithCount
import com.example.data.EditFilter
import com.example.data.ImageColorMath
import com.example.data.MediaFileEntity
import com.example.data.MediaType
import com.example.data.MultiTrackEngine
import com.example.data.StudioClip
import com.example.data.StudioProject
import com.example.data.StudioTrack
import com.example.data.TrackType
import com.example.ui.components.StudioAddTrackDialog
import com.example.ui.components.StudioClipInspectorDialog
import com.example.ui.components.StudioSmartBinDialog
import com.example.ui.components.mediaTypeColor
import com.example.ui.components.mediaTypeIcon
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Composable
fun MultiTrackStudioScreen(
    project: StudioProject,
    canUndo: Boolean,
    canRedo: Boolean,
    isExporting: Boolean,
    allFiles: List<MediaFileEntity>,
    collections: List<CollectionWithCount>,
    filesByCollectionId: Map<Long, List<MediaFileEntity>>,
    savedProjectFiles: List<File> = emptyList(),
    onInsertFile: (MediaFileEntity, Long) -> String?,
    onInsertQuickText: (String, Long) -> String?,
    onAddTrack: (TrackType) -> Unit,
    onRemoveTrack: (String) -> Unit,
    onToggleTrackMute: (String) -> Unit,
    onToggleTrackHidden: (String) -> Unit,
    onToggleTrackLock: (String) -> Unit = {},
    onToggleTrackSolo: (String) -> Unit = {},
    onApplyAutoDucking: () -> Unit = {},
    onLoadProjectFile: (File) -> Unit = {},
    onNewProject: (String) -> Unit = {},
    onSplitClip: (String, Long) -> Unit,
    onDuplicateClip: (String) -> String?,
    onDeleteClip: (String) -> Unit,
    onMoveClip: (String, Long, String?) -> Unit,
    onMoveClipWithSnap: ((String, Long, String?, Boolean) -> Unit)? = null,
    onTrimClip: (String, Long, Long) -> Unit,
    onUpdateClip: (StudioClip) -> Unit,
    onRenameProject: (String) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSaveProject: () -> Unit,
    onExportAudioMix: () -> Unit,
    onExportCompositeFrame: (Long) -> Unit,
    onImportFiles: () -> Unit,
    onBack: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val context = LocalContext.current

    var playheadMs by remember { mutableLongStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var magneticSnap by remember { mutableStateOf(true) }
    var selectedClipId by remember { mutableStateOf<String?>(null) }
    var zoomLevel by remember { mutableFloatStateOf(1f) }

    var showSmartBin by remember { mutableStateOf(false) }
    var showAddTrack by remember { mutableStateOf(false) }
    var showInspector by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showProjectsDialog by remember { mutableStateOf(false) }

    val selectedClip = remember(project.clips, selectedClipId) {
        selectedClipId?.let { id -> project.clips.firstOrNull { it.id == id } }
    }

    val contentEndMs = remember(project.clips) {
        (project.clips.maxOfOrNull { it.endMs } ?: 0L).coerceAtLeast(5_000L)
    }

    // Clamp playhead when clips shrink
    LaunchedEffect(project.totalDurationMs) {
        if (playheadMs > project.totalDurationMs) {
            playheadMs = project.totalDurationMs
        }
    }

    // Smooth ~30fps timeline playback clock with adjustable timeline speed
    LaunchedEffect(isPlaying, contentEndMs, playbackSpeed) {
        if (isPlaying) {
            var lastTick = System.currentTimeMillis()
            while (isPlaying) {
                delay(33L)
                val now = System.currentTimeMillis()
                val delta = ((now - lastTick).coerceIn(0L, 120L) * playbackSpeed).roundToLong()
                lastTick = now
                val next = playheadMs + delta
                if (next >= contentEndMs) {
                    playheadMs = 0L
                    isPlaying = false
                } else {
                    playheadMs = next
                }
            }
        }
    }

    // Synchronized Multi-Track Audio Engine (respects Solo, Mute, Clip Fade-In/Out, and Speed)
    val activeAudioPlayers = remember { mutableStateMapOf<String, MediaPlayer>() }
    DisposableEffect(Unit) {
        onDispose {
            activeAudioPlayers.values.forEach { mp ->
                runCatching { if (mp.isPlaying) mp.stop() }
                runCatching { mp.release() }
            }
            activeAudioPlayers.clear()
        }
    }

    LaunchedEffect(isPlaying, playheadMs / 100L, project.tracks, project.clips, playbackSpeed) {
        val audibleAudioTrackMap = project.tracks
            .filter { MultiTrackEngine.isAudioTrackAudible(project, it) }
            .associateBy { it.id }

        val shouldBeActive = if (!isPlaying) {
            emptyList()
        } else {
            project.clips.filter { clip ->
                clip.mediaType == MediaType.AUDIO &&
                    clip.uriString.isNotBlank() &&
                    clip.trackId in audibleAudioTrackMap &&
                    playheadMs in clip.startMs until clip.endMs
            }
        }
        val activeIds = shouldBeActive.map { it.id }.toSet()

        val toRemove = activeAudioPlayers.keys.filter { it !in activeIds }
        toRemove.forEach { id ->
            activeAudioPlayers.remove(id)?.let { mp ->
                runCatching { if (mp.isPlaying) mp.stop() }
                runCatching { mp.release() }
            }
        }

        shouldBeActive.forEach { clip ->
            val track = audibleAudioTrackMap[clip.trackId] ?: return@forEach
            val fadeFactor = computeClipFadeEnvelope(clip, playheadMs)
            val targetVol = (clip.volume * track.volume * fadeFactor).coerceIn(0f, 1f)
            val effectiveSpeed = (clip.speed * playbackSpeed).coerceIn(0.5f, 2.0f)
            val desiredPosMs = (((playheadMs - clip.startMs) * clip.speed).roundToLong() + clip.sourceOffsetMs).coerceAtLeast(0L).toInt()
            val existing = activeAudioPlayers[clip.id]
            if (existing == null) {
                runCatching {
                    val mp = MediaPlayer().apply {
                        setDataSource(context, Uri.parse(clip.uriString))
                        prepare()
                        setVolume(targetVol, targetVol)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            runCatching { playbackParams = playbackParams.setSpeed(effectiveSpeed) }
                        }
                        val safePos = desiredPosMs.coerceIn(0, (duration - 100).coerceAtLeast(0))
                        seekTo(safePos)
                        start()
                    }
                    activeAudioPlayers[clip.id] = mp
                }
            } else {
                runCatching {
                    existing.setVolume(targetVol, targetVol)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && abs(existing.playbackParams.speed - effectiveSpeed) > 0.05f) {
                        runCatching { existing.playbackParams = existing.playbackParams.setSpeed(effectiveSpeed) }
                    }
                    if (!existing.isPlaying) {
                        val safePos = desiredPosMs.coerceIn(0, (existing.duration - 100).coerceAtLeast(0))
                        existing.seekTo(safePos)
                        existing.start()
                    } else if (abs(existing.currentPosition - desiredPosMs) > 450) {
                        val safePos = desiredPosMs.coerceIn(0, (existing.duration - 100).coerceAtLeast(0))
                        existing.seekTo(safePos)
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF07090F))
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("multi_track_studio_screen")
    ) {
        // =====================================================================
        // 1. TOP STUDIO HEADER
        // =====================================================================
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0D111D))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    isPlaying = false
                    onBack()
                },
                modifier = Modifier.testTag("studio_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück", tint = Color.White)
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { showRenameDialog = true }
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = project.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "Projekt umbenennen",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp)
                    )
                }
                Text(
                    text = "${project.tracks.size} Spuren · ${project.clips.size} Clips",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(
                onClick = {
                    isPlaying = false
                    showProjectsDialog = true
                },
                modifier = Modifier.testTag("studio_projects_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.FolderCopy,
                    contentDescription = "Projekte wechseln",
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
            }
            IconButton(
                onClick = onUndo,
                enabled = canUndo,
                modifier = Modifier.testTag("studio_undo_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Undo,
                    contentDescription = "Rückgängig",
                    tint = if (canUndo) Color.White else Color.White.copy(alpha = 0.28f),
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onRedo,
                enabled = canRedo,
                modifier = Modifier.testTag("studio_redo_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Redo,
                    contentDescription = "Wiederholen",
                    tint = if (canRedo) Color.White else Color.White.copy(alpha = 0.28f),
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(Modifier.width(4.dp))

            Surface(
                onClick = {
                    isPlaying = false
                    showExportDialog = true
                },
                shape = RoundedCornerShape(12.dp),
                color = accent,
                modifier = Modifier.testTag("studio_export_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isExporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Save,
                            contentDescription = "Exportieren",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Export",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }

        // =====================================================================
        // 2. LIVE MULTI-LAYER PREVIEW STAGE (V1 + V2 PiP + Text Overlays)
        // =====================================================================
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.35f)
                .background(Color(0xFF04060A))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            StudioLivePreviewCanvas(
                project = project,
                playheadMs = playheadMs,
                isPlaying = isPlaying,
                selectedClipId = selectedClipId,
                onSelectClip = { selectedClipId = it },
                onMovePipClip = { clip, newOffX, newOffY ->
                    onUpdateClip(clip.copy(pipOffsetX = newOffX, pipOffsetY = newOffY))
                },
                onOpenSmartBin = { showSmartBin = true }
            )

            // Floating Timecode badge (bottom-left of preview area)
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color.Black.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
            ) {
                Text(
                    text = "${formatTimecode(playheadMs)} / ${formatTimecode(contentEndMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFamily,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        // =====================================================================
        // 3. TRANSPORT & SMART-BIN / TRACK TOOLBAR
        // =====================================================================
        Surface(
            color = Color(0xFF0D111D),
            border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.08f))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = {
                            isPlaying = false
                            playheadMs = 0L
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Filled.SkipPrevious, "Zum Anfang", tint = Color.White, modifier = Modifier.size(20.dp))
                    }

                    Surface(
                        onClick = {
                            if (playheadMs >= contentEndMs) playheadMs = 0L
                            isPlaying = !isPlaying
                        },
                        shape = CircleShape,
                        color = accent,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("studio_play_pause_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Abspielen",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            isPlaying = false
                            playheadMs = contentEndMs
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Filled.SkipNext, "Zum Ende", tint = Color.White, modifier = Modifier.size(20.dp))
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Smart-Medien-Ordner (Auto-Track Insert)
                        Surface(
                            onClick = {
                                isPlaying = false
                                showSmartBin = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = accent.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                            modifier = Modifier.testTag("studio_open_bin_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.FolderOpen, null, tint = accent, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "+ Ordner",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = accent
                                )
                            }
                        }

                        // + Spur Button
                        Surface(
                            onClick = { showAddTrack = true },
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF182034),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                            modifier = Modifier.testTag("studio_add_track_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Add, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(2.dp))
                                Text("Spur", style = MaterialTheme.typography.labelSmall, color = Color.White)
                            }
                        }

                        // 1-Tap Auto-Ducking
                        Surface(
                            onClick = onApplyAutoDucking,
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF132620),
                            border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.45f)),
                            modifier = Modifier.testTag("studio_autoduck_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.GraphicEq, null, tint = Color(0xFF34D399), modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("Ducking", style = MaterialTheme.typography.labelSmall, color = Color(0xFF34D399))
                            }
                        }

                        // Magnetic Snap toggle
                        Surface(
                            onClick = { magneticSnap = !magneticSnap },
                            shape = RoundedCornerShape(10.dp),
                            color = if (magneticSnap) accent.copy(alpha = 0.22f) else Color(0xFF182034),
                            border = BorderStroke(1.dp, if (magneticSnap) accent else Color.White.copy(alpha = 0.12f)),
                            modifier = Modifier.testTag("studio_snap_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.GridOn,
                                    "Magnet-Raster",
                                    tint = if (magneticSnap) accent else Color.White.copy(alpha = 0.6f),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        // Timeline Playback Speed cycle (0.5x -> 1x -> 1.5x -> 2x)
                        Surface(
                            onClick = {
                                playbackSpeed = when {
                                    playbackSpeed < 0.75f -> 1.0f
                                    playbackSpeed < 1.25f -> 1.5f
                                    playbackSpeed < 1.75f -> 2.0f
                                    else -> 0.5f
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (abs(playbackSpeed - 1f) > 0.05f) accent.copy(alpha = 0.24f) else Color(0xFF182034),
                            modifier = Modifier.testTag("studio_speed_btn")
                        ) {
                            Text(
                                text = "${playbackSpeed}×",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                color = if (abs(playbackSpeed - 1f) > 0.05f) accent else Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                            )
                        }

                        // Zoom cycle chip (1x -> 2x -> 4x)
                        Surface(
                            onClick = {
                                zoomLevel = when {
                                    zoomLevel < 1.5f -> 2f
                                    zoomLevel < 3f -> 4f
                                    else -> 1f
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF182034),
                            modifier = Modifier.testTag("studio_zoom_btn")
                        ) {
                            Text(
                                text = "Z${zoomLevel.toInt()}×",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                // Contextual Clip Action Strip (visible whenever a clip is selected)
                if (selectedClip != null) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val canSplit = playheadMs > selectedClip.startMs + 300L && playheadMs < selectedClip.endMs - 300L
                        StudioContextActionChip(
                            icon = Icons.Filled.ContentCut,
                            label = "Teilen",
                            tint = if (canSplit) accent else Color.White.copy(alpha = 0.35f),
                            enabled = canSplit,
                            tag = "studio_split_btn",
                            onClick = { onSplitClip(selectedClip.id, playheadMs) }
                        )
                        StudioContextActionChip(
                            icon = Icons.Filled.Tune,
                            label = "Eigenschaften",
                            tint = Color(0xFF60A5FA),
                            tag = "studio_inspect_btn",
                            onClick = { showInspector = true }
                        )
                        StudioContextActionChip(
                            icon = Icons.Filled.ContentCopy,
                            label = "Duplizieren",
                            tint = Color(0xFF34D399),
                            tag = "studio_duplicate_btn",
                            onClick = {
                                onDuplicateClip(selectedClip.id)?.let { newId ->
                                    selectedClipId = newId
                                }
                            }
                        )
                        StudioContextActionChip(
                            icon = null,
                            label = "-0,2s",
                            tint = Color.White,
                            tag = "studio_nudge_left_btn",
                            onClick = { onMoveClip(selectedClip.id, (selectedClip.startMs - 200L).coerceAtLeast(0L), null) }
                        )
                        StudioContextActionChip(
                            icon = null,
                            label = "+0,2s",
                            tint = Color.White,
                            tag = "studio_nudge_right_btn",
                            onClick = { onMoveClip(selectedClip.id, selectedClip.startMs + 200L, null) }
                        )
                        StudioContextActionChip(
                            icon = Icons.Filled.Delete,
                            label = "Löschen",
                            tint = Color(0xFFF87171),
                            tag = "studio_delete_clip_btn",
                            onClick = {
                                onDeleteClip(selectedClip.id)
                                selectedClipId = null
                            }
                        )
                    }
                }
            }
        }

        // =====================================================================
        // 4. INTERACTIVE MULTI-TRACK TIMELINE (Left Headers + Right Lanes)
        // =====================================================================
        MultiTrackTimelineArea(
            project = project,
            playheadMs = playheadMs,
            zoomLevel = zoomLevel,
            selectedClipId = selectedClipId,
            onScrubPlayhead = { newMs ->
                isPlaying = false
                playheadMs = newMs.coerceIn(0L, project.totalDurationMs)
            },
            onSelectClip = { id -> selectedClipId = id },
            onInspectClip = { id ->
                selectedClipId = id
                showInspector = true
            },
            onMoveClip = { id, startMs, trackId ->
                if (onMoveClipWithSnap != null) onMoveClipWithSnap(id, startMs, trackId, magneticSnap)
                else onMoveClip(id, startMs, trackId)
            },
            onTrimClip = onTrimClip,
            onToggleTrackMute = onToggleTrackMute,
            onToggleTrackHidden = onToggleTrackHidden,
            onToggleTrackLock = onToggleTrackLock,
            onToggleTrackSolo = onToggleTrackSolo,
            onRemoveTrack = onRemoveTrack,
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.55f)
        )
    }

    // =========================================================================
    // MODALS (Smart-Medien-Ordner, + Spur, Clip-Inspector, Export, Umbenennen)
    // =========================================================================
    if (showSmartBin) {
        StudioSmartBinDialog(
            project = project,
            playheadMs = playheadMs,
            allFiles = allFiles,
            collections = collections,
            filesByCollectionId = filesByCollectionId,
            onInsertFile = { file ->
                val newClipId = onInsertFile(file, playheadMs)
                if (newClipId != null) selectedClipId = newClipId
            },
            onInsertQuickText = { txt ->
                val newClipId = onInsertQuickText(txt, playheadMs)
                if (newClipId != null) selectedClipId = newClipId
            },
            onImportFiles = onImportFiles,
            onDismiss = { showSmartBin = false }
        )
    }

    if (showAddTrack) {
        StudioAddTrackDialog(
            onAddTrack = onAddTrack,
            onDismiss = { showAddTrack = false }
        )
    }

    if (showInspector && selectedClip != null) {
        val compatType = when (selectedClip.mediaType) {
            MediaType.VIDEO, MediaType.IMAGE -> TrackType.VIDEO
            MediaType.TEXT -> TrackType.TEXT
            MediaType.AUDIO -> TrackType.AUDIO
        }
        StudioClipInspectorDialog(
            clip = selectedClip,
            compatibleTracks = project.tracks.filter { it.type == compatType },
            onApply = onUpdateClip,
            onDismiss = { showInspector = false }
        )
    }

    if (showExportDialog) {
        StudioExportDialog(
            project = project,
            playheadMs = playheadMs,
            onSaveProject = {
                onSaveProject()
                showExportDialog = false
            },
            onExportAudioMix = {
                onExportAudioMix()
                showExportDialog = false
            },
            onExportCompositeFrame = {
                onExportCompositeFrame(playheadMs)
                showExportDialog = false
            },
            onDismiss = { showExportDialog = false }
        )
    }

    if (showRenameDialog) {
        var draftTitle by remember(project.title) { mutableStateOf(project.title) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Studio-Projekt umbenennen") },
            text = {
                OutlinedTextField(
                    value = draftTitle,
                    onValueChange = { draftTitle = it },
                    singleLine = true,
                    label = { Text("Projektname") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (draftTitle.isNotBlank()) onRenameProject(draftTitle.trim())
                        showRenameDialog = false
                    }
                ) { Text("Speichern") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Abbrechen") }
            }
        )
    }

    if (showProjectsDialog) {
        var newProjectName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showProjectsDialog = false },
            title = { Text("Studio-Projekte", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = newProjectName,
                            onValueChange = { newProjectName = it },
                            label = { Text("Neues Projekt") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val t = newProjectName.trim().ifBlank { "Projekt ${savedProjectFiles.size + 1}" }
                                onNewProject(t)
                                playheadMs = 0L
                                selectedClipId = null
                                showProjectsDialog = false
                            }
                        ) { Text("+ Neu") }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                    Text(
                        text = "Gespeicherte Projekte (${savedProjectFiles.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = accent
                    )
                    if (savedProjectFiles.isEmpty()) {
                        Text(
                            text = "Noch keine weiteren Projekte in StudioProjekte/ gespeichert.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        savedProjectFiles.forEach { file ->
                            val name = file.name.removeSuffix(".studio.json")
                            Surface(
                                onClick = {
                                    onLoadProjectFile(file)
                                    playheadMs = 0L
                                    selectedClipId = null
                                    showProjectsDialog = false
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF141B2D),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.Layers, null, tint = accent, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(name, style = MaterialTheme.typography.bodySmall, color = Color.White, modifier = Modifier.weight(1f))
                                    Text("Laden", style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showProjectsDialog = false }) { Text("Schließen") }
            }
        )
    }
}

@Composable
private fun StudioLivePreviewCanvas(
    project: StudioProject,
    playheadMs: Long,
    isPlaying: Boolean,
    selectedClipId: String?,
    onSelectClip: (String?) -> Unit,
    onMovePipClip: (StudioClip, Float, Float) -> Unit,
    onOpenSmartBin: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    // Bottom-to-top rendering order for Video/Image tracks (V1 at bottom, V2/V3 overlays on top!)
    val visibleVideoTracks = remember(project.tracks) {
        project.tracks.filter { it.type == TrackType.VIDEO && !it.isHidden }.reversed()
    }
    val visibleTextTracks = remember(project.tracks) {
        project.tracks.filter { it.type == TrackType.TEXT && !it.isHidden }
    }

    val activeVideoLayers = remember(visibleVideoTracks, project.clips, playheadMs) {
        visibleVideoTracks.mapNotNull { track ->
            val clip = project.clips.firstOrNull {
                it.trackId == track.id && playheadMs in it.startMs until it.endMs
            }
            if (clip != null) track to clip else null
        }
    }

    val activeTextClips = remember(visibleTextTracks, project.clips, playheadMs) {
        val visibleIds = visibleTextTracks.map { it.id }.toSet()
        project.clips.filter { it.trackId in visibleIds && playheadMs in it.startMs until it.endMs }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxHeight()
            .aspectRatio(16f / 9f, matchHeightConstraintsFirst = true)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF0A0D16))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
            .clickable { onSelectClip(null) }
            .testTag("studio_preview_canvas"),
        contentAlignment = Alignment.Center
    ) {
        val stageW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val stageH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        if (activeVideoLayers.isEmpty() && activeTextClips.isEmpty()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Layers,
                    contentDescription = null,
                    tint = accent.copy(alpha = 0.65f),
                    modifier = Modifier.size(30.dp)
                )
                Text(
                    text = if (project.clips.isEmpty()) "Leere Multi-Spur-Timeline" else "Kein Video/Bild an dieser Position",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (project.clips.isEmpty()) {
                    OutlinedButton(
                        onClick = onOpenSmartBin,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Filled.FolderOpen, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Medien einfügen", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // Render stacked Video / Image layers bottom-to-top
        activeVideoLayers.forEachIndexed { layerIndex, (track, clip) ->
            val isSelected = clip.id == selectedClipId
            val isOverlayOrPip = layerIndex > 0 || clip.pipScale < 0.99f
            val latestClip by rememberUpdatedState(clip)

            var dragOffX by remember(clip.id, clip.pipOffsetX) { mutableFloatStateOf(clip.pipOffsetX) }
            var dragOffY by remember(clip.id, clip.pipOffsetY) { mutableFloatStateOf(clip.pipOffsetY) }
            val fadeEnv = computeClipFadeEnvelope(clip, playheadMs)

            val layerModifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = (clip.opacity.coerceIn(0.1f, 1f) * fadeEnv).coerceIn(0f, 1f)
                    scaleX = clip.pipScale.coerceIn(0.2f, 1.0f)
                    scaleY = clip.pipScale.coerceIn(0.2f, 1.0f)
                    translationX = dragOffX * stageW
                    translationY = dragOffY * stageH
                }
                .then(
                    if (isOverlayOrPip) {
                        Modifier.pointerInput(clip.id) {
                            detectDragGestures(
                                onDragEnd = {
                                    onMovePipClip(latestClip, dragOffX, dragOffY)
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragOffX = (dragOffX + dragAmount.x / stageW).coerceIn(-0.45f, 0.45f)
                                    dragOffY = (dragOffY + dragAmount.y / stageH).coerceIn(-0.45f, 0.45f)
                                }
                            )
                        }
                    } else Modifier
                )
                .then(
                    if (isSelected && isOverlayOrPip) {
                        Modifier.border(2.dp, accent, RoundedCornerShape(10.dp))
                    } else Modifier
                )

            Box(modifier = layerModifier, contentAlignment = Alignment.Center) {
                val isRealVideo = clip.mediaType == MediaType.VIDEO &&
                    clip.uriString.isNotBlank() &&
                    !clip.uriString.endsWith(".clip") &&
                    layerIndex == 0

                if (isRealVideo) {
                    val clipLocalMs = (playheadMs - clip.startMs + clip.sourceOffsetMs).coerceAtLeast(0L).toInt()
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                setOnPreparedListener { mp ->
                                    val vol = if (track.isMuted) 0f else (clip.volume * track.volume).coerceIn(0f, 1f)
                                    mp.setVolume(vol, vol)
                                    seekTo(clipLocalMs)
                                    if (isPlaying) start()
                                }
                                setVideoURI(Uri.parse(clip.uriString))
                            }
                        },
                        update = { vv ->
                            if (vv.tag != clip.uriString) {
                                vv.tag = clip.uriString
                                vv.setVideoURI(Uri.parse(clip.uriString))
                            }
                            if (isPlaying) {
                                if (!vv.isPlaying) {
                                    runCatching { vv.seekTo(clipLocalMs); vv.start() }
                                } else if (abs(vv.currentPosition - clipLocalMs) > 600) {
                                    runCatching { vv.seekTo(clipLocalMs) }
                                }
                            } else {
                                if (vv.isPlaying) runCatching { vv.pause() }
                                if (abs(vv.currentPosition - clipLocalMs) > 200) {
                                    runCatching { vv.seekTo(clipLocalMs) }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    val visualUri = clip.previewUriString ?: clip.uriString.takeIf { it.isNotBlank() && !it.endsWith(".clip") }
                    if (visualUri != null) {
                        val composeColorFilter = remember(clip.colorFilter) {
                            if (clip.colorFilter == EditFilter.NONE) null
                            else ColorFilter.colorMatrix(
                                ColorMatrix(ImageColorMath.buildColorMatrixArray(filter = clip.colorFilter))
                            )
                        }
                        AsyncImage(
                            model = Uri.parse(visualUri),
                            contentDescription = clip.name,
                            contentScale = ContentScale.Crop,
                            colorFilter = composeColorFilter,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(if (isOverlayOrPip) RoundedCornerShape(10.dp) else RoundedCornerShape(0.dp))
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF162442), Color(0xFF0E162B))
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Filled.Videocam, null, tint = accent, modifier = Modifier.size(28.dp))
                                Spacer(Modifier.height(4.dp))
                                Text(clip.name, style = MaterialTheme.typography.labelMedium, color = Color.White)
                            }
                        }
                    }
                }
            }
        }

        // Render active Text Overlays grouped by position (TOP / CENTER / BOTTOM) with color + fade
        if (activeTextClips.isNotEmpty()) {
            val zones = listOf(
                "TOP" to Alignment.TopCenter,
                "CENTER" to Alignment.Center,
                "BOTTOM" to Alignment.BottomCenter
            )
            zones.forEach { (zoneKey, zoneAlign) ->
                val zoneClips = activeTextClips.filter {
                    val pos = it.textPositionY.uppercase()
                    if (zoneKey == "BOTTOM") pos != "TOP" && pos != "CENTER" else pos == zoneKey
                }
                if (zoneClips.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .align(zoneAlign)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        zoneClips.forEach { txtClip ->
                            val isSel = txtClip.id == selectedClipId
                            val textAlpha = computeClipFadeEnvelope(txtClip, playheadMs)
                            Surface(
                                onClick = { onSelectClip(txtClip.id) },
                                shape = RoundedCornerShape(8.dp),
                                color = Color.Black.copy(alpha = txtClip.textBgAlpha.coerceIn(0f, 0.95f)),
                                border = if (isSel) BorderStroke(1.5.dp, accent) else null,
                                modifier = Modifier.graphicsLayer { alpha = textAlpha }
                            ) {
                                Text(
                                    text = txtClip.textContent.ifBlank { txtClip.name },
                                    color = Color(txtClip.textColorHex),
                                    fontSize = txtClip.textSizeSp.coerceIn(12f, 34f).sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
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
private fun MultiTrackTimelineArea(
    project: StudioProject,
    playheadMs: Long,
    zoomLevel: Float,
    selectedClipId: String?,
    onScrubPlayhead: (Long) -> Unit,
    onSelectClip: (String?) -> Unit,
    onInspectClip: (String) -> Unit,
    onMoveClip: (String, Long, String?) -> Unit,
    onTrimClip: (String, Long, Long) -> Unit,
    onToggleTrackMute: (String) -> Unit,
    onToggleTrackHidden: (String) -> Unit,
    onToggleTrackLock: (String) -> Unit,
    onToggleTrackSolo: (String) -> Unit,
    onRemoveTrack: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()
    val density = LocalDensity.current

    val trackRowHeight = 58.dp
    val rulerHeight = 28.dp
    val headerWidth = 108.dp
    val dpPerSec = 58f * zoomLevel
    val pxPerSec = with(density) { dpPerSec.dp.toPx() }
    val pxPerMs = pxPerSec / 1000f

    val totalSec = (project.totalDurationMs / 1000f).coerceAtLeast(15f)
    val timelineWidthDp = (totalSec * dpPerSec + 120f).dp
    val playheadOffsetDp = ((playheadMs / 1000f) * dpPerSec).dp

    val latestScrub by rememberUpdatedState(onScrubPlayhead)
    val latestPxPerMs by rememberUpdatedState(pxPerMs)

    val videoCount = project.tracks.count { it.type == TrackType.VIDEO }
    val textCount = project.tracks.count { it.type == TrackType.TEXT }
    val audioCount = project.tracks.count { it.type == TrackType.AUDIO }

    Row(
        modifier = modifier
            .background(Color(0xFF080B13))
            .testTag("studio_timeline_area")
    ) {
        // =====================================================================
        // LEFT COLUMN: Fixed Track Headers (synced vertical scroll)
        // =====================================================================
        Column(
            modifier = Modifier
                .width(headerWidth)
                .fillMaxHeight()
                .background(Color(0xFF0E1320))
        ) {
            // Corner cell aligned with Time Ruler
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rulerHeight)
                    .background(Color(0xFF121829)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "SPUREN",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(vScroll)
            ) {
                project.tracks.forEach { track ->
                    val trackTint = trackTypeColor(track.type)
                    val canRemove = when (track.type) {
                        TrackType.VIDEO -> videoCount > 2
                        TrackType.TEXT -> textCount > 1
                        TrackType.AUDIO -> audioCount > 1
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(trackRowHeight)
                            .border(0.5.dp, Color.White.copy(alpha = 0.06f))
                            .padding(end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.5.dp)
                                .fillMaxHeight()
                                .background(trackTint)
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 5.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = track.label.substringBefore(' '),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (track.isHidden || track.isMuted) Color.White.copy(alpha = 0.4f) else Color.White
                            )
                            Text(
                                text = track.label.substringAfter("· ", track.type.label),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (track.type == TrackType.VIDEO || track.type == TrackType.TEXT) {
                                    IconButton(
                                        onClick = { onToggleTrackHidden(track.id) },
                                        modifier = Modifier.size(22.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (track.isHidden) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                            contentDescription = "Sichtbarkeit",
                                            tint = if (track.isHidden) Color(0xFFF87171) else Color.White.copy(alpha = 0.7f),
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                } else {
                                    Surface(
                                        onClick = { onToggleTrackSolo(track.id) },
                                        shape = RoundedCornerShape(4.dp),
                                        color = if (track.isSolo) Color(0xFFFBBF24) else Color(0xFF1A2236),
                                        modifier = Modifier.size(20.dp).testTag("studio_solo_${track.id}")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "S",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (track.isSolo) Color.Black else Color.White.copy(alpha = 0.72f)
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { onToggleTrackMute(track.id) },
                                        modifier = Modifier.size(22.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (track.isMuted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,
                                            contentDescription = "Stumm",
                                            tint = if (track.isMuted) Color(0xFFF87171) else Color.White.copy(alpha = 0.7f),
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { onToggleTrackLock(track.id) },
                                    modifier = Modifier.size(20.dp).testTag("studio_lock_${track.id}")
                                ) {
                                    Icon(
                                        imageVector = if (track.isLocked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                                        contentDescription = if (track.isLocked) "Spur entsperren" else "Spur sperren",
                                        tint = if (track.isLocked) Color(0xFFFBBF24) else Color.White.copy(alpha = 0.38f),
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                                if (canRemove) {
                                    IconButton(
                                        onClick = { onRemoveTrack(track.id) },
                                        modifier = Modifier.size(20.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Spur entfernen",
                                            tint = Color.White.copy(alpha = 0.45f),
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }

        // =====================================================================
        // RIGHT AREA: Horizontally Scrollable Ruler + Track Lanes + Playhead
        // =====================================================================
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .horizontalScroll(hScroll)
        ) {
            Box(
                modifier = Modifier
                    .width(timelineWidthDp)
                    .fillMaxHeight()
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Interactive Time Ruler (tap or drag to scrub playhead!)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rulerHeight)
                            .background(Color(0xFF101626))
                            .pointerInput(zoomLevel) {
                                detectTapGestures { offset ->
                                    latestScrub((offset.x / latestPxPerMs).roundToLong())
                                }
                            }
                            .pointerInput(zoomLevel) {
                                detectHorizontalDragGestures { change, _ ->
                                    change.consume()
                                    latestScrub((change.position.x / latestPxPerMs).roundToLong())
                                }
                            }
                            .testTag("studio_time_ruler")
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val secStep = if (zoomLevel >= 2f) 1 else 2
                            val totalWholeSecs = totalSec.toInt() + 1
                            for (s in 0..totalWholeSecs) {
                                val x = s * pxPerSec
                                val isMajor = s % secStep == 0
                                drawLine(
                                    color = if (isMajor) Color.White.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.22f),
                                    start = Offset(x, if (isMajor) size.height * 0.42f else size.height * 0.68f),
                                    end = Offset(x, size.height),
                                    strokeWidth = if (isMajor) 2f else 1.2f
                                )
                            }
                        }
                        val secStep = if (zoomLevel >= 2f) 1 else 2
                        for (s in 0..totalSec.toInt() step secStep) {
                            Text(
                                text = String.format("%02d:%02d", s / 60, s % 60),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                fontFamily = JetBrainsMonoFamily,
                                color = Color.White.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .offset(x = (s * dpPerSec + 4f).dp, y = 2.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                    // Stacked Track Lanes
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(vScroll)
                    ) {
                        project.tracks.forEachIndexed { idx, track ->
                            val laneClips = project.clips.filter { it.trackId == track.id }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(trackRowHeight)
                                    .background(if (idx % 2 == 0) Color(0xFF0A0E19) else Color(0xFF0C111E))
                                    .border(0.5.dp, Color.White.copy(alpha = 0.05f))
                                    .pointerInput(zoomLevel) {
                                        detectTapGestures { offset ->
                                            onSelectClip(null)
                                            latestScrub((offset.x / latestPxPerMs).roundToLong())
                                        }
                                    }
                            ) {
                                val trackDimmed = track.isHidden ||
                                    (track.type == TrackType.AUDIO && !MultiTrackEngine.isAudioTrackAudible(project, track)) ||
                                    (track.type != TrackType.AUDIO && track.isMuted)
                                laneClips.forEach { clip ->
                                    TimelineClipBlock(
                                        clip = clip,
                                        isSelected = clip.id == selectedClipId,
                                        isTrackDimmed = trackDimmed,
                                        isTrackLocked = track.isLocked,
                                        dpPerSec = dpPerSec,
                                        pxPerMs = pxPerMs,
                                        onSelect = { onSelectClip(clip.id) },
                                        onDoubleTapInspect = { onInspectClip(clip.id) },
                                        onMove = { newStart -> onMoveClip(clip.id, newStart, null) },
                                        onTrim = { newStart, newDur -> onTrimClip(clip.id, newStart, newDur) }
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }

                // Continuous Vertical Playhead Line across Ruler & All Tracks
                Box(
                    modifier = Modifier
                        .offset(x = playheadOffsetDp)
                        .fillMaxHeight()
                        .width(2.dp)
                        .background(Color.White)
                )
                Box(
                    modifier = Modifier
                        .offset(x = playheadOffsetDp - 5.dp, y = 2.dp)
                        .size(width = 12.dp, height = 12.dp)
                        .clip(CircleShape)
                        .background(accent)
                        .border(1.5.dp, Color.White, CircleShape)
                )
            }
        }
    }
}

@Composable
private fun TimelineClipBlock(
    clip: StudioClip,
    isSelected: Boolean,
    isTrackDimmed: Boolean,
    isTrackLocked: Boolean,
    dpPerSec: Float,
    pxPerMs: Float,
    onSelect: () -> Unit,
    onDoubleTapInspect: () -> Unit,
    onMove: (Long) -> Unit,
    onTrim: (Long, Long) -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val baseColor = mediaTypeColor(clip.mediaType)
    val latestClip by rememberUpdatedState(clip)
    val latestPxPerMs by rememberUpdatedState(pxPerMs)
    val latestOnMove by rememberUpdatedState(onMove)
    val latestOnTrim by rememberUpdatedState(onTrim)

    var dragDeltaPx by remember(clip.id, clip.startMs) { mutableFloatStateOf(0f) }
    var trimLeftDeltaPx by remember(clip.id, clip.startMs, clip.durationMs) { mutableFloatStateOf(0f) }
    var trimRightDeltaPx by remember(clip.id, clip.startMs, clip.durationMs) { mutableFloatStateOf(0f) }

    val startX = ((clip.startMs / 1000f) * dpPerSec).dp
    val widthDp = ((clip.durationMs / 1000f) * dpPerSec).coerceAtLeast(36f).dp

    Box(
        modifier = Modifier
            .offset(x = startX)
            .offset { IntOffset((dragDeltaPx + trimLeftDeltaPx).roundToInt(), 0) }
            .padding(vertical = 5.dp)
            .width(widthDp)
            .fillMaxHeight()
            .graphicsLayer { alpha = if (isTrackDimmed) 0.42f else 1.0f }
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (isSelected) baseColor.copy(alpha = 0.36f) else baseColor.copy(alpha = 0.22f)
            )
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = when {
                    isTrackLocked -> Color(0xFFFBBF24).copy(alpha = 0.7f)
                    isSelected -> accent
                    else -> baseColor.copy(alpha = 0.65f)
                },
                shape = RoundedCornerShape(10.dp)
            )
            .pointerInput(clip.id) {
                detectTapGestures(
                    onTap = { onSelect() },
                    onDoubleTap = { onDoubleTapInspect() }
                )
            }
            .then(
                if (!isTrackLocked) {
                    Modifier.pointerInput(clip.id) {
                        detectHorizontalDragGestures(
                            onDragStart = { onSelect() },
                            onDragEnd = {
                                val deltaMs = (dragDeltaPx / latestPxPerMs).roundToLong()
                                dragDeltaPx = 0f
                                if (abs(deltaMs) >= 50L) {
                                    latestOnMove((latestClip.startMs + deltaMs).coerceAtLeast(0L))
                                }
                            },
                            onDragCancel = { dragDeltaPx = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                dragDeltaPx += dragAmount
                            }
                        )
                    }
                } else Modifier
            )
            .testTag("studio_clip_${clip.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isSelected && !isTrackLocked) 16.dp else 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val thumb = clip.previewUriString ?: if (clip.mediaType == MediaType.IMAGE) clip.uriString else null
            if (thumb != null && widthDp >= 72.dp) {
                AsyncImage(
                    model = Uri.parse(thumb),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(6.dp))
                )
                Spacer(Modifier.width(6.dp))
            } else {
                Icon(
                    imageVector = if (isTrackLocked) Icons.Filled.Lock else mediaTypeIcon(clip.mediaType),
                    contentDescription = null,
                    tint = if (isTrackLocked) Color(0xFFFBBF24) else baseColor,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(4.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = clip.name,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val fxBadges = buildList {
                    add(String.format("%.1fs", clip.durationMs / 1000.0))
                    if (clip.colorFilter != EditFilter.NONE) add(clip.colorFilter.label)
                    if (clip.fadeInMs > 0L || clip.fadeOutMs > 0L) add("Fade")
                    if (abs(clip.speed - 1f) > 0.05f) add("${clip.speed}×")
                }.joinToString(" · ")
                Text(
                    text = fxBadges,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    fontFamily = JetBrainsMonoFamily,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Left & Right Precision Trim Handles when selected & track unlocked!
        if (isSelected && !isTrackLocked) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .width(14.dp)
                    .background(accent.copy(alpha = 0.85f))
                    .pointerInput(clip.id) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                val deltaMs = (trimLeftDeltaPx / latestPxPerMs).roundToLong()
                                trimLeftDeltaPx = 0f
                                val maxShift = (latestClip.durationMs - 400L).coerceAtLeast(0L)
                                val safeDelta = deltaMs.coerceIn(-latestClip.startMs, maxShift)
                                latestOnTrim(latestClip.startMs + safeDelta, latestClip.durationMs - safeDelta)
                            },
                            onDragCancel = { trimLeftDeltaPx = 0f },
                            onHorizontalDrag = { change, amount ->
                                change.consume()
                                trimLeftDeltaPx += amount
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(2.5.dp)
                        .height(14.dp)
                        .background(Color.Black, CircleShape)
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(14.dp)
                    .background(accent.copy(alpha = 0.85f))
                    .pointerInput(clip.id) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                val deltaMs = (trimRightDeltaPx / latestPxPerMs).roundToLong()
                                trimRightDeltaPx = 0f
                                val nextDur = (latestClip.durationMs + deltaMs).coerceAtLeast(400L)
                                latestOnTrim(latestClip.startMs, nextDur)
                            },
                            onDragCancel = { trimRightDeltaPx = 0f },
                            onHorizontalDrag = { change, amount ->
                                change.consume()
                                trimRightDeltaPx += amount
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(2.5.dp)
                        .height(14.dp)
                        .background(Color.Black, CircleShape)
                )
            }
        }
    }
}

@Composable
private fun StudioContextActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    label: String,
    tint: Color,
    tag: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Surface(
        onClick = { if (enabled) onClick() },
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF161D2F),
        border = BorderStroke(1.dp, tint.copy(alpha = if (enabled) 0.45f else 0.14f)),
        modifier = Modifier.testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = tint
            )
        }
    }
}

@Composable
private fun StudioExportDialog(
    project: StudioProject,
    playheadMs: Long,
    onSaveProject: () -> Unit,
    onExportAudioMix: () -> Unit,
    onExportCompositeFrame: () -> Unit,
    onDismiss: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Studio exportieren & sichern") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Wähle, was du aus „${project.title}“ direkt in deine Mediathek exportieren möchtest:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    onClick = onExportAudioMix,
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF141C2E),
                    border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().testTag("studio_export_audio_mix")
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.AudioFile, null, tint = Color(0xFF34D399), modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Multi-Spur Audio-Mix (.wav)", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
                            Text("Mischt alle aktiven Audio-Spuren (A1, A2…) zeitgenau zusammen", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                Surface(
                    onClick = onExportCompositeFrame,
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF141C2E),
                    border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().testTag("studio_export_composite_png")
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Image, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Kompositions-Standbild (.png)", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
                            Text("Rendert V1 + V2 (PiP) + Text bei ${formatTimecode(playheadMs)} in 1280×720", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                Surface(
                    onClick = onSaveProject,
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF141C2E),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().testTag("studio_export_save_json")
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Save, null, tint = accent, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Studio-Projekt sichern (.studio.json)", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
                            Text("Speichert alle Spuren, Clips und PiP-Positionen im Workspace", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Schließen") }
        }
    )
}

private fun trackTypeColor(type: TrackType): Color = when (type) {
    TrackType.VIDEO -> Color(0xFF38BDF8)
    TrackType.TEXT -> Color(0xFFFBBF24)
    TrackType.AUDIO -> Color(0xFF34D399)
}

private fun formatTimecode(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val mins = (safe / 60_000L).toInt()
    val secs = ((safe % 60_000L) / 1000L).toInt()
    val tenths = ((safe % 1000L) / 100L).toInt()
    return String.format("%02d:%02d.%d", mins, secs, tenths)
}

private fun computeClipFadeEnvelope(clip: StudioClip, playheadMs: Long): Float {
    val elapsed = (playheadMs - clip.startMs).coerceAtLeast(0L)
    val remaining = (clip.endMs - playheadMs).coerceAtLeast(0L)
    var env = 1f
    if (clip.fadeInMs > 0L && elapsed < clip.fadeInMs) {
        env = minOf(env, (elapsed.toFloat() / clip.fadeInMs.toFloat()).coerceIn(0f, 1f))
    }
    if (clip.fadeOutMs > 0L && remaining < clip.fadeOutMs) {
        env = minOf(env, (remaining.toFloat() / clip.fadeOutMs.toFloat()).coerceIn(0f, 1f))
    }
    return env.coerceIn(0f, 1f)
}
