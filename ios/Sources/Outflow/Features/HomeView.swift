import SwiftUI
import OutflowCore

struct HomeView: View {
    @EnvironmentObject private var store: OutflowStore
    @Environment(\.outflowColors) private var colors

    let onAddExpense: () -> Void
    let onOpenAnalytics: () -> Void
    let onOpenSafeToSpend: () -> Void
    let onOpenTransactions: () -> Void
    let onOpenTransactionDetail: (OutflowTransaction) -> Void
    let onOpenAccounts: () -> Void
    let onOpenInsights: () -> Void
    let onOpenSettings: () -> Void

    var body: some View {
        let privateMode = store.preferences.privateMode
        let safe = store.safeToSpend
        let chartEntries = store.last14DayBars

        ScrollView(showsIndicators: false) {
            LazyVStack(alignment: .leading, spacing: OutflowDimens.sectionGap) {
                // Header row: Logo + Add expense pill + Insights + Settings
                HStack {
                    OutflowLogoMark(size: 34)
                    Spacer()
                    HStack(spacing: 8) {
                        Button {
                            OutflowHaptics.light()
                            onAddExpense()
                        } label: {
                            HStack(spacing: 4) {
                                Image(systemName: "plus")
                                    .font(.system(size: 13, weight: .bold))
                                Text("Add expense")
                                    .font(.system(size: 13, weight: .semibold))
                            }
                            .foregroundStyle(.white)
                            .padding(.horizontal, 14)
                            .padding(.vertical, 9)
                            .background(
                                LinearGradient(
                                    colors: [colors.accentPrimary, colors.accentSecondary],
                                    startPoint: .leading,
                                    endPoint: .trailing
                                )
                            )
                            .clipShape(Capsule())
                        }
                        .buttonStyle(OutflowPressButtonStyle(pressedScale: 0.95))

                        headerIconButton(icon: "bell", label: "Insights & alerts", action: onOpenInsights)
                        headerIconButton(icon: "person", label: "Profile & settings", action: onOpenSettings)
                    }
                }

                // Dynamic greeting
                VStack(alignment: .leading, spacing: 2) {
                    let suffix = store.preferences.userName.isEmpty ? "" : ", \(store.preferences.userName)"
                    Text("\(store.greeting)\(suffix)")
                        .font(.system(size: 24, weight: .bold))
                        .foregroundStyle(colors.inkPrimary)
                    Text(store.currentMonthLabel)
                        .font(.system(size: 13))
                        .foregroundStyle(colors.inkMuted)
                }

                // Balance Hero Card
                BalanceHeroCard(
                    totalBalancePaise: store.totalBalancePaise,
                    subtitle: store.activeAccounts.isEmpty
                        ? "Tap to set up your accounts"
                        : "Across \(store.activeAccounts.count) \(store.activeAccounts.count == 1 ? "account" : "accounts") · Tap to manage",
                    privateMode: privateMode,
                    onTogglePrivateMode: store.togglePrivateMode,
                    onTap: onOpenAccounts
                )

                // Income & Expenses Row
                IncomeExpenseRow(
                    incomeFormatted: IndianRupeeFormatter.formatPaise(store.monthlyIncomePaise, masked: privateMode),
                    expenseFormatted: IndianRupeeFormatter.formatPaise(store.monthlyExpensePaise, masked: privateMode),
                    onIncomeTap: onOpenTransactions,
                    onExpenseTap: onOpenAnalytics
                )

                // Safe to Spend Card
                OutflowCard(onTap: onOpenSafeToSpend) {
                    HStack {
                        VStack(alignment: .leading, spacing: 3) {
                            Text("Safe to spend today")
                                .font(.system(size: 13, weight: .medium))
                                .foregroundStyle(colors.inkMuted)
                            Text(IndianRupeeFormatter.formatPaise(safe.remainingTodayPaise, masked: privateMode))
                                .font(.system(size: 26, weight: .bold).monospacedDigit())
                                .foregroundStyle(safe.overspentPaise > 0 ? colors.expense : colors.inkPrimary)
                        }
                        Spacer()
                        VStack(alignment: .trailing, spacing: 2) {
                            Text("\(safe.remainingDays)d left")
                                .font(.system(size: 12, weight: .semibold))
                                .foregroundStyle(colors.accentPrimary)
                                .padding(.horizontal, 10)
                                .padding(.vertical, 4)
                                .background(colors.accentSoft)
                                .clipShape(Capsule())
                            if safe.monthlyBudgetPaise > 0 {
                                Text("\(safe.utilizationPercent)% used")
                                    .font(.system(size: 11))
                                    .foregroundStyle(colors.inkMuted)
                            }
                        }
                    }
                    if safe.monthlyBudgetPaise > 0 {
                        ProgressView(value: min(1.0, Double(safe.utilizationPercent) / 100.0))
                            .tint(safe.overspentPaise > 0 ? colors.expense : colors.accentPrimary)
                    } else {
                        Text("Tap to set a monthly budget")
                            .font(.system(size: 12))
                            .foregroundStyle(colors.accentPrimary)
                    }
                }

                // 14-day Spending Bar Chart Card
                OutflowCard(onTap: onOpenAnalytics) {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Monthly spending")
                                .font(.system(size: 16, weight: .bold))
                                .foregroundStyle(colors.inkPrimary)
                            Text("Last 14 days")
                                .font(.system(size: 12))
                                .foregroundStyle(colors.inkMuted)
                        }
                        Spacer()
                        Image(systemName: "chevron.right")
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundStyle(colors.inkMuted)
                    }
                    MonthlyBarChart(entries: chartEntries, masked: privateMode, onTapChart: onOpenAnalytics)
                }

                // Recent Transactions
                VStack(alignment: .leading, spacing: 10) {
                    HStack {
                        Text("Recent transactions")
                            .font(.system(size: 17, weight: .bold))
                            .foregroundStyle(colors.inkPrimary)
                        Spacer()
                        Button("See all", action: onOpenTransactions)
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundStyle(colors.accentPrimary)
                    }

                    if store.transactions.isEmpty {
                        EmptyStateCard(
                            icon: "tray",
                            title: "No transactions yet",
                            subtitle: "Add your first expense manually, scan a UPI receipt, or import a bank CSV.",
                            actionTitle: "Add expense",
                            action: onAddExpense
                        )
                    } else {
                        OutflowCard(padding: 14) {
                            ForEach(Array(store.transactions.prefix(5).enumerated()), id: \.element.id) { idx, tx in
                                TransactionRowItem(
                                    transaction: tx,
                                    category: store.category(for: tx.categoryId),
                                    privateMode: privateMode
                                ) {
                                    onOpenTransactionDetail(tx)
                                }
                                if idx < min(4, store.transactions.count - 1) {
                                    Divider().overlay(colors.divider)
                                }
                            }
                        }
                    }
                }
            }
            .padding(.horizontal, OutflowDimens.screenHorizontal)
            .padding(.top, 8)
            .padding(.bottom, OutflowDimens.floatingNavBottomClearance + 16)
        }
    }

    private func headerIconButton(icon: String, label: String, action: @escaping () -> Void) -> some View {
        Button {
            OutflowHaptics.light()
            action()
        } label: {
            Image(systemName: icon)
                .font(.system(size: 17, weight: .semibold))
                .foregroundStyle(colors.inkPrimary)
                .frame(width: 40, height: 40)
                .background(colors.surface)
                .clipShape(Circle())
                .overlay(Circle().stroke(colors.divider, lineWidth: 1))
        }
        .accessibilityLabel(label)
    }
}
