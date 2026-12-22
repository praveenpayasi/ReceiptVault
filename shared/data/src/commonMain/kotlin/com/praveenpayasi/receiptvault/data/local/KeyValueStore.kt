package com.praveenpayasi.receiptvault.data.local

import com.praveenpayasi.receiptvault.data.local.db.KeyValueQueries

/** Settings and sync bookkeeping stored as text in the `key_value` table. */
internal class KeyValueStore(
    private val queries: KeyValueQueries,
) {
    fun get(key: String): String? = queries.selectValue(key).executeAsOneOrNull()

    fun put(
        key: String,
        value: String,
    ) {
        queries.put(key, value)
    }

    companion object {
        const val DEVICE_ID = "device_id"
        const val SERVER_URL = "server_url"
        const val HOME_CURRENCY = "home_currency"
        const val BIOMETRIC_LOCK = "biometric_lock"
        const val BACKGROUND_SYNC = "background_sync"
        const val PULL_CURSOR = "sync_pull_cursor"
        const val LAST_SYNCED_AT = "sync_last_synced_at"
        const val SERVER_EPOCH = "sync_server_epoch"
    }
}
