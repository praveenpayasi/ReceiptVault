package com.praveenpayasi.receiptvault.domain.repository

import com.praveenpayasi.receiptvault.domain.model.Expense
import com.praveenpayasi.receiptvault.domain.model.ExpenseId
import com.praveenpayasi.receiptvault.domain.model.ExpenseQuery
import com.praveenpayasi.receiptvault.domain.rules.ValidatedExpense
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate

/**
 * Offline-first expense store. Reads are reactive streams from the local database (single
 * source of truth); writes commit locally first and are queued for sync — they never wait on
 * the network.
 */
interface ExpenseRepository {
    fun observeExpense(id: ExpenseId): Flow<Expense?>

    fun observeBetween(
        from: LocalDate,
        to: LocalDate,
    ): Flow<List<Expense>>

    fun search(query: ExpenseQuery): Flow<List<Expense>>

    suspend fun create(
        expense: ValidatedExpense,
        receiptFileName: String?,
    ): Expense

    /** Throws [NoSuchElementException] when the expense was deleted meanwhile (e.g. by a sync). */
    suspend fun update(
        id: ExpenseId,
        expense: ValidatedExpense,
        receiptFileName: String?,
    ): Expense

    /** Deleting an expense that is already gone is a no-op. */
    suspend fun delete(id: ExpenseId)
}
