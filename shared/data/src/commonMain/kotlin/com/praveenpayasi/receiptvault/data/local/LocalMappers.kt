package com.praveenpayasi.receiptvault.data.local

import com.praveenpayasi.receiptvault.data.local.db.Expense_base
import com.praveenpayasi.receiptvault.data.local.db.Sync_event
import com.praveenpayasi.receiptvault.data.local.db.Visible_expense
import com.praveenpayasi.receiptvault.domain.model.Expense
import com.praveenpayasi.receiptvault.domain.model.ExpenseId
import com.praveenpayasi.receiptvault.domain.model.SyncState
import com.praveenpayasi.receiptvault.domain.money.Money
import com.praveenpayasi.receiptvault.domain.sync.ExpenseSnapshot
import com.praveenpayasi.receiptvault.domain.sync.SyncEvent
import kotlin.time.Instant
import com.praveenpayasi.receiptvault.data.local.db.Expense as ExpenseEntity

internal fun Visible_expense.toDomain(): Expense =
    Expense(
        id = ExpenseId(id),
        title = title,
        amount = Money(amount_minor, currency),
        category = category,
        spentOn = spent_on,
        note = note,
        receiptFileName = receipt_file,
        createdAt = created_at,
        updatedAt = updated_at,
        syncState = if (pending_id != null) SyncState.PENDING else SyncState.SYNCED,
    )

internal fun ExpenseEntity.toSnapshot(): ExpenseSnapshot =
    ExpenseSnapshot(ExpenseId(id), title, Money(amount_minor, currency), category, spent_on, note, is_deleted, updated_at, updated_by)

internal fun Expense_base.toSnapshot(): ExpenseSnapshot =
    ExpenseSnapshot(ExpenseId(id), title, Money(amount_minor, currency), category, spent_on, note, is_deleted, updated_at, updated_by)

internal fun ExpenseSnapshot.toBase(version: Long): Expense_base =
    Expense_base(
        id = id.value,
        version = version,
        title = title,
        amount_minor = amount.minorUnits,
        currency = amount.currency,
        category = category,
        spent_on = spentOn,
        note = note,
        is_deleted = isDeleted,
        updated_at = updatedAt,
        updated_by = updatedBy,
    )

/** The full row for this snapshot; [receiptFile] and [createdAt] are local-only and never synced. */
internal fun ExpenseSnapshot.toEntity(
    serverVersion: Long?,
    localRev: Long,
    receiptFile: String?,
    createdAt: Instant,
): ExpenseEntity =
    ExpenseEntity(
        id = id.value,
        title = title,
        amount_minor = amount.minorUnits,
        currency = amount.currency,
        category = category,
        spent_on = spentOn,
        note = note,
        receipt_file = receiptFile,
        created_at = createdAt,
        updated_at = updatedAt,
        updated_by = updatedBy,
        is_deleted = isDeleted,
        server_version = serverVersion,
        local_rev = localRev,
    )

internal fun Sync_event.toDomain(): SyncEvent =
    SyncEvent(id = id, at = occurred_at, kind = kind, message = message, expenseId = expense_id?.let(::ExpenseId))
