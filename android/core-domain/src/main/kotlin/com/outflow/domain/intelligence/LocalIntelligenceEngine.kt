package com.outflow.domain.intelligence

import com.outflow.domain.calculation.AnalyticsCalculator
import com.outflow.domain.calculation.SafeToSpendCalculator
import com.outflow.domain.formatting.IndianRupeeFormatter
import com.outflow.domain.model.Category
import com.outflow.domain.model.ClockProvider
import com.outflow.domain.model.ConfirmationStatus
import com.outflow.domain.model.DefaultCategories
import com.outflow.domain.model.PaymentMethod
import com.outflow.domain.model.SafeToSpendResult
import com.outflow.domain.model.Subscription
import com.outflow.domain.model.SubscriptionFrequency
import com.outflow.domain.model.SystemClockProvider
import com.outflow.domain.model.Transaction
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.abs

data class MoneyLeak(
    val merchantName: String,
    val categoryId: String,
    val countInPeriod: Int,
    val averageAmountPaise: Long,
    val totalInPeriodPaise: Long,
    val projected30DayPaise: Long,
    val projected365DayPaise: Long
)

object MoneyLeakDetector {
    fun detect(
        transactions: List<Transaction>,
        windowDays: Int = 30,
        maxSingleAmountPaise: Long = 50_000L, // ₹500
        minOccurrences: Int = 3
    ): List<MoneyLeak> {
        val safeWindow = windowDays.coerceAtLeast(1)
        val eligibleSmall = transactions.filter { tx ->
            AnalyticsCalculator.isEligibleExpense(tx) && tx.amountPaise in 1L..maxSingleAmountPaise
        }

        return eligibleSmall
            .groupBy { it.normalizedMerchant }
            .values
            .filter { it.size >= minOccurrences }
            .map { group ->
                val total = group.sumOf { it.amountPaise }
                val avg = total / group.size
                val primary = group.first()
                MoneyLeak(
                    merchantName = primary.normalizedMerchant,
                    categoryId = primary.categoryId,
                    countInPeriod = group.size,
                    averageAmountPaise = avg,
                    totalInPeriodPaise = total,
                    projected30DayPaise = (total * 30L) / safeWindow,
                    projected365DayPaise = (total * 365L) / safeWindow
                )
            }
            .sortedByDescending { it.projected365DayPaise }
    }
}

object SubscriptionDetector {

    private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L

    fun detect(transactions: List<Transaction>): List<Subscription> {
        val eligible = transactions
            .filter { AnalyticsCalculator.isEligibleExpense(it) && it.amountPaise > 0L }
            .groupBy { it.normalizedMerchant.trim().lowercase() }

        val detected = mutableListOf<Subscription>()

        for ((merchantKey, group) in eligible) {
            if (merchantKey.isEmpty() || merchantKey == "unknown merchant" || group.size < 2) continue
            val sorted = group.sortedBy { it.occurredAtEpochMs }

            // Cluster by similar amounts (within ±10% of cluster anchor)
            val clusters = mutableListOf<MutableList<Transaction>>()
            for (tx in sorted) {
                val target = clusters.firstOrNull { cluster ->
                    val anchor = cluster.first().amountPaise
                    abs(tx.amountPaise - anchor) * 10L <= anchor
                }
                if (target != null) target.add(tx) else clusters.add(mutableListOf(tx))
            }

            for (cluster in clusters) {
                if (cluster.size < 2) continue
                val intervalsDays = cluster.zipWithNext { a, b ->
                    (b.occurredAtEpochMs - a.occurredAtEpochMs).toDouble() / MILLIS_PER_DAY.toDouble()
                }
                val frequency = classifyFrequency(intervalsDays) ?: continue
                val lastTx = cluster.last()
                val avgAmount = cluster.sumOf { it.amountPaise } / cluster.size
                val nextExpectedMs = lastTx.occurredAtEpochMs + frequencyDays(frequency) * MILLIS_PER_DAY

                detected.add(
                    Subscription(
                        id = "sub_${merchantKey.replace(Regex("[^a-z0-9]"), "_")}_${frequency.name.lowercase()}",
                        merchantName = lastTx.normalizedMerchant,
                        amountPaise = avgAmount,
                        frequency = frequency,
                        lastPaymentAtEpochMs = lastTx.occurredAtEpochMs,
                        nextExpectedPaymentAtEpochMs = nextExpectedMs,
                        confirmationStatus = ConfirmationStatus.DETECTED,
                        isActive = true
                    )
                )
            }
        }

        return detected.sortedByDescending { it.amountPaise }
    }

    private fun classifyFrequency(intervalsDays: List<Double>): SubscriptionFrequency? {
        if (intervalsDays.isEmpty()) return null
        val avg = intervalsDays.average()
        val consistent = intervalsDays.all { abs(it - avg) <= 7.0 }
        if (!consistent) return null
        return when {
            avg in 5.0..9.0 -> SubscriptionFrequency.WEEKLY
            avg in 25.0..35.0 -> SubscriptionFrequency.MONTHLY
            avg in 83.0..97.0 -> SubscriptionFrequency.QUARTERLY
            avg in 355.0..375.0 -> SubscriptionFrequency.YEARLY
            else -> null
        }
    }

    private fun frequencyDays(frequency: SubscriptionFrequency): Long = when (frequency) {
        SubscriptionFrequency.WEEKLY -> 7L
        SubscriptionFrequency.MONTHLY -> 30L
        SubscriptionFrequency.QUARTERLY -> 90L
        SubscriptionFrequency.YEARLY -> 365L
    }
}

data class BalanceForecast(
    val currentBalancePaise: Long,
    val estimated7DayPaise: Long,
    val estimated30DayPaise: Long,
    val estimatedEndOfMonthPaise: Long,
    val averageDailyDiscretionaryPaise: Long,
    val upcomingSubscriptions7DayPaise: Long,
    val upcomingSubscriptions30DayPaise: Long,
    val upcomingSubscriptionsEomPaise: Long
)

class FutureBalanceEstimator(
    private val clockProvider: ClockProvider = SystemClockProvider()
) {
    private val millisPerDay = 24L * 60L * 60L * 1000L

    fun estimate(
        currentBalancePaise: Long,
        recentTransactions: List<Transaction>,
        activeSubscriptions: List<Subscription>,
        lookbackDays: Int = 30
    ): BalanceForecast {
        val nowMs = clockProvider.nowMillis()
        val today = clockProvider.today()
        val safeLookback = lookbackDays.coerceAtLeast(1)

        val recurringMerchants = activeSubscriptions
            .filter { it.isActive && it.confirmationStatus != ConfirmationStatus.IGNORED }
            .map { it.merchantName.trim().lowercase() }
            .toSet()

        // Exclude recurring subscription merchants from discretionary baseline to avoid double-counting
        val discretionarySpend = recentTransactions
            .filter { tx ->
                AnalyticsCalculator.isEligibleExpense(tx) &&
                    tx.normalizedMerchant.trim().lowercase() !in recurringMerchants
            }
            .sumOf { it.amountPaise }

        val avgDailyDiscretionary = discretionarySpend / safeLookback
        val daysToEom = (YearMonth.from(today).lengthOfMonth() - today.dayOfMonth).coerceAtLeast(0)

        val activeSubs = activeSubscriptions.filter {
            it.isActive && it.confirmationStatus != ConfirmationStatus.IGNORED
        }

        val subs7d = upcomingSubscriptionsTotal(activeSubs, nowMs, nowMs + 7L * millisPerDay)
        val subs30d = upcomingSubscriptionsTotal(activeSubs, nowMs, nowMs + 30L * millisPerDay)
        val subsEom = upcomingSubscriptionsTotal(activeSubs, nowMs, nowMs + daysToEom.toLong() * millisPerDay)

        return BalanceForecast(
            currentBalancePaise = currentBalancePaise,
            estimated7DayPaise = currentBalancePaise - (avgDailyDiscretionary * 7L) - subs7d,
            estimated30DayPaise = currentBalancePaise - (avgDailyDiscretionary * 30L) - subs30d,
            estimatedEndOfMonthPaise = currentBalancePaise - (avgDailyDiscretionary * daysToEom.toLong()) - subsEom,
            averageDailyDiscretionaryPaise = avgDailyDiscretionary,
            upcomingSubscriptions7DayPaise = subs7d,
            upcomingSubscriptions30DayPaise = subs30d,
            upcomingSubscriptionsEomPaise = subsEom
        )
    }

    private fun upcomingSubscriptionsTotal(
        subscriptions: List<Subscription>,
        windowStartMs: Long,
        windowEndMs: Long
    ): Long {
        if (windowEndMs <= windowStartMs) return 0L
        var total = 0L
        for (sub in subscriptions) {
            val stepDays = when (sub.frequency) {
                SubscriptionFrequency.WEEKLY -> 7L
                SubscriptionFrequency.MONTHLY -> 30L
                SubscriptionFrequency.QUARTERLY -> 90L
                SubscriptionFrequency.YEARLY -> 365L
            }
            val stepMs = stepDays * millisPerDay
            var due = sub.nextExpectedPaymentAtEpochMs
            while (due < windowStartMs) {
                due += stepMs
            }
            while (due <= windowEndMs) {
                total += sub.amountPaise
                due += stepMs
            }
        }
        return total
    }
}

data class DailyMoneyStory(
    val headline: String,
    val summary: String,
    val todaySpendPaise: Long,
    val remainingDailyAllowancePaise: Long,
    val topMerchantToday: String?
)

class DailyMoneyStoryGenerator(
    private val clockProvider: ClockProvider = SystemClockProvider()
) {
    fun generate(
        transactions: List<Transaction>,
        safeToSpend: SafeToSpendResult,
        asOfDate: LocalDate = clockProvider.today()
    ): DailyMoneyStory {
        val zone = clockProvider.zoneId()
        val todayTxs = transactions.filter { tx ->
            AnalyticsCalculator.isEligibleExpense(tx) &&
                Instant.ofEpochMilli(tx.occurredAtEpochMs).atZone(zone).toLocalDate() == asOfDate
        }
        val todaySpend = todayTxs.sumOf { it.amountPaise }
        val topMerchant = todayTxs
            .groupBy { it.normalizedMerchant }
            .maxByOrNull { (_, list) -> list.sumOf { it.amountPaise } }
            ?.key

        val todayFmt = IndianRupeeFormatter.formatPaise(todaySpend)
        val remainingTodayFmt = IndianRupeeFormatter.formatPaise(safeToSpend.remainingTodayPaise)
        val overspentFmt = IndianRupeeFormatter.formatPaise(safeToSpend.overspentPaise)

        val headline = when {
            safeToSpend.overspentPaise > 0L -> "Budget exceeded by $overspentFmt"
            todaySpend == 0L -> "Zero spend so far today"
            safeToSpend.overspentTodayPaise == 0L -> "On track today ($todayFmt spent)"
            else -> "Above daily limit ($todayFmt spent)"
        }

        val summary = buildString {
            if (todaySpend == 0L) {
                append("No expenses recorded today. ")
            } else {
                append("You spent $todayFmt across ${todayTxs.size} transaction${if (todayTxs.size == 1) "" else "s"} today")
                if (topMerchant != null) append(", led by $topMerchant")
                append(". ")
            }
            if (safeToSpend.overspentPaise > 0L) {
                append("You are over your monthly budget by $overspentFmt with ${safeToSpend.remainingDays} days left.")
            } else if (safeToSpend.overspentTodayPaise > 0L) {
                append("You've exceeded today's limit by ${IndianRupeeFormatter.formatPaise(safeToSpend.overspentTodayPaise)}. ₹0 left for today.")
            } else {
                append("You have $remainingTodayFmt left to spend today (${safeToSpend.remainingDays} days left in month).")
            }
        }

        return DailyMoneyStory(
            headline = headline,
            summary = summary,
            todaySpendPaise = todaySpend,
            remainingDailyAllowancePaise = safeToSpend.remainingTodayPaise,
            topMerchantToday = topMerchant
        )
    }
}

data class QueryAnswer(
    val question: String,
    val answerText: String,
    val matchedAmountPaise: Long? = null,
    val matchedCount: Int = 0
)

class LocalFinancialQueryEngine(
    private val clockProvider: ClockProvider = SystemClockProvider()
) {
    fun answer(
        question: String,
        transactions: List<Transaction>,
        subscriptions: List<Subscription> = emptyList(),
        categories: List<Category> = DefaultCategories.all,
        monthlyBudgetPaise: Long? = null
    ): QueryAnswer {
        val q = question.trim().lowercase()
        val zone = clockProvider.zoneId()
        val today = clockProvider.today()

        val (scopedTxs, periodLabel) = scopeByTimeframe(q, transactions, today, zone)

        // 1. Subscriptions
        if (q.contains("subscription") || q.contains("recurring")) {
            val active = subscriptions.filter { it.isActive && it.confirmationStatus != ConfirmationStatus.IGNORED }
            val monthlyTotal = active.sumOf { sub ->
                when (sub.frequency) {
                    SubscriptionFrequency.WEEKLY -> sub.amountPaise * 4L
                    SubscriptionFrequency.MONTHLY -> sub.amountPaise
                    SubscriptionFrequency.QUARTERLY -> sub.amountPaise / 3L
                    SubscriptionFrequency.YEARLY -> sub.amountPaise / 12L
                }
            }
            val answer = if (active.isEmpty()) {
                "No active subscriptions detected."
            } else {
                val names = active.joinToString(", ") { it.merchantName }
                "You have ${active.size} active subscriptions totaling ~${IndianRupeeFormatter.formatPaise(monthlyTotal)}/month ($names)."
            }
            return QueryAnswer(question, answer, monthlyTotal, active.size)
        }

        // 2. UPI / Payment method query
        if (q.contains("upi")) {
            val upiTxs = scopedTxs.filter {
                AnalyticsCalculator.isEligibleExpense(it) && it.paymentMethod == PaymentMethod.UPI
            }
            val total = upiTxs.sumOf { it.amountPaise }
            return QueryAnswer(
                question = question,
                answerText = "You spent ${IndianRupeeFormatter.formatPaise(total)} via UPI across ${upiTxs.size} transactions $periodLabel.",
                matchedAmountPaise = total,
                matchedCount = upiTxs.size
            )
        }

        // 3. Top category / biggest spend
        if (q.contains("top category") || q.contains("biggest") || q.contains("most") || q.contains("where did")) {
            val analytics = AnalyticsCalculator.computePeriodAnalytics(scopedTxs, categories)
            val top = analytics.categoryBreakdown.firstOrNull()
            return if (top == null) {
                QueryAnswer(question, "No expenses found $periodLabel.", 0L, 0)
            } else {
                QueryAnswer(
                    question = question,
                    answerText = "Your top category $periodLabel is ${top.categoryName} at ${IndianRupeeFormatter.formatPaise(top.amountPaise)} (${top.transactionCount} transactions).",
                    matchedAmountPaise = top.amountPaise,
                    matchedCount = top.transactionCount
                )
            }
        }

        // 4. Safe to spend / budget
        if ((q.contains("safe to spend") || q.contains("budget")) && monthlyBudgetPaise != null) {
            val result = SafeToSpendCalculator(clockProvider).calculateForCurrentMonth(monthlyBudgetPaise, transactions, today)
            val msg = if (result.overspentPaise > 0L) {
                "You are over budget by ${IndianRupeeFormatter.formatPaise(result.overspentPaise)} this month."
            } else {
                "You can safely spend ${IndianRupeeFormatter.formatPaise(result.dailyAllowancePaise)}/day (${IndianRupeeFormatter.formatPaise(result.remainingBudgetPaise)} left for ${result.remainingDays} days)."
            }
            return QueryAnswer(question, msg, result.dailyAllowancePaise, result.remainingDays)
        }

        // 5. Category-specific query (food, transport, shopping, groceries, bills, healthcare, travel, entertainment)
        val matchedCategory = matchCategoryFromQuestion(q, categories)
        if (matchedCategory != null) {
            val catTxs = scopedTxs.filter {
                AnalyticsCalculator.isEligibleExpense(it) && it.categoryId == matchedCategory.id
            }
            val total = catTxs.sumOf { it.amountPaise }
            return QueryAnswer(
                question = question,
                answerText = "You spent ${IndianRupeeFormatter.formatPaise(total)} on ${matchedCategory.name} across ${catTxs.size} transactions $periodLabel.",
                matchedAmountPaise = total,
                matchedCount = catTxs.size
            )
        }

        // 6. Income / Savings
        if (q.contains("income") || q.contains("earned") || q.contains("salary")) {
            val income = AnalyticsCalculator.totalIncomePaise(scopedTxs)
            val count = scopedTxs.count { AnalyticsCalculator.isEligibleIncome(it) }
            return QueryAnswer(
                question = question,
                answerText = "Your total income $periodLabel is ${IndianRupeeFormatter.formatPaise(income)} across $count credits.",
                matchedAmountPaise = income,
                matchedCount = count
            )
        }

        // 7. Default: total spend for the scoped period (covers "last month", "this month", "today", "how much did I spend")
        val totalSpend = AnalyticsCalculator.netExpensesPaise(scopedTxs)
        val expenseCount = scopedTxs.count { AnalyticsCalculator.isEligibleExpense(it) }
        return QueryAnswer(
            question = question,
            answerText = "You spent ${IndianRupeeFormatter.formatPaise(totalSpend)} across $expenseCount transactions $periodLabel.",
            matchedAmountPaise = totalSpend,
            matchedCount = expenseCount
        )
    }

    private fun scopeByTimeframe(
        q: String,
        transactions: List<Transaction>,
        today: LocalDate,
        zone: ZoneId
    ): Pair<List<Transaction>, String> = when {
        q.contains("last month") -> {
            val lastMonth = YearMonth.from(today).minusMonths(1)
            transactions.filter {
                YearMonth.from(Instant.ofEpochMilli(it.occurredAtEpochMs).atZone(zone).toLocalDate()) == lastMonth
            } to "last month"
        }
        q.contains("today") -> {
            transactions.filter {
                Instant.ofEpochMilli(it.occurredAtEpochMs).atZone(zone).toLocalDate() == today
            } to "today"
        }
        q.contains("this month") -> {
            val thisMonth = YearMonth.from(today)
            transactions.filter {
                YearMonth.from(Instant.ofEpochMilli(it.occurredAtEpochMs).atZone(zone).toLocalDate()) == thisMonth
            } to "this month"
        }
        else -> {
            val thisMonth = YearMonth.from(today)
            transactions.filter {
                YearMonth.from(Instant.ofEpochMilli(it.occurredAtEpochMs).atZone(zone).toLocalDate()) == thisMonth
            } to "this month"
        }
    }

    private fun matchCategoryFromQuestion(q: String, categories: List<Category>): Category? {
        val keywordToId = mapOf(
            "food" to "cat_food",
            "dining" to "cat_food",
            "coffee" to "cat_food",
            "restaurant" to "cat_food",
            "transport" to "cat_transport",
            "cab" to "cat_transport",
            "fuel" to "cat_transport",
            "shopping" to "cat_shopping",
            "grocer" to "cat_groceries",
            "bill" to "cat_bills",
            "utilit" to "cat_bills",
            "health" to "cat_healthcare",
            "medical" to "cat_healthcare",
            "travel" to "cat_travel",
            "entertainment" to "cat_entertainment",
            "movie" to "cat_entertainment",
            "education" to "cat_education",
            "invest" to "cat_investments"
        )
        for ((kw, id) in keywordToId) {
            if (q.contains(kw)) {
                return categories.firstOrNull { it.id == id }
            }
        }
        return categories.firstOrNull { q.contains(it.name.lowercase()) }
    }
}
