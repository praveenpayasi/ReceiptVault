package com.praveenpayasi.receiptvault.ui.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.praveenpayasi.receiptvault.ui.lock.LockScreen
import com.praveenpayasi.receiptvault.ui.navigation.AppNavigation
import com.praveenpayasi.receiptvault.ui.navigation.SettingsHost
import com.praveenpayasi.receiptvault.ui.theme.ReceiptVaultTheme
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/** Root of the shared Compose Multiplatform UI, hosted by MainActivity (Android) and a UIViewController (iOS). */
@Composable
fun ReceiptVaultApp(
    settingsHost: SettingsHost,
    modifier: Modifier = Modifier,
    session: AppSession = koinInject(),
) {
    val lock by session.lock.collectAsStateWithLifecycle()
    // Tied to the composition: a configuration change cancels a running prompt instead of orphaning it.
    val scope = rememberCoroutineScope()

    ReceiptVaultTheme {
        Box(modifier.fillMaxSize()) {
            // Stays composed (navigation state survives) but is hidden from accessibility while locked.
            Box(if (lock.isLocked) Modifier.fillMaxSize().clearAndSetSemantics {} else Modifier.fillMaxSize()) {
                AppNavigation(settingsHost)
            }
            if (lock.isLocked) {
                LockScreen(state = lock, onUnlock = { scope.launch { session.unlock() } })
            }
        }
    }
}
