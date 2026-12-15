# Outflow Transaction Ingestion Engine

The transaction engine lives in `:core-domain` (pure Kotlin JVM) so every parsing, normalization, deduplication, and linking rule is deterministic, side-effect-free, and unit-tested without an Android emulator.

---

## 1. End-to-End Ingestion Pipeline

```text
[Bank SMS] / [UPI Notification] / [Historical SMS Batch] / [Manual Entry]
        │
        ▼
1. Pre-Filter & Allowlist Check (Android layer: preference enabled + allowlisted package)
        │
        ▼
2. TransactionParsingEngine (pure Kotlin)
   ├─ Reject non-transactions (OTP, login, promo, balance-only, collect request, failed/pending)
   ├─ Extract amountPaise (strictly separated from Avl Bal / Available Limit)
   ├─ Extract direction (EXPENSE/INCOME), paymentMethod, referenceNumber (UTR/RRN), maskedAccount, reportedBalancePaise
   └─ Discard raw message body immediately (never returned or persisted)
        │
        ▼
3. MerchantNormalizer & CategoryClassifier
   ├─ Normalize raw merchant strings (e.g. "SWIGGY*ORDER" -> "Swiggy")
   └─ Classify priority: User MerchantRule -> Exact Map -> Keyword Map -> cat_others
        │
        ▼
4. DeterministicDeduplicator & TransferRefundDetector
   ├─ Check sourceEventFingerprint uniqueness (DB constraint)
   ├─ 3-outcome dedup: ConfidentDuplicate / UncertainDuplicate / Independent
   └─ Detect own-account INTERNAL_TRANSFER & link REFUND / REVERSAL
        │
        ▼
5. Atomic Room Persistence (TransactionEntity + TransactionSourceEntity [+ DuplicateCandidateEntity])
```

---

## 2. Supported Indian Banks & Payment Apps (Tested Fixtures)

Only patterns backed by automated unit tests and anonymized synthetic fixtures (`shared/test-fixtures/sms-fixtures.json` and `shared/test-fixtures/notification-fixtures.json`) are listed as supported:

### Indian Bank SMS Patterns
- **SBI** (State Bank of India)
- **HDFC Bank**
- **ICICI Bank**
- **Axis Bank**
- **Federal Bank**
- **Canara Bank**
- **Kotak Mahindra Bank**

### UPI & Payment App Notifications (Allowlisted Packages)
| App | Android Package Name |
| :--- | :--- |
| Google Pay | `com.google.android.apps.nbu.paisa.user` |
| PhonePe | `com.phonepe.app` |
| Paytm | `net.one97.paytm` |
| BHIM | `in.org.npci.upiapp` |

Notifications from any other package, ongoing/foreground service notifications, and Android group-summary notifications are dropped immediately by `PaymentNotificationListenerService`.

---

## 3. Rejection Rules & Amount Extraction

`TransactionParsingEngine` returns either `ParseResult.Parsed(ParsedTransaction)` or `ParseResult.Rejected(reason)`.

### Mandatory Rejections
Messages are rejected before amount extraction if they match:
- **OTPs & Auth Codes:** `OTP`, `one time password`, `verification code`, `do not share`, `login code`, `MPIN`.
- **Promotional / Marketing:** `offer`, `pre-approved`, `loan up to`, `cashback offer`, `apply now`, `win`, `reward points`.
- **Balance-Only Alerts:** Messages reporting `Avl Bal` / `Available Balance` without a debit/credit action verb.
- **Payment / Collect Requests:** `has requested`, `collect request`, `approve payment`, `mandate created`.
- **Failed / Pending / Declined:** `failed`, `declined`, `unsuccessful`, `could not be processed`, `pending`, `insufficient funds`.

### Amount vs Balance Separation
- Supported currency tokens: `Rs.`, `Rs`, `INR`, `₹` with optional Indian comma grouping (`1,48,320.50`) and 0–2 decimal places, converted directly to integer `Long` paise via string splitting (never `Double`).
- Segments following `Avl Bal`, `Avail Bal`, `Available Balance`, `Bal:`, or `Avl Limit` are parsed into `reportedBalancePaise` and stripped prior to primary transaction amount extraction so an account balance is never mistaken for a spend amount.

---

## 4. Merchant Normalization & Category Classification

1. **Merchant Normalization (`MerchantNormalizer`):** Strips UPI prefixes/suffixes (`UPI/`, `VPA`, `*ORDER`, `LTD`, `PVT`, `INDIA`, trailing reference tokens) and maps common Indian merchants cleanly (`SWIGGY*ORDER` -> `Swiggy`, `ZOMATO LTD` -> `Zomato`, `UBER INDIA` -> `Uber`, `AMAZON PAY` -> `Amazon Pay`, `BLUE TOKAI` -> `Blue Tokai`, etc.).
2. **Category Classification (`CategoryClassifier`) — strict priority:**
   1. User-defined `MerchantRule` (ordered by `priority`).
   2. Exact normalized merchant map.
   3. Keyword heuristic match.
   4. Fallback to `cat_others` (or `cat_other_income` for credits).

---

## 5. Three-Outcome Deterministic Deduplication

When a user enables both Bank SMS and UPI notifications, a single UPI payment typically produces two events within seconds. `DeterministicDeduplicator` evaluates incoming candidates against recent ledger transactions and returns one of three outcomes:

| Outcome | Trigger Rules | System Action |
| :--- | :--- | :--- |
| **`ConfidentDuplicate`** | • Same `amountPaise` + `direction` AND matching non-null `referenceNumber` (UTR/RRN); **OR**<br>• Complementary sources (`BANK_SMS` + `PAYMENT_NOTIFICATION`), same `amountPaise` + `direction`, within **±3 minutes**, compatible merchant/account, and no conflicting UTR/RRN. | Merge into existing `TransactionEntity`; attach the new `TransactionSourceEntity`; enrich missing fields (e.g., UTR or `reportedBalancePaise`) without overwriting `userModified` fields. |
| **`UncertainDuplicate`** | Same `amountPaise` + `direction` within a short window with partial similarity, but insufficient certainty for silent auto-merge (e.g., missing reference + ambiguous merchant). | Persist as `NEEDS_REVIEW` and insert a `DuplicateCandidateEntity` for the user's Review Queue (`Merge`, `Keep Both`, `Ignore`). |
| **`Independent`** | • Different non-null verified `referenceNumber` (UTR/RRN) — **always independent**, even for identical amounts seconds apart.<br>• Identical amounts ~1 minute apart from the **same source type** (e.g., two consecutive ₹100 chai/auto payments).<br>• Outside time window or different amount/direction. | Insert as a new `TransactionEntity`. |

---

## 6. Internal Transfer & Refund Linking

- **Own-Account Internal Transfers (`TransferRefundDetector`):** When an `EXPENSE` on Account A and an `INCOME` on Account B share the exact same `amountPaise` within **±10 minutes** (with matching reference or self-transfer keywords), both legs are marked `TransactionType.INTERNAL_TRANSFER` and cross-linked via `linkedTransactionId`. Neither leg inflates monthly expenses or income.
- **Refunds & Reversals:** Incoming credits matching refund/reversal keywords (or matching a prior debit's merchant and `amountPaise <= originalAmountPaise` within the refund window) are tagged `TransactionType.REFUND` or `REVERSAL`, linked to the original transaction via `linkedTransactionId`, and netted against eligible expenses.

---

## 7. Known Limitations

- **Untested bank templates:** Banks outside the 7 tested templates may fall back to generic debit/credit regexes with lower `extractionConfidence` or route to `NEEDS_REVIEW`.
- **OEM background restrictions:** Aggressive OEM battery savers (MIUI, ColorOS, FunTouchOS) can suspend `NotificationListenerService` until the user exempts Outflow from battery optimization.
- **Notification redaction:** If Android lock-screen notification content is hidden by OS policy or a payment app obscures amounts in its notification text, the notification is safely rejected and Bank SMS (or manual entry) serves as fallback.
- **Regional-language SMS:** v1 regexes target English Indian banking SMS formats.
