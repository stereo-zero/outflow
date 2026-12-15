import SwiftUI
import OutflowCore

// MARK: - 13 · Bank Accounts (Matches Reference Board Screen 13)

struct AccountsView: View {
    @EnvironmentObject private var store: OutflowStore
    @Environment(\.outflowColors) private var colors

    @State private var showAdd = false
    @State private var name = ""
    @State private var balanceText = ""
    @State private var accountType: AccountType = .savings
    @State private var reconcilingAccount: Account? = nil
    @State private var reconcileText = ""

    var body: some View {
        let privateMode = store.preferences.privateMode
        let includedCount = store.activeAccounts.filter(\.includedInTotals).count

        ScrollView {
            LazyVStack(spacing: 14) {
                // Consolidated Total Balance Hero Card
                BalanceHeroCard(
                    totalBalancePaise: store.totalBalancePaise,
                    subtitle: "\(includedCount) of \(store.activeAccounts.count) accounts included in total",
                    privateMode: privateMode,
                    onTogglePrivateMode: store.togglePrivateMode,
                    onTap: {}
                )

                ForEach(store.activeAccounts) { acc in
                    let summary = AnalyticsCalculator.computeAccountSummary(account: acc, transactions: store.transactions)
                    OutflowCard(padding: 16) {
                        HStack(spacing: 12) {
                            CategoryIconBadge(iconKey: acc.iconKey, colorHex: acc.colorHex)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(acc.displayName)
                                    .font(.system(size: 16, weight: .bold))
                                    .foregroundStyle(colors.inkPrimary)
                                Text(acc.accountType.displayName.uppercased())
                                    .font(.system(size: 11, weight: .semibold))
                                    .foregroundStyle(colors.inkMuted)
                            }
                            Spacer()
                            Text(IndianRupeeFormatter.formatPaise(summary.effectiveBalancePaise, masked: privateMode))
                                .font(.system(size: 17, weight: .bold).monospacedDigit())
                                .foregroundStyle(colors.inkPrimary)
                        }

                        Divider().overlay(colors.divider)

                        HStack(spacing: 10) {
                            Text(summary.balanceSource.rawValue.capitalized)
                                .font(.system(size: 11, weight: .semibold))
                                .foregroundStyle(colors.accentPrimary)
                                .padding(.horizontal, 9)
                                .padding(.vertical, 4)
                                .background(colors.accentSoft)
                                .clipShape(Capsule())

                            Button {
                                OutflowHaptics.light()
                                reconcileText = "\(summary.effectiveBalancePaise / 100)"
                                reconcilingAccount = acc
                            } label: {
                                Text("Reconcile")
                                    .font(.system(size: 12, weight: .semibold))
                                    .foregroundStyle(colors.inkPrimary)
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 5)
                                    .background(colors.backgroundSecondary)
                                    .clipShape(Capsule())
                            }
                            .buttonStyle(.plain)

                            Spacer()

                            Text("In total")
                                .font(.system(size: 12))
                                .foregroundStyle(colors.inkMuted)
                            Toggle("", isOn: Binding(
                                get: { acc.includedInTotals },
                                set: { store.toggleAccountInTotals(id: acc.id, included: $0) }
                            ))
                            .labelsHidden()
                            .tint(colors.accentPrimary)
                        }
                    }
                }
            }
            .padding(OutflowDimens.screenHorizontal)
        }
        .background(colors.background.ignoresSafeArea())
        .navigationTitle("Accounts")
        .outflowInlineTitle()
        .toolbar {
            ToolbarItem(placement: OutflowToolbarPlacement.trailing) {
                Button {
                    name = ""; balanceText = ""; showAdd = true
                } label: {
                    Image(systemName: "plus").foregroundStyle(colors.accentPrimary)
                }
            }
        }
        .sheet(isPresented: $showAdd) {
            NavigationStack {
                VStack(spacing: 16) {
                    OutflowCard(padding: 14) {
                        TextField("Account Name (e.g. HDFC Savings)", text: $name)
                        Divider().overlay(colors.divider)
                        HStack {
                            Text("Type").foregroundStyle(colors.inkSecondary)
                            Spacer()
                            Picker("Type", selection: $accountType) {
                                ForEach(AccountType.allCases, id: \.self) { t in Text(t.displayName).tag(t) }
                            }
                            .tint(colors.accentPrimary)
                        }
                        Divider().overlay(colors.divider)
                        TextField("Opening Balance (\(IndianRupeeFormatter.rupeeSymbol))", text: $balanceText)
                            .outflowDecimalKeyboard()
                    }
                    Spacer()
                    OutflowPrimaryButton(title: "Save Account", enabled: !name.trimmingCharacters(in: .whitespaces).isEmpty) {
                        let paise = IndianRupeeFormatter.parseRupeesStringToPaise(balanceText) ?? 0
                        store.upsertAccount(Account(displayName: name.trimmingCharacters(in: .whitespaces), accountType: accountType, openingBalancePaise: paise))
                        showAdd = false
                    }
                }
                .padding(OutflowDimens.screenHorizontal)
                .background(colors.background.ignoresSafeArea())
                .navigationTitle("New Account")
                .outflowInlineTitle()
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) { Button("Cancel") { showAdd = false } }
                }
            }
            .presentationDetents([.medium])
        }
        .sheet(item: $reconcilingAccount) { acc in
            NavigationStack {
                VStack(alignment: .leading, spacing: 16) {
                    Text("Enter the exact current balance shown in your \(acc.displayName) bank statement.")
                        .font(.system(size: 14))
                        .foregroundStyle(colors.inkSecondary)
                    TextField("Current Balance (\(IndianRupeeFormatter.rupeeSymbol))", text: $reconcileText)
                        .outflowDecimalKeyboard()
                        .font(.system(size: 24, weight: .bold).monospacedDigit())
                        .padding(14)
                        .background(colors.surface)
                        .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).stroke(colors.divider, lineWidth: 1))
                        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                    Spacer()
                    OutflowPrimaryButton(title: "Save Reconciled Balance") {
                        if let paise = IndianRupeeFormatter.parseRupeesStringToPaise(reconcileText) {
                            store.reconcileAccount(id: acc.id, reportedBalancePaise: paise)
                            reconcilingAccount = nil
                        }
                    }
                }
                .padding(OutflowDimens.screenHorizontal)
                .background(colors.background.ignoresSafeArea())
                .navigationTitle("Reconcile \(acc.displayName)")
                .outflowInlineTitle()
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) { Button("Cancel") { reconcilingAccount = nil } }
                }
            }
            .presentationDetents([.medium])
        }
    }
}

// MARK: - 14 · Subscriptions (Matches Reference Board Screen 14)

struct SubscriptionsView: View {
    @EnvironmentObject private var store: OutflowStore
    @Environment(\.outflowColors) private var colors

    @State private var showAdd = false
    @State private var merchant = ""
    @State private var amountText = ""
    @State private var freq: SubscriptionFrequency = .monthly
    @State private var deletingSub: Subscription? = nil

    private var monthlyTotalPaise: Int64 {
        store.subscriptions
            .filter { $0.isActive && $0.confirmationStatus != .ignored }
            .reduce(0) { acc, sub in
                switch sub.frequency {
                case .weekly: return acc + sub.amountPaise * 4
                case .monthly: return acc + sub.amountPaise
                case .quarterly: return acc + sub.amountPaise / 3
                case .yearly: return acc + sub.amountPaise / 12
                }
            }
    }

    var body: some View {
        let privateMode = store.preferences.privateMode
        ScrollView {
            LazyVStack(spacing: 14) {
                // Summary Card: Monthly Recurring + Estimated Yearly (matches screen 14!)
                OutflowCard {
                    HStack {
                        VStack(alignment: .leading, spacing: 3) {
                            Text("Monthly Recurring")
                                .font(.system(size: 12))
                                .foregroundStyle(colors.inkMuted)
                            Text(IndianRupeeFormatter.formatPaise(monthlyTotalPaise, masked: privateMode))
                                .font(.system(size: 22, weight: .bold).monospacedDigit())
                                .foregroundStyle(colors.inkPrimary)
                        }
                        Spacer()
                        VStack(alignment: .trailing, spacing: 3) {
                            Text("Estimated Yearly")
                                .font(.system(size: 12))
                                .foregroundStyle(colors.inkMuted)
                            Text(IndianRupeeFormatter.formatPaise(monthlyTotalPaise * 12, masked: privateMode))
                                .font(.system(size: 22, weight: .bold).monospacedDigit())
                                .foregroundStyle(colors.accentPrimary)
                        }
                    }
                }

                if store.subscriptions.isEmpty {
                    EmptyStateCard(
                        icon: "arrow.triangle.2.circlepath",
                        title: "No recurring payments yet",
                        subtitle: "Tap refresh to scan your transaction history for subscriptions, or add one manually.",
                        actionTitle: "Add subscription",
                        action: { merchant = ""; amountText = ""; showAdd = true }
                    )
                } else {
                    ForEach(store.subscriptions) { sub in
                        OutflowCard {
                            HStack {
                                VStack(alignment: .leading, spacing: 3) {
                                    Text(sub.merchantName)
                                        .font(.system(size: 16, weight: .bold))
                                        .foregroundStyle(colors.inkPrimary)
                                    Text("\(sub.frequency.displayName) · \(sub.confirmationStatus.rawValue.capitalized)")
                                        .font(.system(size: 12))
                                        .foregroundStyle(colors.inkMuted)
                                }
                                Spacer()
                                Text(IndianRupeeFormatter.formatPaise(sub.amountPaise, masked: privateMode))
                                    .font(.system(size: 16, weight: .bold).monospacedDigit())
                                    .foregroundStyle(colors.inkPrimary)
                                Button {
                                    deletingSub = sub
                                } label: {
                                    Image(systemName: "trash")
                                        .foregroundStyle(colors.expense)
                                        .padding(8)
                                }
                            }
                            if sub.confirmationStatus == .detected {
                                HStack(spacing: 8) {
                                    Button("Confirm") {
                                        var updated = sub
                                        updated.confirmationStatus = .confirmed
                                        store.upsertSubscription(updated)
                                    }
                                    .font(.system(size: 12, weight: .semibold))
                                    .foregroundStyle(.white)
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 6)
                                    .background(colors.income)
                                    .clipShape(Capsule())

                                    Button("Ignore") {
                                        var updated = sub
                                        updated.confirmationStatus = .ignored
                                        store.upsertSubscription(updated)
                                    }
                                    .font(.system(size: 12, weight: .semibold))
                                    .foregroundStyle(colors.inkSecondary)
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 6)
                                    .background(colors.backgroundSecondary)
                                    .clipShape(Capsule())
                                }
                            }
                        }
                    }
                }
            }
            .padding(OutflowDimens.screenHorizontal)
        }
        .background(colors.background.ignoresSafeArea())
        .navigationTitle("Subscriptions")
        .outflowInlineTitle()
        .toolbar {
            ToolbarItemGroup(placement: OutflowToolbarPlacement.trailing) {
                Button {
                    OutflowHaptics.light()
                    store.runSubscriptionDetection()
                } label: {
                    Image(systemName: "arrow.clockwise").foregroundStyle(colors.inkPrimary)
                }
                Button {
                    merchant = ""; amountText = ""; showAdd = true
                } label: {
                    Image(systemName: "plus").foregroundStyle(colors.accentPrimary)
                }
            }
        }
        .confirmationDialog("Delete \(deletingSub?.merchantName ?? "subscription")?", isPresented: Binding(get: { deletingSub != nil }, set: { if !$0 { deletingSub = nil } }), titleVisibility: .visible) {
            Button("Delete", role: .destructive) {
                if let sub = deletingSub { store.deleteSubscription(id: sub.id) }
                deletingSub = nil
            }
        }
        .sheet(isPresented: $showAdd) {
            NavigationStack {
                VStack(spacing: 16) {
                    OutflowCard(padding: 14) {
                        TextField("Merchant (e.g. Netflix, Spotify)", text: $merchant)
                        Divider().overlay(colors.divider)
                        TextField("Amount (\(IndianRupeeFormatter.rupeeSymbol))", text: $amountText).outflowDecimalKeyboard()
                        Divider().overlay(colors.divider)
                        HStack {
                            Text("Frequency").foregroundStyle(colors.inkSecondary)
                            Spacer()
                            Picker("Frequency", selection: $freq) {
                                ForEach(SubscriptionFrequency.allCases, id: \.self) { f in Text(f.displayName).tag(f) }
                            }
                            .tint(colors.accentPrimary)
                        }
                    }
                    Spacer()
                    OutflowPrimaryButton(title: "Save Subscription", enabled: !merchant.isEmpty && (IndianRupeeFormatter.parseRupeesStringToPaise(amountText) ?? 0) > 0) {
                        guard let paise = IndianRupeeFormatter.parseRupeesStringToPaise(amountText), paise > 0 else { return }
                        let now = SystemClockProvider().nowMillis()
                        store.upsertSubscription(Subscription(
                            merchantName: merchant,
                            amountPaise: paise,
                            frequency: freq,
                            lastPaymentAtEpochMs: now,
                            nextExpectedPaymentAtEpochMs: now + 30 * 86_400_000,
                            confirmationStatus: .confirmed
                        ))
                        showAdd = false
                    }
                }
                .padding(OutflowDimens.screenHorizontal)
                .background(colors.background.ignoresSafeArea())
                .navigationTitle("Add Subscription")
                .outflowInlineTitle()
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) { Button("Cancel") { showAdd = false } }
                }
            }
            .presentationDetents([.medium])
        }
    }
}

// MARK: - 15 · Savings Goals (Matches Reference Board Screen 15)

struct SavingsGoalsView: View {
    @EnvironmentObject private var store: OutflowStore
    @Environment(\.outflowColors) private var colors

    @State private var showAdd = false
    @State private var name = ""
    @State private var targetText = ""
    @State private var allocatingGoal: SavingsGoal? = nil
    @State private var allocateText = ""

    var body: some View {
        let privateMode = store.preferences.privateMode
        let totalAllocated = store.savingsGoals.reduce(Int64(0)) { $0 + $1.allocatedPaise }

        ScrollView {
            LazyVStack(spacing: 14) {
                OutflowCard {
                    Text("Total Allocated")
                        .font(.system(size: 12))
                        .foregroundStyle(colors.inkMuted)
                    Text(IndianRupeeFormatter.formatPaise(totalAllocated, masked: privateMode))
                        .font(.system(size: 26, weight: .bold).monospacedDigit())
                        .foregroundStyle(colors.inkPrimary)
                    Text("Goal allocations track savings without creating duplicate expense transactions.")
                        .font(.system(size: 12))
                        .foregroundStyle(colors.inkMuted)
                }

                if store.savingsGoals.isEmpty {
                    EmptyStateCard(
                        icon: "target",
                        title: "No savings goals yet",
                        subtitle: "Create a goal like Emergency Fund or Travel and allocate savings at your own pace.",
                        actionTitle: "Create goal",
                        action: { name = ""; targetText = ""; showAdd = true }
                    )
                } else {
                    ForEach(store.savingsGoals) { goal in
                        let ratio = goal.targetPaise > 0 ? min(1.0, Double(goal.allocatedPaise) / Double(goal.targetPaise)) : 0
                        OutflowCard {
                            HStack {
                                VStack(alignment: .leading, spacing: 3) {
                                    Text(goal.name).font(.system(size: 16, weight: .bold)).foregroundStyle(colors.inkPrimary)
                                    Text("\(IndianRupeeFormatter.formatPaise(goal.allocatedPaise, masked: privateMode)) / \(IndianRupeeFormatter.formatPaise(goal.targetPaise, masked: privateMode))")
                                        .font(.system(size: 13).monospacedDigit())
                                        .foregroundStyle(colors.inkMuted)
                                }
                                Spacer()
                                Button("Allocate") {
                                    OutflowHaptics.light()
                                    allocateText = "1000"
                                    allocatingGoal = goal
                                }
                                .font(.system(size: 12, weight: .bold))
                                .padding(.horizontal, 12)
                                .padding(.vertical, 6)
                                .background(colors.accentSoft)
                                .foregroundStyle(colors.accentPrimary)
                                .clipShape(Capsule())
                            }
                            ProgressView(value: ratio).tint(colors.accentPrimary)
                        }
                    }
                }
            }
            .padding(OutflowDimens.screenHorizontal)
        }
        .background(colors.background.ignoresSafeArea())
        .navigationTitle("Savings Goals")
        .outflowInlineTitle()
        .toolbar {
            ToolbarItem(placement: OutflowToolbarPlacement.trailing) {
                Button { name = ""; targetText = ""; showAdd = true } label: {
                    Image(systemName: "plus").foregroundStyle(colors.accentPrimary)
                }
            }
        }
        .sheet(isPresented: $showAdd) {
            NavigationStack {
                VStack(spacing: 16) {
                    OutflowCard(padding: 14) {
                        TextField("Goal Name (e.g. Emergency Fund)", text: $name)
                        Divider().overlay(colors.divider)
                        TextField("Target Amount (\(IndianRupeeFormatter.rupeeSymbol))", text: $targetText).outflowDecimalKeyboard()
                    }
                    Spacer()
                    OutflowPrimaryButton(title: "Create Goal", enabled: !name.isEmpty && (IndianRupeeFormatter.parseRupeesStringToPaise(targetText) ?? 0) > 0) {
                        guard let paise = IndianRupeeFormatter.parseRupeesStringToPaise(targetText), paise > 0 else { return }
                        store.upsertGoal(SavingsGoal(name: name, targetPaise: paise))
                        showAdd = false
                    }
                }
                .padding(OutflowDimens.screenHorizontal)
                .background(colors.background.ignoresSafeArea())
                .navigationTitle("New Goal")
                .outflowInlineTitle()
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) { Button("Cancel") { showAdd = false } }
                }
            }
            .presentationDetents([.medium])
        }
        .sheet(item: $allocatingGoal) { goal in
            NavigationStack {
                VStack(spacing: 16) {
                    TextField("Amount to allocate (\(IndianRupeeFormatter.rupeeSymbol))", text: $allocateText)
                        .outflowDecimalKeyboard()
                        .font(.system(size: 24, weight: .bold).monospacedDigit())
                        .padding(14)
                        .background(colors.surface)
                        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                    Spacer()
                    OutflowPrimaryButton(title: "Allocate Funds") {
                        if let paise = IndianRupeeFormatter.parseRupeesStringToPaise(allocateText), paise > 0 {
                            store.allocateToGoal(id: goal.id, deltaPaise: paise)
                            allocatingGoal = nil
                        }
                    }
                }
                .padding(OutflowDimens.screenHorizontal)
                .background(colors.background.ignoresSafeArea())
                .navigationTitle("Allocate to \(goal.name)")
                .outflowInlineTitle()
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) { Button("Cancel") { allocatingGoal = nil } }
                }
            }
            .presentationDetents([.medium])
        }
    }
}

// MARK: - 10 · Insights & Assistant (Matches Reference Board Screen 10)

struct InsightsView: View {
    @EnvironmentObject private var store: OutflowStore
    @Environment(\.outflowColors) private var colors

    let onOpenAssistantChat: (String?) -> Void

    private let quickPrompts = [
        "What is my Safe to Spend today?",
        "Where did most of my money go?",
        "What is my current balance?"
    ]

    var body: some View {
        let story = store.dailyMoneyStory
        let leaks = store.moneyLeaks
        let forecast = store.balanceForecast
        let privateMode = store.preferences.privateMode

        ScrollView {
            LazyVStack(alignment: .leading, spacing: 16) {
                // Clickable Local Financial Assistant Hero Card (matches screen 10!)
                OutflowCard(onTap: { onOpenAssistantChat(nil) }) {
                    HStack {
                        ZStack {
                            Circle().fill(colors.accentPrimary).frame(width: 34, height: 34)
                            Image(systemName: "sparkles").font(.system(size: 15, weight: .bold)).foregroundStyle(.white)
                        }
                        VStack(alignment: .leading, spacing: 1) {
                            Text("Local Financial Assistant")
                                .font(.system(size: 15, weight: .bold))
                                .foregroundStyle(colors.inkPrimary)
                            Text("100% on-device · Tap to chat freely")
                                .font(.system(size: 11))
                                .foregroundStyle(colors.inkMuted)
                        }
                        Spacer()
                        Text("Chat →")
                            .font(.system(size: 13, weight: .bold))
                            .foregroundStyle(colors.accentPrimary)
                    }
                    Text("Ask about balances, merchants, daily limit, or any doubts...")
                        .font(.system(size: 13))
                        .foregroundStyle(colors.inkSecondary)
                        .padding(10)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(colors.backgroundSecondary)
                        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))

                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(quickPrompts, id: \.self) { prompt in
                                Button {
                                    onOpenAssistantChat(prompt)
                                } label: {
                                    Text(prompt)
                                        .font(.system(size: 12, weight: .medium))
                                        .foregroundStyle(colors.inkPrimary)
                                        .padding(.horizontal, 12)
                                        .padding(.vertical, 7)
                                        .background(colors.backgroundSecondary)
                                        .clipShape(Capsule())
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                }
                .plasmaScreenReveal(order: 0, isHero: true)

                // Daily Money Story
                OutflowCard {
                    Text("Daily Money Story")
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(colors.accentPrimary)
                    Text(story.headline)
                        .font(.system(size: 17, weight: .bold))
                        .foregroundStyle(colors.inkPrimary)
                    Text(privateMode ? "Private Mode enabled — disable to read full summary." : story.summary)
                        .font(.system(size: 13))
                        .foregroundStyle(colors.inkSecondary)
                }
                .plasmaScreenReveal(order: 1)

                // Future Balance Estimate Card
                OutflowCard {
                    HStack {
                        Text("Future Balance")
                            .font(.system(size: 16, weight: .bold))
                            .foregroundStyle(colors.inkPrimary)
                        Spacer()
                        Text("Estimate")
                            .font(.system(size: 11, weight: .semibold))
                            .foregroundStyle(colors.accentPrimary)
                            .padding(.horizontal, 9)
                            .padding(.vertical, 4)
                            .background(colors.accentSoft)
                            .clipShape(Capsule())
                    }
                    HStack {
                        forecastCol("In 7 days", IndianRupeeFormatter.formatPaise(forecast.estimated7DayPaise, masked: privateMode))
                        forecastCol("End of month", IndianRupeeFormatter.formatPaise(forecast.estimatedEndOfMonthPaise, masked: privateMode))
                        forecastCol("In 30 days", IndianRupeeFormatter.formatPaise(forecast.estimated30DayPaise, masked: privateMode))
                    }
                    Text("Based on 30-day average discretionary spend + upcoming subscriptions.")
                        .font(.system(size: 11))
                        .foregroundStyle(colors.inkMuted)
                }
                .plasmaScreenReveal(order: 2)

                // Money Leak Detector
                OutflowCard {
                    Text("Money Leaks (3+ small spends / 30d)")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundStyle(colors.inkPrimary)
                    if leaks.isEmpty {
                        Text("No frequent small money leaks detected in the last 30 days.")
                            .font(.system(size: 13))
                            .foregroundStyle(colors.inkMuted)
                    } else {
                        ForEach(leaks.prefix(4)) { leak in
                            HStack {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(leak.merchantName).font(.system(size: 14, weight: .semibold)).foregroundStyle(colors.inkPrimary)
                                    Text("\(leak.countInPeriod)x in 30d · avg \(IndianRupeeFormatter.formatPaise(leak.averageAmountPaise, masked: privateMode))")
                                        .font(.system(size: 12)).foregroundStyle(colors.inkMuted)
                                }
                                Spacer()
                                Text("~\(IndianRupeeFormatter.formatPaise(leak.projected365DayPaise, masked: privateMode))/yr")
                                    .font(.system(size: 13, weight: .bold).monospacedDigit())
                                    .foregroundStyle(colors.warning)
                            }
                        }
                    }
                }
                .plasmaScreenReveal(order: 3)
            }
            .padding(OutflowDimens.screenHorizontal)
        }
        .background(colors.background.ignoresSafeArea())
        .navigationTitle("Insights & Assistant")
        .outflowInlineTitle()
    }

    private func forecastCol(_ label: String, _ value: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(label).font(.system(size: 11)).foregroundStyle(colors.inkMuted)
            Text(value).font(.system(size: 14, weight: .bold).monospacedDigit()).foregroundStyle(colors.inkPrimary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

// MARK: - 11 · Financial Assistant Chat (Matches Reference Board Screen 11)

struct ChatMessage: Identifiable {
    let id = UUID()
    let isUser: Bool
    let text: String
    let followUps: [String]
}

struct AssistantChatView: View {
    @EnvironmentObject private var store: OutflowStore
    @Environment(\.outflowColors) private var colors

    var initialPrompt: String? = nil

    @State private var messages: [ChatMessage] = []
    @State private var inputText = ""
    private let engine = LocalFinancialQueryEngine()

    var body: some View {
        VStack(spacing: 0) {
            ScrollViewReader { proxy in
                ScrollView {
                    LazyVStack(spacing: 12) {
                        ForEach(messages) { msg in
                            VStack(alignment: msg.isUser ? .trailing : .leading, spacing: 8) {
                                Text(msg.text)
                                    .font(.system(size: 14))
                                    .foregroundStyle(msg.isUser ? Color.white : colors.inkPrimary)
                                    .padding(14)
                                    .background(
                                        msg.isUser
                                            ? AnyShapeStyle(LinearGradient(colors: [colors.accentPrimary, colors.accentSecondary], startPoint: .leading, endPoint: .trailing))
                                            : AnyShapeStyle(colors.surface)
                                    )
                                    .overlay(
                                        RoundedRectangle(cornerRadius: 18, style: .continuous)
                                            .stroke(msg.isUser ? Color.clear : colors.divider, lineWidth: 1)
                                    )
                                    .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
                                    .frame(maxWidth: 300, alignment: msg.isUser ? .trailing : .leading)

                                if !msg.isUser && !msg.followUps.isEmpty {
                                    ScrollView(.horizontal, showsIndicators: false) {
                                        HStack(spacing: 6) {
                                            ForEach(msg.followUps, id: \.self) { prompt in
                                                Button {
                                                    send(prompt)
                                                } label: {
                                                    Text(prompt)
                                                        .font(.system(size: 12, weight: .medium))
                                                        .foregroundStyle(colors.accentPrimary)
                                                        .padding(.horizontal, 12)
                                                        .padding(.vertical, 7)
                                                        .background(colors.accentSoft)
                                                        .clipShape(Capsule())
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            .frame(maxWidth: .infinity, alignment: msg.isUser ? .trailing : .leading)
                            .id(msg.id)
                        }
                    }
                    .padding(OutflowDimens.screenHorizontal)
                }
                .onChange(of: messages.count) { _, _ in
                    if let last = messages.last {
                        withAnimation { proxy.scrollTo(last.id, anchor: .bottom) }
                    }
                }
            }

            HStack(spacing: 8) {
                TextField("Ask anything about your money...", text: $inputText)
                    .font(.system(size: 14))
                    .padding(.horizontal, 14)
                    .padding(.vertical, 10)
                    .background(colors.surface)
                    .overlay(Capsule().stroke(colors.divider, lineWidth: 1))
                    .clipShape(Capsule())
                    .onSubmit { send(inputText) }

                Button {
                    send(inputText)
                } label: {
                    Image(systemName: "paperplane.fill")
                        .font(.system(size: 14, weight: .bold))
                        .foregroundStyle(.white)
                        .frame(width: 40, height: 40)
                        .background(inputText.trimmingCharacters(in: .whitespaces).isEmpty ? colors.divider : colors.accentPrimary)
                        .clipShape(Circle())
                }
                .disabled(inputText.trimmingCharacters(in: .whitespaces).isEmpty)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 10)
            .background(colors.background)
        }
        .background(colors.background.ignoresSafeArea())
        .navigationTitle("Financial Assistant")
        .outflowInlineTitle()
        .toolbar {
            ToolbarItem(placement: OutflowToolbarPlacement.trailing) {
                Button {
                    messages = []
                    seedIntro()
                } label: {
                    Image(systemName: "trash").foregroundStyle(colors.inkMuted)
                }
                .accessibilityLabel("Clear chat")
            }
        }
        .onAppear {
            if messages.isEmpty {
                seedIntro()
                if let p = initialPrompt, !p.isEmpty { send(p) }
            }
        }
    }

    private func seedIntro() {
        let intro = engine.answer(question: "hi", transactions: store.transactions, userName: store.preferences.userName)
        messages.append(ChatMessage(isUser: false, text: intro.answerText, followUps: intro.followUpPrompts))
    }

    private func send(_ text: String) {
        let q = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !q.isEmpty else { return }
        OutflowHaptics.light()
        inputText = ""
        messages.append(ChatMessage(isUser: true, text: q, followUps: []))
        let res = engine.answer(
            question: q,
            transactions: store.transactions,
            subscriptions: store.subscriptions,
            categories: store.categories,
            monthlyBudgetPaise: store.overallMonthlyBudgetPaise > 0 ? store.overallMonthlyBudgetPaise : nil,
            accounts: store.activeAccounts,
            savingsGoals: store.savingsGoals,
            userName: store.preferences.userName
        )
        let replyText = (store.preferences.privateMode && res.isSensitiveFinancialData)
            ? "Private Mode is enabled. Disable Private Mode in Settings or Home to view financial totals."
            : res.answerText
        messages.append(ChatMessage(isUser: false, text: replyText, followUps: res.followUpPrompts))
    }
}

// MARK: - 16 · Review Queue & Merchant Rules (Matches Reference Board Screen 16)

struct ReviewQueueView: View {
    @EnvironmentObject private var store: OutflowStore
    @Environment(\.outflowColors) private var colors

    @State private var tab = 0 // 0 = Review, 1 = Merchant Rules
    @State private var showAddRule = false
    @State private var rulePattern = ""
    @State private var ruleNormalized = ""
    @State private var ruleCategoryId = "cat_food"

    var body: some View {
        VStack(spacing: 14) {
            HStack(spacing: 4) {
                segmentPill("Review (\(store.needsReviewTransactions.count))", index: 0)
                segmentPill("Merchant Rules (\(store.merchantRules.count))", index: 1)
            }
            .padding(4)
            .background(colors.surface)
            .overlay(Capsule().stroke(colors.divider, lineWidth: 1))
            .clipShape(Capsule())
            .padding(.horizontal, OutflowDimens.screenHorizontal)
            .padding(.top, 8)

            ScrollView {
                LazyVStack(spacing: 12) {
                    if tab == 0 {
                        if store.needsReviewTransactions.isEmpty {
                            EmptyStateCard(
                                icon: "checkmark.seal.fill",
                                title: "All caught up",
                                subtitle: "No uncertain duplicates or transactions need your review."
                            )
                        } else {
                            ForEach(store.needsReviewTransactions) { tx in
                                OutflowCard {
                                    TransactionRowItem(transaction: tx, category: store.category(for: tx.categoryId), privateMode: store.preferences.privateMode)
                                    HStack {
                                        OutflowPrimaryButton(title: "Approve") { store.approveReviewTransaction(id: tx.id) }
                                        OutflowSecondaryButton(title: "Delete") { store.deleteTransaction(id: tx.id) }
                                    }
                                }
                            }
                        }
                    } else {
                        if store.merchantRules.isEmpty {
                            EmptyStateCard(
                                icon: "slider.horizontal.3",
                                title: "No merchant rules yet",
                                subtitle: "Map raw merchant text to a clean display name and automatic category.",
                                actionTitle: "Add merchant rule",
                                action: { rulePattern = ""; ruleNormalized = ""; showAddRule = true }
                            )
                        } else {
                            ForEach(store.merchantRules) { rule in
                                OutflowCard(padding: 14) {
                                    HStack {
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(rule.normalizedMerchant).font(.system(size: 15, weight: .bold)).foregroundStyle(colors.inkPrimary)
                                            Text("Matches \"\(rule.merchantPattern)\" → \(store.category(for: rule.categoryId)?.name ?? rule.categoryId)")
                                                .font(.system(size: 12)).foregroundStyle(colors.inkMuted)
                                        }
                                        Spacer()
                                        Button(role: .destructive) {
                                            store.deleteMerchantRule(id: rule.id)
                                        } label: {
                                            Image(systemName: "trash").foregroundStyle(colors.expense)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                .padding(.horizontal, OutflowDimens.screenHorizontal)
            }
        }
        .background(colors.background.ignoresSafeArea())
        .navigationTitle("Review & Rules")
        .outflowInlineTitle()
        .toolbar {
            if tab == 1 {
                ToolbarItem(placement: OutflowToolbarPlacement.trailing) {
                    Button { rulePattern = ""; ruleNormalized = ""; showAddRule = true } label: {
                        Image(systemName: "plus").foregroundStyle(colors.accentPrimary)
                    }
                }
            }
        }
        .sheet(isPresented: $showAddRule) {
            NavigationStack {
                VStack(spacing: 14) {
                    OutflowCard(padding: 14) {
                        TextField("Match text (e.g. ZOMATO*)", text: $rulePattern)
                        Divider().overlay(colors.divider)
                        TextField("Clean name (e.g. Zomato)", text: $ruleNormalized)
                        Divider().overlay(colors.divider)
                        HStack {
                            Text("Category").foregroundStyle(colors.inkSecondary)
                            Spacer()
                            Picker("Category", selection: $ruleCategoryId) {
                                ForEach(store.categories) { cat in Text(cat.name).tag(cat.id) }
                            }
                            .tint(colors.accentPrimary)
                        }
                    }
                    Spacer()
                    OutflowPrimaryButton(title: "Save Rule", enabled: !rulePattern.isEmpty && !ruleNormalized.isEmpty) {
                        store.upsertMerchantRule(MerchantRule(
                            merchantPattern: rulePattern.trimmingCharacters(in: .whitespaces),
                            normalizedMerchant: ruleNormalized.trimmingCharacters(in: .whitespaces),
                            categoryId: ruleCategoryId
                        ))
                        showAddRule = false
                    }
                }
                .padding(OutflowDimens.screenHorizontal)
                .background(colors.background.ignoresSafeArea())
                .navigationTitle("New Merchant Rule")
                .outflowInlineTitle()
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) { Button("Cancel") { showAddRule = false } }
                }
            }
            .presentationDetents([.medium])
        }
    }

    private func segmentPill(_ title: String, index: Int) -> some View {
        let active = tab == index
        return Button {
            OutflowHaptics.selection()
            withAnimation(OutflowMotionSpecs.segmentSpring) { tab = index }
        } label: {
            Text(title)
                .font(.system(size: 13, weight: .semibold))
                .foregroundStyle(active ? colors.inkPrimary : colors.inkMuted)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 8)
                .background(active ? colors.surfaceElevated : Color.clear)
                .clipShape(Capsule())
        }
        .buttonStyle(.plain)
    }
}
