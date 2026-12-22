package com.praveenpayasi.receiptvault.data.sync

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOne
import co.touchlab.kermit.Logger
import com.praveenpayasi.receiptvault.data.local.KeyValueStore
import com.praveenpayasi.receiptvault.data.local.db.ReceiptVaultDatabase
import com.praveenpayasi.receiptvault.data.local.toBase
import com.praveenpayasi.receiptvault.data.local.toDomain
import com.praveenpayasi.receiptvault.data.local.toEntity
import com.praveenpayasi.receiptvault.data.local.toSnapshot
import com.praveenpayasi.receiptvault.data.remote.SyncApi
import com.praveenpayasi.receiptvault.data.remote.UnsupportedRemoteDataException
import com.praveenpayasi.receiptvault.data.remote.toDto
import com.praveenpayasi.receiptvault.data.remote.toSnapshot
import com.praveenpayasi.receiptvault.domain.platform.BackgroundSyncScheduler
import com.praveenpayasi.receiptvault.domain.repository.ReceiptStore
import com.praveenpayasi.receiptvault.domain.repository.SettingsRepository
import com.praveenpayasi.receiptvault.domain.repository.SyncRepository
import com.praveenpayasi.receiptvault.domain.sync.ConflictResolver
import com.praveenpayasi.receiptvault.domain.sync.ExpenseSnapshot
import com.praveenpayasi.receiptvault.domain.sync.MergeOutcome
import com.praveenpayasi.receiptvault.domain.sync.MergeResult
import com.praveenpayasi.receiptvault.domain.sync.SyncError
import com.praveenpayasi.receiptvault.domain.sync.SyncErrorKind
import com.praveenpayasi.receiptvault.domain.sync.SyncEvent
import com.praveenpayasi.receiptvault.domain.sync.SyncEventKind
import com.praveenpayasi.receiptvault.domain.sync.SyncReport
import com.praveenpayasi.receiptvault.domain.sync.SyncStatus
import com.praveenpayasi.receiptvault.domain.sync.SyncTrigger
import com.praveenpayasi.receiptvault.protocol.PushChange
import com.praveenpayasi.receiptvault.protocol.PushRequest
import com.praveenpayasi.receiptvault.protocol.PushResult
import com.praveenpayasi.receiptvault.protocol.VersionedExpenseDto
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import com.praveenpayasi.receiptvault.data.local.db.Expense as ExpenseEntity

data class SyncConfig(
    val requestDebounce: Duration = 1.5.seconds,
    val pushBatchSize: Int = 50,
    val pullPageSize: Int = 200,
    val maxRoundsPerRun: Int = 3,
    val offlineRetryBase: Duration = 15.seconds,
    val offlineRetryMax: Duration = 10.minutes,
    val rejectedRetryDelay: Duration = 6.hours,
    val maxLoggedEvents: Long = 50,
)

/**
 * Push/pull replication between the local SQLite database and the sync server.
 *
 * One run = up to [SyncConfig.maxRoundsPerRun] rounds of:
 * 1. **Push** every due outbox entry with the server version it was based on (optimistic
 *    concurrency). `Applied` → becomes the new merge base; `Conflict` → three-way merge with
 *    [ConflictResolver], re-queued if our side still has something to say.
 * 2. **Pull** everything after the persisted cursor. Rows without pending edits fast-forward;
 *    rows with pending edits are merged the same way.
 *
 * Runs are serialized by a mutex, all DB mutations of a step are one transaction, and the
 * `local_rev` column protects edits that happen while a push is on the wire.
 *
 * When the server is unreachable, this engine retries with exponential backoff while the process
 * lives, and asks the platform scheduler to sync once the network is back (also if the app closes).
 */
class SyncEngine(
    private val database: ReceiptVaultDatabase,
    private val api: SyncApi,
    private val settings: SettingsRepository,
    private val receipts: ReceiptStore,
    private val backgroundScheduler: BackgroundSyncScheduler?,
    private val clock: Clock,
    private val ioDispatcher: CoroutineDispatcher,
    private val scope: CoroutineScope,
    private val config: SyncConfig = SyncConfig(),
) : SyncRepository {
    private val log = Logger.withTag("SyncEngine")
    private val expenseQueries = database.expenseQueries
    private val outboxQueries = database.syncOutboxQueries
    private val eventQueries = database.syncEventQueries
    private val keyValues = KeyValueStore(database.keyValueQueries)

    private val runLock = Mutex()

    // Conflated: requests made while a run is busy collapse into one follow-up run, never dropped.
    private val requests = Channel<SyncTrigger>(Channel.CONFLATED)
    private var retryJob: Job? = null
    private var consecutiveOfflineFailures = 0

    private val state =
        MutableStateFlow(
            SyncStatus(lastSyncedAt = keyValues.get(KeyValueStore.LAST_SYNCED_AT)?.toLongOrNull()?.let(Instant::fromEpochMilliseconds)),
        )
    override val status: StateFlow<SyncStatus> = state.asStateFlow()

    override val pendingChanges: Flow<Int> =
        outboxQueries
            .countPending()
            .asFlow()
            .mapToOne(ioDispatcher)
            .map { it.toInt() }

    override val events: Flow<List<SyncEvent>> =
        eventQueries
            .selectRecent(config.maxLoggedEvents)
            .asFlow()
            .mapToList(ioDispatcher)
            .map { rows -> rows.map { it.toDomain() } }

    init {
        scope.launch {
            @OptIn(FlowPreview::class)
            requests.receiveAsFlow().debounce(config.requestDebounce).collect { trigger ->
                try {
                    syncNow(trigger)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (failure: Exception) {
                    // syncNow reports sync errors itself; this keeps later requests working no matter what.
                    log.e(failure) { "Sync ($trigger) crashed" }
                }
            }
        }
    }

    override fun requestSync(trigger: SyncTrigger) {
        requests.trySend(trigger)
    }

    override suspend fun syncNow(trigger: SyncTrigger): SyncReport = runLock.withLock { withContext(ioDispatcher) { performSync(trigger) } }

    override suspend fun clearEvents() {
        withContext(ioDispatcher) { eventQueries.clear() }
    }

    private class Counters {
        var pushed = 0
        var pulled = 0
        var conflicts = 0
    }

    private suspend fun performSync(trigger: SyncTrigger): SyncReport {
        state.update { it.copy(isSyncing = true) }
        val counters = Counters()
        try {
            val deviceId = settings.settings.value.deviceId
            for (round in 1..config.maxRoundsPerRun) {
                push(deviceId, counters)
                val replicationReset = pull(deviceId, counters)
                if (!replicationReset && outboxQueries.selectDue(clock.now().toEpochMilliseconds(), 1).executeAsList().isEmpty()) break
            }
            val now = clock.now()
            keyValues.put(KeyValueStore.LAST_SYNCED_AT, now.toEpochMilliseconds().toString())
            if (counters.pushed + counters.pulled > 0 || state.value.lastError != null) {
                logEvent(SyncEventKind.SYNC_COMPLETED, "Synced · ${counters.pushed} sent, ${counters.pulled} received")
            }
            consecutiveOfflineFailures = 0
            retryJob?.cancel()
            state.value = SyncStatus(isSyncing = false, lastSyncedAt = now, lastError = null)
            log.i { "Sync ($trigger) ok: pushed=${counters.pushed} pulled=${counters.pulled} conflicts=${counters.conflicts}" }
            return SyncReport(counters.pushed, counters.pulled, counters.conflicts, error = null)
        } catch (cancellation: CancellationException) {
            state.update { it.copy(isSyncing = false) }
            throw cancellation
        } catch (failure: Exception) {
            val error = failure.toSyncError(clock.now())
            log.w(failure) { "Sync ($trigger) failed: ${error.message}" }
            if (state.value.lastError?.kind != error.kind) logEvent(SyncEventKind.SYNC_FAILED, error.message)
            state.update { it.copy(isSyncing = false, lastError = error) }
            if (error.kind == SyncErrorKind.OFFLINE) {
                backgroundScheduler?.requestSyncWhenOnline()
                scheduleRetry()
            }
            return SyncReport(counters.pushed, counters.pulled, counters.conflicts, error)
        }
    }

    private suspend fun push(
        deviceId: String,
        counters: Counters,
    ) {
        // Snapshot of what is due now; entries re-queued by merges are pushed in the next round.
        val dueIds = outboxQueries.selectDue(clock.now().toEpochMilliseconds(), Long.MAX_VALUE).executeAsList().map { it.expense_id }
        for (batch in dueIds.chunked(config.pushBatchSize)) {
            val inFlight =
                batch.mapNotNull { id ->
                    expenseQueries.selectById(id).executeAsOneOrNull() ?: run {
                        outboxQueries.remove(id)
                        null
                    }
                }
            if (inFlight.isEmpty()) continue
            val response =
                api.push(PushRequest(inFlight.map { PushChange(baseVersion = it.server_version, expense = it.toSnapshot().toDto()) }))
            val sentById = inFlight.associateBy { it.id }
            val orphanedReceipts = mutableListOf<String>()
            database.transaction {
                for (result in response.results) {
                    val sent = sentById[result.id] ?: continue
                    when (result) {
                        is PushResult.Applied -> {
                            onApplied(sent, result.version, orphanedReceipts)
                            counters.pushed++
                        }

                        is PushResult.Conflict -> {
                            val local = expenseQueries.selectById(sent.id).executeAsOneOrNull() ?: continue
                            if (mergeRemote(local, result.current, deviceId, orphanedReceipts)) counters.conflicts++
                        }

                        is PushResult.Rejected -> {
                            onRejected(sent, result.reason)
                        }
                    }
                }
            }
            orphanedReceipts.forEach { receipts.delete(it) }
        }
    }

    private fun onApplied(
        sent: ExpenseEntity,
        version: Long,
        orphanedReceipts: MutableList<String>,
    ) {
        // What we sent is now what the server holds: it becomes the base for future merges.
        expenseQueries.upsertBase(sent.toSnapshot().toBase(version))
        val current = expenseQueries.selectById(sent.id).executeAsOneOrNull()
        when {
            current == null -> {
                outboxQueries.remove(sent.id)
            }

            // Edited again while the push was on the wire: stays queued, now based on `version`.
            current.local_rev != sent.local_rev -> {
                expenseQueries.setServerVersion(version, sent.id)
            }

            current.is_deleted -> {
                purge(current, orphanedReceipts)
            }

            else -> {
                expenseQueries.setServerVersion(version, sent.id)
                outboxQueries.remove(sent.id)
            }
        }
    }

    private fun onRejected(
        sent: ExpenseEntity,
        reason: String,
    ) {
        // An edit made while the push was in flight may already fix the problem, so it stays due.
        val current = expenseQueries.selectById(sent.id).executeAsOneOrNull()
        if (current?.local_rev == sent.local_rev) {
            val retryAt = clock.now() + config.rejectedRetryDelay
            outboxQueries.markRejected(nextAttemptAt = retryAt.toEpochMilliseconds(), error = reason, expenseId = sent.id)
        }
        logEvent(SyncEventKind.REJECTED_BY_SERVER, "\"${sent.title}\" was rejected: $reason", sent.id)
    }

    /** Returns true when the server turned out to be a different data set and replication was reset. */
    private suspend fun pull(
        deviceId: String,
        counters: Counters,
    ): Boolean {
        var cursor = keyValues.get(KeyValueStore.PULL_CURSOR)?.toLongOrNull() ?: 0L
        do {
            val page = api.pull(cursor, config.pullPageSize)
            if (adoptServerEpoch(page.serverEpoch)) return true
            check(!page.hasMore || page.nextCursor > cursor) { "Server did not advance the pull cursor" }
            val orphanedReceipts = mutableListOf<String>()
            database.transaction {
                for (remote in page.changes) {
                    if (applyRemote(remote, deviceId, orphanedReceipts, counters)) counters.pulled++
                }
                keyValues.put(KeyValueStore.PULL_CURSOR, page.nextCursor.toString())
            }
            orphanedReceipts.forEach { receipts.delete(it) }
            cursor = page.nextCursor
        } while (page.hasMore)
        return false
    }

    /**
     * Server versions, merge bases and the pull cursor only mean something for the data set they
     * came from. When the server's epoch changes (another server, or the same one started from
     * scratch), they are forgotten and every local row is uploaded again. Returns true in that case.
     */
    private fun adoptServerEpoch(epoch: String): Boolean {
        val known = keyValues.get(KeyValueStore.SERVER_EPOCH)
        if (known == epoch) return false
        database.transaction {
            keyValues.put(KeyValueStore.SERVER_EPOCH, epoch)
            if (known != null) {
                expenseQueries.forgetServerVersions()
                expenseQueries.deleteAllBases()
                outboxQueries.enqueueAll(clock.now().toEpochMilliseconds())
                keyValues.put(KeyValueStore.PULL_CURSOR, "0")
                logEvent(SyncEventKind.SERVER_CHANGED, "Connected to a different server · uploading everything again")
            }
        }
        return known != null
    }

    /** Returns true when the remote change altered local state. */
    private fun applyRemote(
        remote: VersionedExpenseDto,
        deviceId: String,
        orphanedReceipts: MutableList<String>,
        counters: Counters,
    ): Boolean {
        val snapshot = remote.expense.toSnapshot()
        val local = expenseQueries.selectById(snapshot.id.value).executeAsOneOrNull()
        return when {
            local == null -> {
                if (!snapshot.isDeleted) {
                    expenseQueries.insertOrReplace(
                        snapshot.toEntity(serverVersion = remote.version, localRev = 0, receiptFile = null, createdAt = snapshot.updatedAt),
                    )
                    expenseQueries.upsertBase(snapshot.toBase(remote.version))
                }
                !snapshot.isDeleted
            }

            // Already at or beyond this version (typically the echo of our own push).
            (local.server_version ?: -1L) >= remote.version -> {
                false
            }

            outboxQueries.isQueued(local.id).executeAsOne() == 0L -> {
                fastForward(local, snapshot, remote.version, orphanedReceipts)
                true
            }

            else -> {
                if (mergeRemote(local, remote, deviceId, orphanedReceipts)) counters.conflicts++
                true
            }
        }
    }

    private fun fastForward(
        local: ExpenseEntity,
        remote: ExpenseSnapshot,
        version: Long,
        orphanedReceipts: MutableList<String>,
    ) {
        if (remote.isDeleted) {
            purge(local, orphanedReceipts)
        } else {
            expenseQueries.upsertBase(remote.toBase(version))
            expenseQueries.insertOrReplace(remote.toEntity(version, local.local_rev, local.receipt_file, local.created_at))
        }
    }

    /** Three-way merge of a pending local row with the server copy. Returns true when fields actually conflicted. */
    private fun mergeRemote(
        local: ExpenseEntity,
        remote: VersionedExpenseDto,
        deviceId: String,
        orphanedReceipts: MutableList<String>,
    ): Boolean {
        val remoteSnapshot = remote.expense.toSnapshot()
        val base = expenseQueries.selectBase(local.id).executeAsOneOrNull()?.toSnapshot()
        val merge = ConflictResolver.resolve(base, local.toSnapshot(), remoteSnapshot, deviceId)

        expenseQueries.upsertBase(remoteSnapshot.toBase(remote.version))
        when {
            merge.requiresPush -> {
                expenseQueries
                    .insertOrReplace(merge.merged.toEntity(remote.version, local.local_rev + 1, local.receipt_file, local.created_at))
                outboxQueries.enqueue(local.id, clock.now().toEpochMilliseconds())
            }

            merge.merged.isDeleted -> {
                purge(local, orphanedReceipts)
            }

            else -> {
                outboxQueries.remove(local.id)
                expenseQueries.insertOrReplace(merge.merged.toEntity(remote.version, local.local_rev, local.receipt_file, local.created_at))
            }
        }
        if (merge.conflictingFields.isEmpty()) return false
        logEvent(SyncEventKind.CONFLICT_RESOLVED, describe(local.title, merge), local.id)
        return true
    }

    // The receipt file goes together with the row: a tombstone keeps it, since a conflict can still restore the expense.
    private fun purge(
        local: ExpenseEntity,
        orphanedReceipts: MutableList<String>,
    ) {
        expenseQueries.purge(local.id)
        expenseQueries.deleteBase(local.id)
        outboxQueries.remove(local.id)
        local.receipt_file?.let(orphanedReceipts::add)
    }

    private fun describe(
        title: String,
        merge: MergeResult,
    ): String {
        val fields = merge.conflictingFields.joinToString { it.name.lowercase().replace('_', ' ') }
        return when (merge.outcome) {
            MergeOutcome.TOOK_REMOTE -> "\"$title\": kept the newer change from another device ($fields)"
            MergeOutcome.KEPT_LOCAL -> "\"$title\": kept the newer change from this device ($fields)"
            MergeOutcome.MERGED -> "\"$title\": merged edits from both devices; $fields resolved by newest edit"
        }
    }

    private fun logEvent(
        kind: SyncEventKind,
        message: String,
        expenseId: String? = null,
    ) {
        eventQueries.insert(clock.now(), kind, message, expenseId)
        eventQueries.trimTo(config.maxLoggedEvents)
    }

    private fun scheduleRetry() {
        consecutiveOfflineFailures++
        val exponent = (consecutiveOfflineFailures - 1).coerceAtMost(10)
        val backoff = (config.offlineRetryBase.inWholeMilliseconds shl exponent).milliseconds.coerceAtMost(config.offlineRetryMax)
        retryJob?.cancel()
        retryJob =
            scope.launch {
                delay(backoff)
                requestSync(SyncTrigger.RETRY)
            }
    }
}

internal fun Throwable.toSyncError(at: Instant): SyncError =
    when (this) {
        is ResponseException -> {
            SyncError(SyncErrorKind.SERVER, "Server error (HTTP ${response.status.value})", at)
        }

        // Includes Ktor's HttpRequestTimeoutException.
        is IOException -> {
            SyncError(
                SyncErrorKind.OFFLINE,
                "Server unreachable — changes are saved on this device and will sync automatically",
                at,
            )
        }

        is UnsupportedRemoteDataException -> {
            SyncError(SyncErrorKind.INCOMPATIBLE, "Some synced data needs a newer version of the app", at)
        }

        is SerializationException -> {
            SyncError(SyncErrorKind.UNKNOWN, "Unexpected response from the server", at)
        }

        else -> {
            SyncError(SyncErrorKind.UNKNOWN, message ?: this::class.simpleName ?: "Unknown error", at)
        }
    }
