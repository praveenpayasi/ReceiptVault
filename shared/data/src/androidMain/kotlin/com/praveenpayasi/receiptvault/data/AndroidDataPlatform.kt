package com.praveenpayasi.receiptvault.data

import android.content.Context
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.praveenpayasi.receiptvault.data.di.DEFAULT_SERVER_URL
import com.praveenpayasi.receiptvault.data.di.DataPlatform
import com.praveenpayasi.receiptvault.data.local.DATABASE_NAME
import com.praveenpayasi.receiptvault.data.local.db.ReceiptVaultDatabase
import io.ktor.client.engine.okhttp.OkHttp
import java.io.File
import java.util.Locale

fun androidDataPlatform(
    context: Context,
    defaultServerUrl: String = DEFAULT_SERVER_URL,
): DataPlatform {
    val appContext = context.applicationContext
    return DataPlatform(
        sqlDriverFactory = { AndroidSqliteDriver(ReceiptVaultDatabase.Schema, appContext, DATABASE_NAME) },
        httpEngine = OkHttp.create(),
        receiptsDirectory = File(appContext.filesDir, "receipts").absolutePath,
        defaultServerUrl = defaultServerUrl,
        localeCurrencyCode =
            runCatching {
                java.util.Currency
                    .getInstance(Locale.getDefault())
                    .currencyCode
            }.getOrNull(),
    )
}
