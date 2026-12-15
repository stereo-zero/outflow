# Outflow iOS Roadmap & `xtool` Compatibility Analysis

Outflow v1 targets Android. Outflow v2 will bring a native **Swift / SwiftUI** client to iOS sharing the exact same financial math, design tokens, and encrypted backup format.

---

## 1. Planned Native iOS Architecture

| Layer | Technology | Android Parity Target |
| :--- | :--- | :--- |
| **Domain Package (`OutflowCore`)** | Pure Swift Package (`Package.swift`, zero UIKit/SwiftUI imports), `Int64` paise, `Codable` structs | `:core-domain` (verified against `shared/test-fixtures/financial-vectors.json`) |
| **UI & Navigation** | SwiftUI (`NavigationStack`, custom floating pill tab bar) + `shared/design-tokens/tokens.json` | Jetpack Compose + `OutflowTheme` |
| **Charts** | Apple **Swift Charts** (`BarMark`, `SectorMark`, `AreaMark`) + SwiftUI `Canvas` (heatmap & rings) | Compose Canvas charts |
| **Encrypted Persistence** | **SQLite + SQLCipher (via GRDB.swift)** *(recommended for exact relational & encryption parity)* or SwiftData with `NSFileProtectionComplete` | Room + SQLCipher 4.9.0 |
| **Secrets & App Lock** | **iOS Keychain** (`kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`) + **`LocalAuthentication`** (Face ID / Touch ID) | `AndroidKeyStore` + `BiometricPrompt` + PBKDF2 PIN |
| **Exports & Reports** | `UIDocumentPicker` CSV (with spreadsheet formula neutralization) + **`PDFKit`** | SAF CSV + Android `PdfDocument` |
| **Background & Alerts** | `UNUserNotificationCenter` + `BGAppRefreshTask` | `NotificationManager` + WorkManager |

### Why GRDB + SQLCipher Over Pure SwiftData
While SwiftData integrates cleanly with SwiftUI, **GRDB + SQLCipher** is the recommended primary persistence option for Outflow iOS because it provides:
- Explicit application-layer AES-256 database encryption matching Android's SQLCipher.
- Deterministic `UNIQUE` constraint enforcement on `sourceEventFingerprint`.
- Predictable, versioned SQL migrations without opaque CoreData/SwiftData migration edge cases.

---

## 2. Verified `xtool` (`xtool-org/xtool`) Cross-Platform Build Analysis

[`xtool`](https://github.com/xtool-org/xtool) enables building and deploying SwiftPM-based iOS apps from Linux (and Windows via WSL2) without a local Mac during early prototyping. Its real-world constraints must be factored into the iOS plan:

### Requirements & Constraints
1. **WSL2 required on Windows:** `xtool` does not run natively in Windows PowerShell/CMD; it requires **WSL2 (Ubuntu/Debian)** with the Swift Linux toolchain installed.
2. **USB device deployment on Windows:** Deploying to a physical iPhone from WSL2 requires **`usbipd-win`** on the Windows host to attach the iPhone USB device into WSL2, plus **`usbmuxd`** running inside WSL2.
3. **Darwin SDK extraction & Apple EULA:** `xtool setup` requires extracting the iOS Darwin SDK from an official Apple **`Xcode_*.xip`** archive. **Important:** Apple's Xcode & SDK Software License Agreement restricts using Apple SDKs on non-Apple-branded hardware. Teams must review EULA compliance for their context and treat `xtool` strictly as an exploratory/dev-loop tool while using genuine macOS + Xcode for production signing and release.
4. **SwiftUI over Storyboards / `.xcassets`:** `xtool` builds SwiftPM targets without Xcode's `ibtool` or full `actool` asset-catalog pipelines. Keep the iOS codebase **100% SwiftUI**, generate colors/typography directly from `shared/design-tokens/tokens.json`, and use SF Symbols plus plain bundled PNG/SVG/PDF resources instead of Storyboards or complex `.xcassets`.
5. **Signing & Distribution Limits:**
   - **Free Apple ID:** Allows sideloading onto a personal iPhone via `xtool`, subject to Apple's **7-day provisioning expiry** and **3 active sideloaded apps limit**, with restricted entitlements (App Groups and Share Extensions often require a paid team).
   - **App Store / TestFlight:** **Requires a paid Apple Developer Program account ($99/year) and macOS + Xcode** (local Mac or macOS CI such as Xcode Cloud / GitHub Actions `macos-*` runners) for notarized archive builds, App Groups, Share Extensions, and App Store Connect upload.

---

## 3. Android-to-iOS Feature Capability Mapping

iOS strictly prohibits third-party apps from reading SMS messages or observing other apps' notifications. Outflow iOS **never assumes SMS or notification reading** and instead provides native, Apple-idiomatic ingestion channels feeding the exact same `OutflowCore` ledger:

| Android Ingestion Source | iOS Native Equivalent | Details |
| :--- | :--- | :--- |
| Bank SMS (`SmsBroadcastReceiver` & `HistoricalSmsImportWorker`) | **CSV / Bank Statement Import** | `UIDocumentPicker` importing Indian bank CSV/OFX/statement exports with deterministic dedup via `sourceEventFingerprint` |
| UPI Notifications (`PaymentNotificationListenerService`) | **iOS Share Extension + On-Device Receipt OCR** | Share a GPay/PhonePe/Paytm/BHIM payment screenshot or receipt directly into Outflow; parse locally with Apple **Vision** (`VNRecognizeTextRequest`) — zero cloud upload |
| Automatic background capture | **Apple Shortcuts & App Intents** | One-tap `LogExpenseIntent` triggered manually, via Action Button, Back Tap, or Wallet/Apple Pay transaction automations |
| Manual Entry (`AddExpenseScreen`) | **SwiftUI Amount-First Entry** | Identical fast keypad, category/account/reflection picker, and live Safe to Spend impact |

See [platform-capabilities.md](../shared/specifications/platform-capabilities.md) for the full feature matrix.

---

## 4. Lossless Android-to-iOS Data Migration

Users migrating from Outflow Android to Outflow iOS transfer their entire encrypted history offline using the shared **`backup-v1.schema.json`** envelope:

1. **On Android (`Settings -> Export & Backup -> Encrypted Backup`):**
   - Serializes all accounts, categories, transactions, budgets, sources, merchant rules, subscriptions, savings goals, and duplicate candidates to `export-v1.schema.json`.
   - Derives a 256-bit key from the user's passphrase via `PBKDF2WithHmacSHA256` (≥100,000 iterations, random salt) and encrypts the payload with `AES/GCM/NoPadding` (12-byte IV, 128-bit tag).
   - Writes the JSON envelope conforming to `shared/schemas/backup-v1.schema.json`.
2. **Transfer:** User moves the file via USB, local network, or Files (no Outflow cloud server involved).
3. **On iOS (`Settings -> Restore Encrypted Backup`):**
   - Reads `kdf` and `cipher` metadata from the `backup-v1.schema.json` envelope.
   - Derives the identical 256-bit key using `CommonCrypto` (`CCKeyDerivationPBKDF` with `kCCPRFHmacAlgSHA256`).
   - Decrypts and authenticates the payload with Apple **`CryptoKit`** (`AES.GCM.open`).
   - Decodes `export-v1.schema.json` into `OutflowCore` models and imports atomically into the encrypted iOS SQLite database with exact `Int64` paise preservation.
