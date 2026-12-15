# Outflow — Complete UI/UX Flow & iOS SwiftUI Reference

This document pairs with the single high-resolution screen board (`ios/reference/outflow-ui-ux-flow.png`) captured directly from the live Android build so the future native **iOS (SwiftUI)** implementation achieves visual, behavioral, and motion parity.

> **Companion files for the iOS build:**
> - Design tokens: `shared/design-tokens/tokens.json`
> - Financial math & rounding rules: `shared/specifications/financial-math.md`
> - Platform capability map (Android vs iOS): `shared/specifications/platform-capabilities.md`
> - Shared test vectors & schemas: `shared/test-fixtures/`, `shared/schemas/`
> - iOS architecture & `xtool` notes: `docs/ios-roadmap.md`

---

## 1. End-to-End Navigation Flow

```mermaid
flowchart TD
    Splash["Native Launch / Splash"] --> FirstRun{"Onboarding Done?"}
    FirstRun -- No --> Welcome["Welcome (Dark + Orange Ribbons)"]
    Welcome --> Onboarding["Onboarding (Name, Balance, Budget)"]
    Onboarding --> Permissions["Permissions / Automation Setup"]
    Permissions --> Shell

    FirstRun -- Yes --> LockCheck{"App Lock Enabled?"}
    LockCheck -- Yes --> AppLock["AppLockScreen (4-Digit PIN + Biometrics)"]
    AppLock -- "Unlock Bloom (0.94x -> 1x)" --> Shell
    LockCheck -- No --> Shell

    subgraph Shell["Main 4-Tab Floating Pill Shell (Horizontal Pager)"]
        Home["01 · Home Dashboard"]
        Tx["05 · Transactions"]
        Analytics["07–08 · Analytics"]
        Budgets["09 · Budgets"]
    end

    Home --> HomePriv["02 · Private Mode (Blur-Roll Mask)"]
    Home --> AddTx["03 · Add Transaction (Modal Sheet)"]
    Home --> SafeToSpend["04 · Safe to Spend Breakdown"]
    Home --> Accounts["13 · Bank Accounts"]
    Home --> Insights["10 · Insights & Assistant"]
    Home --> Settings["12 & 17 · Settings"]

    Tx --> AddTx
    Tx --> PayDetail["06 · Payment Details"]
    PayDetail --> AddTx

    Analytics --> Tx
    Budgets --> SafeToSpend

    Insights --> Chat["11 · Financial Assistant Chat (On-Device)"]

    Settings --> Accounts
    Settings --> Subs["14 · Subscriptions"]
    Settings --> Goals["15 · Savings Goals"]
    Settings --> Insights
    Settings --> Review["16 · Review Queue & Rules"]
    Settings --> Permissions
    Settings --> Export["18 · Export & Encrypted Backup"]
```

---

## 2. Design System & Motion Spec (Port to SwiftUI)

- **Theme & Palette:** Light (`#FAF9FC` / `#FFFFFF`) + Dark (`#0E0D14` / `#181722`) + runtime configurable accent (default Outflow Orange `#FF710D` → `#FF9C22`), Income `#11844E`, Expense `#D73434`.
- **Typography:** `DM Sans` (`Regular`, `Medium`, `SemiBold`, `Bold`, `ExtraBold`) + Indian Rupee formatting (`en-IN` grouping: `₹1,48,320`, integer `Int64` paise everywhere).
- **Floating Bottom Pill Navigation:** 4 tabs (`Home`, `Transactions`, `Analytics`, `Budgets`), translucent pill floating above bottom safe area (`104 pt` bottom clearance on scrollable lists), supports horizontal swipe + direct finger-scrubbing across the pill with spring snapping.
- **Core Motion Signatures (all respect Reduced Motion):**
  1. **PIN Unlock Bloom:** 4th PIN digit pops & glows green (`150 ms`), lock screen gently lifts/fades (`1.04x`, `-4% Y`) while dashboard blooms in (`0.94x → 1x`, spring `response ~0.42, dampingFraction ~0.88`).
  2. **Balance Hide / Unhide (`Private Mode`):** Staggered per-digit odometer count-up with vertical motion blur on unhide; blur-dissolve to `₹ ••••••` on hide.
  3. **Multi-Plane Tab Transition:** Hero card sweeps with subtle 3D parallax (`LocalTabPageOffset`) while lower cards follow at staggered rates.
  4. **Add Transaction Keypad & Amount:** Per-digit spring pop with live `en-IN` comma insertion, horizontal shake + haptic when exceeding balance, smooth CTA morph to red warning state.
  5. **Analytics Charts:**
     - **Category Donut:** Clockwise sweep + subtle spin on tab entry/period switch; tap or drag around ring pops slice radially (`8 pt`), thickens stroke + outer glow, dims unselected slices, morphs center label (`Total Spent` ↔ `Category / ₹Amount / % · View`).
     - **Spending Trend:** Left-to-right curve draw-in; free horizontal drag scrubs pointer continuously along the exact cubic Bézier path with haptic ticks per data point, split-tone curve highlight, glowing pointer halo, and floating clamped `Date · ₹Amount` pill.
  6. **Tactile Press Feedback:** `0 ms` spring scale-down (`0.90x–0.97x`) + light impact haptic on buttons, chips, keypad keys, and clickable cards.

---

## 3. Screen-by-Screen Reference (Matches `outflow-ui-ux-flow.png`)

| # | Screen | Entry Point(s) | Key Elements & Interactions | iOS SwiftUI Equivalent |
|---|---|---|---|---|
| **01** | **Home Dashboard** | Tab 1 (Default) | Logo, `+ Add expense` pill, Insights bell, Settings avatar; greeting + month; orange-glow Total Balance card (tap → Accounts, eye → Private Mode); gross **Income** & **Expenses** cards (never cancel each other); 14-day bar chart (tap → Analytics); **Safe to Spend** summary card (tap → `04`); Recent transactions (tap → `06`). | `ScrollView` + `LazyVStack`, `Charts.BarMark` |
| **02** | **Home (Private Mode)** | Eye toggle on `01` or Settings `17` | Masks all rupee figures (`₹ ••••••`) and replaces charts with `"Amounts hidden"` across every tab & assistant financial answer. | `@AppStorage` / Observable `privateMode` flag |
| **03** | **Add Transaction** | `+ Add expense` on `01`, `+` on `05`, Edit on `06` | Modal sheet (`Expense` / `Income` segmented toggle), live kinetic `₹0` amount display + `"Balance after"` pill, custom numeric keypad, merchant input, horizontal category chips, account picker, payment method, date/time, reflection tag, gradient Save CTA. | `.sheet` / `.fullScreenCover` + custom keypad |
| **04** | **Safe to Spend** | Safe to Spend card on `01` or `09` | Dark hero card with `₹X left today`, circular `% used` progress ring, step-by-step formula breakdown (`Monthly budget`, `Spent before today`, `Days left incl. today`, `Today's daily limit`, `Spent today`, `Left to spend today`), `View budgets` CTA. Resets automatically at 12:00 AM local time. | `NavigationStack` push + `Gauge` / custom `Circle().trim` |
| **05** | **Transactions** | Tab 2, or Category tap on `07` | Search bar, horizontal category filter chips with live totals, date-grouped cards (`Today`, `Yesterday`, `dd MMM yyyy`), tap row → `06`, swipe left → delete with optimistic removal + `"Undo"` snackbar/toast. | `List` / `ScrollView` + `.swipeActions` + Undo toast |
| **06** | **Payment Details** | Row tap on `01` or `05` | Edit & Delete top actions, centered category badge + merchant + signed amount + status pill (`Completed`), structured metadata card (Category, Date, Time, Account, Payment method, Reference/UTR), Monthly budget impact callout, `Done` CTA. | `NavigationStack` push + confirmation `.alert` |
| **07** | **Analytics (Donut)** | Tab 3, or `Analytics >` on `01` | `Week / Month / Year` sliding pill selector, `< Period >` stepper, interactive animated Category Donut + synced legend rows, warm AI-free **Insight** callout card. | `Picker(.segmented)` + `SectorMark` / custom `Canvas` |
| **08** | **Analytics (Trend & Heatmap)** | Scroll down on Tab 3 | Interactive draggable **Spending trend** smooth curve with floating tooltip pill; monthly **Spending heatmap** calendar grid (tap any day to inspect total spend). | `Swift Charts` `LineMark`/`AreaMark` + `LazyVGrid(columns: 7)` |
| **09** | **Budgets** | Tab 4 | `+` add category budget button, dark orange-glow hero card (`Left this month`, pencil to edit overall monthly budget, progress bar, `% used` badge, `Safe to spend >` link), per-category budget progress rows (or empty-state CTA). | `NavigationStack` + custom progress bars + `.sheet` editor |
| **10** | **Insights & Assistant** | Bell icon on `01`, or Settings `12` | Clickable **Local Financial Assistant** hero card with quick prompt chips (tapping opens `11`), **Daily Money Story** card, **Future Balance** estimate (`7d`, `End of month`, `30d`), **Money Leak Detector** cards (dismissible), 30-day **Expense Reflections**. | `ScrollView` + `NavigationLink` to chat |
| **11** | **Financial Assistant Chat** | Tap Assistant card or chip on `10` | Full-screen 100% on-device multi-turn chat (`100% on-device • Private` badge, clear-chat button), assistant cards with highlighted `₹` pills, user orange gradient bubbles, contextual follow-up chips, keyboard-aware pill composer. | `ScrollViewReader` + `.safeAreaInset(edge: .bottom)` |
| **12** | **Settings (Top)** | Profile icon on `01` | Profile Display Name, links to `Accounts`, `Subscriptions`, `Savings Goals`, `Insights & Local Assistant`, `Review Queue & Rules`; **Appearance** (`System / Light / Dark`, Accent Color swatches, Haptic Feedback, Reduced Motion). | `List` / grouped cards |
| **13** | **Bank Accounts** | Balance card on `01`, or Settings `12` | Consolidated balance hero card (with Private eye toggle), individual account cards (`Cash`, `Savings`, `Wallet`, `Credit Card`) showing balance source (`Reported`/`Calculated`/`Estimated`), inline `Reconcile`, Edit, and `In total` toggle, `+` add account. | `NavigationStack` + `.sheet` account editor |
| **14** | **Subscriptions** | Settings `12` | Monthly recurring & estimated yearly cost summary card, refresh button to auto-detect recurring patterns, `+` manual add, subscription cards with status badge (`Detected`/`Confirmed`/`Ignored`), `Confirm`, `Edit`, `Ignore`, and `Delete` (with confirmation dialog). | `NavigationStack` + `.alert` delete confirmation |
| **15** | **Savings Goals** | Settings `12` | Total allocated hero summary, `+` create goal, goal cards with target progress bar, remaining target, and `Allocate funds` (allocations never create duplicate expense transactions). | `NavigationStack` + `.sheet` allocator |
| **16** | **Review Queue & Rules** | Settings `12` | Two-tab segmented view: **Review** (uncertain duplicate candidates with `Merge` / `Keep both`) and **Merchant Rules** (custom merchant → normalized name + category mappings). | Segmented `Picker` + swipe/button actions |
| **17** | **Settings (Privacy & Data)** | Scroll down on `12` | **Security & Privacy** (`App Lock 4-digit PIN`, `Biometric Unlock`, auto-lock timeout `Immediate / 1 min / 5 min`, `Private Mode`, `Screenshot Protection`), **Data Management** (`Export & Encrypted Backup`, `Clear All Financial Data`), **About Outflow**. | `LocalAuthentication` + `Keychain` + iOS `UIScreen.isCaptured` privacy cover |
| **18** | **Export & Backup** | Settings `17` | Formula-safe **CSV Export**, branded offline **Monthly PDF Report**, portable **PBKDF2 + AES-GCM Encrypted Backup & Restore (v1 JSON schema)** via native file picker. | `FileDocument` / `fileExporter` / `fileImporter` / `UIGraphicsPDFRenderer` |

---

## 4. Non-Negotiable Rules for iOS Parity

1. **Integer paise (`Int64`) everywhere:** Never use `Float` or `Double` for currency balances, totals, or budget math.
2. **Gross non-canceling tracking:** Expenses and Income are tracked independently so every rupee spent and received stays visible; Total Balance still reflects exact real account balances.
3. **Safe to Spend 1:1 daily deduction:** `todayBudget = remainingBeforeToday / remainingDays`, `remainingToday = max(0, todayBudget - spentToday)`. Resets automatically on date change at 12:00 AM local time.
4. **Offline-first & privacy-first:** Zero cloud DBs, zero Firebase/analytics SDKs, zero external AI APIs. Use iOS-sanctioned ingestion mechanisms (**Manual entry**, **CSV/bank statement import**, **Shortcuts & App Intents**, **Share Extension**) instead of SMS/notification reading.
5. **Cross-platform backup compatibility:** Support the exact `shared/schemas/backup-v1.schema.json` encrypted format so users can migrate seamlessly between Android and iOS.
