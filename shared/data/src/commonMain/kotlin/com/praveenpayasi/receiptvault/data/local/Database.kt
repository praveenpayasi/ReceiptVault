package com.praveenpayasi.receiptvault.data.local

import app.cash.sqldelight.ColumnAdapter
import app.cash.sqldelight.EnumColumnAdapter
import app.cash.sqldelight.db.SqlDriver
import com.praveenpayasi.receiptvault.data.local.db.Expense
import com.praveenpayasi.receiptvault.data.local.db.Expense_base
import com.praveenpayasi.receiptvault.data.local.db.ReceiptVaultDatabase
import com.praveenpayasi.receiptvault.data.local.db.Sync_event
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

const val DATABASE_NAME = "receiptvault.db"

/** Creates the platform SQLite driver (Android, iOS, JVM). */
fun interface SqlDriverFactory {
    fun create(): SqlDriver
}

fun createDatabase(driver: SqlDriver): ReceiptVaultDatabase =
    ReceiptVaultDatabase(
        driver = driver,
        expenseAdapter =
            Expense.Adapter(
                currencyAdapter = EnumColumnAdapter(),
                categoryAdapter = EnumColumnAdapter(),
                spent_onAdapter = LocalDateAdapter,
                created_atAdapter = InstantAdapter,
                updated_atAdapter = InstantAdapter,
            ),
        expense_baseAdapter =
            Expense_base.Adapter(
                currencyAdapter = EnumColumnAdapter(),
                categoryAdapter = EnumColumnAdapter(),
                spent_onAdapter = LocalDateAdapter,
                updated_atAdapter = InstantAdapter,
            ),
        sync_eventAdapter = Sync_event.Adapter(occurred_atAdapter = InstantAdapter, kindAdapter = EnumColumnAdapter()),
    )

// ISO dates sort the same way as text, so range queries on spent_on keep working.
private object LocalDateAdapter : ColumnAdapter<LocalDate, String> {
    override fun decode(databaseValue: String): LocalDate = LocalDate.parse(databaseValue)

    override fun encode(value: LocalDate): String = value.toString()
}

private object InstantAdapter : ColumnAdapter<Instant, Long> {
    override fun decode(databaseValue: Long): Instant = Instant.fromEpochMilliseconds(databaseValue)

    override fun encode(value: Instant): Long = value.toEpochMilliseconds()
}
