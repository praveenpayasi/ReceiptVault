package com.praveenpayasi.receiptvault.data

import com.praveenpayasi.receiptvault.data.local.createDatabase
import com.praveenpayasi.receiptvault.data.repository.KeyValueSettingsRepository
import com.praveenpayasi.receiptvault.data.repository.SettingsDefaults
import com.praveenpayasi.receiptvault.domain.money.Currency
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class KeyValueSettingsRepositoryTest {
    private val database = createDatabase(createTestDriver())
    private val defaults = SettingsDefaults(serverUrl = "http://127.0.0.1:8080", homeCurrency = Currency.INR)

    @Test
    fun settingsSurviveARestartAndTheDeviceIdIsStable() =
        runTest {
            val dispatcher = UnconfinedTestDispatcher(testScheduler)
            val first = KeyValueSettingsRepository(database, defaults, dispatcher)
            first.setHomeCurrency(Currency.EUR)
            first.setBiometricLockEnabled(true)

            val restarted = KeyValueSettingsRepository(database, defaults, dispatcher).settings.value

            assertEquals(Currency.EUR, restarted.homeCurrency)
            assertTrue(restarted.biometricLockEnabled)
            assertEquals(first.settings.value.deviceId, restarted.deviceId)
        }

    @Test
    fun serverUrlIsNormalizedOrRefused() =
        runTest {
            val settings = KeyValueSettingsRepository(database, defaults, UnconfinedTestDispatcher(testScheduler))

            assertTrue(settings.setServerUrl("  https://sync.example.com/  "))
            assertEquals("https://sync.example.com", settings.settings.value.serverUrl)

            assertFalse(settings.setServerUrl("ftp://example.com"))
            assertFalse(settings.setServerUrl("http://"))
            assertFalse(settings.setServerUrl("example.com"))
            assertEquals("https://sync.example.com", settings.settings.value.serverUrl)
        }
}
