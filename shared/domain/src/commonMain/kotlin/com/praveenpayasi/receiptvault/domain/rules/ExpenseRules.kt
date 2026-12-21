package com.praveenpayasi.receiptvault.domain.rules

import com.praveenpayasi.receiptvault.domain.model.Category
import com.praveenpayasi.receiptvault.domain.money.Currency
import com.praveenpayasi.receiptvault.domain.money.Money
import com.praveenpayasi.receiptvault.domain.money.MoneyParseError
import com.praveenpayasi.receiptvault.domain.money.MoneyParseResult
import com.praveenpayasi.receiptvault.domain.money.MoneyParser
import kotlinx.datetime.LocalDate

/** Raw values from the expense form, exactly as typed. */
data class ExpenseInput(
    val title: String,
    val amountText: String,
    val currency: Currency,
    val category: Category?,
    val spentOn: LocalDate,
    val note: String,
)

/** A form submission that passed every business rule. */
data class ValidatedExpense(
    val title: String,
    val amount: Money,
    val category: Category,
    val spentOn: LocalDate,
    val note: String?,
)

enum class ExpenseField { TITLE, AMOUNT, CATEGORY, DATE, NOTE }

sealed interface ExpenseError {
    val field: ExpenseField

    data object TitleRequired : ExpenseError {
        override val field = ExpenseField.TITLE
    }

    data object TitleTooLong : ExpenseError {
        override val field = ExpenseField.TITLE
    }

    data class AmountUnreadable(
        val reason: MoneyParseError,
    ) : ExpenseError {
        override val field = ExpenseField.AMOUNT
    }

    data object AmountNotPositive : ExpenseError {
        override val field = ExpenseField.AMOUNT
    }

    data object AmountTooLarge : ExpenseError {
        override val field = ExpenseField.AMOUNT
    }

    data object CategoryRequired : ExpenseError {
        override val field = ExpenseField.CATEGORY
    }

    data object DateInFuture : ExpenseError {
        override val field = ExpenseField.DATE
    }

    data object DateTooOld : ExpenseError {
        override val field = ExpenseField.DATE
    }

    data object NoteTooLong : ExpenseError {
        override val field = ExpenseField.NOTE
    }
}

sealed interface ExpenseValidation {
    data class Valid(
        val expense: ValidatedExpense,
    ) : ExpenseValidation

    data class Invalid(
        val errors: List<ExpenseError>,
    ) : ExpenseValidation
}

fun List<ExpenseError>.firstFor(field: ExpenseField): ExpenseError? = firstOrNull { it.field == field }

/** Business rules for an expense, used by the form on both platforms and by the sync server. */
object ExpenseRules {
    const val TITLE_MAX_LENGTH = 60
    const val NOTE_MAX_LENGTH = 280

    /** Per-expense ceiling in major units (₹1 crore / $10M) — catches fat-finger typos. */
    const val MAX_AMOUNT_MAJOR = 10_000_000L
    val EARLIEST_DATE = LocalDate(2000, 1, 1)

    fun validate(
        input: ExpenseInput,
        today: LocalDate,
    ): ExpenseValidation {
        val errors = mutableListOf<ExpenseError>()
        val amount =
            when (val parsed = MoneyParser.parse(input.amountText, input.currency)) {
                is MoneyParseResult.Success -> {
                    parsed.money
                }

                is MoneyParseResult.Failure -> {
                    errors += ExpenseError.AmountUnreadable(parsed.error)
                    null
                }
            }
        if (input.category == null) errors += ExpenseError.CategoryRequired
        errors +=
            contentViolations(
                title = input.title,
                amount = amount,
                spentOn = input.spentOn,
                note = input.note,
                latestAllowedDate = today,
            )
        if (errors.isNotEmpty()) return ExpenseValidation.Invalid(errors)

        return ExpenseValidation.Valid(
            ValidatedExpense(
                title = input.title.trim(),
                amount = requireNotNull(amount),
                category = requireNotNull(input.category),
                spentOn = input.spentOn,
                note = input.note.trim().ifEmpty { null },
            ),
        )
    }

    /**
     * Rules for already-typed content. [amount] is null when it could not be parsed (reported
     * separately). The server passes `today + 1 day` as [latestAllowedDate] to tolerate time zones.
     */
    fun contentViolations(
        title: String,
        amount: Money?,
        spentOn: LocalDate,
        note: String?,
        latestAllowedDate: LocalDate,
    ): List<ExpenseError> =
        buildList {
            val trimmedTitle = title.trim()
            when {
                trimmedTitle.isEmpty() -> add(ExpenseError.TitleRequired)
                trimmedTitle.length > TITLE_MAX_LENGTH -> add(ExpenseError.TitleTooLong)
            }
            if (amount != null) {
                when {
                    !amount.isPositive -> add(ExpenseError.AmountNotPositive)
                    amount > Money.ofMajor(MAX_AMOUNT_MAJOR, amount.currency) -> add(ExpenseError.AmountTooLarge)
                }
            }
            when {
                spentOn > latestAllowedDate -> add(ExpenseError.DateInFuture)
                spentOn < EARLIEST_DATE -> add(ExpenseError.DateTooOld)
            }
            if ((note?.trim()?.length ?: 0) > NOTE_MAX_LENGTH) add(ExpenseError.NoteTooLong)
        }
}
