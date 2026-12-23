import LocalAuthentication
import Shared

/// App lock with LocalAuthentication: Face ID / Touch ID / Optic ID, falling back to the device passcode.
final class LocalAuthenticationBridge: NSObject, BiometricBridge {
    func capability() -> BiometricCapability {
        let context = LAContext()
        var error: NSError?
        let available = context.canEvaluatePolicy(.deviceOwnerAuthentication, error: &error)
        let method: String
        switch context.biometryType {
        case .faceID: method = "Face ID"
        case .touchID: method = "Touch ID"
        case .opticID: method = "Optic ID"
        default: method = "Passcode"
        }
        // Without a passcode the lock could never be opened; other errors (e.g. lockout) pass.
        let passcodeMissing = error?.code == LAError.Code.passcodeNotSet.rawValue
        return BiometricCapability(
            isAvailable: available,
            methodName: method,
            unavailableReason: available ? nil : (error?.localizedDescription ?? "Set a device passcode to use the app lock"),
            isSetUp: available || !passcodeMissing
        )
    }

    func authenticate(reason: String, onResult: @escaping (AuthenticationResult) -> Void) {
        LAContext().evaluatePolicy(.deviceOwnerAuthentication, localizedReason: reason) { success, error in
            DispatchQueue.main.async {
                if success {
                    onResult(AuthenticationResultSuccess.shared)
                    return
                }
                switch (error as? LAError)?.code {
                case .userCancel, .appCancel, .systemCancel:
                    onResult(AuthenticationResultCancelled.shared)
                default:
                    onResult(AuthenticationResultFailure(message: error?.localizedDescription ?? "Authentication failed"))
                }
            }
        }
    }
}
