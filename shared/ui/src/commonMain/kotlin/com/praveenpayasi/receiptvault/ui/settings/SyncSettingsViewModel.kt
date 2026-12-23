package com.praveenpayasi.receiptvault.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.praveenpayasi.receiptvault.domain.money.Currency
import com.praveenpayasi.receiptvault.domain.platform.AuthenticationResult
import com.praveenpayasi.receiptvault.domain.platform.BackgroundSyncScheduler
import com.praveenpayasi.receiptvault.domain.platform.BackgroundSyncState
import com.praveenpayasi.receiptvault.domain.platform.BackgroundSyncStatus
import com.praveenpayasi.receiptvault.domain.platform.BiometricAuthenticator
import com.praveenpayasi.receiptvault.domain.repository.AppSettings
import com.praveenpayasi.receiptvault.domain.repository.SettingsRepository
import com.praveenpayasi.receiptvault.domain.repository.SyncRepository
import com.praveenpayasi.receiptvault.domain.sync.SyncErrorKind
import com.praveenpayasi.receiptvault.domain.sync.SyncEvent
import com.praveenpayasi.receiptvault.domain.sync.SyncEventKind
import com.praveenpayasi.receiptvault.domain.sync.SyncStatus
import com.praveenpayasi.receiptvault.domain.sync.SyncTrigger
import com.praveenpayasi.receiptvault.ui.app.ExternalFlowTracker
import com.praveenpayasi.receiptvault.ui.format.DisplayFormats
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

enum class StatusTone { OK, BUSY, WARNING, ERROR }

data class CurrencyOption(
    val code: String,
    val label: String,
)

data class ActivityItem(
    val id: Long,
    val message: String,
    val timeLabel: String,
    val tone: StatusTone,
)

/**
 * Display-ready state for the *native* Sync & Settings screens (Jetpack Compose on Android,
 * SwiftUI on iOS). Formatting lives here once, so both native UIs stay thin renderers.
 */
data class SyncSettingsUiState(
    val statusTitle: String = "",
    val statusDetail: String = "",
    val statusTone: StatusTone = StatusTone.OK,
    val isSyncing: Boolean = false,
    val pendingChanges: Int = 0,
    val serverUrl: String = "",
    val deviceId: String = "",
    val homeCurrencyCode: String = "",
    val currencyOptions: List<CurrencyOption> = Currency.entries.map { CurrencyOption(it.code, "${it.code} (${it.symbol})") },
    val biometricLockEnabled: Boolean = false,
    val biometricAvailable: Boolean = false,
    val biometricMethod: String = "",
    val biometricDetail: String? = null,
    val backgroundSyncEnabled: Boolean = false,
    val backgroundSyncAvailable: Boolean = true,
    val backgroundSyncDetail: String = "",
    val activity: List<ActivityItem> = emptyList(),
    val message: String? = null,
)

class SyncSettingsViewModel(
    private val sync: SyncRepository,
    private val settings: SettingsRepository,
    private val biometrics: BiometricAuthenticator,
    private val scheduler: BackgroundSyncScheduler,
    private val externalFlows: ExternalFlowTracker,
    private val clock: Clock,
) : ViewModel() {
    private val message = MutableStateFlow<String?>(null)
    private val refreshTick = MutableStateFlow(0)

    // Keeps "Last synced 2 min ago" honest while the screen is open.
    private val relativeTimeTicker =
        flow {
            while (true) {
                emit(Unit)
                delay(30.seconds)
            }
        }

    private val inputs =
        combine(sync.status, sync.pendingChanges, sync.events, settings.settings, scheduler.status, ::SettingsInputs)

    val uiState: StateFlow<SyncSettingsUiState> =
        combine(inputs, message, refreshTick, relativeTimeTicker) { current, transientMessage, _, _ ->
            render(current, transientMessage)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SyncSettingsUiState())

    /** Re-reads platform capabilities, e.g. after returning from system settings. */
    fun refresh() = refreshTick.update { it + 1 }

    fun syncNow() {
        viewModelScope.launch {
            val report = sync.syncNow(SyncTrigger.MANUAL)
            message.value = if (report.isSuccess) "Vault is up to date" else report.error?.message
        }
    }

    fun updateServerUrl(url: String) {
        viewModelScope.launch {
            if (settings.setServerUrl(url)) {
                message.value = "Server updated"
                sync.requestSync(SyncTrigger.SETTINGS_CHANGED)
            } else {
                message.value = "Enter a valid http(s) URL"
            }
        }
    }

    fun setHomeCurrency(code: String) {
        val currency = Currency.fromCode(code) ?: return
        viewModelScope.launch { settings.setHomeCurrency(currency) }
    }

    /**
     * Changing the app lock requires a successful authentication: you cannot lock yourself out by
     * enabling it without enrolled biometrics, and someone holding an unlocked phone cannot quietly
     * switch it off.
     */
    fun setBiometricLock(enabled: Boolean) {
        viewModelScope.launch {
            val reason = if (enabled) "Confirm to turn on the app lock" else "Confirm to turn off the app lock"
            when (val result = externalFlows.track { biometrics.authenticate(reason) }) {
                AuthenticationResult.Success -> {
                    settings.setBiometricLockEnabled(enabled)
                    message.value = if (enabled) "App lock turned on" else "App lock turned off"
                }

                AuthenticationResult.Cancelled -> {
                    Unit
                }

                is AuthenticationResult.Failure -> {
                    message.value = result.message
                }
            }
        }
    }

    fun setBackgroundSync(enabled: Boolean) {
        viewModelScope.launch {
            settings.setBackgroundSyncEnabled(enabled)
            scheduler.setEnabled(enabled)
        }
    }

    fun clearActivity() {
        viewModelScope.launch { sync.clearEvents() }
    }

    fun consumeMessage() {
        message.value = null
    }

    private data class SettingsInputs(
        val status: SyncStatus,
        val pending: Int,
        val events: List<SyncEvent>,
        val settings: AppSettings,
        val background: BackgroundSyncStatus,
    )

    private data class StatusLine(
        val title: String,
        val detail: String,
        val tone: StatusTone,
    )

    private fun render(
        snapshot: SettingsInputs,
        transientMessage: String?,
    ): SyncSettingsUiState {
        val now = clock.now()
        val statusLine = describeStatus(snapshot.status, snapshot.pending, now)
        val capability = biometrics.capability()
        return SyncSettingsUiState(
            statusTitle = statusLine.title,
            statusDetail = statusLine.detail,
            statusTone = statusLine.tone,
            isSyncing = snapshot.status.isSyncing,
            pendingChanges = snapshot.pending,
            serverUrl = snapshot.settings.serverUrl,
            deviceId = snapshot.settings.deviceId.take(8),
            homeCurrencyCode = snapshot.settings.homeCurrency.code,
            biometricLockEnabled = snapshot.settings.biometricLockEnabled,
            biometricAvailable = capability.isAvailable,
            biometricMethod = capability.methodName,
            biometricDetail = capability.unavailableReason,
            backgroundSyncEnabled = snapshot.settings.backgroundSyncEnabled,
            backgroundSyncAvailable = snapshot.background.state != BackgroundSyncState.UNAVAILABLE,
            backgroundSyncDetail = snapshot.background.detail,
            activity =
                snapshot.events.map { event ->
                    ActivityItem(
                        id = event.id,
                        message = event.message,
                        timeLabel = DisplayFormats.relative(event.at, now),
                        tone =
                            when (event.kind) {
                                SyncEventKind.SYNC_COMPLETED -> StatusTone.OK
                                SyncEventKind.CONFLICT_RESOLVED, SyncEventKind.SERVER_CHANGED -> StatusTone.WARNING
                                SyncEventKind.SYNC_FAILED, SyncEventKind.REJECTED_BY_SERVER -> StatusTone.ERROR
                            },
                    )
                },
            message = transientMessage,
        )
    }

    private fun describeStatus(
        status: SyncStatus,
        pending: Int,
        now: Instant,
    ): StatusLine {
        val pendingText = if (pending == 1) "1 change" else "$pending changes"
        val error = status.lastError
        val lastSyncedAt = status.lastSyncedAt
        return when {
            status.isSyncing -> {
                StatusLine("Syncing…", "Sending $pendingText and checking for updates", StatusTone.BUSY)
            }

            error?.kind == SyncErrorKind.OFFLINE -> {
                StatusLine(
                    "Offline",
                    "$pendingText saved on this device · retrying automatically",
                    StatusTone.WARNING,
                )
            }

            error?.kind == SyncErrorKind.INCOMPATIBLE -> {
                StatusLine("Update needed", error.message, StatusTone.ERROR)
            }

            error != null -> {
                StatusLine("Sync failed", error.message, StatusTone.ERROR)
            }

            pending > 0 -> {
                StatusLine("Changes pending", "$pendingText waiting to sync", StatusTone.WARNING)
            }

            lastSyncedAt != null -> {
                StatusLine("Up to date", "Last synced ${DisplayFormats.relative(lastSyncedAt, now)}", StatusTone.OK)
            }

            else -> {
                StatusLine("Not synced yet", "Tap Sync now to back up your vault", StatusTone.WARNING)
            }
        }
    }
}
