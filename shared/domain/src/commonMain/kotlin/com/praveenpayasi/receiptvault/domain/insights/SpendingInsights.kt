package com.praveenpayasi.receiptvault.domain.insights

import com.praveenpayasi.receiptvault.domain.model.Category
import com.praveenpayasi.receiptvault.domain.model.Expense
import com.praveenpayasi.receiptvault.domain.money.Currency
import com.praveenpayasi.receiptvault.domain.money.Money
import com.praveenpayasi.receiptvault.domain.money.Percentages
import com.praveenpayasi.receiptvault.domain.money.sum
import com.praveenpayasi.receiptvault.domain.money.totalsByCurrency
import kotlinx.datetime.YearMonth

data class CategoryShare(
    val category: Category,
    val total: Money,
    val percent: Int,
)

data class MonthlySummary(
    val month: YearMonth,
    val homeCurrency: Currency,
    /** Total of expenses recorded in the home currency. */
    val total: Money,
    val expenseCount: Int,
    /**
     * Totals of foreign-currency expenses, kept separate on purpose: converting them would need
     * an exchange rate the offline app cannot know to be correct.
     */
    val otherCurrencyTotals: List<Money>,
    /** Home-currency spend per category, largest first; percents always sum to 100. */
    val categoryShares: List<CategoryShare>,
)

object SpendingInsights {
    fun summarize(
        month: YearMonth,
        expenses: List<Expense>,
        homeCurrency: Currency,
    ): MonthlySummary {
        val inMonth = expenses.filter { it.spentOn >= month.firstDay && it.spentOn <= month.lastDay }
        val (home, foreign) = inMonth.partition { it.amount.currency == homeCurrency }

        val byCategory =
            home
                .groupBy { it.category }
                .map { (category, items) -> category to items.map { it.amount }.sum(homeCurrency) }
                .sortedWith(compareByDescending<Pair<Category, Money>> { it.second.minorUnits }.thenBy { it.first.ordinal })
        val percents = Percentages.of(byCategory.map { it.second.minorUnits })

        return MonthlySummary(
            month = month,
            homeCurrency = homeCurrency,
            total = home.map { it.amount }.sum(homeCurrency),
            expenseCount = inMonth.size,
            otherCurrencyTotals = foreign.map { it.amount }.totalsByCurrency(),
            categoryShares =
                byCategory.mapIndexed { index, (category, total) ->
                    CategoryShare(category, total, percents[index])
                },
        )
    }
}
