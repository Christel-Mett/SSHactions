package de.mymadworld.sshactions.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.datastore.preferences.core.Preferences
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Widgets anlegen und zählen.
 *
 * Anlegen: requestPinAppWidget fragt den Launcher. Die Nummer des neuen Widgets erfährt die App
 * erst im Rückruf (WidgetPinnedReceiver); dort wird die uuid der action im Widget gespeichert.
 */
object WidgetPinning {

    private const val EXTRA_ACTION_UUID = "de.mymadworld.sshactions.extra.ACTION_UUID"

    private val _changes = MutableStateFlow(0)

    /** Zählt hoch, wenn ein Widget zugeordnet wurde; das Formular zählt dann neu. */
    val changes: StateFlow<Int> = _changes.asStateFlow()

    internal fun notifyChanged() = _changes.update { it + 1 }

    /** Kann der Launcher Widgets aus der App heraus anlegen? */
    fun isSupported(context: Context): Boolean =
        AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported

    /**
     * Bittet den Launcher, ein neues Widget für die action anzulegen. Jeder Aufruf = ein neues Widget.
     * false = nicht möglich (der Launcher kann es nicht).
     */
    fun requestPin(context: Context, actionUuid: String): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        if (!manager.isRequestPinAppWidgetSupported) return false

        val callbackIntent = Intent(context, WidgetPinnedReceiver::class.java)
            // Eigene Adresse je action, damit sich die Rückrufe verschiedener actions nicht ersetzen
            .setData(Uri.fromParts("sshactions-widget", actionUuid, null))
            .putExtra(EXTRA_ACTION_UUID, actionUuid)
        // Veränderbar: Android trägt die Nummer des neuen Widgets ein (EXTRA_APPWIDGET_ID)
        val callback = PendingIntent.getBroadcast(
            context,
            0,
            callbackIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        return runCatching {
            manager.requestPinAppWidget(
                ComponentName(context, ActionWidgetReceiver::class.java),
                null,
                callback
            )
        }.getOrDefault(false)
    }

    /** Anzahl der Widgets dieser action, die gerade auf dem Startbildschirm liegen. */
    suspend fun countWidgets(context: Context, actionUuid: String): Int {
        val manager = GlanceAppWidgetManager(context)
        return manager.getGlanceIds(ActionWidget::class.java).count { glanceId ->
            val state: Preferences = getAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId)
            state[ActionWidget.KEY_ACTION_UUID] == actionUuid
        }
    }

    /** Rückruf des Launchers: Widget mit der Nummer appWidgetId gehört zur action mit actionUuid. */
    internal suspend fun assign(context: Context, appWidgetId: Int, actionUuid: String) {
        val glanceId = GlanceAppWidgetManager(context).getGlanceIdBy(appWidgetId)
        updateAppWidgetState(context, glanceId) { it[ActionWidget.KEY_ACTION_UUID] = actionUuid }
        ActionWidget().update(context, glanceId)
        notifyChanged()
    }

    internal fun uuidFrom(intent: Intent): String? = intent.getStringExtra(EXTRA_ACTION_UUID)
}

/** Empfängt den Rückruf nach dem Anlegen eines Widgets (nur von Android über unseren PendingIntent). */
class WidgetPinnedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        val uuid = WidgetPinning.uuidFrom(intent)
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID || uuid == null) return

        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                WidgetPinning.assign(app, appWidgetId, uuid)
            } finally {
                pending.finish()
            }
        }
    }
}
