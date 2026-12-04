package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/**
 * Dark-only Obsidian Studio theme with a free user-selectable accent color
 * (per user decision: NO light theme; full free color picker instead of fixed presets).
 */
@Composable
fun SwipeDeckTheme(
    accentColorHex: Long = 0xFFFF8A3DL,
    oledBlack: Boolean = false,
    cornerRadiusDp: Int = 24,
    content: @Composable () -> Unit
) {
    val accent = remember(accentColorHex) { Color(accentColorHex) }
    val onAccent = remember(accent) {
        if (accent.luminance() > 0.42f) Color(0xFF0A0D14) else Color(0xFFF8FAFC)
    }
    val accentContainer = remember(accent) {
        Color(
            red = (accent.red * 0.24f + 0.06f).coerceIn(0f, 1f),
            green = (accent.green * 0.24f + 0.07f).coerceIn(0f, 1f),
            blue = (accent.blue * 0.24f + 0.10f).coerceIn(0f, 1f),
            alpha = 1f
        )
    }
    val onAccentContainer = remember(accent) {
        Color(
            red = (accent.red * 0.65f + 0.35f).coerceIn(0f, 1f),
            green = (accent.green * 0.65f + 0.35f).coerceIn(0f, 1f),
            blue = (accent.blue * 0.65f + 0.35f).coerceIn(0f, 1f),
            alpha = 1f
        )
    }

    val colorScheme = remember(accentColorHex, oledBlack) {
        darkColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accentContainer,
            onPrimaryContainer = onAccentContainer,
            secondary = AccentViolet,
            onSecondary = Color(0xFF1E1038),
            secondaryContainer = Color(0xFF2B2147),
            onSecondaryContainer = Color(0xFFDDD6FE),
            tertiary = AccentCoral,
            onTertiary = Color(0xFF330A13),
            tertiaryContainer = Color(0xFF471624),
            onTertiaryContainer = Color(0xFFFECDD3),
            background = if (oledBlack) Color.Black else StudioBgDark,
            onBackground = StudioOnBgDark,
            surface = if (oledBlack) Color(0xFF070709) else StudioSurfaceDark,
            onSurface = StudioOnBgDark,
            surfaceVariant = if (oledBlack) Color(0xFF121216) else StudioSurfaceElevatedDark,
            onSurfaceVariant = StudioOnSurfaceMutedDark,
            surfaceContainerLow = if (oledBlack) Color(0xFF09090C) else StudioSurfaceDark,
            surfaceContainer = if (oledBlack) Color(0xFF101015) else StudioSurfaceElevatedDark,
            surfaceContainerHigh = if (oledBlack) Color(0xFF181820) else StudioSurfaceBrightDark,
            outline = StudioBorderDark,
            outlineVariant = Color(0xFF232B3D)
        )
    }

    val radius = cornerRadiusDp.coerceIn(8, 36)
    val shapes = remember(radius) {
        Shapes(
            extraSmall = RoundedCornerShape((radius * 0.35f).dp),
            small = RoundedCornerShape((radius * 0.55f).dp),
            medium = RoundedCornerShape((radius * 0.78f).dp),
            large = RoundedCornerShape(radius.dp),
            extraLarge = RoundedCornerShape((radius * 1.25f).coerceAtMost(36f).dp)
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SwipeDeckTypography,
        shapes = shapes,
        content = content
    )
}
