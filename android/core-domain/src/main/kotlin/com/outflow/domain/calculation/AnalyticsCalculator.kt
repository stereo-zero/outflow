package com.outflow.domain.calculation

import com.outflow.domain.model.Account
import com.outflow.domain.model.BalanceSource
import com.outflow.domain.model.Category
import com.outflow.domain.model.DefaultCategories
import com.outflow.domain.model.Transaction
import com.outflow.domain.model.TransactionDirection
import com.outflow.domain.model.TransactionStatus
import com.outflow.domain.model.TransactionType
import com.outflow.domain.model.VerificationStatus
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

data class DailySpendPoint(
    val date: LocalDate,
    val expensePaise: Long,
    val incomePaise: Long = 0L
)

data class CategorySlice(
    val categoryId: String,
    val categoryName: String,
    val colorHex: String,
    val amountPaise: Long,
    val percentage: Double,
    val transactionCount: Int
)

data class PeriodAnalytics(
    val totalIncomePaise: Long,
    val totalExpensePaise: Long,
    val netSavingsPaise: Long,
    val savingsRatePercent: Double,
    val expenseChangePercent: Double?,
    val transactionCount: Int,
    val categoryBreakdown: List<CategorySlice>,
    val averageDailySpendPaise: Long
)

data class HeatmapDay(
    val date: LocalDate,
    val spendPaise: Long,
    val intensityLevel: Int
)

data class AccountSummary(
    val accountId: String,
    val displayName: String,
    val computedBalancePaise: Long,
    val reportedBalancePaise: Long?,
    val effectiveBalancePaise: Long,
    val balanceSource: BalanceSource,
    val periodIncomePaise: Long,
    val periodExpensePaise: Long
)

object AnalyticsCalculator {

    private val excludedTypes = setOf(
        TransactionType.INTERNAL_TRANSFER,
        TransactionType.CREDIT_CARD_REPAYMENT
    )

    private val refundTypes = setOf(
        TransactionType.REFUND,
        TransactionType.REVERSAL
    )

    fun isActiveTransaction(tx: Transaction): Boolean =
        tx.transactionStatus == TransactionStatus.COMPLETED &&
            tx.verificationStatus != VerificationStatus.NEEDS_REVIEW

    fun isEligibleExpense(tx: Transaction): Boolean =
        isActiveTransaction(tx) &&
            tx.direction == TransactionDirection.EXPENSE &&
            tx.transactionType !in excludedTypes

    fun isRefundCredit(tx: Transaction): Boolean =
        isActiveTransaction(tx) &&
            tx.direction == TransactionDirection.INCOME &&
            tx.transactionType in refundTypes

    fun isEligibleIncome(tx: Transaction): Boolean =
        isActiveTransaction(tx) &&
            tx.direction == TransactionDirection.INCOME &&
            tx.transactionType !in excludedTypes &&
            tx.transactionType !in refundTypes

    fun netExpensesPaise(transactions: List<Transaction>): Long {
        var grossExpense = 0L
        var refunds = 0L
        for (tx in transactions) {
            when {
                isEligibleExpense(tx) -> grossExpense += tx.amountPaise
                isRefundCredit(tx) -> refunds += tx.amountPaise
            }
        }
        return (grossExpense - refunds).coerceAtLeast(0L)
    }

    fun totalIncomePaise(transactions: List<Transaction>): Long =
        transactions.asSequence().filter(::isEligibleIncome).sumOf { it.amountPaise }

    fun computeSavingsRate(incomePaise: Long, expensePaise: Long): Double {
        if (incomePaise <= 0L) return 0.0
        return ((incomePaise - expensePaise).toDouble() / incomePaise.toDouble()) * 100.0
    }

    fun computePeriodAnalytics(
        transactions: List<Transaction>,
        categories: List<Category> = DefaultCategories.all,
        previousPeriodTransactions: List<Transaction> = emptyList(),
        periodDays: Int = 30
    ): PeriodAnalytics {
        val totalIncome = totalIncomePaise(transactions)
        val totalExpense = netExpensesPaise(transactions)
        val netSavings = totalIncome - totalExpense
        val savingsRate = computeSavingsRate(totalIncome, totalExpense)

        val prevExpense = netExpensesPaise(previousPeriodTransactions)
        val expenseChangePercent = if (prevExpense <= 0L) {
            null
        } else {
            ((totalExpense - prevExpense).toDouble() / prevExpense.toDouble()) * 100.0
        }

        val categoryMap = categories.associateBy { it.id }
        val expenseByCategory = linkedMapOf<String, Long>()
        val countByCategory = linkedMapOf<String, Int>()

        for (tx in transactions) {
            if (isEligibleExpense(tx)) {
                expenseByCategory[tx.categoryId] = (expenseByCategory[tx.categoryId] ?: 0L) + tx.amountPaise
                countByCategory[tx.categoryId] = (countByCategory[tx.categoryId] ?: 0) + 1
            } else if (isRefundCredit(tx)) {
                val targetCat = tx.categoryId
                if (expenseByCategory.containsKey(targetCat)) {
                    expenseByCategory[targetCat] = (expenseByCategory[targetCat]!! - tx.amountPaise).coerceAtLeast(0L)
                }
            }
        }

        val categoryTotal = expenseByCategory.values.sum().coerceAtLeast(0L)
        val slices = expenseByCategory
            .filterValues { it > 0L }
            .entries
            .sortedByDescending { it.value }
            .map { (catId, amount) ->
                val cat = categoryMap[catId]
                CategorySlice(
                    categoryId = catId,
                    categoryName = cat?.name ?: "Others",
                    colorHex = cat?.colorHex ?: "#F76FA9",
                    amountPaise = amount,
                    percentage = if (categoryTotal > 0L) (amount.toDouble() / categoryTotal.toDouble()) * 100.0 else 0.0,
                    transactionCount = countByCategory[catId] ?: 0
                )
            }

        val safeDays = periodDays.coerceAtLeast(1)
        val activeCount = transactions.count { isEligibleExpense(it) || isEligibleIncome(it) }

        return PeriodAnalytics(
            totalIncomePaise = totalIncome,
            totalExpensePaise = totalExpense,
            netSavingsPaise = netSavings,
            savingsRatePercent = savingsRate,
            expenseChangePercent = expenseChangePercent,
            transactionCount = activeCount,
            categoryBreakdown = slices,
            averageDailySpendPaise = totalExpense / safeDays
        )
    }

    fun computeDailyBars(
        transactions: List<Transaction>,
        startDate: LocalDate,
        endDate: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<DailySpendPoint> {
        if (endDate.isBefore(startDate)) return emptyList()

        val grouped = transactions.groupBy { tx ->
            Instant.ofEpochMilli(tx.occurredAtEpochMs).atZone(zoneId).toLocalDate()
        }

        val result = mutableListOf<DailySpendPoint>()
        var current = startDate
        while (!current.isAfter(endDate)) {
            val dayTxs = grouped[current].orEmpty()
            result.add(
                DailySpendPoint(
                    date = current,
                    expensePaise = netExpensesPaise(dayTxs),
                    incomePaise = totalIncomePaise(dayTxs)
                )
            )
            current = current.plusDays(1)
        }
        return result
    }

    fun computeHeatmap(
        transactions: List<Transaction>,
        yearMonth: YearMonth,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<HeatmapDay> {
        val bars = computeDailyBars(
            transactions = transactions,
            startDate = yearMonth.atDay(1),
            endDate = yearMonth.atEndOfMonth(),
            zoneId = zoneId
        )
        val maxSpend = bars.maxOfOrNull { it.expensePaise } ?: 0L
        return bars.map { bar ->
            val level = when {
                bar.expensePaise <= 0L || maxSpend <= 0L -> 0
                else -> {
                    val ratio = bar.expensePaise.toDouble() / maxSpend.toDouble()
                    when {
                        ratio <= 0.25 -> 1
                        ratio <= 0.50 -> 2
                        ratio <= 0.75 -> 3
                        else -> 4
                    }
                }
            }
            HeatmapDay(date = bar.date, spendPaise = bar.expensePaise, intensityLevel = level)
        }
    }

    fun computeAccountSummary(
        account: Account,
        transactions: List<Transaction>
    ): AccountSummary {
        val accountTxs = transactions.filter { it.accountId == account.id && isActiveTransaction(it) }
        var delta = 0L
        var periodIncome = 0L
        var periodExpense = 0L

        for (tx in accountTxs) {
            if (tx.occurredAtEpochMs >= account.openingBalanceAtEpochMs) {
                delta += if (tx.direction == TransactionDirection.INCOME) tx.amountPaise else -tx.amountPaise
            }
            if (isEligibleIncome(tx)) periodIncome += tx.amountPaise
            if (isEligibleExpense(tx)) periodExpense += tx.amountPaise
        }

        val computedBalance = account.openingBalancePaise + delta
        val latestTxReported = accountTxs
            .filter { it.reportedBalancePaise != null }
            .maxByOrNull { it.occurredAtEpochMs }

        val (anchorReportedBalance, anchorReportedAtMs) = when {
            latestTxReported != null && (account.reportedBalanceAtEpochMs == null ||
                latestTxReported.occurredAtEpochMs >= account.reportedBalanceAtEpochMs) ->
                latestTxReported.reportedBalancePaise to latestTxReported.occurredAtEpochMs
            account.reportedBalancePaise != null ->
                account.reportedBalancePaise to (account.reportedBalanceAtEpochMs ?: 0L)
            else -> null to 0L
        }

        val postAnchorDelta = if (anchorReportedBalance != null) {
            accountTxs
                .filter { it.occurredAtEpochMs > anchorReportedAtMs }
                .sumOf { if (it.direction == TransactionDirection.INCOME) it.amountPaise else -it.amountPaise }
        } else {
            0L
        }
        val hasPostAnchorTxs = anchorReportedBalance != null &&
            accountTxs.any { it.occurredAtEpochMs > anchorReportedAtMs }

        val effectiveBalance = if (anchorReportedBalance != null) {
            anchorReportedBalance + postAnchorDelta
        } else {
            computedBalance
        }
        val source = when {
            anchorReportedBalance != null && hasPostAnchorTxs -> BalanceSource.ESTIMATED
            anchorReportedBalance != null -> BalanceSource.REPORTED
            account.openingBalancePaise != 0L || accountTxs.isNotEmpty() -> BalanceSource.CALCULATED
            else -> BalanceSource.UNKNOWN
        }

        return AccountSummary(
            accountId = account.id,
            displayName = account.displayName,
            computedBalancePaise = computedBalance,
            reportedBalancePaise = anchorReportedBalance,
            effectiveBalancePaise = effectiveBalance,
            balanceSource = source,
            periodIncomePaise = periodIncome,
            periodExpensePaise = periodExpense
        )
    }
}
