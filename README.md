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

Outflow is a 100% offline, local-first personal finance app built for Indian Rupee (`INR`) workflows. Know where your money goes with exact integer-paise accounting, encrypted local storage, opt-in Indian bank SMS and UPI notification parsing, Safe to Spend daily budgeting, and on-device financial intelligence — without accounts, cloud sync, or network access.

## Features

- **Exact integer-paise math**: stores and computes all money as `Long` paise (`1 INR = 100 paise`) with Indian number grouping — never `Float` or `Double`
- **Opt-in SMS & UPI parsing**: parses Indian bank SMS and UPI notifications on-device to capture transactions automatically
- **Deterministic deduplication**: 3-outcome deduplication with transfer and refund linking that preserves manual user edits
- **Safe to Spend budgeting**: daily floor-math budgeting, category budgets, recurring subscriptions, goals, and local insights
- **Encrypted local database**: 13 Room entities protected by SQLCipher 4.9.0 (16KB page-aligned) and AndroidKeyStore AES-GCM
- **Private Mode & theming**: Light mode, Dark mode, runtime accent color, and one-tap balance masking (`₹ ••••••`)
- **Portable exports & backups**: CSV, PDF, and encrypted backup/restore backed by cross-platform JSON schemas
- **Cross-platform foundation**: pure-Kotlin `:core-domain` engine and `shared/` specs designed for 1:1 parity with a future native SwiftUI iOS client

## How it works

1. Opt-in listeners (`SmsBroadcastReceiver`, `PaymentNotificationListenerService`) receive incoming bank SMS and UPI alerts locally
2. Pure-Kotlin `:core-domain` parsers extract amount (`Long` paise), merchant, account, and direction while rejecting OTPs and noise
3. Deterministic deduplication merges duplicate alerts, links transfers and refunds, and preserves user corrections
4. Structured transactions are written to the SQLCipher-encrypted Room database; raw message text is discarded immediately
5. Safe to Spend, budgets, analytics, and local insights compute entirely on-device

## Data & security

- Zero `INTERNET` permission — no cloud servers, Firebase, Supabase, analytics, ads, or mandatory accounts
- All data stays on-device inside a SQLCipher 4.9.0 encrypted Room database with keys protected by AndroidKeyStore AES-GCM
- Raw SMS bodies, unrelated notifications, OTPs, PINs, and banking credentials are never stored or logged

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
| iOS | Planned (`ios/` — see [iOS Roadmap](docs/ios-roadmap.md)) |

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
