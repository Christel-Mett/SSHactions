package de.mymadworld.sshactions

import android.app.Application
import android.content.Context
import de.mymadworld.sshactions.ui.settings.AppSettings
import de.mymadworld.sshactions.widget.WidgetStatus
import de.mymadworld.sshactions.widget.WidgetUpdater

/**
 * Application der App.
 * - Sprachauswahl bis Android 12: Auch Texte, die nicht aus einer Seite kommen (Toasts, Meldungen
 *   im Hintergrund, Widgets), sollen in der gewählten Sprache sein. Ab Android 13 erledigt das Android selbst.
 * - Widgets: bei Änderungen an actions, Farbprofil oder Sprache neu zeichnen (WidgetUpdater),
 *   Zustand laufender actions im Widget anzeigen (WidgetStatus).
 */
class SshActionsApp : Application() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppSettings.wrapLanguage(base))
    }

    override fun onCreate() {
        super.onCreate()
        // Einstellungen vor dem Beobachten laden, sonst gälte das Laden selbst als Änderung
        AppSettings.load(this)
        WidgetUpdater.start(this)
        WidgetStatus.start(this)
    }
}
