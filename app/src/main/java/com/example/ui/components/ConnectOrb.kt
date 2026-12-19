package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ConnectionPhase
import com.example.ui.theme.LocalRahaColors

@Composable
fun ConnectOrb(
    phase: ConnectionPhase,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rahaColors = LocalRahaColors.current
    val isConnected = phase == ConnectionPhase.CONNECTED
    val isConnecting = phase == ConnectionPhase.CONNECTING || phase == ConnectionPhase.RECONNECTING
    val isDisconnecting = phase == ConnectionPhase.DISCONNECTING
    val isError = phase == ConnectionPhase.ERROR

    val coreColor by animateColorAsState(
        targetValue = when {
            isConnected -> rahaColors.connected
            isConnecting -> rahaColors.connecting
            isError -> rahaColors.danger
            else -> MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "orb_core_color"
    )

    val buttonScale by animateFloatAsState(
        targetValue = when {
            isConnected -> 1.04f
            isDisconnecting -> 0.94f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "orb_scale"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "orb_infinite")
    val pulseRadius by infiniteTransition.animateFloat(
        initialValue = 0.62f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isConnecting) 1250 else 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_radius"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = if (isConnected || isConnecting) 0.50f else 0.22f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isConnecting) 1250 else 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_alpha"
    )
    val spinAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spin_angle"
    )

    val cdText = stringResource(R.string.cd_connect_button)

    Box(
        modifier = modifier.size(256.dp),
        contentAlignment = Alignment.Center
    ) {
        // Outer ambient radar halo + rotating arc
        Canvas(modifier = Modifier.size(256.dp)) {
            val center = this.center
            val maxR = size.minDimension / 2f

            // Ambient soft glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        coreColor.copy(alpha = if (isConnected) 0.30f else 0.14f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxR
                ),
                radius = maxR,
                center = center
            )

            // Expanding pulse ring
            drawCircle(
                color = coreColor.copy(alpha = pulseAlpha),
                radius = maxR * pulseRadius,
                center = center,
                style = Stroke(width = if (isConnecting) 4.dp.toPx() else 2.dp.toPx())
            )

            // Static guide ring
            drawCircle(
                color = coreColor.copy(alpha = 0.24f),
                radius = maxR * 0.72f,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Rotating active sweep arc when connecting/reconnecting
            if (isConnecting) {
                val arcRadius = maxR * 0.78f
                val topLeft = androidx.compose.ui.geometry.Offset(
                    center.x - arcRadius,
                    center.y - arcRadius
                )
                val arcSize = androidx.compose.ui.geometry.Size(arcRadius * 2, arcRadius * 2)
                drawArc(
                    brush = Brush.sweepGradient(
                        0f to Color.Transparent,
                        0.65f to coreColor.copy(alpha = 0.15f),
                        1f to coreColor
                    ),
                    startAngle = spinAngle,
                    sweepAngle = 210f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                )
            } else if (isConnected) {
                drawCircle(
                    color = coreColor.copy(alpha = 0.7f),
                    radius = maxR * 0.76f,
                    center = center,
                    style = Stroke(width = 3.dp.toPx())
                )
            }
        }

        // Main circular clickable button
        Box(
            modifier = Modifier
                .size(168.dp)
                .scale(buttonScale)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            coreColor.copy(alpha = 0.24f),
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                    )
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = true, color = coreColor),
                    onClickLabel = cdText,
                    onClick = onClick
                )
                .testTag("connect_orb_button"),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(144.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.surface,
                                MaterialTheme.colorScheme.surfaceContainerLow
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AnimatedContent(
                        targetState = phase,
                        transitionSpec = {
                            (fadeIn(tween(240)) + scaleIn(initialScale = 0.7f)) togetherWith
                                (fadeOut(tween(180)) + scaleOut(targetScale = 0.7f))
                        },
                        label = "orb_icon_morph"
                    ) { current ->
                        val icon = when (current) {
                            ConnectionPhase.CONNECTED -> Icons.Rounded.Shield
                            ConnectionPhase.CONNECTING, ConnectionPhase.RECONNECTING -> Icons.Rounded.Sync
                            else -> Icons.Rounded.PowerSettingsNew
                        }
                        Icon(
                            imageVector = icon,
                            contentDescription = cdText,
                            tint = coreColor,
                            modifier = Modifier.size(54.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = when (phase) {
                            ConnectionPhase.CONNECTED -> "متصل"
                            ConnectionPhase.CONNECTING -> "اتصال…"
                            ConnectionPhase.RECONNECTING -> "تلاش مجدد"
                            ConnectionPhase.DISCONNECTING -> "قطع…"
                            ConnectionPhase.ERROR -> "تلاش دوباره"
                            ConnectionPhase.DISCONNECTED -> "اتصال"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = coreColor
                    )
                }
            }
        }
    }
}
