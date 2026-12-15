# Outflow

**Know where your money goes.**

Outflow is a **100% offline, local-first personal finance app** built for Indian Rupee (`INR`) workflows. It combines exact integer-paise financial math, SQLCipher database encryption, opt-in Indian bank SMS & UPI notification parsing, deterministic deduplication, Safe to Spend daily budgeting, and on-device financial intelligence — with zero cloud servers and zero `INTERNET` permission.

---

## Repository Structure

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
└── docs/                     # Architecture, database, transaction engine, privacy & iOS roadmap docs
```

---

## Build & Test (Android)

**Prerequisites:** JDK 17, Android SDK 35 (`compileSdk = 35`, `minSdk = 29`).

From `android/`:

```powershell
# Run pure JVM domain & financial vector unit tests
.\gradlew.bat :core-domain:test

# Run Android unit tests
.\gradlew.bat :app:testDebugUnitTest

# Assemble debug APK
.\gradlew.bat :app:assembleDebug
```

*(On macOS/Linux, use `./gradlew` instead of `.\gradlew.bat`.)*

---

## Documentation

- [Architecture](docs/architecture.md) — Clean two-module design (`:core-domain` + `:app`), MVVM UDF, Swift/SwiftUI 1:1 mapping
- [Database & Encryption](docs/database.md) — 13 Room entities, `Long` paise convention, SQLCipher 4.9.0 (16KB page-aligned) + AndroidKeyStore AES-GCM
- [Transaction Engine](docs/transaction-engine.md) — Indian bank SMS & UPI notification pipeline, rejection rules, 3-outcome deduplication, transfer & refund linking
- [Privacy & Release Guide](docs/privacy.md) — Zero-cloud checklist, encryption inventory, permissions disclosure, Play Store SMS policy, release signing
- [iOS Roadmap](docs/ios-roadmap.md) — Native Swift/SwiftUI plan, `xtool` compatibility analysis, iOS-native ingestion & Android-to-iOS encrypted migration
- [Financial Math Specification](shared/specifications/financial-math.md) — Integer paise arithmetic, Indian grouping, Safe to Spend floor math
- [Platform Capabilities](shared/specifications/platform-capabilities.md) — Android vs iOS capability matrix
