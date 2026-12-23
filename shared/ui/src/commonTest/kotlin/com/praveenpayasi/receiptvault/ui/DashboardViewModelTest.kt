package com.praveenpayasi.receiptvault.ui

import com.praveenpayasi.receiptvault.domain.model.Category
import com.praveenpayasi.receiptvault.domain.money.Currency
import com.praveenpayasi.receiptvault.domain.money.Money
import com.praveenpayasi.receiptvault.domain.sync.SyncError
import com.praveenpayasi.receiptvault.domain.sync.SyncErrorKind
import com.praveenpayasi.receiptvault.ui.dashboard.DashboardViewModel
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DashboardViewModelTest : ViewModelTestBase() {
    private val expenses = FakeExpenseRepository()
    private val sync = FakeSyncRepository()
    private val settings = FakeSettingsRepository()

    @Test
    fun summarizesTheSelectedMonthAndStopsAtTheCurrentOne() =
        runTest {
            expenses.create(expense("Lunch", 600_00), null)
            expenses.create(expense("Cab", 400_00, Category.TRANSPORT), null)
            expenses.create(expense("Rent", 25_000_00, Category.BILLS, LocalDate(2026, 11, 1)), null)
            val vm = DashboardViewModel(expenses, settings, sync, fixedToday)
            keepActive(vm.uiState)

            assertEquals(
                Money(1_000_00, Currency.INR),
                vm.uiState.value.summary
                    ?.total,
            )
            assertFalse(vm.uiState.value.canShowNextMonth)

            vm.showNextMonth()
            assertEquals(YearMonth(2026, 12), vm.uiState.value.month)

            vm.showPreviousMonth()
            assertEquals(YearMonth(2026, 11), vm.uiState.value.month)
            assertEquals(
                Money(25_000_00, Currency.INR),
                vm.uiState.value.summary
                    ?.total,
            )
            assertTrue(vm.uiState.value.canShowNextMonth)
        }

    @Test
    fun badgeReflectsOfflinePendingChanges() =
        runTest {
            val vm = DashboardViewModel(expenses, settings, sync, fixedToday)
            keepActive(vm.uiState)

            sync.pendingChanges.value = 3
            sync.status.value = sync.status.value.copy(lastError = SyncError(SyncErrorKind.OFFLINE, "offline", NOW))

            assertEquals(3, vm.uiState.value.sync.pendingChanges)
            assertTrue(vm.uiState.value.sync.isOffline)
        }
}
