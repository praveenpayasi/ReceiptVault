package com.praveenpayasi.receiptvault.domain.sync

import com.praveenpayasi.receiptvault.domain.model.Category
import com.praveenpayasi.receiptvault.domain.model.ExpenseId
import com.praveenpayasi.receiptvault.domain.money.Money
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

/**
 * The replicated state of an expense — exactly what travels between devices and the server.
 * Local-only data (receipt file, sync bookkeeping) is deliberately not part of it.
 */
data class ExpenseSnapshot(
    val id: ExpenseId,
    val title: String,
    val amount: Money,
    val category: Category,
    val spentOn: LocalDate,
    val note: String?,
    val isDeleted: Boolean,
    val updatedAt: Instant,
    /** Device id of the last writer; deterministic tie-breaker for equal timestamps. */
    val updatedBy: String,
) {
    /** Equality of user-visible content, ignoring who/when metadata. */
    fun hasSameContentAs(other: ExpenseSnapshot): Boolean =
        title == other.title &&
            amount == other.amount &&
            category == other.category &&
            spentOn == other.spentOn &&
            note == other.note &&
            isDeleted == other.isDeleted
}

/** Fields merged independently. Amount and currency travel together inside [Money] on purpose. */
enum class MergeField { TITLE, AMOUNT, CATEGORY, SPENT_ON, NOTE, DELETION }

enum class MergeOutcome {
    /** Remote state wins entirely; nothing to push. */
    TOOK_REMOTE,

    /** Local state wins entirely; it must be pushed on top of the remote version. */
    KEPT_LOCAL,

    /** Non-overlapping edits from both sides were combined; the result must be pushed. */
    MERGED,
}

data class MergeResult(
    val merged: ExpenseSnapshot,
    val outcome: MergeOutcome,
    /** Fields that both sides changed to different values (resolved by last-writer-wins). */
    val conflictingFields: Set<MergeField>,
) {
    val requiresPush: Boolean get() = outcome != MergeOutcome.TOOK_REMOTE
}
