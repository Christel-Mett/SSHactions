package de.mymadworld.sshactions.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import androidx.room.InvalidationTracker
import de.mymadworld.sshactions.data.db.AppDatabase
import de.mymadworld.sshactions.ui.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Zeichnet alle Widgets neu, sobald sich etwas für sie Wichtiges ändert – nur dann, nie regelmäßig:
 *  - Tabelle actions (Bearbeiten, Löschen, Gruppe samt actions löschen, Host gelöscht, Import),
 *    gemeldet von Room; so wird kein Weg vergessen,
 *  - Farbprofil und Sprache (in der App gewählt),
 *  - Systemsprache (LocaleChangedReceiver, auch wenn die App vorher nicht lief).
 * Wird in SshActionsApp.onCreate gestartet; Änderungen gibt es nur, solange die App läuft.
 */
object WidgetUpdater {

    /** Mehrere Änderungen kurz nacheinander (z. B. Import, Ziehen) ergeben nur ein Neuzeichnen. */
    private const val DELAY_MS = 300L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var pending: Job? = null
    private var started = false

    private val _systemLocaleChanges = MutableStateFlow(0)

    /** Zählt hoch, wenn sich die Systemsprache geändert hat (LocaleChangedReceiver). */
    val systemLocaleChanges: StateFlow<Int> = _systemLocaleChanges.asStateFlow()

    /** Systemsprache geändert: Widgets mit frisch gelesener Sprache neu zeichnen. */
    suspend fun onSystemLocaleChanged(context: Context) {
        _systemLocaleChanges.update { it + 1 }
        refreshAll(context)
    }

    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext

        AppDatabase.getInstance(app).invalidationTracker.addObserver(
            object : InvalidationTracker.Observer("actions") {
                override fun onInvalidated(tables: Set<String>) = refreshAllSoon(app)
            }
        )

        // Erster Wert = Stand beim Start, kein Neuzeichnen nötig
        scope.launch {
            combine(AppSettings.colorProfile, AppSettings.language) { profile, language -> profile to language }
                .drop(1)
                .collect { refreshAllSoon(app) }
        }
    }

    /** Alle Widgets neu zeichnen, kurz verzögert und zusammengefasst. */
    fun refreshAllSoon(context: Context) {
        val app = context.applicationContext
        synchronized(this) {
            pending?.cancel()
            pending = scope.launch {
                delay(DELAY_MS)
                refreshAll(app)
            }
        }
    }

    /** Alle Widgets sofort neu zeichnen. Ohne Widgets passiert nichts. */
    suspend fun refreshAll(context: Context) {
        runCatching {
            if (GlanceAppWidgetManager(context).getGlanceIds(ActionWidget::class.java).isEmpty()) return
            ActionWidget().updateAll(context)
        }
    }
}
