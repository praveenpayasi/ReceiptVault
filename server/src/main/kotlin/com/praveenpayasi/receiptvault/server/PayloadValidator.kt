package com.praveenpayasi.receiptvault.server

import com.praveenpayasi.receiptvault.domain.model.Category
import com.praveenpayasi.receiptvault.domain.money.Currency
import com.praveenpayasi.receiptvault.domain.money.Money
import com.praveenpayasi.receiptvault.domain.rules.ExpenseError
import com.praveenpayasi.receiptvault.domain.rules.ExpenseRules
import com.praveenpayasi.receiptvault.protocol.ExpenseDto
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.parseOrNull
import kotlinx.datetime.plus

/** Validates incoming payloads with the same domain rules the apps use for the expense form. */
object PayloadValidator {
    private const val MAX_ID_LENGTH = 64

    fun violationOf(
        dto: ExpenseDto,
        today: LocalDate,
    ): String? {
        if (dto.id.isBlank() || dto.id.length > MAX_ID_LENGTH) return "Invalid id"
        if (dto.updatedBy.isBlank()) return "Missing updatedBy"
        val currency = Currency.fromCode(dto.currency) ?: return "Unsupported currency '${dto.currency}'"
        if (Category.fromName(dto.category) == null) return "Unknown category '${dto.category}'"
        val spentOn = LocalDate.parseOrNull(dto.spentOn) ?: return "Invalid date '${dto.spentOn}'"
        if (dto.deleted) return null

        val errors =
            ExpenseRules.contentViolations(
                title = dto.title,
                amount = Money(dto.amountMinor, currency),
                spentOn = spentOn,
                note = dto.note,
                // Clients in time zones ahead of the server may legitimately be a day ahead.
                latestAllowedDate = today.plus(DatePeriod(days = 1)),
            )
        return errors.firstOrNull()?.let(::describe)
    }

    private fun describe(error: ExpenseError): String =
        when (error) {
            ExpenseError.TitleRequired -> "Title is required"
            ExpenseError.TitleTooLong -> "Title is longer than ${ExpenseRules.TITLE_MAX_LENGTH} characters"
            ExpenseError.AmountNotPositive -> "Amount must be positive"
            ExpenseError.AmountTooLarge -> "Amount exceeds the per-expense limit"
            ExpenseError.DateInFuture -> "Date is in the future"
            ExpenseError.DateTooOld -> "Date is before ${ExpenseRules.EARLIEST_DATE}"
            ExpenseError.NoteTooLong -> "Note is longer than ${ExpenseRules.NOTE_MAX_LENGTH} characters"
            ExpenseError.CategoryRequired -> "Category is required"
            is ExpenseError.AmountUnreadable -> "Amount is unreadable"
        }
}
