package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ViewInAr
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CadCornerStyle
import com.example.data.CadPoint2D
import com.example.data.CadProject
import com.example.data.CadScaleUnit
import com.example.data.CadShapeEngine
import com.example.data.CadShapeItem
import com.example.data.CadShapeType
import com.example.data.CadTextureWrapMode
import com.example.media.RamTelemetryState
import com.example.media.SmartMediaBridge
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

private enum class CadInspectorTab(val label: String) {
    ADD("+ Formen"),
    DIMENSIONS("Maße"),
    STYLE("Design"),
    TOOLS("Werkzeuge")
}

private data class ExactInputRequest(
    val title: String,
    val initialValue: Float,
    val unit: String,
    val min: Float,
    val max: Float,
    val onApply: (Float) -> Unit
)

@Composable
fun BasicCadStudioScreen(
    project: CadProject,
    savedProjects: List<CadProject>,
    ramTelemetry: RamTelemetryState,
    onUpdateProject: (CadProject) -> Unit,
    onSelectSavedProject: (CadProject) -> Unit,
    onSaveProject: () -> Unit,
    onExportSvg: (List<CadShapeItem>, String, String) -> Unit,
    onExportStl: (List<CadShapeItem>, String) -> Unit,
    onExportStep: (List<CadShapeItem>, String) -> Unit,
    onExportObj: (List<CadShapeItem>, String) -> Unit = { _, _ -> },
    onOpen3DLibrary: () -> Unit = {},
    onExportBackToLibraryWithGif: (List<CadShapeItem>, String) -> Unit = { _, _ -> },
    onExport360Mp4: (List<CadShapeItem>, String) -> Unit = { _, _ -> },
    onShareActiveCadStl: (List<CadShapeItem>, String) -> Unit = { _, _ -> },
    onExportBom: (List<CadShapeItem>, CadShapeEngine.CadMaterial) -> Unit = { _, _ -> },
    onSendToWebCanvas: (List<CadShapeItem>, String, String) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val undoStack = remember(project.id) { mutableStateListOf<CadProject>() }
    val redoStack = remember(project.id) { mutableStateListOf<CadProject>() }
    var renameProjectDialog by remember { mutableStateOf(false) }
    var renameShapeDialog by remember { mutableStateOf(false) }

    fun pushUpdate(next: CadProject) {
        undoStack.add(project)
        if (undoStack.size > 25) undoStack.removeAt(0)
        redoStack.clear()
        onUpdateProject(next)
    }

    // Infinity 3D World-in-World Stack (empty = root world in mm; entries = subWorldIds going µm -> nm -> pm -> ∞!)
    val worldStack = remember(project.id) { mutableStateListOf<String>() }
    val activeSubWorldId = worldStack.lastOrNull()
    val activeSubWorld = activeSubWorldId?.let { project.subWorlds[it] }
    val activeShapes = activeSubWorld?.shapes ?: project.shapes
    val activeScaleUnit: CadScaleUnit = activeSubWorld?.scaleUnit ?: project.scaleUnit
    val activeUnitSymbol = activeScaleUnit.symbol

    BackHandler {
        if (worldStack.isNotEmpty()) {
            worldStack.removeAt(worldStack.lastIndex)
        } else {
            onClose()
        }
    }

    var selectedShapeId by remember(project.id, activeSubWorldId) {
        mutableStateOf(activeShapes.firstOrNull()?.id)
    }
    var view3D by remember { mutableStateOf(false) }
    var showDimensions by remember { mutableStateOf(true) }
    var active3DDimAxis by remember { mutableStateOf<CadDimAxis?>(null) }
    var sketchModeActive by remember { mutableStateOf(false) }
    val sketchDraftPoints = remember { mutableStateListOf<CadPoint2D>() }
    var caliperModeActive by remember { mutableStateOf(false) }
    val caliperPoints = remember { mutableStateListOf<CadPoint2D>() }
    val runtimeCfg = com.example.ui.components.LocalStudioRuntimeConfig.current
    var selectedMaterial by remember(runtimeCfg.cadDefaultMaterial) {
        mutableStateOf(
            CadShapeEngine.CadMaterial.entries.firstOrNull {
                it.name.equals(runtimeCfg.cadDefaultMaterial, ignoreCase = true)
            } ?: CadShapeEngine.CadMaterial.PLA
        )
    }
    var layerHeightMm by remember { mutableFloatStateOf(0.20f) }
    var infillPercent by remember { mutableStateOf(20) }
    var showTemplateDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showGestureHelp by remember { mutableStateOf(false) }
    var activeTool by remember(project.id) { mutableStateOf(CadActiveTool.SELECT) }
    var clipAxis by remember { mutableStateOf(CadClipAxis.OFF) }
    var clipPositionMm by remember { mutableFloatStateOf(10f) }
    var highlightThinWalls by remember { mutableStateOf(false) }
    var showProEngineeringDialog by remember { mutableStateOf(false) }
    var plasticityPanelOpen by remember(project.id) { mutableStateOf(false) }
    var plasticityTab by remember(project.id) { mutableStateOf(com.example.ui.components.CadPlasticityTab.PLANES) }
    var showSketchPlaneGrid by remember { mutableStateOf(true) }
    var previewEdgeKind by remember(project.id) { mutableStateOf<com.example.data.CadObjectEdgeKind?>(null) }
    var show3DGizmo by remember(project.id) { mutableStateOf(true) }
    var explodeFactor by remember(project.id) { mutableFloatStateOf(0f) }
    var motionMode by remember(project.id) { mutableStateOf(com.example.data.CadAssemblyMotionMode.OFF) }
    var motionPhaseDeg by remember(project.id) { mutableFloatStateOf(0f) }
    var collisionCheckEnabled by remember(project.id) { mutableStateOf(false) }
    var layerSliceFraction by remember(project.id) { mutableFloatStateOf(1f) }
    var pendingPhotoWidthMm by remember { mutableFloatStateOf(65f) }
    var pendingPhotoDepthMm by remember { mutableFloatStateOf(8f) }
    var pendingPhotoInvert by remember { mutableStateOf(false) }
    LaunchedEffect(motionMode) {
        if (motionMode == com.example.data.CadAssemblyMotionMode.OFF) {
            motionPhaseDeg = 0f
        } else {
            while (true) {
                kotlinx.coroutines.delay(40L)
                motionPhaseDeg = (motionPhaseDeg + 3.5f) % 360f
            }
        }
    }
    val activeSketchPlane = remember(project.sketchPlanes, project.activePlaneId) {
        project.sketchPlanes.firstOrNull { it.id == project.activePlaneId }
            ?: project.sketchPlanes.firstOrNull()
            ?: com.example.data.defaultCadSketchPlanes().first()
    }
    var paramVariables by remember(project.id) { mutableStateOf(com.example.data.CadFormulaEvaluator.defaultVariables()) }
    var paramBindings by remember(project.id) { mutableStateOf<Map<String, com.example.data.CadShapeParamBinding>>(emptyMap()) }
    var showOverhangHeatmap by remember { mutableStateOf(false) }
    var showPrintBedMm by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var activeGhostSnapshotId by remember(project.id) { mutableStateOf<String?>(null) }
    var ghostSnapshotShapes by remember(project.id) { mutableStateOf<List<CadShapeItem>>(emptyList()) }
    val overhangAnalysis = remember(activeShapes, showOverhangHeatmap) {
        if (showOverhangHeatmap) com.example.data.CadProEngineeringEngine.analyzeOverhangs(activeShapes) else null
    }
    var lineDraftStart by remember(project.id) { mutableStateOf<CadPoint2D?>(null) }
    var inspectorExpanded by remember(project.id) { mutableStateOf(false) }
    var activeInspectorTab by remember(project.id) {
        mutableStateOf(if (activeShapes.isEmpty()) CadInspectorTab.ADD else CadInspectorTab.DIMENSIONS)
    }
    var gearTeeth by remember { mutableStateOf(16) }
    var gearDiameterMm by remember { mutableFloatStateOf(48f) }
    var pxPerMm by remember { mutableFloatStateOf(4.2f) }
    var orbitYawDeg by remember { mutableFloatStateOf(36f) }
    var orbitPitchDeg by remember { mutableFloatStateOf(30f) }
    var exactInputRequest by remember { mutableStateOf<ExactInputRequest?>(null) }

    // RAM-safe downscaled texture bitmap cache for Auto-Snapped & Cylinder-Wrapped images!
    val textureBitmaps = remember { mutableStateMapOf<String, Bitmap>() }
    val neededTextureUris = remember(activeShapes) {
        activeShapes.mapNotNull { it.textureUri }.distinct()
    }
    LaunchedEffect(neededTextureUris, runtimeCfg.perfSmartImageCacheMb) {
        val texEdge = if (runtimeCfg.perfSmartImageCacheMb <= 64) 256 else 384
        neededTextureUris.forEach { uriStr ->
            if (!textureBitmaps.containsKey(uriStr)) {
                val bmp = withContext(Dispatchers.IO) { decodeSmallTextureBitmap(context, uriStr, texEdge) }
                if (bmp != null) textureBitmaps[uriStr] = bmp
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            textureBitmaps.values.forEach { runCatching { if (!it.isRecycled) it.recycle() } }
            textureBitmaps.clear()
        }
    }

    val selectedShape = activeShapes.firstOrNull { it.id == selectedShapeId }
        ?: activeShapes.firstOrNull()
    var measureTargetId by remember(project.id, activeSubWorldId) { mutableStateOf<String?>(null) }
    val sharedPalette by SmartMediaBridge.sharedPalette.collectAsStateWithLifecycle()
    val metrics = remember(activeShapes) {
        CadShapeEngine.calculateMetrics(project.copy(shapes = activeShapes))
    }

    val snapPresets = listOf(0.01f, 0.05f, 0.10f, 0.50f, 1.00f, 5.00f)

    fun updateActiveShapes(newShapes: List<CadShapeItem>) {
        if (activeSubWorld != null) {
            val updatedSub = activeSubWorld.copy(shapes = newShapes)
            pushUpdate(
                project.copy(
                    subWorlds = project.subWorlds + (updatedSub.id to updatedSub),
                    updatedAt = System.currentTimeMillis()
                )
            )
        } else {
            pushUpdate(
                project.copy(
                    shapes = newShapes,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun updateSelected(transform: (CadShapeItem) -> CadShapeItem) {
        val targetId = selectedShape?.id ?: return
        updateActiveShapes(activeShapes.map { if (it.id == targetId) transform(it) else it })
    }

    fun diveIntoShapeSubWorld(shape: CadShapeItem) {
        val existingId = shape.subWorldId
        if (existingId != null && project.subWorlds.containsKey(existingId)) {
            worldStack.add(existingId)
            pxPerMm = 4.2f
            view3D = true
            return
        }
        val nextDepth = worldStack.size + 1
        val newSub = CadShapeEngine.createStarterNanoSubWorld(shape, activeScaleUnit, nextDepth)
        val updatedShapes = activeShapes.map { if (it.id == shape.id) it.copy(subWorldId = newSub.id) else it }
        val updatedProject = if (activeSubWorld != null) {
            project.copy(
                subWorlds = project.subWorlds + (activeSubWorld.id to activeSubWorld.copy(shapes = updatedShapes)) + (newSub.id to newSub),
                updatedAt = System.currentTimeMillis()
            )
        } else {
            project.copy(
                shapes = updatedShapes,
                subWorlds = project.subWorlds + (newSub.id to newSub),
                updatedAt = System.currentTimeMillis()
            )
        }
        onUpdateProject(updatedProject)
        worldStack.add(newSub.id)
        pxPerMm = 4.2f
        view3D = true
    }

    // Zero-Permission Android Photo Picker for Image Auto-Snap & Cylinder Wrapping!
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null && selectedShape != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val autoMode = CadShapeEngine.defaultAutoSnapMode(selectedShape.type)
            updateSelected { sh ->
                sh.copy(
                    textureUri = uri.toString(),
                    textureWrapMode = if (sh.textureWrapMode == CadTextureWrapMode.NONE) autoMode else sh.textureWrapMode
                )
            }
            view3D = true
        }
    }

    // Zero-Permission Document Picker for Binary/ASCII STL Import!
    val stlImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val imported = withContext(Dispatchers.IO) {
                    val bytes = runCatching {
                        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    }.getOrNull() ?: return@withContext null
                    val name = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: "STL-Teil"
                    CadShapeEngine.importStlBytesToCadShape(bytes, name)
                }
                if (imported != null) {
                    updateActiveShapes(activeShapes + imported)
                    selectedShapeId = imported.id
                    caliperModeActive = false
                    sketchModeActive = false
                    view3D = true
                    android.widget.Toast.makeText(context, "STL importiert: ${imported.label}", android.widget.Toast.LENGTH_SHORT).show()
                } else {
                    android.widget.Toast.makeText(context, "Keine gültige STL-Datei erkannt.", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // Zero-Permission Photo Picker for Low-RAM Photo/Sketch -> 3D CAD Contour Tracer (<=256px transient bitmap!)
    val photoTraceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    com.example.data.CadPhotoTraceAndBlueprintEngine.tracePhotoUriToCadShape(
                        context = context,
                        uri = uri,
                        targetWidthMm = pendingPhotoWidthMm,
                        extrudeDepthMm = pendingPhotoDepthMm,
                        invertBrightness = pendingPhotoInvert,
                        label = "Foto-Scan ${activeShapes.size + 1}"
                    )
                }
                if (res != null) {
                    val placed = CadShapeEngine.smartPlaceInsertedShapes(activeShapes, listOf(res.shape))
                    updateActiveShapes(activeShapes + placed)
                    selectedShapeId = placed.firstOrNull()?.id
                    view3D = true
                    android.widget.Toast.makeText(
                        context,
                        "Foto → 3D: ${res.pointCount} Konturpunkte (${CadShapeEngine.formatMm(res.widthMm)}×${CadShapeEngine.formatMm(res.heightMm)} mm)",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                } else {
                    android.widget.Toast.makeText(
                        context,
                        "Keine klare Kontur erkannt — Modus 'Hell/Dunkel' testen.",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    fun triggerExportBlueprintPdf() {
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                runCatching {
                    val wsRoot = java.io.File(context.filesDir, "SwipeDeckWorkspace")
                    com.example.data.CadPhotoTraceAndBlueprintEngine.exportTechnicalBlueprintPdf(
                        workspaceRoot = wsRoot,
                        project = project,
                        shapes = activeShapes,
                        material = selectedMaterial,
                        unitSymbol = activeUnitSymbol
                    )
                }.getOrNull()
            }
            if (file != null) {
                android.widget.Toast.makeText(
                    context,
                    "DIN-Bauplan gespeichert: SwipeDeck/CAD/${file.name}",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            } else {
                android.widget.Toast.makeText(context, "PDF-Bauplan konnte nicht erstellt werden.", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun applyAxisValue(axis: CadDimAxis, rawValue: Float) {
        val v = CadShapeEngine.roundTenth(rawValue)
        updateSelected { sh ->
            when (axis) {
                CadDimAxis.WIDTH_X -> {
                    val safe = v.coerceIn(0.1f, 200f)
                    if (sh.type == CadShapeType.HOLE || sh.type == CadShapeType.HEXAGON) {
                        sh.copy(widthMm = safe, heightMm = safe)
                    } else sh.copy(widthMm = safe)
                }
                CadDimAxis.HEIGHT_Y -> sh.copy(heightMm = v.coerceIn(0.1f, 200f))
                CadDimAxis.DEPTH_Z -> sh.copy(depthMm = v.coerceIn(0.1f, 120f), extruded = true)
                CadDimAxis.CORNER -> {
                    val maxC = (minOf(sh.widthMm, sh.heightMm) * 0.46f).coerceAtLeast(0.1f)
                    val safeC = v.coerceIn(0f, maxC)
                    sh.copy(
                        cornerRadiusMm = safeC,
                        cornerStyle = if (safeC > 0.05f && sh.cornerStyle == CadCornerStyle.SHARP) CadCornerStyle.FILLET else sh.cornerStyle
                    )
                }
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = Color(0xFF070C16),
        topBar = {
            Surface(color = Color(0xFF0B1120).copy(alpha = 0.96f), shadowElevation = 8.dp) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            onClick = {
                                if (worldStack.isNotEmpty()) worldStack.removeAt(worldStack.lastIndex) else onClose()
                            },
                            shape = CircleShape,
                            color = Color(0xFF131C30),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                            modifier = Modifier.size(38.dp).testTag("cad_back_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück", tint = Color.White, modifier = Modifier.size(19.dp))
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeSubWorld?.title ?: "3D-CAD Studio · ${project.name}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = String.format(
                                    Locale.GERMANY,
                                    "Ebene %d (%s) · %.1f × %.1f × %.1f %s",
                                    worldStack.size + 1,
                                    activeScaleUnit.symbol,
                                    metrics.boundingWidthMm,
                                    metrics.boundingHeightMm,
                                    metrics.maxDepthMm,
                                    activeUnitSymbol
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFamily,
                                color = Color(0xFF5EEAD4),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { renameProjectDialog = true },
                            modifier = Modifier.size(34.dp).testTag("cad_rename_project_btn")
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = "Projekt umbenennen", tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = {
                                if (undoStack.isNotEmpty()) {
                                    redoStack.add(project)
                                    val prev = undoStack.removeAt(undoStack.lastIndex)
                                    onUpdateProject(prev)
                                }
                            },
                            enabled = undoStack.isNotEmpty(),
                            modifier = Modifier.size(34.dp).testTag("cad_undo_btn")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Undo,
                                contentDescription = "Rückgängig",
                                tint = if (undoStack.isNotEmpty()) Color.White else Color(0xFF475569),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                if (redoStack.isNotEmpty()) {
                                    undoStack.add(project)
                                    val next = redoStack.removeAt(redoStack.lastIndex)
                                    onUpdateProject(next)
                                }
                            },
                            enabled = redoStack.isNotEmpty(),
                            modifier = Modifier.size(34.dp).testTag("cad_redo_btn")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Redo,
                                contentDescription = "Wiederholen",
                                tint = if (redoStack.isNotEmpty()) Color.White else Color(0xFF475569),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                plasticityPanelOpen = !plasticityPanelOpen
                                if (plasticityPanelOpen) {
                                    inspectorExpanded = false
                                    view3D = true
                                } else {
                                    previewEdgeKind = null
                                }
                            },
                            modifier = Modifier.size(34.dp).testTag("cad_open_plasticity_btn")
                        ) {
                            Icon(
                                Icons.Filled.ViewInAr,
                                contentDescription = "Plasticity 3D-Formen (Ebenen, Sweep/Cut, Loft, Revolve)",
                                tint = if (plasticityPanelOpen) Color(0xFFFDE047) else Color(0xFFA78BFA),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(onClick = { showProEngineeringDialog = true }, modifier = Modifier.size(34.dp).testTag("cad_open_pro_toolbox_btn")) {
                            Icon(Icons.Filled.Build, contentDescription = "CAD Profi-Werkzeuge", tint = Color(0xFF38BDF8), modifier = Modifier.size(19.dp))
                        }
                        IconButton(onClick = onSaveProject, modifier = Modifier.size(34.dp).testTag("cad_save_btn")) {
                            Icon(Icons.Filled.Save, contentDescription = "CAD-Projekt speichern", tint = Color(0xFF34D399), modifier = Modifier.size(19.dp))
                        }
                        Button(
                            onClick = { showExportDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF34D399), contentColor = Color(0xFF062016)),
                            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 2.dp),
                            modifier = Modifier.height(32.dp).testTag("cad_open_export_sheet_btn")
                        ) {
                            Icon(Icons.Filled.Share, null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Export", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }

                    // Infinity 3D World Depth Breadcrumb Strip (mm -> µm -> nm -> pm)
                    if (worldStack.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 10.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                onClick = { worldStack.clear() },
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFF16243D)
                            ) {
                                Text(
                                    text = "Welt 1 (${project.scaleUnit.symbol})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF38BDF8),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                            worldStack.forEachIndexed { idx, swId ->
                                val sw = project.subWorlds[swId]
                                Text("›", color = Color(0xFF64748B))
                                Surface(
                                    onClick = {
                                        while (worldStack.size > idx + 1) worldStack.removeAt(worldStack.lastIndex)
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (idx == worldStack.lastIndex) Color(0xFF311B5C) else Color(0xFF16243D),
                                    border = if (idx == worldStack.lastIndex) BorderStroke(1.dp, Color(0xFFA78BFA)) else null
                                ) {
                                    Text(
                                        text = "Welt ${idx + 2} (${sw?.scaleUnit?.symbol ?: "nm"})",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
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
            val animatedShapes = remember(activeShapes, explodeFactor, motionMode, motionPhaseDeg) {
                com.example.data.CadAssemblyAndMotionEngine.applyRuntimeDisplayTransforms(
                    shapes = activeShapes,
                    explodeFactor = explodeFactor,
                    motionMode = motionMode,
                    motionPhaseDeg = motionPhaseDeg
                )
            }
            val layerPreviewPair = remember(animatedShapes, layerSliceFraction, layerHeightMm) {
                com.example.data.CadManufacturingToolsEngine.applyLayerSlicePreview(
                    shapes = animatedShapes,
                    sliceFraction = layerSliceFraction,
                    layerHeightMm = layerHeightMm
                )
            }
            val displayShapes = layerPreviewPair.first
            val layerPreviewInfo = layerPreviewPair.second
            val collisionReport = remember(displayShapes, collisionCheckEnabled) {
                if (collisionCheckEnabled) com.example.data.CadAssemblyAndMotionEngine.detectCollisions(displayShapes) else null
            }
            val displaySelectedShape = displayShapes.firstOrNull { it.id == selectedShapeId }
                ?: displayShapes.firstOrNull()
            val highlightedEdgePair = remember(displaySelectedShape, previewEdgeKind, plasticityPanelOpen) {
                if (plasticityPanelOpen && displaySelectedShape != null && previewEdgeKind != null) {
                    com.example.data.CadPlasticityEngine.extractObjectEdgePath(displaySelectedShape, previewEdgeKind!!)
                } else {
                    emptyList<com.example.data.CadPoint3D>() to false
                }
            }
            CadViewportSection(
                shapes = displayShapes,
                gridSnapStep = project.gridSnapMm,
                snapEnabled = project.snapEnabled,
                scaleUnitSymbol = activeUnitSymbol,
                textureBitmaps = textureBitmaps,
                selectedShape = displaySelectedShape,
                view3D = view3D,
                showDimensions = showDimensions,
                active3DDimAxis = active3DDimAxis,
                activeTool = activeTool,
                lineDraftStart = lineDraftStart,
                sketchModeActive = sketchModeActive,
                sketchDraftPoints = sketchDraftPoints,
                caliperModeActive = caliperModeActive,
                caliperPoints = caliperPoints,
                pxPerMm = pxPerMm,
                orbitYawDeg = orbitYawDeg,
                orbitPitchDeg = orbitPitchDeg,
                modifier = Modifier.weight(if (inspectorExpanded || plasticityPanelOpen) 0.50f else 1f),
                onSelectShape = { selectedShapeId = it },
                onUpdateShapes = { edited ->
                    if (explodeFactor > 0.001f || motionMode != com.example.data.CadAssemblyMotionMode.OFF) {
                        explodeFactor = 0f
                        motionMode = com.example.data.CadAssemblyMotionMode.OFF
                    }
                    updateActiveShapes(edited)
                },
                onAddSketchPoint = { pt -> sketchDraftPoints.add(pt) },
                onAddCaliperPoint = { pt ->
                    if (caliperPoints.size >= 2) caliperPoints.clear()
                    caliperPoints.add(pt)
                },
                onPlacePoint = { pt ->
                    val pin = CadShapeItem(
                        type = CadShapeType.CIRCLE,
                        label = "Punkt ${activeShapes.size + 1}",
                        xMm = pt.x,
                        yMm = pt.y,
                        widthMm = 2.00f,
                        heightMm = 2.00f,
                        depthMm = 1.00f,
                        extruded = false,
                        colorHex = 0xFF22D3EEL
                    )
                    updateActiveShapes(activeShapes + pin)
                    selectedShapeId = pin.id
                },
                onTapLinePoint = { pt ->
                    val start = lineDraftStart
                    if (start == null) {
                        lineDraftStart = pt
                    } else {
                        val dx = pt.x - start.x
                        val dy = pt.y - start.y
                        val len = CadShapeEngine.roundHundredth(kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1.0f))
                        val midX = CadShapeEngine.roundHundredth((start.x + pt.x) * 0.5f)
                        val midY = CadShapeEngine.roundHundredth((start.y + pt.y) * 0.5f)
                        val deg = CadShapeEngine.roundHundredth(
                            ((Math.toDegrees(kotlin.math.atan2(dy.toDouble(), dx.toDouble())).toFloat()) % 360f + 360f) % 360f
                        )
                        val lineWall = CadShapeItem(
                            type = CadShapeType.RECTANGLE,
                            label = "Linie ${CadShapeEngine.formatMm(len)}$activeUnitSymbol",
                            xMm = midX,
                            yMm = midY,
                            widthMm = len,
                            heightMm = 2.00f,
                            depthMm = 6.00f,
                            extruded = false,
                            rotationDeg = deg,
                            colorHex = 0xFF38BDF8L
                        )
                        updateActiveShapes(activeShapes + lineWall)
                        selectedShapeId = lineWall.id
                        lineDraftStart = null
                    }
                },
                onFinishSketch = {
                    if (sketchDraftPoints.size >= 3) {
                        val pts = sketchDraftPoints.toList()
                        val minX = pts.minOf { it.x }
                        val maxX = pts.maxOf { it.x }
                        val minY = pts.minOf { it.y }
                        val maxY = pts.maxOf { it.y }
                        val w = CadShapeEngine.roundTenth((maxX - minX).coerceAtLeast(1f))
                        val h = CadShapeEngine.roundTenth((maxY - minY).coerceAtLeast(1f))
                        val cx = CadShapeEngine.roundTenth((minX + maxX) * 0.5f)
                        val cy = CadShapeEngine.roundTenth((minY + maxY) * 0.5f)
                        val localPts = pts.map { CadPoint2D(it.x - cx, it.y - cy) }
                        val onTiltedPlane = activeSketchPlane.id != "plane_xy"
                        val sketchItem = CadShapeItem(
                            type = CadShapeType.CUSTOM_SKETCH,
                            label = if (onTiltedPlane) "Skizze@${activeSketchPlane.name.take(10)}" else "Skizze ${activeShapes.size + 1}",
                            xMm = CadShapeEngine.roundHundredth(cx + activeSketchPlane.originX),
                            yMm = CadShapeEngine.roundHundredth(cy + activeSketchPlane.originY),
                            zOffsetMm = activeSketchPlane.originZ,
                            widthMm = w,
                            heightMm = h,
                            depthMm = 10.0f,
                            extruded = onTiltedPlane,
                            rotationDeg = activeSketchPlane.yawDeg,
                            tiltXDeg = activeSketchPlane.pitchDeg,
                            tiltYDeg = activeSketchPlane.rollDeg,
                            sketchPlaneId = activeSketchPlane.id,
                            customPoints = localPts
                        )
                        updateActiveShapes(activeShapes + sketchItem)
                        selectedShapeId = sketchItem.id
                        if (onTiltedPlane) view3D = true
                    }
                    sketchDraftPoints.clear()
                    sketchModeActive = false
                    activeTool = CadActiveTool.SELECT
                },
                onCancelSketch = {
                    sketchDraftPoints.clear()
                    sketchModeActive = false
                    activeTool = CadActiveTool.SELECT
                },
                onToggleShowDimensions = {
                    showDimensions = !showDimensions
                    if (!showDimensions) active3DDimAxis = null
                },
                onSelect3DDimAxis = { active3DDimAxis = it },
                onAdjustSelectedAxis = { axis, value -> applyAxisValue(axis, value) },
                onRequestExactInput = { axis ->
                    val sh = selectedShape ?: return@CadViewportSection
                    val curVal = when (axis) {
                        CadDimAxis.WIDTH_X -> sh.widthMm
                        CadDimAxis.HEIGHT_Y -> sh.heightMm
                        CadDimAxis.DEPTH_Z -> sh.depthMm
                        CadDimAxis.CORNER -> sh.cornerRadiusMm
                    }
                    val maxVal = when (axis) {
                        CadDimAxis.WIDTH_X, CadDimAxis.HEIGHT_Y -> 200f
                        CadDimAxis.DEPTH_Z -> 120f
                        CadDimAxis.CORNER -> minOf(sh.widthMm, sh.heightMm) * 0.46f
                    }
                    exactInputRequest = ExactInputRequest(
                        title = "${axis.label} (0,01 $activeUnitSymbol genau)",
                        initialValue = curVal,
                        unit = activeUnitSymbol,
                        min = if (axis == CadDimAxis.CORNER) 0f else 0.01f,
                        max = maxVal.coerceAtLeast(0.5f),
                        onApply = { applyAxisValue(axis, it) }
                    )
                },
                onDiveIntoShapeSubWorld = { sh -> diveIntoShapeSubWorld(sh) },
                onZoomChange = { pxPerMm = it },
                onOrbitChange = { y, p ->
                    orbitYawDeg = y
                    orbitPitchDeg = p
                },
                onToggleView3D = { enabled ->
                    if (enabled) {
                        sketchModeActive = false
                        caliperModeActive = false
                        lineDraftStart = null
                        if (activeTool != CadActiveTool.SELECT) activeTool = CadActiveTool.SELECT
                    }
                    view3D = enabled
                },
                onCycleGridSnap = {
                    val idx = snapPresets.indexOfFirst { kotlin.math.abs(it - project.gridSnapMm) < 0.004f }
                    val nextStep = snapPresets[(idx + 1) % snapPresets.size]
                    onUpdateProject(project.copy(gridSnapMm = nextStep, snapEnabled = true))
                },
                onOpen3DLibrary = onOpen3DLibrary,
                onOpenGestureHelp = { showGestureHelp = true },
                onPieAction = { action ->
                    when (action) {
                        CadPieAction.TOOL_SELECT -> {
                            sketchModeActive = false
                            caliperModeActive = false
                            lineDraftStart = null
                            activeTool = CadActiveTool.SELECT
                        }
                        CadPieAction.TOOL_POINT -> {
                            view3D = false
                            sketchModeActive = false
                            caliperModeActive = false
                            lineDraftStart = null
                            activeTool = CadActiveTool.POINT
                        }
                        CadPieAction.TOOL_LINE -> {
                            view3D = false
                            sketchModeActive = false
                            caliperModeActive = false
                            lineDraftStart = null
                            activeTool = CadActiveTool.LINE
                        }
                        CadPieAction.ADD_RECT -> {
                            val base = CadShapeItem(type = CadShapeType.RECTANGLE, label = "Quader ${activeShapes.size + 1}", widthMm = 40f, heightMm = 28f, depthMm = 10f)
                            val placed = CadShapeEngine.smartPlaceInsertedShapes(activeShapes, listOf(base))
                            updateActiveShapes(activeShapes + placed)
                            selectedShapeId = placed.firstOrNull()?.id
                            activeTool = CadActiveTool.SELECT
                        }
                        CadPieAction.ADD_CIRCLE -> {
                            val base = CadShapeItem(type = CadShapeType.CIRCLE, label = "Zylinder ${activeShapes.size + 1}", widthMm = 28f, heightMm = 28f, depthMm = 12f)
                            val placed = CadShapeEngine.smartPlaceInsertedShapes(activeShapes, listOf(base))
                            updateActiveShapes(activeShapes + placed)
                            selectedShapeId = placed.firstOrNull()?.id
                            activeTool = CadActiveTool.SELECT
                        }
                        CadPieAction.ADD_HOLE -> {
                            val cx = selectedShape?.xMm ?: 0f
                            val cy = selectedShape?.yMm ?: 0f
                            val hole = CadShapeItem(type = CadShapeType.HOLE, label = "Bohrung Ø8", xMm = cx, yMm = cy, widthMm = 8f, heightMm = 8f, depthMm = (selectedShape?.depthMm ?: 10f) + 1f)
                            updateActiveShapes(activeShapes + hole)
                            selectedShapeId = hole.id
                            activeTool = CadActiveTool.SELECT
                        }
                        CadPieAction.TOOL_SKETCH -> {
                            view3D = false
                            caliperModeActive = false
                            lineDraftStart = null
                            sketchDraftPoints.clear()
                            sketchModeActive = true
                            activeTool = CadActiveTool.SKETCH
                        }
                        CadPieAction.TOOL_CALIPER -> {
                            view3D = false
                            sketchModeActive = false
                            lineDraftStart = null
                            caliperPoints.clear()
                            caliperModeActive = true
                            activeTool = CadActiveTool.CALIPER
                        }
                        CadPieAction.FEAT_EXTRUDE -> {
                            val target = selectedShape
                            if (target != null) {
                                val newDepth = if (!target.extruded || target.depthMm < 0.2f) 10.0f else target.depthMm
                                updateSelected { it.copy(extruded = true, depthMm = newDepth) }
                                view3D = true
                                showDimensions = true
                                active3DDimAxis = CadDimAxis.DEPTH_Z
                            }
                        }
                        CadPieAction.FEAT_BOOL_UNION -> {
                            val sel = selectedShape
                            val partner = activeShapes.firstOrNull { it.id != sel?.id && it.type != CadShapeType.HOLE }
                            if (sel != null && partner != null && sel.type != CadShapeType.HOLE) {
                                val merged = CadShapeEngine.booleanUnionShapes(sel, partner)
                                updateActiveShapes(activeShapes.filterNot { it.id == sel.id || it.id == partner.id } + merged)
                                selectedShapeId = merged.id
                            }
                        }
                        CadPieAction.FEAT_BOOL_CUT -> {
                            val sel = selectedShape
                            if (sel != null && sel.type != CadShapeType.HOLE) {
                                updateSelected { CadShapeEngine.convertShapeToPrecisionCutout(it, 0.20f) }
                            }
                        }
                        CadPieAction.FEAT_FILLET -> {
                            val sel = selectedShape
                            if (sel != null) {
                                val nextR = if (sel.cornerRadiusMm < 0.2f) 2.50f else sel.cornerRadiusMm
                                updateSelected { it.copy(cornerStyle = CadCornerStyle.FILLET, cornerRadiusMm = nextR) }
                                if (view3D) active3DDimAxis = CadDimAxis.CORNER
                            }
                        }
                        CadPieAction.FEAT_CHAMFER -> {
                            val sel = selectedShape
                            if (sel != null) {
                                val nextC = if (sel.cornerRadiusMm < 0.2f) 2.00f else sel.cornerRadiusMm
                                updateSelected { it.copy(cornerStyle = CadCornerStyle.CHAMFER, cornerRadiusMm = nextC) }
                                if (view3D) active3DDimAxis = CadDimAxis.CORNER
                            }
                        }
                        CadPieAction.FEAT_HOLLOW -> {
                            updateSelected { it.copy(hollow = !it.hollow, wallMm = it.wallMm.coerceAtLeast(2.0f)) }
                        }
                        CadPieAction.FEAT_MIRROR -> {
                            selectedShape?.let { sel ->
                                val mirrored = CadShapeEngine.mirrorShape(sel, horizontalX = true)
                                updateActiveShapes(activeShapes + mirrored)
                                selectedShapeId = mirrored.id
                            }
                        }
                        CadPieAction.FEAT_DUPLICATE -> {
                            selectedShape?.let { sh ->
                                val copy = sh.copy(
                                    id = UUID.randomUUID().toString().take(8),
                                    label = "${sh.label} Kopie",
                                    xMm = (sh.xMm + 10f).coerceIn(-160f, 160f),
                                    yMm = (sh.yMm + 10f).coerceIn(-160f, 160f)
                                )
                                updateActiveShapes(activeShapes + copy)
                                selectedShapeId = copy.id
                            }
                        }
                        CadPieAction.PLAST_PLANES -> {
                            view3D = true
                            inspectorExpanded = false
                            plasticityTab = com.example.ui.components.CadPlasticityTab.PLANES
                            previewEdgeKind = null
                            plasticityPanelOpen = true
                        }
                        CadPieAction.PLAST_SWEEP_CUT -> {
                            view3D = true
                            inspectorExpanded = false
                            plasticityTab = com.example.ui.components.CadPlasticityTab.SWEEP_CUT
                            previewEdgeKind = com.example.data.CadObjectEdgeKind.TOP_PERIMETER
                            plasticityPanelOpen = true
                        }
                        CadPieAction.PLAST_LOFT, CadPieAction.PLAST_REVOLVE, CadPieAction.PLAST_SHELL -> {
                            view3D = true
                            inspectorExpanded = false
                            plasticityTab = com.example.ui.components.CadPlasticityTab.LOFT_REVOLVE
                            previewEdgeKind = null
                            plasticityPanelOpen = true
                        }
                        CadPieAction.PLAST_DEFORM -> {
                            view3D = true
                            inspectorExpanded = false
                            plasticityTab = com.example.ui.components.CadPlasticityTab.DEFORM
                            previewEdgeKind = null
                            plasticityPanelOpen = true
                        }
                    }
                },
                onDuplicateShape = { sh ->
                    val copy = sh.copy(
                        id = UUID.randomUUID().toString().take(8),
                        label = "${sh.label} Kopie",
                        xMm = (sh.xMm + 10f).coerceIn(-160f, 160f),
                        yMm = (sh.yMm + 10f).coerceIn(-160f, 160f)
                    )
                    updateActiveShapes(activeShapes + copy)
                    selectedShapeId = copy.id
                },
                onDeleteShape = { sh ->
                    val remaining = activeShapes.filterNot { it.id == sh.id }
                    updateActiveShapes(remaining)
                    selectedShapeId = remaining.firstOrNull()?.id
                },
                clipAxis = clipAxis,
                clipPositionMm = clipPositionMm,
                highlightThinWalls = highlightThinWalls,
                onScaleSelectedToCaliper = { measuredDist ->
                    val sel = selectedShape
                    if (sel != null && measuredDist > 0.05f) {
                        exactInputRequest = ExactInputRequest(
                            title = "Zielmaß für ${sel.label} (gemessen: ${CadShapeEngine.formatMm(measuredDist)} $activeUnitSymbol)",
                            initialValue = CadShapeEngine.roundHundredth(measuredDist),
                            unit = activeUnitSymbol,
                            min = 0.50f,
                            max = 500.0f,
                            onApply = { targetMm ->
                                val factor = (targetMm / measuredDist).coerceIn(0.05f, 20f)
                                updateSelected { s ->
                                    s.copy(
                                        widthMm = CadShapeEngine.roundHundredth((s.widthMm * factor).coerceIn(0.5f, 500f)),
                                        heightMm = CadShapeEngine.roundHundredth((s.heightMm * factor).coerceIn(0.5f, 500f)),
                                        depthMm = CadShapeEngine.roundHundredth((s.depthMm * factor).coerceIn(0.5f, 300f))
                                    )
                                }
                            }
                        )
                    }
                },
                overhangShapeIds = overhangAnalysis?.warningShapeIds ?: emptySet(),
                showPrintBedMm = showPrintBedMm,
                ghostSnapshotShapes = ghostSnapshotShapes,
                onTwoFingerDoubleTap = {
                    if (undoStack.isNotEmpty()) {
                        redoStack.add(project)
                        val prev = undoStack.removeAt(undoStack.lastIndex)
                        onUpdateProject(prev)
                    }
                },
                activeSketchPlane = activeSketchPlane,
                showSketchPlaneGrid = showSketchPlaneGrid,
                highlightedEdgePath3D = highlightedEdgePair.first,
                highlightedEdgeClosed = highlightedEdgePair.second,
                show3DGizmo = show3DGizmo && explodeFactor <= 0.001f && motionMode == com.example.data.CadAssemblyMotionMode.OFF,
                edgePickModeActive = plasticityPanelOpen && plasticityTab == com.example.ui.components.CadPlasticityTab.SWEEP_CUT,
                onPick3DEdge = { pickedEdge ->
                    previewEdgeKind = pickedEdge
                    android.widget.Toast.makeText(context, "Kante gewählt: ${pickedEdge.label}", android.widget.Toast.LENGTH_SHORT).show()
                },
                collidingShapeIds = collisionReport?.collidingShapeIds ?: emptySet()
            )

            // Visual Undo/Redo History Timeline Strip (jump to any saved step in 1 tap!)
            if (undoStack.isNotEmpty() || redoStack.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Verlauf:",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8),
                        fontWeight = FontWeight.Bold
                    )
                    undoStack.forEachIndexed { idx, snap ->
                        Surface(
                            onClick = {
                                val stepsBack = undoStack.size - idx
                                val moving = mutableListOf<CadProject>()
                                moving.add(project)
                                for (k in undoStack.lastIndex downTo idx + 1) {
                                    moving.add(undoStack[k])
                                }
                                redoStack.addAll(moving.reversed())
                                while (undoStack.size > idx) undoStack.removeAt(undoStack.lastIndex)
                                onUpdateProject(snap)
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF121C30),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                            modifier = Modifier.testTag("cad_history_undo_$idx")
                        ) {
                            Text(
                                text = "#${idx + 1} (${snap.shapes.size}T)",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFamily,
                                color = Color(0xFFCBD5E1),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF0EA5E9).copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, Color(0xFF38BDF8))
                    ) {
                        Text(
                            text = "Aktuell (${activeShapes.size}T)",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF38BDF8),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    redoStack.reversed().forEachIndexed { rIdx, snap ->
                        Surface(
                            onClick = {
                                val targetIdx = redoStack.lastIndex - rIdx
                                undoStack.add(project)
                                for (k in redoStack.lastIndex downTo targetIdx + 1) {
                                    undoStack.add(redoStack[k])
                                }
                                while (redoStack.size > targetIdx) redoStack.removeAt(redoStack.lastIndex)
                                onUpdateProject(snap)
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF1F1633),
                            border = BorderStroke(1.dp, Color(0xFFA78BFA).copy(alpha = 0.35f)),
                            modifier = Modifier.testTag("cad_history_redo_$rIdx")
                        ) {
                            Text(
                                text = "+${rIdx + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFamily,
                                color = Color(0xFFC4B5FD),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            if (plasticityPanelOpen) {
                com.example.ui.components.CadPlasticityDockedPanel(
                    initialTab = plasticityTab,
                    shapes = activeShapes,
                    selectedShape = selectedShape,
                    planes = project.sketchPlanes,
                    activePlane = activeSketchPlane,
                    showPlaneGrid = showSketchPlaneGrid,
                    previewEdgeKind = previewEdgeKind,
                    angleSnapDeg = runtimeCfg.cadAngleSnapDeg,
                    show3DGizmo = show3DGizmo,
                    explodeFactor = explodeFactor,
                    motionMode = motionMode,
                    collisionReport = collisionReport,
                    onToggle3DGizmo = { show3DGizmo = it },
                    onExplodeFactorChange = {
                        explodeFactor = it
                        if (it > 0.01f) view3D = true
                    },
                    onMotionModeChange = {
                        motionMode = it
                        if (it != com.example.data.CadAssemblyMotionMode.OFF) view3D = true
                    },
                    onToggleCollisionCheck = {
                        collisionCheckEnabled = !collisionCheckEnabled
                        if (collisionCheckEnabled) view3D = true
                    },
                    onRunCsgBoolean = { hostA, toolB, op ->
                        scope.launch {
                            val resultMesh = withContext(Dispatchers.Default) {
                                com.example.data.CadCsgBooleanEngine.performBoolean(hostA, toolB, op)
                            }
                            if (resultMesh != null) {
                                val nextList = activeShapes.filterNot { it.id == hostA.id || it.id == toolB.id } + resultMesh
                                updateActiveShapes(nextList)
                                selectedShapeId = resultMesh.id
                                view3D = true
                                android.widget.Toast.makeText(
                                    context,
                                    "CSG ${op.label}: ${resultMesh.customMeshTriangles.size} 3D-Dreiecke erzeugt",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                android.widget.Toast.makeText(
                                    context,
                                    "CSG: Körper überschneiden sich nicht oder Volumen leer.",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                        "Berechne ${op.label}..."
                    },
                    onPickPhotoFor3DTrace = { targetW, depthZ, inv ->
                        pendingPhotoWidthMm = targetW
                        pendingPhotoDepthMm = depthZ
                        pendingPhotoInvert = inv
                        photoTraceLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onExportBlueprintPdf = { triggerExportBlueprintPdf() },
                    layerSliceFraction = layerSliceFraction,
                    layerPreviewInfo = layerPreviewInfo,
                    onLayerSliceChange = {
                        layerSliceFraction = it
                        if (it < 0.99f) view3D = true
                    },
                    onTabChanged = { plasticityTab = it },
                    onSelectPlane = { pid -> onUpdateProject(project.copy(activePlaneId = pid)) },
                    onUpdatePlane = { updatedPlane ->
                        onUpdateProject(
                            project.copy(
                                sketchPlanes = project.sketchPlanes.map { if (it.id == updatedPlane.id) updatedPlane else it }
                            )
                        )
                    },
                    onAddPlane = { newPlane ->
                        onUpdateProject(
                            project.copy(
                                sketchPlanes = project.sketchPlanes + newPlane,
                                activePlaneId = newPlane.id
                            )
                        )
                        showSketchPlaneGrid = true
                    },
                    onTogglePlaneGrid = { showSketchPlaneGrid = it },
                    onPreviewEdgeKindChange = { previewEdgeKind = it },
                    onAddShapes = { newItems, _ ->
                        if (newItems.isNotEmpty()) {
                            updateActiveShapes(activeShapes + newItems)
                            selectedShapeId = newItems.first().id
                            view3D = true
                        }
                    },
                    onReplaceSelectedShape = { updatedShape, _ ->
                        updateActiveShapes(activeShapes.map { if (it.id == updatedShape.id) updatedShape else it })
                        selectedShapeId = updatedShape.id
                        view3D = true
                    },
                    onClose = {
                        plasticityPanelOpen = false
                        previewEdgeKind = null
                    },
                    modifier = Modifier.weight(0.50f)
                )
            } else {
            // =================================================================
            // COLLAPSIBLE PRO-CAD BOTTOM DOCK (Massive Viewport by default!)
            // =================================================================
            Surface(
                color = Color(0xFF0C1322),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (inspectorExpanded) Modifier.weight(0.50f) else Modifier)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Ultra-clean 1-Line Contextual Summary & Collapse/Expand Handle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        val statusSummary = when {
                            activeTool == CadActiveTool.POINT -> "Punkt-Tool · Tippen = Punkt · 2-Finger Tipp = Pi-Menü"
                            activeTool == CadActiveTool.LINE -> if (lineDraftStart == null) "Linie · 1. Punkt tippen · 2-Finger Tipp = Pi-Menü" else "Linie · 2. Endpunkt tippen"
                            sketchModeActive -> "Skizze · 3+ Punkte tippen → Fertig"
                            caliperModeActive -> "Messschieber · 2 Punkte tippen"
                            selectedShape != null -> "${selectedShape.label} · ${CadShapeEngine.formatMm(selectedShape.widthMm)}×${CadShapeEngine.formatMm(selectedShape.heightMm)}×${CadShapeEngine.formatMm(CadShapeEngine.effectiveExtrudeDepth(selectedShape))} $activeUnitSymbol"
                            else -> "2-Finger Tipp = Pi-Menü · 1 Finger = Sicht drehen"
                        }
                        Text(
                            text = statusSummary,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = Color(0xFF94A3B8),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        // Quick 2D->3D Extrude pill always 1 tap away
                        Surface(
                            onClick = {
                                sketchModeActive = false
                                caliperModeActive = false
                                val target = selectedShape
                                if (target != null) {
                                    val newDepth = if (!target.extruded || target.depthMm < 0.2f) 10.0f else target.depthMm
                                    updateSelected { it.copy(extruded = true, depthMm = newDepth) }
                                }
                                view3D = true
                                active3DDimAxis = CadDimAxis.DEPTH_Z
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFF59E0B).copy(alpha = 0.20f),
                            border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.7f)),
                            modifier = Modifier.testTag("cad_extrude_2d_to_3d_btn")
                        ) {
                            Text(
                                text = "Extrude",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFBBF24),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                        Surface(
                            onClick = { inspectorExpanded = !inspectorExpanded },
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF152238),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                            modifier = Modifier.testTag("cad_toggle_inspector_btn")
                        ) {
                            Icon(
                                imageVector = if (inspectorExpanded) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
                                contentDescription = if (inspectorExpanded) "Inspector einklappen" else "Inspector aufklappen",
                                tint = Color(0xFFCBD5E1),
                                modifier = Modifier.padding(4.dp).size(16.dp)
                            )
                        }
                    }

                    // Fixed 4-Tab Bar (tapping any tab expands it; tapping active tab collapses it!)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CadInspectorTab.entries.forEach { tab ->
                            val isSelected = inspectorExpanded && activeInspectorTab == tab
                            val tabIcon = when (tab) {
                                CadInspectorTab.ADD -> Icons.Filled.Add
                                CadInspectorTab.DIMENSIONS -> Icons.Filled.Tune
                                CadInspectorTab.STYLE -> Icons.Filled.Palette
                                CadInspectorTab.TOOLS -> Icons.Filled.Build
                            }
                            Surface(
                                onClick = {
                                    if (inspectorExpanded && activeInspectorTab == tab) {
                                        inspectorExpanded = false
                                    } else {
                                        activeInspectorTab = tab
                                        inspectorExpanded = true
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) Color(0xFF38BDF8).copy(alpha = 0.20f) else Color(0xFF121C30),
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isSelected) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.08f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .testTag("cad_tab_${tab.name.lowercase()}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = tabIcon,
                                        contentDescription = null,
                                        tint = if (isSelected) Color(0xFF38BDF8) else Color(0xFF94A3B8),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color.White else Color(0xFF94A3B8),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Active Tab Scrollable Content (Only rendered when expanded -> massive clean canvas!)
                    if (inspectorExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Compact Layer Switcher Strip on Maße / Design / Werkzeuge
                        if (activeInspectorTab != CadInspectorTab.ADD && activeShapes.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                activeShapes.forEach { sh ->
                                    val tag = if (sh.extruded) "3D" else "2D"
                                    FilterChip(
                                        selected = sh.id == selectedShape?.id,
                                        onClick = { selectedShapeId = sh.id },
                                        label = { Text("${sh.label} [$tag]", maxLines = 1) }
                                    )
                                }
                            }
                        }

                        when (activeInspectorTab) {
                            // -------------------------------------------------
                            // TAB 1: + FORMEN (Add Shapes, Sketch, Templates, Import, Saved)
                            // -------------------------------------------------
                            CadInspectorTab.ADD -> {
                                Text(
                                    text = "Neu zeichnen oder Vorlage wählen",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFE2E8F0)
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        onClick = {
                                            view3D = false
                                            caliperModeActive = false
                                            sketchDraftPoints.clear()
                                            sketchModeActive = true
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        color = Color(0xFFEC4899).copy(alpha = 0.20f),
                                        border = BorderStroke(1.2.dp, Color(0xFFEC4899)),
                                        modifier = Modifier.weight(1f).testTag("cad_start_2d_sketch")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 11.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                                        ) {
                                            Icon(Icons.Filled.Draw, null, tint = Color(0xFFF472B6), modifier = Modifier.size(18.dp))
                                            Column {
                                                Text("2D-Skizze", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color.White)
                                                Text("Freihand-Umriss", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFBCFE8))
                                            }
                                        }
                                    }

                                    Surface(
                                        onClick = { showTemplateDialog = true },
                                        shape = RoundedCornerShape(14.dp),
                                        color = Color(0xFFF59E0B).copy(alpha = 0.18f),
                                        border = BorderStroke(1.2.dp, Color(0xFFF59E0B)),
                                        modifier = Modifier.weight(1f).testTag("cad_open_templates_btn")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 11.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                                        ) {
                                            Icon(Icons.Filled.ViewInAr, null, tint = Color(0xFFFBBF24), modifier = Modifier.size(18.dp))
                                            Column {
                                                Text("Vorlagen", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color.White)
                                                Text("Zahnrad & Teile", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFDE68A))
                                            }
                                        }
                                    }
                                }

                                Text(
                                    text = "Grundformen (1-Tap einfügen)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFE2E8F0)
                                )
                                val basicShapes = CadShapeType.entries.filter { it != CadShapeType.CUSTOM_SKETCH }
                                basicShapes.chunked(3).forEach { rowShapes ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        rowShapes.forEach { shapeType ->
                                            val tint = Color(shapeType.defaultColorHex)
                                            Surface(
                                                onClick = {
                                                    sketchModeActive = false
                                                    val newItem = CadShapeItem(
                                                        type = shapeType,
                                                        label = "${shapeType.shortLabel} ${activeShapes.size + 1}",
                                                        xMm = if (activeShapes.isEmpty()) 0f else 8f,
                                                        yMm = if (activeShapes.isEmpty()) 0f else 8f,
                                                        widthMm = if (shapeType == CadShapeType.HOLE) 6.4f else 36.0f,
                                                        heightMm = if (shapeType == CadShapeType.HOLE) 6.4f else 28.0f,
                                                        depthMm = 10.0f,
                                                        extruded = view3D,
                                                        wallMm = if (shapeType == CadShapeType.L_BRACKET) 6.0f else 3.0f
                                                    )
                                                    updateActiveShapes(activeShapes + newItem)
                                                    selectedShapeId = newItem.id
                                                    activeInspectorTab = CadInspectorTab.DIMENSIONS
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                color = tint.copy(alpha = 0.14f),
                                                border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(44.dp)
                                                    .testTag("cad_add_${shapeType.name.lowercase()}")
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.Center
                                                ) {
                                                    Icon(Icons.Filled.Add, null, tint = tint, modifier = Modifier.size(15.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(
                                                        text = shapeType.shortLabel,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                        repeat(3 - rowShapes.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }

                                // Import & 3D Library Quick Actions
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { stlImportLauncher.launch(arrayOf("*/*")) },
                                        modifier = Modifier.weight(1f).height(42.dp).testTag("cad_import_stl")
                                    ) {
                                        Icon(Icons.Filled.FileOpen, null, modifier = Modifier.size(16.dp), tint = Color(0xFFFBBF24))
                                        Spacer(Modifier.width(5.dp))
                                        Text("STL laden", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFBBF24))
                                    }
                                    OutlinedButton(
                                        onClick = onOpen3DLibrary,
                                        border = BorderStroke(1.dp, Color(0xFF2DD4BF).copy(alpha = 0.65f)),
                                        modifier = Modifier.weight(1f).height(42.dp)
                                    ) {
                                        Icon(Icons.Filled.ViewInAr, null, modifier = Modifier.size(16.dp), tint = Color(0xFF2DD4BF))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Aus 3D-Bib", style = MaterialTheme.typography.labelSmall, color = Color(0xFF2DD4BF))
                                    }
                                }

                                if (savedProjects.isNotEmpty()) {
                                    Text("Gespeicherte CAD-Projekte", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        savedProjects.forEach { sp ->
                                            FilterChip(
                                                selected = sp.id == project.id,
                                                onClick = {
                                                    worldStack.clear()
                                                    onSelectSavedProject(sp)
                                                },
                                                label = { Text(sp.name) }
                                            )
                                        }
                                    }
                                }
                            }

                            // -------------------------------------------------
                            // TAB 2: MASSE (0,01mm Size, Extrude, Stack Z, Rotation)
                            // -------------------------------------------------
                            CadInspectorTab.DIMENSIONS -> {
                                if (selectedShape == null) {
                                    CadEmptySelectionCard(
                                        message = "Noch kein Bauteil ausgewählt.",
                                        ctaLabel = "+ Erste Form hinzufügen",
                                        onCta = { activeInspectorTab = CadInspectorTab.ADD }
                                    )
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = Color(0xFF121B2E),
                                        border = BorderStroke(1.dp, Color(selectedShape.colorHex).copy(alpha = 0.42f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            // Part Header with Rename, Duplicate, Delete
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = "${selectedShape.label} (${selectedShape.type.shortLabel})",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    modifier = Modifier.weight(1f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                IconButton(
                                                    onClick = { renameShapeDialog = true },
                                                    modifier = Modifier.size(36.dp).testTag("cad_rename_shape")
                                                ) {
                                                    Icon(Icons.Filled.Edit, "Teil umbenennen", tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp))
                                                }
                                                IconButton(
                                                    onClick = {
                                                        val copy = selectedShape.copy(
                                                            id = UUID.randomUUID().toString().take(8),
                                                            label = "${selectedShape.label} Kopie",
                                                            xMm = (selectedShape.xMm + 10f).coerceIn(-160f, 160f),
                                                            yMm = (selectedShape.yMm + 10f).coerceIn(-160f, 160f)
                                                        )
                                                        updateActiveShapes(activeShapes + copy)
                                                        selectedShapeId = copy.id
                                                    },
                                                    modifier = Modifier.size(36.dp).testTag("cad_duplicate_shape")
                                                ) {
                                                    Icon(Icons.Filled.ContentCopy, "Duplizieren", tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                                                }
                                                IconButton(
                                                    onClick = {
                                                        val remaining = activeShapes.filterNot { it.id == selectedShape.id }
                                                        updateActiveShapes(remaining)
                                                        selectedShapeId = remaining.firstOrNull()?.id
                                                    },
                                                    modifier = Modifier.size(36.dp).testTag("cad_delete_shape")
                                                ) {
                                                    Icon(Icons.Filled.DeleteOutline, "Entfernen", tint = Color(0xFFF87171), modifier = Modifier.size(18.dp))
                                                }
                                            }

                                            // 2D -> 3D Extrude Toggle
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column {
                                                    Text(
                                                        text = if (selectedShape.extruded) "3D-Körper (mit Höhe Z)" else "2D-Profil (flach)",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (selectedShape.extruded) Color(0xFFFBBF24) else Color(0xFF94A3B8)
                                                    )
                                                    Text(
                                                        text = "Tippe einen Wert an für exakte 0,01mm Eingabe",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = Color(0xFF64748B)
                                                    )
                                                }
                                                Switch(
                                                    checked = selectedShape.extruded,
                                                    onCheckedChange = { ext ->
                                                        updateSelected {
                                                            it.copy(extruded = ext, depthMm = if (ext && it.depthMm < 0.2f) 10.0f else it.depthMm)
                                                        }
                                                    },
                                                    modifier = Modifier.testTag("cad_extrude_switch")
                                                )
                                            }

                                            // Width X
                                            CadPrecisionSliderRow(
                                                label = if (selectedShape.type == CadShapeType.HOLE || selectedShape.type == CadShapeType.HEXAGON) "Durchmesser Ø" else "Breite X",
                                                value = selectedShape.widthMm,
                                                range = 0.01f..200f,
                                                unit = activeUnitSymbol,
                                                accent = Color(0xFF38BDF8),
                                                onChange = { v -> applyAxisValue(CadDimAxis.WIDTH_X, v) },
                                                onTapValue = {
                                                    exactInputRequest = ExactInputRequest("Breite X / Ø (0,01 genau)", selectedShape.widthMm, activeUnitSymbol, 0.01f, 200f) {
                                                        applyAxisValue(CadDimAxis.WIDTH_X, it)
                                                    }
                                                }
                                            )

                                            // Depth / Length Y
                                            if (selectedShape.type != CadShapeType.HOLE && selectedShape.type != CadShapeType.HEXAGON) {
                                                CadPrecisionSliderRow(
                                                    label = "Tiefe / Länge Y",
                                                    value = selectedShape.heightMm,
                                                    range = 0.01f..200f,
                                                    unit = activeUnitSymbol,
                                                    accent = Color(0xFF34D399),
                                                    onChange = { v -> applyAxisValue(CadDimAxis.HEIGHT_Y, v) },
                                                    onTapValue = {
                                                        exactInputRequest = ExactInputRequest("Tiefe Y (0,01 genau)", selectedShape.heightMm, activeUnitSymbol, 0.01f, 200f) {
                                                            applyAxisValue(CadDimAxis.HEIGHT_Y, it)
                                                        }
                                                    }
                                                )
                                            }

                                            // Extrude Height Z + Base Z
                                            if (selectedShape.extruded) {
                                                CadPrecisionSliderRow(
                                                    label = "Höhe Z",
                                                    value = selectedShape.depthMm,
                                                    range = 0.01f..120f,
                                                    unit = activeUnitSymbol,
                                                    accent = Color(0xFFFBBF24),
                                                    onChange = { v -> applyAxisValue(CadDimAxis.DEPTH_Z, v) },
                                                    onTapValue = {
                                                        exactInputRequest = ExactInputRequest("Höhe Z (0,01 genau)", selectedShape.depthMm, activeUnitSymbol, 0.01f, 120f) {
                                                            applyAxisValue(CadDimAxis.DEPTH_Z, it)
                                                        }
                                                    }
                                                )
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        CadPrecisionSliderRow(
                                                            label = "Boden-Abstand Z",
                                                            value = selectedShape.zOffsetMm,
                                                            range = 0f..100f,
                                                            unit = activeUnitSymbol,
                                                            accent = Color(0xFFFDE047),
                                                            onChange = { v -> updateSelected { it.copy(zOffsetMm = CadShapeEngine.roundHundredth(v)) } },
                                                            onTapValue = {
                                                                exactInputRequest = ExactInputRequest("Z-Basis (0,01 genau)", selectedShape.zOffsetMm, activeUnitSymbol, 0f, 100f) {
                                                                    updateSelected { sh -> sh.copy(zOffsetMm = CadShapeEngine.roundHundredth(it)) }
                                                                }
                                                            }
                                                        )
                                                    }
                                                    if (selectedShape.zOffsetMm > 0.005f) {
                                                        OutlinedButton(
                                                            onClick = { updateSelected { it.copy(zOffsetMm = 0f) } },
                                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                            modifier = Modifier.height(34.dp)
                                                        ) {
                                                            Text("Boden 0", style = MaterialTheme.typography.labelSmall, color = Color(0xFF34D399))
                                                        }
                                                    }
                                                }
                                            }

                                            // Rotation
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    CadPrecisionSliderRow(
                                                        label = "Drehung",
                                                        value = selectedShape.rotationDeg,
                                                        range = 0f..360f,
                                                        unit = "°",
                                                        accent = Color(0xFF94A3B8),
                                                        onChange = { v -> updateSelected { it.copy(rotationDeg = CadShapeEngine.roundTenth(v)) } },
                                                        onTapValue = {
                                                            exactInputRequest = ExactInputRequest("Drehung", selectedShape.rotationDeg, "°", 0f, 360f) {
                                                                updateSelected { sh -> sh.copy(rotationDeg = CadShapeEngine.roundTenth(it)) }
                                                            }
                                                        }
                                                    )
                                                }
                                                OutlinedButton(
                                                    onClick = { updateSelected { it.copy(rotationDeg = (it.rotationDeg + 15f) % 360f) } },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                    modifier = Modifier.height(34.dp)
                                                ) {
                                                    Icon(Icons.Filled.RotateRight, null, modifier = Modifier.size(15.dp))
                                                    Text("+15°", style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // -------------------------------------------------
                            // TAB 3: DESIGN (Color, Corners, 3D Top Edge, Image Wrap, Sub-World)
                            // -------------------------------------------------
                            CadInspectorTab.STYLE -> {
                                if (selectedShape == null) {
                                    CadEmptySelectionCard(
                                        message = "Wähle ein Bauteil für Farbe, Kanten & Bild-Textur.",
                                        ctaLabel = "+ Form hinzufügen",
                                        onCta = { activeInspectorTab = CadInspectorTab.ADD }
                                    )
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = Color(0xFF121B2E),
                                        border = BorderStroke(1.dp, Color(selectedShape.colorHex).copy(alpha = 0.42f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            // Smart Color Palette
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(
                                                    text = "Farbe (synchron mit Farb-Studio)",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFFCBD5E1)
                                                )
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    sharedPalette.forEach { hex ->
                                                        val isPicked = selectedShape.colorHex == hex
                                                        Surface(
                                                            onClick = {
                                                                updateSelected { it.copy(colorHex = hex) }
                                                                SmartMediaBridge.pushColorToFront(hex)
                                                            },
                                                            shape = CircleShape,
                                                            color = Color(hex),
                                                            border = BorderStroke(
                                                                width = if (isPicked) 2.5.dp else 1.dp,
                                                                color = if (isPicked) Color.White else Color.White.copy(alpha = 0.25f)
                                                            ),
                                                            modifier = Modifier.size(30.dp)
                                                        ) {}
                                                    }
                                                }
                                            }

                                            // 2D Corners (Fillet / Chamfer)
                                            if (selectedShape.type != CadShapeType.CIRCLE && selectedShape.type != CadShapeType.HOLE) {
                                                Text(
                                                    text = "2D-Ecken abrunden oder abschrägen",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFFC4B5FD)
                                                )
                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    CadCornerStyle.entries.forEach { st ->
                                                        FilterChip(
                                                            selected = selectedShape.cornerStyle == st,
                                                            onClick = {
                                                                updateSelected { sh ->
                                                                    val defaultSize = if (st != CadCornerStyle.SHARP && sh.cornerRadiusMm < 0.2f) 3.0f else sh.cornerRadiusMm
                                                                    sh.copy(cornerStyle = st, cornerRadiusMm = defaultSize)
                                                                }
                                                            },
                                                            label = { Text(st.label, style = MaterialTheme.typography.labelSmall) },
                                                            modifier = Modifier.weight(1f).testTag("cad_corner_${st.name.lowercase()}")
                                                        )
                                                    }
                                                }
                                                if (selectedShape.cornerStyle != CadCornerStyle.SHARP) {
                                                    val maxC = (minOf(selectedShape.widthMm, selectedShape.heightMm) * 0.46f).coerceAtLeast(0.5f)
                                                    CadPrecisionSliderRow(
                                                        label = if (selectedShape.cornerStyle == CadCornerStyle.FILLET) "Eckenradius R" else "Ecken-Fase C",
                                                        value = selectedShape.cornerRadiusMm.coerceIn(0f, maxC),
                                                        range = 0.1f..maxC,
                                                        unit = activeUnitSymbol,
                                                        accent = Color(0xFFA78BFA),
                                                        onChange = { v -> applyAxisValue(CadDimAxis.CORNER, v) },
                                                        onTapValue = {
                                                            exactInputRequest = ExactInputRequest("2D Ecken-Maß", selectedShape.cornerRadiusMm, activeUnitSymbol, 0.1f, maxC) {
                                                                applyAxisValue(CadDimAxis.CORNER, it)
                                                            }
                                                        }
                                                    )
                                                }
                                            }

                                            // 3D Top Edge Rounding / Chamfer
                                            if (selectedShape.extruded && selectedShape.type != CadShapeType.HOLE) {
                                                Text(
                                                    text = "3D-Oberkante (STL-echt)",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFFFB923C)
                                                )
                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    CadCornerStyle.entries.forEach { st ->
                                                        FilterChip(
                                                            selected = selectedShape.topEdgeStyle == st,
                                                            onClick = {
                                                                updateSelected { sh ->
                                                                    val def = if (st != CadCornerStyle.SHARP && sh.topEdgeSizeMm < 0.2f) 1.5f else sh.topEdgeSizeMm
                                                                    sh.copy(topEdgeStyle = st, topEdgeSizeMm = def)
                                                                }
                                                            },
                                                            label = { Text(st.label, style = MaterialTheme.typography.labelSmall) },
                                                            modifier = Modifier.weight(1f).testTag("cad_top_edge_${st.name.lowercase()}")
                                                        )
                                                    }
                                                }
                                                if (selectedShape.topEdgeStyle != CadCornerStyle.SHARP) {
                                                    val maxTop = minOf(
                                                        selectedShape.depthMm * 0.48f,
                                                        minOf(selectedShape.widthMm, selectedShape.heightMm) * 0.35f
                                                    ).coerceAtLeast(0.5f)
                                                    CadPrecisionSliderRow(
                                                        label = if (selectedShape.topEdgeStyle == CadCornerStyle.FILLET) "3D-Kantenradius" else "3D-Kantenfase",
                                                        value = selectedShape.topEdgeSizeMm.coerceIn(0f, maxTop),
                                                        range = 0.1f..maxTop,
                                                        unit = activeUnitSymbol,
                                                        accent = Color(0xFFFB923C),
                                                        onChange = { v -> updateSelected { it.copy(topEdgeSizeMm = CadShapeEngine.roundTenth(v)) } },
                                                        onTapValue = {
                                                            exactInputRequest = ExactInputRequest("3D-Oberkante", selectedShape.topEdgeSizeMm, activeUnitSymbol, 0.1f, maxTop) {
                                                                updateSelected { sh -> sh.copy(topEdgeSizeMm = CadShapeEngine.roundTenth(it)) }
                                                            }
                                                        }
                                                    )
                                                }
                                            }

                                            // Image Texture / Auto-Snap / Cylinder Wrap
                                            if (selectedShape.type != CadShapeType.HOLE) {
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = Color(0xFF0E182B),
                                                    border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.28f)),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                        ) {
                                                            Button(
                                                                onClick = {
                                                                    imagePickerLauncher.launch(
                                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                                    )
                                                                },
                                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
                                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                                modifier = Modifier.weight(1f).height(38.dp).testTag("cad_pick_image_wrap_btn")
                                                            ) {
                                                                Icon(Icons.Filled.AddPhotoAlternate, null, modifier = Modifier.size(16.dp))
                                                                Spacer(Modifier.width(5.dp))
                                                                Text(
                                                                    text = if (selectedShape.textureUri != null) "Bild wechseln" else "Foto auf Oberfläche legen",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    fontWeight = FontWeight.Bold
                                                                )
                                                            }
                                                            if (selectedShape.textureUri != null) {
                                                                OutlinedButton(
                                                                    onClick = {
                                                                        updateSelected {
                                                                            it.copy(textureUri = null, textureWrapMode = CadTextureWrapMode.NONE)
                                                                        }
                                                                    },
                                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                                    modifier = Modifier.height(38.dp)
                                                                ) {
                                                                    Text("Entf.", style = MaterialTheme.typography.labelSmall, color = Color(0xFFF87171))
                                                                }
                                                            }
                                                        }

                                                        if (selectedShape.textureUri != null) {
                                                            Row(
                                                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                            ) {
                                                                listOf(
                                                                    CadTextureWrapMode.TOP_FACE_SNAP to "Oberfläche",
                                                                    CadTextureWrapMode.SIDE_FACE_SNAP to "Seitenwand",
                                                                    CadTextureWrapMode.CYLINDER_WRAP to "Um Mantel rollen"
                                                                ).forEach { (mode, lbl) ->
                                                                    FilterChip(
                                                                        selected = selectedShape.textureWrapMode == mode,
                                                                        onClick = {
                                                                            updateSelected { it.copy(textureWrapMode = mode) }
                                                                            view3D = true
                                                                        },
                                                                        label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
                                                                        modifier = Modifier.testTag("cad_wrap_${mode.name.lowercase()}")
                                                                    )
                                                                }
                                                            }
                                                            CadPrecisionSliderRow(
                                                                label = "Bild-Drehung",
                                                                value = selectedShape.textureRotationDeg,
                                                                range = 0f..360f,
                                                                unit = "°",
                                                                accent = Color(0xFF38BDF8),
                                                                onChange = { v -> updateSelected { it.copy(textureRotationDeg = CadShapeEngine.roundTenth(v)) } },
                                                                onTapValue = {
                                                                    exactInputRequest = ExactInputRequest("Bild-Drehung", selectedShape.textureRotationDeg, "°", 0f, 360f) {
                                                                        updateSelected { sh -> sh.copy(textureRotationDeg = CadShapeEngine.roundTenth(it)) }
                                                                    }
                                                                }
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                                            // Infinity 3D Nano Sub-World Button
                                            if (selectedShape.type != CadShapeType.HOLE) {
                                                OutlinedButton(
                                                    onClick = { diveIntoShapeSubWorld(selectedShape) },
                                                    border = BorderStroke(1.dp, Color(0xFFA78BFA)),
                                                    modifier = Modifier.fillMaxWidth().height(40.dp)
                                                ) {
                                                    Icon(Icons.Filled.ZoomIn, null, tint = Color(0xFFC4B5FD), modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(
                                                        text = "Mikro-Detail-Welt öffnen (×1000 → ${activeScaleUnit.nextFiner().symbol})",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFFE9D5FF)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // -------------------------------------------------
                            // TAB 4: WERKZEUGE (Caliper, Measure, Boolean, Patterns, Align, 3D-Print)
                            // -------------------------------------------------
                            CadInspectorTab.TOOLS -> {
                                // 2D Caliper Quick Toggle
                                Surface(
                                    onClick = {
                                        sketchModeActive = false
                                        view3D = false
                                        caliperModeActive = !caliperModeActive
                                        if (!caliperModeActive) caliperPoints.clear()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (caliperModeActive && !view3D) Color(0xFF0EA5E9).copy(alpha = 0.22f) else Color(0xFF121B2E),
                                    border = BorderStroke(
                                        1.dp,
                                        if (caliperModeActive && !view3D) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.12f)
                                    ),
                                    modifier = Modifier.fillMaxWidth().testTag("cad_caliper_btn")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Filled.Straighten, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (caliperModeActive && !view3D) "2D-Messschieber aktiv" else "2D-Messschieber starten",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                            Text(
                                                text = "Tippe 2 Punkte im Plan für Abstand, Winkel & Zielmaß-Skalierung",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFF94A3B8)
                                            )
                                        }
                                    }
                                }

                                // Live 3D Clipping Plane (X/Y/Z) & Wall-Thickness Check (< 0.80 mm)
                                val thinWallCount = remember(activeShapes) {
                                    activeShapes.count { com.example.data.CrossStudioBridgeEngine.hasThinWallIssue(it) }
                                }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFF121B2E),
                                    border = BorderStroke(
                                        1.dp,
                                        if (clipAxis != CadClipAxis.OFF || (highlightThinWalls && thinWallCount > 0)) Color(0xFFF43F5E).copy(alpha = 0.55f)
                                        else Color.White.copy(alpha = 0.10f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "Live 3D-Schnitt & Wandstärken-Check",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFF43F5E)
                                            )
                                            Surface(
                                                onClick = {
                                                    highlightThinWalls = !highlightThinWalls
                                                    if (highlightThinWalls) view3D = true
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (highlightThinWalls) Color(0xFFF59E0B).copy(alpha = 0.25f) else Color(0xFF0A1120),
                                                border = BorderStroke(1.dp, if (highlightThinWalls) Color(0xFFF59E0B) else Color.White.copy(alpha = 0.12f)),
                                                modifier = Modifier.testTag("cad_wall_check_toggle")
                                            ) {
                                                Text(
                                                    text = if (thinWallCount > 0) "Wand <0,8mm ($thinWallCount!)" else "Wand OK ✓",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (thinWallCount > 0) Color(0xFFFBBF24) else Color(0xFF34D399),
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            CadClipAxis.entries.forEach { ax ->
                                                FilterChip(
                                                    selected = clipAxis == ax,
                                                    onClick = {
                                                        clipAxis = ax
                                                        if (ax != CadClipAxis.OFF) {
                                                            view3D = true
                                                            clipPositionMm = if (ax == CadClipAxis.Z) 8f else 0f
                                                        }
                                                    },
                                                    label = { Text(ax.label, style = MaterialTheme.typography.labelSmall) },
                                                    modifier = Modifier.testTag("cad_clip_axis_${ax.name.lowercase()}")
                                                )
                                            }
                                        }
                                        if (clipAxis != CadClipAxis.OFF) {
                                            val clipRange = if (clipAxis == CadClipAxis.Z) 0.5f..45f else -50f..50f
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = "${clipAxis.label}: ${CadShapeEngine.formatMm(clipPositionMm)} $activeUnitSymbol",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontFamily = JetBrainsMonoFamily,
                                                    color = Color(0xFFFDA4AF)
                                                )
                                                Slider(
                                                    value = clipPositionMm.coerceIn(clipRange.start, clipRange.endInclusive),
                                                    onValueChange = { clipPositionMm = CadShapeEngine.roundHundredth(it) },
                                                    valueRange = clipRange,
                                                    modifier = Modifier.weight(1f).testTag("cad_clip_slider")
                                                )
                                            }
                                        }
                                    }
                                }

                                if (selectedShape != null) {
                                    // 0.01 mm 3D Distance Meter & Smart Boolean Operations
                                    val otherShapes = activeShapes.filter { it.id != selectedShape.id }
                                    val compareShape = otherShapes.firstOrNull { it.id == measureTargetId } ?: otherShapes.firstOrNull()
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = Color(0xFF121B2E),
                                        border = BorderStroke(1.dp, Color(0xFF2DD4BF).copy(alpha = 0.30f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                            Text(
                                                text = "0,01mm Abstand & Verbinden (Boolean)",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF2DD4BF)
                                            )
                                            if (compareShape != null) {
                                                val dist = remember(selectedShape, compareShape) {
                                                    CadShapeEngine.measureBetweenShapes(selectedShape, compareShape)
                                                }
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    otherShapes.forEach { other ->
                                                        FilterChip(
                                                            selected = other.id == compareShape.id,
                                                            onClick = { measureTargetId = other.id },
                                                            label = { Text("↔ ${other.label}", style = MaterialTheme.typography.labelSmall) }
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = "ΔX ${CadShapeEngine.formatMm(dist.deltaXMm)} · ΔY ${CadShapeEngine.formatMm(dist.deltaYMm)} · ΔZ ${CadShapeEngine.formatMm(dist.deltaZMm)} $activeUnitSymbol",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontFamily = JetBrainsMonoFamily,
                                                    color = Color(0xFFE2E8F0)
                                                )
                                                Text(
                                                    text = "3D-Mitte: ${CadShapeEngine.formatMm(dist.centerDistanceMm)} $activeUnitSymbol · Spalt: ${CadShapeEngine.formatMm(dist.edgeGapMm)} $activeUnitSymbol",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontFamily = JetBrainsMonoFamily,
                                                    color = Color(0xFF34D399)
                                                )
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                if (compareShape != null && selectedShape.type != CadShapeType.HOLE && compareShape.type != CadShapeType.HOLE) {
                                                    OutlinedButton(
                                                        onClick = {
                                                            val merged = CadShapeEngine.booleanUnionShapes(selectedShape, compareShape)
                                                            val nextList = activeShapes.filterNot { it.id == selectedShape.id || it.id == compareShape.id } + merged
                                                            updateActiveShapes(nextList)
                                                            selectedShapeId = merged.id
                                                        },
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                        modifier = Modifier.weight(1f).height(36.dp).testTag("cad_boolean_union_btn")
                                                    ) {
                                                        Text("Verschmelzen", style = MaterialTheme.typography.labelSmall, color = Color(0xFF38BDF8))
                                                    }
                                                }
                                                if (selectedShape.type != CadShapeType.HOLE) {
                                                    OutlinedButton(
                                                        onClick = {
                                                            updateSelected { CadShapeEngine.convertShapeToPrecisionCutout(it, 0.20f) }
                                                        },
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                        modifier = Modifier.weight(1f).height(36.dp).testTag("cad_boolean_cutout_btn")
                                                    ) {
                                                        Text("Aussparung +0,20", style = MaterialTheme.typography.labelSmall, color = Color(0xFFF87171))
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Patterns & Alignment Card
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = Color(0xFF121B2E),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                            Text(
                                                text = "Spiegeln, Muster & Ausrichten",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFE2E8F0)
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                OutlinedButton(
                                                    onClick = {
                                                        val mirrored = CadShapeEngine.mirrorShape(selectedShape, horizontalX = true)
                                                        updateActiveShapes(activeShapes + mirrored)
                                                        selectedShapeId = mirrored.id
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                    modifier = Modifier.height(34.dp).testTag("cad_mirror_x")
                                                ) { Text("Spiegeln X", style = MaterialTheme.typography.labelSmall, color = Color(0xFF38BDF8)) }
                                                OutlinedButton(
                                                    onClick = {
                                                        val mirrored = CadShapeEngine.mirrorShape(selectedShape, horizontalX = false)
                                                        updateActiveShapes(activeShapes + mirrored)
                                                        selectedShapeId = mirrored.id
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                    modifier = Modifier.height(34.dp).testTag("cad_mirror_y")
                                                ) { Text("Spiegeln Y", style = MaterialTheme.typography.labelSmall, color = Color(0xFF34D399)) }
                                                OutlinedButton(
                                                    onClick = {
                                                        val rad = maxOf(22f, maxOf(selectedShape.widthMm, selectedShape.heightMm) * 0.9f)
                                                        val copies = CadShapeEngine.createCircularArray(selectedShape, count = 6, radiusMm = rad)
                                                        updateActiveShapes(activeShapes + copies)
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                    modifier = Modifier.height(34.dp).testTag("cad_array_circular")
                                                ) { Text("Kreis 6×", style = MaterialTheme.typography.labelSmall, color = Color(0xFFC084FC)) }
                                                OutlinedButton(
                                                    onClick = {
                                                        val copies = CadShapeEngine.createGridArray(selectedShape, cols = 2, rows = 2, spacingMm = 6f)
                                                        updateActiveShapes(activeShapes + copies)
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                    modifier = Modifier.height(34.dp).testTag("cad_array_grid")
                                                ) { Text("Raster 2×2", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFBBF24)) }
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                CadShapeEngine.CadAlignMode.entries.forEach { alignMode ->
                                                    OutlinedButton(
                                                        onClick = {
                                                            updateSelected { sh ->
                                                                CadShapeEngine.alignShape(sh, activeShapes, alignMode)
                                                            }
                                                        },
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                        modifier = Modifier.height(32.dp).testTag("cad_align_${alignMode.name.lowercase()}")
                                                    ) {
                                                        Text(alignMode.label, style = MaterialTheme.typography.labelSmall, color = Color(0xFFE2E8F0))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // 3D-Print Time, Weight & Cost Estimator Card
                                val volEst = remember(activeShapes, selectedMaterial) {
                                    CadShapeEngine.estimateVolumeAndWeight(activeShapes, selectedMaterial)
                                }
                                val printEst = remember(volEst.volumeCm3, selectedMaterial, layerHeightMm, infillPercent) {
                                    CadShapeEngine.estimatePrintTimeAndCost(
                                        volumeCm3 = volEst.volumeCm3,
                                        material = selectedMaterial,
                                        layerHeightMm = layerHeightMm,
                                        infillPercent = infillPercent
                                    )
                                }
                                val printTimeLabel = remember(printEst.printMinutes) {
                                    val h = printEst.printMinutes / 60
                                    val m = printEst.printMinutes % 60
                                    if (h > 0) "~${h}h ${m}m" else "~${m} min"
                                }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFF101A2D),
                                    border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.28f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "3D-Druck Kalkulator",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF34D399)
                                            )
                                            Text(
                                                text = String.format(
                                                    Locale.GERMANY,
                                                    "%.2f cm³ · %.1f g (%s)",
                                                    volEst.volumeCm3,
                                                    printEst.effectiveWeightGrams,
                                                    selectedMaterial.label
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = String.format(
                                                    Locale.GERMANY,
                                                    "Fläche: %.2f cm² · Dauer: %s",
                                                    volEst.areaCm2,
                                                    printTimeLabel
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFF94A3B8)
                                            )
                                            Text(
                                                text = String.format(Locale.GERMANY, "≈ %.2f €", printEst.estimatedCostEur),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFFBBF24)
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            CadShapeEngine.CadMaterial.entries.forEach { mat ->
                                                FilterChip(
                                                    selected = selectedMaterial == mat,
                                                    onClick = { selectedMaterial = mat },
                                                    label = { Text(mat.label, style = MaterialTheme.typography.labelSmall) },
                                                    modifier = Modifier.testTag("cad_mat_${mat.name.lowercase()}")
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Schicht:", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
                                            listOf(0.12f, 0.20f, 0.28f).forEach { lh ->
                                                FilterChip(
                                                    selected = kotlin.math.abs(layerHeightMm - lh) < 0.01f,
                                                    onClick = { layerHeightMm = lh },
                                                    label = { Text(String.format(Locale.GERMANY, "%.2fmm", lh), style = MaterialTheme.typography.labelSmall) }
                                                )
                                            }
                                            Text("Infill:", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
                                            listOf(20, 50, 100).forEach { inf ->
                                                FilterChip(
                                                    selected = infillPercent == inf,
                                                    onClick = { infillPercent = inf },
                                                    label = { Text("$inf%", style = MaterialTheme.typography.labelSmall) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                    }
                    }
                }
            }
            }
        }
    }

    if (showProEngineeringDialog) {
        val wsRoot = remember { java.io.File(context.filesDir, "SwipeDeckWorkspace") }
        com.example.ui.components.CadProEngineeringDialog(
            workspaceRoot = wsRoot,
            projectId = project.id,
            shapes = activeShapes,
            selectedShape = selectedShape,
            variables = paramVariables,
            bindings = paramBindings,
            showOverhangHeatmap = showOverhangHeatmap,
            showPrintBedMm = showPrintBedMm,
            activeGhostSnapshotId = activeGhostSnapshotId,
            onUpdateVariablesAndBindings = { nextVars, nextBindings ->
                paramVariables = nextVars
                paramBindings = nextBindings
                val updated = com.example.data.CadFormulaEvaluator.applyBindings(activeShapes, nextVars, nextBindings)
                updateActiveShapes(updated)
            },
            onInsertGeneratedShapes = { generated, _ ->
                if (generated.isNotEmpty()) {
                    updateActiveShapes(activeShapes + generated)
                    selectedShapeId = generated.first().id
                }
            },
            onReplaceShapes = { replaced, _ ->
                updateActiveShapes(replaced)
                selectedShapeId = replaced.firstOrNull()?.id
            },
            onToggleOverhangHeatmap = { showOverhangHeatmap = it },
            onSetPrintBedMm = { showPrintBedMm = it },
            onSetGhostSnapshot = { snapId, ghostList ->
                activeGhostSnapshotId = snapId
                ghostSnapshotShapes = ghostList
            },
            onDismiss = { showProEngineeringDialog = false }
        )
    }

    // Categorized Export & Share Dialog (Replaces cluttered top export chips)
    if (showExportDialog) {
        val exportSuffix = activeSubWorld?.scaleUnit?.symbol ?: ""
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("CAD Export & Teilen", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("3D-Druck & CAD-Dateien", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color(0xFF34D399))
                    CadExportOptionRow(
                        title = "STL (3D-Druck)",
                        subtitle = "Fertig für Slicer & 3D-Drucker",
                        accent = Color(0xFF34D399),
                        tag = "cad_export_stl",
                        onClick = { showExportDialog = false; onExportStl(activeShapes, exportSuffix) }
                    )
                    CadExportOptionRow(
                        title = "STEP (CAD-Profi)",
                        subtitle = "Maßhaltiges Industrie-Format",
                        accent = Color(0xFF38BDF8),
                        tag = "cad_export_step",
                        onClick = { showExportDialog = false; onExportStep(activeShapes, exportSuffix) }
                    )
                    CadExportOptionRow(
                        title = "OBJ (3D-Mesh)",
                        subtitle = "Für Blender, Unity & 3D-Apps",
                        accent = Color(0xFFF472B6),
                        tag = "cad_export_obj",
                        onClick = { showExportDialog = false; onExportObj(activeShapes, exportSuffix) }
                    )
                    CadExportOptionRow(
                        title = "SVG (2D-Zeichnung)",
                        subtitle = "Vektor-Schnitt für Laser & Plotter",
                        accent = Color(0xFFE2E8F0),
                        tag = "cad_export_svg",
                        onClick = { showExportDialog = false; onExportSvg(activeShapes, exportSuffix, activeUnitSymbol) }
                    )

                    Spacer(Modifier.height(4.dp))
                    Text("Vorschau, Video & Teilen", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color(0xFFF59E0B))
                    CadExportOptionRow(
                        title = "In 3D-Bibliothek + GIF",
                        subtitle = "Speichert 3D-Modell mit animierter Vorschau",
                        accent = Color(0xFFC084FC),
                        tag = "cad_export_library_gif",
                        onClick = { showExportDialog = false; onExportBackToLibraryWithGif(activeShapes, exportSuffix) }
                    )
                    CadExportOptionRow(
                        title = "360° Dreh-Video (MP4)",
                        subtitle = "Rendert Rundum-Ansicht als Video",
                        accent = Color(0xFFF59E0B),
                        tag = "cad_export_360_mp4",
                        onClick = { showExportDialog = false; onExport360Mp4(activeShapes, exportSuffix) }
                    )
                    CadExportOptionRow(
                        title = "Direkt Teilen (STL)",
                        subtitle = "Per WhatsApp, E-Mail oder Drive senden",
                        accent = Color(0xFF34D399),
                        tag = "cad_share_stl",
                        onClick = { showExportDialog = false; onShareActiveCadStl(activeShapes, exportSuffix) }
                    )
                    CadExportOptionRow(
                        title = "DIN 3-Tafel Werkstatt-Bauplan (PDF)",
                        subtitle = "Draufsicht, Front, Seite, Isometrie & Stückliste (A4 Querformat)",
                        accent = Color(0xFF34D399),
                        tag = "cad_export_din_pdf",
                        onClick = { showExportDialog = false; triggerExportBlueprintPdf() }
                    )
                    CadExportOptionRow(
                        title = "Stückliste & Datenblatt (MD + PDF)",
                        subtitle = "0,01mm Teileliste, Gewicht, Kosten & 3D-Vorschau",
                        accent = Color(0xFF38BDF8),
                        tag = "cad_export_bom",
                        onClick = { showExportDialog = false; onExportBom(activeShapes, selectedMaterial) }
                    )
                    CadExportOptionRow(
                        title = "An Web-Canvas senden",
                        subtitle = "Im Live-Web-Editor weiterverwenden",
                        accent = Color(0xFF06B6D4),
                        tag = "cad_send_webcanvas",
                        onClick = { showExportDialog = false; onSendToWebCanvas(activeShapes, exportSuffix, activeUnitSymbol) }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showExportDialog = false }) { Text("Schließen") }
            }
        )
    }

    if (showGestureHelp) {
        AlertDialog(
            onDismissRequest = { showGestureHelp = false },
            title = { Text("CAD Pi-Menü & Multi-Finger-Gesten", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("• 2 Finger kurz tippen: Öffnet das radiale Pi-Menü (Punkt, Linie, Formen ↔ Extrude, Boolean, Abrunden …)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    Text("• 1 Finger ziehen (3D): Dreht die Sicht / Kamera frei um das Modell", style = MaterialTheme.typography.bodySmall)
                    Text("• 2 Finger drehen (2D & 3D): Dreht das ausgewählte Objekt stufenlos", style = MaterialTheme.typography.bodySmall)
                    Text("• 2 Finger spreizen/zusammen: Stufenlos Zoomen", style = MaterialTheme.typography.bodySmall)
                    Text("• 2 Finger schieben: Sicht / 2D-Plan verschieben", style = MaterialTheme.typography.bodySmall)
                    Text("• 1 Finger ziehen (2D): Bauteil im 0,01-mm-Raster verschieben oder Plan scrollen", style = MaterialTheme.typography.bodySmall)
                    Text("• Kurz tippen: Bauteil wählen (oder Punkt/Linie setzen)", style = MaterialTheme.typography.bodySmall)
                    Text("• Doppeltippen: Teil = 3D / Höhe Z · leer = Ansicht 100%", style = MaterialTheme.typography.bodySmall)
                    Text("• Lang drücken (Teil): Schnellmenü (2D↔3D, +15°, Kopie, Löschen)", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(onClick = { showGestureHelp = false }) { Text("Verstanden") }
            }
        )
    }

    exactInputRequest?.let { req ->
        var textVal by remember(req) { mutableStateOf(CadShapeEngine.formatMm(req.initialValue).replace(',', '.')) }
        AlertDialog(
            onDismissRequest = { exactInputRequest = null },
            title = { Text(req.title) },
            text = {
                OutlinedTextField(
                    value = textVal,
                    onValueChange = { textVal = it },
                    label = { Text("Wert (${CadShapeEngine.formatMm(req.min)} – ${CadShapeEngine.formatMm(req.max)} ${req.unit})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val parsed = textVal.replace(',', '.').toFloatOrNull()
                    if (parsed != null) {
                        req.onApply(CadShapeEngine.roundTenth(parsed).coerceIn(req.min, req.max))
                    }
                    exactInputRequest = null
                }) {
                    Text("Übernehmen")
                }
            },
            dismissButton = {
                TextButton(onClick = { exactInputRequest = null }) {
                    Text("Abbrechen")
                }
            }
        )
    }

    if (renameProjectDialog) {
        var nameInput by remember(project.name) { mutableStateOf(project.name) }
        AlertDialog(
            onDismissRequest = { renameProjectDialog = false },
            title = { Text("CAD-Projekt umbenennen") },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Projektname") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val clean = nameInput.trim()
                    if (clean.isNotEmpty()) pushUpdate(project.copy(name = clean))
                    renameProjectDialog = false
                }) { Text("Speichern") }
            },
            dismissButton = { TextButton(onClick = { renameProjectDialog = false }) { Text("Abbrechen") } }
        )
    }

    if (renameShapeDialog && selectedShape != null) {
        var shapeInput by remember(selectedShape.id) { mutableStateOf(selectedShape.label) }
        AlertDialog(
            onDismissRequest = { renameShapeDialog = false },
            title = { Text("Bauteil umbenennen") },
            text = {
                OutlinedTextField(
                    value = shapeInput,
                    onValueChange = { shapeInput = it },
                    label = { Text("Bauteilname") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val clean = shapeInput.trim()
                    if (clean.isNotEmpty()) updateSelected { it.copy(label = clean) }
                    renameShapeDialog = false
                }) { Text("Speichern") }
            },
            dismissButton = { TextButton(onClick = { renameShapeDialog = false }) { Text("Abbrechen") } }
        )
    }

    if (showTemplateDialog) {
        AlertDialog(
            onDismissRequest = { showTemplateDialog = false },
            title = { Text("Zahnrad-Generator & 3D-Vorlagen") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Parametrisches Zahnrad: $gearTeeth Zähne · Ø ${CadShapeEngine.formatMm(gearDiameterMm)} $activeUnitSymbol",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Slider(
                        value = gearTeeth.toFloat(),
                        onValueChange = { gearTeeth = it.toInt().coerceIn(8, 36) },
                        valueRange = 8f..36f
                    )
                    Slider(
                        value = gearDiameterMm,
                        onValueChange = { gearDiameterMm = CadShapeEngine.roundTenth(it) },
                        valueRange = 20f..110f
                    )
                    Button(
                        onClick = {
                            val gearShapes = CadShapeEngine.createParametricGear(
                                teeth = gearTeeth,
                                diameterMm = gearDiameterMm,
                                boreMm = (gearDiameterMm * 0.18f).coerceIn(3f, 24f),
                                thicknessMm = 8f
                            )
                            updateActiveShapes(activeShapes + gearShapes)
                            selectedShapeId = gearShapes.firstOrNull()?.id
                            view3D = true
                            showTemplateDialog = false
                        },
                        modifier = Modifier.fillMaxWidth().testTag("cad_create_gear_btn")
                    ) {
                        Text("Zahnrad Z$gearTeeth einfügen")
                    }
                    Text("Komplette 1-Klick Vorlagen (ersetzen aktuelle Szene):", style = MaterialTheme.typography.labelSmall)
                    CadShapeEngine.CadTemplatePreset.entries.filter { it != CadShapeEngine.CadTemplatePreset.GEAR }.forEach { preset ->
                        OutlinedButton(
                            onClick = {
                                val shapes = CadShapeEngine.buildTemplateShapes(preset, gearTeeth)
                                updateActiveShapes(shapes)
                                selectedShapeId = shapes.firstOrNull()?.id
                                view3D = true
                                showTemplateDialog = false
                            },
                            modifier = Modifier.fillMaxWidth().testTag("cad_template_${preset.name.lowercase()}")
                        ) {
                            Text(preset.label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTemplateDialog = false }) { Text("Schließen") }
            }
        )
    }
}

private fun decodeSmallTextureBitmap(context: android.content.Context, uriStr: String, maxDimPx: Int): Bitmap? {
    return runCatching {
        val uri = Uri.parse(uriStr)
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
        val maxSide = maxOf(boundsOpts.outWidth, boundsOpts.outHeight).coerceAtLeast(1)
        var sample = 1
        while (maxSide / sample > maxDimPx) sample *= 2
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
    }.getOrNull()
}

@Composable
private fun CadPrecisionSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    unit: String,
    accent: Color,
    onChange: (Float) -> Unit,
    onTapValue: () -> Unit
) {
    val safeEnd = range.endInclusive.coerceAtLeast(range.start + 0.02f)
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFCBD5E1),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                CadTinyStepBtn("-0,1") {
                    onChange(CadShapeEngine.roundHundredth((value - 0.10f).coerceIn(range.start, safeEnd)))
                }
                CadTinyStepBtn("-0,01") {
                    onChange(CadShapeEngine.roundHundredth((value - 0.01f).coerceIn(range.start, safeEnd)))
                }
                Surface(
                    onClick = onTapValue,
                    shape = RoundedCornerShape(7.dp),
                    color = accent.copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "${CadShapeEngine.formatMm(value)} $unit",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                CadTinyStepBtn("+0,01") {
                    onChange(CadShapeEngine.roundHundredth((value + 0.01f).coerceIn(range.start, safeEnd)))
                }
                CadTinyStepBtn("+0,1") {
                    onChange(CadShapeEngine.roundHundredth((value + 0.10f).coerceIn(range.start, safeEnd)))
                }
            }
        }
        Slider(
            value = value.coerceIn(range.start, safeEnd),
            onValueChange = { onChange(CadShapeEngine.roundHundredth(it)) },
            valueRange = range.start..safeEnd,
            modifier = Modifier.fillMaxWidth().height(28.dp)
        )
    }
}

@Composable
private fun CadTinyStepBtn(text: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = Color(0xFF192740),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = JetBrainsMonoFamily,
            color = Color(0xFFE2E8F0),
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun CadEmptySelectionCard(
    message: String,
    ctaLabel: String,
    onCta: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF121B2E),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(message, style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
            Button(onClick = onCta) {
                Text(ctaLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun CadExportOptionRow(
    title: String,
    subtitle: String,
    accent: Color,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF131E34),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth().testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Color.White)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
            }
            Text("Starten →", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = accent)
        }
    }
}
