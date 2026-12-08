# RupeeTrack — Task Breakdown

Source spec: `SPEC.md`

---

## Task 1: Gradle Android + Jetpack Compose Scaffold

**Description:** Initialize the Android project structure (`com.rupeetrack.app`) with Gradle Kotlin DSL, Gradle Wrapper (`gradlew` / `gradlew.bat`), `minSdk = 26`, `compileSdk = 35` / `targetSdk = 35` (auto-downloading `android-35` via Gradle/sdkmanager if needed), Jetpack Compose + Material 3, Room + KSP, Jakarta/Angus Mail, Jsoup, `security-crypto`, JUnit/Coroutines test dependencies, and Android `.gitignore` entries (preserving `HDFC_example_mails/` and `GEMINI.md`). `gradle.properties` is already configured with `org.gradle.java.home` pointing to Adoptium JDK 17.

**Acceptance criteria:**
- [x] Gradle wrapper (`gradlew.bat`, `gradlew`, `gradle/wrapper/*`) and root/app `build.gradle.kts`, `settings.gradle.kts`, `AndroidManifest.xml`, and minimal `MainActivity` under `com.rupeetrack.app` compile cleanly (using existing `gradle.properties` JDK 17 config).
- [x] `app/build.gradle.kts` includes Compose BOM, Material 3, Navigation Compose, Room + KSP, `org.eclipse.angus:angus-mail`, `org.jsoup:jsoup`, `androidx.security:security-crypto`, and `META-INF` packaging exclusions.
- [x] `.gitignore` ignores `.gradle/`, `build/`, `app/build/`, `local.properties`, and IDE files while preserving `HDFC_example_mails/` and `GEMINI.md`.

**Verification:**
- [x] Tests pass: `.\gradlew.bat testDebugUnitTest`
- [x] Build succeeds: `.\gradlew.bat assembleDebug`
- [x] Manual check: Confirm `app/build/outputs/apk/debug/app-debug.apk` is generated.

**Dependencies:** None

**Files likely touched:**
- `settings.gradle.kts`
- `build.gradle.kts`
- `gradle.properties`
- `app/build.gradle.kts`
- `app/src/main/AndroidManifest.xml`
- `.gitignore`

**Estimated scope:** M

---

## Task 2: Domain Models & HDFC Email Parser (Templates A–E + 7 Fixture Unit Tests)

**Description:** Implement core pure-Kotlin domain models (`TransactionDirection`, `PaymentMethod`, `Category`, `SnapshotSource`, `ParsedEmailResult`) and `HdfcEmailParser` covering sender pre-filtering (`alerts@hdfcbank.bank.in`, `alerts@hdfcbank.net`), Jsoup HTML/plain-text normalization, and Templates A–E, verified with unit tests reproducing all 7 fixtures in `./HDFC_example_mails/`.

**Acceptance criteria:**
- [x] `upi_debit.pdf`, `upi_debit_example2.pdf`, and `upi_debit_example3.pdf` parse as `UPI` `DEBIT` with exact paise (`Long`), `accountLast4`, `vpa`, `merchantName`, `referenceNo`, and `Date`-header time-of-day.
- [x] `card_debit.pdf` parses as `DEBIT_CARD` `DEBIT` (`DISCORD* TEMPORARYAUTH`, `9213L` paise, card `4794`, exact IST timestamp `25 Nov, 2026 00:32:53`).
- [x] `deposit.pdf` parses as `CREDIT` (`+1000000L` paise, sender `SAROJ KHAN`, ref `CNRBH00179597291`) AND emits a `BalanceSnapshot` (`1020602L` paise).
- [x] `weekly_balance_update.pdf` emits only a `BalanceSnapshot` (`791952L` paise, `accountLast4 = "6885"`, `07-DEC-26` `23:59:59` IST) with zero transaction rows.
- [x] `unsuccessful_payment_alert_not_to_be_tracked.pdf` is ignored completely (returns `Ignored` / `null`).

**Verification:**
- [x] Tests pass: `.\gradlew.bat testDebugUnitTest --tests "com.rupeetrack.app.domain.HdfcEmailParserTest"`
- [x] Build succeeds: `.\gradlew.bat compileDebugKotlin`
- [x] Manual check: Confirm zero Android framework imports in `HdfcEmailParser.kt`.

**Dependencies:** Task 1

**Files likely touched:**
- `app/src/main/java/com/rupeetrack/app/domain/model/FinanceModels.kt`
- `app/src/main/java/com/rupeetrack/app/domain/parser/HdfcEmailParser.kt`
- `app/src/test/java/com/rupeetrack/app/domain/HdfcEmailParserTest.kt`

**Estimated scope:** M

---

## Checkpoint: After Tasks 1–2
- [ ] `.\gradlew.bat testDebugUnitTest` passes all 7 HDFC fixture parser tests
- [ ] `.\gradlew.bat assembleDebug` succeeds without errors
- [ ] Review parser edge cases before building persistence

---

## Task 3: Room Database Schema, Entities & DAOs

**Description:** Create the Room database (`RupeeTrackDatabase`), enum type converters, and all 4 entities and DAOs specified in `SPEC.md` Section 8.2 (`transactions`, `merchant_rules`, `balance_snapshots`, `sync_state`) with unique indexes on `emailMessageId` and indexes on `referenceNo`, `timestampEpochMs`, and `asOfTimestampEpochMs`.

**Acceptance criteria:**
- [x] `TransactionEntity`, `MerchantRuleEntity`, `BalanceSnapshotEntity`, and `SyncStateEntity` match all column names, types, and indexes in `SPEC.md` Section 8.2.
- [x] DAOs expose `Flow` queries for reactive dashboard/activity/rules updates and `suspend` queries/upserts for sync and reconciliation.
- [x] Secondary deduplication query supports lookup by `emailMessageId`, non-null `referenceNo`, or `(paymentMethod, originalAmountPaise, timestampEpochMs, merchantName)`.

**Verification:**
- [x] Tests pass: `.\gradlew.bat testDebugUnitTest --tests "com.rupeetrack.app.data.local.*"`
- [x] Build succeeds: `.\gradlew.bat assembleDebug`
- [x] Manual check: Verify KSP generates Room schema/DAO implementations without warnings.

**Dependencies:** Task 2

**Files likely touched:**
- `app/src/main/java/com/rupeetrack/app/data/local/Converters.kt`
- `app/src/main/java/com/rupeetrack/app/data/local/Entities.kt`
- `app/src/main/java/com/rupeetrack/app/data/local/Daos.kt`
- `app/src/main/java/com/rupeetrack/app/data/local/RupeeTrackDatabase.kt`

**Estimated scope:** M

---

## Task 4: Live Balance Calculator & Auto-Reconciliation Engine

**Description:** Implement `BalanceReconciler` to compute live account balance from the latest `BalanceSnapshot` plus subsequent debits/credits using `originalAmountPaise` (including transactions with `isExcludedFromSpend == true`), and to compute reconciliation drift (`reconciledDriftPaise`) when a new Deposit or Weekly Balance snapshot arrives.

**Acceptance criteria:**
- [x] Live balance equals `latestSnapshot.amountPaise - sum(DEBITS > asOf) + sum(CREDITS > asOf)` using `originalAmountPaise` even when `isExcludedFromSpend == true` or `isAmountEdited == true`.
- [x] When a new snapshot arrives, `reconciledDriftPaise` accurately captures `mailReportedAvailableBalance - localComputedAtSnapshot` and re-anchors future calculations to the new snapshot.
- [x] Handles empty snapshot state gracefully (returns `null` balance without crashing).

**Verification:**
- [x] Tests pass: `.\gradlew.bat testDebugUnitTest --tests "com.rupeetrack.app.domain.BalanceReconcilerTest"`
- [x] Build succeeds: `.\gradlew.bat compileDebugKotlin`
- [x] Manual check: Verify `originalAmountPaise` vs `effectiveAmountPaise` separation in unit test cases.

**Dependencies:** Task 2, Task 3

**Files likely touched:**
- `app/src/main/java/com/rupeetrack/app/domain/balance/BalanceReconciler.kt`
- `app/src/test/java/com/rupeetrack/app/domain/BalanceReconcilerTest.kt`

**Estimated scope:** S

---

## Task 5: Deterministic Merchant Rule Engine & Retroactive Tagging

**Description:** Implement `MerchantRuleEngine` for case-insensitive comma-separated keyword matching against `"${tx.merchantName} ${tx.vpa ?: ""}"` in deterministic `createdAtEpochMs ASC` order, respecting `isCategoryManuallySet == true`, plus repository/use-case support for retroactive application whenever a rule is created, edited, or re-enabled.

**Acceptance criteria:**
- [x] Splits `keywordsCsv` by `,`, trims whitespace, ignores empty tokens, and evaluates active rules in `createdAtEpochMs ASC` order (first match wins).
- [x] Never overwrites transactions where `isCategoryManuallySet == true` or `direction == CREDIT` (`Income`).
- [x] Creating, editing, or re-enabling a rule retroactively updates all matching non-manual transactions (and updates the originating transaction when created via `+ Tag Rule`).

**Verification:**
- [x] Tests pass: `.\gradlew.bat testDebugUnitTest --tests "com.rupeetrack.app.domain.MerchantRuleEngineTest"`
- [x] Build succeeds: `.\gradlew.bat compileDebugKotlin`
- [x] Manual check: Verify paused rules (`isActive = false`) are skipped.

**Dependencies:** Task 2, Task 3

**Files likely touched:**
- `app/src/main/java/com/rupeetrack/app/domain/rules/MerchantRuleEngine.kt`
- `app/src/main/java/com/rupeetrack/app/data/repository/RuleRepository.kt`
- `app/src/test/java/com/rupeetrack/app/domain/MerchantRuleEngineTest.kt`

**Estimated scope:** S

---

## Checkpoint: After Tasks 3–5
- [ ] All Room entities/DAOs compile and unit tests for parser, balance reconciliation, and merchant rules pass
- [ ] `.\gradlew.bat assembleDebug` succeeds

---

## Task 6: Encrypted IMAP Credential Store & User Preferences

**Description:** Implement `ImapCredentialStore` using `EncryptedSharedPreferences` (Android Keystore) for IMAP host, port, folder, email, and 16-char App Password, plus `UserPreferencesStore` for `monthlyBudgetPaise` (default `2500000L` = `₹25,000`), `themeMode` (`KAWAII_DARK` / `CREAM_STUDIO`), and `isDemoMode`.

**Acceptance criteria:**
- [x] IMAP credentials are stored encrypted via `EncryptedSharedPreferences` and cleared cleanly on Disconnect.
- [x] `UserPreferencesStore` exposes reactive `Flow` for `monthlyBudgetPaise`, `themeMode`, and `isDemoMode` with `₹25,000` default budget.
- [x] Includes provider preset helper (`Gmail`, `Outlook`, `Yahoo`, `Custom`) with default port `993` and folder `INBOX`.

**Verification:**
- [x] Tests pass: `.\gradlew.bat testDebugUnitTest --tests "com.rupeetrack.app.data.prefs.*"`
- [x] Build succeeds: `.\gradlew.bat compileDebugKotlin`
- [x] Manual check: Confirm no plaintext password logging anywhere in credential store.

**Dependencies:** Task 1

**Files likely touched:**
- `app/src/main/java/com/rupeetrack/app/data/prefs/ImapCredentialStore.kt`
- `app/src/main/java/com/rupeetrack/app/data/prefs/UserPreferencesStore.kt`
- `app/src/test/java/com/rupeetrack/app/data/prefs/ProviderPresetsTest.kt`

**Estimated scope:** S

---

## Task 7: Read-Only IMAPS Client & Idempotent Manual Sync Coordinator

**Description:** Implement `ImapClient` using Jakarta/Angus Mail (`Folder.READ_ONLY`, SSL/TLS port `993`, `Test Connection` latency check, 6-month initial `SentDate >= sinceDate` + HDFC sender search, and `uidValidity`/`UID > lastSyncedUid` incremental fetch with 30-day fallback) and `SyncCoordinator` enforcing idempotent deduplication and full user-edit protection.

**Acceptance criteria:**
- [x] `ImapClient` always opens folders with `Folder.READ_ONLY` and never mutates flags/labels/messages on the server.
- [x] `SyncCoordinator` persists `uidValidity`, `lastSyncedUid`, `lastSyncTimestampEpochMs`, and `lastParsedAlertTimestampEpochMs` even when 0 new alerts are found.
- [x] Re-syncing an existing `emailMessageId` or `referenceNo` NEVER overwrites `effectiveAmountPaise` (`isAmountEdited == true`), `category` (`isCategoryManuallySet == true`), `isExcludedFromSpend`, `note`, or `tagsCsv`.

**Verification:**
- [x] Tests pass: `.\gradlew.bat testDebugUnitTest --tests "com.rupeetrack.app.data.imap.SyncCoordinatorTest"`
- [x] Build succeeds: `.\gradlew.bat assembleDebug`
- [x] Manual check: Verify unit test covers all edit-protection flags on duplicate sync.

**Dependencies:** Task 2, Task 3, Task 4, Task 5, Task 6

**Files likely touched:**
- `app/src/main/java/com/rupeetrack/app/data/imap/ImapClient.kt`
- `app/src/main/java/com/rupeetrack/app/data/imap/SyncCoordinator.kt`
- `app/src/test/java/com/rupeetrack/app/data/imap/SyncCoordinatorTest.kt`

**Estimated scope:** M

---

## Task 8: Local 6-Month Demo Dataset Seeder

**Description:** Implement `DemoDataSeeder` to populate a realistic 6-month Indian HDFC dataset (UPI debits, Debit Card debits including a temporary auth, NEFT/UPI deposits, Weekly Balance snapshots, default Merchant Rules, and sample `#tag` notes) when the user selects `Continue with Demo Data`, plus clean wipe/switch support when connecting real IMAP later.

**Acceptance criteria:**
- [x] Seeds transactions spanning the current month and prior 5 months so Home, Trends (6-month bar chart), Activity, and Rules are immediately rich and interactive.
- [x] Includes uncategorized transactions (to exercise `+ Tag Rule`), credits, `#tag` notes, and a `BalanceSnapshot` reconciling cleanly with subsequent transactions.
- [x] Idempotent seeding (does not duplicate demo rows if invoked twice) and supports clean reset when switching to real IMAP.

**Verification:**
- [x] Tests pass: `.\gradlew.bat testDebugUnitTest --tests "com.rupeetrack.app.data.DemoDataSeederTest"`
- [x] Build succeeds: `.\gradlew.bat compileDebugKotlin`
- [x] Manual check: Verify seeded dataset produces non-zero values for all 6 months.

**Dependencies:** Task 3, Task 4, Task 5, Task 6

**Files likely touched:**
- `app/src/main/java/com/rupeetrack/app/data/DemoDataSeeder.kt`
- `app/src/test/java/com/rupeetrack/app/data/DemoDataSeederTest.kt`

**Estimated scope:** S

---

## Checkpoint: After Tasks 6–8
- [x] All unit tests pass (`HdfcEmailParserTest`, `BalanceReconcilerTest`, `MerchantRuleEngineTest`, `SyncCoordinatorTest`, `DemoDataSeederTest`)
- [x] `.\gradlew.bat assembleDebug` succeeds

---

## Task 9: Dual-Theme Design System (Kawaii Dark & Cream Studio) & App Shell

**Description:** Implement the **Kawaii Dark** ("Midnight Berry") and **Cream Studio** ("Warm Tactile") color tokens, typography (`tabular-nums` helper), shape tokens, persistent top app bar (`RupeeTrack`, `IMAP Synced • Local Only` / `Demo Mode` pill, theme toggle, manual Sync button), and floating pill bottom navigation bar (`Home`, `Trends`, `Activity`, `Rules`).

**Acceptance criteria:**
- [x] Exact hex tokens from `SPEC.md` Section 7.1 (Kawaii Dark) and Section 7.2 (Cream Studio) are wired into `RupeeTrackTheme` with instant runtime switching.
- [x] Shared currency formatter formats Indian `₹` figures with `fontFeatureSettings = "tnum"`.
- [x] Navigation graph wires all 5 routes (`ImapLogin`, `Home`, `Trends`, `Activity`, `Rules`) with floating pill bottom bar hidden on `ImapLogin`.

**Verification:**
- [x] Tests pass: `.\gradlew.bat testDebugUnitTest --tests "com.rupeetrack.app.ui.CurrencyFormatterTest"`
- [x] Build succeeds: `.\gradlew.bat assembleDebug`
- [x] Manual check: Verify theme toggle updates surface/accent tokens cleanly.

**Dependencies:** Task 1, Task 6

**Files likely touched:**
- `app/src/main/java/com/rupeetrack/app/ui/theme/RupeeTrackTheme.kt`
- `app/src/main/java/com/rupeetrack/app/ui/theme/CurrencyFormatter.kt`
- `app/src/main/java/com/rupeetrack/app/ui/components/AppChrome.kt`
- `app/src/main/java/com/rupeetrack/app/ui/navigation/RupeeTrackNavGraph.kt`

**Estimated scope:** M

---

## Task 10: Screen 1 — IMAP Login & First-Time Setup

**Description:** Build Screen 1 (`ImapLoginScreen` + `ImapLoginViewModel`) with provider chips (`Gmail`, `Outlook`, `Yahoo`, `Custom`), Email & App Password inputs (visibility toggle + 2-Step Verification helper), editable Server/Port/Folder (`INBOX`) with SSL/TLS badge, `Test Connection`, `Connect & Sync Alerts` (with progress indicator), privacy note, and `Continue with Demo Data`.

**Acceptance criteria:**
- [x] Selecting provider chips auto-fills host and port `993` while allowing `Custom` edits.
- [x] `Test Connection` runs `Folder.READ_ONLY` auth check and displays inline latency/status without saving credentials.
- [x] `Connect & Sync Alerts` saves encrypted credentials, runs initial 6-month sync, and navigates to `Home`; `Continue with Demo Data` seeds demo data and navigates to `Home`.

**Verification:**
- [x] Tests pass: `.\gradlew.bat testDebugUnitTest --tests "com.rupeetrack.app.ui.ImapLoginViewModelTest"`
- [x] Build succeeds: `.\gradlew.bat assembleDebug`
- [x] Manual check: Verify app launches on Screen 1 when unconfigured and routes to `Home` when configured or in Demo Mode.

**Dependencies:** Task 6, Task 7, Task 8, Task 9

**Files likely touched:**
- `app/src/main/java/com/rupeetrack/app/ui/screens/login/ImapLoginViewModel.kt`
- `app/src/main/java/com/rupeetrack/app/ui/screens/login/ImapLoginScreen.kt`
- `app/src/test/java/com/rupeetrack/app/ui/ImapLoginViewModelTest.kt`

**Estimated scope:** M

---

## Checkpoint: After Tasks 9–10
- [x] APK builds and launches into Screen 1
- [x] Theme toggle works on Screen 1 and Demo Data enters Home cleanly

---

## Task 11: Screen 2 — Home Dashboard & Edit Budget Cap Sheet

**Description:** Build Screen 2 (`HomeScreen` + `HomeViewModel`) featuring the Current Month Hero Card (month title, `% vs previous month` delta pill, `₹X left` / `₹X over`, Compose Canvas Donut Ring with center `Spent`, top 4 categories), 3 Bento Stat Tiles (`Budget Cap` tappable to edit, `Daily Avg`, `Alerts`), Latest 3 transactions (`See All` → Activity), and `Current Balance` card (`HDFC •• 6885`, `Last updated`, `Refresh`).

**Acceptance criteria:**
- [x] Monthly spend, top 4 categories, and `Daily Avg` exclude `CREDIT` (`Income`) and `isExcludedFromSpend == true` transactions, and use `effectiveAmountPaise`.
- [x] Tapping `Budget Cap` opens an Edit Budget Cap dialog/sheet that persists `monthlyBudgetPaise` and updates `₹X left` / `₹X over` immediately.
- [x] `Current Balance` displays `BalanceReconciler` output (`originalAmountPaise`) and `Refresh` triggers manual IMAP sync.

**Verification:**
- [x] Tests pass: `.\gradlew.bat testDebugUnitTest --tests "com.rupeetrack.app.ui.HomeViewModelTest"`
- [x] Build succeeds: `.\gradlew.bat assembleDebug`
- [x] Manual check: Verify donut ring, 3 bento tiles, and balance card in both Kawaii Dark and Cream Studio.

**Dependencies:** Task 4, Task 7, Task 9, Task 10

**Files likely touched:**
- `app/src/main/java/com/rupeetrack/app/ui/screens/home/HomeViewModel.kt`
- `app/src/main/java/com/rupeetrack/app/ui/screens/home/HomeScreen.kt`
- `app/src/main/java/com/rupeetrack/app/ui/components/SpendDonutChart.kt`
- `app/src/test/java/com/rupeetrack/app/ui/HomeViewModelTest.kt`

**Estimated scope:** M

---

## Task 12: Screen 3 — Trends & Interactive 6-Month Inspection

**Description:** Build Screen 3 (`TrendsScreen` + `TrendsViewModel`) with the 6-month vertical bar chart (`Tap a bar to inspect`), interactive month selection updating the `<Selected Month> Breakdown` card (`% vs prior month`, `Total ₹X`, donut chart, category list), `View <Selected Month> Transactions →` navigation into Activity pre-filtered to that month, `<Selected Month> Budget` progress card, and 3 stat tiles (`Daily Avg`, `Top Spend`, `UPI Share`).

**Acceptance criteria:**
- [x] Tapping any of the 6 month bars highlights that bar and updates breakdown, budget progress, `Daily Avg`, `Top Spend`, and `UPI Share` for the selected month.
- [x] `View <Selected Month> Transactions →` navigates directly to **Activity** with that month pre-selected.
- [x] Excludes `CREDIT` and `isExcludedFromSpend == true` transactions from all spend bars and metrics.

**Verification:**
- [x] Tests pass: `.\gradlew.bat testDebugUnitTest --tests "com.rupeetrack.app.ui.TrendsViewModelTest"`
- [x] Build succeeds: `.\gradlew.bat assembleDebug`
- [x] Manual check: Verify tapping past month bars updates all cards and navigates to filtered Activity.

**Dependencies:** Task 9, Task 11

**Files likely touched:**
- `app/src/main/java/com/rupeetrack/app/ui/screens/trends/TrendsViewModel.kt`
- `app/src/main/java/com/rupeetrack/app/ui/screens/trends/TrendsScreen.kt`
- `app/src/main/java/com/rupeetrack/app/ui/components/MonthlyBarChart.kt`
- `app/src/test/java/com/rupeetrack/app/ui/TrendsViewModelTest.kt`

**Estimated scope:** M

---

## Task 13: Screen 4 — Activity List, Live Search, Filters & Spend Summary Banner

**Description:** Build Screen 4 (`ActivityScreen`, `ActivityViewModel`, and pure-Kotlin `TransactionFilter`) with live search (`merchantName`, `vpa`, `referenceNo`, formatted amount, `note`, `#tags`), Month filter pill, quick filter chips (`All`, `Uncategorized (N)`, `UPI`, `Card`, `Credits`, categories), Filtered Spend Summary Banner (`Filtered Total Spend` + `N transactions` + clear button), and date-grouped sticky/section headers with daily net spend.

**Acceptance criteria:**
- [x] Search and filter chips filter live across `merchantName`, `vpa`, `referenceNo`, amount, `note`, and `#tags` (including tapping a `#tag` pill on a row).
- [x] Filtered Spend Summary Banner appears whenever a search, `#tag`, category, or month filter is active, summing `effectiveAmountPaise` of matching `DEBIT` transactions where `isExcludedFromSpend == false`.
- [x] Credits render with `+₹` in green/mint; excluded transactions render with muted/strikethrough styling; `Uncategorized` rows show `+ Tag Rule` button.

**Verification:**
- [x] Tests pass: `.\gradlew.bat testDebugUnitTest --tests "com.rupeetrack.app.domain.TransactionFilterTest"`
- [x] Build succeeds: `.\gradlew.bat assembleDebug`
- [x] Manual check: Verify Trends → Activity month pre-filter and `#tag` filtering.

**Dependencies:** Task 9, Task 12

**Files likely touched:**
- `app/src/main/java/com/rupeetrack/app/domain/filter/TransactionFilter.kt`
- `app/src/main/java/com/rupeetrack/app/ui/screens/activity/ActivityViewModel.kt`
- `app/src/main/java/com/rupeetrack/app/ui/screens/activity/ActivityScreen.kt`
- `app/src/test/java/com/rupeetrack/app/domain/TransactionFilterTest.kt`

**Estimated scope:** M

---

## Checkpoint: After Tasks 11–13
- [x] Home, Trends, and Activity screens compile and unit tests pass
- [x] `.\gradlew.bat assembleDebug` succeeds

---

## Task 14: Transaction Detail & Inline `+ Tag Rule` Bottom Sheets

**Description:** Implement the **Transaction Detail Bottom Sheet** (metadata, original vs edited amount with `Reset to Original`, `isCategoryManuallySet` category picker, `Exclude from monthly spend` switch, note & `#tag` editor with `#` insert button and tag extraction) and the **Inline `+ Tag Rule` Bottom Sheet** (pre-filled keyword, category chips, `Save Rule & Tag` applying retroactively).

**Acceptance criteria:**
- [x] Editing amount sets `isAmountEdited = true` and `effectiveAmountPaise` while preserving `originalAmountPaise` (displayed as `Original email: ₹X`) and `Reset to Original`.
- [x] Saving note extracts lowercase `#tag` tokens into `tagsCsv` for immediate Activity chip filtering.
- [x] `+ Tag Rule` creates an active `MerchantRuleEntity`, tags the originating transaction, and retroactively tags all matching non-manual transactions.

**Verification:**
- [x] Tests pass: `.\gradlew.bat testDebugUnitTest --tests "com.rupeetrack.app.ui.TransactionDetailViewModelTest"`
- [x] Build succeeds: `.\gradlew.bat assembleDebug`
- [x] Manual check: Verify sheet opens from both Home recent rows and Activity rows.

**Dependencies:** Task 5, Task 11, Task 13

**Files likely touched:**
- `app/src/main/java/com/rupeetrack/app/ui/components/TransactionDetailSheet.kt`
- `app/src/main/java/com/rupeetrack/app/ui/components/QuickTagRuleSheet.kt`
- `app/src/main/java/com/rupeetrack/app/domain/filter/TagExtractor.kt`
- `app/src/test/java/com/rupeetrack/app/ui/TransactionDetailViewModelTest.kt`

**Estimated scope:** M

---

## Task 15: Screen 5 — Merchant Rules & IMAP Sync Management

**Description:** Build Screen 5 (`RulesScreen` + `RulesViewModel`) with the IMAP Read-Only Sync Card (status badge `Connected` / `Demo Mode`, last parsed alert timestamp, sender address, alerts parsed this month, `Sync Email Alerts Now`, `Disconnect / Reconfigure IMAP` dialog with keep-data vs wipe-data choice) and Deterministic Merchant Rules section (`<N> Active` badge, `+ New Rule`, rule cards with match count & Active/Paused toggle, and New/Edit/Delete Rule sheet).

**Acceptance criteria:**
- [ ] Creating, editing, or toggling a rule ON retroactively updates non-manual transactions via `RuleRepository` and refreshes `"Matched N alerts this month"`.
- [ ] `Sync Email Alerts Now` runs manual IMAP sync (or shows clear prompt in Demo Mode) and updates last-sync/alert timestamps.
- [ ] `Disconnect / Reconfigure IMAP` clears Keystore credentials, optionally wipes local DB or keeps local data, and navigates back to `ImapLogin`.

**Verification:**
- [ ] Tests pass: `.\gradlew.bat testDebugUnitTest --tests "com.rupeetrack.app.ui.RulesViewModelTest"`
- [ ] Build succeeds: `.\gradlew.bat assembleDebug`
- [ ] Manual check: Verify full flow across all 5 screens in Kawaii Dark and Cream Studio.

**Dependencies:** Task 5, Task 6, Task 7, Task 9, Task 10

**Files likely touched:**
- `app/src/main/java/com/rupeetrack/app/ui/screens/rules/RulesViewModel.kt`
- `app/src/main/java/com/rupeetrack/app/ui/screens/rules/RulesScreen.kt`
- `app/src/main/java/com/rupeetrack/app/ui/components/RuleEditorSheet.kt`
- `app/src/test/java/com/rupeetrack/app/ui/RulesViewModelTest.kt`

**Estimated scope:** M

---

## Checkpoint: Complete (After Tasks 14–15)
- [ ] All unit tests pass: `.\gradlew.bat testDebugUnitTest`
- [ ] Debug APK builds cleanly: `.\gradlew.bat assembleDebug`
- [ ] All 6 verification & acceptance criteria in `SPEC.md` Section 9 are satisfied
- [ ] Ready for final review
