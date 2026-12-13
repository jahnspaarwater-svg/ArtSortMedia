package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.AppSettings
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Shared runtime configuration provided at the app root via [LocalStudioRuntimeConfig].
 * Keeps all creative editors, pie menus, multi-touch gestures, CAD precision/snapping,
 * and rendering/LOD optimizations synchronized with zero prop-drilling overhead.
 */
@Immutable
data class StudioRuntimeConfig(
    val pieMenuEnabled: Boolean = true,
    val pieMenuShowTriggerPill: Boolean = true,
    val pieMenuSizeMode: Int = 1, // 0=Kompakt, 1=Standard, 2=Groß
    val hapticFeedbackEnabled: Boolean = true,
    val twoFingerTapWindowMs: Int = 420,
    val cadDefaultGridStepMm: Float = 0.01f,
    val cadAngleSnapDeg: Float = 22.5f, // 45° / 22.5° / 0.5°
    val cadAutoGroundOnImport: Boolean = true,
    val cadDefaultMaterial: String = "PLA",
    val perfEcoRenderMode: Boolean = false,
    val perfLodDuringDrag: Boolean = true,
    val perfSmartImageCacheMb: Int = 96,
    val pieMenuCustomMacrosCsv: String = PieMenuMacro.DEFAULT_CSV,
    val threeFingerCommandPaletteEnabled: Boolean = true
) {
    companion object {
        fun fromSettings(s: AppSettings): StudioRuntimeConfig = StudioRuntimeConfig(
            pieMenuEnabled = s.pieMenuEnabled,
            pieMenuShowTriggerPill = s.pieMenuShowTriggerPill,
            pieMenuSizeMode = s.pieMenuSizeMode.coerceIn(0, 2),
            hapticFeedbackEnabled = s.hapticFeedbackEnabled,
            twoFingerTapWindowMs = s.twoFingerTapWindowMs.coerceIn(260, 650),
            cadDefaultGridStepMm = s.cadDefaultGridStepMm.coerceIn(0.01f, 5.0f),
            cadAngleSnapDeg = s.cadAngleSnapDeg.coerceIn(0.5f, 45.0f),
            cadAutoGroundOnImport = s.cadAutoGroundOnImport,
            cadDefaultMaterial = s.cadDefaultMaterial,
            perfEcoRenderMode = s.perfEcoRenderMode,
            perfLodDuringDrag = s.perfLodDuringDrag,
            perfSmartImageCacheMb = s.perfSmartImageCacheMb.coerceIn(32, 256),
            pieMenuCustomMacrosCsv = s.pieMenuCustomMacrosCsv,
            threeFingerCommandPaletteEnabled = s.threeFingerCommandPaletteEnabled
        )
    }
}

val LocalStudioRuntimeConfig = compositionLocalOf { StudioRuntimeConfig() }
val LocalPieMacroExecutor = compositionLocalOf<(PieMenuMacro) -> Unit> { {} }

/**
 * Unified Radial Pie Menu Node (Shared Common Denominator across ALL Creative Editors:
 * 3D-CAD, Bild-Editor Pro, Infinity Canvas, Multi-Track Video Studio, Markdown, Web-Canvas, Audio-Toolbox).
 */
@Immutable
data class RadialPieNode(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val accentHex: Long,
    val active: Boolean = false,
    val enabled: Boolean = true
)

/**
 * A ring of radial actions (e.g. Ring 1: Werkzeuge / Zeichnen, Ring 2: Aktionen / 3D-Tools / Clip).
 */
@Immutable
data class RadialPieRing(
    val label: String,
    val accentHex: Long,
    val nodes: List<RadialPieNode>
)

/**
 * Optional quick button in the bottom bar of the radial pie menu (e.g. "Löschen" when an object is selected in CAD).
 */
@Immutable
data class RadialPieExtraAction(
    val label: String,
    val icon: ImageVector,
    val accentHex: Long,
    val testTagName: String = "universal_pie_extra_action",
    val onClick: () -> Unit
)

/**
 * Compact floating trigger pill used in editors to give a discoverable 1-tap alternative
 * alongside the pinch-safe 2-Finger-Tap gesture (`Modifier.twoFingerContextMenu`).
 * Automatically respects global [LocalStudioRuntimeConfig] (hides when Pi-Menü or pill is disabled).
 */
@Composable
fun RadialPieTriggerPill(
    label: String = "Pi-Menü",
    accent: Color = Color(0xFF38BDF8),
    testTagName: String = "universal_pie_trigger_btn",
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cfg = LocalStudioRuntimeConfig.current
    if (!cfg.pieMenuEnabled || !cfg.pieMenuShowTriggerPill) return

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = Color(0xFF0E1526).copy(alpha = 0.90f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
        shadowElevation = if (cfg.perfEcoRenderMode) 1.dp else 6.dp,
        modifier = modifier.testTag(testTagName)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1
            )
        }
    }
}

/**
 * Universal Radial Pie Menu Overlay:
 * - Triggered by 2-Finger-Tap anywhere on the editor stage or via [RadialPieTriggerPill].
 * - Clamps cleanly inside [viewportWidthPx] x [viewportHeightPx] so nodes never clip.
 * - Adapts size/radius automatically from [LocalStudioRuntimeConfig.pieMenuSizeMode] (Kompakt/Standard/Groß).
 * - Respects [LocalStudioRuntimeConfig.hapticFeedbackEnabled] & [LocalStudioRuntimeConfig.perfEcoRenderMode].
 * - Center hub toggles between rings (e.g., Zeichnen <-> 3D-Tools / Werkzeuge <-> Aktionen).
 */
@Composable
fun UniversalRadialPieMenuOverlay(
    anchorPx: Offset,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    rings: List<RadialPieRing>,
    initialRingIndex: Int = 0,
    titleHint: String = "2-Finger-Tipp • Pi-Menü",
    extraBottomAction: RadialPieExtraAction? = null,
    onSelectNode: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val cfg = LocalStudioRuntimeConfig.current
    if (!cfg.pieMenuEnabled || rings.isEmpty()) return

    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    var ringIndex by remember(rings.size, initialRingIndex) {
        mutableIntStateOf(initialRingIndex.coerceIn(0, rings.lastIndex))
    }
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }

    val scaleAnim by animateFloatAsState(
        targetValue = if (appeared) 1f else 0.74f,
        animationSpec = if (cfg.perfEcoRenderMode) {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh)
        } else {
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
        },
        label = "universal_pie_scale"
    )

    val activeRing = rings[ringIndex.coerceIn(0, rings.lastIndex)]
    val ringAccent = Color(activeRing.accentHex)

    // Responsive sizing from global settings (0=Kompakt, 1=Standard, 2=Groß)
    val radiusDp = when (cfg.pieMenuSizeMode) {
        0 -> 94.dp
        2 -> 126.dp
        else -> 112.dp
    }
    val nodeSizeDp = when (cfg.pieMenuSizeMode) {
        0 -> 50.dp
        2 -> 62.dp
        else -> 56.dp
    }
    val hubSizeDp = when (cfg.pieMenuSizeMode) {
        0 -> 68.dp
        2 -> 84.dp
        else -> 76.dp
    }
    val marginDp = radiusDp + nodeSizeDp / 2 + 16.dp

    val radiusPx = with(density) { radiusDp.toPx() }
    val nodeSizePx = with(density) { nodeSizeDp.toPx() }
    val hubSizePx = with(density) { hubSizeDp.toPx() }
    val marginPx = with(density) { marginDp.toPx() }

    val safeW = viewportWidthPx.coerceAtLeast(marginPx * 2f + 16f)
    val safeH = viewportHeightPx.coerceAtLeast(marginPx * 2f + 48f)
    val rawCenterX = if (anchorPx == Offset.Zero) safeW / 2f else anchorPx.x
    val rawCenterY = if (anchorPx == Offset.Zero) safeH / 2f else anchorPx.y
    val centerX = rawCenterX.coerceIn(marginPx, (safeW - marginPx).coerceAtLeast(marginPx))
    val centerY = rawCenterY.coerceIn(marginPx, (safeH - marginPx - with(density) { 42.dp.toPx() }).coerceAtLeast(marginPx))

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(92f)
            .background(Color.Black.copy(alpha = 0.56f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .testTag("universal_pie_scrim")
    ) {
        // Radial background halo + spokes
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(centerX, centerY)
            val outerR = radiusPx * scaleAnim + nodeSizePx * 0.58f
            if (!cfg.perfEcoRenderMode) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            ringAccent.copy(alpha = 0.24f),
                            Color(0xFF0A101F).copy(alpha = 0.88f),
                            Color.Transparent
                        ),
                        center = c,
                        radius = outerR + 28f
                    ),
                    radius = outerR + 28f,
                    center = c
                )
            } else {
                drawCircle(
                    color = Color(0xFF0A101F).copy(alpha = 0.82f),
                    radius = outerR + 12f,
                    center = c
                )
            }
            drawCircle(
                color = ringAccent.copy(alpha = 0.42f),
                radius = radiusPx * scaleAnim,
                center = c,
                style = Stroke(width = 2.2f)
            )
            val count = activeRing.nodes.size.coerceAtLeast(1)
            activeRing.nodes.forEachIndexed { idx, node ->
                val angle = -PI / 2.0 + (2.0 * PI * idx / count)
                val sx = centerX + (hubSizePx * 0.48f) * cos(angle).toFloat()
                val sy = centerY + (hubSizePx * 0.48f) * sin(angle).toFloat()
                val ex = centerX + (radiusPx * scaleAnim - nodeSizePx * 0.46f) * cos(angle).toFloat()
                val ey = centerY + (radiusPx * scaleAnim - nodeSizePx * 0.46f) * sin(angle).toFloat()
                drawLine(
                    color = if (node.active) Color(node.accentHex).copy(alpha = 0.85f)
                    else Color.White.copy(alpha = 0.16f),
                    start = Offset(sx, sy),
                    end = Offset(ex, ey),
                    strokeWidth = if (node.active) 3.2f else 1.5f,
                    cap = StrokeCap.Round
                )
            }
        }

        // Radial Action Nodes
        val count = activeRing.nodes.size.coerceAtLeast(1)
        activeRing.nodes.forEachIndexed { idx, node ->
            val angle = -PI / 2.0 + (2.0 * PI * idx / count)
            val nx = centerX + radiusPx * scaleAnim * cos(angle).toFloat()
            val ny = centerY + radiusPx * scaleAnim * sin(angle).toFloat()
            val nodeAccent = Color(node.accentHex)

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (nx - nodeSizePx / 2f).roundToInt(),
                            (ny - nodeSizePx / 2f).roundToInt()
                        )
                    }
                    .scale(scaleAnim)
            ) {
                Surface(
                    onClick = {
                        if (node.enabled) {
                            if (cfg.hapticFeedbackEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            onSelectNode(node.id)
                            onDismiss()
                        }
                    },
                    shape = CircleShape,
                    color = when {
                        !node.enabled -> Color(0xFF0E1422).copy(alpha = 0.65f)
                        node.active -> nodeAccent.copy(alpha = 0.36f)
                        else -> Color(0xFF10182B).copy(alpha = 0.96f)
                    },
                    border = BorderStroke(
                        width = if (node.active) 2.2.dp else 1.2.dp,
                        color = if (!node.enabled) Color.White.copy(alpha = 0.14f)
                        else if (node.active) nodeAccent
                        else nodeAccent.copy(alpha = 0.62f)
                    ),
                    shadowElevation = if (cfg.perfEcoRenderMode) 0.dp else if (node.active) 10.dp else 4.dp,
                    modifier = Modifier
                        .size(nodeSizeDp)
                        .testTag("pie_node_${node.id}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = node.icon,
                            contentDescription = node.label,
                            tint = if (!node.enabled) Color(0xFF64748B)
                            else if (node.active) Color.White
                            else nodeAccent,
                            modifier = Modifier.size(if (cfg.pieMenuSizeMode == 0) 21.dp else 24.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xFF090E1B).copy(alpha = 0.90f),
                    border = BorderStroke(
                        0.8.dp,
                        if (node.active) nodeAccent.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.14f)
                    ),
                    modifier = Modifier.padding(top = 3.dp)
                ) {
                    Text(
                        text = node.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = if (node.active) FontWeight.Bold else FontWeight.Medium,
                        color = if (!node.enabled) Color(0xFF64748B) else Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }

        // Center Hub: Switch Ring (or Close if only 1 ring)
        Surface(
            onClick = {
                if (cfg.hapticFeedbackEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                if (rings.size > 1) {
                    ringIndex = (ringIndex + 1) % rings.size
                } else {
                    onDismiss()
                }
            },
            shape = CircleShape,
            color = Color(0xFF0C1426).copy(alpha = 0.98f),
            border = BorderStroke(2.dp, ringAccent),
            shadowElevation = if (cfg.perfEcoRenderMode) 2.dp else 12.dp,
            modifier = Modifier
                .offset {
                    IntOffset(
                        (centerX - hubSizePx / 2f).roundToInt(),
                        (centerY - hubSizePx / 2f).roundToInt()
                    )
                }
                .size(hubSizeDp)
                .scale(scaleAnim)
                .testTag("universal_pie_center_hub")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (rings.size > 1) Icons.Filled.SwapHoriz else Icons.Filled.Close,
                    contentDescription = activeRing.label,
                    tint = ringAccent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = activeRing.label,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (rings.size > 1) {
                    val nextLabel = rings[(ringIndex + 1) % rings.size].label
                    Text(
                        text = "→ $nextLabel",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                        color = Color(0xFF94A3B8),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Bottom Ring Switcher Pill + Customizable Macro Favorites + Optional Extra Action + Close Button
        val macroExecutor = LocalPieMacroExecutor.current
        val customMacros = remember(cfg.pieMenuCustomMacrosCsv) {
            PieMenuMacro.parseCsv(cfg.pieMenuCustomMacrosCsv).take(4)
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp)
        ) {
            if (customMacros.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    customMacros.forEach { macro ->
                        val mAccent = Color(macro.accentHex)
                        Surface(
                            onClick = {
                                if (cfg.hapticFeedbackEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onDismiss()
                                macroExecutor(macro)
                            },
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFF0C1426).copy(alpha = 0.94f),
                            border = BorderStroke(1.dp, mAccent.copy(alpha = 0.55f)),
                            modifier = Modifier.testTag("pie_macro_${macro.id.lowercase()}")
                        ) {
                            Text(
                                text = "★ ${macro.shortLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = mAccent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xFF0B1120).copy(alpha = 0.94f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    rings.forEachIndexed { idx, ring ->
                        val selected = idx == ringIndex
                        val accent = Color(ring.accentHex)
                        Surface(
                            onClick = {
                                if (cfg.hapticFeedbackEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                ringIndex = idx
                            },
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) accent.copy(alpha = 0.28f) else Color.Transparent,
                            border = if (selected) BorderStroke(1.dp, accent) else null,
                            modifier = Modifier.testTag("universal_pie_ring_tab_$idx")
                        ) {
                            Text(
                                text = ring.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else Color(0xFF94A3B8),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                    if (extraBottomAction != null) {
                        val extraTint = Color(extraBottomAction.accentHex)
                        Surface(
                            onClick = {
                                if (cfg.hapticFeedbackEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                extraBottomAction.onClick()
                                onDismiss()
                            },
                            shape = RoundedCornerShape(999.dp),
                            color = extraTint.copy(alpha = 0.20f),
                            border = BorderStroke(1.dp, extraTint.copy(alpha = 0.65f)),
                            modifier = Modifier.testTag(extraBottomAction.testTagName)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(extraBottomAction.icon, extraBottomAction.label, tint = extraTint, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = extraBottomAction.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = extraTint
                                )
                            }
                        }
                    }
                    Surface(
                        onClick = onDismiss,
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.08f),
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("universal_pie_close_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Pi-Menü schließen",
                                tint = Color(0xFFCBD5E1),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
            Text(
                text = titleHint,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF94A3B8)
            )
        }
    }
}
