package com.praveenpayasi.receiptvault.android

import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.praveenpayasi.receiptvault.android.platform.IntentSenderResultBridge
import com.praveenpayasi.receiptvault.android.settings.SyncSettingsRoute
import com.praveenpayasi.receiptvault.domain.repository.SettingsRepository
import com.praveenpayasi.receiptvault.ui.app.ReceiptVaultApp
import com.praveenpayasi.receiptvault.ui.navigation.SettingsHost
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/** A FragmentActivity (via AppCompat) because BiometricPrompt requires one. */
class MainActivity : AppCompatActivity() {
    private val intentSenderResults: IntentSenderResultBridge by inject()
    private val settings: SettingsRepository by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        intentSenderResults.register(this)
        hideFromRecentsWhileLocked()
        setContent {
            ReceiptVaultApp(
                // The native Android settings screen is rendered inside the shared navigation.
                settingsHost = SettingsHost.InApp { onBack -> SyncSettingsRoute(onBack = onBack) },
                // Exposes Compose test tags as resource ids, so the same Maestro flows run on Android and iOS.
                modifier = Modifier.semantics { testTagsAsResourceId = true },
            )
        }
    }

    // With the app lock on, the Recents thumbnail must not show the vault either.
    private fun hideFromRecentsWhileLocked() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) {
                settings.settings
                    .map { it.biometricLockEnabled }
                    .distinctUntilChanged()
                    .collect { lockEnabled -> setRecentsScreenshotEnabled(!lockEnabled) }
            }
        }
    }
}
