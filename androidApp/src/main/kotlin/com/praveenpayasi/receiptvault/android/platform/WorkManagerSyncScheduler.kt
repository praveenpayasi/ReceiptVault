package com.praveenpayasi.receiptvault.android.platform

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.praveenpayasi.receiptvault.domain.platform.BackgroundSyncScheduler
import com.praveenpayasi.receiptvault.domain.platform.BackgroundSyncState
import com.praveenpayasi.receiptvault.domain.platform.BackgroundSyncStatus
import com.praveenpayasi.receiptvault.domain.repository.SyncRepository
import com.praveenpayasi.receiptvault.domain.sync.SyncTrigger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.TimeUnit

/**
 * WorkManager: a periodic sync (15 min is the platform minimum) plus a one-off "catch-up" sync that
 * runs as soon as the device is back online after a failed attempt, even if the app was closed.
 */
class WorkManagerSyncScheduler(
    context: Context,
) : BackgroundSyncScheduler {
    private val workManager = WorkManager.getInstance(context)
    private val enabled = MutableStateFlow(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val needsNetwork = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    override val status: StateFlow<BackgroundSyncStatus> =
        combine(enabled, workManager.getWorkInfosForUniqueWorkFlow(PERIODIC_WORK)) { isEnabled, infos ->
            if (!isEnabled) {
                BackgroundSyncStatus.Off
            } else {
                val next = infos.firstOrNull()?.nextScheduleTimeMillis?.takeIf { it in 1 until Long.MAX_VALUE }
                val nextText = next?.let { " · next ≈ ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it))}" }.orEmpty()
                BackgroundSyncStatus(BackgroundSyncState.ENABLED, "WorkManager · every 15 min when online$nextText")
            }
        }.stateIn(scope, SharingStarted.Eagerly, BackgroundSyncStatus(BackgroundSyncState.DISABLED, "Checking…"))

    override fun setEnabled(enabled: Boolean) {
        this.enabled.value = enabled
        if (enabled) {
            val request =
                PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
                    .setConstraints(needsNetwork)
                    .build()
            workManager.enqueueUniquePeriodicWork(PERIODIC_WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
        } else {
            workManager.cancelUniqueWork(PERIODIC_WORK)
        }
    }

    override fun requestSyncWhenOnline() {
        if (!enabled.value) return
        val request = OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(needsNetwork).build()
        workManager.enqueueUniqueWork(CATCH_UP_WORK, ExistingWorkPolicy.KEEP, request)
    }

    private companion object {
        const val PERIODIC_WORK = "receiptvault-periodic-sync"
        const val CATCH_UP_WORK = "receiptvault-catch-up-sync"
    }
}

class SyncWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params),
    KoinComponent {
    private val sync: SyncRepository by inject()

    // No Result.retry(): the periodic work comes back within 15 minutes and the app retries while it is open.
    override suspend fun doWork(): Result {
        sync.syncNow(SyncTrigger.BACKGROUND)
        return Result.success()
    }
}
