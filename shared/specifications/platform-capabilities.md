# Platform Capabilities Matrix (Android vs iOS)

Outflow is designed around a shared domain model and financial specification, while respecting each mobile OS's security sandbox and privacy boundaries. **Outflow never assumes Android-only OS capabilities exist on iOS.**

## Capability Comparison

| Capability | Android (Implemented v1) | iOS (Planned v2) | Parity Strategy |
| :--- | :--- | :--- | :--- |
| **Core Financial Engine** | `:core-domain` (Pure Kotlin JVM) | `OutflowCore` (Pure Swift Package) | Verified against shared `financial-vectors.json` |
| **UI Framework** | Jetpack Compose + Material 3 | SwiftUI | Driven by shared `shared/design-tokens/tokens.json` |
| **Encrypted Local Storage** | Room + SQLCipher 4.9.0 + AndroidKeyStore AES-GCM | SQLite + SQLCipher (or encrypted SwiftData/GRDB) + Keychain | Identical logical schema & `Int64` paise |
| **App Lock & Biometrics** | `BiometricPrompt` + PBKDF2 PIN | `LocalAuthentication` (Face ID / Touch ID) + Keychain PIN | Full parity |
| **Screenshot / Recents Privacy** | `WindowManager.LayoutParams.FLAG_SECURE` | App Switcher blur overlay + `UITextField` secure canvas option | OS-idiomatic privacy parity |
| **Automatic Bank SMS Ingestion** | **Supported (Opt-in):** `SmsBroadcastReceiver` + `Telephony.Sms.Inbox` historical import | **Not Available:** iOS sandbox blocks third-party SMS reading | Replaced on iOS by CSV/PDF import, Shortcuts, Share Extension, and Receipt OCR |
| **Payment Notification Listener** | **Supported (Opt-in):** `NotificationListenerService` (GPay, PhonePe, Paytm, BHIM) | **Not Available:** iOS does not expose third-party notifications | Replaced on iOS by Apple Pay / Shortcuts automation & Share Extension |
| **Manual Transaction Entry** | Amount-first keypad, accounts, categories, notes, reflection | Identical SwiftUI amount-first flow | Full parity |
| **Statement / CSV Import** | Planned / SAF file picker | **Primary iOS Ingestion:** UIDocumentPicker for bank CSV/OFX/statement files | Shared parser rules |
| **Share Sheet / Receipt Ingestion** | Future enhancement | **Primary iOS Ingestion:** iOS Share Extension (UPI receipt images/text) + VisionKit OCR | On-device OCR, zero cloud upload |
| **OS Automation Triggers** | Background WorkManager | **Primary iOS Ingestion:** Apple Shortcuts & App Intents (e.g., Wallet tap trigger) | Fast 1-tap logging on iOS |
| **Charts & Visualizations** | Compose Canvas (Bar, Donut, Area, Heatmap, Ring) | Apple Swift Charts + Canvas | Visual parity via design tokens |
| **Notifications & Budget Alerts** | WorkManager + `NotificationManager` (`VISIBILITY_PRIVATE`) | `UNUserNotificationCenter` + `BGAppRefreshTask` | Full parity |
| **Offline Export (CSV & PDF)** | SAF CSV (formula-neutralized) + `PdfDocument` | `UIDocumentPicker` CSV (formula-neutralized) + `PDFKit` | Identical CSV escaping & layout |
| **Encrypted Backup & Cross-OS Migration** | PBKDF2-HMAC-SHA256 + AES-256-GCM (`backup-v1.schema.json`) | CommonCrypto PBKDF2 + CryptoKit AES-GCM (`backup-v1.schema.json`) | **100% lossless Android <-> iOS migration** |
| **Cloud Sync / Telemetry** | None (100% offline, zero internet permission) | None (100% offline, zero telemetry) | Strict local-first parity |

## Key Design Consequence

Because iOS cannot read SMS or third-party app notifications, the `:core-domain` layer treats ingestion as an abstract stream of normalized `Transaction` + `TransactionSource` records. Android feeds this pipeline via `BANK_SMS`, `PAYMENT_NOTIFICATION`, `HISTORICAL_SMS`, `MANUAL`, and `IMPORT`; iOS feeds the exact same domain model via `MANUAL` and `IMPORT` (CSV, Share Extension, Shortcuts, and on-device Vision OCR).
