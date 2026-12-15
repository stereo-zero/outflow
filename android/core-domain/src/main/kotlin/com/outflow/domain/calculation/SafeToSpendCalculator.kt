package com.outflow.domain.calculation

import com.outflow.domain.model.ClockProvider
import com.outflow.domain.model.SafeToSpendResult
import com.outflow.domain.model.SystemClockProvider
import com.outflow.domain.model.Transaction
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

class SafeToSpendCalculator(
    private val clockProvider: ClockProvider = SystemClockProvider()
) {
    fun calculate(
        monthlyBudgetPaise: Long,
        eligibleExpensesPaise: Long,
        asOfDate: LocalDate = clockProvider.today(),
        spentTodayPaise: Long = 0L
    ): SafeToSpendResult {
        require(monthlyBudgetPaise >= 0L) { "monthlyBudgetPaise must be non-negative" }
        require(eligibleExpensesPaise >= 0L) { "eligibleExpensesPaise must be non-negative" }
        require(spentTodayPaise >= 0L) { "spentTodayPaise must be non-negative" }

        val daysInMonth = YearMonth.from(asOfDate).lengthOfMonth()
        val remainingDays = (daysInMonth - asOfDate.dayOfMonth + 1).coerceAtLeast(1)
        val remainingBudgetPaise = monthlyBudgetPaise - eligibleExpensesPaise
        val overspentPaise = if (remainingBudgetPaise < 0L) -remainingBudgetPaise else 0L
        val dailyAllowancePaise = if (remainingBudgetPaise <= 0L) {
            0L
        } else {
            remainingBudgetPaise / remainingDays
        }

        // Start-of-day daily limit = remaining budget BEFORE today divided by remaining days (including today).
        // Spending today deducts 1:1 from today's limit so hitting today's limit brings remainingTodayPaise to ₹0.
        val spentBeforeTodayPaise = (eligibleExpensesPaise - spentTodayPaise).coerceAtLeast(0L)
        val remainingAtStartOfDayPaise = monthlyBudgetPaise - spentBeforeTodayPaise
        val todayBudgetPaise = if (remainingAtStartOfDayPaise <= 0L) {
            0L
        } else {
            remainingAtStartOfDayPaise / remainingDays
        }
        val remainingTodayPaise = if (remainingBudgetPaise <= 0L) {
            0L
        } else {
            (todayBudgetPaise - spentTodayPaise).coerceAtLeast(0L)
        }
        val overspentTodayPaise = (spentTodayPaise - todayBudgetPaise).coerceAtLeast(0L)

        val utilizationPercent = when {
            monthlyBudgetPaise == 0L -> if (eligibleExpensesPaise > 0L) 100 else 0
            else -> ((eligibleExpensesPaise * 100L) / monthlyBudgetPaise).toInt().coerceAtLeast(0)
        }

        return SafeToSpendResult(
            monthlyBudgetPaise = monthlyBudgetPaise,
            eligibleExpensesPaise = eligibleExpensesPaise,
            remainingBudgetPaise = remainingBudgetPaise,
            remainingDays = remainingDays,
            dailyAllowancePaise = dailyAllowancePaise,
            overspentPaise = overspentPaise,
            utilizationPercent = utilizationPercent,
            spentTodayPaise = spentTodayPaise,
            todayBudgetPaise = todayBudgetPaise,
            remainingTodayPaise = remainingTodayPaise,
            overspentTodayPaise = overspentTodayPaise
        )
    }

    fun calculateForCurrentMonth(
        monthlyBudgetPaise: Long,
        transactions: List<Transaction>,
        asOfDate: LocalDate = clockProvider.today()
    ): SafeToSpendResult {
        val zone = clockProvider.zoneId()
        val targetMonth = YearMonth.from(asOfDate)
        val monthTransactions = transactions.filter { tx ->
            YearMonth.from(Instant.ofEpochMilli(tx.occurredAtEpochMs).atZone(zone).toLocalDate()) == targetMonth
        }
        val todayTransactions = monthTransactions.filter { tx ->
            Instant.ofEpochMilli(tx.occurredAtEpochMs).atZone(zone).toLocalDate() == asOfDate
        }
        val eligibleExpensesPaise = AnalyticsCalculator.netExpensesPaise(monthTransactions)
        val spentTodayPaise = AnalyticsCalculator.netExpensesPaise(todayTransactions)
        return calculate(
            monthlyBudgetPaise = monthlyBudgetPaise,
            eligibleExpensesPaise = eligibleExpensesPaise,
            asOfDate = asOfDate,
            spentTodayPaise = spentTodayPaise
        )
    }
}
