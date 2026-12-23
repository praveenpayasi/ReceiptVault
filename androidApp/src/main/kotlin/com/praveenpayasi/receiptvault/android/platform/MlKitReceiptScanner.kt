package com.praveenpayasi.receiptvault.android.platform

import android.app.Activity
import android.content.Context
import androidx.activity.result.IntentSenderRequest
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.praveenpayasi.receiptvault.domain.platform.ReceiptScanResult
import com.praveenpayasi.receiptvault.domain.platform.ReceiptScanner
import com.praveenpayasi.receiptvault.domain.repository.ReceiptStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/** ML Kit Document Scanner. Google Play services shows the camera UI, so no CAMERA permission is needed. */
class MlKitReceiptScanner(
    private val context: Context,
    private val activities: CurrentActivityTracker,
    private val results: IntentSenderResultBridge,
    private val receipts: ReceiptStore,
) : ReceiptScanner {
    private val options =
        GmsDocumentScannerOptions
            .Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(1)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()

    override suspend fun scan(): ReceiptScanResult {
        val activity = activities.current ?: return ReceiptScanResult.Failure("No visible screen to show the scanner")
        val intentSender =
            try {
                GmsDocumentScanning.getClient(options).getStartScanIntent(activity).await()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                return ReceiptScanResult.Failure(failure.message ?: "Document scanner unavailable on this device")
            }

        val result = results.launch(IntentSenderRequest.Builder(intentSender).build())
        if (result.resultCode != Activity.RESULT_OK) return ReceiptScanResult.Cancelled

        val page =
            GmsDocumentScanningResult.fromActivityResultIntent(result.data)?.pages?.firstOrNull()
                ?: return ReceiptScanResult.Failure("No page was captured")
        val bytes =
            withContext(Dispatchers.IO) {
                // Not the activity's resolver: the activity may have been recreated while scanning.
                context.applicationContext.contentResolver
                    .openInputStream(page.imageUri)
                    ?.use { it.readBytes() }
            } ?: return ReceiptScanResult.Failure("Could not read the scanned image")
        return ReceiptScanResult.Success(receipts.save(bytes))
    }
}
