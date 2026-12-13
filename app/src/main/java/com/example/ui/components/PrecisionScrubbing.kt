package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFamily
import java.util.Locale
import kotlin.math.abs

enum class ScrubPrecisionGear(val multiplier: Float, val badge: String, val color: Color) {
    NORMAL(1.0f, "1×", Color(0xFF38BDF8)),
    FINE(0.25f, "0,25× FEIN", Color(0xFFFBBF24)),
    MICRO(0.05f, "0,05× MIKRO", Color(0xFF34D399))
}

/**
 * Precision Vertical-Distance Scrubbing Slider:
 * Drag horizontally to scrub values; pull your finger vertically away from the track to
 * smoothly drop into 0.25x (Fein) or 0.05x (Mikro) precision for exact 0.01mm or frame-accurate edits.
 */
@Composable
fun PrecisionScrubSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit = {},
    unitSuffix: String = " mm",
    decimals: Int = 2,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
    testTagName: String = "precision_scrub_slider"
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val latestValue by rememberUpdatedState(value)
    val latestRange by rememberUpdatedState(valueRange)
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestOnDone by rememberUpdatedState(onValueChangeFinished)

    var activeGear by remember { mutableStateOf(ScrubPrecisionGear.NORMAL) }
    var isDragging by remember { mutableStateOf(false) }
    var trackWidthPx by remember { mutableFloatStateOf(300f) }

    val fineThresholdPx = with(density) { 46.dp.toPx() }
    val microThresholdPx = with(density) { 104.dp.toPx() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTagName),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isDragging) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = activeGear.color.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, activeGear.color.copy(alpha = 0.65f))
                    ) {
                        Text(
                            text = activeGear.badge,
                            color = activeGear.color,
                            fontSize = 9.5.sp,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
                Text(
                    text = "${String.format(Locale.GERMANY, "%.${decimals}f", value)}$unitSuffix",
                    fontSize = 11.5.sp,
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isDragging) activeGear.color else MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startY = down.position.y
                        var curVal = latestValue
                        var lastGearOrdinal = 0
                        isDragging = true
                        activeGear = ScrubPrecisionGear.NORMAL

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: break
                            if (!change.pressed) break
                            val dx = change.positionChange().x
                            val vertDist = abs(change.position.y - startY)
                            val gear = when {
                                vertDist >= microThresholdPx -> ScrubPrecisionGear.MICRO
                                vertDist >= fineThresholdPx -> ScrubPrecisionGear.FINE
                                else -> ScrubPrecisionGear.NORMAL
                            }
                            if (gear.ordinal != lastGearOrdinal) {
                                lastGearOrdinal = gear.ordinal
                                activeGear = gear
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            if (abs(dx) > 0.25f) {
                                val span = (latestRange.endInclusive - latestRange.start).coerceAtLeast(0.001f)
                                val deltaFrac = (dx / trackWidthPx.coerceAtLeast(80f)) * gear.multiplier
                                curVal = (curVal + deltaFrac * span).coerceIn(latestRange.start, latestRange.endInclusive)
                                latestOnChange(curVal)
                                change.consume()
                            }
                        }
                        isDragging = false
                        activeGear = ScrubPrecisionGear.NORMAL
                        latestOnDone()
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
            ) {
                trackWidthPx = size.width
                val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.001f)
                val frac = ((value - valueRange.start) / span).coerceIn(0f, 1f)
                val barY = size.height * 0.5f - 3.dp.toPx()
                val barH = 6.dp.toPx()
                val activeColor = if (isDragging) activeGear.color else accentColor

                // Track background
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.14f),
                    topLeft = Offset(0f, barY),
                    size = Size(size.width, barH),
                    cornerRadius = CornerRadius(barH, barH)
                )
                // Active fill
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(0f, barY),
                    size = Size((size.width * frac).coerceAtLeast(barH), barH),
                    cornerRadius = CornerRadius(barH, barH)
                )
                // Fine graduation ticks
                val ticks = 12
                for (t in 1 until ticks) {
                    val tx = size.width * (t.toFloat() / ticks)
                    drawLine(
                        color = Color.White.copy(alpha = 0.22f),
                        start = Offset(tx, barY + barH + 2.dp.toPx()),
                        end = Offset(tx, barY + barH + 5.dp.toPx()),
                        strokeWidth = 1.dp.toPx()
                    )
                }
                // Thumb
                val thumbX = (size.width * frac).coerceIn(8.dp.toPx(), size.width - 8.dp.toPx())
                drawCircle(
                    color = Color(0xFF091322),
                    radius = if (isDragging) 9.5.dp.toPx() else 8.dp.toPx(),
                    center = Offset(thumbX, size.height * 0.5f)
                )
                drawCircle(
                    color = activeColor,
                    radius = if (isDragging) 7.5.dp.toPx() else 6.dp.toPx(),
                    center = Offset(thumbX, size.height * 0.5f)
                )
            }
        }
    }
}
