# Outflow Architecture

Outflow is a **100% offline, local-first personal finance application** engineered for Indian Rupee (`INR`) workflows, with strict module boundaries designed so the core domain logic ports 1:1 from Kotlin (Android) to Swift (iOS).

---

## 1. Module Structure

The Android project under `android/` is split into two Gradle modules with a one-way dependency:

```text
:app (Android UI, DI, Room/SQLCipher, Ingestion, Export)
  └── depends on ──▶ :core-domain (Pure Kotlin JVM — zero Android imports)
```

### `:core-domain` (Pure Kotlin JVM)
- **Zero Android SDK dependencies** (`org.jetbrains.kotlin.jvm` plugin only).
- Depends solely on Kotlin stdlib, `kotlinx-coroutines-core`, `kotlinx-serialization-json`, and `java.time`.
- Owns:
  - Canonical domain models (`com.outflow.domain.model.*`) using exact integer `Long` paise.
  - `ClockProvider` abstraction for deterministic, leap-year-safe date tests.
  - `IndianRupeeFormatter` (3-2-2 Indian numbering grouping + Private Mode masking).
  - `SafeToSpendCalculator` & `AnalyticsCalculator`.
  - `TransactionParsingEngine`, `MerchantNormalizer`, `CategoryClassifier`.
  - `DeterministicDeduplicator` & `TransferRefundDetector`.
  - `LocalIntelligenceEngine` (money leak detection, future balance estimation, subscription clustering, daily story generation, local deterministic Q&A).
- Verified by fast JVM JUnit 4 tests against shared cross-platform vectors in `shared/test-fixtures/financial-vectors.json`.

### `:app` (Android Application)
- Built with **Kotlin 2.0.21**, **Jetpack Compose** (BOM `2024.12.01`), **Material 3**, **Hilt 2.52**, **Room 2.6.1**, **SQLCipher 4.9.0**, **DataStore 1.1.1**, and **WorkManager 2.10.0**.
- Target SDK 35 (`compileSdk = 35`, `minSdk = 29`).
- Package structure under `com.outflow.finance`:
  - `core/designsystem/`: `OutflowTheme`, `LocalOutflowColors`, `OutflowLogo`, Canvas charts, shared components driven by `shared/design-tokens/tokens.json`.
  - `core/database/`: Room entities, converters, DAOs, `OutflowDatabase`, `DatabaseSeeder`.
  - `core/security/`: `SqlCipherKeyProvider`, `PinHashManager`, `BiometricAuthHelper`.
  - `core/preferences/`: `UserPreferencesRepository` (Jetpack DataStore).
  - `data/repository/`: Domain-mapped repositories + `ExportBackupManager` (CSV, PDF, encrypted JSON v1).
  - `di/`: Hilt singleton bindings (`AppModules`).
  - `receiver/`, `service/`, `worker/`: Opt-in `SmsBroadcastReceiver`, `PaymentNotificationListenerService`, `HistoricalSmsImportWorker`, `BudgetAlertWorker`.
  - `feature/*`: Feature-scoped ViewModels and Compose screens (`splash`, `onboarding`, `permissions`, `home`, `transactions`, `analytics`, `budgets`, `accounts`, `subscriptions`, `goals`, `insights`, `review`, `settings`, `export`, `security`).
  - `navigation/`: `OutflowNavHost` (4-tab floating pill bar + nested detail/modal routes).

---

## 2. MVVM + Unidirectional Data Flow (UDF)

Every screen follows strict Unidirectional Data Flow:

```text
Room / DataStore (Flow<T>)
        │
        ▼
Repository (maps Entity ◀─▶ Domain Model)
        │
        ▼
ViewModel (combines Flows + :core-domain calculators ──▶ StateFlow<UiState>)
        │
        ▼
Compose Screen (renders immutable UiState; emits Intent/Callback upward)
```

- **Single source of truth:** Encrypted Room database for financial records; DataStore for UI/security preferences.
- **Zero business math in UI:** Composables never calculate totals, Safe to Spend, or category percentages; ViewModels delegate all math to `:core-domain`.
- **No raw ingestion in UI:** `SmsBroadcastReceiver`, `PaymentNotificationListenerService`, and `HistoricalSmsImportWorker` write directly through repositories into Room; active screens update reactively via `Flow`.

---

## 3. Shared Cross-Platform Assets

Under `shared/`, platform-agnostic contracts keep Android and future iOS synchronized:

| Path | Role |
| :--- | :--- |
| `shared/design-tokens/tokens.json` | Colors (Light/Dark/Semantic/Category), typography scale, radii, spacing |
| `shared/test-fixtures/financial-vectors.json` | Exact paise formatting & Safe to Spend test vectors |
| `shared/schemas/export-v1.schema.json` | Versioned JSON Schema for portable exports |
| `shared/schemas/backup-v1.schema.json` | Versioned JSON Schema for PBKDF2 + AES-GCM encrypted backups |
| `shared/specifications/financial-math.md` | Formal arithmetic & netting rules |
| `shared/specifications/platform-capabilities.md` | Android vs iOS OS capability matrix |

---

## 4. Why This Maps 1:1 to Future Swift / SwiftUI

| Android Layer | Future iOS Equivalent | Notes |
| :--- | :--- | :--- |
| `:core-domain` (Kotlin JVM) | `OutflowCore` (Swift Package) | Pure value types (`struct`), `Int64` paise, verified against `financial-vectors.json` |
| `DomainModels.kt` (`@Serializable`) | `Codable` structs | Wire-compatible with `export-v1.schema.json` |
| Room + SQLCipher 4.9.0 | SQLite + SQLCipher (GRDB) or encrypted SwiftData | Identical relational model & unique `sourceEventFingerprint` |
| `AndroidKeyStore` + `BiometricPrompt` | iOS Keychain + `LocalAuthentication` | Hardware-backed key protection + Face ID / Touch ID |
| `StateFlow` + `ViewModel` | `@Observable` ViewModels + `AsyncSequence` | Same unidirectional state flow |
| Jetpack Compose + Canvas Charts | SwiftUI + Swift Charts | Same tokens from `tokens.json` |
| `ExportBackupManager` | CryptoKit + CommonCrypto Backup Manager | Lossless migration via `backup-v1.schema.json` |
