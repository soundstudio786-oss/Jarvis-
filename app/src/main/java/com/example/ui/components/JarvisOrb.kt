package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberPending
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricSapphire
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.NeuralViolet
import kotlin.math.cos
import kotlin.math.sin

enum class OrbVisualMode {
    IDLE_ONLINE,
    LISTENING,
    THINKING_STREAMING,
    SPEAKING,
    LIVE_VOICE,
    EMERGENCY_STOPPED
}

@Composable
fun JarvisOrb(
    mode: OrbVisualMode,
    size: Dp = 136.dp,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "jarvis_orb_transition")

    val outerAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (mode) {
                    OrbVisualMode.THINKING_STREAMING, OrbVisualMode.LIVE_VOICE -> 3000
                    OrbVisualMode.LISTENING, OrbVisualMode.SPEAKING -> 4200
                    OrbVisualMode.EMERGENCY_STOPPED -> 16000
                    OrbVisualMode.IDLE_ONLINE -> 9500
                },
                easing = LinearEasing
            )
        ),
        label = "outer_angle"
    )

    val innerAngle by transition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (mode) {
                    OrbVisualMode.THINKING_STREAMING -> 2400
                    OrbVisualMode.LIVE_VOICE -> 3400
                    else -> 6200
                },
                easing = LinearEasing
            )
        ),
        label = "inner_angle"
    )

    val pulse by transition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.10f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (mode) {
                    OrbVisualMode.SPEAKING, OrbVisualMode.LIVE_VOICE -> 620
                    OrbVisualMode.LISTENING -> 850
                    OrbVisualMode.THINKING_STREAMING -> 760
                    else -> 1600
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "core_pulse"
    )

    val waveRipple by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "voice_wave"
    )

    val targetPrimary = when (mode) {
        OrbVisualMode.IDLE_ONLINE -> HoloCyan
        OrbVisualMode.LISTENING -> EmeraldOnline
        OrbVisualMode.THINKING_STREAMING -> NeuralViolet
        OrbVisualMode.SPEAKING -> HoloCyan
        OrbVisualMode.LIVE_VOICE -> AmberPending
        OrbVisualMode.EMERGENCY_STOPPED -> CrimsonAlert
    }
    val targetSecondary = when (mode) {
        OrbVisualMode.IDLE_ONLINE -> ElectricSapphire
        OrbVisualMode.LISTENING -> HoloCyan
        OrbVisualMode.THINKING_STREAMING -> HoloCyan
        OrbVisualMode.SPEAKING -> EmeraldOnline
        OrbVisualMode.LIVE_VOICE -> HoloCyan
        OrbVisualMode.EMERGENCY_STOPPED -> MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
    }

    val primaryColor by animateColorAsState(
        targetValue = targetPrimary,
        animationSpec = spring(),
        label = "primary_color"
    )
    val secondaryColor by animateColorAsState(
        targetValue = targetSecondary,
        animationSpec = spring(),
        label = "secondary_color"
    )
    val coreHighlight = MaterialTheme.colorScheme.onSurface

    val clickableModifier = if (onClick != null) {
        Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = primaryColor),
                role = Role.Button,
                onClick = onClick
            )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(size)
            .then(clickableModifier)
            .testTag("jarvis_central_orb")
            .semantics {
                contentDescription = "JARVIS Core Orb, status ${mode.name.lowercase().replace('_', ' ')}"
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = this.size.minDimension
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val coreRadius = (minDim * 0.22f) * pulse

            // Ambient radial energy aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.34f),
                        secondaryColor.copy(alpha = 0.12f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = minDim * 0.50f
                ),
                radius = minDim * 0.50f,
                center = center
            )

            // Active sonar wave when listening, speaking, thinking, or live voice
            if (mode != OrbVisualMode.IDLE_ONLINE && mode != OrbVisualMode.EMERGENCY_STOPPED) {
                val waveRadius = (minDim * 0.24f) + (minDim * 0.25f) * waveRipple
                drawCircle(
                    color = primaryColor.copy(alpha = (1f - waveRipple) * 0.48f),
                    radius = waveRadius,
                    center = center,
                    style = Stroke(width = minDim * 0.014f)
                )
            }

            // Outer rotating precision degree tick ring
            val tickRadius = minDim * 0.46f
            rotate(degrees = outerAngle * 0.5f, pivot = center) {
                for (deg in 0 until 360 step 15) {
                    val rad = Math.toRadians(deg.toDouble())
                    val isMajor = deg % 45 == 0
                    val innerR = tickRadius - (minDim * if (isMajor) 0.038f else 0.02f)
                    val start = Offset(
                        x = center.x + (innerR * cos(rad)).toFloat(),
                        y = center.y + (innerR * sin(rad)).toFloat()
                    )
                    val end = Offset(
                        x = center.x + (tickRadius * cos(rad)).toFloat(),
                        y = center.y + (tickRadius * sin(rad)).toFloat()
                    )
                    drawLine(
                        color = primaryColor.copy(alpha = if (isMajor) 0.65f else 0.28f),
                        start = start,
                        end = end,
                        strokeWidth = minDim * if (isMajor) 0.014f else 0.008f,
                        cap = StrokeCap.Round
                    )
                }
            }

            // Outer rotating segmented telemetry arc
            val outerDiameter = minDim * 0.80f
            val outerTopLeft = Offset(center.x - outerDiameter / 2f, center.y - outerDiameter / 2f)
            rotate(degrees = outerAngle, pivot = center) {
                drawArc(
                    color = primaryColor.copy(alpha = 0.84f),
                    startAngle = 0f,
                    sweepAngle = 108f,
                    useCenter = false,
                    topLeft = outerTopLeft,
                    size = Size(outerDiameter, outerDiameter),
                    style = Stroke(width = minDim * 0.026f, cap = StrokeCap.Round)
                )
                drawArc(
                    color = secondaryColor.copy(alpha = 0.68f),
                    startAngle = 148f,
                    sweepAngle = 115f,
                    useCenter = false,
                    topLeft = outerTopLeft,
                    size = Size(outerDiameter, outerDiameter),
                    style = Stroke(width = minDim * 0.020f, cap = StrokeCap.Round)
                )
            }

            // Inner counter-rotating arc ring
            val innerDiameter = minDim * 0.60f
            val innerTopLeft = Offset(center.x - innerDiameter / 2f, center.y - innerDiameter / 2f)
            rotate(degrees = innerAngle, pivot = center) {
                drawArc(
                    color = secondaryColor.copy(alpha = 0.88f),
                    startAngle = 24f,
                    sweepAngle = 146f,
                    useCenter = false,
                    topLeft = innerTopLeft,
                    size = Size(innerDiameter, innerDiameter),
                    style = Stroke(width = minDim * 0.022f, cap = StrokeCap.Round)
                )
                drawArc(
                    color = primaryColor.copy(alpha = 0.56f),
                    startAngle = 212f,
                    sweepAngle = 92f,
                    useCenter = false,
                    topLeft = innerTopLeft,
                    size = Size(innerDiameter, innerDiameter),
                    style = Stroke(width = minDim * 0.016f, cap = StrokeCap.Round)
                )
            }

            // Subtle inner containment ring around the core
            drawCircle(
                color = primaryColor.copy(alpha = 0.35f),
                radius = minDim * 0.255f,
                center = center,
                style = Stroke(width = minDim * 0.008f)
            )

            // Glowing crystalline reactor core
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        coreHighlight.copy(alpha = 0.94f),
                        primaryColor,
                        secondaryColor.copy(alpha = 0.82f)
                    ),
                    center = center,
                    radius = coreRadius
                ),
                radius = coreRadius,
                center = center
            )
        }
    }
}
