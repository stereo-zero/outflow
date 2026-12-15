import Foundation
import CryptoKit
import Security
import OutflowCore
#if canImport(UIKit)
import UIKit
#endif

/// Matches Android `BackupPayloadV1` for 100% lossless Android <-> iOS encrypted backup migration.
struct BackupPayloadV1: Codable {
    var schemaVersion: Int = 1
    var exportedAtEpochMs: Int64
    var accounts: [Account]
    var categories: [OutflowCategory]
    var transactions: [OutflowTransaction]
    var budgets: [Budget]
    var subscriptions: [Subscription]
    var savingsGoals: [SavingsGoal]
    var merchantRules: [MerchantRule]
    var transactionSources: [TransactionSource] = []
}

/// Matches Android `EncryptedBackupEnvelopeV1` (PBKDF2WithHmacSHA256 + AES/GCM/NoPadding).
struct EncryptedBackupEnvelopeV1: Codable {
    var schemaVersion: Int = 1
    var format: String = "outflow-backup-v1"
    var kdf: String = "PBKDF2WithHmacSHA256"
    var iterations: Int = 120_000
    var cipher: String = "AES/GCM/NoPadding"
    var saltBase64: String
    var ivBase64: String
    var ciphertextBase64: String
}

enum BackupError: LocalizedError {
    case passphraseTooShort
    case fileTooLarge
    case invalidFormat
    case tamperedPayload
    case keyDerivationFailed
    case decryptionFailed

    var errorDescription: String? {
        switch self {
        case .passphraseTooShort: return "Backup passphrase must be at least 6 characters."
        case .fileTooLarge: return "Backup file exceeds maximum safe size (25 MB)."
        case .invalidFormat: return "Unsupported or invalid backup format/parameters."
        case .tamperedPayload: return "Backup contains invalid or negative financial values."
        case .keyDerivationFailed: return "Could not derive encryption key."
        case .decryptionFailed: return "Wrong passphrase or corrupted backup file."
        }
    }
}

enum EncryptedBackupManager {
    private static let iterations: UInt32 = 120_000
    private static let minAllowedIterations = 100_000
    private static let maxAllowedIterations = 1_000_000
    static let maxBackupFileBytes = 25 * 1024 * 1024

    static func exportEncryptedBackup(payload: BackupPayloadV1, passphrase: String) throws -> Data {
        guard passphrase.count >= 6 else { throw BackupError.passphraseTooShort }

        var plaintext = try JSONEncoder().encode(payload)
        defer { plaintext.resetBytes(in: 0..<plaintext.count) }

        var salt = Data(count: 16)
        var iv = Data(count: 12)
        let s1 = salt.withUnsafeMutableBytes { SecRandomCopyBytes(kSecRandomDefault, 16, $0.baseAddress!) }
        let s2 = iv.withUnsafeMutableBytes { SecRandomCopyBytes(kSecRandomDefault, 12, $0.baseAddress!) }
        guard s1 == errSecSuccess && s2 == errSecSuccess else { throw BackupError.keyDerivationFailed }

        guard var keyData = OutflowSecurity.derivePBKDF2(password: passphrase, salt: salt, iterations: iterations, keyLength: 32) else {
            throw BackupError.keyDerivationFailed
        }
        defer { keyData.resetBytes(in: 0..<keyData.count) }

        let key = SymmetricKey(data: keyData)
        let nonce = try AES.GCM.Nonce(data: iv)
        let sealed = try AES.GCM.seal(plaintext, using: key, nonce: nonce)
        var combinedCipherAndTag = Data()
        combinedCipherAndTag.append(sealed.ciphertext)
        combinedCipherAndTag.append(sealed.tag)

        let envelope = EncryptedBackupEnvelopeV1(
            schemaVersion: 1,
            format: "outflow-backup-v1",
            kdf: "PBKDF2WithHmacSHA256",
            iterations: Int(iterations),
            cipher: "AES/GCM/NoPadding",
            saltBase64: salt.base64EncodedString(),
            ivBase64: iv.base64EncodedString(),
            ciphertextBase64: combinedCipherAndTag.base64EncodedString()
        )
        return try JSONEncoder().encode(envelope)
    }

    static func restoreEncryptedBackup(data: Data, passphrase: String) throws -> BackupPayloadV1 {
        guard data.count <= maxBackupFileBytes else { throw BackupError.fileTooLarge }

        let envelope = try JSONDecoder().decode(EncryptedBackupEnvelopeV1.self, from: data)
        guard envelope.schemaVersion == 1,
              envelope.format == "outflow-backup-v1",
              envelope.kdf == "PBKDF2WithHmacSHA256",
              envelope.cipher == "AES/GCM/NoPadding",
              envelope.iterations >= minAllowedIterations,
              envelope.iterations <= maxAllowedIterations else {
            throw BackupError.invalidFormat
        }
        guard let salt = Data(base64Encoded: envelope.saltBase64),
              salt.count >= 16,
              let iv = Data(base64Encoded: envelope.ivBase64),
              iv.count == 12,
              let cipherWithTag = Data(base64Encoded: envelope.ciphertextBase64),
              cipherWithTag.count >= 16 else {
            throw BackupError.invalidFormat
        }
        guard var keyData = OutflowSecurity.derivePBKDF2(
            password: passphrase,
            salt: salt,
            iterations: UInt32(envelope.iterations),
            keyLength: 32
        ) else {
            throw BackupError.keyDerivationFailed
        }
        defer { keyData.resetBytes(in: 0..<keyData.count) }

        let ciphertext = cipherWithTag.prefix(cipherWithTag.count - 16)
        let tag = cipherWithTag.suffix(16)
        let payload: BackupPayloadV1
        do {
            let key = SymmetricKey(data: keyData)
            let nonce = try AES.GCM.Nonce(data: iv)
            let box = try AES.GCM.SealedBox(nonce: nonce, ciphertext: ciphertext, tag: tag)
            var plaintext = try AES.GCM.open(box, using: key)
            defer { plaintext.resetBytes(in: 0..<plaintext.count) }
            payload = try JSONDecoder().decode(BackupPayloadV1.self, from: plaintext)
        } catch {
            throw BackupError.decryptionFailed
        }

        // Validate domain invariants (synthesized Decodable bypasses struct init preconditions!)
        guard validateRestoredPayload(payload) else {
            throw BackupError.tamperedPayload
        }
        return payload
    }

    private static func validateRestoredPayload(_ payload: BackupPayloadV1) -> Bool {
        guard payload.schemaVersion == 1 else { return false }
        for tx in payload.transactions {
            if tx.id.isEmpty || tx.amountPaise < 0 || tx.merchantName.count > 512 || tx.notes.count > 2048 {
                return false
            }
        }
        for b in payload.budgets {
            if b.id.isEmpty || b.limitPaise < 0 { return false }
        }
        for s in payload.subscriptions {
            if s.id.isEmpty || s.amountPaise < 0 { return false }
        }
        for g in payload.savingsGoals {
            if g.id.isEmpty || g.targetPaise < 0 || g.allocatedPaise < 0 { return false }
        }
        return true
    }

    #if canImport(UIKit)
    static func generatePdfReport(
        transactions: [OutflowTransaction],
        categories: [OutflowCategory],
        periodLabel: String
    ) -> Data {
        let pageRect = CGRect(x: 0, y: 0, width: 595, height: 842)
        let margin: CGFloat = 36
        let renderer = UIGraphicsPDFRenderer(bounds: pageRect)

        let analytics = AnalyticsCalculator.computePeriodAnalytics(transactions: transactions, categories: categories)
        let catMap = Dictionary(uniqueKeysWithValues: categories.map { ($0.id, $0.name) })
        let df = DateFormatter()
        df.dateFormat = "dd MMM yyyy"

        return renderer.pdfData { ctx in
            ctx.beginPage()
            let cg = ctx.cgContext

            // Branded dark header banner
            let headerRect = CGRect(x: margin, y: margin, width: pageRect.width - margin * 2, height: 84)
            cg.setFillColor(UIColor(red: 0.10, green: 0.10, blue: 0.15, alpha: 1).cgColor)
            UIBezierPath(roundedRect: headerRect, cornerRadius: 14).fill()

            let accentBar = CGRect(x: margin, y: margin, width: 8, height: 84)
            cg.setFillColor(UIColor(red: 1.0, green: 0.44, blue: 0.05, alpha: 1).cgColor)
            UIBezierPath(roundedRect: accentBar, cornerRadius: 4).fill()

            let titleAttrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.boldSystemFont(ofSize: 20),
                .foregroundColor: UIColor.white
            ]
            let subAttrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.systemFont(ofSize: 11),
                .foregroundColor: UIColor(white: 0.82, alpha: 1)
            ]
            let sectionAttrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.boldSystemFont(ofSize: 13),
                .foregroundColor: UIColor(red: 0.10, green: 0.10, blue: 0.15, alpha: 1)
            ]
            let bodyAttrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.systemFont(ofSize: 10),
                .foregroundColor: UIColor(red: 0.17, green: 0.16, blue: 0.22, alpha: 1)
            ]
            let mutedAttrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.systemFont(ofSize: 9.5),
                .foregroundColor: UIColor(red: 0.43, green: 0.42, blue: 0.50, alpha: 1)
            ]

            NSString(string: "Outflow Financial Report").draw(at: CGPoint(x: margin + 22, y: margin + 16), withAttributes: titleAttrs)
            NSString(string: "Period: \(periodLabel)").draw(at: CGPoint(x: margin + 22, y: margin + 44), withAttributes: subAttrs)
            NSString(string: "Generated \(df.string(from: Date())) • Local & Private").draw(at: CGPoint(x: margin + 22, y: margin + 60), withAttributes: subAttrs)

            // KPI row
            var y = margin + 104
            let gap: CGFloat = 12
            let boxW = (pageRect.width - margin * 2 - gap * 2) / 3
            let kpis: [(String, String, UIColor)] = [
                ("Total Income", IndianRupeeFormatter.formatPaise(analytics.totalIncomePaise), UIColor(red: 0.07, green: 0.52, blue: 0.31, alpha: 1)),
                ("Total Expenses", IndianRupeeFormatter.formatPaise(analytics.totalExpensePaise), UIColor(red: 0.84, green: 0.20, blue: 0.20, alpha: 1)),
                ("Net Flow", IndianRupeeFormatter.formatPaise(analytics.netSavingsPaise), UIColor(red: 0.10, green: 0.10, blue: 0.15, alpha: 1))
            ]
            for (idx, item) in kpis.enumerated() {
                let x = margin + CGFloat(idx) * (boxW + gap)
                cg.setFillColor(UIColor(red: 0.96, green: 0.96, blue: 0.97, alpha: 1).cgColor)
                UIBezierPath(roundedRect: CGRect(x: x, y: y, width: boxW, height: 56), cornerRadius: 10).fill()
                NSString(string: item.0).draw(at: CGPoint(x: x + 12, y: y + 10), withAttributes: mutedAttrs)
                NSString(string: item.1).draw(at: CGPoint(x: x + 12, y: y + 28), withAttributes: [
                    .font: UIFont.boldSystemFont(ofSize: 13),
                    .foregroundColor: item.2
                ])
            }
            y += 78

            // OutflowCategory breakdown
            if !analytics.categoryBreakdown.isEmpty {
                NSString(string: "Spending by Category").draw(at: CGPoint(x: margin, y: y), withAttributes: sectionAttrs)
                y += 20
                for slice in analytics.categoryBreakdown.prefix(8) {
                    NSString(string: slice.categoryName).draw(at: CGPoint(x: margin, y: y), withAttributes: bodyAttrs)
                    NSString(string: IndianRupeeFormatter.formatPaise(slice.amountPaise)).draw(at: CGPoint(x: pageRect.width - margin - 90, y: y), withAttributes: bodyAttrs)
                    y += 16
                }
                y += 14
            }

            // Transactions table
            func drawHeader() {
                NSString(string: "Transactions").draw(at: CGPoint(x: margin, y: y), withAttributes: sectionAttrs)
                y += 18
                NSString(string: "Date").draw(at: CGPoint(x: margin, y: y), withAttributes: mutedAttrs)
                NSString(string: "Merchant").draw(at: CGPoint(x: margin + 78, y: y), withAttributes: mutedAttrs)
                NSString(string: "Category").draw(at: CGPoint(x: margin + 255, y: y), withAttributes: mutedAttrs)
                NSString(string: "Amount").draw(at: CGPoint(x: pageRect.width - margin - 80, y: y), withAttributes: mutedAttrs)
                y += 16
            }

            drawHeader()
            for tx in transactions {
                if y > pageRect.height - margin - 24 {
                    ctx.beginPage()
                    y = margin
                    drawHeader()
                }
                let dStr = df.string(from: Date(timeIntervalSince1970: Double(tx.occurredAtEpochMs) / 1000.0))
                let sign = tx.direction == .income ? "+" : "-"
                let amt = "\(sign)\(IndianRupeeFormatter.formatPaise(tx.amountPaise))"
                NSString(string: dStr).draw(at: CGPoint(x: margin, y: y), withAttributes: bodyAttrs)
                NSString(string: String(tx.normalizedMerchant.prefix(28))).draw(at: CGPoint(x: margin + 78, y: y), withAttributes: bodyAttrs)
                NSString(string: String((catMap[tx.categoryId] ?? "Others").prefix(18))).draw(at: CGPoint(x: margin + 255, y: y), withAttributes: bodyAttrs)
                NSString(string: amt).draw(at: CGPoint(x: pageRect.width - margin - 80, y: y), withAttributes: bodyAttrs)
                y += 16
            }
        }
    }
    #endif
}
