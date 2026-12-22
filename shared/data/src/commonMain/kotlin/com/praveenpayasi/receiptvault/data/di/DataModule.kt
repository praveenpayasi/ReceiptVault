package com.praveenpayasi.receiptvault.data.di

import com.praveenpayasi.receiptvault.data.local.SqlDriverFactory
import com.praveenpayasi.receiptvault.data.local.createDatabase
import com.praveenpayasi.receiptvault.data.receipts.OkioReceiptStore
import com.praveenpayasi.receiptvault.data.remote.KtorSyncApi
import com.praveenpayasi.receiptvault.data.remote.SyncApi
import com.praveenpayasi.receiptvault.data.remote.createSyncHttpClient
import com.praveenpayasi.receiptvault.data.repository.KeyValueSettingsRepository
import com.praveenpayasi.receiptvault.data.repository.OfflineFirstExpenseRepository
import com.praveenpayasi.receiptvault.data.repository.SettingsDefaults
import com.praveenpayasi.receiptvault.data.sync.SyncEngine
import com.praveenpayasi.receiptvault.domain.money.Currency
import com.praveenpayasi.receiptvault.domain.repository.ExpenseRepository
import com.praveenpayasi.receiptvault.domain.repository.ReceiptStore
import com.praveenpayasi.receiptvault.domain.repository.SettingsRepository
import com.praveenpayasi.receiptvault.domain.repository.SyncRepository
import com.praveenpayasi.receiptvault.domain.time.TodayProvider
import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.todayIn
import okio.FileSystem
import okio.Path.Companion.toPath
import org.koin.core.module.Module
import org.koin.core.qualifier.named
import org.koin.dsl.bind
import org.koin.dsl.module
import kotlin.time.Clock

/** Default dev server: reachable from the iOS Simulator directly and from Android via `adb reverse tcp:8080 tcp:8080`. */
const val DEFAULT_SERVER_URL = "http://127.0.0.1:8080"

/** Everything the data layer needs from the host platform. */
class DataPlatform(
    val sqlDriverFactory: SqlDriverFactory,
    val httpEngine: HttpClientEngine,
    val receiptsDirectory: String,
    val defaultServerUrl: String = DEFAULT_SERVER_URL,
    /** ISO 4217 code of the device locale, used as the initial home currency when supported. */
    val localeCurrencyCode: String? = null,
)

val IoDispatcher = named("io")
val ApplicationScope = named("applicationScope")

fun dataModule(platform: DataPlatform): Module =
    module {
        single<Clock> { Clock.System }
        single<TodayProvider> {
            val clock = get<Clock>()
            TodayProvider { clock.todayIn(TimeZoneContext.System.currentTimeZone()) }
        }
        single<CoroutineDispatcher>(IoDispatcher) { Dispatchers.IO }
        single<CoroutineScope>(ApplicationScope) { CoroutineScope(SupervisorJob() + Dispatchers.Default) }

        single { createDatabase(platform.sqlDriverFactory.create()) }
        single<SettingsRepository> {
            KeyValueSettingsRepository(
                database = get(),
                defaults =
                    SettingsDefaults(
                        serverUrl = platform.defaultServerUrl,
                        homeCurrency = platform.localeCurrencyCode?.let(Currency::fromCode) ?: Currency.INR,
                    ),
                ioDispatcher = get(IoDispatcher),
            )
        }
        single<ReceiptStore> { OkioReceiptStore(platform.receiptsDirectory.toPath(), FileSystem.SYSTEM, get(IoDispatcher)) }
        single { createSyncHttpClient(platform.httpEngine) }
        single<SyncApi> {
            val settings = get<SettingsRepository>()
            KtorSyncApi(get()) { settings.settings.value.serverUrl }
        }
        single {
            SyncEngine(
                database = get(),
                api = get(),
                settings = get(),
                receipts = get(),
                backgroundScheduler = getOrNull(),
                clock = get(),
                ioDispatcher = get(IoDispatcher),
                scope = get(ApplicationScope),
            )
        } bind SyncRepository::class
        single<ExpenseRepository> {
            OfflineFirstExpenseRepository(
                database = get(),
                settings = get(),
                sync = get(),
                receipts = get(),
                clock = get(),
                ioDispatcher = get(IoDispatcher),
            )
        }
    }
