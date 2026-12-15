import SwiftUI
import OutflowCore

// MARK: - 09 · Budgets (Matches Reference Board Screen 09 + Reliable Sheet Budget Editor!)

struct BudgetsView: View {
    @EnvironmentObject private var store: OutflowStore
    @Environment(\.outflowColors) private var colors

    let onOpenSafeToSpend: () -> Void

    @State private var showEditOverall = false
    @State private var showAddCategoryBudget = false
    @State private var overallLimitText = ""
    @State private var newCatId = "cat_food"
    @State private var newCatLimitText = ""

    var body: some View {
        let safe = store.safeToSpend
        let privateMode = store.preferences.privateMode
        let catBudgets = store.budgets.filter { $0.categoryId != nil }

        ScrollView(showsIndicators: false) {
            LazyVStack(alignment: .leading, spacing: OutflowDimens.sectionGap) {
                // Header: Budgets + orange (+) add category budget
                HStack {
                    Text("Budgets")
                        .font(.system(size: 26, weight: .bold))
                        .foregroundStyle(colors.inkPrimary)
                    Spacer()
                    Button {
                        OutflowHaptics.light()
                        newCatLimitText = ""
                        showAddCategoryBudget = true
                    } label: {
                        Image(systemName: "plus")
                            .font(.system(size: 16, weight: .bold))
                            .foregroundStyle(.white)
                            .frame(width: 38, height: 38)
                            .background(colors.accentPrimary)
                            .clipShape(Circle())
                    }
                    .accessibilityLabel("Add category budget")
                }

                // Dark Orange-Glow Overall Budget Hero Card (matches screen 09!)
                ZStack(alignment: .topTrailing) {
                    LinearGradient(
                        colors: [colors.balanceCardStart, colors.balanceCardEnd],
                        startPoint: .topLeading,
                        endPoint: .bottomTrailing
                    )
                    RadialGradient(
                        colors: [colors.balanceCardGlow.opacity(0.30), .clear],
                        center: .topTrailing,
                        startRadius: 5,
                        endRadius: 190
                    )

                    VStack(alignment: .leading, spacing: 12) {
                        HStack {
                            Text(safe.monthlyBudgetPaise > 0 ? "Left this month" : "Monthly budget not set")
                                .font(.system(size: 13, weight: .medium))
                                .foregroundStyle(Color.white.opacity(0.75))
                            Spacer()
                            Button {
                                OutflowHaptics.light()
                                overallLimitText = safe.monthlyBudgetPaise > 0 ? "\(safe.monthlyBudgetPaise / 100)" : ""
                                showEditOverall = true
                            } label: {
                                Image(systemName: "pencil")
                                    .font(.system(size: 14, weight: .semibold))
                                    .foregroundStyle(.white)
                                    .frame(width: 36, height: 36)
                                    .background(Color.white.opacity(0.14))
                                    .clipShape(Circle())
                            }
                            .accessibilityLabel("Edit monthly budget")
                        }

                        Text(safe.monthlyBudgetPaise > 0
                            ? IndianRupeeFormatter.formatPaise(max(0, safe.remainingBudgetPaise), masked: privateMode)
                            : "Tap pencil to set")
                            .font(.system(size: 32, weight: .bold).monospacedDigit())
                            .foregroundStyle(.white)

                        ProgressView(value: min(1.0, Double(safe.utilizationPercent) / 100.0))
                            .tint(safe.overspentPaise > 0 ? colors.expense : colors.accentPrimary)

                        HStack {
                            Text("\(safe.utilizationPercent)% used")
                                .font(.system(size: 12, weight: .semibold))
                                .foregroundStyle(.white)
                                .padding(.horizontal, 10)
                                .padding(.vertical, 5)
                                .background(Color.white.opacity(0.14))
                                .clipShape(Capsule())

                            Spacer()

                            Button {
                                OutflowHaptics.light()
                                onOpenSafeToSpend()
                            } label: {
                                HStack(spacing: 4) {
                                    Text("Safe to spend")
                                    Image(systemName: "chevron.right")
                                        .font(.system(size: 11, weight: .bold))
                                }
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundStyle(colors.accentSecondary)
                            }
                        }
                    }
                    .padding(20)
                }
                .clipShape(RoundedRectangle(cornerRadius: OutflowDimens.balanceCardRadius, style: .continuous))
                .compositingGroup()
                .onTapGesture {
                    if safe.monthlyBudgetPaise <= 0 {
                        overallLimitText = ""
                        showEditOverall = true
                    } else {
                        onOpenSafeToSpend()
                    }
                }

                // By category header
                HStack {
                    Text("By category")
                        .font(.system(size: 17, weight: .bold))
                        .foregroundStyle(colors.inkPrimary)
                    Spacer()
                    Text(store.currentMonthLabel)
                        .font(.system(size: 12))
                        .foregroundStyle(colors.inkMuted)
                }

                if catBudgets.isEmpty {
                    EmptyStateCard(
                        icon: "wallet.pass.fill",
                        title: "No category budgets yet",
                        subtitle: "Set monthly limits for Food, Transport, or Shopping to get notified before you overspend.",
                        actionTitle: "Add category budget",
                        action: {
                            newCatLimitText = ""
                            showAddCategoryBudget = true
                        }
                    )
                } else {
                    ForEach(catBudgets) { b in
                        if let catId = b.categoryId, let cat = store.category(for: catId) {
                            let spent = store.currentMonthTransactions
                                .filter { AnalyticsCalculator.isEligibleExpense($0) && $0.categoryId == catId }
                                .reduce(Int64(0)) { $0 + $1.amountPaise }
                            let ratio = b.limitPaise > 0 ? Double(spent) / Double(b.limitPaise) : 0
                            OutflowCard(padding: 14) {
                                HStack {
                                    CategoryIconBadge(iconKey: cat.iconKey, colorHex: cat.colorHex, size: 36)
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(cat.name)
                                            .font(.system(size: 15, weight: .semibold))
                                            .foregroundStyle(colors.inkPrimary)
                                        Text("\(IndianRupeeFormatter.formatPaise(spent, masked: privateMode)) of \(IndianRupeeFormatter.formatPaise(b.limitPaise, masked: privateMode))")
                                            .font(.system(size: 12).monospacedDigit())
                                            .foregroundStyle(colors.inkMuted)
                                    }
                                    Spacer()
                                    Button(role: .destructive) {
                                        store.deleteBudget(id: b.id)
                                    } label: {
                                        Image(systemName: "trash").font(.system(size: 14)).foregroundStyle(colors.inkMuted)
                                    }
                                }
                                ProgressView(value: min(1.0, ratio))
                                    .tint(ratio > 1.0 ? colors.expense : Color(hex: cat.colorHex))
                            }
                        }
                    }
                }
            }
            .padding(.horizontal, OutflowDimens.screenHorizontal)
            .padding(.top, 8)
            .padding(.bottom, OutflowDimens.floatingNavBottomClearance + 16)
        }
        // Dedicated sheet (100% reliable on iOS 17/18, fixes flaky .alert TextField bug!)
        .sheet(isPresented: $showEditOverall) {
            NavigationStack {
                VStack(alignment: .leading, spacing: 18) {
                    Text("Set your overall monthly spending budget. Safe to Spend uses this to compute your exact daily limit.")
                        .font(.system(size: 14))
                        .foregroundStyle(colors.inkSecondary)

                    HStack(spacing: 8) {
                        Text(IndianRupeeFormatter.rupeeSymbol)
                            .font(.system(size: 26, weight: .bold))
                            .foregroundStyle(colors.accentPrimary)
                        TextField("e.g. 30000", text: $overallLimitText)
                            .outflowDecimalKeyboard()
                            .font(.system(size: 26, weight: .bold).monospacedDigit())
                            .foregroundStyle(colors.inkPrimary)
                    }
                    .padding(14)
                    .background(colors.surface)
                    .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(colors.divider, lineWidth: 1))
                    .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))

                    // Quick presets
                    HStack(spacing: 8) {
                        ForEach(["15000", "30000", "50000", "75000"], id: \.self) { preset in
                            Button {
                                OutflowHaptics.selection()
                                overallLimitText = preset
                            } label: {
                                Text("\(IndianRupeeFormatter.rupeeSymbol)\(Int(preset)! / 1000)k")
                                    .font(.system(size: 13, weight: .semibold))
                                    .foregroundStyle(overallLimitText == preset ? .white : colors.inkPrimary)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 8)
                                    .background(overallLimitText == preset ? colors.accentPrimary : colors.surface)
                                    .overlay(Capsule().stroke(colors.divider, lineWidth: 1))
                                    .clipShape(Capsule())
                            }
                            .buttonStyle(.plain)
                        }
                    }

                    Spacer()

                    OutflowPrimaryButton(
                        title: "Save Monthly Budget",
                        enabled: (IndianRupeeFormatter.parseRupeesStringToPaise(overallLimitText) ?? 0) > 0
                    ) {
                        if let paise = IndianRupeeFormatter.parseRupeesStringToPaise(overallLimitText), paise > 0 {
                            store.upsertBudget(categoryId: nil, limitPaise: paise)
                            OutflowHaptics.success()
                            showEditOverall = false
                        }
                    }
                }
                .padding(OutflowDimens.screenHorizontal)
                .background(colors.background.ignoresSafeArea())
                .navigationTitle("Monthly Budget")
                .outflowInlineTitle()
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button("Cancel") { showEditOverall = false }
                    }
                }
            }
            .presentationDetents([.medium])
        }
        .sheet(isPresented: $showAddCategoryBudget) {
            NavigationStack {
                VStack(alignment: .leading, spacing: 16) {
                    OutflowCard(padding: 14) {
                        HStack {
                            Text("Category").font(.system(size: 14, weight: .medium)).foregroundStyle(colors.inkSecondary)
                            Spacer()
                            Picker("Category", selection: $newCatId) {
                                ForEach(store.categories.filter { $0.categoryType == .expense }) { cat in
                                    Text(cat.name).tag(cat.id)
                                }
                            }
                            .tint(colors.accentPrimary)
                        }
                        Divider().overlay(colors.divider)
                        HStack(spacing: 6) {
                            Text(IndianRupeeFormatter.rupeeSymbol)
                                .font(.system(size: 20, weight: .bold))
                                .foregroundStyle(colors.accentPrimary)
                            TextField("Monthly limit (e.g. 8000)", text: $newCatLimitText)
                                .outflowDecimalKeyboard()
                                .font(.system(size: 20, weight: .bold).monospacedDigit())
                        }
                    }
                    Spacer()
                    OutflowPrimaryButton(
                        title: "Save Category Budget",
                        enabled: (IndianRupeeFormatter.parseRupeesStringToPaise(newCatLimitText) ?? 0) > 0
                    ) {
                        if let paise = IndianRupeeFormatter.parseRupeesStringToPaise(newCatLimitText), paise > 0 {
                            store.upsertBudget(categoryId: newCatId, limitPaise: paise)
                            OutflowHaptics.success()
                            showAddCategoryBudget = false
                        }
                    }
                }
                .padding(OutflowDimens.screenHorizontal)
                .background(colors.background.ignoresSafeArea())
                .navigationTitle("Add Category Budget")
                .outflowInlineTitle()
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button("Cancel") { showAddCategoryBudget = false }
                    }
                }
            }
            .presentationDetents([.medium])
        }
    }
}

// MARK: - 04 · Safe to Spend Breakdown (Matches Reference Board Screen 04!)

struct SafeToSpendView: View {
    @EnvironmentObject private var store: OutflowStore
    @Environment(\.outflowColors) private var colors
    var onViewBudgets: (() -> Void)? = nil

    var body: some View {
        let safe = store.safeToSpend
        let privateMode = store.preferences.privateMode
        let spentBeforeToday = max(0, safe.eligibleExpensesPaise - safe.spentTodayPaise)

        VStack(spacing: 0) {
            ScrollView {
                VStack(spacing: 16) {
                    // Dark Orange-Glow Hero Card + circular % used ring (matches screen 04!)
                    ZStack(alignment: .topTrailing) {
                        LinearGradient(
                            colors: [colors.balanceCardStart, colors.balanceCardEnd],
                            startPoint: .topLeading,
                            endPoint: .bottomTrailing
                        )
                        RadialGradient(
                            colors: [colors.balanceCardGlow.opacity(0.32), .clear],
                            center: .topTrailing,
                            startRadius: 5,
                            endRadius: 190
                        )

                        HStack(spacing: 14) {
                            VStack(alignment: .leading, spacing: 6) {
                                Text("Safe to spend today")
                                    .font(.system(size: 13, weight: .medium))
                                    .foregroundStyle(Color.white.opacity(0.75))
                                Text(IndianRupeeFormatter.formatPaise(safe.remainingTodayPaise, masked: privateMode))
                                    .font(.system(size: 32, weight: .bold).monospacedDigit())
                                    .foregroundStyle(.white)
                                Text("Today's limit: \(IndianRupeeFormatter.formatPaise(safe.todayBudgetPaise, masked: privateMode)) · \(store.currentMonthLabel)")
                                    .font(.system(size: 11))
                                    .foregroundStyle(Color.white.opacity(0.68))
                            }
                            Spacer()
                            ZStack {
                                BudgetProgressRing(
                                    progress: Double(safe.utilizationPercent) / 100.0,
                                    isOverBudget: safe.overspentPaise > 0,
                                    size: 74
                                )
                                VStack(spacing: 0) {
                                    Text("\(safe.utilizationPercent)%")
                                        .font(.system(size: 14, weight: .bold))
                                        .foregroundStyle(.white)
                                    Text("used")
                                        .font(.system(size: 10))
                                        .foregroundStyle(Color.white.opacity(0.7))
                                }
                            }
                        }
                        .padding(20)
                    }
                    .clipShape(RoundedRectangle(cornerRadius: OutflowDimens.balanceCardRadius, style: .continuous))
                    .plasmaScreenReveal(order: 0, isHero: true)

                    // "How it's calculated" step-by-step formula breakdown (matches screen 04!)
                    OutflowCard {
                        Text("How it's calculated")
                            .font(.system(size: 16, weight: .bold))
                            .foregroundStyle(colors.inkPrimary)
                            .padding(.bottom, 4)

                        statRow("Monthly budget", IndianRupeeFormatter.formatPaise(safe.monthlyBudgetPaise, masked: privateMode))
                        Divider().overlay(colors.divider)
                        statRow("Spent before today", IndianRupeeFormatter.formatPaise(spentBeforeToday, masked: privateMode))
                        Divider().overlay(colors.divider)
                        statRow("Days left (including today)", "\(safe.remainingDays) days")
                        Divider().overlay(colors.divider)
                        statRow("Today's daily limit", IndianRupeeFormatter.formatPaise(safe.todayBudgetPaise, masked: privateMode))
                        Divider().overlay(colors.divider)
                        statRow("Spent today", IndianRupeeFormatter.formatPaise(safe.spentTodayPaise, masked: privateMode))
                        Divider().overlay(colors.divider)
                        statRow(
                            "Left to spend today",
                            IndianRupeeFormatter.formatPaise(safe.remainingTodayPaise, masked: privateMode),
                            valueColor: safe.overspentPaise > 0 ? colors.expense : colors.accentPrimary
                        )

                        // Formula summary pill
                        let todayLimStr = IndianRupeeFormatter.formatPaise(safe.todayBudgetPaise, masked: privateMode)
                        let spentStr = IndianRupeeFormatter.formatPaise(safe.spentTodayPaise, masked: privateMode)
                        let leftStr = IndianRupeeFormatter.formatPaise(safe.remainingTodayPaise, masked: privateMode)
                        Text("\(todayLimStr) - \(spentStr) = \(leftStr) left today")
                            .font(.system(size: 12, weight: .semibold).monospacedDigit())
                            .foregroundStyle(colors.accentPrimary)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                            .background(colors.accentSoft)
                            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                            .padding(.top, 4)
                    }
                    .plasmaScreenReveal(order: 1)
                }
                .padding(OutflowDimens.screenHorizontal)
            }

            if let onViewBudgets {
                OutflowPrimaryButton(title: "View budgets", action: onViewBudgets)
                    .padding(.horizontal, OutflowDimens.screenHorizontal)
                    .padding(.vertical, 12)
            }
        }
        .background(colors.background.ignoresSafeArea())
        .navigationTitle("Safe to spend")
        .outflowInlineTitle()
    }

    private func statRow(_ label: String, _ value: String, valueColor: Color? = nil) -> some View {
        HStack {
            Text(label).font(.system(size: 14)).foregroundStyle(colors.inkSecondary)
            Spacer()
            Text(value)
                .font(.system(size: 15, weight: .bold).monospacedDigit())
                .foregroundStyle(valueColor ?? colors.inkPrimary)
        }
    }
}
