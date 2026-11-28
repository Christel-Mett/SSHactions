package de.mymadworld.sshactions

import android.app.Application
import android.content.Context
import de.mymadworld.sshactions.ui.settings.AppSettings

/**
 * Application der App. Nur nötig für die Sprachauswahl bis Android 12: Auch Texte, die nicht aus
 * einer Seite kommen (Toasts, Meldungen im Hintergrund), sollen in der gewählten Sprache sein.
 * Ab Android 13 erledigt das Android selbst.
 */
class SshActionsApp : Application() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppSettings.wrapLanguage(base))
    }
}
