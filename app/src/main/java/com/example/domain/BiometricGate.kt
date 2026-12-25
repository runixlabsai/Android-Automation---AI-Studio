package com.example.domain

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.data.findActivity

/**
 * Biometric / device-credential confirmation helper with an optional expiring unlock window
 * (default 5 minutes) for active triage sessions.
 * Falls back gracefully if the device/emulator has no enrolled biometrics or lock screen.
 */
object BiometricGate {
    private const val ALLOWED_AUTHENTICATORS =
        BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL

    const val DEFAULT_UNLOCK_WINDOW_MS = 5 * 60 * 1000L

    @Volatile
    private var lastUnlockEpochMs: Long = 0L

    fun isAvailable(context: Context): Boolean {
        val manager = BiometricManager.from(context)
        return manager.canAuthenticate(ALLOWED_AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun isWithinUnlockWindow(windowMs: Long = DEFAULT_UNLOCK_WINDOW_MS): Boolean {
        val last = lastUnlockEpochMs
        return last > 0L && (System.currentTimeMillis() - last) < windowMs
    }

    fun clearUnlockWindow() {
        lastUnlockEpochMs = 0L
    }

    fun authenticateOrProceed(
        context: Context,
        title: String,
        subtitle: String,
        honorUnlockWindow: Boolean = true,
        unlockWindowMs: Long = DEFAULT_UNLOCK_WINDOW_MS,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (honorUnlockWindow && isWithinUnlockWindow(unlockWindowMs)) {
            onSuccess()
            return
        }
        val activity = context.findActivity() as? FragmentActivity
        if (activity == null || !isAvailable(context)) {
            onSuccess()
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    lastUnlockEpochMs = System.currentTimeMillis()
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    onError(errString.toString())
                }
            }
        )

        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(ALLOWED_AUTHENTICATORS)
            .build()

        prompt.authenticate(info)
    }
}
