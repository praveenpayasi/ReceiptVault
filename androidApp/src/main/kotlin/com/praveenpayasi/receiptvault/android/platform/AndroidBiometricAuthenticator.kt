package com.praveenpayasi.receiptvault.android.platform

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import com.praveenpayasi.receiptvault.domain.platform.AuthenticationResult
import com.praveenpayasi.receiptvault.domain.platform.BiometricAuthenticator
import com.praveenpayasi.receiptvault.domain.platform.BiometricCapability
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * AndroidX BiometricPrompt. An app lock is not a crypto operation, so Class 2 biometrics with the
 * device credential as fallback are enough, and that combination works on every supported API level.
 */
class AndroidBiometricAuthenticator(
    private val context: Context,
    private val activities: CurrentActivityTracker,
) : BiometricAuthenticator {
    override fun capability(): BiometricCapability {
        val method = "Fingerprint, face or screen lock"
        return when (BiometricManager.from(context).canAuthenticate(ALLOWED_AUTHENTICATORS)) {
            BiometricManager.BIOMETRIC_SUCCESS -> {
                BiometricCapability(isAvailable = true, methodName = method)
            }

            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED,
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE,
            BiometricManager.BIOMETRIC_ERROR_UNSUPPORTED,
            -> {
                BiometricCapability(false, method, "No fingerprint, face or screen lock is set up on this device", isSetUp = false)
            }

            BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED -> {
                BiometricCapability(false, method, "A security update is required", isSetUp = true)
            }

            else -> {
                BiometricCapability(false, method, "Device authentication is temporarily unavailable", isSetUp = true)
            }
        }
    }

    override suspend fun authenticate(reason: String): AuthenticationResult =
        withContext<AuthenticationResult>(Dispatchers.Main) {
            val activity = activities.current ?: return@withContext AuthenticationResult.Failure("No visible screen to show the prompt")
            suspendCancellableCoroutine<AuthenticationResult> { continuation ->
                val prompt =
                    BiometricPrompt(
                        activity,
                        ContextCompat.getMainExecutor(activity),
                        object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                if (continuation.isActive) continuation.resume(AuthenticationResult.Success)
                            }

                            override fun onAuthenticationError(
                                errorCode: Int,
                                errString: CharSequence,
                            ) {
                                val outcome =
                                    when (errorCode) {
                                        BiometricPrompt.ERROR_USER_CANCELED,
                                        BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                                        BiometricPrompt.ERROR_CANCELED,
                                        -> AuthenticationResult.Cancelled

                                        else -> AuthenticationResult.Failure(errString.toString())
                                    }
                                if (continuation.isActive) continuation.resume(outcome)
                            }
                            // onAuthenticationFailed = one rejected attempt; the system prompt stays open.
                        },
                    )
                prompt.authenticate(
                    BiometricPrompt.PromptInfo
                        .Builder()
                        .setTitle("ReceiptVault")
                        .setSubtitle(reason)
                        .setAllowedAuthenticators(ALLOWED_AUTHENTICATORS)
                        .build(),
                )
                continuation.invokeOnCancellation { prompt.cancelAuthentication() }
            }
        }
}

/** Class 2 biometrics with the device PIN, pattern or password as fallback. */
const val ALLOWED_AUTHENTICATORS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL
