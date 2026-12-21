package com.praveenpayasi.receiptvault.domain.rules

import com.praveenpayasi.receiptvault.domain.model.Category
import com.praveenpayasi.receiptvault.domain.money.Currency
import com.praveenpayasi.receiptvault.domain.money.Money
import com.praveenpayasi.receiptvault.domain.money.MoneyParseError
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class ExpenseRulesTest {
    private val today = LocalDate(2026, 12, 20)

    private fun input(
        title: String = "  Chai & samosa  ",
        amount: String = "120.50",
        category: Category? = Category.FOOD,
        spentOn: LocalDate = today,
        note: String = "  ",
    ) = ExpenseInput(title, amount, Currency.INR, category, spentOn, note)

    @Test
    fun validInputIsTrimmedAndConvertedToMoney() {
        val result = ExpenseRules.validate(input(), today)

        val expense = assertIs<ExpenseValidation.Valid>(result).expense
        assertEquals("Chai & samosa", expense.title)
        assertEquals(Money(120_50, Currency.INR), expense.amount)
        assertEquals(null, expense.note)
    }

    @Test
    fun everyBrokenFieldIsReportedAtOnce() {
        val result =
            ExpenseRules.validate(
                input(title = " ", amount = "12.345", category = null, spentOn = LocalDate(2026, 12, 21), note = "x".repeat(281)),
                today,
            )

        val invalid = assertIs<ExpenseValidation.Invalid>(result)
        assertEquals(ExpenseError.TitleRequired, invalid.errors.firstFor(ExpenseField.TITLE))
        assertEquals(ExpenseError.AmountUnreadable(MoneyParseError.TOO_MANY_DECIMALS), invalid.errors.firstFor(ExpenseField.AMOUNT))
        assertEquals(ExpenseError.CategoryRequired, invalid.errors.firstFor(ExpenseField.CATEGORY))
        assertEquals(ExpenseError.DateInFuture, invalid.errors.firstFor(ExpenseField.DATE))
        assertEquals(ExpenseError.NoteTooLong, invalid.errors.firstFor(ExpenseField.NOTE))
    }

    @Test
    fun amountMustBePositiveAndBelowTheCeiling() {
        val zero = assertIs<ExpenseValidation.Invalid>(ExpenseRules.validate(input(amount = "0"), today))
        val huge = assertIs<ExpenseValidation.Invalid>(ExpenseRules.validate(input(amount = "10000000.01"), today))

        assertEquals(ExpenseError.AmountNotPositive, zero.errors.firstFor(ExpenseField.AMOUNT))
        assertEquals(ExpenseError.AmountTooLarge, huge.errors.firstFor(ExpenseField.AMOUNT))
        assertIs<ExpenseValidation.Valid>(ExpenseRules.validate(input(amount = "10000000"), today))
    }

    @Test
    fun serverToleratesOneDayOfTimeZoneSkew() {
        val violations =
            ExpenseRules.contentViolations(
                title = "Taxi",
                amount = Money(500_00, Currency.INR),
                spentOn = LocalDate(2026, 12, 21),
                note = null,
                latestAllowedDate = LocalDate(2026, 12, 21),
            )

        assertEquals(emptyList(), violations)
    }
}
