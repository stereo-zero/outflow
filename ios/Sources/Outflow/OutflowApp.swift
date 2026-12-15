import SwiftUI
import OutflowCore

@main
struct OutflowApp: App {
    @StateObject private var store = OutflowStore()

    var body: some Scene {
        WindowGroup {
            RootContainerView()
                .environmentObject(store)
        }
    }
}

private struct RootContainerView: View {
    @EnvironmentObject private var store: OutflowStore
    @Environment(\.colorScheme) private var systemScheme
    @Environment(\.scenePhase) private var scenePhase

    @State private var backgroundedAt: Date? = nil
    @State private var showPrivacyCover = false

    private var isDark: Bool {
        switch store.preferences.themeMode {
        case .system: return systemScheme == .dark
        case .light: return false
        case .dark: return true
        }
    }

    private var preferredScheme: ColorScheme? {
        switch store.preferences.themeMode {
        case .system: return nil
        case .light: return .light
        case .dark: return .dark
        }
    }

    var body: some View {
        let colors = OutflowColors.resolve(isDark: isDark, accentHex: store.preferences.accentColorHex)

        ZStack {
            Group {
                if !store.preferences.onboardingCompleted {
                    OnboardingFlowView()
                } else {
                    MainShellView()
                }
            }
            .scaleEffect(store.isLocked && !store.preferences.reducedMotion ? 0.94 : 1.0)
            .opacity(store.isLocked ? 0.5 : 1.0)
            .animation(.spring(response: 0.42, dampingFraction: 0.88), value: store.isLocked)

            if store.isLocked {
                AppLockView(biometricEnabled: store.preferences.biometricEnabled) {
                    withAnimation(.spring(response: 0.42, dampingFraction: 0.88)) {
                        store.isLocked = false
                    }
                }
                .transition(.opacity)
                .zIndex(100)
            }

            if showPrivacyCover && store.preferences.screenshotProtection {
                ZStack {
                    colors.background.ignoresSafeArea()
                    VStack(spacing: 12) {
                        OutflowLogoMark(size: 64)
                        Text("Outflow")
                            .font(.system(size: 20, weight: .bold))
                            .foregroundStyle(colors.inkPrimary)
                    }
                }
                .zIndex(200)
            }
        }
        .environment(\.outflowColors, colors)
        .environment(\.outflowReducedMotion, store.preferences.reducedMotion)
        .preferredColorScheme(preferredScheme)
        .onChange(of: scenePhase) { _, phase in
            switch phase {
            case .inactive:
                showPrivacyCover = true
            case .background:
                showPrivacyCover = true
                backgroundedAt = Date()
                if store.preferences.appLockEnabled && OutflowSecurity.hasPinConfigured && store.preferences.autoLockTimeout == .immediate {
                    store.isLocked = true
                }
            case .active:
                showPrivacyCover = false
                if let bg = backgroundedAt,
                   store.preferences.appLockEnabled && OutflowSecurity.hasPinConfigured {
                    let elapsed = Date().timeIntervalSince(bg)
                    if elapsed >= store.preferences.autoLockTimeout.seconds {
                        store.isLocked = true
                    }
                }
                backgroundedAt = nil
            @unknown default:
                break
            }
        }
    }
}

private enum OnboardingStep {
    case welcome, setup, permissions
}

private struct OnboardingFlowView: View {
    @EnvironmentObject private var store: OutflowStore
    @State private var step: OnboardingStep = .welcome

    var body: some View {
        switch step {
        case .welcome:
            WelcomeScreen {
                withAnimation(OutflowMotionSpecs.tabSpring) { step = .setup }
            }
        case .setup:
            OnboardingScreen(
                onComplete: { name, balance, budget in
                    store.completeOnboarding(userName: name, openingBalancePaise: balance, monthlyBudgetPaise: budget)
                    withAnimation(OutflowMotionSpecs.tabSpring) { step = .permissions }
                },
                onSkip: {
                    store.skipOnboarding()
                }
            )
        case .permissions:
            PermissionsSetupScreen {
                store.skipOnboarding()
            }
        }
    }
}

private enum ShellRoute: Hashable {
    case safeToSpend
    case accounts
    case insights
    case assistantChat(String?)
    case settings
    case paymentDetail(String)
}

private struct MainShellView: View {
    @EnvironmentObject private var store: OutflowStore
    @Environment(\.outflowColors) private var colors

    @State private var selectedTab: OutflowTab = .home
    @State private var transactionsCategoryFilter: String? = nil
    @State private var path = NavigationPath()
    @State private var showAddExpense = false

    var body: some View {
        NavigationStack(path: $path) {
            ZStack(alignment: .bottom) {
                colors.background.ignoresSafeArea()

                PlasmaAmbientBackdrop(pageProgress: CGFloat(selectedTab.rawValue))
                    .frame(maxHeight: .infinity, alignment: .top)
                    .ignoresSafeArea()

                TabView(selection: $selectedTab) {
                    HomeView(
                        onAddExpense: { showAddExpense = true },
                        onOpenAnalytics: { withAnimation(OutflowMotionSpecs.tabSpring) { selectedTab = .analytics } },
                        onOpenSafeToSpend: { path.append(ShellRoute.safeToSpend) },
                        onOpenTransactions: { withAnimation(OutflowMotionSpecs.tabSpring) { selectedTab = .transactions } },
                        onOpenTransactionDetail: { tx in path.append(ShellRoute.paymentDetail(tx.id)) },
                        onOpenAccounts: { path.append(ShellRoute.accounts) },
                        onOpenInsights: { path.append(ShellRoute.insights) },
                        onOpenSettings: { path.append(ShellRoute.settings) }
                    )
                    .tag(OutflowTab.home)

                    TransactionsView(
                        filterCategoryId: $transactionsCategoryFilter,
                        onAddExpense: { showAddExpense = true },
                        onOpenDetail: { tx in path.append(ShellRoute.paymentDetail(tx.id)) }
                    )
                    .tag(OutflowTab.transactions)

                    AnalyticsView(
                        onOpenCategoryTransactions: { catId in
                            transactionsCategoryFilter = catId
                            withAnimation(OutflowMotionSpecs.tabSpring) { selectedTab = .transactions }
                        }
                    )
                    .tag(OutflowTab.analytics)

                    BudgetsView(
                        onOpenSafeToSpend: { path.append(ShellRoute.safeToSpend) }
                    )
                    .tag(OutflowTab.budgets)
                }
                .outflowPageTabStyle()

                FloatingPillNavBar(selectedTab: $selectedTab)
            }
            .navigationDestination(for: ShellRoute.self) { route in
                switch route {
                case .safeToSpend:
                    SafeToSpendView(onViewBudgets: {
                        path.removeLast()
                        withAnimation(OutflowMotionSpecs.tabSpring) { selectedTab = .budgets }
                    })
                case .accounts:
                    AccountsView()
                case .insights:
                    InsightsView { prompt in
                        path.append(ShellRoute.assistantChat(prompt))
                    }
                case .assistantChat(let prompt):
                    AssistantChatView(initialPrompt: prompt)
                case .settings:
                    SettingsView(onOpenInsights: {
                        path.append(ShellRoute.insights)
                    })
                case .paymentDetail(let txId):
                    if let tx = store.transactions.first(where: { $0.id == txId }) {
                        PaymentDetailView(transaction: tx)
                    } else {
                        Text("Transaction deleted")
                    }
                }
            }
            .sheet(isPresented: $showAddExpense) {
                AddExpenseSheet()
            }
        }
    }
}
