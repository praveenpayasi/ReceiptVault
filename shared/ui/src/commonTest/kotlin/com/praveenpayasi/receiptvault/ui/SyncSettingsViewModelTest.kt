package com.praveenpayasi.receiptvault.ui

import com.praveenpayasi.receiptvault.domain.platform.AuthenticationResult
import com.praveenpayasi.receiptvault.domain.sync.SyncError
import com.praveenpayasi.receiptvault.domain.sync.SyncErrorKind
import com.praveenpayasi.receiptvault.domain.sync.SyncTrigger
import com.praveenpayasi.receiptvault.ui.app.ExternalFlowTracker
import com.praveenpayasi.receiptvault.ui.settings.StatusTone
import com.praveenpayasi.receiptvault.ui.settings.SyncSettingsViewModel
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SyncSettingsViewModelTest : ViewModelTestBase() {
    private val sync = FakeSyncRepository()
    private val settings = FakeSettingsRepository()
    private val biometrics = FakeBiometricAuthenticator()
    private val scheduler = FakeBackgroundScheduler()

    private fun viewModel() = SyncSettingsViewModel(sync, settings, biometrics, scheduler, ExternalFlowTracker(), FakeClock())

    @Test
    fun appLockCanOnlyBeEnabledAfterASuccessfulAuthentication() =
        runTest {
            val vm = viewModel()
            keepActive(vm.uiState)

            biometrics.nextResult = AuthenticationResult.Failure("Face not recognized")
            vm.setBiometricLock(true)
            assertFalse(settings.settings.value.biometricLockEnabled)
            assertEquals("Face not recognized", vm.uiState.value.message)

            biometrics.nextResult = AuthenticationResult.Success
            vm.setBiometricLock(true)
            assertTrue(settings.settings.value.biometricLockEnabled)
            assertTrue(vm.uiState.value.biometricLockEnabled)
        }

    @Test
    fun describesOfflineStateAndDrivesTheScheduler() =
        runTest {
            val vm = viewModel()
            keepActive(vm.uiState)

            sync.pendingChanges.value = 2
            sync.status.value = sync.status.value.copy(lastError = SyncError(SyncErrorKind.OFFLINE, "offline", NOW))
            assertEquals("Offline", vm.uiState.value.statusTitle)
            assertEquals(StatusTone.WARNING, vm.uiState.value.statusTone)

            vm.setBackgroundSync(false)
            assertEquals(false, scheduler.enabled)
            assertFalse(settings.settings.value.backgroundSyncEnabled)
        }

    @Test
    fun newServerUrlIsSavedAndSyncedRightAway() =
        runTest {
            val vm = viewModel()
            keepActive(vm.uiState)

            vm.updateServerUrl("not a url")
            assertEquals("Enter a valid http(s) URL", vm.uiState.value.message)

            vm.updateServerUrl("https://sync.example.com/")
            assertEquals("https://sync.example.com", vm.uiState.value.serverUrl)
            assertEquals(listOf(SyncTrigger.SETTINGS_CHANGED), sync.requests)
        }
}
