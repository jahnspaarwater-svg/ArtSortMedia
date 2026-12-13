package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.SurroundSound
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * ============================================================================
 * UNIVERSAL FLOATING BUTTON CORE ("Schaltplan-Bus")
 * ============================================================================
 * Shared gesture physics, grid-snap, haptics, drag-name badge, and visual Orb
 * used by ALL floating buttons across SwipeDeck:
 * - Dashboard Hub Button
 * - Playlist Floating Buttons
 * - Explorer Preset Floating Buttons
 * - Instant Capture Hub & Capture Preset Buttons
 * - Universal Action Floating Buttons (any app module pinned directly on screen!)
 */

data class UniversalFloatingShortcut(
    val routeKey: String,
    val label: String,
    val colorHex: Long,
    val offsetX: Float = -1f,
    val offsetY: Float = -1f
) {
    companion object {
        fun parseJson(raw: String): List<UniversalFloatingShortcut> {
            if (raw.isBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val key = obj.optString("routeKey").trim()
                        if (key.isEmpty()) continue
                        val meta = universalRouteMeta(key)
                        add(
                            UniversalFloatingShortcut(
                                routeKey = key,
                                label = obj.optString("label", meta.shortLabel).ifBlank { meta.shortLabel },
                                colorHex = obj.optLong("colorHex", meta.colorHex),
                                offsetX = obj.optDouble("offsetX", -1.0).toFloat(),
                                offsetY = obj.optDouble("offsetY", -1.0).toFloat()
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }

        fun toJson(items: List<UniversalFloatingShortcut>): String {
            val arr = JSONArray()
            items.distinctBy { it.routeKey }.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("routeKey", item.routeKey)
                        put("label", item.label)
                        put("colorHex", item.colorHex)
                        put("offsetX", item.offsetX.toDouble())
                        put("offsetY", item.offsetY.toDouble())
                    }
                )
            }
            return arr.toString()
        }
    }
}

data class UniversalRouteMeta(
    val routeKey: String,
    val shortLabel: String,
    val icon: ImageVector,
    val colorHex: Long
)

fun universalRouteMeta(routeKey: String): UniversalRouteMeta = when (routeKey) {
    "FILES" -> UniversalRouteMeta(routeKey, "Explorer", Icons.Filled.FolderOpen, 0xFFFBBF24L)
    "IMAGE" -> UniversalRouteMeta(routeKey, "Bilder", Icons.Filled.Image, 0xFF38BDF8L)
    "VIDEO" -> UniversalRouteMeta(routeKey, "Videos", Icons.Filled.Videocam, 0xFFA855F7L)
    "AUDIO" -> UniversalRouteMeta(routeKey, "Audio", Icons.Filled.AudioFile, 0xFF34D399L)
    "DECK" -> UniversalRouteMeta(routeKey, "4× Deck", Icons.Filled.Dashboard, 0xFFF97316L)
    "TEXT" -> UniversalRouteMeta(routeKey, "Text", Icons.Filled.Description, 0xFF60A5FAL)
    "STUDIO" -> UniversalRouteMeta(routeKey, "Studio", Icons.Filled.Layers, 0xFFEC4899L)
    "CAD" -> UniversalRouteMeta(routeKey, "CAD", Icons.Filled.ViewInAr, 0xFF2DD4BFL)
    "LIBRARY_3D" -> UniversalRouteMeta(routeKey, "3D-Bib", Icons.Filled.ViewInAr, 0xFF38BDF8L)
    "CONVERTER" -> UniversalRouteMeta(routeKey, "Konvert", Icons.Filled.SwapHoriz, 0xFF38BDF8L)
    "INFINITY_CANVAS" -> UniversalRouteMeta(routeKey, "∞ Malen", Icons.Filled.AllInclusive, 0xFFC084FCL)
    "AUDIO_TOOLBOX" -> UniversalRouteMeta(routeKey, "3D/8D", Icons.Filled.SurroundSound, 0xFF8B5CF6L)
    "QR_COLOR" -> UniversalRouteMeta(routeKey, "QR/Farbe", Icons.Filled.QrCode2, 0xFF34D399L)
    "WEB" -> UniversalRouteMeta(routeKey, "Web", Icons.Filled.Language, 0xFF06B6D4L)
    "WEB_BROWSER" -> UniversalRouteMeta(routeKey, "Browser", Icons.Filled.Public, 0xFF22D3EEL)
    "MD" -> UniversalRouteMeta(routeKey, "Notizen", Icons.Filled.EditNote, 0xFF818CF8L)
    "KITCHEN_RECIPE" -> UniversalRouteMeta(routeKey, "Rezepte", Icons.Filled.RestaurantMenu, 0xFF10B981L)
    "KITCHEN_PREP" -> UniversalRouteMeta(routeKey, "Food-Prep", Icons.Filled.CalendarMonth, 0xFF34D399L)
    "KITCHEN_TIMERS" -> UniversalRouteMeta(routeKey, "Timer", Icons.Filled.Timer, 0xFFF59E0BL)
    "TOOLS_SHOPPING" -> UniversalRouteMeta(routeKey, "Einkauf", Icons.Filled.ShoppingCart, 0xFF34D399L)
    "TOOLS_BUDGET" -> UniversalRouteMeta(routeKey, "Budget", Icons.Filled.AccountBalanceWallet, 0xFF38BDF8L)
    "TOOLS_CALC" -> UniversalRouteMeta(routeKey, "Rechner", Icons.Filled.Calculate, 0xFFA78BFAL)
    "TOOLS_READER" -> UniversalRouteMeta(routeKey, "Reader", Icons.Filled.MenuBook, 0xFFF87171L)
    "TOOLS_SENSORS" -> UniversalRouteMeta(routeKey, "Sensoren", Icons.Filled.Explore, 0xFFFBBF24L)
    "PLAYLISTS" -> UniversalRouteMeta(routeKey, "Playlists", Icons.Filled.QueueMusic, 0xFFF472B6L)
    "CAPTURE_SETTINGS" -> UniversalRouteMeta(routeKey, "Aufnahme", Icons.Filled.RadioButtonChecked, 0xFFEF4444L)
    "SETTINGS" -> UniversalRouteMeta(routeKey, "Setup", Icons.Filled.Settings, 0xFF94A3B8L)
    else -> UniversalRouteMeta(routeKey, "Hub", Icons.Filled.Apps, 0xFF38BDF8L)
}

fun snapFloatingOffset(value: Float, step: Float = 24f): Float =
    (value / step).roundToInt() * step

/**
 * Single unified Floating Button gesture modifier:
 * - Short Tap: [onTap]
 * - Hold ([holdDurationMs]): [onHold]
 * - Drag (when ![locked]): [onDragStart], [onDragDelta], [onDragEnd]
 * All callbacks use [rememberUpdatedState] so stale closures are impossible.
 */
fun Modifier.universalFloatingGestures(
    gestureKey: Any,
    locked: Boolean,
    hapticEnabled: Boolean = true,
    holdDurationMs: Long = 650L,
    dragSlopPx: Float = 16f,
    onInteraction: () -> Unit = {},
    onDragStart: () -> Unit = {},
    onDragDelta: (dx: Float, dy: Float) -> Unit,
    onDragEnd: () -> Unit,
    onTap: () -> Unit,
    onHold: () -> Unit
): Modifier = composed {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    val latestLocked by rememberUpdatedState(locked)
    val latestHaptic by rememberUpdatedState(hapticEnabled)
    val latestHoldMs by rememberUpdatedState(holdDurationMs)
    val latestInteraction by rememberUpdatedState(onInteraction)
    val latestDragStart by rememberUpdatedState(onDragStart)
    val latestDragDelta by rememberUpdatedState(onDragDelta)
    val latestDragEnd by rememberUpdatedState(onDragEnd)
    val latestTap by rememberUpdatedState(onTap)
    val latestHold by rememberUpdatedState(onHold)

    this.pointerInput(gestureKey) {
        val slop = if (dragSlopPx > 0f) dragSlopPx else viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            latestInteraction()
            var moved = false
            var holdFired = false
            var releasedNormally = false
            var totalDx = 0f
            var totalDy = 0f

            val holdJob = scope.launch {
                delay(latestHoldMs.coerceIn(300L, 1400L))
                if (!moved) {
                    holdFired = true
                    if (latestHaptic) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    latestHold()
                }
            }

            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id }
                        ?: event.changes.firstOrNull()
                        ?: break
                    if (!change.pressed) {
                        releasedNormally = true
                        if (moved || holdFired) change.consume()
                        break
                    }
                    if (holdFired) {
                        change.consume()
                        continue
                    }
                    val delta = change.positionChange()
                    totalDx += delta.x
                    totalDy += delta.y
                    if (!moved && hypot(totalDx.toDouble(), totalDy.toDouble()) > slop) {
                        holdJob.cancel()
                        if (!latestLocked) {
                            moved = true
                            if (latestHaptic) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            latestDragStart()
                        }
                    }
                    if (moved && !latestLocked) {
                        latestInteraction()
                        latestDragDelta(delta.x, delta.y)
                        change.consume()
                    }
                }
            } finally {
                holdJob.cancel()
                if (moved) {
                    latestDragEnd()
                } else if (!holdFired && releasedNormally) {
                    if (latestHaptic) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    latestTap()
                }
            }
        }
    }
}

/**
 * Shared live drag badge shown above any floating button while dragging.
 */
@Composable
fun UniversalFloatingDragBadge(
    visible: Boolean,
    label: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    badgeTestTag: String? = null
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(initialScale = 0.85f),
        exit = fadeOut() + scaleOut(targetScale = 0.85f)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFF0E1320).copy(alpha = 0.96f),
            shadowElevation = 10.dp,
            modifier = modifier
                .padding(bottom = 5.dp)
                .border(1.2.dp, accentColor.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                .let { if (badgeTestTag != null) it.testTag(badgeTestTag) else it }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.OpenWith,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Shared circular Floating Orb component with glowing border, optional top-end badge pill,
 * and optional bottom mini-label.
 */
@Composable
fun UniversalFloatingOrb(
    icon: ImageVector,
    contentDescription: String,
    accentColor: Color,
    sizeDp: Dp = 52.dp,
    isHighlighted: Boolean = false,
    isDragging: Boolean = false,
    badgeText: String? = null,
    badgeBgColor: Color = accentColor,
    badgeTextColor: Color = Color(0xFF071018),
    showLabel: Boolean = false,
    labelText: String = "",
    modifier: Modifier = Modifier,
    customContent: (@Composable BoxScope.() -> Unit)? = null
) {
    val scale by animateFloatAsState(
        targetValue = if (isDragging) 1.12f else 1.0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "universal_orb_scale"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.scale(scale)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(sizeDp)
                    .shadow(
                        elevation = if (isDragging) 16.dp else if (isHighlighted) 11.dp else 8.dp,
                        shape = CircleShape,
                        ambientColor = accentColor,
                        spotColor = accentColor
                    )
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = if (isHighlighted || isDragging) {
                                listOf(
                                    accentColor.copy(alpha = 0.44f),
                                    Color(0xFF0E1422).copy(alpha = 0.95f)
                                )
                            } else {
                                listOf(
                                    accentColor.copy(alpha = 0.24f),
                                    Color(0xFF0C111E).copy(alpha = 0.94f)
                                )
                            }
                        )
                    )
                    .border(
                        width = if (isDragging || isHighlighted) 2.dp else 1.4.dp,
                        color = if (isDragging || isHighlighted) accentColor else accentColor.copy(alpha = 0.65f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (customContent != null) {
                    customContent()
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = contentDescription,
                        tint = if (isHighlighted || isDragging) Color.White else accentColor,
                        modifier = Modifier.size((sizeDp.value * 0.46f).coerceIn(20f, 30f).dp)
                    )
                }
            }

            if (!badgeText.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = badgeBgColor,
                    border = BorderStroke(1.dp, Color(0xFF0A0D14)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 3.dp, y = (-3).dp)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        color = badgeTextColor,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
        }

        if (showLabel && !isDragging && labelText.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFF0A0F1A).copy(alpha = 0.85f),
                modifier = Modifier.padding(top = 3.dp)
            ) {
                Text(
                    text = labelText,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = Color(0xFFE2E8F0),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
        }
    }
}

/**
 * Renders all user-pinned Universal Floating Shortcut Buttons across the screen.
 * Any SwipeDeck module (CAD, Infinity Canvas, 3D/8D Audio, QR-Scanner, Timer, Einkauf, etc.)
 * can be pinned directly onto the screen and uses the exact same shared engine!
 */
@Composable
fun UniversalActionFloatingLayer(
    shortcuts: List<UniversalFloatingShortcut>,
    activeModeKey: String,
    runningTimerCount: Int,
    iconSizeDp: Int,
    showLabel: Boolean,
    showDragNameBadge: Boolean,
    locked: Boolean,
    snapToGrid: Boolean,
    hapticEnabled: Boolean,
    buttonAlpha: Float = 0.94f,
    radialGroupEnabled: Boolean = true,
    onTriggerRoute: (String) -> Unit,
    onHoldManageButtons: () -> Unit,
    onSaveOffset: (String, Float, Float) -> Unit,
    onUserInteraction: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (shortcuts.isEmpty()) return

    val density = LocalDensity.current
    val orbSize = iconSizeDp.coerceIn(44, 66).dp
    val safeAlpha = buttonAlpha.coerceIn(0.20f, 1.0f)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val maxW = with(density) { maxWidth.toPx() }
        val maxH = with(density) { maxHeight.toPx() }
        val orbPx = with(density) { orbSize.toPx() }

        // SMART AUTOMATIC RADIAL-ORB MODE: when >= 3 pinned shortcuts exist and radial grouping is enabled,
        // automatically keep the screen clean by collapsing them into ONE draggable Radial-Orb that fans out in an arc!
        if (radialGroupEnabled && shortcuts.size >= 3) {
            val anchorShortcut = shortcuts.first()
            val defaultX = (maxW - orbPx - with(density) { 14.dp.toPx() }).coerceAtLeast(16f)
            val defaultY = (maxH * 0.44f).coerceIn(
                with(density) { 88.dp.toPx() },
                (maxH - orbPx - with(density) { 120.dp.toPx() }).coerceAtLeast(96f)
            )
            var hubX by remember(anchorShortcut.routeKey) {
                mutableFloatStateOf(if (anchorShortcut.offsetX >= 0f) anchorShortcut.offsetX else defaultX)
            }
            var hubY by remember(anchorShortcut.routeKey) {
                mutableFloatStateOf(if (anchorShortcut.offsetY >= 0f) anchorShortcut.offsetY else defaultY)
            }
            var isDragging by remember { mutableStateOf(false) }
            var expanded by remember { mutableStateOf(false) }
            val fanProgress by animateFloatAsState(
                targetValue = if (expanded) 1f else 0f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 360f),
                label = "radial_orb_fan"
            )

            val clampedX = hubX.coerceIn(12f, (maxW - orbPx - 12f).coerceAtLeast(20f))
            val clampedY = hubY.coerceIn(
                with(density) { 74.dp.toPx() },
                (maxH - orbPx - with(density) { 96.dp.toPx() }).coerceAtLeast(86f)
            )

            // Radial satellite items fanned neatly away from the screen edge
            if (fanProgress > 0.02f) {
                val radiusPx = with(density) { (78 + (shortcuts.size.coerceAtMost(8) * 6)).dp.toPx() } * fanProgress
                val onRightHalf = clampedX > maxW * 0.5f
                val startAngleDeg = if (onRightHalf) 110.0 else -70.0
                val endAngleDeg = if (onRightHalf) 250.0 else 70.0
                val count = shortcuts.size

                shortcuts.forEachIndexed { idx, shortcut ->
                    val meta = remember(shortcut.routeKey) { universalRouteMeta(shortcut.routeKey) }
                    val accent = remember(shortcut.colorHex) { Color(shortcut.colorHex) }
                    val frac = if (count <= 1) 0.5 else idx.toDouble() / (count - 1).toDouble()
                    val rad = (startAngleDeg + (endAngleDeg - startAngleDeg) * frac) * PI / 180.0
                    val itemX = (clampedX + (cos(rad) * radiusPx).toFloat()).coerceIn(6f, (maxW - orbPx - 6f).coerceAtLeast(16f))
                    val itemY = (clampedY + (sin(rad) * radiusPx).toFloat()).coerceIn(
                        with(density) { 64.dp.toPx() },
                        (maxH - orbPx - with(density) { 88.dp.toPx() }).coerceAtLeast(78f)
                    )
                    val isCurrent = activeModeKey == shortcut.routeKey
                    val liveBadge = if (shortcut.routeKey == "KITCHEN_TIMERS" && runningTimerCount > 0) {
                        runningTimerCount.toString()
                    } else null

                    Box(
                        modifier = Modifier
                            .zIndex(28f)
                            .offset { IntOffset(itemX.roundToInt(), itemY.roundToInt()) }
                            .scale(0.55f + 0.45f * fanProgress)
                            .alpha(fanProgress)
                            .universalFloatingGestures(
                                gestureKey = "radial_child_${shortcut.routeKey}",
                                locked = true,
                                hapticEnabled = hapticEnabled,
                                holdDurationMs = 550L,
                                onInteraction = onUserInteraction,
                                onDragDelta = { _, _ -> },
                                onDragEnd = {},
                                onTap = {
                                    expanded = false
                                    onTriggerRoute(shortcut.routeKey)
                                },
                                onHold = {
                                    expanded = false
                                    onHoldManageButtons()
                                }
                            )
                            .testTag("radial_floating_btn_${shortcut.routeKey.lowercase()}")
                    ) {
                        UniversalFloatingOrb(
                            icon = meta.icon,
                            contentDescription = "${shortcut.label} öffnen",
                            accentColor = accent,
                            sizeDp = (iconSizeDp - 4).coerceIn(42, 58).dp,
                            isHighlighted = isCurrent,
                            badgeText = liveBadge,
                            badgeBgColor = Color(0xFF34D399),
                            showLabel = true,
                            labelText = shortcut.label
                        )
                    }
                }
            }

            // Center Smart Radial-Orb Hub
            val hubAccent = MaterialTheme.colorScheme.primary
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .zIndex(if (isDragging || expanded) 32f else 14f)
                    .offset { IntOffset(clampedX.roundToInt(), clampedY.roundToInt()) }
                    .alpha(if (isDragging || expanded) 1f else safeAlpha)
                    .universalFloatingGestures(
                        gestureKey = "radial_hub_${maxW.toInt()}_${maxH.toInt()}",
                        locked = locked,
                        hapticEnabled = hapticEnabled,
                        holdDurationMs = 600L,
                        onInteraction = onUserInteraction,
                        onDragStart = {
                            isDragging = true
                            expanded = false
                        },
                        onDragDelta = { dx, dy ->
                            hubX = (hubX + dx).coerceIn(12f, (maxW - orbPx - 12f).coerceAtLeast(20f))
                            hubY = (hubY + dy).coerceIn(66f, (maxH - orbPx - 96f).coerceAtLeast(86f))
                        },
                        onDragEnd = {
                            isDragging = false
                            val fx = if (snapToGrid) snapFloatingOffset(hubX) else hubX
                            val fy = if (snapToGrid) snapFloatingOffset(hubY) else hubY
                            hubX = fx
                            hubY = fy
                            onSaveOffset(anchorShortcut.routeKey, fx, fy)
                        },
                        onTap = { expanded = !expanded },
                        onHold = {
                            expanded = false
                            onHoldManageButtons()
                        }
                    )
                    .testTag("universal_radial_orb_hub")
            ) {
                UniversalFloatingDragBadge(
                    visible = isDragging && showDragNameBadge,
                    label = "Smart-Orb (${shortcuts.size})",
                    accentColor = hubAccent
                )
                UniversalFloatingOrb(
                    icon = if (expanded) Icons.Filled.Close else Icons.Filled.Apps,
                    contentDescription = "Smart-Orb (${shortcuts.size} Kurzbefehle)",
                    accentColor = if (expanded) Color(0xFFF59E0B) else hubAccent,
                    sizeDp = orbSize,
                    isHighlighted = expanded,
                    isDragging = isDragging,
                    badgeText = if (runningTimerCount > 0) "$runningTimerCount⏱" else shortcuts.size.toString(),
                    badgeBgColor = if (runningTimerCount > 0) Color(0xFF34D399) else Color(0xFF38BDF8),
                    showLabel = showLabel && !expanded,
                    labelText = "Smart-Orb"
                )
            }
            return@BoxWithConstraints
        }

        shortcuts.forEachIndexed { idx, shortcut ->
            val meta = remember(shortcut.routeKey) { universalRouteMeta(shortcut.routeKey) }
            val accent = remember(shortcut.colorHex) { Color(shortcut.colorHex) }

            val defaultX = (maxW - orbPx - with(density) { 14.dp.toPx() }).coerceAtLeast(16f)
            val defaultY = (with(density) { 118.dp.toPx() } + idx * (orbPx + with(density) { 16.dp.toPx() }))
                .coerceIn(with(density) { 78.dp.toPx() }, (maxH - orbPx - with(density) { 112.dp.toPx() }).coerceAtLeast(90f))

            var posX by remember(shortcut.routeKey) {
                mutableFloatStateOf(if (shortcut.offsetX >= 0f) shortcut.offsetX else defaultX)
            }
            var posY by remember(shortcut.routeKey) {
                mutableFloatStateOf(if (shortcut.offsetY >= 0f) shortcut.offsetY else defaultY)
            }
            var isDragging by remember(shortcut.routeKey) { mutableStateOf(false) }

            LaunchedEffect(shortcut.offsetX, shortcut.offsetY) {
                if (!isDragging) {
                    posX = if (shortcut.offsetX >= 0f) shortcut.offsetX else defaultX
                    posY = if (shortcut.offsetY >= 0f) shortcut.offsetY else defaultY
                }
            }

            val clampedX = posX.coerceIn(8f, (maxW - orbPx - 10f).coerceAtLeast(16f))
            val clampedY = posY.coerceIn(
                with(density) { 66.dp.toPx() },
                (maxH - orbPx - with(density) { 92.dp.toPx() }).coerceAtLeast(80f)
            )
            val isCurrent = activeModeKey == shortcut.routeKey
            val liveBadge = if (shortcut.routeKey == "KITCHEN_TIMERS" && runningTimerCount > 0) {
                runningTimerCount.toString()
            } else null

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .zIndex(if (isDragging) 30f else 12f)
                    .offset { IntOffset(clampedX.roundToInt(), clampedY.roundToInt()) }
                    .alpha(if (isDragging) 1f else safeAlpha)
                    .universalFloatingGestures(
                        gestureKey = "ufloat_${shortcut.routeKey}_${maxW.toInt()}_${maxH.toInt()}",
                        locked = locked,
                        hapticEnabled = hapticEnabled,
                        holdDurationMs = 600L,
                        onInteraction = onUserInteraction,
                        onDragStart = { isDragging = true },
                        onDragDelta = { dx, dy ->
                            posX = (posX + dx).coerceIn(8f, (maxW - orbPx - 10f).coerceAtLeast(16f))
                            posY = (posY + dy).coerceIn(60f, (maxH - orbPx - 92f).coerceAtLeast(80f))
                        },
                        onDragEnd = {
                            isDragging = false
                            val fx = if (snapToGrid) snapFloatingOffset(posX) else posX
                            val fy = if (snapToGrid) snapFloatingOffset(posY) else posY
                            posX = fx
                            posY = fy
                            onSaveOffset(shortcut.routeKey, fx, fy)
                        },
                        onTap = { onTriggerRoute(shortcut.routeKey) },
                        onHold = onHoldManageButtons
                    )
                    .testTag("universal_floating_btn_${shortcut.routeKey.lowercase()}")
            ) {
                UniversalFloatingDragBadge(
                    visible = isDragging && showDragNameBadge,
                    label = shortcut.label,
                    accentColor = accent
                )
                UniversalFloatingOrb(
                    icon = meta.icon,
                    contentDescription = "${shortcut.label} öffnen",
                    accentColor = accent,
                    sizeDp = orbSize,
                    isHighlighted = isCurrent,
                    isDragging = isDragging,
                    badgeText = liveBadge,
                    badgeBgColor = Color(0xFF34D399),
                    showLabel = showLabel,
                    labelText = shortcut.label
                )
            }
        }
    }
}
