package com.praveenpayasi.receiptvault.data

import app.cash.turbine.test
import com.praveenpayasi.receiptvault.domain.model.Category
import com.praveenpayasi.receiptvault.domain.model.ExpenseId
import com.praveenpayasi.receiptvault.domain.model.ExpenseQuery
import com.praveenpayasi.receiptvault.domain.model.SyncState
import com.praveenpayasi.receiptvault.domain.sync.SyncTrigger
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class OfflineFirstExpenseRepositoryTest {
    private fun TestScope.device(): TestDevice =
        TestDevice(FakeSyncServer(), FakeClock(), UnconfinedTestDispatcher(testScheduler), backgroundScope)

    @Test
    fun createdExpenseIsVisibleImmediatelyAndQueuedForSync() =
        runTest {
            val device = device()

            device.expenses.search(ExpenseQuery()).test {
                assertEquals(emptyList(), awaitItem())

                val created = device.expenses.create(validExpense(), receiptFileName = null)

                val visible = awaitItem().single()
                assertEquals(created.id, visible.id)
                assertEquals(SyncState.PENDING, visible.syncState)
            }
            assertEquals(1, device.sync.pendingChanges.first())
        }

    @Test
    fun repeatedOfflineEditsCoalesceIntoOneQueuedChange() =
        runTest {
            val device = device()
            val created = device.expenses.create(validExpense(), null)

            device.expenses.update(created.id, validExpense(title = "Lunch with team"), null)
            device.expenses.update(created.id, validExpense(title = "Team lunch", amountMinor = 1_200_00), null)

            assertEquals(1, device.sync.pendingChanges.first())
            val row =
                device.database.expenseQueries
                    .selectById(created.id.value)
                    .executeAsOne()
            assertEquals("Team lunch", row.title)
            assertEquals(3, row.local_rev)
        }

    @Test
    fun deleteHidesTheExpenseButKeepsATombstoneAndItsReceiptUntilSynced() =
        runTest {
            val device = device()
            val receipt = device.receipts.save(byteArrayOf(1, 2, 3))
            val created = device.expenses.create(validExpense(), receipt)

            device.expenses.delete(created.id)

            assertEquals(emptyList(), device.expenses.search(ExpenseQuery()).first())
            assertEquals(1, device.sync.pendingChanges.first())
            assertTrue(
                device.database.expenseQueries
                    .selectById(created.id.value)
                    .executeAsOne()
                    .is_deleted,
            )
            assertTrue(receipt in device.receipts.files, "a conflict may still restore the expense")

            device.sync.syncNow(SyncTrigger.MANUAL)

            assertFalse(receipt in device.receipts.files)
        }

    @Test
    fun deletingAnExpenseThatIsAlreadyGoneIsANoOp() =
        runTest {
            val device = device()
            val created = device.expenses.create(validExpense(), null)
            device.expenses.delete(created.id)

            device.expenses.delete(created.id)
            device.expenses.delete(ExpenseId("never-existed"))

            assertEquals(1, device.sync.pendingChanges.first())
        }

    @Test
    fun updatingADeletedExpenseFails() =
        runTest {
            val device = device()
            val created = device.expenses.create(validExpense(), null)
            device.expenses.delete(created.id)

            assertFailsWith<NoSuchElementException> { device.expenses.update(created.id, validExpense(title = "Too late"), null) }
        }

    @Test
    fun replacingAReceiptDeletesTheOldImage() =
        runTest {
            val device = device()
            val first = device.receipts.save(byteArrayOf(1))
            val second = device.receipts.save(byteArrayOf(2))
            val created = device.expenses.create(validExpense(), first)

            device.expenses.update(created.id, validExpense(), second)

            assertEquals(setOf(second), device.receipts.files.keys)
        }

    @Test
    fun searchCombinesTextCategoriesAndDateRange() =
        runTest {
            val device = device()
            device.expenses
                .create(validExpense(title = "Uber to airport", category = Category.TRANSPORT, spentOn = LocalDate(2026, 12, 2)), null)
            device.expenses.create(validExpense(title = "UBER eats", category = Category.FOOD, spentOn = LocalDate(2026, 12, 3)), null)
            device.expenses
                .create(
                    validExpense(
                        title = "Groceries",
                        note = "uber-fresh veggies",
                        category = Category.GROCERIES,
                        spentOn = LocalDate(2026, 11, 28),
                    ),
                    null,
                )
            device.expenses
                .create(validExpense(title = "Discount 50% off", category = Category.SHOPPING, spentOn = LocalDate(2026, 12, 4)), null)

            suspend fun titles(query: ExpenseQuery) =
                device.expenses
                    .search(query)
                    .first()
                    .map { it.title }

            assertEquals(listOf("UBER eats", "Uber to airport", "Groceries"), titles(ExpenseQuery(text = "uber")))
            assertEquals(listOf("Uber to airport"), titles(ExpenseQuery(text = "uber", categories = setOf(Category.TRANSPORT))))
            assertEquals(
                listOf("UBER eats", "Uber to airport"),
                titles(ExpenseQuery(text = "uber", from = LocalDate(2026, 12, 1), to = LocalDate(2026, 12, 31))),
            )
            // LIKE wildcards typed by the user are matched literally.
            assertEquals(listOf("Discount 50% off"), titles(ExpenseQuery(text = "50%")))
        }
}
