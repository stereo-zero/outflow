import Foundation

public struct SafeToSpendCalculator: Sendable {
    private let clockProvider: ClockProvider

    public init(clockProvider: ClockProvider = SystemClockProvider()) {
        self.clockProvider = clockProvider
    }

    public func calculate(
        monthlyBudgetPaise: Int64,
        eligibleExpensesPaise: Int64,
        asOfDate: LocalDay? = nil,
        spentTodayPaise: Int64 = 0
    ) -> SafeToSpendResult {
        precondition(monthlyBudgetPaise >= 0, "monthlyBudgetPaise must be non-negative")
        precondition(eligibleExpensesPaise >= 0, "eligibleExpensesPaise must be non-negative")
        precondition(spentTodayPaise >= 0, "spentTodayPaise must be non-negative")

        let date = asOfDate ?? clockProvider.today()
        let daysInMonth = date.daysInMonth()
        let remainingDays = max(1, daysInMonth - date.day + 1)
        let remainingBudgetPaise = monthlyBudgetPaise - eligibleExpensesPaise
        let overspentPaise: Int64 = remainingBudgetPaise < 0 ? -remainingBudgetPaise : 0
        let dailyAllowancePaise: Int64 = remainingBudgetPaise <= 0 ? 0 : remainingBudgetPaise / Int64(remainingDays)

        // Start-of-day daily limit = remaining budget BEFORE today divided by remaining days (including today).
        // Spending today deducts 1:1 from today's limit so hitting today's limit brings remainingTodayPaise to ₹0.
        let spentBeforeTodayPaise = max(0, eligibleExpensesPaise - spentTodayPaise)
        let remainingAtStartOfDayPaise = monthlyBudgetPaise - spentBeforeTodayPaise
        let todayBudgetPaise: Int64 = remainingAtStartOfDayPaise <= 0 ? 0 : remainingAtStartOfDayPaise / Int64(remainingDays)
        let remainingTodayPaise: Int64 = remainingBudgetPaise <= 0 ? 0 : max(0, todayBudgetPaise - spentTodayPaise)
        let overspentTodayPaise: Int64 = max(0, spentTodayPaise - todayBudgetPaise)

        let utilizationPercent: Int
        if monthlyBudgetPaise == 0 {
            utilizationPercent = eligibleExpensesPaise > 0 ? 100 : 0
        } else {
            utilizationPercent = max(0, Int((eligibleExpensesPaise * 100) / monthlyBudgetPaise))
        }

        return SafeToSpendResult(
            monthlyBudgetPaise: monthlyBudgetPaise,
            eligibleExpensesPaise: eligibleExpensesPaise,
            remainingBudgetPaise: remainingBudgetPaise,
            remainingDays: remainingDays,
            dailyAllowancePaise: dailyAllowancePaise,
            overspentPaise: overspentPaise,
            utilizationPercent: utilizationPercent,
            spentTodayPaise: spentTodayPaise,
            todayBudgetPaise: todayBudgetPaise,
            remainingTodayPaise: remainingTodayPaise,
            overspentTodayPaise: overspentTodayPaise
        )
    }

    public func calculateForCurrentMonth(
        monthlyBudgetPaise: Int64,
        transactions: [OutflowTransaction],
        asOfDate: LocalDay? = nil
    ) -> SafeToSpendResult {
        let tz = clockProvider.timeZone()
        let date = asOfDate ?? clockProvider.today()
        let monthTransactions = transactions.filter { tx in
            let d = LocalDay.from(epochMs: tx.occurredAtEpochMs, timeZone: tz)
            return d.year == date.year && d.month == date.month
        }
        let todayTransactions = monthTransactions.filter { tx in
            LocalDay.from(epochMs: tx.occurredAtEpochMs, timeZone: tz) == date
        }
        let eligibleExpensesPaise = AnalyticsCalculator.netExpensesPaise(monthTransactions)
        let spentTodayPaise = AnalyticsCalculator.netExpensesPaise(todayTransactions)
        return calculate(
            monthlyBudgetPaise: monthlyBudgetPaise,
            eligibleExpensesPaise: eligibleExpensesPaise,
            asOfDate: date,
            spentTodayPaise: spentTodayPaise
        )
    }
}
