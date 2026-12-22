package com.praveenpayasi.receiptvault.protocol

import kotlinx.serialization.Serializable
import kotlin.uuid.Uuid

@Serializable
data class LedgerEntry(
    val version: Long,
    val sequence: Long,
    val expense: ExpenseDto,
)

/**
 * Server-side rules of the sync protocol, without I/O or locking:
 * - every record has a `version` for optimistic concurrency;
 * - every write gets the next global `sequence`, and a pull returns what changed after a cursor;
 * - deletes are tombstones, so other devices learn about them on their next pull;
 * - [epoch] names this data set and changes when the server starts from scratch.
 *
 * The reference server adds a lock and persistence around it, and the client tests use it as an
 * in-memory server, so both sides are tested against the same rules.
 */
class SyncLedger(
    val epoch: String = Uuid.random().toString(),
    entries: Iterable<LedgerEntry> = emptyList(),
) {
    private val records = LinkedHashMap<String, LedgerEntry>()
    private var sequence = 0L

    init {
        entries.forEach { entry ->
            records[entry.expense.id] = entry
            sequence = maxOf(sequence, entry.sequence)
        }
    }

    val size: Int get() = records.size

    val entries: List<LedgerEntry> get() = records.values.toList()

    operator fun get(id: String): LedgerEntry? = records[id]

    fun push(
        change: PushChange,
        violationOf: (ExpenseDto) -> String? = { null },
    ): PushResult {
        val incoming = change.expense
        violationOf(incoming)?.let { return PushResult.Rejected(incoming.id, it) }

        val current = records[incoming.id]
        return when {
            // A base version for an unknown id means the record was lost (e.g. the server was
            // restored from an older backup). Continuing after the client's version makes devices
            // that still hold that base get a conflict instead of silently overwriting this write.
            current == null -> write(incoming, version = (change.baseVersion ?: 0) + 1)

            change.baseVersion == current.version -> write(incoming, version = current.version + 1)

            // A retry of a request whose response was lost: the same content is already stored.
            current.expense.hasSameContentAs(incoming) -> PushResult.Applied(incoming.id, current.version)

            else -> PushResult.Conflict(incoming.id, VersionedExpenseDto(current.version, current.expense))
        }
    }

    fun pull(
        cursor: Long,
        limit: Int,
    ): PullResponse {
        // A cursor beyond our sequence means the data was rolled back: send everything again.
        val effectiveCursor = if (cursor > sequence) 0L else cursor
        val pending = records.values.filter { it.sequence > effectiveCursor }.sortedBy { it.sequence }
        val page = pending.take(limit)
        return PullResponse(
            changes = page.map { VersionedExpenseDto(it.version, it.expense) },
            nextCursor = page.lastOrNull()?.sequence ?: minOf(cursor, sequence),
            hasMore = pending.size > page.size,
            serverEpoch = epoch,
        )
    }

    private fun write(
        expense: ExpenseDto,
        version: Long,
    ): PushResult {
        sequence += 1
        records[expense.id] = LedgerEntry(version, sequence, expense)
        return PushResult.Applied(expense.id, version)
    }

    private fun ExpenseDto.hasSameContentAs(other: ExpenseDto): Boolean =
        copy(updatedAtMillis = 0, updatedBy = "") == other.copy(updatedAtMillis = 0, updatedBy = "")
}
