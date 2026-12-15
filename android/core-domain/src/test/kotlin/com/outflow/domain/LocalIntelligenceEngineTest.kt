package com.outflow.domain

import com.outflow.domain.calculation.SafeToSpendCalculator
import com.outflow.domain.intelligence.DailyMoneyStoryGenerator
import com.outflow.domain.intelligence.FutureBalanceEstimator
import com.outflow.domain.intelligence.LocalFinancialQueryEngine
import com.outflow.domain.intelligence.MoneyLeakDetector
import com.outflow.domain.intelligence.SubscriptionDetector
import com.outflow.domain.model.Account
import com.outflow.domain.model.ClockProvider
import com.outflow.domain.model.PaymentMethod
import com.outflow.domain.model.SavingsGoal
import com.outflow.domain.model.Subscription
import com.outflow.domain.model.SubscriptionFrequency
import com.outflow.domain.model.Transaction
import com.outflow.domain.model.TransactionDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class LocalIntelligenceEngineTest {

    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 12, 15)

    private val clock = object : ClockProvider {
        override fun nowMillis(): Long = today.atStartOfDay(zone).toInstant().toEpochMilli()
        override fun today(): LocalDate = today
        override fun zoneId(): ZoneId = zone
    }

    private fun epoch(date: LocalDate): Long = date.atStartOfDay(zone).toInstant().toEpochMilli()

    @Test
    fun `money leak detector identifies small frequent spends and projects 30d and 365d`() {
        val coffeeTxs = (1..6).map { day ->
            expense("c$day", 25000L, "Blue Tokai", "cat_food", epoch(LocalDate.of(2026, 12, day)))
        }
        val leaks = MoneyLeakDetector.detect(coffeeTxs, windowDays = 30)
        assertEquals(1, leaks.size)
        assertEquals("Blue Tokai", leaks[0].merchantName)
        assertEquals(150000L, leaks[0].totalInPeriodPaise)
        assertEquals(150000L, leaks[0].projected30DayPaise)
        assertEquals(1825000L, leaks[0].projected365DayPaise)
    }

    @Test
    fun `subscription detector clusters monthly recurring bills`() {
        val txs = listOf(
            expense("n1", 64900L, "Netflix", "cat_subscriptions", epoch(LocalDate.of(2026, 10, 5))),
            expense("n2", 64900L, "Netflix", "cat_subscriptions", epoch(LocalDate.of(2026, 11, 5))),
            expense("n3", 64900L, "Netflix", "cat_subscriptions", epoch(LocalDate.of(2026, 12, 5))),
            expense("s1", 45000L, "Swiggy", "cat_food", epoch(LocalDate.of(2026, 12, 10)))
        )

        val subs = SubscriptionDetector.detect(txs)
        assertEquals(1, subs.size)
        assertEquals("Netflix", subs[0].merchantName)
        assertEquals(SubscriptionFrequency.MONTHLY, subs[0].frequency)
        assertEquals(64900L, subs[0].amountPaise)
    }

    @Test
    fun `future balance estimator avoids double counting recurring subscriptions`() {
        val netflixSub = Subscription(
            id = "sub_netflix",
            merchantName = "Netflix",
            amountPaise = 60000L,
            frequency = SubscriptionFrequency.MONTHLY,
            lastPaymentAtEpochMs = epoch(LocalDate.of(2026, 11, 20)),
            nextExpectedPaymentAtEpochMs = epoch(LocalDate.of(2026, 12, 20)) // Due in 5 days
        )
        val recentTxs = listOf(
            // Recurring Netflix spend should be excluded from daily discretionary baseline
            expense("n1", 60000L, "Netflix", "cat_subscriptions", epoch(LocalDate.of(2026, 11, 20))),
            // Discretionary spend: ₹3,000 over 30 days = ₹100/day (10000 paise/day)
            expense("d1", 300000L, "Swiggy", "cat_food", epoch(LocalDate.of(2026, 12, 5)))
        )

        val forecast = FutureBalanceEstimator(clock).estimate(
            currentBalancePaise = 1000000L, // ₹10,000
            recentTransactions = recentTxs,
            activeSubscriptions = listOf(netflixSub),
            lookbackDays = 30
        )

        assertEquals(10000L, forecast.averageDailyDiscretionaryPaise)
        assertEquals(60000L, forecast.upcomingSubscriptions7DayPaise)
        // 1000000 - (10000 * 7) - 60000 = 870000
        assertEquals(870000L, forecast.estimated7DayPaise)
    }

    @Test
    fun `daily money story and local financial query engine answer deterministically`() {
        val txs = listOf(
            expense("t1", 45000L, "Swiggy", "cat_food", epoch(today), PaymentMethod.UPI),
            expense("t2", 30000L, "Uber", "cat_transport", epoch(today), PaymentMethod.UPI),
            expense("t3", 120000L, "Amazon", "cat_shopping", epoch(LocalDate.of(2026, 11, 15)), PaymentMethod.CREDIT_CARD)
        )
        val subs = listOf(
            Subscription(
                id = "sub_1",
                merchantName = "Spotify",
                amountPaise = 11900L,
                frequency = SubscriptionFrequency.MONTHLY,
                lastPaymentAtEpochMs = epoch(LocalDate.of(2026, 11, 20)),
                nextExpectedPaymentAtEpochMs = epoch(LocalDate.of(2026, 12, 20))
            )
        )

        val safeToSpend = SafeToSpendCalculator(clock).calculateForCurrentMonth(3000000L, txs, today)
        val story = DailyMoneyStoryGenerator(clock).generate(txs, safeToSpend, today)
        assertEquals(75000L, story.todaySpendPaise)
        assertEquals("Swiggy", story.topMerchantToday)
        assertTrue(story.summary.contains("₹750"))

        val engine = LocalFinancialQueryEngine(clock)

        val foodQ = engine.answer("How much did I spend on food this month?", txs, subs)
        assertEquals(45000L, foodQ.matchedAmountPaise)
        assertTrue(foodQ.answerText.contains("₹450"))

        val topQ = engine.answer("What is my top category this month?", txs, subs)
        assertTrue(topQ.answerText.contains("Food & Dining"))

        val subQ = engine.answer("What are my active subscriptions?", txs, subs)
        assertEquals(11900L, subQ.matchedAmountPaise)
        assertTrue(subQ.answerText.contains("Spotify"))

        val lastMonthQ = engine.answer("How much did I spend last month?", txs, subs)
        assertEquals(120000L, lastMonthQ.matchedAmountPaise)
        assertTrue(lastMonthQ.answerText.contains("₹1,200"))

        val upiQ = engine.answer("How much did I pay via UPI?", txs, subs)
        assertEquals(75000L, upiQ.matchedAmountPaise)
        assertEquals(2, upiQ.matchedCount)
    }

    @Test
    fun `financial assistant chat handles greetings, merchants, balances, comparisons, goals, and app doubts`() {
        val accounts = listOf(
            Account(id = "acc_1", displayName = "HDFC Savings", openingBalancePaise = 500000L),
            Account(id = "acc_cash", displayName = "Cash Wallet", openingBalancePaise = 100000L)
        )
        val goals = listOf(
            SavingsGoal(id = "g1", name = "Emergency Fund", targetPaise = 1000000L, allocatedPaise = 400000L)
        )
        val txs = listOf(
            expense("t1", 45000L, "Swiggy", "cat_food", epoch(today), PaymentMethod.UPI),
            expense("t2", 30000L, "Uber", "cat_transport", epoch(today.minusDays(1)), PaymentMethod.UPI),
            expense("t3", 120000L, "Amazon", "cat_shopping", epoch(LocalDate.of(2026, 11, 15)), PaymentMethod.CREDIT_CARD)
        )
        val engine = LocalFinancialQueryEngine(clock)

        val hi = engine.answer("Hi!", txs, accounts = accounts, userName = "Anfas")
        assertFalse(hi.isSensitiveFinancialData)
        assertTrue(hi.answerText.contains("Anfas"))
        assertTrue(hi.followUpPrompts.isNotEmpty())

        val doubt = engine.answer("How does Safe to Spend work?", txs)
        assertFalse(doubt.isSensitiveFinancialData)
        assertTrue(doubt.answerText.contains("1-to-1"))

        val cancelDoubt = engine.answer("Why don't income and expenses cancel each other?", txs)
        assertFalse(cancelDoubt.isSensitiveFinancialData)
        assertTrue(cancelDoubt.answerText.contains("independently"))

        val bal = engine.answer("What is my current balance?", txs, accounts = accounts)
        // 500000 + 100000 - (45000 + 30000 + 120000) = 405000 paise (₹4,050)
        assertEquals(405000L, bal.matchedAmountPaise)
        assertTrue(bal.answerText.contains("₹4,050"))
        assertTrue(bal.answerText.contains("HDFC Savings"))

        val merchantQ = engine.answer("How much did I spend on Swiggy?", txs)
        assertEquals(45000L, merchantQ.matchedAmountPaise)
        assertTrue(merchantQ.answerText.contains("Swiggy"))

        val yesterdayQ = engine.answer("How much did I spend yesterday?", txs)
        assertEquals(30000L, yesterdayQ.matchedAmountPaise)

        val compareQ = engine.answer("Compare this month vs last month", txs)
        assertTrue(compareQ.answerText.contains("LESS"))
        assertTrue(compareQ.answerText.contains("₹750"))
        assertTrue(compareQ.answerText.contains("₹1,200"))

        val safeQ = engine.answer("What is my Safe to Spend today?", txs, monthlyBudgetPaise = 1700000L)
        assertTrue(safeQ.answerText.contains("left today"))

        val goalQ = engine.answer("How are my savings goals doing?", txs, savingsGoals = goals)
        assertEquals(400000L, goalQ.matchedAmountPaise)
        assertTrue(goalQ.answerText.contains("Emergency Fund"))
    }

    private fun expense(
        id: String,
        amountPaise: Long,
        merchant: String,
        categoryId: String,
        occurredAtMs: Long,
        method: PaymentMethod = PaymentMethod.UPI
    ) = Transaction(
        id = id,
        amountPaise = amountPaise,
        direction = TransactionDirection.EXPENSE,
        merchantName = merchant,
        normalizedMerchant = merchant,
        categoryId = categoryId,
        accountId = "acc_1",
        paymentMethod = method,
        occurredAtEpochMs = occurredAtMs
    )
}
