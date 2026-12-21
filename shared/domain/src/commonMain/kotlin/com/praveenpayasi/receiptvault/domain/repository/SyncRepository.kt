package com.praveenpayasi.receiptvault.domain.repository

import com.praveenpayasi.receiptvault.domain.sync.SyncEvent
import com.praveenpayasi.receiptvault.domain.sync.SyncReport
import com.praveenpayasi.receiptvault.domain.sync.SyncStatus
import com.praveenpayasi.receiptvault.domain.sync.SyncTrigger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Entry point to the sync engine for UI and platform schedulers. */
interface SyncRepository {
    val status: StateFlow<SyncStatus>

    /** Number of local changes waiting in the outbox. */
    val pendingChanges: Flow<Int>

    /** Most recent sync activity, newest first. */
    val events: Flow<List<SyncEvent>>

    /**
     * Runs a push/pull cycle now. Cycles never overlap: a call made while one is running waits
     * for it and then runs its own, so the result always includes changes made before the call.
     */
    suspend fun syncNow(trigger: SyncTrigger): SyncReport

    /** Fire-and-forget, debounced sync request — used after local edits. */
    fun requestSync(trigger: SyncTrigger)

    suspend fun clearEvents()
}
