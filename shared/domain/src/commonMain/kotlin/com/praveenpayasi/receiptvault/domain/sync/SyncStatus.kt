package com.praveenpayasi.receiptvault.domain.sync

import com.praveenpayasi.receiptvault.domain.model.ExpenseId
import kotlin.time.Instant

/** What started a sync run — recorded for diagnostics and shown on the Sync screen. */
enum class SyncTrigger {
    APP_START,
    LOCAL_CHANGE,
    MANUAL,
    FOREGROUND,
    BACKGROUND,
    SETTINGS_CHANGED,

    /** Automatic retry with exponential backoff after the server was unreachable. */
    RETRY,
}

enum class SyncErrorKind {
    /** Server unreachable (no network, DNS, timeout). Changes stay queued; retried automatically. */
    OFFLINE,

    /** Server answered with an error status. */
    SERVER,

    /** The server sent data this app version cannot represent; an app update is needed. */
    INCOMPATIBLE,

    /** Anything unexpected (bad payload, programming error). */
    UNKNOWN,
}

data class SyncError(
    val kind: SyncErrorKind,
    val message: String,
    val at: Instant,
)

/** Observable state of the sync engine. */
data class SyncStatus(
    val isSyncing: Boolean = false,
    val lastSyncedAt: Instant? = null,
    val lastError: SyncError? = null,
)

/** Result of one sync run. */
data class SyncReport(
    val pushed: Int,
    val pulled: Int,
    val conflictsResolved: Int,
    val error: SyncError?,
) {
    val isSuccess: Boolean get() = error == null
}

enum class SyncEventKind {
    SYNC_COMPLETED,
    SYNC_FAILED,
    CONFLICT_RESOLVED,
    REJECTED_BY_SERVER,

    /** The server is a different data set than before, so everything was uploaded again. */
    SERVER_CHANGED,
}

/** An entry in the sync activity log shown on the Sync & Settings screen. */
data class SyncEvent(
    val id: Long,
    val at: Instant,
    val kind: SyncEventKind,
    val message: String,
    val expenseId: ExpenseId?,
)
