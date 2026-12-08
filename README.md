# RupeeTrack

A 100% on-device personal finance tracker for Android built for tracking a single **HDFC Bank** account (`alerts@hdfcbank.bank.in`, with `alerts@hdfcbank.net` as a legacy fallback) over **read-only IMAP**—with zero cloud servers, zero telemetry, and zero manual transaction entry.

## Key Features

- **Zero-Cloud Local IMAP Sync:** Connects over IMAPS (`Folder.READ_ONLY`) using Jakarta Mail / Eclipse Angus Mail. Never marks messages read/unread, moves, labels, or deletes emails. Supports manual-only sync with a newest-first 6-month streaming backfill and incremental UID sync.
- **HDFC InstaAlert Parsing & Live Auto-Reconciled Balance:** Parses UPI debits, Debit Card debits, Deposit credits (creating balance snapshots), and Weekly Balance updates while ignoring unsuccessful payment alerts. Automatically reconciles local balance against authoritative bank snapshots.
- **Room v2 Local Database:** Non-destructive `MIGRATION_1_2` SQLite schema storing all amounts in integer paise (`Long`), with strict user-edit protection so re-syncs never overwrite edited amounts, manual categories, spend exclusions, notes, or `#tag`s.
- **Deterministic Merchant Rules & Custom Categories:** Create keyword-based merchant rules with instant retroactive tagging across existing non-manual transactions. Supports built-in categories plus optional custom category labels under `Others` (e.g., `Gym`, `Hostel`), `#tag` notes, and live filtered spend summaries.
- **Encrypted Credentials:** Stores IMAP host, port, folder, email, and App Password in Android Keystore via `EncryptedSharedPreferences` (Tink).
- **Material 3 Dual Themes & Custom Motion System:** Instant runtime switching between **Kawaii Dark** (*Midnight Berry*) and **Cream Studio** (*Warm Tactile*), paired with a restraint-first Compose motion layer (`RupeeTrackMotion.kt`) that honors system animator duration scale.

## Tech Stack

- **Language & UI:** Kotlin, Jetpack Compose (Material 3, Navigation Compose, Compose Foundation/Canvas charts)
- **Persistence:** Room 2.6 (`ksp`) with Kotlin Coroutines & `Flow`
- **IMAP & HTML Parsing:** Eclipse Angus Mail (`org.eclipse.angus:angus-mail:2.0.3`), Jsoup (`1.18.3`)
- **Security:** `androidx.security:security-crypto` (`EncryptedSharedPreferences` / Tink)
- **Build Target:** `minSdk = 26`, `targetSdk = 35`, `compileSdk = 35`, JDK 17

## Local Build & Release Instructions

### Prerequisites
- JDK 17
- Android SDK (API 35)

### Debug Tests & Build
```powershell
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug
```

### Signed Release Build
Release builds enable R8 minification (`isMinifyEnabled = true`) and resource shrinking (`isShrinkResources = true`). Signing reads from a gitignored `keystore.properties` file in the project root (falling back cleanly to unsigned if absent).

1. Generate a local release keystore (one-time):
   ```powershell
   keytool -genkeypair -v -keystore rupeetrack-release.jks -storetype PKCS12 -keyalg RSA -keysize 2048 -validity 10000 -alias rupeetrack
   ```
2. Create `keystore.properties` in the project root (both `*.jks` and `keystore.properties` are gitignored):
   ```properties
   storeFile=rupeetrack-release.jks
   storePassword=<your-store-password>
   keyAlias=rupeetrack
   keyPassword=<your-key-password>
   ```
3. Build the signed release APK:
   ```powershell
   .\gradlew.bat assembleRelease
   ```
   Output APK: `app/build/outputs/apk/release/app-release.apk`
