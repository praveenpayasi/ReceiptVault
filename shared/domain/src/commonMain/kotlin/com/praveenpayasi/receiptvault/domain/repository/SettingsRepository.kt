package com.praveenpayasi.receiptvault.domain.repository

import com.praveenpayasi.receiptvault.domain.money.Currency
import kotlinx.coroutines.flow.StateFlow

data class AppSettings(
    val serverUrl: String,
    val homeCurrency: Currency,
    val biometricLockEnabled: Boolean,
    val backgroundSyncEnabled: Boolean,
    /** Stable random id of this installation; used as the last-writer tie-breaker. */
    val deviceId: String,
)

interface SettingsRepository {
    val settings: StateFlow<AppSettings>

    /** Returns false (and keeps the old value) when [url] is not a valid http(s) URL. */
    suspend fun setServerUrl(url: String): Boolean

    suspend fun setHomeCurrency(currency: Currency)

    suspend fun setBiometricLockEnabled(enabled: Boolean)

    suspend fun setBackgroundSyncEnabled(enabled: Boolean)
}

object ServerUrl {
    /** Trims and validates a user-entered base URL; returns null when it is unusable. */
    fun normalize(input: String): String? {
        val url = input.trim().trimEnd('/')
        val scheme = url.substringBefore("://", missingDelimiterValue = "")
        if (scheme != "http" && scheme != "https") return null
        val host = url.substringAfter("://").substringBefore('/').substringBefore(':')
        if (host.isBlank() || host.any { it.isWhitespace() }) return null
        return url
    }
}
