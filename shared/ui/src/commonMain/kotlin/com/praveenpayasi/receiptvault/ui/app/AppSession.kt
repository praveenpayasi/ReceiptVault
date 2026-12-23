package com.praveenpayasi.receiptvault.ui.app

import com.praveenpayasi.receiptvault.domain.platform.AuthenticationResult
import com.praveenpayasi.receiptvault.domain.platform.BackgroundSyncScheduler
import com.praveenpayasi.receiptvault.domain.platform.BiometricAuthenticator
import com.praveenpayasi.receiptvault.domain.repository.SettingsRepository
import com.praveenpayasi.receiptvault.domain.repository.SyncRepository
import com.praveenpayasi.receiptvault.domain.sync.SyncTrigger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

data class AppLockState(
    val isLocked: Boolean,
    val methodName: String,
    val isAuthenticating: Boolean = false,
    val error: String? = null,
)

/**
 * Process-wide app state: the biometric lock and syncing when the app comes back.
 *
 * The platform hosts report foreground and background from app-level signals (ProcessLifecycleOwner
 * on Android, scenePhase on iOS) rather than from the Compose screen lifecycle, so native screens
 * outside Compose, like the SwiftUI settings, are covered by the lock too.
 */
class AppSession(
    private val settings: SettingsRepository,
    private val biometrics: BiometricAuthenticator,
    private val sync: SyncRepository,
    private val scheduler: BackgroundSyncScheduler,
    private val externalFlows: ExternalFlowTracker,
    private val clock: Clock,
    private val lockGracePeriod: Duration = 10.seconds,
) {
    private val lockState =
        MutableStateFlow(
            AppLockState(isLocked = settings.settings.value.biometricLockEnabled, methodName = biometrics.capability().methodName),
        )
    val lock: StateFlow<AppLockState> = lockState.asStateFlow()

    private var backgroundedAt: Instant? = null

    /** Called once per process, after dependency injection is ready. */
    fun start() {
        scheduler.setEnabled(settings.settings.value.backgroundSyncEnabled)
        sync.requestSync(SyncTrigger.APP_START)
    }

    fun onAppBackgrounded() {
        // Leaving for a scanner or the device-credential screen we opened ourselves is not "leaving".
        if (!externalFlows.isActive) backgroundedAt = clock.now()
    }

    fun onAppForegrounded() {
        sync.requestSync(SyncTrigger.FOREGROUND)
        val leftAt = backgroundedAt ?: return
        backgroundedAt = null
        if (settings.settings.value.biometricLockEnabled && clock.now() - leftAt >= lockGracePeriod) {
            lockState.update { it.copy(isLocked = true, error = null) }
        }
    }

    suspend fun unlock() {
        if (lockState.value.isAuthenticating) return
        val capability = biometrics.capability()
        if (!capability.isSetUp) {
            // Nothing is set up to authenticate with anymore (e.g. the screen lock was removed).
            // Locking the owner out of their own data would be worse, so the lock is switched off.
            settings.setBiometricLockEnabled(false)
            lockState.update { it.copy(isLocked = false, error = null) }
            return
        }
        if (!capability.isAvailable) {
            lockState.update { it.copy(error = capability.unavailableReason) }
            return
        }
        lockState.update { it.copy(isAuthenticating = true, error = null, methodName = capability.methodName) }
        try {
            val result = externalFlows.track { biometrics.authenticate("Unlock your receipts") }
            lockState.update {
                when (result) {
                    AuthenticationResult.Success -> it.copy(isLocked = false)
                    AuthenticationResult.Cancelled -> it
                    is AuthenticationResult.Failure -> it.copy(error = result.message)
                }
            }
        } finally {
            lockState.update { it.copy(isAuthenticating = false) }
        }
    }
}
