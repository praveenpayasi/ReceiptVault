import SwiftUI
import Shared

private enum Destination: Hashable {
    case settings
}

/// Hybrid navigation: the shared Compose Multiplatform UI is the root of a native
/// `NavigationStack`, and the native SwiftUI Sync & Settings screen is pushed on top of it
/// (native back-swipe, large title, inset grouped form).
struct RootView: View {
    @Environment(\.scenePhase) private var scenePhase
    @State private var path: [Destination] = []
    @State private var wasInBackground = false

    var body: some View {
        NavigationStack(path: $path) {
            ComposeView(onOpenSettings: { path.append(.settings) })
                .ignoresSafeArea()
                .toolbar(.hidden, for: .navigationBar)
                .navigationDestination(for: Destination.self) { destination in
                    switch destination {
                    case .settings:
                        SyncSettingsView()
                    }
                }
        }
        .overlay {
            // Keeps the vault out of the app switcher snapshot while the app lock is on.
            if scenePhase != .active && IosEntryPointsKt.isAppLockEnabled() {
                PrivacyCover()
            }
        }
        .onChange(of: scenePhase) { phase in
            switch phase {
            case .background:
                wasInBackground = true
                IosEntryPointsKt.onAppBackgrounded()
            case .active where wasInBackground:
                wasInBackground = false
                // The lock screen lives in the Compose root, so native screens above it are popped.
                if IosEntryPointsKt.onAppForegrounded() {
                    path.removeAll()
                }
            default:
                // Brief interruptions (Face ID prompt, Control Center) are not "leaving the app".
                break
            }
        }
    }
}

private struct ComposeView: UIViewControllerRepresentable {
    let onOpenSettings: () -> Void

    func makeUIViewController(context: Context) -> UIViewController {
        IosEntryPointsKt.MainViewController(onOpenSettings: onOpenSettings)
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

private struct PrivacyCover: View {
    var body: some View {
        ZStack {
            Color("LaunchBackground").ignoresSafeArea()
            Image(systemName: "lock.fill")
                .font(.system(size: 48))
                .foregroundStyle(.white)
        }
    }
}
