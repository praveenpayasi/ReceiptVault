package com.praveenpayasi.receiptvault.ui

import com.praveenpayasi.receiptvault.domain.platform.AuthenticationResult
import com.praveenpayasi.receiptvault.domain.platform.BackgroundSyncScheduler
import com.praveenpayasi.receiptvault.domain.platform.BackgroundSyncState
import com.praveenpayasi.receiptvault.domain.platform.BackgroundSyncStatus
import com.praveenpayasi.receiptvault.domain.platform.BiometricAuthenticator
import com.praveenpayasi.receiptvault.domain.platform.BiometricCapability
import com.praveenpayasi.receiptvault.domain.platform.ReceiptScanResult
import com.praveenpayasi.receiptvault.domain.platform.ReceiptScanner
import com.praveenpayasi.receiptvault.domain.repository.ReceiptStore
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.posix.memcpy
import kotlin.coroutines.resume

/*
 * Swift cannot implement Kotlin `suspend` functions, so each native capability is exposed to Swift
 * as a small callback-based bridge protocol. The adapters below turn those callbacks into the
 * coroutine-based domain ports, so shared code never knows it is talking to Swift.
 */

/** Implemented in Swift with VisionKit (falls back to PHPicker where the camera is unavailable). */
interface ReceiptScannerBridge {
    /** Calls [onResult] once on the main thread: JPEG data, an error message, or both null when cancelled. */
    fun scanReceipt(onResult: (jpegData: NSData?, errorMessage: String?) -> Unit)
}

/** Implemented in Swift with LocalAuthentication. */
interface BiometricBridge {
    fun capability(): BiometricCapability

    fun authenticate(
        reason: String,
        onResult: (AuthenticationResult) -> Unit,
    )
}

/** Implemented in Swift with BGTaskScheduler. */
interface BackgroundSyncBridge {
    /** Submits the next background refresh; returns null when scheduled or a human readable reason. */
    fun schedule(): String?

    fun cancel()
}

internal class IosReceiptScanner(
    private val bridge: ReceiptScannerBridge,
    private val receipts: ReceiptStore,
) : ReceiptScanner {
    override suspend fun scan(): ReceiptScanResult {
        val (data, error) =
            withContext(Dispatchers.Main) {
                suspendCancellableCoroutine { continuation ->
                    bridge.scanReceipt { data, error -> if (continuation.isActive) continuation.resume(data to error) }
                }
            }
        return when {
            data != null -> ReceiptScanResult.Success(receipts.save(data.toByteArray()))
            error != null -> ReceiptScanResult.Failure(error)
            else -> ReceiptScanResult.Cancelled
        }
    }
}

internal class IosBiometricAuthenticator(
    private val bridge: BiometricBridge,
) : BiometricAuthenticator {
    override fun capability(): BiometricCapability = bridge.capability()

    override suspend fun authenticate(reason: String): AuthenticationResult =
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { continuation ->
                bridge.authenticate(reason) { result -> if (continuation.isActive) continuation.resume(result) }
            }
        }
}

internal class IosBackgroundSyncScheduler(
    private val bridge: BackgroundSyncBridge,
) : BackgroundSyncScheduler {
    private val state = MutableStateFlow(BackgroundSyncStatus.Off)
    override val status: StateFlow<BackgroundSyncStatus> = state.asStateFlow()
    private var enabled = false

    override fun setEnabled(enabled: Boolean) {
        this.enabled = enabled
        if (!enabled) {
            bridge.cancel()
            state.value = BackgroundSyncStatus.Off
            return
        }
        state.value =
            when (val problem = bridge.schedule()) {
                null -> BackgroundSyncStatus(BackgroundSyncState.ENABLED, "BGTaskScheduler app refresh · iOS picks the time based on usage")
                else -> BackgroundSyncStatus(BackgroundSyncState.UNAVAILABLE, problem)
            }
    }

    override fun requestSyncWhenOnline() {
        if (enabled) bridge.schedule()
    }
}

@OptIn(ExperimentalForeignApi::class)
internal fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    val bytes = ByteArray(size)
    if (size > 0) bytes.usePinned { pinned -> memcpy(pinned.addressOf(0), this.bytes, length) }
    return bytes
}
