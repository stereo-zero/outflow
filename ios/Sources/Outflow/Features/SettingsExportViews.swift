import SwiftUI
import UniformTypeIdentifiers
import OutflowCore

// MARK: - 12 & 17 · Settings (Custom Outflow Cards Matching Reference Board Screens 12 & 17)

struct SettingsView: View {
    @EnvironmentObject private var store: OutflowStore
    @Environment(\.outflowColors) private var colors
    var onOpenInsights: (() -> Void)? = nil

    @State private var showSetPinSheet = false
    @State private var newPin = ""
    @State private var showEditNameSheet = false
    @State private var draftName = ""
    @State private var showClearAllConfirm = false

    var body: some View {
        ScrollView(showsIndicators: false) {
            LazyVStack(alignment: .leading, spacing: 18) {
                // Profile & Tools
                sectionTitle("Profile & Tools")
                OutflowCard(padding: 14) {
                    Button {
                        draftName = store.preferences.userName
                        showEditNameSheet = true
                    } label: {
                        navRowLabel(title: "Display Name", subtitle: store.preferences.userName.isEmpty ? "Tap to set" : store.preferences.userName)
                    }
                    .buttonStyle(.plain)
                    Divider().overlay(colors.divider)
                    NavigationLink(destination: AccountsView()) {
                        navRowLabel(title: "Accounts", subtitle: "Manage banks, cash, wallets & cards")
                    }
                    .buttonStyle(.plain)
                    Divider().overlay(colors.divider)
                    NavigationLink(destination: SubscriptionsView()) {
                        navRowLabel(title: "Subscriptions", subtitle: "Detected & confirmed recurring spends")
                    }
                    .buttonStyle(.plain)
                    Divider().overlay(colors.divider)
                    NavigationLink(destination: SavingsGoalsView()) {
                        navRowLabel(title: "Savings Goals", subtitle: "Track savings progress & allocations")
                    }
                    .buttonStyle(.plain)
                    Divider().overlay(colors.divider)
                    if let onOpenInsights {
                        Button(action: onOpenInsights) {
                            navRowLabel(title: "Insights & Local Assistant", subtitle: "Daily story, money leaks & forecast")
                        }
                        .buttonStyle(.plain)
                    } else {
                        NavigationLink(destination: InsightsView(onOpenAssistantChat: { _ in })) {
                            navRowLabel(title: "Insights & Local Assistant", subtitle: "Daily story, money leaks & forecast")
                        }
                        .buttonStyle(.plain)
                    }
                    Divider().overlay(colors.divider)
                    NavigationLink(destination: ReviewQueueView()) {
                        navRowLabel(title: "Review Queue & Rules", subtitle: "Merge duplicates & merchant rules")
                    }
                    .buttonStyle(.plain)
                }

                // Appearance
                sectionTitle("Appearance")
                OutflowCard(padding: 16) {
                    HStack(spacing: 6) {
                        ForEach(AppThemeMode.allCases, id: \.self) { m in
                            let active = store.preferences.themeMode == m
                            Button {
                                OutflowHaptics.selection()
                                store.updatePreferences { $0.themeMode = m }
                            } label: {
                                Text(m.rawValue)
                                    .font(.system(size: 13, weight: .semibold))
                                    .foregroundStyle(active ? colors.inkPrimary : colors.inkMuted)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 8)
                                    .background(active ? colors.surfaceElevated : colors.backgroundSecondary)
                                    .overlay(Capsule().stroke(active ? colors.accentPrimary : Color.clear, lineWidth: 1.5))
                                    .clipShape(Capsule())
                            }
                            .buttonStyle(.plain)
                        }
                    }

                    Text("Accent Color")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(colors.inkSecondary)
                        .padding(.top, 4)

                    HStack(spacing: 12) {
                        ForEach(AccentPreset.all) { preset in
                            let selected = store.preferences.accentColorHex.uppercased() == preset.hex.uppercased()
                            Circle()
                                .fill(Color(hex: preset.hex))
                                .frame(width: 30, height: 30)
                                .overlay(Circle().stroke(Color.white, lineWidth: selected ? 3 : 0).padding(2))
                                .overlay(Circle().stroke(Color(hex: preset.hex), lineWidth: selected ? 2 : 0))
                                .onTapGesture {
                                    OutflowHaptics.selection()
                                    store.updatePreferences { $0.accentColorHex = preset.hex }
                                }
                        }
                    }

                    Divider().overlay(colors.divider)

                    toggleRow(
                        title: "Haptic Feedback",
                        subtitle: "Subtle touch feedback on keypads",
                        isOn: Binding(
                            get: { store.preferences.hapticFeedbackEnabled },
                            set: { val in store.updatePreferences { $0.hapticFeedbackEnabled = val } }
                        )
                    )

                    Divider().overlay(colors.divider)

                    toggleRow(
                        title: "Reduced Motion",
                        subtitle: "Minimize transitions and animations",
                        isOn: Binding(
                            get: { store.preferences.reducedMotion },
                            set: { val in store.updatePreferences { $0.reducedMotion = val } }
                        )
                    )
                }

                // Security & Privacy (matches screen 17!)
                sectionTitle("Security & Privacy")
                OutflowCard(padding: 16) {
                    toggleRow(
                        title: "App Lock (4-digit PIN)",
                        subtitle: store.preferences.appLockEnabled ? "PIN configured & active" : "Require a 4-digit PIN on launch",
                        isOn: Binding(
                            get: { store.preferences.appLockEnabled },
                            set: { enabled in
                                if enabled {
                                    newPin = ""
                                    showSetPinSheet = true
                                } else {
                                    OutflowSecurity.clearPin()
                                    store.updatePreferences {
                                        $0.appLockEnabled = false
                                        $0.biometricEnabled = false
                                    }
                                }
                            }
                        )
                    )

                    if store.preferences.appLockEnabled {
                        if OutflowSecurity.canUseBiometrics() {
                            Divider().overlay(colors.divider)
                            toggleRow(
                                title: "Biometric Unlock",
                                subtitle: "Use \(OutflowSecurity.biometricLabel()) to unlock",
                                isOn: Binding(
                                    get: { store.preferences.biometricEnabled },
                                    set: { val in store.updatePreferences { $0.biometricEnabled = val } }
                                )
                            )
                        }

                        Divider().overlay(colors.divider)

                        HStack(spacing: 6) {
                            ForEach(AutoLockTimeout.allCases, id: \.self) { t in
                                let active = store.preferences.autoLockTimeout == t
                                Button {
                                    OutflowHaptics.selection()
                                    store.updatePreferences { $0.autoLockTimeout = t }
                                } label: {
                                    Text(t.rawValue)
                                        .font(.system(size: 12, weight: .semibold))
                                        .foregroundStyle(active ? colors.inkPrimary : colors.inkMuted)
                                        .frame(maxWidth: .infinity)
                                        .padding(.vertical, 8)
                                        .background(active ? colors.surfaceElevated : colors.backgroundSecondary)
                                        .overlay(Capsule().stroke(active ? colors.accentPrimary : Color.clear, lineWidth: 1.5))
                                        .clipShape(Capsule())
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }

                    Divider().overlay(colors.divider)

                    toggleRow(
                        title: "Private Mode (Hide Amounts)",
                        subtitle: "Mask all balances & figures on screen",
                        isOn: Binding(
                            get: { store.preferences.privateMode },
                            set: { val in store.updatePreferences { $0.privateMode = val } }
                        )
                    )

                    Divider().overlay(colors.divider)

                    toggleRow(
                        title: "Screenshot Protection",
                        subtitle: "Hide ledger in iOS app switcher preview",
                        isOn: Binding(
                            get: { store.preferences.screenshotProtection },
                            set: { val in store.updatePreferences { $0.screenshotProtection = val } }
                        )
                    )
                }

                // Data Management (matches screen 17!)
                sectionTitle("Data Management")
                OutflowCard(padding: 14) {
                    NavigationLink(destination: ExportBackupView()) {
                        navRowLabel(title: "Export & Encrypted Backup", subtitle: "CSV, PDF report, AES-GCM backup/restore")
                    }
                    .buttonStyle(.plain)
                    Divider().overlay(colors.divider)
                    Button {
                        showClearAllConfirm = true
                    } label: {
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Clear All Financial Data")
                                    .font(.system(size: 15, weight: .semibold))
                                    .foregroundStyle(colors.expense)
                                Text("Permanently wipe local transactions & budgets")
                                    .font(.system(size: 12))
                                    .foregroundStyle(colors.inkMuted)
                            }
                            Spacer()
                            Image(systemName: "chevron.right").font(.system(size: 12, weight: .semibold)).foregroundStyle(colors.expense)
                        }
                        .padding(.vertical, 4)
                    }
                    .buttonStyle(.plain)
                }

                // About Outflow
                OutflowCard(padding: 16) {
                    Text("About Outflow")
                        .font(.system(size: 15, weight: .bold))
                        .foregroundStyle(colors.inkPrimary)
                    Text("Outflow v1.0.0 · Local-First Personal Finance. Encrypted on-device with AES-256-GCM & iOS Keychain. Zero cloud sync, zero ads.")
                        .font(.system(size: 12))
                        .foregroundStyle(colors.inkMuted)
                }
            }
            .padding(OutflowDimens.screenHorizontal)
        }
        .background(colors.background.ignoresSafeArea())
        .navigationTitle("Settings")
        .outflowInlineTitle()
        .confirmationDialog("Permanently wipe all local financial data?", isPresented: $showClearAllConfirm, titleVisibility: .visible) {
            Button("Clear All Data", role: .destructive) {
                store.clearAllFinancialData()
                OutflowHaptics.success()
            }
        }
        .sheet(isPresented: $showSetPinSheet) {
            NavigationStack {
                VStack(spacing: 16) {
                    SecureField("Enter 4-digit PIN", text: $newPin)
                        .outflowNumberKeyboard()
                        .font(.system(size: 24, weight: .bold))
                        .padding(14)
                        .background(colors.surface)
                        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                    Spacer()
                    OutflowPrimaryButton(title: "Enable PIN Lock", enabled: newPin.count == 4 && newPin.allSatisfy(\.isNumber)) {
                        if OutflowSecurity.setPin(newPin) {
                            store.updatePreferences { $0.appLockEnabled = true }
                            showSetPinSheet = false
                        }
                    }
                }
                .padding(OutflowDimens.screenHorizontal)
                .background(colors.background.ignoresSafeArea())
                .navigationTitle("Set 4-Digit PIN")
                .outflowInlineTitle()
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) { Button("Cancel") { showSetPinSheet = false } }
                }
            }
            .presentationDetents([.medium])
        }
        .sheet(isPresented: $showEditNameSheet) {
            NavigationStack {
                VStack(spacing: 16) {
                    TextField("Your Display Name", text: $draftName)
                        .font(.system(size: 18, weight: .semibold))
                        .padding(14)
                        .background(colors.surface)
                        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                    Spacer()
                    OutflowPrimaryButton(title: "Save Name") {
                        store.updatePreferences { $0.userName = draftName.trimmingCharacters(in: .whitespaces) }
                        showEditNameSheet = false
                    }
                }
                .padding(OutflowDimens.screenHorizontal)
                .background(colors.background.ignoresSafeArea())
                .navigationTitle("Display Name")
                .outflowInlineTitle()
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) { Button("Cancel") { showEditNameSheet = false } }
                }
            }
            .presentationDetents([.medium])
        }
    }

    private func sectionTitle(_ title: String) -> some View {
        Text(title)
            .font(.system(size: 14, weight: .bold))
            .foregroundStyle(colors.inkSecondary)
            .padding(.leading, 4)
    }

    private func navRowLabel(title: String, subtitle: String) -> some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(.system(size: 15, weight: .semibold)).foregroundStyle(colors.inkPrimary)
                Text(subtitle).font(.system(size: 12)).foregroundStyle(colors.inkMuted)
            }
            Spacer()
            Image(systemName: "chevron.right").font(.system(size: 12, weight: .semibold)).foregroundStyle(colors.inkMuted)
        }
        .padding(.vertical, 4)
        .contentShape(Rectangle())
    }

    private func toggleRow(title: String, subtitle: String, isOn: Binding<Bool>) -> some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(.system(size: 15, weight: .semibold)).foregroundStyle(colors.inkPrimary)
                Text(subtitle).font(.system(size: 12)).foregroundStyle(colors.inkMuted)
            }
            Spacer()
            Toggle("", isOn: isOn)
                .labelsHidden()
                .tint(colors.accentPrimary)
        }
    }
}

// MARK: - 18 · Export & Backup (Matches Reference Board Screen 18)

struct ExportDocument: FileDocument {
    static var readableContentTypes: [UTType] { [.data, .commaSeparatedText, .pdf, .json] }
    var data: Data
    init(data: Data) { self.data = data }
    init(configuration: ReadConfiguration) throws { self.data = configuration.file.regularFileContents ?? Data() }
    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper { FileWrapper(regularFileWithContents: data) }
}

struct ExportBackupView: View {
    @EnvironmentObject private var store: OutflowStore
    @Environment(\.outflowColors) private var colors

    @State private var statusMessage: String? = nil
    @State private var exportDoc: ExportDocument? = nil
    @State private var exportContentType: UTType = .data
    @State private var exportFilename = "outflow-export"
    @State private var showExporter = false

    @State private var showPassphraseForExport = false
    @State private var showPassphraseForRestore = false
    @State private var passphrase = ""
    @State private var pendingRestoreData: Data? = nil

    @State private var showBackupImporter = false
    @State private var showCsvImporter = false

    var body: some View {
        ScrollView {
            LazyVStack(spacing: 16) {
                if let msg = statusMessage {
                    OutflowCard(padding: 14) {
                        Text(msg)
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundStyle(colors.accentPrimary)
                    }
                }

                OutflowCard {
                    Text("CSV Export")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundStyle(colors.inkPrimary)
                    Text("Export all transactions to a spreadsheet-safe CSV file (formula injection neutralized).")
                        .font(.system(size: 12))
                        .foregroundStyle(colors.inkMuted)
                    OutflowPrimaryButton(title: "Export CSV", leadingIcon: "tablecells") {
                        let csv = CsvAndReceiptEngine.exportTransactionsCsv(
                            transactions: store.transactions,
                            categories: store.categories,
                            accounts: store.accounts
                        )
                        exportDoc = ExportDocument(data: Data(csv.utf8))
                        exportContentType = .commaSeparatedText
                        exportFilename = "outflow-transactions.csv"
                        showExporter = true
                    }
                }

                #if canImport(UIKit)
                OutflowCard {
                    Text("Monthly PDF Report")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundStyle(colors.inkPrimary)
                    Text("Generate a branded offline PDF summary of this month's income, expenses, and categories.")
                        .font(.system(size: 12))
                        .foregroundStyle(colors.inkMuted)
                    OutflowSecondaryButton(title: "Export PDF Report") {
                        let pdf = EncryptedBackupManager.generatePdfReport(
                            transactions: store.transactions,
                            categories: store.categories,
                            periodLabel: store.currentMonthLabel
                        )
                        exportDoc = ExportDocument(data: pdf)
                        exportContentType = .pdf
                        exportFilename = "outflow-report.pdf"
                        showExporter = true
                    }
                }
                #endif

                OutflowCard {
                    Text("Encrypted Backup & Restore")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundStyle(colors.inkPrimary)
                    Text("Portable PBKDF2 + AES-GCM encrypted JSON v1 backup compatible with Outflow Android.")
                        .font(.system(size: 12))
                        .foregroundStyle(colors.inkMuted)

                    OutflowPrimaryButton(title: "Create Encrypted Backup", leadingIcon: "lock.doc.fill") {
                        passphrase = ""
                        showPassphraseForExport = true
                    }
                    OutflowSecondaryButton(title: "Restore Encrypted Backup") {
                        showBackupImporter = true
                    }
                }

                OutflowCard {
                    Text("Bank CSV Statement Import")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundStyle(colors.inkPrimary)
                    Text("Import HDFC, ICICI, SBI, Axis, or Outflow CSV statements directly on-device.")
                        .font(.system(size: 12))
                        .foregroundStyle(colors.inkMuted)

                    OutflowSecondaryButton(title: "Import CSV Statement") {
                        showCsvImporter = true
                    }
                }
            }
            .padding(OutflowDimens.screenHorizontal)
        }
        .background(colors.background.ignoresSafeArea())
        .navigationTitle("Export & Backup")
        .outflowInlineTitle()
        .fileExporter(
            isPresented: $showExporter,
            document: exportDoc,
            contentType: exportContentType,
            defaultFilename: exportFilename
        ) { result in
            switch result {
            case .success: statusMessage = "Saved \(exportFilename) successfully."
            case .failure(let err): statusMessage = "Export failed: \(err.localizedDescription)"
            }
        }
        .fileImporter(isPresented: $showBackupImporter, allowedContentTypes: [.json, .data]) { result in
            if case .success(let url) = result {
                let accessed = url.startAccessingSecurityScopedResource()
                defer { if accessed { url.stopAccessingSecurityScopedResource() } }
                if let size = (try? url.resourceValues(forKeys: [.fileSizeKey]))?.fileSize,
                   size > EncryptedBackupManager.maxBackupFileBytes {
                    statusMessage = BackupError.fileTooLarge.localizedDescription
                    return
                }
                if let data = try? Data(contentsOf: url) {
                    pendingRestoreData = data
                    passphrase = ""
                    showPassphraseForRestore = true
                }
            }
        }
        .fileImporter(isPresented: $showCsvImporter, allowedContentTypes: [.commaSeparatedText, .plainText]) { result in
            if case .success(let url) = result {
                let accessed = url.startAccessingSecurityScopedResource()
                defer { if accessed { url.stopAccessingSecurityScopedResource() } }
                if let size = (try? url.resourceValues(forKeys: [.fileSizeKey]))?.fileSize,
                   size > 10 * 1024 * 1024 {
                    statusMessage = "CSV file exceeds maximum safe size (10 MB)."
                    return
                }
                if let text = try? String(contentsOf: url, encoding: .utf8) {
                    let count = store.importCsvStatement(text)
                    statusMessage = "Imported \(count) new transaction\(count == 1 ? "" : "s") from CSV."
                }
            }
        }
        .sheet(isPresented: $showPassphraseForExport) {
            NavigationStack {
                VStack(spacing: 16) {
                    SecureField("Passphrase (min 6 chars)", text: $passphrase)
                        .padding(14)
                        .background(colors.surface)
                        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                    Spacer()
                    OutflowPrimaryButton(title: "Encrypt & Save Backup", enabled: passphrase.count >= 6) {
                        do {
                            let data = try EncryptedBackupManager.exportEncryptedBackup(payload: store.makeBackupPayload(), passphrase: passphrase)
                            exportDoc = ExportDocument(data: data)
                            exportContentType = .json
                            exportFilename = "outflow-backup.json"
                            showPassphraseForExport = false
                            showExporter = true
                        } catch {
                            statusMessage = error.localizedDescription
                            showPassphraseForExport = false
                        }
                    }
                }
                .padding(OutflowDimens.screenHorizontal)
                .background(colors.background.ignoresSafeArea())
                .navigationTitle("Encrypt Backup")
                .outflowInlineTitle()
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) { Button("Cancel") { showPassphraseForExport = false } }
                }
            }
            .presentationDetents([.medium])
        }
        .sheet(isPresented: $showPassphraseForRestore) {
            NavigationStack {
                VStack(spacing: 16) {
                    SecureField("Enter backup passphrase", text: $passphrase)
                        .padding(14)
                        .background(colors.surface)
                        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                    Spacer()
                    OutflowPrimaryButton(title: "Decrypt & Restore", enabled: passphrase.count >= 6) {
                        guard let data = pendingRestoreData else { return }
                        do {
                            let payload = try EncryptedBackupManager.restoreEncryptedBackup(data: data, passphrase: passphrase)
                            store.applyRestoredPayload(payload)
                            statusMessage = "Restored \(payload.transactions.count) transactions and \(payload.accounts.count) accounts."
                        } catch {
                            statusMessage = error.localizedDescription
                        }
                        showPassphraseForRestore = false
                    }
                }
                .padding(OutflowDimens.screenHorizontal)
                .background(colors.background.ignoresSafeArea())
                .navigationTitle("Restore Backup")
                .outflowInlineTitle()
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) { Button("Cancel") { showPassphraseForRestore = false } }
                }
            }
            .presentationDetents([.medium])
        }
    }
}
