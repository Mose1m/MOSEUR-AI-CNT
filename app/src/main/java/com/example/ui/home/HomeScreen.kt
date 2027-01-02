package com.example.ui.home

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.service.JarvisAccessibilityService
import com.example.ui.orb.OrbState
import com.example.ui.theme.JarvisTypography
import com.example.ui.theme.LocalJarvisPalette

/**
 * Cyberpunk neon-green Home screen crafted for MOSEUR:
 * - Animated HUD-ring portrait avatar
 * - Top-right setting button
 * - Hairline-flanked "character" shortcut to custom user program
 * - Chamfered "MOSEUR AI CONTROL" card (opens phone control / accessibility explainer)
 * - Glowing neon-green START pill and neon-yellow STOP pill
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    orbState: OrbState,
    audioLevel: Float,
    hasApiKey: Boolean,
    continuousHandsFree: Boolean,
    phoneTaskRunning: Boolean,
    transientError: String?,
    onStartSession: () -> Unit,
    onStopSession: () -> Unit,
    onOpenControl: () -> Unit,
    onOpenCharacter: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var accessibilityOn by remember {
        mutableStateOf(JarvisAccessibilityService.isEnabled(context))
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                accessibilityOn = JarvisAccessibilityService.isEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isActive = orbState != OrbState.STANDBY
    val statusText = when {
        !transientError.isNullOrBlank() -> transientError.lowercase()
        !hasApiKey -> "add api key in settings"
        phoneTaskRunning -> "controlling phone · tap stop"
        orbState == OrbState.LISTENING && continuousHandsFree -> "listening · live"
        else -> orbState.statusLabel()
    }

    val settingsCd = stringResource(R.string.cd_settings)
    val avatarCd = stringResource(R.string.cd_avatar)
    val controlCd = stringResource(R.string.cd_control_button)
    val startCd = stringResource(R.string.cd_start_button)
    val stopCd = stringResource(R.string.cd_stop_button)

    val infinite = rememberInfiniteTransition(label = "moseur_hud")
    val ringRotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (orbState) {
                    OrbState.THINKING -> 4200
                    OrbState.SPEAKING -> 7000
                    OrbState.LISTENING -> 9000
                    OrbState.STANDBY -> 18000
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_rotation"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isActive) 900 else 2200,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ring_pulse"
    )

    val boostedPulse = (pulse + audioLevel.coerceIn(0f, 1f) * 0.45f).coerceIn(0.6f, 1.35f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        // Live animated cyberpunk neon-green background + scrolling floor grid
        CyberpunkLiveBackground(
            accent = palette.accent,
            isDark = palette.isDark,
            intensity = if (isActive) 1.25f else 1.0f,
            modifier = Modifier.fillMaxSize()
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
        ) {
            val avatarSize: Dp = (maxWidth * 0.54f).coerceIn(176.dp, 232.dp)
            val horizontalPad = if (maxWidth > 520.dp) 40.dp else 18.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 560.dp)
                    .align(Alignment.Center)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = horizontalPad, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top-right "setting" + glowing gear button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .semantics { contentDescription = settingsCd }
                            .testTag("open_settings_button")
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(color = palette.accent),
                                onClick = onOpenSettings
                            )
                            .padding(start = 10.dp, end = 2.dp)
                    ) {
                        Text(
                            text = "setting",
                            style = JarvisTypography.titleLight.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = palette.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .drawBehind {
                                    if (palette.isDark) {
                                        drawRoundRect(
                                            color = palette.accent.copy(alpha = 0.25f),
                                            topLeft = Offset(-3.dp.toPx(), -3.dp.toPx()),
                                            size = Size(
                                                size.width + 6.dp.toPx(),
                                                size.height + 6.dp.toPx()
                                            ),
                                            cornerRadius = CornerRadius(14.dp.toPx())
                                        )
                                    }
                                }
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.surfaceCard.copy(alpha = 0.85f))
                                .border(
                                    width = 1.8.dp,
                                    color = palette.accent,
                                    shape = RoundedCornerShape(12.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = null,
                                tint = palette.primary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Avatar portrait framed by glowing segmented neon-green HUD ring
                Box(
                    modifier = Modifier
                        .size(avatarSize + 48.dp)
                        .semantics { contentDescription = avatarCd }
                        .testTag("moseur_avatar_ring")
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            when {
                                !hasApiKey -> onOpenSettings()
                                isActive -> onStopSession()
                                else -> onStartSession()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawHudRing(
                            accent = palette.accent,
                            accentBright = palette.accentBright,
                            rotationDeg = ringRotation,
                            pulse = boostedPulse,
                            isActive = isActive
                        )
                    }

                    Image(
                        painter = painterResource(id = R.drawable.moseur_avatar),
                        contentDescription = avatarCd,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(avatarSize)
                            .clip(CircleShape)
                            .border(
                                width = 2.dp,
                                color = palette.accent.copy(alpha = 0.85f),
                                shape = CircleShape
                            )
                    )
                }

                // Compact live status readout
                Text(
                    text = statusText,
                    style = JarvisTypography.statusMono,
                    color = when {
                        !transientError.isNullOrBlank() || !hasApiKey -> palette.stopAccent
                        isActive || phoneTaskRunning -> palette.accentBright
                        else -> palette.secondary
                    },
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .heightIn(min = 24.dp)
                        .testTag("status_label")
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                if (!hasApiKey) onOpenSettings()
                            }
                        )
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Hairline-flanked "character" shortcut to custom identity/program
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("character_button")
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(color = palette.accent),
                            onClick = onOpenCharacter
                        )
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.dp)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(Color.Transparent, palette.accent)
                                )
                            )
                    )
                    Text(
                        text = "character",
                        style = JarvisTypography.titleLight.copy(
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp
                        ),
                        color = palette.primary,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.dp)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(palette.accent, Color.Transparent)
                                )
                            )
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Chamfered neon-green "MOSEUR AI CONTROL" card button
                MoseurControlCard(
                    accent = palette.accent,
                    accentBright = palette.accentBright,
                    surfaceColor = palette.surfaceCard,
                    textColor = palette.primary,
                    isActive = accessibilityOn,
                    glowScale = if (accessibilityOn) 1.0f else 0.78f,
                    contentDesc = controlCd,
                    onClick = onOpenControl
                )

                Spacer(modifier = Modifier.height(28.dp))

                // Glowing neon-green START pill button
                NeonPillButton(
                    label = "START",
                    borderColor = palette.accent,
                    glowColor = palette.accent,
                    surfaceColor = palette.surfaceCard,
                    textColor = palette.primary,
                    isPlay = true,
                    activeGlow = if (isActive) boostedPulse else 0.85f,
                    contentDesc = startCd,
                    testTag = "start_button",
                    onClick = {
                        if (!hasApiKey) onOpenSettings() else onStartSession()
                    }
                )

                Spacer(modifier = Modifier.height(22.dp))

                // Glowing neon-yellow STOP pill button
                NeonPillButton(
                    label = "STOP",
                    borderColor = palette.stopAccent,
                    glowColor = palette.stopAccent,
                    surfaceColor = if (palette.isDark) Color(0xFF141103) else palette.surfaceCard,
                    textColor = palette.primary,
                    isPlay = false,
                    activeGlow = if (isActive || phoneTaskRunning) 1.15f else 0.8f,
                    contentDesc = stopCd,
                    testTag = "stop_button",
                    onClick = onStopSession
                )

                Spacer(modifier = Modifier.height(28.dp))
            }
        }
    }
}

@Composable
private fun MoseurControlCard(
    accent: Color,
    accentBright: Color,
    surfaceColor: Color,
    textColor: Color,
    isActive: Boolean,
    glowScale: Float,
    contentDesc: String,
    onClick: () -> Unit
) {
    val cutPx = with(LocalDensity.current) { 18.dp.toPx() }
    val chamferShape = remember(cutPx) {
        GenericShape { size, _ ->
            moveTo(cutPx, 0f)
            lineTo(size.width - cutPx, 0f)
            lineTo(size.width, cutPx)
            lineTo(size.width, size.height - cutPx)
            lineTo(size.width - cutPx, size.height)
            lineTo(cutPx, size.height)
            lineTo(0f, size.height - cutPx)
            lineTo(0f, cutPx)
            close()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp)
            .semantics { contentDescription = contentDesc }
            .testTag("moseur_control_button")
            .drawBehind {
                val p = Path().apply {
                    moveTo(cutPx, 0f)
                    lineTo(size.width - cutPx, 0f)
                    lineTo(size.width, cutPx)
                    lineTo(size.width, size.height - cutPx)
                    lineTo(size.width - cutPx, size.height)
                    lineTo(cutPx, size.height)
                    lineTo(0f, size.height - cutPx)
                    lineTo(0f, cutPx)
                    close()
                }
                // Soft outer neon glow
                drawPath(
                    path = p,
                    color = accent.copy(alpha = 0.22f * glowScale),
                    style = Stroke(width = 14.dp.toPx())
                )
                drawPath(
                    path = p,
                    color = accent.copy(alpha = 0.42f * glowScale),
                    style = Stroke(width = 7.dp.toPx())
                )
            }
            .clip(chamferShape)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.16f),
                        surfaceColor.copy(alpha = 0.94f),
                        surfaceColor.copy(alpha = 0.94f),
                        accent.copy(alpha = 0.14f)
                    )
                )
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = accent),
                onClick = onClick
            )
            .drawBehind {
                val p = Path().apply {
                    moveTo(cutPx, 0f)
                    lineTo(size.width - cutPx, 0f)
                    lineTo(size.width, cutPx)
                    lineTo(size.width, size.height - cutPx)
                    lineTo(size.width - cutPx, size.height)
                    lineTo(cutPx, size.height)
                    lineTo(0f, size.height - cutPx)
                    lineTo(0f, cutPx)
                    close()
                }
                drawPath(
                    path = p,
                    color = accentBright,
                    style = Stroke(width = 2.8.dp.toPx())
                )
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CuteRobotHeadIcon(
                eyeColor = accentBright,
                modifier = Modifier.size(54.dp)
            )

            Spacer(modifier = Modifier.width(16.dp))

            Box(
                modifier = Modifier
                    .width(1.6.dp)
                    .height(54.dp)
                    .background(accent.copy(alpha = 0.85f))
            )

            Spacer(modifier = Modifier.width(18.dp))

            Text(
                text = "MOSEUR AI CONTROL",
                style = JarvisTypography.controlBold,
                color = textColor,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
        }

        if (isActive) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 12.dp, end = 22.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accentBright)
            )
        }
    }
}

@Composable
private fun NeonPillButton(
    label: String,
    borderColor: Color,
    glowColor: Color,
    surfaceColor: Color,
    textColor: Color,
    isPlay: Boolean,
    activeGlow: Float,
    contentDesc: String,
    testTag: String,
    onClick: () -> Unit
) {
    val pillShape = CircleShape
    Box(
        modifier = Modifier
            .fillMaxWidth(0.76f)
            .height(74.dp)
            .semantics { contentDescription = contentDesc }
            .testTag(testTag)
            .drawBehind {
                val radius = CornerRadius(size.height / 2f, size.height / 2f)
                drawRoundRect(
                    color = glowColor.copy(alpha = 0.16f * activeGlow.coerceAtMost(1.3f)),
                    cornerRadius = radius,
                    style = Stroke(width = 16.dp.toPx())
                )
                drawRoundRect(
                    color = glowColor.copy(alpha = 0.34f * activeGlow.coerceAtMost(1.3f)),
                    cornerRadius = radius,
                    style = Stroke(width = 7.dp.toPx())
                )
            }
            .clip(pillShape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        glowColor.copy(alpha = 0.22f),
                        surfaceColor.copy(alpha = 0.94f),
                        glowColor.copy(alpha = 0.14f)
                    )
                )
            )
            .border(width = 2.6.dp, color = borderColor, shape = pillShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = glowColor),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start
        ) {
            Canvas(modifier = Modifier.size(32.dp)) {
                if (isPlay) {
                    val path = Path().apply {
                        moveTo(size.width * 0.14f, size.height * 0.08f)
                        lineTo(size.width * 0.94f, size.height * 0.50f)
                        lineTo(size.width * 0.14f, size.height * 0.92f)
                        close()
                    }
                    drawPath(path = path, color = borderColor)
                } else {
                    val inset = size.width * 0.14f
                    val sqSize = size.width * 0.72f
                    drawRoundRect(
                        color = borderColor,
                        topLeft = Offset(inset, inset),
                        size = Size(sqSize, sqSize),
                        cornerRadius = CornerRadius(6.dp.toPx())
                    )
                }
            }

            Spacer(modifier = Modifier.width(24.dp))

            Box(
                modifier = Modifier
                    .width(1.6.dp)
                    .height(42.dp)
                    .background(borderColor.copy(alpha = 0.85f))
            )

            Spacer(modifier = Modifier.width(22.dp))

            Text(
                text = label,
                style = JarvisTypography.buttonBold.copy(fontSize = 23.sp),
                color = textColor,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun CuteRobotHeadIcon(
    eyeColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Antenna stem & ball
        drawLine(
            color = Color.White,
            start = Offset(w * 0.5f, h * 0.14f),
            end = Offset(w * 0.5f, h * 0.30f),
            strokeWidth = w * 0.065f,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = Color.White,
            radius = w * 0.075f,
            center = Offset(w * 0.5f, h * 0.12f)
        )

        // Side ear pods
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(w * 0.02f, h * 0.44f),
            size = Size(w * 0.14f, h * 0.24f),
            cornerRadius = CornerRadius(w * 0.07f)
        )
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(w * 0.84f, h * 0.44f),
            size = Size(w * 0.14f, h * 0.24f),
            cornerRadius = CornerRadius(w * 0.07f)
        )

        // Head outer shell
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(w * 0.12f, h * 0.28f),
            size = Size(w * 0.76f, h * 0.58f),
            cornerRadius = CornerRadius(w * 0.22f)
        )

        // Inner dark visor screen
        drawRoundRect(
            color = Color(0xFF041407),
            topLeft = Offset(w * 0.22f, h * 0.39f),
            size = Size(w * 0.56f, h * 0.36f),
            cornerRadius = CornerRadius(w * 0.14f)
        )

        // Glowing neon-green eyes
        val leftEye = Offset(w * 0.37f, h * 0.57f)
        val rightEye = Offset(w * 0.63f, h * 0.57f)
        drawCircle(color = eyeColor.copy(alpha = 0.4f), radius = w * 0.105f, center = leftEye)
        drawCircle(color = eyeColor.copy(alpha = 0.4f), radius = w * 0.105f, center = rightEye)
        drawCircle(color = eyeColor, radius = w * 0.062f, center = leftEye)
        drawCircle(color = eyeColor, radius = w * 0.062f, center = rightEye)
    }
}

private fun DrawScope.drawHudRing(
    accent: Color,
    accentBright: Color,
    rotationDeg: Float,
    pulse: Float,
    isActive: Boolean
) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val outerRadius = (minOf(size.width, size.height) / 2f) - 10.dp.toPx()
    val midRadius = outerRadius - 9.dp.toPx()
    val innerRadius = outerRadius - 17.dp.toPx()

    // Soft radial aura behind the portrait
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                accent.copy(alpha = (if (isActive) 0.42f else 0.26f) * pulse.coerceAtMost(1.2f)),
                accent.copy(alpha = 0.08f * pulse.coerceAtMost(1.2f)),
                Color.Transparent
            ),
            center = Offset(cx, cy),
            radius = outerRadius + 16.dp.toPx()
        ),
        radius = outerRadius + 16.dp.toPx(),
        center = Offset(cx, cy)
    )

    // Smooth solid inner ring
    drawCircle(
        color = accent,
        radius = innerRadius,
        center = Offset(cx, cy),
        style = Stroke(width = 2.6.dp.toPx())
    )

    // Thick glowing mid ring
    drawCircle(
        color = accent.copy(alpha = 0.85f),
        radius = midRadius,
        center = Offset(cx, cy),
        style = Stroke(width = 4.5.dp.toPx())
    )

    // Rotating segmented HUD arc brackets around the outside
    rotate(degrees = rotationDeg, pivot = Offset(cx, cy)) {
        val segAngles = listOf(
            -75f to 42f,
            15f to 46f,
            105f to 48f,
            195f to 52f
        )
        val topLeft = Offset(cx - midRadius, cy - midRadius)
        val arcSize = Size(midRadius * 2f, midRadius * 2f)
        segAngles.forEach { (start, sweep) ->
            drawArc(
                color = accentBright,
                startAngle = start,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = 9.5.dp.toPx(), cap = StrokeCap.Butt)
            )
        }

        // Outer hairline bracket arcs
        val outerTopLeft = Offset(cx - outerRadius, cy - outerRadius)
        val outerArcSize = Size(outerRadius * 2f, outerRadius * 2f)
        listOf(-62f to 16f, 28f to 18f, 118f to 22f, 210f to 18f).forEach { (start, sweep) ->
            drawArc(
                color = accentBright.copy(alpha = 0.9f),
                startAngle = start,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = outerTopLeft,
                size = outerArcSize,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }
}
