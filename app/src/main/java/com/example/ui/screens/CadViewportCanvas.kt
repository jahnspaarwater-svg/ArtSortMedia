package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.Rect as AndroidRect
import android.graphics.RectF
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.CadCornerStyle
import com.example.data.CadExtrusionSlice
import com.example.data.CadPoint2D
import com.example.data.CadPoint3D
import com.example.data.CadRing3D
import com.example.data.CadShapeEngine
import com.example.data.CadShapeItem
import com.example.data.CadShapeType
import com.example.data.CadSketchPlane
import com.example.data.CadTextureWrapMode
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

enum class CadDimAxis(val label: String, val colorHex: Long) {
    WIDTH_X("Breite X", 0xFF38BDF8L),
    HEIGHT_Y("Tiefe Y", 0xFF34D399L),
    DEPTH_Z("Extrusion Z", 0xFFFBBF24L),
    CORNER("Ecke R/C", 0xFFA78BFAL)
}

enum class CadClipAxis(val label: String) {
    OFF("Aus"),
    X("Schnitt X"),
    Y("Schnitt Y"),
    Z("Schnitt Z")
}

@Composable
fun CadViewportSection(
    shapes: List<CadShapeItem>,
    gridSnapStep: Float,
    snapEnabled: Boolean,
    scaleUnitSymbol: String,
    textureBitmaps: Map<String, Bitmap>,
    selectedShape: CadShapeItem?,
    view3D: Boolean,
    showDimensions: Boolean,
    active3DDimAxis: CadDimAxis?,
    activeTool: CadActiveTool = CadActiveTool.SELECT,
    lineDraftStart: CadPoint2D? = null,
    sketchModeActive: Boolean,
    sketchDraftPoints: List<CadPoint2D>,
    caliperModeActive: Boolean = false,
    caliperPoints: List<CadPoint2D> = emptyList(),
    pxPerMm: Float,
    orbitYawDeg: Float,
    orbitPitchDeg: Float,
    modifier: Modifier = Modifier,
    onSelectShape: (String) -> Unit,
    onUpdateShapes: (List<CadShapeItem>) -> Unit,
    onAddSketchPoint: (CadPoint2D) -> Unit,
    onAddCaliperPoint: (CadPoint2D) -> Unit = {},
    onPlacePoint: (CadPoint2D) -> Unit = {},
    onTapLinePoint: (CadPoint2D) -> Unit = {},
    onFinishSketch: () -> Unit,
    onCancelSketch: () -> Unit,
    onToggleShowDimensions: () -> Unit,
    onSelect3DDimAxis: (CadDimAxis?) -> Unit,
    onAdjustSelectedAxis: (CadDimAxis, Float) -> Unit,
    onRequestExactInput: (CadDimAxis) -> Unit,
    onDiveIntoShapeSubWorld: (CadShapeItem) -> Unit,
    onZoomChange: (Float) -> Unit,
    onOrbitChange: (Float, Float) -> Unit,
    onToggleView3D: (Boolean) -> Unit = {},
    onCycleGridSnap: () -> Unit = {},
    onOpen3DLibrary: () -> Unit = {},
    onOpenGestureHelp: () -> Unit = {},
    onPieAction: (CadPieAction) -> Unit = {},
    onDuplicateShape: (CadShapeItem) -> Unit = {},
    onDeleteShape: (CadShapeItem) -> Unit = {},
    clipAxis: CadClipAxis = CadClipAxis.OFF,
    clipPositionMm: Float = 0f,
    highlightThinWalls: Boolean = false,
    onScaleSelectedToCaliper: ((measuredDistMm: Float) -> Unit)? = null,
    overhangShapeIds: Set<String> = emptySet(),
    showPrintBedMm: Pair<Float, Float>? = null,
    ghostSnapshotShapes: List<CadShapeItem> = emptyList(),
    onTwoFingerDoubleTap: (() -> Unit)? = null,
    activeSketchPlane: CadSketchPlane? = null,
    showSketchPlaneGrid: Boolean = true,
    highlightedEdgePath3D: List<CadPoint3D> = emptyList(),
    highlightedEdgeClosed: Boolean = false,
    show3DGizmo: Boolean = true,
    edgePickModeActive: Boolean = false,
    onPick3DEdge: ((com.example.data.CadObjectEdgeKind) -> Unit)? = null,
    collidingShapeIds: Set<String> = emptySet()
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF06101E))
    ) {
        val density = LocalDensity.current
        val haptic = LocalHapticFeedback.current
        val runtimeCfg = com.example.ui.components.LocalStudioRuntimeConfig.current
        val viewportWidthPx = with(density) { maxWidth.toPx() }
        val viewportHeightPx = with(density) { maxHeight.toPx() }

        var panOffsetPx by remember { mutableStateOf(Offset.Zero) }
        var gestureHudText by remember { mutableStateOf<String?>(null) }
        var longPressMenuShapeId by remember { mutableStateOf<String?>(null) }
        var pieMenuAnchorPx by remember { mutableStateOf<Offset?>(null) }
        var isViewportInteracting by remember { mutableStateOf(false) }

        val scratchPath2D = remember { Path() }
        val scratchBottomPath3D = remember { Path() }
        val scratchTopPath3D = remember { Path() }
        val scratchWallPath3D = remember { Path() }
        val scratchAndroidClipPath3D = remember { AndroidPath() }
        val scratchBitmapPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
        val scratchPolyMatrix = remember { Matrix() }
        val scratchRectF = remember { RectF() }
        val geometryCache = remember { CadAdaptiveGeometryCache() }

        LaunchedEffect(shapes) {
            geometryCache.pruneUnused(shapes)
        }

        LaunchedEffect(gestureHudText) {
            if (gestureHudText != null) {
                delay(1600L)
                gestureHudText = null
            }
        }
        LaunchedEffect(selectedShape?.id) {
            if (longPressMenuShapeId != null && longPressMenuShapeId != selectedShape?.id) {
                longPressMenuShapeId = null
            }
        }

        val latestShapes by rememberUpdatedState(shapes)
        val latestGridSnap by rememberUpdatedState(gridSnapStep)
        val latestSnapEnabled by rememberUpdatedState(snapEnabled)
        val latestSelectedId by rememberUpdatedState(selectedShape?.id)
        val latestPxPerMm by rememberUpdatedState(pxPerMm)
        val latestActiveTool by rememberUpdatedState(activeTool)
        val latestSketchActive by rememberUpdatedState(sketchModeActive)
        val latestCaliperActive by rememberUpdatedState(caliperModeActive)
        val latestYaw by rememberUpdatedState(orbitYawDeg)
        val latestPitch by rememberUpdatedState(orbitPitchDeg)
        val latestPan by rememberUpdatedState(panOffsetPx)
        val latestRuntimeCfg by rememberUpdatedState(runtimeCfg)
        val latestShowGizmo by rememberUpdatedState(show3DGizmo)
        val latestEdgePickActive by rememberUpdatedState(edgePickModeActive)
        val latestOnPickEdge by rememberUpdatedState(onPick3DEdge)

        val useFastLod = runtimeCfg.perfEcoRenderMode || (runtimeCfg.perfLodDuringDrag && isViewportInteracting)

        val solidCount = remember(shapes) { shapes.count { it.type != CadShapeType.HOLE } }
        val canBooleanUnion = selectedShape != null && selectedShape.type != CadShapeType.HOLE && solidCount >= 2

        if (!view3D) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        var lastTapTimeMs = 0L
                        var lastTapPos = Offset.Zero
                        awaitEachGesture {
                            val firstDown = awaitFirstDown(requireUnconsumed = false)
                            val downPos = firstDown.position
                            val downTime = System.currentTimeMillis()
                            val slop = viewConfiguration.touchSlop
                            val longPressMs = 420L

                            // 0 = pending, 1 = 1-finger drag shape, 2 = 1-finger pan canvas, 3 = 2-finger transform, 4 = long-pressed
                            var mode = 0
                            var maxPointerCount = 1
                            var twoFingerDownTimeMs = 0L
                            var twoFingerCentroidDown = Offset.Zero
                            var twoFingerAccumZoom = 1f
                            var twoFingerAccumRot = 0f
                            var twoFingerRotStartDeg: Float? = null
                            var activeDragId: String? = null
                            var startMmX = 0f
                            var startMmY = 0f
                            var dragAccumX = 0f
                            var dragAccumY = 0f

                            fun hitShape2D(pos: Offset): CadShapeItem? {
                                val cx = size.width / 2f + latestPan.x
                                val cy = size.height / 2f + latestPan.y
                                val mmX = (pos.x - cx) / latestPxPerMm
                                val mmY = (pos.y - cy) / latestPxPerMm
                                return latestShapes.lastOrNull { sh ->
                                    hypot(mmX - sh.xMm, mmY - sh.yMm) <= (maxOf(sh.widthMm, sh.heightMm) * 0.68f).coerceAtLeast(10f)
                                }
                            }

                            try {
                            while (true) {
                                val elapsed = System.currentTimeMillis() - downTime
                                val event = if (mode == 0 && maxPointerCount == 1 && elapsed < longPressMs) {
                                    withTimeoutOrNull(longPressMs - elapsed) { awaitPointerEvent() }
                                } else {
                                    awaitPointerEvent()
                                }

                                if (event == null) {
                                    // Long Press triggered (1 finger held still for 420ms)
                                    mode = 4
                                    if (latestRuntimeCfg.hapticFeedbackEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    val hit = hitShape2D(downPos)
                                    if (hit != null) {
                                        onSelectShape(hit.id)
                                        longPressMenuShapeId = hit.id
                                        gestureHudText = "Langdruck: Schnellmenü für ${hit.label}"
                                    } else {
                                        longPressMenuShapeId = null
                                        panOffsetPx = Offset.Zero
                                        onZoomChange(4.2f)
                                        gestureHudText = "Langdruck: Ansicht zentriert (100%)"
                                    }
                                    continue
                                }

                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) break

                                if (pressed.size >= 2) {
                                    val centroid = Offset(
                                        pressed.map { it.position.x }.average().toFloat(),
                                        pressed.map { it.position.y }.average().toFloat()
                                    )
                                    if (maxPointerCount < 2) {
                                        maxPointerCount = 2
                                        twoFingerDownTimeMs = System.currentTimeMillis()
                                        twoFingerCentroidDown = centroid
                                        twoFingerAccumZoom = 1f
                                        twoFingerAccumRot = 0f
                                        twoFingerRotStartDeg = latestSelectedId?.let { sid ->
                                            latestShapes.firstOrNull { it.id == sid }?.rotationDeg
                                        }
                                    }
                                    val zoomDelta = event.calculateZoom()
                                    val rotDelta = event.calculateRotation()
                                    val panDelta = event.calculatePan()
                                    twoFingerAccumZoom *= zoomDelta
                                    twoFingerAccumRot += rotDelta

                                    val centroidDist = (centroid - twoFingerCentroidDown).getDistance()
                                    if (mode != 3 && (centroidDist > slop * 0.85f || abs(twoFingerAccumZoom - 1f) > 0.045f || abs(twoFingerAccumRot) > 4.5f)) {
                                        mode = 3
                                        isViewportInteracting = true
                                        longPressMenuShapeId = null
                                    }

                                    if (mode == 3) {
                                        if (abs(zoomDelta - 1f) > 0.005f) {
                                            val nextZoom = (latestPxPerMm * zoomDelta).coerceIn(1.5f, 18f)
                                            onZoomChange(nextZoom)
                                            gestureHudText = "2-Finger Zoom: ${(nextZoom / 4.2f * 100f).roundToInt()}%"
                                        }
                                        if (panDelta.getDistance() > 0.5f) {
                                            panOffsetPx = Offset(
                                                (latestPan.x + panDelta.x).coerceIn(-600f, 600f),
                                                (latestPan.y + panDelta.y).coerceIn(-600f, 600f)
                                            )
                                            if (abs(zoomDelta - 1f) <= 0.01f && abs(rotDelta) <= 0.6f) {
                                                gestureHudText = "2-Finger Plan scrollen"
                                            }
                                        }
                                        if (abs(rotDelta) > 0.45f) {
                                            val selId = latestSelectedId
                                            if (selId != null) {
                                                val sel = latestShapes.firstOrNull { it.id == selId }
                                                if (sel != null) {
                                                    val baseDeg = twoFingerRotStartDeg ?: sel.rotationDeg
                                                    val snapStep = latestRuntimeCfg.cadAngleSnapDeg
                                                    val rawDeg = ((baseDeg + twoFingerAccumRot) % 360f + 360f) % 360f
                                                    val cleanDeg = snapCadAngleDeg(rawDeg, snapStep)
                                                    if (cleanDeg != sel.rotationDeg) {
                                                        onUpdateShapes(latestShapes.map { if (it.id == selId) it.copy(rotationDeg = cleanDeg) else it })
                                                    }
                                                    gestureHudText = "2-Finger Drehen (Snap ${formatCadAngle(snapStep)}): ${formatCadAngle(cleanDeg)}"
                                                }
                                            }
                                        }
                                    }
                                    event.changes.forEach { it.consume() }
                                } else {
                                    val ch = pressed.first()
                                    if (maxPointerCount >= 2 || mode == 3 || mode == 4) {
                                        // Stay locked until all fingers lift so releasing 1 finger from pinch/2-finger-tap doesn't drag
                                        ch.consume()
                                    } else {
                                        val delta = ch.positionChange()
                                        if (mode == 0) {
                                            if ((ch.position - downPos).getDistance() > slop) {
                                                longPressMenuShapeId = null
                                                val canDragShape = latestActiveTool == CadActiveTool.SELECT && !latestSketchActive && !latestCaliperActive
                                                val hit = if (canDragShape) hitShape2D(downPos) else null
                                                if (hit != null) {
                                                    mode = 1
                                                    isViewportInteracting = true
                                                    activeDragId = hit.id
                                                    onSelectShape(hit.id)
                                                    startMmX = hit.xMm
                                                    startMmY = hit.yMm
                                                    dragAccumX = 0f
                                                    dragAccumY = 0f
                                                } else {
                                                    mode = 2
                                                    isViewportInteracting = true
                                                }
                                            }
                                        }
                                        if (mode == 1) {
                                            val id = activeDragId
                                            if (id != null) {
                                                ch.consume()
                                                dragAccumX += delta.x / latestPxPerMm
                                                dragAccumY += delta.y / latestPxPerMm
                                                val nx = CadShapeEngine.snapValue(startMmX + dragAccumX, latestGridSnap, latestSnapEnabled)
                                                    .coerceIn(-180f, 180f)
                                                val ny = CadShapeEngine.snapValue(startMmY + dragAccumY, latestGridSnap, latestSnapEnabled)
                                                    .coerceIn(-180f, 180f)
                                                onUpdateShapes(
                                                    latestShapes.map { if (it.id == id) it.copy(xMm = nx, yMm = ny) else it }
                                                )
                                                gestureHudText = "1-Finger Position: X ${CadShapeEngine.formatMm(nx)} · Y ${CadShapeEngine.formatMm(ny)}"
                                            }
                                        } else if (mode == 2) {
                                            ch.consume()
                                            panOffsetPx = Offset(
                                                (latestPan.x + delta.x).coerceIn(-600f, 600f),
                                                (latestPan.y + delta.y).coerceIn(-600f, 600f)
                                            )
                                            gestureHudText = "1-Finger Plan verschieben"
                                        }
                                    }
                                }
                            }
                            } finally {
                                isViewportInteracting = false
                            }

                            // 2-Finger Short Tap -> Open Radial Pie Menu right under the fingers!
                            if (latestRuntimeCfg.pieMenuEnabled && maxPointerCount >= 2 && mode != 3 && (System.currentTimeMillis() - twoFingerDownTimeMs) <= latestRuntimeCfg.twoFingerTapWindowMs.toLong()) {
                                if (latestRuntimeCfg.hapticFeedbackEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                longPressMenuShapeId = null
                                pieMenuAnchorPx = twoFingerCentroidDown
                                gestureHudText = "2-Finger Tipp: Pi-Menü"
                            } else if (maxPointerCount == 1 && mode == 0) {
                                val now = System.currentTimeMillis()
                                val isDouble = (now - lastTapTimeMs) <= 280L && (downPos - lastTapPos).getDistance() <= 64f
                                val cx = size.width / 2f + latestPan.x
                                val cy = size.height / 2f + latestPan.y
                                val tapMmX = (downPos.x - cx) / latestPxPerMm
                                val tapMmY = (downPos.y - cy) / latestPxPerMm
                                val sx = CadShapeEngine.snapValue(tapMmX, latestGridSnap, latestSnapEnabled)
                                val sy = CadShapeEngine.snapValue(tapMmY, latestGridSnap, latestSnapEnabled)

                                when {
                                    latestCaliperActive || latestActiveTool == CadActiveTool.CALIPER -> {
                                        onAddCaliperPoint(CadPoint2D(sx, sy))
                                        lastTapTimeMs = 0L
                                    }
                                    latestSketchActive || latestActiveTool == CadActiveTool.SKETCH -> {
                                        onAddSketchPoint(CadPoint2D(sx, sy))
                                        lastTapTimeMs = 0L
                                    }
                                    latestActiveTool == CadActiveTool.POINT -> {
                                        onPlacePoint(CadPoint2D(sx, sy))
                                        gestureHudText = "Punkt gesetzt (${CadShapeEngine.formatMm(sx)}, ${CadShapeEngine.formatMm(sy)})"
                                        lastTapTimeMs = 0L
                                    }
                                    latestActiveTool == CadActiveTool.LINE -> {
                                        onTapLinePoint(CadPoint2D(sx, sy))
                                        gestureHudText = "Linien-Punkt (${CadShapeEngine.formatMm(sx)}, ${CadShapeEngine.formatMm(sy)})"
                                        lastTapTimeMs = 0L
                                    }
                                    isDouble -> {
                                        lastTapTimeMs = 0L
                                        longPressMenuShapeId = null
                                        val hit = hitShape2D(downPos)
                                        if (hit != null) {
                                            onSelectShape(hit.id)
                                            onToggleView3D(true)
                                            gestureHudText = "Doppeltipp: 3D-Ansicht für ${hit.label}"
                                        } else {
                                            panOffsetPx = Offset.Zero
                                            onZoomChange(4.2f)
                                            gestureHudText = "Doppeltipp: Ansicht 100% zentriert"
                                        }
                                    }
                                    else -> {
                                        lastTapTimeMs = now
                                        lastTapPos = downPos
                                        longPressMenuShapeId = null
                                        val hit = hitShape2D(downPos)
                                        if (hit != null) onSelectShape(hit.id)
                                    }
                                }
                            }
                        }
                    }
                    .graphicsLayer {}
                    .testTag("cad_2d_canvas")
            ) {
                drawBlueprint2D(
                    shapes = shapes,
                    textureBitmaps = textureBitmaps,
                    selectedShapeId = selectedShape?.id,
                    showDimensions = showDimensions,
                    sketchDraftPoints = if (sketchModeActive) sketchDraftPoints else emptyList(),
                    pxPerMm = pxPerMm,
                    panOffsetPx = panOffsetPx,
                    useFastLod = useFastLod,
                    scratchPath = scratchPath2D,
                    geometryCache = geometryCache,
                    bitmapPaint = scratchBitmapPaint,
                    scratchRectF = scratchRectF
                )
                // Active Line Tool Draft Start Marker
                if (activeTool == CadActiveTool.LINE && lineDraftStart != null) {
                    val cx = size.width / 2f + panOffsetPx.x
                    val cy = size.height / 2f + panOffsetPx.y
                    val lp = Offset(cx + lineDraftStart.x * pxPerMm, cy + lineDraftStart.y * pxPerMm)
                    drawCircle(Color(0xFF38BDF8).copy(alpha = 0.25f), 18f, lp)
                    drawCircle(Color(0xFF38BDF8), 7.5f, lp)
                }
                // 2-Point Caliper (Messschieber) Measurement Line Overlay
                if (caliperPoints.isNotEmpty()) {
                    val cx = size.width / 2f + panOffsetPx.x
                    val cy = size.height / 2f + panOffsetPx.y
                    val p1 = Offset(cx + caliperPoints[0].x * pxPerMm, cy + caliperPoints[0].y * pxPerMm)
                    drawCircle(Color(0xFF22D3EE), 7f, p1)
                    if (caliperPoints.size >= 2) {
                        val p2 = Offset(cx + caliperPoints[1].x * pxPerMm, cy + caliperPoints[1].y * pxPerMm)
                        drawCircle(Color(0xFF22D3EE), 7f, p2)
                        drawLine(
                            color = Color(0xFF22D3EE),
                            start = p1,
                            end = p2,
                            strokeWidth = 3.2f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                        )
                    }
                }
                // Print-Bed Outline (2D Top-Down)
                if (showPrintBedMm != null) {
                    val cx = size.width / 2f + panOffsetPx.x
                    val cy = size.height / 2f + panOffsetPx.y
                    val bw = showPrintBedMm.first * pxPerMm
                    val bd = showPrintBedMm.second * pxPerMm
                    drawRect(
                        color = Color(0xFF10B981).copy(alpha = 0.72f),
                        topLeft = Offset(cx - bw * 0.5f, cy - bd * 0.5f),
                        size = androidx.compose.ui.geometry.Size(bw, bd),
                        style = Stroke(width = 2.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 6f)))
                    )
                }
                // Snapshot Ghost Overlay (2D Comparison)
                if (ghostSnapshotShapes.isNotEmpty()) {
                    val cx = size.width / 2f + panOffsetPx.x
                    val cy = size.height / 2f + panOffsetPx.y
                    ghostSnapshotShapes.forEach { g ->
                        val poly = CadShapeEngine.buildExtrusionSlices(g, circleSegments = 16).firstOrNull()?.worldPolygon.orEmpty()
                        if (poly.size >= 3) {
                            scratchPath2D.reset()
                            poly.forEachIndexed { idx, pt ->
                                val sx = cx + pt.x * pxPerMm
                                val sy = cy + pt.y * pxPerMm
                                if (idx == 0) scratchPath2D.moveTo(sx, sy) else scratchPath2D.lineTo(sx, sy)
                            }
                            scratchPath2D.close()
                            drawPath(scratchPath2D, Color(0xFF22D3EE).copy(alpha = 0.12f), style = Fill)
                            drawPath(
                                scratchPath2D,
                                Color(0xFF22D3EE).copy(alpha = 0.78f),
                                style = Stroke(width = 1.8f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 5f)))
                            )
                        }
                    }
                }
            }
            // Caliper Readout Pill + 1-Tap Scale-to-Target
            if (caliperModeActive) {
                val measuredDist = if (caliperPoints.size >= 2) {
                    hypot(caliperPoints[1].x - caliperPoints[0].x, caliperPoints[1].y - caliperPoints[0].y)
                } else 0f
                val calText = if (caliperPoints.size >= 2) {
                    val dx = kotlin.math.abs(caliperPoints[1].x - caliperPoints[0].x)
                    val dy = kotlin.math.abs(caliperPoints[1].y - caliperPoints[0].y)
                    val angleDeg = ((Math.toDegrees(
                        kotlin.math.atan2(
                            (caliperPoints[1].y - caliperPoints[0].y).toDouble(),
                            (caliperPoints[1].x - caliperPoints[0].x).toDouble()
                        )
                    ).toFloat()) % 360f + 360f) % 360f
                    "Messschieber: ${CadShapeEngine.formatMm(measuredDist)} $scaleUnitSymbol · ${formatCadAngle(angleDeg)} (ΔX ${CadShapeEngine.formatMm(dx)} · ΔY ${CadShapeEngine.formatMm(dy)})"
                } else if (caliperPoints.size == 1) {
                    "Punkt 1 gesetzt — 2. Punkt antippen…"
                } else {
                    "Messschieber aktiv: 2 Punkte im Plan antippen"
                }
                Column(
                    modifier = Modifier.align(Alignment.TopStart).padding(start = 8.dp, top = 38.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF0A2033).copy(alpha = 0.94f),
                        border = BorderStroke(1.dp, Color(0xFF22D3EE))
                    ) {
                        Text(
                            text = calText,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF22D3EE),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    if (caliperPoints.size >= 2 && measuredDist > 0.05f && selectedShape != null && onScaleSelectedToCaliper != null) {
                        Surface(
                            onClick = { onScaleSelectedToCaliper(measuredDist) },
                            shape = RoundedCornerShape(9.dp),
                            color = Color(0xFF064E3B).copy(alpha = 0.95f),
                            border = BorderStroke(1.dp, Color(0xFF34D399)),
                            modifier = Modifier.testTag("cad_caliper_scale_target_btn")
                        ) {
                            Text(
                                text = "Auf Zielmaß skalieren (${selectedShape.label})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFA7F3D0),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        } else {
            val scale3D = pxPerMm * 0.92f
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        var lastTapTimeMs = 0L
                        var lastTapPos = Offset.Zero
                        var lastTwoFingerTapMs = 0L
                        awaitEachGesture {
                            val firstDown = awaitFirstDown(requireUnconsumed = false)
                            val downPos = firstDown.position
                            val downTime = System.currentTimeMillis()
                            val slop = viewConfiguration.touchSlop
                            val longPressMs = 420L

                            // 0 = pending, 1 = 1-finger 3D orbit, 3 = 2-finger transform, 4 = long-pressed, 5 = 3D Gizmo drag
                            var mode = 0
                            var activeGizmoAxis = 0 // 1=X, 2=Y, 3=Z-PushPull, 4=Rotate
                            var gizmoShapeId: String? = null
                            var gizmoStartVal = 0f
                            var gizmoDragAccum = 0f
                            var maxPointerCount = 1
                            var twoFingerDownTimeMs = 0L
                            var twoFingerCentroidDown = Offset.Zero
                            var twoFingerAccumZoom = 1f
                            var twoFingerAccumRot = 0f
                            var twoFingerRotStartDeg: Float? = null

                            fun makeProj3D() = CadIsoProjector(
                                cx = size.width / 2f + latestPan.x,
                                cy = size.height / 2f + 24f + latestPan.y,
                                pxPerMm = latestPxPerMm * 0.92f,
                                yawDeg = latestYaw,
                                pitchDeg = latestPitch
                            )

                            fun hitShape3D(pos: Offset): CadShapeItem? {
                                val proj = makeProj3D()
                                return latestShapes.lastOrNull { sh ->
                                    val zMid = sh.zOffsetMm + CadShapeEngine.effectiveExtrudeDepth(sh) * 0.5f
                                    val center = proj.project(sh.xMm, sh.yMm, zMid)
                                    val hitRadius = (maxOf(sh.widthMm, sh.heightMm) * 0.52f * latestPxPerMm * 0.92f).coerceIn(26f, 160f)
                                    hypot(pos.x - center.x, pos.y - center.y) <= hitRadius
                                }
                            }

                            // Check immediate 3D Gizmo handle hit on selected object
                            if (latestShowGizmo && !latestEdgePickActive) {
                                val sel = latestSelectedId?.let { sid -> latestShapes.firstOrNull { it.id == sid } }
                                if (sel != null) {
                                    val proj = makeProj3D()
                                    val zTop = sel.zOffsetMm + CadShapeEngine.effectiveExtrudeDepth(sel)
                                    val zMid = sel.zOffsetMm + CadShapeEngine.effectiveExtrudeDepth(sel) * 0.5f
                                    val armLen = (maxOf(sel.widthMm, sel.heightMm) * 0.5f + 14f).coerceIn(18f, 46f)
                                    val hX = proj.project(sel.xMm + armLen, sel.yMm, zMid)
                                    val hY = proj.project(sel.xMm, sel.yMm + armLen, zMid)
                                    val hZ = proj.project(sel.xMm, sel.yMm, zTop + 14f)
                                    val hR = proj.project(sel.xMm - armLen * 0.85f, sel.yMm + armLen * 0.65f, zTop)
                                    val hitTol = 34f
                                    val pickedAxis = when {
                                        hypot(downPos.x - hZ.x, downPos.y - hZ.y) <= hitTol -> 3
                                        hypot(downPos.x - hX.x, downPos.y - hX.y) <= hitTol -> 1
                                        hypot(downPos.x - hY.x, downPos.y - hY.y) <= hitTol -> 2
                                        hypot(downPos.x - hR.x, downPos.y - hR.y) <= hitTol -> 4
                                        else -> 0
                                    }
                                    if (pickedAxis != 0) {
                                        mode = 5
                                        activeGizmoAxis = pickedAxis
                                        gizmoShapeId = sel.id
                                        isViewportInteracting = true
                                        gizmoStartVal = when (pickedAxis) {
                                            1 -> sel.xMm
                                            2 -> sel.yMm
                                            3 -> sel.depthMm
                                            else -> sel.rotationDeg
                                        }
                                        if (latestRuntimeCfg.hapticFeedbackEnabled) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                }
                            }

                            try {
                            while (true) {
                                val elapsed = System.currentTimeMillis() - downTime
                                val event = if (mode == 0 && maxPointerCount == 1 && elapsed < longPressMs) {
                                    withTimeoutOrNull(longPressMs - elapsed) { awaitPointerEvent() }
                                } else {
                                    awaitPointerEvent()
                                }

                                if (event == null) {
                                    mode = 4
                                    if (latestRuntimeCfg.hapticFeedbackEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    val hit = hitShape3D(downPos)
                                    if (hit != null) {
                                        onSelectShape(hit.id)
                                        longPressMenuShapeId = hit.id
                                        gestureHudText = "Langdruck: Schnellmenü für ${hit.label}"
                                    } else {
                                        longPressMenuShapeId = null
                                        panOffsetPx = Offset.Zero
                                        onOrbitChange(36f, 30f)
                                        onZoomChange(4.2f)
                                        gestureHudText = "Langdruck: 3D-Kamera zurückgesetzt"
                                    }
                                    continue
                                }

                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) break

                                if (pressed.size >= 2) {
                                    val centroid = Offset(
                                        pressed.map { it.position.x }.average().toFloat(),
                                        pressed.map { it.position.y }.average().toFloat()
                                    )
                                    if (maxPointerCount < 2) {
                                        maxPointerCount = 2
                                        twoFingerDownTimeMs = System.currentTimeMillis()
                                        twoFingerCentroidDown = centroid
                                        twoFingerAccumZoom = 1f
                                        twoFingerAccumRot = 0f
                                        twoFingerRotStartDeg = latestSelectedId?.let { sid ->
                                            latestShapes.firstOrNull { it.id == sid }?.rotationDeg
                                        }
                                    }
                                    val zoomDelta = event.calculateZoom()
                                    val rotDelta = event.calculateRotation()
                                    val panDelta = event.calculatePan()
                                    twoFingerAccumZoom *= zoomDelta
                                    twoFingerAccumRot += rotDelta

                                    val centroidDist = (centroid - twoFingerCentroidDown).getDistance()
                                    if (mode != 3 && (centroidDist > slop * 0.85f || abs(twoFingerAccumZoom - 1f) > 0.045f || abs(twoFingerAccumRot) > 4.5f)) {
                                        mode = 3
                                        isViewportInteracting = true
                                        longPressMenuShapeId = null
                                    }

                                    if (mode == 3) {
                                        if (abs(zoomDelta - 1f) > 0.005f) {
                                            val nextZoom = (latestPxPerMm * zoomDelta).coerceIn(1.5f, 18f)
                                            onZoomChange(nextZoom)
                                            gestureHudText = "2-Finger 3D-Zoom: ${(nextZoom / 4.2f * 100f).roundToInt()}%"
                                        }
                                        if (panDelta.getDistance() > 0.5f) {
                                            panOffsetPx = Offset(
                                                (latestPan.x + panDelta.x).coerceIn(-600f, 600f),
                                                (latestPan.y + panDelta.y).coerceIn(-600f, 600f)
                                            )
                                            if (abs(zoomDelta - 1f) <= 0.01f && abs(rotDelta) <= 0.6f) {
                                                gestureHudText = "2-Finger Sicht verschieben"
                                            }
                                        }
                                        // 2-Finger Twist rotates the selected 3D OBJECT (snapped to 45° / 22.5° / 0.5°)
                                        if (abs(rotDelta) > 0.45f) {
                                            val selId = latestSelectedId
                                            val sel = selId?.let { id -> latestShapes.firstOrNull { it.id == id } }
                                            if (sel != null) {
                                                val baseDeg = twoFingerRotStartDeg ?: sel.rotationDeg
                                                val snapStep = latestRuntimeCfg.cadAngleSnapDeg
                                                val rawDeg = ((baseDeg + twoFingerAccumRot) % 360f + 360f) % 360f
                                                val cleanDeg = snapCadAngleDeg(rawDeg, snapStep)
                                                if (cleanDeg != sel.rotationDeg) {
                                                    onUpdateShapes(latestShapes.map { if (it.id == sel.id) it.copy(rotationDeg = cleanDeg) else it })
                                                }
                                                gestureHudText = "2-Finger Drehen (Snap ${formatCadAngle(snapStep)}): ${formatCadAngle(cleanDeg)}"
                                            } else {
                                                val nyaw = ((latestYaw + rotDelta) % 360f + 360f) % 360f
                                                onOrbitChange(nyaw, latestPitch)
                                                gestureHudText = "2-Finger Sicht: ${nyaw.roundToInt()}°"
                                            }
                                        }
                                    }
                                    event.changes.forEach { it.consume() }
                                } else {
                                    val ch = pressed.first()
                                    if (maxPointerCount >= 2 || mode == 3 || mode == 4) {
                                        ch.consume()
                                    } else {
                                        val delta = ch.positionChange()
                                        if (mode == 5 && gizmoShapeId != null) {
                                            ch.consume()
                                            val gid = gizmoShapeId!!
                                            val scaleDiv = (latestPxPerMm * 0.92f).coerceAtLeast(1.2f)
                                            when (activeGizmoAxis) {
                                                1 -> {
                                                    gizmoDragAccum += delta.x / scaleDiv
                                                    val nx = CadShapeEngine.snapValue(gizmoStartVal + gizmoDragAccum, latestGridSnap, latestSnapEnabled).coerceIn(-180f, 180f)
                                                    onUpdateShapes(latestShapes.map { if (it.id == gid) it.copy(xMm = nx) else it })
                                                    gestureHudText = "Gizmo X: ${CadShapeEngine.formatMm(nx)} mm"
                                                }
                                                2 -> {
                                                    gizmoDragAccum += delta.y / scaleDiv
                                                    val ny = CadShapeEngine.snapValue(gizmoStartVal + gizmoDragAccum, latestGridSnap, latestSnapEnabled).coerceIn(-180f, 180f)
                                                    onUpdateShapes(latestShapes.map { if (it.id == gid) it.copy(yMm = ny) else it })
                                                    gestureHudText = "Gizmo Y: ${CadShapeEngine.formatMm(ny)} mm"
                                                }
                                                3 -> {
                                                    gizmoDragAccum += -delta.y / scaleDiv
                                                    val nz = CadShapeEngine.snapValue(gizmoStartVal + gizmoDragAccum, latestGridSnap, latestSnapEnabled).coerceIn(0.5f, 180f)
                                                    onUpdateShapes(latestShapes.map { if (it.id == gid) it.copy(depthMm = nz, extruded = true) else it })
                                                    gestureHudText = "Push/Pull Z: ${CadShapeEngine.formatMm(nz)} mm"
                                                }
                                                4 -> {
                                                    gizmoDragAccum += delta.x * 0.55f
                                                    val snapStep = latestRuntimeCfg.cadAngleSnapDeg
                                                    val raw = ((gizmoStartVal + gizmoDragAccum) % 360f + 360f) % 360f
                                                    val clean = snapCadAngleDeg(raw, snapStep)
                                                    onUpdateShapes(latestShapes.map { if (it.id == gid) it.copy(rotationDeg = clean) else it })
                                                    gestureHudText = "Gizmo Drehen: ${formatCadAngle(clean)}"
                                                }
                                            }
                                        } else {
                                            if (mode == 0 && (ch.position - downPos).getDistance() > slop) {
                                                mode = 1
                                                isViewportInteracting = true
                                                longPressMenuShapeId = null
                                            }
                                            if (mode == 1) {
                                                ch.consume()
                                                val nyaw = ((latestYaw + delta.x * 0.45f) % 360f + 360f) % 360f
                                                val npitch = (latestPitch + delta.y * 0.35f).coerceIn(6f, 84f)
                                                onOrbitChange(nyaw, npitch)
                                                gestureHudText = "1-Finger Sicht drehen: ${nyaw.roundToInt()}° / ${npitch.roundToInt()}°"
                                            }
                                        }
                                    }
                                }
                            }
                            } finally {
                                isViewportInteracting = false
                            }

                            // 2-Finger Short Tap -> Pie Menu; 2-Finger Double Tap -> Quick Undo / Reset!
                            if (latestRuntimeCfg.pieMenuEnabled && maxPointerCount >= 2 && mode != 3 && (System.currentTimeMillis() - twoFingerDownTimeMs) <= latestRuntimeCfg.twoFingerTapWindowMs.toLong()) {
                                val now2 = System.currentTimeMillis()
                                if (onTwoFingerDoubleTap != null && (now2 - lastTwoFingerTapMs) <= 460L) {
                                    lastTwoFingerTapMs = 0L
                                    pieMenuAnchorPx = null
                                    if (latestRuntimeCfg.hapticFeedbackEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    onTwoFingerDoubleTap()
                                    gestureHudText = "2-Finger Doppeltipp: Rückgängig"
                                } else {
                                    lastTwoFingerTapMs = now2
                                    if (latestRuntimeCfg.hapticFeedbackEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    longPressMenuShapeId = null
                                    pieMenuAnchorPx = twoFingerCentroidDown
                                    gestureHudText = "2-Finger Tipp: Pi-Menü"
                                }
                            } else if (maxPointerCount == 1 && mode == 0) {
                                val now = System.currentTimeMillis()
                                val isDouble = (now - lastTapTimeMs) <= 280L && (downPos - lastTapPos).getDistance() <= 64f
                                if (isDouble) {
                                    lastTapTimeMs = 0L
                                    longPressMenuShapeId = null
                                    val hit = hitShape3D(downPos)
                                    if (hit != null) {
                                        onSelectShape(hit.id)
                                        onSelect3DDimAxis(CadDimAxis.DEPTH_Z)
                                        gestureHudText = "Doppeltipp: Höhe Z für ${hit.label}"
                                    } else {
                                        panOffsetPx = Offset.Zero
                                        onOrbitChange(36f, 30f)
                                        onZoomChange(4.2f)
                                        gestureHudText = "Doppeltipp: Iso-Kamera 100%"
                                    }
                                } else {
                                    lastTapTimeMs = now
                                    lastTapPos = downPos
                                    longPressMenuShapeId = null
                                    // Direct 3D Edge Picking when Sweep/Cut edge-pick mode is active!
                                    val selForEdge = latestSelectedId?.let { sid -> latestShapes.firstOrNull { it.id == sid } }
                                    if (latestEdgePickActive && selForEdge != null && latestOnPickEdge != null) {
                                        val proj = makeProj3D()
                                        val candidates = listOf(
                                            com.example.data.CadObjectEdgeKind.FRONT_EDGE,
                                            com.example.data.CadObjectEdgeKind.BACK_EDGE,
                                            com.example.data.CadObjectEdgeKind.LEFT_EDGE,
                                            com.example.data.CadObjectEdgeKind.RIGHT_EDGE,
                                            com.example.data.CadObjectEdgeKind.VERTICAL_EDGE,
                                            com.example.data.CadObjectEdgeKind.TOP_PERIMETER
                                        )
                                        var bestKind: com.example.data.CadObjectEdgeKind? = null
                                        var bestDist = 48f
                                        candidates.forEach { ek ->
                                            val pts = com.example.data.CadPlasticityEngine.extractObjectEdgePath(selForEdge, ek).first
                                            val minD = pts.minOfOrNull { p ->
                                                val s = proj.project(p.x, p.y, p.z)
                                                hypot(downPos.x - s.x, downPos.y - s.y)
                                            } ?: Float.POSITIVE_INFINITY
                                            if (minD < bestDist) {
                                                bestDist = minD
                                                bestKind = ek
                                            }
                                        }
                                        if (bestKind != null) {
                                            if (latestRuntimeCfg.hapticFeedbackEnabled) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            latestOnPickEdge!!(bestKind!!)
                                            gestureHudText = "Kante gewählt: ${bestKind!!.label}"
                                        } else {
                                            val hit = hitShape3D(downPos)
                                            if (hit != null) onSelectShape(hit.id)
                                        }
                                    } else {
                                        val hit = hitShape3D(downPos)
                                        if (hit != null) onSelectShape(hit.id)
                                    }
                                }
                            }
                        }
                    }
                    .graphicsLayer {}
                    .testTag("cad_3d_canvas")
            ) {
                drawIsometric3D(
                    shapes = shapes,
                    textureBitmaps = textureBitmaps,
                    selectedShapeId = selectedShape?.id,
                    showDimensions = showDimensions,
                    activeDimAxis = active3DDimAxis,
                    pxPerMm = scale3D,
                    yawDeg = orbitYawDeg,
                    pitchDeg = orbitPitchDeg,
                    panOffsetPx = panOffsetPx,
                    useFastLod = useFastLod,
                    scratchBottomPath = scratchBottomPath3D,
                    scratchTopPath = scratchTopPath3D,
                    scratchWallPath = scratchWallPath3D,
                    scratchAndroidClipPath = scratchAndroidClipPath3D,
                    geometryCache = geometryCache,
                    texPaint = scratchBitmapPaint,
                    polyMatrix = scratchPolyMatrix,
                    clipAxis = clipAxis,
                    clipPositionMm = clipPositionMm,
                    highlightThinWalls = highlightThinWalls,
                    overhangShapeIds = overhangShapeIds,
                    showPrintBedMm = showPrintBedMm,
                    ghostSnapshotShapes = ghostSnapshotShapes,
                    activeSketchPlane = activeSketchPlane,
                    showSketchPlaneGrid = showSketchPlaneGrid,
                    highlightedEdgePath3D = highlightedEdgePath3D,
                    highlightedEdgeClosed = highlightedEdgeClosed,
                    show3DGizmo = show3DGizmo,
                    collidingShapeIds = collidingShapeIds
                )
            }

            // 3D Camera Quick Presets (Iso / Oben / Vorne / Seite)
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 8.dp, top = 38.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    Triple("Iso", 36f, 30f),
                    Triple("Oben", 0f, 84f),
                    Triple("Vorne", 0f, 8f),
                    Triple("Seite", 90f, 12f)
                ).forEach { (lbl, yaw, pitch) ->
                    Surface(
                        onClick = {
                            panOffsetPx = Offset.Zero
                            onOrbitChange(yaw, pitch)
                        },
                        shape = RoundedCornerShape(7.dp),
                        color = Color(0xFF0E1728).copy(alpha = 0.86f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                    ) {
                        Text(
                            text = lbl,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFE2E8F0),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Interactive 3D Dimension Callout Pills projected onto the 3D scene!
            if (showDimensions && selectedShape != null && viewportWidthPx > 100f && viewportHeightPx > 100f) {
                val proj = CadIsoProjector(
                    cx = viewportWidthPx / 2f + panOffsetPx.x,
                    cy = viewportHeightPx / 2f + 24f + panOffsetPx.y,
                    pxPerMm = scale3D,
                    yawDeg = orbitYawDeg,
                    pitchDeg = orbitPitchDeg
                )
                val hw = selectedShape.widthMm * 0.5f
                val hh = selectedShape.heightMm * 0.5f
                val z0 = selectedShape.zOffsetMm
                val zTop = z0 + CadShapeEngine.effectiveExtrudeDepth(selectedShape)
                val dimOffset = 7.5f

                val xMid = proj.project(selectedShape.xMm, selectedShape.yMm + hh + dimOffset, z0)
                val yMid = proj.project(selectedShape.xMm + hw + dimOffset, selectedShape.yMm, z0)
                val zMid = proj.project(selectedShape.xMm + hw + dimOffset, selectedShape.yMm - hh, (z0 + zTop) * 0.5f)

                val pills = buildList {
                    val xTag = if (selectedShape.type == CadShapeType.HOLE || selectedShape.type == CadShapeType.HEXAGON) "Ø" else "X"
                    add(Triple(CadDimAxis.WIDTH_X, "$xTag ${CadShapeEngine.formatMm(selectedShape.widthMm)}", xMid))
                    if (selectedShape.type != CadShapeType.HOLE && selectedShape.type != CadShapeType.HEXAGON) {
                        add(Triple(CadDimAxis.HEIGHT_Y, "Y ${CadShapeEngine.formatMm(selectedShape.heightMm)}", yMid))
                    }
                    val zText = if (selectedShape.extruded) "Z ${CadShapeEngine.formatMm(selectedShape.depthMm)}" else "2D (0,0)"
                    add(Triple(CadDimAxis.DEPTH_Z, zText, zMid))
                    if (selectedShape.cornerStyle != CadCornerStyle.SHARP && selectedShape.cornerRadiusMm > 0.05f &&
                        selectedShape.type != CadShapeType.CIRCLE && selectedShape.type != CadShapeType.HOLE
                    ) {
                        val cMid = proj.project(selectedShape.xMm - hw - dimOffset * 0.6f, selectedShape.yMm - hh - dimOffset * 0.6f, zTop)
                        add(
                            Triple(
                                CadDimAxis.CORNER,
                                "${selectedShape.cornerStyle.shortCode} ${CadShapeEngine.formatMm(selectedShape.cornerRadiusMm)}",
                                cMid
                            )
                        )
                    }
                }

                pills.forEach { (axis, text, screenPos) ->
                    val isSelected = active3DDimAxis == axis
                    val accent = Color(axis.colorHex)
                    val clampedX = screenPos.x.coerceIn(48f, viewportWidthPx - 96f)
                    val clampedY = screenPos.y.coerceIn(46f, viewportHeightPx - (if (active3DDimAxis != null) 118f else 56f))
                    Surface(
                        onClick = { onSelect3DDimAxis(if (isSelected) null else axis) },
                        shape = RoundedCornerShape(9.dp),
                        color = if (isSelected) accent else Color(0xFF0A1426).copy(alpha = 0.92f),
                        border = BorderStroke(1.3.dp, accent),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .offset { IntOffset((clampedX - 42f).roundToInt(), (clampedY - 14f).roundToInt()) }
                            .testTag("cad_3d_dim_${axis.name.lowercase()}")
                    ) {
                        Text(
                            text = "$text $scaleUnitSymbol",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) Color(0xFF06101E) else accent,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Inline 3D Direct Dimension Editor Bar when a 3D dimension badge is tapped!
            if (showDimensions && active3DDimAxis != null && selectedShape != null) {
                val accent = Color(active3DDimAxis.colorHex)
                val currentVal = when (active3DDimAxis) {
                    CadDimAxis.WIDTH_X -> selectedShape.widthMm
                    CadDimAxis.HEIGHT_Y -> selectedShape.heightMm
                    CadDimAxis.DEPTH_Z -> if (selectedShape.extruded) selectedShape.depthMm else 0f
                    CadDimAxis.CORNER -> selectedShape.cornerRadiusMm
                }
                val valueRange = when (active3DDimAxis) {
                    CadDimAxis.WIDTH_X, CadDimAxis.HEIGHT_Y -> 0.1f..200f
                    CadDimAxis.DEPTH_Z -> 0.1f..120f
                    CadDimAxis.CORNER -> 0f..(minOf(selectedShape.widthMm, selectedShape.heightMm) * 0.46f).coerceAtLeast(0.5f)
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF0D172A).copy(alpha = 0.96f),
                    border = BorderStroke(1.2.dp, accent.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("cad_3d_inline_editor")
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = active3DDimAxis.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                            Surface(
                                onClick = { onRequestExactInput(active3DDimAxis) },
                                shape = RoundedCornerShape(7.dp),
                                color = accent.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = "${CadShapeEngine.formatMm(currentVal)} $scaleUnitSymbol",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SmallStepChip("-1") { onAdjustSelectedAxis(active3DDimAxis, (currentVal - 1f).coerceIn(valueRange)) }
                                SmallStepChip("-0,1") { onAdjustSelectedAxis(active3DDimAxis, (currentVal - 0.1f).coerceIn(valueRange)) }
                                SmallStepChip("+0,1") { onAdjustSelectedAxis(active3DDimAxis, (currentVal + 0.1f).coerceIn(valueRange)) }
                                SmallStepChip("+1") { onAdjustSelectedAxis(active3DDimAxis, (currentVal + 1f).coerceIn(valueRange)) }
                                Surface(
                                    onClick = { onSelect3DDimAxis(null) },
                                    shape = RoundedCornerShape(7.dp),
                                    color = Color.White.copy(alpha = 0.08f)
                                ) {
                                    Icon(Icons.Filled.Close, "Schließen", tint = Color.White, modifier = Modifier.padding(4.dp).size(14.dp))
                                }
                            }
                        }
                        Slider(
                            value = currentVal.coerceIn(valueRange.start, valueRange.endInclusive),
                            onValueChange = { onAdjustSelectedAxis(active3DDimAxis, CadShapeEngine.roundTenth(it)) },
                            valueRange = valueRange,
                            modifier = Modifier.fillMaxWidth().height(26.dp)
                        )
                    }
                }
            }
        }

        // Sketch Mode Banner in 2D
        if (!view3D && sketchModeActive) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF1F102E).copy(alpha = 0.94f),
                border = BorderStroke(1.dp, Color(0xFFEC4899)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "2D-Skizze: Punkte tippen (${sketchDraftPoints.size} Pkt.)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFF9A8D4),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = onCancelSketch,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text("Abbr.", style = MaterialTheme.typography.labelSmall)
                    }
                    Button(
                        onClick = onFinishSketch,
                        enabled = sketchDraftPoints.size >= 3,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEC4899)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp).testTag("cad_finish_sketch_btn")
                    ) {
                        Icon(Icons.Filled.Check, null, modifier = Modifier.size(14.dp))
                        Text("Fertig", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // Top-Start Clean Floating 2D/3D Switch + Active Tool Pill (Tap tool to open Pie Menu!)
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF0C1628).copy(alpha = 0.92f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
            ) {
                Row(
                    modifier = Modifier.padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = { onToggleView3D(false) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (!view3D) Color(0xFF38BDF8) else Color.Transparent,
                        modifier = Modifier.testTag("cad_mode_2d")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(Icons.Filled.GridOn, null, tint = if (!view3D) Color(0xFF06101E) else Color(0xFF94A3B8), modifier = Modifier.size(13.dp))
                            Text("2D", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = if (!view3D) Color(0xFF06101E) else Color(0xFF94A3B8))
                        }
                    }
                    Surface(
                        onClick = { onToggleView3D(true) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (view3D) Color(0xFFF59E0B) else Color.Transparent,
                        modifier = Modifier.testTag("cad_mode_3d")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(Icons.Filled.ViewInAr, null, tint = if (view3D) Color(0xFF06101E) else Color(0xFF94A3B8), modifier = Modifier.size(13.dp))
                            Text("3D", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = if (view3D) Color(0xFF06101E) else Color(0xFF94A3B8))
                        }
                    }
                }
            }

            // Active Tool Pill -> Tapping opens Radial Pie Menu centered!
            Surface(
                onClick = {
                    pieMenuAnchorPx = Offset(viewportWidthPx * 0.5f, viewportHeightPx * 0.5f)
                },
                shape = RoundedCornerShape(10.dp),
                color = if (activeTool == CadActiveTool.SELECT) Color(0xFF0E1728).copy(alpha = 0.88f) else Color(0xFF152942).copy(alpha = 0.94f),
                border = BorderStroke(1.dp, if (activeTool == CadActiveTool.SELECT) Color.White.copy(alpha = 0.14f) else Color(0xFF38BDF8)),
                modifier = Modifier.testTag("cad_active_tool_pill")
            ) {
                Text(
                    text = if (activeTool == CadActiveTool.LINE && lineDraftStart != null) "Linie: 2. Pkt" else activeTool.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (activeTool == CadActiveTool.SELECT) Color(0xFFCBD5E1) else Color(0xFF38BDF8),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }
        }

        // Top-End Compact Utility Pills (Raster, Maße, Gesten ?)
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = onCycleGridSnap,
                shape = RoundedCornerShape(9.dp),
                color = Color(0xFF0E1728).copy(alpha = 0.88f),
                border = BorderStroke(1.dp, if (snapEnabled) Color(0xFF34D399).copy(alpha = 0.55f) else Color.White.copy(alpha = 0.14f)),
                modifier = Modifier.testTag("cad_snap_step_btn")
            ) {
                Text(
                    text = "${CadShapeEngine.formatMm(gridSnapStep)}$scaleUnitSymbol",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    color = if (snapEnabled) Color(0xFF34D399) else Color(0xFF94A3B8),
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp)
                )
            }
            Surface(
                onClick = onToggleShowDimensions,
                shape = RoundedCornerShape(9.dp),
                color = if (showDimensions) Color(0xFF152942).copy(alpha = 0.92f) else Color(0xFF0E1728).copy(alpha = 0.86f),
                border = BorderStroke(1.dp, if (showDimensions) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.14f)),
                modifier = Modifier.testTag("cad_toggle_dimensions_btn")
            ) {
                Icon(
                    imageVector = if (showDimensions) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                    contentDescription = "Maße ein- oder ausblenden",
                    tint = if (showDimensions) Color(0xFF38BDF8) else Color(0xFF94A3B8),
                    modifier = Modifier.padding(6.dp).size(15.dp)
                )
            }
            Surface(
                onClick = onOpenGestureHelp,
                shape = RoundedCornerShape(9.dp),
                color = Color(0xFF0E1728).copy(alpha = 0.88f),
                border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.4f)),
                modifier = Modifier.testTag("cad_gesture_help_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.HelpOutline,
                    contentDescription = "Gesten-Hilfe",
                    tint = Color(0xFF38BDF8),
                    modifier = Modifier.padding(6.dp).size(15.dp)
                )
            }
        }

        // Bottom-Start Compact Floating Action Row: Radial Pi-Menü trigger + 3D-Bib + Sub-World
        if (!(view3D && showDimensions && active3DDimAxis != null) && !sketchModeActive) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        pieMenuAnchorPx = Offset(viewportWidthPx * 0.5f, viewportHeightPx * 0.5f)
                    },
                    shape = RoundedCornerShape(11.dp),
                    color = Color(0xFF12233E).copy(alpha = 0.95f),
                    border = BorderStroke(1.2.dp, Color(0xFF38BDF8)),
                    shadowElevation = 4.dp,
                    modifier = Modifier.testTag("cad_open_pie_menu_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Filled.RadioButtonChecked, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(15.dp))
                        Text(
                            text = "Pi-Menü",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
                Surface(
                    onClick = onOpen3DLibrary,
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF0D2229).copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, Color(0xFF2DD4BF).copy(alpha = 0.65f)),
                    modifier = Modifier.testTag("cad_open_3d_library")
                ) {
                    Text(
                        text = "3D-Bib",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF2DD4BF),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
                if (selectedShape != null && selectedShape.type != CadShapeType.HOLE && selectedShape.subWorldId != null) {
                    Surface(
                        onClick = { onDiveIntoShapeSubWorld(selectedShape) },
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF1A1038).copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, Color(0xFFA78BFA)),
                        modifier = Modifier.testTag("cad_dive_subworld_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(Icons.Filled.ZoomIn, null, tint = Color(0xFFC4B5FD), modifier = Modifier.size(13.dp))
                            Text("×1000", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        }

        // Long-Press Contextual Quick Action Bar right over the Viewport!
        val quickMenuShape = longPressMenuShapeId?.let { id -> shapes.firstOrNull { it.id == id } }
        if (quickMenuShape != null && !sketchModeActive) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF0C182E).copy(alpha = 0.96f),
                border = BorderStroke(1.2.dp, Color(0xFF38BDF8)),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 10.dp, vertical = 44.dp)
                    .testTag("cad_longpress_quick_bar")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Surface(
                        onClick = {
                            val nextExt = !quickMenuShape.extruded
                            onUpdateShapes(shapes.map {
                                if (it.id == quickMenuShape.id) it.copy(
                                    extruded = nextExt,
                                    depthMm = if (nextExt && it.depthMm < 0.2f) 10f else it.depthMm
                                ) else it
                            })
                            if (nextExt) onToggleView3D(true)
                            longPressMenuShapeId = null
                        },
                        shape = RoundedCornerShape(9.dp),
                        color = Color(0xFFF59E0B).copy(alpha = 0.22f)
                    ) {
                        Row(Modifier.padding(horizontal = 7.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Layers, null, tint = Color(0xFFFBBF24), modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(if (quickMenuShape.extruded) "2D" else "3D", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color(0xFFFBBF24))
                        }
                    }
                    Surface(
                        onClick = {
                            val step = runtimeCfg.cadAngleSnapDeg
                            onUpdateShapes(shapes.map {
                                if (it.id == quickMenuShape.id) it.copy(
                                    rotationDeg = snapCadAngleDeg((it.rotationDeg + step) % 360f, step)
                                ) else it
                            })
                        },
                        shape = RoundedCornerShape(9.dp),
                        color = Color(0xFF182640)
                    ) {
                        Row(Modifier.padding(horizontal = 7.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.RotateRight, null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("+${formatCadAngle(runtimeCfg.cadAngleSnapDeg)}", style = MaterialTheme.typography.labelSmall, color = Color.White)
                        }
                    }
                    Surface(
                        onClick = {
                            onDuplicateShape(quickMenuShape)
                            longPressMenuShapeId = null
                        },
                        shape = RoundedCornerShape(9.dp),
                        color = Color(0xFF38BDF8).copy(alpha = 0.20f)
                    ) {
                        Row(Modifier.padding(horizontal = 7.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.ContentCopy, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Kopie", style = MaterialTheme.typography.labelSmall, color = Color(0xFF38BDF8))
                        }
                    }
                    Surface(
                        onClick = {
                            onDeleteShape(quickMenuShape)
                            longPressMenuShapeId = null
                        },
                        shape = RoundedCornerShape(9.dp),
                        color = Color(0xFFF87171).copy(alpha = 0.20f)
                    ) {
                        Icon(Icons.Filled.DeleteOutline, "Löschen", tint = Color(0xFFF87171), modifier = Modifier.padding(6.dp).size(15.dp))
                    }
                    Surface(
                        onClick = { longPressMenuShapeId = null },
                        shape = RoundedCornerShape(9.dp),
                        color = Color.White.copy(alpha = 0.08f)
                    ) {
                        Icon(Icons.Filled.Close, "Schließen", tint = Color.White, modifier = Modifier.padding(6.dp).size(14.dp))
                    }
                }
            }
        }

        // Live Gesture Feedback Badge (shows active 1/2-finger or tap/hold action clearly!)
        gestureHudText?.let { hud ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF0A1629).copy(alpha = 0.92f),
                border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.65f)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 40.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Filled.TouchApp, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(13.dp))
                    Text(
                        text = hud,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }

        // Bottom-End Zoom Controls
        if (!(view3D && showDimensions && active3DDimAxis != null) && !sketchModeActive) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Surface(
                    onClick = { onZoomChange((pxPerMm - 0.9f).coerceAtLeast(1.5f)) },
                    shape = RoundedCornerShape(9.dp),
                    color = Color(0xFF0E1728).copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                ) {
                    Icon(Icons.Filled.Remove, "Verkleinern", tint = Color.White, modifier = Modifier.padding(6.dp).size(15.dp))
                }
                Surface(
                    onClick = {
                        panOffsetPx = Offset.Zero
                        onZoomChange(4.2f)
                    },
                    shape = RoundedCornerShape(9.dp),
                    color = Color(0xFF0E1728).copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                ) {
                    Text(
                        text = "${(pxPerMm / 4.2f * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFamily,
                        color = Color(0xFF38BDF8),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp)
                    )
                }
                Surface(
                    onClick = {
                        val next = (pxPerMm + 1.1f).coerceAtMost(18f)
                        onZoomChange(next)
                        // Infinite Zoom Auto-Dive when zooming super deep into a shape with a 3D sub-world!
                        if (next >= 16f && selectedShape != null && selectedShape.subWorldId != null) {
                            onZoomChange(4.2f)
                            onDiveIntoShapeSubWorld(selectedShape)
                        }
                    },
                    shape = RoundedCornerShape(9.dp),
                    color = Color(0xFF0E1728).copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                ) {
                    Icon(Icons.Filled.Add, "Vergrößern", tint = Color.White, modifier = Modifier.padding(6.dp).size(15.dp))
                }
            }
        }

        // Radial Pie Menu Overlay (2-Finger Tap or Pi-Menü Button)
        pieMenuAnchorPx?.let { anchor ->
            CadRadialPieMenuOverlay(
                anchorPx = anchor,
                viewportWidthPx = viewportWidthPx,
                viewportHeightPx = viewportHeightPx,
                activeTool = activeTool,
                initialCategory = if (view3D) CadPieCategory.FEATURES else CadPieCategory.DRAW,
                hasSelection = selectedShape != null,
                canBooleanUnion = canBooleanUnion,
                onSelectAction = { action ->
                    pieMenuAnchorPx = null
                    gestureHudText = "Pi-Menü: ${action.label}"
                    onPieAction(action)
                },
                onDeleteSelected = {
                    selectedShape?.let { onDeleteShape(it) }
                },
                onDismiss = { pieMenuAnchorPx = null }
            )
        }
    }
}

@Composable
private fun SmallStepChip(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(7.dp),
        color = Color(0xFF18253D),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        modifier = Modifier.padding(horizontal = 2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = JetBrainsMonoFamily,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
        )
    }
}

private class CadIsoProjector(
    private val cx: Float,
    private val cy: Float,
    private val pxPerMm: Float,
    yawDeg: Float,
    pitchDeg: Float
) {
    private val cyaw = cos(Math.toRadians(yawDeg.toDouble())).toFloat()
    private val syaw = sin(Math.toRadians(yawDeg.toDouble())).toFloat()
    private val cpitch = cos(Math.toRadians(pitchDeg.toDouble())).toFloat()
    private val spitch = sin(Math.toRadians(pitchDeg.toDouble())).toFloat()

    fun project(x: Float, y: Float, z: Float): Offset {
        val rx = x * cyaw - y * syaw
        val ry = x * syaw + y * cyaw
        val screenX = cx + rx * pxPerMm
        val screenY = cy + (ry * spitch - z * cpitch) * pxPerMm
        return Offset(screenX, screenY)
    }
}

private fun snapCadAngleDeg(rawDeg: Float, stepDeg: Float): Float {
    val safeStep = stepDeg.coerceIn(0.5f, 45f)
    val snapped = ((rawDeg / safeStep).roundToInt() * safeStep) % 360f
    val positive = if (snapped < 0f) snapped + 360f else snapped
    return (positive * 10f).roundToInt() / 10f
}

private fun formatCadAngle(deg: Float): String {
    val rounded = (deg * 10f).roundToInt() / 10f
    return if (abs(rounded - rounded.roundToInt().toFloat()) < 0.05f) {
        "${rounded.roundToInt()}°"
    } else {
        "${String.format(java.util.Locale.GERMANY, "%.1f", rounded)}°"
    }
}

private fun DrawScope.drawBlueprint2D(
    shapes: List<CadShapeItem>,
    textureBitmaps: Map<String, Bitmap>,
    selectedShapeId: String?,
    showDimensions: Boolean,
    sketchDraftPoints: List<CadPoint2D>,
    pxPerMm: Float,
    panOffsetPx: Offset = Offset.Zero,
    useFastLod: Boolean = false,
    scratchPath: Path = Path(),
    geometryCache: CadAdaptiveGeometryCache? = null,
    bitmapPaint: Paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
    scratchRectF: RectF = RectF()
) {
    val cx = size.width / 2f + panOffsetPx.x
    val cy = size.height / 2f + panOffsetPx.y

    val step1 = 1f * pxPerMm
    if (!useFastLod && step1 >= 9f) {
        var x = cx % step1
        while (x < size.width) {
            drawLine(Color(0xFF0F2038).copy(alpha = 0.55f), Offset(x, 0f), Offset(x, size.height), 0.7f)
            x += step1
        }
        var y = cy % step1
        while (y < size.height) {
            drawLine(Color(0xFF0F2038).copy(alpha = 0.55f), Offset(0f, y), Offset(size.width, y), 0.7f)
            y += step1
        }
    }
    val step5 = 5f * pxPerMm
    if (step5 >= 8f) {
        var x = cx % step5
        while (x < size.width) {
            drawLine(Color(0xFF132744).copy(alpha = 0.6f), Offset(x, 0f), Offset(x, size.height), 1f)
            x += step5
        }
        var y = cy % step5
        while (y < size.height) {
            drawLine(Color(0xFF132744).copy(alpha = 0.6f), Offset(0f, y), Offset(size.width, y), 1f)
            y += step5
        }
    }
    val step10 = 10f * pxPerMm
    if (step10 >= 12f) {
        var x = cx % step10
        while (x < size.width) {
            drawLine(Color(0xFF1E3A5F).copy(alpha = 0.85f), Offset(x, 0f), Offset(x, size.height), 1.4f)
            x += step10
        }
        var y = cy % step10
        while (y < size.height) {
            drawLine(Color(0xFF1E3A5F).copy(alpha = 0.85f), Offset(0f, y), Offset(size.width, y), 1.4f)
            y += step10
        }
    }

    drawLine(Color(0xFFEF4444).copy(alpha = 0.45f), Offset(0f, cy), Offset(size.width, cy), 1.5f)
    drawLine(Color(0xFF34D399).copy(alpha = 0.45f), Offset(cx, 0f), Offset(cx, size.height), 1.5f)

    val outlineSegs = if (useFastLod) 18 else 36

    shapes.forEach { sh ->
        // Adaptive Polygon Cache: O(1) hit during pan/zoom & for all stationary shapes!
        val pts = geometryCache?.getOutline2D(sh, outlineSegs)
            ?: CadShapeEngine.worldOutlinePoints(sh, outlineSegs)
        if (pts.size < 3) return@forEach
        val isSel = sh.id == selectedShapeId
        val color = Color(sh.colorHex)

        scratchPath.reset()
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        pts.forEachIndexed { idx, p ->
            val sx = cx + p.x * pxPerMm
            val sy = cy + p.y * pxPerMm
            if (sx < minX) minX = sx
            if (sx > maxX) maxX = sx
            if (sy < minY) minY = sy
            if (sy > maxY) maxY = sy
            if (idx == 0) scratchPath.moveTo(sx, sy) else scratchPath.lineTo(sx, sy)
        }
        // 2D Viewport Frustum Culling: skip shapes completely off-screen!
        if (maxX < -40f || minX > size.width + 40f || maxY < -40f || minY > size.height + 40f) {
            return@forEach
        }
        scratchPath.close()
        val path = scratchPath

        if (sh.type == CadShapeType.HOLE) {
            drawPath(path, Color(0xFF06101E).copy(alpha = 0.85f), style = Fill)
            drawPath(
                path = path,
                color = if (isSel) Color.White else color,
                style = Stroke(width = if (isSel) 3f else 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f)))
            )
            val hx = cx + sh.xMm * pxPerMm
            val hy = cy + sh.yMm * pxPerMm
            val cr = (sh.widthMm * 0.35f * pxPerMm).coerceAtLeast(8f)
            drawLine(color, Offset(hx - cr, hy), Offset(hx + cr, hy), 1.5f)
            drawLine(color, Offset(hx, hy - cr), Offset(hx, hy + cr), 1.5f)
        } else {
            val fillAlpha = when {
                !sh.extruded -> if (isSel) 0.14f else 0.08f
                isSel -> 0.28f
                else -> 0.16f
            }
            drawPath(path, color.copy(alpha = fillAlpha), style = Fill)

            // Draw Auto-Snapped Image Texture inside 2D outline if attached!
            val texBmp = sh.textureUri?.let { textureBitmaps[it] }
            if (texBmp != null && !texBmp.isRecycled && sh.textureWrapMode != CadTextureWrapMode.NONE) {
                scratchRectF.set(minX, minY, maxX, maxY)
                val nc = drawContext.canvas.nativeCanvas
                nc.save()
                nc.clipPath(path.asAndroidPath())
                nc.drawBitmap(texBmp, null, scratchRectF, bitmapPaint)
                nc.restore()
            }

            drawPath(
                path = path,
                color = if (isSel) Color.White else color,
                style = Stroke(
                    width = if (isSel) 3.2f else 2f,
                    pathEffect = if (!sh.extruded) PathEffect.dashPathEffect(floatArrayOf(12f, 6f)) else null
                )
            )

            // Glowing sub-world portal indicator in 2D
            if (sh.subWorldId != null) {
                val sx = cx + sh.xMm * pxPerMm
                val sy = cy + sh.yMm * pxPerMm
                drawCircle(Color(0xFFA78BFA).copy(alpha = 0.28f), 11f, Offset(sx, sy))
                drawCircle(Color(0xFFC4B5FD), 11f, Offset(sx, sy), style = Stroke(width = 1.6f))
            }
        }

        if (isSel) {
            val sx = cx + sh.xMm * pxPerMm
            val sy = cy + sh.yMm * pxPerMm
            drawCircle(Color.White, 4.5f, Offset(sx, sy))
            if (showDimensions) {
                val minX = pts.minOf { cx + it.x * pxPerMm }
                val maxX = pts.maxOf { cx + it.x * pxPerMm }
                val minY = pts.minOf { cy + it.y * pxPerMm }
                val maxY = pts.maxOf { cy + it.y * pxPerMm }
                val pad = 16f
                drawLine(Color(0xFF38BDF8), Offset(minX, maxY + pad), Offset(maxX, maxY + pad), 2f)
                drawLine(Color(0xFF38BDF8).copy(alpha = 0.5f), Offset(minX, maxY), Offset(minX, maxY + pad + 4f), 1.2f)
                drawLine(Color(0xFF38BDF8).copy(alpha = 0.5f), Offset(maxX, maxY), Offset(maxX, maxY + pad + 4f), 1.2f)
                drawLine(Color(0xFF34D399), Offset(maxX + pad, minY), Offset(maxX + pad, maxY), 2f)
                drawLine(Color(0xFF34D399).copy(alpha = 0.5f), Offset(maxX, minY), Offset(maxX + pad + 4f, minY), 1.2f)
                drawLine(Color(0xFF34D399).copy(alpha = 0.5f), Offset(maxX, maxY), Offset(maxX + pad + 4f, maxY), 1.2f)
            }
        }
    }

    if (sketchDraftPoints.isNotEmpty()) {
        val draftPath = Path().apply {
            sketchDraftPoints.forEachIndexed { idx, p ->
                val sx = cx + p.x * pxPerMm
                val sy = cy + p.y * pxPerMm
                if (idx == 0) moveTo(sx, sy) else lineTo(sx, sy)
            }
            if (sketchDraftPoints.size >= 3) close()
        }
        drawPath(draftPath, Color(0xFFEC4899).copy(alpha = 0.18f), style = Fill)
        drawPath(draftPath, Color(0xFFEC4899), style = Stroke(width = 2.6f))
        sketchDraftPoints.forEach { p ->
            drawCircle(Color.White, 5.5f, Offset(cx + p.x * pxPerMm, cy + p.y * pxPerMm))
            drawCircle(Color(0xFFEC4899), 3.5f, Offset(cx + p.x * pxPerMm, cy + p.y * pxPerMm))
        }
    }
}

private fun DrawScope.drawIsometric3D(
    shapes: List<CadShapeItem>,
    textureBitmaps: Map<String, Bitmap>,
    selectedShapeId: String?,
    showDimensions: Boolean,
    activeDimAxis: CadDimAxis?,
    pxPerMm: Float,
    yawDeg: Float,
    pitchDeg: Float,
    panOffsetPx: Offset = Offset.Zero,
    useFastLod: Boolean = false,
    scratchBottomPath: Path = Path(),
    scratchTopPath: Path = Path(),
    scratchWallPath: Path = Path(),
    scratchAndroidClipPath: AndroidPath = AndroidPath(),
    geometryCache: CadAdaptiveGeometryCache? = null,
    texPaint: Paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
    polyMatrix: Matrix = Matrix(),
    clipAxis: CadClipAxis = CadClipAxis.OFF,
    clipPositionMm: Float = 0f,
    highlightThinWalls: Boolean = false,
    overhangShapeIds: Set<String> = emptySet(),
    showPrintBedMm: Pair<Float, Float>? = null,
    ghostSnapshotShapes: List<CadShapeItem> = emptyList(),
    activeSketchPlane: CadSketchPlane? = null,
    showSketchPlaneGrid: Boolean = true,
    highlightedEdgePath3D: List<CadPoint3D> = emptyList(),
    highlightedEdgeClosed: Boolean = false,
    show3DGizmo: Boolean = true,
    collidingShapeIds: Set<String> = emptySet()
) {
    val proj = CadIsoProjector(
        cx = size.width / 2f + panOffsetPx.x,
        cy = size.height / 2f + 24f + panOffsetPx.y,
        pxPerMm = pxPerMm,
        yawDeg = yawDeg,
        pitchDeg = pitchDeg
    )

    for (g in -60..60 step 20) {
        drawLine(Color(0xFF1B3354), proj.project(g.toFloat(), -60f, 0f), proj.project(g.toFloat(), 60f, 0f), 1.2f)
        drawLine(Color(0xFF1B3354), proj.project(-60f, g.toFloat(), 0f), proj.project(60f, g.toFloat(), 0f), 1.2f)
    }
    val o0 = proj.project(0f, 0f, 0f)
    drawLine(Color(0xFF38BDF8).copy(alpha = 0.65f), o0, proj.project(18f, 0f, 0f), 2f)
    drawLine(Color(0xFF34D399).copy(alpha = 0.65f), o0, proj.project(0f, 18f, 0f), 2f)
    drawLine(Color(0xFFFBBF24).copy(alpha = 0.65f), o0, proj.project(0f, 0f, 18f), 2f)

    // Optional 3D Print Bed Outline (e.g. 220x220 mm)
    if (showPrintBedMm != null) {
        val hw = showPrintBedMm.first * 0.5f
        val hd = showPrintBedMm.second * 0.5f
        val b0 = proj.project(-hw, -hd, 0f)
        val b1 = proj.project(hw, -hd, 0f)
        val b2 = proj.project(hw, hd, 0f)
        val b3 = proj.project(-hw, hd, 0f)
        scratchWallPath.reset()
        scratchWallPath.moveTo(b0.x, b0.y)
        scratchWallPath.lineTo(b1.x, b1.y)
        scratchWallPath.lineTo(b2.x, b2.y)
        scratchWallPath.lineTo(b3.x, b3.y)
        scratchWallPath.close()
        drawPath(scratchWallPath, Color(0xFF10B981).copy(alpha = 0.05f), style = Fill)
        drawPath(
            scratchWallPath,
            Color(0xFF10B981).copy(alpha = 0.72f),
            style = Stroke(width = 2.0f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f)))
        )
    }

    // Active 3D Construction / Sketch Plane (Position + Pitch/Roll/Yaw Tilt Grid!)
    if (showSketchPlaneGrid && activeSketchPlane != null) {
        val isCustomOrTilted = abs(activeSketchPlane.originX) > 0.1f ||
            abs(activeSketchPlane.originY) > 0.1f ||
            abs(activeSketchPlane.originZ) > 0.1f ||
            abs(activeSketchPlane.pitchDeg) > 0.1f ||
            abs(activeSketchPlane.rollDeg) > 0.1f ||
            abs(activeSketchPlane.yawDeg) > 0.1f
        if (isCustomOrTilted) {
            val planeCol = Color(activeSketchPlane.colorHex)
            val hs = (activeSketchPlane.sizeMm * 0.5f).coerceIn(18f, 95f)
            val c0 = activeSketchPlane.planeToWorld(-hs, -hs, 0f).let { proj.project(it.x, it.y, it.z) }
            val c1 = activeSketchPlane.planeToWorld(hs, -hs, 0f).let { proj.project(it.x, it.y, it.z) }
            val c2 = activeSketchPlane.planeToWorld(hs, hs, 0f).let { proj.project(it.x, it.y, it.z) }
            val c3 = activeSketchPlane.planeToWorld(-hs, hs, 0f).let { proj.project(it.x, it.y, it.z) }
            scratchWallPath.reset()
            scratchWallPath.moveTo(c0.x, c0.y)
            scratchWallPath.lineTo(c1.x, c1.y)
            scratchWallPath.lineTo(c2.x, c2.y)
            scratchWallPath.lineTo(c3.x, c3.y)
            scratchWallPath.close()
            drawPath(scratchWallPath, planeCol.copy(alpha = 0.10f), style = Fill)
            drawPath(scratchWallPath, planeCol.copy(alpha = 0.82f), style = Stroke(width = 1.9f))

            // Local grid lines inside the tilted 3D construction plane
            val gridSteps = 4
            for (g in 1 until gridSteps) {
                val frac = -hs + (2f * hs * g / gridSteps)
                val uA = activeSketchPlane.planeToWorld(frac, -hs, 0f).let { proj.project(it.x, it.y, it.z) }
                val uB = activeSketchPlane.planeToWorld(frac, hs, 0f).let { proj.project(it.x, it.y, it.z) }
                drawLine(planeCol.copy(alpha = 0.34f), uA, uB, 1.0f)
                val vA = activeSketchPlane.planeToWorld(-hs, frac, 0f).let { proj.project(it.x, it.y, it.z) }
                val vB = activeSketchPlane.planeToWorld(hs, frac, 0f).let { proj.project(it.x, it.y, it.z) }
                drawLine(planeCol.copy(alpha = 0.34f), vA, vB, 1.0f)
            }
            // Local U / V / Normal Triad right at the Plane Origin
            val pOrig = activeSketchPlane.planeToWorld(0f, 0f, 0f).let { proj.project(it.x, it.y, it.z) }
            val pU = activeSketchPlane.planeToWorld(14f, 0f, 0f).let { proj.project(it.x, it.y, it.z) }
            val pV = activeSketchPlane.planeToWorld(0f, 14f, 0f).let { proj.project(it.x, it.y, it.z) }
            val pN = activeSketchPlane.planeToWorld(0f, 0f, 18f).let { proj.project(it.x, it.y, it.z) }
            drawLine(Color(0xFF38BDF8), pOrig, pU, 2.2f)
            drawLine(Color(0xFF34D399), pOrig, pV, 2.2f)
            drawLine(Color(0xFFFBBF24), pOrig, pN, 2.8f)
            drawCircle(Color(0xFFFBBF24), 4.2f, pN)
        }
    }

    // Draw Live Section Clipping Plane visual guide when active
    if (clipAxis != CadClipAxis.OFF) {
        val planePts = when (clipAxis) {
            CadClipAxis.X -> listOf(
                proj.project(clipPositionMm, -55f, 0f),
                proj.project(clipPositionMm, 55f, 0f),
                proj.project(clipPositionMm, 55f, 42f),
                proj.project(clipPositionMm, -55f, 42f)
            )
            CadClipAxis.Y -> listOf(
                proj.project(-55f, clipPositionMm, 0f),
                proj.project(55f, clipPositionMm, 0f),
                proj.project(55f, clipPositionMm, 42f),
                proj.project(-55f, clipPositionMm, 42f)
            )
            CadClipAxis.Z -> listOf(
                proj.project(-55f, -55f, clipPositionMm),
                proj.project(55f, -55f, clipPositionMm),
                proj.project(55f, 55f, clipPositionMm),
                proj.project(-55f, 55f, clipPositionMm)
            )
            CadClipAxis.OFF -> emptyList()
        }
        if (planePts.size == 4) {
            scratchWallPath.reset()
            scratchWallPath.moveTo(planePts[0].x, planePts[0].y)
            scratchWallPath.lineTo(planePts[1].x, planePts[1].y)
            scratchWallPath.lineTo(planePts[2].x, planePts[2].y)
            scratchWallPath.lineTo(planePts[3].x, planePts[3].y)
            scratchWallPath.close()
            drawPath(scratchWallPath, Color(0xFFF43F5E).copy(alpha = 0.12f), style = Fill)
            drawPath(
                scratchWallPath,
                Color(0xFFF43F5E).copy(alpha = 0.80f),
                style = Stroke(width = 1.8f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f)))
            )
        }
    }

    fun fillPath(target: Path, pts: List<Offset>): Path {
        target.reset()
        pts.forEachIndexed { i, o -> if (i == 0) target.moveTo(o.x, o.y) else target.lineTo(o.x, o.y) }
        target.close()
        return target
    }

    // Interactive LOD: drop circle tessellation during active drag/orbit, full precision on release
    val segs3D = if (useFastLod) 10 else 24

    // Ghost Snapshot Comparison Wireframe Overlay (drawn translucent cyan behind active shapes)
    if (ghostSnapshotShapes.isNotEmpty()) {
        ghostSnapshotShapes.forEach { ghost ->
            val gSlices = CadShapeEngine.buildExtrusionSlices(ghost, circleSegments = 12)
            if (gSlices.isEmpty() || gSlices.first().worldPolygon.size < 3) return@forEach
            val gProjBot = gSlices.first().worldPolygon.map { proj.project(it.x, it.y, gSlices.first().zMm) }
            val gProjTop = gSlices.last().worldPolygon.map { proj.project(it.x, it.y, gSlices.last().zMm) }
            val ghostStroke = Stroke(width = 1.4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 5f)))
            drawPath(fillPath(scratchBottomPath, gProjBot), Color(0xFF22D3EE).copy(alpha = 0.48f), style = ghostStroke)
            drawPath(fillPath(scratchTopPath, gProjTop), Color(0xFF22D3EE).copy(alpha = 0.72f), style = ghostStroke)
            val step = (gProjBot.size / 6).coerceAtLeast(1)
            for (k in gProjBot.indices step step) {
                if (k < gProjTop.size) {
                    drawLine(Color(0xFF22D3EE).copy(alpha = 0.35f), gProjBot[k], gProjTop[k], 1.0f)
                }
            }
        }
    }

    // Painter's Depth-Bucket Ordering: sort shapes back-to-front by projected camera screen Y + Z
    val orderedShapes = if (shapes.size <= 1) shapes else {
        shapes.sortedBy { sh ->
            val midZ = sh.zOffsetMm + CadShapeEngine.effectiveExtrudeDepth(sh) * 0.5f
            val p = proj.project(sh.xMm, sh.yMm, midZ)
            p.y + sh.zOffsetMm * 0.15f
        }
    }

    orderedShapes.forEach { sh ->
        val isSel = sh.id == selectedShapeId
        val isCollisionWarn = sh.id in collidingShapeIds
        val isOverhangWarn = sh.id in overhangShapeIds
        val isThinWarning = highlightThinWalls && com.example.data.CrossStudioBridgeEngine.hasThinWallIssue(sh)
        val color = when {
            isCollisionWarn -> Color(0xFFEC4899) // Vivid Magenta collision alert
            sh.isBooleanCut -> Color(0xFFEF4444)
            isOverhangWarn -> Color(0xFFEF4444) // Overhang >45° heatmap crimson
            isThinWarning -> Color(0xFFF59E0B)
            else -> Color(sh.colorHex)
        }

        // True CSG Boolean Triangle-Mesh Renderer (screen-space backface culled + flat shaded)
        if (sh.customMeshTriangles.isNotEmpty()) {
            val worldTris = CadShapeEngine.buildWorldTriangles3D(sh)
            val triStep = if (useFastLod && worldTris.size > 600) 2 else 1
            for (idx in worldTris.indices step triStep) {
                val t = worldTris[idx]
                val pA = proj.project(t.ax, t.ay, t.az)
                val pB = proj.project(t.bx, t.by, t.bz)
                val pC = proj.project(t.cx, t.cy, t.cz)
                val cross = (pB.x - pA.x) * (pC.y - pA.y) - (pB.y - pA.y) * (pC.x - pA.x)
                if (cross >= 1.2f) continue
                val edgeLen = hypot(pB.x - pA.x, pB.y - pA.y).coerceAtLeast(1f)
                val shade = (((pB.x - pA.x) / edgeLen) * 0.14f).coerceIn(-0.08f, 0.16f)
                val alpha = ((if (isSel) 0.42f else 0.32f) + shade).coerceIn(0.14f, 0.65f)
                scratchWallPath.reset()
                scratchWallPath.moveTo(pA.x, pA.y)
                scratchWallPath.lineTo(pB.x, pB.y)
                scratchWallPath.lineTo(pC.x, pC.y)
                scratchWallPath.close()
                drawPath(scratchWallPath, color.copy(alpha = alpha), style = Fill)
                if (!useFastLod && idx % 2 == 0) {
                    drawPath(scratchWallPath, (if (isSel) Color.White else color).copy(alpha = 0.28f), style = Stroke(width = 0.8f))
                }
            }
            return@forEach
        }

        // Full 3D Freeform / Tilted / Tapered / Twisted / Bent / Swept / Lofted / Revolved Mesh Pipeline!
        if (CadShapeEngine.hasFreeform3DTransform(sh)) {
            val rings3D = geometryCache?.getRings3D(sh, segs3D)
                ?: CadShapeEngine.buildWorldRings3D(sh, circleSegments = segs3D)
            if (rings3D.isEmpty() || rings3D.first().vertices.size < 3) return@forEach
            val projRings = rings3D.map { r -> r.vertices.map { pt -> proj.project(pt.x, pt.y, pt.z) } }

            if (projRings.size == 1) {
                val p = fillPath(scratchBottomPath, projRings.first())
                drawPath(p, color.copy(alpha = if (isSel) 0.25f else 0.14f), style = Fill)
                drawPath(p, if (isSel) Color.White else color, style = Stroke(width = if (isSel) 2.6f else 1.8f))
                return@forEach
            }

            val firstPath = fillPath(scratchBottomPath, projRings.first())
            val lastPath = fillPath(scratchTopPath, projRings.last())
            if (!sh.closedRingLoop && !sh.isBooleanCut) {
                drawPath(firstPath, color.copy(alpha = 0.16f), style = Fill)
            }

            val segEnd = if (sh.closedRingLoop) projRings.size else projRings.lastIndex
            for (s in 0 until segEnd) {
                val lo = projRings[s]
                val hi = projRings[(s + 1) % projRings.size]
                val count = minOf(lo.size, hi.size)
                for (i in 0 until count) {
                    val nxt = (i + 1) % count
                    val b1 = lo[i]; val b2 = lo[nxt]
                    val t1 = hi[i]; val t2 = hi[nxt]
                    val cross = (b2.x - b1.x) * (t1.y - b1.y) - (b2.y - b1.y) * (t1.x - b1.x)
                    if (!sh.isBooleanCut && cross >= 1.8f) continue
                    val edgeLen = hypot(b2.x - b1.x, b2.y - b1.y).coerceAtLeast(1f)
                    val shadeBoost = (((b2.x - b1.x) / edgeLen) * 0.13f).coerceIn(-0.08f, 0.15f)
                    val baseAlpha = if (sh.isBooleanCut) 0.16f else if (isSel) 0.36f else 0.28f
                    scratchWallPath.reset()
                    scratchWallPath.moveTo(b1.x, b1.y)
                    scratchWallPath.lineTo(b2.x, b2.y)
                    scratchWallPath.lineTo(t2.x, t2.y)
                    scratchWallPath.lineTo(t1.x, t1.y)
                    scratchWallPath.close()
                    drawPath(scratchWallPath, color.copy(alpha = (baseAlpha + shadeBoost).coerceIn(0.10f, 0.62f)), style = Fill)
                    if (!useFastLod && (count <= 14 || i % 3 == 0)) {
                        drawLine(color.copy(alpha = if (sh.isBooleanCut) 0.55f else 0.42f), b1, t1, 1.0f)
                    }
                }
            }
            if (!sh.closedRingLoop) {
                val capStroke = if (sh.isBooleanCut) {
                    Stroke(width = 2.0f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 5f)))
                } else {
                    Stroke(width = if (isSel) 2.6f else 1.8f)
                }
                if (!sh.isBooleanCut) {
                    drawPath(lastPath, color.copy(alpha = if (isSel) 0.44f else 0.34f), style = Fill)
                }
                drawPath(firstPath, color.copy(alpha = 0.55f), style = capStroke)
                drawPath(lastPath, if (isSel) Color.White else color, style = capStroke)
            } else if (isSel) {
                drawPath(firstPath, Color.White.copy(alpha = 0.7f), style = Stroke(width = 1.6f))
            }
            return@forEach
        }

        // Adaptive Geometry Cache + Interactive 3D-LOD:
        // Zero trig/slice recomputation during 3D orbit/zoom/pan!
        val rawSlices = geometryCache?.getSlices3D(sh, segs3D)
            ?: CadShapeEngine.buildExtrusionSlices(sh, circleSegments = segs3D)
        val slices = applyLiveClippingPlane(rawSlices, clipAxis, clipPositionMm)
        if (slices.isEmpty() || slices.first().worldPolygon.size < 3) return@forEach

        val projectedSlices = slices.map { sl ->
            sl.worldPolygon.map { p -> proj.project(p.x, p.y, sl.zMm) }
        }

        val bottomPath = fillPath(scratchBottomPath, projectedSlices.first())
        val topPath = fillPath(scratchTopPath, projectedSlices.last())

        if (sh.type == CadShapeType.HOLE) {
            drawPath(topPath, color, style = Stroke(width = 2.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 5f))))
            if (!useFastLod) {
                drawPath(bottomPath, color.copy(alpha = 0.55f), style = Stroke(width = 1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f))))
            }
            return@forEach
        }

        if (projectedSlices.size == 1) {
            drawPath(bottomPath, color.copy(alpha = if (isSel) 0.25f else 0.14f), style = Fill)
            drawPath(
                bottomPath,
                if (isSel) Color.White else color,
                style = Stroke(width = if (isSel) 2.6f else 1.8f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f)))
            )
            return@forEach
        }

        drawPath(bottomPath, color.copy(alpha = 0.14f), style = Fill)

        val texBmp = sh.textureUri?.let { textureBitmaps[it] }?.takeIf { !it.isRecycled }
        val mainLower = projectedSlices[0]
        val mainUpper = projectedSlices[1]
        val mainCount = minOf(mainLower.size, mainUpper.size)

        // Screen-space Backface Culling + Directional Flat Shading (~50% fewer drawPath calls!)
        for (s in 0 until projectedSlices.lastIndex) {
            val lower = projectedSlices[s]
            val upper = projectedSlices[s + 1]
            val count = minOf(lower.size, upper.size)
            val isBevelBand = s > 0
            val baseAlpha = if (isBevelBand) 0.36f else if (isOverhangWarn) 0.42f else 0.26f
            for (i in 0 until count) {
                val next = (i + 1) % count
                val b1 = lower[i]
                val b2 = lower[next]
                val t1 = upper[i]
                val t2 = upper[next]
                // 2D screen-space signed cross product: skip rear-facing quads completely!
                val cross = (b2.x - b1.x) * (t1.y - b1.y) - (b2.y - b1.y) * (t1.x - b1.x)
                if (cross >= 1.5f) continue

                // Lightweight directional shading factor from horizontal screen edge orientation
                val edgeLen = hypot(b2.x - b1.x, b2.y - b1.y).coerceAtLeast(1f)
                val shadeBoost = (((b2.x - b1.x) / edgeLen) * 0.12f).coerceIn(-0.08f, 0.14f)
                val quadAlpha = (baseAlpha + shadeBoost).coerceIn(0.14f, 0.58f)

                scratchWallPath.reset()
                scratchWallPath.moveTo(b1.x, b1.y)
                scratchWallPath.lineTo(b2.x, b2.y)
                scratchWallPath.lineTo(t2.x, t2.y)
                scratchWallPath.lineTo(t1.x, t1.y)
                scratchWallPath.close()
                drawPath(scratchWallPath, color.copy(alpha = quadAlpha), style = Fill)
                if (!useFastLod && (count <= 12 || i % 4 == 0)) {
                    drawLine(color.copy(alpha = 0.55f), b1, t1, 1.15f)
                }
            }
            if (isBevelBand && !useFastLod) {
                drawPath(fillPath(scratchWallPath, lower), color.copy(alpha = 0.55f), style = Stroke(width = 1.1f))
            }
        }

        // REAL 3D CYLINDRICAL / PERIMETER IMAGE WRAPPING (skipped only during active fast LOD drag for 60fps smoothness!)
        if (!useFastLod && texBmp != null && sh.textureWrapMode == CadTextureWrapMode.CYLINDER_WRAP && mainCount >= 3) {
            val nc = drawContext.canvas.nativeCanvas
            val shiftFrac = ((sh.textureRotationDeg % 360f) + 360f) % 360f / 360f
            val bw = texBmp.width.toFloat()
            val bh = texBmp.height.toFloat()

            // Collect front-facing vertical quads sorted back-to-front by average Y
            val frontQuads = (0 until mainCount).mapNotNull { i ->
                val next = (i + 1) % mainCount
                val b1 = mainLower[i]
                val b2 = mainLower[next]
                val t2 = mainUpper[next]
                val t1 = mainUpper[i]
                val cross = (b2.x - b1.x) * (t1.y - b1.y) - (b2.y - b1.y) * (t1.x - b1.x)
                if (cross < -2f) {
                    val avgY = (b1.y + b2.y + t1.y + t2.y) * 0.25f
                    Triple(i, avgY, arrayOf(t1, t2, b2, b1))
                } else null
            }.sortedBy { it.second }

            frontQuads.forEach { (i, _, quad) ->
                val uStart = ((i.toFloat() / mainCount.toFloat()) + shiftFrac) % 1f
                val uWidth = (1f / mainCount.toFloat())
                val srcX0 = (uStart * bw).coerceIn(0f, bw - 2f)
                val srcX1 = ((uStart + uWidth) * bw).coerceIn(srcX0 + 1f, bw)
                val srcPts = floatArrayOf(
                    srcX0, 0f,
                    srcX1, 0f,
                    srcX1, bh,
                    srcX0, bh
                )
                val dstPts = floatArrayOf(
                    quad[0].x, quad[0].y,
                    quad[1].x, quad[1].y,
                    quad[2].x, quad[2].y,
                    quad[3].x, quad[3].y
                )
                scratchAndroidClipPath.reset()
                scratchAndroidClipPath.moveTo(quad[0].x, quad[0].y)
                scratchAndroidClipPath.lineTo(quad[1].x, quad[1].y)
                scratchAndroidClipPath.lineTo(quad[2].x, quad[2].y)
                scratchAndroidClipPath.lineTo(quad[3].x, quad[3].y)
                scratchAndroidClipPath.close()
                if (polyMatrix.setPolyToPoly(srcPts, 0, dstPts, 0, 4)) {
                    nc.save()
                    nc.clipPath(scratchAndroidClipPath)
                    nc.drawBitmap(texBmp, polyMatrix, texPaint)
                    nc.restore()
                }
            }
        }

        // AUTO-SNAP IMAGE ONTO FRONT VERTICAL SIDE FACE
        if (texBmp != null && sh.textureWrapMode == CadTextureWrapMode.SIDE_FACE_SNAP && mainCount >= 3) {
            // Find the single widest/front-most side face quad
            var bestQuad: Array<Offset>? = null
            var bestScore = Float.NEGATIVE_INFINITY
            for (i in 0 until mainCount) {
                val next = (i + 1) % mainCount
                val b1 = mainLower[i]
                val b2 = mainLower[next]
                val t2 = mainUpper[next]
                val t1 = mainUpper[i]
                val cross = (b2.x - b1.x) * (t1.y - b1.y) - (b2.y - b1.y) * (t1.x - b1.x)
                if (cross < -2f) {
                    val widthPx = hypot(b2.x - b1.x, b2.y - b1.y)
                    val score = widthPx + (b1.y + b2.y) * 0.4f
                    if (score > bestScore) {
                        bestScore = score
                        bestQuad = arrayOf(t1, t2, b2, b1)
                    }
                }
            }
            if (bestQuad != null) {
                val bw = texBmp.width.toFloat()
                val bh = texBmp.height.toFloat()
                val srcPts = floatArrayOf(0f, 0f, bw, 0f, bw, bh, 0f, bh)
                val dstPts = floatArrayOf(
                    bestQuad[0].x, bestQuad[0].y,
                    bestQuad[1].x, bestQuad[1].y,
                    bestQuad[2].x, bestQuad[2].y,
                    bestQuad[3].x, bestQuad[3].y
                )
                if (polyMatrix.setPolyToPoly(srcPts, 0, dstPts, 0, 4)) {
                    val nc = drawContext.canvas.nativeCanvas
                    nc.save()
                    nc.drawBitmap(texBmp, polyMatrix, texPaint)
                    nc.restore()
                }
            }
        }

        drawPath(topPath, color.copy(alpha = if (isSel) 0.42f else 0.28f), style = Fill)

        // AUTO-SNAP IMAGE ONTO 3D TOP FACE (clipped cleanly to rounded corners/hex/L-bracket!)
        if (texBmp != null && sh.textureWrapMode == CadTextureWrapMode.TOP_FACE_SNAP) {
            val zTop = slices.last().zMm
            val hw = sh.widthMm * 0.5f
            val hh = sh.heightMm * 0.5f
            val rad = Math.toRadians((sh.rotationDeg + sh.textureRotationDeg).toDouble())
            val c = cos(rad).toFloat()
            val s = sin(rad).toFloat()
            fun rotTop(lx: Float, ly: Float): Offset =
                proj.project(sh.xMm + (lx * c - ly * s), sh.yMm + (lx * s + ly * c), zTop)

            val pTL = rotTop(-hw, -hh)
            val pTR = rotTop(hw, -hh)
            val pBR = rotTop(hw, hh)
            val pBL = rotTop(-hw, hh)

            val bw = texBmp.width.toFloat()
            val bh = texBmp.height.toFloat()
            val srcPts = floatArrayOf(0f, 0f, bw, 0f, bw, bh, 0f, bh)
            val dstPts = floatArrayOf(pTL.x, pTL.y, pTR.x, pTR.y, pBR.x, pBR.y, pBL.x, pBL.y)
            if (polyMatrix.setPolyToPoly(srcPts, 0, dstPts, 0, 4)) {
                val nc = drawContext.canvas.nativeCanvas
                nc.save()
                nc.clipPath(topPath.asAndroidPath())
                nc.drawBitmap(texBmp, polyMatrix, texPaint)
                nc.restore()
            }
        }

        drawPath(bottomPath, color.copy(alpha = 0.6f), style = Stroke(width = 1.4f))
        drawPath(topPath, if (isSel) Color.White else color, style = Stroke(width = if (isSel) 2.8f else 2f))

        // Glowing 3D Nano-SubWorld Core Marker on Top Face!
        if (sh.subWorldId != null) {
            val zTop = slices.last().zMm
            val coreCenter = proj.project(sh.xMm, sh.yMm, zTop)
            drawCircle(Color(0xFFA78BFA).copy(alpha = 0.38f), 12f, coreCenter)
            drawCircle(Color(0xFFE9D5FF), 5f, coreCenter)
        }
    }

    // 3D Technical Dimension Lines for Selected Shape (Toggleable!)
    if (showDimensions && selectedShapeId != null) {
        val sel = shapes.firstOrNull { it.id == selectedShapeId } ?: return
        val hw = sel.widthMm * 0.5f
        val hh = sel.heightMm * 0.5f
        val z0 = sel.zOffsetMm
        val zTop = z0 + CadShapeEngine.effectiveExtrudeDepth(sel)
        val off = 6.5f

        val xCol = Color(CadDimAxis.WIDTH_X.colorHex)
        val xStroke = if (activeDimAxis == CadDimAxis.WIDTH_X) 3.4f else 2.0f
        val xA = proj.project(sel.xMm - hw, sel.yMm + hh + off, z0)
        val xB = proj.project(sel.xMm + hw, sel.yMm + hh + off, z0)
        drawLine(xCol.copy(alpha = 0.45f), proj.project(sel.xMm - hw, sel.yMm + hh, z0), xA, 1.2f)
        drawLine(xCol.copy(alpha = 0.45f), proj.project(sel.xMm + hw, sel.yMm + hh, z0), xB, 1.2f)
        drawLine(xCol, xA, xB, xStroke)
        drawCircle(xCol, 3.5f, xA)
        drawCircle(xCol, 3.5f, xB)

        if (sel.type != CadShapeType.HOLE && sel.type != CadShapeType.HEXAGON) {
            val yCol = Color(CadDimAxis.HEIGHT_Y.colorHex)
            val yStroke = if (activeDimAxis == CadDimAxis.HEIGHT_Y) 3.4f else 2.0f
            val yA = proj.project(sel.xMm + hw + off, sel.yMm - hh, z0)
            val yB = proj.project(sel.xMm + hw + off, sel.yMm + hh, z0)
            drawLine(yCol.copy(alpha = 0.45f), proj.project(sel.xMm + hw, sel.yMm - hh, z0), yA, 1.2f)
            drawLine(yCol.copy(alpha = 0.45f), proj.project(sel.xMm + hw, sel.yMm + hh, z0), yB, 1.2f)
            drawLine(yCol, yA, yB, yStroke)
            drawCircle(yCol, 3.5f, yA)
            drawCircle(yCol, 3.5f, yB)
        }

        val zCol = Color(CadDimAxis.DEPTH_Z.colorHex)
        val zStroke = if (activeDimAxis == CadDimAxis.DEPTH_Z) 3.4f else 2.0f
        val zA = proj.project(sel.xMm + hw + off, sel.yMm - hh, z0)
        val zB = proj.project(sel.xMm + hw + off, sel.yMm - hh, zTop)
        drawLine(zCol.copy(alpha = 0.45f), proj.project(sel.xMm + hw, sel.yMm - hh, z0), zA, 1.2f)
        drawLine(zCol.copy(alpha = 0.45f), proj.project(sel.xMm + hw, sel.yMm - hh, zTop), zB, 1.2f)
        drawLine(zCol, zA, zB, zStroke)
        drawCircle(zCol, 3.5f, zA)
        drawCircle(zCol, 3.5f, zB)
    }

    // Highlighted 3D Object Edge Preview (for Sweep / Extrude-Cut along edge!)
    if (highlightedEdgePath3D.size >= 2) {
        val projEdge = highlightedEdgePath3D.map { proj.project(it.x, it.y, it.z) }
        scratchWallPath.reset()
        projEdge.forEachIndexed { idx, pt ->
            if (idx == 0) scratchWallPath.moveTo(pt.x, pt.y) else scratchWallPath.lineTo(pt.x, pt.y)
        }
        if (highlightedEdgeClosed) scratchWallPath.close()
        drawPath(scratchWallPath, Color(0xFFF59E0B).copy(alpha = 0.32f), style = Stroke(width = 8.5f))
        drawPath(scratchWallPath, Color(0xFFFDE047), style = Stroke(width = 3.2f))
        drawCircle(Color(0xFFFDE047), 5.5f, projEdge.first())
        if (!highlightedEdgeClosed) {
            drawCircle(Color(0xFF22D3EE), 5.5f, projEdge.last())
        }
    }

    // Interactive 3D Transform & Push/Pull Gizmo on Selected Object (X / Y / Z-Extrude / Rotate)
    if (show3DGizmo && selectedShapeId != null) {
        val sel = shapes.firstOrNull { it.id == selectedShapeId }
        if (sel != null) {
            val zTop = sel.zOffsetMm + CadShapeEngine.effectiveExtrudeDepth(sel)
            val zMid = sel.zOffsetMm + CadShapeEngine.effectiveExtrudeDepth(sel) * 0.5f
            val armLen = (maxOf(sel.widthMm, sel.heightMm) * 0.5f + 14f).coerceIn(18f, 46f)
            val cMid = proj.project(sel.xMm, sel.yMm, zMid)
            val cTop = proj.project(sel.xMm, sel.yMm, zTop)
            val hX = proj.project(sel.xMm + armLen, sel.yMm, zMid)
            val hY = proj.project(sel.xMm, sel.yMm + armLen, zMid)
            val hZ = proj.project(sel.xMm, sel.yMm, zTop + 14f)
            val hR = proj.project(sel.xMm - armLen * 0.85f, sel.yMm + armLen * 0.65f, zTop)

            // X-Axis Arrow (Cyan)
            drawLine(Color(0xFF38BDF8), cMid, hX, 3.0f)
            drawCircle(Color(0xFF0A1424), 10.5f, hX)
            drawCircle(Color(0xFF38BDF8), 10.5f, hX, style = Stroke(width = 2.4f))
            drawCircle(Color(0xFF38BDF8), 4.2f, hX)

            // Y-Axis Arrow (Emerald)
            drawLine(Color(0xFF34D399), cMid, hY, 3.0f)
            drawCircle(Color(0xFF0A1424), 10.5f, hY)
            drawCircle(Color(0xFF34D399), 10.5f, hY, style = Stroke(width = 2.4f))
            drawCircle(Color(0xFF34D399), 4.2f, hY)

            // Z Push/Pull Extrude Handle (Amber)
            drawLine(Color(0xFFFBBF24), cTop, hZ, 3.4f)
            drawCircle(Color(0xFF0A1424), 11.5f, hZ)
            drawCircle(Color(0xFFFBBF24), 11.5f, hZ, style = Stroke(width = 2.8f))
            drawCircle(Color(0xFFFDE047), 4.8f, hZ)

            // Rotate Handle (Violet)
            drawLine(Color(0xFFA78BFA).copy(alpha = 0.7f), cTop, hR, 2.0f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f)))
            drawCircle(Color(0xFF0A1424), 10.0f, hR)
            drawCircle(Color(0xFFA78BFA), 10.0f, hR, style = Stroke(width = 2.4f))
            drawCircle(Color(0xFFC4B5FD), 3.8f, hR)
        }
    }
}

private data class CadGeoCacheKey(
    val shape: CadShapeItem,
    val segments: Int
)

/**
 * Adaptive Per-Shape Polygon & 3D Extrusion Slice Cache.
 * Caches world-space outlines and extrusion slices keyed by (CadShapeItem, segmentCount)
 * so 3D camera orbit/zoom/pan incurs zero geometry rebuilds and dragging 1 shape only
 * recomputes that single shape.
 */
private class CadAdaptiveGeometryCache {
    private val outlineCache2D = HashMap<CadGeoCacheKey, List<CadPoint2D>>(64)
    private val slicesCache3D = HashMap<CadGeoCacheKey, List<CadExtrusionSlice>>(64)
    private val ringsCache3D = HashMap<CadGeoCacheKey, List<CadRing3D>>(64)

    fun getOutline2D(shape: CadShapeItem, segments: Int): List<CadPoint2D> {
        val key = CadGeoCacheKey(shape, segments)
        return outlineCache2D.getOrPut(key) {
            CadShapeEngine.worldOutlinePoints(shape, segments)
        }
    }

    fun getSlices3D(shape: CadShapeItem, segments: Int): List<CadExtrusionSlice> {
        val key = CadGeoCacheKey(shape, segments)
        return slicesCache3D.getOrPut(key) {
            CadShapeEngine.buildExtrusionSlices(shape, circleSegments = segments)
        }
    }

    fun getRings3D(shape: CadShapeItem, segments: Int): List<CadRing3D> {
        val key = CadGeoCacheKey(shape, segments)
        return ringsCache3D.getOrPut(key) {
            CadShapeEngine.buildWorldRings3D(shape, circleSegments = segments)
        }
    }

    fun pruneUnused(activeShapes: List<CadShapeItem>) {
        if (outlineCache2D.size <= 120 && slicesCache3D.size <= 120 && ringsCache3D.size <= 120) return
        val live = activeShapes.toHashSet()
        outlineCache2D.keys.removeAll { it.shape !in live }
        slicesCache3D.keys.removeAll { it.shape !in live }
        ringsCache3D.keys.removeAll { it.shape !in live }
    }
}

private fun applyLiveClippingPlane(
    slices: List<CadExtrusionSlice>,
    axis: CadClipAxis,
    clipMm: Float
): List<CadExtrusionSlice> {
    if (axis == CadClipAxis.OFF || slices.isEmpty()) return slices
    return when (axis) {
        CadClipAxis.Z -> {
            val minZ = slices.first().zMm
            if (minZ > clipMm) return emptyList()
            val out = mutableListOf<CadExtrusionSlice>()
            for (i in slices.indices) {
                val sl = slices[i]
                if (sl.zMm <= clipMm) {
                    out += sl
                } else {
                    if (out.isNotEmpty() && out.last().zMm < clipMm - 0.01f) {
                        out += sl.copy(zMm = clipMm)
                    }
                    break
                }
            }
            if (out.size == 1 && slices.size > 1) {
                out += out.first().copy(zMm = clipMm.coerceAtLeast(minZ + 0.05f))
            }
            out
        }
        CadClipAxis.X -> {
            val clipped = slices.mapNotNull { sl ->
                val poly = clipPolygonHalfPlane(sl.worldPolygon, isX = true, maxVal = clipMm)
                if (poly.size >= 3) sl.copy(worldPolygon = poly) else null
            }
            clipped
        }
        CadClipAxis.Y -> {
            val clipped = slices.mapNotNull { sl ->
                val poly = clipPolygonHalfPlane(sl.worldPolygon, isX = false, maxVal = clipMm)
                if (poly.size >= 3) sl.copy(worldPolygon = poly) else null
            }
            clipped
        }
        CadClipAxis.OFF -> slices
    }
}

private fun clipPolygonHalfPlane(
    polygon: List<CadPoint2D>,
    isX: Boolean,
    maxVal: Float
): List<CadPoint2D> {
    if (polygon.size < 3) return emptyList()
    val result = ArrayList<CadPoint2D>(polygon.size + 2)
    fun inside(p: CadPoint2D): Boolean = (if (isX) p.x else p.y) <= maxVal
    fun intersect(a: CadPoint2D, b: CadPoint2D): CadPoint2D {
        val av = if (isX) a.x else a.y
        val bv = if (isX) b.x else b.y
        val denom = bv - av
        val t = if (abs(denom) < 1e-6f) 0f else ((maxVal - av) / denom).coerceIn(0f, 1f)
        return CadPoint2D(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
    }
    var prev = polygon.last()
    var prevInside = inside(prev)
    for (curr in polygon) {
        val currInside = inside(curr)
        if (currInside) {
            if (!prevInside) result += intersect(prev, curr)
            result += curr
        } else if (prevInside) {
            result += intersect(prev, curr)
        }
        prev = curr
        prevInside = currInside
    }
    return result
}

