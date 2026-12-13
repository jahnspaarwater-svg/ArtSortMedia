package com.example.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FlipToBack
import androidx.compose.material.icons.filled.FlipToFront
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import com.example.ui.components.twoFingerContextMenu
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.MediaCollectionEntity
import com.example.data.MediaFileEntity
import com.example.data.MediaType
import com.example.data.OfflineWebFileKind
import com.example.data.WebCanvasBlock
import com.example.data.WebCanvasBlockType
import com.example.data.WebCanvasDocument
import com.example.data.WebCanvasEngine
import com.example.data.WebCanvasTheme
import com.example.ui.components.CollectionBadgeAvatar
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.RandomAccessFile
import kotlin.math.roundToInt

private fun parseSafeColor(hex: String, fallback: Color): Color {
    return runCatching {
        Color(android.graphics.Color.parseColor(hex))
    }.getOrDefault(fallback)
}

private fun snapToStep(value: Float, enabled: Boolean, step: Float = 12f): Float {
    if (!enabled) return value
    return (value / step).roundToInt() * step
}

// =============================================================================
// 1. FLOATING PLAYLIST LONG-PRESS DROPDOWN MENU
// =============================================================================

@Composable
fun FloatingPlaylistDropdownOverlay(
    collection: MediaCollectionEntity,
    files: List<MediaFileEntity>,
    hasSavedCanvas: Boolean,
    onOpenInWebCanvas: () -> Unit,
    onOpenInOfflineBrowser: () -> Unit,
    onOpenInVideoStudio: () -> Unit,
    onOpenPlaylistSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }

    val accent = remember(collection.colorHex) { Color(collection.colorHex) }
    val imgCount = remember(files) { files.count { it.mediaType == MediaType.IMAGE } }
    val vidCount = remember(files) { files.count { it.mediaType == MediaType.VIDEO } }
    val audCount = remember(files) { files.count { it.mediaType == MediaType.AUDIO } }
    val txtCount = remember(files) { files.count { it.mediaType == MediaType.TEXT } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.58f))
            .clickable(onClick = onDismiss)
            .zIndex(60f),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF101624),
            border = BorderStroke(1.3.dp, accent.copy(alpha = 0.65f)),
            shadowElevation = 24.dp,
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 380.dp)
                .fillMaxWidth()
                .clickable(enabled = false) {}
                .testTag("floating_playlist_dropdown")
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CollectionBadgeAvatar(
                        iconKey = collection.iconKey,
                        kind = collection.kind,
                        accentColor = accent,
                        isActive = true,
                        size = 48.dp,
                        contentDescription = collection.name
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = collection.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$imgCount Bilder · $vidCount Videos · $audCount Audio · $txtCount Texte",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF94A3B8)
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Menü schließen", tint = Color(0xFF94A3B8))
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                PlaylistDropdownActionRow(
                    icon = Icons.Default.DashboardCustomize,
                    title = if (hasSavedCanvas) "Web-Canvas weiterbearbeiten" else "Auf Web-Canvas anordnen",
                    subtitle = "Bilder, Videos, Audio & Text frei per Drag & Drop platzieren und skalieren",
                    accent = Color(0xFF38BDF8),
                    highlighted = true,
                    testTag = "dropdown_open_web_canvas",
                    onClick = onOpenInWebCanvas
                )

                PlaylistDropdownActionRow(
                    icon = Icons.Default.Language,
                    title = "Im Offline-Browser öffnen",
                    subtitle = if (hasSavedCanvas) "Gespeicherte Offline-HTML-Website anzeigen" else "Standard-HTML erzeugen & sofort offline anzeigen",
                    accent = Color(0xFF34D399),
                    highlighted = false,
                    testTag = "dropdown_open_offline_browser",
                    onClick = onOpenInOfflineBrowser
                )

                PlaylistDropdownActionRow(
                    icon = Icons.Default.Movie,
                    title = "Im Video-Editor (Studio) öffnen",
                    subtitle = "Alle Medien auf Spuren laden, schneiden & kombinieren",
                    accent = Color(0xFFF59E0B),
                    highlighted = false,
                    testTag = "dropdown_open_video_studio",
                    onClick = onOpenInVideoStudio
                )

                PlaylistDropdownActionRow(
                    icon = Icons.Default.Settings,
                    title = "Playlist-Einstellungen",
                    subtitle = "Icon, Farbe, Verhalten & Floating-Button konfigurieren",
                    accent = Color(0xFFA78BFA),
                    highlighted = false,
                    testTag = "dropdown_open_playlist_settings",
                    onClick = onOpenPlaylistSettings
                )
            }
        }
    }
}

@Composable
private fun PlaylistDropdownActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    highlighted: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (highlighted) accent.copy(alpha = 0.16f) else Color(0xFF172033),
        border = BorderStroke(
            width = if (highlighted) 1.3.dp else 1.dp,
            color = if (highlighted) accent.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.08f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(21.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF94A3B8),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// =============================================================================
// 2. INTERACTIVE DRAG & DROP + SCALABLE WEB-CANVAS STUDIO
// =============================================================================

@Composable
fun WebCanvasStudioScreen(
    document: WebCanvasDocument,
    allLibraryFiles: List<MediaFileEntity>,
    onUpdateDocument: (WebCanvasDocument) -> Unit,
    onSaveHtml: () -> Unit,
    onPreviewInBrowser: () -> Unit,
    onAddLibraryFile: (MediaFileEntity) -> Unit,
    onEditBlockInAppEditor: (WebCanvasBlock) -> Unit,
    onSendToVideoStudio: (List<WebCanvasBlock>) -> Unit,
    onOpenRecipeCalculator: () -> Unit = {},
    onOpenTimerAlarm: () -> Unit = {},
    onClose: () -> Unit
) {
    BackHandler { onClose() }

    var selectedBlockId by remember(document.id) { mutableStateOf<String?>(null) }
    var showAddMediaDialog by remember { mutableStateOf(false) }
    var editingTextBlock by remember { mutableStateOf<WebCanvasBlock?>(null) }
    var showCanvasSettingsDialog by remember { mutableStateOf(false) }
    var pieMenuAnchor by remember(document.id) { mutableStateOf<Offset?>(null) }

    val selectedBlock = remember(document.blocks, selectedBlockId) {
        document.blocks.firstOrNull { it.id == selectedBlockId }
    }
    val theme = document.theme
    val canvasBg = remember(theme) { parseSafeColor(theme.bgHex, Color(0xFF0B0F19)) }
    val canvasAccent = remember(theme) { parseSafeColor(theme.accentHex, Color(0xFF38BDF8)) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = Color(0xFF070A12),
        topBar = {
            Surface(
                color = Color(0xFF0E1422),
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("web_canvas_back_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück", tint = Color.White)
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showCanvasSettingsDialog = true }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                .testTag("web_canvas_title_btn")
                        ) {
                            Text(
                                text = document.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Web-Canvas · ${document.blocks.size} Elemente · ${theme.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF94A3B8),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = { onUpdateDocument(document.copy(showGrid = !document.showGrid)) },
                            modifier = Modifier.testTag("web_canvas_grid_toggle")
                        ) {
                            Icon(
                                Icons.Default.GridOn,
                                contentDescription = "Raster umschalten",
                                tint = if (document.showGrid) canvasAccent else Color(0xFF64748B)
                            )
                        }

                        IconButton(
                            onClick = { showCanvasSettingsDialog = true },
                            modifier = Modifier.testTag("web_canvas_theme_btn")
                        ) {
                            Icon(Icons.Default.Palette, contentDescription = "Thema & Seite", tint = Color(0xFFE2E8F0))
                        }

                        IconButton(
                            onClick = onOpenTimerAlarm,
                            modifier = Modifier.testTag("web_canvas_timer_btn")
                        ) {
                            Icon(Icons.Default.Timer, contentDescription = "Parallel-Timer & Wecker", tint = Color(0xFFF59E0B))
                        }

                        IconButton(
                            onClick = onPreviewInBrowser,
                            modifier = Modifier.testTag("web_canvas_preview_btn")
                        ) {
                            Icon(Icons.Default.Public, contentDescription = "Im Offline-Browser ansehen", tint = Color(0xFF34D399))
                        }

                        Button(
                            onClick = onSaveHtml,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = canvasAccent, contentColor = Color(0xFF071019)),
                            modifier = Modifier.testTag("web_canvas_save_btn")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("HTML", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        bottomBar = {
            Surface(
                color = Color(0xFF0E1422),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                shadowElevation = 12.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                if (selectedBlock == null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CanvasDockButton(
                            icon = Icons.Default.TextFields,
                            label = "+ Text / Rezept",
                            accent = Color(0xFF38BDF8),
                            testTag = "canvas_add_text_btn"
                        ) {
                            val maxY = document.blocks.maxOfOrNull { it.yDp + it.heightDp } ?: 16f
                            val maxZ = (document.blocks.maxOfOrNull { it.zIndex } ?: 0) + 1
                            val fresh = WebCanvasBlock(
                                type = WebCanvasBlockType.TEXT,
                                title = "Neuer Abschnitt",
                                textContent = "- Zutat oder Punkt 1\n- Zutat oder Punkt 2\n\nZubereitung oder Notiz hier eintragen.",
                                xDp = 16f,
                                yDp = maxY + 16f,
                                widthDp = 328f,
                                heightDp = 160f,
                                zIndex = maxZ,
                                cardBgHex = theme.surfaceHex,
                                textColorHex = theme.textHex
                            )
                            onUpdateDocument(
                                document.copy(
                                    blocks = document.blocks + fresh,
                                    canvasHeightDp = maxOf(document.canvasHeightDp, fresh.yDp + fresh.heightDp + 180f)
                                )
                            )
                            selectedBlockId = fresh.id
                            editingTextBlock = fresh
                        }

                        CanvasDockButton(
                            icon = Icons.Default.RestaurantMenu,
                            label = "+ Rezept & Nährwerte",
                            accent = Color(0xFFFB7185),
                            testTag = "canvas_add_recipe_btn"
                        ) {
                            onOpenRecipeCalculator()
                        }

                        CanvasDockButton(
                            icon = Icons.Default.AddPhotoAlternate,
                            label = "+ Medien",
                            accent = Color(0xFF34D399),
                            testTag = "canvas_add_media_btn"
                        ) {
                            showAddMediaDialog = true
                        }

                        CanvasDockButton(
                            icon = Icons.Default.Movie,
                            label = "Alles → Video-Editor",
                            accent = Color(0xFFF59E0B),
                            testTag = "canvas_all_to_studio_btn"
                        ) {
                            onSendToVideoStudio(document.blocks)
                        }

                        CanvasDockButton(
                            icon = Icons.Default.Language,
                            label = "Offline-Browser",
                            accent = Color(0xFFA78BFA),
                            testTag = "canvas_open_browser_btn"
                        ) {
                            onPreviewInBrowser()
                        }
                    }
                } else {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${selectedBlock.type.label}: ${selectedBlock.title.ifBlank { "Ohne Titel" }}  (${selectedBlock.widthDp.roundToInt()}×${selectedBlock.heightDp.roundToInt()})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = canvasAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { selectedBlockId = null },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("Fertig", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CanvasDockButton(
                                icon = Icons.Default.Edit,
                                label = "Bearbeiten",
                                accent = Color(0xFF38BDF8),
                                testTag = "canvas_edit_selected_btn"
                            ) {
                                if (selectedBlock.type == WebCanvasBlockType.TEXT) {
                                    editingTextBlock = selectedBlock
                                } else {
                                    onEditBlockInAppEditor(selectedBlock)
                                }
                            }

                            CanvasDockButton(
                                icon = Icons.Default.Movie,
                                label = "→ Video-Editor",
                                accent = Color(0xFFF59E0B),
                                testTag = "canvas_selected_to_studio_btn"
                            ) {
                                onSendToVideoStudio(listOf(selectedBlock))
                            }

                            CanvasDockButton(
                                icon = Icons.Default.FlipToFront,
                                label = "Vorne",
                                accent = Color(0xFF94A3B8),
                                testTag = "canvas_z_front_btn"
                            ) {
                                val topZ = (document.blocks.maxOfOrNull { it.zIndex } ?: 1) + 1
                                onUpdateDocument(
                                    document.copy(blocks = document.blocks.map {
                                        if (it.id == selectedBlock.id) it.copy(zIndex = topZ) else it
                                    })
                                )
                            }

                            CanvasDockButton(
                                icon = Icons.Default.FlipToBack,
                                label = "Hinten",
                                accent = Color(0xFF94A3B8),
                                testTag = "canvas_z_back_btn"
                            ) {
                                val minZ = (document.blocks.minOfOrNull { it.zIndex } ?: 1) - 1
                                onUpdateDocument(
                                    document.copy(blocks = document.blocks.map {
                                        if (it.id == selectedBlock.id) it.copy(zIndex = minZ.coerceAtLeast(0)) else it
                                    })
                                )
                            }

                            CanvasDockButton(
                                icon = Icons.Default.ContentCopy,
                                label = "Duplizieren",
                                accent = Color(0xFF34D399),
                                testTag = "canvas_duplicate_btn"
                            ) {
                                val topZ = (document.blocks.maxOfOrNull { it.zIndex } ?: 1) + 1
                                val copy = selectedBlock.copy(
                                    id = java.util.UUID.randomUUID().toString().take(8),
                                    xDp = (selectedBlock.xDp + 18f).coerceAtMost(document.canvasWidthDp - 80f),
                                    yDp = selectedBlock.yDp + 24f,
                                    zIndex = topZ
                                )
                                onUpdateDocument(
                                    document.copy(
                                        blocks = document.blocks + copy,
                                        canvasHeightDp = maxOf(document.canvasHeightDp, copy.yDp + copy.heightDp + 160f)
                                    )
                                )
                                selectedBlockId = copy.id
                            }

                            CanvasDockButton(
                                icon = Icons.Default.Delete,
                                label = "Entfernen",
                                accent = Color(0xFFEF4444),
                                testTag = "canvas_delete_btn"
                            ) {
                                onUpdateDocument(
                                    document.copy(blocks = document.blocks.filterNot { it.id == selectedBlock.id })
                                )
                                selectedBlockId = null
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(Color(0xFF070A12))
                .twoFingerContextMenu(enabled = pieMenuAnchor == null) { anchor ->
                    pieMenuAnchor = anchor
                },
            contentAlignment = Alignment.TopCenter
        ) {
            val pieViewportW = constraints.maxWidth.toFloat()
            val pieViewportH = constraints.maxHeight.toFloat()
            val maxCanvasW = maxWidth.coerceAtMost(720.dp)
            val scaleFactor = (maxCanvasW.value / document.canvasWidthDp).coerceIn(0.8f, 2.2f)
            val scaledHeightDp = (document.canvasHeightDp * scaleFactor).dp
            val density = LocalDensity.current

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .width(maxCanvasW)
                        .height(scaledHeightDp)
                        .background(canvasBg)
                        .pointerInput(Unit) {
                            detectTapGestures(onTap = { selectedBlockId = null })
                        }
                        .testTag("web_canvas_stage")
                ) {
                    // Optional subtle alignment grid
                    if (document.showGrid) {
                        val gridColor = if (theme == WebCanvasTheme.RECIPE_PAPER) {
                            Color.Black.copy(alpha = 0.06f)
                        } else {
                            Color.White.copy(alpha = 0.05f)
                        }
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val stepPx = with(density) { (24f * scaleFactor).dp.toPx() }.coerceAtLeast(16f)
                            var x = stepPx
                            while (x < size.width) {
                                drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                                x += stepPx
                            }
                            var y = stepPx
                            while (y < size.height) {
                                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                                y += stepPx
                            }
                        }
                    }

                    // Render every draggable & freely resizable Canvas block
                    document.blocks.sortedBy { it.zIndex }.forEach { block ->
                        InteractiveCanvasBlockCard(
                            block = block,
                            isSelected = block.id == selectedBlockId,
                            scaleFactor = scaleFactor,
                            canvasWidthDp = document.canvasWidthDp,
                            snapEnabled = document.showGrid,
                            accentColor = canvasAccent,
                            onSelect = { selectedBlockId = block.id },
                            onDoubleTapEdit = {
                                selectedBlockId = block.id
                                if (block.type == WebCanvasBlockType.TEXT) {
                                    editingTextBlock = block
                                } else {
                                    onEditBlockInAppEditor(block)
                                }
                            },
                            onCommitGeometry = { newX, newY, newW, newH ->
                                val nextCanvasH = maxOf(document.canvasHeightDp, newY + newH + 180f)
                                onUpdateDocument(
                                    document.copy(
                                        canvasHeightDp = nextCanvasH,
                                        blocks = document.blocks.map { item ->
                                            if (item.id == block.id) {
                                                item.copy(xDp = newX, yDp = newY, widthDp = newW, heightDp = newH)
                                            } else item
                                        }
                                    )
                                )
                            }
                        )
                    }
                }
            }

            com.example.ui.components.RadialPieTriggerPill(
                label = "Pi-Menü",
                accent = Color(0xFF06B6D4),
                testTagName = "web_canvas_pie_btn",
                onClick = { pieMenuAnchor = Offset.Zero },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp)
            )

            pieMenuAnchor?.let { anchor ->
                val hasSel = selectedBlock != null
                val rings = remember(document.showGrid, hasSel) {
                    listOf(
                        com.example.ui.components.RadialPieRing(
                            label = "Bausteine",
                            accentHex = 0xFF06B6D4L,
                            nodes = listOf(
                                com.example.ui.components.RadialPieNode("add_text", "+ Text", Icons.Default.TextFields, 0xFF38BDF8L),
                                com.example.ui.components.RadialPieNode("add_media", "+ Medien", Icons.Default.AddPhotoAlternate, 0xFF34D399L),
                                com.example.ui.components.RadialPieNode("add_recipe", "+ Rezept", Icons.Default.RestaurantMenu, 0xFFFB7185L),
                                com.example.ui.components.RadialPieNode("grid", "Raster", Icons.Default.GridOn, 0xFF2DD4BFL, active = document.showGrid),
                                com.example.ui.components.RadialPieNode("theme", "Thema", Icons.Default.Palette, 0xFFA78BFAL),
                                com.example.ui.components.RadialPieNode("timer", "Timer", Icons.Default.Timer, 0xFFF59E0BL)
                            )
                        ),
                        com.example.ui.components.RadialPieRing(
                            label = "Projekt",
                            accentHex = 0xFF34D399L,
                            nodes = listOf(
                                com.example.ui.components.RadialPieNode("save_html", "HTML", Icons.Default.Save, 0xFF34D399L),
                                com.example.ui.components.RadialPieNode("preview", "Browser", Icons.Default.Public, 0xFF38BDF8L),
                                com.example.ui.components.RadialPieNode("to_studio", "→ Studio", Icons.Default.Movie, 0xFFF59E0BL),
                                com.example.ui.components.RadialPieNode("edit_blk", "Bearbeiten", Icons.Default.Edit, 0xFFC084FCL, enabled = hasSel),
                                com.example.ui.components.RadialPieNode("del_blk", "Löschen", Icons.Default.Delete, 0xFFF87171L, enabled = hasSel)
                            )
                        )
                    )
                }
                com.example.ui.components.UniversalRadialPieMenuOverlay(
                    anchorPx = anchor,
                    viewportWidthPx = pieViewportW,
                    viewportHeightPx = pieViewportH,
                    rings = rings,
                    initialRingIndex = 0,
                    titleHint = "2-Finger-Tipp • Web-Canvas Pi-Menü",
                    onSelectNode = { id ->
                        when (id) {
                            "add_text" -> {
                                val maxY = document.blocks.maxOfOrNull { it.yDp + it.heightDp } ?: 16f
                                val maxZ = (document.blocks.maxOfOrNull { it.zIndex } ?: 0) + 1
                                val fresh = WebCanvasBlock(
                                    type = WebCanvasBlockType.TEXT,
                                    title = "Neuer Abschnitt",
                                    textContent = "- Punkt 1\n- Punkt 2",
                                    xDp = 16f,
                                    yDp = maxY + 16f,
                                    widthDp = 328f,
                                    heightDp = 160f,
                                    zIndex = maxZ,
                                    cardBgHex = theme.surfaceHex,
                                    textColorHex = theme.textHex
                                )
                                onUpdateDocument(
                                    document.copy(
                                        blocks = document.blocks + fresh,
                                        canvasHeightDp = maxOf(document.canvasHeightDp, fresh.yDp + fresh.heightDp + 180f)
                                    )
                                )
                                selectedBlockId = fresh.id
                                editingTextBlock = fresh
                            }
                            "add_media" -> showAddMediaDialog = true
                            "add_recipe" -> onOpenRecipeCalculator()
                            "grid" -> onUpdateDocument(document.copy(showGrid = !document.showGrid))
                            "theme" -> showCanvasSettingsDialog = true
                            "timer" -> onOpenTimerAlarm()
                            "save_html" -> onSaveHtml()
                            "preview" -> onPreviewInBrowser()
                            "to_studio" -> onSendToVideoStudio(document.blocks)
                            "edit_blk" -> selectedBlock?.let { blk ->
                                if (blk.type == WebCanvasBlockType.TEXT) editingTextBlock = blk
                                else onEditBlockInAppEditor(blk)
                            }
                            "del_blk" -> selectedBlock?.let { blk ->
                                onUpdateDocument(document.copy(blocks = document.blocks.filterNot { it.id == blk.id }))
                                selectedBlockId = null
                            }
                        }
                    },
                    onDismiss = { pieMenuAnchor = null }
                )
            }
        }
    }

    // Dialog: Add Media from Library
    if (showAddMediaDialog) {
        AddMediaToCanvasDialog(
            allFiles = allLibraryFiles,
            onPickFile = { file ->
                onAddLibraryFile(file)
                showAddMediaDialog = false
            },
            onDismiss = { showAddMediaDialog = false }
        )
    }

    // Dialog: Edit Text / Recipe Card
    editingTextBlock?.let { blk ->
        EditCanvasTextBlockDialog(
            block = blk,
            hasLinkedFile = blk.sourceMediaId != null,
            onSave = { updated ->
                onUpdateDocument(
                    document.copy(blocks = document.blocks.map { if (it.id == updated.id) updated else it })
                )
                editingTextBlock = null
            },
            onOpenFullMarkdownEditor = {
                editingTextBlock = null
                onEditBlockInAppEditor(blk)
            },
            onDismiss = { editingTextBlock = null }
        )
    }

    // Dialog: Canvas Page Settings & Themes
    if (showCanvasSettingsDialog) {
        CanvasPageSettingsDialog(
            document = document,
            onApply = { newTitle, newTheme, extendHeight ->
                val appliedTheme = WebCanvasTheme.fromId(newTheme.id)
                onUpdateDocument(
                    document.copy(
                        title = newTitle.ifBlank { document.title },
                        themeId = appliedTheme.id,
                        canvasHeightDp = if (extendHeight) document.canvasHeightDp + 360f else document.canvasHeightDp,
                        blocks = document.blocks.map { b ->
                            b.copy(
                                cardBgHex = appliedTheme.surfaceHex,
                                textColorHex = appliedTheme.textHex
                            )
                        }
                    )
                )
                showCanvasSettingsDialog = false
            },
            onDismiss = { showCanvasSettingsDialog = false }
        )
    }
}

@Composable
private fun InteractiveCanvasBlockCard(
    block: WebCanvasBlock,
    isSelected: Boolean,
    scaleFactor: Float,
    canvasWidthDp: Float,
    snapEnabled: Boolean,
    accentColor: Color,
    onSelect: () -> Unit,
    onDoubleTapEdit: () -> Unit,
    onCommitGeometry: (xDp: Float, yDp: Float, wDp: Float, hDp: Float) -> Unit
) {
    val density = LocalDensity.current
    val context = LocalContext.current

    var localX by remember(block.id, block.xDp) { mutableFloatStateOf(block.xDp) }
    var localY by remember(block.id, block.yDp) { mutableFloatStateOf(block.yDp) }
    var localW by remember(block.id, block.widthDp) { mutableFloatStateOf(block.widthDp) }
    var localH by remember(block.id, block.heightDp) { mutableFloatStateOf(block.heightDp) }

    val latestCommit by rememberUpdatedState(onCommitGeometry)
    val latestSelect by rememberUpdatedState(onSelect)
    val latestDoubleTap by rememberUpdatedState(onDoubleTapEdit)
    val latestSnap by rememberUpdatedState(snapEnabled)
    val latestScale by rememberUpdatedState(scaleFactor)

    val xPx = with(density) { (localX * scaleFactor).dp.toPx() }
    val yPx = with(density) { (localY * scaleFactor).dp.toPx() }
    val cardBg = remember(block.cardBgHex) { parseSafeColor(block.cardBgHex, Color(0xFF151C2C)) }
    val cardText = remember(block.textColorHex) { parseSafeColor(block.textColorHex, Color(0xFFF1F5F9)) }
    val shape = RoundedCornerShape(block.cornerRadiusDp.dp)

    Box(
        modifier = Modifier
            .zIndex(if (isSelected) block.zIndex + 100f else block.zIndex.toFloat())
            .offset { IntOffset(xPx.roundToInt(), yPx.roundToInt()) }
            .width((localW * scaleFactor).dp)
            .height((localH * scaleFactor).dp)
            .clip(shape)
            .background(cardBg)
            .border(
                width = if (isSelected) 2.2.dp else 1.dp,
                color = if (isSelected) accentColor else Color.White.copy(alpha = 0.16f),
                shape = shape
            )
            .pointerInput(block.id) {
                detectTapGestures(
                    onTap = { latestSelect() },
                    onDoubleTap = { latestDoubleTap() }
                )
            }
            .pointerInput(block.id) {
                detectDragGestures(
                    onDragStart = { latestSelect() },
                    onDragEnd = {
                        localX = snapToStep(localX, latestSnap).coerceIn(0f, (canvasWidthDp - localW).coerceAtLeast(0f))
                        localY = snapToStep(localY, latestSnap).coerceAtLeast(0f)
                        latestCommit(localX, localY, localW, localH)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val dxDp = with(density) { dragAmount.x.toDp().value } / latestScale
                        val dyDp = with(density) { dragAmount.y.toDp().value } / latestScale
                        localX = (localX + dxDp).coerceIn(0f, (canvasWidthDp - localW).coerceAtLeast(0f))
                        localY = (localY + dyDp).coerceAtLeast(0f)
                    }
                )
            }
            .testTag("canvas_block_${block.id}")
    ) {
        when (block.type) {
            WebCanvasBlockType.IMAGE -> {
                if (block.uriString.isNotBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(block.uriString)
                            .crossfade(true)
                            .build(),
                        contentDescription = block.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Image, contentDescription = null, tint = accentColor, modifier = Modifier.size(36.dp))
                    }
                }
                if (block.title.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = Color(0xFF090D16).copy(alpha = 0.74f),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = block.title,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            WebCanvasBlockType.VIDEO -> {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                    if (block.uriString.isNotBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(block.uriString)
                                .crossfade(true)
                                .build(),
                            contentDescription = block.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.28f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFF0B0F19).copy(alpha = 0.8f),
                            border = BorderStroke(1.5.dp, Color(0xFFF59E0B))
                        ) {
                            Icon(
                                Icons.Default.PlayArrow,
                                contentDescription = "Video",
                                tint = Color(0xFFF59E0B),
                                modifier = Modifier.padding(10.dp).size(26.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = Color(0xFF090D16).copy(alpha = 0.78f),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Videocam, null, tint = Color(0xFFF59E0B), modifier = Modifier.size(12.dp))
                            Text(
                                text = block.title.ifBlank { "Video" },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            WebCanvasBlockType.AUDIO -> {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.GraphicEq, contentDescription = "Audio", tint = accentColor, modifier = Modifier.size(24.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = block.title.ifBlank { "Audio-Clip" },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = cardText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(cardText.copy(alpha = 0.14f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.42f)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(accentColor)
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "Offline-Audioplayer in HTML",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = cardText.copy(alpha = 0.65f)
                        )
                    }
                }
            }

            WebCanvasBlockType.TEXT -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    if (block.title.isNotBlank()) {
                        Text(
                            text = block.title,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = (block.fontSizeSp + 2f).coerceIn(13f, 30f).sp
                            ),
                            fontWeight = FontWeight.ExtraBold,
                            color = accentColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                    Text(
                        text = block.textContent,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = block.fontSizeSp.coerceIn(11f, 28f).sp,
                            lineHeight = (block.fontSizeSp * 1.4f).sp
                        ),
                        color = cardText,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Bottom-right Free Resize Handle when selected
        if (isSelected) {
            Surface(
                shape = CircleShape,
                color = accentColor,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .size(32.dp)
                    .pointerInput(block.id) {
                        detectDragGestures(
                            onDragEnd = {
                                localW = snapToStep(localW, latestSnap).coerceIn(96f, canvasWidthDp - localX)
                                localH = snapToStep(localH, latestSnap).coerceIn(68f, 900f)
                                latestCommit(localX, localY, localW, localH)
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val dwDp = with(density) { dragAmount.x.toDp().value } / latestScale
                                val dhDp = with(density) { dragAmount.y.toDp().value } / latestScale
                                localW = (localW + dwDp).coerceIn(96f, canvasWidthDp - localX)
                                localH = (localH + dhDp).coerceIn(68f, 900f)
                            }
                        )
                    }
                    .testTag("canvas_resize_handle_${block.id}")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.OpenInFull,
                        contentDescription = "Größe skalieren",
                        tint = Color(0xFF06101B),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CanvasDockButton(
    icon: ImageVector,
    label: String,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = Modifier
            .heightIn(min = 44.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(17.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White
            )
        }
    }
}

@Composable
private fun AddMediaToCanvasDialog(
    allFiles: List<MediaFileEntity>,
    onPickFile: (MediaFileEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var filter by remember { mutableStateOf<MediaType?>(null) }
    val filtered = remember(allFiles, filter) {
        if (filter == null) allFiles else allFiles.filter { it.mediaType == filter }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Medium zum Canvas hinzufügen", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text("Alle") })
                    FilterChip(selected = filter == MediaType.IMAGE, onClick = { filter = MediaType.IMAGE }, label = { Text("Bilder") })
                    FilterChip(selected = filter == MediaType.VIDEO, onClick = { filter = MediaType.VIDEO }, label = { Text("Video") })
                    FilterChip(selected = filter == MediaType.AUDIO, onClick = { filter = MediaType.AUDIO }, label = { Text("Audio") })
                    FilterChip(selected = filter == MediaType.TEXT, onClick = { filter = MediaType.TEXT }, label = { Text("Text") })
                }
                Spacer(Modifier.height(8.dp))
                if (filtered.isEmpty()) {
                    Text(
                        text = "Keine passenden Mediendateien in der Bibliothek gefunden.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(filtered.take(60), key = { it.id }) { file ->
                            val icon = when (file.mediaType) {
                                MediaType.IMAGE -> Icons.Default.Image
                                MediaType.VIDEO -> Icons.Default.Videocam
                                MediaType.AUDIO -> Icons.Default.AudioFile
                                MediaType.TEXT -> Icons.Default.Description
                            }
                            Surface(
                                onClick = { onPickFile(file) },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = file.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(Icons.Default.Add, contentDescription = "Hinzufügen", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Schließen") }
        }
    )
}

@Composable
private fun EditCanvasTextBlockDialog(
    block: WebCanvasBlock,
    hasLinkedFile: Boolean,
    onSave: (WebCanvasBlock) -> Unit,
    onOpenFullMarkdownEditor: () -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember(block.id) { mutableStateOf(block.title) }
    var body by remember(block.id) { mutableStateOf(block.textContent) }
    var fontSize by remember(block.id) { mutableFloatStateOf(block.fontSizeSp) }
    var cardBg by remember(block.id) { mutableStateOf(block.cardBgHex) }

    val cardPalette = listOf("#151C2C", "#1E293B", "#162923", "#271834", "#FFFFFF", "#FFF7ED")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Text- / Rezept-Karte bearbeiten", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Überschrift") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("Inhalt (Zeilen mit „- “ werden zu Listen)") },
                    minLines = 4,
                    maxLines = 9,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Schriftgröße: ${fontSize.roundToInt()} sp", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = fontSize,
                    onValueChange = { fontSize = it },
                    valueRange = 12f..28f
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    cardPalette.forEach { hex ->
                        val c = parseSafeColor(hex, Color(0xFF151C2C))
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(
                                    width = if (cardBg.equals(hex, ignoreCase = true)) 2.5.dp else 1.dp,
                                    color = if (cardBg.equals(hex, ignoreCase = true)) Color(0xFF38BDF8) else Color.Gray,
                                    shape = CircleShape
                                )
                                .clickable { cardBg = hex }
                        )
                    }
                }
                if (hasLinkedFile) {
                    OutlinedButton(
                        onClick = onOpenFullMarkdownEditor,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Description, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Originaldatei im Markdown-Editor öffnen")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val isLightCard = cardBg.equals("#FFFFFF", true) || cardBg.equals("#FFF7ED", true)
                    onSave(
                        block.copy(
                            title = title.trim(),
                            textContent = body,
                            fontSizeSp = fontSize,
                            cardBgHex = cardBg,
                            textColorHex = if (isLightCard) "#1E293B" else "#F1F5F9"
                        )
                    )
                }
            ) {
                Text("Übernehmen")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}

@Composable
private fun CanvasPageSettingsDialog(
    document: WebCanvasDocument,
    onApply: (title: String, theme: WebCanvasTheme, extendHeight: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember(document.id) { mutableStateOf(document.title) }
    var selectedTheme by remember(document.id) { mutableStateOf(document.theme) }
    var extend by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Canvas-Seite & Thema", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Seitentitel / Dateiname") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Design-Standard wählen:", style = MaterialTheme.typography.labelMedium)
                WebCanvasTheme.entries.forEach { t ->
                    val chosen = selectedTheme == t
                    Surface(
                        onClick = { selectedTheme = t },
                        shape = RoundedCornerShape(12.dp),
                        color = parseSafeColor(t.bgHex, Color(0xFF0B0F19)),
                        border = BorderStroke(if (chosen) 2.dp else 1.dp, if (chosen) parseSafeColor(t.accentHex, Color.Cyan) else Color.Gray.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = t.label,
                                color = parseSafeColor(t.textHex, Color.White),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold
                            )
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(parseSafeColor(t.accentHex, Color.Cyan))
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = { extend = !extend },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (extend) "Canvas wird +360dp nach unten erweitert" else "+ Mehr Platz nach unten (+360dp)")
                }
            }
        },
        confirmButton = {
            Button(onClick = { onApply(title, selectedTheme, extend) }) {
                Text("Anwenden")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}

// =============================================================================
// 3. HARDENED BUILT-IN OFFLINE HTML / WEB-FILE BROWSER
// =============================================================================

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun OfflineWebBrowserScreen(
    file: File,
    workspaceRoot: File,
    savedWebFiles: List<File>,
    onEditInWebCanvas: (File) -> Unit,
    onCreateEmptyCanvas: () -> Unit,
    onOpenOtherWebFile: (File) -> Unit,
    onOpenTimerAlarm: () -> Unit = {},
    onClose: () -> Unit
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var pageTitle by remember(file.absolutePath) { mutableStateOf(file.nameWithoutExtension) }
    var showSavedPagesDialog by remember { mutableStateOf(false) }

    val fileKind = remember(file.absolutePath, file.lastModified()) {
        WebCanvasEngine.detectFileKind(file)
    }
    val zimHtml = remember(file.absolutePath, fileKind) {
        if (fileKind == OfflineWebFileKind.ZIM_ARCHIVE) {
            WebCanvasEngine.renderZimOverviewHtml(WebCanvasEngine.inspectZimHeader(file))
        } else null
    }
    val targetVirtualUrl = remember(file.absolutePath, fileKind, file.lastModified()) {
        if (fileKind == OfflineWebFileKind.ZIM_ARCHIVE) {
            "${WebCanvasEngine.VIRTUAL_ORIGIN}/virtual/zim?t=${file.lastModified()}"
        } else {
            val rel = WebCanvasEngine.toWorkspaceRelativePath(workspaceRoot, file)
            if (rel != null) WebCanvasEngine.toVirtualWorkspaceUrl(rel) + "?v=${file.lastModified()}"
            else "${WebCanvasEngine.VIRTUAL_ORIGIN}/virtual/error"
        }
    }

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onClose()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                loadUrl("about:blank")
                clearHistory()
                clearCache(false)
                removeAllViews()
                destroy()
            }
            webViewRef = null
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = Color(0xFF090D16),
        topBar = {
            Surface(
                color = Color(0xFF0E1422),
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = { webViewRef?.takeIf { it.canGoBack() }?.goBack() },
                            enabled = canGoBack,
                            modifier = Modifier.testTag("offline_browser_back_btn")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Zurück",
                                tint = if (canGoBack) Color.White else Color(0xFF475569)
                            )
                        }
                        IconButton(
                            onClick = { webViewRef?.takeIf { it.canGoForward() }?.goForward() },
                            enabled = canGoForward,
                            modifier = Modifier.testTag("offline_browser_fwd_btn")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Vorwärts",
                                tint = if (canGoForward) Color.White else Color(0xFF475569)
                            )
                        }
                        IconButton(
                            onClick = { webViewRef?.reload() },
                            modifier = Modifier.testTag("offline_browser_reload_btn")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Neu laden", tint = Color(0xFF94A3B8))
                        }

                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = Color(0xFF172033),
                            border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.35f)),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { showSavedPagesDialog = true }
                                .testTag("offline_browser_address_bar")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = "Offline", tint = Color(0xFF34D399), modifier = Modifier.size(14.dp))
                                Text(
                                    text = pageTitle.ifBlank { file.name },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        IconButton(
                            onClick = { showSavedPagesDialog = true },
                            modifier = Modifier.testTag("offline_browser_pages_btn")
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = "Gespeicherte Seiten", tint = Color(0xFF38BDF8))
                        }

                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("offline_browser_close_btn")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Browser schließen", tint = Color.White)
                        }
                    }

                    // Contextual Action Strip: Direct 1-Tap Re-Edit in Web-Canvas!
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = Color(0xFF34D399).copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = when (fileKind) {
                                    OfflineWebFileKind.SWIPEDECK_CANVAS_HTML -> "OFFLINE · SwipeDeck Web-Canvas"
                                    OfflineWebFileKind.ZIM_ARCHIVE -> "OFFLINE · ZIM-Archiv-Übersicht"
                                    else -> "OFFLINE · Lokale HTML-Datei"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF34D399),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = onOpenTimerAlarm,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.6f)),
                                modifier = Modifier.testTag("offline_browser_timer_btn")
                            ) {
                                Icon(Icons.Default.Timer, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Timer", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFDE68A))
                            }

                            if (fileKind == OfflineWebFileKind.SWIPEDECK_CANVAS_HTML) {
                                Button(
                                    onClick = { onEditInWebCanvas(file) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF38BDF8),
                                        contentColor = Color(0xFF071019)
                                    ),
                                    modifier = Modifier.testTag("offline_browser_edit_canvas_btn")
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Im Canvas bearbeiten", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        val latestZimHtml by rememberUpdatedState(zimHtml)
        val latestWorkspaceRoot by rememberUpdatedState(workspaceRoot)

        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .testTag("offline_browser_webview"),
            factory = { ctx ->
                WebView(ctx).apply {
                    setBackgroundColor(android.graphics.Color.parseColor("#0B0F19"))
                    settings.apply {
                        // Strict Offline & Sandbox Hardening (Zero network, Zero untrusted JS, Zero file:// traversal)
                        blockNetworkLoads = true
                        javaScriptEnabled = false
                        allowFileAccess = false
                        allowContentAccess = false
                        @Suppress("DEPRECATION")
                        allowFileAccessFromFileURLs = false
                        @Suppress("DEPRECATION")
                        allowUniversalAccessFromFileURLs = false
                        builtInZoomControls = true
                        displayZoomControls = false
                        useWideViewPort = true
                        loadWithOverviewMode = true
                        mediaPlaybackRequiresUserGesture = false
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            val uri = request?.url ?: return true
                            // Only allow navigation inside our strictly offline virtual host
                            return !(uri.scheme == "https" && uri.host == WebCanvasEngine.VIRTUAL_HOST)
                        }

                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): WebResourceResponse? {
                            val uri = request?.url ?: return emptyNotFoundResponse()
                            if (uri.scheme != "https" || uri.host != WebCanvasEngine.VIRTUAL_HOST) {
                                return emptyNotFoundResponse()
                            }
                            val path = uri.path.orEmpty()
                            if (path == "/virtual/zim") {
                                val html = latestZimHtml ?: "<html><body>Keine ZIM-Daten</body></html>"
                                return WebResourceResponse(
                                    "text/html",
                                    "utf-8",
                                    ByteArrayInputStream(html.toByteArray(Charsets.UTF_8))
                                )
                            }
                            val relPath = WebCanvasEngine.decodeVirtualWorkspaceRelativePath(path)
                                ?: return emptyNotFoundResponse()
                            val safeFile = WebCanvasEngine.resolveSafeWorkspaceFile(latestWorkspaceRoot, relPath)
                                ?: return emptyNotFoundResponse()
                            if (!safeFile.isFile) return emptyNotFoundResponse()

                            val mime = WebCanvasEngine.guessMimeType(safeFile)
                            val rangeHeader = request.requestHeaders?.entries
                                ?.firstOrNull { it.key.equals("Range", ignoreCase = true) }
                                ?.value
                            return serveLocalFileWithRange(safeFile, mime, rangeHeader)
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            canGoBack = view?.canGoBack() == true
                            canGoForward = view?.canGoForward() == true
                            view?.title?.takeIf { it.isNotBlank() && !it.startsWith("http") }?.let {
                                pageTitle = it
                            }
                        }
                    }
                    webViewRef = this
                    loadUrl(targetVirtualUrl)
                }
            },
            update = { wv ->
                if (wv.tag != targetVirtualUrl) {
                    wv.tag = targetVirtualUrl
                    wv.loadUrl(targetVirtualUrl)
                }
            }
        )
    }

    if (showSavedPagesDialog) {
        AlertDialog(
            onDismissRequest = { showSavedPagesDialog = false },
            title = { Text("Gespeicherte Offline-Seiten", fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                    OutlinedButton(
                        onClick = {
                            showSavedPagesDialog = false
                            onCreateEmptyCanvas()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Neuen leeren Web-Canvas erstellen")
                    }
                    Spacer(Modifier.height(10.dp))
                    if (savedWebFiles.isEmpty()) {
                        Text(
                            text = "Noch keine Offline-HTML-Dateien im Workspace gefunden.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(savedWebFiles, key = { it.absolutePath }) { webFile ->
                                val isCurrent = webFile.absolutePath == file.absolutePath
                                Surface(
                                    onClick = {
                                        showSavedPagesDialog = false
                                        onOpenOtherWebFile(webFile)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isCurrent) Color(0xFF38BDF8).copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            if (webFile.extension.equals("zim", true)) Icons.Default.Layers else Icons.Default.Language,
                                            contentDescription = null,
                                            tint = if (isCurrent) Color(0xFF38BDF8) else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = webFile.name,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = webFile.parentFile?.name ?: "Workspace",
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
            },
            confirmButton = {
                TextButton(onClick = { showSavedPagesDialog = false }) { Text("Schließen") }
            }
        )
    }
}

private fun emptyNotFoundResponse(): WebResourceResponse =
    WebResourceResponse(
        "text/plain",
        "utf-8",
        404,
        "Not Found",
        emptyMap(),
        ByteArrayInputStream(ByteArray(0))
    )

/**
 * Serves a strictly workspace-confined local file to Android WebView with full HTTP 206 Range
 * support so native `<video controls>` and `<audio controls>` seek cleanly offline.
 */
private fun serveLocalFileWithRange(file: File, mime: String, rangeHeader: String?): WebResourceResponse {
    val totalLength = file.length()
    val encoding = if (mime.startsWith("text/") || mime == "image/svg+xml" || mime == "application/json") "utf-8" else null

    if (rangeHeader != null && rangeHeader.startsWith("bytes=") && totalLength > 0L) {
        val spec = rangeHeader.removePrefix("bytes=").substringBefore(',').trim()
        val parts = spec.split('-')
        val start = parts.getOrNull(0)?.toLongOrNull() ?: 0L
        val endRaw = parts.getOrNull(1)?.toLongOrNull() ?: (totalLength - 1L)
        val clampedStart = start.coerceIn(0L, (totalLength - 1L).coerceAtLeast(0L))
        val clampedEnd = endRaw.coerceIn(clampedStart, (totalLength - 1L).coerceAtLeast(0L))
        val contentLength = (clampedEnd - clampedStart) + 1L

        val stream = runCatching {
            BoundedFileRangeInputStream(file, clampedStart, contentLength)
        }.getOrNull() ?: return emptyNotFoundResponse()

        val headers = mapOf(
            "Accept-Ranges" to "bytes",
            "Content-Range" to "bytes $clampedStart-$clampedEnd/$totalLength",
            "Content-Length" to contentLength.toString(),
            "Cache-Control" to "no-store"
        )
        return WebResourceResponse(mime, encoding, 206, "Partial Content", headers, stream)
    }

    val stream = runCatching { FileInputStream(file) }.getOrNull() ?: return emptyNotFoundResponse()
    val headers = mapOf(
        "Accept-Ranges" to "bytes",
        "Content-Length" to totalLength.toString(),
        "Cache-Control" to "no-store"
    )
    return WebResourceResponse(mime, encoding, 200, "OK", headers, stream)
}

private class BoundedFileRangeInputStream(
    file: File,
    startOffset: Long,
    private var remaining: Long
) : InputStream() {
    private val raf = RandomAccessFile(file, "r").apply { seek(startOffset) }

    override fun read(): Int {
        if (remaining <= 0L) return -1
        val b = raf.read()
        if (b >= 0) remaining--
        return b
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (remaining <= 0L) return -1
        val toRead = minOf(len.toLong(), remaining).toInt()
        val count = raf.read(b, off, toRead)
        if (count > 0) remaining -= count.toLong()
        return count
    }

    override fun close() {
        runCatching { raf.close() }
    }
}
