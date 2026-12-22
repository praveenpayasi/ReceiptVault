package com.praveenpayasi.receiptvault.protocol

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class SyncLedgerTest {
    private val ledger = SyncLedger(epoch = "epoch-1")

    private fun expense(
        id: String = "e-1",
        title: String = "Lunch",
        amountMinor: Long = 250_00,
        deleted: Boolean = false,
        by: String = "phone",
    ) = ExpenseDto(id, title, amountMinor, "INR", "FOOD", "2026-12-20", null, deleted, updatedAtMillis = 1_000, updatedBy = by)

    @Test
    fun newExpenseStartsAtVersionOneAndIsPulledAfterTheCursor() {
        assertEquals(PushResult.Applied("e-1", 1), ledger.push(PushChange(null, expense())))

        val pulled = ledger.pull(cursor = 0, limit = 10)

        assertEquals(listOf(1L), pulled.changes.map { it.version })
        assertEquals("epoch-1", pulled.serverEpoch)
        assertEquals(0, ledger.pull(cursor = pulled.nextCursor, limit = 10).changes.size)
    }

    @Test
    fun staleBaseVersionIsAConflictWithTheCurrentCopy() {
        ledger.push(PushChange(null, expense()))
        ledger.push(PushChange(1, expense(title = "Lunch with team", by = "tablet")))

        val conflict = assertIs<PushResult.Conflict>(ledger.push(PushChange(1, expense(amountMinor = 300_00))))

        assertEquals(2, conflict.current.version)
        assertEquals("Lunch with team", conflict.current.expense.title)
    }

    @Test
    fun retryWithTheSameContentIsIdempotent() {
        ledger.push(PushChange(null, expense()))

        // The first response was lost, so the client retries with its old base version.
        assertEquals(PushResult.Applied("e-1", 1), ledger.push(PushChange(null, expense(by = "phone"))))
        assertEquals(1, ledger.pull(0, 10).changes.size)
    }

    @Test
    fun editOfARecordTheLedgerLostStillConflictsWithOtherDevices() {
        // Both devices last saw version 1, but the record is gone (e.g. restored from a backup).
        val first = ledger.push(PushChange(1, expense(amountMinor = 950_00, by = "phone")))
        val second = ledger.push(PushChange(1, expense(title = "Team lunch", by = "tablet")))

        assertEquals(PushResult.Applied("e-1", 2), first)
        assertEquals(950_00, assertIs<PushResult.Conflict>(second).current.expense.amountMinor)
    }

    @Test
    fun deletesStayAsTombstones() {
        ledger.push(PushChange(null, expense()))
        ledger.push(PushChange(1, expense(deleted = true)))

        assertTrue(
            ledger
                .pull(cursor = 1, limit = 10)
                .changes
                .single()
                .expense.deleted,
        )
    }

    @Test
    fun pullIsPagedInCommitOrder() {
        (1..5).forEach { ledger.push(PushChange(null, expense(id = "e-$it"))) }

        val first = ledger.pull(cursor = 0, limit = 2)
        val second = ledger.pull(cursor = first.nextCursor, limit = 10)

        assertEquals(listOf("e-1", "e-2"), first.changes.map { it.expense.id })
        assertTrue(first.hasMore)
        assertEquals(listOf("e-3", "e-4", "e-5"), second.changes.map { it.expense.id })
    }

    @Test
    fun cursorFromBeforeARollbackGetsEverythingAgain() {
        ledger.push(PushChange(null, expense()))

        val pulled = ledger.pull(cursor = 40, limit = 10)

        assertEquals(1, pulled.changes.size)
        assertEquals(1, pulled.nextCursor)
    }

    @Test
    fun violationsAreRejectedWithoutWriting() {
        val result = ledger.push(PushChange(null, expense(title = " "))) { "Title is required" }

        assertEquals(PushResult.Rejected("e-1", "Title is required"), result)
        assertEquals(0, ledger.size)
    }

    @Test
    fun restoredEntriesContinueTheSequence() {
        ledger.push(PushChange(null, expense(id = "a")))
        ledger.push(PushChange(null, expense(id = "b")))

        val restored = SyncLedger(ledger.epoch, ledger.entries)
        restored.push(PushChange(null, expense(id = "c")))

        assertEquals(3, restored.pull(cursor = 2, limit = 10).nextCursor)
    }
}
