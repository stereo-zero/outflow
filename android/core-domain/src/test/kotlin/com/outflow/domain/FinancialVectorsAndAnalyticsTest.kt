package com.outflow.domain

import com.outflow.domain.calculation.AnalyticsCalculator
import com.outflow.domain.calculation.SafeToSpendCalculator
import com.outflow.domain.formatting.IndianRupeeFormatter
import com.outflow.domain.model.Account
import com.outflow.domain.model.BalanceSource
import com.outflow.domain.model.ClockProvider
import com.outflow.domain.model.Transaction
import com.outflow.domain.model.TransactionDirection
import com.outflow.domain.model.TransactionStatus
import com.outflow.domain.model.TransactionType
import com.outflow.domain.model.VerificationStatus
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class FinancialVectorsAndAnalyticsTest {

    private fun fixedClock(date: LocalDate, zone: ZoneId = ZoneId.of("Asia/Kolkata")): ClockProvider =
        object : ClockProvider {
            override fun nowMillis(): Long = date.atStartOfDay(zone).toInstant().toEpochMilli()
            override fun today(): LocalDate = date
            override fun zoneId(): ZoneId = zone
        }

    private fun locateFixture(name: String): File {
        val candidates = listOf(
            File("../../shared/test-fixtures/$name"),
            File("../shared/test-fixtures/$name"),
            File("shared/test-fixtures/$name")
        )
        return candidates.first { it.exists() }
    }

    @Test
    fun `currency formatting matches all shared financial vectors and masking`() {
        val root = Json.parseToJsonElement(locateFixture("financial-vectors.json").readText()).jsonObject
        val vectors = root["currencyFormatting"]!!.jsonArray

        for (element in vectors) {
            val obj = element.jsonObject
            val paise = obj["paise"]!!.jsonPrimitive.long
            val expected = obj["expected"]!!.jsonPrimitive.content
            assertEquals("Formatting mismatch for paise=$paise", expected, IndianRupeeFormatter.formatPaise(paise))
        }

        assertEquals("₹ ••••••", IndianRupeeFormatter.formatPaise(4268000L, masked = true))
        assertEquals("₹450", IndianRupeeFormatter.formatPaise(45050L, showPaiseIfNonZero = false))
    }

    @Test
    fun `safe to spend matches all shared financial vectors`() {
        val root = Json.parseToJsonElement(locateFixture("financial-vectors.json").readText()).jsonObject
        val vectors = root["safeToSpend"]!!.jsonArray

        for (element in vectors) {
            val obj = element.jsonObject
            val name = obj["name"]!!.jsonPrimitive.content
            val date = LocalDate.parse(obj["date"]!!.jsonPrimitive.content)
            val budget = obj["monthlyBudgetPaise"]!!.jsonPrimitive.long
            val expenses = obj["eligibleExpensesPaise"]!!.jsonPrimitive.long

            val calc = SafeToSpendCalculator(fixedClock(date))
            val result = calc.calculate(budget, expenses)

            assertEquals("$name: remainingBudget", obj["expectedRemainingBudgetPaise"]!!.jsonPrimitive.long, result.remainingBudgetPaise)
            assertEquals("$name: remainingDays", obj["expectedRemainingDays"]!!.jsonPrimitive.long.toInt(), result.remainingDays)
            assertEquals("$name: dailyAllowance", obj["expectedDailyAllowancePaise"]!!.jsonPrimitive.long, result.dailyAllowancePaise)
            assertEquals("$name: overspent", obj["expectedOverspentPaise"]!!.jsonPrimitive.long, result.overspentPaise)
        }
    }

    @Test
    fun `analytics excludes transfers failed cc repayments nets refunds and handles zero previous period`() {
        val zone = ZoneId.of("Asia/Kolkata")
        val dec10 = LocalDate.of(2026, 12, 10).atStartOfDay(zone).toInstant().toEpochMilli()
        val dec12 = LocalDate.of(2026, 12, 12).atStartOfDay(zone).toInstant().toEpochMilli()

        val txs = listOf(
            tx("1", 100000L, TransactionDirection.EXPENSE, "cat_food", dec10),
            tx("2", 50000L, TransactionDirection.EXPENSE, "cat_transport", dec12),
            // Excluded: internal transfer
            tx("3", 200000L, TransactionDirection.EXPENSE, "cat_transfers", dec10, type = TransactionType.INTERNAL_TRANSFER),
            // Excluded: failed
            tx("4", 80000L, TransactionDirection.EXPENSE, "cat_shopping", dec10, status = TransactionStatus.FAILED),
            // Excluded: credit card repayment
            tx("5", 300000L, TransactionDirection.EXPENSE, "cat_bills", dec12, type = TransactionType.CREDIT_CARD_REPAYMENT),
            // Refund nets against expenses
            tx("6", 20000L, TransactionDirection.INCOME, "cat_food", dec12, type = TransactionType.REFUND),
            // Regular salary income
            tx("7", 500000L, TransactionDirection.INCOME, "cat_salary", dec10)
        )

        val analytics = AnalyticsCalculator.computePeriodAnalytics(
            transactions = txs,
            previousPeriodTransactions = emptyList(),
            periodDays = 10
        )

        assertEquals(500000L, analytics.totalIncomePaise)
        assertEquals(130000L, analytics.totalExpensePaise) // 100000 + 50000 - 20000 refund
        assertEquals(370000L, analytics.netSavingsPaise)
        assertEquals(74.0, analytics.savingsRatePercent, 0.01)
        assertNull(analytics.expenseChangePercent) // Safe zero-previous-period handling
        assertEquals(13000L, analytics.averageDailySpendPaise)
        assertEquals("cat_food", analytics.categoryBreakdown.first().categoryId)
        assertEquals(80000L, analytics.categoryBreakdown.first().amountPaise)

        // Zero income savings rate is safe 0.0
        assertEquals(0.0, AnalyticsCalculator.computeSavingsRate(0L, 50000L), 0.001)

        // Daily bars & heatmap
        val bars = AnalyticsCalculator.computeDailyBars(txs, LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 12), zone)
        assertEquals(3, bars.size)
        assertEquals(100000L, bars[0].expensePaise)
        assertEquals(0L, bars[1].expensePaise)
        assertEquals(30000L, bars[2].expensePaise) // 50000 - 20000 refund

        val heatmap = AnalyticsCalculator.computeHeatmap(txs, YearMonth.of(2026, 12), zone)
        assertEquals(31, heatmap.size)
        assertEquals(4, heatmap[9].intensityLevel) // Dec 10 is max spend
        assertEquals(0, heatmap[0].intensityLevel)

        // Account summary
        val acc = Account(id = "acc_1", displayName = "HDFC Savings", openingBalancePaise = 1000000L)
        val summary = AnalyticsCalculator.computeAccountSummary(acc, txs)
        assertEquals(BalanceSource.CALCULATED, summary.balanceSource)
        assertTrue(summary.effectiveBalancePaise > 0L)
    }

    @Test
    fun `spending today deducts 1-to-1 from today's daily limit down to zero`() {
        val calc = SafeToSpendCalculator()
        // 10 days left (Dec 22..31), ₹30,000 budget, ₹0 spent before today -> ₹3,000 daily limit
        val beforeSpend = calc.calculate(
            monthlyBudgetPaise = 3000000L,
            eligibleExpensesPaise = 0L,
            asOfDate = LocalDate.of(2026, 12, 22),
            spentTodayPaise = 0L
        )
        assertEquals(300000L, beforeSpend.todayBudgetPaise)
        assertEquals(300000L, beforeSpend.remainingTodayPaise)
        assertEquals(0L, beforeSpend.overspentTodayPaise)

        // Spend ₹1,000 today -> ₹2,000 left today
        val partialSpend = calc.calculate(
            monthlyBudgetPaise = 3000000L,
            eligibleExpensesPaise = 100000L,
            asOfDate = LocalDate.of(2026, 12, 22),
            spentTodayPaise = 100000L
        )
        assertEquals(300000L, partialSpend.todayBudgetPaise)
        assertEquals(200000L, partialSpend.remainingTodayPaise)
        assertEquals(0L, partialSpend.overspentTodayPaise)

        // Spend full ₹3,000 daily limit today -> ₹0 left today (NOT ₹2,700!)
        val exactLimitSpend = calc.calculate(
            monthlyBudgetPaise = 3000000L,
            eligibleExpensesPaise = 300000L,
            asOfDate = LocalDate.of(2026, 12, 22),
            spentTodayPaise = 300000L
        )
        assertEquals(300000L, exactLimitSpend.todayBudgetPaise)
        assertEquals(0L, exactLimitSpend.remainingTodayPaise)
        assertEquals(0L, exactLimitSpend.overspentTodayPaise)

        // Spend ₹3,500 today -> ₹0 left today, ₹500 over today's limit
        val overDailyLimit = calc.calculate(
            monthlyBudgetPaise = 3000000L,
            eligibleExpensesPaise = 350000L,
            asOfDate = LocalDate.of(2026, 12, 22),
            spentTodayPaise = 350000L
        )
        assertEquals(300000L, overDailyLimit.todayBudgetPaise)
        assertEquals(0L, overDailyLimit.remainingTodayPaise)
        assertEquals(50000L, overDailyLimit.overspentTodayPaise)
    }

    @Test
    fun `uncertain duplicates and pending transactions are excluded from totals and post-reported expenses update balance`() {
        val zone = ZoneId.of("Asia/Kolkata")
        val t1 = LocalDate.of(2026, 12, 10).atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        val t2 = LocalDate.of(2026, 12, 10).atTime(14, 0).atZone(zone).toInstant().toEpochMilli()

        val completed = tx("1", 50000L, TransactionDirection.EXPENSE, "cat_food", t1)
        val needsReview = tx("2", 50000L, TransactionDirection.EXPENSE, "cat_food", t1)
            .copy(verificationStatus = VerificationStatus.NEEDS_REVIEW)
        val pending = tx("3", 20000L, TransactionDirection.EXPENSE, "cat_food", t1, status = TransactionStatus.PENDING)
        val manualAfterReported = tx("4", 30000L, TransactionDirection.EXPENSE, "cat_food", t2)

        assertEquals(80000L, AnalyticsCalculator.netExpensesPaise(listOf(completed, needsReview, pending, manualAfterReported)))

        val acc = Account(
            id = "acc_1",
            displayName = "HDFC",
            reportedBalancePaise = 5000000L,
            reportedBalanceAtEpochMs = t1
        )
        val summary = AnalyticsCalculator.computeAccountSummary(acc, listOf(completed, needsReview, pending, manualAfterReported))
        assertEquals(4970000L, summary.effectiveBalancePaise) // 50,000 - 300 manual expense after reported balance
        assertEquals(BalanceSource.ESTIMATED, summary.balanceSource)
    }

    private fun tx(
        id: String,
        amountPaise: Long,
        direction: TransactionDirection,
        categoryId: String,
        occurredAtMs: Long,
        type: TransactionType = TransactionType.STANDARD,
        status: TransactionStatus = TransactionStatus.COMPLETED
    ) = Transaction(
        id = id,
        amountPaise = amountPaise,
        direction = direction,
        transactionType = type,
        merchantName = "Merchant $id",
        normalizedMerchant = "Merchant $id",
        categoryId = categoryId,
        accountId = "acc_1",
        occurredAtEpochMs = occurredAtMs,
        transactionStatus = status
    )
}
