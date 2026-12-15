import Foundation

// MARK: - Enums (1:1 parity with Android DomainModels.kt & export-v1.schema.json)

public enum TransactionDirection: String, Codable, CaseIterable, Sendable {
    case expense = "EXPENSE"
    case income = "INCOME"
}

public enum TransactionType: String, Codable, CaseIterable, Sendable {
    case standard = "STANDARD"
    case internalTransfer = "INTERNAL_TRANSFER"
    case refund = "REFUND"
    case reversal = "REVERSAL"
    case cashback = "CASHBACK"
    case atmWithdrawal = "ATM_WITHDRAWAL"
    case cashDeposit = "CASH_DEPOSIT"
    case creditCardRepayment = "CREDIT_CARD_REPAYMENT"
    case fee = "FEE"
}

public enum PaymentMethod: String, Codable, CaseIterable, Sendable {
    case upi = "UPI"
    case imps = "IMPS"
    case neft = "NEFT"
    case rtgs = "RTGS"
    case debitCard = "DEBIT_CARD"
    case creditCard = "CREDIT_CARD"
    case atm = "ATM"
    case netBanking = "NET_BANKING"
    case cash = "CASH"
    case wallet = "WALLET"
    case other = "OTHER"

    public var displayName: String {
        switch self {
        case .upi: return "UPI"
        case .imps: return "IMPS"
        case .neft: return "NEFT"
        case .rtgs: return "RTGS"
        case .debitCard: return "Debit Card"
        case .creditCard: return "Credit Card"
        case .atm: return "ATM"
        case .netBanking: return "Net Banking"
        case .cash: return "Cash"
        case .wallet: return "Wallet"
        case .other: return "Other"
        }
    }
}

public enum VerificationStatus: String, Codable, CaseIterable, Sendable {
    case verified = "VERIFIED"
    case autoDetected = "AUTO_DETECTED"
    case needsReview = "NEEDS_REVIEW"
    case userCorrected = "USER_CORRECTED"
}

public enum TransactionStatus: String, Codable, CaseIterable, Sendable {
    case completed = "COMPLETED"
    case pending = "PENDING"
    case failed = "FAILED"
    case reversed = "REVERSED"
}

public enum ExpenseReflection: String, Codable, CaseIterable, Sendable {
    case essential = "ESSENTIAL"
    case optional = "OPTIONAL"
    case unnecessary = "UNNECESSARY"
    case regretted = "REGRETTED"

    public var displayName: String {
        rawValue.capitalized
    }
}

public enum AccountType: String, Codable, CaseIterable, Sendable {
    case savings = "SAVINGS"
    case current = "CURRENT"
    case cash = "CASH"
    case wallet = "WALLET"
    case creditCard = "CREDIT_CARD"
    case other = "OTHER"

    public var displayName: String {
        switch self {
        case .savings: return "Savings"
        case .current: return "Current"
        case .cash: return "Cash"
        case .wallet: return "Wallet"
        case .creditCard: return "Credit Card"
        case .other: return "Other"
        }
    }
}

public enum CategoryType: String, Codable, CaseIterable, Sendable {
    case expense = "EXPENSE"
    case income = "INCOME"
}

public enum SourceType: String, Codable, CaseIterable, Sendable {
    case bankSms = "BANK_SMS"
    case paymentNotification = "PAYMENT_NOTIFICATION"
    case historicalSms = "HISTORICAL_SMS"
    case manual = "MANUAL"
    case `import` = "IMPORT"
}

public enum SubscriptionFrequency: String, Codable, CaseIterable, Sendable {
    case weekly = "WEEKLY"
    case monthly = "MONTHLY"
    case quarterly = "QUARTERLY"
    case yearly = "YEARLY"

    public var displayName: String {
        rawValue.capitalized
    }
}

public enum ConfirmationStatus: String, Codable, CaseIterable, Sendable {
    case detected = "DETECTED"
    case confirmed = "CONFIRMED"
    case ignored = "IGNORED"
}

public enum BalanceSource: String, Codable, CaseIterable, Sendable {
    case reported = "REPORTED"
    case calculated = "CALCULATED"
    case estimated = "ESTIMATED"
    case unknown = "UNKNOWN"
}

// MARK: - Core Domain Entities (Exact Int64 paise everywhere)

public struct OutflowTransaction: Codable, Identifiable, Equatable, Sendable {
    public var id: String
    public var amountPaise: Int64
    public var direction: TransactionDirection
    public var transactionType: TransactionType
    public var merchantName: String
    public var normalizedMerchant: String
    public var categoryId: String
    public var accountId: String
    public var paymentMethod: PaymentMethod
    public var occurredAtEpochMs: Int64
    public var referenceNumber: String?
    public var reportedBalancePaise: Int64?
    public var notes: String
    public var verificationStatus: VerificationStatus
    public var transactionStatus: TransactionStatus
    public var reflection: ExpenseReflection?
    public var linkedTransactionId: String?
    public var createdAtEpochMs: Int64
    public var updatedAtEpochMs: Int64
    public var userModified: Bool

    public init(
        id: String = UUID().uuidString,
        amountPaise: Int64,
        direction: TransactionDirection,
        transactionType: TransactionType = .standard,
        merchantName: String,
        normalizedMerchant: String,
        categoryId: String,
        accountId: String,
        paymentMethod: PaymentMethod = .upi,
        occurredAtEpochMs: Int64,
        referenceNumber: String? = nil,
        reportedBalancePaise: Int64? = nil,
        notes: String = "",
        verificationStatus: VerificationStatus = .verified,
        transactionStatus: TransactionStatus = .completed,
        reflection: ExpenseReflection? = nil,
        linkedTransactionId: String? = nil,
        createdAtEpochMs: Int64? = nil,
        updatedAtEpochMs: Int64? = nil,
        userModified: Bool = false
    ) {
        precondition(amountPaise >= 0, "amountPaise must be non-negative")
        self.id = id
        self.amountPaise = amountPaise
        self.direction = direction
        self.transactionType = transactionType
        self.merchantName = merchantName
        self.normalizedMerchant = normalizedMerchant
        self.categoryId = categoryId
        self.accountId = accountId
        self.paymentMethod = paymentMethod
        self.occurredAtEpochMs = occurredAtEpochMs
        self.referenceNumber = referenceNumber
        self.reportedBalancePaise = reportedBalancePaise
        self.notes = notes
        self.verificationStatus = verificationStatus
        self.transactionStatus = transactionStatus
        self.reflection = reflection
        self.linkedTransactionId = linkedTransactionId
        self.createdAtEpochMs = createdAtEpochMs ?? occurredAtEpochMs
        self.updatedAtEpochMs = updatedAtEpochMs ?? occurredAtEpochMs
        self.userModified = userModified
    }
}

public struct Account: Codable, Identifiable, Equatable, Sendable {
    public var id: String
    public var displayName: String
    public var bankName: String
    public var maskedAccountNumber: String
    public var accountType: AccountType
    public var openingBalancePaise: Int64
    public var openingBalanceAtEpochMs: Int64
    public var reportedBalancePaise: Int64?
    public var reportedBalanceAtEpochMs: Int64?
    public var currencyCode: String
    public var colorHex: String
    public var iconKey: String
    public var includedInTotals: Bool
    public var isArchived: Bool

    public init(
        id: String = UUID().uuidString,
        displayName: String,
        bankName: String = "",
        maskedAccountNumber: String = "",
        accountType: AccountType = .savings,
        openingBalancePaise: Int64 = 0,
        openingBalanceAtEpochMs: Int64 = 0,
        reportedBalancePaise: Int64? = nil,
        reportedBalanceAtEpochMs: Int64? = nil,
        currencyCode: String = "INR",
        colorHex: String = "#FF710D",
        iconKey: String = "account_balance",
        includedInTotals: Bool = true,
        isArchived: Bool = false
    ) {
        self.id = id
        self.displayName = displayName
        self.bankName = bankName
        self.maskedAccountNumber = maskedAccountNumber
        self.accountType = accountType
        self.openingBalancePaise = openingBalancePaise
        self.openingBalanceAtEpochMs = openingBalanceAtEpochMs
        self.reportedBalancePaise = reportedBalancePaise
        self.reportedBalanceAtEpochMs = reportedBalanceAtEpochMs
        self.currencyCode = currencyCode
        self.colorHex = colorHex
        self.iconKey = iconKey
        self.includedInTotals = includedInTotals
        self.isArchived = isArchived
    }
}

public struct OutflowCategory: Codable, Identifiable, Equatable, Sendable {
    public var id: String
    public var name: String
    public var categoryType: CategoryType
    public var iconKey: String
    public var colorHex: String
    public var isCustom: Bool
    public var isArchived: Bool

    public init(
        id: String,
        name: String,
        categoryType: CategoryType,
        iconKey: String,
        colorHex: String,
        isCustom: Bool = false,
        isArchived: Bool = false
    ) {
        self.id = id
        self.name = name
        self.categoryType = categoryType
        self.iconKey = iconKey
        self.colorHex = colorHex
        self.isCustom = isCustom
        self.isArchived = isArchived
    }
}

public struct Budget: Codable, Identifiable, Equatable, Sendable {
    public var id: String
    public var categoryId: String?
    public var periodStartEpochMs: Int64
    public var periodEndEpochMs: Int64
    public var limitPaise: Int64
    public var rolloverEnabled: Bool
    public var createdAtEpochMs: Int64
    public var updatedAtEpochMs: Int64

    public init(
        id: String,
        categoryId: String?,
        periodStartEpochMs: Int64,
        periodEndEpochMs: Int64,
        limitPaise: Int64,
        rolloverEnabled: Bool = false,
        createdAtEpochMs: Int64 = 0,
        updatedAtEpochMs: Int64 = 0
    ) {
        self.id = id
        self.categoryId = categoryId
        self.periodStartEpochMs = periodStartEpochMs
        self.periodEndEpochMs = periodEndEpochMs
        self.limitPaise = limitPaise
        self.rolloverEnabled = rolloverEnabled
        self.createdAtEpochMs = createdAtEpochMs
        self.updatedAtEpochMs = updatedAtEpochMs
    }
}

public struct TransactionSource: Codable, Identifiable, Equatable, Sendable {
    public var id: String
    public var transactionId: String
    public var sourceType: SourceType
    public var sourceIdentifier: String
    public var sourceEventFingerprint: String
    public var receivedAtEpochMs: Int64
    public var extractionConfidence: Double
    public var parserVersion: String

    public init(
        id: String = UUID().uuidString,
        transactionId: String,
        sourceType: SourceType,
        sourceIdentifier: String,
        sourceEventFingerprint: String,
        receivedAtEpochMs: Int64,
        extractionConfidence: Double,
        parserVersion: String = "1.0.0"
    ) {
        self.id = id
        self.transactionId = transactionId
        self.sourceType = sourceType
        self.sourceIdentifier = sourceIdentifier
        self.sourceEventFingerprint = sourceEventFingerprint
        self.receivedAtEpochMs = receivedAtEpochMs
        self.extractionConfidence = extractionConfidence
        self.parserVersion = parserVersion
    }
}

public struct MerchantRule: Codable, Identifiable, Equatable, Sendable {
    public var id: String
    public var merchantPattern: String
    public var normalizedMerchant: String
    public var categoryId: String
    public var priority: Int
    public var createdAtEpochMs: Int64

    public init(
        id: String = UUID().uuidString,
        merchantPattern: String,
        normalizedMerchant: String,
        categoryId: String,
        priority: Int = 100,
        createdAtEpochMs: Int64 = 0
    ) {
        self.id = id
        self.merchantPattern = merchantPattern
        self.normalizedMerchant = normalizedMerchant
        self.categoryId = categoryId
        self.priority = priority
        self.createdAtEpochMs = createdAtEpochMs
    }
}

public struct Subscription: Codable, Identifiable, Equatable, Sendable {
    public var id: String
    public var merchantName: String
    public var amountPaise: Int64
    public var frequency: SubscriptionFrequency
    public var lastPaymentAtEpochMs: Int64
    public var nextExpectedPaymentAtEpochMs: Int64
    public var confirmationStatus: ConfirmationStatus
    public var isActive: Bool

    public init(
        id: String = UUID().uuidString,
        merchantName: String,
        amountPaise: Int64,
        frequency: SubscriptionFrequency,
        lastPaymentAtEpochMs: Int64,
        nextExpectedPaymentAtEpochMs: Int64,
        confirmationStatus: ConfirmationStatus = .detected,
        isActive: Bool = true
    ) {
        self.id = id
        self.merchantName = merchantName
        self.amountPaise = amountPaise
        self.frequency = frequency
        self.lastPaymentAtEpochMs = lastPaymentAtEpochMs
        self.nextExpectedPaymentAtEpochMs = nextExpectedPaymentAtEpochMs
        self.confirmationStatus = confirmationStatus
        self.isActive = isActive
    }
}

public struct SavingsGoal: Codable, Identifiable, Equatable, Sendable {
    public var id: String
    public var name: String
    public var targetPaise: Int64
    public var allocatedPaise: Int64
    public var targetDateIso: String?
    public var iconKey: String
    public var colorHex: String

    public init(
        id: String = UUID().uuidString,
        name: String,
        targetPaise: Int64,
        allocatedPaise: Int64 = 0,
        targetDateIso: String? = nil,
        iconKey: String = "savings",
        colorHex: String = "#FF710D"
    ) {
        self.id = id
        self.name = name
        self.targetPaise = targetPaise
        self.allocatedPaise = allocatedPaise
        self.targetDateIso = targetDateIso
        self.iconKey = iconKey
        self.colorHex = colorHex
    }
}

public struct DuplicateCandidate: Codable, Identifiable, Equatable, Sendable {
    public var id: String
    public var primaryTransactionId: String
    public var candidateTransactionId: String
    public var confidenceScore: Double
    public var reason: String
    public var createdAtEpochMs: Int64
    public var resolved: Bool

    public init(
        id: String = UUID().uuidString,
        primaryTransactionId: String,
        candidateTransactionId: String,
        confidenceScore: Double,
        reason: String,
        createdAtEpochMs: Int64,
        resolved: Bool = false
    ) {
        self.id = id
        self.primaryTransactionId = primaryTransactionId
        self.candidateTransactionId = candidateTransactionId
        self.confidenceScore = confidenceScore
        self.reason = reason
        self.createdAtEpochMs = createdAtEpochMs
        self.resolved = resolved
    }
}

public struct SafeToSpendResult: Equatable, Sendable {
    public let monthlyBudgetPaise: Int64
    public let eligibleExpensesPaise: Int64
    public let remainingBudgetPaise: Int64
    public let remainingDays: Int
    public let dailyAllowancePaise: Int64
    public let overspentPaise: Int64
    public let utilizationPercent: Int
    public let spentTodayPaise: Int64
    public let todayBudgetPaise: Int64
    public let remainingTodayPaise: Int64
    public let overspentTodayPaise: Int64

    public init(
        monthlyBudgetPaise: Int64,
        eligibleExpensesPaise: Int64,
        remainingBudgetPaise: Int64,
        remainingDays: Int,
        dailyAllowancePaise: Int64,
        overspentPaise: Int64,
        utilizationPercent: Int,
        spentTodayPaise: Int64 = 0,
        todayBudgetPaise: Int64? = nil,
        remainingTodayPaise: Int64? = nil,
        overspentTodayPaise: Int64 = 0
    ) {
        self.monthlyBudgetPaise = monthlyBudgetPaise
        self.eligibleExpensesPaise = eligibleExpensesPaise
        self.remainingBudgetPaise = remainingBudgetPaise
        self.remainingDays = remainingDays
        self.dailyAllowancePaise = dailyAllowancePaise
        self.overspentPaise = overspentPaise
        self.utilizationPercent = utilizationPercent
        self.spentTodayPaise = spentTodayPaise
        self.todayBudgetPaise = todayBudgetPaise ?? dailyAllowancePaise
        self.remainingTodayPaise = remainingTodayPaise ?? dailyAllowancePaise
        self.overspentTodayPaise = overspentTodayPaise
    }
}

// MARK: - Calendar & Clock Abstraction

public struct LocalDay: Hashable, Comparable, Sendable {
    public let year: Int
    public let month: Int
    public let day: Int

    public init(year: Int, month: Int, day: Int) {
        self.year = year
        self.month = month
        self.day = day
    }

    public static func < (lhs: LocalDay, rhs: LocalDay) -> Bool {
        if lhs.year != rhs.year { return lhs.year < rhs.year }
        if lhs.month != rhs.month { return lhs.month < rhs.month }
        return lhs.day < rhs.day
    }

    private static let utcCalendar: Calendar = {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = TimeZone(secondsFromGMT: 0) ?? .current
        return cal
    }()

    private static let currentCalendar: Calendar = {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = .current
        return cal
    }()

    public static func from(epochMs: Int64, timeZone: TimeZone = .current) -> LocalDay {
        let cal: Calendar
        if timeZone == .current {
            cal = currentCalendar
        } else if timeZone.secondsFromGMT() == 0 {
            cal = utcCalendar
        } else {
            var custom = Calendar(identifier: .gregorian)
            custom.timeZone = timeZone
            cal = custom
        }
        let date = Date(timeIntervalSince1970: Double(epochMs) / 1000.0)
        let comps = cal.dateComponents([.year, .month, .day], from: date)
        return LocalDay(year: comps.year ?? 1970, month: comps.month ?? 1, day: comps.day ?? 1)
    }

    public func daysInMonth() -> Int {
        let comps = DateComponents(year: year, month: month, day: 1)
        guard let date = Self.utcCalendar.date(from: comps),
              let range = Self.utcCalendar.range(of: .day, in: .month, for: date) else {
            return 30
        }
        return range.count
    }

    public func toDate(timeZone: TimeZone = .current) -> Date {
        let cal = (timeZone == .current) ? Self.currentCalendar : Self.utcCalendar
        return cal.date(from: DateComponents(year: year, month: month, day: day)) ?? Date()
    }

    public func addingDays(_ delta: Int) -> LocalDay {
        guard let base = Self.utcCalendar.date(from: DateComponents(year: year, month: month, day: day)),
              let next = Self.utcCalendar.date(byAdding: .day, value: delta, to: base) else {
            return self
        }
        let comps = Self.utcCalendar.dateComponents([.year, .month, .day], from: next)
        return LocalDay(year: comps.year ?? year, month: comps.month ?? month, day: comps.day ?? day)
    }

    public var monthStartEpochMs: Int64 {
        let date = Self.currentCalendar.date(from: DateComponents(year: year, month: month, day: 1)) ?? Date()
        return Int64(date.timeIntervalSince1970 * 1000.0)
    }

    public var monthEndEpochMs: Int64 {
        let date = Self.currentCalendar.date(from: DateComponents(year: year, month: month, day: daysInMonth(), hour: 23, minute: 59, second: 59)) ?? Date()
        return Int64(date.timeIntervalSince1970 * 1000.0)
    }
}

public protocol ClockProvider: Sendable {
    func nowMillis() -> Int64
    func today() -> LocalDay
    func timeZone() -> TimeZone
}

public struct SystemClockProvider: ClockProvider {
    private let tz: TimeZone
    public init(timeZone: TimeZone = .current) {
        self.tz = timeZone
    }
    public func nowMillis() -> Int64 {
        Int64(Date().timeIntervalSince1970 * 1000.0)
    }
    public func today() -> LocalDay {
        LocalDay.from(epochMs: nowMillis(), timeZone: tz)
    }
    public func timeZone() -> TimeZone { tz }
}

// MARK: - Default Categories & Baseline Accounts

public enum DefaultCategories {
    public static let defaultBankAccountId = "acc_primary_bank"
    public static let defaultCashAccountId = "acc_cash"

    public static let expenseCategories: [OutflowCategory] = [
        OutflowCategory(id: "cat_food", name: "Food & Dining", categoryType: .expense, iconKey: "restaurant", colorHex: "#FF710D"),
        OutflowCategory(id: "cat_transport", name: "Transport", categoryType: .expense, iconKey: "directions_car", colorHex: "#3085F5"),
        OutflowCategory(id: "cat_shopping", name: "Shopping", categoryType: .expense, iconKey: "shopping_bag", colorHex: "#9560F7"),
        OutflowCategory(id: "cat_entertainment", name: "Entertainment", categoryType: .expense, iconKey: "play_circle", colorHex: "#30B86E"),
        OutflowCategory(id: "cat_bills", name: "Bills & Utilities", categoryType: .expense, iconKey: "receipt_long", colorHex: "#F59E0B"),
        OutflowCategory(id: "cat_education", name: "Education", categoryType: .expense, iconKey: "school", colorHex: "#0EA5E9"),
        OutflowCategory(id: "cat_healthcare", name: "Healthcare", categoryType: .expense, iconKey: "local_hospital", colorHex: "#EF4444"),
        OutflowCategory(id: "cat_travel", name: "Travel", categoryType: .expense, iconKey: "flight", colorHex: "#14B8A6"),
        OutflowCategory(id: "cat_groceries", name: "Groceries", categoryType: .expense, iconKey: "local_grocery_store", colorHex: "#84CC16"),
        OutflowCategory(id: "cat_subscriptions", name: "Subscriptions", categoryType: .expense, iconKey: "autorenew", colorHex: "#8B5CF6"),
        OutflowCategory(id: "cat_personal_care", name: "Personal Care", categoryType: .expense, iconKey: "spa", colorHex: "#EC4899"),
        OutflowCategory(id: "cat_family", name: "Family", categoryType: .expense, iconKey: "family_restroom", colorHex: "#F97316"),
        OutflowCategory(id: "cat_investments", name: "Investments", categoryType: .expense, iconKey: "trending_up", colorHex: "#10B981"),
        OutflowCategory(id: "cat_transfers", name: "Transfers", categoryType: .expense, iconKey: "swap_horiz", colorHex: "#6366F1"),
        OutflowCategory(id: "cat_others", name: "Others", categoryType: .expense, iconKey: "category", colorHex: "#F76FA9")
    ]

    public static let incomeCategories: [OutflowCategory] = [
        OutflowCategory(id: "cat_salary", name: "Salary", categoryType: .income, iconKey: "payments", colorHex: "#11844E"),
        OutflowCategory(id: "cat_freelance", name: "Freelance", categoryType: .income, iconKey: "work", colorHex: "#0EA5E9"),
        OutflowCategory(id: "cat_refund", name: "Refunds & Cashback", categoryType: .income, iconKey: "replay", colorHex: "#30B86E"),
        OutflowCategory(id: "cat_interest", name: "Interest & Dividends", categoryType: .income, iconKey: "account_balance", colorHex: "#10B981"),
        OutflowCategory(id: "cat_other_income", name: "Other Income", categoryType: .income, iconKey: "add_card", colorHex: "#6366F1")
    ]

    public static let all: [OutflowCategory] = expenseCategories + incomeCategories

    public static let baselineAccounts: [Account] = [
        Account(
            id: defaultBankAccountId,
            displayName: "Primary Bank",
            bankName: "",
            maskedAccountNumber: "",
            accountType: .savings,
            openingBalancePaise: 0,
            openingBalanceAtEpochMs: 0,
            currencyCode: "INR",
            colorHex: "#FF710D",
            iconKey: "account_balance",
            includedInTotals: true,
            isArchived: false
        ),
        Account(
            id: defaultCashAccountId,
            displayName: "Cash",
            bankName: "",
            maskedAccountNumber: "",
            accountType: .cash,
            openingBalancePaise: 0,
            openingBalanceAtEpochMs: 0,
            currencyCode: "INR",
            colorHex: "#11844E",
            iconKey: "payments",
            includedInTotals: true,
            isArchived: false
        )
    ]
}
