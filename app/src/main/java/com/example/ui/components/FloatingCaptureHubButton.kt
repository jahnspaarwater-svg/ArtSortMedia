package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Stop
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.CapturePresetAction
import com.example.media.ActiveCaptureMode
import com.example.media.MediaProjectionCaptureState
import com.example.media.VoiceMemoRecordingState
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Draggable Instant Capture Floating Button:
 * - Short Tap: Starts the configured capture mode IMMEDIATELY without asking (or stops & saves if active).
 * - Hold without releasing (~550ms): Opens Settings directly into the expanded "Aufnahme-Hub & Presets" section.
 * - Drag (when unlocked): Moves freely anywhere on screen and persists position across app restarts.
 */
@Composable
fun FloatingCaptureHubOverlay(
    projectionState: MediaProjectionCaptureState,
    micState: VoiceMemoRecordingState,
    mainAction: CapturePresetAction = CapturePresetAction.SCREEN_VIDEO,
    savedOffsetX: Float = 0f,
    savedOffsetY: Float = 0f,
    buttonAlpha: Float = 0.85f,
    locked: Boolean = false,
    snapToGrid: Boolean = false,
    holdDurationMs: Long = 550L,
    onInstantCaptureTap: () -> Unit,
    onStopActiveCapture: () -> Unit,
    onHoldOpenCaptureSettings: () -> Unit,
    onOffsetSaved: (Float, Float) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()

    val currentInstantTap by rememberUpdatedState(onInstantCaptureTap)
    val currentStopCapture by rememberUpdatedState(onStopActiveCapture)
    val currentHoldSettings by rememberUpdatedState(onHoldOpenCaptureSettings)
    val currentSaveOffset by rememberUpdatedState(onOffsetSaved)

    val safeAlpha = buttonAlpha.coerceIn(0.15f, 1.0f)
    val isRecordingProjection = projectionState.isRecording
    val isRecordingMic = micState.isRecording
    val isAnyRecording = isRecordingProjection || isRecordingMic
    val currentIsRecording by rememberUpdatedState(isAnyRecording)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val maxW = with(density) { maxWidth.toPx() }
        val maxH = with(density) { maxHeight.toPx() }
        val defaultX = with(density) { 14.dp.toPx() }
        val defaultY = (maxH - with(density) { 210.dp.toPx() }).coerceAtLeast(with(density) { 96.dp.toPx() })

        var offsetX by remember {
            mutableFloatStateOf(if (savedOffsetX > 1f) savedOffsetX else defaultX)
        }
        var offsetY by remember {
            mutableFloatStateOf(if (savedOffsetY > 1f) savedOffsetY else defaultY)
        }
        var isDragging by remember { mutableStateOf(false) }

        LaunchedEffect(savedOffsetX, savedOffsetY) {
            if (!isDragging) {
                offsetX = if (savedOffsetX > 1f) savedOffsetX else defaultX
                offsetY = if (savedOffsetY > 1f) savedOffsetY else defaultY
            }
        }

        val clampedX = offsetX.coerceIn(
            with(density) { 8.dp.toPx() },
            (maxW - with(density) { if (isAnyRecording) 180.dp.toPx() else 60.dp.toPx() }).coerceAtLeast(16f)
        )
        val clampedY = offsetY.coerceIn(
            with(density) { 74.dp.toPx() },
            (maxH - with(density) { 130.dp.toPx() }).coerceAtLeast(80f)
        )

        val gestureModifier = Modifier.universalFloatingGestures(
            gestureKey = "capture_hub_${maxW.toInt()}_${maxH.toInt()}",
            locked = locked,
            hapticEnabled = true,
            holdDurationMs = holdDurationMs,
            dragSlopPx = -1f,
            onDragStart = { isDragging = true },
            onDragDelta = { dx, dy ->
                offsetX = (offsetX + dx).coerceIn(8f, (maxW - 60f).coerceAtLeast(16f))
                offsetY = (offsetY + dy).coerceIn(60f, (maxH - 120f).coerceAtLeast(80f))
            },
            onDragEnd = {
                isDragging = false
                val finalX = if (snapToGrid) snapFloatingOffset(offsetX) else offsetX
                val finalY = if (snapToGrid) snapFloatingOffset(offsetY) else offsetY
                offsetX = finalX
                offsetY = finalY
                currentSaveOffset(finalX, finalY)
            },
            onTap = {
                if (currentIsRecording) currentStopCapture() else currentInstantTap()
            },
            onHold = currentHoldSettings
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(clampedX.roundToInt(), clampedY.roundToInt()) }
                .then(gestureModifier)
        ) {
            if (isAnyRecording) {
                val pulse = rememberInfiniteTransition(label = "rec_pulse").animateFloat(
                    initialValue = 0.45f,
                    targetValue = 1.0f,
                    animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
                    label = "rec_alpha"
                )
                val badgeColor = when {
                    isRecordingProjection && projectionState.mode == ActiveCaptureMode.SCREEN_VIDEO -> Color(0xFFF43F5E)
                    isRecordingProjection && projectionState.mode == ActiveCaptureMode.INTERNAL_AUDIO -> Color(0xFFA855F7)
                    else -> Color(0xFF10B981)
                }
                val labelText = when {
                    isRecordingProjection -> projectionState.mode.label
                    else -> "Mikrofon"
                }
                val elapsedMs = if (isRecordingProjection) projectionState.elapsedMs else micState.elapsedMs

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xF0150E16),
                    border = BorderStroke(1.5.dp, badgeColor.copy(alpha = pulse.value)),
                    modifier = Modifier
                        .alpha(if (isDragging) 1f else safeAlpha.coerceAtLeast(0.38f))
                        .shadow(10.dp, RoundedCornerShape(24.dp))
                        .testTag("capture_hub_stop_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(badgeColor.copy(alpha = pulse.value))
                        )
                        Column {
                            Text(
                                text = labelText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = formatDurationMs(elapsedMs),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFamily,
                                color = badgeColor
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = badgeColor.copy(alpha = 0.24f),
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.Stop,
                                    contentDescription = "Aufnahme stoppen",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                val accentTint = Color(mainAction.defaultColorHex)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .alpha(if (isDragging) 1f else safeAlpha)
                        .shadow(if (safeAlpha > 0.5f) 10.dp else 2.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Color(0xE8131A2B))
                        .border(1.5.dp, accentTint.copy(alpha = 0.80f), CircleShape)
                        .testTag("capture_hub_fab"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = captureActionIcon(mainAction),
                        contentDescription = "Sofort starten: ${mainAction.label} (Halten für Einstellungen)",
                        tint = accentTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}
