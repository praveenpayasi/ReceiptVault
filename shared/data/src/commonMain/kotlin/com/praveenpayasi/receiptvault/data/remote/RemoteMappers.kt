package com.praveenpayasi.receiptvault.data.remote

import com.praveenpayasi.receiptvault.domain.model.Category
import com.praveenpayasi.receiptvault.domain.model.ExpenseId
import com.praveenpayasi.receiptvault.domain.money.Currency
import com.praveenpayasi.receiptvault.domain.money.Money
import com.praveenpayasi.receiptvault.domain.sync.ExpenseSnapshot
import com.praveenpayasi.receiptvault.protocol.ExpenseDto
import kotlinx.datetime.LocalDate
import kotlinx.datetime.parseOrNull
import kotlin.time.Instant

/**
 * The server sent something this app version cannot represent, e.g. a category added in a later
 * release. Sync stops before applying it, so nothing is lost or rewritten until the app is updated.
 */
class UnsupportedRemoteDataException(
    message: String,
) : Exception(message)

internal fun ExpenseSnapshot.toDto(): ExpenseDto =
    ExpenseDto(
        id = id.value,
        title = title,
        amountMinor = amount.minorUnits,
        currency = amount.currency.code,
        category = category.name,
        spentOn = spentOn.toString(),
        note = note,
        deleted = isDeleted,
        updatedAtMillis = updatedAt.toEpochMilliseconds(),
        updatedBy = updatedBy,
    )

internal fun ExpenseDto.toSnapshot(): ExpenseSnapshot {
    val currency = Currency.fromCode(currency) ?: unsupported("currency", currency)
    val category = Category.fromName(category) ?: unsupported("category", category)
    val spentOn = LocalDate.parseOrNull(spentOn) ?: unsupported("date", spentOn)
    return ExpenseSnapshot(
        id = ExpenseId(id),
        title = title,
        amount = Money(amountMinor, currency),
        category = category,
        spentOn = spentOn,
        note = note,
        isDeleted = deleted,
        updatedAt = Instant.fromEpochMilliseconds(updatedAtMillis),
        updatedBy = updatedBy,
    )
}

private fun ExpenseDto.unsupported(
    field: String,
    value: String,
): Nothing = throw UnsupportedRemoteDataException("Expense $id has an unsupported $field '$value'")
