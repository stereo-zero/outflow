import SwiftUI

struct OutflowColors: Equatable {
    let isDark: Bool
    let accentPrimary: Color
    let accentSecondary: Color
    let accentDeep: Color
    let accentSoft: Color
    let background: Color
    let backgroundSecondary: Color
    let surface: Color
    let surfaceElevated: Color
    let inkPrimary: Color
    let inkSecondary: Color
    let inkMuted: Color
    let divider: Color
    let balanceCardStart: Color
    let balanceCardEnd: Color
    let balanceCardGlow: Color
    let income: Color
    let incomeSoft: Color
    let expense: Color
    let expenseSoft: Color
    let warning: Color
    let warningSoft: Color

    static let light = OutflowColors(
        isDark: false,
        accentPrimary: Color(hex: "#FF710D"),
        accentSecondary: Color(hex: "#FF9C22"),
        accentDeep: Color(hex: "#FF5C00"),
        accentSoft: Color(hex: "#FFF2E8"),
        background: Color(hex: "#FAF9FC"),
        backgroundSecondary: Color(hex: "#F4F3F9"),
        surface: Color(hex: "#FFFFFF"),
        surfaceElevated: Color(hex: "#FFFFFF"),
        inkPrimary: Color(hex: "#14131D"),
        inkSecondary: Color(hex: "#606071"),
        inkMuted: Color(hex: "#8E8E9F"),
        divider: Color(hex: "#ECEAF3"),
        balanceCardStart: Color(hex: "#1A1926"),
        balanceCardEnd: Color(hex: "#2B1911"),
        balanceCardGlow: Color(hex: "#FF6A00"),
        income: Color(hex: "#11844E"),
        incomeSoft: Color(hex: "#E6F6EE"),
        expense: Color(hex: "#D73434"),
        expenseSoft: Color(hex: "#FCEAEA"),
        warning: Color(hex: "#E88B00"),
        warningSoft: Color(hex: "#FFF4E0")
    )

    static let dark = OutflowColors(
        isDark: true,
        accentPrimary: Color(hex: "#FF710D"),
        accentSecondary: Color(hex: "#FF9C22"),
        accentDeep: Color(hex: "#FF5C00"),
        accentSoft: Color(hex: "#2E1E14"),
        background: Color(hex: "#0E0D14"),
        backgroundSecondary: Color(hex: "#171622"),
        surface: Color(hex: "#1E1D2B"),
        surfaceElevated: Color(hex: "#262536"),
        inkPrimary: Color(hex: "#F7F6FB"),
        inkSecondary: Color(hex: "#A8A7B8"),
        inkMuted: Color(hex: "#77768A"),
        divider: Color(hex: "#2C2B3D"),
        balanceCardStart: Color(hex: "#191824"),
        balanceCardEnd: Color(hex: "#381D0F"),
        balanceCardGlow: Color(hex: "#FF710D"),
        income: Color(hex: "#24B36B"),
        incomeSoft: Color(hex: "#132D22"),
        expense: Color(hex: "#EF5350"),
        expenseSoft: Color(hex: "#33181A"),
        warning: Color(hex: "#FFA726"),
        warningSoft: Color(hex: "#332614")
    )

    static func resolve(isDark: Bool, accentHex: String) -> OutflowColors {
        let base = isDark ? dark : light
        if accentHex.trimmingCharacters(in: .whitespacesAndNewlines).uppercased() == "#FF710D" {
            return base
        }
        let primary = Color(hex: accentHex)
        let secondary = Color.lerp(primary, .white, t: 0.22)
        let deep = Color.lerp(primary, .black, t: 0.16)
        let soft = isDark ? Color.lerp(base.surface, primary, t: 0.18) : Color.lerp(.white, primary, t: 0.12)
        let cardEnd = Color.lerp(base.balanceCardStart, primary, t: isDark ? 0.24 : 0.18)
        return OutflowColors(
            isDark: base.isDark,
            accentPrimary: primary,
            accentSecondary: secondary,
            accentDeep: deep,
            accentSoft: soft,
            background: base.background,
            backgroundSecondary: base.backgroundSecondary,
            surface: base.surface,
            surfaceElevated: base.surfaceElevated,
            inkPrimary: base.inkPrimary,
            inkSecondary: base.inkSecondary,
            inkMuted: base.inkMuted,
            divider: base.divider,
            balanceCardStart: base.balanceCardStart,
            balanceCardEnd: cardEnd,
            balanceCardGlow: primary,
            income: base.income,
            incomeSoft: base.incomeSoft,
            expense: base.expense,
            expenseSoft: base.expenseSoft,
            warning: base.warning,
            warningSoft: base.warningSoft
        )
    }
}

struct AccentPreset: Identifiable, Equatable {
    var id: String { hex }
    let name: String
    let hex: String

    static let all: [AccentPreset] = [
        AccentPreset(name: "Outflow Orange", hex: "#FF710D"),
        AccentPreset(name: "Ocean Blue", hex: "#3085F5"),
        AccentPreset(name: "Emerald", hex: "#11844E"),
        AccentPreset(name: "Royal Violet", hex: "#9560F7"),
        AccentPreset(name: "Rose Pink", hex: "#EC4899"),
        AccentPreset(name: "Teal", hex: "#14B8A6")
    ]
}

enum OutflowDimens {
    static let screenHorizontal: CGFloat = 20
    static let cardPadding: CGFloat = 18
    static let sectionGap: CGFloat = 16
    static let itemGap: CGFloat = 12
    static let cardRadius: CGFloat = 22
    static let balanceCardRadius: CGFloat = 24
    static let buttonRadius: CGFloat = 28
    static let inputRadius: CGFloat = 16
    static let chipRadius: CGFloat = 14
    static let floatingNavBottomClearance: CGFloat = 104
}

private struct OutflowColorsKey: EnvironmentKey {
    static let defaultValue: OutflowColors = .light
}

private struct OutflowReducedMotionKey: EnvironmentKey {
    static let defaultValue: Bool = false
}

extension EnvironmentValues {
    var outflowColors: OutflowColors {
        get { self[OutflowColorsKey.self] }
        set { self[OutflowColorsKey.self] = newValue }
    }

    var outflowReducedMotion: Bool {
        get { self[OutflowReducedMotionKey.self] }
        set { self[OutflowReducedMotionKey.self] = newValue }
    }
}

extension Color {
    init(hex: String) {
        let cleaned = hex.trimmingCharacters(in: .whitespacesAndNewlines).replacingOccurrences(of: "#", with: "")
        var int: UInt64 = 0
        Scanner(string: cleaned).scanHexInt64(&int)
        let r, g, b, a: UInt64
        switch cleaned.count {
        case 6:
            (a, r, g, b) = (255, (int >> 16) & 0xFF, (int >> 8) & 0xFF, int & 0xFF)
        case 8:
            (a, r, g, b) = ((int >> 24) & 0xFF, (int >> 16) & 0xFF, (int >> 8) & 0xFF, int & 0xFF)
        default:
            (a, r, g, b) = (255, 255, 113, 13)
        }
        self.init(.sRGB, red: Double(r) / 255, green: Double(g) / 255, blue: Double(b) / 255, opacity: Double(a) / 255)
    }

    static func lerp(_ a: Color, _ b: Color, t: CGFloat) -> Color {
        #if canImport(UIKit)
        let clamped = max(0, min(1, t))
        var r1: CGFloat = 0, g1: CGFloat = 0, b1: CGFloat = 0, a1: CGFloat = 0
        var r2: CGFloat = 0, g2: CGFloat = 0, b2: CGFloat = 0, a2: CGFloat = 0
        UIColor(a).getRed(&r1, green: &g1, blue: &b1, alpha: &a1)
        UIColor(b).getRed(&r2, green: &g2, blue: &b2, alpha: &a2)
        return Color(
            .sRGB,
            red: Double(r1 + (r2 - r1) * clamped),
            green: Double(g1 + (g2 - g1) * clamped),
            blue: Double(b1 + (b2 - b1) * clamped),
            opacity: Double(a1 + (a2 - a1) * clamped)
        )
        #else
        return a
        #endif
    }
}

enum OutflowHaptics {
    static var isEnabled: Bool = true

    static func light() {
        guard isEnabled else { return }
        #if canImport(UIKit)
        UIImpactFeedbackGenerator(style: .light).impactOccurred()
        #endif
    }

    static func selection() {
        guard isEnabled else { return }
        #if canImport(UIKit)
        UISelectionFeedbackGenerator().selectionChanged()
        #endif
    }

    static func error() {
        guard isEnabled else { return }
        #if canImport(UIKit)
        UINotificationFeedbackGenerator().notificationOccurred(.error)
        #endif
    }

    static func success() {
        guard isEnabled else { return }
        #if canImport(UIKit)
        UINotificationFeedbackGenerator().notificationOccurred(.success)
        #endif
    }
}

enum OutflowToolbarPlacement {
    static var trailing: ToolbarItemPlacement {
        #if os(iOS)
        return .topBarTrailing
        #else
        return .automatic
        #endif
    }
}

extension View {
    @ViewBuilder
    func outflowInlineTitle() -> some View {
        #if os(iOS)
        self.navigationBarTitleDisplayMode(.inline)
        #else
        self
        #endif
    }

    @ViewBuilder
    func outflowDecimalKeyboard() -> some View {
        #if os(iOS)
        self.keyboardType(.decimalPad)
        #else
        self
        #endif
    }

    @ViewBuilder
    func outflowNumberKeyboard() -> some View {
        #if os(iOS)
        self.keyboardType(.numberPad)
        #else
        self
        #endif
    }

    @ViewBuilder
    func outflowInsetGroupedList() -> some View {
        #if os(iOS)
        self.listStyle(.insetGrouped)
        #else
        self.listStyle(.inset)
        #endif
    }

    @ViewBuilder
    func outflowPageTabStyle() -> some View {
        #if os(iOS)
        self.tabViewStyle(.page(indexDisplayMode: .never))
        #else
        self
        #endif
    }
}
