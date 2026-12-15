package com.outflow.finance.core.designsystem

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class BarChartEntry(
    val label: String,
    val valuePaise: Long,
    val isToday: Boolean = false,
    val detailText: String = ""
)

data class DonutSlice(
    val id: String,
    val label: String,
    val amountPaise: Long,
    val percentage: Float,
    val colorHex: String
)

data class TrendPoint(
    val label: String,
    val valuePaise: Long
)

data class HeatmapCell(
    val dayOfMonth: Int,
    val intensity: Float,
    val amountPaise: Long,
    val isToday: Boolean = false
)

@Composable
fun MonthlyBarChart(
    entries: List<BarChartEntry>,
    modifier: Modifier = Modifier,
    masked: Boolean = false,
    selectedIndex: Int? = null,
    onSelectBar: ((Int) -> Unit)? = null,
    onClickChart: (() -> Unit)? = null
) {
    val colors = OutflowTheme.colors
    var internalSelected by remember { mutableStateOf<Int?>(null) }
    val activeIndex = selectedIndex ?: internalSelected

    val maxVal = remember(entries) { max(entries.maxOfOrNull { it.valuePaise } ?: 0L, 1L) }
    val chartDescription = if (masked) {
        "Monthly spending chart, amounts hidden"
    } else if (entries.isEmpty()) {
        "Monthly spending chart with no data"
    } else {
        "Monthly spending bar chart with ${entries.size} periods"
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(176.dp)
            .semantics { contentDescription = chartDescription }
            .then(
                if (onClickChart != null && onSelectBar == null) {
                    Modifier.clickable(onClick = onClickChart)
                } else {
                    Modifier
                }
            )
    ) {
        if (masked) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.backgroundSecondary),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Amounts hidden",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = colors.inkMuted
                )
            }
            return@Box
        }

        if (entries.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No spending recorded yet",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkMuted
                )
            }
            return@Box
        }

        Column(modifier = Modifier.fillMaxSize()) {
            val activeEntry = activeIndex?.let { entries.getOrNull(it) }
            if (activeEntry != null && activeEntry.detailText.isNotBlank()) {
                Text(
                    text = "${activeEntry.label}: ${activeEntry.detailText}",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.accentPrimary,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            } else {
                Spacer(modifier = Modifier.height(6.dp))
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .pointerInput(entries) {
                        detectTapGestures { offset ->
                            if (entries.isEmpty()) return@detectTapGestures
                            val slotWidth = size.width.toFloat() / entries.size
                            val idx = (offset.x / slotWidth).toInt().coerceIn(0, entries.lastIndex)
                            internalSelected = idx
                            onSelectBar?.invoke(idx) ?: onClickChart?.invoke()
                        }
                    }
            ) {
                val count = entries.size
                val slotWidth = size.width / count
                val barWidth = (slotWidth * 0.54f).coerceIn(6.dp.toPx(), 26.dp.toPx())
                val chartHeight = size.height

                // Subtle horizontal baseline
                drawLine(
                    color = colors.divider,
                    start = Offset(0f, chartHeight),
                    end = Offset(size.width, chartHeight),
                    strokeWidth = 1.dp.toPx()
                )

                entries.forEachIndexed { index, entry ->
                    val ratio = (entry.valuePaise.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                    val barHeight = if (entry.valuePaise > 0L) {
                        max(ratio * (chartHeight - 8.dp.toPx()), 6.dp.toPx())
                    } else {
                        3.dp.toPx()
                    }
                    val left = index * slotWidth + (slotWidth - barWidth) / 2f
                    val top = chartHeight - barHeight
                    val isHighlighted = activeIndex == index || (activeIndex == null && entry.isToday)

                    val brush = when {
                        entry.valuePaise <= 0L -> Brush.verticalGradient(
                            listOf(colors.divider, colors.divider)
                        )
                        isHighlighted -> Brush.verticalGradient(
                            listOf(colors.accentSecondary, colors.accentDeep)
                        )
                        else -> Brush.verticalGradient(
                            listOf(
                                colors.accentPrimary.copy(alpha = 0.85f),
                                colors.accentPrimary.copy(alpha = 0.42f)
                            )
                        )
                    }

                    drawRoundRect(
                        brush = brush,
                        topLeft = Offset(left, top),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val step = max(1, entries.size / 6)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                entries.forEachIndexed { index, entry ->
                    if (index % step == 0 || index == entries.lastIndex) {
                        Text(
                            text = entry.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (activeIndex == index) colors.accentPrimary else colors.inkMuted,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CategoryDonutChart(
    slices: List<DonutSlice>,
    totalFormatted: String,
    modifier: Modifier = Modifier,
    masked: Boolean = false,
    selectedSliceId: String? = null,
    onSelectSlice: ((String?) -> Unit)? = null,
    onOpenSlice: ((String) -> Unit)? = null,
    formatAmount: (Long) -> String = { "₹${it / 100}" },
    chartSize: Dp = 216.dp
) {
    val colors = OutflowTheme.colors
    val reducedMotion = LocalReducedMotion.current
    val haptics = LocalHapticFeedback.current
    val totalValue = remember(slices) { slices.sumOf { it.amountPaise }.coerceAtLeast(1L) }
    val latestSelectedId by rememberUpdatedState(selectedSliceId)
    val latestOnSelect by rememberUpdatedState(onSelectSlice)

    // Smooth clockwise sweep-in & subtle spin-in whenever Analytics enters view or slices change
    val tabOffsetProvider = LocalTabPageOffset.current
    val isTabVisible by remember(tabOffsetProvider) {
        derivedStateOf { abs(tabOffsetProvider()) < 0.45f }
    }
    val dataKey = remember(slices, masked) {
        if (masked) "masked" else slices.joinToString("|") { "${it.id}:${it.amountPaise}" }
    }
    val sweepReveal = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(dataKey, isTabVisible, reducedMotion) {
        if (reducedMotion) {
            sweepReveal.snapTo(1f)
        } else if (isTabVisible) {
            sweepReveal.snapTo(0f)
            sweepReveal.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 740, easing = FastOutSlowInEasing)
            )
        } else {
            sweepReveal.snapTo(0f)
        }
    }

    // Per-slice spring emphasis for radial pop-out, thickness, and outer glow
    val sliceEmphases = slices.map { slice ->
        key(slice.id) {
            val emphasis by animateFloatAsState(
                targetValue = if (selectedSliceId == slice.id && !masked) 1f else 0f,
                animationSpec = if (reducedMotion) {
                    snap()
                } else {
                    spring(dampingRatio = 0.62f, stiffness = 380f)
                },
                label = "donutSliceEmphasis_${slice.id}"
            )
            emphasis
        }
    }

    val unselectedAlpha by animateFloatAsState(
        targetValue = if (selectedSliceId != null && !masked) 0.30f else 1f,
        animationSpec = if (reducedMotion) snap() else tween(220),
        label = "donutUnselectedAlpha"
    )

    val selectedSlice = remember(slices, selectedSliceId, masked) {
        if (masked) null else slices.firstOrNull { it.id == selectedSliceId }
    }

    val description = if (masked) {
        "Spending breakdown donut chart, amounts hidden"
    } else if (selectedSlice != null) {
        "Selected category ${selectedSlice.label}, ${formatAmount(selectedSlice.amountPaise)}, ${selectedSlice.percentage.roundToInt()} percent"
    } else {
        "Category spending donut chart, total spent $totalFormatted across ${slices.size} categories"
    }

    fun findSliceIdAt(offset: Offset, width: Int, height: Int): String? {
        if (slices.isEmpty() || masked) return null
        val cx = width / 2f
        val cy = height / 2f
        val dist = hypot(offset.x - cx, offset.y - cy)
        val outerR = min(cx, cy)
        val innerR = outerR * 0.48f
        if (dist !in innerR..outerR) return null

        var angleDeg = Math.toDegrees(atan2((offset.y - cy).toDouble(), (offset.x - cx).toDouble())).toFloat()
        angleDeg = (angleDeg + 90f + 360f) % 360f
        var acc = 0f
        for (slice in slices) {
            val sweep = (slice.amountPaise.toFloat() / totalValue.toFloat()) * 360f
            if (angleDeg in acc..(acc + sweep)) {
                return slice.id
            }
            acc += sweep
        }
        return slices.lastOrNull()?.id
    }

    Box(
        modifier = modifier
            .size(chartSize)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(slices, totalValue, masked) {
                    if (slices.isEmpty() || masked) return@pointerInput
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downSlice = findSliceIdAt(down.position, size.width, size.height) ?: return@awaitEachGesture
                        var isDraggingRing = false
                        var lastScrubbedId: String? = null

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (!isDraggingRing) {
                                    // Crisp tap toggles selection on/off
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val nextId = if (latestSelectedId == downSlice) null else downSlice
                                    latestOnSelect?.invoke(nextId)
                                }
                                break
                            }

                            val dx = change.position.x - down.position.x
                            val dy = change.position.y - down.position.y
                            val distMoved = hypot(dx, dy)

                            if (!isDraggingRing && distMoved > touchSlop) {
                                val hovered = findSliceIdAt(change.position, size.width, size.height)
                                // Yield cleanly to LazyColumn vertical scroll if user drags straight vertically off the ring
                                if (hovered == null && abs(dy) > abs(dx) * 1.4f) {
                                    break
                                }
                                isDraggingRing = true
                            }

                            if (isDraggingRing) {
                                change.consume()
                                val hovered = findSliceIdAt(change.position, size.width, size.height)
                                if (hovered != null && hovered != lastScrubbedId) {
                                    lastScrubbedId = hovered
                                    if (hovered != latestSelectedId) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        latestOnSelect?.invoke(hovered)
                                    }
                                }
                            }
                        }
                    }
                }
        ) {
            val baseStroke = 22.dp.toPx()
            val inset = baseStroke / 2f + 12.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)

            if (slices.isEmpty() || masked) {
                drawArc(
                    color = colors.divider,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = baseStroke)
                )
                return@Canvas
            }

            // Subtle faint track ring underneath while sweeping in
            drawArc(
                color = colors.divider.copy(alpha = 0.45f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = baseStroke * 0.78f)
            )

            val progress = sweepReveal.value.coerceIn(0f, 1f)
            val spinOffset = (1f - progress) * -26f
            val totalVisibleDegrees = 360f * progress
            val gapDeg = if (slices.size > 1) 4.2f else 0f

            var accDeg = 0f
            slices.forEachIndexed { index, slice ->
                val rawSweep = (slice.amountPaise.toFloat() / totalValue.toFloat()) * 360f
                val visibleRaw = (totalVisibleDegrees - accDeg).coerceIn(0f, rawSweep)
                if (visibleRaw > 0.5f) {
                    val sweep = (visibleRaw - gapDeg * (visibleRaw / rawSweep.coerceAtLeast(1f))).coerceAtLeast(1.5f)
                    val arcStart = -90f + spinOffset + accDeg + gapDeg / 2f
                    val emphasis = sliceEmphases.getOrElse(index) { 0f }
                    val midAngleRad = Math.toRadians((arcStart + sweep / 2f).toDouble())
                    val popDist = 8.dp.toPx() * emphasis
                    val offset = Offset(
                        x = inset + (cos(midAngleRad) * popDist).toFloat(),
                        y = inset + (sin(midAngleRad) * popDist).toFloat()
                    )
                    val strokeWidth = baseStroke + 6.dp.toPx() * emphasis
                    val sliceColor = parseHexColor(slice.colorHex, colors.accentPrimary)
                    val sliceAlpha = lerp(unselectedAlpha, 1f, emphasis)

                    // Luminous outer halo glow behind popped-out selected slice
                    if (emphasis > 0.02f) {
                        drawArc(
                            color = sliceColor.copy(alpha = 0.24f * emphasis),
                            startAngle = arcStart,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = offset,
                            size = arcSize,
                            style = Stroke(width = strokeWidth + 10.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }

                    drawArc(
                        color = sliceColor.copy(alpha = sliceAlpha),
                        startAngle = arcStart,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = offset,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
                accDeg += rawSweep
            }
        }

        // Animated Center Readout (Total Spent <-> Selected Category)
        AnimatedContent(
            targetState = selectedSlice,
            transitionSpec = {
                if (reducedMotion) {
                    fadeIn(tween(120)) togetherWith fadeOut(tween(120))
                } else {
                    (fadeIn(tween(200)) + scaleIn(
                        animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                        initialScale = 0.88f
                    )) togetherWith (fadeOut(tween(140)) + scaleOut(targetScale = 0.90f))
                }
            },
            label = "donutCenterContent"
        ) { active ->
            if (active == null) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 32.dp)
                ) {
                    Text(
                        text = "Total Spent",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.inkMuted
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (masked) "₹ ••••••" else totalFormatted,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = colors.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                val activeColor = parseHexColor(active.colorHex, colors.accentPrimary)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(enabled = onOpenSlice != null) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenSlice?.invoke(active.id)
                        }
                        .padding(horizontal = 24.dp, vertical = 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(activeColor)
                        )
                        Text(
                            text = active.label,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = formatAmount(active.amountPaise),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(activeColor.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (onOpenSlice != null) "${active.percentage.roundToInt()}% · View" else "${active.percentage.roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = activeColor,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SpendingTrendChart(
    points: List<TrendPoint>,
    modifier: Modifier = Modifier,
    masked: Boolean = false,
    formatAmount: (Long) -> String = { "₹${it / 100}" }
) {
    val colors = OutflowTheme.colors
    val reducedMotion = LocalReducedMotion.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    val description = if (masked) {
        "Spending trend line chart, amounts hidden"
    } else {
        "Interactive spending trend chart across ${points.size} points. Drag horizontally to inspect daily amounts."
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = description }
    ) {
        if (masked) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(166.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.backgroundSecondary),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Amounts hidden",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkMuted
                )
            }
            return
        }

        if (points.size < 2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Add a few more days of activity to see your trend",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkMuted,
                    textAlign = TextAlign.Center
                )
            }
            return
        }

        // Smooth left-to-right path draw-in animation whenever Analytics enters view or period/points change
        val tabOffsetProvider = LocalTabPageOffset.current
        val isTabVisible by remember(tabOffsetProvider) {
            derivedStateOf { abs(tabOffsetProvider()) < 0.45f }
        }
        val dataKey = remember(points) { points.joinToString("|") { "${it.label}:${it.valuePaise}" } }
        val revealProgress = remember { Animatable(if (reducedMotion) 1f else 0f) }
        LaunchedEffect(dataKey, isTabVisible, reducedMotion) {
            if (reducedMotion) {
                revealProgress.snapTo(1f)
            } else if (isTabVisible) {
                revealProgress.snapTo(0f)
                revealProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing)
                )
            } else {
                revealProgress.snapTo(0f)
            }
        }

        val lastIndexFloat = points.lastIndex.toFloat()
        var targetPos by remember(dataKey) { mutableFloatStateOf(lastIndexFloat) }
        var isScrubbing by remember(dataKey) { mutableStateOf(false) }
        var hasInteracted by remember(dataKey) { mutableStateOf(false) }
        var lastHapticIdx by remember(dataKey) { mutableIntStateOf(points.lastIndex) }

        val animatedPos by animateFloatAsState(
            targetValue = targetPos.coerceIn(0f, lastIndexFloat),
            animationSpec = when {
                reducedMotion -> snap()
                isScrubbing -> spring(dampingRatio = 0.92f, stiffness = 1400f)
                else -> spring(dampingRatio = 0.72f, stiffness = 340f)
            },
            label = "trendPointerPos"
        )

        val scrubElevation by animateFloatAsState(
            targetValue = if (isScrubbing) 1f else 0f,
            animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 0.68f, stiffness = 420f),
            label = "trendScrubElevation"
        )

        val nearestIdx = animatedPos.roundToInt().coerceIn(0, points.lastIndex)
        val activePoint = points[nearestIdx]
        val maxVal = remember(points) { max(points.maxOf { it.valuePaise }, 1L) }

        // Floating live tooltip pill that glides smoothly above the dragged pointer
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
        ) {
            val containerWidthPx = with(density) { maxWidth.toPx() }
            var pillWidthPx by remember { mutableIntStateOf(0) }
            val normalizedX = if (lastIndexFloat > 0f) (animatedPos / lastIndexFloat).coerceIn(0f, 1f) else 1f
            val desiredLeftPx = normalizedX * containerWidthPx - pillWidthPx / 2f
            val clampedLeftPx = desiredLeftPx
                .coerceIn(0f, (containerWidthPx - pillWidthPx).coerceAtLeast(0f))
                .roundToInt()

            if (!hasInteracted) {
                Text(
                    text = "Drag pointer to inspect",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.inkMuted,
                    modifier = Modifier.align(Alignment.CenterStart)
                )
            }

            Surface(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset { IntOffset(clampedLeftPx, 0) }
                    .onSizeChanged { pillWidthPx = it.width }
                    .graphicsLayer {
                        val s = 1f + 0.05f * scrubElevation
                        scaleX = s
                        scaleY = s
                    },
                shape = RoundedCornerShape(12.dp),
                color = if (isScrubbing) colors.accentPrimary else colors.accentSoft,
                border = BorderStroke(
                    1.dp,
                    if (isScrubbing) colors.accentPrimary else colors.accentPrimary.copy(alpha = 0.28f)
                ),
                shadowElevation = if (isScrubbing && !colors.isDark) 4.dp else 0.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = activePoint.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = if (isScrubbing) Color.White.copy(alpha = 0.88f) else colors.inkSecondary,
                        maxLines = 1
                    )
                    Text(
                        text = formatAmount(activePoint.valuePaise),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (isScrubbing) Color.White else colors.accentPrimary,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f) }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .pointerInput(dataKey) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val widthF = size.width.toFloat().coerceAtLeast(1f)
                        val padPx = 8.dp.toPx()
                        val usableW = (widthF - padPx * 2f).coerceAtLeast(1f)

                        fun xToPos(x: Float): Float =
                            (((x - padPx) / usableW).coerceIn(0f, 1f)) * lastIndexFloat

                        val currentFocusX = padPx + (if (lastIndexFloat > 0f) (targetPos / lastIndexFloat) else 1f) * usableW
                        var lockedScrub = abs(down.position.x - currentFocusX) <= 32.dp.toPx()
                        if (lockedScrub) {
                            down.consume()
                            isScrubbing = true
                            hasInteracted = true
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break

                            if (!change.pressed) {
                                if (!lockedScrub) {
                                    // Simple tap anywhere on chart snaps pointer smoothly to that point
                                    val tappedIdx = xToPos(change.position.x).roundToInt().coerceIn(0, points.lastIndex)
                                    hasInteracted = true
                                    targetPos = tappedIdx.toFloat()
                                    lastHapticIdx = tappedIdx
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                } else {
                                    // Smooth spring-settle onto nearest point when lifting finger
                                    isScrubbing = false
                                    targetPos = targetPos.roundToInt().coerceIn(0, points.lastIndex).toFloat()
                                }
                                break
                            }

                            val dx = change.position.x - down.position.x
                            val dy = change.position.y - down.position.y
                            val movedDist = hypot(dx, dy)

                            if (!lockedScrub && movedDist > touchSlop * 0.45f) {
                                // Yield smoothly to LazyColumn vertical scroll if user drags steeply vertically
                                if (abs(dy) > abs(dx) * 1.35f) {
                                    isScrubbing = false
                                    break
                                }
                                lockedScrub = true
                                isScrubbing = true
                                hasInteracted = true
                            }

                            if (lockedScrub) {
                                // Consume so parent HorizontalPager never steals horizontal scrubbing
                                change.consume()
                                val pos = xToPos(change.position.x)
                                targetPos = pos
                                val idx = pos.roundToInt().coerceIn(0, points.lastIndex)
                                if (idx != lastHapticIdx) {
                                    lastHapticIdx = idx
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        }
                    }
                }
        ) {
            val horizPad = 8.dp.toPx()
            val topPad = 14.dp.toPx()
            val bottomPad = 10.dp.toPx()
            val usableW = (size.width - horizPad * 2f).coerceAtLeast(1f)
            val usableH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
            val stepX = usableW / (points.size - 1)

            // Subtle horizontal reference gridlines
            listOf(topPad, topPad + usableH * 0.5f, size.height - bottomPad).forEachIndexed { idx, y ->
                drawLine(
                    color = colors.divider.copy(alpha = if (idx == 2) 0.85f else 0.45f),
                    start = Offset(horizPad, y),
                    end = Offset(size.width - horizPad, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = if (idx == 2) null else dashEffect
                )
            }

            val coords = points.mapIndexed { index, pt ->
                val x = horizPad + index * stepX
                val y = topPad + usableH * (1f - (pt.valuePaise.toFloat() / maxVal.toFloat()))
                Offset(x, y)
            }

            val linePath = Path().apply {
                moveTo(coords.first().x, coords.first().y)
                for (i in 0 until coords.lastIndex) {
                    val p0 = coords[i]
                    val p1 = coords[i + 1]
                    val cx = (p0.x + p1.x) / 2f
                    cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                }
            }

            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(coords.last().x, size.height - bottomPad)
                lineTo(coords.first().x, size.height - bottomPad)
                close()
            }

            // Evaluate exact point along the cubic Bézier curve for continuous finger scrubbing
            val clampedPos = animatedPos.coerceIn(0f, lastIndexFloat)
            val segIdx = floor(clampedPos).toInt().coerceIn(0, (coords.lastIndex - 1).coerceAtLeast(0))
            val localT = (clampedPos - segIdx).coerceIn(0f, 1f)
            val p0 = coords[segIdx]
            val p1 = coords[(segIdx + 1).coerceAtMost(coords.lastIndex)]
            val cx = (p0.x + p1.x) / 2f
            val omt = 1f - localT
            val focusX = omt * omt * omt * p0.x +
                3f * omt * omt * localT * cx +
                3f * omt * localT * localT * cx +
                localT * localT * localT * p1.x
            val focusY = omt * omt * omt * p0.y +
                3f * omt * omt * localT * p0.y +
                3f * omt * localT * localT * p1.y +
                localT * localT * localT * p1.y
            val focus = Offset(focusX, focusY)

            val revealRightX = horizPad + usableW * revealProgress.value.coerceIn(0f, 1f) + horizPad
            val splitX = min(focus.x, revealRightX)

            // Active portion up to pointer (full vibrancy)
            clipRect(left = 0f, top = 0f, right = splitX, bottom = size.height) {
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            colors.accentPrimary.copy(alpha = 0.32f),
                            colors.accentPrimary.copy(alpha = 0.0f)
                        ),
                        startY = topPad,
                        endY = size.height - bottomPad
                    )
                )
                drawPath(
                    path = linePath,
                    brush = Brush.horizontalGradient(
                        listOf(colors.accentPrimary, colors.accentSecondary)
                    ),
                    style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Trailing portion after pointer (softened when inspecting earlier points)
            if (revealRightX > splitX) {
                clipRect(left = splitX, top = 0f, right = revealRightX, bottom = size.height) {
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                colors.accentPrimary.copy(alpha = 0.11f),
                                colors.accentPrimary.copy(alpha = 0.0f)
                            ),
                            startY = topPad,
                            endY = size.height - bottomPad
                        )
                    )
                    drawPath(
                        path = linePath,
                        color = colors.accentPrimary.copy(alpha = 0.42f),
                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            // Show pointer smoothly once the curve draw-in reaches the pointer's X
            if (revealRightX >= focus.x - 2f) {
                // Vertical tracking hairline
                drawLine(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            colors.accentPrimary.copy(alpha = 0.12f + 0.25f * scrubElevation),
                            colors.accentPrimary.copy(alpha = 0.45f + 0.30f * scrubElevation),
                            colors.accentPrimary.copy(alpha = 0.08f)
                        ),
                        startY = topPad,
                        endY = size.height - bottomPad
                    ),
                    start = Offset(focus.x, topPad),
                    end = Offset(focus.x, size.height - bottomPad),
                    strokeWidth = (1.5f + 0.6f * scrubElevation).dp.toPx(),
                    pathEffect = if (isScrubbing) null else dashEffect
                )

                // Soft glowing outer aura (expands smoothly while dragging)
                drawCircle(
                    color = colors.accentPrimary.copy(alpha = 0.20f + 0.12f * scrubElevation),
                    radius = (11f + 7f * scrubElevation).dp.toPx(),
                    center = focus
                )
                // Crisp outer ring
                drawCircle(
                    color = colors.surface,
                    radius = (6.8f + 1.4f * scrubElevation).dp.toPx(),
                    center = focus
                )
                // Vibrant core dot
                drawCircle(
                    color = colors.accentPrimary,
                    radius = (4.2f + 1.0f * scrubElevation).dp.toPx(),
                    center = focus
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(points.first().label, style = MaterialTheme.typography.labelSmall, color = colors.inkMuted)
            Text(points[points.size / 2].label, style = MaterialTheme.typography.labelSmall, color = colors.inkMuted)
            Text(points.last().label, style = MaterialTheme.typography.labelSmall, color = colors.inkMuted)
        }
    }
}

@Composable
fun CircularProgressRing(
    progress: Float,
    centerLabel: String,
    modifier: Modifier = Modifier,
    subLabel: String? = null,
    isOverLimit: Boolean = false,
    size: Dp = 92.dp,
    strokeWidth: Dp = 9.dp,
    onDark: Boolean = true
) {
    val colors = OutflowTheme.colors
    val clamped = progress.coerceIn(0f, 1f)
    val trackColor = if (onDark) Color.White.copy(alpha = 0.14f) else colors.divider
    val activeBrush = if (isOverLimit) {
        Brush.sweepGradient(listOf(colors.expense, colors.expense))
    } else {
        Brush.sweepGradient(listOf(colors.accentPrimary, colors.accentSecondary, colors.accentPrimary))
    }

    Box(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "Budget used $centerLabel" },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)

            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx)
            )
            if (clamped > 0f) {
                drawArc(
                    brush = activeBrush,
                    startAngle = -90f,
                    sweepAngle = 360f * clamped,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerLabel,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = if (onDark) Color.White else colors.inkPrimary
            )
            if (subLabel != null) {
                Text(
                    text = subLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (onDark) Color.White.copy(alpha = 0.72f) else colors.inkMuted
                )
            }
        }
    }
}

@Composable
fun SpendingHeatmapCalendar(
    cells: List<HeatmapCell>,
    modifier: Modifier = Modifier,
    firstDayOfWeekOffset: Int = 0,
    selectedDay: Int? = null,
    onSelectDay: ((Int) -> Unit)? = null,
    masked: Boolean = false
) {
    val colors = OutflowTheme.colors
    val weekdays = listOf("M", "T", "W", "T", "F", "S", "S")
    val leadingBlanks = firstDayOfWeekOffset.coerceIn(0, 6)
    val totalSlots = leadingBlanks + cells.size
    val rows = (totalSlots + 6) / 7

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Monthly spending heatmap calendar" },
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            weekdays.forEach { day ->
                Text(
                    text = day,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.inkMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        for (r in 0 until rows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (c in 0 until 7) {
                    val slot = r * 7 + c
                    val cellIdx = slot - leadingBlanks
                    val cell = cells.getOrNull(cellIdx)
                    if (cell == null) {
                        Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                    } else {
                        val bgColor = when {
                            masked -> colors.backgroundSecondary
                            cell.intensity <= 0.01f -> colors.backgroundSecondary
                            else -> colors.accentPrimary.copy(alpha = (0.18f + cell.intensity * 0.82f).coerceIn(0.18f, 1f))
                        }
                        val isSelected = selectedDay == cell.dayOfMonth
                        val textColor = when {
                            !masked && cell.intensity >= 0.55f -> Color.White
                            else -> colors.inkPrimary
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(bgColor)
                                .clickable { onSelectDay?.invoke(cell.dayOfMonth) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = cell.dayOfMonth.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (cell.isToday || isSelected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (isSelected && (masked || cell.intensity < 0.55f)) colors.accentPrimary else textColor
                            )
                        }
                    }
                }
            }
        }
    }
}
