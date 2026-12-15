import SwiftUI
import OutflowCore
#if canImport(UIKit)
import UIKit
#endif

struct WelcomeScreen: View {
    let onGetStarted: () -> Void
    @Environment(\.outflowColors) private var colors

    var body: some View {
        ZStack {
            colors.background.ignoresSafeArea()
            PlasmaAmbientBackdrop(pageProgress: 0)
                .frame(maxHeight: .infinity, alignment: .top)
                .ignoresSafeArea()

            VStack(spacing: 24) {
                Spacer()
                OutflowLogoMark(size: 86, animate: true)
                    .plasmaScreenReveal(order: 0, isHero: true)

                VStack(spacing: 8) {
                    Text("Outflow")
                        .font(.system(size: 36, weight: .bold))
                        .foregroundStyle(colors.inkPrimary)
                    Text("Know where your money goes.")
                        .font(.system(size: 16, weight: .medium))
                        .foregroundStyle(colors.inkSecondary)
                }
                .plasmaScreenReveal(order: 1)

                VStack(spacing: 12) {
                    featureRow(icon: "lock.shield.fill", title: "100% Offline & Encrypted", subtitle: "AES-256-GCM vault backed by iOS Keychain. Zero cloud servers.")
                    featureRow(icon: "indianrupeesign.circle.fill", title: "Exact Safe to Spend", subtitle: "Live daily allowance calculated in exact integer paise.")
                    featureRow(icon: "doc.viewfinder.fill", title: "On-Device OCR & CSV Import", subtitle: "Scan UPI screenshots locally with Vision or import bank CSVs.")
                }
                .padding(.top, 8)
                .plasmaScreenReveal(order: 2)

                Spacer()

                OutflowPrimaryButton(title: "Get Started", leadingIcon: "arrow.right", action: onGetStarted)
                    .plasmaScreenReveal(order: 3)
            }
            .padding(.horizontal, OutflowDimens.screenHorizontal)
            .padding(.bottom, 28)
        }
    }

    private func featureRow(icon: String, title: String, subtitle: String) -> some View {
        OutflowCard(padding: 14) {
            HStack(spacing: 14) {
                ZStack {
                    RoundedRectangle(cornerRadius: 12, style: .continuous)
                        .fill(colors.accentSoft)
                        .frame(width: 40, height: 40)
                    Image(systemName: icon)
                        .font(.system(size: 18, weight: .semibold))
                        .foregroundStyle(colors.accentPrimary)
                }
                VStack(alignment: .leading, spacing: 2) {
                    Text(title)
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundStyle(colors.inkPrimary)
                    Text(subtitle)
                        .font(.system(size: 12))
                        .foregroundStyle(colors.inkMuted)
                }
            }
        }
    }
}

struct OnboardingScreen: View {
    let onComplete: (String, Int64, Int64) -> Void
    let onSkip: () -> Void

    @Environment(\.outflowColors) private var colors
    @State private var name = ""
    @State private var balanceText = ""
    @State private var budgetText = "30000"

    var body: some View {
        ZStack {
            colors.background.ignoresSafeArea()
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    HStack {
                        OutflowLogoMark(size: 36)
                        Spacer()
                        Button("Skip", action: onSkip)
                            .font(.system(size: 14, weight: .semibold))
                            .foregroundStyle(colors.inkSecondary)
                    }

                    VStack(alignment: .leading, spacing: 6) {
                        Text("Set up your ledger")
                            .font(.system(size: 28, weight: .bold))
                            .foregroundStyle(colors.inkPrimary)
                        Text("Everything stays private on your iPhone. You can change these anytime.")
                            .font(.system(size: 14))
                            .foregroundStyle(colors.inkMuted)
                    }

                    OutflowCard {
                        fieldBlock(title: "Your name (optional)", placeholder: "e.g. Aarav", text: $name, isDecimal: false)
                        Divider().overlay(colors.divider)
                        fieldBlock(title: "Primary bank opening balance (₹)", placeholder: "e.g. 50000", text: $balanceText, isDecimal: true)
                        Divider().overlay(colors.divider)
                        fieldBlock(title: "Monthly budget for Safe to Spend (₹)", placeholder: "e.g. 30000", text: $budgetText, isDecimal: true)
                    }

                    OutflowPrimaryButton(title: "Continue") {
                        let bal = IndianRupeeFormatter.parseRupeesStringToPaise(balanceText) ?? 0
                        let bud = IndianRupeeFormatter.parseRupeesStringToPaise(budgetText) ?? 0
                        onComplete(name, bal, bud)
                    }
                }
                .padding(OutflowDimens.screenHorizontal)
            }
        }
    }

    private func fieldBlock(title: String, placeholder: String, text: Binding<String>, isDecimal: Bool) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title)
                .font(.system(size: 13, weight: .semibold))
                .foregroundStyle(colors.inkSecondary)
            TextField(placeholder, text: text)
                .modifier(ConditionalDecimalKeyboard(isDecimal: isDecimal))
                .font(.system(size: 16, weight: .medium))
                .foregroundStyle(colors.inkPrimary)
                .padding(12)
                .background(colors.backgroundSecondary)
                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
        }
    }
}

private struct ConditionalDecimalKeyboard: ViewModifier {
    let isDecimal: Bool
    func body(content: Content) -> some View {
        if isDecimal {
            content.outflowDecimalKeyboard()
        } else {
            content
        }
    }
}

struct PermissionsSetupScreen: View {
    @EnvironmentObject private var store: OutflowStore
    let onDone: () -> Void
    @Environment(\.outflowColors) private var colors

    var body: some View {
        ZStack {
            colors.background.ignoresSafeArea()
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    Text("iOS Privacy & Capture")
                        .font(.system(size: 26, weight: .bold))
                        .foregroundStyle(colors.inkPrimary)
                    Text("iOS restricts SMS and notification reading for privacy. Outflow uses native Apple channels instead:")
                        .font(.system(size: 14))
                        .foregroundStyle(colors.inkSecondary)

                    OutflowCard {
                        infoRow(icon: "doc.text.fill", title: "Bank CSV Statement Import", desc: "Import HDFC, ICICI, SBI, or Axis CSV exports in Settings → Export & Backup.")
                        Divider().overlay(colors.divider)
                        infoRow(icon: "camera.viewfinder", title: "On-Device Receipt OCR", desc: "Scan GPay, PhonePe, or Paytm screenshots locally via Apple Vision.")
                        Divider().overlay(colors.divider)
                        infoRow(icon: "faceid", title: "\(OutflowSecurity.biometricLabel()) Protection", desc: "Enable App Lock anytime in Settings for PIN + biometric protection.")
                    }

                    OutflowPrimaryButton(title: "Start Using Outflow", action: onDone)
                }
                .padding(OutflowDimens.screenHorizontal)
            }
        }
    }

    private func infoRow(icon: String, title: String, desc: String) -> some View {
        HStack(alignment: .top, spacing: 12) {
            Image(systemName: icon)
                .font(.system(size: 20, weight: .semibold))
                .foregroundStyle(colors.accentPrimary)
                .frame(width: 28)
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(.system(size: 15, weight: .semibold)).foregroundStyle(colors.inkPrimary)
                Text(desc).font(.system(size: 13)).foregroundStyle(colors.inkMuted)
            }
        }
    }
}
