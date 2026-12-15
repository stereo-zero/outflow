package com.outflow.finance.feature.analytics

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.outflow.domain.formatting.IndianRupeeFormatter
import com.outflow.finance.core.designsystem.CategoryDonutChart
import com.outflow.finance.core.designsystem.LocalReducedMotion
import com.outflow.finance.core.designsystem.OutflowCard
import com.outflow.finance.core.designsystem.OutflowDimens
import com.outflow.finance.core.designsystem.OutflowMotionSpecs
import com.outflow.finance.core.designsystem.OutflowTheme
import com.outflow.finance.core.designsystem.OutflowTopBar
import com.outflow.finance.core.designsystem.SegmentedPeriodSelector
import com.outflow.finance.core.designsystem.SpendingHeatmapCalendar
import com.outflow.finance.core.designsystem.SpendingTrendChart
import com.outflow.finance.core.designsystem.parseHexColor
import com.outflow.finance.core.designsystem.plasmaHeroCardMotion
import com.outflow.finance.core.designsystem.plasmaStaggeredLayer
import kotlin.math.roundToInt

@Composable
fun AnalyticsScreen(
    onOpenCategoryTransactions: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AnalyticsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = OutflowTheme.colors
    var selectedSliceId by remember(state.period, state.periodOffset) { mutableStateOf<String?>(null) }
    var selectedHeatmapDay by remember { mutableStateOf<Int?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        OutflowTopBar(title = "Analytics")

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(
                start = OutflowDimens.ScreenHorizontal,
                end = OutflowDimens.ScreenHorizontal,
                top = 4.dp,
                bottom = OutflowDimens.FloatingNavBottomClearance + 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(OutflowDimens.SectionGap)
        ) {
            // Segmented Week / Month / Year selector
            item(key = "period_selector") {
                SegmentedPeriodSelector(
                    options = AnalyticsPeriod.entries.map { it.label },
                    selectedIndex = AnalyticsPeriod.entries.indexOf(state.period),
                    onSelect = { idx -> viewModel.selectPeriod(AnalyticsPeriod.entries[idx]) }
                )
            }

            // Date Period Switcher (< Dec 2026 >)
            item(key = "date_switcher") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { viewModel.stepPeriod(-1) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Previous period",
                            tint = colors.inkPrimary
                        )
                    }
                    Text(
                        text = state.periodLabel,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.inkPrimary
                    )
                    IconButton(
                        onClick = { viewModel.stepPeriod(1) },
                        enabled = state.periodOffset < 0,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Next period",
                            tint = if (state.periodOffset < 0) colors.inkPrimary else colors.divider
                        )
                    }
                }
            }

            // Category Donut + Legend Card
            item(key = "donut") {
                val reducedMotion = LocalReducedMotion.current
                AnimatedContent(
                    targetState = state,
                    contentKey = { it.period to it.periodOffset },
                    transitionSpec = {
                        if (reducedMotion) {
                            fadeIn(tween(150)) togetherWith fadeOut(tween(150))
                        } else {
                            val dir = when {
                                targetState.period.ordinal != initialState.period.ordinal ->
                                    if (targetState.period.ordinal > initialState.period.ordinal) 1 else -1
                                else ->
                                    if (targetState.periodOffset >= initialState.periodOffset) 1 else -1
                            }
                            (slideInHorizontally(OutflowMotionSpecs.contentSlideSpring) { (it * 0.28f * dir).toInt() } +
                                scaleIn(OutflowMotionSpecs.tabSpring, initialScale = 0.93f) +
                                fadeIn(tween(240))) togetherWith
                                (slideOutHorizontally(OutflowMotionSpecs.contentSlideSpring) { -(it * 0.22f * dir).toInt() } +
                                    scaleOut(OutflowMotionSpecs.tabSpring, targetScale = 0.93f) +
                                    fadeOut(tween(180)))
                        }
                    },
                    label = "analyticsPeriodCardSweep"
                ) { animatedState ->
                    OutflowCard(modifier = Modifier.plasmaHeroCardMotion()) {
                    Text(
                        text = "Spending by category",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.inkPrimary
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        CategoryDonutChart(
                            slices = animatedState.donutSlices,
                            totalFormatted = IndianRupeeFormatter.formatPaise(
                                animatedState.analytics.totalExpensePaise,
                                masked = animatedState.privateMode
                            ),
                            masked = animatedState.privateMode,
                            selectedSliceId = selectedSliceId,
                            onSelectSlice = { id -> selectedSliceId = id },
                            onOpenSlice = { id -> onOpenCategoryTransactions(id) },
                            formatAmount = { IndianRupeeFormatter.formatPaise(it, masked = animatedState.privateMode) }
                        )
                    }

                    if (animatedState.categorySlices.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(18.dp))
                        animatedState.categorySlices.forEachIndexed { idx, slice ->
                            val isSelected = selectedSliceId == slice.categoryId
                            val sliceColor = parseHexColor(slice.colorHex, colors.accentPrimary)
                            val rowBg by animateColorAsState(
                                targetValue = if (isSelected) sliceColor.copy(alpha = 0.12f) else colors.surface.copy(alpha = 0f),
                                animationSpec = tween(220),
                                label = "analyticsLegendRowBg_${slice.categoryId}"
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(rowBg)
                                    .clickable { onOpenCategoryTransactions(slice.categoryId) }
                                    .padding(vertical = 10.dp, horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(if (isSelected) 12.dp else 10.dp)
                                        .clip(CircleShape)
                                        .background(sliceColor)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = slice.categoryName,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                    color = colors.inkPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${slice.percentage.roundToInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.inkMuted
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = IndianRupeeFormatter.formatPaise(
                                        slice.amountPaise,
                                        masked = animatedState.privateMode
                                    ),
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.inkPrimary
                                )
                            }
                            if (idx < animatedState.categorySlices.lastIndex) {
                                HorizontalDivider(color = colors.divider)
                            }
                        }
                    }
                }
                }
            }

            // Dynamic Warm Insight Card
            item(key = "insight") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .plasmaStaggeredLayer(1.05f)
                        .clip(RoundedCornerShape(OutflowDimens.CardRadius))
                        .background(colors.accentSoft)
                        .padding(18.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(colors.accentPrimary.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = colors.accentPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.insightTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = colors.inkPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = state.insightMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.inkSecondary
                            )
                        }
                    }
                }
            }

            // Spending Trend Area Chart
            item(key = "trend") {
                OutflowCard(modifier = Modifier.plasmaStaggeredLayer(1.35f)) {
                    Text(
                        text = "Spending trend",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.inkPrimary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    SpendingTrendChart(
                        points = state.trendPoints,
                        masked = state.privateMode,
                        formatAmount = { IndianRupeeFormatter.formatPaise(it, masked = state.privateMode) }
                    )
                }
            }

            // Spending Heatmap Calendar
            item(key = "heatmap") {
                OutflowCard(modifier = Modifier.plasmaStaggeredLayer(1.65f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Spending heatmap",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = colors.inkPrimary
                            )
                            Text(
                                text = state.heatmapMonthLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.inkMuted
                            )
                        }
                        val tappedCell = selectedHeatmapDay?.let { day ->
                            state.heatmapCells.firstOrNull { it.dayOfMonth == day }
                        }
                        if (tappedCell != null) {
                            Text(
                                text = "Day ${tappedCell.dayOfMonth}: ${
                                    IndianRupeeFormatter.formatPaise(tappedCell.amountPaise, masked = state.privateMode)
                                }",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.accentPrimary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    SpendingHeatmapCalendar(
                        cells = state.heatmapCells,
                        firstDayOfWeekOffset = state.heatmapFirstDayOffset,
                        selectedDay = selectedHeatmapDay,
                        onSelectDay = { day -> selectedHeatmapDay = day },
                        masked = state.privateMode
                    )
                }
            }
        }
    }
}
