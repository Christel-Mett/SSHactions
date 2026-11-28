package de.mymadworld.sshactions.security

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import de.mymadworld.sshactions.R

private const val ALLOWED_AUTHENTICATORS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

/**
 * Verlangt Fingerabdruck oder Geräte-PIN.
 * reason steht als Untertitel in der Abfrage, z. B. "Zum Bearbeiten der action".
 */
fun requestUnlock(
    activity: FragmentActivity,
    reason: String,
    onSuccess: () -> Unit,
    onFailure: (String) -> Unit
) {
    val status = BiometricManager.from(activity).canAuthenticate(ALLOWED_AUTHENTICATORS)
    if (status != BiometricManager.BIOMETRIC_SUCCESS) {
        onFailure(activity.getString(R.string.unlock_no_screen_lock))
        return
    }

    val prompt = BiometricPrompt(
        activity,
        ContextCompat.getMainExecutor(activity),
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(
                result: BiometricPrompt.AuthenticationResult
            ) {
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                onFailure(errString.toString())
            }
        }
    )

    val promptInfo = BiometricPrompt.PromptInfo.Builder()
        .setTitle(activity.getString(R.string.unlock_title))
        .setSubtitle(reason)
        .setAllowedAuthenticators(ALLOWED_AUTHENTICATORS)
        .build()

    prompt.authenticate(promptInfo)
}