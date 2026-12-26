package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SpatialDarkColorScheme = darkColorScheme(
    primary = CyanPrism,
    onPrimary = CyanDeep,
    primaryContainer = DeepNavy,
    onPrimaryContainer = CyanSoft,
    secondary = PlasmaMagenta,
    onSecondary = VoidBlack,
    secondaryContainer = GlassElevated,
    onSecondaryContainer = InkPrimary,
    tertiary = SolarAmber,
    onTertiary = VoidBlack,
    background = VoidBlack,
    onBackground = InkPrimary,
    surface = GlassDark,
    onSurface = InkPrimary,
    surfaceVariant = GlassElevated,
    onSurfaceVariant = InkSecondary,
    outline = GlassBorder,
    outlineVariant = GlassBorder,
    error = AlertRed,
    onError = VoidBlack
)

val SpatialShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun SKVisionTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SpatialDarkColorScheme,
        typography = AppTypography,
        shapes = SpatialShapes,
        content = content
    )
}
