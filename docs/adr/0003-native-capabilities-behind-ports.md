# 3. Native capabilities stay native, behind small ports

## Context

Most of the app is shared, but some features only feel right with the platform's own API, and
the best APIs differ completely between Android and iOS.

## Decision

`domain` defines three ports and each app implements them natively:

| Port | Android | iOS |
| --- | --- | --- |
| `ReceiptScanner` | ML Kit Document Scanner (no camera permission) | VisionKit document camera, photo picker on the Simulator |
| `BiometricAuthenticator` | BiometricPrompt, Class 2 biometrics or device credential | LocalAuthentication, Face ID / Touch ID or passcode |
| `BackgroundSyncScheduler` | WorkManager periodic + catch-up work | BGTaskScheduler app refresh |

Swift cannot implement Kotlin `suspend` functions, so iOS implements small callback bridges
(`IosBridges.kt`) that the Kotlin side adapts to the ports. The Sync & Settings screen is also
native (Jetpack Compose on Android, SwiftUI on iOS) but both render the same shared
`SyncSettingsViewModel` state.

## Consequences

- Shared code never imports a platform API, so it is tested on the JVM in seconds.
- Each platform keeps its native UX (system scanner UI, Face ID sheet, OS scheduling rules).
- The three ports are the only seams a new platform would need to implement.
