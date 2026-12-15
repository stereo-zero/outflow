package com.outflow.domain.intelligence

import com.outflow.domain.calculation.AnalyticsCalculator
import com.outflow.domain.calculation.SafeToSpendCalculator
import com.outflow.domain.formatting.IndianRupeeFormatter
import com.outflow.domain.model.Account
import com.outflow.domain.model.Category
import com.outflow.domain.model.ClockProvider
import com.outflow.domain.model.ConfirmationStatus
import com.outflow.domain.model.DefaultCategories
import com.outflow.domain.model.ExpenseReflection
import com.outflow.domain.model.PaymentMethod
import com.outflow.domain.model.SafeToSpendResult
import com.outflow.domain.model.SavingsGoal
import com.outflow.domain.model.Subscription
import com.outflow.domain.model.SubscriptionFrequency
import com.outflow.domain.model.SystemClockProvider
import com.outflow.domain.model.Transaction
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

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
    val matchedCount: Int = 0,
    val followUpPrompts: List<String> = emptyList(),
    val isSensitiveFinancialData: Boolean = true
)

class LocalFinancialQueryEngine(
    private val clockProvider: ClockProvider = SystemClockProvider()
) {
    private val greetingRegex = Regex("""\b(hi|hello|hey|namaste|yo|hola|good morning|good afternoon|good evening)\b""")
    private val thanksRegex = Regex("""\b(thanks|thank you|thx|cool|awesome|great|got it)\b""")
    private val dateFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

    fun answer(
        question: String,
        transactions: List<Transaction>,
        subscriptions: List<Subscription> = emptyList(),
        categories: List<Category> = DefaultCategories.all,
        monthlyBudgetPaise: Long? = null,
        accounts: List<Account> = emptyList(),
        savingsGoals: List<SavingsGoal> = emptyList(),
        userName: String = ""
    ): QueryAnswer {
        val trimmed = question.trim()
        val q = trimmed.lowercase()
        val zone = clockProvider.zoneId()
        val today = clockProvider.today()

        if (q.isBlank()) {
            return QueryAnswer(
                question = question,
                answerText = "Ask me anything about your spending, balance, daily limit, merchants, subscriptions, or how Outflow works.",
                followUpPrompts = defaultStarterPrompts(),
                isSensitiveFinancialData = false
            )
        }

        // 0. App doubts / how-it-works / privacy explanations (always non-sensitive)
        answerAppDoubt(question, q)?.let { return it }

        // 1. Conversational greetings / thanks
        if (greetingRegex.containsMatchIn(q) && q.split(Regex("\\s+")).size <= 5) {
            val namePart = if (userName.isNotBlank()) ", ${userName.trim()}" else ""
            return QueryAnswer(
                question = question,
                answerText = "Hey$namePart! I'm your on-device Outflow Assistant. Everything stays private on your phone. Ask me about your balance, daily Safe to Spend, merchants, categories, or any money doubts.",
                followUpPrompts = listOf(
                    "What is my Safe to Spend today?",
                    "Where did most of my money go?",
                    "What is my current balance?",
                    "Compare this month vs last month"
                ),
                isSensitiveFinancialData = false
            )
        }

        if (thanksRegex.containsMatchIn(q) && q.split(Regex("\\s+")).size <= 5) {
            return QueryAnswer(
                question = question,
                answerText = "Anytime! Let me know if you want to check another category, merchant, or budget detail.",
                followUpPrompts = listOf(
                    "Show my monthly summary",
                    "Any money leaks?",
                    "What is my Safe to Spend today?"
                ),
                isSensitiveFinancialData = false
            )
        }

        val (scopedTxs, periodLabel, hasExplicitTimeframe) = scopeByTimeframe(q, transactions, today, zone)

        // 2. Balance & accounts
        if (q.contains("balance") || q.contains("my account") || q.contains("accounts") ||
            q.contains("how much money do i have") || q.contains("how much do i have") ||
            q.contains("net worth")
        ) {
            if (q.contains("future") || q.contains("forecast") || q.contains("predict") || q.contains("end of month")) {
                return answerFutureBalance(question, accounts, transactions, subscriptions)
            }
            return answerAccountsBalance(question, accounts, transactions)
        }

        // 3. Future balance / forecast
        if (q.contains("forecast") || q.contains("predict") || q.contains("projection") || q.contains("end of month")) {
            return answerFutureBalance(question, accounts, transactions, subscriptions)
        }

        // 4. Month-over-month comparison
        if (q.contains("compare") || q.contains("vs last month") || q.contains("more than last month") ||
            q.contains("less than last month") || q.contains("compared to last month")
        ) {
            return answerMonthComparison(question, transactions, today, zone)
        }

        // 5. Subscriptions
        if (q.contains("subscription") || q.contains("recurring") || q.contains("autopay") || q.contains("renewal")) {
            val active = subscriptions.filter { it.isActive && it.confirmationStatus != ConfirmationStatus.IGNORED }
            val monthlyTotal = active.sumOf { sub ->
                when (sub.frequency) {
                    SubscriptionFrequency.WEEKLY -> sub.amountPaise * 4L
                    SubscriptionFrequency.MONTHLY -> sub.amountPaise
                    SubscriptionFrequency.QUARTERLY -> sub.amountPaise / 3L
                    SubscriptionFrequency.YEARLY -> sub.amountPaise / 12L
                }
            }
            val yearlyTotal = monthlyTotal * 12L
            val answer = if (active.isEmpty()) {
                "No active subscriptions detected yet. Once recurring charges appear (or you add one in Subscriptions), I'll track their monthly and yearly cost here."
            } else {
                val details = active.joinToString("\n") {
                    "• ${it.merchantName}: ${IndianRupeeFormatter.formatPaise(it.amountPaise)} (${it.frequency.name.lowercase()})"
                }
                "You have ${active.size} active subscription${if (active.size == 1) "" else "s"} totaling ~${IndianRupeeFormatter.formatPaise(monthlyTotal)}/month (~${IndianRupeeFormatter.formatPaise(yearlyTotal)}/year):\n$details"
            }
            return QueryAnswer(
                question = question,
                answerText = answer,
                matchedAmountPaise = monthlyTotal,
                matchedCount = active.size,
                followUpPrompts = listOf("Any money leaks?", "Future balance forecast", "Show my monthly summary")
            )
        }

        // 6. Money leaks
        if (q.contains("leak") || q.contains("small spend") || q.contains("wasting") || q.contains("habit")) {
            val nowMs = clockProvider.nowMillis()
            val last30d = transactions.filter { it.occurredAtEpochMs >= nowMs - 30L * 24L * 60L * 60L * 1000L }
            val leaks = MoneyLeakDetector.detect(last30d, windowDays = 30)
            return if (leaks.isEmpty()) {
                QueryAnswer(
                    question = question,
                    answerText = "No frequent small money leaks (3+ spends under ₹500 at the same merchant) found in the last 30 days. Nice discipline!",
                    matchedAmountPaise = 0L,
                    matchedCount = 0,
                    followUpPrompts = listOf("Top category this month?", "What is my Safe to Spend today?")
                )
            } else {
                val topLeaks = leaks.take(3)
                val yearlyTotal = topLeaks.sumOf { it.projected365DayPaise }
                val lines = topLeaks.joinToString("\n") {
                    "• ${it.merchantName}: ${it.countInPeriod} times (${IndianRupeeFormatter.formatPaise(it.totalInPeriodPaise)} in 30d → ~${IndianRupeeFormatter.formatPaise(it.projected365DayPaise)}/yr)"
                }
                QueryAnswer(
                    question = question,
                    answerText = "Top frequent small spends in the last 30 days:\n$lines",
                    matchedAmountPaise = yearlyTotal,
                    matchedCount = topLeaks.size,
                    followUpPrompts = listOf("How much did I spend on food?", "What is my Safe to Spend today?")
                )
            }
        }

        // 7. Savings goals
        if (q.contains("goal") || q.contains("emergency fund") || q.contains("target")) {
            return if (savingsGoals.isEmpty()) {
                QueryAnswer(
                    question = question,
                    answerText = "You haven't created any savings goals yet. You can add one from Settings → Savings Goals.",
                    matchedAmountPaise = 0L,
                    matchedCount = 0,
                    followUpPrompts = listOf("Show my monthly summary", "What is my current balance?")
                )
            } else {
                val totalAllocated = savingsGoals.sumOf { it.allocatedPaise }
                val totalTarget = savingsGoals.sumOf { it.targetPaise }
                val lines = savingsGoals.take(4).joinToString("\n") { goal ->
                    val pct = if (goal.targetPaise > 0L) ((goal.allocatedPaise * 100L) / goal.targetPaise).toInt().coerceIn(0, 100) else 0
                    "• ${goal.name}: ${IndianRupeeFormatter.formatPaise(goal.allocatedPaise)} / ${IndianRupeeFormatter.formatPaise(goal.targetPaise)} ($pct%)"
                }
                QueryAnswer(
                    question = question,
                    answerText = "You have ${savingsGoals.size} savings goal${if (savingsGoals.size == 1) "" else "s"} (${IndianRupeeFormatter.formatPaise(totalAllocated)} of ${IndianRupeeFormatter.formatPaise(totalTarget)} saved):\n$lines",
                    matchedAmountPaise = totalAllocated,
                    matchedCount = savingsGoals.size,
                    followUpPrompts = listOf("What is my current balance?", "Show my monthly summary")
                )
            }
        }

        // 8. Safe to spend / daily limit / budget
        if (q.contains("safe to spend") || q.contains("daily limit") || q.contains("can i spend") ||
            q.contains("left today") || q.contains("budget")
        ) {
            if (monthlyBudgetPaise == null || monthlyBudgetPaise <= 0L) {
                return QueryAnswer(
                    question = question,
                    answerText = "You haven't set a monthly budget yet. Set one in the Budgets tab and I'll calculate your exact daily Safe to Spend allowance.",
                    matchedAmountPaise = 0L,
                    matchedCount = 0,
                    followUpPrompts = listOf("How much did I spend this month?", "How does Safe to Spend work?")
                )
            }
            val result = SafeToSpendCalculator(clockProvider).calculateForCurrentMonth(monthlyBudgetPaise, transactions, today)
            val msg = when {
                result.overspentPaise > 0L ->
                    "You are over your ${IndianRupeeFormatter.formatPaise(monthlyBudgetPaise)} monthly budget by ${IndianRupeeFormatter.formatPaise(result.overspentPaise)} (${result.remainingDays} days left in the month). Today's remaining limit is ₹0."
                result.overspentTodayPaise > 0L ->
                    "You've spent ${IndianRupeeFormatter.formatPaise(result.spentTodayPaise)} today against today's ${IndianRupeeFormatter.formatPaise(result.todayBudgetPaise)} limit (over by ${IndianRupeeFormatter.formatPaise(result.overspentTodayPaise)}). You have ₹0 left for today, and ${IndianRupeeFormatter.formatPaise(result.remainingBudgetPaise)} left for the rest of the month."
                else ->
                    "You can safely spend ${IndianRupeeFormatter.formatPaise(result.remainingTodayPaise)} left today (today's limit: ${IndianRupeeFormatter.formatPaise(result.todayBudgetPaise)}, spent today: ${IndianRupeeFormatter.formatPaise(result.spentTodayPaise)}). Monthly remaining: ${IndianRupeeFormatter.formatPaise(result.remainingBudgetPaise)} across ${result.remainingDays} days."
            }
            return QueryAnswer(
                question = question,
                answerText = msg,
                matchedAmountPaise = result.remainingTodayPaise,
                matchedCount = result.remainingDays,
                followUpPrompts = listOf("How much did I spend today?", "Top category this month?", "How does Safe to Spend work?")
            )
        }

        // 9. Payment methods (UPI, cash, credit card, debit card, net banking, wallet, ATM)
        matchPaymentMethod(q)?.let { (method, label) ->
            val methodTxs = scopedTxs.filter {
                AnalyticsCalculator.isEligibleExpense(it) && it.paymentMethod == method
            }
            val total = methodTxs.sumOf { it.amountPaise }
            return QueryAnswer(
                question = question,
                answerText = "You spent ${IndianRupeeFormatter.formatPaise(total)} via $label across ${methodTxs.size} transaction${if (methodTxs.size == 1) "" else "s"} $periodLabel.",
                matchedAmountPaise = total,
                matchedCount = methodTxs.size,
                followUpPrompts = listOf("Top category $periodLabel?", "Recent transactions", "Show my monthly summary")
            )
        }

        // 10. Recent transactions
        if (q.contains("recent") || q.contains("latest") || q.contains("last transaction") || q.contains("last expense") || q.contains("last few")) {
            val recent = transactions
                .filter { AnalyticsCalculator.isActiveTransaction(it) }
                .sortedByDescending { it.occurredAtEpochMs }
                .take(4)
            return if (recent.isEmpty()) {
                QueryAnswer(question, "No transactions recorded yet.", 0L, 0, defaultStarterPrompts())
            } else {
                val lines = recent.joinToString("\n") { tx ->
                    val sign = if (tx.direction == com.outflow.domain.model.TransactionDirection.INCOME) "+" else "-"
                    val dateStr = Instant.ofEpochMilli(tx.occurredAtEpochMs).atZone(zone).toLocalDate().format(dateFormatter)
                    "• ${tx.normalizedMerchant}: $sign${IndianRupeeFormatter.formatPaise(tx.amountPaise)} ($dateStr)"
                }
                QueryAnswer(
                    question = question,
                    answerText = "Your latest transactions:\n$lines",
                    matchedAmountPaise = recent.first().amountPaise,
                    matchedCount = recent.size,
                    followUpPrompts = listOf("Biggest purchase this month?", "How much did I spend today?", "What is my current balance?")
                )
            }
        }

        // 11. Biggest single transaction/purchase
        if ((q.contains("biggest") || q.contains("largest") || q.contains("highest") || q.contains("most expensive")) &&
            (q.contains("purchase") || q.contains("transaction") || q.contains("expense") || q.contains("payment") || q.contains("spend")) &&
            !q.contains("category")
        ) {
            val topTx = scopedTxs
                .filter { AnalyticsCalculator.isEligibleExpense(it) }
                .maxByOrNull { it.amountPaise }
            return if (topTx == null) {
                QueryAnswer(question, "No expenses found $periodLabel.", 0L, 0, defaultStarterPrompts())
            } else {
                val dateStr = Instant.ofEpochMilli(topTx.occurredAtEpochMs).atZone(zone).toLocalDate().format(dateFormatter)
                val catName = categories.firstOrNull { it.id == topTx.categoryId }?.name ?: "Others"
                QueryAnswer(
                    question = question,
                    answerText = "Your biggest expense $periodLabel was ${IndianRupeeFormatter.formatPaise(topTx.amountPaise)} at ${topTx.normalizedMerchant} ($catName, $dateStr).",
                    matchedAmountPaise = topTx.amountPaise,
                    matchedCount = 1,
                    followUpPrompts = listOf("Top category $periodLabel?", "Recent transactions", "Show my monthly summary")
                )
            }
        }

        // 12. Expense reflections
        if (q.contains("reflection") || q.contains("essential") || q.contains("unnecessary") || q.contains("regret") || q.contains("optional")) {
            val reflected = scopedTxs.filter { AnalyticsCalculator.isEligibleExpense(it) && it.reflection != null }
            return if (reflected.isEmpty()) {
                QueryAnswer(
                    question = question,
                    answerText = "No expenses were tagged with reflections (Essential, Optional, Unnecessary, Regretted) $periodLabel.",
                    matchedAmountPaise = 0L,
                    matchedCount = 0,
                    followUpPrompts = listOf("Top category $periodLabel?", "Any money leaks?")
                )
            } else {
                val grouped = ExpenseReflection.entries.mapNotNull { ref ->
                    val sum = reflected.filter { it.reflection == ref }.sumOf { it.amountPaise }
                    if (sum > 0L) "• ${ref.name.lowercase().replaceFirstChar { it.uppercase() }}: ${IndianRupeeFormatter.formatPaise(sum)}" else null
                }
                val total = reflected.sumOf { it.amountPaise }
                QueryAnswer(
                    question = question,
                    answerText = "Your expense reflections $periodLabel:\n${grouped.joinToString("\n")}",
                    matchedAmountPaise = total,
                    matchedCount = reflected.size,
                    followUpPrompts = listOf("Any money leaks?", "Show my monthly summary")
                )
            }
        }

        // 13. Financial summary / savings rate / overview
        if (q.contains("summary") || q.contains("overview") || q.contains("savings rate") ||
            q.contains("how much did i save") || q.contains("cashflow") || q.contains("cash flow") ||
            q.contains("how am i doing")
        ) {
            val analytics = AnalyticsCalculator.computePeriodAnalytics(scopedTxs, categories)
            val incomeFmt = IndianRupeeFormatter.formatPaise(analytics.totalIncomePaise)
            val expenseFmt = IndianRupeeFormatter.formatPaise(analytics.totalExpensePaise)
            val topCat = analytics.categoryBreakdown.firstOrNull()
            val rateLine = if (analytics.totalIncomePaise > 0L) {
                "• Savings rate: ${analytics.savingsRatePercent.roundToInt()}% (net ${IndianRupeeFormatter.formatPaise(analytics.netSavingsPaise)})"
            } else {
                "• No income recorded $periodLabel yet."
            }
            val topLine = topCat?.let { "\n• Top category: ${it.categoryName} (${IndianRupeeFormatter.formatPaise(it.amountPaise)})" } ?: ""
            return QueryAnswer(
                question = question,
                answerText = "Here's your summary $periodLabel:\n• Money received: $incomeFmt\n• Money spent: $expenseFmt\n$rateLine$topLine",
                matchedAmountPaise = analytics.totalExpensePaise,
                matchedCount = analytics.transactionCount,
                followUpPrompts = listOf("Compare this month vs last month", "What is my Safe to Spend today?", "What is my current balance?")
            )
        }

        // 14. Top category / where did most money go
        if (q.contains("top category") || q.contains("biggest") || q.contains("most") ||
            q.contains("where did") || q.contains("breakdown") || q.contains("categories")
        ) {
            val analytics = AnalyticsCalculator.computePeriodAnalytics(scopedTxs, categories)
            val top = analytics.categoryBreakdown.firstOrNull()
            return if (top == null) {
                QueryAnswer(question, "No expenses found $periodLabel.", 0L, 0, defaultStarterPrompts())
            } else {
                val extra = if (analytics.categoryBreakdown.size > 1) {
                    val others = analytics.categoryBreakdown.take(3).joinToString("\n") {
                        "• ${it.categoryName}: ${IndianRupeeFormatter.formatPaise(it.amountPaise)} (${it.percentage.roundToInt()}%)"
                    }
                    "\n\nTop breakdown:\n$others"
                } else ""
                QueryAnswer(
                    question = question,
                    answerText = "Your top category $periodLabel is ${top.categoryName} at ${IndianRupeeFormatter.formatPaise(top.amountPaise)} (${top.transactionCount} transactions).$extra",
                    matchedAmountPaise = top.amountPaise,
                    matchedCount = top.transactionCount,
                    followUpPrompts = listOf("Compare this month vs last month", "Biggest purchase $periodLabel?", "Any money leaks?")
                )
            }
        }

        // 15. Specific merchant query (matches any merchant in user's DB)
        matchMerchantFromQuestion(q, transactions)?.let { merchantKey ->
            val scopedMatches = scopedTxs.filter {
                AnalyticsCalculator.isEligibleExpense(it) &&
                    (it.normalizedMerchant.equals(merchantKey, ignoreCase = true) ||
                        it.merchantName.equals(merchantKey, ignoreCase = true))
            }
            val displayName = scopedMatches.firstOrNull()?.normalizedMerchant
                ?: transactions.firstOrNull { it.normalizedMerchant.equals(merchantKey, ignoreCase = true) }?.normalizedMerchant
                ?: merchantKey

            if (scopedMatches.isNotEmpty()) {
                val total = scopedMatches.sumOf { it.amountPaise }
                return QueryAnswer(
                    question = question,
                    answerText = "You spent ${IndianRupeeFormatter.formatPaise(total)} at $displayName across ${scopedMatches.size} transaction${if (scopedMatches.size == 1) "" else "s"} $periodLabel.",
                    matchedAmountPaise = total,
                    matchedCount = scopedMatches.size,
                    followUpPrompts = listOf("How much did I spend at $displayName all time?", "Top category $periodLabel?", "Any money leaks?")
                )
            } else if (!hasExplicitTimeframe) {
                val allMatches = transactions.filter {
                    AnalyticsCalculator.isEligibleExpense(it) &&
                        (it.normalizedMerchant.equals(merchantKey, ignoreCase = true) ||
                            it.merchantName.equals(merchantKey, ignoreCase = true))
                }
                val totalAll = allMatches.sumOf { it.amountPaise }
                return QueryAnswer(
                    question = question,
                    answerText = "You haven't spent anything at $displayName $periodLabel. All time, you've spent ${IndianRupeeFormatter.formatPaise(totalAll)} across ${allMatches.size} transaction${if (allMatches.size == 1) "" else "s"}.",
                    matchedAmountPaise = totalAll,
                    matchedCount = allMatches.size,
                    followUpPrompts = listOf("Top category this month?", "Recent transactions")
                )
            }
        }

        // 16. Category-specific query
        val matchedCategory = matchCategoryFromQuestion(q, categories)
        if (matchedCategory != null) {
            val catTxs = scopedTxs.filter {
                AnalyticsCalculator.isEligibleExpense(it) && it.categoryId == matchedCategory.id
            }
            val total = catTxs.sumOf { it.amountPaise }
            val topMerchant = catTxs
                .groupBy { it.normalizedMerchant }
                .maxByOrNull { (_, list) -> list.sumOf { it.amountPaise } }
                ?.key
            val merchantHint = if (topMerchant != null && catTxs.size > 1) " Top merchant: $topMerchant." else ""
            return QueryAnswer(
                question = question,
                answerText = "You spent ${IndianRupeeFormatter.formatPaise(total)} on ${matchedCategory.name} across ${catTxs.size} transaction${if (catTxs.size == 1) "" else "s"} $periodLabel.$merchantHint",
                matchedAmountPaise = total,
                matchedCount = catTxs.size,
                followUpPrompts = listOf("How much did I spend on ${matchedCategory.name} last month?", "Top category $periodLabel?", "What is my Safe to Spend today?")
            )
        }

        // 17. Income / money received / where money came from
        if (q.contains("income") || q.contains("earned") || q.contains("salary") ||
            q.contains("received") || q.contains("credited") || q.contains("came from") || q.contains("money in")
        ) {
            val incomeTxs = scopedTxs.filter { AnalyticsCalculator.isEligibleIncome(it) }
            val income = AnalyticsCalculator.totalIncomePaise(scopedTxs)
            val sourcesHint = if (incomeTxs.isNotEmpty()) {
                val topSources = incomeTxs
                    .groupBy { it.normalizedMerchant }
                    .entries
                    .sortedByDescending { (_, list) -> list.sumOf { it.amountPaise } }
                    .take(3)
                    .joinToString("\n") { (name, list) ->
                        "• $name: ${IndianRupeeFormatter.formatPaise(list.sumOf { it.amountPaise })}"
                    }
                "\n\nSources:\n$topSources"
            } else ""
            return QueryAnswer(
                question = question,
                answerText = "Your total income $periodLabel is ${IndianRupeeFormatter.formatPaise(income)} across ${incomeTxs.size} credit${if (incomeTxs.size == 1) "" else "s"}.$sourcesHint",
                matchedAmountPaise = income,
                matchedCount = incomeTxs.size,
                followUpPrompts = listOf("Show my monthly summary", "How much did I spend $periodLabel?", "What is my current balance?")
            )
        }

        // 18. Explicit spend question or timeframe query
        val isSpendIntent = hasExplicitTimeframe ||
            q.contains("spend") || q.contains("spent") || q.contains("expense") ||
            q.contains("paid") || q.contains("cost") || q.contains("how much") ||
            q.contains("total") || q.contains("outflow") || q.contains("money gone")

        if (isSpendIntent) {
            val totalSpend = AnalyticsCalculator.netExpensesPaise(scopedTxs)
            val expenseCount = scopedTxs.count { AnalyticsCalculator.isEligibleExpense(it) }
            return QueryAnswer(
                question = question,
                answerText = "You spent ${IndianRupeeFormatter.formatPaise(totalSpend)} across $expenseCount transaction${if (expenseCount == 1) "" else "s"} $periodLabel.",
                matchedAmountPaise = totalSpend,
                matchedCount = expenseCount,
                followUpPrompts = listOf("Top category $periodLabel?", "Compare this month vs last month", "What is my Safe to Spend today?")
            )
        }

        // 19. Helpful fallback for open-ended questions
        val monthSpend = AnalyticsCalculator.netExpensesPaise(scopedTxs)
        val monthIncome = AnalyticsCalculator.totalIncomePaise(scopedTxs)
        return QueryAnswer(
            question = question,
            answerText = "I work 100% locally on your financial data, so I might not have caught that exact phrasing. This month you've spent ${IndianRupeeFormatter.formatPaise(monthSpend)} and received ${IndianRupeeFormatter.formatPaise(monthIncome)}.\n\nTry asking about a category (e.g. food, transport), a merchant name, your balance, Safe to Spend, subscriptions, or how Outflow works!",
            matchedAmountPaise = null,
            matchedCount = 0,
            followUpPrompts = defaultStarterPrompts()
        )
    }

    private fun answerAppDoubt(question: String, q: String): QueryAnswer? {
        val asksHowItWorks = q.contains("how does") || q.contains("how is") || q.contains("explain") ||
            q.contains("formula") || (q.contains("what is") && !q.contains("my") && !q.contains("today"))
        if (asksHowItWorks && (q.contains("safe to spend") || q.contains("daily limit"))) {
            return QueryAnswer(
                question = question,
                answerText = "Safe to Spend calculates your daily allowance from your monthly budget:\n1. Remaining budget at start of today ÷ remaining days in the month (including today), rounded down.\n2. Every rupee you spend today deducts 1-to-1 from today's limit so you can see exactly how much is left for today.\n3. If you exceed today's limit or your monthly budget, your remaining limit shows ₹0 so you never accidentally overspend.",
                followUpPrompts = listOf("What is my Safe to Spend today?", "Show my monthly summary"),
                isSensitiveFinancialData = false
            )
        }

        if (q.contains("cancel") || (q.contains("why") && q.contains("income") && q.contains("expense"))) {
            return QueryAnswer(
                question = question,
                answerText = "Outflow tracks Expenses and Income independently without canceling them against each other. Every outgoing spend stays in Expenses, and every incoming credit stays in Income — so you always know exactly how much left and where every rupee came from. Your Total Balance still reflects your exact real account balance.",
                followUpPrompts = listOf("Show my monthly summary", "What is my current balance?"),
                isSensitiveFinancialData = false
            )
        }

        if (q.contains("privacy") || q.contains("private") || q.contains("offline") || q.contains("safe") && q.contains("data") ||
            q.contains("encrypt") || q.contains("cloud") || q.contains("sms") && q.contains("how")
        ) {
            return QueryAnswer(
                question = question,
                answerText = "Outflow is 100% offline and privacy-first:\n• All data stays on your device in an encrypted SQLCipher database locked with Android Keystore.\n• Zero cloud servers, ads, or external AI APIs.\n• When SMS/UPI detection is enabled, messages are parsed locally and raw SMS text or OTPs are never saved.",
                followUpPrompts = listOf("How does Safe to Spend work?", "What can you help me with?"),
                isSensitiveFinancialData = false
            )
        }

        if (q.contains("what can you") || q.contains("help") || q.contains("commands") || q.contains("clear my doubts")) {
            return QueryAnswer(
                question = question,
                answerText = "You can ask me anything about your finances or Outflow, such as:\n• Spending by timeframe (today, yesterday, this week, this month, last month, this year)\n• Any category or merchant (e.g., \"How much on Swiggy?\" or \"Food this week\")\n• Balance across accounts & future balance forecast\n• Safe to Spend today & monthly budget status\n• Subscriptions, money leaks, savings goals, UPI/card spend, and comparisons\n• App doubts (Safe to Spend math, privacy, gross income vs expense)",
                followUpPrompts = defaultStarterPrompts(),
                isSensitiveFinancialData = false
            )
        }

        return null
    }

    private fun answerAccountsBalance(
        question: String,
        accounts: List<Account>,
        transactions: List<Transaction>
    ): QueryAnswer {
        val active = accounts.filter { !it.isArchived }
        if (active.isEmpty()) {
            return QueryAnswer(
                question = question,
                answerText = "No active accounts found yet. Add a bank or cash account from Settings → Bank Accounts to track balances.",
                matchedAmountPaise = 0L,
                matchedCount = 0,
                followUpPrompts = listOf("Show my monthly summary", "How much did I spend this month?")
            )
        }
        val summaries = active.map { it to AnalyticsCalculator.computeAccountSummary(it, transactions) }
        val total = summaries.filter { (acc, _) -> acc.includedInTotals }.sumOf { (_, sum) -> sum.effectiveBalancePaise }
        val lines = summaries.joinToString("\n") { (acc, sum) ->
            val excludedTag = if (!acc.includedInTotals) " (excluded from total)" else ""
            "• ${acc.displayName}: ${IndianRupeeFormatter.formatPaise(sum.effectiveBalancePaise)}$excludedTag"
        }
        return QueryAnswer(
            question = question,
            answerText = "Your total available balance is ${IndianRupeeFormatter.formatPaise(total)}:\n$lines",
            matchedAmountPaise = total,
            matchedCount = active.size,
            followUpPrompts = listOf("Future balance forecast", "Show my monthly summary", "What is my Safe to Spend today?")
        )
    }

    private fun answerFutureBalance(
        question: String,
        accounts: List<Account>,
        transactions: List<Transaction>,
        subscriptions: List<Subscription>
    ): QueryAnswer {
        val currentBalance = accounts
            .filter { it.includedInTotals && !it.isArchived }
            .sumOf { AnalyticsCalculator.computeAccountSummary(it, transactions).effectiveBalancePaise }
        val nowMs = clockProvider.nowMillis()
        val last30d = transactions.filter { it.occurredAtEpochMs >= nowMs - 30L * 24L * 60L * 60L * 1000L }
        val forecast = FutureBalanceEstimator(clockProvider).estimate(
            currentBalancePaise = currentBalance,
            recentTransactions = last30d,
            activeSubscriptions = subscriptions,
            lookbackDays = 30
        )
        return QueryAnswer(
            question = question,
            answerText = "Estimated balance forecast (based on 30-day average spend of ${IndianRupeeFormatter.formatPaise(forecast.averageDailyDiscretionaryPaise)}/day + upcoming subscriptions):\n• In 7 days: ${IndianRupeeFormatter.formatPaise(forecast.estimated7DayPaise)}\n• End of month: ${IndianRupeeFormatter.formatPaise(forecast.estimatedEndOfMonthPaise)}\n• In 30 days: ${IndianRupeeFormatter.formatPaise(forecast.estimated30DayPaise)}",
            matchedAmountPaise = forecast.estimatedEndOfMonthPaise,
            matchedCount = 3,
            followUpPrompts = listOf("Active subscriptions?", "Any money leaks?", "What is my current balance?")
        )
    }

    private fun answerMonthComparison(
        question: String,
        transactions: List<Transaction>,
        today: LocalDate,
        zone: ZoneId
    ): QueryAnswer {
        val thisYm = YearMonth.from(today)
        val lastYm = thisYm.minusMonths(1)
        val thisMonthTxs = transactions.filter {
            YearMonth.from(Instant.ofEpochMilli(it.occurredAtEpochMs).atZone(zone).toLocalDate()) == thisYm
        }
        val lastMonthTxs = transactions.filter {
            YearMonth.from(Instant.ofEpochMilli(it.occurredAtEpochMs).atZone(zone).toLocalDate()) == lastYm
        }
        val thisSpend = AnalyticsCalculator.netExpensesPaise(thisMonthTxs)
        val lastSpend = AnalyticsCalculator.netExpensesPaise(lastMonthTxs)
        val diff = thisSpend - lastSpend

        val comparisonLine = when {
            lastSpend == 0L && thisSpend == 0L -> "You have ₹0 recorded expenses in both months."
            lastSpend == 0L -> "You spent ${IndianRupeeFormatter.formatPaise(thisSpend)} this month (no expenses recorded last month for a % comparison)."
            diff > 0L -> {
                val pct = ((diff.toDouble() / lastSpend.toDouble()) * 100.0).roundToInt()
                "You've spent ${IndianRupeeFormatter.formatPaise(diff)} MORE than last month (+$pct%)."
            }
            diff < 0L -> {
                val saved = -diff
                val pct = ((saved.toDouble() / lastSpend.toDouble()) * 100.0).roundToInt()
                "You've spent ${IndianRupeeFormatter.formatPaise(saved)} LESS than last month (-$pct%)."
            }
            else -> "Your spending this month matches last month exactly."
        }
        return QueryAnswer(
            question = question,
            answerText = "$comparisonLine\n• This month: ${IndianRupeeFormatter.formatPaise(thisSpend)}\n• Last month: ${IndianRupeeFormatter.formatPaise(lastSpend)}",
            matchedAmountPaise = thisSpend,
            matchedCount = thisMonthTxs.count { AnalyticsCalculator.isEligibleExpense(it) },
            followUpPrompts = listOf("Top category this month?", "What is my Safe to Spend today?", "Any money leaks?")
        )
    }

    private fun defaultStarterPrompts(): List<String> = listOf(
        "What is my Safe to Spend today?",
        "Where did most of my money go?",
        "What is my current balance?",
        "Compare this month vs last month",
        "How does Safe to Spend work?"
    )

    private data class TimeframeScope(
        val transactions: List<Transaction>,
        val label: String,
        val explicit: Boolean
    )

    private fun scopeByTimeframe(
        q: String,
        transactions: List<Transaction>,
        today: LocalDate,
        zone: ZoneId
    ): TimeframeScope {
        fun localDateOf(tx: Transaction): LocalDate =
            Instant.ofEpochMilli(tx.occurredAtEpochMs).atZone(zone).toLocalDate()

        return when {
            q.contains("yesterday") -> {
                val yesterday = today.minusDays(1)
                TimeframeScope(transactions.filter { localDateOf(it) == yesterday }, "yesterday", true)
            }
            q.contains("today") -> {
                TimeframeScope(transactions.filter { localDateOf(it) == today }, "today", true)
            }
            q.contains("last 7 days") || q.contains("past 7 days") || q.contains("past week") -> {
                val start = today.minusDays(6)
                TimeframeScope(transactions.filter { !localDateOf(it).isBefore(start) && !localDateOf(it).isAfter(today) }, "in the last 7 days", true)
            }
            q.contains("last week") -> {
                val thisMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                val lastMonday = thisMonday.minusWeeks(1)
                val lastSunday = thisMonday.minusDays(1)
                TimeframeScope(transactions.filter { !localDateOf(it).isBefore(lastMonday) && !localDateOf(it).isAfter(lastSunday) }, "last week", true)
            }
            q.contains("this week") -> {
                val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                TimeframeScope(transactions.filter { !localDateOf(it).isBefore(monday) && !localDateOf(it).isAfter(today) }, "this week", true)
            }
            q.contains("last 30 days") || q.contains("past 30 days") -> {
                val start = today.minusDays(29)
                TimeframeScope(transactions.filter { !localDateOf(it).isBefore(start) && !localDateOf(it).isAfter(today) }, "in the last 30 days", true)
            }
            q.contains("last month") || q.contains("previous month") -> {
                val lastMonth = YearMonth.from(today).minusMonths(1)
                TimeframeScope(transactions.filter { YearMonth.from(localDateOf(it)) == lastMonth }, "last month", true)
            }
            q.contains("this year") || q.contains("yearly") -> {
                TimeframeScope(transactions.filter { localDateOf(it).year == today.year }, "this year", true)
            }
            q.contains("all time") || q.contains("overall") || q.contains("ever") -> {
                TimeframeScope(transactions, "all time", true)
            }
            q.contains("this month") -> {
                val thisMonth = YearMonth.from(today)
                TimeframeScope(transactions.filter { YearMonth.from(localDateOf(it)) == thisMonth }, "this month", true)
            }
            else -> {
                val thisMonth = YearMonth.from(today)
                TimeframeScope(transactions.filter { YearMonth.from(localDateOf(it)) == thisMonth }, "this month", false)
            }
        }
    }

    private fun matchPaymentMethod(q: String): Pair<PaymentMethod, String>? = when {
        Regex("""\bupi\b""").containsMatchIn(q) -> PaymentMethod.UPI to "UPI"
        q.contains("credit card") -> PaymentMethod.CREDIT_CARD to "Credit Card"
        q.contains("debit card") -> PaymentMethod.DEBIT_CARD to "Debit Card"
        Regex("""\bcash\b""").containsMatchIn(q) && !q.contains("cashflow") && !q.contains("cash flow") && !q.contains("cashback") -> PaymentMethod.CASH to "Cash"
        q.contains("net banking") || q.contains("netbanking") -> PaymentMethod.NET_BANKING to "Net Banking"
        Regex("""\bimps\b""").containsMatchIn(q) -> PaymentMethod.IMPS to "IMPS"
        Regex("""\bneft\b""").containsMatchIn(q) -> PaymentMethod.NEFT to "NEFT"
        Regex("""\bwallet\b""").containsMatchIn(q) -> PaymentMethod.WALLET to "Wallet"
        Regex("""\batm\b""").containsMatchIn(q) -> PaymentMethod.ATM to "ATM"
        else -> null
    }

    private fun matchMerchantFromQuestion(q: String, transactions: List<Transaction>): String? {
        val candidates = transactions
            .asSequence()
            .map { it.normalizedMerchant.trim() }
            .filter { it.length >= 3 && !it.equals("unknown merchant", ignoreCase = true) }
            .distinctBy { it.lowercase() }
            .sortedByDescending { it.length }

        return candidates.firstOrNull { merchant ->
            val escaped = Regex.escape(merchant.lowercase())
            Regex("""\b$escaped\b""").containsMatchIn(q)
        }
    }

    private fun matchCategoryFromQuestion(q: String, categories: List<Category>): Category? {
        val keywordToId = mapOf(
            "food" to "cat_food",
            "dining" to "cat_food",
            "coffee" to "cat_food",
            "restaurant" to "cat_food",
            "lunch" to "cat_food",
            "dinner" to "cat_food",
            "snacks" to "cat_food",
            "transport" to "cat_transport",
            "cab" to "cat_transport",
            "fuel" to "cat_transport",
            "petrol" to "cat_transport",
            "shopping" to "cat_shopping",
            "grocer" to "cat_groceries",
            "bill" to "cat_bills",
            "utilit" to "cat_bills",
            "electricity" to "cat_bills",
            "health" to "cat_healthcare",
            "medical" to "cat_healthcare",
            "pharmacy" to "cat_healthcare",
            "travel" to "cat_travel",
            "flight" to "cat_travel",
            "hotel" to "cat_travel",
            "entertainment" to "cat_entertainment",
            "movie" to "cat_entertainment",
            "education" to "cat_education",
            "invest" to "cat_investments",
            "family" to "cat_family",
            "personal care" to "cat_personal_care"
        )
        for ((kw, id) in keywordToId) {
            if (q.contains(kw)) {
                return categories.firstOrNull { it.id == id }
            }
        }
        return categories.firstOrNull { it.name.length >= 3 && q.contains(it.name.lowercase()) }
    }
}
