package com.praveenpayasi.receiptvault.domain.insights

import com.praveenpayasi.receiptvault.domain.model.Category
import com.praveenpayasi.receiptvault.domain.model.Expense
import com.praveenpayasi.receiptvault.domain.model.ExpenseId
import com.praveenpayasi.receiptvault.domain.model.SyncState
import com.praveenpayasi.receiptvault.domain.money.Currency
import com.praveenpayasi.receiptvault.domain.money.Money
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class SpendingInsightsTest {
    private fun expense(
        minor: Long,
        category: Category,
        day: LocalDate,
        currency: Currency = Currency.INR,
    ) = Expense(
        id = ExpenseId.generate(),
        title = "x",
        amount = Money(minor, currency),
        category = category,
        spentOn = day,
        note = null,
        receiptFileName = null,
        createdAt = Instant.fromEpochMilliseconds(0),
        updatedAt = Instant.fromEpochMilliseconds(0),
        syncState = SyncState.SYNCED,
    )

    @Test
    fun summarizesOnlyTheSelectedMonthAndKeepsForeignCurrenciesSeparate() {
        val expenses =
            listOf(
                expense(600_00, Category.FOOD, LocalDate(2026, 12, 1)),
                expense(300_00, Category.TRANSPORT, LocalDate(2026, 12, 31)),
                expense(100_00, Category.FOOD, LocalDate(2026, 12, 15)),
                expense(45_20, Category.TRAVEL, LocalDate(2026, 12, 10), Currency.USD),
                expense(999_00, Category.BILLS, LocalDate(2026, 11, 30)),
            )

        val summary = SpendingInsights.summarize(YearMonth(2026, 12), expenses, Currency.INR)

        assertEquals(Money(1_000_00, Currency.INR), summary.total)
        assertEquals(4, summary.expenseCount)
        assertEquals(listOf(Money(45_20, Currency.USD)), summary.otherCurrencyTotals)
        assertEquals(
            listOf(
                CategoryShare(Category.FOOD, Money(700_00, Currency.INR), 70),
                CategoryShare(Category.TRANSPORT, Money(300_00, Currency.INR), 30),
            ),
            summary.categoryShares,
        )
    }

    @Test
    fun emptyMonthProducesZeroTotals() {
        val summary = SpendingInsights.summarize(YearMonth(2026, 12), emptyList(), Currency.USD)

        assertEquals(Money.zero(Currency.USD), summary.total)
        assertEquals(emptyList(), summary.categoryShares)
    }
}
