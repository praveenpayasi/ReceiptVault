package com.praveenpayasi.receiptvault.domain.platform

import kotlinx.coroutines.flow.StateFlow

/*
 * Ports for capabilities that are intentionally NOT shared: each platform implements them with
 * its own native API (see docs/adr/0003-native-capabilities-behind-ports.md).
 *
 *   ReceiptScanner          Android: ML Kit Document Scanner   iOS: VisionKit (PHPicker on Simulator)
 *   BiometricAuthenticator  Android: BiometricPrompt           iOS: LocalAuthentication
 *   BackgroundSyncScheduler Android: WorkManager               iOS: BGTaskScheduler
 */

sealed interface ReceiptScanResult {
    /** The image was stored in the receipt directory under [receiptFileName]. */
    data class Success(
        val receiptFileName: String,
    ) : ReceiptScanResult

    data object Cancelled : ReceiptScanResult

    data class Failure(
        val message: String,
    ) : ReceiptScanResult
}

interface ReceiptScanner {
    suspend fun scan(): ReceiptScanResult
}

data class BiometricCapability(
    val isAvailable: Boolean,
    /** Human readable method, e.g. "Face ID", "Fingerprint or screen lock". */
    val methodName: String,
    /** Why it cannot be used right now, e.g. "Biometry is locked out". */
    val unavailableReason: String? = null,
    /**
     * False when neither biometrics nor a device passcode is set up, so a lock could never be
     * opened. An unavailable but set-up device (sensor busy, lockout) is only a temporary problem.
     */
    val isSetUp: Boolean = isAvailable,
)

sealed interface AuthenticationResult {
    data object Success : AuthenticationResult

    data object Cancelled : AuthenticationResult

    data class Failure(
        val message: String,
    ) : AuthenticationResult
}

interface BiometricAuthenticator {
    fun capability(): BiometricCapability

    suspend fun authenticate(reason: String): AuthenticationResult
}

enum class BackgroundSyncState {
    ENABLED,
    DISABLED,
    UNAVAILABLE,
}

data class BackgroundSyncStatus(
    val state: BackgroundSyncState,
    /** Platform specific explanation, e.g. "WorkManager · every 15 min · needs network". */
    val detail: String,
) {
    companion object {
        val Off = BackgroundSyncStatus(BackgroundSyncState.DISABLED, "Off · syncs only while the app is open")
    }
}

interface BackgroundSyncScheduler {
    val status: StateFlow<BackgroundSyncStatus>

    fun setEnabled(enabled: Boolean)

    /** Ask the OS to run a sync as soon as connectivity allows, even if the app is closed. */
    fun requestSyncWhenOnline()
}
