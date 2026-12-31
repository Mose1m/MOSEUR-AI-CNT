package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val MusiDarkColorScheme = darkColorScheme(
    primary = OpticalCyan,
    onPrimary = ObsidianBg,
    primaryContainer = OpticalCyanSoft,
    onPrimaryContainer = IceWhite,
    secondary = SharinganCrimson,
    onSecondary = IceWhite,
    secondaryContainer = SharinganSurface,
    onSecondaryContainer = IceWhite,
    tertiary = StatusEmerald,
    onTertiary = ObsidianBg,
    tertiaryContainer = StatusEmeraldSurface,
    onTertiaryContainer = IceWhite,
    background = ObsidianBg,
    onBackground = IceWhite,
    surface = SurfaceLevel1,
    onSurface = IceWhite,
    surfaceVariant = SurfaceLevel2,
    onSurfaceVariant = CoolSilver,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = SurfaceLevel1,
    surfaceContainer = SurfaceLevel2,
    surfaceContainerHigh = SurfaceLevel3,
    surfaceContainerHighest = SurfaceLevel3,
    outline = HairlineBorder,
    outlineVariant = SurfaceLevel3,
    error = SharinganCrimson,
    onError = IceWhite,
    errorContainer = SharinganSurface,
    onErrorContainer = IceWhite
)

private val MusiShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun HeyMusiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MusiDarkColorScheme,
        typography = MusiTypography,
        shapes = MusiShapes,
        content = content
    )
}
