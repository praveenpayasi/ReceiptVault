package com.praveenpayasi.receiptvault.ui

import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.praveenpayasi.receiptvault.data.iosDataPlatform
import com.praveenpayasi.receiptvault.domain.platform.BackgroundSyncScheduler
import com.praveenpayasi.receiptvault.domain.platform.BiometricAuthenticator
import com.praveenpayasi.receiptvault.domain.platform.ReceiptScanner
import com.praveenpayasi.receiptvault.domain.repository.SettingsRepository
import com.praveenpayasi.receiptvault.domain.repository.SyncRepository
import com.praveenpayasi.receiptvault.domain.sync.SyncReport
import com.praveenpayasi.receiptvault.domain.sync.SyncTrigger
import com.praveenpayasi.receiptvault.ui.app.AppSession
import com.praveenpayasi.receiptvault.ui.app.ReceiptVaultApp
import com.praveenpayasi.receiptvault.ui.di.initReceiptVault
import com.praveenpayasi.receiptvault.ui.navigation.SettingsHost
import com.praveenpayasi.receiptvault.ui.settings.SyncSettingsUiState
import com.praveenpayasi.receiptvault.ui.settings.SyncSettingsViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.dsl.module
import org.koin.mp.KoinPlatform
import platform.UIKit.UIViewController

/** Handle Swift keeps to stop an observation or cancel a running operation. */
class Cancellation internal constructor(
    private val job: Job,
) {
    fun cancel() = job.cancel()
}

/** Called once from the SwiftUI `App` initializer with the native capability implementations. */
fun startReceiptVault(
    scanner: ReceiptScannerBridge,
    biometrics: BiometricBridge,
    backgroundSync: BackgroundSyncBridge,
) {
    initReceiptVault(
        dataPlatform = iosDataPlatform(),
        platformModule =
            module {
                single<ReceiptScanner> { IosReceiptScanner(scanner, get()) }
                single<BiometricAuthenticator> { IosBiometricAuthenticator(biometrics) }
                single<BackgroundSyncScheduler> { IosBackgroundSyncScheduler(backgroundSync) }
            },
    )
    KoinPlatform.getKoin().get<AppSession>().start()
}

/** Called from SwiftUI's `scenePhase` when the app goes to the background. */
fun onAppBackgrounded() = KoinPlatform.getKoin().get<AppSession>().onAppBackgrounded()

/** Called from SwiftUI's `scenePhase` when the app is active again; returns true when it is now locked. */
fun onAppForegrounded(): Boolean {
    val session = KoinPlatform.getKoin().get<AppSession>()
    session.onAppForegrounded()
    return session.lock.value.isLocked
}

fun isAppLockEnabled(): Boolean =
    KoinPlatform
        .getKoin()
        .get<SettingsRepository>()
        .settings.value.biometricLockEnabled

/** The shared Compose Multiplatform UI. Settings is a native SwiftUI screen opened via [onOpenSettings]. */
@Suppress("ktlint:standard:function-naming") // Named like the UIViewController it creates, as in the KMP templates.
fun MainViewController(onOpenSettings: () -> Unit): UIViewController =
    ComposeUIViewController {
        ReceiptVaultApp(settingsHost = SettingsHost.External(onOpenSettings))
    }

/** Runs one sync from a `BGAppRefreshTask`; cancel the returned handle from the task's expiration handler. */
fun runBackgroundSync(onComplete: (SyncReport) -> Unit): Cancellation =
    Cancellation(
        MainScope().launch {
            onComplete(KoinPlatform.getKoin().get<SyncRepository>().syncNow(SyncTrigger.BACKGROUND))
        },
    )

/**
 * Owns a [SyncSettingsViewModel] for the SwiftUI screen: same ViewModel and state as Android's
 * native screen, with the lifecycle driven by the Swift `ObservableObject` that holds it.
 */
class SyncSettingsController : KoinComponent {
    private val store = ViewModelStore()
    private val viewModel: SyncSettingsViewModel =
        ViewModelProvider.create(store, viewModelFactory { initializer { get<SyncSettingsViewModel>() } })[SyncSettingsViewModel::class]

    val uiState: SyncSettingsUiState get() = viewModel.uiState.value

    fun observe(onChange: (SyncSettingsUiState) -> Unit): Cancellation =
        Cancellation(MainScope().launch { viewModel.uiState.collect { onChange(it) } })

    fun syncNow() = viewModel.syncNow()

    fun updateServerUrl(url: String) = viewModel.updateServerUrl(url)

    fun setHomeCurrency(code: String) = viewModel.setHomeCurrency(code)

    fun setBiometricLock(enabled: Boolean) = viewModel.setBiometricLock(enabled)

    fun setBackgroundSync(enabled: Boolean) = viewModel.setBackgroundSync(enabled)

    fun clearActivity() = viewModel.clearActivity()

    fun consumeMessage() = viewModel.consumeMessage()

    fun refresh() = viewModel.refresh()

    /** Clears the ViewModel (cancels its coroutines); call when the screen goes away. */
    fun dispose() = store.clear()
}
