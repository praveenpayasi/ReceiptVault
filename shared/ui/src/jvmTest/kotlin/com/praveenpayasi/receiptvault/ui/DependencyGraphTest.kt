package com.praveenpayasi.receiptvault.ui

import com.praveenpayasi.receiptvault.data.di.ApplicationScope
import com.praveenpayasi.receiptvault.data.jvmDataPlatform
import com.praveenpayasi.receiptvault.domain.platform.BackgroundSyncScheduler
import com.praveenpayasi.receiptvault.domain.platform.BiometricAuthenticator
import com.praveenpayasi.receiptvault.domain.platform.ReceiptScanner
import com.praveenpayasi.receiptvault.ui.app.AppSession
import com.praveenpayasi.receiptvault.ui.dashboard.DashboardViewModel
import com.praveenpayasi.receiptvault.ui.di.initReceiptVault
import com.praveenpayasi.receiptvault.ui.expense.ExpenseEditorViewModel
import com.praveenpayasi.receiptvault.ui.search.SearchViewModel
import com.praveenpayasi.receiptvault.ui.settings.SyncSettingsViewModel
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.koin.core.context.stopKoin
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test

/** Starts the real production Koin graph (with fake native ports) and resolves every entry point. */
class DependencyGraphTest {
    private val appScope = CoroutineScope(SupervisorJob())

    @AfterTest
    fun tearDown() {
        stopKoin()
        appScope.cancel()
    }

    @Test
    fun everyScreenAndStartupDependencyResolves() {
        val receipts = FakeReceiptStore()
        val app =
            initReceiptVault(
                dataPlatform =
                    jvmDataPlatform(
                        httpEngine = MockEngine { respondError(HttpStatusCode.ServiceUnavailable) },
                        receiptsDirectory = Files.createTempDirectory("receipts").toString(),
                    ),
                platformModule =
                    module {
                        // Replaces the real application scope, so the sync engine's collector ends with the test.
                        single<CoroutineScope>(ApplicationScope) { appScope }
                        single<ReceiptScanner> { FakeReceiptScanner(receipts) }
                        single<BiometricAuthenticator> { FakeBiometricAuthenticator() }
                        single<BackgroundSyncScheduler> { FakeBackgroundScheduler() }
                    },
            )
        val koin = app.koin

        koin.get<AppSession>().start()
        koin.get<DashboardViewModel>()
        koin.get<SearchViewModel>()
        koin.get<SyncSettingsViewModel>()
        koin.get<ExpenseEditorViewModel> { parametersOf(null) }
        koin.get<ExpenseEditorViewModel> { parametersOf("0193f6a2-7d2e-7c40-9b1e-5f2a8c1d4e01") }
    }
}
