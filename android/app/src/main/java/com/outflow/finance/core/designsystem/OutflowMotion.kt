package com.outflow.finance.core.designsystem

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.outflow.domain.formatting.IndianRupeeFormatter
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow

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
 * Plasma-style rolling odometer count-up with vertical motion blur and feathered vertical edge mask.
 * Triggers a silky 0 -> balance slot-reel count-up whenever Total Balance is unhidden (or updated).
 * Uses tabular figures ("tnum") so digit columns never shift horizontally while rolling.
 */
@Composable
fun PlasmaRollingBalanceText(
    amountPaise: Long,
    privateMode: Boolean,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val tabularStyle = remember(style) { style.copy(fontFeatureSettings = "tnum") }

    if (reducedMotion) {
        Text(
            text = IndianRupeeFormatter.formatPaise(amountPaise, masked = privateMode),
            style = tabularStyle,
            color = color,
            maxLines = 1,
            modifier = modifier
        )
        return
    }

    var wasPrivate by remember { mutableStateOf(privateMode) }
    var lastVisiblePaise by remember { mutableLongStateOf(amountPaise) }
    var startPaise by remember { mutableDoubleStateOf(amountPaise.toDouble()) }
    var endPaise by remember { mutableDoubleStateOf(amountPaise.toDouble()) }
    val progress = remember { Animatable(1f) }
    val countUpEase = remember { CubicBezierEasing(0.16f, 1f, 0.30f, 1f) }

    LaunchedEffect(privateMode, amountPaise) {
        if (privateMode) {
            wasPrivate = true
        } else {
            val unhidNow = wasPrivate
            wasPrivate = false
            val from = if (unhidNow) 0.0 else lastVisiblePaise.toDouble()
            val to = amountPaise.toDouble()
            lastVisiblePaise = amountPaise

            if (from != to) {
                startPaise = from
                endPaise = to
                progress.snapTo(0f)
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = if (unhidNow) 920 else 680,
                        easing = countUpEase
                    )
                )
            } else {
                startPaise = to
                endPaise = to
                progress.snapTo(1f)
            }
        }
    }

    AnimatedContent(
        targetState = privateMode,
        transitionSpec = {
            if (!targetState) {
                // Unhiding: lift in smoothly as odometer rolls up
                (slideInVertically(tween(240, easing = countUpEase)) { it / 3 } + fadeIn(tween(200))) togetherWith
                    (slideOutVertically(tween(180)) { -it / 3 } + fadeOut(tween(140)))
            } else {
                // Hiding: tuck down cleanly into masked dots
                (slideInVertically(tween(220, easing = countUpEase)) { -it / 3 } + fadeIn(tween(180))) togetherWith
                    (slideOutVertically(tween(180)) { it / 3 } + fadeOut(tween(140)))
            }
        },
        label = "balancePrivacyReveal",
        modifier = modifier
    ) { isMasked ->
        if (isMasked) {
            Text(
                text = IndianRupeeFormatter.MASKED_DISPLAY,
                style = tabularStyle,
                color = color,
                maxLines = 1
            )
        } else {
            val p = progress.value
            val currentPaiseDouble = startPaise + (endPaise - startPaise) * p
            val isAnimating = p < 0.999f
            val targetFormatted = remember(amountPaise) {
                IndianRupeeFormatter.formatPaise(amountPaise, masked = false)
            }
            val targetHasPaise = amountPaise % 100L != 0L
            val currentFormatted = if (isAnimating) {
                val displayPaise = if (targetHasPaise) {
                    currentPaiseDouble.toLong()
                } else {
                    (currentPaiseDouble.toLong() / 100L) * 100L
                }
                IndianRupeeFormatter.formatPaise(
                    paise = displayPaise,
                    showPaiseIfNonZero = targetHasPaise,
                    masked = false
                )
            } else {
                targetFormatted
            }

            if (!isAnimating) {
                Text(
                    text = targetFormatted,
                    style = tabularStyle,
                    color = color,
                    maxLines = 1
                )
            } else {
                // Count total integer digits & whether paise decimals are displayed in target
                val absCurrentRupees = abs(currentPaiseDouble) / 100.0
                val deltaRupees = abs(endPaise - startPaise) / 100.0
                // Derivative proxy of ease-out curve: highest near p=0, smoothly reaches 0 at p=1
                val speedFactor = ((1f - p) * (1f - p) * 2.6f).coerceIn(0f, 2.6f)

                val dotIdx = currentFormatted.indexOf('.')
                val intPartEnd = if (dotIdx >= 0) dotIdx else currentFormatted.length
                val intDigitsCount = currentFormatted.substring(0, intPartEnd).count { it.isDigit() }
                var seenIntDigits = 0
                var seenFracDigits = 0

                Row(verticalAlignment = Alignment.CenterVertically) {
                    currentFormatted.forEachIndexed { idx, ch ->
                        if (!ch.isDigit()) {
                            Text(
                                text = ch.toString(),
                                style = tabularStyle,
                                color = color,
                                maxLines = 1
                            )
                        } else {
                            val placeValue: Double = if (idx < intPartEnd) {
                                val power = (intDigitsCount - 1 - seenIntDigits).coerceAtLeast(0)
                                seenIntDigits++
                                10.0.pow(power)
                            } else {
                                seenFracDigits++
                                10.0.pow(-seenFracDigits)
                            }
                            val continuousPos = absCurrentRupees / placeValue
                            val baseDigit = (floor(continuousPos).toLong() % 10L).toInt().coerceIn(0, 9)
                            val nextDigit = (baseDigit + 1) % 10
                            val frac = (continuousPos - floor(continuousPos)).toFloat().coerceIn(0f, 1f)
                            // Digits spinning fast (lower place values early in animation) get Plasma vertical motion blur
                            val slotSpeed = ((deltaRupees / placeValue) * speedFactor).toFloat()
                            val blurDp = when {
                                slotSpeed > 22f -> 4.2f
                                slotSpeed > 10f -> 2.8f
                                slotSpeed > 4f -> 1.5f
                                slotSpeed > 1.5f -> 0.6f
                                else -> 0f
                            }

                            OdometerDigitSlot(
                                currentDigit = baseDigit,
                                nextDigit = nextDigit,
                                fraction = frac,
                                blurDp = blurDp,
                                style = tabularStyle,
                                color = color
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OdometerDigitSlot(
    currentDigit: Int,
    nextDigit: Int,
    fraction: Float,
    blurDp: Float,
    style: TextStyle,
    color: Color
) {
    val blurModifier = if (blurDp > 0.1f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.blur(
            radiusX = 0.dp,
            radiusY = blurDp.dp,
            edgeTreatment = BlurredEdgeTreatment.Unbounded
        )
    } else {
        Modifier
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clipToBounds()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                // Soft vertical feather mask at top & bottom of the reel slot
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.18f to Color.Black,
                        0.82f to Color.Black,
                        1.0f to Color.Transparent
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
            .then(blurModifier)
    ) {
        // Outgoing digit rolling smoothly upward
        Text(
            text = currentDigit.toString(),
            style = style,
            color = color,
            maxLines = 1,
            modifier = Modifier.graphicsLayer {
                translationY = -fraction * size.height
                alpha = (1f - fraction * 0.7f).coerceIn(0f, 1f)
            }
        )
        // Incoming digit rolling smoothly in from below
        Text(
            text = nextDigit.toString(),
            style = style,
            color = color,
            maxLines = 1,
            modifier = Modifier.graphicsLayer {
                translationY = (1f - fraction) * size.height
                alpha = (0.3f + fraction * 0.7f).coerceIn(0f, 1f)
            }
        )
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
