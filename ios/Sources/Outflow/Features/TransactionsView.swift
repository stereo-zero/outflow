import SwiftUI
import PhotosUI
import OutflowCore

// MARK: - 05 · Transactions (Date-Grouped Cards + Category Total Chips + Swipe Delete + Undo)

struct TransactionsView: View {
    @EnvironmentObject private var store: OutflowStore
    @Environment(\.outflowColors) private var colors

    @Binding var filterCategoryId: String?
    let onAddExpense: () -> Void
    let onOpenDetail: (OutflowTransaction) -> Void

    @State private var searchText = ""

    private var filtered: [OutflowTransaction] {
        store.transactions.filter { tx in
            if let catId = filterCategoryId, tx.categoryId != catId { return false }
            if !searchText.isEmpty {
                let q = searchText.lowercased()
                let catName = store.category(for: tx.categoryId)?.name.lowercased() ?? ""
                return tx.normalizedMerchant.lowercased().contains(q)
                    || tx.merchantName.lowercased().contains(q)
                    || catName.contains(q)
                    || tx.notes.lowercased().contains(q)
            }
            return true
        }
    }

    private var categoryTotals: [(id: String, name: String, totalPaise: Int64)] {
        var map: [String: Int64] = [:]
        for tx in store.transactions where AnalyticsCalculator.isEligibleExpense(tx) {
            map[tx.categoryId, default: 0] += tx.amountPaise
        }
        return map
            .sorted { $0.value > $1.value }
            .compactMap { (id, total) in
                guard let cat = store.category(for: id) else { return nil }
                return (id: id, name: cat.name, totalPaise: total)
            }
    }

    private var groupedByDay: [(label: String, day: LocalDay, items: [OutflowTransaction])] {
        let today = SystemClockProvider().today()
        let yesterday = today.addingDays(-1)
        let grouped = Dictionary(grouping: filtered) { LocalDay.from(epochMs: $0.occurredAtEpochMs) }
        return grouped.keys.sorted(by: >).map { day in
            let label: String
            if day == today { label = "Today" }
            else if day == yesterday { label = "Yesterday" }
            else { label = OutflowFormatters.dayMonthYear.string(from: day.toDate()) }
            return (label: label, day: day, items: grouped[day] ?? [])
        }
    }

    var body: some View {
        let privateMode = store.preferences.privateMode
        let allExpenseTotal = AnalyticsCalculator.netExpensesPaise(store.transactions)

        VStack(spacing: 0) {
            VStack(alignment: .leading, spacing: 12) {
                HStack {
                    Text("Transactions")
                        .font(.system(size: 26, weight: .bold))
                        .foregroundStyle(colors.inkPrimary)
                    Spacer()
                    Button {
                        OutflowHaptics.light()
                        onAddExpense()
                    } label: {
                        Image(systemName: "plus")
                            .font(.system(size: 16, weight: .bold))
                            .foregroundStyle(.white)
                            .frame(width: 38, height: 38)
                            .background(colors.accentPrimary)
                            .clipShape(Circle())
                    }
                    .accessibilityLabel("Add transaction")
                }

                HStack(spacing: 8) {
                    Image(systemName: "magnifyingglass")
                        .foregroundStyle(colors.inkMuted)
                    TextField("Search merchant, category, notes...", text: $searchText)
                        .font(.system(size: 14))
                        .foregroundStyle(colors.inkPrimary)
                    if !searchText.isEmpty {
                        Button { searchText = "" } label: {
                            Image(systemName: "xmark.circle.fill").foregroundStyle(colors.inkMuted)
                        }
                    }
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 10)
                .background(colors.surface)
                .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).stroke(colors.divider, lineWidth: 1))
                .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))

                // Horizontal category chips with live totals (matches screen 05!)
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        filterChip(
                            "All expenses \(IndianRupeeFormatter.formatPaise(allExpenseTotal, masked: privateMode))",
                            active: filterCategoryId == nil
                        ) {
                            filterCategoryId = nil
                        }
                        ForEach(categoryTotals, id: \.id) { item in
                            filterChip(
                                "\(item.name) \(IndianRupeeFormatter.formatPaise(item.totalPaise, masked: privateMode))",
                                active: filterCategoryId == item.id
                            ) {
                                filterCategoryId = filterCategoryId == item.id ? nil : item.id
                            }
                        }
                    }
                }
            }
            .padding(.horizontal, OutflowDimens.screenHorizontal)
            .padding(.top, 8)
            .padding(.bottom, 10)

            // Undo delete snackbar
            if let deleted = store.lastDeletedTransaction {
                HStack {
                    Text("Deleted \(deleted.normalizedMerchant)")
                        .font(.system(size: 13, weight: .medium))
                        .foregroundStyle(.white)
                    Spacer()
                    Button("Undo") {
                        OutflowHaptics.light()
                        withAnimation { store.undoDeleteTransaction() }
                    }
                    .font(.system(size: 13, weight: .bold))
                    .foregroundStyle(colors.accentSecondary)
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 12)
                .background(Color(hex: "#1A1926"))
                .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                .padding(.horizontal, OutflowDimens.screenHorizontal)
                .padding(.bottom, 8)
                .transition(.move(edge: .top).combined(with: .opacity))
            }

            if filtered.isEmpty {
                Spacer()
                EmptyStateCard(
                    icon: "magnifyingglass",
                    title: "No matching transactions",
                    subtitle: "Try clearing filters or add a new transaction."
                )
                .padding(.horizontal, OutflowDimens.screenHorizontal)
                Spacer()
            } else {
                List {
                    ForEach(groupedByDay, id: \.day) { group in
                        Section {
                            ForEach(group.items) { tx in
                                TransactionRowItem(
                                    transaction: tx,
                                    category: store.category(for: tx.categoryId),
                                    privateMode: privateMode
                                ) {
                                    onOpenDetail(tx)
                                }
                                .listRowBackground(colors.surface)
                                .swipeActions(edge: .trailing, allowsFullSwipe: true) {
                                    Button(role: .destructive) {
                                        OutflowHaptics.light()
                                        withAnimation { store.deleteTransaction(id: tx.id) }
                                    } label: {
                                        Label("Delete", systemImage: "trash")
                                    }
                                }
                            }
                        } header: {
                            Text(group.label)
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundStyle(colors.inkMuted)
                                .textCase(nil)
                        }
                    }
                }
                .outflowInsetGroupedList()
                .scrollContentBackground(.hidden)
                .safeAreaInset(edge: .bottom) {
                    Color.clear.frame(height: OutflowDimens.floatingNavBottomClearance)
                }
            }
        }
    }

    private func filterChip(_ title: String, active: Bool, action: @escaping () -> Void) -> some View {
        Button {
            OutflowHaptics.selection()
            action()
        } label: {
            Text(title)
                .font(.system(size: 12, weight: .semibold))
                .foregroundStyle(active ? .white : colors.inkSecondary)
                .padding(.horizontal, 13)
                .padding(.vertical, 8)
                .background(active ? colors.accentPrimary : colors.surface)
                .overlay(Capsule().stroke(active ? Color.clear : colors.divider, lineWidth: 1))
                .clipShape(Capsule())
        }
        .buttonStyle(.plain)
    }
}

// MARK: - 03 · Add Transaction (Exact Android Reference Layout: Amount Card + Balance After + Keypad First!)

struct AddExpenseSheet: View {
    @EnvironmentObject private var store: OutflowStore
    @Environment(\.outflowColors) private var colors
    @Environment(\.dismiss) private var dismiss

    var editing: OutflowTransaction? = nil

    private enum FieldFocus { case merchant, notes }
    @FocusState private var focusedField: FieldFocus?

    @State private var rawAmount = ""
    @State private var direction: TransactionDirection = .expense
    @State private var merchant = ""
    @State private var selectedCategoryId = "cat_food"
    @State private var selectedAccountId = DefaultCategories.defaultBankAccountId
    @State private var paymentMethod: PaymentMethod = .upi
    @State private var reflection: ExpenseReflection? = nil
    @State private var notes = ""
    @State private var selectedPhoto: PhotosPickerItem? = nil
    @State private var ocrStatus: String? = nil

    private var parsedPaise: Int64 {
        IndianRupeeFormatter.parseRupeesStringToPaise(rawAmount) ?? 0
    }

    private var balanceAfterPaise: Int64 {
        direction == .expense
            ? (store.totalBalancePaise - parsedPaise)
            : (store.totalBalancePaise + parsedPaise)
    }

    private var isWarning: Bool {
        guard direction == .expense, parsedPaise > 0 else { return false }
        let safe = store.safeToSpend
        return (safe.monthlyBudgetPaise > 0 && parsedPaise > max(0, safe.remainingBudgetPaise))
            || (store.totalBalancePaise > 0 && parsedPaise > store.totalBalancePaise)
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                ScrollView(showsIndicators: false) {
                    VStack(alignment: .leading, spacing: 14) {
                        // Expense / Income rounded pill toggle (matches screen 03!)
                        HStack(spacing: 6) {
                            directionPill("Expense", tag: .expense)
                            directionPill("Income", tag: .income)
                        }
                        .padding(4)
                        .background(colors.surface)
                        .overlay(Capsule().stroke(colors.divider, lineWidth: 1))
                        .clipShape(Capsule())

                        // Dark elevated Amount Card + "Balance after" pill (matches screen 03!)
                        Button {
                            focusedField = nil
                        } label: {
                            VStack(spacing: 6) {
                                Text(direction == .expense ? "Amount spent" : "Amount received")
                                    .font(.system(size: 12, weight: .medium))
                                    .foregroundStyle(colors.inkMuted)

                                PlasmaTypedAmountDisplay(
                                    rawInput: rawAmount,
                                    isWarning: isWarning,
                                    activeColor: isWarning ? colors.expense : colors.inkPrimary,
                                    mutedColor: colors.inkMuted
                                )

                                Text("Balance after: \(IndianRupeeFormatter.formatPaise(balanceAfterPaise, masked: store.preferences.privateMode))")
                                    .font(.system(size: 12, weight: .medium).monospacedDigit())
                                    .foregroundStyle(isWarning ? colors.expense : colors.inkSecondary)
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 4)
                                    .background(isWarning ? colors.expenseSoft : colors.backgroundSecondary)
                                    .clipShape(Capsule())

                                if let status = ocrStatus {
                                    Text(status)
                                        .font(.system(size: 11, weight: .medium))
                                        .foregroundStyle(colors.accentPrimary)
                                }
                            }
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 16)
                            .background(colors.surface)
                            .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).stroke(isWarning ? colors.expense.opacity(0.6) : colors.divider, lineWidth: 1))
                            .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
                        }
                        .buttonStyle(.plain)

                        // Custom 3×4 Numeric Keypad IMMEDIATELY below Amount Card (matches screen 03!)
                        if focusedField == nil {
                            keypadGrid
                        }

                        // Merchant or title
                        OutflowCard(padding: 12) {
                            TextField("Merchant or title (e.g. Swiggy, Rent)", text: $merchant)
                                .focused($focusedField, equals: .merchant)
                                .font(.system(size: 15, weight: .medium))
                                .foregroundStyle(colors.inkPrimary)
                            Divider().overlay(colors.divider)
                            TextField("Notes (optional)", text: $notes)
                                .focused($focusedField, equals: .notes)
                                .font(.system(size: 14))
                                .foregroundStyle(colors.inkSecondary)
                        }

                        // Category Picker
                        VStack(alignment: .leading, spacing: 8) {
                            Text("Category")
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundStyle(colors.inkSecondary)
                            let cats = store.categories.filter {
                                $0.categoryType == (direction == .income ? .income : .expense) && !$0.isArchived
                            }
                            ScrollView(.horizontal, showsIndicators: false) {
                                HStack(spacing: 8) {
                                    ForEach(cats) { cat in
                                        let active = selectedCategoryId == cat.id
                                        Button {
                                            OutflowHaptics.selection()
                                            focusedField = nil
                                            selectedCategoryId = cat.id
                                        } label: {
                                            HStack(spacing: 6) {
                                                Image(systemName: CategoryIconBadge.sfSymbol(for: cat.iconKey))
                                                    .font(.system(size: 12))
                                                Text(cat.name)
                                                    .font(.system(size: 13, weight: .semibold))
                                            }
                                            .foregroundStyle(active ? .white : colors.inkPrimary)
                                            .padding(.horizontal, 12)
                                            .padding(.vertical, 8)
                                            .background(active ? Color(hex: cat.colorHex) : colors.surface)
                                            .overlay(Capsule().stroke(active ? Color.clear : colors.divider, lineWidth: 1))
                                            .clipShape(Capsule())
                                        }
                                        .buttonStyle(.plain)
                                    }
                                }
                            }
                        }

                        // Account & Method
                        OutflowCard(padding: 12) {
                            HStack {
                                Text("Account").font(.system(size: 14, weight: .medium)).foregroundStyle(colors.inkSecondary)
                                Spacer()
                                Picker("Account", selection: $selectedAccountId) {
                                    ForEach(store.activeAccounts) { acc in
                                        Text(acc.displayName).tag(acc.id)
                                    }
                                }
                                .tint(colors.accentPrimary)
                            }
                            Divider().overlay(colors.divider)
                            HStack {
                                Text("Payment Method").font(.system(size: 14, weight: .medium)).foregroundStyle(colors.inkSecondary)
                                Spacer()
                                Picker("Method", selection: $paymentMethod) {
                                    ForEach(PaymentMethod.allCases, id: \.self) { m in
                                        Text(m.displayName).tag(m)
                                    }
                                }
                                .tint(colors.accentPrimary)
                            }
                        }

                        if direction == .expense {
                            ScrollView(.horizontal, showsIndicators: false) {
                                HStack(spacing: 8) {
                                    ForEach(ExpenseReflection.allCases, id: \.self) { ref in
                                        let active = reflection == ref
                                        Button {
                                            OutflowHaptics.selection()
                                            focusedField = nil
                                            reflection = active ? nil : ref
                                        } label: {
                                            Text(ref.displayName)
                                                .font(.system(size: 12, weight: .semibold))
                                                .foregroundStyle(active ? .white : colors.inkSecondary)
                                                .padding(.horizontal, 12)
                                                .padding(.vertical, 7)
                                                .background(active ? colors.accentPrimary : colors.surface)
                                                .overlay(Capsule().stroke(colors.divider, lineWidth: 1))
                                                .clipShape(Capsule())
                                        }
                                        .buttonStyle(.plain)
                                    }
                                }
                            }
                        }

                        #if canImport(UIKit)
                        PhotosPicker(selection: $selectedPhoto, matching: .images) {
                            HStack(spacing: 8) {
                                Image(systemName: "doc.viewfinder")
                                Text("Scan UPI Screenshot / Receipt (On-Device OCR)")
                                    .font(.system(size: 13, weight: .semibold))
                            }
                            .foregroundStyle(colors.accentPrimary)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                            .background(colors.accentSoft)
                            .clipShape(Capsule())
                        }
                        .onChange(of: selectedPhoto) { _, item in
                            guard let item else { return }
                            Task {
                                if let data = try? await item.loadTransferable(type: Data.self),
                                   let img = UIImage(data: data),
                                   let draft = await store.scanReceiptImage(img) {
                                    let rupees = draft.amountPaise / 100
                                    let rem = draft.amountPaise % 100
                                    rawAmount = rem == 0 ? "\(rupees)" : String(format: "%lld.%02lld", rupees, rem)
                                    merchant = draft.normalizedMerchant
                                    direction = draft.direction
                                    selectedCategoryId = draft.categoryId
                                    paymentMethod = draft.paymentMethod
                                    ocrStatus = "Extracted via on-device Vision OCR"
                                    OutflowHaptics.success()
                                } else {
                                    ocrStatus = "Could not detect an INR amount in image"
                                }
                            }
                        }
                        #endif
                    }
                    .padding(.horizontal, OutflowDimens.screenHorizontal)
                    .padding(.vertical, 12)
                }

                // Pinned bottom Save CTA
                OutflowPrimaryButton(
                    title: editing == nil ? "Save transaction" : "Update transaction",
                    enabled: parsedPaise > 0,
                    isWarning: isWarning,
                    leadingIcon: "checkmark",
                    action: saveTransaction
                )
                .padding(.horizontal, OutflowDimens.screenHorizontal)
                .padding(.top, 10)
                .padding(.bottom, 12)
                .background(colors.background)
                .overlay(alignment: .top) { Divider().overlay(colors.divider) }
            }
            .background(colors.background.ignoresSafeArea())
            .navigationTitle(editing == nil ? "Add transaction" : "Edit transaction")
            .outflowInlineTitle()
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                if focusedField != nil {
                    ToolbarItem(placement: .confirmationAction) {
                        Button("Done") { focusedField = nil }
                    }
                }
            }
            .onAppear {
                if let tx = editing {
                    let rupees = tx.amountPaise / 100
                    let rem = tx.amountPaise % 100
                    rawAmount = rem == 0 ? "\(rupees)" : String(format: "%lld.%02lld", rupees, rem)
                    direction = tx.direction
                    merchant = tx.merchantName
                    selectedCategoryId = tx.categoryId
                    selectedAccountId = tx.accountId
                    paymentMethod = tx.paymentMethod
                    reflection = tx.reflection
                    notes = tx.notes
                } else if let firstAcc = store.activeAccounts.first {
                    selectedAccountId = firstAcc.id
                }
            }
        }
    }

    private func directionPill(_ title: String, tag: TransactionDirection) -> some View {
        let active = direction == tag
        return Button {
            OutflowHaptics.selection()
            withAnimation(OutflowMotionSpecs.segmentSpring) {
                direction = tag
                selectedCategoryId = tag == .income ? "cat_salary" : "cat_food"
            }
        } label: {
            Text(title)
                .font(.system(size: 14, weight: .semibold))
                .foregroundStyle(active ? colors.inkPrimary : colors.inkMuted)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 9)
                .background(active ? colors.surfaceElevated : Color.clear)
                .clipShape(Capsule())
        }
        .buttonStyle(.plain)
    }

    private var keypadGrid: some View {
        let rows = [["1", "2", "3"], ["4", "5", "6"], ["7", "8", "9"], [".", "0", "⌫"]]
        return VStack(spacing: 8) {
            ForEach(rows, id: \.self) { row in
                HStack(spacing: 8) {
                    ForEach(row, id: \.self) { key in
                        Button {
                            OutflowHaptics.light()
                            handleKey(key)
                        } label: {
                            Group {
                                if key == "⌫" {
                                    Image(systemName: "delete.left.fill")
                                        .font(.system(size: 20, weight: .semibold))
                                } else {
                                    Text(key)
                                        .font(.system(size: 22, weight: .semibold))
                                }
                            }
                            .foregroundStyle(colors.inkPrimary)
                            .frame(maxWidth: .infinity)
                            .frame(height: 50)
                            .background(colors.surface)
                            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                            .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).stroke(colors.divider, lineWidth: 1))
                        }
                        .buttonStyle(OutflowPressButtonStyle(pressedScale: 0.94))
                    }
                }
            }
        }
    }

    private func handleKey(_ key: String) {
        if key == "⌫" {
            if !rawAmount.isEmpty { rawAmount.removeLast() }
        } else if key == "." {
            if !rawAmount.contains(".") {
                rawAmount = rawAmount.isEmpty ? "0." : rawAmount + "."
            }
        } else {
            if let dot = rawAmount.firstIndex(of: "."), rawAmount.distance(from: dot, to: rawAmount.endIndex) > 2 {
                return
            }
            if rawAmount.count < 11 {
                rawAmount = (rawAmount == "0") ? key : (rawAmount + key)
            }
        }
    }

    private func saveTransaction() {
        guard parsedPaise > 0 else { return }
        let rawMerchant = merchant.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            ? (store.category(for: selectedCategoryId)?.name ?? "Expense")
            : merchant.trimmingCharacters(in: .whitespacesAndNewlines)
        let normalized = MerchantNormalizer.normalize(rawMerchant, userRules: store.merchantRules)
        let nowMs = SystemClockProvider().nowMillis()

        let tx = OutflowTransaction(
            id: editing?.id ?? UUID().uuidString,
            amountPaise: parsedPaise,
            direction: direction,
            transactionType: editing?.transactionType ?? .standard,
            merchantName: rawMerchant,
            normalizedMerchant: normalized,
            categoryId: selectedCategoryId,
            accountId: selectedAccountId,
            paymentMethod: paymentMethod,
            occurredAtEpochMs: editing?.occurredAtEpochMs ?? nowMs,
            referenceNumber: editing?.referenceNumber,
            notes: notes.trimmingCharacters(in: .whitespacesAndNewlines),
            verificationStatus: editing != nil ? .userCorrected : .verified,
            transactionStatus: .completed,
            reflection: direction == .expense ? reflection : nil,
            createdAtEpochMs: editing?.createdAtEpochMs ?? nowMs,
            updatedAtEpochMs: nowMs,
            userModified: true
        )
        store.upsertTransaction(tx)
        OutflowHaptics.success()
        dismiss()
    }
}

// MARK: - 06 · Payment Details (Matches Reference Board Screen 06)

struct PaymentDetailView: View {
    @EnvironmentObject private var store: OutflowStore
    @Environment(\.outflowColors) private var colors
    @Environment(\.dismiss) private var dismiss

    let transaction: OutflowTransaction
    @State private var showEdit = false
    @State private var showDeleteConfirm = false

    private static let timeOnlyFormatter: DateFormatter = {
        let df = DateFormatter()
        df.dateFormat = "hh:mm a"
        return df
    }()

    var body: some View {
        let cat = store.category(for: transaction.categoryId)
        let acc = store.account(for: transaction.accountId)
        let privateMode = store.preferences.privateMode
        let txDate = Date(timeIntervalSince1970: Double(transaction.occurredAtEpochMs) / 1000.0)
        let safe = store.safeToSpend

        VStack(spacing: 0) {
            ScrollView {
                VStack(spacing: 16) {
                    // Centered receipt hero
                    VStack(spacing: 10) {
                        CategoryIconBadge(iconKey: cat?.iconKey ?? "category", colorHex: cat?.colorHex ?? "#FF710D", size: 64)
                        Text(transaction.normalizedMerchant)
                            .font(.system(size: 20, weight: .bold))
                            .foregroundStyle(colors.inkPrimary)
                        Text(privateMode ? IndianRupeeFormatter.maskedDisplay : "\(transaction.direction == .income ? "+" : "-")\(IndianRupeeFormatter.formatPaise(transaction.amountPaise))")
                            .font(.system(size: 32, weight: .bold).monospacedDigit())
                            .foregroundStyle(transaction.direction == .income ? colors.income : colors.inkPrimary)

                        Text(transaction.transactionStatus.rawValue.capitalized)
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundStyle(colors.income)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 5)
                            .background(colors.incomeSoft)
                            .clipShape(Capsule())
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 16)
                    .background(colors.surface)
                    .overlay(RoundedRectangle(cornerRadius: 22, style: .continuous).stroke(colors.divider, lineWidth: 1))
                    .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
                    .plasmaScreenReveal(order: 0, isHero: true)

                    // Structured metadata card
                    OutflowCard {
                        detailRow("Category", cat?.name ?? "Others")
                        Divider().overlay(colors.divider)
                        detailRow("Date", OutflowFormatters.dayMonthYear.string(from: txDate))
                        Divider().overlay(colors.divider)
                        detailRow("Time", Self.timeOnlyFormatter.string(from: txDate))
                        Divider().overlay(colors.divider)
                        detailRow("Account", acc?.displayName ?? "Primary Bank")
                        Divider().overlay(colors.divider)
                        detailRow("Payment method", transaction.paymentMethod.displayName)
                        if let ref = transaction.referenceNumber, !ref.isEmpty {
                            Divider().overlay(colors.divider)
                            detailRow("Reference", ref)
                        }
                        if let reflection = transaction.reflection {
                            Divider().overlay(colors.divider)
                            detailRow("Reflection", reflection.displayName)
                        }
                        if !transaction.notes.isEmpty {
                            Divider().overlay(colors.divider)
                            detailRow("Notes", transaction.notes)
                        }
                    }
                    .plasmaScreenReveal(order: 1)

                    // Monthly budget impact callout (matches screen 06!)
                    if safe.monthlyBudgetPaise > 0 {
                        VStack(alignment: .leading, spacing: 4) {
                            Text("Monthly budget impact")
                                .font(.system(size: 13, weight: .bold))
                                .foregroundStyle(colors.accentPrimary)
                            Text(safe.overspentPaise > 0
                                ? "You are over your monthly budget by \(IndianRupeeFormatter.formatPaise(safe.overspentPaise, masked: privateMode))."
                                : "You have \(IndianRupeeFormatter.formatPaise(safe.remainingBudgetPaise, masked: privateMode)) remaining for this month.")
                                .font(.system(size: 13))
                                .foregroundStyle(colors.inkSecondary)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(16)
                        .background(colors.accentSoft)
                        .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(colors.accentPrimary.opacity(0.25), lineWidth: 1))
                        .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                        .plasmaScreenReveal(order: 2)
                    }
                }
                .padding(OutflowDimens.screenHorizontal)
            }

            OutflowPrimaryButton(title: "Done") { dismiss() }
                .padding(.horizontal, OutflowDimens.screenHorizontal)
                .padding(.vertical, 12)
        }
        .background(colors.background.ignoresSafeArea())
        .navigationTitle("Payment details")
        .outflowInlineTitle()
        .toolbar {
            ToolbarItemGroup(placement: OutflowToolbarPlacement.trailing) {
                Button { showEdit = true } label: {
                    Image(systemName: "pencil").foregroundStyle(colors.inkPrimary)
                }
                Button { showDeleteConfirm = true } label: {
                    Image(systemName: "trash").foregroundStyle(colors.expense)
                }
            }
        }
        .sheet(isPresented: $showEdit) {
            AddExpenseSheet(editing: transaction)
        }
        .confirmationDialog("Delete this transaction?", isPresented: $showDeleteConfirm, titleVisibility: .visible) {
            Button("Delete", role: .destructive) {
                store.deleteTransaction(id: transaction.id)
                dismiss()
            }
        }
    }

    private func detailRow(_ label: String, _ value: String) -> some View {
        HStack {
            Text(label).font(.system(size: 14)).foregroundStyle(colors.inkMuted)
            Spacer()
            Text(value).font(.system(size: 14, weight: .semibold)).foregroundStyle(colors.inkPrimary)
        }
    }
}
