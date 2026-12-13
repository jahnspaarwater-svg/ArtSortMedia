package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

/**
 * Shared Luxury Obsidian Glass backdrop with subtle ambient radial glow in the module's
 * signature accent color — eliminates flat dark-gray surfaces across all mini-apps.
 */
@Composable
fun StudioAtmosphereBackdrop(
    accentColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF070B14),
                        Color(0xFF0A101D),
                        Color(0xFF060911)
                    )
                )
            )
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.16f),
                            accentColor.copy(alpha = 0.04f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.85f, size.height * 0.06f),
                        radius = size.maxDimension * 0.55f
                    ),
                    center = Offset(size.width * 0.85f, size.height * 0.06f),
                    radius = size.maxDimension * 0.55f
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.09f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.10f, size.height * 0.92f),
                        radius = size.maxDimension * 0.45f
                    ),
                    center = Offset(size.width * 0.10f, size.height * 0.92f),
                    radius = size.maxDimension * 0.45f
                )
            },
        content = content
    )
}

/**
 * Intuitive downward swipe gesture on any Studio Top Bar to close back to the main media deck.
 * Requires a clear downward swipe (> 72dp and vertical dominance) so normal button taps are untouched.
 */
fun Modifier.studioSwipeDownToClose(
    enabled: Boolean = true,
    onClose: () -> Unit
): Modifier = if (!enabled) this else composed {
    val curOnClose by rememberUpdatedState(onClose)
    val haptic = LocalHapticFeedback.current
    this.pointerInput(enabled) {
        val thresholdPx = 72.dp.toPx()
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var dx = 0f
            var dy = 0f
            var triggered = false
            while (true) {
                val ev = awaitPointerEvent()
                if (ev.changes.none { it.pressed }) break
                val ch = ev.changes.firstOrNull() ?: continue
                val d = ch.position - ch.previousPosition
                dx += d.x
                dy += d.y
                if (!triggered && dy > thresholdPx && dy > abs(dx) * 1.35f) {
                    triggered = true
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    curOnClose()
                }
            }
        }
    }
}

/**
 * Cohesive Luxury Obsidian Header for every integrated mini-app / tool:
 * - 42dp circular frosted back button with tactile ripple
 * - Subtle top swipe-down handle (swipe down on header closes back to Media Deck)
 * - Tinted squircle module emblem with hairline luminous border
 * - Crisp editorial title + clean human-readable subtitle
 * - Optional trailing action pills and segmented tab strip underneath
 */
@Composable
fun StudioModuleTopBar(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    onBack: () -> Unit,
    backTestTag: String,
    modifier: Modifier = Modifier,
    trailingActions: @Composable RowScope.() -> Unit = {},
    bottomContent: @Composable (ColumnScope.() -> Unit)? = null
) {
    Surface(
        color = Color(0xFF0B1120).copy(alpha = 0.94f),
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .studioSwipeDownToClose(onClose = onBack)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            accentColor.copy(alpha = 0.10f),
                            Color.Transparent
                        )
                    )
                )
                .statusBarsPadding()
        ) {
            // Subtle top swipe-down indicator pill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(34.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(Color.White.copy(alpha = 0.18f))
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = onBack,
                    shape = CircleShape,
                    color = Color(0xFF131C30),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                    modifier = Modifier
                        .size(42.dp)
                        .testTag(backTestTag)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Zurück",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    accentColor.copy(alpha = 0.28f),
                                    accentColor.copy(alpha = 0.10f)
                                )
                            )
                        )
                        .border(1.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFA8B5CC),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    content = trailingActions
                )
            }

            if (bottomContent != null) {
                bottomContent()
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color.Transparent,
                                accentColor.copy(alpha = 0.32f),
                                Color.White.copy(alpha = 0.08f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }
    }
}

data class StudioTabSpec<T>(
    val value: T,
    val label: String,
    val icon: ImageVector,
    val badge: String? = null,
    val testTag: String
)

/**
 * Sleek frosted-glass segmented tab strip with icons, animated active glow, and optional badges.
 * Automatically uses equal-width pills for <= 3 tabs and smooth horizontal scrolling for 4+ tabs.
 */
@Composable
fun <T> StudioSegmentedPillBar(
    tabs: List<StudioTabSpec<T>>,
    selected: T,
    accentColor: Color,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollable = tabs.size > 3
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF070C16).copy(alpha = 0.85f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.07f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (scrollable) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                val isSelected = tab.value == selected
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) accentColor.copy(alpha = 0.20f) else Color.Transparent,
                    animationSpec = tween(180),
                    label = "studio_tab_bg"
                )
                val borderColor by animateColorAsState(
                    targetValue = if (isSelected) accentColor.copy(alpha = 0.72f) else Color.Transparent,
                    animationSpec = tween(180),
                    label = "studio_tab_border"
                )
                val contentTint by animateColorAsState(
                    targetValue = if (isSelected) Color.White else Color(0xFF94A3B8),
                    animationSpec = tween(180),
                    label = "studio_tab_tint"
                )

                val itemModifier = if (scrollable) {
                    Modifier.testTag(tab.testTag)
                } else {
                    Modifier
                        .weight(1f)
                        .testTag(tab.testTag)
                }

                Box(
                    modifier = itemModifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(bgColor)
                        .border(1.dp, borderColor, RoundedCornerShape(12.dp))
                        .clickable { onSelect(tab.value) }
                        .padding(horizontal = if (scrollable) 12.dp else 8.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            tint = if (isSelected) accentColor else Color(0xFF7B8AA4),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = contentTint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!tab.badge.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = if (isSelected) accentColor else accentColor.copy(alpha = 0.22f)
                            ) {
                                Text(
                                    text = tab.badge,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) Color(0xFF070B14) else accentColor,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Elevated Obsidian glass card with subtle vertical sheen and luminous hairline border.
 */
@Composable
fun StudioGlassCard(
    accentColor: Color = MaterialTheme.colorScheme.primary,
    highlighted: Boolean = false,
    cornerRadius: Dp = 18.dp,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(cornerRadius),
        color = if (highlighted) Color(0xFF131D33) else Color(0xFF0E1525),
        border = BorderStroke(
            width = if (highlighted) 1.3.dp else 1.dp,
            color = if (highlighted) accentColor.copy(alpha = 0.58f) else Color.White.copy(alpha = 0.08f)
        ),
        shadowElevation = if (highlighted) 10.dp else 4.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            accentColor.copy(alpha = if (highlighted) 0.11f else 0.04f),
                            Color.Transparent
                        )
                    )
                ),
            content = content
        )
    }
}
