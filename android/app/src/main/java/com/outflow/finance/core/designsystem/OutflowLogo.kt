package com.outflow.finance.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Crisp Compose Canvas vector of the Outflow O-ring + wallet silhouette + warm sweeping arrow.
 */
@Composable
fun OutflowLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    onDark: Boolean = false,
    animate: Boolean = false
) {
    val colors = OutflowTheme.colors
    val progress = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(animate) {
        if (animate) {
            progress.animateTo(1f, animationSpec = tween(750, easing = FastOutSlowInEasing))
        } else {
            progress.snapTo(1f)
        }
    }

    val ringColor = if (onDark) Color.White else colors.inkPrimary
    val accentStart = colors.accentPrimary
    val accentEnd = colors.accentSecondary

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "Outflow logo" }
    ) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.115f
        val p = progress.value

        // Outer O-ring (open at top-right for the sweeping arrow)
        drawArc(
            color = ringColor,
            startAngle = 25f,
            sweepAngle = 285f * p,
            useCenter = false,
            topLeft = Offset(stroke, stroke),
            size = Size(w - stroke * 2f, h - stroke * 2f),
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )

        // Inner stylized wallet card body
        val walletWidth = w * 0.36f
        val walletHeight = h * 0.25f
        val walletLeft = w * 0.29f
        val walletTop = h * 0.44f
        drawRoundRect(
            color = ringColor.copy(alpha = 0.92f * p),
            topLeft = Offset(walletLeft, walletTop),
            size = Size(walletWidth, walletHeight),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
            style = Stroke(width = stroke * 0.62f)
        )

        // Wallet clasp dot
        drawCircle(
            color = accentStart.copy(alpha = p),
            radius = w * 0.036f,
            center = Offset(walletLeft + walletWidth * 0.72f, walletTop + walletHeight * 0.5f)
        )

        // Warm orange sweeping outflow arrow exiting top-right
        if (p > 0.15f) {
            val arrowProgress = ((p - 0.15f) / 0.85f).coerceIn(0f, 1f)
            val startX = w * 0.44f
            val startY = h * 0.50f
            val endX = w * (0.44f + 0.42f * arrowProgress)
            val endY = h * (0.50f - 0.34f * arrowProgress)

            val arrowBrush = Brush.linearGradient(
                colors = listOf(accentStart, accentEnd),
                start = Offset(startX, startY),
                end = Offset(w * 0.90f, h * 0.12f)
            )

            val shaft = Path().apply {
                moveTo(startX, startY)
                quadraticTo(
                    w * 0.60f,
                    h * 0.30f,
                    endX,
                    endY
                )
            }
            drawPath(
                path = shaft,
                brush = arrowBrush,
                style = Stroke(width = stroke * 0.95f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Arrowhead
            val headSize = w * 0.19f * arrowProgress
            val head = Path().apply {
                moveTo(endX - headSize, endY - headSize * 0.08f)
                lineTo(endX, endY)
                lineTo(endX - headSize * 0.18f, endY + headSize)
            }
            drawPath(
                path = head,
                brush = arrowBrush,
                style = Stroke(width = stroke * 0.90f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
fun OutflowWordmark(
    modifier: Modifier = Modifier,
    logoSize: Dp = 30.dp,
    onDark: Boolean = false
) {
    val colors = OutflowTheme.colors
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutflowLogoMark(size = logoSize, onDark = onDark)
        Text(
            text = "Outflow",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = if (onDark) Color.White else colors.inkPrimary
        )
    }
}
