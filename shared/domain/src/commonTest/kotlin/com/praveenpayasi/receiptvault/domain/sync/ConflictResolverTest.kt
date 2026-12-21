package com.praveenpayasi.receiptvault.domain.sync

import com.praveenpayasi.receiptvault.domain.model.Category
import com.praveenpayasi.receiptvault.domain.model.ExpenseId
import com.praveenpayasi.receiptvault.domain.money.Currency
import com.praveenpayasi.receiptvault.domain.money.Money
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class ConflictResolverTest {
    private val t0 = Instant.fromEpochMilliseconds(1_000)
    private val t1 = Instant.fromEpochMilliseconds(2_000)
    private val t2 = Instant.fromEpochMilliseconds(3_000)

    private val base =
        ExpenseSnapshot(
            id = ExpenseId("e-1"),
            title = "Lunch",
            amount = Money(250_00, Currency.INR),
            category = Category.FOOD,
            spentOn = LocalDate(2026, 12, 18),
            note = null,
            isDeleted = false,
            updatedAt = t0,
            updatedBy = "phone",
        )

    private fun resolve(
        local: ExpenseSnapshot,
        remote: ExpenseSnapshot,
        base: ExpenseSnapshot? = this.base,
    ) = ConflictResolver.resolve(base, local, remote, localDeviceId = "phone")

    @Test
    fun identicalContentNeedsNoPush() {
        val result = resolve(local = base.copy(updatedAt = t1), remote = base.copy(updatedAt = t2, updatedBy = "laptop"))

        assertEquals(MergeOutcome.TOOK_REMOTE, result.outcome)
        assertFalse(result.requiresPush)
    }

    @Test
    fun nonOverlappingEditsAreCombined() {
        val local = base.copy(title = "Team lunch", updatedAt = t1)
        val remote = base.copy(category = Category.ENTERTAINMENT, note = "Client visit", updatedAt = t2, updatedBy = "laptop")

        val result = resolve(local, remote)

        assertEquals(MergeOutcome.MERGED, result.outcome)
        assertEquals("Team lunch", result.merged.title)
        assertEquals(Category.ENTERTAINMENT, result.merged.category)
        assertEquals("Client visit", result.merged.note)
        assertEquals(emptySet(), result.conflictingFields)
        assertEquals(t2, result.merged.updatedAt)
        assertEquals("phone", result.merged.updatedBy)
        assertTrue(result.requiresPush)
    }

    @Test
    fun sameFieldEditedOnBothSidesGoesToTheNewestWrite() {
        val local = base.copy(amount = Money(300_00, Currency.INR), updatedAt = t2)
        val remote = base.copy(amount = Money(280_00, Currency.INR), updatedAt = t1, updatedBy = "laptop")

        val result = resolve(local, remote)

        assertEquals(MergeOutcome.KEPT_LOCAL, result.outcome)
        assertEquals(Money(300_00, Currency.INR), result.merged.amount)
        assertEquals(setOf(MergeField.AMOUNT), result.conflictingFields)
    }

    @Test
    fun amountAndCurrencyAreNeverMixedFromDifferentDevices() {
        val local = base.copy(amount = Money(250_00, Currency.USD), updatedAt = t1)
        val remote = base.copy(amount = Money(300_00, Currency.INR), updatedAt = t2, updatedBy = "laptop")

        val result = resolve(local, remote)

        assertEquals(Money(300_00, Currency.INR), result.merged.amount)
    }

    @Test
    fun equalTimestampsAreBrokenDeterministicallyByDeviceId() {
        val local = base.copy(title = "From phone", updatedAt = t1, updatedBy = "phone")
        val remote = base.copy(title = "From laptop", updatedAt = t1, updatedBy = "laptop")

        assertEquals("From phone", resolve(local, remote).merged.title)
    }

    @Test
    fun editMadeAfterARemoteDeleteRestoresTheExpense() {
        val local = base.copy(title = "Lunch (shared)", updatedAt = t2)
        val remote = base.copy(isDeleted = true, updatedAt = t1, updatedBy = "laptop")

        val result = resolve(local, remote)

        assertEquals(MergeOutcome.KEPT_LOCAL, result.outcome)
        assertFalse(result.merged.isDeleted)
        assertEquals(setOf(MergeField.DELETION), result.conflictingFields)
    }

    @Test
    fun deleteMadeAfterARemoteEditWins() {
        val local = base.copy(isDeleted = true, updatedAt = t2)
        val remote = base.copy(title = "Lunch (edited)", updatedAt = t1, updatedBy = "laptop")

        val result = resolve(local, remote)

        assertEquals(MergeOutcome.KEPT_LOCAL, result.outcome)
        assertTrue(result.merged.isDeleted)
    }

    @Test
    fun deleteOnUnchangedRemoteIsNotAConflict() {
        // Remote is still at base even though its timestamp is newer (e.g. clock skew).
        val local = base.copy(isDeleted = true, updatedAt = t1)
        val remote = base.copy(updatedAt = t2, updatedBy = "laptop")

        val result = resolve(local, remote)

        assertTrue(result.merged.isDeleted)
        assertEquals(emptySet(), result.conflictingFields)
    }

    @Test
    fun withoutABaseEveryDifferenceIsAConflict() {
        val local = base.copy(title = "A", note = "same", updatedAt = t1)
        val remote = base.copy(title = "B", note = "same", updatedAt = t2, updatedBy = "laptop")

        val result = resolve(local, remote, base = null)

        assertEquals(MergeOutcome.TOOK_REMOTE, result.outcome)
        assertEquals("B", result.merged.title)
        assertEquals(setOf(MergeField.TITLE), result.conflictingFields)
    }

    @Test
    fun deletedOnBothSidesNeedsNoPush() {
        val local = base.copy(isDeleted = true, updatedAt = t2)
        val remote = base.copy(isDeleted = true, updatedAt = t1, updatedBy = "laptop")

        val result = resolve(local, remote)

        assertEquals(MergeOutcome.TOOK_REMOTE, result.outcome)
        assertFalse(result.requiresPush)
    }

    @Test
    fun deleteWithoutABaseFallsBackToTheNewestWrite() {
        val local = base.copy(isDeleted = true, updatedAt = t1)
        val remote = base.copy(title = "Lunch (edited)", updatedAt = t2, updatedBy = "laptop")

        val result = resolve(local, remote, base = null)

        assertEquals(MergeOutcome.TOOK_REMOTE, result.outcome)
        assertFalse(result.merged.isDeleted)
        assertEquals(setOf(MergeField.DELETION), result.conflictingFields)
    }
}
