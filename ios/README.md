# Outflow iOS (Native Swift / SwiftUI)

Native iOS client for **Outflow** (*"Know where your money goes."*), sharing 1:1 financial math (`Int64` paise), design tokens, Plasma animations, and PBKDF2 + AES-256-GCM encrypted backup compatibility with Outflow Android.

## Architecture
- **`Sources/OutflowCore/`**: Pure Swift library (zero UIKit/SwiftUI imports) implementing exact integer-paise formatting, `SafeToSpendCalculator` (with 1-to-1 today deduction), `AnalyticsCalculator` (gross expense & gross income tracking), `MerchantNormalizer`, `CategoryClassifier`, `LocalIntelligenceEngine` (Money Leaks, Subscriptions, Future Balance, Daily Story, Local Q&A), and RFC 4180 CSV / Vision OCR parsers.
- **`Sources/Outflow/`**: 100% SwiftUI app (no Storyboards for full `xtool` compatibility):
  - **DesignSystem**: `OutflowTheme` (Light/Dark + 6 Accent Presets), `OutflowMotion` (Plasma rolling balance, typed digit spring-pop, error shake, ambient backdrop), `OutflowComponents` (liquid finger-scrubbing `FloatingPillNavBar`), `OutflowCharts` (tappable bar chart, interactive donut, draggable trend curve, heatmap, budget ring).
  - **Data & Security**: Keychain-backed AES-256-GCM encrypted vault (`NSFileProtectionComplete`), PBKDF2-HMAC-SHA256 4-digit PIN, Face ID / Touch ID (`LocalAuthentication`), Android-compatible `EncryptedBackupEnvelopeV1`, branded PDF report, CSV statement import, and on-device Vision OCR.
  - **Features**: Welcome, Onboarding, Permissions, App Lock, Home, Transactions (swipe-to-delete + Undo), Add/Edit Expense, Payment Detail, Analytics, Budgets, Safe to Spend, Accounts, Subscriptions, Savings Goals, Insights, On-Device Assistant Chat, Review Queue, Settings, and Export & Backup.

## How Expense Detection Works on iOS (vs Android)
iOS strictly prohibits third-party apps from reading SMS messages or observing other apps' notifications at the OS level, so Outflow iOS cannot run background SMS/UPI notification listeners like Android. Instead, Outflow iOS uses native, 100% on-device capture channels:

- **Manual Amount-First Entry:** Fast Plasma keypad with automatic merchant normalization and category classification.
- **On-Device UPI Screenshot & Receipt OCR:** In **Add Expense**, select any GPay, PhonePe, Paytm, or BHIM payment screenshot — Apple **Vision** (`VNRecognizeTextRequest`) extracts INR amount, merchant, direction, payment method, and UTR locally without storing raw OCR text.
- **Bank CSV Statement Import:** `Settings → Export, Backup & CSV Import → Import CSV Statement` parses HDFC, ICICI, SBI, Axis, and Outflow CSV statements with duplicate skipping.
- **Lossless Android → iOS Encrypted Backup Restore:** Import SMS/notification-captured history from Outflow Android offline via `outflow-backup-v1` (PBKDF2-HMAC-SHA256 + AES-256-GCM).
- **Planned (Next):** Apple Shortcuts / `AppIntents` (`LogExpenseIntent` for Apple Pay / Wallet transaction automations, Action Button, and Back Tap) and an iOS Share Extension for one-tap screenshot sharing.

## Building `Outflow.ipa`

### Option 1: GitHub Actions (`macos-15` runner — no local Mac needed)
Push changes under `ios/` or trigger **Build Outflow iOS IPA** (`.github/workflows/build-ios-ipa.yml`). Download `Outflow-ipa` artifact and sideload `Outflow.ipa` via SideStore, AltStore, or Sideloadly.

### Option 2: Local `xtool` (WSL2 Ubuntu / Linux / macOS)
```bash
cd ios
swift test --filter OutflowCoreTests
xtool dev
```
See [`../docs/ios-roadmap.md`](../docs/ios-roadmap.md) for `xtool` setup requirements (`Xcode_*.xip` + `usbipd-win`).
