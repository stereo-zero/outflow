# Outflow Database & Encryption Specification

Outflow stores all financial data locally in a **SQLCipher-encrypted Room (SQLite) database**. No data is replicated to external servers or Android cloud backups.

---

## 1. Conventions

- **Monetary precision:** Every currency column is stored as SQLite `INTEGER` mapped to Kotlin `Long` representing **paise** (`1 INR = 100 paise`). Zero floating-point columns are used for money.
- **Timestamps:** UTC epoch milliseconds (`Long`).
- **Identifiers:** Stable string UUIDs (or deterministic IDs for seeded default categories such as `cat_food`, `cat_salary`).
- **Enums:** Persisted as stable enum name strings via `OutflowConverters`.

---

## 2. Schema Overview (13 Room Entities)

Database class: `OutflowDatabase` (`version = 1`, `exportSchema = true`, schema JSON exported to `android/app/schemas/`).

| # | Entity | Purpose | Key Constraints & Indices |
| :-: | :--- | :--- | :--- |
| 1 | `TransactionEntity` | Canonical expense/income ledger | PK `id`; FKs to `CategoryEntity(id)` & `AccountEntity(id)`; indices on `occurredAtEpochMs`, `categoryId`, `accountId`, `referenceNumber`, `normalizedMerchant`, `linkedTransactionId` |
| 2 | `AccountEntity` | Bank accounts, cash, wallets, credit cards | PK `id`; stores `openingBalancePaise`, `reportedBalancePaise`, `includedInTotals`, `isArchived` |
| 3 | `CategoryEntity` | Expense & income categories (20 seeded defaults + custom) | PK `id`; index on `categoryType` |
| 4 | `BudgetEntity` | Overall (`categoryId = null`) & per-category period budgets | PK `id`; optional FK to `CategoryEntity(id)`; index on `(categoryId, periodStartEpochMs, periodEndEpochMs)` |
| 5 | `TransactionSourceEntity` | Provenance links for SMS, notification, historical, manual, import events | PK `id`; FK to `TransactionEntity(id)` (`ON DELETE CASCADE`); **UNIQUE index on `sourceEventFingerprint`** |
| 6 | `MerchantRuleEntity` | User-defined merchant normalization & category overrides | PK `id`; FK to `CategoryEntity(id)`; index on `(priority, merchantPattern)` |
| 7 | `SubscriptionEntity` | Detected & confirmed recurring payments | PK `id`; index on `(isActive, nextExpectedPaymentAtEpochMs)` |
| 8 | `SavingsGoalEntity` | User savings targets & allocated paise | PK `id` |
| 9 | `GoalContributionEntity` | Allocation audit trail per savings goal (does not duplicate ledger expenses) | PK `id`; FK to `SavingsGoalEntity(id)` (`ON DELETE CASCADE`); index on `goalId` |
| 10 | `DuplicateCandidateEntity` | Uncertain duplicate pairs awaiting user Merge / Keep Both / Ignore | PK `id`; FKs to `TransactionEntity(id)` (`primaryTransactionId`, `candidateTransactionId`); index on `resolved` |
| 11 | `AccountBalanceSnapshotEntity` | Historical reported/reconciled balance checkpoints per account | PK `id`; FK to `AccountEntity(id)` (`ON DELETE CASCADE`); index on `(accountId, recordedAtEpochMs)` |
| 12 | `ImportCheckpointEntity` | Resumable cursor & counters for `HistoricalSmsImportWorker` | PK `id`; tracks date range, last processed timestamp/SMS ID, imported/duplicate/review counts |
| 13 | `AlertHistoryEntity` | Deduplication log for budget threshold alerts (50/75/90/100%/overspent) | PK `id`; FK to `BudgetEntity(id)` (`ON DELETE CASCADE`); index on `(budgetId, thresholdPercent, periodStartEpochMs)` |

### Idempotency via `sourceEventFingerprint`
`TransactionSourceEntity.sourceEventFingerprint` enforces a database-level `UNIQUE` constraint. The fingerprint is a deterministic SHA-256 hash derived from normalized event metadata (source type, sender/package, timestamp bucket, reference/amount) — **never** storing raw SMS or notification text. Re-running historical SMS imports or receiving duplicate OS broadcasts safely short-circuits on this constraint.

### First-Install Seeding
`DatabaseSeeder` runs once when the database is empty, inserting `DefaultCategories.all` (15 expense + 5 income categories) and two starter accounts (`Cash`, `Primary Bank`). **Zero fake transactions** are seeded into production databases.

---

## 3. Encryption at Rest (SQLCipher 4.9.0 + AndroidKeyStore)

- **Native library:** `net.zetetic:sqlcipher-android:4.9.0`, loaded in `OutflowApplication` via `System.loadLibrary("sqlcipher")`.
- **16KB page-size compliance:** SQLCipher 4.9.0 ships ELF binaries aligned for 16KB memory pages, meeting Android 15+ (API 35) device requirements.
- **Database passphrase lifecycle (`SqlCipherKeyProvider`):**
  1. On first launch, generates a 256-bit (32-byte) cryptographically random passphrase via `java.security.SecureRandom`.
  2. Creates a hardware-backed symmetric key in `AndroidKeyStore` (`AES/GCM/NoPadding`, 256-bit) with `setUserAuthenticationRequired(false)` so background `SmsBroadcastReceiver` and `PaymentNotificationListenerService` can persist incoming transactions while the screen is locked.
  3. Encrypts (wraps) the 32-byte SQLCipher passphrase with the KeyStore key and stores `IV || ciphertext` in `context.noBackupFilesDir`.
  4. On subsequent launches, unwraps the passphrase into a transient `ByteArray`, passes it to `net.zetetic.database.sqlcipher.SupportOpenHelperFactory`, and zeroes intermediate buffers after opening.

---

## 4. Backup & Extraction Exclusion

To prevent Android Auto Backup or device-to-device transfer from copying raw database files or wrapped key material off-device:
- `AndroidManifest.xml` sets `android:allowBackup="false"`.
- `res/xml/backup_rules.xml` (API < 31) excludes `database`, `sharedpref`, and `file` domains.
- `res/xml/data_extraction_rules.xml` (API 31+) excludes `database`, `sharedpref`, and `file` from both `<cloud-backup>` and `<device-transfer>`.

Users move data explicitly via Outflow's password-encrypted portable backup (`backup-v1.schema.json`).

---

## 5. Migration Strategy

1. **Exported schemas:** `room.schemaLocation` is configured to `android/app/schemas` via KSP. Every schema bump commits its `<version>.json` snapshot.
2. **Explicit migrations only:** Production `Room.databaseBuilder(...)` must never call `fallbackToDestructiveMigration()`. Every version increment adds a tested `Migration(old, new)` object.
3. **Verification:** Migrations are verified using `androidx.room:room-testing` (`MigrationTestHelper`) with pre-populated financial rows to guarantee zero data loss or paise rounding drift.
4. **Privacy Wipe:** `clearAllData()` deletes all user rows inside a single Room transaction, clears DataStore preferences, and re-seeds default categories/accounts only if the user re-enters onboarding.
