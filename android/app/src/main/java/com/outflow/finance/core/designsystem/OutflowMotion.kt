package com.outflow.finance.core.designsystem

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.outflow.domain.formatting.IndianRupeeFormatter
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.floor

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
 * Plasma-style per-digit rolling odometer with real GPU vertical motion blur and feathered reel mask.
 * - On HIDE (false -> true): smoothly blurs & glides into masked bullets (`₹ ••••••`).
 * - On UNHIDE (true -> false) or balance update: immediately spins every digit column upward from
 *   frame 1 with vertical motion blur, locking digits left-to-right with staggered deceleration.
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
    val targetFormatted = remember(amountPaise) {
        IndianRupeeFormatter.formatPaise(amountPaise, masked = false)
    }

    if (reducedMotion) {
        Text(
            text = if (privateMode) IndianRupeeFormatter.MASKED_DISPLAY else targetFormatted,
            style = tabularStyle,
            color = color,
            maxLines = 1,
            modifier = modifier
        )
        return
    }

    var wasPrivate by remember { mutableStateOf(privateMode) }
    var lastAmountPaise by remember { mutableLongStateOf(amountPaise) }
    val revealProgress = remember { Animatable(if (privateMode) 0f else 1f) }
    val maskProgress = remember { Animatable(if (privateMode) 1f else 0f) }

    LaunchedEffect(privateMode, amountPaise) {
        if (privateMode) {
            wasPrivate = true
            revealProgress.snapTo(0f)
            maskProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 280, easing = androidx.compose.animation.core.FastOutSlowInEasing)
            )
        } else {
            maskProgress.snapTo(0f)
            if (wasPrivate || lastAmountPaise != amountPaise) {
                wasPrivate = false
                lastAmountPaise = amountPaise
                revealProgress.snapTo(0f)
                revealProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = 1400,
                        easing = LinearEasing
                    )
                )
            }
        }
    }

    if (privateMode) {
        val mp = maskProgress.value
        val hideBlur = ((1f - mp) * 8f).coerceAtLeast(0f)
        val hideBlurMod = if (hideBlur > 0.3f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Modifier.blur(
                radiusX = (hideBlur * 0.35f).coerceAtLeast(0.6f).dp,
                radiusY = hideBlur.dp,
                edgeTreatment = BlurredEdgeTreatment.Unbounded
            )
        } else {
            Modifier
        }
        Box(
            modifier = modifier
                .then(hideBlurMod)
                .graphicsLayer {
                    val s = lerp(0.92f, 1f, mp)
                    scaleX = s
                    scaleY = s
                    alpha = lerp(0.35f, 1f, mp)
                    translationY = (1f - mp) * 10.dp.toPx()
                }
        ) {
            Text(
                text = IndianRupeeFormatter.MASKED_DISPLAY,
                style = tabularStyle,
                color = color,
                maxLines = 1
            )
        }
        return
    }

    val p = revealProgress.value
    if (p >= 0.999f) {
        Text(
            text = targetFormatted,
            style = tabularStyle,
            color = color,
            maxLines = 1,
            modifier = modifier
        )
    } else {
        val totalDigits = targetFormatted.count { it.isDigit() }.coerceAtLeast(1)
        var digitIdx = 0
        // Subtle bloom scale as the balance unlocks and settles
        val bloomScale = if (p < 0.15f) {
            lerp(0.95f, 1.02f, p / 0.15f)
        } else {
            lerp(1.02f, 1f, ((p - 0.15f) / 0.85f).coerceIn(0f, 1f))
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = modifier.graphicsLayer {
                scaleX = bloomScale
                scaleY = bloomScale
            }
        ) {
            targetFormatted.forEach { ch ->
                if (!ch.isDigit()) {
                    Text(
                        text = ch.toString(),
                        style = tabularStyle,
                        color = color,
                        maxLines = 1
                    )
                } else {
                    val idx = digitIdx++
                    val targetDigit = ch - '0'
                    // Stagger lock-in left-to-right: leftmost settles at p=0.55, rightmost at p=1.0
                    val settleAt = (0.55f + (idx.toFloat() / totalDigits.toFloat()) * 0.45f).coerceIn(0.55f, 1.0f)
                    val localT = (p / settleAt).coerceIn(0f, 1f)
                    // Smooth cubic ease-out: fast energetic spin at start, crisp deceleration into slot
                    val inv = 1f - localT
                    val eased = 1f - (inv * inv * inv)
                    val velocity = 3f * inv * inv

                    // Leftmost spins ~1.5 turns, rightmost spins ~5-7 turns
                    val extraCycles = 1 + idx
                    val totalSteps = (extraCycles * 10 + targetDigit).toFloat()
                    val currentStep = totalSteps * eased

                    val baseDigit = (floor(currentStep).toInt() % 10 + 10) % 10
                    val prevDigit = (baseDigit + 9) % 10
                    val nextDigit = (baseDigit + 1) % 10
                    val frac = (currentStep - floor(currentStep)).coerceIn(0f, 1f)

                    // Real GPU vertical blur (both radiusX > 0 and radiusY > 0 required by Compose Blur.kt!)
                    val angularSpeed = velocity * (totalSteps / 10f)
                    val blurDp = when {
                        localT >= 0.95f -> 0f
                        angularSpeed > 4.0f -> 8.0f
                        angularSpeed > 2.2f -> 5.5f
                        angularSpeed > 1.0f -> 3.2f
                        angularSpeed > 0.35f -> 1.4f
                        else -> 0f
                    }

                    OdometerDigitSlot(
                        prevDigit = prevDigit,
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

@Composable
private fun OdometerDigitSlot(
    prevDigit: Int,
    currentDigit: Int,
    nextDigit: Int,
    fraction: Float,
    blurDp: Float,
    style: TextStyle,
    color: Color
) {
    // IMPORTANT: Compose Modifier.blur requires BOTH radiusX > 0.dp AND radiusY > 0.dp!
    val blurModifier = if (blurDp > 0.2f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.blur(
            radiusX = (blurDp * 0.16f).coerceAtLeast(0.6f).dp,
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
                // Soft vertical feather mask at top & bottom of the odometer slot
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.16f to Color.Black,
                        0.84f to Color.Black,
                        1.0f to Color.Transparent
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
            .then(blurModifier)
    ) {
        // Upper trailing ghost digit for dense vertical slot-machine motion streak
        if (blurDp > 1.0f) {
            Text(
                text = prevDigit.toString(),
                style = style,
                color = color,
                maxLines = 1,
                modifier = Modifier.graphicsLayer {
                    translationY = (-1f - fraction) * size.height * 0.72f
                    alpha = 0.28f
                }
            )
        }
        // Outgoing digit rolling smoothly upward
        Text(
            text = currentDigit.toString(),
            style = style,
            color = color,
            maxLines = 1,
            modifier = Modifier.graphicsLayer {
                translationY = -fraction * size.height
                alpha = (1f - fraction * 0.65f).coerceIn(0f, 1f)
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
                alpha = (0.35f + fraction * 0.65f).coerceIn(0f, 1f)
            }
        )
    }
}

/**
 * Plasma-style live amount typing display for Add Expense:
 * - Each typed digit pops smoothly up from below with spring physics while the row smoothly recenters.
 * - Live Indian Rupee comma grouping as you type (e.g. "2500" -> "₹2,500").
 * - Smooth color transition from muted ₹0 to active ink (or red warning).
 * - Crisp horizontal Plasma error shake + haptic pulse whenever input exceeds available balance/budget.
 */
@Composable
fun PlasmaTypedAmountDisplay(
    rawInput: String,
    isWarning: Boolean,
    activeColor: Color,
    mutedColor: Color,
    style: TextStyle,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    val tabularStyle = remember(style) { style.copy(fontFeatureSettings = "tnum") }

    val formatted = remember(rawInput) { formatLiveIndianAmountInput(rawInput) }
    val isEmpty = rawInput.isEmpty() || rawInput == "0"

    val targetColor = if (isEmpty) mutedColor else activeColor
    val animatedColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(durationMillis = 220),
        label = "typedAmountColor"
    )

    // Trigger crisp Plasma horizontal shake whenever user types into/while in warning state
    val shakeOffset = remember { Animatable(0f) }
    var wasWarning by remember { mutableStateOf(false) }
    LaunchedEffect(isWarning, rawInput) {
        if (!reducedMotion && isWarning && (!wasWarning || rawInput.isNotEmpty())) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            shakeOffset.snapTo(0f)
            val offsets = listOf(12f, -10f, 7f, -4f, 0f)
            for (target in offsets) {
                shakeOffset.animateTo(
                    targetValue = target,
                    animationSpec = spring(dampingRatio = 0.55f, stiffness = 950f)
                )
            }
        }
        wasWarning = isWarning
    }

    // Smooth auto-scale down for very long amounts so digits never wrap onto 2 lines
    val lengthScale = when {
        formatted.length >= 12 -> 0.72f
        formatted.length >= 10 -> 0.82f
        formatted.length >= 8 -> 0.90f
        else -> 1f
    }

    Row(
        modifier = modifier
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = Spring.StiffnessMedium
                )
            )
            .graphicsLayer {
                translationX = shakeOffset.value.dp.toPx()
                scaleX = lengthScale
                scaleY = lengthScale
            },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        formatted.forEachIndexed { index, ch ->
            // Key each character by position + char so newly typed trailing digits pop in smoothly
            key(index, ch) {
                PlasmaTypedChar(
                    char = ch,
                    animateEntrance = !reducedMotion && !(index == 0 && ch == '₹'),
                    style = tabularStyle,
                    color = animatedColor
                )
            }
        }
    }
}

@Composable
private fun PlasmaTypedChar(
    char: Char,
    animateEntrance: Boolean,
    style: TextStyle,
    color: Color
) {
    val enterProgress = remember { Animatable(if (animateEntrance) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (animateEntrance) {
            enterProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.68f,
                    stiffness = 460f
                )
            )
        }
    }

    Text(
        text = char.toString(),
        style = style,
        color = color,
        maxLines = 1,
        modifier = Modifier.graphicsLayer {
            val p = enterProgress.value
            if (p < 0.999f) {
                translationY = (1f - p) * 20.dp.toPx()
                val s = lerp(0.68f, 1f, p)
                scaleX = s
                scaleY = s
                alpha = p.coerceIn(0f, 1f)
            }
        }
    )
}

private fun formatLiveIndianAmountInput(rawInput: String): String {
    if (rawInput.isEmpty()) return "₹0"
    val dotIdx = rawInput.indexOf('.')
    val intPart = if (dotIdx >= 0) rawInput.substring(0, dotIdx) else rawInput
    val fracPart = if (dotIdx >= 0) rawInput.substring(dotIdx) else ""
    val digitsOnly = intPart.filter { it.isDigit() }
    val groupedInt = if (digitsOnly.length <= 3) {
        digitsOnly.ifEmpty { "0" }
    } else {
        val last3 = digitsOnly.takeLast(3)
        val rest = digitsOnly.dropLast(3)
        val sb = StringBuilder()
        var i = rest.length % 2
        if (i > 0) {
            sb.append(rest.substring(0, i))
            if (i < rest.length) sb.append(',')
        }
        while (i < rest.length) {
            sb.append(rest.substring(i, i + 2))
            i += 2
            if (i < rest.length) sb.append(',')
        }
        sb.append(',').append(last3).toString()
    }
    return "₹$groupedInt$fracPart"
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
