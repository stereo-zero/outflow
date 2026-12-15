import SwiftUI

struct AppLockView: View {
    let biometricEnabled: Bool
    let onUnlocked: () -> Void

    @Environment(\.outflowColors) private var colors
    @Environment(\.outflowReducedMotion) private var reducedMotion
    @State private var enteredPin = ""
    @State private var errorMessage: String? = nil
    @State private var shakeX: CGFloat = 0
    @State private var verifiedGlow = false
    @State private var liftingOut = false
    @State private var lockoutSeconds: Int = OutflowSecurity.remainingLockoutSeconds()

    private let keys: [[String]] = [
        ["1", "2", "3"],
        ["4", "5", "6"],
        ["7", "8", "9"],
        ["bio", "0", "del"]
    ]

    var body: some View {
        ZStack {
            colors.background.ignoresSafeArea()
            PlasmaAmbientBackdrop(pageProgress: 0)
                .frame(maxHeight: .infinity, alignment: .top)
                .ignoresSafeArea()

            VStack(spacing: 28) {
                Spacer()
                OutflowLogoMark(size: 64)
                VStack(spacing: 6) {
                    Text("Unlock Outflow")
                        .font(.system(size: 24, weight: .bold))
                        .foregroundStyle(colors.inkPrimary)
                    Text(verifiedGlow ? "Unlocked" : (lockoutSeconds > 0 ? "Too many attempts. Try again in \(lockoutSeconds)s." : (errorMessage ?? "Enter your 4-digit PIN")))
                        .font(.system(size: 14))
                        .foregroundStyle(verifiedGlow ? colors.income : ((errorMessage != nil || lockoutSeconds > 0) ? colors.expense : colors.inkMuted))
                }

                // Animated 4-dot PIN indicator (pops & glows green on 4th valid digit!)
                HStack(spacing: 18) {
                    ForEach(0..<4, id: \.self) { idx in
                        let filled = idx < enteredPin.count
                        let dotColor = verifiedGlow ? colors.income : (filled ? colors.accentPrimary : colors.divider)
                        Circle()
                            .fill(dotColor)
                            .frame(width: 16, height: 16)
                            .scaleEffect(verifiedGlow ? 1.28 : (filled ? 1.18 : 1.0))
                            .shadow(color: verifiedGlow ? colors.income.opacity(0.6) : .clear, radius: 6)
                            .animation(.spring(response: 0.22, dampingFraction: 0.58), value: enteredPin.count)
                            .animation(.spring(response: 0.22, dampingFraction: 0.60), value: verifiedGlow)
                    }
                }
                .offset(x: shakeX)

                Spacer()

                VStack(spacing: 14) {
                    ForEach(keys, id: \.self) { row in
                        HStack(spacing: 22) {
                            ForEach(row, id: \.self) { key in
                                keyButton(key)
                            }
                        }
                    }
                }
                .padding(.bottom, 32)
            }
            .padding(.horizontal, 28)
            .scaleEffect(liftingOut && !reducedMotion ? 1.04 : 1.0)
            .offset(y: liftingOut && !reducedMotion ? -28 : 0)
            .opacity(liftingOut ? 0 : 1)
        }
        .task {
            lockoutSeconds = OutflowSecurity.remainingLockoutSeconds()
            if biometricEnabled && OutflowSecurity.canUseBiometrics() && lockoutSeconds == 0 {
                if await OutflowSecurity.authenticateBiometrics() {
                    enteredPin = "••••"
                    completeUnlock()
                }
            }
        }
        .task(id: lockoutSeconds) {
            guard lockoutSeconds > 0 else { return }
            try? await Task.sleep(nanoseconds: 1_000_000_000)
            lockoutSeconds = OutflowSecurity.remainingLockoutSeconds()
            if lockoutSeconds == 0 { errorMessage = nil }
        }
    }

    @ViewBuilder
    private func keyButton(_ key: String) -> some View {
        if key == "bio" {
            if biometricEnabled && OutflowSecurity.canUseBiometrics() {
                Button {
                    Task {
                        if await OutflowSecurity.authenticateBiometrics() {
                            enteredPin = "••••"
                            completeUnlock()
                        }
                    }
                } label: {
                    Image(systemName: "faceid")
                        .font(.system(size: 24, weight: .medium))
                        .foregroundStyle(colors.accentPrimary)
                        .frame(width: 74, height: 74)
                }
            } else {
                Spacer().frame(width: 74, height: 74)
            }
        } else if key == "del" {
            Button {
                guard !enteredPin.isEmpty && !verifiedGlow else { return }
                OutflowHaptics.light()
                enteredPin.removeLast()
                errorMessage = nil
            } label: {
                Image(systemName: "delete.left.fill")
                    .font(.system(size: 22, weight: .medium))
                    .foregroundStyle(colors.inkSecondary)
                    .frame(width: 74, height: 74)
            }
        } else {
            Button {
                appendDigit(key)
            } label: {
                Text(key)
                    .font(.system(size: 26, weight: .semibold))
                    .foregroundStyle(colors.inkPrimary)
                    .frame(width: 74, height: 74)
                    .background(colors.surface)
                    .clipShape(Circle())
                    .overlay(Circle().stroke(colors.divider, lineWidth: 1))
            }
            .buttonStyle(OutflowPressButtonStyle(pressedScale: 0.92))
        }
    }

    private func appendDigit(_ d: String) {
        guard enteredPin.count < 4 && !verifiedGlow && lockoutSeconds == 0 else { return }
        OutflowHaptics.light()
        enteredPin.append(d)
        errorMessage = nil
        if enteredPin.count == 4 {
            switch OutflowSecurity.verifyPin(enteredPin) {
            case .success:
                completeUnlock()
            case .invalid(_, let remaining):
                OutflowHaptics.error()
                errorMessage = "Incorrect PIN. \(remaining) attempt\(remaining == 1 ? "" : "s") remaining."
                enteredPin = ""
                triggerShake()
            case .lockedOut(let secs):
                OutflowHaptics.error()
                lockoutSeconds = secs
                errorMessage = "Too many attempts. Try again in \(secs)s."
                enteredPin = ""
                triggerShake()
            }
        }
    }

    private func triggerShake() {
        let offsets: [CGFloat] = [14, -12, 8, -5, 0]
        for (i, val) in offsets.enumerated() {
            DispatchQueue.main.asyncAfter(deadline: .now() + Double(i) * 0.045) {
                withAnimation(.spring(response: 0.12, dampingFraction: 0.5)) { shakeX = val }
            }
        }
    }

    private func completeUnlock() {
        OutflowHaptics.success()
        verifiedGlow = true
        // 150ms green dot glow -> lift/fade lock screen while dashboard blooms in (docs/ui-ux-flow.md §2.1)
        DispatchQueue.main.asyncAfter(deadline: .now() + (reducedMotion ? 0.05 : 0.15)) {
            withAnimation(.spring(response: 0.36, dampingFraction: 0.88)) {
                liftingOut = true
            }
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.22) {
                onUnlocked()
            }
        }
    }
}
