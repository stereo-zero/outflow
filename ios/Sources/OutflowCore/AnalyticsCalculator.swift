import Foundation

public struct DailySpendPoint: Equatable, Sendable {
    public let date: LocalDay
    public let expensePaise: Int64
    public let incomePaise: Int64

    public init(date: LocalDay, expensePaise: Int64, incomePaise: Int64 = 0) {
        self.date = date
        self.expensePaise = expensePaise
        self.incomePaise = incomePaise
    }
}

public struct CategorySlice: Identifiable, Equatable, Sendable {
    public var id: String { categoryId }
    public let categoryId: String
    public let categoryName: String
    public let colorHex: String
    public let amountPaise: Int64
    public let percentage: Double
    public let transactionCount: Int
}

public struct PeriodAnalytics: Equatable, Sendable {
    public let totalIncomePaise: Int64
    public let totalExpensePaise: Int64
    public let netSavingsPaise: Int64
    public let savingsRatePercent: Double
    public let expenseChangePercent: Double?
    public let transactionCount: Int
    public let categoryBreakdown: [CategorySlice]
    public let averageDailySpendPaise: Int64

    public init(
        totalIncomePaise: Int64 = 0,
        totalExpensePaise: Int64 = 0,
        netSavingsPaise: Int64 = 0,
        savingsRatePercent: Double = 0,
        expenseChangePercent: Double? = nil,
        transactionCount: Int = 0,
        categoryBreakdown: [CategorySlice] = [],
        averageDailySpendPaise: Int64 = 0
    ) {
        self.totalIncomePaise = totalIncomePaise
        self.totalExpensePaise = totalExpensePaise
        self.netSavingsPaise = netSavingsPaise
        self.savingsRatePercent = savingsRatePercent
        self.expenseChangePercent = expenseChangePercent
        self.transactionCount = transactionCount
        self.categoryBreakdown = categoryBreakdown
        self.averageDailySpendPaise = averageDailySpendPaise
    }
}

public struct HeatmapDay: Identifiable, Equatable, Sendable {
    public var id: Int { date.day }
    public let date: LocalDay
    public let spendPaise: Int64
    public let intensityLevel: Int
}

public struct AccountSummary: Equatable, Sendable {
    public let accountId: String
    public let displayName: String
    public let computedBalancePaise: Int64
    public let reportedBalancePaise: Int64?
    public let effectiveBalancePaise: Int64
    public let balanceSource: BalanceSource
    public let periodIncomePaise: Int64
    public let periodExpensePaise: Int64
}

public enum AnalyticsCalculator {

    public static func isActiveTransaction(_ tx: OutflowTransaction) -> Bool {
        tx.transactionStatus == .completed && tx.verificationStatus != .needsReview
    }

    public static func isEligibleExpense(_ tx: OutflowTransaction) -> Bool {
        isActiveTransaction(tx) && tx.direction == .expense
    }

    public static func isEligibleIncome(_ tx: OutflowTransaction) -> Bool {
        isActiveTransaction(tx) && tx.direction == .income
    }

    public static func netExpensesPaise(_ transactions: [OutflowTransaction]) -> Int64 {
        transactions.reduce(0) { acc, tx in
            isEligibleExpense(tx) ? acc + tx.amountPaise : acc
        }
    }

    public static func totalIncomePaise(_ transactions: [OutflowTransaction]) -> Int64 {
        transactions.reduce(0) { acc, tx in
            isEligibleIncome(tx) ? acc + tx.amountPaise : acc
        }
    }

    public static func computeSavingsRate(incomePaise: Int64, expensePaise: Int64) -> Double {
        guard incomePaise > 0 else { return 0.0 }
        return (Double(incomePaise - expensePaise) / Double(incomePaise)) * 100.0
    }

    public static func computePeriodAnalytics(
        transactions: [OutflowTransaction],
        categories: [OutflowCategory] = DefaultCategories.all,
        previousPeriodTransactions: [OutflowTransaction] = [],
        periodDays: Int = 30
    ) -> PeriodAnalytics {
        let totalIncome = totalIncomePaise(transactions)
        let totalExpense = netExpensesPaise(transactions)
        let netSavings = totalIncome - totalExpense
        let savingsRate = computeSavingsRate(incomePaise: totalIncome, expensePaise: totalExpense)

        let prevExpense = netExpensesPaise(previousPeriodTransactions)
        let expenseChangePercent: Double? = prevExpense <= 0 ? nil : (Double(totalExpense - prevExpense) / Double(prevExpense)) * 100.0

        let categoryMap = Dictionary(uniqueKeysWithValues: categories.map { ($0.id, $0) })
        var expenseByCategory: [String: Int64] = [:]
        var countByCategory: [String: Int] = [:]

        for tx in transactions where isEligibleExpense(tx) {
            expenseByCategory[tx.categoryId, default: 0] += tx.amountPaise
            countByCategory[tx.categoryId, default: 0] += 1
        }

        let categoryTotal = max(0, expenseByCategory.values.reduce(0, +))
        let slices = expenseByCategory
            .filter { $0.value > 0 }
            .sorted { $0.value > $1.value }
            .map { (catId, amount) in
                let cat = categoryMap[catId]
                return CategorySlice(
                    categoryId: catId,
                    categoryName: cat?.name ?? "Others",
                    colorHex: cat?.colorHex ?? "#F76FA9",
                    amountPaise: amount,
                    percentage: categoryTotal > 0 ? (Double(amount) / Double(categoryTotal)) * 100.0 : 0.0,
                    transactionCount: countByCategory[catId] ?? 0
                )
            }

        let safeDays = Int64(max(1, periodDays))
        let activeCount = transactions.filter { isEligibleExpense($0) || isEligibleIncome($0) }.count

        return PeriodAnalytics(
            totalIncomePaise: totalIncome,
            totalExpensePaise: totalExpense,
            netSavingsPaise: netSavings,
            savingsRatePercent: savingsRate,
            expenseChangePercent: expenseChangePercent,
            transactionCount: activeCount,
            categoryBreakdown: slices,
            averageDailySpendPaise: totalExpense / safeDays
        )
    }

    public static func computeDailyBars(
        transactions: [OutflowTransaction],
        startDate: LocalDay,
        endDate: LocalDay,
        timeZone: TimeZone = .current
    ) -> [DailySpendPoint] {
        guard startDate <= endDate else { return [] }
        let grouped = Dictionary(grouping: transactions) { tx in
            LocalDay.from(epochMs: tx.occurredAtEpochMs, timeZone: timeZone)
        }
        var result: [DailySpendPoint] = []
        var current = startDate
        while current <= endDate {
            let dayTxs = grouped[current] ?? []
            result.append(
                DailySpendPoint(
                    date: current,
                    expensePaise: netExpensesPaise(dayTxs),
                    incomePaise: totalIncomePaise(dayTxs)
                )
            )
            current = current.addingDays(1)
        }
        return result
    }

    public static func computeHeatmap(
        transactions: [OutflowTransaction],
        year: Int,
        month: Int,
        timeZone: TimeZone = .current
    ) -> [HeatmapDay] {
        let first = LocalDay(year: year, month: month, day: 1)
        let last = LocalDay(year: year, month: month, day: first.daysInMonth())
        let bars = computeDailyBars(transactions: transactions, startDate: first, endDate: last, timeZone: timeZone)
        let maxSpend = bars.map(\.expensePaise).max() ?? 0
        return bars.map { bar in
            let level: Int
            if bar.expensePaise <= 0 || maxSpend <= 0 {
                level = 0
            } else {
                let ratio = Double(bar.expensePaise) / Double(maxSpend)
                if ratio <= 0.25 { level = 1 }
                else if ratio <= 0.50 { level = 2 }
                else if ratio <= 0.75 { level = 3 }
                else { level = 4 }
            }
            return HeatmapDay(date: bar.date, spendPaise: bar.expensePaise, intensityLevel: level)
        }
    }

    public static func computeAccountSummary(
        account: Account,
        transactions: [OutflowTransaction]
    ) -> AccountSummary {
        let accountTxs = transactions.filter { $0.accountId == account.id && isActiveTransaction($0) }
        var delta: Int64 = 0
        var periodIncome: Int64 = 0
        var periodExpense: Int64 = 0

        for tx in accountTxs {
            if tx.occurredAtEpochMs >= account.openingBalanceAtEpochMs {
                delta += tx.direction == .income ? tx.amountPaise : -tx.amountPaise
            }
            if isEligibleIncome(tx) { periodIncome += tx.amountPaise }
            if isEligibleExpense(tx) { periodExpense += tx.amountPaise }
        }

        let computedBalance = account.openingBalancePaise + delta
        let latestTxReported = accountTxs
            .filter { $0.reportedBalancePaise != nil }
            .max(by: { $0.occurredAtEpochMs < $1.occurredAtEpochMs })

        let anchorReportedBalance: Int64?
        let anchorReportedAtMs: Int64
        if let latest = latestTxReported,
           (account.reportedBalanceAtEpochMs == nil || latest.occurredAtEpochMs >= (account.reportedBalanceAtEpochMs ?? 0)) {
            anchorReportedBalance = latest.reportedBalancePaise
            anchorReportedAtMs = latest.occurredAtEpochMs
        } else if let rep = account.reportedBalancePaise {
            anchorReportedBalance = rep
            anchorReportedAtMs = account.reportedBalanceAtEpochMs ?? 0
        } else {
            anchorReportedBalance = nil
            anchorReportedAtMs = 0
        }

        let postAnchorTxs = anchorReportedBalance != nil ? accountTxs.filter { $0.occurredAtEpochMs > anchorReportedAtMs } : []
        let postAnchorDelta: Int64 = postAnchorTxs.reduce(0) { acc, tx in
            acc + (tx.direction == .income ? tx.amountPaise : -tx.amountPaise)
        }

        let effectiveBalance = anchorReportedBalance != nil ? (anchorReportedBalance! + postAnchorDelta) : computedBalance
        let source: BalanceSource
        if anchorReportedBalance != nil && !postAnchorTxs.isEmpty {
            source = .estimated
        } else if anchorReportedBalance != nil {
            source = .reported
        } else if account.openingBalancePaise != 0 || !accountTxs.isEmpty {
            source = .calculated
        } else {
            source = .unknown
        }

        return AccountSummary(
            accountId: account.id,
            displayName: account.displayName,
            computedBalancePaise: computedBalance,
            reportedBalancePaise: anchorReportedBalance,
            effectiveBalancePaise: effectiveBalance,
            balanceSource: source,
            periodIncomePaise: periodIncome,
            periodExpensePaise: periodExpense
        )
    }
}
