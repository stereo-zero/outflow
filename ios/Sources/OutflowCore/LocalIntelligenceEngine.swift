import Foundation

public struct MoneyLeak: Identifiable, Equatable, Sendable {
    public var id: String { merchantName }
    public let merchantName: String
    public let categoryId: String
    public let countInPeriod: Int
    public let averageAmountPaise: Int64
    public let totalInPeriodPaise: Int64
    public let projected30DayPaise: Int64
    public let projected365DayPaise: Int64
}

public enum MoneyLeakDetector {
    public static func detect(
        transactions: [OutflowTransaction],
        windowDays: Int = 30,
        maxSingleAmountPaise: Int64 = 50_000, // ₹500
        minOccurrences: Int = 3
    ) -> [MoneyLeak] {
        let safeWindow = Int64(max(1, windowDays))
        let eligibleSmall = transactions.filter { tx in
            AnalyticsCalculator.isEligibleExpense(tx) && tx.amountPaise >= 1 && tx.amountPaise <= maxSingleAmountPaise
        }

        let grouped = Dictionary(grouping: eligibleSmall) { $0.normalizedMerchant }
        return grouped.values
            .filter { $0.count >= minOccurrences }
            .map { group in
                let total = group.reduce(0) { $0 + $1.amountPaise }
                let avg = total / Int64(group.count)
                let primary = group[0]
                return MoneyLeak(
                    merchantName: primary.normalizedMerchant,
                    categoryId: primary.categoryId,
                    countInPeriod: group.count,
                    averageAmountPaise: avg,
                    totalInPeriodPaise: total,
                    projected30DayPaise: (total * 30) / safeWindow,
                    projected365DayPaise: (total * 365) / safeWindow
                )
            }
            .sorted { $0.projected365DayPaise > $1.projected365DayPaise }
    }
}

public enum SubscriptionDetector {
    private static let millisPerDay: Int64 = 24 * 60 * 60 * 1000

    public static func detect(transactions: [OutflowTransaction]) -> [Subscription] {
        let eligible = transactions.filter { AnalyticsCalculator.isEligibleExpense($0) && $0.amountPaise > 0 }
        let grouped = Dictionary(grouping: eligible) { $0.normalizedMerchant.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() }

        var detected: [Subscription] = []

        for (merchantKey, group) in grouped {
            if merchantKey.isEmpty || merchantKey == "unknown merchant" || group.count < 2 { continue }
            let sorted = group.sorted { $0.occurredAtEpochMs < $1.occurredAtEpochMs }

            var clusters: [[OutflowTransaction]] = []
            for tx in sorted {
                if let idx = clusters.firstIndex(where: { cluster in
                    let anchor = cluster[0].amountPaise
                    return abs(tx.amountPaise - anchor) * 10 <= anchor
                }) {
                    clusters[idx].append(tx)
                } else {
                    clusters.append([tx])
                }
            }

            for cluster in clusters where cluster.count >= 2 {
                var intervalsDays: [Double] = []
                for i in 0..<(cluster.count - 1) {
                    let delta = Double(cluster[i + 1].occurredAtEpochMs - cluster[i].occurredAtEpochMs) / Double(millisPerDay)
                    intervalsDays.append(delta)
                }
                guard let freq = classifyFrequency(intervalsDays) else { continue }
                let lastTx = cluster.last!
                let avgAmount = cluster.reduce(0) { $0 + $1.amountPaise } / Int64(cluster.count)
                let nextExpectedMs = lastTx.occurredAtEpochMs + frequencyDays(freq) * millisPerDay
                let sanitizedKey = merchantKey.replacingOccurrences(of: #"[^a-z0-9]"#, with: "_", options: .regularExpression)

                detected.append(
                    Subscription(
                        id: "sub_\(sanitizedKey)_\(freq.rawValue.lowercased())",
                        merchantName: lastTx.normalizedMerchant,
                        amountPaise: avgAmount,
                        frequency: freq,
                        lastPaymentAtEpochMs: lastTx.occurredAtEpochMs,
                        nextExpectedPaymentAtEpochMs: nextExpectedMs,
                        confirmationStatus: .detected,
                        isActive: true
                    )
                )
            }
        }
        return detected.sorted { $0.amountPaise > $1.amountPaise }
    }

    private static func classifyFrequency(_ intervalsDays: [Double]) -> SubscriptionFrequency? {
        guard !intervalsDays.isEmpty else { return nil }
        let avg = intervalsDays.reduce(0, +) / Double(intervalsDays.count)
        guard intervalsDays.allSatisfy({ abs($0 - avg) <= 7.0 }) else { return nil }
        switch avg {
        case 5.0...9.0: return .weekly
        case 25.0...35.0: return .monthly
        case 83.0...97.0: return .quarterly
        case 355.0...375.0: return .yearly
        default: return nil
        }
    }

    private static func frequencyDays(_ frequency: SubscriptionFrequency) -> Int64 {
        switch frequency {
        case .weekly: return 7
        case .monthly: return 30
        case .quarterly: return 90
        case .yearly: return 365
        }
    }
}

public struct BalanceForecast: Equatable, Sendable {
    public let currentBalancePaise: Int64
    public let estimated7DayPaise: Int64
    public let estimated30DayPaise: Int64
    public let estimatedEndOfMonthPaise: Int64
    public let averageDailyDiscretionaryPaise: Int64
    public let upcomingSubscriptions7DayPaise: Int64
    public let upcomingSubscriptions30DayPaise: Int64
    public let upcomingSubscriptionsEomPaise: Int64
}

public struct FutureBalanceEstimator: Sendable {
    private let clockProvider: ClockProvider
    private let millisPerDay: Int64 = 24 * 60 * 60 * 1000

    public init(clockProvider: ClockProvider = SystemClockProvider()) {
        self.clockProvider = clockProvider
    }

    public func estimate(
        currentBalancePaise: Int64,
        recentTransactions: [OutflowTransaction],
        activeSubscriptions: [Subscription],
        lookbackDays: Int = 30
    ) -> BalanceForecast {
        let nowMs = clockProvider.nowMillis()
        let today = clockProvider.today()
        let safeLookback = Int64(max(1, lookbackDays))

        let activeSubs = activeSubscriptions.filter { $0.isActive && $0.confirmationStatus != .ignored }
        let recurringMerchants = Set(activeSubs.map { $0.merchantName.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() })

        let discretionarySpend = recentTransactions
            .filter { tx in
                AnalyticsCalculator.isEligibleExpense(tx) &&
                    !recurringMerchants.contains(tx.normalizedMerchant.trimmingCharacters(in: .whitespacesAndNewlines).lowercased())
            }
            .reduce(0) { $0 + $1.amountPaise }

        let avgDailyDiscretionary = discretionarySpend / safeLookback
        let daysToEom = Int64(max(0, today.daysInMonth() - today.day))

        let subs7d = upcomingSubscriptionsTotal(activeSubs, windowStartMs: nowMs, windowEndMs: nowMs + 7 * millisPerDay)
        let subs30d = upcomingSubscriptionsTotal(activeSubs, windowStartMs: nowMs, windowEndMs: nowMs + 30 * millisPerDay)
        let subsEom = upcomingSubscriptionsTotal(activeSubs, windowStartMs: nowMs, windowEndMs: nowMs + daysToEom * millisPerDay)

        return BalanceForecast(
            currentBalancePaise: currentBalancePaise,
            estimated7DayPaise: currentBalancePaise - (avgDailyDiscretionary * 7) - subs7d,
            estimated30DayPaise: currentBalancePaise - (avgDailyDiscretionary * 30) - subs30d,
            estimatedEndOfMonthPaise: currentBalancePaise - (avgDailyDiscretionary * daysToEom) - subsEom,
            averageDailyDiscretionaryPaise: avgDailyDiscretionary,
            upcomingSubscriptions7DayPaise: subs7d,
            upcomingSubscriptions30DayPaise: subs30d,
            upcomingSubscriptionsEomPaise: subsEom
        )
    }

    private func upcomingSubscriptionsTotal(_ subscriptions: [Subscription], windowStartMs: Int64, windowEndMs: Int64) -> Int64 {
        guard windowEndMs > windowStartMs else { return 0 }
        var total: Int64 = 0
        for sub in subscriptions {
            let stepDays: Int64
            switch sub.frequency {
            case .weekly: stepDays = 7
            case .monthly: stepDays = 30
            case .quarterly: stepDays = 90
            case .yearly: stepDays = 365
            }
            let stepMs = stepDays * millisPerDay
            var due = sub.nextExpectedPaymentAtEpochMs
            while due < windowStartMs { due += stepMs }
            while due <= windowEndMs {
                total += sub.amountPaise
                due += stepMs
            }
        }
        return total
    }
}

public struct DailyMoneyStory: Equatable, Sendable {
    public let headline: String
    public let summary: String
    public let todaySpendPaise: Int64
    public let remainingDailyAllowancePaise: Int64
    public let topMerchantToday: String?
}

public struct DailyMoneyStoryGenerator: Sendable {
    private let clockProvider: ClockProvider

    public init(clockProvider: ClockProvider = SystemClockProvider()) {
        self.clockProvider = clockProvider
    }

    public func generate(
        transactions: [OutflowTransaction],
        safeToSpend: SafeToSpendResult,
        asOfDate: LocalDay? = nil
    ) -> DailyMoneyStory {
        let tz = clockProvider.timeZone()
        let date = asOfDate ?? clockProvider.today()
        let todayTxs = transactions.filter { tx in
            AnalyticsCalculator.isEligibleExpense(tx) && LocalDay.from(epochMs: tx.occurredAtEpochMs, timeZone: tz) == date
        }
        let todaySpend = todayTxs.reduce(0) { $0 + $1.amountPaise }
        let grouped = Dictionary(grouping: todayTxs) { $0.normalizedMerchant }
        let topMerchant = grouped.max { lhs, rhs in
            lhs.value.reduce(0) { $0 + $1.amountPaise } < rhs.value.reduce(0) { $0 + $1.amountPaise }
        }?.key

        let todayFmt = IndianRupeeFormatter.formatPaise(todaySpend)
        let remainingTodayFmt = IndianRupeeFormatter.formatPaise(safeToSpend.remainingTodayPaise)
        let overspentFmt = IndianRupeeFormatter.formatPaise(safeToSpend.overspentPaise)

        let headline: String
        if safeToSpend.overspentPaise > 0 {
            headline = "Budget exceeded by \(overspentFmt)"
        } else if todaySpend == 0 {
            headline = "Zero spend so far today"
        } else if safeToSpend.overspentTodayPaise == 0 {
            headline = "On track today (\(todayFmt) spent)"
        } else {
            headline = "Above daily limit (\(todayFmt) spent)"
        }

        var summary = ""
        if todaySpend == 0 {
            summary += "No expenses recorded today. "
        } else {
            summary += "You spent \(todayFmt) across \(todayTxs.count) transaction\(todayTxs.count == 1 ? "" : "s") today"
            if let top = topMerchant { summary += ", led by \(top)" }
            summary += ". "
        }

        if safeToSpend.overspentPaise > 0 {
            summary += "You are over your monthly budget by \(overspentFmt) with \(safeToSpend.remainingDays) days left."
        } else if safeToSpend.overspentTodayPaise > 0 {
            summary += "You've exceeded today's limit by \(IndianRupeeFormatter.formatPaise(safeToSpend.overspentTodayPaise)). ₹0 left for today."
        } else {
            summary += "You have \(remainingTodayFmt) left to spend today (\(safeToSpend.remainingDays) days left in month)."
        }

        return DailyMoneyStory(
            headline: headline,
            summary: summary,
            todaySpendPaise: todaySpend,
            remainingDailyAllowancePaise: safeToSpend.remainingTodayPaise,
            topMerchantToday: topMerchant
        )
    }
}

public struct QueryAnswer: Equatable, Sendable {
    public let question: String
    public let answerText: String
    public let matchedAmountPaise: Int64?
    public let matchedCount: Int
    public let followUpPrompts: [String]
    public let isSensitiveFinancialData: Bool

    public init(
        question: String,
        answerText: String,
        matchedAmountPaise: Int64? = nil,
        matchedCount: Int = 0,
        followUpPrompts: [String] = [],
        isSensitiveFinancialData: Bool = true
    ) {
        self.question = question
        self.answerText = answerText
        self.matchedAmountPaise = matchedAmountPaise
        self.matchedCount = matchedCount
        self.followUpPrompts = followUpPrompts
        self.isSensitiveFinancialData = isSensitiveFinancialData
    }
}

public struct LocalFinancialQueryEngine: Sendable {
    private let clockProvider: ClockProvider

    public init(clockProvider: ClockProvider = SystemClockProvider()) {
        self.clockProvider = clockProvider
    }

    public func defaultStarterPrompts() -> [String] {
        [
            "What is my Safe to Spend today?",
            "Where did most of my money go?",
            "What is my current balance?",
            "Show my monthly summary"
        ]
    }

    public func answer(
        question: String,
        transactions: [OutflowTransaction],
        subscriptions: [Subscription] = [],
        categories: [OutflowCategory] = DefaultCategories.all,
        monthlyBudgetPaise: Int64? = nil,
        accounts: [Account] = [],
        savingsGoals: [SavingsGoal] = [],
        userName: String = ""
    ) -> QueryAnswer {
        let trimmed = question.trimmingCharacters(in: .whitespacesAndNewlines)
        let q = trimmed.lowercased()
        let tz = clockProvider.timeZone()
        let today = clockProvider.today()

        if q.isEmpty {
            return QueryAnswer(
                question: question,
                answerText: "Ask me anything about your spending, balance, daily limit, merchants, subscriptions, or how Outflow works.",
                followUpPrompts: defaultStarterPrompts(),
                isSensitiveFinancialData: false
            )
        }

        // App doubts
        if (q.contains("how does") || q.contains("how is") || q.contains("explain")) && (q.contains("safe to spend") || q.contains("daily limit")) {
            return QueryAnswer(
                question: question,
                answerText: "Safe to Spend calculates your daily allowance from your monthly budget:\n1. Remaining budget at start of today ÷ remaining days in the month (including today), rounded down.\n2. Every rupee you spend today deducts 1-to-1 from today's limit.\n3. If you exceed today's limit or monthly budget, remaining limit shows ₹0.",
                followUpPrompts: ["What is my Safe to Spend today?", "Show my monthly summary"],
                isSensitiveFinancialData: false
            )
        }

        if q.contains("privacy") || q.contains("offline") || q.contains("cloud") {
            return QueryAnswer(
                question: question,
                answerText: "Outflow is 100% offline and privacy-first. Your ledger is encrypted on-device with AES-256-GCM backed by iOS Keychain, with zero cloud servers, telemetry, or third-party tracking.",
                followUpPrompts: ["What is my current balance?", "Show my monthly summary"],
                isSensitiveFinancialData: false
            )
        }

        // Greeting
        let words = q.split(separator: " ")
        if words.count <= 4 && (words.contains("hi") || words.contains("hello") || words.contains("hey") || words.contains("namaste")) {
            let namePart = userName.isEmpty ? "" : ", \(userName)"
            return QueryAnswer(
                question: question,
                answerText: "Hey\(namePart)! I'm your on-device Outflow Assistant. Everything stays private on your iPhone. Ask me about your balance, daily Safe to Spend, merchants, categories, or subscriptions.",
                followUpPrompts: defaultStarterPrompts(),
                isSensitiveFinancialData: false
            )
        }

        // Scope by timeframe
        let (scopedTxs, periodLabel, hasExplicitTimeframe) = scopeByTimeframe(q: q, transactions: transactions, today: today, tz: tz)

        // Balance & forecast
        if q.contains("forecast") || q.contains("predict") || q.contains("end of month") {
            let totalBal = accounts.filter { $0.includedInTotals && !$0.isArchived }.reduce(Int64(0)) {
                $0 + AnalyticsCalculator.computeAccountSummary(account: $1, transactions: transactions).effectiveBalancePaise
            }
            let nowMs = clockProvider.nowMillis()
            let last30 = transactions.filter { $0.occurredAtEpochMs >= nowMs - 30 * 86_400_000 }
            let fc = FutureBalanceEstimator(clockProvider: clockProvider).estimate(
                currentBalancePaise: totalBal,
                recentTransactions: last30,
                activeSubscriptions: subscriptions
            )
            return QueryAnswer(
                question: question,
                answerText: "Balance forecast from \(IndianRupeeFormatter.formatPaise(fc.currentBalancePaise)):\n• In 7 days: \(IndianRupeeFormatter.formatPaise(fc.estimated7DayPaise))\n• End of month: \(IndianRupeeFormatter.formatPaise(fc.estimatedEndOfMonthPaise))\n• In 30 days: \(IndianRupeeFormatter.formatPaise(fc.estimated30DayPaise))",
                matchedAmountPaise: fc.estimatedEndOfMonthPaise,
                matchedCount: accounts.count,
                followUpPrompts: ["What is my Safe to Spend today?", "Any money leaks?"]
            )
        }

        if q.contains("balance") || q.contains("accounts") || q.contains("how much do i have") || q.contains("net worth") {
            let activeAccounts = accounts.filter { $0.includedInTotals && !$0.isArchived }
            let totalBal = activeAccounts.reduce(Int64(0)) {
                $0 + AnalyticsCalculator.computeAccountSummary(account: $1, transactions: transactions).effectiveBalancePaise
            }
            let breakdown = activeAccounts.map { acc in
                let sum = AnalyticsCalculator.computeAccountSummary(account: acc, transactions: transactions)
                return "• \(acc.displayName): \(IndianRupeeFormatter.formatPaise(sum.effectiveBalancePaise))"
            }.joined(separator: "\n")
            return QueryAnswer(
                question: question,
                answerText: "Your consolidated balance is \(IndianRupeeFormatter.formatPaise(totalBal)) across \(activeAccounts.count) account\(activeAccounts.count == 1 ? "" : "s"):\n\(breakdown)",
                matchedAmountPaise: totalBal,
                matchedCount: activeAccounts.count,
                followUpPrompts: ["Future balance forecast", "Show my monthly summary"]
            )
        }

        // Subscriptions
        if q.contains("subscription") || q.contains("recurring") || q.contains("autopay") {
            let active = subscriptions.filter { $0.isActive && $0.confirmationStatus != .ignored }
            let monthlyTotal: Int64 = active.reduce(0) { acc, sub in
                switch sub.frequency {
                case .weekly: return acc + sub.amountPaise * 4
                case .monthly: return acc + sub.amountPaise
                case .quarterly: return acc + sub.amountPaise / 3
                case .yearly: return acc + sub.amountPaise / 12
                }
            }
            if active.isEmpty {
                return QueryAnswer(question: question, answerText: "No active subscriptions detected yet.", matchedAmountPaise: 0, matchedCount: 0, followUpPrompts: defaultStarterPrompts())
            }
            let lines = active.map { "• \($0.merchantName): \(IndianRupeeFormatter.formatPaise($0.amountPaise)) (\($0.frequency.displayName.lowercased()))" }.joined(separator: "\n")
            return QueryAnswer(
                question: question,
                answerText: "You have \(active.count) active subscription\(active.count == 1 ? "" : "s") totaling ~\(IndianRupeeFormatter.formatPaise(monthlyTotal))/month:\n\(lines)",
                matchedAmountPaise: monthlyTotal,
                matchedCount: active.count,
                followUpPrompts: ["Any money leaks?", "Future balance forecast"]
            )
        }

        // Money leaks
        if q.contains("leak") || q.contains("small spend") || q.contains("habit") {
            let nowMs = clockProvider.nowMillis()
            let last30 = transactions.filter { $0.occurredAtEpochMs >= nowMs - 30 * 86_400_000 }
            let leaks = MoneyLeakDetector.detect(transactions: last30)
            if leaks.isEmpty {
                return QueryAnswer(question: question, answerText: "No frequent small money leaks (3+ spends under ₹500) in the last 30 days. Nice discipline!", matchedAmountPaise: 0, matchedCount: 0, followUpPrompts: defaultStarterPrompts())
            }
            let top = Array(leaks.prefix(3))
            let lines = top.map { "• \($0.merchantName): \($0.countInPeriod)x (\(IndianRupeeFormatter.formatPaise($0.totalInPeriodPaise)) in 30d, ~\(IndianRupeeFormatter.formatPaise($0.projected365DayPaise))/yr)" }.joined(separator: "\n")
            return QueryAnswer(
                question: question,
                answerText: "Top frequent small spends in the last 30 days:\n\(lines)",
                matchedAmountPaise: top.reduce(0) { $0 + $1.projected365DayPaise },
                matchedCount: top.count,
                followUpPrompts: ["Top category this month?", "What is my Safe to Spend today?"]
            )
        }

        // Safe to spend
        if q.contains("safe to spend") || q.contains("daily limit") || q.contains("can i spend") || q.contains("budget") {
            guard let budget = monthlyBudgetPaise, budget > 0 else {
                return QueryAnswer(question: question, answerText: "No monthly budget set yet. Set one in the Budgets tab to unlock daily Safe to Spend.", matchedAmountPaise: 0, matchedCount: 0, followUpPrompts: ["Show my monthly summary"])
            }
            let res = SafeToSpendCalculator(clockProvider: clockProvider).calculateForCurrentMonth(monthlyBudgetPaise: budget, transactions: transactions, asOfDate: today)
            let msg: String
            if res.overspentPaise > 0 {
                msg = "You are over your \(IndianRupeeFormatter.formatPaise(budget)) monthly budget by \(IndianRupeeFormatter.formatPaise(res.overspentPaise)) (\(res.remainingDays) days left). Today's remaining limit is ₹0."
            } else if res.overspentTodayPaise > 0 {
                msg = "You've spent \(IndianRupeeFormatter.formatPaise(res.spentTodayPaise)) today against today's \(IndianRupeeFormatter.formatPaise(res.todayBudgetPaise)) limit. ₹0 left today, \(IndianRupeeFormatter.formatPaise(res.remainingBudgetPaise)) left for the month."
            } else {
                msg = "You can safely spend \(IndianRupeeFormatter.formatPaise(res.remainingTodayPaise)) left today (limit: \(IndianRupeeFormatter.formatPaise(res.todayBudgetPaise)), spent today: \(IndianRupeeFormatter.formatPaise(res.spentTodayPaise))). Monthly remaining: \(IndianRupeeFormatter.formatPaise(res.remainingBudgetPaise)) across \(res.remainingDays) days."
            }
            return QueryAnswer(question: question, answerText: msg, matchedAmountPaise: res.remainingTodayPaise, matchedCount: res.remainingDays, followUpPrompts: ["How much did I spend today?", "Where did most of my money go?"])
        }

        // Summary
        if q.contains("summary") || q.contains("overview") || q.contains("savings rate") || q.contains("cashflow") {
            let analytics = AnalyticsCalculator.computePeriodAnalytics(transactions: scopedTxs, categories: categories)
            let topLine = analytics.categoryBreakdown.first.map { "\n• Top category: \($0.categoryName) (\(IndianRupeeFormatter.formatPaise($0.amountPaise)))" } ?? ""
            return QueryAnswer(
                question: question,
                answerText: "Summary \(periodLabel):\n• Money received: \(IndianRupeeFormatter.formatPaise(analytics.totalIncomePaise))\n• Money spent: \(IndianRupeeFormatter.formatPaise(analytics.totalExpensePaise))\n• Savings rate: \(Int(analytics.savingsRatePercent.rounded()))%\(topLine)",
                matchedAmountPaise: analytics.totalExpensePaise,
                matchedCount: analytics.transactionCount,
                followUpPrompts: ["What is my Safe to Spend today?", "What is my current balance?"]
            )
        }

        // Top category
        if q.contains("top category") || q.contains("where did") || q.contains("most") || q.contains("breakdown") {
            let analytics = AnalyticsCalculator.computePeriodAnalytics(transactions: scopedTxs, categories: categories)
            guard let top = analytics.categoryBreakdown.first else {
                return QueryAnswer(question: question, answerText: "No expenses found \(periodLabel).", matchedAmountPaise: 0, matchedCount: 0, followUpPrompts: defaultStarterPrompts())
            }
            let lines = analytics.categoryBreakdown.prefix(3).map { "• \($0.categoryName): \(IndianRupeeFormatter.formatPaise($0.amountPaise)) (\(Int($0.percentage.rounded()))%)" }.joined(separator: "\n")
            return QueryAnswer(
                question: question,
                answerText: "Your top category \(periodLabel) is \(top.categoryName) at \(IndianRupeeFormatter.formatPaise(top.amountPaise)):\n\(lines)",
                matchedAmountPaise: top.amountPaise,
                matchedCount: top.transactionCount,
                followUpPrompts: ["Any money leaks?", "Show my monthly summary"]
            )
        }

        // OutflowCategory match
        if let matchedCat = categories.first(where: { cat in
            let nameLower = cat.name.lowercased()
            return q.contains(nameLower) || nameLower.split(separator: " ").contains(where: { $0.count >= 4 && q.contains($0) })
        }) {
            let catTxs = scopedTxs.filter { AnalyticsCalculator.isEligibleExpense($0) && $0.categoryId == matchedCat.id }
            let total = catTxs.reduce(0) { $0 + $1.amountPaise }
            return QueryAnswer(
                question: question,
                answerText: "You spent \(IndianRupeeFormatter.formatPaise(total)) on \(matchedCat.name) across \(catTxs.count) transaction\(catTxs.count == 1 ? "" : "s") \(periodLabel).",
                matchedAmountPaise: total,
                matchedCount: catTxs.count,
                followUpPrompts: ["Where did most of my money go?", "What is my Safe to Spend today?"]
            )
        }

        // Income
        if q.contains("income") || q.contains("salary") || q.contains("received") || q.contains("earned") {
            let incomeTxs = scopedTxs.filter { AnalyticsCalculator.isEligibleIncome($0) }
            let total = AnalyticsCalculator.totalIncomePaise(scopedTxs)
            return QueryAnswer(
                question: question,
                answerText: "Your total income \(periodLabel) is \(IndianRupeeFormatter.formatPaise(total)) across \(incomeTxs.count) credit\(incomeTxs.count == 1 ? "" : "s").",
                matchedAmountPaise: total,
                matchedCount: incomeTxs.count,
                followUpPrompts: ["Show my monthly summary", "What is my current balance?"]
            )
        }

        // Generic spend or fallback
        let totalSpend = AnalyticsCalculator.netExpensesPaise(scopedTxs)
        let expenseCount = scopedTxs.filter { AnalyticsCalculator.isEligibleExpense($0) }.count
        if hasExplicitTimeframe || q.contains("spend") || q.contains("spent") || q.contains("expense") || q.contains("how much") {
            return QueryAnswer(
                question: question,
                answerText: "You spent \(IndianRupeeFormatter.formatPaise(totalSpend)) across \(expenseCount) transaction\(expenseCount == 1 ? "" : "s") \(periodLabel).",
                matchedAmountPaise: totalSpend,
                matchedCount: expenseCount,
                followUpPrompts: ["Where did most of my money go?", "What is my Safe to Spend today?"]
            )
        }

        let totalIncome = AnalyticsCalculator.totalIncomePaise(scopedTxs)
        return QueryAnswer(
            question: question,
            answerText: "I work 100% locally on your iPhone. This month you've spent \(IndianRupeeFormatter.formatPaise(totalSpend)) and received \(IndianRupeeFormatter.formatPaise(totalIncome)). Try asking about a category, Safe to Spend, balance, or subscriptions!",
            followUpPrompts: defaultStarterPrompts()
        )
    }

    private func scopeByTimeframe(q: String, transactions: [OutflowTransaction], today: LocalDay, tz: TimeZone) -> ([OutflowTransaction], String, Bool) {
        if q.contains("today") {
            let txs = transactions.filter { LocalDay.from(epochMs: $0.occurredAtEpochMs, timeZone: tz) == today }
            return (txs, "today", true)
        }
        if q.contains("yesterday") {
            let yday = today.addingDays(-1)
            let txs = transactions.filter { LocalDay.from(epochMs: $0.occurredAtEpochMs, timeZone: tz) == yday }
            return (txs, "yesterday", true)
        }
        if q.contains("this week") || q.contains("last 7 days") {
            let start = today.addingDays(-6)
            let txs = transactions.filter { LocalDay.from(epochMs: $0.occurredAtEpochMs, timeZone: tz) >= start }
            return (txs, "in the last 7 days", true)
        }
        if q.contains("last month") {
            let prevMonth = today.month == 1 ? 12 : today.month - 1
            let prevYear = today.month == 1 ? today.year - 1 : today.year
            let txs = transactions.filter {
                let d = LocalDay.from(epochMs: $0.occurredAtEpochMs, timeZone: tz)
                return d.year == prevYear && d.month == prevMonth
            }
            return (txs, "last month", true)
        }
        if q.contains("all time") {
            return (transactions, "all time", true)
        }
        let monthTxs = transactions.filter {
            let d = LocalDay.from(epochMs: $0.occurredAtEpochMs, timeZone: tz)
            return d.year == today.year && d.month == today.month
        }
        return (monthTxs, "this month", q.contains("this month"))
    }
}
