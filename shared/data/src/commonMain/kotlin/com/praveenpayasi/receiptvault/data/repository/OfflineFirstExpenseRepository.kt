package com.praveenpayasi.receiptvault.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.praveenpayasi.receiptvault.data.local.db.ReceiptVaultDatabase
import com.praveenpayasi.receiptvault.data.local.db.Visible_expense
import com.praveenpayasi.receiptvault.data.local.toDomain
import com.praveenpayasi.receiptvault.data.local.toEntity
import com.praveenpayasi.receiptvault.domain.model.Expense
import com.praveenpayasi.receiptvault.domain.model.ExpenseId
import com.praveenpayasi.receiptvault.domain.model.ExpenseQuery
import com.praveenpayasi.receiptvault.domain.repository.ExpenseRepository
import com.praveenpayasi.receiptvault.domain.repository.ReceiptStore
import com.praveenpayasi.receiptvault.domain.repository.SettingsRepository
import com.praveenpayasi.receiptvault.domain.repository.SyncRepository
import com.praveenpayasi.receiptvault.domain.rules.ValidatedExpense
import com.praveenpayasi.receiptvault.domain.sync.ExpenseSnapshot
import com.praveenpayasi.receiptvault.domain.sync.SyncTrigger
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlin.time.Clock
import com.praveenpayasi.receiptvault.data.local.db.Expense as ExpenseEntity

/**
 * Offline-first repository: every write is one local SQLite transaction that updates the row
 * *and* enqueues it in the sync outbox, then nudges the sync engine. The UI never waits on the
 * network and never sees a half-written state.
 */
class OfflineFirstExpenseRepository(
    private val database: ReceiptVaultDatabase,
    private val settings: SettingsRepository,
    private val sync: SyncRepository,
    private val receipts: ReceiptStore,
    private val clock: Clock,
    private val ioDispatcher: CoroutineDispatcher,
) : ExpenseRepository {
    private val expenseQueries = database.expenseQueries
    private val outboxQueries = database.syncOutboxQueries
    private val visibleQueries = database.visibleExpenseQueries

    override fun observeExpense(id: ExpenseId): Flow<Expense?> =
        visibleQueries
            .selectVisibleById(id.value)
            .asFlow()
            .mapToOneOrNull(ioDispatcher)
            .map { it?.toDomain() }

    override fun observeBetween(
        from: LocalDate,
        to: LocalDate,
    ): Flow<List<Expense>> =
        visibleQueries
            .selectBetween(from, to)
            .asFlow()
            .mapToList(ioDispatcher)
            .map(::toDomain)

    override fun search(query: ExpenseQuery): Flow<List<Expense>> {
        val text = query.text.trim()
        return visibleQueries
            .search(
                text = text,
                pattern = "%${text.escapeLike()}%",
                categoryCount = query.categories.size.toLong(),
                categories = query.categories,
                from = query.from ?: MIN_DATE,
                to = query.to ?: MAX_DATE,
            ).asFlow()
            .mapToList(ioDispatcher)
            .map(::toDomain)
    }

    override suspend fun create(
        expense: ValidatedExpense,
        receiptFileName: String?,
    ): Expense {
        val id = ExpenseId.generate()
        withContext(ioDispatcher) {
            val now = clock.now()
            val snapshot =
                ExpenseSnapshot(
                    id = id,
                    title = expense.title,
                    amount = expense.amount,
                    category = expense.category,
                    spentOn = expense.spentOn,
                    note = expense.note,
                    isDeleted = false,
                    updatedAt = now,
                    updatedBy = settings.settings.value.deviceId,
                )
            database.transaction {
                expenseQueries
                    .insertOrReplace(snapshot.toEntity(serverVersion = null, localRev = 1, receiptFile = receiptFileName, createdAt = now))
                outboxQueries.enqueue(id.value, now.toEpochMilliseconds())
            }
        }
        sync.requestSync(SyncTrigger.LOCAL_CHANGE)
        return requireVisible(id)
    }

    override suspend fun update(
        id: ExpenseId,
        expense: ValidatedExpense,
        receiptFileName: String?,
    ): Expense {
        val replacedReceipt =
            withContext(ioDispatcher) {
                val now = clock.now()
                database.transactionWithResult {
                    val existing = findLive(id) ?: throw NoSuchElementException("Expense $id does not exist")
                    expenseQueries.updateContent(
                        title = expense.title,
                        amountMinor = expense.amount.minorUnits,
                        currency = expense.amount.currency,
                        category = expense.category,
                        spentOn = expense.spentOn,
                        note = expense.note,
                        receiptFile = receiptFileName,
                        updatedAt = now,
                        updatedBy = settings.settings.value.deviceId,
                        id = id.value,
                    )
                    outboxQueries.enqueue(id.value, now.toEpochMilliseconds())
                    existing.receipt_file?.takeIf { it != receiptFileName }
                }
            }
        replacedReceipt?.let { receipts.delete(it) }
        sync.requestSync(SyncTrigger.LOCAL_CHANGE)
        return requireVisible(id)
    }

    override suspend fun delete(id: ExpenseId) {
        withContext(ioDispatcher) {
            val now = clock.now()
            // Always a tombstone: the server may already have this expense even if we never heard
            // back (lost response), so the delete must be synced, not just dropped. The receipt file
            // stays until the tombstone is purged, because a conflict can still restore the expense.
            database.transaction {
                if (findLive(id) == null) return@transaction
                expenseQueries.markDeleted(updatedAt = now, updatedBy = settings.settings.value.deviceId, id = id.value)
                outboxQueries.enqueue(id.value, now.toEpochMilliseconds())
            }
        }
        sync.requestSync(SyncTrigger.LOCAL_CHANGE)
    }

    private fun findLive(id: ExpenseId): ExpenseEntity? =
        expenseQueries.selectById(id.value).executeAsOneOrNull()?.takeUnless { it.is_deleted }

    private suspend fun requireVisible(id: ExpenseId): Expense =
        withContext(ioDispatcher) {
            requireNotNull(visibleQueries.selectVisibleById(id.value).executeAsOneOrNull()).toDomain()
        }

    private fun toDomain(rows: List<Visible_expense>): List<Expense> = rows.map { it.toDomain() }

    private fun String.escapeLike(): String = replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    private companion object {
        val MIN_DATE = LocalDate(1, 1, 1)
        val MAX_DATE = LocalDate(9999, 12, 31)
    }
}
