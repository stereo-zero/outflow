import SwiftUI
import OutflowCore

enum OutflowMotionSpecs {
    static let tabSpring = Animation.spring(response: 0.34, dampingFraction: 0.88)
    static let segmentSpring = Animation.spring(response: 0.30, dampingFraction: 0.86)
    static let pressSpring = Animation.spring(response: 0.20, dampingFraction: 0.70)
    static let digitPopSpring = Animation.spring(response: 0.24, dampingFraction: 0.72)
}

// MARK: - Lightweight GPU Screen Reveal (pure transform + opacity, zero 3D perspective overhead)

struct PlasmaScreenRevealModifier: ViewModifier {
    let order: Int
    let isHero: Bool
    @Environment(\.outflowReducedMotion) private var reducedMotion
    @State private var revealed = false

    func body(content: Content) -> some View {
        content
            .offset(y: revealed || reducedMotion ? 0 : (isHero ? 16 : 12))
            .scaleEffect(revealed || reducedMotion ? 1 : (isHero ? 0.96 : 0.98))
            .opacity(revealed || reducedMotion ? 1 : 0)
            .onAppear {
                guard !revealed else { return }
                if reducedMotion {
                    revealed = true
                } else {
                    let delay = Double(min(order, 5)) * 0.03
                    withAnimation(OutflowMotionSpecs.tabSpring.delay(delay)) {
                        revealed = true
                    }
                }
            }
    }
}

extension View {
    func plasmaScreenReveal(order: Int = 0, isHero: Bool = false) -> some View {
        modifier(PlasmaScreenRevealModifier(order: order, isHero: isHero))
    }
}

// MARK: - 120fps Rolling Balance Text (native GPU numericText, zero per-frame Gaussian blur pass)

struct PlasmaRollingBalanceText: View {
    let amountPaise: Int64
    let privateMode: Bool
    let font: Font
    let color: Color

    @Environment(\.outflowReducedMotion) private var reducedMotion

    var body: some View {
        let formatted = IndianRupeeFormatter.formatPaise(amountPaise, masked: privateMode)
        Text(formatted)
            .font(font.monospacedDigit())
            .foregroundStyle(color)
            .lineLimit(1)
            .minimumScaleFactor(0.7)
            .contentTransition(reducedMotion ? .identity : .numericText(countsDown: false))
            .animation(reducedMotion ? nil : .spring(response: 0.38, dampingFraction: 0.84), value: formatted)
    }
}

// MARK: - 120fps Live Amount Typing Display (zero per-char view thrashing, crisp numericText + shake)

struct PlasmaTypedAmountDisplay: View {
    let rawInput: String
    let isWarning: Bool
    let activeColor: Color
    let mutedColor: Color

    @Environment(\.outflowReducedMotion) private var reducedMotion
    @State private var shakeX: CGFloat = 0

    var body: some View {
        let formatted = IndianRupeeFormatter.formatLiveIndianAmountInput(rawInput)
        let isEmpty = rawInput.isEmpty || rawInput == "0"
        let displayColor = isEmpty ? mutedColor : activeColor
        let lengthScale: CGFloat = formatted.count >= 12 ? 0.72 : (formatted.count >= 10 ? 0.82 : (formatted.count >= 8 ? 0.90 : 1.0))

        Text(formatted)
            .font(.system(size: 46, weight: .bold).monospacedDigit())
            .foregroundStyle(displayColor)
            .lineLimit(1)
            .minimumScaleFactor(0.65)
            .contentTransition(reducedMotion ? .identity : .numericText())
            .scaleEffect(lengthScale)
            .offset(x: shakeX)
            .animation(reducedMotion ? nil : OutflowMotionSpecs.digitPopSpring, value: formatted)
            .animation(reducedMotion ? nil : .easeInOut(duration: 0.18), value: isWarning)
            .onChange(of: isWarning) { _, warning in
                if warning && !reducedMotion { triggerErrorShake() }
            }
    }

    private func triggerErrorShake() {
        OutflowHaptics.error()
        let offsets: [CGFloat] = [10, -8, 5, 0]
        for (i, target) in offsets.enumerated() {
            DispatchQueue.main.asyncAfter(deadline: .now() + Double(i) * 0.04) {
                withAnimation(.spring(response: 0.11, dampingFraction: 0.58)) {
                    shakeX = target
                }
            }
        }
    }
}

// MARK: - GPU-Composited Ambient Backdrop

struct PlasmaAmbientBackdrop: View {
    let pageProgress: CGFloat
    @Environment(\.outflowColors) private var colors

    var body: some View {
        let tints: [Color] = [
            colors.accentPrimary,
            Color(hex: "#3085F5"),
            Color(hex: "#9560F7"),
            Color(hex: "#11844E")
        ]
        let idx = max(0, min(tints.count - 1, Int(pageProgress.rounded())))
        let tint = tints[idx]
        let alpha = colors.isDark ? 0.15 : 0.10

        RadialGradient(
            gradient: Gradient(colors: [
                tint.opacity(alpha),
                tint.opacity(alpha * 0.30),
                Color.clear
            ]),
            center: UnitPoint(x: 0.5, y: -0.15),
            startRadius: 10,
            endRadius: 300
        )
        .frame(height: 240)
        .frame(maxWidth: .infinity)
        .drawingGroup()
        .allowsHitTesting(false)
        .animation(.easeOut(duration: 0.25), value: idx)
    }
}
