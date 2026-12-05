package de.mymadworld.sshactions.security

import android.app.KeyguardManager
import android.content.Context
import androidx.annotation.StringRes
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import de.mymadworld.sshactions.R

private const val ALLOWED_AUTHENTICATORS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

/**
 * Ist auf dem Handy eine Displaysperre (PIN, Muster, Passwort) eingerichtet?
 * Einziges Kriterium für „keine Displaysperre“. Lässt es sich nicht feststellen,
 * gilt das Handy als gesichert (dann gelten die normalen Sperren).
 */
fun isDeviceSecure(context: Context): Boolean =
    context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure ?: true

/**
 * Verlangt Fingerabdruck oder Geräte-PIN.
 * reason steht als Untertitel in der Abfrage, z. B. "Zum Bearbeiten der action".
 * noScreenLockMessage: Meldung, wenn keine Displaysperre eingerichtet ist
 * (beim Ausführen gesperrter actions ein eigener Text).
 */
fun requestUnlock(
    activity: FragmentActivity,
    reason: String,
    onSuccess: () -> Unit,
    onFailure: (String) -> Unit,
    @StringRes noScreenLockMessage: Int = R.string.unlock_no_screen_lock
) {
    val status = BiometricManager.from(activity).canAuthenticate(ALLOWED_AUTHENTICATORS)
    if (status != BiometricManager.BIOMETRIC_SUCCESS) {
        onFailure(activity.getString(noScreenLockMessage))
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