import SwiftUI
import OutflowCore
#if canImport(UIKit)
import UIKit
#endif

// MARK: - Main Tabs

enum OutflowTab: Int, CaseIterable, Identifiable {
    case home = 0
    case transactions = 1
    case analytics = 2
    case budgets = 3

    var id: Int { rawValue }

    var label: String {
        switch self {
        case .home: return "Home"
        case .transactions: return "Transactions"
        case .analytics: return "Analytics"
        case .budgets: return "Budgets"
        }
    }

    var icon: String {
        switch self {
        case .home: return "house"
        case .transactions: return "list.bullet.rectangle"
        case .analytics: return "chart.bar"
        case .budgets: return "wallet.pass"
        }
    }

    var selectedIcon: String {
        switch self {
        case .home: return "house.fill"
        case .transactions: return "list.bullet.rectangle.fill"
        case .analytics: return "chart.bar.fill"
        case .budgets: return "wallet.pass.fill"
        }
    }
}

// MARK: - Official Outflow Logo

struct OutflowLogoMark: View {
    var size: CGFloat = 44
    var animate: Bool = false
    @State private var appeared = false

    var body: some View {
        Group {
            #if canImport(UIKit)
            let bundledURL: URL? = {
                if let url = Bundle.main.url(forResource: "outflow_logo", withExtension: "png") {
                    return url
                }
                #if SWIFT_PACKAGE
                return Bundle.module.url(forResource: "outflow_logo", withExtension: "png")
                #else
                return nil
                #endif
            }()
            if let url = bundledURL, let uiImage = UIImage(contentsOfFile: url.path) {
                Image(uiImage: uiImage)
                    .resizable()
                    .scaledToFit()
            } else {
                fallbackMark
            }
            #else
            fallbackMark
            #endif
        }
        .frame(width: size, height: size)
        .clipShape(RoundedRectangle(cornerRadius: size * 0.22, style: .continuous))
        .scaleEffect(!animate || appeared ? 1.0 : 0.86)
        .opacity(!animate || appeared ? 1.0 : 0.0)
        .onAppear {
            if animate {
                withAnimation(.easeOut(duration: 0.65)) { appeared = true }
            }
        }
        .accessibilityLabel("Outflow logo")
    }

    private var fallbackMark: some View {
        ZStack {
            LinearGradient(
                colors: [Color(hex: "#FF710D"), Color(hex: "#FF9C22")],
                startPoint: .topLeading,
                endPoint: .bottomTrailing
            )
            Image(systemName: "arrow.up.right.circle.fill")
                .font(.system(size: size * 0.55, weight: .bold))
                .foregroundStyle(.white)
        }
    }
}

// MARK: - Press Scale Button Style

struct OutflowPressButtonStyle: ButtonStyle {
    var pressedScale: CGFloat = 0.965

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? pressedScale : 1.0)
            .animation(OutflowMotionSpecs.pressSpring, value: configuration.isPressed)
    }
}

// MARK: - Primary & Secondary Buttons

struct OutflowPrimaryButton: View {
    let title: String
    var enabled: Bool = true
    var isWarning: Bool = false
    var leadingIcon: String? = nil
    let action: () -> Void

    @Environment(\.outflowColors) private var colors

    var body: some View {
        let startColor: Color = !enabled ? colors.divider : (isWarning ? colors.expense : colors.accentPrimary)
        let endColor: Color = !enabled ? colors.divider : (isWarning ? colors.expense.opacity(0.88) : colors.accentSecondary)

        Button {
            OutflowHaptics.light()
            action()
        } label: {
            HStack(spacing: 8) {
                if let icon = leadingIcon {
                    Image(systemName: icon)
                        .font(.system(size: 16, weight: .semibold))
                }
                Text(title)
                    .font(.system(size: 15, weight: .semibold))
            }
            .foregroundStyle(enabled ? Color.white : colors.inkMuted)
            .frame(maxWidth: .infinity)
            .frame(minHeight: 52)
            .background(
                LinearGradient(colors: [startColor, endColor], startPoint: .leading, endPoint: .trailing)
            )
            .clipShape(RoundedRectangle(cornerRadius: OutflowDimens.buttonRadius, style: .continuous))
            .animation(.spring(response: 0.32, dampingFraction: 0.85), value: isWarning)
            .animation(.spring(response: 0.32, dampingFraction: 0.85), value: enabled)
        }
        .buttonStyle(OutflowPressButtonStyle(pressedScale: 0.96))
        .disabled(!enabled)
    }
}

struct OutflowSecondaryButton: View {
    let title: String
    let action: () -> Void
    @Environment(\.outflowColors) private var colors

    var body: some View {
        Button {
            OutflowHaptics.light()
            action()
        } label: {
            Text(title)
                .font(.system(size: 15, weight: .semibold))
                .foregroundStyle(colors.inkPrimary)
                .frame(maxWidth: .infinity)
                .frame(minHeight: 50)
                .background(colors.surface)
                .overlay(
                    RoundedRectangle(cornerRadius: OutflowDimens.buttonRadius, style: .continuous)
                        .stroke(colors.divider, lineWidth: 1)
                )
                .clipShape(RoundedRectangle(cornerRadius: OutflowDimens.buttonRadius, style: .continuous))
        }
        .buttonStyle(OutflowPressButtonStyle(pressedScale: 0.97))
    }
}

// MARK: - Outflow Card

struct OutflowCard<Content: View>: View {
    var padding: CGFloat = OutflowDimens.cardPadding
    var onTap: (() -> Void)? = nil
    @ViewBuilder let content: () -> Content
    @Environment(\.outflowColors) private var colors

    var body: some View {
        let cardBody = VStack(alignment: .leading, spacing: 10) {
            content()
        }
        .padding(padding)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(colors.surface)
        .overlay(
            RoundedRectangle(cornerRadius: OutflowDimens.cardRadius, style: .continuous)
                .stroke(colors.divider.opacity(colors.isDark ? 0.7 : 0.9), lineWidth: 1)
        )
        .clipShape(RoundedRectangle(cornerRadius: OutflowDimens.cardRadius, style: .continuous))

        if let onTap {
            Button(action: {
                OutflowHaptics.light()
                onTap()
            }) {
                cardBody
            }
            .buttonStyle(OutflowPressButtonStyle(pressedScale: 0.978))
        } else {
            cardBody
        }
    }
}

// MARK: - Balance Hero Card

struct BalanceHeroCard: View {
    let totalBalancePaise: Int64
    let subtitle: String
    let privateMode: Bool
    let onTogglePrivateMode: () -> Void
    let onTap: () -> Void

    @Environment(\.outflowColors) private var colors

    var body: some View {
        Button {
            OutflowHaptics.light()
            onTap()
        } label: {
            ZStack(alignment: .topTrailing) {
                // Dark obsidian-to-amber gradient + radial ambient glow
                LinearGradient(
                    colors: [colors.balanceCardStart, colors.balanceCardEnd],
                    startPoint: .topLeading,
                    endPoint: .bottomTrailing
                )
                RadialGradient(
                    colors: [colors.balanceCardGlow.opacity(0.32), .clear],
                    center: .topTrailing,
                    startRadius: 5,
                    endRadius: 200
                )

                VStack(alignment: .leading, spacing: 8) {
                    HStack {
                        Text("Total Balance")
                            .font(.system(size: 13, weight: .medium))
                            .foregroundStyle(Color.white.opacity(0.76))
                        Spacer()
                        Button {
                            OutflowHaptics.selection()
                            onTogglePrivateMode()
                        } label: {
                            Image(systemName: privateMode ? "eye.slash.fill" : "eye.fill")
                                .font(.system(size: 15, weight: .semibold))
                                .foregroundStyle(.white)
                                .frame(width: 40, height: 40)
                                .background(Color.white.opacity(0.14))
                                .clipShape(Circle())
                        }
                        .accessibilityLabel(privateMode ? "Show balance" : "Hide balance")
                    }

                    PlasmaRollingBalanceText(
                        amountPaise: totalBalancePaise,
                        privateMode: privateMode,
                        font: .system(size: 34, weight: .bold),
                        color: .white
                    )

                    Text(subtitle)
                        .font(.system(size: 12, weight: .medium))
                        .foregroundStyle(Color.white.opacity(0.68))
                        .padding(.top, 2)
                }
                .padding(22)
            }
            .frame(maxWidth: .infinity)
            .clipShape(RoundedRectangle(cornerRadius: OutflowDimens.balanceCardRadius, style: .continuous))
            .compositingGroup()
            .shadow(color: colors.balanceCardGlow.opacity(colors.isDark ? 0.16 : 0.12), radius: 8, y: 4)
        }
        .buttonStyle(OutflowPressButtonStyle(pressedScale: 0.975))
    }
}

// MARK: - Income / Expense Row

struct IncomeExpenseRow: View {
    let incomeFormatted: String
    let expenseFormatted: String
    let onIncomeTap: () -> Void
    let onExpenseTap: () -> Void

    @Environment(\.outflowColors) private var colors

    var body: some View {
        HStack(spacing: OutflowDimens.itemGap) {
            statTile(
                title: "Income",
                value: incomeFormatted,
                icon: "arrow.down.left",
                tint: colors.income,
                softTint: colors.incomeSoft,
                action: onIncomeTap
            )
            statTile(
                title: "Expenses",
                value: expenseFormatted,
                icon: "arrow.up.right",
                tint: colors.expense,
                softTint: colors.expenseSoft,
                action: onExpenseTap
            )
        }
    }

    private func statTile(title: String, value: String, icon: String, tint: Color, softTint: Color, action: @escaping () -> Void) -> some View {
        OutflowCard(padding: 16, onTap: action) {
            HStack(spacing: 10) {
                ZStack {
                    Circle().fill(softTint).frame(width: 34, height: 34)
                    Image(systemName: icon)
                        .font(.system(size: 14, weight: .bold))
                        .foregroundStyle(tint)
                }
                VStack(alignment: .leading, spacing: 2) {
                    Text(title)
                        .font(.system(size: 12, weight: .medium))
                        .foregroundStyle(colors.inkMuted)
                    Text(value)
                        .font(.system(size: 16, weight: .bold).monospacedDigit())
                        .foregroundStyle(colors.inkPrimary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.75)
                }
            }
        }
    }
}

// MARK: - OutflowCategory Icon Badge (SF Symbols mapping for all 20 Android categories)

struct CategoryIconBadge: View {
    let iconKey: String
    let colorHex: String
    var size: CGFloat = 42

    var body: some View {
        let color = Color(hex: colorHex)
        ZStack {
            RoundedRectangle(cornerRadius: size * 0.32, style: .continuous)
                .fill(color.opacity(0.15))
                .frame(width: size, height: size)
            Image(systemName: Self.sfSymbol(for: iconKey))
                .font(.system(size: size * 0.44, weight: .semibold))
                .foregroundStyle(color)
        }
    }

    static func sfSymbol(for key: String) -> String {
        switch key {
        case "restaurant": return "fork.knife"
        case "directions_car": return "car.fill"
        case "shopping_bag": return "bag.fill"
        case "play_circle": return "play.circle.fill"
        case "receipt_long": return "doc.text.fill"
        case "school": return "graduationcap.fill"
        case "local_hospital": return "cross.case.fill"
        case "flight": return "airplane"
        case "local_grocery_store": return "cart.fill"
        case "autorenew": return "arrow.triangle.2.circlepath"
        case "spa": return "sparkles"
        case "family_restroom": return "person.2.fill"
        case "trending_up": return "chart.line.uptrend.xyaxis"
        case "swap_horiz": return "arrow.left.arrow.right"
        case "payments": return "banknote.fill"
        case "work": return "briefcase.fill"
        case "replay": return "arrow.uturn.backward.circle.fill"
        case "account_balance": return "building.columns.fill"
        case "add_card": return "creditcard.fill"
        case "savings": return "target"
        default: return "square.grid.2x2.fill"
        }
    }
}

// MARK: - OutflowTransaction Row

struct TransactionRowItem: View {
    let transaction: OutflowTransaction
    let category: OutflowCategory?
    let privateMode: Bool
    var onTap: (() -> Void)? = nil

    @Environment(\.outflowColors) private var colors

    var body: some View {
        let dateStr = OutflowFormatters.txShort.string(from: Date(timeIntervalSince1970: Double(transaction.occurredAtEpochMs) / 1000.0))
        let isIncome = transaction.direction == .income
        let sign = isIncome ? "+" : "-"
        let formatted = privateMode ? IndianRupeeFormatter.maskedDisplay : "\(sign)\(IndianRupeeFormatter.formatPaise(transaction.amountPaise))"

        let row = HStack(spacing: 12) {
            CategoryIconBadge(
                iconKey: category?.iconKey ?? "category",
                colorHex: category?.colorHex ?? "#FF710D"
            )
            VStack(alignment: .leading, spacing: 3) {
                Text(transaction.normalizedMerchant)
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(colors.inkPrimary)
                    .lineLimit(1)
                Text("\(category?.name ?? "Others") · \(dateStr)")
                    .font(.system(size: 12))
                    .foregroundStyle(colors.inkMuted)
                    .lineLimit(1)
            }
            Spacer()
            VStack(alignment: .trailing, spacing: 2) {
                Text(formatted)
                    .font(.system(size: 15, weight: .bold).monospacedDigit())
                    .foregroundStyle(isIncome ? colors.income : colors.inkPrimary)
                Text(transaction.paymentMethod.displayName)
                    .font(.system(size: 11, weight: .medium))
                    .foregroundStyle(colors.inkMuted)
            }
        }
        .padding(.vertical, 6)
        .contentShape(Rectangle())

        if let onTap {
            Button(action: onTap) { row }
                .buttonStyle(.plain)
        } else {
            row
        }
    }
}

// MARK: - Empty State Card

struct EmptyStateCard: View {
    let icon: String
    let title: String
    let subtitle: String
    var actionTitle: String? = nil
    var action: (() -> Void)? = nil

    @Environment(\.outflowColors) private var colors

    var body: some View {
        OutflowCard {
            VStack(spacing: 10) {
                Image(systemName: icon)
                    .font(.system(size: 28, weight: .semibold))
                    .foregroundStyle(colors.accentPrimary)
                Text(title)
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundStyle(colors.inkPrimary)
                Text(subtitle)
                    .font(.system(size: 13))
                    .foregroundStyle(colors.inkMuted)
                    .multilineTextAlignment(.center)
                if let actionTitle, let action {
                    OutflowPrimaryButton(title: actionTitle, action: action)
                        .padding(.top, 6)
                }
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 8)
        }
    }
}

// MARK: - Floating Liquid Pill Bottom Nav Bar (with finger scrubbing!)

struct FloatingPillNavBar: View {
    @Binding var selectedTab: OutflowTab
    @Environment(\.outflowColors) private var colors
    @State private var isScrubbing = false
    @State private var scrubProgress: CGFloat = 0
    @State private var lastHapticIndex: Int = 0

    var body: some View {
        let tabs = OutflowTab.allCases
        let activeProgress = isScrubbing ? scrubProgress : CGFloat(selectedTab.rawValue)

        GeometryReader { geo in
            let horizontalInset: CGFloat = 6
            let innerWidth = max(1, geo.size.width - horizontalInset * 2)
            let slotWidth = innerWidth / CGFloat(tabs.count)
            let indicatorOffset = horizontalInset + activeProgress * slotWidth

            ZStack(alignment: .leading) {
                // Pill glass/surface background
                Capsule()
                    .fill(colors.isDark ? colors.surfaceElevated.opacity(0.94) : Color.white.opacity(0.96))
                    .overlay(
                        Capsule().stroke(colors.divider.opacity(0.85), lineWidth: 1)
                    )
                    .shadow(color: Color.black.opacity(colors.isDark ? 0.26 : 0.08), radius: 8, y: 4)

                // Liquid translucent accent pill highlight (matches reference board)
                Capsule()
                    .fill(colors.accentPrimary.opacity(colors.isDark ? 0.22 : 0.14))
                    .frame(width: slotWidth, height: 48)
                    .scaleEffect(x: isScrubbing ? 1.07 : 1.0, y: isScrubbing ? 1.08 : 1.0)
                    .offset(x: indicatorOffset)
                    .animation(isScrubbing ? .interactiveSpring(response: 0.16, dampingFraction: 0.72) : OutflowMotionSpecs.segmentSpring, value: activeProgress)
                    .animation(.spring(response: 0.25, dampingFraction: 0.65), value: isScrubbing)

                // Tab items
                HStack(spacing: 0) {
                    ForEach(tabs) { tab in
                        let isSelected = Int(activeProgress.rounded()) == tab.rawValue
                        Button {
                            OutflowHaptics.selection()
                            withAnimation(OutflowMotionSpecs.tabSpring) {
                                selectedTab = tab
                            }
                        } label: {
                            VStack(spacing: 3) {
                                Image(systemName: isSelected ? tab.selectedIcon : tab.icon)
                                    .font(.system(size: 18, weight: .semibold))
                                Text(tab.label)
                                    .font(.system(size: 10, weight: .semibold))
                                    .lineLimit(1)
                            }
                            .foregroundStyle(isSelected ? colors.accentPrimary : colors.inkMuted)
                            .frame(maxWidth: .infinity, maxHeight: .infinity)
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel(tab.label)
                    }
                }
                .padding(.horizontal, horizontalInset)
            }
            .gesture(
                DragGesture(minimumDistance: 8)
                    .onChanged { value in
                        let relX = value.location.x - horizontalInset - slotWidth / 2
                        let prog = max(0, min(CGFloat(tabs.count - 1), relX / slotWidth))
                        isScrubbing = true
                        scrubProgress = prog
                        let snapped = Int(prog.rounded())
                        if snapped != lastHapticIndex, let newTab = OutflowTab(rawValue: snapped) {
                            lastHapticIndex = snapped
                            OutflowHaptics.selection()
                            withAnimation(OutflowMotionSpecs.tabSpring) {
                                selectedTab = newTab
                            }
                        }
                    }
                    .onEnded { _ in
                        isScrubbing = false
                    }
            )
        }
        .frame(height: 62)
        .padding(.horizontal, 20)
        .padding(.bottom, 10)
    }
}
