package com.example.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.CyberGradientBackground
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonViolet
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onTimeout: () -> Unit,
    darkTheme: Boolean = true
) {
    // Animation states
    var startAnimation by remember { mutableStateOf(false) }

    val scaleAnim by animateFloatAsState(
        targetValue = if (startAnimation) 1f else 0.4f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "logo_scale"
    )

    val alphaAnim by animateFloatAsState(
        targetValue = if (startAnimation) 1f else 0f,
        animationSpec = tween(1200, easing = EaseInOutCubic),
        label = "logo_alpha"
    )

    val rotateAnim = rememberInfiniteTransition(label = "rotation")
    val angle by rotateAnim.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(4000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbit_angle"
    )

    LaunchedEffect(Unit) {
        startAnimation = true
        delay(2500) // Delay for visual splash
        onTimeout()
    }

    CyberGradientBackground(darkTheme = darkTheme) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Glowing orbital container
            Box(
                modifier = Modifier
                    .size(160.dp)
                    .scale(scaleAnim)
                    .alpha(alphaAnim)
                    .drawBehind {
                        // Neon violet / cyan orbit ring
                        drawCircle(
                            brush = Brush.sweepGradient(
                                colors = listOf(NeonCyan, NeonViolet, NeonCyan)
                            ),
                            style = Stroke(width = 4.dp.toPx()),
                            radius = (size.width / 2) + 12.dp.toPx()
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                // Circular profile holding custom brand asset
                Box(
                    modifier = Modifier
                        .size(130.dp)
                        .clip(CircleShape)
                        .background(Color.Black)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_daksh_logo),
                        contentDescription = "Daksh AI Logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Premium Heading
            Text(
                text = "DAKSH",
                fontSize = 38.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 6.sp,
                color = if (darkTheme) Color.White else MaterialTheme.colorScheme.primary,
                modifier = Modifier.alpha(alphaAnim)
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Glowing Subtitle
            Text(
                text = "NEURAL COGNITION SYSTEM",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 3.sp,
                color = if (darkTheme) NeonCyan.copy(alpha = 0.8f) else NeonViolet,
                modifier = Modifier.alpha(alphaAnim)
            )
        }
    }
}
