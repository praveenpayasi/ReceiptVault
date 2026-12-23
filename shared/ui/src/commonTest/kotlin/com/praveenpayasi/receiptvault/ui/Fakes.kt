package com.praveenpayasi.receiptvault.ui

import com.praveenpayasi.receiptvault.domain.model.Category
import com.praveenpayasi.receiptvault.domain.model.Expense
import com.praveenpayasi.receiptvault.domain.model.ExpenseId
import com.praveenpayasi.receiptvault.domain.model.ExpenseQuery
import com.praveenpayasi.receiptvault.domain.model.SyncState
import com.praveenpayasi.receiptvault.domain.money.Currency
import com.praveenpayasi.receiptvault.domain.money.Money
import com.praveenpayasi.receiptvault.domain.platform.AuthenticationResult
import com.praveenpayasi.receiptvault.domain.platform.BackgroundSyncScheduler
import com.praveenpayasi.receiptvault.domain.platform.BackgroundSyncState
import com.praveenpayasi.receiptvault.domain.platform.BackgroundSyncStatus
import com.praveenpayasi.receiptvault.domain.platform.BiometricAuthenticator
import com.praveenpayasi.receiptvault.domain.platform.BiometricCapability
import com.praveenpayasi.receiptvault.domain.platform.ReceiptScanResult
import com.praveenpayasi.receiptvault.domain.platform.ReceiptScanner
import com.praveenpayasi.receiptvault.domain.repository.AppSettings
import com.praveenpayasi.receiptvault.domain.repository.ExpenseRepository
import com.praveenpayasi.receiptvault.domain.repository.ReceiptStore
import com.praveenpayasi.receiptvault.domain.repository.ServerUrl
import com.praveenpayasi.receiptvault.domain.repository.SettingsRepository
import com.praveenpayasi.receiptvault.domain.repository.SyncRepository
import com.praveenpayasi.receiptvault.domain.rules.ValidatedExpense
import com.praveenpayasi.receiptvault.domain.sync.SyncEvent
import com.praveenpayasi.receiptvault.domain.sync.SyncReport
import com.praveenpayasi.receiptvault.domain.sync.SyncStatus
import com.praveenpayasi.receiptvault.domain.sync.SyncTrigger
import com.praveenpayasi.receiptvault.domain.time.TodayProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.datetime.LocalDate
import kotlin.time.Clock
import kotlin.time.Instant

val TODAY = LocalDate(2026, 12, 20)
val NOW: Instant = Instant.parse("2026-12-20T09:00:00Z")

class FakeClock(
    var now: Instant = NOW,
) : Clock {
    override fun now(): Instant = now
}

val fixedToday = TodayProvider { TODAY }

fun expense(
    title: String,
    amountMinor: Long,
    category: Category = Category.FOOD,
    spentOn: LocalDate = TODAY,
) = ValidatedExpense(title, Money(amountMinor, Currency.INR), category, spentOn, null)

/** Keeps a WhileSubscribed state flow hot for the duration of the test. */
@OptIn(ExperimentalCoroutinesApi::class)
fun TestScope.keepActive(flow: Flow<*>) {
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { flow.collect {} }
}

class FakeExpenseRepository : ExpenseRepository {
    val items = MutableStateFlow<List<Expense>>(emptyList())
    val queries = mutableListOf<ExpenseQuery>()

    /** Thrown by the next write, e.g. a full disk. */
    var writeFailure: Exception? = null

    /** When set, writes wait for it, which keeps a save "in progress". */
    var writeGate: CompletableDeferred<Unit>? = null

    override fun observeExpense(id: ExpenseId): Flow<Expense?> = items.map { list -> list.firstOrNull { it.id == id } }

    override fun observeBetween(
        from: LocalDate,
        to: LocalDate,
    ): Flow<List<Expense>> = items.map { list -> list.filter { it.spentOn in from..to }.sortedByDescending(Expense::spentOn) }

    override fun search(query: ExpenseQuery): Flow<List<Expense>> {
        queries += query
        return items.map { list ->
            list.filter { expense ->
                (query.text.isBlank() || expense.title.contains(query.text, ignoreCase = true)) &&
                    (query.categories.isEmpty() || expense.category in query.categories) &&
                    (query.from == null || expense.spentOn >= query.from!!) &&
                    (query.to == null || expense.spentOn <= query.to!!)
            }
        }
    }

    override suspend fun create(
        expense: ValidatedExpense,
        receiptFileName: String?,
    ): Expense {
        beforeWrite()
        return expense.toExpense(ExpenseId.generate(), receiptFileName).also { created -> items.update { it + created } }
    }

    override suspend fun update(
        id: ExpenseId,
        expense: ValidatedExpense,
        receiptFileName: String?,
    ): Expense {
        beforeWrite()
        if (items.value.none { it.id == id }) throw NoSuchElementException("Expense $id does not exist")
        return expense.toExpense(id, receiptFileName).also { updated ->
            items.update { list -> list.map { if (it.id == id) updated else it } }
        }
    }

    override suspend fun delete(id: ExpenseId) {
        beforeWrite()
        items.update { list -> list.filterNot { it.id == id } }
    }

    private suspend fun beforeWrite() {
        writeGate?.await()
        writeFailure?.let {
            writeFailure = null
            throw it
        }
    }

    private fun ValidatedExpense.toExpense(
        id: ExpenseId,
        receipt: String?,
    ) = Expense(id, title, amount, category, spentOn, note, receipt, NOW, NOW, SyncState.PENDING)
}

class FakeSyncRepository : SyncRepository {
    override val status = MutableStateFlow(SyncStatus())
    override val pendingChanges = MutableStateFlow(0)
    override val events = MutableStateFlow<List<SyncEvent>>(emptyList())
    val requests = mutableListOf<SyncTrigger>()
    var nextReport = SyncReport(0, 0, 0, null)

    override suspend fun syncNow(trigger: SyncTrigger): SyncReport = nextReport.also { requests += trigger }

    override fun requestSync(trigger: SyncTrigger) {
        requests += trigger
    }

    override suspend fun clearEvents() {
        events.value = emptyList()
    }
}

class FakeSettingsRepository(
    initial: AppSettings =
        AppSettings(
            "http://127.0.0.1:8080",
            Currency.INR,
            biometricLockEnabled = false,
            backgroundSyncEnabled = true,
            deviceId = "device-1",
        ),
) : SettingsRepository {
    override val settings: MutableStateFlow<AppSettings> = MutableStateFlow(initial)

    override suspend fun setServerUrl(url: String): Boolean {
        val normalized = ServerUrl.normalize(url) ?: return false
        settings.update { it.copy(serverUrl = normalized) }
        return true
    }

    override suspend fun setHomeCurrency(currency: Currency) = settings.update { it.copy(homeCurrency = currency) }

    override suspend fun setBiometricLockEnabled(enabled: Boolean) = settings.update { it.copy(biometricLockEnabled = enabled) }

    override suspend fun setBackgroundSyncEnabled(enabled: Boolean) = settings.update { it.copy(backgroundSyncEnabled = enabled) }
}

class FakeReceiptStore : ReceiptStore {
    val files = mutableSetOf<String>()
    private var counter = 0

    override suspend fun save(jpegBytes: ByteArray): String = "receipt-${++counter}.jpg".also { files += it }

    override fun absolutePath(fileName: String): String = "/receipts/$fileName"

    override suspend fun delete(fileName: String) {
        files -= fileName
    }
}

class FakeReceiptScanner(
    private val store: FakeReceiptStore,
) : ReceiptScanner {
    var nextResult: (suspend () -> ReceiptScanResult)? = null

    override suspend fun scan(): ReceiptScanResult = nextResult?.invoke() ?: ReceiptScanResult.Success(store.save(byteArrayOf(1)))
}

class FakeBiometricAuthenticator : BiometricAuthenticator {
    var capability = BiometricCapability(isAvailable = true, methodName = "Face ID")
    var nextResult: AuthenticationResult = AuthenticationResult.Success
    var prompts = 0

    override fun capability(): BiometricCapability = capability

    override suspend fun authenticate(reason: String): AuthenticationResult = nextResult.also { prompts++ }
}

class FakeBackgroundScheduler : BackgroundSyncScheduler {
    override val status: StateFlow<BackgroundSyncStatus> = MutableStateFlow(BackgroundSyncStatus(BackgroundSyncState.ENABLED, "test"))
    var enabled: Boolean? = null

    override fun setEnabled(enabled: Boolean) {
        this.enabled = enabled
    }

    override fun requestSyncWhenOnline() = Unit
}
