package com.outflow.finance.feature.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.outflow.domain.calculation.AnalyticsCalculator
import com.outflow.domain.calculation.CategorySlice
import com.outflow.domain.calculation.PeriodAnalytics
import com.outflow.domain.formatting.IndianRupeeFormatter
import com.outflow.domain.model.Category
import com.outflow.domain.model.ClockProvider
import com.outflow.domain.model.Transaction
import com.outflow.finance.core.designsystem.DonutSlice
import com.outflow.finance.core.designsystem.HeatmapCell
import com.outflow.finance.core.designsystem.TrendPoint
import com.outflow.finance.core.preferences.UserPreferencesRepository
import com.outflow.finance.data.repository.CategoryRepository
import com.outflow.finance.data.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToInt

enum class AnalyticsPeriod(val label: String) {
    WEEK("Week"),
    MONTH("Month"),
    YEAR("Year")
}

data class AnalyticsUiState(
    val period: AnalyticsPeriod = AnalyticsPeriod.MONTH,
    val periodOffset: Int = 0,
    val periodLabel: String = "",
    val privateMode: Boolean = false,
    val analytics: PeriodAnalytics = PeriodAnalytics(
        totalIncomePaise = 0L,
        totalExpensePaise = 0L,
        netSavingsPaise = 0L,
        savingsRatePercent = 0.0,
        expenseChangePercent = null,
        transactionCount = 0,
        categoryBreakdown = emptyList(),
        averageDailySpendPaise = 0L
    ),
    val donutSlices: List<DonutSlice> = emptyList(),
    val categorySlices: List<CategorySlice> = emptyList(),
    val trendPoints: List<TrendPoint> = emptyList(),
    val heatmapCells: List<HeatmapCell> = emptyList(),
    val heatmapFirstDayOffset: Int = 0,
    val heatmapMonthLabel: String = "",
    val insightTitle: String = "",
    val insightMessage: String = ""
)

@HiltViewModel
class AnalyticsViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val clockProvider: ClockProvider
) : ViewModel() {

    private val periodFlow = MutableStateFlow(AnalyticsPeriod.MONTH)
    private val offsetFlow = MutableStateFlow(0)

    val uiState: StateFlow<AnalyticsUiState> = combine(
        transactionRepository.observeAll(),
        categoryRepository.observeAll(),
        userPreferencesRepository.preferences,
        periodFlow,
        offsetFlow
    ) { transactions, categories, prefs, period, offset ->
        computeState(transactions, categories, prefs.privateMode, period, offset)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AnalyticsUiState()
    )

    fun selectPeriod(period: AnalyticsPeriod) {
        periodFlow.value = period
        offsetFlow.value = 0
    }

    fun stepPeriod(delta: Int) {
        val next = (offsetFlow.value + delta).coerceAtMost(0)
        offsetFlow.value = next
    }

    private fun computeState(
        transactions: List<Transaction>,
        categories: List<Category>,
        privateMode: Boolean,
        period: AnalyticsPeriod,
        offset: Int
    ): AnalyticsUiState {
        val zone = clockProvider.zoneId()
        val today = clockProvider.today()

        val (startDate, endDate, prevStart, prevEnd, periodLabel) = when (period) {
            AnalyticsPeriod.WEEK -> {
                val weekStart = today
                    .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                    .plusWeeks(offset.toLong())
                val weekEnd = weekStart.plusDays(6)
                val fmt = DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH)
                PeriodBounds(
                    start = weekStart,
                    end = weekEnd,
                    prevStart = weekStart.minusWeeks(1),
                    prevEnd = weekEnd.minusWeeks(1),
                    label = "${weekStart.format(fmt)} – ${weekEnd.format(fmt)}"
                )
            }
            AnalyticsPeriod.MONTH -> {
                val ym = YearMonth.from(today).plusMonths(offset.toLong())
                val prevYm = ym.minusMonths(1)
                val fmt = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)
                PeriodBounds(
                    start = ym.atDay(1),
                    end = ym.atEndOfMonth(),
                    prevStart = prevYm.atDay(1),
                    prevEnd = prevYm.atEndOfMonth(),
                    label = ym.format(fmt)
                )
            }
            AnalyticsPeriod.YEAR -> {
                val year = today.year + offset
                PeriodBounds(
                    start = LocalDate.of(year, 1, 1),
                    end = LocalDate.of(year, 12, 31),
                    prevStart = LocalDate.of(year - 1, 1, 1),
                    prevEnd = LocalDate.of(year - 1, 12, 31),
                    label = year.toString()
                )
            }
        }

        val currentTxs = transactions.filter { tx ->
            val d = Instant.ofEpochMilli(tx.occurredAtEpochMs).atZone(zone).toLocalDate()
            !d.isBefore(startDate) && !d.isAfter(endDate)
        }
        val prevTxs = transactions.filter { tx ->
            val d = Instant.ofEpochMilli(tx.occurredAtEpochMs).atZone(zone).toLocalDate()
            !d.isBefore(prevStart) && !d.isAfter(prevEnd)
        }

        val periodDays = (ChronoUnit.DAYS.between(startDate, endDate).toInt() + 1).coerceAtLeast(1)
        val periodAnalytics = AnalyticsCalculator.computePeriodAnalytics(
            transactions = currentTxs,
            categories = categories,
            previousPeriodTransactions = prevTxs,
            periodDays = periodDays
        )

        val donutSlices = periodAnalytics.categoryBreakdown.map { slice ->
            DonutSlice(
                id = slice.categoryId,
                label = slice.categoryName,
                amountPaise = slice.amountPaise,
                percentage = slice.percentage.toFloat(),
                colorHex = slice.colorHex
            )
        }

        val trendPoints = when (period) {
            AnalyticsPeriod.YEAR -> {
                val year = startDate.year
                val monthFmt = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)
                (1..12).map { m ->
                    val ym = YearMonth.of(year, m)
                    val mTxs = currentTxs.filter { tx ->
                        YearMonth.from(Instant.ofEpochMilli(tx.occurredAtEpochMs).atZone(zone).toLocalDate()) == ym
                    }
                    TrendPoint(
                        label = ym.format(monthFmt),
                        valuePaise = AnalyticsCalculator.netExpensesPaise(mTxs)
                    )
                }
            }
            else -> {
                val bars = AnalyticsCalculator.computeDailyBars(currentTxs, startDate, endDate, zone)
                val dayFmt = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
                bars.map { TrendPoint(it.date.format(dayFmt), it.expensePaise) }
            }
        }

        val heatmapMonth = when (period) {
            AnalyticsPeriod.MONTH -> YearMonth.from(startDate)
            else -> YearMonth.from(today)
        }
        val rawHeatmap = AnalyticsCalculator.computeHeatmap(transactions, heatmapMonth, zone)
        val heatmapCells = rawHeatmap.map { h ->
            HeatmapCell(
                dayOfMonth = h.date.dayOfMonth,
                intensity = h.intensityLevel / 4f,
                amountPaise = h.spendPaise,
                isToday = h.date == today
            )
        }
        val firstDayOffset = heatmapMonth.atDay(1).dayOfWeek.value - 1 // Mon=0..Sun=6
        val heatmapMonthLabel = heatmapMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH))

        val (insightTitle, insightMessage) = buildInsight(periodAnalytics, period, privateMode)

        return AnalyticsUiState(
            period = period,
            periodOffset = offset,
            periodLabel = periodLabel,
            privateMode = privateMode,
            analytics = periodAnalytics,
            donutSlices = donutSlices,
            categorySlices = periodAnalytics.categoryBreakdown,
            trendPoints = trendPoints,
            heatmapCells = heatmapCells,
            heatmapFirstDayOffset = firstDayOffset,
            heatmapMonthLabel = heatmapMonthLabel,
            insightTitle = insightTitle,
            insightMessage = insightMessage
        )
    }

    private fun buildInsight(
        analytics: PeriodAnalytics,
        period: AnalyticsPeriod,
        privateMode: Boolean
    ): Pair<String, String> {
        val periodWord = period.label.lowercase(Locale.ENGLISH)
        if (analytics.totalExpensePaise == 0L) {
            return "Fresh start this $periodWord" to
                "No expenses recorded for this $periodWord yet. Your breakdown and trends will appear here automatically."
        }
        val topCategory = analytics.categoryBreakdown.firstOrNull()
        val change = analytics.expenseChangePercent
        return when {
            change == null -> {
                val topNote = if (topCategory != null) {
                    "${topCategory.categoryName} leads at ${topCategory.percentage.roundToInt()}% of spending."
                } else {
                    "Keep logging expenses to unlock period-over-period comparisons."
                }
                "Baseline $periodWord" to "No spending in the previous $periodWord to compare against. $topNote"
            }
            change < -5.0 -> {
                "Spending is down ${abs(change).roundToInt()}%" to
                    "Great pace — you spent less than the previous $periodWord. Average daily spend is ${
                        IndianRupeeFormatter.formatPaise(analytics.averageDailySpendPaise, masked = privateMode)
                    }."
            }
            change > 5.0 -> {
                val driver = topCategory?.categoryName ?: "your top category"
                "Spending is up ${change.roundToInt()}%" to
                    "Compared to last $periodWord, $driver accounts for ${topCategory?.percentage?.roundToInt() ?: 0}% of total outflow."
            }
            else -> {
                "Steady spending pace" to
                    "Your spending is within 5% of the previous $periodWord, averaging ${
                        IndianRupeeFormatter.formatPaise(analytics.averageDailySpendPaise, masked = privateMode)
                    } per day."
            }
        }
    }

    private data class PeriodBounds(
        val start: LocalDate,
        val end: LocalDate,
        val prevStart: LocalDate,
        val prevEnd: LocalDate,
        val label: String
    )
}
