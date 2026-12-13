package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CadLoftPreset
import com.example.data.CadObjectEdgeKind
import com.example.data.CadPlasticityEngine
import com.example.data.CadRevolvePreset
import com.example.data.CadShapeEngine
import com.example.data.CadShapeItem
import com.example.data.CadShapeType
import com.example.data.CadSketchPlane
import com.example.data.CadSweepProfileKind
import com.example.ui.theme.JetBrainsMonoFamily
import kotlin.math.roundToInt

enum class CadPlasticityTab(val label: String) {
    PLANES("Skizzenebenen"),
    SWEEP_CUT("Sweep & Cut"),
    LOFT_REVOLVE("Loft / Revolve"),
    DEFORM("Freiform"),
    ASSEMBLY_SCAN("CSG / Scan / PDF")
}

/**
 * Docked live-preview Plasticity-style 3D Direct Modeling Panel.
 * Stays docked under the 3D viewport so sketch planes, highlighted object edges,
 * CSG booleans, exploded assembly views, and taper/twist/bend deformations update live.
 */
@Composable
fun CadPlasticityDockedPanel(
    initialTab: CadPlasticityTab,
    shapes: List<CadShapeItem>,
    selectedShape: CadShapeItem?,
    planes: List<CadSketchPlane>,
    activePlane: CadSketchPlane,
    showPlaneGrid: Boolean,
    previewEdgeKind: CadObjectEdgeKind?,
    angleSnapDeg: Float,
    show3DGizmo: Boolean = true,
    explodeFactor: Float = 0f,
    motionMode: com.example.data.CadAssemblyMotionMode = com.example.data.CadAssemblyMotionMode.OFF,
    collisionReport: com.example.data.CadCollisionReport? = null,
    onToggle3DGizmo: (Boolean) -> Unit = {},
    onExplodeFactorChange: (Float) -> Unit = {},
    onMotionModeChange: (com.example.data.CadAssemblyMotionMode) -> Unit = {},
    onToggleCollisionCheck: () -> Unit = {},
    onRunCsgBoolean: (CadShapeItem, CadShapeItem, com.example.data.CadCsgOp) -> String = { _, _, _ -> "" },
    onPickPhotoFor3DTrace: (targetWidthMm: Float, depthMm: Float, invert: Boolean) -> Unit = { _, _, _ -> },
    onExportBlueprintPdf: () -> Unit = {},
    layerSliceFraction: Float = 1f,
    layerPreviewInfo: com.example.data.CadLayerPreviewInfo? = null,
    onLayerSliceChange: (Float) -> Unit = {},
    onTabChanged: (CadPlasticityTab) -> Unit,
    onSelectPlane: (String) -> Unit,
    onUpdatePlane: (CadSketchPlane) -> Unit,
    onAddPlane: (CadSketchPlane) -> Unit,
    onTogglePlaneGrid: (Boolean) -> Unit,
    onPreviewEdgeKindChange: (CadObjectEdgeKind?) -> Unit,
    onAddShapes: (List<CadShapeItem>, String) -> Unit,
    onReplaceSelectedShape: (CadShapeItem, String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }

    // Sweep / Edge-Cut controls (synced with direct 3D viewport edge taps!)
    var edgeKind by remember(previewEdgeKind) { mutableStateOf(previewEdgeKind ?: CadObjectEdgeKind.TOP_PERIMETER) }
    var photoTargetWidthMm by remember { mutableFloatStateOf(65f) }
    var photoDepthMm by remember { mutableFloatStateOf(8f) }
    var photoInvert by remember { mutableStateOf(false) }
    var embossText by remember { mutableStateOf("V1.0") }
    var embossHeightMm by remember { mutableFloatStateOf(7.0f) }
    var embossIsCut by remember { mutableStateOf(false) }
    var csgPartnerId by remember(shapes.size, selectedShape?.id) {
        mutableStateOf(shapes.firstOrNull { it.id != selectedShape?.id }?.id)
    }
    var profileKind by remember { mutableStateOf(CadSweepProfileKind.RECT_GROOVE) }
    var sweepWidthMm by remember { mutableFloatStateOf(4.0f) }
    var sweepDepthMm by remember { mutableFloatStateOf(3.0f) }
    var sweepIsCut by remember { mutableStateOf(true) }
    var carveIntoHost by remember { mutableStateOf(true) }

    // Loft / Revolve / Shell controls
    var loftPreset by remember { mutableStateOf(CadLoftPreset.CIRCLE_TO_SQUARE) }
    var loftHeightMm by remember { mutableFloatStateOf(36f) }
    var loftBulge by remember { mutableFloatStateOf(0f) }
    var revolvePreset by remember { mutableStateOf(CadRevolvePreset.VASE) }
    var revolveAngleDeg by remember { mutableFloatStateOf(360f) }
    var revolveAxisOffset by remember { mutableFloatStateOf(0f) }
    var shellWallMm by remember { mutableFloatStateOf(2.0f) }
    var shellFloorMm by remember { mutableFloatStateOf(2.0f) }

    // Plane shape placement controls
    var planeShapeSize by remember { mutableFloatStateOf(22f) }
    var planeShapeDepth by remember { mutableFloatStateOf(12f) }

    // Array controls
    var arrayCount by remember { mutableIntStateOf(4) }
    var arrayRadiusOrStep by remember { mutableFloatStateOf(26f) }

    var statusBanner by remember { mutableStateOf<String?>(null) }

    fun snapDeg(raw: Float): Float {
        val s = angleSnapDeg.coerceIn(0.5f, 45f)
        return (((raw / s).roundToInt() * s) * 10f).roundToInt() / 10f
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Color(0xFF0A1424),
        border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.35f)),
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header + Tab Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.ViewInAr, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                Text(
                    text = "Plasticity 3D-Formen",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (statusBanner != null) {
                    Text(
                        text = statusBanner.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF34D399),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                IconButton(
                    onClick = {
                        onPreviewEdgeKindChange(null)
                        onClose()
                    },
                    modifier = Modifier
                        .size(34.dp)
                        .testTag("cad_plasticity_close_btn")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Schließen", tint = Color(0xFFCBD5E1))
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CadPlasticityTab.entries.forEach { tab ->
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = {
                            activeTab = tab
                            onTabChanged(tab)
                            onPreviewEdgeKindChange(if (tab == CadPlasticityTab.SWEEP_CUT) edgeKind else null)
                        },
                        label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("cad_plasticity_tab_${tab.name.lowercase()}")
                    )
                }
            }

            // Tab Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (activeTab) {
                    CadPlasticityTab.PLANES -> {
                        // Selectable Planes Row
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            planes.forEach { pl ->
                                FilterChip(
                                    selected = pl.id == activePlane.id,
                                    onClick = { onSelectPlane(pl.id) },
                                    label = { Text(pl.name, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.testTag("cad_plane_chip_${pl.id}")
                                )
                            }
                        }

                        // 1-Tap Plane Creation on Selected Object
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (selectedShape != null) {
                                OutlinedButton(
                                    onClick = {
                                        val pl = CadPlasticityEngine.createPlaneOnShapeTop(selectedShape)
                                        onAddPlane(pl)
                                        statusBanner = "Ebene auf Oberseite"
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("cad_plane_on_top_btn")
                                ) {
                                    Text("+ Auf Oberseite", style = MaterialTheme.typography.labelSmall)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val pl = CadPlasticityEngine.createPlaneOnShapeSide(selectedShape, frontSide = true)
                                        onAddPlane(pl)
                                        statusBanner = "Front-Ebene 90°"
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("cad_plane_on_front_btn")
                                ) {
                                    Text("+ Front 90°", style = MaterialTheme.typography.labelSmall)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val pl = CadPlasticityEngine.createAngledPlaneOnShape(selectedShape, tiltDeg = 45f)
                                        onAddPlane(pl)
                                        statusBanner = "Schräge 45°-Ebene"
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("cad_plane_45deg_btn")
                                ) {
                                    Text("+ Schräg 45°", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Raster", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
                                Switch(checked = showPlaneGrid, onCheckedChange = onTogglePlaneGrid)
                            }
                        }

                        // Position & Tilt Angle Precision Scrub Sliders
                        PrecisionScrubSlider(
                            label = "Ebenen-Höhe Z",
                            value = activePlane.originZ,
                            valueRange = -40f..100f,
                            onValueChange = { onUpdatePlane(activePlane.copy(originZ = CadShapeEngine.roundHundredth(it))) },
                            unitSuffix = " mm",
                            accentColor = Color(0xFFFBBF24),
                            testTagName = "cad_plane_z_slider"
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            PrecisionScrubSlider(
                                label = "Versatz X",
                                value = activePlane.originX,
                                valueRange = -80f..80f,
                                onValueChange = { onUpdatePlane(activePlane.copy(originX = CadShapeEngine.roundHundredth(it))) },
                                unitSuffix = " mm",
                                accentColor = Color(0xFF38BDF8),
                                modifier = Modifier.weight(1f),
                                testTagName = "cad_plane_x_slider"
                            )
                            PrecisionScrubSlider(
                                label = "Versatz Y",
                                value = activePlane.originY,
                                valueRange = -80f..80f,
                                onValueChange = { onUpdatePlane(activePlane.copy(originY = CadShapeEngine.roundHundredth(it))) },
                                unitSuffix = " mm",
                                accentColor = Color(0xFF34D399),
                                modifier = Modifier.weight(1f),
                                testTagName = "cad_plane_y_slider"
                            )
                        }

                        PrecisionScrubSlider(
                            label = "Kippwinkel X (Pitch · Snap ${angleSnapDeg}°)",
                            value = activePlane.pitchDeg,
                            valueRange = -90f..90f,
                            onValueChange = { onUpdatePlane(activePlane.copy(pitchDeg = snapDeg(it))) },
                            unitSuffix = "°",
                            decimals = 1,
                            accentColor = Color(0xFFA78BFA),
                            testTagName = "cad_plane_pitch_slider"
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            PrecisionScrubSlider(
                                label = "Kipp Y (Roll)",
                                value = activePlane.rollDeg,
                                valueRange = -90f..90f,
                                onValueChange = { onUpdatePlane(activePlane.copy(rollDeg = snapDeg(it))) },
                                unitSuffix = "°",
                                decimals = 1,
                                accentColor = Color(0xFFF472B6),
                                modifier = Modifier.weight(1f),
                                testTagName = "cad_plane_roll_slider"
                            )
                            PrecisionScrubSlider(
                                label = "Drehung Z (Yaw)",
                                value = activePlane.yawDeg,
                                valueRange = -180f..180f,
                                onValueChange = { onUpdatePlane(activePlane.copy(yawDeg = snapDeg(it))) },
                                unitSuffix = "°",
                                decimals = 1,
                                accentColor = Color(0xFF22D3EE),
                                modifier = Modifier.weight(1f),
                                testTagName = "cad_plane_yaw_slider"
                            )
                        }

                        // Quick Angle Presets for Active Plane
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            listOf(0f, 22.5f, 45f, 67.5f, 90f, -45f).forEach { deg ->
                                FilterChip(
                                    selected = kotlin.math.abs(activePlane.pitchDeg - deg) < 0.3f,
                                    onClick = { onUpdatePlane(activePlane.copy(pitchDeg = deg)) },
                                    label = { Text("Pitch ${deg}°", style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily) }
                                )
                            }
                        }

                        // Create Shape Directly on Active Tilted Plane
                        Text(
                            text = "Auf aktiver Ebene (${activePlane.name}) platzieren:",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF94A3B8)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            PrecisionScrubSlider(
                                label = "Größe",
                                value = planeShapeSize,
                                valueRange = 4f..80f,
                                onValueChange = { planeShapeSize = it },
                                unitSuffix = " mm",
                                modifier = Modifier.weight(1f),
                                testTagName = "cad_plane_place_size"
                            )
                            PrecisionScrubSlider(
                                label = "Extrusion",
                                value = planeShapeDepth,
                                valueRange = 2f..60f,
                                onValueChange = { planeShapeDepth = it },
                                unitSuffix = " mm",
                                modifier = Modifier.weight(1f),
                                testTagName = "cad_plane_place_depth"
                            )
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Button(
                                onClick = {
                                    val sh = CadPlasticityEngine.placeShapeOnPlane(activePlane, CadShapeType.RECTANGLE, planeShapeSize, planeShapeSize, planeShapeDepth, isCut = false)
                                    onAddShapes(listOf(sh), "Quader auf ${activePlane.name} erstellt")
                                    statusBanner = "+ Quader auf Ebene"
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("cad_plane_add_rect_btn")
                            ) { Text("+ Quader", style = MaterialTheme.typography.labelSmall) }

                            Button(
                                onClick = {
                                    val sh = CadPlasticityEngine.placeShapeOnPlane(activePlane, CadShapeType.CIRCLE, planeShapeSize, planeShapeSize, planeShapeDepth, isCut = false)
                                    onAddShapes(listOf(sh), "Zylinder auf ${activePlane.name} erstellt")
                                    statusBanner = "+ Zylinder auf Ebene"
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("cad_plane_add_cyl_btn")
                            ) { Text("+ Zylinder", style = MaterialTheme.typography.labelSmall) }

                            Button(
                                onClick = {
                                    val sh = CadPlasticityEngine.placeShapeOnPlane(activePlane, CadShapeType.HEXAGON, planeShapeSize, planeShapeSize, planeShapeDepth, isCut = false)
                                    onAddShapes(listOf(sh), "Sechseck auf ${activePlane.name} erstellt")
                                    statusBanner = "+ Sechseck auf Ebene"
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("cad_plane_add_hex_btn")
                            ) { Text("+ Sechseck", style = MaterialTheme.typography.labelSmall) }

                            Button(
                                onClick = {
                                    val sh = CadPlasticityEngine.placeShapeOnPlane(activePlane, CadShapeType.CIRCLE, planeShapeSize * 0.55f, planeShapeSize * 0.55f, planeShapeDepth, isCut = true)
                                    onAddShapes(listOf(sh), "Schräger Extrude-Cut auf ${activePlane.name}")
                                    statusBanner = "+ Extrude-Cut"
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("cad_plane_add_cut_btn")
                            ) { Text("− Extrude-Cut", style = MaterialTheme.typography.labelSmall) }
                        }
                    }

                    CadPlasticityTab.SWEEP_CUT -> {
                        if (selectedShape == null) {
                            Text(
                                text = "Wähle zuerst ein 3D-Objekt im Viewport aus, um eine Kante für Sweep oder Extrude-Cut zu markieren.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFFBBF24)
                            )
                        } else {
                            Text(
                                text = "Ziel-Objekt: ${selectedShape.label} — Kante im 3D-Viewport gelb markiert",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFFDE047),
                                fontWeight = FontWeight.Bold
                            )

                            // Mode Switch: Extrude-Cut vs Solid Sweep
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                FilterChip(
                                    selected = sweepIsCut,
                                    onClick = { sweepIsCut = true },
                                    label = { Text("Extrude-Cut (Abtrag)", style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.testTag("cad_sweep_mode_cut")
                                )
                                FilterChip(
                                    selected = !sweepIsCut,
                                    onClick = { sweepIsCut = false },
                                    label = { Text("Sweep / Rohr (Auftrag)", style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.testTag("cad_sweep_mode_add")
                                )
                            }

                            Text("Objektkante / 3D-Pfad:", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CadObjectEdgeKind.entries.forEach { ek ->
                                    FilterChip(
                                        selected = edgeKind == ek,
                                        onClick = {
                                            edgeKind = ek
                                            onPreviewEdgeKindChange(ek)
                                        },
                                        label = { Text(ek.label, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("cad_edge_${ek.name.lowercase()}")
                                    )
                                }
                            }

                            Text("Profil-Querschnitt:", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CadSweepProfileKind.entries.forEach { pk ->
                                    FilterChip(
                                        selected = profileKind == pk,
                                        onClick = { profileKind = pk },
                                        label = { Text(pk.label, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("cad_profile_${pk.name.lowercase()}")
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                PrecisionScrubSlider(
                                    label = "Profil-Breite",
                                    value = sweepWidthMm,
                                    valueRange = 0.8f..18f,
                                    onValueChange = { sweepWidthMm = it },
                                    unitSuffix = " mm",
                                    accentColor = Color(0xFF38BDF8),
                                    modifier = Modifier.weight(1f),
                                    testTagName = "cad_sweep_width_slider"
                                )
                                PrecisionScrubSlider(
                                    label = "Profil-Tiefe",
                                    value = sweepDepthMm,
                                    valueRange = 0.8f..18f,
                                    onValueChange = { sweepDepthMm = it },
                                    unitSuffix = " mm",
                                    accentColor = Color(0xFFF59E0B),
                                    modifier = Modifier.weight(1f),
                                    testTagName = "cad_sweep_depth_slider"
                                )
                            }

                            if (sweepIsCut && (edgeKind == CadObjectEdgeKind.TOP_PERIMETER || edgeKind == CadObjectEdgeKind.BOTTOM_PERIMETER)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Nut/Fase direkt in das Bauteil-Mesh fräsen (STL-druckbar)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFCBD5E1),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Switch(checked = carveIntoHost, onCheckedChange = { carveIntoHost = it })
                                }
                            }

                            Button(
                                onClick = {
                                    val res = CadPlasticityEngine.sweepProfileAlongEdge(
                                        hostShape = selectedShape,
                                        edgeKind = edgeKind,
                                        profileKind = profileKind,
                                        profileWidthMm = sweepWidthMm,
                                        profileDepthMm = sweepDepthMm,
                                        isCut = sweepIsCut,
                                        carvePerimeterIntoHost = carveIntoHost
                                    )
                                    if (res.updatedHostShape != null) {
                                        onReplaceSelectedShape(res.updatedHostShape, res.summary)
                                    } else if (res.createdShape != null) {
                                        onAddShapes(listOf(res.createdShape), res.summary)
                                    }
                                    statusBanner = res.summary
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (sweepIsCut) Color(0xFFDC2626) else Color(0xFF0284C7)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cad_execute_sweep_cut_btn")
                            ) {
                                Text(
                                    text = if (sweepIsCut) "Extrude-Cut entlang ${edgeKind.label} ausführen" else "3D-Sweep entlang ${edgeKind.label} erzeugen",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    CadPlasticityTab.LOFT_REVOLVE -> {
                        // Multi-Section Loft
                        Text("Multi-Section Loft (Flächen-Übergang)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color(0xFFA78BFA))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CadLoftPreset.entries.forEach { lp ->
                                FilterChip(
                                    selected = loftPreset == lp,
                                    onClick = { loftPreset = lp },
                                    label = { Text(lp.label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            PrecisionScrubSlider(
                                label = "Loft-Höhe",
                                value = loftHeightMm,
                                valueRange = 12f..100f,
                                onValueChange = { loftHeightMm = it },
                                unitSuffix = " mm",
                                modifier = Modifier.weight(1f),
                                testTagName = "cad_loft_height_slider"
                            )
                            PrecisionScrubSlider(
                                label = "Taille / Bauch",
                                value = loftBulge,
                                valueRange = -0.40f..0.45f,
                                onValueChange = { loftBulge = it },
                                unitSuffix = "",
                                accentColor = Color(0xFFA78BFA),
                                modifier = Modifier.weight(1f),
                                testTagName = "cad_loft_bulge_slider"
                            )
                        }
                        Button(
                            onClick = {
                                val loft = CadPlasticityEngine.buildMultiSectionLoft(loftPreset, shapes, loftHeightMm, loftBulge)
                                onAddShapes(listOf(loft), "Loft (${loftPreset.label}) erstellt")
                                statusBanner = "Loft erzeugt"
                            },
                            modifier = Modifier.fillMaxWidth().testTag("cad_create_loft_btn")
                        ) {
                            Text("3D-Loft erzeugen", fontWeight = FontWeight.Bold)
                        }

                        Spacer(Modifier.height(4.dp))

                        // Revolve / Lathe
                        Text("Revolve / Drehkörper", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color(0xFF34D399))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CadRevolvePreset.entries.forEach { rp ->
                                FilterChip(
                                    selected = revolvePreset == rp,
                                    onClick = { revolvePreset = rp },
                                    label = { Text(rp.label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            PrecisionScrubSlider(
                                label = "Drehwinkel",
                                value = revolveAngleDeg,
                                valueRange = 90f..360f,
                                onValueChange = { revolveAngleDeg = snapDeg(it).coerceIn(90f, 360f) },
                                unitSuffix = "°",
                                decimals = 0,
                                accentColor = Color(0xFF34D399),
                                modifier = Modifier.weight(1f),
                                testTagName = "cad_revolve_angle_slider"
                            )
                            PrecisionScrubSlider(
                                label = "Achsen-Abstand",
                                value = revolveAxisOffset,
                                valueRange = 0f..30f,
                                onValueChange = { revolveAxisOffset = it },
                                unitSuffix = " mm",
                                modifier = Modifier.weight(1f),
                                testTagName = "cad_revolve_offset_slider"
                            )
                        }
                        Button(
                            onClick = {
                                val rev = CadPlasticityEngine.buildRevolveSolid(revolvePreset, selectedShape, revolveAngleDeg, revolveAxisOffset)
                                onAddShapes(listOf(rev), "Revolve (${revolvePreset.label} ${revolveAngleDeg.roundToInt()}°)")
                                statusBanner = "Drehkörper erzeugt"
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                            modifier = Modifier.fillMaxWidth().testTag("cad_create_revolve_btn")
                        ) {
                            Text("Drehkörper (Revolve) erzeugen", fontWeight = FontWeight.Bold)
                        }

                        // 3D Shell (Aushöhlen)
                        if (selectedShape != null) {
                            Spacer(Modifier.height(4.dp))
                            Text("3D-Shell (Aushöhlen · ${selectedShape.label})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color(0xFF22D3EE))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                PrecisionScrubSlider(
                                    label = "Wandstärke",
                                    value = shellWallMm,
                                    valueRange = 0.8f..10f,
                                    onValueChange = { shellWallMm = it },
                                    unitSuffix = " mm",
                                    modifier = Modifier.weight(1f),
                                    testTagName = "cad_shell_wall_slider"
                                )
                                PrecisionScrubSlider(
                                    label = "Bodenstärke",
                                    value = shellFloorMm,
                                    valueRange = 0.8f..10f,
                                    onValueChange = { shellFloorMm = it },
                                    unitSuffix = " mm",
                                    modifier = Modifier.weight(1f),
                                    testTagName = "cad_shell_floor_slider"
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    val shelled = CadPlasticityEngine.buildOpenHollowShell(selectedShape, shellWallMm, shellFloorMm)
                                    onReplaceSelectedShape(shelled, "3D-Shell (${CadShapeEngine.formatMm(shellWallMm)} mm Wand) angewendet")
                                    statusBanner = "Ausgehöhlt"
                                },
                                modifier = Modifier.fillMaxWidth().testTag("cad_apply_shell_btn")
                            ) {
                                Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Körper mit Wandstärke aushöhlen (Shell)")
                            }
                        }
                    }

                    CadPlasticityTab.DEFORM -> {
                        if (selectedShape == null) {
                            Text(
                                text = "Wähle ein Teil im Viewport, um es live zu verformen (Taper, Twist, Biegen, 3D-Kippen oder Array).",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFFBBF24)
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Live-Verformung: ${selectedShape.label}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF38BDF8)
                                )
                                OutlinedButton(
                                    onClick = {
                                        onReplaceSelectedShape(
                                            selectedShape.copy(
                                                tiltXDeg = 0f,
                                                tiltYDeg = 0f,
                                                taperTopScale = 1f,
                                                twistDeg = 0f,
                                                bendDeg = 0f
                                            ),
                                            "Verformung zurückgesetzt"
                                        )
                                        statusBanner = "Reset OK"
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("cad_deform_reset_btn")
                                ) {
                                    Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("Reset", style = MaterialTheme.typography.labelSmall)
                                }
                            }

                            PrecisionScrubSlider(
                                label = "Taper / Verjüngen (Oben-Skala)",
                                value = selectedShape.taperTopScale,
                                valueRange = 0.20f..2.00f,
                                onValueChange = { v ->
                                    onReplaceSelectedShape(selectedShape.copy(taperTopScale = CadShapeEngine.roundHundredth(v)), "")
                                },
                                unitSuffix = "×",
                                accentColor = Color(0xFF38BDF8),
                                testTagName = "cad_deform_taper_slider"
                            )
                            PrecisionScrubSlider(
                                label = "Twist / Verdrehen entlang Z",
                                value = selectedShape.twistDeg,
                                valueRange = -180f..180f,
                                onValueChange = { v ->
                                    onReplaceSelectedShape(selectedShape.copy(twistDeg = snapDeg(v)), "")
                                },
                                unitSuffix = "°",
                                decimals = 1,
                                accentColor = Color(0xFFA78BFA),
                                testTagName = "cad_deform_twist_slider"
                            )
                            PrecisionScrubSlider(
                                label = "Bend / Biegen (Bogenwinkel)",
                                value = selectedShape.bendDeg,
                                valueRange = -120f..120f,
                                onValueChange = { v ->
                                    onReplaceSelectedShape(selectedShape.copy(bendDeg = snapDeg(v)), "")
                                },
                                unitSuffix = "°",
                                decimals = 1,
                                accentColor = Color(0xFF34D399),
                                testTagName = "cad_deform_bend_slider"
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                PrecisionScrubSlider(
                                    label = "3D-Kipp X",
                                    value = selectedShape.tiltXDeg,
                                    valueRange = -90f..90f,
                                    onValueChange = { v ->
                                        onReplaceSelectedShape(selectedShape.copy(tiltXDeg = snapDeg(v)), "")
                                    },
                                    unitSuffix = "°",
                                    decimals = 1,
                                    accentColor = Color(0xFFF59E0B),
                                    modifier = Modifier.weight(1f),
                                    testTagName = "cad_deform_tiltx_slider"
                                )
                                PrecisionScrubSlider(
                                    label = "3D-Kipp Y",
                                    value = selectedShape.tiltYDeg,
                                    valueRange = -90f..90f,
                                    onValueChange = { v ->
                                        onReplaceSelectedShape(selectedShape.copy(tiltYDeg = snapDeg(v)), "")
                                    },
                                    unitSuffix = "°",
                                    decimals = 1,
                                    accentColor = Color(0xFFF472B6),
                                    modifier = Modifier.weight(1f),
                                    testTagName = "cad_deform_tilty_slider"
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Als 3D-Cut (Abzugskörper) markieren",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFFCA5A5)
                                )
                                Switch(
                                    checked = selectedShape.isBooleanCut,
                                    onCheckedChange = { c ->
                                        onReplaceSelectedShape(selectedShape.copy(isBooleanCut = c), if (c) "Als 3D-Cut markiert" else "Wieder Vollkörper")
                                    }
                                )
                            }

                            // Linear & Radial Array Patterns
                            Text("Muster / Arrays (${arrayCount}× · Abstand/Radius ${arrayRadiusOrStep.roundToInt()} mm)", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                PrecisionScrubSlider(
                                    label = "Anzahl",
                                    value = arrayCount.toFloat(),
                                    valueRange = 2f..12f,
                                    onValueChange = { arrayCount = it.roundToInt().coerceIn(2, 12) },
                                    unitSuffix = "×",
                                    decimals = 0,
                                    modifier = Modifier.weight(1f),
                                    testTagName = "cad_array_count_slider"
                                )
                                PrecisionScrubSlider(
                                    label = "Abstand / Radius",
                                    value = arrayRadiusOrStep,
                                    valueRange = 8f..80f,
                                    onValueChange = { arrayRadiusOrStep = it },
                                    unitSuffix = " mm",
                                    modifier = Modifier.weight(1f),
                                    testTagName = "cad_array_dist_slider"
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = {
                                        val copies = CadPlasticityEngine.buildLinearArray(selectedShape, arrayCount, arrayRadiusOrStep)
                                        onAddShapes(copies, "Linear-Array (${arrayCount}×) erzeugt")
                                        statusBanner = "+${copies.size} Linear"
                                    },
                                    modifier = Modifier.weight(1f).testTag("cad_array_linear_btn")
                                ) { Text("Linear-Array", style = MaterialTheme.typography.labelSmall) }

                                OutlinedButton(
                                    onClick = {
                                        val copies = CadPlasticityEngine.buildRadialArray(selectedShape, arrayCount, arrayRadiusOrStep)
                                        onAddShapes(copies, "Kreis-Array (${arrayCount}×) erzeugt")
                                        statusBanner = "+${copies.size} Radial"
                                    },
                                    modifier = Modifier.weight(1f).testTag("cad_array_radial_btn")
                                ) { Text("Kreis-Array", style = MaterialTheme.typography.labelSmall) }
                            }
                        }
                    }

                    CadPlasticityTab.ASSEMBLY_SCAN -> {
                        // 1) Interactive 3D Gizmo Toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "3D-Gizmo Griffe im Viewport (X/Y/Push-Pull/Drehen)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFE2E8F0),
                                modifier = Modifier.weight(1f)
                            )
                            Switch(checked = show3DGizmo, onCheckedChange = onToggle3DGizmo)
                        }

                        // 2) True 3D BSP-CSG Mesh Booleans
                        Text(
                            text = "Echte 3D-CSG Booleans (physisch im STL/OBJ-Mesh)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF38BDF8)
                        )
                        val partners = shapes.filter { it.id != selectedShape?.id }
                        if (selectedShape == null || partners.isEmpty()) {
                            Text(
                                text = "Mindestens 2 Teile in der Szene nötig (z. B. Grundkörper + schräger Cut/Zylinder).",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF94A3B8)
                            )
                        } else {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                partners.forEach { p ->
                                    FilterChip(
                                        selected = p.id == csgPartnerId,
                                        onClick = { csgPartnerId = p.id },
                                        label = { Text("B: ${p.label.take(14)}", style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                            val partner = partners.firstOrNull { it.id == csgPartnerId } ?: partners.first()
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = {
                                        statusBanner = onRunCsgBoolean(selectedShape, partner, com.example.data.CadCsgOp.SUBTRACT)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f).testTag("cad_csg_subtract_btn")
                                ) { Text("A − B Cut", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold) }

                                Button(
                                    onClick = {
                                        statusBanner = onRunCsgBoolean(selectedShape, partner, com.example.data.CadCsgOp.UNION)
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f).testTag("cad_csg_union_btn")
                                ) { Text("A ∪ B", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold) }

                                OutlinedButton(
                                    onClick = {
                                        statusBanner = onRunCsgBoolean(selectedShape, partner, com.example.data.CadCsgOp.INTERSECT)
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f).testTag("cad_csg_intersect_btn")
                                ) { Text("A ∩ B", style = MaterialTheme.typography.labelSmall) }
                            }
                        }

                        // 3) Photo / Hand-Sketch -> 3D CAD Contour Tracer (Low-RAM <=256px)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Foto / Skizze → 3D-Bauteil (1-Maß-Kalibrierung)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF34D399)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            PrecisionScrubSlider(
                                label = "Ziel-Breite",
                                value = photoTargetWidthMm,
                                valueRange = 10f..220f,
                                onValueChange = { photoTargetWidthMm = it },
                                unitSuffix = " mm",
                                modifier = Modifier.weight(1f),
                                testTagName = "cad_photo_width_slider"
                            )
                            PrecisionScrubSlider(
                                label = "Extrusion Z",
                                value = photoDepthMm,
                                valueRange = 1f..60f,
                                onValueChange = { photoDepthMm = it },
                                unitSuffix = " mm",
                                modifier = Modifier.weight(1f),
                                testTagName = "cad_photo_depth_slider"
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = photoInvert,
                                onClick = { photoInvert = !photoInvert },
                                label = { Text(if (photoInvert) "Hell auf Dunkel" else "Dunkel auf Hell", style = MaterialTheme.typography.labelSmall) }
                            )
                            Button(
                                onClick = { onPickPhotoFor3DTrace(photoTargetWidthMm, photoDepthMm, photoInvert) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                modifier = Modifier.weight(1f).testTag("cad_photo_trace_btn")
                            ) {
                                Text("Foto → 3D-Kontur", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }

                        // 4) DIN 3-View Workshop PDF Blueprint
                        OutlinedButton(
                            onClick = {
                                onExportBlueprintPdf()
                                statusBanner = "PDF-Bauplan exportiert"
                            },
                            modifier = Modifier.fillMaxWidth().testTag("cad_export_pdf_blueprint_btn")
                        ) {
                            Text("DIN 3-Tafel Werkstatt-Bauplan als PDF exportieren", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }

                        // 5) Assembly Exploded View, Joint Motion & Collision Check
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Baugruppe · Explosion · Gelenk-Animation · Kollision",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFF59E0B)
                        )
                        PrecisionScrubSlider(
                            label = "Explosions-Ansicht",
                            value = explodeFactor * 100f,
                            valueRange = 0f..100f,
                            onValueChange = { onExplodeFactorChange((it / 100f).coerceIn(0f, 1f)) },
                            unitSuffix = " %",
                            decimals = 0,
                            accentColor = Color(0xFFF59E0B),
                            testTagName = "cad_explode_slider"
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            com.example.data.CadAssemblyMotionMode.entries.forEach { m ->
                                FilterChip(
                                    selected = motionMode == m,
                                    onClick = { onMotionModeChange(m) },
                                    label = { Text(m.label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onToggleCollisionCheck,
                            modifier = Modifier.fillMaxWidth().testTag("cad_collision_check_btn")
                        ) {
                            val colTxt = when {
                                collisionReport == null -> "Kollisionsprüfung starten (0 RAM-Overhead)"
                                collisionReport.pairs.isEmpty() -> "Kollision: OK — 0 Überschneidungen (Aus)"
                                else -> "⚠ ${collisionReport.pairs.size} Kollision(en) markiert — Ausblenden"
                            }
                            Text(
                                text = colTxt,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (collisionReport != null && collisionReport.pairs.isNotEmpty()) Color(0xFFF472B6) else Color(0xFFE2E8F0)
                            )
                        }
                        if (collisionReport != null && collisionReport.pairs.isNotEmpty()) {
                            collisionReport.pairs.take(3).forEach { pair ->
                                Text(
                                    text = "• ${pair.shapeALabel} ↔ ${pair.shapeBLabel} (~${CadShapeEngine.formatMm(pair.overlapVolumeMm3)} mm³)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = Color(0xFFF472B6)
                                )
                            }
                        }

                        // 6) Layer-by-Layer Slicing Preview (0-RAM non-destructive Z-clip)
                        Spacer(Modifier.height(2.dp))
                        val layerCaption = if (layerPreviewInfo != null && layerPreviewInfo.active) {
                            "Schicht ${layerPreviewInfo.currentLayer}/${layerPreviewInfo.totalLayers} (Z = ${CadShapeEngine.formatMm(layerPreviewInfo.currentZMm)} mm)"
                        } else {
                            "Schicht-Vorschau (100% = Komplettes Modell)"
                        }
                        Text(
                            text = layerCaption,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF38BDF8)
                        )
                        PrecisionScrubSlider(
                            label = "Slicer-Schicht",
                            value = layerSliceFraction * 100f,
                            valueRange = 5f..100f,
                            onValueChange = { onLayerSliceChange((it / 100f).coerceIn(0.05f, 1f)) },
                            unitSuffix = " %",
                            decimals = 0,
                            accentColor = Color(0xFF38BDF8),
                            testTagName = "cad_layer_slice_slider"
                        )

                        // 7) ISO / 3D-Print Tolerance & Fit Clearance Assistant
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Passungs- & Toleranz-Assistent (0,01 mm Spiel)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF34D399)
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            com.example.data.CadTolerancePreset.entries.forEach { preset ->
                                OutlinedButton(
                                    onClick = {
                                        val sel = selectedShape
                                        if (sel != null) {
                                            val fitted = com.example.data.CadManufacturingToolsEngine.applyFitTolerance(sel, preset)
                                            onReplaceSelectedShape(fitted, "Passung ${preset.label} angewendet")
                                            statusBanner = "${preset.label}: ${CadShapeEngine.formatMm(fitted.widthMm)}×${CadShapeEngine.formatMm(fitted.heightMm)} mm"
                                        } else {
                                            statusBanner = "Bitte erst Bohrung oder Bauteil auswählen"
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("cad_tolerance_${preset.name.lowercase()}")
                                ) {
                                    Text(preset.label, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }

                        // 8) 3D Text Emboss / Engrave on object face or active tilted sketch plane
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "3D-Text prägen / gravieren (echte 3D-Geometrie)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFBBF24)
                        )
                        androidx.compose.material3.OutlinedTextField(
                            value = embossText,
                            onValueChange = { embossText = it.take(12) },
                            label = { Text("Text (max. 12 Zeichen, z. B. V1.0, M4)", style = MaterialTheme.typography.labelSmall) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("cad_emboss_text_input")
                        )
                        PrecisionScrubSlider(
                            label = "Schrifthöhe",
                            value = embossHeightMm,
                            valueRange = 4f..24f,
                            onValueChange = { embossHeightMm = it },
                            unitSuffix = " mm",
                            accentColor = Color(0xFFFBBF24),
                            testTagName = "cad_emboss_height_slider"
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = !embossIsCut,
                                onClick = { embossIsCut = false },
                                label = { Text("Prägen (+)", style = MaterialTheme.typography.labelSmall) }
                            )
                            FilterChip(
                                selected = embossIsCut,
                                onClick = { embossIsCut = true },
                                label = { Text("Gravieren (−)", style = MaterialTheme.typography.labelSmall) }
                            )
                            Button(
                                onClick = {
                                    val strokes = com.example.data.CadManufacturingToolsEngine.create3DEmbossedTextShapes(
                                        rawText = embossText,
                                        hostShape = selectedShape,
                                        activePlane = activePlane,
                                        letterHeightMm = embossHeightMm,
                                        reliefDepthMm = 1.6f,
                                        isEngraveCut = embossIsCut
                                    )
                                    if (strokes.isNotEmpty()) {
                                        onAddShapes(strokes, "3D-Text „$embossText“ erzeugt")
                                        statusBanner = "${if (embossIsCut) "Gravur" else "Prägung"} „${embossText.uppercase()}“ (${strokes.size} Segmente)"
                                    }
                                },
                                modifier = Modifier.weight(1f).testTag("cad_emboss_apply_btn")
                            ) {
                                Text("3D-Text einfügen", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
