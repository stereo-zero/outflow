package com.outflow.finance.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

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
    onSelectSlice: ((String) -> Unit)? = null,
    chartSize: Dp = 200.dp
) {
    val colors = OutflowTheme.colors
    val totalValue = remember(slices) { slices.sumOf { it.amountPaise }.coerceAtLeast(1L) }

    val description = if (masked) {
        "Spending breakdown donut chart, amounts hidden"
    } else {
        "Category spending donut chart, total spent $totalFormatted across ${slices.size} categories"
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
                .pointerInput(slices) {
                    detectTapGestures { tapOffset ->
                        if (slices.isEmpty() || onSelectSlice == null) return@detectTapGestures
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val dist = hypot(tapOffset.x - cx, tapOffset.y - cy)
                        val outerR = min(cx, cy)
                        val innerR = outerR * 0.55f
                        if (dist in innerR..outerR) {
                            var angleDeg = Math.toDegrees(atan2((tapOffset.y - cy).toDouble(), (tapOffset.x - cx).toDouble())).toFloat()
                            angleDeg = (angleDeg + 90f + 360f) % 360f
                            var acc = 0f
                            for (slice in slices) {
                                val sweep = (slice.amountPaise.toFloat() / totalValue.toFloat()) * 360f
                                if (angleDeg in acc..(acc + sweep)) {
                                    onSelectSlice(slice.id)
                                    break
                                }
                                acc += sweep
                            }
                        }
                    }
                }
        ) {
            val baseStroke = 22.dp.toPx()
            val inset = baseStroke / 2f + 6.dp.toPx()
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

            val gapDeg = if (slices.size > 1) 4f else 0f
            var startAngle = -90f
            slices.forEach { slice ->
                val rawSweep = (slice.amountPaise.toFloat() / totalValue.toFloat()) * 360f
                val sweep = (rawSweep - gapDeg).coerceAtLeast(2f)
                val isSelected = selectedSliceId == slice.id
                val strokeWidth = if (isSelected) baseStroke + 5.dp.toPx() else baseStroke
                val sliceColor = parseHexColor(slice.colorHex, colors.accentPrimary)

                drawArc(
                    color = sliceColor,
                    startAngle = startAngle + gapDeg / 2f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
                startAngle += rawSweep
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 24.dp)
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
    var selectedIdx by remember(points) { mutableStateOf<Int?>(null) }

    val description = if (masked) {
        "Spending trend line chart, amounts hidden"
    } else {
        "Spending trend chart across ${points.size} points"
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
                    .height(150.dp)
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

        val activePoint = selectedIdx?.let { points.getOrNull(it) }
        if (activePoint != null) {
            Text(
                text = "${activePoint.label} · ${formatAmount(activePoint.valuePaise)}",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.accentPrimary,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }

        val maxVal = max(points.maxOf { it.valuePaise }, 1L)

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .pointerInput(points) {
                    detectTapGestures { tap ->
                        val stepX = size.width.toFloat() / (points.size - 1)
                        val idx = (tap.x / stepX).toInt().coerceIn(0, points.lastIndex)
                        selectedIdx = idx
                    }
                }
        ) {
            val topPad = 12.dp.toPx()
            val bottomPad = 8.dp.toPx()
            val usableH = size.height - topPad - bottomPad
            val stepX = size.width / (points.size - 1)

            val coords = points.mapIndexed { index, pt ->
                val x = index * stepX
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
                lineTo(coords.last().x, size.height)
                lineTo(coords.first().x, size.height)
                close()
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        colors.accentPrimary.copy(alpha = 0.28f),
                        colors.accentPrimary.copy(alpha = 0.0f)
                    )
                )
            )

            drawPath(
                path = linePath,
                brush = Brush.horizontalGradient(
                    listOf(colors.accentPrimary, colors.accentSecondary)
                ),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )

            val focusIndex = selectedIdx ?: coords.lastIndex
            val focus = coords[focusIndex]
            drawLine(
                color = colors.accentPrimary.copy(alpha = 0.25f),
                start = Offset(focus.x, focus.y),
                end = Offset(focus.x, size.height),
                strokeWidth = 1.5.dp.toPx()
            )
            drawCircle(
                color = Color.White,
                radius = 6.dp.toPx(),
                center = focus
            )
            drawCircle(
                color = colors.accentPrimary,
                radius = 4.dp.toPx(),
                center = focus
            )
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
