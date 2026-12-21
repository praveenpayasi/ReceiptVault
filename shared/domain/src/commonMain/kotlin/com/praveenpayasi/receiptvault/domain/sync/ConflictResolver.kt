package com.praveenpayasi.receiptvault.domain.sync

/**
 * Resolves concurrent edits of the same expense with a field-level three-way merge.
 *
 * Inputs: the last state both sides agreed on ([base], null if unknown), the pending [local]
 * state and the server's current [remote] state.
 *
 * Rules, in order:
 * 1. Same content on both sides → take remote (nothing to do).
 * 2. Delete vs. edit → the side with the newer `updatedAt` wins, so an edit made *after* a delete
 *    restores the expense, and a delete made after an edit removes it.
 * 3. Otherwise merge field by field: a field changed on only one side keeps that change; a field
 *    changed on both sides goes to the newer write (ties → higher device id, deterministic).
 *
 * Amount and currency are one [com.praveenpayasi.receiptvault.domain.money.Money] value, so a
 * merge can never pair one device's amount with another device's currency.
 */
object ConflictResolver {
    fun resolve(
        base: ExpenseSnapshot?,
        local: ExpenseSnapshot,
        remote: ExpenseSnapshot,
        localDeviceId: String,
    ): MergeResult {
        require(local.id == remote.id) { "Cannot merge different expenses" }
        require(base == null || base.id == local.id) { "Base belongs to a different expense" }

        if (local.hasSameContentAs(remote) || (local.isDeleted && remote.isDeleted)) {
            return MergeResult(remote, MergeOutcome.TOOK_REMOTE, emptySet())
        }
        val localIsNewer = isNewer(local, remote)

        if (local.isDeleted || remote.isDeleted) {
            val onlyLocalChanged = base != null && remote.hasSameContentAs(base)
            val onlyRemoteChanged = base != null && local.hasSameContentAs(base)
            val localWins =
                when {
                    onlyLocalChanged -> true
                    onlyRemoteChanged -> false
                    else -> localIsNewer
                }
            val conflicts = if (onlyLocalChanged || onlyRemoteChanged) emptySet() else setOf(MergeField.DELETION)
            return if (localWins) {
                MergeResult(local.copy(updatedAt = maxOf(local.updatedAt, remote.updatedAt)), MergeOutcome.KEPT_LOCAL, conflicts)
            } else {
                MergeResult(remote, MergeOutcome.TOOK_REMOTE, conflicts)
            }
        }

        val conflicts = mutableSetOf<MergeField>()

        fun <T> pick(
            field: MergeField,
            selector: (ExpenseSnapshot) -> T,
        ): T {
            val l = selector(local)
            val r = selector(remote)
            if (l == r) return l
            if (base != null) {
                val b = selector(base)
                if (l == b) return r
                if (r == b) return l
            }
            conflicts += field
            return if (localIsNewer) l else r
        }

        val candidate =
            remote.copy(
                title = pick(MergeField.TITLE) { it.title },
                amount = pick(MergeField.AMOUNT) { it.amount },
                category = pick(MergeField.CATEGORY) { it.category },
                spentOn = pick(MergeField.SPENT_ON) { it.spentOn },
                note = pick(MergeField.NOTE) { it.note },
            )

        return when {
            candidate.hasSameContentAs(remote) -> {
                MergeResult(remote, MergeOutcome.TOOK_REMOTE, conflicts)
            }

            candidate.hasSameContentAs(local) -> {
                MergeResult(
                    local.copy(updatedAt = maxOf(local.updatedAt, remote.updatedAt)),
                    MergeOutcome.KEPT_LOCAL,
                    conflicts,
                )
            }

            else -> {
                MergeResult(
                    candidate.copy(updatedAt = maxOf(local.updatedAt, remote.updatedAt), updatedBy = localDeviceId),
                    MergeOutcome.MERGED,
                    conflicts,
                )
            }
        }
    }

    private fun isNewer(
        local: ExpenseSnapshot,
        remote: ExpenseSnapshot,
    ): Boolean =
        when {
            local.updatedAt != remote.updatedAt -> local.updatedAt > remote.updatedAt
            else -> local.updatedBy > remote.updatedBy
        }
}
