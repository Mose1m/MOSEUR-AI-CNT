package com.example.ui.home

import android.speech.tts.TextToSpeech
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.audio.SciFiSoundEngine
import com.example.ui.theme.JarvisTypography
import com.example.ui.theme.LocalJarvisPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private const val POWER_PROMPT_SPOKEN =
    "To turn on the MOSEUR AI Control System, tap the ON button."

/**
 * Animated power-on gate screen shown when the app opens.
 * Speaks the English activation prompt via on-device TextToSpeech, and on tapping ON
 * plays the synthesized sci-fi hacking engine start sound + boot sequence before entering Home.
 */
@Composable
fun PowerOnScreen(
    onActivated: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val powerOnCd = stringResource(R.string.cd_power_on_button)
    val logoCd = stringResource(R.string.cd_power_logo)

    var booting by remember { mutableStateOf(false) }
    var bootStatus by remember { mutableStateOf("SYSTEM STANDBY") }
    val bootProgress = remember { Animatable(0f) }

    var ttsRef by remember { mutableStateOf<TextToSpeech?>(null) }

    DisposableEffect(context) {
        var localTts: TextToSpeech? = null
        localTts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = localTts ?: return@TextToSpeech
                runCatching {
                    engine.language = Locale.US
                    engine.setPitch(0.76f)
                    engine.setSpeechRate(0.92f)
                    if (!booting) {
                        engine.speak(
                            POWER_PROMPT_SPOKEN,
                            TextToSpeech.QUEUE_FLUSH,
                            null,
                            "moseur_power_prompt"
                        )
                    }
                }
            }
        }
        ttsRef = localTts
        onDispose {
            runCatching {
                localTts?.stop()
                localTts?.shutdown()
            }
            ttsRef = null
            SciFiSoundEngine.stop()
        }
    }

    LaunchedEffect(booting) {
        if (!booting) return@LaunchedEffect
        runCatching { ttsRef?.stop() }
        SciFiSoundEngine.playEngineStart()

        bootStatus = "INITIALIZING CORE..."
        val progressJob = launch {
            bootProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 1480, easing = FastOutSlowInEasing)
            )
        }
        delay(480L)
        bootStatus = "HACKING ENGINE IGNITED..."
        delay(520L)
        bootStatus = "MOSEUR ONLINE"
        progressJob.join()
        delay(260L)
        onActivated()
    }

    val infinite = rememberInfiniteTransition(label = "power_on_hud")
    val ringRotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (booting) 1800 else 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "power_ring_rot"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (booting) 320 else 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "power_pulse"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        CyberpunkLiveBackground(
            accent = palette.accent,
            isDark = palette.isDark,
            intensity = if (booting) 1.55f else 1.0f,
            modifier = Modifier.fillMaxSize()
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
        ) {
            val logoSize: Dp = (maxWidth * 0.62f).coerceIn(200.dp, 268.dp)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 540.dp)
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Status pill
                Text(
                    text = bootStatus,
                    style = JarvisTypography.statusMono.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.4.sp
                    ),
                    color = if (booting) palette.accentBright else palette.secondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("power_status_label")
                )

                Spacer(modifier = Modifier.height(22.dp))

                // Glowing circular MOSEUR AI CONTROL emblem inside animated HUD ring
                Box(
                    modifier = Modifier.size(logoSize + 44.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val outerR = minOf(size.width, size.height) / 2f - 6.dp.toPx()
                        val midR = outerR - 9.dp.toPx()

                        // Radiant green aura
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    palette.accent.copy(alpha = (if (booting) 0.55f else 0.30f) * pulse),
                                    palette.accent.copy(alpha = 0.08f * pulse),
                                    Color.Transparent
                                ),
                                center = Offset(cx, cy),
                                radius = outerR + 14.dp.toPx()
                            ),
                            radius = outerR + 14.dp.toPx(),
                            center = Offset(cx, cy)
                        )

                        // Rotating segmented cyber arcs
                        rotate(degrees = ringRotation, pivot = Offset(cx, cy)) {
                            val topLeft = Offset(cx - midR, cy - midR)
                            val arcSize = Size(midR * 2f, midR * 2f)
                            listOf(-80f to 50f, 10f to 54f, 100f to 52f, 190f to 56f).forEach { (s, sw) ->
                                drawArc(
                                    color = if (booting) palette.accentBright else palette.accent,
                                    startAngle = s,
                                    sweepAngle = sw,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                                )
                            }
                        }

                        // Counter-rotating outer thin telemetry ticks
                        rotate(degrees = -ringRotation * 0.7f, pivot = Offset(cx, cy)) {
                            val topLeft = Offset(cx - outerR, cy - outerR)
                            val arcSize = Size(outerR * 2f, outerR * 2f)
                            for (deg in 0 until 360 step 30) {
                                drawArc(
                                    color = palette.accentBright.copy(alpha = if (booting) 0.9f else 0.55f),
                                    startAngle = deg.toFloat(),
                                    sweepAngle = 10f,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                                )
                            }
                        }
                    }

                    Image(
                        painter = painterResource(id = R.drawable.moseur_logo),
                        contentDescription = logoCd,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(logoSize)
                            .clip(CircleShape)
                    )
                }

                Spacer(modifier = Modifier.height(26.dp))

                // Clear English prompt matching spoken TTS
                Text(
                    text = "Tap the ON button to activate the\nMOSEUR AI Control System",
                    style = JarvisTypography.titleLight.copy(
                        fontSize = 18.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = palette.primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                Spacer(modifier = Modifier.height(34.dp))

                if (booting) {
                    // Neon hacking engine boot progress bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.78f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(palette.surfaceCard)
                            .border(1.5.dp, palette.accent, RoundedCornerShape(7.dp))
                            .padding(2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(bootProgress.value.coerceIn(0.02f, 1f))
                                .clip(RoundedCornerShape(5.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(palette.accent, palette.accentBright)
                                    )
                                )
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "${(bootProgress.value * 100).toInt()}%",
                        style = JarvisTypography.statusMono.copy(fontSize = 14.sp),
                        color = palette.accentBright
                    )
                } else {
                    // Prominent glowing neon-green ON power button
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.68f)
                            .height(78.dp)
                            .semantics { contentDescription = powerOnCd }
                            .testTag("power_on_button")
                            .drawBehind {
                                val r = CornerRadius(size.height / 2f, size.height / 2f)
                                drawRoundRect(
                                    color = palette.accent.copy(alpha = 0.20f * pulse),
                                    cornerRadius = r,
                                    style = Stroke(width = 18.dp.toPx())
                                )
                                drawRoundRect(
                                    color = palette.accent.copy(alpha = 0.42f * pulse),
                                    cornerRadius = r,
                                    style = Stroke(width = 8.dp.toPx())
                                )
                            }
                            .clip(CircleShape)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        palette.accent.copy(alpha = 0.28f),
                                        palette.surfaceCard.copy(alpha = 0.94f),
                                        palette.accent.copy(alpha = 0.20f)
                                    )
                                )
                            )
                            .border(width = 2.8.dp, color = palette.accentBright, shape = CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(color = palette.accent)
                            ) {
                                if (!booting) {
                                    booting = true
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PowerSettingsNew,
                                contentDescription = null,
                                tint = palette.accentBright,
                                modifier = Modifier.size(34.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Box(
                                modifier = Modifier
                                    .width(1.6.dp)
                                    .height(38.dp)
                                    .background(palette.accent.copy(alpha = 0.85f))
                            )
                            Spacer(modifier = Modifier.width(18.dp))
                            Text(
                                text = "ON",
                                style = JarvisTypography.buttonBold.copy(
                                    fontSize = 26.sp,
                                    letterSpacing = 2.8.sp
                                ),
                                color = palette.primary
                            )
                        }
                    }
                }
            }
        }
    }
}
