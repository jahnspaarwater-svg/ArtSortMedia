package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items as staggeredItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.AppSettings
import com.example.data.DetectedStorageVolume
import com.example.data.FileMetadataEngine
import com.example.data.FileOperations
import com.example.data.FsEntry
import com.example.data.LibraryAlbumGroup
import com.example.data.LinkedDeviceFolder
import com.example.data.MediaFileEntity
import com.example.data.MediaType
import com.example.data.rememberMediaAspectRatio
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.hypot

/**
 * Lightweight in-memory LRU cache for extracted Video frame thumbnails so the Gallery GridView
 * shows crisp video stills for both local workspace videos and SAF content:// device videos.
 */
object VideoThumbnailCache {
    private val cache = object : LruCache<String, Bitmap>(48) {}

    suspend fun loadFrame(context: Context, uriString: String): Bitmap? {
        cache.get(uriString)?.let { return it }
        return withContext(Dispatchers.IO) {
            val bmp = runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    val uri = Uri.parse(uriString)
                    if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                        retriever.setDataSource(uri.path)
                    } else {
                        retriever.setDataSource(context, uri)
                    }
                    retriever.getScaledFrameAtTime(
                        500_000L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        360,
                        360
                    ) ?: retriever.getFrameAtTime(0L)
                } finally {
                    runCatching { retriever.release() }
                }
            }.getOrNull()
            if (bmp != null) {
                cache.put(uriString, bmp)
            }
            bmp
        }
    }

    fun clear() {
        cache.evictAll()
    }
}

fun galleryAspectRatio(aspectMode: Int): Float = when (aspectMode) {
    1 -> 0.80f   // 4:5 Portrait Gallery
    2 -> 1.45f   // Wide Landscape
    else -> 1.0f // 1:1 Classic Square Gallery (also fallback while probing Original-Profil)
}

fun galleryAspectLabel(aspectMode: Int): String = when (aspectMode) {
    3 -> "Original"
    1 -> "4:5"
    2 -> "16:9"
    else -> "1:1"
}

fun gridColumnsLabel(cols: Int): String = when (cols) {
    1 -> "1× Groß"
    2 -> "2× Galerie"
    3 -> "3× Klassisch"
    4 -> "4× Kompakt"
    5 -> "5× Dicht"
    else -> "6× Übersicht"
}

/**
 * Pinch-to-Zoom on the Gallery Grid:
 * - Spread 2 fingers (scale > 1.28f) -> BIGGER tiles (fewer columns: 4 -> 3 -> 2 -> 1)
 * - Pinch 2 fingers (scale < 0.78f)  -> SMALLER tiles (more columns: 2 -> 3 -> 4 -> 5 -> 6)
 * Does not conflict with vertical scroll OR crisp 2-finger tap context menu!
 */
fun Modifier.pinchGridColumns(
    currentColumns: Int,
    onColumnsChanged: (Int) -> Unit
): Modifier = composed {
    val curCols by rememberUpdatedState(currentColumns)
    val curChange by rememberUpdatedState(onColumnsChanged)
    val haptic = LocalHapticFeedback.current

    pointerInput(Unit) {
        awaitPointerEventScope {
            var initialSpan = 0f
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val pressed = event.changes.filter { it.pressed }
                if (pressed.size == 2) {
                    val p0 = pressed[0].position
                    val p1 = pressed[1].position
                    val span = hypot(p0.x - p1.x, p0.y - p1.y)
                    if (initialSpan <= 10f) {
                        initialSpan = span.coerceAtLeast(10f)
                    } else {
                        val ratio = span / initialSpan
                        if (ratio >= 1.28f) {
                            val next = (curCols - 1).coerceIn(1, 6)
                            if (next != curCols) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                curChange(next)
                            }
                            initialSpan = span
                        } else if (ratio <= 0.78f) {
                            val next = (curCols + 1).coerceIn(1, 6)
                            if (next != curCols) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                curChange(next)
                            }
                            initialSpan = span
                        }
                    }
                } else {
                    initialSpan = 0f
                }
            }
        }
    }
}

/**
 * Compact Gallery Controls Bar:
 * - Mode Toggle: "Bibliothek" (Unified Device + Workspace Gallery) vs "Ordner" (Filesystem Tree)
 * - Variable Grid Density (- / 1..6 Spalten / +) + Aspect Ratio toggle (1:1 / 4:5 / 16:9)
 */
@Composable
fun GalleryControlsBar(
    libraryViewActive: Boolean,
    isGridView: Boolean,
    columns: Int,
    aspectMode: Int,
    onSetLibraryView: (Boolean) -> Unit,
    onSetColumns: (Int) -> Unit,
    onCycleAspect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Mode Pill Switcher: Bibliothek (Galerie) | Ordner
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF121827),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f))
        ) {
            Row(modifier = Modifier.padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                GallerySegmentPill(
                    label = "Bibliothek",
                    icon = Icons.Filled.PhotoLibrary,
                    selected = libraryViewActive,
                    accent = accent,
                    tag = "fm_mode_library_btn",
                    onClick = { onSetLibraryView(true) }
                )
                GallerySegmentPill(
                    label = "Ordner",
                    icon = Icons.Filled.Folder,
                    selected = !libraryViewActive,
                    accent = accent,
                    tag = "fm_mode_folders_btn",
                    onClick = { onSetLibraryView(false) }
                )
            }
        }

        Spacer(Modifier.weight(1f))

        // Variable Grid Size Controls (1..6 columns + aspect ratio) when in GridView or Library
        if (isGridView || libraryViewActive) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF121827),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.30f))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    IconButton(
                        onClick = { onSetColumns((columns - 1).coerceIn(1, 6)) },
                        enabled = columns > 1,
                        modifier = Modifier
                            .size(30.dp)
                            .testTag("fm_grid_bigger_btn")
                    ) {
                        Icon(
                            Icons.Filled.Add,
                            contentDescription = "Kacheln größer (weniger Spalten)",
                            tint = if (columns > 1) accent else Color.White.copy(alpha = 0.28f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Surface(
                        onClick = {
                            val next = if (columns >= 6) 1 else columns + 1
                            onSetColumns(next)
                        },
                        shape = RoundedCornerShape(8.dp),
                        color = accent.copy(alpha = 0.16f),
                        modifier = Modifier.testTag("fm_grid_cols_badge")
                    ) {
                        Text(
                            text = "${columns}×",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    IconButton(
                        onClick = { onSetColumns((columns + 1).coerceIn(1, 6)) },
                        enabled = columns < 6,
                        modifier = Modifier
                            .size(30.dp)
                            .testTag("fm_grid_smaller_btn")
                    ) {
                        Icon(
                            Icons.Filled.Remove,
                            contentDescription = "Kacheln kleiner (mehr Spalten)",
                            tint = if (columns < 6) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.28f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            val isOriginal = aspectMode == 3
            Surface(
                onClick = onCycleAspect,
                shape = RoundedCornerShape(10.dp),
                color = if (isOriginal) accent.copy(alpha = 0.22f) else Color(0xFF121827),
                border = BorderStroke(1.dp, if (isOriginal) accent else Color.White.copy(alpha = 0.12f)),
                modifier = Modifier.testTag("fm_grid_aspect_btn")
            ) {
                Text(
                    text = galleryAspectLabel(aspectMode),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    color = if (isOriginal) accent else Color(0xFFCBD5E1),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
private fun GallerySegmentPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accent: Color,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(9.dp),
        color = if (selected) accent.copy(alpha = 0.24f) else Color.Transparent,
        modifier = Modifier.testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accent else Color.White.copy(alpha = 0.65f),
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) Color.White else Color.White.copy(alpha = 0.72f)
            )
        }
    }
}

/**
 * Play-Policy Compliant Device Storage & Linked SAF Folders Strip:
 * Automatically shows detected storage volumes + permanently connected device folders (DCIM, Pictures, Downloads…)
 * and offers 1-tap SAF folder linking & resyncing.
 */
@Composable
fun DeviceLibrariesStrip(
    storageVolumes: List<DetectedStorageVolume>,
    linkedFolders: List<LinkedDeviceFolder>,
    isRecordingVoiceMemo: Boolean = false,
    onLinkDeviceFolder: () -> Unit,
    onPickPhotosVideos: () -> Unit,
    onResyncDeviceFolders: () -> Unit,
    onCaptureQuickPhoto: () -> Unit = {},
    onCaptureQuickVideo: () -> Unit = {},
    onToggleVoiceMemo: () -> Unit = {},
    onOpenPermissionsCenter: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF101625),
        border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.25f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.SdStorage,
                    contentDescription = null,
                    tint = Color(0xFF38BDF8),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                val volSummary = storageVolumes.firstOrNull()?.let { v ->
                    val freeStr = if (v.freeBytes > 0L) " · ${formatFileSize(v.freeBytes)} frei" else ""
                    "${v.label}$freeStr"
                } ?: "Gerätespeicher"
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (linkedFolders.isEmpty()) {
                            "Geräte-Bibliotheken ($volSummary)"
                        } else {
                            "${linkedFolders.size} Geräte-Ordner verbunden · $volSummary"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (linkedFolders.isEmpty()) {
                            "Verbinde DCIM, Bilder, Downloads oder Musik dauerhaft per sicherem Android-Zugriff"
                        } else {
                            linkedFolders.joinToString(" · ") { "📁 ${it.displayName}" }
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = Color(0xFF94A3B8),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onOpenPermissionsCenter,
                    modifier = Modifier
                        .size(30.dp)
                        .testTag("fm_open_permissions_btn")
                ) {
                    Icon(
                        Icons.Filled.Security,
                        contentDescription = "Berechtigungen & Gerätezugriff",
                        tint = Color(0xFF34D399),
                        modifier = Modifier.size(16.dp)
                    )
                }
                if (linkedFolders.isNotEmpty()) {
                    IconButton(
                        onClick = onResyncDeviceFolders,
                        modifier = Modifier
                            .size(30.dp)
                            .testTag("fm_resync_device_folders_btn")
                    ) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = "Geräte-Ordner aktualisieren",
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    onClick = onLinkDeviceFolder,
                    shape = RoundedCornerShape(9.dp),
                    color = accent.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                    modifier = Modifier.testTag("fm_connect_device_folder_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Filled.CreateNewFolder, null, tint = accent, modifier = Modifier.size(14.dp))
                        Text(
                            text = "+ Geräte-Ordner",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
                Surface(
                    onClick = onPickPhotosVideos,
                    shape = RoundedCornerShape(9.dp),
                    color = Color(0xFF172033),
                    border = BorderStroke(1.dp, Color(0xFFA78BFA).copy(alpha = 0.45f)),
                    modifier = Modifier.testTag("fm_pick_gallery_media_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Filled.Collections, null, tint = Color(0xFFA78BFA), modifier = Modifier.size(14.dp))
                        Text(
                            text = "Galerie",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }
                Surface(
                    onClick = onCaptureQuickPhoto,
                    shape = RoundedCornerShape(9.dp),
                    color = Color(0xFF172033),
                    border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.45f)),
                    modifier = Modifier.testTag("fm_quick_photo_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Filled.CameraAlt, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(14.dp))
                        Text(
                            text = "Foto",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }
                Surface(
                    onClick = onCaptureQuickVideo,
                    shape = RoundedCornerShape(9.dp),
                    color = Color(0xFF172033),
                    border = BorderStroke(1.dp, Color(0xFFFB7185).copy(alpha = 0.45f)),
                    modifier = Modifier.testTag("fm_quick_video_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Filled.Videocam, null, tint = Color(0xFFFB7185), modifier = Modifier.size(14.dp))
                        Text(
                            text = "Video",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }
                Surface(
                    onClick = onToggleVoiceMemo,
                    shape = RoundedCornerShape(9.dp),
                    color = if (isRecordingVoiceMemo) Color(0xFFEF4444).copy(alpha = 0.28f) else Color(0xFF172033),
                    border = BorderStroke(
                        1.dp,
                        if (isRecordingVoiceMemo) Color(0xFFEF4444) else Color(0xFF34D399).copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.testTag("fm_quick_voicememo_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isRecordingVoiceMemo) Icons.Filled.Stop else Icons.Filled.Mic,
                            contentDescription = null,
                            tint = if (isRecordingVoiceMemo) Color(0xFFF87171) else Color(0xFF34D399),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (isRecordingVoiceMemo) "Stoppen" else "Sprachmemo",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

/**
 * Floating Voice Memo Live Recording Pill with amplitude level bar, elapsed timer, Save & Cancel.
 */
@Composable
fun VoiceMemoRecordingPill(
    elapsedMs: Long,
    amplitude: Float,
    onStopAndSave: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sec = (elapsedMs / 1000L).coerceAtLeast(0L)
    val timerText = String.format("%02d:%02d", sec / 60L, sec % 60L)
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF1F1018).copy(alpha = 0.96f),
        border = BorderStroke(1.5.dp, Color(0xFFEF4444).copy(alpha = 0.85f)),
        shadowElevation = 10.dp,
        modifier = modifier
            .padding(horizontal = 16.dp)
            .testTag("voice_memo_recording_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFEF4444))
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Sprachmemo",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = timerText,
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFCA5A5)
                    )
                }
                Box(
                    modifier = Modifier
                        .width(120.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(Color.White.copy(alpha = 0.14f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(amplitude.coerceIn(0.06f, 1f))
                            .clip(RoundedCornerShape(99.dp))
                            .background(Color(0xFFEF4444))
                    )
                }
            }
            Surface(
                onClick = onCancel,
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.10f),
                modifier = Modifier
                    .size(34.dp)
                    .testTag("voice_memo_cancel_btn")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Close, contentDescription = "Aufnahme abbrechen", tint = Color.White, modifier = Modifier.size(17.dp))
                }
            }
            Surface(
                onClick = onStopAndSave,
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFEF4444),
                modifier = Modifier.testTag("voice_memo_save_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Filled.Stop, contentDescription = "Aufnahme speichern", tint = Color.White, modifier = Modifier.size(15.dp))
                    Text(
                        text = "Fertig",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

/**
 * Unified Gallery-Style Library GridView:
 * Displays album chips (All + every Device Folder / Workspace Folder) + full-bleed 1..6 column
 * pinch-to-zoom Gallery Grid across ALL media files (Images, Videos with live frames, Audio, Text).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GalleryLibraryGridBody(
    allLibraryFiles: List<MediaFileEntity>,
    albums: List<LibraryAlbumGroup>,
    selectedAlbumKey: String?,
    selectedIds: Set<Long>,
    settings: AppSettings,
    storageVolumes: List<DetectedStorageVolume>,
    linkedFolders: List<LinkedDeviceFolder>,
    isRecordingVoiceMemo: Boolean = false,
    onSelectAlbum: (String?) -> Unit,
    onSetGridColumns: (Int) -> Unit,
    onOpenMediaFile: (MediaFileEntity) -> Unit,
    onToggleSelectMediaId: (Long) -> Unit,
    onLongPressSelectMediaId: (Long) -> Unit,
    onLinkDeviceFolder: () -> Unit,
    onPickPhotosVideos: () -> Unit,
    onResyncDeviceFolders: () -> Unit,
    onCaptureQuickPhoto: () -> Unit = {},
    onCaptureQuickVideo: () -> Unit = {},
    onToggleVoiceMemo: () -> Unit = {},
    onOpenPermissionsCenter: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val cols = settings.fmGridColumns.coerceIn(1, 6)
    val useOriginalAspect = settings.fmGridAspectMode == 3
    val aspect = galleryAspectRatio(settings.fmGridAspectMode)
    val spacing = when {
        cols <= 2 -> 8.dp
        cols <= 4 -> 4.dp
        else -> 2.dp
    }
    val haptic = LocalHapticFeedback.current
    val accent = MaterialTheme.colorScheme.primary
    val inSelectMode = selectedIds.isNotEmpty()
    val gridPadding = PaddingValues(start = 8.dp, end = 72.dp, top = 4.dp, bottom = 148.dp)

    if (useOriginalAspect) {
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(cols),
            modifier = modifier
                .fillMaxSize()
                .pinchGridColumns(cols, onSetGridColumns)
                .testTag("fm_library_gallery_grid"),
            contentPadding = gridPadding,
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalItemSpacing = spacing
        ) {
            item(key = "__device_strip__", span = StaggeredGridItemSpan.FullLine) {
                DeviceLibrariesStrip(
                    storageVolumes = storageVolumes,
                    linkedFolders = linkedFolders,
                    isRecordingVoiceMemo = isRecordingVoiceMemo,
                    onLinkDeviceFolder = onLinkDeviceFolder,
                    onPickPhotosVideos = onPickPhotosVideos,
                    onResyncDeviceFolders = onResyncDeviceFolders,
                    onCaptureQuickPhoto = onCaptureQuickPhoto,
                    onCaptureQuickVideo = onCaptureQuickVideo,
                    onToggleVoiceMemo = onToggleVoiceMemo,
                    onOpenPermissionsCenter = onOpenPermissionsCenter,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            if (albums.isNotEmpty()) {
                item(key = "__albums_strip__", span = StaggeredGridItemSpan.FullLine) {
                    LibraryAlbumsStripRow(
                        allLibraryFiles = allLibraryFiles,
                        albums = albums,
                        selectedAlbumKey = selectedAlbumKey,
                        accent = accent,
                        onSelectAlbum = onSelectAlbum
                    )
                }
            }
            if (allLibraryFiles.isEmpty()) {
                item(key = "__empty_library__", span = StaggeredGridItemSpan.FullLine) {
                    GalleryEmptyLibraryState()
                }
            } else {
                staggeredItems(allLibraryFiles, key = { it.id }) { file ->
                    val isSelected = file.id in selectedIds
                    GalleryMediaTile(
                        file = file,
                        cols = cols,
                        aspect = aspect,
                        useOriginalAspect = true,
                        isSelected = isSelected,
                        showExtensions = settings.fmShowExtensions,
                        showSize = settings.fmShowFileSize,
                        onClick = {
                            if (inSelectMode) onToggleSelectMediaId(file.id)
                            else onOpenMediaFile(file)
                        },
                        onLongClick = {
                            if (settings.hapticFeedbackEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            onLongPressSelectMediaId(file.id)
                        }
                    )
                }
            }
        }
    } else {
        LazyVerticalGrid(
            columns = GridCells.Fixed(cols),
            modifier = modifier
                .fillMaxSize()
                .pinchGridColumns(cols, onSetGridColumns)
                .testTag("fm_library_gallery_grid"),
            contentPadding = gridPadding,
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalArrangement = Arrangement.spacedBy(spacing)
        ) {
            item(key = "__device_strip__", span = { GridItemSpan(maxLineSpan) }) {
                DeviceLibrariesStrip(
                    storageVolumes = storageVolumes,
                    linkedFolders = linkedFolders,
                    isRecordingVoiceMemo = isRecordingVoiceMemo,
                    onLinkDeviceFolder = onLinkDeviceFolder,
                    onPickPhotosVideos = onPickPhotosVideos,
                    onResyncDeviceFolders = onResyncDeviceFolders,
                    onCaptureQuickPhoto = onCaptureQuickPhoto,
                    onCaptureQuickVideo = onCaptureQuickVideo,
                    onToggleVoiceMemo = onToggleVoiceMemo,
                    onOpenPermissionsCenter = onOpenPermissionsCenter,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            if (albums.isNotEmpty()) {
                item(key = "__albums_strip__", span = { GridItemSpan(maxLineSpan) }) {
                    LibraryAlbumsStripRow(
                        allLibraryFiles = allLibraryFiles,
                        albums = albums,
                        selectedAlbumKey = selectedAlbumKey,
                        accent = accent,
                        onSelectAlbum = onSelectAlbum
                    )
                }
            }
            if (allLibraryFiles.isEmpty()) {
                item(key = "__empty_library__", span = { GridItemSpan(maxLineSpan) }) {
                    GalleryEmptyLibraryState()
                }
            } else {
                items(allLibraryFiles, key = { it.id }) { file ->
                    val isSelected = file.id in selectedIds
                    GalleryMediaTile(
                        file = file,
                        cols = cols,
                        aspect = aspect,
                        useOriginalAspect = false,
                        isSelected = isSelected,
                        showExtensions = settings.fmShowExtensions,
                        showSize = settings.fmShowFileSize,
                        onClick = {
                            if (inSelectMode) onToggleSelectMediaId(file.id)
                            else onOpenMediaFile(file)
                        },
                        onLongClick = {
                            if (settings.hapticFeedbackEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            onLongPressSelectMediaId(file.id)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryAlbumsStripRow(
    allLibraryFiles: List<MediaFileEntity>,
    albums: List<LibraryAlbumGroup>,
    selectedAlbumKey: String?,
    accent: Color,
    onSelectAlbum: (String?) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AlbumPreviewPill(
            label = "Alle (${allLibraryFiles.size})",
            coverUri = allLibraryFiles.firstOrNull { it.mediaType == MediaType.IMAGE || !it.previewUriString.isNullOrBlank() }
                ?.let { it.previewUriString ?: it.uriString },
            selected = selectedAlbumKey == null,
            accent = accent,
            tag = "fm_album_all",
            onClick = { onSelectAlbum(null) }
        )
        albums.forEach { album ->
            AlbumPreviewPill(
                label = "${album.label} (${album.itemCount})",
                coverUri = album.coverUris.firstOrNull(),
                selected = selectedAlbumKey == album.key,
                accent = accent,
                tag = "fm_album_${album.key.hashCode()}",
                onClick = { onSelectAlbum(if (selectedAlbumKey == album.key) null else album.key) }
            )
        }
    }
}

@Composable
private fun GalleryEmptyLibraryState() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            Icons.Filled.PhotoLibrary,
            contentDescription = null,
            tint = Color(0xFF64748B),
            modifier = Modifier.size(48.dp)
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Noch keine Medien in dieser Ansicht",
            style = MaterialTheme.typography.titleSmall,
            color = Color.White
        )
        Text(
            text = "Verbinde oben einen Geräte-Ordner (z.B. DCIM / Downloads) oder wähle Fotos & Videos.",
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF94A3B8)
        )
    }
}

@Composable
private fun AlbumPreviewPill(
    label: String,
    coverUri: String?,
    selected: Boolean,
    accent: Color,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accent.copy(alpha = 0.24f) else Color(0xFF121827),
        border = BorderStroke(1.dp, if (selected) accent else Color.White.copy(alpha = 0.10f)),
        modifier = Modifier.testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (coverUri != null) {
                AsyncImage(
                    model = Uri.parse(coverUri),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                )
            } else {
                Icon(
                    Icons.Filled.FolderOpen,
                    contentDescription = null,
                    tint = if (selected) accent else Color(0xFF94A3B8),
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) Color.White else Color(0xFFCBD5E1),
                maxLines = 1
            )
        }
    }
}

/**
 * Full-bleed Gallery Tile for MediaFileEntity (Images, Videos with live extracted frames, Audio, Text).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GalleryMediaTile(
    file: MediaFileEntity,
    cols: Int,
    aspect: Float,
    useOriginalAspect: Boolean = false,
    isSelected: Boolean,
    showExtensions: Boolean,
    showSize: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary
    val tint = mediaTypeColor(file.mediaType)
    val radius = when {
        cols <= 2 -> 14.dp
        cols <= 4 -> 8.dp
        else -> 4.dp
    }
    val displayTitle = if (showExtensions || !file.name.contains('.')) file.name else file.name.substringBeforeLast('.')

    val isVisualMedia = file.mediaType == MediaType.IMAGE || file.mediaType == MediaType.VIDEO
    val resolvedAspect = rememberMediaAspectRatio(
        uriString = if (isVisualMedia) (file.previewUriString ?: file.uriString) else null,
        isVideo = file.mediaType == MediaType.VIDEO && file.previewUriString.isNullOrBlank(),
        enabled = useOriginalAspect && isVisualMedia,
        fallback = aspect
    )
    val tileAspect = if (useOriginalAspect && isVisualMedia) resolvedAspect else aspect

    val videoThumb by produceState<Bitmap?>(initialValue = null, key1 = file.uriString, key2 = file.mediaType) {
        if (file.mediaType == MediaType.VIDEO && file.previewUriString.isNullOrBlank()) {
            value = VideoThumbnailCache.loadFrame(context, file.uriString)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(tileAspect)
            .clip(RoundedCornerShape(radius))
            .background(Color(0xFF111624))
            .border(
                width = if (isSelected) 2.5.dp else 0.7.dp,
                color = if (isSelected) accent else Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(radius)
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .testTag("gallery_media_tile_${file.id}")
    ) {
        // 1. Visual Media Surface
        when (file.mediaType) {
            MediaType.IMAGE -> {
                AsyncImage(
                    model = Uri.parse(file.previewUriString ?: file.uriString),
                    contentDescription = file.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            MediaType.VIDEO -> {
                val preview = file.previewUriString
                when {
                    !preview.isNullOrBlank() -> {
                        AsyncImage(
                            model = Uri.parse(preview),
                            contentDescription = file.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    videoThumb != null -> {
                        Image(
                            bitmap = videoThumb!!.asImageBitmap(),
                            contentDescription = file.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    else -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF132238), Color(0xFF0C1220))
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Videocam, null, tint = tint, modifier = Modifier.size(if (cols <= 2) 42.dp else 26.dp))
                        }
                    }
                }
            }
            MediaType.AUDIO -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(tint.copy(alpha = 0.28f), Color(0xFF0E1422))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (!file.previewUriString.isNullOrBlank()) {
                        AsyncImage(
                            model = Uri.parse(file.previewUriString),
                            contentDescription = file.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(Icons.Filled.AudioFile, null, tint = tint, modifier = Modifier.size(if (cols <= 2) 42.dp else 24.dp))
                    }
                }
            }
            MediaType.TEXT -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF131929))
                        .padding(if (cols <= 2) 12.dp else 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Filled.Description, null, tint = tint, modifier = Modifier.size(if (cols <= 2) 22.dp else 15.dp))
                    if (cols <= 4 && file.textPreview.isNotBlank()) {
                        Text(
                            text = file.textPreview.take(if (cols == 1) 240 else 90),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = if (cols <= 2) 11.sp else 9.sp),
                            color = Color(0xFFCBD5E1),
                            maxLines = if (cols <= 2) 6 else 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 2. Top-Right Badges (Video Duration / Star / Selection Check)
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(if (cols <= 3) 6.dp else 3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (file.isStarred && cols <= 4 && !isSelected) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Star, null, tint = Color(0xFFFBBF24), modifier = Modifier.size(13.dp))
                }
            }
            if (file.mediaType == MediaType.VIDEO) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.68f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(11.dp))
                        if (file.durationMs > 0L && cols <= 4) {
                            Text(
                                text = formatCompactDuration(file.durationMs),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                fontFamily = JetBrainsMonoFamily,
                                color = Color.White
                            )
                        }
                    }
                }
            }
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Check, contentDescription = "Markiert", tint = Color(0xFF0A0D14), modifier = Modifier.size(15.dp))
                }
            }
        }

        // 3. Selection dim veil
        if (isSelected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(accent.copy(alpha = 0.16f))
            )
        }

        // 4. Bottom Gradient Caption (Hidden automatically at ultra-dense 5–6 cols for clean gallery mosaic!)
        if (cols <= 4) {
            val tags = remember(file.tagsCsv) { FileMetadataEngine.parseTagsCsv(file.tagsCsv) }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))
                        )
                    )
                    .padding(horizontal = if (cols <= 2) 10.dp else 6.dp, vertical = if (cols <= 2) 8.dp else 4.dp)
            ) {
                Text(
                    text = displayTitle,
                    style = if (cols <= 2) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (cols <= 2) {
                    val sub = buildList {
                        if (showSize && file.sizeBytes > 0L) add(formatFileSize(file.sizeBytes))
                        if (tags.isNotEmpty()) add(tags.take(3).joinToString(" "))
                        else add(File(file.folderPath).name.ifBlank { file.folderPath })
                    }.joinToString(" · ")
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = if (tags.isNotEmpty()) accent else Color(0xFFCBD5E1),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Full-bleed Variable Gallery GridView for Filesystem Folders (`FsEntry`):
 * Supports 1..6 columns, pinch-to-zoom, 2×2 folder photo mosaics, and live video thumbnails!
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GalleryFolderGridBody(
    entries: List<FsEntry>,
    selectedPaths: Set<String>,
    settings: AppSettings,
    onSetGridColumns: (Int) -> Unit,
    onOpenEntry: (FsEntry) -> Unit,
    onToggleSelect: (String) -> Unit,
    onLongPressRange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val cols = settings.fmGridColumns.coerceIn(1, 6)
    val useOriginalAspect = settings.fmGridAspectMode == 3
    val aspect = galleryAspectRatio(settings.fmGridAspectMode)
    val spacing = when {
        cols <= 2 -> 8.dp
        cols <= 4 -> 4.dp
        else -> 2.dp
    }
    val haptic = LocalHapticFeedback.current
    val inSelectMode = selectedPaths.isNotEmpty()
    val gridPadding = PaddingValues(start = 8.dp, end = 72.dp, top = 4.dp, bottom = 148.dp)

    if (useOriginalAspect) {
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(cols),
            modifier = modifier
                .fillMaxSize()
                .pinchGridColumns(cols, onSetGridColumns)
                .testTag("fm_folder_gallery_grid"),
            contentPadding = gridPadding,
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalItemSpacing = spacing
        ) {
            staggeredItems(entries, key = { it.file.absolutePath }) { entry ->
                val isSelected = entry.file.absolutePath in selectedPaths
                GalleryFsTile(
                    entry = entry,
                    cols = cols,
                    aspect = aspect,
                    useOriginalAspect = true,
                    isSelected = isSelected,
                    settings = settings,
                    onClick = {
                        if (inSelectMode) onToggleSelect(entry.file.absolutePath)
                        else onOpenEntry(entry)
                    },
                    onLongClick = {
                        if (settings.hapticFeedbackEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        if (inSelectMode) onLongPressRange(entry.file.absolutePath)
                        else onToggleSelect(entry.file.absolutePath)
                    }
                )
            }
        }
    } else {
        LazyVerticalGrid(
            columns = GridCells.Fixed(cols),
            modifier = modifier
                .fillMaxSize()
                .pinchGridColumns(cols, onSetGridColumns)
                .testTag("fm_folder_gallery_grid"),
            contentPadding = gridPadding,
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalArrangement = Arrangement.spacedBy(spacing)
        ) {
            items(entries, key = { it.file.absolutePath }) { entry ->
                val isSelected = entry.file.absolutePath in selectedPaths
                GalleryFsTile(
                    entry = entry,
                    cols = cols,
                    aspect = aspect,
                    useOriginalAspect = false,
                    isSelected = isSelected,
                    settings = settings,
                    onClick = {
                        if (inSelectMode) onToggleSelect(entry.file.absolutePath)
                        else onOpenEntry(entry)
                    },
                    onLongClick = {
                        if (settings.hapticFeedbackEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        if (inSelectMode) onLongPressRange(entry.file.absolutePath)
                        else onToggleSelect(entry.file.absolutePath)
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GalleryFsTile(
    entry: FsEntry,
    cols: Int,
    aspect: Float,
    useOriginalAspect: Boolean = false,
    isSelected: Boolean,
    settings: AppSettings,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary
    val tint = if (entry.isDir) accent else entry.mediaType?.let { mediaTypeColor(it) } ?: Color(0xFF94A3B8)
    val radius = when {
        cols <= 2 -> 14.dp
        cols <= 4 -> 8.dp
        else -> 4.dp
    }
    val fileUri = remember(entry.file.absolutePath) { Uri.fromFile(entry.file) }

    val isVisualMedia = !entry.isDir && (entry.mediaType == MediaType.IMAGE || entry.mediaType == MediaType.VIDEO)
    val resolvedAspect = rememberMediaAspectRatio(
        uriString = if (isVisualMedia) fileUri.toString() else null,
        isVideo = entry.mediaType == MediaType.VIDEO,
        enabled = useOriginalAspect && isVisualMedia,
        fallback = aspect
    )
    val tileAspect = if (useOriginalAspect && isVisualMedia) resolvedAspect else aspect

    // For folders: load up to 4 image files inside to render a 2×2 Gallery Album mosaic!
    val folderThumbs by produceState<List<Uri>>(initialValue = emptyList(), key1 = entry.file.absolutePath, key2 = entry.isDir) {
        if (entry.isDir) {
            value = withContext(Dispatchers.IO) {
                entry.file.listFiles().orEmpty()
                    .asSequence()
                    .filter { it.isFile && FileOperations.classifyFile(it) == MediaType.IMAGE }
                    .take(4)
                    .map { Uri.fromFile(it) }
                    .toList()
            }
        }
    }

    val videoThumb by produceState<Bitmap?>(initialValue = null, key1 = entry.file.absolutePath, key2 = entry.mediaType) {
        if (!entry.isDir && entry.mediaType == MediaType.VIDEO) {
            value = VideoThumbnailCache.loadFrame(context, fileUri.toString())
        }
    }

    val displayName = if (entry.isDir || settings.fmShowExtensions || !entry.file.name.contains('.')) {
        entry.file.name
    } else {
        entry.file.name.substringBeforeLast('.')
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(tileAspect)
            .clip(RoundedCornerShape(radius))
            .background(Color(0xFF111624))
            .border(
                width = if (isSelected) 2.5.dp else 0.7.dp,
                color = if (isSelected) accent else Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(radius)
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .testTag("gallery_fs_tile_${entry.file.name}")
    ) {
        when {
            entry.isDir -> {
                if (folderThumbs.isNotEmpty()) {
                    FolderMosaicPreview(uris = folderThumbs)
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(tint.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Folder,
                            contentDescription = entry.file.name,
                            tint = accent,
                            modifier = Modifier.size(if (cols <= 2) 44.dp else 28.dp)
                        )
                    }
                }
            }
            entry.mediaType == MediaType.IMAGE && entry.file.extension.equals("gif", ignoreCase = true) -> {
                AnimatedGifPreviewView(
                    file = entry.file,
                    modifier = Modifier.fillMaxSize()
                )
            }
            entry.mediaType == MediaType.IMAGE -> {
                AsyncImage(
                    model = fileUri,
                    contentDescription = entry.file.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            entry.mediaType == MediaType.VIDEO -> {
                if (videoThumb != null) {
                    Image(
                        bitmap = videoThumb!!.asImageBitmap(),
                        contentDescription = entry.file.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.linearGradient(listOf(Color(0xFF132238), Color(0xFF0C1220)))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Videocam, null, tint = tint, modifier = Modifier.size(if (cols <= 2) 40.dp else 24.dp))
                    }
                }
            }
            com.example.data.Model3DPreviewAndGifEngine.is3DModelFile(entry.file) -> {
                val companionGif = remember(entry.file.absolutePath, entry.lastModified) {
                    com.example.data.Model3DPreviewAndGifEngine.findExistingPreviewGif(entry.file)
                }
                if (companionGif != null) {
                    AnimatedGifPreviewView(
                        file = companionGif,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.radialGradient(listOf(Color(0xFF14313D), Color(0xFF0A111D)))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ViewInAr,
                            contentDescription = entry.file.name,
                            tint = Color(0xFF2DD4BF),
                            modifier = Modifier.size(if (cols <= 2) 42.dp else 26.dp)
                        )
                    }
                }
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(tint.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = entry.mediaType?.let { mediaTypeIcon(it) } ?: Icons.Filled.Description,
                        contentDescription = entry.file.name,
                        tint = tint,
                        modifier = Modifier.size(if (cols <= 2) 38.dp else 24.dp)
                    )
                }
            }
        }

        // Top-right video / 3D / GIF / folder count / selection badge
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(if (cols <= 3) 6.dp else 3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (entry.isDir) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.68f)
                ) {
                    Text(
                        text = "${entry.childCount}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        fontFamily = JetBrainsMonoFamily,
                        color = accent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            } else if (com.example.data.Model3DPreviewAndGifEngine.is3DModelFile(entry.file)) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xFF2DD4BF).copy(alpha = 0.90f)
                ) {
                    Text(
                        text = "3D·${com.example.data.Model3DPreviewAndGifEngine.formatTagFor(entry.file)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                        fontFamily = JetBrainsMonoFamily,
                        color = Color(0xFF061018),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            } else if (entry.file.extension.equals("gif", ignoreCase = true)) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xFFC084FC).copy(alpha = 0.90f)
                ) {
                    Text(
                        text = "GIF",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                        fontFamily = JetBrainsMonoFamily,
                        color = Color(0xFF061018),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            } else if (entry.mediaType == MediaType.VIDEO) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.68f)
                ) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = "Video",
                        tint = Color.White,
                        modifier = Modifier.padding(2.dp).size(12.dp)
                    )
                }
            }
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Check, contentDescription = "Markiert", tint = Color(0xFF0A0D14), modifier = Modifier.size(15.dp))
                }
            }
        }

        if (isSelected) {
            Box(modifier = Modifier.fillMaxSize().background(accent.copy(alpha = 0.16f)))
        }

        // Bottom caption (always shown on folders; shown on files for cols <= 4)
        if (entry.isDir || cols <= 4) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.84f)))
                    )
                    .padding(horizontal = if (cols <= 2) 10.dp else 6.dp, vertical = if (cols <= 2) 7.dp else 4.dp)
            ) {
                Text(
                    text = displayName,
                    style = if (cols <= 2) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (cols <= 2 && (entry.isDir || settings.fmShowFileSize)) {
                    Text(
                        text = if (entry.isDir) "${entry.childCount} Elemente" else formatFileSize(entry.sizeBytes),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = Color(0xFFCBD5E1)
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderMosaicPreview(uris: List<Uri>) {
    if (uris.size == 1) {
        AsyncImage(
            model = uris[0],
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    } else {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(1.5.dp)) {
            Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(1.5.dp)) {
                AsyncImage(model = uris[0], contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxHeight())
                AsyncImage(model = uris.getOrElse(1) { uris[0] }, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxHeight())
            }
            if (uris.size >= 3) {
                Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(1.5.dp)) {
                    AsyncImage(model = uris[2], contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxHeight())
                    AsyncImage(model = uris.getOrElse(3) { uris[0] }, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

private fun formatCompactDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%d:%02d".format(mins, secs)
}
