package com.praveenpayasi.receiptvault.ui.di

import com.praveenpayasi.receiptvault.data.di.ApplicationScope
import com.praveenpayasi.receiptvault.data.di.DataPlatform
import com.praveenpayasi.receiptvault.data.di.dataModule
import com.praveenpayasi.receiptvault.domain.model.ExpenseId
import com.praveenpayasi.receiptvault.ui.app.AppSession
import com.praveenpayasi.receiptvault.ui.app.ExternalFlowTracker
import com.praveenpayasi.receiptvault.ui.dashboard.DashboardViewModel
import com.praveenpayasi.receiptvault.ui.expense.ExpenseEditorViewModel
import com.praveenpayasi.receiptvault.ui.search.SearchViewModel
import com.praveenpayasi.receiptvault.ui.settings.SyncSettingsViewModel
import org.koin.core.KoinApplication
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val uiModule: Module =
    module {
        singleOf(::ExternalFlowTracker)
        // Explicit lambda: a constructor reference would also try to inject the defaulted grace period.
        single { AppSession(settings = get(), biometrics = get(), sync = get(), scheduler = get(), externalFlows = get(), clock = get()) }
        viewModelOf(::DashboardViewModel)
        viewModelOf(::SearchViewModel)
        viewModelOf(::SyncSettingsViewModel)
        viewModel { params ->
            ExpenseEditorViewModel(
                expenseId = params.getOrNull<String>()?.let(::ExpenseId),
                expenses = get(),
                receipts = get(),
                scanner = get(),
                externalFlows = get(),
                todayProvider = get(),
                cleanupScope = get(ApplicationScope),
                settings = get(),
            )
        }
    }

/**
 * Starts dependency injection for the whole app. [platformModule] provides the native port
 * implementations (ReceiptScanner, BiometricAuthenticator, BackgroundSyncScheduler).
 */
fun initReceiptVault(
    dataPlatform: DataPlatform,
    platformModule: Module,
    configure: KoinApplication.() -> Unit = {},
): KoinApplication =
    startKoin {
        configure()
        modules(dataModule(dataPlatform), uiModule, platformModule)
    }
