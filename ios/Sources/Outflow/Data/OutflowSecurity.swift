import Foundation
import Security
import CommonCrypto
import CryptoKit
import LocalAuthentication

enum PinVerificationResult: Equatable {
    case success
    case invalid(failedAttempts: Int, remainingAttemptsBeforeLockout: Int)
    case lockedOut(remainingSeconds: Int)
}

enum OutflowSecurity {
    private static let service = "com.outflow.finance.security"
    private static let masterKeyAccount = "vault_master_key_v1"
    private static let pinHashAccount = "app_lock_pin_hash_v1"
    private static let pinSaltAccount = "app_lock_pin_salt_v1"
    private static let pinLockoutAccount = "app_lock_pin_lockout_v1"
    private static let pbkdf2Iterations: UInt32 = 120_000
    static let maxAttemptsBeforeLockout = 5

    private struct LockoutState: Codable {
        var failedAttempts: Int
        var lockedUntilEpochMs: Int64
    }

    // MARK: - Keychain Master Key (AES-256)

    static func getOrCreateMasterKey() -> SymmetricKey {
        if let existing = readKeychainData(account: masterKeyAccount), existing.count == 32 {
            return SymmetricKey(data: existing)
        }
        let key = SymmetricKey(size: .bits256)
        var raw = key.withUnsafeBytes { Data($0) }
        defer { raw.resetBytes(in: 0..<raw.count) }
        saveKeychainData(raw, account: masterKeyAccount)
        return key
    }

    // MARK: - 4-Digit PIN (PBKDF2-HMAC-SHA256 + Keychain-Persisted Rate Limiting)

    static var hasPinConfigured: Bool {
        readKeychainData(account: pinHashAccount) != nil
    }

    static func remainingLockoutSeconds(nowMs: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) -> Int {
        guard let state = loadLockoutState() else { return 0 }
        let remMs = state.lockedUntilEpochMs - nowMs
        guard remMs > 0 else { return 0 }
        return Int((remMs + 999) / 1000)
    }

    static func setPin(_ pin: String) -> Bool {
        guard pin.count == 4, pin.allSatisfy(\.isNumber) else { return false }
        var salt = Data(count: 16)
        let rngStatus = salt.withUnsafeMutableBytes { SecRandomCopyBytes(kSecRandomDefault, 16, $0.baseAddress!) }
        guard rngStatus == errSecSuccess else { return false }

        guard var derived = derivePBKDF2(password: pin, salt: salt, iterations: pbkdf2Iterations, keyLength: 32) else {
            return false
        }
        defer {
            derived.resetBytes(in: 0..<derived.count)
            salt.resetBytes(in: 0..<salt.count)
        }
        saveKeychainData(salt, account: pinSaltAccount)
        saveKeychainData(derived, account: pinHashAccount)
        resetLockout()
        return true
    }

    static func verifyPin(_ pin: String, nowMs: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) -> PinVerificationResult {
        let lockedSecs = remainingLockoutSeconds(nowMs: nowMs)
        if lockedSecs > 0 {
            return .lockedOut(remainingSeconds: lockedSecs)
        }

        guard var salt = readKeychainData(account: pinSaltAccount),
              var expected = readKeychainData(account: pinHashAccount),
              var candidate = derivePBKDF2(password: pin, salt: salt, iterations: pbkdf2Iterations, keyLength: 32) else {
            return .invalid(failedAttempts: 0, remainingAttemptsBeforeLockout: maxAttemptsBeforeLockout)
        }
        defer {
            salt.resetBytes(in: 0..<salt.count)
            expected.resetBytes(in: 0..<expected.count)
            candidate.resetBytes(in: 0..<candidate.count)
        }

        if constantTimeEqual(candidate, expected) {
            resetLockout()
            return .success
        }

        var state = loadLockoutState() ?? LockoutState(failedAttempts: 0, lockedUntilEpochMs: 0)
        state.failedAttempts += 1

        if state.failedAttempts >= maxAttemptsBeforeLockout {
            let durationMs: Int64
            if state.failedAttempts >= 10 {
                durationMs = 300_000
            } else if state.failedAttempts >= 8 {
                durationMs = 120_000
            } else {
                durationMs = 30_000
            }
            state.lockedUntilEpochMs = nowMs + durationMs
            saveLockoutState(state)
            return .lockedOut(remainingSeconds: Int(durationMs / 1000))
        } else {
            saveLockoutState(state)
            return .invalid(
                failedAttempts: state.failedAttempts,
                remainingAttemptsBeforeLockout: max(0, maxAttemptsBeforeLockout - state.failedAttempts)
            )
        }
    }

    static func resetLockout() {
        deleteKeychainItem(account: pinLockoutAccount)
    }

    static func clearPin() {
        deleteKeychainItem(account: pinHashAccount)
        deleteKeychainItem(account: pinSaltAccount)
        resetLockout()
    }

    private static func loadLockoutState() -> LockoutState? {
        guard let data = readKeychainData(account: pinLockoutAccount) else { return nil }
        return try? JSONDecoder().decode(LockoutState.self, from: data)
    }

    private static func saveLockoutState(_ state: LockoutState) {
        if let data = try? JSONEncoder().encode(state) {
            saveKeychainData(data, account: pinLockoutAccount)
        }
    }

    // MARK: - Biometrics (Face ID / Touch ID)

    static func canUseBiometrics() -> Bool {
        let context = LAContext()
        var error: NSError?
        return context.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: &error)
    }

    static func biometricLabel() -> String {
        let context = LAContext()
        var error: NSError?
        _ = context.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: &error)
        switch context.biometryType {
        case .faceID: return "Face ID"
        case .touchID: return "Touch ID"
        default: return "Biometrics"
        }
    }

    static func authenticateBiometrics(reason: String = "Unlock Outflow") async -> Bool {
        let context = LAContext()
        var error: NSError?
        guard context.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: &error) else {
            return false
        }
        return await withCheckedContinuation { continuation in
            context.evaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, localizedReason: reason) { success, _ in
                if success { resetLockout() }
                continuation.resume(returning: success)
            }
        }
    }

    // MARK: - PBKDF2 Helper

    static func derivePBKDF2(password: String, salt: Data, iterations: UInt32, keyLength: Int) -> Data? {
        guard var passwordData = password.data(using: .utf8) else { return nil }
        defer { passwordData.resetBytes(in: 0..<passwordData.count) }
        var derived = Data(count: keyLength)
        let status = derived.withUnsafeMutableBytes { derivedPtr in
            salt.withUnsafeBytes { saltPtr in
                passwordData.withUnsafeBytes { passPtr in
                    CCKeyDerivationPBKDF(
                        CCPBKDFAlgorithm(kCCPBKDF2),
                        passPtr.bindMemory(to: Int8.self).baseAddress,
                        passwordData.count,
                        saltPtr.bindMemory(to: UInt8.self).baseAddress,
                        salt.count,
                        CCPseudoRandomAlgorithm(kCCPRFHmacAlgSHA256),
                        iterations,
                        derivedPtr.bindMemory(to: UInt8.self).baseAddress,
                        keyLength
                    )
                }
            }
        }
        return status == kCCSuccess ? derived : nil
    }

    private static func constantTimeEqual(_ a: Data, _ b: Data) -> Bool {
        guard a.count == b.count else { return false }
        var diff: UInt8 = 0
        for i in 0..<a.count { diff |= a[i] ^ b[i] }
        return diff == 0
    }

    // MARK: - Keychain Primitives

    private static func saveKeychainData(_ data: Data, account: String) {
        deleteKeychainItem(account: account)
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
            kSecValueData as String: data,
            kSecAttrAccessible as String: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        ]
        SecItemAdd(query as CFDictionary, nil)
    }

    private static func readKeychainData(account: String) -> Data? {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne
        ]
        var item: CFTypeRef?
        let status = SecItemCopyMatching(query as CFDictionary, &item)
        guard status == errSecSuccess else { return nil }
        return item as? Data
    }

    private static func deleteKeychainItem(account: String) {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account
        ]
        SecItemDelete(query as CFDictionary)
    }
}
