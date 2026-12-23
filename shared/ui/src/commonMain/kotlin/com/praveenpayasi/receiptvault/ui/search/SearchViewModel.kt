package com.praveenpayasi.receiptvault.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.praveenpayasi.receiptvault.domain.model.Category
import com.praveenpayasi.receiptvault.domain.model.Expense
import com.praveenpayasi.receiptvault.domain.model.ExpenseQuery
import com.praveenpayasi.receiptvault.domain.money.Money
import com.praveenpayasi.receiptvault.domain.money.totalsByCurrency
import com.praveenpayasi.receiptvault.domain.repository.ExpenseRepository
import com.praveenpayasi.receiptvault.domain.time.TodayProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.yearMonth

enum class DateRangeFilter { THIS_MONTH, LAST_30_DAYS, THIS_YEAR, ALL_TIME }

data class SearchUiState(
    val query: String = "",
    val categories: Set<Category> = emptySet(),
    val range: DateRangeFilter = DateRangeFilter.ALL_TIME,
    /** Null until the first result set arrives. */
    val results: List<Expense>? = null,
    /** Result totals per currency (never converted). */
    val totals: List<Money> = emptyList(),
    val today: LocalDate,
) {
    val hasActiveFilters: Boolean get() = query.isNotBlank() || categories.isNotEmpty() || range != DateRangeFilter.ALL_TIME
}

class SearchViewModel(
    private val expenses: ExpenseRepository,
    private val todayProvider: TodayProvider,
) : ViewModel() {
    private val query = MutableStateFlow("")
    private val categories = MutableStateFlow(emptySet<Category>())
    private val range = MutableStateFlow(DateRangeFilter.ALL_TIME)

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    private val results =
        combine(
            // Typing is debounced; clearing the field applies instantly.
            query.debounce { if (it.isBlank()) 0L else DEBOUNCE_MILLIS }.map { it.trim() }.distinctUntilChanged(),
            categories,
            range,
        ) { text, selected, dateRange -> buildQuery(text, selected, dateRange) }
            .distinctUntilChanged()
            .flatMapLatest { expenses.search(it) }

    val uiState: StateFlow<SearchUiState> =
        combine(query, categories, range, results) { text, selected, dateRange, items ->
            SearchUiState(
                query = text,
                categories = selected,
                range = dateRange,
                results = items,
                totals = items.map { it.amount }.totalsByCurrency(),
                today = todayProvider.today(),
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState(today = todayProvider.today()))

    fun onQueryChange(value: String) {
        query.value = value
    }

    fun toggleCategory(category: Category) {
        categories.update { if (category in it) it - category else it + category }
    }

    fun onRangeChange(value: DateRangeFilter) {
        range.value = value
    }

    fun clearFilters() {
        query.value = ""
        categories.value = emptySet()
        range.value = DateRangeFilter.ALL_TIME
    }

    private fun buildQuery(
        text: String,
        selected: Set<Category>,
        dateRange: DateRangeFilter,
    ): ExpenseQuery {
        val today = todayProvider.today()
        val from =
            when (dateRange) {
                DateRangeFilter.THIS_MONTH -> today.yearMonth.firstDay
                DateRangeFilter.LAST_30_DAYS -> today.minus(DatePeriod(days = 29))
                DateRangeFilter.THIS_YEAR -> LocalDate(today.year, 1, 1)
                DateRangeFilter.ALL_TIME -> null
            }
        return ExpenseQuery(text = text, categories = selected, from = from, to = if (from == null) null else today)
    }

    private companion object {
        const val DEBOUNCE_MILLIS = 300L
    }
}
