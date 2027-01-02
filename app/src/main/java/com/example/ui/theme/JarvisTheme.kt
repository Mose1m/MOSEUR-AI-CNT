package com.example.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

@Immutable
data class JarvisPalette(
    val background: Color,
    val surfaceCard: Color,
    val primary: Color,
    val secondary: Color,
    val divider: Color,
    val accent: Color,
    val accentBright: Color,
    val accentDim: Color,
    val stopAccent: Color,
    val isDark: Boolean
)

val DarkJarvisPalette = JarvisPalette(
    background = Color(0xFF020603),
    surfaceCard = Color(0xFF06160A),
    primary = Color(0xFFF5FFF6),
    secondary = Color(0xFF83B08C),
    divider = Color(0xFF173D20),
    accent = Color(0xFF2EFF56),
    accentBright = Color(0xFF69FF86),
    accentDim = Color(0xFF0A2E14),
    stopAccent = Color(0xFFFFE119),
    isDark = true
)

val LightJarvisPalette = JarvisPalette(
    background = Color(0xFFF4FAF5),
    surfaceCard = Color(0xFFFFFFFF),
    primary = Color(0xFF091A0D),
    secondary = Color(0xFF43664A),
    divider = Color(0xFFC2DEC7),
    accent = Color(0xFF0E992B),
    accentBright = Color(0xFF17B537),
    accentDim = Color(0xFFE0F5E4),
    stopAccent = Color(0xFFC99D00),
    isDark = false
)

val LocalJarvisPalette = staticCompositionLocalOf { DarkJarvisPalette }

object JarvisTypography {
    val bodyLight = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    )

    val titleLight = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.5.sp
    )

    val statusMono = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        letterSpacing = 1.8.sp
    )

    val captionMono = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 10.sp,
        letterSpacing = 1.4.sp
    )

    val buttonBold = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 20.sp,
        letterSpacing = 1.4.sp
    )

    val controlBold = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 17.sp,
        letterSpacing = 0.8.sp
    )
}

@Composable
fun JarvisTheme(
    isDark: Boolean,
    content: @Composable () -> Unit
) {
    val palette = if (isDark) DarkJarvisPalette else LightJarvisPalette
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? Activity ?: return@SideEffect
            val window = activity.window
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !isDark
            controller.isAppearanceLightNavigationBars = !isDark
        }
    }

    val materialColors = if (isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.background,
            background = palette.background,
            onBackground = palette.primary,
            surface = palette.surfaceCard,
            onSurface = palette.primary,
            secondary = palette.secondary,
            tertiary = palette.stopAccent,
            outline = palette.divider
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = Color.White,
            background = palette.background,
            onBackground = palette.primary,
            surface = palette.surfaceCard,
            onSurface = palette.primary,
            secondary = palette.secondary,
            tertiary = palette.stopAccent,
            outline = palette.divider
        )
    }

    CompositionLocalProvider(LocalJarvisPalette provides palette) {
        MaterialTheme(
            colorScheme = materialColors,
            content = content
        )
    }
}
