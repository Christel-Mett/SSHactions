package de.mymadworld.sshactions.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import de.mymadworld.sshactions.R
import de.mymadworld.sshactions.data.db.AppDatabase
import de.mymadworld.sshactions.security.requestUnlock
import de.mymadworld.sshactions.ssh.ActionExecutor
import de.mymadworld.sshactions.ssh.ActionStatus
import de.mymadworld.sshactions.ui.settings.AppSettings
import kotlinx.coroutines.launch

/**
 * Durchsichtige Activity für gesperrte actions im Widget: Bei JEDEM Antippen erst Fingerabdruck
 * oder Geräte-PIN, danach ausführen (derselbe Weg wie ungesperrte Widgets, WidgetRun).
 * Abbruch = nichts passiert. Eigene Aufgabe (taskAffinity ""), nicht in „Zuletzt“: Die App kommt
 * dabei nicht nach vorn, und es öffnet sich nie ein Formular. Schließt sich danach selbst.
 */
class UnlockActivity : FragmentActivity() {

    companion object {
        private const val EXTRA_ACTION_UUID = "de.mymadworld.sshactions.extra.ACTION_UUID"

        /** Intent für das Antippen eines gesperrten Widgets; eigene Adresse je action. */
        fun intent(context: Context, actionUuid: String): Intent =
            Intent(context, UnlockActivity::class.java)
                .setData(Uri.fromParts("sshactions-unlock", actionUuid, null))
                .putExtra(EXTRA_ACTION_UUID, actionUuid)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TASK or
                            Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or
                            Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
    }

    // Sprachauswahl bis Android 12, wie MainActivity (Untertitel der Abfrage)
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppSettings.wrapLanguage(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Nur beim ersten Start fragen (configChanges im Manifest verhindert ein Neuerzeugen)
        if (savedInstanceState != null) return

        val uuid = intent.getStringExtra(EXTRA_ACTION_UUID)
        if (uuid == null) {
            close()
            return
        }

        lifecycleScope.launch {
            val entity = AppDatabase.getInstance(applicationContext).actionDao().getByUuid(uuid)
            // Gelöscht, ohne Host oder läuft schon: nichts tun
            if (entity == null || entity.hostId == null ||
                ActionExecutor.status.value[entity.id] is ActionStatus.Running
            ) {
                close()
                return@launch
            }
            // Akku-Einstellung blockiert: gleich melden, nicht erst nach dem Entsperren
            if (WidgetRun.isBatteryRestricted(applicationContext)) {
                WidgetRun.showError(applicationContext, entity.label, R.string.widget_error_battery)
                close()
                return@launch
            }
            // Inzwischen nicht mehr gesperrt: ohne Abfrage ausführen
            if (!entity.locked) {
                WidgetRun.startUnlocked(applicationContext, uuid)
                close()
                return@launch
            }
            // Keine Displaysperre eingerichtet: Hinweis statt stiller Abbruch
            val canUnlock = BiometricManager.from(this@UnlockActivity)
                .canAuthenticate(BIOMETRIC_WEAK or DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS
            if (!canUnlock) {
                Toast.makeText(applicationContext, R.string.unlock_no_screen_lock_run, Toast.LENGTH_LONG).show()
                close()
                return@launch
            }

            requestUnlock(
                activity = this@UnlockActivity,
                reason = getString(R.string.unlock_reason_run, entity.label),
                onSuccess = {
                    WidgetRun.startUnlocked(applicationContext, uuid)
                    close()
                },
                // Abbrechen oder Fehler: nichts passiert
                onFailure = { close() }
            )
        }
    }

    private fun close() {
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }
}
