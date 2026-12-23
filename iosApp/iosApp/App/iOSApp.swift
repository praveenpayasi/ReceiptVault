import SwiftUI
import Shared

@main
struct iOSApp: App {
    init() {
        // BGTaskScheduler handlers must be registered before launch finishes.
        BackgroundSyncTasks.shared.register()
        // Hand the native capability implementations to the shared Kotlin core.
        IosEntryPointsKt.startReceiptVault(
            scanner: VisionKitReceiptScanner(),
            biometrics: LocalAuthenticationBridge(),
            backgroundSync: BackgroundSyncTasks.shared
        )
    }

    var body: some Scene {
        WindowGroup {
            RootView()
        }
    }
}
