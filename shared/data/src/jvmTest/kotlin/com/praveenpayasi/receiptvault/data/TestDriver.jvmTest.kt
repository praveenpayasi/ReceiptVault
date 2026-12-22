package com.praveenpayasi.receiptvault.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.praveenpayasi.receiptvault.data.local.db.ReceiptVaultDatabase
import java.util.Properties

actual fun createTestDriver(): SqlDriver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), ReceiptVaultDatabase.Schema)
