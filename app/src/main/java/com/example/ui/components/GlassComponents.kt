package com.example.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.*

@Composable
fun Modifier.glassModifier(
    shape: Shape = RoundedCornerShape(16.dp),
    borderWidth: Dp = 1.dp,
    darkTheme: Boolean = true
): Modifier {
    val bgColor = if (darkTheme) DarkSurfaceGlass else LightSurfaceGlass
    val borderColor = if (darkTheme) {
        Brush.linearGradient(
            colors = listOf(
                NeonCyan.copy(alpha = 0.4f),
                NeonViolet.copy(alpha = 0.4f),
                Color.Transparent
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                DeepIndigo.copy(alpha = 0.3f),
                NeonViolet.copy(alpha = 0.3f),
                Color.Transparent
            )
        )
    }

    return this
        .clip(shape)
        .background(bgColor)
        .border(borderWidth, borderColor, shape)
}

@Composable
fun Modifier.neonGlowModifier(
    color: Color = NeonCyan,
    glowRadius: Float = 20f
): Modifier {
    val infiniteTransition = rememberInfiniteTransition(label = "neon_glow")
    val glowAnim by infiniteTransition.animateFloat(
        initialValue = glowRadius * 0.7f,
        targetValue = glowRadius * 1.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_radius"
    )

    return this.drawBehind {
        drawCircle(
            color = color,
            radius = glowAnim,
            center = Offset(size.width / 2, size.height / 2),
            alpha = 0.15f
        )
    }
}

@Composable
fun CyberGradientBackground(
    darkTheme: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "bg_flow")
    val offsetAnim by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(40000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "offset"
    )

    val bgBrush = if (darkTheme) {
        Brush.linearGradient(
            colors = listOf(
                DarkBackground,
                Color(0xFF0C0E1F),
                Color(0xFF140D24),
                DarkBackground
            ),
            start = Offset(offsetAnim, 0f),
            end = Offset(offsetAnim + 1000f, 1000f)
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                LightBackground,
                Color(0xFFE6E9FE),
                Color(0xFFFBE8FF),
                LightBackground
            ),
            start = Offset(offsetAnim, 0f),
            end = Offset(offsetAnim + 1000f, 1000f)
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
    ) {
        // Decorative glowing background shapes (only in dark mode for battery/visual aesthetic)
        if (darkTheme) {
            Box(
                modifier = Modifier
                    .size(300.dp)
                    .offset(x = (-100).dp, y = (-100).dp)
                    .drawBehind {
                        drawCircle(
                            color = NeonCyan,
                            radius = size.width / 2,
                            alpha = 0.08f
                        )
                    }
            )
            Box(
                modifier = Modifier
                    .size(400.dp)
                    .offset(x = 250.dp, y = 400.dp)
                    .drawBehind {
                        drawCircle(
                            color = NeonViolet,
                            radius = size.width / 2,
                            alpha = 0.06f
                        )
                    }
            )
        }
        content()
    }
}
