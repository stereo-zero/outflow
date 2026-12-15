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
        asOfDate: LocalDate = clockProvider.today()
    ): SafeToSpendResult {
        require(monthlyBudgetPaise >= 0L) { "monthlyBudgetPaise must be non-negative" }
        require(eligibleExpensesPaise >= 0L) { "eligibleExpensesPaise must be non-negative" }

        val daysInMonth = YearMonth.from(asOfDate).lengthOfMonth()
        val remainingDays = (daysInMonth - asOfDate.dayOfMonth + 1).coerceAtLeast(1)
        val remainingBudgetPaise = monthlyBudgetPaise - eligibleExpensesPaise
        val overspentPaise = if (remainingBudgetPaise < 0L) -remainingBudgetPaise else 0L
        val dailyAllowancePaise = if (remainingBudgetPaise <= 0L) {
            0L
        } else {
            remainingBudgetPaise / remainingDays
        }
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
            utilizationPercent = utilizationPercent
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
        val eligibleExpensesPaise = AnalyticsCalculator.netExpensesPaise(monthTransactions)
        return calculate(monthlyBudgetPaise, eligibleExpensesPaise, asOfDate)
    }
}
