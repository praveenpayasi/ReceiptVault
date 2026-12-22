package com.praveenpayasi.receiptvault.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.inMemoryDriver
import com.praveenpayasi.receiptvault.data.local.db.ReceiptVaultDatabase

actual fun createTestDriver(): SqlDriver = inMemoryDriver(ReceiptVaultDatabase.Schema)
