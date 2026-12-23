package com.praveenpayasi.receiptvault.android.platform

import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CompletableDeferred

/**
 * Activity Result launchers must be registered while the activity is being created, but the scanner
 * is called later from a coroutine. The activity registers once in `onCreate`; callers suspend until
 * the result arrives. After a configuration change the new activity re-registers under the same key,
 * so an in-flight result is still delivered.
 */
class IntentSenderResultBridge {
    private var launcher: ActivityResultLauncher<IntentSenderRequest>? = null
    private var pending: CompletableDeferred<ActivityResult>? = null

    fun register(activity: ComponentActivity) {
        val registered =
            activity.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
                pending?.complete(result)
                pending = null
            }
        launcher = registered
        // This bridge outlives the activity: drop its launcher so the destroyed activity can be collected.
        activity.lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onDestroy(owner: LifecycleOwner) {
                    if (launcher === registered) launcher = null
                }
            },
        )
    }

    suspend fun launch(request: IntentSenderRequest): ActivityResult {
        val activeLauncher = checkNotNull(launcher) { "No activity registered for results" }
        val deferred = CompletableDeferred<ActivityResult>()
        pending?.cancel()
        pending = deferred
        activeLauncher.launch(request)
        return deferred.await()
    }
}
