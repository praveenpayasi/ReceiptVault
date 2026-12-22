package com.praveenpayasi.receiptvault.data

import app.cash.sqldelight.db.SqlDriver

/** A fresh, empty, in-memory database with the production schema. */
expect fun createTestDriver(): SqlDriver
