package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.OpticalCoreState
import com.example.model.OpticalStyle
import com.example.ui.theme.IceWhite
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.SharinganCrimson
import com.example.ui.theme.SharinganCrimsonDark
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Procedural Optical Intelligence Core for Hey Musi.
 * Supports smooth animated geometry between:
 *  - Original Musi Core (clean orbital cyan arcs & diamond pupil)
 *  - Themed Sharingan (accurate 3-Tomoe standard & 3-bladed Mangekyo advanced mode)
 */
@Composable
fun OpticalCoreCanvas(
    style: OpticalStyle,
    state: OpticalCoreState,
    rmsLevel: Float,
    reducedMotion: Boolean,
    contentDescriptionText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 196.dp
) {
    val infinite = rememberInfiniteTransition(label = "optical_core")
    val spinDuration = when (state) {
        OpticalCoreState.EXECUTING, OpticalCoreState.ADVANCED -> 4200
        OpticalCoreState.LISTENING, OpticalCoreState.THINKING -> 6800
        OpticalCoreState.AMBIENT, OpticalCoreState.VERIFIED -> 18000
        OpticalCoreState.PAUSED, OpticalCoreState.QUIET -> 26000
    }
    val rawRotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = spinDuration, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )
    val rawPulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val rotation = if (reducedMotion) 0f else rawRotation
    val pulse = if (reducedMotion) 0.4f else rawPulse
    val animatedRms by animateFloatAsState(
        targetValue = if (reducedMotion) 0f else rmsLevel,
        animationSpec = spring(stiffness = 280f),
        label = "rms"
    )
    val mangekyoMorph by animateFloatAsState(
        targetValue = if (state == OpticalCoreState.ADVANCED || state == OpticalCoreState.EXECUTING || state == OpticalCoreState.THINKING) 1f else 0f,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "mangekyo_morph"
    )

    val accentColor by animateColorAsState(
        targetValue = when {
            style == OpticalStyle.SHARINGAN -> SharinganCrimson
            state == OpticalCoreState.VERIFIED -> StatusEmerald
            state == OpticalCoreState.PAUSED -> StatusAmber
            state == OpticalCoreState.QUIET -> Color(0xFF64748B)
            else -> OpticalCyan
        },
        animationSpec = tween(350),
        label = "accent"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .semantics { contentDescription = contentDescriptionText }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = false, radius = size / 2),
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val radius = this.size.minDimension / 2f

            // Subtle atmospheric glow halo
            val haloScale = 0.92f + (pulse * 0.06f) + (animatedRms * 0.14f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.24f + animatedRms * 0.22f),
                        accentColor.copy(alpha = 0.05f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = radius * haloScale
                ),
                radius = radius * haloScale,
                center = center
            )

            if (style == OpticalStyle.SHARINGAN) {
                drawSharinganCore(center, radius * 0.72f, rotation, mangekyoMorph, animatedRms)
            } else {
                drawMusiOriginalCore(center, radius * 0.74f, rotation, pulse, animatedRms, accentColor)
            }
        }
    }
}

private fun DrawScope.drawMusiOriginalCore(
    center: Offset,
    radius: Float,
    rotation: Float,
    pulse: Float,
    rms: Float,
    accent: Color
) {
    // Precision outer azimuth ring
    drawCircle(
        color = accent.copy(alpha = 0.28f),
        radius = radius * (1.02f + rms * 0.08f),
        center = center,
        style = Stroke(width = 2.dp.toPx())
    )

    // Tick marks around perimeter
    rotate(degrees = -rotation * 0.35f, pivot = center) {
        for (i in 0 until 24) {
            val angleRad = (i * 15.0) * PI / 180.0
            val inner = radius * if (i % 6 == 0) 0.91f else 0.96f
            val outer = radius * 1.03f
            drawLine(
                color = accent.copy(alpha = if (i % 6 == 0) 0.85f else 0.3f),
                start = Offset(center.x + cos(angleRad).toFloat() * inner, center.y + sin(angleRad).toFloat() * inner),
                end = Offset(center.x + cos(angleRad).toFloat() * outer, center.y + sin(angleRad).toFloat() * outer),
                strokeWidth = if (i % 6 == 0) 2.2.dp.toPx() else 1.2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }

    // Three sweeping crescent arcs
    val arcRadius = radius * (0.76f + rms * 0.06f)
    val arcSize = Size(arcRadius * 2f, arcRadius * 2f)
    val topLeft = Offset(center.x - arcRadius, center.y - arcRadius)
    rotate(degrees = rotation, pivot = center) {
        for (i in 0 until 3) {
            drawArc(
                color = accent.copy(alpha = 0.92f),
                startAngle = i * 120f + 10f,
                sweepAngle = 78f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = 6.5.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                color = IceWhite.copy(alpha = 0.45f),
                startAngle = i * 120f + 98f,
                sweepAngle = 14f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }

    // Inner glass iris disc
    val irisR = radius * (0.48f + pulse * 0.025f + rms * 0.05f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF162233), ObsidianBg),
            center = center,
            radius = irisR
        ),
        radius = irisR,
        center = center
    )
    drawCircle(
        color = accent.copy(alpha = 0.55f),
        radius = irisR,
        center = center,
        style = Stroke(width = 1.6.dp.toPx())
    )

    // Central diamond pupil
    val d = irisR * (0.44f + rms * 0.14f)
    val diamond = Path().apply {
        moveTo(center.x, center.y - d)
        lineTo(center.x + d * 0.78f, center.y)
        lineTo(center.x, center.y + d)
        lineTo(center.x - d * 0.78f, center.y)
        close()
    }
    drawPath(diamond, color = IceWhite)
    drawCircle(color = accent, radius = d * 0.24f, center = center)
}

private fun DrawScope.drawSharinganCore(
    center: Offset,
    radius: Float,
    rotation: Float,
    mangekyoMorph: Float,
    rms: Float
) {
    val irisRadius = radius * (0.94f + rms * 0.05f)
    // Rich crimson radial iris
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(SharinganCrimson, Color(0xFFB91C1C), SharinganCrimsonDark),
            center = center,
            radius = irisRadius
        ),
        radius = irisRadius,
        center = center
    )
    // Outer black sclera ring
    drawCircle(color = Color(0xFF0A0A0D), radius = irisRadius, center = center, style = Stroke(width = 4.dp.toPx()))

    // Inner concentric guide ring
    val tomoeRingR = irisRadius * 0.58f
    drawCircle(
        color = Color(0xFF0A0A0D).copy(alpha = 1f - mangekyoMorph * 0.65f),
        radius = tomoeRingR,
        center = center,
        style = Stroke(width = 2.dp.toPx())
    )

    rotate(degrees = rotation, pivot = center) {
        // Standard 3-Tomoe geometry (fades & pulls inward during Mangekyo morph)
        if (mangekyoMorph < 0.95f) {
            val tomoeAlpha = 1f - mangekyoMorph
            for (i in 0 until 3) {
                val angle = (i * 120.0 - 90.0) * PI / 180.0
                val tx = center.x + cos(angle).toFloat() * tomoeRingR
                val ty = center.y + sin(angle).toFloat() * tomoeRingR
                val dotR = irisRadius * 0.11f
                drawCircle(color = Color(0xFF0A0A0D).copy(alpha = tomoeAlpha), radius = dotR, center = Offset(tx, ty))
                // Curved comma tail
                val tailAngle = angle - 0.58
                val tailX = center.x + cos(tailAngle).toFloat() * (tomoeRingR * 0.98f)
                val tailY = center.y + sin(tailAngle).toFloat() * (tomoeRingR * 0.98f)
                val path = Path().apply {
                    moveTo(tx + cos(angle + PI / 2).toFloat() * dotR * 0.7f, ty + sin(angle + PI / 2).toFloat() * dotR * 0.7f)
                    quadraticTo(
                        center.x + cos(angle - 0.34).toFloat() * (tomoeRingR * 1.15f),
                        center.y + sin(angle - 0.34).toFloat() * (tomoeRingR * 1.15f),
                        tailX,
                        tailY
                    )
                    quadraticTo(
                        center.x + cos(angle - 0.30).toFloat() * (tomoeRingR * 0.90f),
                        center.y + sin(angle - 0.30).toFloat() * (tomoeRingR * 0.90f),
                        tx,
                        ty
                    )
                    close()
                }
                drawPath(path, color = Color(0xFF0A0A0D).copy(alpha = tomoeAlpha))
            }
        }

        // Itachi 3-bladed Mangekyo pattern (authored vector geometry)
        if (mangekyoMorph > 0.05f) {
            val bladeLength = irisRadius * (0.35f + mangekyoMorph * 0.58f)
            val bladeWidth = irisRadius * 0.30f * mangekyoMorph
            for (i in 0 until 3) {
                rotate(degrees = i * 120f, pivot = center) {
                    val blade = Path().apply {
                        moveTo(center.x, center.y)
                        cubicTo(
                            center.x - bladeWidth, center.y - bladeLength * 0.38f,
                            center.x - bladeWidth * 0.85f, center.y - bladeLength * 0.82f,
                            center.x, center.y - bladeLength
                        )
                        cubicTo(
                            center.x + bladeWidth * 0.85f, center.y - bladeLength * 0.82f,
                            center.x + bladeWidth, center.y - bladeLength * 0.38f,
                            center.x, center.y
                        )
                        close()
                    }
                    drawPath(blade, color = Color(0xFF0A0A0D).copy(alpha = mangekyoMorph))
                }
            }
        }
    }

    // Central pupil
    drawCircle(color = Color(0xFF0A0A0D), radius = irisRadius * 0.21f, center = center)
    if (mangekyoMorph > 0.2f) {
        drawCircle(color = SharinganCrimson.copy(alpha = mangekyoMorph * 0.9f), radius = irisRadius * 0.09f, center = center)
    }
}
