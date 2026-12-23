package com.praveenpayasi.receiptvault.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.praveenpayasi.receiptvault.domain.insights.MonthlySummary
import com.praveenpayasi.receiptvault.domain.insights.SpendingInsights
import com.praveenpayasi.receiptvault.domain.model.Expense
import com.praveenpayasi.receiptvault.domain.repository.ExpenseRepository
import com.praveenpayasi.receiptvault.domain.repository.SettingsRepository
import com.praveenpayasi.receiptvault.domain.repository.SyncRepository
import com.praveenpayasi.receiptvault.domain.sync.SyncErrorKind
import com.praveenpayasi.receiptvault.domain.sync.SyncTrigger
import com.praveenpayasi.receiptvault.domain.time.TodayProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.datetime.minusMonth
import kotlinx.datetime.plusMonth
import kotlinx.datetime.yearMonth

/** Compact sync indicator shown on the dashboard. */
data class SyncBadge(
    val isSyncing: Boolean = false,
    val pendingChanges: Int = 0,
    val isOffline: Boolean = false,
    val hasError: Boolean = false,
)

data class DashboardUiState(
    val month: YearMonth,
    val today: LocalDate,
    val canShowNextMonth: Boolean = false,
    val summary: MonthlySummary? = null,
    val expenses: List<Expense> = emptyList(),
    val sync: SyncBadge = SyncBadge(),
    val isLoading: Boolean = true,
)

class DashboardViewModel(
    expenses: ExpenseRepository,
    settings: SettingsRepository,
    private val sync: SyncRepository,
    private val todayProvider: TodayProvider,
) : ViewModel() {
    private val selectedMonth = MutableStateFlow(todayProvider.today().yearMonth)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val monthExpenses =
        selectedMonth.flatMapLatest { month ->
            expenses.observeBetween(month.firstDay, month.lastDay).map { month to it }
        }

    val uiState: StateFlow<DashboardUiState> =
        combine(monthExpenses, settings.settings, sync.status, sync.pendingChanges) { (month, items), appSettings, status, pending ->
            val today = todayProvider.today()
            DashboardUiState(
                month = month,
                today = today,
                canShowNextMonth = month < today.yearMonth,
                summary = SpendingInsights.summarize(month, items, appSettings.homeCurrency),
                expenses = items,
                sync =
                    SyncBadge(
                        isSyncing = status.isSyncing,
                        pendingChanges = pending,
                        isOffline = status.lastError?.kind == SyncErrorKind.OFFLINE,
                        hasError = status.lastError != null,
                    ),
                isLoading = false,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DashboardUiState(month = selectedMonth.value, today = todayProvider.today()),
        )

    fun showPreviousMonth() {
        selectedMonth.update { it.minusMonth() }
    }

    fun showNextMonth() {
        val current = todayProvider.today().yearMonth
        selectedMonth.update { if (it < current) it.plusMonth() else it }
    }

    fun syncNow() {
        viewModelScope.launch { sync.syncNow(SyncTrigger.MANUAL) }
    }
}
