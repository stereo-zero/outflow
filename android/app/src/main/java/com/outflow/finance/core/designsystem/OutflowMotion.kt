package com.outflow.finance.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * Provides the live signed page offset for the current tab inside the main HorizontalPager:
 *  -  0f = centered on screen
 *  - +1f = one full page to the right (entering from right)
 *  - -1f = one full page to the left (exiting to left)
 * Read exclusively inside Modifier.graphicsLayer / draw lambdas so transitions run at locked 120fps
 * with zero per-frame recompositions.
 */
val LocalTabPageOffset = staticCompositionLocalOf<() -> Float> { { 0f } }

/** Whether user enabled Reduced Motion in Outflow Settings. */
val LocalReducedMotion = staticCompositionLocalOf { false }

/**
 * Plasma-inspired fluid spring specs: velvety long-tail deceleration, zero robotic snap.
 */
object OutflowMotionSpecs {
    val tabSpring = spring<Float>(dampingRatio = 0.92f, stiffness = 210f)
    val segmentSpring = spring<Float>(dampingRatio = 0.88f, stiffness = 240f)
    val contentSlideSpring = spring<IntOffset>(dampingRatio = 0.92f, stiffness = 220f)
}

/**
 * Multi-plane 3D hero card motion modeled on Plasma Card Tier Switch:
 * The hero card leads slightly ahead with a gentle 3D perspective turn, subtle Z-tilt arc,
 * soft lift, scale bloom, and smooth opacity fade — running purely on the GPU graphicsLayer.
 */
fun Modifier.plasmaHeroCardMotion(): Modifier = composed {
    val offsetProvider = LocalTabPageOffset.current
    val reducedMotion = LocalReducedMotion.current
    if (reducedMotion) return@composed this

    this.graphicsLayer {
        val offset = offsetProvider().coerceIn(-1f, 1f)
        val absOffset = abs(offset)
        cameraDistance = 14f * density
        rotationY = -offset * 15f
        rotationZ = offset * 5.8f
        translationX = offset * size.width * 0.14f
        translationY = absOffset * 20.dp.toPx()
        val scale = lerp(1f, 0.89f, absOffset)
        scaleX = scale
        scaleY = scale
        alpha = lerp(1f, 0.25f, absOffset)
    }
}

/**
 * Staggered body layer follow-through modeled on Plasma Card Tier Switch:
 * Lower cards, charts, and lists trail smoothly behind the hero card at increasing parallax depth,
 * creating fluid multi-plane separation instead of a flat single-wall slide.
 */
fun Modifier.plasmaStaggeredLayer(depth: Float = 1f): Modifier = composed {
    val offsetProvider = LocalTabPageOffset.current
    val reducedMotion = LocalReducedMotion.current
    if (reducedMotion) return@composed this

    this.graphicsLayer {
        val offset = offsetProvider().coerceIn(-1f, 1f)
        val absOffset = abs(offset)
        translationX = offset * size.width * (0.12f * depth)
        translationY = absOffset * (10.dp.toPx() * depth)
        val scale = lerp(1f, 0.955f, absOffset)
        scaleX = scale
        scaleY = scale
        alpha = lerp(1f, 0.16f, (absOffset * 1.15f).coerceIn(0f, 1f))
    }
}

/**
 * Plasma-inspired screen entrance reveal for secondary / detail screens:
 * Hero cards glide in with a subtle 3D tilt & scale bloom while lower cards follow with
 * velvety staggered parallax (40ms step) — purely on the GPU graphicsLayer.
 */
fun Modifier.plasmaScreenReveal(
    order: Int = 0,
    isHero: Boolean = false
): Modifier = composed {
    val reducedMotion = LocalReducedMotion.current
    if (reducedMotion) return@composed this

    val progress = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        if (order > 0) delay((order.coerceAtMost(8) * 40L))
        progress.animateTo(0f, animationSpec = OutflowMotionSpecs.tabSpring)
    }

    this.graphicsLayer {
        val p = progress.value
        if (p > 0.001f) {
            if (isHero) {
                cameraDistance = 14f * density
                rotationY = -p * 10f
                rotationZ = p * 3.2f
                translationY = p * 26.dp.toPx()
                val s = lerp(1f, 0.92f, p)
                scaleX = s
                scaleY = s
                alpha = lerp(1f, 0f, (p * 1.15f).coerceIn(0f, 1f))
            } else {
                translationY = p * 22.dp.toPx()
                val s = lerp(1f, 0.965f, p)
                scaleX = s
                scaleY = s
                alpha = lerp(1f, 0f, (p * 1.2f).coerceIn(0f, 1f))
            }
        }
    }
}

/**
 * Ambient top aura that smoothly morphs its subtle tint across tabs
 * (Home -> warm orange, Transactions -> cool azure, Analytics -> warm violet, Budgets -> emerald).
 */
@Composable
fun PlasmaAmbientBackdrop(
    pageProgressProvider: () -> Float,
    modifier: Modifier = Modifier
) {
    val colors = OutflowTheme.colors
    val tabTints = listOf(
        colors.accentPrimary,      // Home
        Color(0xFF3085F5),         // Transactions
        Color(0xFF9560F7),         // Analytics
        Color(0xFF11844E)          // Budgets
    )
    val baseAlpha = if (colors.isDark) 0.16f else 0.11f

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(260.dp)
    ) {
        val progress = pageProgressProvider().coerceIn(0f, (tabTints.size - 1).toFloat())
        val low = progress.toInt().coerceIn(0, tabTints.lastIndex)
        val high = (low + 1).coerceIn(0, tabTints.lastIndex)
        val fraction = progress - low
        val blended = lerp(tabTints[low], tabTints[high], fraction)

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    blended.copy(alpha = baseAlpha),
                    blended.copy(alpha = baseAlpha * 0.35f),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.5f, -size.height * 0.15f),
                radius = size.width * 0.95f
            ),
            radius = size.width * 0.95f,
            center = Offset(size.width * 0.5f, -size.height * 0.15f)
        )
    }
}
