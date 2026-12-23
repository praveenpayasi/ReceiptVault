import Combine
import Shared

/// Bridges the shared `SyncSettingsViewModel` (Kotlin `StateFlow`) into SwiftUI.
/// The Kotlin side delivers updates on the main thread; `dispose()` clears the ViewModel.
final class SyncSettingsModel: ObservableObject {
    @Published private(set) var state: SyncSettingsUiState

    private let controller = SyncSettingsController()
    private var observation: Cancellation?

    init() {
        state = controller.uiState
        observation = controller.observe { [weak self] newState in
            self?.state = newState
        }
    }

    deinit {
        observation?.cancel()
        controller.dispose()
    }

    func syncNow() { controller.syncNow() }
    func updateServerUrl(_ url: String) { controller.updateServerUrl(url: url) }
    func setHomeCurrency(_ code: String) { controller.setHomeCurrency(code: code) }
    func setBiometricLock(_ enabled: Bool) { controller.setBiometricLock(enabled: enabled) }
    func setBackgroundSync(_ enabled: Bool) { controller.setBackgroundSync(enabled: enabled) }
    func clearActivity() { controller.clearActivity() }
    func consumeMessage() { controller.consumeMessage() }
    func refresh() { controller.refresh() }
}
