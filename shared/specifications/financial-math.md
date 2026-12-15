# Outflow Financial Math Specification

This specification defines the exact, platform-independent arithmetic rules implemented in Android `:core-domain` (Kotlin) and targeted for 1:1 parity in future iOS `OutflowCore` (Swift).

All rules are verified against [financial-vectors.json](../test-fixtures/financial-vectors.json).

---

## 1. Integer Paise Representation

- **Canonical unit:** Signed 64-bit integer (`Long` in Kotlin, `Int64` in Swift) representing **paise** (`1 INR = 100 paise`).
- **Floating-point ban:** `Float` and `Double` must never be used to store, sum, subtract, or divide monetary amounts.
- **Non-negative transactions:** `Transaction.amountPaise >= 0`. Cashflow sign is determined exclusively by `Transaction.direction` (`EXPENSE` vs `INCOME`) and `Transaction.transactionType`.
- **Signed aggregates:** Derived values (`remainingBudgetPaise`, `netCashflowPaise`, `accountBalancePaise`) may be negative.

---

## 2. Indian Rupee Grouping & Formatting

Function: `formatPaise(paise: Long, showPaiseIfNonZero: Boolean = true, masked: Boolean = false): String`

1. **Private Mode (`masked == true`):** Return `"₹ ••••••"`.
2. **Sign handling:**
   - If `paise < 0`, prefix `"-₹"` and operate on `abs(paise)`.
   - Otherwise, prefix `"₹"`.
3. **Whole & fractional split:**
   - `rupees = absPaise / 100`
   - `fraction = absPaise % 100`
4. **Indian numbering system grouping (3-2-2):**
   - If `rupees < 1000`, render digits as-is (e.g., `0`, `450`).
   - Otherwise, keep the last 3 digits as the rightmost group, and group all preceding digits in pairs of 2 from right to left, separated by commas:
     - `3210` -> `3,210`
     - `42680` -> `42,680`
     - `148320` -> `1,48,320`
     - `1250000` -> `12,50,000`
5. **Decimal display:**
   - If `showPaiseIfNonZero && fraction != 0`, append `"." + fraction.toString().padStart(2, '0')` (e.g., `45050` -> `₹450.50`).
   - If `fraction == 0`, omit decimals (e.g., `45000` -> `₹450`).

---

## 3. Eligible Expenses & Net Expense Rules

When calculating monthly spending, category totals, and Safe to Spend:

### Excluded from Expenses
A transaction is **excluded** from expense totals if any of the following hold:
- `transactionStatus == FAILED` or `transactionStatus == REVERSED`
- `transactionType == INTERNAL_TRANSFER`
- `transactionType == CREDIT_CARD_REPAYMENT` (prevents double-counting card spend already recorded at purchase time)

### Included Expenses
- `direction == EXPENSE` and `transactionType` is not excluded (`STANDARD`, `ATM_WITHDRAWAL`, `FEE`, etc.) -> **adds** `amountPaise`.

### Refund & Reversal Netting
- `direction == INCOME` with `transactionType in { REFUND, REVERSAL }` -> **subtracts** `amountPaise` from eligible expenses (floor at `0L` for category/period expense displays).
- Standard income (`Salary`, `Freelance`, `Interest`, `CASHBACK` unless linked as refund) is counted in **Total Income**, not netted against expenses.

---

## 4. Safe to Spend Formula

Inputs:
- `monthlyBudgetPaise: Long` (`>= 0`)
- `eligibleExpensesPaise: Long` (`>= 0`, computed per §3 for the active month)
- `today: LocalDate` (from injectable `ClockProvider`)

Calendar math (leap-year safe via `YearMonth.from(today).lengthOfMonth()`):
```text
daysInMonth          = lengthOfMonth(today.year, today.month)
remainingDays        = max(1, daysInMonth - today.dayOfMonth + 1)   // inclusive of today
remainingBudgetPaise = monthlyBudgetPaise - eligibleExpensesPaise
```

Allowance & Overspend (strict integer floor division):
```text
if remainingBudgetPaise <= 0:
    dailyAllowancePaise = 0
    overspentPaise      = abs(remainingBudgetPaise)
else:
    dailyAllowancePaise = remainingBudgetPaise / remainingDays      // integer floor division
    overspentPaise      = 0
```

Budget Utilization Percent:
```text
if monthlyBudgetPaise <= 0:
    utilizationPercent = 0
else:
    utilizationPercent = ((eligibleExpensesPaise * 100) / monthlyBudgetPaise).toInt()
```

### Verification Examples (from `financial-vectors.json`)
| Case | Date | Budget | Spent | Remaining | Days Left | Daily Allowance | Overspent |
| :--- | :--- | ---: | ---: | ---: | ---: | ---: | ---: |
| Mid-month | 2026-12-17 | ₹30,000 | ₹18,000 | ₹12,000 | 15 | ₹800 | ₹0 |
| Before lunch | 2026-12-24 | ₹60,000 | ₹42,680 | ₹17,320 | 8 | ₹2,165 | ₹0 |
| After ₹320 lunch | 2026-12-24 | ₹60,000 | ₹43,000 | ₹17,000 | 8 | ₹2,125 | ₹0 |
| Leap year floor | 2028-02-28 | ₹10,000 | ₹7,999.99 | ₹2,000.01 | 2 | ₹1,000 | ₹0 |
| Over budget | 2026-12-20 | ₹30,000 | ₹34,500 | -₹4,500 | 12 | ₹0 | ₹4,500 |
| Last day | 2026-12-31 | ₹50,000 | ₹48,500 | ₹1,500 | 1 | ₹1,500 | ₹0 |

---

## 5. Savings Rate & Period Comparison

### Savings Rate
```text
if totalIncomePaise <= 0:
    savingsRatePercent = 0
else:
    savingsRatePercent = (((totalIncomePaise - netExpensesPaise) * 100) / totalIncomePaise).toInt()
```

### Period-over-Period Delta
When comparing current period spend `C` against previous period spend `P`:
- If `P == 0L`: delta percentage is `null` (UI renders `"No prior-period baseline"` instead of dividing by zero or displaying `+∞%`).
- If `P > 0L`: `deltaPercent = (((C - P) * 100) / P).toInt()`.

---

## 6. Account Balance Reconciliation

Each `Account` tracks two independent balance signals:
1. **Reported Balance (`reportedBalancePaise`, `reportedBalanceAtEpochMs`):** Extracted from a bank SMS `Avl Bal` field or manual user reconciliation.
2. **Calculated Balance:**
   ```text
   baseBalance = reportedBalancePaise ?: openingBalancePaise
   baseTime    = reportedBalanceAtEpochMs ?: openingBalanceAtEpochMs
   calculated  = baseBalance + sum(INCOME where occurredAt > baseTime) - sum(EXPENSE where occurredAt > baseTime)
   ```
   *(Excluding `FAILED` and `REVERSED` transactions; `INTERNAL_TRANSFER` affects each account's own debit/credit leg.)*

Consolidated Total Balance sums only accounts with `includedInTotals == true && !isArchived`.
