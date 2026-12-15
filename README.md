# Outflow

<p align="center">
  <img src="assets/logo.png" width="96" alt="Outflow" />
</p>

<p align="center">
  <strong>Know where your money goes.</strong><br />
  100% offline, privacy-first personal finance app for Indian Rupee (<code>INR</code>) workflows.<br />
  Native <strong>Android</strong> (Kotlin &amp; Jetpack Compose) · Native <strong>iOS</strong> (Swift &amp; SwiftUI) · Zero cloud servers · Zero tracking
</p>

<p align="center">
  <img alt="Android" src="https://img.shields.io/badge/Android-10%2B_(API_29--35)-FF710D.svg?style=flat-square" />
  <img alt="iOS" src="https://img.shields.io/badge/iOS-17%2B_(SwiftUI)-FF710D.svg?style=flat-square" />
  <img alt="Network" src="https://img.shields.io/badge/Network-100%25_Offline-11844E.svg?style=flat-square" />
  <img alt="Encryption" src="https://img.shields.io/badge/Encryption-SQLCipher_4.9_%2B_CryptoKit-14131D.svg?style=flat-square" />
  <img alt="Version" src="https://img.shields.io/badge/Release-v1.0.0-14131D.svg?style=flat-square" />
</p>

---

## Screenshots

<p align="center">
  <img src="assets/screenshots/home.png" width="22%" alt="Home Dashboard" />
  &nbsp;
  <img src="assets/screenshots/add-transaction.png" width="22%" alt="Add Transaction" />
  &nbsp;
  <img src="assets/screenshots/analytics-donut.png" width="22%" alt="Analytics Category Donut" />
  &nbsp;
  <img src="assets/screenshots/analytics-trend.png" width="22%" alt="Interactive Spending Trend & Heatmap" />
</p>
<p align="center">
  <sub>Home Dashboard · Kinetic Add Transaction · Interactive Category Donut · Draggable Spending Trend &amp; Heatmap</sub>
</p>

<p align="center">
  <img src="assets/screenshots/budgets.png" width="22%" alt="Budgets" />
  &nbsp;
  <img src="assets/screenshots/safe-to-spend.png" width="22%" alt="Safe to Spend Formula" />
  &nbsp;
  <img src="assets/screenshots/assistant-chat.png" width="22%" alt="On-Device Financial Assistant Chat" />
  &nbsp;
  <img src="assets/screenshots/export-backup.png" width="22%" alt="Export & Encrypted Backup" />
</p>
<p align="center">
  <sub>Budgets · Safe to Spend Breakdown · On-Device Financial Assistant Chat · CSV / PDF / AES-GCM Backup</sub>
</p>

---

## Overview

Outflow is a 100% offline, local-first personal finance application built specifically for Indian Rupee (`INR`, `en-IN`) workflows. Track every outgoing spend and incoming rupee with exact integer-paise math, encrypted local storage, opt-in Indian bank SMS & UPI notification parsing on Android, on-device Vision receipt OCR & CSV import on iOS, Safe to Spend daily budgeting, interactive analytics, and a 100% on-device Financial Assistant chat — with **zero mandatory accounts, zero cloud databases, zero ads, and zero network permissions**.

---

## Features

- **Exact integer-paise accounting (`Long` / `Int64`):** Stores and computes every rupee in integer paise (`1 INR = 100 paise`) with Indian 3-2-2 number grouping (`₹1,48,320`) — never `Float` or `Double`.
- **Gross non-canceling income & expense tracking:** Every outgoing spend stays in **Expenses** and every incoming rupee stays in **Income** so you always see where money went and where it came from, while **Total Balance** reflects your exact live account balance.
- **Safe to Spend daily budgeting:** Leap-year-safe floor-math daily allowance that deducts today's spending 1:1 down to `₹0 left today`, resets automatically at 12:00 AM local time, and sends local threshold alerts (50 / 75 / 90 / 100% / overspent).
- **Interactive Analytics:** `Week / Month / Year` selector, animated tap/drag-interactive Category Donut, draggable Bézier Spending Trend pointer with haptic ticks & floating value pill, monthly Spending Heatmap, and AI-free period comparisons.
- **100% On-Device Financial Assistant Chat:** Multi-turn local chat window over your encrypted ledger — ask about balances, categories, specific merchants, Safe to Spend, subscriptions, money leaks, forecasts, goals, or how Outflow works without sending a single byte off-device.
- **Opt-in automatic ingestion (Android):** Real-time Indian bank SMS parsing, resumable historical SMS import, and strict allowlisted UPI notification parsing with 3-outcome deterministic deduplication and a Review Queue that preserves manual edits.
- **Native iOS ingestion (iOS):** Manual entry, on-device **Apple Vision Receipt OCR** from payment screenshots, **Bank CSV Statement Import**, and lossless Android ↔ iOS encrypted backup restore.
- **Multi-account, Subscriptions & Savings Goals:** Consolidated and per-account balances (`Reported` / `Calculated` / `Estimated`) with inline reconciliation, recurring subscription clustering & management, and non-duplicating savings goal allocations.
- **Fluid native UI & Privacy:** 4-tab floating pill navigation with finger scrubbing, Light & Dark modes, runtime accent color, Private Mode (`₹ ••••••` with rolling blur reveal), 4-digit PIN (PBKDF2 + persistent brute-force lockout) + Biometrics/Face ID, and screenshot/recents protection.
- **Portable Offline Export & Backup:** Formula-injection-safe CSV export, branded offline Monthly PDF report, and password-encrypted JSON v1 backup (`PBKDF2WithHmacSHA256` + `AES/GCM/NoPadding`) compatible between Android and iOS.

---

## Download & Install (v1.0.0)

Download the latest release binaries from the **[GitHub Releases](../../releases/latest)** page:

### Android (`Outflow-v1.0.0-android.apk`)
- **Requirements:** Android 10+ (API 29–35).
- **Install on phone:** Download `Outflow-v1.0.0-android.apk`, open it on your device, and allow installing from unknown sources (or install via USB: `adb install -r Outflow-v1.0.0-android.apk`).
- **Optional tracking setup:** Full Manual Mode works with zero permissions. To enable bank SMS or UPI notification detection, grant permissions inside **Settings → Permissions** (Android 13+ sideloads may require tapping **App info → ⋮ → Allow restricted settings** once before enabling Notification Access or SMS).

### iOS (`Outflow-v1.0.0-ios-unsigned.ipa`)
- **Requirements:** iOS 17+ (`arm64` iPhone).
- **Install (sideloading):** Because the GitHub Actions release artifact is an **unsigned `.ipa`**, sign and install it with your Apple ID using **AltStore**, **SideStore**, **Sideloadly**, or build directly from `ios/` in **Xcode** (`xcodegen generate`).
- **Migrating from Android → iOS:** Export an encrypted backup in Android (**Settings → Export & Encrypted Backup**), AirDrop/transfer the `.outflow` file to your iPhone, and restore it inside iOS Outflow with the same passphrase.

---

## Supported Banks & UPI Apps (Android Auto-Tracking)

Backed by sanitized synthetic test fixtures in `shared/test-fixtures/`:

- **Bank SMS templates:** SBI, HDFC Bank, ICICI Bank, Axis Bank, Federal Bank, Canara Bank, Kotak Mahindra Bank (plus generic fallback & Review Queue).
- **UPI notification allowlist:** Google Pay (`com.google.android.apps.nbu.paisa.user`), PhonePe (`com.phonepe.app`), Paytm (`net.one97.paytm`), BHIM (`in.org.npci.upiapp`).

OTPs, promotional messages, balance-only alerts, collect requests, failed/pending payments, ongoing notifications, and unrelated apps are rejected immediately.

---

## Security & Privacy Guarantees

- **Zero network access:** No `INTERNET` permission in `AndroidManifest.xml`, zero `URLSession` or remote SDKs in `ios/Sources/`, zero Firebase/Supabase/ads/telemetry.
- **Encrypted at rest:**
  - **Android:** SQLCipher 4.9.0 full-database AES-256 encryption (16KB page-aligned) with an `AndroidKeyStore` AES-GCM wrapped key in `noBackupFilesDir`, plus `android:allowBackup="false"` and explicit cloud/device-transfer exclusion rules.
  - **iOS:** Keychain-backed (`kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`) AES-256-GCM vault written atomically with `.completeFileProtection` and `isExcludedFromBackup = true` (excluded from iCloud backups).
- **Brute-force hardened App Lock:** 4-digit PIN hashed with `PBKDF2WithHmacSHA256` (120,000 rounds, 16-byte random salt, constant-time comparison) + persistent exponential lockout across app restarts (5 fails → 30s, 8 → 120s, 10+ → 300s) + Biometrics / Face ID.
- **Zero raw message retention:** Raw SMS bodies, notification text, OTPs, PINs, and passphrases are never persisted or logged; sensitive byte buffers are zeroized after use.
- **Tamper & DoS hardened import/export:** 25 MB bounded backup stream cap, 10 MB / 50,000-row CSV cap, strict KDF iteration bounds (`100,000–1,000,000`), restored payload invariant validation, and leading-space-aware CSV formula neutralization.

---

## Platform Matrix

| Capability | Android (`android/`) | iOS (`ios/`) |
|---|---|---|
| Core ledger, Safe to Spend, Analytics, Budgets, Assistant Chat | Native Kotlin / Jetpack Compose | Native Swift / SwiftUI (`OutflowCore`) |
| Encrypted local storage | Room + SQLCipher 4.9.0 + AndroidKeyStore | AES-256-GCM Vault + Keychain + FileProtection |
| Biometric & PIN lock | BiometricPrompt + PBKDF2 PIN | LocalAuthentication (Face ID / Touch ID) + PBKDF2 PIN |
| Automatic transaction ingestion | Opt-in Bank SMS, Historical Import, UPI Notifications | On-Device Vision Receipt OCR, Bank CSV Import, Manual Entry |
| Encrypted cross-platform backup (`outflow-backup-v1`) | Supported | Supported (100% lossless interop) |

---

## Build & Test from Source

### Android (Windows / macOS / Linux)
Prerequisites: **JDK 17**, **Android SDK 35** (`compileSdk = 35`, `minSdk = 29`).

```powershell
# Run pure-Kotlin financial, parser, dedup & intelligence unit tests
.\android\gradlew.bat -p android :core-domain:test

# Run Android unit tests & lint
.\android\gradlew.bat -p android :app:testDebugUnitTest :app:lintDebug

# Assemble debug APK
.\android\gradlew.bat -p android :app:assembleDebug
```

### iOS (macOS 14+ / Xcode 16+ / Swift 5.9+)
```bash
cd ios

# Run pure-Swift OutflowCore unit tests
swift test --filter OutflowCoreTests

# Generate Xcode project & build
brew install xcodegen
xcodegen generate
open Outflow.xcodeproj
```

---

## Known Limitations

- **Android sideload vs Play Store:** Direct builds include `RECEIVE_SMS` / `READ_SMS` for personal bank SMS tracking; a future Google Play Store flavor should strip SMS permissions and rely on UPI notifications, CSV import, and Manual Mode.
- **OEM battery optimization:** Aggressive OEM battery savers (MIUI, ColorOS, FunTouchOS, OneUI Sleeping Apps) may suspend `NotificationListenerService` unless Outflow is excluded from battery optimization.
- **iOS background SMS/notification reading:** Restricted by Apple platform policy; Outflow iOS uses Apple-sanctioned Vision Receipt OCR, CSV statement import, Manual Entry, and encrypted backup restore (Shortcuts / App Intents & Share Extension tracked for v1.1).

---

## Repository Structure

```text
outflow/
├── android/                  # Native Android app (Kotlin, Jetpack Compose, Hilt, Room, SQLCipher)
│   ├── core-domain/          # Pure Kotlin JVM financial math, parsers, dedup & local intelligence
│   └── app/                  # Compose UI, encrypted Room DB, Keystore security, ingestion, export
├── ios/                      # Native iOS app (Swift 5.9, SwiftUI, Swift Charts, Vision OCR, CryptoKit)
│   ├── Sources/OutflowCore/  # Pure Swift domain parity with Android :core-domain
│   ├── Sources/Outflow/      # 18-screen SwiftUI app, Keychain security & encrypted vault
│   └── Tests/OutflowCoreTests/
├── shared/                   # Cross-platform tokens, JSON schemas, math specs & synthetic test fixtures
├── assets/                   # Official logo & README screenshots
├── docs/                     # Architecture, DB, engine, privacy, UI/UX flow & iOS roadmap docs
├── .github/workflows/        # Automated Android & iOS CI builds
├── CHANGELOG.md              # Release changelog
└── AGENTS.md                 # Contributor & AI agent collaboration guide
```

## Documentation

- [Changelog](CHANGELOG.md) — Full v1.0.0 release notes & security hardening summary
- [UI/UX Flow & SwiftUI Reference](docs/ui-ux-flow.md) — End-to-end 18-screen navigation graph, motion specs & iOS mapping
- [Architecture](docs/architecture.md) — Clean modular design, MVVM UDF, Swift/SwiftUI parity
- [Database & Encryption](docs/database.md) — 13 Room entities, `Long` paise convention, SQLCipher 4.9.0 + AndroidKeyStore
- [Transaction Engine](docs/transaction-engine.md) — Bank SMS & UPI notification pipeline, deduplication, transfer/refund linking
- [Privacy & Release Guide](docs/privacy.md) — Zero-cloud checklist, encryption inventory, permissions & release signing
- [iOS Roadmap](docs/ios-roadmap.md) — Native SwiftUI architecture, `xtool` notes & Android-to-iOS migration
- [Financial Math Spec](shared/specifications/financial-math.md) — Integer paise arithmetic, Indian grouping & Safe to Spend floor math
