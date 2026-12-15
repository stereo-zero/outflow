import Foundation

public struct ParsedReceiptDraft: Equatable, Sendable {
    public let amountPaise: Int64
    public let merchantName: String
    public let normalizedMerchant: String
    public let categoryId: String
    public let direction: TransactionDirection
    public let paymentMethod: PaymentMethod
    public let referenceNumber: String?

    public init(
        amountPaise: Int64,
        merchantName: String,
        normalizedMerchant: String,
        categoryId: String,
        direction: TransactionDirection = .expense,
        paymentMethod: PaymentMethod = .upi,
        referenceNumber: String? = nil
    ) {
        self.amountPaise = amountPaise
        self.merchantName = merchantName
        self.normalizedMerchant = normalizedMerchant
        self.categoryId = categoryId
        self.direction = direction
        self.paymentMethod = paymentMethod
        self.referenceNumber = referenceNumber
    }
}

public enum CsvAndReceiptEngine {
    private static let formulaPrefixes: Set<Character> = ["=", "+", "-", "@", "\t", "\r"]

    public static let maxCsvImportRows = 50_000

    /// RFC 4180 CSV cell escaping with spreadsheet formula-injection neutralization
    /// (also catches leading-whitespace-padded formulas such as " =CMD(...)").
    public static func escapeCsvCell(_ raw: String) -> String {
        let trimmedLeading = raw.drop(while: { $0 == " " })
        let neutralized: String
        if let first = trimmedLeading.first, formulaPrefixes.contains(first) {
            neutralized = "'\(raw)"
        } else if let first = raw.first, formulaPrefixes.contains(first) {
            neutralized = "'\(raw)"
        } else {
            neutralized = raw
        }
        let needsQuoting = neutralized.contains(where: { $0 == "," || $0 == "\"" || $0 == "\n" || $0 == "\r" })
        if needsQuoting {
            return "\"\(neutralized.replacingOccurrences(of: "\"", with: "\"\""))\""
        }
        return neutralized
    }

    public static func exportTransactionsCsv(
        transactions: [OutflowTransaction],
        categories: [OutflowCategory],
        accounts: [Account]
    ) -> String {
        let catMap = Dictionary(uniqueKeysWithValues: categories.map { ($0.id, $0.name) })
        let accMap = Dictionary(uniqueKeysWithValues: accounts.map { ($0.id, $0.displayName) })
        let iso = ISO8601DateFormatter()

        var lines: [String] = [
            "Date,Merchant,OutflowCategory,Account,Direction,Type,Amount (INR),Payment Method,Status,Reference,Reflection,Notes"
        ]

        for tx in transactions {
            let dateStr = iso.string(from: Date(timeIntervalSince1970: Double(tx.occurredAtEpochMs) / 1000.0))
            let rupees = tx.amountPaise / 100
            let rem = tx.amountPaise % 100
            let amtStr = String(format: "%lld.%02lld", rupees, rem)

            let cells = [
                dateStr,
                tx.merchantName,
                catMap[tx.categoryId] ?? tx.categoryId,
                accMap[tx.accountId] ?? tx.accountId,
                tx.direction.rawValue,
                tx.transactionType.rawValue,
                amtStr,
                tx.paymentMethod.rawValue,
                tx.transactionStatus.rawValue,
                tx.referenceNumber ?? "",
                tx.reflection?.rawValue ?? "",
                tx.notes
            ]
            lines.append(cells.map(escapeCsvCell).joined(separator: ","))
        }
        return lines.joined(separator: "\n")
    }

    /// Parses common Indian bank statement CSVs (HDFC/ICICI/SBI/Axis/Outflow export) into transactions.
    public static func importTransactionsCsv(
        csvText: String,
        defaultAccountId: String = DefaultCategories.defaultBankAccountId,
        userRules: [MerchantRule] = [],
        nowEpochMs: Int64 = SystemClockProvider().nowMillis()
    ) -> [OutflowTransaction] {
        let rawLines = csvText.components(separatedBy: .newlines).filter { !$0.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
        guard rawLines.count >= 2 else { return [] }

        let header = parseCsvRow(rawLines[0]).map { $0.lowercased().trimmingCharacters(in: .whitespacesAndNewlines) }
        let dateIdx = header.firstIndex(where: { $0.contains("date") }) ?? 0
        let descIdx = header.firstIndex(where: { $0.contains("merchant") || $0.contains("narration") || $0.contains("description") || $0.contains("particular") }) ?? 1
        let debitIdx = header.firstIndex(where: { $0.contains("debit") || $0.contains("withdrawal") })
        let creditIdx = header.firstIndex(where: { $0.contains("credit") || $0.contains("deposit") })
        let amountIdx = header.firstIndex(where: { $0.contains("amount") })
        let directionIdx = header.firstIndex(where: { $0.contains("direction") })

        var results: [OutflowTransaction] = []
        let df1 = DateFormatter(); df1.dateFormat = "dd/MM/yyyy"; df1.locale = Locale(identifier: "en_US_POSIX")
        let df2 = DateFormatter(); df2.dateFormat = "dd-MM-yyyy"; df2.locale = Locale(identifier: "en_US_POSIX")
        let df3 = DateFormatter(); df3.dateFormat = "yyyy-MM-dd"; df3.locale = Locale(identifier: "en_US_POSIX")
        let iso = ISO8601DateFormatter()

        for line in rawLines.dropFirst().prefix(maxCsvImportRows) {
            let cols = parseCsvRow(line)
            guard cols.count > max(dateIdx, descIdx) else { continue }

            let rawDesc = String(cols[descIdx].trimmingCharacters(in: .whitespacesAndNewlines).prefix(256))
            guard !rawDesc.isEmpty else { continue }

            var amountPaise: Int64 = 0
            var direction: TransactionDirection = .expense

            if let dIdx = debitIdx, dIdx < cols.count, let paise = IndianRupeeFormatter.parseRupeesStringToPaise(cols[dIdx]), paise > 0 {
                amountPaise = paise
                direction = .expense
            } else if let cIdx = creditIdx, cIdx < cols.count, let paise = IndianRupeeFormatter.parseRupeesStringToPaise(cols[cIdx]), paise > 0 {
                amountPaise = paise
                direction = .income
            } else if let aIdx = amountIdx, aIdx < cols.count, let paise = IndianRupeeFormatter.parseRupeesStringToPaise(cols[aIdx]), paise > 0 {
                amountPaise = paise
                if let dirIdx = directionIdx, dirIdx < cols.count, cols[dirIdx].uppercased().contains("INCOME") {
                    direction = .income
                }
            } else {
                continue
            }

            let rawDate = cols[dateIdx].trimmingCharacters(in: .whitespacesAndNewlines)
            let parsedDate = iso.date(from: rawDate) ?? df1.date(from: rawDate) ?? df2.date(from: rawDate) ?? df3.date(from: rawDate)
            let occurredMs = parsedDate.map { Int64($0.timeIntervalSince1970 * 1000.0) } ?? nowEpochMs

            let normalized = MerchantNormalizer.normalize(rawDesc, userRules: userRules)
            let categoryId = CategoryClassifier.classify(rawMerchant: rawDesc, normalizedMerchant: normalized, direction: direction, userRules: userRules)
            let method: PaymentMethod = rawDesc.lowercased().contains("upi") ? .upi : (rawDesc.lowercased().contains("card") ? .debitCard : .netBanking)

            results.append(
                OutflowTransaction(
                    amountPaise: amountPaise,
                    direction: direction,
                    merchantName: rawDesc,
                    normalizedMerchant: normalized,
                    categoryId: categoryId,
                    accountId: defaultAccountId,
                    paymentMethod: method,
                    occurredAtEpochMs: occurredMs,
                    verificationStatus: .autoDetected
                )
            )
        }
        return results
    }

    /// Parses on-device Vision OCR text from UPI screenshots (GPay, PhonePe, Paytm, BHIM) or receipts.
    /// Never persists raw OCR text — returns only structured transaction fields.
    public static func parseReceiptOcrText(
        _ ocrLines: [String],
        userRules: [MerchantRule] = []
    ) -> ParsedReceiptDraft? {
        let joined = ocrLines.joined(separator: "\n")
        let lower = joined.lowercased()

        // Extract INR amount (₹450, Rs. 1,250.50, INR 320)
        let amountPatterns = [
            #"(?:₹|rs\.?|inr)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"#,
            #"(?:paid|amount|total)\s*[:\-]?\s*(?:₹|rs\.?|inr)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"#
        ]
        var extractedPaise: Int64?
        for pattern in amountPatterns {
            if let regex = try? NSRegularExpression(pattern: pattern, options: [.caseInsensitive]),
               let match = regex.firstMatch(in: joined, range: NSRange(joined.startIndex..., in: joined)),
               let range = Range(match.range(at: 1), in: joined),
               let paise = IndianRupeeFormatter.parseRupeesStringToPaise(String(joined[range])),
               paise > 0 {
                extractedPaise = paise
                break
            }
        }
        guard let amountPaise = extractedPaise else { return nil }

        let direction: TransactionDirection = (lower.contains("received from") || lower.contains("credited")) ? .income : .expense

        // Extract merchant line
        var rawMerchant = "UPI Payment"
        let merchantRegex = try? NSRegularExpression(pattern: #"(?:paid to|to|sent to|merchant|received from)\s*[:\-]?\s*([A-Za-z0-9 &'.\-]{2,40})"#, options: [.caseInsensitive])
        if let match = merchantRegex?.firstMatch(in: joined, range: NSRange(joined.startIndex..., in: joined)),
           let range = Range(match.range(at: 1), in: joined) {
            rawMerchant = String(joined[range]).trimmingCharacters(in: .whitespacesAndNewlines)
        } else if let candidate = ocrLines.first(where: { line in
            let t = line.trimmingCharacters(in: .whitespacesAndNewlines)
            return t.count >= 3 && t.count <= 32 && !t.contains("₹") && !t.lowercased().contains("payment") && !t.lowercased().contains("success")
        }) {
            rawMerchant = candidate
        }

        // Extract UPI UTR / ref number if present
        var refNum: String?
        if let refRegex = try? NSRegularExpression(pattern: #"(?:utr|upi\s*ref|ref\s*no|transaction\s*id)[\s:#\-]*([A-Za-z0-9]{8,22})"#, options: [.caseInsensitive]),
           let match = refRegex.firstMatch(in: joined, range: NSRange(joined.startIndex..., in: joined)),
           let range = Range(match.range(at: 1), in: joined) {
            refNum = String(joined[range])
        }

        let normalized = MerchantNormalizer.normalize(rawMerchant, userRules: userRules)
        let catId = CategoryClassifier.classify(rawMerchant: rawMerchant, normalizedMerchant: normalized, direction: direction, userRules: userRules)
        let method: PaymentMethod = lower.contains("card") ? .creditCard : .upi

        return ParsedReceiptDraft(
            amountPaise: amountPaise,
            merchantName: rawMerchant,
            normalizedMerchant: normalized,
            categoryId: catId,
            direction: direction,
            paymentMethod: method,
            referenceNumber: refNum
        )
    }

    private static func parseCsvRow(_ row: String) -> [String] {
        var result: [String] = []
        var current = ""
        var inQuotes = false
        var idx = row.startIndex
        while idx < row.endIndex {
            let ch = row[idx]
            if inQuotes {
                if ch == "\"" {
                    let next = row.index(after: idx)
                    if next < row.endIndex && row[next] == "\"" {
                        current.append("\"")
                        idx = next
                    } else {
                        inQuotes = false
                    }
                } else {
                    current.append(ch)
                }
            } else {
                if ch == "\"" {
                    inQuotes = true
                } else if ch == "," {
                    result.append(current)
                    current = ""
                } else {
                    current.append(ch)
                }
            }
            idx = row.index(after: idx)
        }
        result.append(current)
        return result
    }
}
