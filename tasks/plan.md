# Implementation Plan: RupeeTrack

Source spec: `SPEC.md`

## Overview

RupeeTrack is a 100% on-device native Android personal finance tracker (Kotlin + Jetpack Compose, `minSdk = 26`, `targetSdk = 35`) built for a single HDFC Bank account (`alerts@hdfcbank.bank.in`, with `alerts@hdfcbank.net` as a legacy fallback). It connects over read-only IMAPS (`Folder.READ_ONLY`) only when manually triggered by the user, parses HDFC InstaAlert emails locally, maintains a live reconciled balance anchored to authoritative Deposit and Weekly Balance snapshots, applies deterministic merchant categorization rules retroactively and on sync, and renders all 5 screens in dual **Kawaii Dark** and **Cream Studio** themes.

## Architecture Decisions

1. **Single-module Android app with pure-Kotlin domain core:** Use a single `:app` module with clean package boundaries (`domain/`, `data/local/`, `data/imap/`, `data/prefs/`, `ui/theme/`, `ui/screens/`, `ui/components/`). Keep `HdfcEmailParser`, `BalanceReconciler`, `MerchantRuleEngine`, and `TransactionFilter` as pure-Kotlin components so all parsing, reconciliation, rule, and filter tests execute rapidly on the JVM via `.\gradlew.bat testDebugUnitTest` without needing an Android emulator.
2. **Integer paise (`Long`) for all monetary values:** Store `originalAmountPaise` (immutable bank truth used for real balance calculation) and `effectiveAmountPaise` + `isAmountEdited` (user-editable spend figure protected from IMAP sync overwrites).
3. **Local persistence & security stack:** Use Room (SQLite) + KSP with Kotlin Coroutines and `Flow` for reactive UI state, Jakarta/Angus Mail (`Folder.READ_ONLY`) + Jsoup for HTML normalization, and `EncryptedSharedPreferences` backed by Android Keystore for IMAP credentials.
4. **Dual-theme Compose design system:** Implement `KAWAII_DARK` and `CREAM_STUDIO` via custom `CompositionLocal` color, typography, and shape tokens layered onto Material 3, enforcing `fontFeatureSettings = "tnum"` (`tabular-nums`) on all `₹` currency amounts and percentage values.
5. **Offline-first Demo Mode:** Seed a realistic 6-month local Indian HDFC dataset when the user chooses `Continue with Demo Data` so all 5 screens, charts, search, and rule workflows can be verified without live IMAP credentials.
6. **Gradle Wrapper & Git hygiene:** Bundle `gradlew` / `gradlew.bat` in Task 1 (since no global `gradle` binary is installed on `PATH`), and update `.gitignore` for Android build outputs and `local.properties` while keeping `HDFC_example_mails/` ignored.

## Task List

### Phase 1: Foundation & HDFC Parser
- [x] Task 1: Gradle Android + Jetpack Compose Scaffold
- [x] Task 2: Domain Models & HDFC Email Parser (Templates A–E + 7 Fixture Unit Tests)

### Checkpoint: After Tasks 1–2
- [x] Gradle wrapper builds and unit tests run cleanly
- [x] All 7 HDFC email fixtures pass unit tests

### Phase 2: Local Persistence, Balance Engine, Rules & IMAP Sync
- [x] Task 3: Room Database Schema, Entities & DAOs
- [x] Task 4: Live Balance Calculator & Auto-Reconciliation Engine
- [x] Task 5: Deterministic Merchant Rule Engine & Retroactive Tagging

### Checkpoint: After Tasks 3–5
- [x] Balance math, reconciliation drift, and retroactive rule application verified by unit tests

- [x] Task 6: Encrypted IMAP Credential Store & User Preferences
- [x] Task 7: Read-Only IMAPS Client & Idempotent Manual Sync Coordinator
- [x] Task 8: Local 6-Month Demo Dataset Seeder

### Checkpoint: After Tasks 6–8
- [x] Credential storage, idempotent sync/edit-protection, and demo seeding verified

### Phase 3: Dual-Theme Design System & Entry Flow
- [x] Task 9: Dual-Theme Design System (Kawaii Dark & Cream Studio) & App Shell
- [x] Task 10: Screen 1 — IMAP Login & First-Time Setup

### Checkpoint: After Tasks 9–10
- [x] APK builds and launches into Screen 1 with working theme toggle and Demo Data entry

### Phase 4: Core Finance Screens & Final Verification
- [x] Task 11: Screen 2 — Home Dashboard & Edit Budget Cap Sheet
- [x] Task 12: Screen 3 — Trends & Interactive 6-Month Inspection
- [x] Task 13: Screen 4 — Activity List, Live Search, Filters & Spend Summary Banner

### Checkpoint: After Tasks 11–13
- [x] Home, Trends month-inspection, and Activity search/filter flows verified

- [x] Task 14: Transaction Detail & Inline `+ Tag Rule` Bottom Sheets
- [x] Task 15: Screen 5 — Merchant Rules & IMAP Sync Management

### Checkpoint: Complete (After Tasks 14–15)
- [x] All `SPEC.md` Section 9 acceptance criteria verified
- [x] `.\gradlew.bat testDebugUnitTest` and `.\gradlew.bat assembleDebug` pass cleanly

## Risks and Mitigations

| Risk | Impact | Mitigation |
|------|--------|------------|
| Java 25 installed locally vs AGP/Kotlin JVM compatibility | High | Resolved: `org.gradle.java.home` in `gradle.properties` is pointed to installed Adoptium JDK 17 (`C:/Program Files/Eclipse Adoptium/jdk-17.0.20.101-hotspot`). |
| `android-35` SDK platform not yet installed locally (only `android-34`, `android-37.0`, `android-37.2` present) | Med | Allow AGP/sdkmanager to install `android-35` during Task 1, or verify `compileSdk = 35` / `targetSdk = 35` availability early. |
| HDFC email HTML/plain-text formatting variations & Gmail threading | High | Normalize HTML via Jsoup, replace `\u00A0`, collapse whitespace, ignore promo banners/security footers, and unit-test against exact reproductions of all 7 fixtures in `./HDFC_example_mails/`. |
| Jakarta/Angus Mail `META-INF` packaging conflicts in Android APK | Med | Configure `packaging { resources { excludes += listOf("META-INF/NOTICE.md", "META-INF/LICENSE.md", "META-INF/LICENSE-notice.md") } }` in `app/build.gradle.kts`. |
| Accidental commit of personal bank PDFs or IMAP credentials | High | Keep `HDFC_example_mails/` in `.gitignore`, add `local.properties` and `.gradle/`/`build/` to `.gitignore`, and never hardcode credentials in tests. |

## Open Questions

- ~~Confirm package ID (`com.rupeetrack.app`) and whether `android-35` SDK platform may be downloaded automatically via Gradle/sdkmanager during Task 1.~~ — Approved: `com.rupeetrack.app` and automatic `android-35` SDK download via Gradle/sdkmanager.
- ~~Confirm JDK 17/21 availability~~ — Resolved: Adoptium JDK 17 (`C:\Program Files\Eclipse Adoptium\jdk-17.0.20.101-hotspot`) is installed and configured in `gradle.properties` (no JDK 21 was found; Android Studio's `jbr` is JDK 25).
