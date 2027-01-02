package com.example.ui.home

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.sin

private data class NeonParticle(
    val xFrac: Float,
    val startY: Float,
    val speed: Float,
    val radiusDp: Float,
    val alpha: Float
)

/**
 * Full live-animated cyberpunk neon-green background shared across Power-On and Home screens:
 * scrolling perspective grid, floating neon particles, pulsing emerald side waves, and a
 * subtle vertical cyber scanner sweep.
 */
@Composable
fun CyberpunkLiveBackground(
    accent: Color,
    isDark: Boolean,
    intensity: Float = 1f,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "cyber_live_bg")

    val gridPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "grid_scroll"
    )

    val wavePulse by infinite.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wave_pulse"
    )

    val scanProgress by infinite.animateFloat(
        initialValue = -0.15f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "scan_sweep"
    )

    val particlePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "particles_drift"
    )

    val particles = remember {
        listOf(
            NeonParticle(0.08f, 0.22f, 1.0f, 2.2f, 0.55f),
            NeonParticle(0.16f, 0.68f, 1.4f, 1.8f, 0.42f),
            NeonParticle(0.24f, 0.90f, 0.9f, 2.5f, 0.48f),
            NeonParticle(0.35f, 0.44f, 1.2f, 1.6f, 0.34f),
            NeonParticle(0.68f, 0.80f, 1.1f, 2.0f, 0.45f),
            NeonParticle(0.79f, 0.32f, 1.5f, 1.7f, 0.38f),
            NeonParticle(0.88f, 0.62f, 1.0f, 2.3f, 0.52f),
            NeonParticle(0.93f, 0.14f, 1.3f, 1.9f, 0.40f),
            NeonParticle(0.47f, 0.88f, 0.8f, 1.8f, 0.36f),
            NeonParticle(0.12f, 0.48f, 1.2f, 2.0f, 0.46f),
            NeonParticle(0.84f, 0.85f, 0.9f, 2.2f, 0.42f),
            NeonParticle(0.58f, 0.24f, 1.1f, 1.5f, 0.30f)
        )
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val baseCurveAlpha = (if (isDark) 0.25f else 0.12f) * wavePulse * intensity

        // 1. Pulsing top-left emerald energy wave
        val topLeftGlow = Path().apply {
            moveTo(0f, 0f)
            lineTo(w * 0.45f, 0f)
            cubicTo(w * 0.31f, h * 0.08f, w * 0.14f, h * 0.08f, 0f, h * 0.17f)
            close()
        }
        drawPath(
            path = topLeftGlow,
            brush = Brush.linearGradient(
                colors = listOf(accent.copy(alpha = (baseCurveAlpha * 1.4f).coerceAtMost(0.6f)), Color.Transparent),
                start = Offset(0f, 0f),
                end = Offset(w * 0.40f, h * 0.15f)
            )
        )

        val leftRib = Path().apply {
            moveTo(0f, h * 0.17f)
            quadraticTo(w * 0.19f, h * 0.10f, w * 0.36f, 0f)
        }
        drawPath(
            path = leftRib,
            color = accent.copy(alpha = (baseCurveAlpha * 1.9f).coerceAtMost(0.75f)),
            style = Stroke(width = 2.dp.toPx())
        )

        // 2. Pulsing right-side diagonal curve
        val rightWave = Path().apply {
            moveTo(w, h * 0.31f)
            cubicTo(w * 0.78f, h * 0.43f, w * 0.88f, h * 0.62f, w, h * 0.73f)
            close()
        }
        drawPath(
            path = rightWave,
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, accent.copy(alpha = (baseCurveAlpha * 0.95f).coerceAtMost(0.45f))),
                startX = w * 0.76f,
                endX = w
            )
        )

        // 3. Subtle vertical cyber scanner sweep line
        val scanY = h * scanProgress
        val bandHeight = h * 0.11f
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    accent.copy(alpha = (if (isDark) 0.08f else 0.04f) * intensity),
                    accent.copy(alpha = (if (isDark) 0.16f else 0.07f) * intensity),
                    Color.Transparent
                ),
                startY = scanY - bandHeight * 0.5f,
                endY = scanY + bandHeight * 0.5f
            ),
            topLeft = Offset(0f, scanY - bandHeight * 0.5f),
            size = Size(w, bandHeight)
        )

        // 4. Breathing dot-matrix clusters along the left, right, and lower-left edges
        val dotRadius = 1.9.dp.toPx()
        for (row in 0..8) {
            for (col in 0..2) {
                val dx = w * 0.025f + col * 10.dp.toPx()
                val dy = h * 0.27f + row * 12.dp.toPx()
                val wave = (0.7f + 0.3f * sin((particlePhase * 2f * Math.PI + row * 0.55f).toDouble())).toFloat()
                drawCircle(
                    color = accent.copy(alpha = ((0.36f - col * 0.1f) * wave * intensity).coerceIn(0.05f, 0.7f)),
                    radius = dotRadius,
                    center = Offset(dx, dy)
                )
            }
        }
        for (row in 0..5) {
            for (col in 0..2) {
                val dx = w * 0.96f - col * 10.dp.toPx()
                val dy = h * 0.18f + row * 12.dp.toPx()
                val wave = (0.7f + 0.3f * sin((particlePhase * 2f * Math.PI + row * 0.7f).toDouble())).toFloat()
                drawCircle(
                    color = accent.copy(alpha = ((0.32f - col * 0.09f) * wave * intensity).coerceIn(0.05f, 0.6f)),
                    radius = dotRadius,
                    center = Offset(dx, dy)
                )
            }
        }

        // 5. Floating drifting neon particles
        particles.forEachIndexed { idx, p ->
            val yFrac = ((p.startY - particlePhase * p.speed) % 1f + 1f) % 1f
            val xDrift = sin((particlePhase * 2f * Math.PI + idx).toDouble()).toFloat() * 8.dp.toPx()
            val px = w * p.xFrac + xDrift
            val py = h * yFrac
            val fade = when {
                yFrac < 0.08f -> yFrac / 0.08f
                yFrac > 0.90f -> (1f - yFrac) / 0.10f
                else -> 1f
            }
            val a = (p.alpha * fade * (if (isDark) 1f else 0.45f) * intensity).coerceIn(0f, 0.85f)
            drawCircle(
                color = accent.copy(alpha = a * 0.35f),
                radius = p.radiusDp.dp.toPx() * 2.4f,
                center = Offset(px, py)
            )
            drawCircle(
                color = accent.copy(alpha = a),
                radius = p.radiusDp.dp.toPx(),
                center = Offset(px, py)
            )
        }

        // 6. Infinite scrolling neon-green perspective floor grid
        val horizonY = h * 0.875f
        val floorH = h - horizonY
        val lineColor = accent.copy(alpha = ((if (isDark) 0.34f else 0.18f) * intensity).coerceAtMost(0.75f))

        // Horizon glow line
        drawLine(
            color = lineColor.copy(alpha = (lineColor.alpha * 1.25f).coerceAtMost(0.8f)),
            start = Offset(0f, horizonY),
            end = Offset(w, horizonY),
            strokeWidth = 1.4.dp.toPx()
        )

        // Scrolling horizontal depth lines (exponential perspective)
        val horizLines = 5
        for (k in 0 until horizLines) {
            val raw = (k.toFloat() + gridPhase) / horizLines.toFloat()
            val eased = raw * raw // accelerates forward like real 3D perspective
            val y = horizonY + floorH * eased
            drawLine(
                color = lineColor.copy(alpha = lineColor.alpha * (0.35f + eased * 0.95f)),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = (1.0f + eased * 0.8f).dp.toPx()
            )
        }

        // Radial perspective column lines
        val vanishX = w * 0.5f
        val gridCols = listOf(-0.35f, -0.05f, 0.22f, 0.50f, 0.78f, 1.05f, 1.35f)
        gridCols.forEach { frac ->
            drawLine(
                color = lineColor,
                start = Offset(vanishX + (w * frac - vanishX) * 0.36f, horizonY),
                end = Offset(w * frac, h),
                strokeWidth = 1.2.dp.toPx()
            )
        }

        // Emerald floor horizon glow wash
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, accent.copy(alpha = ((if (isDark) 0.18f else 0.08f) * wavePulse * intensity).coerceAtMost(0.35f))),
                startY = horizonY,
                endY = h
            ),
            topLeft = Offset(0f, horizonY),
            size = Size(w, floorH)
        )
    }
}
