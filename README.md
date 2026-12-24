## ReceiptVault

**Welcome to ReceiptVault, an offline-first expense & receipt vault for Android and iOS, built with Kotlin Multiplatform and Compose Multiplatform.**

![Banner](docs/banner.png)

[![CI](https://github.com/praveenpayasi/ReceiptVault/actions/workflows/ci.yml/badge.svg)](https://github.com/praveenpayasi/ReceiptVault/actions/workflows/ci.yml)

## Major Highlights

- **Kotlin Multiplatform**: business rules, money math, database, sync engine and ViewModels are written once for Android and iOS
- **Compose Multiplatform** for the core screens: Dashboard, Add/Edit Expense and Search
- **Native where it matters**: Sync & Settings is **Jetpack Compose** on Android and **SwiftUI** on iOS, on the same shared ViewModel
- **Offline first** with a **single source of truth** (SQLDelight) and a **transactional outbox**
- **Sync with conflict resolution**: optimistic versions + **field-level three-way merge**
- **Ktor** client, plus a small **Ktor server** that shares the wire contract and the validation rules with the apps
- **Exact money math**: integer minor units, overflow checks, Indian lakh/crore formatting
- **Koin** for dependency injection and **Navigation 3** for navigation
- **Coroutines**, **Flow** and **StateFlow** for state management
- **Document scanner**: ML Kit on Android, VisionKit on iOS
- **App lock**: BiometricPrompt on Android, Face ID / passcode on iOS
- **Background sync**: WorkManager on Android, BGTaskScheduler on iOS
- **Unit, UI and end-to-end tests** with Maestro flows that run unchanged on Android and iOS
- **Kover** coverage, **ktlint** with Compose rules and **GitHub Actions** CI

## Architecture

```mermaid
flowchart TB
    subgraph android["androidApp (Android only)"]
        A1["MainActivity + Application"]
        A2["Sync & Settings<br/>Jetpack Compose"]
        A3["ML Kit scanner · BiometricPrompt · WorkManager"]
    end
    subgraph ios["iosApp (iOS only)"]
        I1["SwiftUI App + NavigationStack"]
        I2["Sync & Settings<br/>SwiftUI"]
        I3["VisionKit · LocalAuthentication · BGTaskScheduler"]
    end
    subgraph shared["Shared Kotlin Multiplatform"]
        UI["shared:ui<br/>Compose screens · ViewModels · Koin graph"]
        DATA["shared:data<br/>SQLDelight · outbox · SyncEngine · Ktor client"]
        DOMAIN["shared:domain<br/>Money · rules · ConflictResolver · ports"]
        PROTO["shared:protocol<br/>wire DTOs · SyncLedger"]
    end
    SERVER["server (Ktor, JVM)"]

    A1 --> UI
    A2 --> UI
    I1 --> UI
    I2 --> UI
    UI --> DATA --> DOMAIN
    DATA --> PROTO
    A3 -. implements ports .-> DOMAIN
    I3 -. implements ports .-> DOMAIN
    DATA <-->|"HTTP + JSON"| SERVER
    SERVER --> PROTO
    SERVER --> DOMAIN
```

The data flow inside the app is one direction only:

```
Screen ──event──▶ ViewModel ──▶ Repository ──▶ SQLite (expense + sync_outbox, one transaction)
  ▲                                                        │
  └──────── StateFlow ◀── Flow<List<Expense>> ◀────────────┘
                                   SyncEngine ◀──▶ Ktor ◀──▶ server
```

Decisions are written down as short ADRs:
[offline first with an outbox](docs/adr/0001-offline-first-with-an-outbox.md),
[three-way merge](docs/adr/0002-field-level-three-way-merge.md),
[native capabilities behind ports](docs/adr/0003-native-capabilities-behind-ports.md) and
[money in minor units](docs/adr/0004-money-in-minor-units.md).

## Shared vs native

| | Shared (KMP / CMP) | Native |
| --- | --- | --- |
| Business rules, money math, conflict resolution | ✅ `shared:domain` | |
| Database, outbox, sync engine, HTTP client | ✅ `shared:data` | |
| Dashboard, Add/Edit Expense, Search screens + ViewModels | ✅ `shared:ui` | |
| Sync & Settings ViewModel | ✅ `shared:ui` | |
| Sync & Settings screen | | Jetpack Compose / SwiftUI |
| Receipt scanner | | ML Kit Document Scanner / VisionKit |
| App lock | | BiometricPrompt / LocalAuthentication |
| Background sync | | WorkManager / BGTaskScheduler |

The native parts sit behind three small interfaces in `shared:domain` (`ReceiptScanner`,
`BiometricAuthenticator`, `BackgroundSyncScheduler`), so the shared code never touches a
platform API and stays testable on the JVM.

## Feature implemented:

- Dashboard
    - Monthly total, expense count and month switcher
    - Category breakdown whose percentages always add up to 100
    - Foreign-currency expenses shown as their own totals, never converted
    - Sync status chip: synced, pending, offline, error
- Add / Edit Expense
    - Amount parser for "1,23,456.50", "1.234,50", "₹ 99" with a live "Reads as" preview
    - Validation rules shared with the server
    - Receipt scan, date picker, delete with confirmation
- Search & Filter
    - Instant search using Flow operators
        - Debounce
        - DistinctUntilChanged
        - FlatMapLatest
        - Combine
    - Category chips, date ranges (month, 30 days, year, all time) and totals per currency
- Sync & Settings
    - Sync status, pending changes, "Sync now", activity log
    - Server URL, home currency, background sync and app lock switches
- Offline sync
    - Every write is local and queued in an outbox, then pushed and pulled in the background
    - Field-level three-way merge for edits made on two devices
    - Lost responses are retried without creating duplicates
    - A new or reset server is detected (server epoch) and everything is uploaded again
- App lock with a 10 second grace period, also covering the native SwiftUI screen
- Unit Test
    - kotlin.test + kotlinx-coroutines-test
    - Turbine https://github.com/cashapp/turbine
    - Compose UI tests (`runComposeUiTest`)
    - Ktor `MockEngine` and `testApplication`
    - Maestro https://maestro.dev for end-to-end flows on Android and iOS

## Dependency Use

- Compose Multiplatform for UI: one declarative UI for Android and iOS
- SQLDelight for Database: type-safe SQL that generates Kotlin for every platform
- Ktor for Networking: multiplatform HTTP client, and the server side of sync
- Koin for Dependency Injection: plain Kotlin DI that works in shared code
- Navigation 3 for navigation: back stack as state, multiplatform
- kotlinx-serialization, kotlinx-datetime and coroutines for JSON, dates and async work
- Coil 3 for Image Loading: shows the scanned receipts on both platforms
- Okio for files: stores the receipt images
- kotlin.test, Turbine, Compose UI test and Maestro for Testing
- Kover for coverage and ktlint with Compose rules for code style

## Dependency Used:

All versions live in [gradle/libs.versions.toml](gradle/libs.versions.toml).

- Toolchain
```
Kotlin 2.5.0 · Compose Multiplatform 1.13.0 · AGP 9.5.3 · Gradle 9.9.4 · JDK 21
compileSdk 37 · targetSdk 37 · minSdk 26 · iOS 16+
```

- UI (shared)
```
implementation("org.jetbrains.compose.material3:material3:1.13.0")
implementation("org.jetbrains.compose.components:components-resources:1.13.0")
implementation("org.jetbrains.androidx.navigation3:navigation3-ui:1.2.0")
implementation("org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
implementation("org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-navigation3:2.11.0")
implementation("io.coil-kt.coil3:coil-compose:3.7.0")
```

- Database
```
implementation("app.cash.sqldelight:runtime:2.4.1")
implementation("app.cash.sqldelight:coroutines-extensions:2.4.1")
implementation("app.cash.sqldelight:android-driver:2.4.1")   // Android
implementation("app.cash.sqldelight:native-driver:2.4.1")    // iOS
```

- Networking
```
implementation("io.ktor:ktor-client-core:3.6.3")
implementation("io.ktor:ktor-client-content-negotiation:3.6.3")
implementation("io.ktor:ktor-serialization-kotlinx-json:3.6.3")
implementation("io.ktor:ktor-client-okhttp:3.6.3")   // Android
implementation("io.ktor:ktor-client-darwin:3.6.3")   // iOS
```

- Dependency injection
```
implementation("io.insert-koin:koin-core:4.2.2")
implementation("io.insert-koin:koin-compose-viewmodel:4.2.2")
implementation("io.insert-koin:koin-android:4.2.2")
```

- KotlinX
```
implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
implementation("org.jetbrains.kotlinx:kotlinx-datetime:0.9.0")
implementation("com.squareup.okio:okio:3.18.2")
implementation("co.touchlab:kermit:2.2.1")
```

- Android only
```
implementation("com.google.android.gms:play-services-mlkit-document-scanner:16.0.0")
implementation("androidx.biometric:biometric:1.4.0")
implementation("androidx.work:work-runtime:2.12.0")
implementation("androidx.lifecycle:lifecycle-process:2.11.0")
implementation("androidx.core:core-splashscreen:1.2.0")
```

- Server
```
implementation("io.ktor:ktor-server-netty:3.6.3")
implementation("io.ktor:ktor-server-content-negotiation:3.6.3")
implementation("io.ktor:ktor-server-status-pages:3.6.3")
implementation("ch.qos.logback:logback-classic:1.6.10")
```

- Testing & quality
```
testImplementation(kotlin("test"))
testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
testImplementation("app.cash.turbine:turbine:1.2.1")
testImplementation("org.jetbrains.compose.ui:ui-test:1.13.0")
testImplementation("io.ktor:ktor-client-mock:3.6.3")
testImplementation("io.ktor:ktor-server-test-host:3.6.3")
testImplementation("com.squareup.okio:okio-fakefilesystem:3.18.2")
plugin("org.jetbrains.kotlinx.kover:0.9.11")
ktlint("io.github.ktlint.core:ktlint-cli:2.0.0") + ("io.nlopez.compose.rules:ktlint:0.7.0")
```

## Tests and coverage

| Suite | Where it runs | Tests |
| --- | --- | --- |
| Shared unit + ViewModel tests | JVM | 107 |
| Same shared tests | Android host (JVM with the Android library) | 96 |
| Same shared tests | iOS Simulator (Kotlin/Native) | 96 |
| Compose UI tests | JVM (`runComposeUiTest`) | 4 of the above |
| Maestro smoke flows | Android phone and iOS Simulator | 4 flows × 2 platforms |
| Cross-device conflict scenario | Android phone + iOS Simulator | 1 scenario |

Coverage from Kover (JVM + Android host tests, generated code excluded):

| Line | Method | Class | Branch |
| --- | --- | --- | --- |
| 85.0% | 81.6% | 85.2% | 54.5% |

Per module and per package numbers are in [docs/coverage.md](docs/coverage.md). Run
`./gradlew koverHtmlReport` and open `build/reports/kover/html/index.html`. Composables
such as navigation are mostly covered by the Maestro flows, which Kover cannot measure, and
Kover cannot measure Kotlin/Native code either. CI uploads the HTML report on every run.

## Run it locally

Requirements: JDK 21, Android Studio (Android SDK 37.2), Xcode 26 for iOS, and
[Maestro](https://maestro.dev) for the end-to-end flows.

1. Start the sync server (port 8080, data kept in `build/server-data`):
   ```
   ./gradlew :server:run
   ```
   It is a development server without authentication, so it listens on `127.0.0.1` only.
   Set `HOST=0.0.0.0` to reach it from a phone over Wi-Fi, and change the server URL in the app.
2. Android: `./gradlew :androidApp:installDebug`, then let the phone reach the Mac with
   `adb reverse tcp:8080 tcp:8080`.
3. iOS: open `iosApp/iosApp.xcodeproj` in Xcode and run on a Simulator. For a real iPhone set
   your `TEAM_ID` in `iosApp/Configuration/Config.xcconfig`.
4. Checks:
   ```
   ./gradlew ktlintCheck koverHtmlReport          # style + JVM/Android tests with coverage
   ./gradlew :shared:data:iosSimulatorArm64Test   # shared tests on the iOS Simulator
   scripts/run-e2e.sh <device-id> [app-id]        # Maestro smoke flows on one device
   scripts/e2e-conflict.sh <android-serial> <simulator-udid>   # offline conflict on two devices
   ```

The vault is excluded from OS backups (Android Auto Backup, iCloud): the sync server is the
backup, and copying the database would clone the device's sync identity.

## The Complete Project Folder Structure

```
├── shared
│   ├── domain                    // pure Kotlin, no platform APIs
│   │   ├── insights/SpendingInsights.kt
│   │   ├── model/Expense.kt
│   │   ├── money/Currency.kt, Money.kt, MoneyFormatter.kt, MoneyParser.kt, Percentages.kt
│   │   ├── platform/PlatformPorts.kt
│   │   ├── repository/ExpenseRepository.kt, ReceiptStore.kt, SettingsRepository.kt, SyncRepository.kt
│   │   ├── rules/ExpenseRules.kt
│   │   ├── sync/ConflictResolver.kt, ExpenseSnapshot.kt, SyncStatus.kt
│   │   └── time/TodayProvider.kt
│   ├── protocol                  // wire contract shared with the server
│   │   ├── SyncProtocol.kt
│   │   └── SyncLedger.kt
│   ├── data
│   │   ├── di/DataModule.kt
│   │   ├── local/Database.kt, KeyValueStore.kt, LocalMappers.kt
│   │   ├── receipts/OkioReceiptStore.kt
│   │   ├── remote/SyncApi.kt, RemoteMappers.kt
│   │   ├── repository/OfflineFirstExpenseRepository.kt, KeyValueSettingsRepository.kt
│   │   ├── sync/SyncEngine.kt
│   │   ├── sqldelight/Expense.sq, SyncOutbox.sq, VisibleExpense.sq, KeyValue.sq, SyncEvent.sq
│   │   └── androidMain/, iosMain/, jvmMain/   // SQLite driver, HTTP engine, folders
│   └── ui
│       ├── app/AppSession.kt, ExternalFlowTracker.kt, ReceiptVaultApp.kt
│       ├── components/AppIcons.kt, Components.kt
│       ├── dashboard/DashboardScreen.kt, DashboardViewModel.kt
│       ├── expense/ExpenseEditorScreen.kt, ExpenseEditorViewModel.kt
│       ├── search/SearchScreen.kt, SearchViewModel.kt
│       ├── settings/SyncSettingsViewModel.kt
│       ├── lock/LockScreen.kt
│       ├── navigation/AppNavigation.kt
│       ├── format/DisplayFormats.kt
│       ├── theme/Theme.kt, CategoryStyle.kt
│       ├── di/UiModule.kt
│       └── iosMain/IosBridges.kt, IosEntryPoints.kt
├── androidApp
│   ├── MainActivity.kt
│   ├── ReceiptVaultApplication.kt
│   ├── platform/MlKitReceiptScanner.kt, AndroidBiometricAuthenticator.kt, WorkManagerSyncScheduler.kt,
│   │            CurrentActivityTracker.kt, IntentSenderResultBridge.kt
│   └── settings/SyncSettingsScreen.kt
├── iosApp
│   ├── App/iOSApp.swift, RootView.swift
│   ├── Native/VisionKitReceiptScanner.swift, LocalAuthenticationBridge.swift, BackgroundSyncTasks.swift
│   └── Settings/SyncSettingsView.swift, SyncSettingsModel.swift
├── server
│   ├── Application.kt
│   ├── ExpenseStore.kt
│   └── PayloadValidator.kt
├── e2e/maestro                   // same flows for Android and iOS
├── scripts                       // run-e2e.sh, e2e-conflict.sh
└── docs/adr                      // architecture decisions
```

| | Dashboard | Add Expense | Search | Sync & Settings |
| --- | ----------- | ----------- | ----------- | ----------- |
| Android | ![Dashboard](docs/screenshots/android_dashboard.png) | ![AddExpense](docs/screenshots/android_add_expense.png) | ![Search](docs/screenshots/android_search.png) | ![Settings](docs/screenshots/android_settings.png) |
| iOS | ![Dashboard](docs/screenshots/ios_dashboard.png) | ![AddExpense](docs/screenshots/ios_add_expense.png) | ![Search](docs/screenshots/ios_search.png) | ![Settings](docs/screenshots/ios_settings.png) |

## 🚀 About Me
Hi there! My name is Praveen Payasi, I work as a Senior Consultant and like to expand my skill set in my spare time.

If you have any questions or want to connect, feel free to reach out to me on :

- [LinkedIn](https://www.linkedin.com/in/praveen-payasi-b9720590)
- [GitHub](https://github.com/praveenpayasi)
