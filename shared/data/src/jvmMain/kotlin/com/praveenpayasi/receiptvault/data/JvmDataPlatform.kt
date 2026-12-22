package com.praveenpayasi.receiptvault.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.praveenpayasi.receiptvault.data.di.DataPlatform
import com.praveenpayasi.receiptvault.data.local.db.ReceiptVaultDatabase
import io.ktor.client.engine.HttpClientEngine
import java.util.Properties

/** JVM host (tests and tooling). [databaseUrl] defaults to an in-memory database. */
fun jvmDataPlatform(
    httpEngine: HttpClientEngine,
    receiptsDirectory: String,
    databaseUrl: String = JdbcSqliteDriver.IN_MEMORY,
): DataPlatform =
    DataPlatform(
        sqlDriverFactory = { JdbcSqliteDriver(databaseUrl, Properties(), ReceiptVaultDatabase.Schema) },
        httpEngine = httpEngine,
        receiptsDirectory = receiptsDirectory,
    )
