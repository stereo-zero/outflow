import SwiftUI
import OutflowCore

// MARK: - 07 & 08 · Analytics (Week / Month / Year + Period Stepper + Donut + Insight + Trend + Tappable Heatmap)

enum AnalyticsRangeMode: String, CaseIterable, Identifiable {
    case week = "Week"
    case month = "Month"
    case year = "Year"

    var id: String { rawValue }
}

struct AnalyticsView: View {
    @EnvironmentObject private var store: OutflowStore
    @Environment(\.outflowColors) private var colors

    let onOpenCategoryTransactions: (String) -> Void

    @State private var mode: AnalyticsRangeMode = .month
    @State private var periodOffset: Int = 0 // 0 = current, -1 = previous, etc.
    @State private var selectedSliceId: String? = nil
    @State private var selectedHeatmapDay: HeatmapDay? = nil
    @State private var cachedAnalytics = PeriodAnalytics()
    @State private var cachedBars: [DailySpendPoint] = []
    @State private var cachedHeatmap: [HeatmapDay] = []
    @State private var periodTitle: String = ""

    private static let monthYearFormatter: DateFormatter = {
        let df = DateFormatter()
        df.dateFormat = "MMM yyyy"
        return df
    }()

    var body: some View {
        let privateMode = store.preferences.privateMode

        ScrollView(showsIndicators: false) {
            LazyVStack(alignment: .leading, spacing: OutflowDimens.sectionGap) {
                Text("Analytics")
                    .font(.system(size: 26, weight: .bold))
                    .foregroundStyle(colors.inkPrimary)

                // Week / Month / Year pill selector (matches screen 07!)
                HStack(spacing: 4) {
                    ForEach(AnalyticsRangeMode.allCases) { m in
                        let active = mode == m
                        Button {
                            OutflowHaptics.selection()
                            withAnimation(OutflowMotionSpecs.segmentSpring) {
                                mode = m
                                periodOffset = 0
                                selectedSliceId = nil
                                selectedHeatmapDay = nil
                            }
                        } label: {
                            Text(m.rawValue)
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundStyle(active ? colors.inkPrimary : colors.inkMuted)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 9)
                                .background(active ? colors.surfaceElevated : Color.clear)
                                .clipShape(Capsule())
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(4)
                .background(colors.surface)
                .overlay(Capsule().stroke(colors.divider, lineWidth: 1))
                .clipShape(Capsule())

                // < Dec 2026 > Period Stepper (matches screen 07!)
                HStack {
                    Button {
                        OutflowHaptics.selection()
                        periodOffset -= 1
                    } label: {
                        Image(systemName: "chevron.left")
                            .font(.system(size: 14, weight: .semibold))
                            .foregroundStyle(colors.inkPrimary)
                            .frame(width: 36, height: 36)
                            .background(colors.surface)
                            .clipShape(Circle())
                    }
                    Spacer()
                    Text(periodTitle)
                        .font(.system(size: 15, weight: .bold))
                        .foregroundStyle(colors.inkPrimary)
                    Spacer()
                    Button {
                        guard periodOffset < 0 else { return }
                        OutflowHaptics.selection()
                        periodOffset += 1
                    } label: {
                        Image(systemName: "chevron.right")
                            .font(.system(size: 14, weight: .semibold))
                            .foregroundStyle(periodOffset < 0 ? colors.inkPrimary : colors.inkMuted.opacity(0.4))
                            .frame(width: 36, height: 36)
                            .background(colors.surface)
                            .clipShape(Circle())
                    }
                    .disabled(periodOffset >= 0)
                }

                // Interactive Category Donut Card (matches screen 07!)
                OutflowCard {
                    Text("Spending by category")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundStyle(colors.inkPrimary)
                    CategoryDonutChart(
                        slices: cachedAnalytics.categoryBreakdown,
                        totalFormatted: IndianRupeeFormatter.formatPaise(cachedAnalytics.totalExpensePaise, masked: privateMode),
                        masked: privateMode,
                        selectedSliceId: $selectedSliceId,
                        onOpenSlice: onOpenCategoryTransactions
                    )
                }

                // Warm AI-Free Insight Callout Card (matches screen 07!)
                insightCallout(privateMode: privateMode)

                // Draggable Spending Trend Card (matches screen 08!)
                OutflowCard {
                    Text("Spending trend")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundStyle(colors.inkPrimary)
                    SpendingTrendChart(points: cachedBars, masked: privateMode)
                }

                // Tappable Spending Heatmap Card with M T W T F S S header (matches screen 08!)
                OutflowCard {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Spending heatmap")
                                .font(.system(size: 16, weight: .bold))
                                .foregroundStyle(colors.inkPrimary)
                            if let sel = selectedHeatmapDay {
                                Text("\(OutflowFormatters.dayMonth.string(from: sel.date.toDate())): \(IndianRupeeFormatter.formatPaise(sel.spendPaise, masked: privateMode))")
                                    .font(.system(size: 12, weight: .semibold))
                                    .foregroundStyle(colors.accentPrimary)
                            } else {
                                Text("Tap any day to inspect total spend")
                                    .font(.system(size: 12))
                                    .foregroundStyle(colors.inkMuted)
                            }
                        }
                        Spacer()
                    }
                    SpendingHeatmap(days: cachedHeatmap, masked: privateMode, selectedDay: $selectedHeatmapDay)
                }
            }
            .padding(.horizontal, OutflowDimens.screenHorizontal)
            .padding(.top, 8)
            .padding(.bottom, OutflowDimens.floatingNavBottomClearance + 16)
        }
        .onAppear(perform: recomputePeriod)
        .onChange(of: mode) { _, _ in recomputePeriod() }
        .onChange(of: periodOffset) { _, _ in recomputePeriod() }
        .onChange(of: store.transactions) { _, _ in recomputePeriod() }
    }

    private func insightCallout(privateMode: Bool) -> some View {
        let top = cachedAnalytics.categoryBreakdown.first
        let title: String
        let bodyText: String
        if let delta = cachedAnalytics.expenseChangePercent {
            let rounded = Int(abs(delta).rounded())
            title = delta >= 0 ? "Spending up \(rounded)% vs prior period" : "Spending down \(rounded)% vs prior period"
            if let top {
                bodyText = "\(top.categoryName) leads at \(Int(top.percentage.rounded()))% of spending (\(IndianRupeeFormatter.formatPaise(top.amountPaise, masked: privateMode)))."
            } else {
                bodyText = "Keep tracking daily to build a clear trend."
            }
        } else {
            title = "Baseline period"
            if let top {
                bodyText = "No spending in the previous period to compare against. \(top.categoryName) leads at \(Int(top.percentage.rounded()))% of spending."
            } else {
                bodyText = "Add transactions in this period to unlock spending comparisons."
            }
        }

        return HStack(alignment: .top, spacing: 12) {
            ZStack {
                Circle().fill(colors.accentPrimary.opacity(0.18)).frame(width: 34, height: 34)
                Image(systemName: "sparkles")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(colors.accentPrimary)
            }
            VStack(alignment: .leading, spacing: 3) {
                Text(title)
                    .font(.system(size: 14, weight: .bold))
                    .foregroundStyle(colors.inkPrimary)
                Text(bodyText)
                    .font(.system(size: 13))
                    .foregroundStyle(colors.inkSecondary)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(16)
        .background(colors.accentSoft)
        .overlay(RoundedRectangle(cornerRadius: 18, style: .continuous).stroke(colors.accentPrimary.opacity(0.25), lineWidth: 1))
        .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
    }

    private func recomputePeriod() {
        let today = SystemClockProvider().today()
        let startDay: LocalDay
        let endDay: LocalDay
        let prevStart: LocalDay
        let prevEnd: LocalDay
        let days: Int
        let heatYear: Int
        let heatMonth: Int

        switch mode {
        case .week:
            endDay = today.addingDays(periodOffset * 7)
            startDay = endDay.addingDays(-6)
            prevEnd = startDay.addingDays(-1)
            prevStart = prevEnd.addingDays(-6)
            days = 7
            periodTitle = "\(OutflowFormatters.dayMonth.string(from: startDay.toDate())) – \(OutflowFormatters.dayMonth.string(from: endDay.toDate()))"
            heatYear = endDay.year
            heatMonth = endDay.month
        case .month:
            let totalMonths = today.year * 12 + (today.month - 1) + periodOffset
            let y = totalMonths / 12
            let m = (totalMonths % 12) + 1
            startDay = LocalDay(year: y, month: m, day: 1)
            endDay = LocalDay(year: y, month: m, day: startDay.daysInMonth())
            let prevTotal = totalMonths - 1
            let py = prevTotal / 12
            let pm = (prevTotal % 12) + 1
            prevStart = LocalDay(year: py, month: pm, day: 1)
            prevEnd = LocalDay(year: py, month: pm, day: prevStart.daysInMonth())
            days = startDay.daysInMonth()
            periodTitle = Self.monthYearFormatter.string(from: startDay.toDate())
            heatYear = y
            heatMonth = m
        case .year:
            let y = today.year + periodOffset
            startDay = LocalDay(year: y, month: 1, day: 1)
            endDay = LocalDay(year: y, month: 12, day: 31)
            prevStart = LocalDay(year: y - 1, month: 1, day: 1)
            prevEnd = LocalDay(year: y - 1, month: 12, day: 31)
            days = 365
            periodTitle = "\(y)"
            heatYear = y
            heatMonth = (y == today.year) ? today.month : 12
        }

        let currentTxs = store.transactions.filter { tx in
            let d = LocalDay.from(epochMs: tx.occurredAtEpochMs)
            return d >= startDay && d <= endDay
        }
        let prevTxs = store.transactions.filter { tx in
            let d = LocalDay.from(epochMs: tx.occurredAtEpochMs)
            return d >= prevStart && d <= prevEnd
        }

        cachedAnalytics = AnalyticsCalculator.computePeriodAnalytics(
            transactions: currentTxs,
            categories: store.categories,
            previousPeriodTransactions: prevTxs,
            periodDays: days
        )
        let barStart = mode == .year ? LocalDay(year: heatYear, month: heatMonth, day: 1) : startDay
        let barEnd = mode == .year ? LocalDay(year: heatYear, month: heatMonth, day: barStart.daysInMonth()) : endDay
        cachedBars = AnalyticsCalculator.computeDailyBars(transactions: currentTxs, startDate: barStart, endDate: barEnd)
        cachedHeatmap = AnalyticsCalculator.computeHeatmap(transactions: store.transactions, year: heatYear, month: heatMonth)
    }
}
