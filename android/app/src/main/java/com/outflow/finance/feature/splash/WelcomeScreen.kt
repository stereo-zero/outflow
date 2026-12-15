package com.outflow.finance.feature.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.outflow.finance.core.designsystem.OutflowLogoMark
import com.outflow.finance.core.designsystem.OutflowPrimaryButton
import com.outflow.finance.core.designsystem.OutflowTheme

@Composable
fun WelcomeScreen(
    onGetStarted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = OutflowTheme.colors
    val contentAlpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        contentAlpha.animateTo(1f, animationSpec = tween(700, easing = FastOutSlowInEasing))
    }

    val obsidianTop = Color(0xFF0B0A11)
    val obsidianBottom = Color(0xFF171110)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(obsidianTop, obsidianBottom)))
    ) {
        // Glowing curved orange ribbons
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Top-right radial ambient warmth
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        colors.accentPrimary.copy(alpha = 0.28f),
                        colors.accentPrimary.copy(alpha = 0.06f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.85f, h * 0.18f),
                    radius = w * 0.85f
                ),
                radius = w * 0.85f,
                center = Offset(w * 0.85f, h * 0.18f)
            )

            // Bottom-left radial ambient warmth
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        colors.accentDeep.copy(alpha = 0.24f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.15f, h * 0.72f),
                    radius = w * 0.75f
                ),
                radius = w * 0.75f,
                center = Offset(w * 0.15f, h * 0.72f)
            )

            val ribbonBrush = Brush.linearGradient(
                colors = listOf(
                    colors.accentDeep.copy(alpha = 0.0f),
                    colors.accentPrimary.copy(alpha = 0.75f),
                    colors.accentSecondary.copy(alpha = 0.90f),
                    colors.accentPrimary.copy(alpha = 0.0f)
                ),
                start = Offset(0f, h * 0.25f),
                end = Offset(w, h * 0.65f)
            )

            val ribbon1 = Path().apply {
                moveTo(-w * 0.1f, h * 0.34f)
                cubicTo(w * 0.28f, h * 0.16f, w * 0.68f, h * 0.50f, w * 1.12f, h * 0.26f)
            }
            drawPath(
                path = ribbon1,
                brush = ribbonBrush,
                style = Stroke(width = 48.dp.toPx(), cap = StrokeCap.Round)
            )

            val ribbon2 = Path().apply {
                moveTo(-w * 0.1f, h * 0.48f)
                cubicTo(w * 0.35f, h * 0.64f, w * 0.65f, h * 0.28f, w * 1.12f, h * 0.56f)
            }
            drawPath(
                path = ribbon2,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        colors.accentPrimary.copy(alpha = 0.32f),
                        colors.accentSecondary.copy(alpha = 0.45f),
                        Color.Transparent
                    ),
                    start = Offset(0f, h * 0.45f),
                    end = Offset(w, h * 0.55f)
                ),
                style = Stroke(width = 24.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 28.dp, vertical = 32.dp)
                .alpha(contentAlpha.value),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(modifier = Modifier.height(24.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                OutflowLogoMark(
                    size = 86.dp,
                    onDark = true,
                    animate = true
                )
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = "Outflow",
                    style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Know where your money goes.",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal),
                    color = Color.White.copy(alpha = 0.74f),
                    textAlign = TextAlign.Center
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 4-dot indicator matching welcome flow
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(colors.accentPrimary)
                    )
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.28f))
                        )
                    }
                }
                Spacer(modifier = Modifier.height(28.dp))
                OutflowPrimaryButton(
                    text = "Get started",
                    onClick = onGetStarted,
                    trailingIcon = Icons.AutoMirrored.Rounded.ArrowForward,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
