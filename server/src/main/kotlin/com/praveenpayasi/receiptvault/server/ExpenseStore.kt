package com.praveenpayasi.receiptvault.server

import com.praveenpayasi.receiptvault.protocol.ExpenseDto
import com.praveenpayasi.receiptvault.protocol.LedgerEntry
import com.praveenpayasi.receiptvault.protocol.PullResponse
import com.praveenpayasi.receiptvault.protocol.PushChange
import com.praveenpayasi.receiptvault.protocol.PushResult
import com.praveenpayasi.receiptvault.protocol.SyncJson
import com.praveenpayasi.receiptvault.protocol.SyncLedger
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** The server's [SyncLedger], guarded by a lock and optionally persisted to a JSON file. */
class ExpenseStore(
    private val dataFile: Path? = null,
) {
    @Serializable
    private data class PersistedLedger(
        val epoch: String,
        val entries: List<LedgerEntry>,
    )

    private val mutex = Mutex()
    private var ledger = load() ?: SyncLedger()

    suspend fun size(): Int = mutex.withLock { ledger.size }

    /** Development/E2E only: start from scratch. The new epoch tells clients to replicate again. */
    suspend fun reset() =
        mutex.withLock {
            ledger = SyncLedger()
            persist()
        }

    /** Applies a batch atomically with respect to other requests and persists it. */
    suspend fun push(
        changes: List<PushChange>,
        violationOf: (ExpenseDto) -> String?,
    ): List<PushResult> =
        mutex.withLock {
            changes.map { ledger.push(it, violationOf) }.also { persist() }
        }

    suspend fun pull(
        cursor: Long,
        limit: Int,
    ): PullResponse = mutex.withLock { ledger.pull(cursor, limit) }

    private fun load(): SyncLedger? {
        val file = dataFile?.takeIf { Files.exists(it) } ?: return null
        val persisted = SyncJson.decodeFromString(PersistedLedger.serializer(), Files.readString(file))
        return SyncLedger(persisted.epoch, persisted.entries)
    }

    private fun persist() {
        val file = dataFile?.toAbsolutePath() ?: return
        Files.createDirectories(file.parent)
        val temp = Files.createTempFile(file.parent, "expenses", ".tmp")
        Files.writeString(temp, SyncJson.encodeToString(PersistedLedger.serializer(), PersistedLedger(ledger.epoch, ledger.entries)))
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }
}
