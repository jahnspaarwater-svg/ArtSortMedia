package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val SwipeDeckDarkColors = darkColorScheme(
    primary = AccentCyan,
    onPrimary = Color(0xFF042029),
    primaryContainer = Color(0xFF103444),
    onPrimaryContainer = Color(0xFFA5F3FC),
    secondary = AccentViolet,
    onSecondary = Color(0xFF1E1038),
    secondaryContainer = Color(0xFF2B2147),
    onSecondaryContainer = Color(0xFFDDD6FE),
    tertiary = AccentCoral,
    onTertiary = Color(0xFF330A13),
    tertiaryContainer = Color(0xFF471624),
    onTertiaryContainer = Color(0xFFFECDD3),
    background = StudioBgDark,
    onBackground = StudioOnBgDark,
    surface = StudioSurfaceDark,
    onSurface = StudioOnBgDark,
    surfaceVariant = StudioSurfaceElevatedDark,
    onSurfaceVariant = StudioOnSurfaceMutedDark,
    surfaceContainerLow = StudioSurfaceDark,
    surfaceContainer = StudioSurfaceElevatedDark,
    surfaceContainerHigh = StudioSurfaceBrightDark,
    outline = StudioBorderDark,
    outlineVariant = Color(0xFF232B3D)
)

private val SwipeDeckLightColors = lightColorScheme(
    primary = Color(0xFF0891B2),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFFAFE),
    onPrimaryContainer = Color(0xFF083344),
    secondary = Color(0xFF7C3AED),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEDE9FE),
    onSecondaryContainer = Color(0xFF2E1065),
    tertiary = Color(0xFFE11D48),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE4E6),
    onTertiaryContainer = Color(0xFF4C0519),
    background = StudioBgLight,
    onBackground = StudioOnBgLight,
    surface = StudioSurfaceLight,
    onSurface = StudioOnBgLight,
    surfaceVariant = StudioSurfaceElevatedLight,
    onSurfaceVariant = StudioOnSurfaceMutedLight,
    surfaceContainerLow = StudioSurfaceLight,
    surfaceContainer = StudioSurfaceElevatedLight,
    surfaceContainerHigh = Color(0xFFDCE4F2),
    outline = StudioBorderLight,
    outlineVariant = Color(0xFFE2E8F2)
)

private val SwipeDeckShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun SwipeDeckTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) SwipeDeckDarkColors else SwipeDeckLightColors
    MaterialTheme(
        colorScheme = colorScheme,
        typography = SwipeDeckTypography,
        shapes = SwipeDeckShapes,
        content = content
    )
}
