package com.praveenpayasi.receiptvault.data.repository

import com.praveenpayasi.receiptvault.data.local.KeyValueStore
import com.praveenpayasi.receiptvault.data.local.db.ReceiptVaultDatabase
import com.praveenpayasi.receiptvault.domain.money.Currency
import com.praveenpayasi.receiptvault.domain.repository.AppSettings
import com.praveenpayasi.receiptvault.domain.repository.ServerUrl
import com.praveenpayasi.receiptvault.domain.repository.SettingsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlin.uuid.Uuid

data class SettingsDefaults(
    val serverUrl: String,
    val homeCurrency: Currency,
)

/** Settings persisted in the same SQLite database as the data they configure. */
class KeyValueSettingsRepository(
    database: ReceiptVaultDatabase,
    private val defaults: SettingsDefaults,
    private val ioDispatcher: CoroutineDispatcher,
) : SettingsRepository {
    private val store = KeyValueStore(database.keyValueQueries)
    private val state = MutableStateFlow(load())

    override val settings: StateFlow<AppSettings> = state.asStateFlow()

    override suspend fun setServerUrl(url: String): Boolean {
        val normalized = ServerUrl.normalize(url) ?: return false
        persist(KeyValueStore.SERVER_URL, normalized) { it.copy(serverUrl = normalized) }
        return true
    }

    override suspend fun setHomeCurrency(currency: Currency) =
        persist(KeyValueStore.HOME_CURRENCY, currency.code) { it.copy(homeCurrency = currency) }

    override suspend fun setBiometricLockEnabled(enabled: Boolean) =
        persist(KeyValueStore.BIOMETRIC_LOCK, enabled.toString()) {
            it.copy(biometricLockEnabled = enabled)
        }

    override suspend fun setBackgroundSyncEnabled(enabled: Boolean) =
        persist(KeyValueStore.BACKGROUND_SYNC, enabled.toString()) {
            it.copy(backgroundSyncEnabled = enabled)
        }

    private suspend fun persist(
        key: String,
        value: String,
        transform: (AppSettings) -> AppSettings,
    ) {
        withContext(ioDispatcher) { store.put(key, value) }
        state.update(transform)
    }

    // A handful of rows read once per process; the device id is created on first launch.
    private fun load(): AppSettings {
        val deviceId = store.get(KeyValueStore.DEVICE_ID) ?: Uuid.random().toString().also { store.put(KeyValueStore.DEVICE_ID, it) }
        return AppSettings(
            serverUrl = store.get(KeyValueStore.SERVER_URL) ?: defaults.serverUrl,
            homeCurrency = store.get(KeyValueStore.HOME_CURRENCY)?.let(Currency::fromCode) ?: defaults.homeCurrency,
            biometricLockEnabled = store.get(KeyValueStore.BIOMETRIC_LOCK)?.toBoolean() ?: false,
            backgroundSyncEnabled = store.get(KeyValueStore.BACKGROUND_SYNC)?.toBoolean() ?: true,
            deviceId = deviceId,
        )
    }
}
