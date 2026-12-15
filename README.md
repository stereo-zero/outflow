# Outflow

<p align="center">
  <img src="assets/logo.png" width="96" alt="Outflow" />
</p>

<p align="center">
  <strong>Offline-first, privacy-first personal finance app for Indian Rupee (<code>INR</code>) workflows</strong><br />
  Built with Kotlin & Jetpack Compose · Zero cloud servers · Zero <code>INTERNET</code> permission
</p>

<p align="center">
  <img alt="Platform" src="https://img.shields.io/badge/Platform-Android_10%2B-171513.svg" />
  <img alt="Stack" src="https://img.shields.io/badge/Stack-Kotlin_%26_Compose-171513.svg" />
  <img alt="Network" src="https://img.shields.io/badge/Network-Offline_Only-171513.svg" />
  <img alt="Encryption" src="https://img.shields.io/badge/Encryption-SQLCipher_4.9-171513.svg" />
</p>

---

## Overview

Outflow is a 100% offline, local-first personal finance app built for Indian Rupee (`INR`) workflows. Know where your money goes with exact integer-paise accounting, encrypted local storage, opt-in Indian bank SMS and UPI notification parsing, Safe to Spend daily budgeting, and on-device financial intelligence — without accounts, cloud sync, or network access. Full Manual Mode works with zero tracking permissions granted.

## Features

- **Exact integer-paise math**: stores and computes all money as `Long` paise (`1 INR = 100 paise`) with 3-2-2 Indian number grouping — never `Float` or `Double`
- **Opt-in SMS & UPI parsing**: parses Indian bank SMS (real-time and resumable historical import) and UPI notifications on-device, automatically rejecting OTPs, promos, balance-only alerts, collect requests, and failed payments
- **Deterministic deduplication**: 3-outcome deduplication (`ConfidentDuplicate`, `UncertainDuplicate`, `Independent`) with own-account transfer detection, refund/reversal netting, and a Review Queue that preserves manual edits
- **Safe to Spend budgeting**: leap-year-safe daily floor-math allowance, overall and per-category budgets, threshold alerts (50/75/90/100%/overspent), and savings goals
- **On-device intelligence**: money leak detection, future balance estimation, recurring subscription clustering, daily money story, and deterministic local Q&A — zero cloud or external AI APIs
- **Encrypted local storage**: 13 Room entities encrypted with SQLCipher 4.9.0 (16KB page-aligned for Android 15+) and hardware-backed AndroidKeyStore AES-GCM key wrapping
- **Privacy & theming**: Light mode, Dark mode, runtime accent color, Private Mode (`₹ ••••••` masking), App Lock (PBKDF2 PIN + Biometrics), and `FLAG_SECURE` screenshot protection
- **Portable exports & backups**: CSV, PDF, and password-encrypted backups (`PBKDF2WithHmacSHA256` + `AES/GCM/NoPadding`) designed for lossless offline migration to the future iOS client

## Supported banks & UPI apps

Backed by anonymized synthetic test fixtures in `shared/test-fixtures/`:

- **Bank SMS**: SBI, HDFC Bank, ICICI Bank, Axis Bank, Federal Bank, Canara Bank, Kotak Mahindra Bank
- **UPI notifications** (strict package allowlist): Google Pay (`com.google.android.apps.nbu.paisa.user`), PhonePe (`com.phonepe.app`), Paytm (`net.one97.paytm`), BHIM (`in.org.npci.upiapp`)

Notifications from all other packages, ongoing notifications, and group summaries are dropped immediately.

## How it works

1. Opt-in listeners (`SmsBroadcastReceiver`, `PaymentNotificationListenerService`, `HistoricalSmsImportWorker`) receive incoming bank SMS and allowlisted UPI alerts locally
2. Pure-Kotlin `:core-domain` parsers reject non-transactional messages, separate `Avl Bal` from transaction amounts, and extract `Long` paise, merchant, account, and UTR/RRN
3. `MerchantNormalizer` and `CategoryClassifier` normalize merchant names and classify via user rules, exact maps, and keywords
4. `DeterministicDeduplicator` and `TransferRefundDetector` merge cross-source duplicates, link internal transfers and refunds, and route uncertain matches to the Review Queue
5. Structured records are written to the SQLCipher-encrypted Room database via unique `sourceEventFingerprint` hashes; raw message text is discarded immediately

## Data & security

- **Zero network access**: no `INTERNET` permission in `AndroidManifest.xml`, no Firebase, Supabase, telemetry, ads, or accounts
- **Encrypted at rest**: full-database AES-256 via SQLCipher 4.9.0, passphrase wrapped with AndroidKeyStore `AES/GCM/NoPadding` in `noBackupFilesDir`, and Android Auto Backup / device transfer disabled (`allowBackup="false"`)
- **Zero raw message retention**: raw SMS bodies, unrelated notifications, OTPs, MPINs, card numbers, CVVs, and plaintext App Lock PINs are never persisted or logged
- **Private notifications**: all alert channels use `VISIBILITY_PRIVATE` so financial amounts never leak on the lock screen

## Permissions

All permissions are optional and requested progressively. Outflow runs in Full Manual Mode if every tracking permission is declined.

| Permission | Purpose | Required |
|---|---|---|
| `RECEIVE_SMS` | Real-time Indian bank transaction SMS parsing | Optional (off by default) |
| `READ_SMS` | User-triggered resumable Historical SMS Import | Optional (off by default) |
| `BIND_NOTIFICATION_LISTENER_SERVICE` | Read alerts exclusively from allowlisted UPI apps | Optional (off by default) |
| `POST_NOTIFICATIONS` | Budget threshold alerts and optional Daily Money Story | Optional |
| `USE_BIOMETRIC` | Fingerprint / Face Unlock via `BiometricPrompt` | Optional |

## Requirements

- JDK 17
- Android SDK 35 (`compileSdk = 35`, `minSdk = 29`)
- ADB (optional, for installing onto a USB-connected device)

## Build & test

From `android/` (use `./gradlew` on macOS/Linux):

```powershell
# Run pure JVM domain & financial vector unit tests
.\gradlew.bat :core-domain:test

# Run Android unit tests
.\gradlew.bat :app:testDebugUnitTest

# Assemble debug APK
.\gradlew.bat :app:assembleDebug
```

Install and launch on a connected Android device:

```powershell
adb install -r android\app\build\outputs\apk\debug\app-debug.apk
adb shell monkey -p com.outflow.finance.debug -c android.intent.category.LAUNCHER 1
```

## Platform support

| Platform | Status |
|---|---|
| Android 10+ (API 29–35) | Supported (Kotlin / Jetpack Compose) |
| iOS | Planned (`ios/` — native Swift / SwiftUI, see [iOS Roadmap](docs/ios-roadmap.md)) |

## Known limitations

- **Untested & non-English SMS**: banks outside the 7 tested templates fall back to generic regexes or the Review Queue; v1 patterns target English Indian bank SMS
- **OEM battery savers**: aggressive OEM power managers (MIUI, ColorOS, FunTouchOS) can suspend `NotificationListenerService` unless Outflow is exempted from battery optimization
- **Google Play SMS policy**: direct/sideload builds include `RECEIVE_SMS` and `READ_SMS`; a Play Store distribution flavor should strip SMS permissions and rely on UPI notifications, CSV import, and Manual Mode

## Repository structure

```text
outflow/
├── android/                  # Native Android app (Kotlin, Jetpack Compose, Hilt, Room, SQLCipher)
│   ├── core-domain/          # Pure Kotlin JVM financial math, parsers, dedup & local intelligence
│   └── app/                  # Android UI, encrypted DB, ingestion receivers/services, export/backup
├── ios/                      # Reserved for future native Swift / SwiftUI client (see docs/ios-roadmap.md)
├── shared/                   # Cross-platform contracts shared by Android & future iOS
│   ├── design-tokens/        # tokens.json (Light/Dark/Semantic/Category palettes, type, radii, spacing)
│   ├── schemas/              # export-v1.schema.json & backup-v1.schema.json
│   ├── specifications/       # financial-math.md & platform-capabilities.md
│   └── test-fixtures/        # financial-vectors.json, sms-fixtures.json, notification-fixtures.json
├── assets/                   # Brand assets (logo.png)
└── docs/                     # Architecture, database, transaction engine, privacy & iOS roadmap docs
```

## Documentation

- [Architecture](docs/architecture.md) — Clean two-module design (`:core-domain` + `:app`), MVVM UDF, Swift/SwiftUI 1:1 mapping
- [Database & Encryption](docs/database.md) — 13 Room entities, `Long` paise convention, SQLCipher 4.9.0 (16KB page-aligned) + AndroidKeyStore AES-GCM
- [Transaction Engine](docs/transaction-engine.md) — Indian bank SMS & UPI notification pipeline, rejection rules, 3-outcome deduplication, transfer & refund linking
- [Privacy & Release Guide](docs/privacy.md) — Zero-cloud checklist, encryption inventory, permissions disclosure, Play Store SMS policy, release signing
- [iOS Roadmap](docs/ios-roadmap.md) — Native Swift/SwiftUI plan, `xtool` compatibility analysis, iOS-native ingestion & Android-to-iOS encrypted migration
- [Financial Math Specification](shared/specifications/financial-math.md) — Integer paise arithmetic, Indian grouping, Safe to Spend floor math
- [Platform Capabilities](shared/specifications/platform-capabilities.md) — Android vs iOS capability matrix
