package com.example.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixOff
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Web
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Timelapse
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.ui.graphics.nativeCanvas
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.InfinityCanvasEngine
import com.example.data.InfinityCanvasNode
import com.example.data.InfinityCanvasProject
import com.example.data.InfinityPoint
import com.example.data.InfinityPortal
import com.example.data.InfinityStroke
import com.example.data.InfinitySymmetry
import com.example.data.InfinityTextStamp
import com.example.media.RamTelemetryState
import com.example.media.SmartMediaBridge
import com.example.ui.components.RadialPieNode
import com.example.ui.components.RadialPieRing
import com.example.ui.components.RadialPieTriggerPill
import com.example.ui.components.UniversalRadialPieMenuOverlay
import com.example.ui.components.twoFingerContextMenu
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class InfinityTool(val label: String) {
    BRUSH("Pinsel"),
    GLOW("Neon-Glow"),
    LINE("Linie"),
    RECT("Rechteck"),
    CIRCLE("Kreis"),
    TEXT("Text"),
    EYEDROPPER("Pipette"),
    ERASER("Radierer"),
    NAVIGATE("Nur Zoom")
}

private data class InfinityNavEntry(
    val nodeId: String,
    val portalIdUsed: String
)

private val INFINITY_BRUSH_COLORS = listOf(
    0xFFFFFFFFL,
    0xFF38BDF8L,
    0xFF34D399L,
    0xFFFBBF24L,
    0xFFF472B6L,
    0xFFA78BFAL,
    0xFFF97316L,
    0xFFEF4444L,
    0xFF0A1020L
)

private val INFINITY_WORLD_BGS = listOf(
    0xFF070C18L,
    0xFF0D1D2CL,
    0xFF140B29L,
    0xFF1B101CL,
    0xFF0A1E1AL,
    0xFFF8FAFCFFL and 0xFFFFFFFFL
)

@Composable
fun InfinityCanvasScreen(
    project: InfinityCanvasProject,
    savedProjects: List<InfinityCanvasProject>,
    ramTelemetry: RamTelemetryState,
    onUpdateProject: (InfinityCanvasProject) -> Unit,
    onSelectSavedProject: (InfinityCanvasProject) -> Unit,
    onCreateNewProject: (String) -> Unit,
    onSaveProject: () -> Unit,
    onExportPng: (String, Int) -> Unit,
    onExportVideoMp4: (Boolean) -> Unit = {},
    onExportTimelapseMp4: (String, Boolean) -> Unit = { _, _ -> },
    onSendToWebCanvas: (String, Int) -> Unit,
    onSendToCad3D: (InfinityCanvasNode) -> Unit = {},
    onClose: () -> Unit
) {
    BackHandler { onClose() }

    val context = LocalContext.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val runtimeCfg = com.example.ui.components.LocalStudioRuntimeConfig.current
    val scratchStrokePath = remember { Path() }
    val staticLayerCache = remember { InfinityStaticLayerCache() }
    var activeTool by remember { mutableStateOf(InfinityTool.BRUSH) }
    var symmetryMode by remember { mutableStateOf(InfinitySymmetry.OFF) }
    var activeNodeId by remember(project.id) { mutableStateOf(project.rootNodeId) }
    val navStack = remember(project.id) { mutableStateListOf<InfinityNavEntry>() }
    val redoStrokesByNode = remember(project.id) { mutableStateMapOf<String, List<InfinityStroke>>() }

    // Camera in active node's [-1000..+1000] local space
    var camX by remember(project.id) { mutableFloatStateOf(0f) }
    var camY by remember(project.id) { mutableFloatStateOf(0f) }
    var camScale by remember(project.id) { mutableFloatStateOf(1.0f) }

    // Brush Controls
    var brushColorHex by remember { mutableLongStateOf(0xFF38BDF8L) }
    var brushWidthUnits by remember { mutableFloatStateOf(18f) }
    var brushAlpha by remember { mutableFloatStateOf(1.0f) }
    var activeDraftStroke by remember { mutableStateOf<List<InfinityPoint>>(emptyList()) }
    var autoDivePlaying by remember { mutableStateOf(false) }
    var pieMenuAnchor by remember(project.id) { mutableStateOf<Offset?>(null) }

    // Dialogs
    var showProjectsDialog by remember { mutableStateOf(false) }
    var showNewProjectDialog by remember { mutableStateOf(false) }
    var showWorldTreeDialog by remember { mutableStateOf(false) }
    var renameNodeId by remember { mutableStateOf<String?>(null) }
    var pendingTextPoint by remember { mutableStateOf<InfinityPoint?>(null) }
    var textStampDraft by remember { mutableStateOf("") }
    var newProjectNameDraft by remember { mutableStateOf("Unendlichkeit_${savedProjects.size + 2}") }

    val activeNode = project.nodes[activeNodeId] ?: project.nodes[project.rootNodeId] ?: return
    val depth = navStack.size
    val totalZoomText = remember(depth, camScale) {
        InfinityCanvasEngine.formatTotalMagnification(depth, camScale)
    }

    // Cached downscaled gallery photos for nodes with imageUri
    val photoCache = remember { mutableStateMapOf<String, ImageBitmap>() }
    val rawBitmaps = remember { mutableStateMapOf<String, android.graphics.Bitmap>() }

    val allImageUris = remember(project.nodes) {
        project.nodes.values.mapNotNull { it.imageUri }.distinct()
    }
    LaunchedEffect(allImageUris, runtimeCfg.perfSmartImageCacheMb) {
        val portalEdgePx = if (runtimeCfg.perfSmartImageCacheMb <= 64) 384 else 512
        allImageUris.forEach { uriStr ->
            if (!photoCache.containsKey(uriStr)) {
                val bmp = withContext(Dispatchers.IO) {
                    loadDownscaledPortalBitmap(context, uriStr, portalEdgePx)
                }
                if (bmp != null) {
                    rawBitmaps[uriStr] = bmp
                    photoCache[uriStr] = bmp.asImageBitmap()
                }
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            staticLayerCache.recycle()
            rawBitmaps.values.forEach { if (!it.isRecycled) it.recycle() }
            rawBitmaps.clear()
            photoCache.clear()
        }
    }

    // Zero-permission Android Photo Picker for Portal Photos
    val portalPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val node = project.nodes[activeNodeId] ?: return@rememberLauncherForActivityResult
            val updated = node.copy(imageUri = uri.toString())
            onUpdateProject(
                project.copy(
                    nodes = project.nodes + (updated.id to updated),
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    /**
     * Seamless Infinite Zoom Rebase:
     * - Zooming deep into a child portal -> promote child node to activeNodeId (depth + 1), reset scale!
     * - Zooming far out of a child node -> pop back to parent node (depth - 1) mapped to that portal!
     */
    fun checkInfiniteRebase() {
        val node = project.nodes[activeNodeId] ?: return
        if (camScale > 2.35f) {
            val hitPortal = node.portals.firstOrNull { p ->
                abs(camX - p.centerX) <= p.halfWidth * 0.92f &&
                    abs(camY - p.centerY) <= p.halfHeight * 0.92f
            }
            if (hitPortal != null && project.nodes.containsKey(hitPortal.childNodeId)) {
                val ratio = InfinityCanvasEngine.WORLD_HALF_EXTENT / hitPortal.halfWidth.coerceAtLeast(10f)
                val newCamX = (camX - hitPortal.centerX) * ratio
                val newCamY = (camY - hitPortal.centerY) * ratio
                val newScale = (camScale / ratio).coerceIn(0.45f, 3.0f)
                navStack.add(InfinityNavEntry(node.id, hitPortal.id))
                activeNodeId = hitPortal.childNodeId
                camX = newCamX
                camY = newCamY
                camScale = newScale
                return
            }
        }
        if (camScale < 0.38f && navStack.isNotEmpty()) {
            val prev = navStack.removeAt(navStack.lastIndex)
            val parentNode = project.nodes[prev.nodeId] ?: return
            val portal = parentNode.portals.firstOrNull { it.id == prev.portalIdUsed }
            if (portal != null) {
                val ratio = portal.halfWidth / InfinityCanvasEngine.WORLD_HALF_EXTENT
                camX = portal.centerX + camX * ratio
                camY = portal.centerY + camY * ratio
                camScale = (camScale / ratio).coerceIn(0.4f, 4.0f)
            } else {
                camX = 0f; camY = 0f; camScale = 1f
            }
            activeNodeId = parentNode.id
        }
    }

    fun addNestedPicturePortal(diveImmediately: Boolean) {
        val node = project.nodes[activeNodeId] ?: return
        val newDepth = navStack.size + 2
        val childId = "world_${UUID.randomUUID().toString().take(6)}"
        val bgChoice = INFINITY_WORLD_BGS[(project.nodes.size) % (INFINITY_WORLD_BGS.size - 1)]
        val borderCol = INFINITY_BRUSH_COLORS[(project.nodes.size + 1) % (INFINITY_BRUSH_COLORS.size - 1)]
        val childNode = InfinityCanvasNode(
            id = childId,
            title = "Ebene $newDepth · Innenbild ${project.nodes.size}",
            backgroundColorHex = bgChoice
        )
        val halfExtent = (280f / camScale.coerceAtLeast(0.4f)).coerceIn(45f, 420f)
        val portal = InfinityPortal(
            childNodeId = childId,
            label = "Ebene $newDepth",
            centerX = camX.coerceIn(-750f, 750f),
            centerY = camY.coerceIn(-750f, 750f),
            halfWidth = halfExtent,
            halfHeight = halfExtent,
            borderColorHex = borderCol
        )
        val updatedParent = node.copy(portals = node.portals + portal)
        val updatedNodes = project.nodes.toMutableMap().apply {
            put(updatedParent.id, updatedParent)
            put(childNode.id, childNode)
        }
        onUpdateProject(project.copy(nodes = updatedNodes, updatedAt = System.currentTimeMillis()))

        if (diveImmediately) {
            navStack.add(InfinityNavEntry(updatedParent.id, portal.id))
            activeNodeId = childId
            camX = 0f
            camY = 0f
            camScale = 1.0f
        }
    }

    // Auto-Dive Infinite Zoom Journey Animation
    val latestProject by rememberUpdatedState(project)
    val latestNodeId by rememberUpdatedState(activeNodeId)
    LaunchedEffect(autoDivePlaying) {
        if (!autoDivePlaying) return@LaunchedEffect
        var divingIn = true
        while (isActive) {
            val node = latestProject.nodes[latestNodeId]
            val targetPortal = node?.portals?.firstOrNull()
            if (divingIn) {
                if (targetPortal != null) {
                    camX += (targetPortal.centerX - camX) * 0.14f
                    camY += (targetPortal.centerY - camY) * 0.14f
                    camScale *= 1.045f
                    checkInfiniteRebase()
                } else {
                    delay(450L)
                    divingIn = false
                }
            } else {
                if (navStack.isNotEmpty() || camScale > 1.02f) {
                    camScale = (camScale * 0.955f).coerceAtLeast(0.32f)
                    camX *= 0.92f
                    camY *= 0.92f
                    checkInfiniteRebase()
                } else {
                    camScale = 1.0f
                    camX = 0f
                    camY = 0f
                    delay(350L)
                    divingIn = true
                }
            }
            delay(24L)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val pieViewportW = constraints.maxWidth.toFloat()
        val pieViewportH = constraints.maxHeight.toFloat()

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = Color(0xFF060A14),
        topBar = {
            Surface(color = Color(0xFF0B1120).copy(alpha = 0.96f), shadowElevation = 8.dp) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Surface(
                            onClick = onClose,
                            shape = CircleShape,
                            color = Color(0xFF131C30),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                            modifier = Modifier.size(38.dp).testTag("infinity_back_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück", tint = Color.White, modifier = Modifier.size(19.dp))
                            }
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showProjectsDialog = true }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "∞ ${project.name} · ${activeNode.title}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Ebene ${depth + 1} · Zoom $totalZoomText · 1-Finger Zeichnen · 2-Finger Zoom",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF7DD3FC),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onSendToCad3D(activeNode) },
                            enabled = activeNode.strokes.isNotEmpty(),
                            modifier = Modifier.size(36.dp).testTag("infinity_to_cad_btn")
                        ) {
                            Icon(
                                Icons.Filled.ViewInAr,
                                "In 3D-CAD extrudieren",
                                tint = if (activeNode.strokes.isNotEmpty()) Color(0xFF2DD4BF) else Color(0xFF475569),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = { showWorldTreeDialog = true },
                            modifier = Modifier.size(36.dp).testTag("infinity_world_tree_btn")
                        ) {
                            Icon(Icons.Filled.AccountTree, "Welten-Baum", tint = Color(0xFF34D399), modifier = Modifier.size(19.dp))
                        }
                        IconButton(
                            onClick = { showProjectsDialog = true },
                            modifier = Modifier.size(36.dp).testTag("infinity_projects_btn")
                        ) {
                            Icon(Icons.Filled.FolderOpen, "Projekte", tint = Color(0xFFA78BFA), modifier = Modifier.size(20.dp))
                        }
                        IconButton(
                            onClick = onSaveProject,
                            modifier = Modifier.size(38.dp).testTag("infinity_save_btn")
                        ) {
                            Icon(Icons.Filled.Save, "Speichern", tint = Color(0xFF34D399), modifier = Modifier.size(20.dp))
                        }
                        IconButton(
                            onClick = { onExportPng(activeNodeId, depth) },
                            modifier = Modifier.size(38.dp).testTag("infinity_export_png_btn")
                        ) {
                            Icon(Icons.Filled.Image, "PNG Export", tint = Color(0xFFFBBF24), modifier = Modifier.size(20.dp))
                        }
                        IconButton(
                            onClick = { onSendToWebCanvas(activeNodeId, depth) },
                            modifier = Modifier.size(38.dp).testTag("infinity_send_webcanvas_btn")
                        ) {
                            Icon(Icons.Filled.Web, "An Web-Canvas senden", tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
                        }
                    }

                    // Primary Infinity Action Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = activeTool == InfinityTool.BRUSH,
                            onClick = {
                                autoDivePlaying = false
                                activeTool = InfinityTool.BRUSH
                            },
                            label = { Text("Pinsel") },
                            leadingIcon = { Icon(Icons.Filled.Brush, null, modifier = Modifier.size(15.dp)) },
                            modifier = Modifier.testTag("infinity_tool_brush")
                        )
                        FilterChip(
                            selected = activeTool == InfinityTool.GLOW,
                            onClick = {
                                autoDivePlaying = false
                                activeTool = InfinityTool.GLOW
                            },
                            label = { Text("Neon") },
                            leadingIcon = { Icon(Icons.Filled.AutoAwesome, null, modifier = Modifier.size(15.dp)) },
                            modifier = Modifier.testTag("infinity_tool_glow")
                        )
                        FilterChip(
                            selected = activeTool == InfinityTool.LINE,
                            onClick = { autoDivePlaying = false; activeTool = InfinityTool.LINE },
                            label = { Text("Linie") },
                            leadingIcon = { Icon(Icons.Filled.ShowChart, null, modifier = Modifier.size(15.dp)) },
                            modifier = Modifier.testTag("infinity_tool_line")
                        )
                        FilterChip(
                            selected = activeTool == InfinityTool.RECT,
                            onClick = { autoDivePlaying = false; activeTool = InfinityTool.RECT },
                            label = { Text("Rechteck") },
                            leadingIcon = { Icon(Icons.Filled.CropSquare, null, modifier = Modifier.size(15.dp)) },
                            modifier = Modifier.testTag("infinity_tool_rect")
                        )
                        FilterChip(
                            selected = activeTool == InfinityTool.CIRCLE,
                            onClick = { autoDivePlaying = false; activeTool = InfinityTool.CIRCLE },
                            label = { Text("Kreis") },
                            leadingIcon = { Icon(Icons.Filled.RadioButtonUnchecked, null, modifier = Modifier.size(15.dp)) },
                            modifier = Modifier.testTag("infinity_tool_circle")
                        )
                        FilterChip(
                            selected = activeTool == InfinityTool.TEXT,
                            onClick = { autoDivePlaying = false; activeTool = InfinityTool.TEXT },
                            label = { Text("Text") },
                            leadingIcon = { Icon(Icons.Filled.TextFields, null, modifier = Modifier.size(15.dp)) },
                            modifier = Modifier.testTag("infinity_tool_text")
                        )
                        FilterChip(
                            selected = activeTool == InfinityTool.EYEDROPPER,
                            onClick = { autoDivePlaying = false; activeTool = InfinityTool.EYEDROPPER },
                            label = { Text("Pipette") },
                            leadingIcon = { Icon(Icons.Filled.Colorize, null, modifier = Modifier.size(15.dp)) },
                            modifier = Modifier.testTag("infinity_tool_eyedropper")
                        )
                        FilterChip(
                            selected = activeTool == InfinityTool.ERASER,
                            onClick = {
                                autoDivePlaying = false
                                activeTool = InfinityTool.ERASER
                            },
                            label = { Text("Radierer") },
                            leadingIcon = { Icon(Icons.Filled.AutoFixOff, null, modifier = Modifier.size(15.dp)) },
                            modifier = Modifier.testTag("infinity_tool_eraser")
                        )
                        FilterChip(
                            selected = activeTool == InfinityTool.NAVIGATE,
                            onClick = { activeTool = InfinityTool.NAVIGATE },
                            label = { Text("Nur Zoom") },
                            leadingIcon = { Icon(Icons.Filled.PanTool, null, modifier = Modifier.size(15.dp)) },
                            modifier = Modifier.testTag("infinity_tool_nav")
                        )
                        Button(
                            onClick = {
                                autoDivePlaying = false
                                addNestedPicturePortal(diveImmediately = true)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            modifier = Modifier.height(34.dp).testTag("infinity_add_portal_btn")
                        ) {
                            Icon(Icons.Filled.AddPhotoAlternate, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Bild-in-Bild +", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                autoDivePlaying = false
                                portalPhotoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            modifier = Modifier.height(34.dp).testTag("infinity_portal_photo_btn")
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, null, tint = Color(0xFF34D399), modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Foto in Ebene", style = MaterialTheme.typography.labelSmall, color = Color(0xFF34D399))
                        }
                        if (activeNode.imageUri != null) {
                            OutlinedButton(
                                onClick = {
                                    val updated = activeNode.copy(imageUri = null)
                                    onUpdateProject(project.copy(nodes = project.nodes + (updated.id to updated)))
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(Icons.Filled.Close, null, tint = Color(0xFFF87171), modifier = Modifier.size(14.dp))
                                Text("Foto weg", style = MaterialTheme.typography.labelSmall, color = Color(0xFFF87171))
                            }
                        }
                        FilterChip(
                            selected = symmetryMode != InfinitySymmetry.OFF,
                            onClick = {
                                val all = InfinitySymmetry.entries
                                symmetryMode = all[(all.indexOf(symmetryMode) + 1) % all.size]
                            },
                            label = { Text("Sym ${symmetryMode.label}") },
                            modifier = Modifier.testTag("infinity_symmetry_btn")
                        )
                        Button(
                            onClick = { autoDivePlaying = !autoDivePlaying },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (autoDivePlaying) Color(0xFFEF4444) else Color(0xFF0EA5E9)
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            modifier = Modifier.height(34.dp).testTag("infinity_autodive_btn")
                        ) {
                            Icon(if (autoDivePlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(if (autoDivePlaying) "Stopp" else "∞ Reise", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                autoDivePlaying = false
                                onExportVideoMp4(false)
                            },
                            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 2.dp),
                            modifier = Modifier.height(34.dp).testTag("infinity_export_mp4_btn")
                        ) {
                            Icon(Icons.Filled.Movie, null, tint = Color(0xFFF472B6), modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Reise-MP4", style = MaterialTheme.typography.labelSmall, color = Color(0xFFF472B6))
                        }
                        OutlinedButton(
                            onClick = {
                                autoDivePlaying = false
                                onExportTimelapseMp4(activeNodeId, false)
                            },
                            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 2.dp),
                            modifier = Modifier.height(34.dp).testTag("infinity_export_timelapse_btn")
                        ) {
                            Icon(Icons.Filled.Timelapse, null, tint = Color(0xFFFBBF24), modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Zeitraffer", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFBBF24))
                        }
                        OutlinedButton(
                            onClick = {
                                autoDivePlaying = false
                                onExportVideoMp4(true)
                            },
                            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 2.dp),
                            modifier = Modifier.height(34.dp).testTag("infinity_mp4_to_studio_btn")
                        ) {
                            Text("→ Video-Studio", style = MaterialTheme.typography.labelSmall, color = Color(0xFFA78BFA))
                        }
                        if (depth > 0) {
                            OutlinedButton(
                                onClick = {
                                    autoDivePlaying = false
                                    navStack.clear()
                                    activeNodeId = project.rootNodeId
                                    camX = 0f; camY = 0f; camScale = 1.0f
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(Icons.Filled.Home, null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("Ebene 1", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            // =================================================================
            // MAIN INFINITE RECURSIVE PAINTING VIEWPORT
            // Supports Simultaneous 1-Finger Paint + 2-Finger Pinch Zoom & Pan!
            // =================================================================
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color(activeNode.backgroundColorHex))
                    .twoFingerContextMenu(enabled = pieMenuAnchor == null) { anchor ->
                        autoDivePlaying = false
                        pieMenuAnchor = anchor
                    }
            ) {
                val latestTool by rememberUpdatedState(activeTool)
                val latestSymmetry by rememberUpdatedState(symmetryMode)
                val latestBrushColor by rememberUpdatedState(brushColorHex)
                val latestBrushWidth by rememberUpdatedState(brushWidthUnits)
                val latestBrushAlpha by rememberUpdatedState(brushAlpha)
                val latestCamX by rememberUpdatedState(camX)
                val latestCamY by rememberUpdatedState(camY)
                val latestCamScale by rememberUpdatedState(camScale)

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val firstDown = awaitFirstDown(requireUnconsumed = false)
                                autoDivePlaying = false
                                var multiTouchActive = latestTool == InfinityTool.NAVIGATE
                                val basePxPerUnit = minOf(size.width, size.height) / (InfinityCanvasEngine.WORLD_HALF_EXTENT * 2f)
                                val effScaleStart = basePxPerUnit * latestCamScale
                                val startWx = latestCamX + (firstDown.position.x - size.width / 2f) / effScaleStart
                                val startWy = latestCamY + (firstDown.position.y - size.height / 2f) / effScaleStart
                                val startPt = InfinityPoint(startWx, startWy)

                                // Single-tap tools: Eyedropper & Text Stamp
                                if (latestTool == InfinityTool.EYEDROPPER) {
                                    val node = latestProject.nodes[latestNodeId]
                                    if (node != null) {
                                        var picked = node.backgroundColorHex
                                        // Sample photo pixel if attached
                                        val bmp = node.imageUri?.let { rawBitmaps[it] }
                                        if (bmp != null && !bmp.isRecycled) {
                                            val u = ((startWx + InfinityCanvasEngine.WORLD_HALF_EXTENT) / (InfinityCanvasEngine.WORLD_HALF_EXTENT * 2f)).coerceIn(0f, 0.999f)
                                            val v = ((startWy + InfinityCanvasEngine.WORLD_HALF_EXTENT) / (InfinityCanvasEngine.WORLD_HALF_EXTENT * 2f)).coerceIn(0f, 0.999f)
                                            val px = (u * bmp.width).toInt().coerceIn(0, bmp.width - 1)
                                            val py = (v * bmp.height).toInt().coerceIn(0, bmp.height - 1)
                                            picked = (bmp.getPixel(px, py).toLong() and 0x00FFFFFFL) or 0xFF000000L
                                        }
                                        // Prefer nearest stroke within 80 world units
                                        var bestDist = 80f
                                        node.strokes.forEach { st ->
                                            st.points.forEach { pt ->
                                                val d = kotlin.math.hypot((pt.x - startWx).toDouble(), (pt.y - startWy).toDouble()).toFloat()
                                                if (d < bestDist) {
                                                    bestDist = d
                                                    picked = st.colorHex
                                                }
                                            }
                                        }
                                        brushColorHex = picked
                                        activeTool = InfinityTool.BRUSH
                                        val hexStr = String.format("#%06X", (picked and 0xFFFFFFL).toInt())
                                        android.widget.Toast.makeText(context, "Farbe aufgenommen: $hexStr", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                    return@awaitEachGesture
                                }
                                if (latestTool == InfinityTool.TEXT) {
                                    pendingTextPoint = startPt
                                    textStampDraft = ""
                                    return@awaitEachGesture
                                }

                                val isShapeTool = latestTool == InfinityTool.LINE || latestTool == InfinityTool.RECT || latestTool == InfinityTool.CIRCLE
                                if (!multiTouchActive) {
                                    activeDraftStroke = listOf(startPt)
                                }

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) break

                                    if (pressed.size >= 2 || latestTool == InfinityTool.NAVIGATE) {
                                        if (!multiTouchActive) {
                                            multiTouchActive = true
                                            activeDraftStroke = emptyList()
                                        }
                                        val zoomChange = event.calculateZoom()
                                        val panChange = event.calculatePan()
                                        val effScale = basePxPerUnit * latestCamScale
                                        if (panChange != Offset.Zero) {
                                            camX = (latestCamX - panChange.x / effScale).coerceIn(-1200f, 1200f)
                                            camY = (latestCamY - panChange.y / effScale).coerceIn(-1200f, 1200f)
                                        }
                                        if (zoomChange != 1f) {
                                            camScale = (latestCamScale * zoomChange).coerceIn(0.28f, 6.0f)
                                        }
                                        checkInfiniteRebase()
                                        event.changes.forEach { it.consume() }
                                    } else if (!multiTouchActive) {
                                        val change = pressed.first()
                                        val effScale = basePxPerUnit * latestCamScale
                                        val wx = latestCamX + (change.position.x - size.width / 2f) / effScale
                                        val wy = latestCamY + (change.position.y - size.height / 2f) / effScale
                                        val curPt = InfinityPoint(wx, wy)
                                        if (isShapeTool) {
                                            activeDraftStroke = when (latestTool) {
                                                InfinityTool.LINE -> InfinityCanvasEngine.buildLinePoints(startPt, curPt)
                                                InfinityTool.RECT -> InfinityCanvasEngine.buildRectPoints(startPt, curPt)
                                                InfinityTool.CIRCLE -> InfinityCanvasEngine.buildCirclePoints(startPt, curPt)
                                                else -> listOf(startPt, curPt)
                                            }
                                        } else {
                                            val prev = activeDraftStroke.lastOrNull()
                                            if (prev == null || abs(wx - prev.x) + abs(wy - prev.y) > 1.2f) {
                                                activeDraftStroke = activeDraftStroke + curPt
                                            }
                                        }
                                        change.consume()
                                    }
                                }

                                // Commit 1-finger stroke / geometry shape when lifted
                                if (!multiTouchActive) {
                                    val pts = activeDraftStroke
                                    activeDraftStroke = emptyList()
                                    if (pts.isNotEmpty()) {
                                        val curProj = latestProject
                                        val node = curProj.nodes[latestNodeId]
                                        if (node != null) {
                                            val isEraser = latestTool == InfinityTool.ERASER
                                            val isGlow = latestTool == InfinityTool.GLOW
                                            val strokeColor = if (isEraser) node.backgroundColorHex else latestBrushColor
                                            val strokeAlpha = if (isEraser) 1.0f else latestBrushAlpha
                                            val newStroke = InfinityStroke(
                                                points = pts,
                                                colorHex = strokeColor,
                                                widthUnits = (latestBrushWidth / latestCamScale.coerceAtLeast(0.4f)).coerceIn(2f, 140f),
                                                alpha = strokeAlpha,
                                                glow = isGlow
                                            )
                                            val expandedStrokes = InfinityCanvasEngine.expandSymmetryStrokes(newStroke, latestSymmetry)
                                            redoStrokesByNode.remove(node.id)
                                            val updatedNode = node.copy(strokes = node.strokes + expandedStrokes)
                                            onUpdateProject(
                                                curProj.copy(
                                                    nodes = curProj.nodes + (updatedNode.id to updatedNode),
                                                    updatedAt = System.currentTimeMillis()
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        .graphicsLayer {}
                        .testTag("infinity_main_canvas")
                ) {
                    val basePxPerUnit = minOf(size.width, size.height) / (InfinityCanvasEngine.WORLD_HALF_EXTENT * 2f)
                    val effScale = basePxPerUnit * camScale
                    val left = size.width / 2f + (-InfinityCanvasEngine.WORLD_HALF_EXTENT - camX) * effScale
                    val top = size.height / 2f + (-InfinityCanvasEngine.WORLD_HALF_EXTENT - camY) * effScale
                    val span = InfinityCanvasEngine.WORLD_HALF_EXTENT * 2f * effScale
                    val rootRect = Rect(left, top, left + span, top + span)

                    // Offscreen-Layer-Caching while drawing: renders static background strokes/portals ONCE
                    // into an offscreen bitmap and blits in O(1) while only the live stroke updates at 60-120Hz!
                    val useStaticSnapshot = activeDraftStroke.isNotEmpty() &&
                        (activeNode.strokes.size >= 6 || activeNode.portals.isNotEmpty() || activeNode.imageUri != null)
                    val cachedBg = if (useStaticSnapshot) {
                        val snapKey = "${project.id}|${project.updatedAt}|${activeNode.id}|${activeNode.strokes.size}|${camX.roundToInt()}|${camY.roundToInt()}|${(camScale * 100f).roundToInt()}|${photoCache.size}|${runtimeCfg.perfEcoRenderMode}"
                        staticLayerCache.getOrRender(
                            widthPx = size.width.roundToInt(),
                            heightPx = size.height.roundToInt(),
                            key = snapKey,
                            density = density,
                            layoutDirection = layoutDirection
                        ) {
                            drawInfinityNodeRecursive(
                                project = project,
                                nodeId = activeNode.id,
                                bounds = rootRect,
                                photoCache = photoCache,
                                remainingDepth = if (runtimeCfg.perfEcoRenderMode) 3 else 4,
                                ecoRenderMode = runtimeCfg.perfEcoRenderMode,
                                scratchPath = scratchStrokePath
                            )
                        }
                    } else null

                    if (cachedBg != null) {
                        drawImage(
                            image = cachedBg,
                            dstOffset = IntOffset.Zero,
                            dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1))
                        )
                    } else {
                        drawInfinityNodeRecursive(
                            project = project,
                            nodeId = activeNode.id,
                            bounds = rootRect,
                            photoCache = photoCache,
                            remainingDepth = if (runtimeCfg.perfEcoRenderMode) 3 else 4,
                            ecoRenderMode = runtimeCfg.perfEcoRenderMode,
                            scratchPath = scratchStrokePath
                        )
                    }

                    // Subtle Symmetry / Mandala axis guides around (0,0)
                    if (symmetryMode != InfinitySymmetry.OFF) {
                        val originX = size.width / 2f - camX * effScale
                        val originY = size.height / 2f - camY * effScale
                        val guideColor = Color(0xFF38BDF8).copy(alpha = 0.24f)
                        drawLine(guideColor, Offset(originX, 0f), Offset(originX, size.height), strokeWidth = 1.5f)
                        if (symmetryMode == InfinitySymmetry.QUAD_4 || symmetryMode == InfinitySymmetry.MANDALA_8) {
                            drawLine(guideColor, Offset(0f, originY), Offset(size.width, originY), strokeWidth = 1.5f)
                        }
                        if (symmetryMode == InfinitySymmetry.MANDALA_8) {
                            val d = maxOf(size.width, size.height)
                            drawLine(guideColor, Offset(originX - d, originY - d), Offset(originX + d, originY + d), strokeWidth = 1.2f)
                            drawLine(guideColor, Offset(originX - d, originY + d), Offset(originX + d, originY - d), strokeWidth = 1.2f)
                        }
                    }

                    // Live brush stroke preview (mirrored/mandala expanded, reusing scratchStrokePath!)
                    if (activeDraftStroke.size >= 2) {
                        val previewChains = InfinityCanvasEngine.expandSymmetryPoints(activeDraftStroke, symmetryMode)
                        val isEraser = activeTool == InfinityTool.ERASER
                        val isGlow = activeTool == InfinityTool.GLOW
                        val previewColor = if (isEraser) Color(activeNode.backgroundColorHex) else Color(brushColorHex).copy(alpha = brushAlpha)
                        val strokePx = (brushWidthUnits * basePxPerUnit).coerceAtLeast(2.5f)
                        previewChains.forEach { chain ->
                            scratchStrokePath.reset()
                            chain.forEachIndexed { idx, pt ->
                                val sx = size.width / 2f + (pt.x - camX) * effScale
                                val sy = size.height / 2f + (pt.y - camY) * effScale
                                if (idx == 0) scratchStrokePath.moveTo(sx, sy) else scratchStrokePath.lineTo(sx, sy)
                            }
                            if (isGlow) {
                                if (!runtimeCfg.perfEcoRenderMode) {
                                    drawPath(
                                        path = scratchStrokePath,
                                        color = previewColor.copy(alpha = (brushAlpha * 0.25f).coerceIn(0.08f, 0.35f)),
                                        style = Stroke(width = strokePx * 2.7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                    )
                                }
                                drawPath(
                                    path = scratchStrokePath,
                                    color = previewColor.copy(alpha = (brushAlpha * 0.55f).coerceIn(0.15f, 0.65f)),
                                    style = Stroke(width = strokePx * 1.55f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                            drawPath(
                                path = scratchStrokePath,
                                color = if (isGlow) Color.White.copy(alpha = brushAlpha * 0.92f) else previewColor,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                    }
                }

                // Quick Portal Dive Chips (Top-Start)
                if (activeNode.portals.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        activeNode.portals.forEach { portal ->
                            Surface(
                                onClick = {
                                    autoDivePlaying = false
                                    navStack.add(InfinityNavEntry(activeNode.id, portal.id))
                                    activeNodeId = portal.childNodeId
                                    camX = 0f; camY = 0f; camScale = 1.0f
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF0D172B).copy(alpha = 0.90f),
                                border = BorderStroke(1.dp, Color(portal.borderColorHex))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Filled.ZoomIn, null, tint = Color(portal.borderColorHex), modifier = Modifier.size(14.dp))
                                    Text(
                                        text = "In ${portal.label}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }

                // Quick Zoom + / - Floating Pill (Bottom-End)
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        onClick = {
                            autoDivePlaying = false
                            camScale = (camScale * 0.72f).coerceAtLeast(0.30f)
                            checkInfiniteRebase()
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF0E1728).copy(alpha = 0.90f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                    ) {
                        Icon(Icons.Filled.Remove, "Rauszoomen", tint = Color.White, modifier = Modifier.padding(8.dp).size(17.dp))
                    }
                    Surface(
                        onClick = {
                            autoDivePlaying = false
                            activeNode.portals.firstOrNull()?.let { p ->
                                camX += (p.centerX - camX) * 0.35f
                                camY += (p.centerY - camY) * 0.35f
                            }
                            camScale = (camScale * 1.38f).coerceAtMost(5.0f)
                            checkInfiniteRebase()
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF0E1728).copy(alpha = 0.90f),
                        border = BorderStroke(1.dp, Color(0xFF38BDF8))
                    ) {
                        Icon(Icons.Filled.Add, "Reinzoomen", tint = Color(0xFF38BDF8), modifier = Modifier.padding(8.dp).size(17.dp))
                    }
                }

                // Compact Radial Pie Menu Trigger Pill (Bottom-Start; 2-Finger-Tap also opens it)
                RadialPieTriggerPill(
                    label = "Pi-Menü",
                    accent = Color(0xFFC084FC),
                    testTagName = "infinity_pie_btn",
                    onClick = {
                        autoDivePlaying = false
                        pieMenuAnchor = Offset.Zero
                    },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                )
            }

            // =================================================================
            // BOTTOM BRUSH, COLOR, OPACITY & UNDO TOOLBAR
            // =================================================================
            Surface(
                color = Color(0xFF0D1425),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val sharedPalette by SmartMediaBridge.sharedPalette.collectAsStateWithLifecycle()
                        val mergedBrushColors = remember(sharedPalette) {
                            (sharedPalette + INFINITY_BRUSH_COLORS).distinct().take(16)
                        }
                        Row(
                            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            mergedBrushColors.forEach { hex ->
                                val selected = brushColorHex == hex && activeTool != InfinityTool.ERASER
                                Box(
                                    modifier = Modifier
                                        .size(if (selected) 30.dp else 25.dp)
                                        .clip(CircleShape)
                                        .background(Color(hex))
                                        .border(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) Color.White else Color.White.copy(alpha = 0.25f),
                                            shape = CircleShape
                                        )
                                        .clickable {
                                            brushColorHex = hex
                                            SmartMediaBridge.pushColorToFront(hex)
                                            if (activeTool == InfinityTool.ERASER || activeTool == InfinityTool.NAVIGATE) {
                                                activeTool = InfinityTool.BRUSH
                                            }
                                        }
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                if (activeNode.strokes.isNotEmpty()) {
                                    val popped = activeNode.strokes.last()
                                    val curRedo = redoStrokesByNode[activeNode.id].orEmpty()
                                    redoStrokesByNode[activeNode.id] = (curRedo + popped).takeLast(40)
                                    val updated = activeNode.copy(strokes = activeNode.strokes.dropLast(1))
                                    onUpdateProject(project.copy(nodes = project.nodes + (updated.id to updated)))
                                }
                            },
                            enabled = activeNode.strokes.isNotEmpty(),
                            modifier = Modifier.size(34.dp).testTag("infinity_undo_btn")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Undo,
                                "Rückgängig",
                                tint = if (activeNode.strokes.isNotEmpty()) Color.White else Color(0xFF475569),
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        val canRedo = redoStrokesByNode[activeNode.id].orEmpty().isNotEmpty()
                        IconButton(
                            onClick = {
                                val list = redoStrokesByNode[activeNode.id].orEmpty()
                                if (list.isNotEmpty()) {
                                    val restored = list.last()
                                    redoStrokesByNode[activeNode.id] = list.dropLast(1)
                                    val updated = activeNode.copy(strokes = activeNode.strokes + restored)
                                    onUpdateProject(project.copy(nodes = project.nodes + (updated.id to updated)))
                                }
                            },
                            enabled = canRedo,
                            modifier = Modifier.size(34.dp).testTag("infinity_redo_btn")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Redo,
                                "Wiederholen",
                                tint = if (canRedo) Color.White else Color(0xFF475569),
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                redoStrokesByNode.remove(activeNode.id)
                                val updated = activeNode.copy(strokes = emptyList())
                                onUpdateProject(project.copy(nodes = project.nodes + (updated.id to updated)))
                            },
                            modifier = Modifier.size(34.dp).testTag("infinity_clear_layer_btn")
                        ) {
                            Icon(Icons.Filled.DeleteSweep, "Ebene leeren", tint = Color(0xFFF87171), modifier = Modifier.size(19.dp))
                        }
                    }

                    // Brush Thickness + Opacity Sliders Side-by-Side
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Größe ${brushWidthUnits.toInt()}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = Color(0xFFCBD5E1)
                        )
                        Slider(
                            value = brushWidthUnits,
                            onValueChange = { brushWidthUnits = it },
                            valueRange = 4f..64f,
                            modifier = Modifier.weight(1f).height(26.dp)
                        )
                        Text(
                            text = "${(brushAlpha * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = Color(0xFF38BDF8)
                        )
                        Slider(
                            value = brushAlpha,
                            onValueChange = { brushAlpha = it },
                            valueRange = 0.15f..1.0f,
                            modifier = Modifier.weight(0.8f).height(26.dp)
                        )
                    }
                }
            }
        }
    }

        pieMenuAnchor?.let { anchor ->
            val canUndoCanvas = activeNode.strokes.isNotEmpty()
            val canRedoCanvas = redoStrokesByNode[activeNode.id].orEmpty().isNotEmpty()
            val rings = remember(activeTool, symmetryMode, canUndoCanvas, canRedoCanvas) {
                listOf(
                    RadialPieRing(
                        label = "Zeichnen",
                        accentHex = 0xFFC084FCL,
                        nodes = listOf(
                            RadialPieNode("brush", "Pinsel", Icons.Filled.Brush, 0xFF38BDF8L, active = activeTool == InfinityTool.BRUSH),
                            RadialPieNode("glow", "Neon", Icons.Filled.AutoAwesome, 0xFFC084FCL, active = activeTool == InfinityTool.GLOW),
                            RadialPieNode("line", "Linie", Icons.Filled.ShowChart, 0xFF34D399L, active = activeTool == InfinityTool.LINE),
                            RadialPieNode("rect", "Rechteck", Icons.Filled.CropSquare, 0xFFFBBF24L, active = activeTool == InfinityTool.RECT),
                            RadialPieNode("circle", "Kreis", Icons.Filled.RadioButtonUnchecked, 0xFF60A5FAL, active = activeTool == InfinityTool.CIRCLE),
                            RadialPieNode("text", "Text", Icons.Filled.TextFields, 0xFFF472B6L, active = activeTool == InfinityTool.TEXT),
                            RadialPieNode("eyedropper", "Pipette", Icons.Filled.Colorize, 0xFF2DD4BFL, active = activeTool == InfinityTool.EYEDROPPER),
                            RadialPieNode("eraser", "Radierer", Icons.Filled.AutoFixOff, 0xFFF87171L, active = activeTool == InfinityTool.ERASER)
                        )
                    ),
                    RadialPieRing(
                        label = "Canvas",
                        accentHex = 0xFF38BDF8L,
                        nodes = listOf(
                            RadialPieNode("navigate", "Nur Zoom", Icons.Filled.PanTool, 0xFF38BDF8L, active = activeTool == InfinityTool.NAVIGATE),
                            RadialPieNode("symmetry", "Symmetrie", Icons.Filled.Flip, 0xFFA78BFAL, active = symmetryMode != InfinitySymmetry.OFF),
                            RadialPieNode("undo", "Undo", Icons.AutoMirrored.Filled.Undo, 0xFF94A3B8L, enabled = canUndoCanvas),
                            RadialPieNode("redo", "Redo", Icons.AutoMirrored.Filled.Redo, 0xFF94A3B8L, enabled = canRedoCanvas),
                            RadialPieNode("reset_zoom", "Zoom 1×", Icons.Filled.Home, 0xFF2DD4BFL),
                            RadialPieNode("portal", "Portal +", Icons.Filled.AddPhotoAlternate, 0xFF8B5CF6L),
                            RadialPieNode("export_png", "PNG", Icons.Filled.Image, 0xFFFBBF24L),
                            RadialPieNode("save", "Speichern", Icons.Filled.Save, 0xFF34D399L)
                        )
                    )
                )
            }
            UniversalRadialPieMenuOverlay(
                anchorPx = anchor,
                viewportWidthPx = pieViewportW,
                viewportHeightPx = pieViewportH,
                rings = rings,
                initialRingIndex = 0,
                titleHint = "2-Finger-Tipp • Infinity Canvas Pi-Menü",
                extraBottomAction = if (activeNode.strokes.isNotEmpty()) {
                    com.example.ui.components.RadialPieExtraAction(
                        label = "→ 3D-CAD Extrude",
                        icon = Icons.Filled.ViewInAr,
                        accentHex = 0xFF2DD4BFL,
                        testTagName = "infinity_pie_to_cad_btn",
                        onClick = { onSendToCad3D(activeNode) }
                    )
                } else null,
                onSelectNode = { id ->
                    autoDivePlaying = false
                    when (id) {
                        "brush" -> activeTool = InfinityTool.BRUSH
                        "glow" -> activeTool = InfinityTool.GLOW
                        "line" -> activeTool = InfinityTool.LINE
                        "rect" -> activeTool = InfinityTool.RECT
                        "circle" -> activeTool = InfinityTool.CIRCLE
                        "text" -> activeTool = InfinityTool.TEXT
                        "eyedropper" -> activeTool = InfinityTool.EYEDROPPER
                        "eraser" -> activeTool = InfinityTool.ERASER
                        "navigate" -> activeTool = InfinityTool.NAVIGATE
                        "symmetry" -> {
                            val entries = InfinitySymmetry.entries
                            symmetryMode = entries[(entries.indexOf(symmetryMode) + 1) % entries.size]
                        }
                        "undo" -> if (activeNode.strokes.isNotEmpty()) {
                            val popped = activeNode.strokes.last()
                            val curRedo = redoStrokesByNode[activeNode.id].orEmpty()
                            redoStrokesByNode[activeNode.id] = (curRedo + popped).takeLast(40)
                            val updated = activeNode.copy(strokes = activeNode.strokes.dropLast(1))
                            onUpdateProject(project.copy(nodes = project.nodes + (updated.id to updated)))
                        }
                        "redo" -> {
                            val list = redoStrokesByNode[activeNode.id].orEmpty()
                            if (list.isNotEmpty()) {
                                val restored = list.last()
                                redoStrokesByNode[activeNode.id] = list.dropLast(1)
                                val updated = activeNode.copy(strokes = activeNode.strokes + restored)
                                onUpdateProject(project.copy(nodes = project.nodes + (updated.id to updated)))
                            }
                        }
                        "reset_zoom" -> {
                            camX = 0f
                            camY = 0f
                            camScale = 1.0f
                        }
                        "portal" -> addNestedPicturePortal(diveImmediately = true)
                        "export_png" -> onExportPng(activeNodeId, depth)
                        "save" -> onSaveProject()
                    }
                },
                onDismiss = { pieMenuAnchor = null }
            )
        }
    }

    // Projects Switcher Dialog
    if (showProjectsDialog) {
        AlertDialog(
            onDismissRequest = { showProjectsDialog = false },
            title = { Text("Infinity-Projekte (${savedProjects.size})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            showProjectsDialog = false
                            newProjectNameDraft = "Unendlichkeit_${savedProjects.size + 1}"
                            showNewProjectDialog = true
                        },
                        modifier = Modifier.fillMaxWidth().testTag("infinity_new_project_btn")
                    ) {
                        Icon(Icons.Filled.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Neues leeres Projekt")
                    }
                    if (savedProjects.isEmpty()) {
                        Text(
                            "Noch keine gespeicherten Projekte. Tippe auf Speichern in der Leiste.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        savedProjects.take(8).forEach { saved ->
                            Surface(
                                onClick = {
                                    onSelectSavedProject(saved)
                                    showProjectsDialog = false
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (saved.id == project.id) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(saved.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${saved.nodes.size} Welten", style = MaterialTheme.typography.labelSmall)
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

    if (showNewProjectDialog) {
        AlertDialog(
            onDismissRequest = { showNewProjectDialog = false },
            title = { Text("Neues Infinity-Projekt") },
            text = {
                OutlinedTextField(
                    value = newProjectNameDraft,
                    onValueChange = { newProjectNameDraft = it },
                    label = { Text("Projektname") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleaned = newProjectNameDraft.trim().ifBlank { "Unendlichkeit_Neu" }
                        onCreateNewProject(cleaned)
                        showNewProjectDialog = false
                    }
                ) { Text("Erstellen") }
            },
            dismissButton = {
                TextButton(onClick = { showNewProjectDialog = false }) { Text("Abbrechen") }
            }
        )
    }

    // Nested Worlds Tree & Portal Size Manager Dialog
    if (showWorldTreeDialog) {
        val treeRows = remember(project) {
            val result = mutableListOf<Triple<String, Int, List<InfinityNavEntry>>>()
            val visited = mutableSetOf<String>()
            fun dfs(nodeId: String, depthLvl: Int, path: List<InfinityNavEntry>) {
                if (!visited.add(nodeId)) return
                result.add(Triple(nodeId, depthLvl, path))
                project.nodes[nodeId]?.portals.orEmpty().forEach { portal ->
                    if (project.nodes.containsKey(portal.childNodeId)) {
                        dfs(portal.childNodeId, depthLvl + 1, path + InfinityNavEntry(nodeId, portal.id))
                    }
                }
            }
            dfs(project.rootNodeId, 0, emptyList())
            result
        }

        AlertDialog(
            onDismissRequest = { showWorldTreeDialog = false },
            title = { Text("Welten-Baum & Portale (${project.nodes.size})") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    treeRows.forEach { (nodeId, depthLvl, path) ->
                        val node = project.nodes[nodeId] ?: return@forEach
                        val isCurrent = nodeId == activeNodeId
                        Surface(
                            onClick = {
                                autoDivePlaying = false
                                navStack.clear()
                                navStack.addAll(path)
                                activeNodeId = nodeId
                                camX = 0f; camY = 0f; camScale = 1.0f
                                showWorldTreeDialog = false
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(start = (depthLvl * 12).dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "E${depthLvl + 1} · ${node.title}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${node.strokes.size} Striche · ${node.portals.size} Portale",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { renameNodeId = nodeId },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Filled.Edit, "Welt umbenennen", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    if (activeNode.portals.isNotEmpty()) {
                        Text(
                            text = "Portale in dieser Ebene anpassen:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                        activeNode.portals.forEach { portal ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${portal.label} (${portal.halfWidth.toInt()}u)",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            val updatedPortals = activeNode.portals.map {
                                                if (it.id == portal.id) it.copy(
                                                    halfWidth = (it.halfWidth * 0.85f).coerceAtLeast(60f),
                                                    halfHeight = (it.halfHeight * 0.85f).coerceAtLeast(60f)
                                                ) else it
                                            }
                                            val updated = activeNode.copy(portals = updatedPortals)
                                            onUpdateProject(project.copy(nodes = project.nodes + (updated.id to updated)))
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) { Text("−", style = MaterialTheme.typography.labelSmall) }
                                    OutlinedButton(
                                        onClick = {
                                            val updatedPortals = activeNode.portals.map {
                                                if (it.id == portal.id) it.copy(
                                                    halfWidth = (it.halfWidth * 1.18f).coerceAtMost(700f),
                                                    halfHeight = (it.halfHeight * 1.18f).coerceAtMost(700f)
                                                ) else it
                                            }
                                            val updated = activeNode.copy(portals = updatedPortals)
                                            onUpdateProject(project.copy(nodes = project.nodes + (updated.id to updated)))
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) { Text("+", style = MaterialTheme.typography.labelSmall) }
                                    OutlinedButton(
                                        onClick = {
                                            val updatedPortals = activeNode.portals.map {
                                                if (it.id == portal.id) it.copy(centerX = 0f, centerY = 0f) else it
                                            }
                                            val updated = activeNode.copy(portals = updatedPortals)
                                            onUpdateProject(project.copy(nodes = project.nodes + (updated.id to updated)))
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) { Text("Mitte", style = MaterialTheme.typography.labelSmall) }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showWorldTreeDialog = false }) { Text("Schließen") }
            }
        )
    }

    renameNodeId?.let { targetId ->
        val targetNode = project.nodes[targetId]
        if (targetNode != null) {
            var titleDraft by remember(targetId) { mutableStateOf(targetNode.title) }
            AlertDialog(
                onDismissRequest = { renameNodeId = null },
                title = { Text("Welt umbenennen") },
                text = {
                    OutlinedTextField(
                        value = titleDraft,
                        onValueChange = { titleDraft = it },
                        label = { Text("Name der Ebene") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        val clean = titleDraft.trim()
                        if (clean.isNotEmpty()) {
                            val updated = targetNode.copy(title = clean)
                            onUpdateProject(project.copy(nodes = project.nodes + (updated.id to updated)))
                        }
                        renameNodeId = null
                    }) { Text("Speichern") }
                },
                dismissButton = {
                    TextButton(onClick = { renameNodeId = null }) { Text("Abbrechen") }
                }
            )
        }
    }

    pendingTextPoint?.let { pos ->
        AlertDialog(
            onDismissRequest = { pendingTextPoint = null },
            title = { Text("Text-Stempel platzieren") },
            text = {
                OutlinedTextField(
                    value = textStampDraft,
                    onValueChange = { textStampDraft = it },
                    label = { Text("Text eingeben (skaliert mit Zoom)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val clean = textStampDraft.trim()
                    if (clean.isNotEmpty()) {
                        val stamp = InfinityTextStamp(
                            text = clean,
                            x = pos.x,
                            y = pos.y,
                            colorHex = brushColorHex,
                            fontSizeUnits = (brushWidthUnits * 4.5f / camScale.coerceAtLeast(0.4f)).coerceIn(32f, 240f)
                        )
                        val updated = activeNode.copy(textStamps = activeNode.textStamps + stamp)
                        onUpdateProject(project.copy(nodes = project.nodes + (updated.id to updated), updatedAt = System.currentTimeMillis()))
                    }
                    pendingTextPoint = null
                }) { Text("Stempeln") }
            },
            dismissButton = {
                TextButton(onClick = { pendingTextPoint = null }) { Text("Abbrechen") }
            }
        )
    }
}

private fun loadDownscaledPortalBitmap(
    context: android.content.Context,
    uriString: String,
    maxDim: Int
): android.graphics.Bitmap? = runCatching {
    val uri = Uri.parse(uriString)
    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
    var sample = 1
    while (boundsOpts.outWidth / sample > maxDim * 2 || boundsOpts.outHeight / sample > maxDim * 2) {
        sample *= 2
    }
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
}.getOrNull()

private fun DrawScope.drawInfinityNodeRecursive(
    project: InfinityCanvasProject,
    nodeId: String,
    bounds: Rect,
    photoCache: Map<String, ImageBitmap>,
    remainingDepth: Int,
    ecoRenderMode: Boolean = false,
    scratchPath: Path = Path()
) {
    val node = project.nodes[nodeId] ?: return
    if (bounds.width < 3f || bounds.height < 3f) return
    if (bounds.right < 0f || bounds.left > size.width || bounds.bottom < 0f || bounds.top > size.height) return

    clipRect(bounds.left, bounds.top, bounds.right, bounds.bottom) {
        drawRect(
            color = Color(node.backgroundColorHex),
            topLeft = Offset(bounds.left, bounds.top),
            size = Size(bounds.width, bounds.height)
        )

        // Draw portal gallery photo if attached to this node!
        val photoBmp = node.imageUri?.let { photoCache[it] }
        if (photoBmp != null && bounds.width >= 10f && bounds.height >= 10f) {
            drawImage(
                image = photoBmp,
                dstOffset = IntOffset(bounds.left.roundToInt(), bounds.top.roundToInt()),
                dstSize = IntSize(bounds.width.roundToInt().coerceAtLeast(1), bounds.height.roundToInt().coerceAtLeast(1))
            )
        }

        val scaleX = bounds.width / (InfinityCanvasEngine.WORLD_HALF_EXTENT * 2f)
        val scaleY = bounds.height / (InfinityCanvasEngine.WORLD_HALF_EXTENT * 2f)
        val cx = bounds.center.x
        val cy = bounds.center.y

        // Subtle boundary frame for current world
        drawRect(
            color = Color.White.copy(alpha = 0.08f),
            topLeft = Offset(bounds.left, bounds.top),
            size = Size(bounds.width, bounds.height),
            style = Stroke(width = 1.5f)
        )

        // Draw vector strokes with Viewport Frustum Culling + zero per-stroke Path allocation
        val viewW = size.width
        val viewH = size.height
        node.strokes.forEach { st ->
            if (st.points.isEmpty()) return@forEach
            val strokePx = (st.widthUnits * scaleX).coerceAtLeast(1.1f)
            val pad = if (st.glow) strokePx * 3f else strokePx * 1.2f

            // Frustum culling: skip strokes completely outside visible screen viewport!
            var minX = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            var minY = Float.POSITIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY
            for (pt in st.points) {
                val sx = cx + pt.x * scaleX
                val sy = cy + pt.y * scaleY
                if (sx < minX) minX = sx
                if (sx > maxX) maxX = sx
                if (sy < minY) minY = sy
                if (sy > maxY) maxY = sy
            }
            if (maxX + pad < 0f || minX - pad > viewW || maxY + pad < 0f || minY - pad > viewH) {
                return@forEach
            }

            val baseAlpha = st.alpha.coerceIn(0.05f, 1f)
            val col = Color(st.colorHex).copy(alpha = baseAlpha)
            if (st.points.size == 1) {
                val p0 = Offset(cx + st.points[0].x * scaleX, cy + st.points[0].y * scaleY)
                if (st.glow) {
                    if (!ecoRenderMode) {
                        drawCircle(col.copy(alpha = baseAlpha * 0.25f), strokePx * 1.4f, p0)
                    }
                    drawCircle(Color.White.copy(alpha = baseAlpha * 0.9f), strokePx * 0.45f, p0)
                } else {
                    drawCircle(col, strokePx * 0.5f, p0)
                }
            } else {
                scratchPath.reset()
                st.points.forEachIndexed { idx, pt ->
                    val sx = cx + pt.x * scaleX
                    val sy = cy + pt.y * scaleY
                    if (idx == 0) scratchPath.moveTo(sx, sy) else scratchPath.lineTo(sx, sy)
                }
                if (st.glow) {
                    if (!ecoRenderMode) {
                        drawPath(
                            path = scratchPath,
                            color = col.copy(alpha = (baseAlpha * 0.24f).coerceIn(0.05f, 0.32f)),
                            style = Stroke(width = strokePx * 2.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                    drawPath(
                        path = scratchPath,
                        color = col.copy(alpha = (baseAlpha * 0.55f).coerceIn(0.12f, 0.65f)),
                        style = Stroke(width = strokePx * 1.55f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = scratchPath,
                        color = Color.White.copy(alpha = (baseAlpha * 0.92f).coerceIn(0.2f, 1f)),
                        style = Stroke(width = (strokePx * 0.72f).coerceAtLeast(1f), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                } else {
                    drawPath(
                        path = scratchPath,
                        color = col,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
        }

        // Draw Text Stamps at native world scale
        if (node.textStamps.isNotEmpty()) {
            val nativeCanvas = drawContext.canvas.nativeCanvas
            val textPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = android.graphics.Paint.Align.CENTER
                isFakeBoldText = true
            }
            node.textStamps.forEach { ts ->
                val pxSize = (ts.fontSizeUnits * scaleX).coerceIn(4f, 220f)
                val tx = cx + ts.x * scaleX
                val ty = cy + ts.y * scaleY
                if (pxSize >= 5f && tx in -200f..(viewW + 200f) && ty in -200f..(viewH + 200f)) {
                    textPaint.color = ts.colorHex.toInt()
                    textPaint.textSize = pxSize
                    nativeCanvas.drawText(ts.text, tx, ty, textPaint)
                }
            }
        }

        // Recursively draw all Picture-in-Picture child portals inside this world!
        if (remainingDepth > 0) {
            node.portals.forEach { portal ->
                val childRect = Rect(
                    left = cx + (portal.centerX - portal.halfWidth) * scaleX,
                    top = cy + (portal.centerY - portal.halfHeight) * scaleY,
                    right = cx + (portal.centerX + portal.halfWidth) * scaleX,
                    bottom = cy + (portal.centerY + portal.halfHeight) * scaleY
                )
                drawInfinityNodeRecursive(project, portal.childNodeId, childRect, photoCache, remainingDepth - 1, ecoRenderMode, scratchPath)
                drawRect(
                    color = Color(portal.borderColorHex),
                    topLeft = Offset(childRect.left, childRect.top),
                    size = Size(childRect.width, childRect.height),
                    style = Stroke(width = (3f * scaleX).coerceIn(1.4f, 4.5f))
                )
            }
        }
    }
}

/**
 * Offscreen static layer cache for Infinity Canvas.
 * Freezes committed strokes, photos, and nested portals into a reusable offscreen Bitmap while
 * the user actively draws a new stroke, eliminating O(N) redraw overhead during 60-120Hz touch input.
 */
private class InfinityStaticLayerCache {
    private var bitmap: android.graphics.Bitmap? = null
    private var imageBitmap: ImageBitmap? = null
    private var lastKey: String = ""
    private val offscreenScope = CanvasDrawScope()

    fun getOrRender(
        widthPx: Int,
        heightPx: Int,
        key: String,
        density: Density,
        layoutDirection: LayoutDirection,
        render: DrawScope.() -> Unit
    ): ImageBitmap? {
        if (widthPx < 32 || heightPx < 32 || widthPx > 2800 || heightPx > 2800) return null
        val curBmp = bitmap
        val curImg = imageBitmap
        if (lastKey == key && curBmp != null && !curBmp.isRecycled && curImg != null &&
            curBmp.width == widthPx && curBmp.height == heightPx
        ) {
            return curImg
        }
        val targetBmp = if (curBmp != null && !curBmp.isRecycled && curBmp.width == widthPx && curBmp.height == heightPx) {
            curBmp.eraseColor(android.graphics.Color.TRANSPARENT)
            curBmp
        } else {
            curBmp?.let { if (!it.isRecycled) it.recycle() }
            runCatching {
                android.graphics.Bitmap.createBitmap(widthPx, heightPx, android.graphics.Bitmap.Config.ARGB_8888)
            }.getOrNull() ?: return null
        }
        val img = if (targetBmp === curBmp && curImg != null) curImg else targetBmp.asImageBitmap()
        val composeCanvas = ComposeCanvas(img)
        offscreenScope.draw(
            density = density,
            layoutDirection = layoutDirection,
            canvas = composeCanvas,
            size = Size(widthPx.toFloat(), heightPx.toFloat()),
            block = render
        )
        bitmap = targetBmp
        imageBitmap = img
        lastKey = key
        return img
    }

    fun recycle() {
        bitmap?.let { if (!it.isRecycled) it.recycle() }
        bitmap = null
        imageBitmap = null
        lastKey = ""
    }
}
