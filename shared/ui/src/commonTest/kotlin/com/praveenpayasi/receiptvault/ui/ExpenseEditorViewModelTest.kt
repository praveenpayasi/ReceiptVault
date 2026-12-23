package com.praveenpayasi.receiptvault.ui

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.praveenpayasi.receiptvault.domain.model.Category
import com.praveenpayasi.receiptvault.domain.model.ExpenseId
import com.praveenpayasi.receiptvault.domain.money.Currency
import com.praveenpayasi.receiptvault.domain.money.Money
import com.praveenpayasi.receiptvault.domain.platform.ReceiptScanResult
import com.praveenpayasi.receiptvault.domain.rules.ExpenseError
import com.praveenpayasi.receiptvault.domain.rules.ExpenseField
import com.praveenpayasi.receiptvault.ui.app.ExternalFlowTracker
import com.praveenpayasi.receiptvault.ui.expense.EditorMessage
import com.praveenpayasi.receiptvault.ui.expense.ExpenseEditorEvent
import com.praveenpayasi.receiptvault.ui.expense.ExpenseEditorViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ExpenseEditorViewModelTest : ViewModelTestBase() {
    private val expenses = FakeExpenseRepository()
    private val receipts = FakeReceiptStore()
    private val scanner = FakeReceiptScanner(receipts)

    private fun TestScope.editor(id: ExpenseId? = null) =
        ExpenseEditorViewModel(
            expenseId = id,
            expenses = expenses,
            receipts = receipts,
            scanner = scanner,
            externalFlows = ExternalFlowTracker(),
            todayProvider = fixedToday,
            cleanupScope = backgroundScope,
            settings = FakeSettingsRepository(),
        )

    /** An editor owned by a ViewModelStore, so tests can "leave the screen" with `store.clear()`. */
    private fun TestScope.editorIn(store: ViewModelStore): ExpenseEditorViewModel =
        ViewModelProvider.create(store, viewModelFactory { initializer { editor() } })[ExpenseEditorViewModel::class]

    @Test
    fun invalidFormShowsEveryErrorAndSavesNothing() =
        runTest {
            val vm = editor()

            vm.save()

            val errors = vm.uiState.value.errors
            assertEquals(ExpenseError.TitleRequired, vm.uiState.value.errorFor(ExpenseField.TITLE))
            assertEquals(ExpenseError.CategoryRequired, vm.uiState.value.errorFor(ExpenseField.CATEGORY))
            assertTrue(errors.any { it.field == ExpenseField.AMOUNT })
            assertEquals(emptyList(), expenses.items.value)

            // After the first failed attempt errors update live as the user fixes them.
            vm.onTitleChange("Chai")
            assertEquals(null, vm.uiState.value.errorFor(ExpenseField.TITLE))
        }

    @Test
    fun validFormIsSavedWithTheScannedReceiptAndClosesTheScreen() =
        runTest {
            val vm = editor()
            vm.onTitleChange("Chai & samosa")
            vm.onAmountChange("1,23,456.5")
            vm.onCategoryChange(Category.FOOD)
            vm.scanReceipt()
            assertEquals("₹1,23,456.50", vm.uiState.value.amountPreview)

            vm.save()

            assertEquals(ExpenseEditorEvent.Saved, vm.events.first())
            val saved = expenses.items.value.single()
            assertEquals(Money(1_23_456_50, Currency.INR), saved.amount)
            assertEquals("receipt-1.jpg", saved.receiptFileName)
            assertEquals(setOf("receipt-1.jpg"), receipts.files)
        }

    @Test
    fun scannedReceiptIsDeletedWhenTheUserLeavesWithoutSaving() =
        runTest {
            val store = ViewModelStore()
            val vm = editorIn(store)
            vm.scanReceipt()
            vm.scanReceipt() // rescanning discards the first image
            runCurrent()
            assertEquals(setOf("receipt-2.jpg"), receipts.files)

            store.clear()
            runCurrent()

            assertEquals(emptySet(), receipts.files)
        }

    @Test
    fun leavingRightAfterSaveKeepsTheSavedReceipt() =
        runTest {
            val store = ViewModelStore()
            val vm = editorIn(store)
            vm.onTitleChange("Dinner")
            vm.onAmountChange("800")
            vm.onCategoryChange(Category.FOOD)
            vm.scanReceipt()
            expenses.writeGate = CompletableDeferred()

            vm.save()
            store.clear() // back pressed while the write is still running
            expenses.writeGate?.complete(Unit)
            runCurrent()

            assertEquals(
                "receipt-1.jpg",
                expenses.items.value
                    .single()
                    .receiptFileName,
            )
            assertEquals(setOf("receipt-1.jpg"), receipts.files)
        }

    @Test
    fun scanFailureIsReportedWithoutLosingTheForm() =
        runTest {
            val vm = editor()
            vm.onTitleChange("Taxi")
            scanner.nextResult = { ReceiptScanResult.Failure("Camera unavailable") }

            vm.scanReceipt()

            assertEquals("Taxi", vm.uiState.value.title)
            assertFalse(vm.uiState.value.isScanning)
            assertEquals(EditorMessage.ScanFailed("Camera unavailable"), vm.uiState.value.message)
        }

    @Test
    fun editModeLoadsTheExistingExpense() =
        runTest {
            val existing = expenses.create(expense("Groceries", 1_250_75, Category.GROCERIES, LocalDate(2026, 12, 2)), null)

            val vm = editor(existing.id)

            val state = vm.uiState.value
            assertTrue(state.isEditing)
            assertTrue(state.canDelete)
            assertEquals("Groceries", state.title)
            assertEquals("1250.75", state.amountText)
            assertEquals(Category.GROCERIES, state.category)
            assertEquals(LocalDate(2026, 12, 2), state.spentOn)
        }

    @Test
    fun expenseDeletedByASyncWhileEditingCanNoLongerBeSavedOrDeleted() =
        runTest {
            val existing = expenses.create(expense("Groceries", 500_00), null)
            val vm = editor(existing.id)
            expenses.items.update { emptyList() }

            vm.save()

            assertEquals(EditorMessage.NotFound, vm.uiState.value.message)
            assertFalse(vm.uiState.value.canSave)
            assertFalse(vm.uiState.value.canDelete)
        }

    @Test
    fun failedDeleteIsReportedInsteadOfCrashing() =
        runTest {
            val existing = expenses.create(expense("Groceries", 500_00), null)
            val vm = editor(existing.id)
            expenses.writeFailure = IllegalStateException("disk full")

            vm.delete()

            assertEquals(EditorMessage.DeleteFailed, vm.uiState.value.message)
            assertTrue(vm.uiState.value.canDelete)
            assertEquals(1, expenses.items.value.size)
        }
}
