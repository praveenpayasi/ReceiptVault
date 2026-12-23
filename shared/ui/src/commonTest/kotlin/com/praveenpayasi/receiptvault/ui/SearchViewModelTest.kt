package com.praveenpayasi.receiptvault.ui

import com.praveenpayasi.receiptvault.domain.model.Category
import com.praveenpayasi.receiptvault.domain.money.Currency
import com.praveenpayasi.receiptvault.domain.money.Money
import com.praveenpayasi.receiptvault.ui.search.DateRangeFilter
import com.praveenpayasi.receiptvault.ui.search.SearchViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest : ViewModelTestBase() {
    private val expenses = FakeExpenseRepository()

    @Test
    fun searchIsDebouncedAndCombinesFilters() =
        runTest {
            expenses.create(expense("Uber to airport", 900_00, Category.TRANSPORT, LocalDate(2026, 12, 2)), null)
            expenses.create(expense("Uber eats", 450_00, Category.FOOD, LocalDate(2026, 6, 1)), null)
            val vm = SearchViewModel(expenses, fixedToday)
            keepActive(vm.uiState)
            advanceTimeBy(1)
            val searchesBefore = expenses.queries.size

            vm.onQueryChange("u")
            vm.onQueryChange("ub")
            vm.onQueryChange("uber")
            advanceTimeBy(301)

            assertEquals(searchesBefore + 1, expenses.queries.size, "intermediate keystrokes are not searched")
            assertEquals(
                2,
                vm.uiState.value.results
                    ?.size,
            )

            vm.onRangeChange(DateRangeFilter.THIS_MONTH)
            assertEquals(
                listOf("Uber to airport"),
                vm.uiState.value.results
                    ?.map { it.title },
            )

            vm.onRangeChange(DateRangeFilter.ALL_TIME)
            vm.toggleCategory(Category.FOOD)
            assertEquals(
                listOf("Uber eats"),
                vm.uiState.value.results
                    ?.map { it.title },
            )
            assertEquals(listOf(Money(450_00, Currency.INR)), vm.uiState.value.totals)
        }
}
