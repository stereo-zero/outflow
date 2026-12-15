package com.outflow.finance.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.outflow.finance.R

/**
 * Official Outflow brand emblem rendered from the high-resolution logo asset.
 */
@Composable
fun OutflowLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    onDark: Boolean = false,
    animate: Boolean = false
) {
    val progress = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(animate) {
        if (animate) {
            progress.animateTo(1f, animationSpec = tween(650, easing = FastOutSlowInEasing))
        } else {
            progress.snapTo(1f)
        }
    }

    val scale = 0.86f + 0.14f * progress.value
    Image(
        painter = painterResource(id = R.drawable.outflow_logo),
        contentDescription = "Outflow logo",
        contentScale = ContentScale.Fit,
        modifier = modifier
            .size(size)
            .scale(scale)
            .alpha(progress.value)
            .clip(RoundedCornerShape(percent = 22))
    )
}

@Composable
fun OutflowWordmark(
    modifier: Modifier = Modifier,
    logoSize: Dp = 32.dp,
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
