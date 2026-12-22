package com.praveenpayasi.receiptvault.data

import com.praveenpayasi.receiptvault.data.sync.SyncConfig
import com.praveenpayasi.receiptvault.domain.model.ExpenseQuery
import com.praveenpayasi.receiptvault.domain.model.SyncState
import com.praveenpayasi.receiptvault.domain.money.Currency
import com.praveenpayasi.receiptvault.domain.money.Money
import com.praveenpayasi.receiptvault.domain.sync.SyncErrorKind
import com.praveenpayasi.receiptvault.domain.sync.SyncEventKind
import com.praveenpayasi.receiptvault.domain.sync.SyncTrigger
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class SyncEngineTest {
    private val server = FakeSyncServer()
    private val clock = FakeClock()

    private fun TestScope.device(config: SyncConfig = manualSyncOnly) =
        TestDevice(server, clock, UnconfinedTestDispatcher(testScheduler), backgroundScope, config)

    private suspend fun TestDevice.sync() = sync.syncNow(SyncTrigger.MANUAL)

    private suspend fun TestDevice.visible() = expenses.search(ExpenseQuery()).first()

    @Test
    fun pushSendsPendingChangesAndMarksThemSynced() =
        runTest {
            val phone = device()
            val created = phone.expenses.create(validExpense(), null)

            val report = phone.sync()

            assertTrue(report.isSuccess)
            assertEquals(1, report.pushed)
            assertEquals(1L, server.versionOf(created.id.value))
            assertEquals(SyncState.SYNCED, phone.visible().single().syncState)
            assertEquals(0, phone.sync.pendingChanges.first())
            assertEquals(clock.now(), phone.sync.status.value.lastSyncedAt)
        }

    @Test
    fun otherDevicesReceiveChangesOnPull() =
        runTest {
            val phone = device()
            val tablet = device()
            phone.expenses.create(validExpense(title = "Train tickets"), null)
            phone.sync()

            val report = tablet.sync()

            assertEquals(1, report.pulled)
            assertEquals("Train tickets", tablet.visible().single().title)
            assertEquals(SyncState.SYNCED, tablet.visible().single().syncState)
        }

    @Test
    fun offlineEditsToDifferentFieldsConvergeOnBothDevices() =
        runTest {
            val phone = device()
            val tablet = device()
            val id = phone.expenses.create(validExpense(), null).id
            phone.sync()
            tablet.sync()

            clock.advanceBy(1.minutes)
            phone.expenses.update(id, validExpense(title = "Team lunch"), null)
            clock.advanceBy(1.minutes)
            tablet.expenses.update(id, validExpense(amountMinor = 1_800_00), null)
            phone.sync()
            tablet.sync() // conflict → three-way merge → merged result pushed
            phone.sync()

            for (device in listOf(phone, tablet)) {
                val expense = device.visible().single()
                assertEquals("Team lunch", expense.title)
                assertEquals(Money(1_800_00, Currency.INR), expense.amount)
                assertEquals(SyncState.SYNCED, expense.syncState)
            }
            assertEquals("Team lunch", server.stored(id.value)?.title)
        }

    @Test
    fun sameFieldEditedOnBothDevicesKeepsTheNewestEditAndIsLogged() =
        runTest {
            val phone = device()
            val tablet = device()
            val id = phone.expenses.create(validExpense(), null).id
            phone.sync()
            tablet.sync()

            phone.expenses.update(id, validExpense(amountMinor = 300_00), null)
            clock.advanceBy(5.minutes)
            tablet.expenses.update(id, validExpense(amountMinor = 280_00), null)
            phone.sync()
            val report = tablet.sync()
            phone.sync()

            assertEquals(1, report.conflictsResolved)
            assertEquals(Money(280_00, Currency.INR), phone.visible().single().amount)
            assertEquals(Money(280_00, Currency.INR), tablet.visible().single().amount)
            val event =
                tablet.sync.events
                    .first()
                    .first { it.kind == SyncEventKind.CONFLICT_RESOLVED }
            assertTrue("amount" in event.message, event.message)
        }

    @Test
    fun deleteOnOneDeviceRemovesTheExpenseEverywhere() =
        runTest {
            val phone = device()
            val tablet = device()
            val id = phone.expenses.create(validExpense(), null).id
            phone.sync()
            tablet.sync()

            phone.expenses.delete(id)
            phone.sync()
            tablet.sync()

            assertEquals(emptyList(), phone.visible())
            assertEquals(emptyList(), tablet.visible())
            assertNull(
                phone.database.expenseQueries
                    .selectById(id.value)
                    .executeAsOneOrNull(),
                "acknowledged tombstone is purged",
            )
            assertTrue(server.stored(id.value)!!.deleted)
        }

    @Test
    fun editMadeWhileAPushIsInFlightIsNotLost() =
        runTest {
            val phone = device()
            val id = phone.expenses.create(validExpense(title = "Coffee"), null).id
            server.duringPush = {
                server.duringPush = null
                phone.expenses.update(id, validExpense(title = "Coffee & bagel"), null)
            }

            val report = phone.sync()

            // Round 1 must NOT mark the row synced (its local_rev moved on); round 2 pushes the newer edit.
            assertEquals(2, report.pushed)
            assertEquals("Coffee & bagel", server.stored(id.value)?.title)
            assertEquals(2L, server.versionOf(id.value))
            assertEquals("Coffee & bagel", phone.visible().single().title)
            assertEquals(SyncState.SYNCED, phone.visible().single().syncState)
        }

    @Test
    fun retryAfterALostResponseDoesNotDuplicateOrConflict() =
        runTest {
            val phone = device()
            val id = phone.expenses.create(validExpense(), null).id
            server.loseNextPushResponse = IOException("connection reset")

            val failed = phone.sync()
            val retried = phone.sync()

            assertEquals(SyncErrorKind.OFFLINE, failed.error?.kind)
            assertTrue(retried.isSuccess)
            assertEquals(1, server.size)
            assertEquals(1L, server.versionOf(id.value))
            assertEquals(SyncState.SYNCED, phone.visible().single().syncState)
        }

    @Test
    fun unreachableServerKeepsChangesQueuedAndAsksTheOsToRetry() =
        runTest {
            val phone = device()
            phone.expenses.create(validExpense(), null)
            server.unreachable = IOException("Connection refused")

            val report = phone.sync()

            assertEquals(SyncErrorKind.OFFLINE, report.error?.kind)
            assertEquals(
                SyncErrorKind.OFFLINE,
                phone.sync.status.value.lastError
                    ?.kind,
            )
            assertEquals(1, phone.sync.pendingChanges.first())
            assertEquals(1, phone.scheduler.syncWhenOnlineRequests)

            server.unreachable = null
            assertTrue(phone.sync().isSuccess)
            assertNull(phone.sync.status.value.lastError)
            assertEquals(0, phone.sync.pendingChanges.first())
        }

    @Test
    fun deletedExpenseRestoredByANewerEditKeepsItsReceipt() =
        runTest {
            val phone = device()
            val tablet = device()
            val receipt = phone.receipts.save(byteArrayOf(7))
            val id = phone.expenses.create(validExpense(), receipt).id
            phone.sync()
            tablet.sync()

            phone.expenses.delete(id)
            clock.advanceBy(1.minutes)
            tablet.expenses.update(id, validExpense(title = "Lunch (keep this)"), null)
            tablet.sync()
            phone.sync()

            val restored = phone.visible().single()
            assertEquals("Lunch (keep this)", restored.title)
            assertEquals(receipt, restored.receiptFileName)
            assertTrue(receipt in phone.receipts.files)
        }

    @Test
    fun queuedRowIsMergedWhenAPullBringsANewerVersion() =
        runTest {
            val phone = device()
            val tablet = device()
            val coffee = phone.expenses.create(validExpense(title = "Coffee"), null).id
            val taxi = phone.expenses.create(validExpense(title = "Taxi"), null).id
            phone.sync()
            tablet.sync()
            phone.expenses.update(coffee, validExpense(title = "Coffee & bagel"), null)
            // While the coffee edit is on the wire, both devices edit the taxi: the phone's edit is
            // not part of this push, so the pull has to merge it with the tablet's newer version.
            server.duringPush = {
                server.duringPush = null
                phone.expenses.update(taxi, validExpense(title = "Taxi to airport"), null)
                tablet.expenses.update(taxi, validExpense(title = "Taxi", amountMinor = 450_00), null)
                tablet.sync()
            }

            val report = phone.sync()

            assertEquals(0, report.conflictsResolved)
            assertEquals("Taxi to airport", server.stored(taxi.value)?.title)
            assertEquals(450_00, server.stored(taxi.value)?.amountMinor)
            assertEquals(SyncState.SYNCED, phone.visible().first { it.id == taxi }.syncState)
        }

    @Test
    fun rejectedChangeWaitsForTheNextEdit() =
        runTest {
            val phone = device()
            server.violationOf = { if (it.title == "Bad") "Title is not allowed" else null }
            val id = phone.expenses.create(validExpense(title = "Bad"), null).id

            val report = phone.sync()

            assertTrue(report.isSuccess)
            assertEquals(0, report.pushed)
            assertEquals(0, phone.sync.pendingChanges.first(), "rejected rows are not shown as pending")
            assertEquals(
                SyncEventKind.REJECTED_BY_SERVER,
                phone.sync.events
                    .first()
                    .first()
                    .kind,
            )

            phone.expenses.update(id, validExpense(title = "Good"), null)
            phone.sync()

            assertEquals("Good", server.stored(id.value)?.title)
        }

    @Test
    fun fixMadeWhileARejectedPushIsInFlightIsSentRightAway() =
        runTest {
            val phone = device()
            server.violationOf = { if (it.title == "Bad") "Title is not allowed" else null }
            val id = phone.expenses.create(validExpense(title = "Bad"), null).id
            server.duringPush = {
                server.duringPush = null
                phone.expenses.update(id, validExpense(title = "Fixed"), null)
            }

            phone.sync()

            assertEquals("Fixed", server.stored(id.value)?.title)
        }

    @Test
    fun pullFollowsPagesUntilTheServerHasNoMore() =
        runTest {
            (1..5).forEach { server.seed(remoteExpense(id = "e-$it")) }
            val tablet = device(manualSyncOnly.copy(pullPageSize = 2))

            val report = tablet.sync()

            assertEquals(5, report.pulled)
            assertEquals(3, server.pullRequests)
        }

    @Test
    fun unknownCategoryStopsSyncWithoutSkippingAnything() =
        runTest {
            server.seed(remoteExpense(id = "e-1", category = "PETS"))
            val tablet = device()

            val report = tablet.sync()

            assertEquals(SyncErrorKind.INCOMPATIBLE, report.error?.kind)
            assertEquals(emptyList(), tablet.visible())
            assertNull(
                tablet.database.keyValueQueries
                    .selectValue("sync_pull_cursor")
                    .executeAsOneOrNull(),
                "cursor must not move",
            )
        }

    @Test
    fun serverThatStartedOverReceivesEverythingAgain() =
        runTest {
            val phone = device()
            val tablet = device()
            val id = phone.expenses.create(validExpense(), null).id
            phone.sync()
            tablet.sync()

            server.startOver()
            val report = phone.sync()
            tablet.sync()

            assertTrue(report.isSuccess)
            assertEquals(1, server.size)
            assertEquals(1L, server.versionOf(id.value))
            assertTrue(
                phone.sync.events
                    .first()
                    .any { it.kind == SyncEventKind.SERVER_CHANGED },
            )
            assertEquals(1, tablet.visible().size)
            assertEquals(SyncState.SYNCED, tablet.visible().single().syncState)
        }

    @Test
    fun requestsAreDebouncedIntoOneRun() =
        runTest {
            val phone = device(manualSyncOnly.copy(requestDebounce = 2.seconds))

            repeat(3) {
                phone.sync.requestSync(SyncTrigger.LOCAL_CHANGE)
                advanceTimeBy(500.milliseconds)
            }
            assertEquals(0, server.pullRequests)

            advanceTimeBy(2.seconds)
            assertEquals(1, server.pullRequests)
        }

    @Test
    fun offlineFailureIsRetriedAutomatically() =
        runTest {
            val phone = device(manualSyncOnly.copy(requestDebounce = 1.seconds, offlineRetryBase = 10.seconds))
            server.unreachable = IOException("Connection refused")
            phone.expenses.create(validExpense(), null)
            advanceTimeBy(2.seconds)
            assertEquals(
                SyncErrorKind.OFFLINE,
                phone.sync.status.value.lastError
                    ?.kind,
            )

            server.unreachable = null
            advanceTimeBy(11.seconds)

            assertEquals(0, phone.sync.pendingChanges.first())
            assertNull(phone.sync.status.value.lastError)
        }
}
