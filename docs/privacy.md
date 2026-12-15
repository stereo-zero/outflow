# Outflow Privacy, Security & Release Guide

Outflow is built on a **zero-cloud, local-first security model**. Your financial history never leaves your device unless you explicitly trigger an export or encrypted backup.

---

## 1. Privacy-by-Design Checklist

- [x] **No `INTERNET` permission** in `AndroidManifest.xml` — the OS itself prevents network exfiltration.
- [x] **Zero third-party analytics, crash reporters, or ad SDKs.**
- [x] **Zero cloud sync or account registration.**
- [x] **100% encrypted local database** (SQLCipher 4.9.0 + AndroidKeyStore key wrapping).
- [x] **No raw SMS or notification bodies persisted** to disk or written to Logcat.
- [x] **Android Auto Backup & Device Transfer disabled** (`allowBackup="false"`, `backup_rules.xml`, `data_extraction_rules.xml`).
- [x] **Private lock-screen notifications** (`NotificationCompat.VISIBILITY_PRIVATE` on all channels).
- [x] **Optional Private Mode** (`₹ ••••••` masking), **App Lock** (PIN + Biometrics), and **Screenshot Protection** (`FLAG_SECURE`).
- [x] **Full Manual Mode** available without granting SMS or Notification permissions.

---

## 2. What Is Encrypted vs. What Is Never Stored

### Encrypted at Rest
| Asset | Protection Mechanism |
| :--- | :--- |
| Room SQLite Database (`OutflowDatabase`) | Full-database AES-256 encryption via **SQLCipher 4.9.0** (`SupportOpenHelperFactory`) |
| SQLCipher 256-bit Passphrase | Generated via `SecureRandom`, wrapped with hardware-backed **`AndroidKeyStore` `AES/GCM/NoPadding`**, stored in `noBackupFilesDir` |
| App Lock PIN | Salted **`PBKDF2WithHmacSHA256`** hash verified in constant time with failed-attempt lockout |
| Portable Backups | Password-derived **`PBKDF2WithHmacSHA256`** (≥100,000 iterations) + **`AES/GCM/NoPadding`** (128-bit tag) per `shared/schemas/backup-v1.schema.json` |

### Never Stored (Disk, DB, or Logs)
- Raw SMS message bodies or unrelated SMS threads.
- Unrelated app notifications (messaging, email, social media, system alerts).
- OTPs, login codes, MPINs, card numbers, CVVs, or banking credentials.
- Plaintext App Lock PINs.
- Raw financial amounts in Android `Log.*` statements or lock-screen notification previews.

---

## 3. Permissions Disclosure

All permissions in `AndroidManifest.xml` are **optional** and requested progressively with plain-language explanations:

| Permission | Purpose | Required? |
| :--- | :--- | :--- |
| `RECEIVE_SMS` | Detect incoming bank transaction SMS in real time when SMS tracking is enabled | Optional (off by default) |
| `READ_SMS` | One-time or resumable user-triggered Historical SMS Import for a chosen date range | Optional (off by default) |
| `BIND_NOTIFICATION_LISTENER_SERVICE` | Read transaction alerts exclusively from allowlisted UPI apps (GPay, PhonePe, Paytm, BHIM) | Optional (off by default) |
| `POST_NOTIFICATIONS` | Budget threshold alerts (50/75/90/100%/overspent) and optional Daily Money Story | Optional |
| `USE_BIOMETRIC` | Unlock Outflow with Fingerprint / Face Unlock via `BiometricPrompt` | Optional |

Users who decline all tracking permissions can use Outflow in **Full Manual Mode** with every budgeting, analytics, savings goal, and export feature intact.

---

## 4. Google Play Store SMS Policy Note

Google Play restricts `READ_SMS` and `RECEIVE_SMS` to narrow default-handler and approved financial-management use cases. Publishing an APK/AAB containing SMS permissions on Google Play requires submitting a Permissions Declaration Form and passing manual review — and personal finance apps frequently face rejection unless they remove SMS permissions from the Play Store artifact.

**Recommended distribution strategy:**
- **Direct / Sideload / F-Droid / Personal Release:** Includes `RECEIVE_SMS` and `READ_SMS` for full automatic Indian bank SMS tracking.
- **Google Play Store Flavor (recommended before Play submission):** Configure a `playStore` product flavor that strips `RECEIVE_SMS`, `READ_SMS`, and `SmsBroadcastReceiver` via manifest merger (`tools:node="remove"`), relying on `NotificationListenerService` (UPI apps), CSV/statement import, and Manual Mode.

---

## 5. Release Signing & Hardening Guide

Release builds (`android/app/build.gradle.kts`) enable R8 code shrinking (`isMinifyEnabled = true`) and resource shrinking (`isShrinkResources = true`) using `proguard-rules.pro`.

1. **Generate an upload keystore (outside the git repository):**
   ```powershell
   keytool -genkeypair -v -keystore outflow-release.jks -alias outflow -keyalg RSA -keysize 4096 -validity 10000
   ```
2. **Never commit `.jks` files or keystore credentials.** Pass signing credentials via environment variables (`OUTFLOW_STORE_FILE`, `OUTFLOW_STORE_PASSWORD`, `OUTFLOW_KEY_ALIAS`, `OUTFLOW_KEY_PASSWORD`) or untracked `local.properties`.
3. **Verify before distribution:**
   - Run `:core-domain:test` and `:app:testReleaseUnitTest`.
   - Confirm `AndroidManifest.xml` contains no `INTERNET` permission in the merged release manifest (`app/build/outputs/logs/manifest-merger-release-report.txt`).
   - Verify 16KB native library alignment via Android Studio APK Analyzer / `zipalign` for Android 15+ compliance.
