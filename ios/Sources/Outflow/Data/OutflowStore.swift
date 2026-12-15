import Foundation
import CryptoKit
import SwiftUI
import OutflowCore
#if canImport(Vision) && canImport(UIKit)
import Vision
import UIKit
#endif

/// Shared cached DateFormatters — never allocate DateFormatter inside SwiftUI `body`.
enum OutflowFormatters {
    static let dayMonth: DateFormatter = {
        let df = DateFormatter()
        df.dateFormat = "d MMM"
        return df
    }()

    static let dayMonthYear: DateFormatter = {
        let df = DateFormatter()
        df.dateFormat = "d MMM yyyy"
        return df
    }()

    static let txShort: DateFormatter = {
        let df = DateFormatter()
        df.dateFormat = "dd MMM, hh:mm a"
        return df
    }()

    static let txFull: DateFormatter = {
        let df = DateFormatter()
        df.dateFormat = "dd MMM yyyy, hh:mm a"
        return df
    }()
}

enum AppThemeMode: String, Codable, CaseIterable {
    case system = "System"
    case light = "Light"
    case dark = "Dark"
}

enum AutoLockTimeout: String, Codable, CaseIterable {
    case immediate = "Immediate"
    case oneMin = "1 min"
    case fiveMin = "5 min"

    var seconds: TimeInterval {
        switch self {
        case .immediate: return 0
        case .oneMin: return 60
        case .fiveMin: return 300
        }
    }
}

struct UserPreferences: Codable, Equatable {
    var userName: String = ""
    var onboardingCompleted: Bool = false
    var themeMode: AppThemeMode = .system
    var accentColorHex: String = "#FF710D"
    var privateMode: Bool = false
    var hapticFeedbackEnabled: Bool = true
    var reducedMotion: Bool = false
    var appLockEnabled: Bool = false
    var biometricEnabled: Bool = false
    var autoLockTimeout: AutoLockTimeout = .immediate
    var screenshotProtection: Bool = false
    var budgetAlertsEnabled: Bool = true
}

/// Encrypted on-device vault snapshot (AES-256-GCM + Keychain master key + NSFileProtectionComplete).
/// shortcut: single AES-256-GCM atomic vault file instead of SQLCipher C pod so xtool cross-compiles cleanly with zero C/OpenSSL deps; upgrade to GRDB+SQLCipher if ledger exceeds ~50k rows.
private struct OutflowVaultSnapshot: Codable {
    var schemaVersion: Int = 1
    var preferences: UserPreferences
    var accounts: [Account]
    var categories: [OutflowCategory]
    var transactions: [OutflowTransaction]
    var budgets: [Budget]
    var subscriptions: [Subscription]
    var savingsGoals: [SavingsGoal]
    var merchantRules: [MerchantRule]
    var transactionSources: [TransactionSource]
    var duplicateCandidates: [DuplicateCandidate]
}

@MainActor
final class OutflowStore: ObservableObject {
    @Published var preferences = UserPreferences()
    @Published var accounts: [Account] = []
    @Published var categories: [OutflowCategory] = []
    @Published var transactions: [OutflowTransaction] = []
    @Published var budgets: [Budget] = []
    @Published var subscriptions: [Subscription] = []
    @Published var savingsGoals: [SavingsGoal] = []
    @Published var merchantRules: [MerchantRule] = []
    @Published var transactionSources: [TransactionSource] = []
    @Published var duplicateCandidates: [DuplicateCandidate] = []

    @Published var isLocked: Bool = false
    @Published var lastDeletedTransaction: OutflowTransaction?

    // MARK: - Precomputed O(1) UI Caches (never recomputed per frame!)
    @Published private(set) var activeAccounts: [Account] = []
    @Published private(set) var totalBalancePaise: Int64 = 0
    @Published private(set) var currentMonthTransactions: [OutflowTransaction] = []
    @Published private(set) var monthlyIncomePaise: Int64 = 0
    @Published private(set) var monthlyExpensePaise: Int64 = 0
    @Published private(set) var overallMonthlyBudgetPaise: Int64 = 0
    @Published private(set) var safeToSpend: SafeToSpendResult = SafeToSpendResult(
        monthlyBudgetPaise: 0, eligibleExpensesPaise: 0, remainingBudgetPaise: 0,
        remainingDays: 1, dailyAllowancePaise: 0, overspentPaise: 0, utilizationPercent: 0
    )
    @Published private(set) var last14DayBars: [BarChartEntry] = []
    @Published private(set) var monthHeatmap: [HeatmapDay] = []
    @Published private(set) var currentMonthLabel: String = ""
    @Published private(set) var greeting: String = "Welcome"

    private var categoriesById: [String: OutflowCategory] = [:]
    private var accountsById: [String: Account] = [:]

    private let clock = SystemClockProvider()
    private let vaultURL: URL
    private let ioQueue = DispatchQueue(label: "com.outflow.finance.vault.io", qos: .utility)

    init() {
        let support = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
            ?? FileManager.default.temporaryDirectory
        var dir = support.appendingPathComponent("Outflow", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        var excludeBackup = URLResourceValues()
        excludeBackup.isExcludedFromBackup = true
        try? dir.setResourceValues(excludeBackup)
        self.vaultURL = dir.appendingPathComponent("outflow.vault")

        loadVault()
        seedIfEmpty()
        OutflowHaptics.isEnabled = preferences.hapticFeedbackEnabled
        recomputeDerivedCaches()
        isLocked = preferences.appLockEnabled && OutflowSecurity.hasPinConfigured
    }

    // MARK: - O(1) Lookups & Lazy Insights

    func category(for id: String) -> OutflowCategory? {
        categoriesById[id]
    }

    func account(for id: String) -> Account? {
        accountsById[id]
    }

    var dailyMoneyStory: DailyMoneyStory {
        DailyMoneyStoryGenerator(clockProvider: clock).generate(
            transactions: transactions,
            safeToSpend: safeToSpend
        )
    }

    var moneyLeaks: [MoneyLeak] {
        let cutoff = clock.nowMillis() - 30 * 86_400_000
        let last30 = transactions.filter { $0.occurredAtEpochMs >= cutoff }
        return MoneyLeakDetector.detect(transactions: last30)
    }

    var balanceForecast: BalanceForecast {
        let cutoff = clock.nowMillis() - 30 * 86_400_000
        let last30 = transactions.filter { $0.occurredAtEpochMs >= cutoff }
        return FutureBalanceEstimator(clockProvider: clock).estimate(
            currentBalancePaise: totalBalancePaise,
            recentTransactions: last30,
            activeSubscriptions: subscriptions
        )
    }

    var needsReviewTransactions: [OutflowTransaction] {
        transactions.filter { $0.verificationStatus == .needsReview }
    }

    // MARK: - Single-Pass Cache Recomputation

    private func recomputeDerivedCaches() {
        let today = clock.today()
        let nowMs = clock.nowMillis()

        // Greeting & Month label
        let hour = Calendar.current.component(.hour, from: Date())
        switch hour {
        case 5..<12: greeting = "Good morning"
        case 12..<17: greeting = "Good afternoon"
        case 17..<22: greeting = "Good evening"
        default: greeting = "Good night"
        }
        let startD = LocalDay(year: today.year, month: today.month, day: 1).toDate()
        let endD = LocalDay(year: today.year, month: today.month, day: today.daysInMonth()).toDate()
        currentMonthLabel = "\(OutflowFormatters.dayMonth.string(from: startD)) – \(OutflowFormatters.dayMonthYear.string(from: endD))"

        // Dictionaries for O(1) row lookups
        categoriesById = Dictionary(uniqueKeysWithValues: categories.map { ($0.id, $0) })
        accountsById = Dictionary(uniqueKeysWithValues: accounts.map { ($0.id, $0) })

        // Active accounts & balance
        let active = accounts.filter { !$0.isArchived }
        activeAccounts = active
        totalBalancePaise = active.filter(\.includedInTotals).reduce(0) { acc, account in
            acc + AnalyticsCalculator.computeAccountSummary(account: account, transactions: transactions).effectiveBalancePaise
        }

        // Current month slice
        let monthTxs = transactions.filter { tx in
            let d = LocalDay.from(epochMs: tx.occurredAtEpochMs)
            return d.year == today.year && d.month == today.month
        }
        currentMonthTransactions = monthTxs
        monthlyIncomePaise = AnalyticsCalculator.totalIncomePaise(monthTxs)
        monthlyExpensePaise = AnalyticsCalculator.netExpensesPaise(monthTxs)

        // Overall monthly budget & Safe to Spend
        let budgetLimit: Int64
        if let activeBudget = budgets
            .filter({ $0.categoryId == nil && nowMs >= $0.periodStartEpochMs && nowMs <= $0.periodEndEpochMs })
            .max(by: { $0.updatedAtEpochMs < $1.updatedAtEpochMs }) {
            budgetLimit = activeBudget.limitPaise
        } else {
            budgetLimit = budgets.filter { $0.categoryId == nil }.max(by: { $0.updatedAtEpochMs < $1.updatedAtEpochMs })?.limitPaise ?? 0
        }
        overallMonthlyBudgetPaise = budgetLimit
        safeToSpend = SafeToSpendCalculator(clockProvider: clock).calculateForCurrentMonth(
            monthlyBudgetPaise: budgetLimit,
            transactions: monthTxs,
            asOfDate: today
        )

        // 14-day bars & current-month heatmap
        let bars = AnalyticsCalculator.computeDailyBars(
            transactions: transactions,
            startDate: today.addingDays(-13),
            endDate: today
        )
        last14DayBars = bars.enumerated().map { idx, pt in
            BarChartEntry(
                index: idx,
                label: OutflowFormatters.dayMonth.string(from: pt.date.toDate()),
                valuePaise: pt.expensePaise,
                isToday: pt.date == today,
                detailText: IndianRupeeFormatter.formatPaise(pt.expensePaise)
            )
        }
        monthHeatmap = AnalyticsCalculator.computeHeatmap(transactions: monthTxs, year: today.year, month: today.month)
    }

    // MARK: - Onboarding & Preferences

    func completeOnboarding(userName: String, openingBalancePaise: Int64, monthlyBudgetPaise: Int64) {
        if !userName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            preferences.userName = userName.trimmingCharacters(in: .whitespacesAndNewlines)
        }
        if openingBalancePaise > 0, let idx = accounts.firstIndex(where: { $0.id == DefaultCategories.defaultBankAccountId }) {
            accounts[idx].openingBalancePaise = openingBalancePaise
        }
        if monthlyBudgetPaise > 0 {
            upsertBudget(categoryId: nil, limitPaise: monthlyBudgetPaise)
        }
        preferences.onboardingCompleted = true
        recomputeDerivedCaches()
        saveVaultAsync()
    }

    func skipOnboarding() {
        preferences.onboardingCompleted = true
        saveVaultAsync()
    }

    func togglePrivateMode() {
        preferences.privateMode.toggle()
        saveVaultAsync()
    }

    func updatePreferences(_ update: (inout UserPreferences) -> Void) {
        update(&preferences)
        OutflowHaptics.isEnabled = preferences.hapticFeedbackEnabled
        saveVaultAsync()
    }

    // MARK: - Merchant Rules, Reconcile, Clear All

    func upsertMerchantRule(_ rule: MerchantRule) {
        if let idx = merchantRules.firstIndex(where: { $0.id == rule.id }) {
            merchantRules[idx] = rule
        } else {
            merchantRules.append(rule)
        }
        saveVaultAsync()
    }

    func deleteMerchantRule(id: String) {
        merchantRules.removeAll { $0.id == id }
        saveVaultAsync()
    }

    func reconcileAccount(id: String, reportedBalancePaise: Int64) {
        guard let idx = accounts.firstIndex(where: { $0.id == id }) else { return }
        accounts[idx].reportedBalancePaise = reportedBalancePaise
        accounts[idx].reportedBalanceAtEpochMs = clock.nowMillis()
        recomputeDerivedCaches()
        saveVaultAsync()
    }

    func toggleAccountInTotals(id: String, included: Bool) {
        guard let idx = accounts.firstIndex(where: { $0.id == id }) else { return }
        accounts[idx].includedInTotals = included
        recomputeDerivedCaches()
        saveVaultAsync()
    }

    func runSubscriptionDetection() {
        refreshDetectedSubscriptions()
        saveVaultAsync()
    }

    func clearAllFinancialData() {
        transactions = []
        budgets = []
        subscriptions = []
        savingsGoals = []
        merchantRules = []
        transactionSources = []
        duplicateCandidates = []
        accounts = DefaultCategories.baselineAccounts
        categories = DefaultCategories.all
        lastDeletedTransaction = nil
        recomputeDerivedCaches()
        saveVaultAsync()
    }

    // MARK: - Transactions CRUD

    func upsertTransaction(_ tx: OutflowTransaction) {
        var updated = tx
        updated.updatedAtEpochMs = clock.nowMillis()
        if let idx = transactions.firstIndex(where: { $0.id == tx.id }) {
            transactions[idx] = updated
        } else {
            transactions.insert(updated, at: 0)
        }
        transactions.sort { $0.occurredAtEpochMs > $1.occurredAtEpochMs }
        refreshDetectedSubscriptions()
        recomputeDerivedCaches()
        saveVaultAsync()
    }

    func deleteTransaction(id: String) {
        guard let idx = transactions.firstIndex(where: { $0.id == id }) else { return }
        lastDeletedTransaction = transactions.remove(at: idx)
        recomputeDerivedCaches()
        saveVaultAsync()
    }

    func undoDeleteTransaction() {
        guard let tx = lastDeletedTransaction else { return }
        lastDeletedTransaction = nil
        upsertTransaction(tx)
    }

    func approveReviewTransaction(id: String) {
        guard let idx = transactions.firstIndex(where: { $0.id == id }) else { return }
        transactions[idx].verificationStatus = .verified
        transactions[idx].updatedAtEpochMs = clock.nowMillis()
        recomputeDerivedCaches()
        saveVaultAsync()
    }

    // MARK: - Budgets, Accounts, Subscriptions, Goals

    func upsertBudget(categoryId: String?, limitPaise: Int64) {
        let today = clock.today()
        let now = clock.nowMillis()
        let id = categoryId == nil ? "budget_overall_\(today.year)_\(today.month)" : "budget_\(categoryId!)_\(today.year)_\(today.month)"
        let budget = Budget(
            id: id,
            categoryId: categoryId,
            periodStartEpochMs: today.monthStartEpochMs,
            periodEndEpochMs: today.monthEndEpochMs,
            limitPaise: max(0, limitPaise),
            createdAtEpochMs: now,
            updatedAtEpochMs: now
        )
        if let idx = budgets.firstIndex(where: { $0.id == id }) {
            budgets[idx] = budget
        } else {
            budgets.append(budget)
        }
        recomputeDerivedCaches()
        saveVaultAsync()
    }

    func deleteBudget(id: String) {
        budgets.removeAll { $0.id == id }
        recomputeDerivedCaches()
        saveVaultAsync()
    }

    func upsertAccount(_ account: Account) {
        if let idx = accounts.firstIndex(where: { $0.id == account.id }) {
            accounts[idx] = account
        } else {
            accounts.append(account)
        }
        recomputeDerivedCaches()
        saveVaultAsync()
    }

    func deleteAccount(id: String) {
        accounts.removeAll { $0.id == id }
        recomputeDerivedCaches()
        saveVaultAsync()
    }

    func upsertSubscription(_ sub: Subscription) {
        if let idx = subscriptions.firstIndex(where: { $0.id == sub.id }) {
            subscriptions[idx] = sub
        } else {
            subscriptions.append(sub)
        }
        saveVaultAsync()
    }

    func deleteSubscription(id: String) {
        subscriptions.removeAll { $0.id == id }
        saveVaultAsync()
    }

    func upsertGoal(_ goal: SavingsGoal) {
        if let idx = savingsGoals.firstIndex(where: { $0.id == goal.id }) {
            savingsGoals[idx] = goal
        } else {
            savingsGoals.append(goal)
        }
        saveVaultAsync()
    }

    func allocateToGoal(id: String, deltaPaise: Int64) {
        guard let idx = savingsGoals.firstIndex(where: { $0.id == id }) else { return }
        savingsGoals[idx].allocatedPaise = max(0, savingsGoals[idx].allocatedPaise + deltaPaise)
        saveVaultAsync()
    }

    func deleteGoal(id: String) {
        savingsGoals.removeAll { $0.id == id }
        saveVaultAsync()
    }

    // MARK: - Backup, CSV & On-Device Vision Receipt OCR

    func makeBackupPayload() -> BackupPayloadV1 {
        BackupPayloadV1(
            schemaVersion: 1,
            exportedAtEpochMs: clock.nowMillis(),
            accounts: accounts,
            categories: categories,
            transactions: transactions,
            budgets: budgets,
            subscriptions: subscriptions,
            savingsGoals: savingsGoals,
            merchantRules: merchantRules,
            transactionSources: transactionSources
        )
    }

    func applyRestoredPayload(_ payload: BackupPayloadV1) {
        categories = payload.categories.isEmpty ? DefaultCategories.all : payload.categories
        accounts = payload.accounts.isEmpty ? DefaultCategories.baselineAccounts : payload.accounts
        transactions = payload.transactions.sorted { $0.occurredAtEpochMs > $1.occurredAtEpochMs }
        budgets = payload.budgets
        subscriptions = payload.subscriptions
        savingsGoals = payload.savingsGoals
        merchantRules = payload.merchantRules
        transactionSources = payload.transactionSources
        recomputeDerivedCaches()
        saveVaultAsync()
    }

    func importCsvStatement(_ csvText: String) -> Int {
        let imported = CsvAndReceiptEngine.importTransactionsCsv(
            csvText: csvText,
            defaultAccountId: accounts.first?.id ?? DefaultCategories.defaultBankAccountId,
            userRules: merchantRules,
            nowEpochMs: clock.nowMillis()
        )
        var added = 0
        for tx in imported {
            let duplicate = transactions.contains {
                $0.amountPaise == tx.amountPaise &&
                $0.normalizedMerchant.lowercased() == tx.normalizedMerchant.lowercased() &&
                abs($0.occurredAtEpochMs - tx.occurredAtEpochMs) < 120_000
            }
            if !duplicate {
                transactions.append(tx)
                added += 1
            }
        }
        if added > 0 {
            transactions.sort { $0.occurredAtEpochMs > $1.occurredAtEpochMs }
            refreshDetectedSubscriptions()
            recomputeDerivedCaches()
            saveVaultAsync()
        }
        return added
    }

    #if canImport(Vision) && canImport(UIKit)
    func scanReceiptImage(_ image: UIImage) async -> ParsedReceiptDraft? {
        guard let cgImage = image.cgImage else { return nil }
        let lines: [String] = await withCheckedContinuation { continuation in
            DispatchQueue.global(qos: .userInitiated).async {
                let request = VNRecognizeTextRequest { req, _ in
                    let obs = (req.results as? [VNRecognizedTextObservation]) ?? []
                    let textLines = obs.compactMap { $0.topCandidates(1).first?.string }
                    continuation.resume(returning: textLines)
                }
                request.recognitionLevel = .accurate
                let handler = VNImageRequestHandler(cgImage: cgImage, options: [:])
                do {
                    try handler.perform([request])
                } catch {
                    continuation.resume(returning: [])
                }
            }
        }
        return CsvAndReceiptEngine.parseReceiptOcrText(lines, userRules: merchantRules)
    }
    #endif

    // MARK: - Private Vault Persistence (Off-Main-Thread Encryption & Disk I/O)

    private func seedIfEmpty() {
        var changed = false
        if categories.isEmpty {
            categories = DefaultCategories.all
            changed = true
        }
        if accounts.isEmpty {
            accounts = DefaultCategories.baselineAccounts
            changed = true
        }
        if changed { saveVaultAsync() }
    }

    private func refreshDetectedSubscriptions() {
        let detected = SubscriptionDetector.detect(transactions: transactions)
        for sub in detected where !subscriptions.contains(where: { $0.id == sub.id }) {
            subscriptions.append(sub)
        }
    }

    private func loadVault() {
        guard FileManager.default.fileExists(atPath: vaultURL.path),
              let encrypted = try? Data(contentsOf: vaultURL) else { return }
        let key = OutflowSecurity.getOrCreateMasterKey()
        guard let box = try? AES.GCM.SealedBox(combined: encrypted),
              var plaintext = try? AES.GCM.open(box, using: key) else { return }
        defer { plaintext.resetBytes(in: 0..<plaintext.count) }
        guard let snap = try? JSONDecoder().decode(OutflowVaultSnapshot.self, from: plaintext) else { return }

        preferences = snap.preferences
        accounts = snap.accounts
        categories = snap.categories
        transactions = snap.transactions.sorted { $0.occurredAtEpochMs > $1.occurredAtEpochMs }
        budgets = snap.budgets
        subscriptions = snap.subscriptions
        savingsGoals = snap.savingsGoals
        merchantRules = snap.merchantRules
        transactionSources = snap.transactionSources
        duplicateCandidates = snap.duplicateCandidates
    }

    private func saveVaultAsync() {
        let snap = OutflowVaultSnapshot(
            preferences: preferences,
            accounts: accounts,
            categories: categories,
            transactions: transactions,
            budgets: budgets,
            subscriptions: subscriptions,
            savingsGoals: savingsGoals,
            merchantRules: merchantRules,
            transactionSources: transactionSources,
            duplicateCandidates: duplicateCandidates
        )
        var url = vaultURL
        ioQueue.async {
            guard var plaintext = try? JSONEncoder().encode(snap) else { return }
            defer { plaintext.resetBytes(in: 0..<plaintext.count) }
            let key = OutflowSecurity.getOrCreateMasterKey()
            guard let sealed = try? AES.GCM.seal(plaintext, using: key),
                  let combined = sealed.combined else { return }
            try? combined.write(to: url, options: [.atomic, .completeFileProtection])
            var excludeBackup = URLResourceValues()
            excludeBackup.isExcludedFromBackup = true
            try? url.setResourceValues(excludeBackup)
        }
    }
}
