package com.praveenpayasi.receiptvault.data

import com.praveenpayasi.receiptvault.data.local.createDatabase
import com.praveenpayasi.receiptvault.data.remote.SyncApi
import com.praveenpayasi.receiptvault.data.repository.KeyValueSettingsRepository
import com.praveenpayasi.receiptvault.data.repository.OfflineFirstExpenseRepository
import com.praveenpayasi.receiptvault.data.repository.SettingsDefaults
import com.praveenpayasi.receiptvault.data.sync.SyncConfig
import com.praveenpayasi.receiptvault.data.sync.SyncEngine
import com.praveenpayasi.receiptvault.domain.model.Category
import com.praveenpayasi.receiptvault.domain.money.Currency
import com.praveenpayasi.receiptvault.domain.money.Money
import com.praveenpayasi.receiptvault.domain.platform.BackgroundSyncScheduler
import com.praveenpayasi.receiptvault.domain.platform.BackgroundSyncState
import com.praveenpayasi.receiptvault.domain.platform.BackgroundSyncStatus
import com.praveenpayasi.receiptvault.domain.repository.ReceiptStore
import com.praveenpayasi.receiptvault.domain.rules.ValidatedExpense
import com.praveenpayasi.receiptvault.protocol.ExpenseDto
import com.praveenpayasi.receiptvault.protocol.PullResponse
import com.praveenpayasi.receiptvault.protocol.PushChange
import com.praveenpayasi.receiptvault.protocol.PushRequest
import com.praveenpayasi.receiptvault.protocol.PushResponse
import com.praveenpayasi.receiptvault.protocol.SyncLedger
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.LocalDate
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class FakeClock(
    var current: Instant = Instant.parse("2026-12-20T09:00:00Z"),
) : Clock {
    override fun now(): Instant = current

    fun advanceBy(duration: Duration) {
        current += duration
    }
}

/** In-memory server with the real protocol rules ([SyncLedger]) plus failure injection. */
class FakeSyncServer : SyncApi {
    private var epochs = 1
    private var ledger = SyncLedger(epoch = "epoch-1")

    /** Thrown before the request is processed (server unreachable). */
    var unreachable: Exception? = null

    /** Thrown after a push was applied (the response is lost on the way back). */
    var loseNextPushResponse: Exception? = null

    /** Runs while a push is "on the wire", after the server applied it. */
    var duringPush: (suspend () -> Unit)? = null

    /** Server-side validation of pushed payloads; accepts everything by default. */
    var violationOf: (ExpenseDto) -> String? = { null }

    var pullRequests = 0
        private set

    val size: Int get() = ledger.size

    fun stored(id: String): ExpenseDto? = ledger[id]?.expense

    fun versionOf(id: String): Long? = ledger[id]?.version

    /** Stores [expense] as if some other device had pushed it. */
    fun seed(expense: ExpenseDto) {
        ledger.push(PushChange(baseVersion = null, expense = expense))
    }

    /** Forgets everything, like a reinstalled server or a different one at the same address. */
    fun startOver() {
        ledger = SyncLedger(epoch = "epoch-${++epochs}")
    }

    override suspend fun push(request: PushRequest): PushResponse {
        unreachable?.let { throw it }
        val results = request.changes.map { ledger.push(it, violationOf) }
        duringPush?.invoke()
        loseNextPushResponse?.let {
            loseNextPushResponse = null
            throw it
        }
        return PushResponse(results)
    }

    override suspend fun pull(
        cursor: Long,
        limit: Int,
    ): PullResponse {
        unreachable?.let { throw it }
        pullRequests++
        return ledger.pull(cursor, limit)
    }
}

class FakeReceiptStore : ReceiptStore {
    val files = mutableMapOf<String, ByteArray>()
    private var counter = 0

    override suspend fun save(jpegBytes: ByteArray): String = "receipt-${++counter}.jpg".also { files[it] = jpegBytes }

    override fun absolutePath(fileName: String): String = "/receipts/$fileName"

    override suspend fun delete(fileName: String) {
        files.remove(fileName)
    }
}

class FakeBackgroundScheduler : BackgroundSyncScheduler {
    var syncWhenOnlineRequests = 0
    override val status: StateFlow<BackgroundSyncStatus> = MutableStateFlow(BackgroundSyncStatus(BackgroundSyncState.ENABLED, "test"))

    override fun setEnabled(enabled: Boolean) = Unit

    override fun requestSyncWhenOnline() {
        syncWhenOnlineRequests++
    }
}

// Automatic, debounced syncs are effectively off so that tests drive sync explicitly.
val manualSyncOnly = SyncConfig(requestDebounce = 24.hours, offlineRetryBase = 24.hours)

/** One installation of the app: its own database, settings, repository and sync engine. */
class TestDevice(
    server: SyncApi,
    val clock: FakeClock,
    dispatcher: CoroutineDispatcher,
    scope: CoroutineScope,
    config: SyncConfig = manualSyncOnly,
) {
    val database = createDatabase(createTestDriver())
    val settings = KeyValueSettingsRepository(database, SettingsDefaults("http://localhost", Currency.INR), dispatcher)
    val receipts = FakeReceiptStore()
    val scheduler = FakeBackgroundScheduler()
    val sync = SyncEngine(database, server, settings, receipts, scheduler, clock, dispatcher, scope, config)
    val expenses = OfflineFirstExpenseRepository(database, settings, sync, receipts, clock, dispatcher)
}

fun validExpense(
    title: String = "Lunch",
    amountMinor: Long = 250_00,
    category: Category = Category.FOOD,
    spentOn: LocalDate = LocalDate(2026, 12, 18),
    note: String? = null,
) = ValidatedExpense(title, Money(amountMinor, Currency.INR), category, spentOn, note)

fun remoteExpense(
    id: String,
    title: String = "From the web",
    category: String = "FOOD",
) = ExpenseDto(id, title, 120_00, "INR", category, "2026-12-18", updatedAtMillis = 1_000, updatedBy = "web")
