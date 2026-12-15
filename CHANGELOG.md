# Changelog

All notable changes to **Outflow** are documented in this file.

## [1.0.0] — 2026-12-16

First full cross-platform release of **Outflow** — native **Android (Kotlin / Jetpack Compose)** and native **iOS (Swift / SwiftUI)** personal finance apps built offline-first for Indian Rupee (`INR`) workflows.

### Added — Android (`android/`)
- **Core Pure-Kotlin Domain (`:core-domain`):**
  - Exact integer-paise (`Long`) monetary accounting (`1 INR = 100 paise`) and 3-2-2 Indian number grouping (`IndianRupeeFormatter`).
  - Independent gross expense & gross income tracking (`AnalyticsCalculator`) so outgoing spends and incoming credits never cancel each other while Total Balance reflects real account balances.
  - Leap-year-safe **Safe to Spend** daily allowance (`SafeToSpendCalculator`) with 1:1 daily deduction from today's start-of-day limit and automatic midnight reset.
  - Opt-in Indian bank SMS & UPI notification parsing engine (`TransactionParsingEngine`) supporting 7 Indian banks (SBI, HDFC, ICICI, Axis, Federal, Canara, Kotak) and 4 allowlisted UPI apps (GPay, PhonePe, Paytm, BHIM), automatically rejecting OTPs, promos, balance-only alerts, collect requests, and failed payments.
  - 3-outcome deterministic deduplication (`DeterministicDeduplicator`), transfer/refund linking (`TransferRefundDetector`), merchant normalization (`MerchantNormalizer`), and rule + keyword categorization (`CategoryClassifier`).
  - Local on-device intelligence (`LocalIntelligenceEngine`): **Money Leak Detector**, **Subscription Detector**, **Future Balance Estimator**, **Daily Money Story**, and multi-turn **Local Financial Assistant** Q&A engine.
- **Encrypted Local Persistence & Ingestion (`:app`):**
  - 13 Room entities encrypted with **SQLCipher 4.9.0** (16KB page-aligned for Android 15+) and hardware-backed **AndroidKeyStore AES-GCM** key wrapping (`SqlCipherKeyProvider`).
  - `SmsBroadcastReceiver`, `PaymentNotificationListenerService`, resumable `HistoricalSmsImportWorker`, and threshold `BudgetAlertWorker` (50/75/90/100%/overspent) with `VISIBILITY_PRIVATE` channels.
  - Formula-safe CSV export, branded offline Monthly PDF report, and portable password-encrypted backup/restore (`outflow-backup-v1`, `PBKDF2WithHmacSHA256` + `AES/GCM/NoPadding`).
- **UI/UX & Plasma Fluid Motion:**
  - 18 complete screens across a 4-tab floating pill pager (`Home`, `Transactions`, `Analytics`, `Budgets`) with direct pill finger-scrubbing, Light & Dark modes, runtime accent color, Private Mode (`₹ ••••••`), and Reduced Motion support.
  - Full-screen on-device **Financial Assistant Chat** (`AssistantChatScreen`) with multi-turn bubbles, highlighted `₹` pills, and contextual follow-up chips.
  - Animated **Category Donut** (clockwise sweep-in + tap/drag radial pop-out & center morph) and draggable **Spending Trend** curve (cubic Bézier-locked scrubber with haptic ticks & floating tooltip pill).
  - Kinetic amount keypad with per-digit spring pop, error shake + red CTA morph, staggered blur-roll balance unhide (`PlasmaRollingBalanceText`), and smooth PIN Unlock Bloom transition.
  - Subscription delete with confirmation dialog, swipe-to-delete transaction rows with reliable Undo restoration.

### Added — iOS (`ios/`)
- **Pure-Swift `OutflowCore`:** 1:1 domain parity with Android `:core-domain` (`Int64` paise math, `en-IN` formatter, Safe to Spend, gross analytics, local intelligence, RFC 4180 CSV parser, Apple Vision OCR text extraction, verified by `OutflowCoreTests`).
- **Native SwiftUI App (`ios/Sources/Outflow/`):** Full 18-screen parity with Android (`docs/ui-ux-flow.md`), floating 4-tab pill with scrubbing, 120fps precomputed store caches, on-device Vision receipt OCR, Bank CSV statement import, Keychain-backed AES-256-GCM encrypted local vault (`NSFileProtectionComplete`, iCloud backup excluded), Face ID / Touch ID + 4-digit PIN lock, and lossless Android ↔ iOS `outflow-backup-v1` restore.
- **`xtool` & CI Packaging:** `Package.swift`, `project.yml`, `xtool.yml`, `Assets.xcassets/AppIcon.appiconset`, and automated GitHub Actions workflows for both Android (`.github/workflows/build-android.yml`) and iOS `.ipa` (`.github/workflows/build-ios-ipa.yml`).

### Security Hardening (Android & iOS)
- **Persistent PIN brute-force rate limiting (Android & iOS):** Exponential lockout (5 fails → 30s, 8 → 120s, 10+ → 300s) persisted across app force-kill (Keychain on iOS, excluded private `SharedPreferences` on Android) with constant-time hash comparison and biometric unlock reset.
- **Zeroization & release hardening:** Cleared password/plaintext byte buffers after PBKDF2 derivation & iOS vault decryption; added Kotlinx Serialization ProGuard/R8 keep rules for minified Android release builds.
- **Backup & CSV DoS/tamper protection (Android & iOS):** 25 MB bounded backup stream cap, 10 MB / 50k-row CSV import cap, strict PBKDF2 iteration bounds (`100,000..1,000,000`), salt/IV length validation, domain invariant checks on restore, and space-padded CSV formula injection neutralization.
- **Zero network footprint:** Verified zero `INTERNET` permission on Android and zero `URLSession` / remote cloud calls on iOS; Android Auto Backup, device transfer, and iOS iCloud backup are explicitly excluded.

### Fixed
- Fixed Safe to Spend daily limit calculation so today's spending deducts 1:1 down to `₹0 left today`.
- Fixed swipe-to-delete transaction rows getting stuck or losing Undo restoration by keying rows by `tx.id`, adding optimistic pending deletion, and guarding dismiss state resets.
- Fixed missing delete option for tracked subscriptions by adding Delete + confirmation dialog.
- Fixed dark-mode white flash between tab/screen transitions by syncing Activity window & NavHost root backgrounds.
- Fixed expenses and income canceling each other in analytics summaries.
- Resolved 10 edge-case bugs across balance anchors, `NEEDS_REVIEW` filtering, UTC date shifts, edit-mode budget math, and `NavHost` start destination latching.
