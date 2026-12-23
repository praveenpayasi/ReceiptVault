package com.praveenpayasi.receiptvault.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.praveenpayasi.receiptvault.domain.insights.SpendingInsights
import com.praveenpayasi.receiptvault.domain.model.Category
import com.praveenpayasi.receiptvault.domain.model.Expense
import com.praveenpayasi.receiptvault.domain.model.ExpenseId
import com.praveenpayasi.receiptvault.domain.model.SyncState
import com.praveenpayasi.receiptvault.domain.money.Currency
import com.praveenpayasi.receiptvault.domain.money.Money
import com.praveenpayasi.receiptvault.domain.money.MoneyParseError
import com.praveenpayasi.receiptvault.domain.rules.ExpenseError
import com.praveenpayasi.receiptvault.ui.app.AppLockState
import com.praveenpayasi.receiptvault.ui.dashboard.DashboardScreen
import com.praveenpayasi.receiptvault.ui.dashboard.DashboardUiState
import com.praveenpayasi.receiptvault.ui.dashboard.SyncBadge
import com.praveenpayasi.receiptvault.ui.expense.EditorActions
import com.praveenpayasi.receiptvault.ui.expense.ExpenseEditorScreen
import com.praveenpayasi.receiptvault.ui.expense.ExpenseEditorUiState
import com.praveenpayasi.receiptvault.ui.lock.LockScreen
import com.praveenpayasi.receiptvault.ui.search.SearchScreen
import com.praveenpayasi.receiptvault.ui.search.SearchUiState
import com.praveenpayasi.receiptvault.ui.theme.ReceiptVaultTheme
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ScreensUiTest {
    private fun expense(
        title: String,
        amountMinor: Long,
        category: Category,
        state: SyncState,
        currency: Currency = Currency.INR,
    ) = Expense(ExpenseId(title), title, Money(amountMinor, currency), category, LocalDate(2026, 12, 18), null, null, NOW, NOW, state)

    @Test
    fun dashboardShowsMonthTotalBreakdownAndPendingState() =
        runComposeUiTest {
            val items =
                listOf(
                    expense("Lunch", 600_00, Category.FOOD, SyncState.PENDING),
                    expense("Cab", 400_00, Category.TRANSPORT, SyncState.SYNCED),
                    expense("Coffee in Paris", 4_50, Category.FOOD, SyncState.SYNCED, Currency.EUR),
                )
            val month = YearMonth(2026, 12)
            var settingsClicks = 0
            setContent {
                ReceiptVaultTheme {
                    DashboardScreen(
                        state =
                            DashboardUiState(
                                month = month,
                                today = TODAY,
                                summary = SpendingInsights.summarize(month, items, Currency.INR),
                                expenses = items,
                                sync = SyncBadge(pendingChanges = 1),
                                isLoading = false,
                            ),
                        onPreviousMonth = {},
                        onNextMonth = {},
                        onAddExpense = {},
                        onOpenExpense = {},
                        onSearch = {},
                        onOpenSettings = { settingsClicks++ },
                        onSyncNow = {},
                    )
                }
            }

            onNodeWithTag("month_total").assertTextEquals("₹1,000.00")
            onNodeWithText("Spent in December 2026").assertIsDisplayed()
            onNodeWithText("3 expenses").assertIsDisplayed()
            onNodeWithText("Also €4.50 (kept in original currency)").assertIsDisplayed()
            onNodeWithText("60%").assertIsDisplayed()
            onNodeWithText("1 pending").assertIsDisplayed()
            onAllNodesWithTag("expense_row").assertCountEquals(3)
            onNodeWithText("Pending sync").assertIsDisplayed()

            onNodeWithTag("action_settings").performClick()
            assertEquals(1, settingsClicks)
        }

    @Test
    fun editorRendersEveryValidationErrorNextToItsField() =
        runComposeUiTest {
            val state =
                ExpenseEditorUiState(
                    isEditing = false,
                    isLoading = false,
                    today = TODAY,
                    currency = Currency.INR,
                    spentOn = TODAY,
                    amountText = "12.345",
                    errors =
                        listOf(
                            ExpenseError.AmountUnreadable(MoneyParseError.TOO_MANY_DECIMALS),
                            ExpenseError.TitleRequired,
                            ExpenseError.CategoryRequired,
                        ),
                )
            var saves = 0
            setContent { ReceiptVaultTheme { ExpenseEditorScreen(state, EditorActions(onSave = { saves++ })) } }

            onNodeWithText("Too many decimal places for INR").assertIsDisplayed()
            onNodeWithText("Enter a merchant or description").assertIsDisplayed()
            onNodeWithText("Pick a category").assertIsDisplayed()
            onNodeWithTag("action_save").performClick()
            assertEquals(1, saves)
        }

    @Test
    fun searchSummarisesResultsPerCurrency() =
        runComposeUiTest {
            val results = listOf(expense("Uber", 900_00, Category.TRANSPORT, SyncState.SYNCED))
            setContent {
                ReceiptVaultTheme {
                    SearchScreen(
                        state =
                            SearchUiState(
                                query = "uber",
                                results = results,
                                totals = listOf(Money(900_00, Currency.INR)),
                                today = TODAY,
                            ),
                        onBack = {},
                        onQueryChange = {},
                        onToggleCategory = {},
                        onRangeChange = {},
                        onClearFilters = {},
                        onOpenExpense = {},
                    )
                }
            }

            onNodeWithTag("search_summary").assertTextEquals("1 result · ₹900.00")
            onNodeWithText("Clear filters").assertIsDisplayed()
        }

    @Test
    fun lockScreenPromptsOnceByItselfAndAgainOnTap() =
        runComposeUiTest {
            var prompts = 0
            setContent {
                ReceiptVaultTheme {
                    LockScreen(
                        state = AppLockState(isLocked = true, methodName = "Face ID", error = "Face not recognized"),
                        onUnlock = { prompts++ },
                    )
                }
            }

            onNodeWithText("Use Face ID to open your receipts.").assertIsDisplayed()
            onNodeWithText("Face not recognized").assertIsDisplayed()
            assertEquals(1, prompts)

            onNodeWithTag("action_unlock").performClick()
            assertEquals(2, prompts)
        }
}
