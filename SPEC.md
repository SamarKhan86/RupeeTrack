# RupeeTrack — Product & Technical Specification

**Version:** 1.7  
**Last Updated:** 2026-12-09  
**Target Platform:** Native Android (Kotlin + Jetpack Compose, APK)  
**Target User:** Single personal user tracking one HDFC Bank account  

---

## 1. Product Overview & Hard Constraints

RupeeTrack is a 100% on-device personal finance tracker built specifically for your single **HDFC Bank** account (`alerts@hdfcbank.bank.in`, with `alerts@hdfcbank.net` accepted as a legacy fallback). It connects over **read-only IMAP** to parse HDFC InstaAlert emails locally on your phone, maintains a live reconciled account balance, applies deterministic merchant categorization rules, and renders all insights in a dual-theme Jetpack Compose UI (**Kawaii Dark** and **Cream Studio**).

### Hard Constraints
1. **Native Android (Kotlin + Jetpack Compose):** Compiles to a standalone Android APK (`minSdk = 26`, `targetSdk = 35`, Material 3 + custom theme tokens).
2. **100% Local On-Device:**
   - Zero cloud backend, zero remote servers, zero analytics/telemetry, zero paid AI/LLM APIs.
   - All email parsing, rule matching, balance calculation, and storage happen strictly on-device in Room/SQLite.
   - IMAP credentials are encrypted at rest using Android Keystore (`EncryptedSharedPreferences` or DataStore + Tink).
3. **Read-Only IMAP:** Connections MUST open folders with `Folder.READ_ONLY`. RupeeTrack never marks emails read/unread, moves, labels, or deletes messages on the mail server.
4. **Manual Sync Only:** No WorkManager, no periodic background polling, no push notifications. Sync runs **only** when explicitly triggered by the user (header Sync icon, `Sync Email Alerts Now`, or `Refresh` on Current Balance).

### Explicitly Out of Scope (v1)
- Multi-bank or multi-account support (HDFC single account only).
- Automatic background sync / WorkManager polling.
- Manual cash transaction creation (zero-manual-entry email-driven model).
- Standalone user-managed custom category types/colors (uses the fixed built-in category set, with an optional `customCategoryName` label when `Others` is selected).
- CSV/JSON export or cloud backup/restore.

---

## 2. IMAP Sync Protocol & History Window

### 2.1 Connection & Provider Presets
On the **IMAP Login** screen, the user enters:
- **Provider Presets:**
  - `Gmail`: `imap.gmail.com`, Port `993`, SSL/TLS
  - `Outlook`: `outlook.office365.com`, Port `993`, SSL/TLS
  - `Yahoo`: `imap.mail.yahoo.com`, Port `993`, SSL/TLS
  - `Custom`: Editable host & port, SSL/TLS
- **Email Address** & **16-character App Password** (with visibility toggle and 2-Step Verification helper note).
- **Folder:** Defaults to `INBOX` (editable).
- **Test Connection:** Opens an IMAPS session (`Folder.READ_ONLY`), verifies authentication and folder access, and reports latency/status without saving or syncing yet.

### 2.2 Initial Sync (6-Month History) & Streaming Backfill
- When syncing for the first time (no `lastSyncedUid` recorded):
  - Calculate `sinceDate = today - 6 calendar months` in IST (`Asia/Kolkata`, e.g., `2026-06-08` when run on `2026-12-08`).
  - Run a server-side IMAP `SEARCH` using only standard Jakarta Mail `SearchTerm` classes (`AndTerm`, `OrTerm`, `FromStringTerm`, `SentDateTerm`) combining `SentDate >= sinceDate` and `FROM` matching `alerts@hdfcbank.bank.in` OR `alerts@hdfcbank.net`.
  - Session properties set `mail.imaps.ssl.checkserveridentity = "true"`, `mail.imaps.peek = "true"`, `mail.imaps.partialfetch = "false"`, `mail.imaps.fetchsize = "1048576"` (1 MB), and explicit socket timeouts (`mail.imaps.connectiontimeout = "15000"`, `mail.imaps.timeout = "30000"`, `mail.imaps.writetimeout = "15000"`) with `Folder.READ_ONLY`.
  - **Newest-First Streaming & Non-Blocking Backfill:**
    - Immediately reverse the `folder.search(...)` result array (`orderCandidatesNewestFirst`) *before* any `FetchProfile` prefetching or body streaming, then process in batches of `20` from newest to oldest—prefetching `FetchProfile.Item.ENVELOPE`, `UIDFolder.FetchProfileItem.UID`, `IMAPFolder.FetchProfileItem.MESSAGE`, and `"Message-ID"` per batch so headers and full `BODY.PEEK[]` download in a single pipelined IMAP `FETCH` round-trip, sorting within the batch by `(sentDate ?: receivedDate)` descending (with UID descending as tie-breaker), and inserting each batch into Room immediately so the current month lands in the very first batch and `Flow` observers (Home, Trends, Activity) update live.
    - Per-message body extraction (`text/plain` and `text/html` with an `inputStream` UTF-8 fallback if `part.content` does not return a `String`) and parsing are wrapped in `try/catch (Throwable)` (re-throwing `CancellationException` and connection/socket failures such as `FolderClosedException`, `StoreClosedException`, `SocketTimeoutException`, and `IOException`) so a single malformed MIME/HTML email is skipped without stalling the backfill. Non-sensitive timing and batch progress logs are emitted under the `RupeeTrackIMAP` tag.
    - On first-time login (`Connect & Sync Alerts`), save encrypted credentials and navigate to **Home** as soon as the first batch of `20` completes, while the remaining 6-month backfill continues in `AppContainer.appScope`.
    - `SyncCoordinator.isSyncing: StateFlow<Boolean>` drives the top app bar sync spinner and is strictly reset to `false` in `finally` (including on timeouts/errors). `SyncCoordinator` serializes concurrent manual sync calls with a `Mutex`, checks cooperative cancellation and credential presence between batches, exposes `cancelActiveSync()` so disconnecting mid-backfill aborts cleanly, and surfaces mid-backfill failures via `lastSyncError: StateFlow<String?>` (shown as a retryable snackbar in `RupeeTrackApp`).
    - `lastSyncedUid` and `uidValidity` are persisted **only after** the full sync completes (and only while credentials remain configured) so an interrupted or cancelled backfill safely resumes via idempotent deduplication without persisting stale `SyncStateEntity`.
  - This ensures the 6-month **Trends** bar chart and current-month **Home** dashboard populate immediately on first launch.

### 2.3 Incremental Sync
- On subsequent manual syncs:
  - Check `folder.uidValidity`.
  - If `uidValidity` matches the stored value: fetch only messages with `UID > lastSyncedUid` matching the HDFC sender filter.
  - If `uidValidity` changed (rare server rebuild): fall back to `SEARCH` over the last 30 days and rely on idempotent deduplication.
- Always update `lastSyncTimestamp` on completion, even if 0 new alerts were found.

### 2.4 Idempotency & User Edit Protection
- **Deduplication Keys:**
  - Primary key/unique index on `emailMessageId` (RFC-822 `Message-ID` header, normalized).
  - Secondary dedup check on `(referenceNo)` for UPI/NEFT when `referenceNo` is non-null, or `(paymentMethod + originalAmountPaise + timestampEpochMs + merchantName)` if `Message-ID` is missing.
- **User Edit Protection (CRITICAL):**
  - If a matching transaction already exists in the local database:
    - **NEVER** overwrite `effectiveAmountPaise` if `isAmountEdited == true`.
    - **NEVER** overwrite `category` if `isCategoryManuallySet == true`.
    - **NEVER** overwrite `isExcludedFromSpend`, `note`, or `tagsCsv`.
  - Re-syncing must be 100% safe and non-destructive to all user edits.

---

## 3. HDFC Bank Email Parsing Rules

All rules below are derived directly from the real HDFC Bank InstaAlert fixtures in `./HDFC_example_mails/`.

### 3.1 Sender & Pre-Filtering
- **Accepted Senders:** `alerts@hdfcbank.bank.in` (primary), `alerts@hdfcbank.net` (secondary legacy fallback).
- **HTML / Multipart Normalization:**
  1. Prefer `text/plain` part if present and complete; if `text/plain` is blank or a non-blank stub that does not match an HDFC template, fall back to extracting text from `text/html` using Jsoup (`Jsoup.parse(html).text()`). Malformed dates or amounts return `Ignored` instead of aborting the sync batch.
  2. Replace non-breaking spaces (`\u00A0` / `&nbsp;`) with regular spaces, collapse multiple spaces/newlines into single spaces where appropriate, and trim.
  3. Ignore promotional header banners (`HDFC Bank Festive Treats...`) and security footers (`Stay safe - there is no such thing as a digital arrest...`).
- **Gmail Threading Note:** Gmail web UI groups multiple UPI alerts with the same subject into a thread, but IMAP exposes each email as a distinct RFC-822 message with its own `UID` and `Message-ID`. Each message MUST be parsed individually.

### 3.2 Template Type A — UPI Debit
*Fixtures: `upi_debit.pdf`, `upi_debit_example2.pdf`, `upi_debit_example3.pdf`*

- **Subject Indicator:** Contains `UPI txn` (e.g., `You have done a UPI txn. Check details!`).
- **Body Regex:**
  ```regex
  Rs\.?\s*([\d,]+\.\d{2})\s+is\s+debited\s+from\s+your\s+account\s+ending\s+(\d{4})\s+towards\s+VPA\s+([^\s]+)\s+\(([^)]+)\)\s+on\s+(\d{2}-\d{2}-\d{2})
  ```
- **Reference Regex:**
  ```regex
  UPI\s+transaction\s+reference\s+no\.?:\s*(\d+)
  ```
- **Extracted Fields:**
  - `originalAmountPaise`: Parsed from group 1 (e.g. `488.76` → `48876L`, `55.00` → `5500L`, `61.00` → `6100L`, `140.00` → `14000L`).
  - `accountLast4`: Group 2 (`6885`).
  - `vpa`: Group 3 (e.g. `*********1.bd@axisbank`, `******9621@ybl`, `*********************7910@unitype`).
  - `merchantName`: Group 4 trimmed (e.g. `Google Play`, `KIIT KAFE 9 A`, `AJAY KUMAR SETHI`, `M S TASTY RESTAURANT`).
  - `date`: Group 5 (`DD-MM-YY`).
  - `referenceNo`: Reference group 1 (e.g. `967763533356`).
  - `timestampEpochMs`: Body contains date only (`DD-MM-YY`); use the email's `Date` header (converted to IST / device local time) for exact time-of-day.
  - `direction`: `DEBIT`
  - `paymentMethod`: `UPI`

### 3.3 Template Type B — Debit Card Debit
*Fixture: `card_debit.pdf`*

- **Subject Indicator:** Matches `debited via Debit Card` (e.g., `Rs.92.13 debited via Debit Card **4794`).
- **Body Regex:**
  ```regex
  Rs\.?\s*([\d,]+\.\d{2})\s+is\s+debited\s+from\s+your\s+HDFC\s+Bank\s+Debit\s+Card\s+ending\s+(\d{4})\s+at\s+(.+?)\s+on\s+(\d{1,2}\s+[A-Za-z]{3},\s*\d{4})\s+at\s+(\d{2}:\d{2}:\d{2})
  ```
- **Extracted Fields:**
  - `originalAmountPaise`: Group 1 (e.g. `92.13` → `9213L`).
  - `cardLast4`: Group 2 (`4794`) — linked to the user's single HDFC account (`6885`).
  - `merchantName`: Group 3 trimmed (e.g. `DISCORD* TEMPORARYAUTH`).
  - `timestampEpochMs`: Parsed directly from Group 4 + Group 5 (`25 Nov, 2026` + `00:32:53` in IST `Asia/Kolkata`).
  - `direction`: `DEBIT`
  - `paymentMethod`: `DEBIT_CARD`
- **Edge Case:** Temporary authorizations (e.g. `DISCORD* TEMPORARYAUTH`) are still parsed as `DEBIT` transactions so the user sees them and can toggle **Exclude from Spend** in the detail sheet if reversed later.

### 3.4 Template Type C — Deposit / Credit
*Fixture: `deposit.pdf`*

- **Subject Indicator:** Contains `New Deposit Alert` (e.g., `New Deposit Alert: Check your A/c balance now!`).
- **Body Extraction:**
  - Amount: `Amount\s+received:\s*(?:INR|Rs\.?)\s*([\d,]+\.\d{2})`
  - Account: `Account:\s*XX(\d{4})`
  - Date: `Date:\s*(\d{2}-[A-Z]{3}-\d{4})`
  - Reference Details (handle multi-line wrapping between `Reference Details:` and `Available Balance:`):
    `Reference\s+Details:\s*(.+?)(?=\s*Available\s+Balance:)`
  - Available Balance: `Available\s+Balance:\s*(?:INR|Rs\.?)\s*([\d,]+\.\d{2})`
- **Extracted Fields:**
  - `originalAmountPaise`: e.g. `10,000.00` → `1000000L`.
  - `accountLast4`: `6885`.
  - `referenceNo` & `merchantName`: From `Reference Details` (e.g. `NEFT Cr-CNRB0000500-SAROJ KHAN-MD SAMAR KHAN-CNRBH00179597291` → extract sender `SAROJ KHAN` as display title when NEFT/IMPS pattern matches, and `CNRBH00179597291` as reference).
  - `timestampEpochMs`: Use email `Date` header (e.g. `1 December 2026 at 22:03` IST) when date matches, or parsed date + email time.
  - `direction`: `CREDIT`
  - `paymentMethod`: `BANK_TRANSFER` (or `UPI` if reference indicates UPI credit).
- **Behavior:**
  - Shown in Activity as green `+₹10,000` income.
  - **Excluded** from monthly "Spent" totals, category breakdown, Daily Avg, and filtered spend totals.
  - **Also creates an authoritative `BalanceSnapshot`** with `Available Balance` (`1020602L`) at the email's timestamp.

### 3.5 Template Type D — Weekly Balance Update
*Fixture: `weekly_balance_update.pdf`*

- **Subject Indicator:** Contains `Account update for your HDFC Bank A/c`
- **Body Regex:**
  ```regex
  Available\s+balance\s+in\s+your\s+account\s+ending\s+XX(\d{4})\s+is\s+(?:Rs\.?\s*)?(?:INR\s*)?([\d,]+\.\d{2})\s+as\s+on\s+(\d{2}-[A-Z]{3}-\d{2})
  ```
- **Behavior:**
  - **NOT** stored as a transaction row in Activity.
  - Creates an authoritative **`BalanceSnapshot`** (`accountLast4 = 6885`, `amountPaise = 791952L`, `asOfDate = 07-DEC-26` at `23:59:59` IST, `receivedTimestamp = email Date header`) and triggers **Balance Reconciliation** (Section 4).

### 3.6 Template Type E — Unsuccessful / Declined Payment Alert
*Fixture: `unsuccessful_payment_alert_not_to_be_tracked.pdf`*

- **Subject Indicator:** Contains `Payment Unsuccessful` (or body contains `could not be completed` / `was declined`).
- **Behavior:** **Explicitly ignored / skipped.** Never inserted into `transactions`, never alters `balance_snapshots`, and does not increment the parsed alerts counter.

---

## 4. Live Balance Calculation & Auto-Reconciliation

Because HDFC UPI and Debit Card emails do not include the remaining account balance, RupeeTrack computes a live balance anchored to the most recent authoritative snapshot (Deposit or Weekly Balance Update):

1. **Snapshot Selection:** Query the latest `BalanceSnapshot` ordered by `asOfTimestampEpochMs DESC`.
2. **Live Balance Formula:**
   ```kotlin
   currentBalancePaise = latestSnapshot.amountPaise
       - sum(tx.originalAmountPaise for tx in DEBITS where tx.timestampEpochMs > latestSnapshot.asOfTimestampEpochMs)
       + sum(tx.originalAmountPaise for tx in CREDITS where tx.timestampEpochMs > latestSnapshot.asOfTimestampEpochMs)
   ```
   - **Rule:** Balance math ALWAYS uses `originalAmountPaise` and includes transactions marked `isExcludedFromSpend == true`, because the actual bank account balance changed by the real bank amount regardless of personal budget exclusions or spend edits.
3. **Auto-Reconciliation on New Weekly/Deposit Alert:**
   - Whenever a new Weekly Balance Update or Deposit alert arrives, compute what the local balance *would* have been at that snapshot's `asOfTimestampEpochMs` using the previous snapshot + intervening transactions.
   - Compare `localComputedAtSnapshot` vs `mailReportedAvailableBalance`.
   - If they differ (e.g., due to a reversed temporary auth, bank interest, SMS charge, or a missed alert), **re-anchor** to the new mail's `Available Balance`, store the reconciliation delta/timestamp, and update the `Current Balance` card immediately.

---

## 5. Categorization & Deterministic Merchant Rules

### 5.1 Built-in Categories (Fixed v1 Set)
All transactions map to one of these built-in categories:
- **Spend Categories:** `Food`, `Groceries`, `Shopping`, `Travel` (backed by `Category.TRANSIT` in Room for backward compatibility with persisted rows), `Fuel`, `Bills`, `Entertainment`, `Games`, `Health`, `Subscriptions`, `Education`, `Transfers`, `Others` (supports optional `customCategoryName`, e.g. `Gym`, `Hostel`; defaults to `"Others"` if blank), `Uncategorized`
- **Credit Category:** `Income` (automatically assigned to `CREDIT` / deposit alerts)

### 5.2 Merchant Rule Model & Matching
- **Fields:** `id`, `keywordsCsv` (e.g. `"ZOMATO, SWIGGY"`), `targetCategory`, `customCategoryName` (optional, used when `targetCategory == OTHERS`), `isActive` (Boolean: Active vs Paused), `createdAtEpochMs`.
- **Matching Logic:**
  - Split `keywordsCsv` by `,`, trim whitespace, ignore empty tokens.
  - Case-insensitive substring match against `"${tx.merchantName} ${tx.vpa ?: ""}"`.
  - Active rules are evaluated in deterministic order (e.g., `createdAtEpochMs ASC`). First match wins.
- **Priority:**
  1. If `tx.isCategoryManuallySet == true` → keep user's manual category.
  2. Else evaluate active Merchant Rules → assign matching `targetCategory` and `customCategoryName` (if `OTHERS`).
  3. Else → `Uncategorized`.

### 5.3 Retroactive + Future Rule Application
- **Future Transactions:** Every newly synced debit transaction runs through the active Merchant Rules automatically, inheriting both `category` and `customCategoryName`.
- **Retroactive Application (Required):** Whenever a Merchant Rule is **created**, **edited**, or **re-enabled**:
  - Re-evaluate all existing local transactions where `isCategoryManuallySet == false` and update both their `category` and `customCategoryName` if they match the rule.
  - If the rule was created via `+ Tag Rule` from a specific transaction row, also update that originating transaction's `category` and `customCategoryName`.

---

## 6. Screen-by-Screen UX & Functional Specification

The app implements all 5 screens from the Stitch `RupeeTrack` project with a floating pill bottom navigation bar (`Home`, `Trends`, `Activity`, `Rules`) and a persistent top app bar showing **only the rounded RupeeTrack logo** (`36.dp`, `RoundedCornerShape(10.dp)` from `drawable-nodpi/rupeetrack_logo.png`, no `"RupeeTrack"` title text), a status pill (`IMAP Synced • Local Only`, `Demo Mode • Local`, or `100% Local • Read-Only`), **Kawaii Dark ↔ Cream Studio** theme toggle, and a manual **Sync** icon button bound to `SyncCoordinator.isSyncing`. Android adaptive & legacy launcher icons (`mipmap-anydpi-v26` + `mdpi`–`xxxhdpi`, background `#F1E2C3`) are generated from `rupeetrack_app_logo.jpeg`.

### 6.1 Screen 1 — IMAP Login (First-Time Setup)
- **Header:** Rounded RupeeTrack logo + `100% Local • Read-Only` badge + theme toggle.
- **Card:** `First-Time Setup — Connect your bank alert email`
  - Email Provider chips: `Gmail`, `Outlook`, `Yahoo`, `Custom` (auto-fills host & port `993`).
  - `Email Address` input.
  - `App Password` input (masked, eye visibility toggle, helper text: *"Requires 2-Step Verification enabled. Never uses your main email password."*).
  - `IMAP Server`, `Port` (`993`), `SSL / TLS` lock badge, `Folder: INBOX`.
  - `Test Connection` button (tests IMAPS login + `INBOX` `READ_ONLY` access and shows inline latency/status without saving or syncing yet).
  - `Connect & Sync Alerts` primary CTA (saves encrypted credentials to Android Keystore, streams the first batch of 20 newest alerts, navigates to Home immediately, and continues the remaining 6-month backfill in the background with the top bar sync indicator active).
  - Privacy note: *"Credentials are encrypted in Android Keystore. Zero cloud servers."*
  - `Continue with Demo Data` secondary link/button: populates a realistic 6-month local Indian sample dataset so the app can be explored without IMAP; user can connect real IMAP later from Rules.

### 6.2 Screen 2 — Home Dashboard
- **Current Month Hero Card:**
  - Month title (e.g., `December 2026`) + `% vs previous month` delta pill (e.g. `▼ 13% vs November`).
  - `₹X left` (or `₹X over` if spent > budget cap).
  - Spend Ring / Donut visualization with center `Spent` + `₹X` (`tabular-nums`).
  - Top 4 category breakdown rows with color dots and `₹` totals.
- **3 Bento Stat Tiles:**
  - **Budget Cap:** Displays `₹25,000` (default or user-set). **Tapping opens an Edit Budget Cap dialog/bottom sheet** to update the monthly budget in `₹`.
  - **Daily Avg:** `currentMonthSpent / elapsedDaysInMonth`.
  - **Alerts:** Count of tracked transaction alerts parsed this month.
- **Recent Transactions:** Latest 3 transactions (excluding Weekly Balance updates) + `See All` link → navigates to **Activity**. Tapping a row opens the Transaction Detail Bottom Sheet.
- **Current Balance Card:**
  - Label: `Current Balance` + `HDFC •• 6885`
  - Large `₹` balance (`tabular-nums`), `Last updated: <time/date>`
  - `Refresh` button → triggers manual IMAP sync and updates balance.

### 6.3 Screen 3 — Trends
- **Monthly Spends Bar Chart:**
  - 6-month vertical bar chart (e.g., `Jul`, `Aug`, `Sep`, `Oct`, `Nov`, `Dec`) with `Tap a bar to inspect` subtitle.
  - **Interactive Month Inspection:** Tapping any bar highlights that month and updates all cards below it to reflect the **selected month**:
    - `<Selected Month> Breakdown` card: `% vs prior month` delta, `Total ₹X`, donut chart, and category breakdown list for that month.
    - `View <Selected Month> Transactions →` button/link: navigates directly to **Activity** pre-filtered to that selected month.
    - `<Selected Month> Budget` card: `₹X left`, progress bar (`₹spent / ₹cap`).
    - 3 Stat Tiles for the selected month: `Daily Avg`, `Top Spend` (highest category), `UPI Share` (% of debits via UPI).

### 6.4 Screen 4 — Transactions & Filter (Activity)
- **Search Bar:** Placeholder `Search merchant, UPI ref, amount, note, or #tag...`
  - Live case-insensitive filtering across: `merchantName`, `vpa`, `referenceNo`, formatted amount, `note`, `customCategoryName`, and `#tags` (e.g., `#goa`, `#hostel`, `#pizza`).
- **Filtered Spend Summary Banner:**
  - Whenever a search query, `#tag` filter, category chip, or month filter is active, display a compact summary bar right below the chips showing:
    - **Filtered Total Spend:** `₹X` (sum of `effectiveAmountPaise` for matching `DEBIT` transactions where `isExcludedFromSpend == false`)
    - **Match Count:** `N transactions` (plus clear-filters button).
- **Filter Chips Row:**
  - Month filter pill (`All Months` or `<Selected Month>` when navigated from Trends, tappable to clear/switch month).
  - `All`, `Uncategorized (N)`, `UPI`, `Card`, `Credits`, plus category chips (`Food`, `Groceries`, `Travel`, `Shopping`, `Bills`, etc.).
- **Date-Grouped Transaction List:**
  - Sticky/section headers (`Today`, `Yesterday`, `04 Dec 2026`, etc.) with that day's net spend total on the right.
  - Each row shows: 2-letter avatar badge, Merchant/Sender name, Category pill (or `+ Tag Rule` button if `Uncategorized`), `UPI • 2:15 PM` (or `Debit Card` / `NEFT Credit`), any `#tag` pills, and right-aligned `-₹420` (or `+₹10,000` in green for credits; muted/strikethrough styling if `isExcludedFromSpend == true`).
- **Inline `+ Tag Rule` Bottom Sheet:**
  - Pre-fills `Match Keyword` (from merchant name), shows built-in category chips (and an inline `"Custom category (e.g. Gym, Hostel)"` input when `Others` is selected), and `Save Rule & Tag` → creates rule, applies to this transaction + all matching past & future transactions.
- **Transaction Detail Bottom Sheet** (opens on tapping any row):
  - **Header & Metadata:** Merchant name, payment method (`UPI` / `Debit Card` / `Bank Transfer`), VPA or card last 4, reference number, exact date & time, and original email amount (shown as *"Original email: ₹X"* if edited).
  - **Category Picker:** Select from all built-in categories (`Food`, `Groceries`, `Shopping`, `Travel`, `Fuel`, `Bills`, `Entertainment`, `Games`, `Health`, `Subscriptions`, `Education`, `Transfers`, `Others`, `Uncategorized`) for this single transaction (`isCategoryManuallySet = true`), with an inline `"Custom category (e.g. Gym, Hostel)"` text field when `Others` is selected, plus a secondary `Create Merchant Rule` shortcut.
  - **Edit Amount:** Editable `₹` amount field + `Reset to Original` button. Saving sets `isAmountEdited = true` and updates `effectiveAmountPaise`. **Future IMAP syncs will never overwrite this amount.** (Note: Real bank balance calculation still uses `originalAmountPaise`.)
  - **Exclude from Spend Toggle:** Switch (`Exclude from monthly spend`). When ON, the transaction is excluded from monthly Spent, category totals, Daily Avg, Trends bars, and filtered spend totals, while remaining visible in Activity and preserving real bank balance.
  - **Note & `#tag` Editor:** Text input with a quick `#` insert button so you can add notes like `"i ate pizza #hostel"` or `"#goa"`. Extracted `#tag` tokens become tappable chips that can filter Activity.

### 6.5 Screen 5 — Merchant Rules & IMAP Sync (Rules)
- **IMAP Read-Only Sync Card:**
  - Status badge (`Connected` in green/mint or `Demo Mode`), last parsed alert timestamp, sender address (`alerts@hdfcbank.bank.in`), alerts parsed this month.
  - `Sync Email Alerts Now` primary button + `"100% local on-device parsing • Zero cloud uploads"` caption.
  - **Disconnect / Reconfigure IMAP** button (with confirmation dialog; cancels any active background backfill via `cancelActiveSync()`, clears Keystore credentials, and navigates back to IMAP Login, with an option to keep existing local transactions/rules or wipe local data).
- **Deterministic Merchant Rules Section:**
  - Header with `<N> Active` badge + `+ New Rule` button.
  - Rule Cards: Wrapping `FlowRow` layout with `KEYWORDS` monospace chip (`maxLines = 2`) `→ Category` pill (`maxLines = 1`, `softWrap = false` so long names like `Subscriptions` never wrap), `"Matched N alerts this month"`, Active/Paused toggle switch, and tap-to-edit/delete.
  - **New / Edit Merchant Rule Bottom Sheet:** Comma-separated keyword patterns (e.g. `ZOMATO, SWIGGY`), target category selector (with an inline `"Custom category (e.g. Gym, Hostel)"` text field when `Others` is selected), and `Add Rule` / `Save Rule` (immediately applies retroactively to existing non-manual transactions and to all future syncs; deleting a rule clears editor state synchronously so subsequent `+ New Rule` saves always insert cleanly).

---

## 7. Design Systems & Visual Tokens (From Stitch)

The app supports instant runtime switching between **Kawaii Dark** and **Cream Studio**, persisted in user preferences. All currency figures (`₹`) and percentages MUST use `fontFeatureSettings = "tnum"` (`tabular-nums`).

### 7.1 Kawaii Dark ("Midnight Berry")
- **Surfaces & Ink:**
  - `surface`: `#12101B` | `surfaceCard`: `#1C1A25` | `surfaceElevated`: `#262335`
  - `onSurface` / `onSurfaceCard`: `#F4EEFF` | `onSurfaceMuted`: `#AEA9B8`
  - `inkOutline`: `#4A3D7C` (`1.5dp–2dp` crisp border on cards & floating dock)
- **Accents & Semantic Pastel Tiles:**
  - `primary` / `lavender`: `#C4B5FD` (`onPrimary`: `#1E0E4E`, `container`: `#332664`, `onContainer`: `#E7DEFF`)
  - `mint` (Credits / Remaining / Groceries): `#86EFAC` (`onMint`: `#00210F`, `container`: `#00391D`, `onContainer`: `#C2FFD2`)
  - `peach` (Food / Alerts): `#FDBA74` (`onPeach`: `#2C1600`, `container`: `#492900`, `onContainer`: `#FFDCBD`)
  - `rose` (Debits / Overspend): `#FDA4AF` (`onRose`: `#3B0613`, `container`: `#571C27`, `onContainer`: `#FFD9DC`)
  - `sky` (Travel / Sync): `#7DD3FC` (`onSky`: `#001E2B`, `container`: `#003547`, `onContainer`: `#C0E8FF`)
- **Typography:** Compose `FontFamily.SansSerif` (Display/Headlines/Titles/Body/Labels) and `FontFamily.Monospace` (Rule keywords) with `fontFeatureSettings = "tnum"` on numeric displays.
- **Shapes & Motion:** Cards `20dp–24dp`, pills/dock `CircleShape`, `120ms` ease-out transitions.

### 7.2 Cream Studio ("Warm Tactile")
- **Surfaces & Ink:**
  - `surface`: `#F0E8D5` | `surfaceCard`: `#FAF6ED` | `surfaceElevated`: `#E6DCC7`
  - `onSurface` / `onSurfaceCard`: `#191917` | `onSurfaceMuted`: `#5E5B52`
  - `hairline`: `#D8CEB8` (`1dp` border) | `hairlineStrong`: `#C2B69E`
- **Accents & Semantic Colors:**
  - `primary`: `#191917` (`onPrimary`: `#FAF8F3`)
  - `forest` (Remaining / Active / Groceries): `#335C2B` (`onForest`: `#FFFFFF`, `container`: `#E7EFE4`, `onContainer`: `#24421E`)
  - `marigold` (Food / `+ Tag Rule` / Highlights): `#E5A928` (`onMarigold`: `#191917`, `container`: `#FDF3D7`, `onContainer`: `#5C4004`)
  - `sky` (IMAP Sync / UPI / Travel): `#98C6DE` (`onSky`: `#191917`, `container`: `#E6F2F8`, `onContainer`: `#16425B`)
  - `terracotta` (Debits / Overspend / Prior-month bars): `#B83B22` (`onTerracotta`: `#FFFFFF`, `container`: `#FCEAE6`, `onContainer`: `#7A2312`)
- **Typography:** Compose `FontFamily.SansSerif` (Display/Headlines/Titles/Body/Labels) and `FontFamily.Monospace` (Rule keywords) with `fontFeatureSettings = "tnum"` on numeric displays.
- **Shapes & Motion:** Cards `16dp–20dp`, inputs `8dp`, pills/dock `CircleShape`, `150ms–240ms` spring-deceleration.

### 7.3 Motion System & UI Transitions (`RupeeTrackMotion.kt`)
RupeeTrack uses a restraint-first Jetpack Compose motion layer (`ui/theme/RupeeTrackMotion.kt`) tuned for daily-driver responsiveness (fast, interruptible, zero overshoot, and automatically honoring Android's `ANIMATOR_DURATION_SCALE`):
- **Shared Tokens:** `EaseOutDecel = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)`, non-bouncy `ProgressSpring` (`DampingRatioNoBouncy`, `StiffnessMediumLow`), `CardResizeSpring` (`DampingRatioNoBouncy`, `StiffnessMedium`), `expandFadeIn` / `shrinkFadeOut`, `iconSwapTransform` (`scaleIn`/`scaleOut` from `0.90f` + fade with `SizeTransform(clip = false)`), and `colorTween`.
- **Animated Surfaces (7 Transitions):**
  1. **Activity `FilteredSpendSummaryBanner`:** `AnimatedVisibility` (`expandFadeIn(180, 150)` / `shrinkFadeOut(140, 110)`) when filters toggle the summary bar.
  2. **`Others` Custom Category Input:** `AnimatedVisibility` (`expandFadeIn(180, 150)` / `shrinkFadeOut(140, 110)`) in `TransactionDetailSheet`, `QuickTagRuleSheet`, and `RuleEditorSheet`.
  3. **Trends Budget Progress & Tint:** `animateFloatAsState(ProgressSpring)` and `animateColorAsState(colorTween(180))` in `SelectedMonthBudgetCard`.
  4. **Trends Breakdown Card Resize:** `Modifier.animateContentSize(CardResizeSpring)` on `SelectedMonthBreakdownCard` when switching between months.
  5. **IMAP Login Status Banner:** `AnimatedVisibility` (`expandFadeIn(200, 160)` / `shrinkFadeOut(150, 120)`) retaining the last non-null `ConnectionStatusBanner` during exit.
  6. **Sync / Refresh Icon ↔ Spinner Swaps:** `AnimatedContent(iconSwapTransform())` inside fixed-size bounds (`150ms`/`120ms`) in `RupeeTrackTopBar`, Home `CurrentBalanceCard`, and Rules `ImapSyncCard`.
  7. **`TransactionDetailSheet` Extracted `#tag` Chips:** `AnimatedVisibility` (`expandFadeIn(160, 140)` / `shrinkFadeOut(120, 100)`) retaining the last non-empty tag list during exit.
- **Intentionally Static Surfaces:** `FloatingPillBottomBar` tab switches, Activity `LazyColumn` item entrances, `SpendDonutChart` and `MonthlyBarChart` draw-on-mount, tabular currency `Text`s, and filter/category chip press scale remain static for zero navigation or reading latency.

---

## 8. Local Data Architecture & Schema

### 8.1 Recommended Tech Stack
- **UI:** Jetpack Compose (Material 3), Navigation Compose, Compose Foundation/Canvas for donut & bar charts.
- **Database:** Room (SQLite) with Kotlin Coroutines & `Flow` for reactive UI updates.
- **IMAP & Parsing:** Jakarta Mail (`org.eclipse.angus:angus-mail` / `jakarta.mail`) over IMAPS (`993`), `org.jsoup:jsoup` for HTML email text extraction.
- **Security:** `androidx.security:security-crypto` (`EncryptedSharedPreferences`) backed by Android Keystore for IMAP host, port, folder, email, and App Password.

### 8.2 Room Entities (All Money in Integer Paise `Long`)
Room database (`RupeeTrackDatabase`, `version = 2`) includes non-destructive `MIGRATION_1_2` (`ALTER TABLE transactions ADD COLUMN customCategoryName TEXT` and `ALTER TABLE merchant_rules ADD COLUMN customCategoryName TEXT`) so existing synced data is preserved across upgrades.

1. **`transactions`** (`TransactionEntity`):
   - `id: Long` (PK, autoGenerate)
   - `emailMessageId: String` (Unique index)
   - `imapUid: Long?`
   - `referenceNo: String?` (Indexed)
   - `direction: TransactionDirection` (`DEBIT` | `CREDIT`)
   - `paymentMethod: PaymentMethod` (`UPI` | `DEBIT_CARD` | `BANK_TRANSFER`)
   - `accountLast4: String`
   - `cardLast4: String?`
   - `vpa: String?`
   - `merchantName: String`
   - `originalAmountPaise: Long` (immutable bank truth)
   - `effectiveAmountPaise: Long` (defaults to `originalAmountPaise`; editable by user)
   - `isAmountEdited: Boolean` (protects `effectiveAmountPaise` from sync overwrites)
   - `category: Category`
   - `customCategoryName: String?` (optional custom label when `category == OTHERS`)
   - `isCategoryManuallySet: Boolean`
   - `isExcludedFromSpend: Boolean`
   - `note: String?`
   - `tagsCsv: String?` (extracted `#tag` tokens, lowercase, comma-separated for fast filtering)
   - `timestampEpochMs: Long` (Indexed)
2. **`merchant_rules`** (`MerchantRuleEntity`):
   - `id: Long` (PK, autoGenerate)
   - `keywordsCsv: String`
   - `targetCategory: Category`
   - `customCategoryName: String?` (optional custom label when `targetCategory == OTHERS`)
   - `isActive: Boolean`
   - `createdAtEpochMs: Long`
3. **`balance_snapshots`** (`BalanceSnapshotEntity`):
   - `id: Long` (PK, autoGenerate)
   - `emailMessageId: String` (Unique index)
   - `accountLast4: String`
   - `amountPaise: Long`
   - `sourceType: SnapshotSource` (`DEPOSIT_ALERT` | `WEEKLY_BALANCE`)
   - `asOfTimestampEpochMs: Long` (Indexed)
   - `receivedTimestampEpochMs: Long`
   - `reconciledDriftPaise: Long?`
4. **`sync_state`** (`SyncStateEntity`):
   - `id: Int` (singleton `1`)
   - `uidValidity: Long?`
   - `lastSyncedUid: Long?`
   - `lastSyncTimestampEpochMs: Long?`
   - `lastParsedAlertTimestampEpochMs: Long?`
5. **`UserPreferences`** (`SharedPreferencesUserPreferencesStore`; IMAP credentials stored separately in `EncryptedImapCredentialStore` via `EncryptedSharedPreferences`):
   - `monthlyBudgetPaise: Long` (default `2500000L` = `₹25,000`)
   - `themeMode: ThemeMode` (`KAWAII_DARK` | `CREAM_STUDIO`)
   - `isDemoMode: Boolean`

### 8.3 Release Build, Signing & R8 Configuration
- **Release Minification & Shrinking (`app/build.gradle.kts`):** `release` build (`versionCode = 1`, `versionName = "1.0"`) enables `isMinifyEnabled = true` and `isShrinkResources = true`.
- **ProGuard / R8 Keep Rules (`app/proguard-rules.pro`):** Retains reflection, `ServiceLoader`, and protobuf-backed classes for Jakarta Mail / Eclipse Angus Mail (`org.eclipse.angus.**`, `org.eclipse.angus.mail.handlers.**`, `jakarta.mail.**`, `jakarta.activation.**`, `com.sun.activation.**`, `jakarta.activation.CommandObject`), Room (`RoomDatabase`, `@Entity`, `com.rupeetrack.app.data.model.**` enums), and `EncryptedSharedPreferences` / Tink (`androidx.security.crypto.**`, `com.google.crypto.tink.**`). `packaging.resources.excludes` preserves `META-INF/javamail.*`, `META-INF/mailcap*`, and `META-INF/services/*`.
- **Local Keystore Signing:** `signingConfigs.create("release")` reads from a gitignored `keystore.properties` in the project root (pointing to a gitignored local `rupeetrack-release.jks`), falling back cleanly to an unsigned release build if absent.

---

## 9. Verification & Acceptance Criteria

Before considering v1 complete, all of the following must pass:
1. **HDFC Parser Unit Tests:** Verified against exact text/HTML reproductions of all 7 fixtures in `./HDFC_example_mails/`:
   - `upi_debit.pdf`, `upi_debit_example2.pdf`, `upi_debit_example3.pdf` → parsed as `UPI` `DEBIT` with exact paise, VPA, merchant, and ref.
   - `card_debit.pdf` → parsed as `DEBIT_CARD` `DEBIT` with `DISCORD* TEMPORARYAUTH`, card `4794`, exact timestamp.
   - `deposit.pdf` → parsed as `CREDIT` (`+₹10,000.00`), excluded from spend totals, AND creates `BalanceSnapshot` (`₹10,206.02`).
   - `weekly_balance_update.pdf` → creates `BalanceSnapshot` (`₹7,919.52` as of `07-DEC-26`), zero transaction rows created.
   - `unsuccessful_payment_alert_not_to_be_tracked.pdf` → ignored completely.
2. **Balance Reconciliation Tests:** Live balance updates from debits/credits after a snapshot, and auto-reconciles when a new Weekly Balance Update arrives with a different figure.
3. **Rule Engine Tests:** Creating/enabling a rule tags both future synced alerts AND existing non-manual transactions retroactively.
4. **Edit Protection Tests:** Re-syncing the same email UID/`Message-ID` never overwrites an edited amount (`isAmountEdited = true`), manual category, exclusion toggle, or note/`#tag`.
5. **Search & Month Inspection Tests:** Tapping a past month bar in Trends updates all breakdown/budget stats and navigates to Activity filtered to that month; searching `#tag` or note in Activity filters correctly and displays the accurate filtered spend total.
6. **Build & UI Verification:** `./gradlew testDebugUnitTest`, `./gradlew assembleDebug`, and `./gradlew assembleRelease` (R8-minified, resource-shrunk, signed APK) all pass cleanly, and all 5 screens render cleanly in both **Kawaii Dark** and **Cream Studio** themes.
