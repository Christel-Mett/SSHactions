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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicInteger

/**
 * Widgets anlegen und zählen.
 *
 * Anlegen: requestPinAppWidget fragt den Launcher. Die Nummer des neuen Widgets erfährt die App
 * erst im Rückruf (WidgetPinnedReceiver); dort wird die uuid der action im Widget gespeichert.
 *
 * Manche Launcher (MIUI/HyperOS) schicken den Rückruf ohne die Nummer des Widgets. Dann gilt:
 * neue Widgets = jetzt vorhandene minus die beim Tippen gemerkten (EXTRA_WIDGETS_BEFORE, je Tipp
 * ein eigener Rückruf). Nur wenn das genau ein Widget ohne uuid ist, bekommt es die uuid; sonst
 * (keins oder mehrere, z. B. inzwischen ein weiteres angelegt) wird nichts zugeordnet und das Widget
 * zeigt „nicht zugeordnet“. So bekommt ein Widget nie eine falsche action.
 */
object WidgetPinning {

    private const val EXTRA_ACTION_UUID = "de.mymadworld.sshactions.extra.ACTION_UUID"
    private const val EXTRA_WIDGETS_BEFORE = "de.mymadworld.sshactions.extra.WIDGETS_BEFORE"

    /** Eigener requestCode je Tipp, damit jeder Rückruf seine eigene Liste „vorher“ behält. */
    private val nextRequestCode = AtomicInteger((System.currentTimeMillis() and 0xFFFFFF).toInt())

    /** Zuordnungen nacheinander, damit sich zwei Rückrufe nicht in die Quere kommen. */
    private val assignLock = Mutex()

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

        val provider = ComponentName(context, ActionWidgetReceiver::class.java)
        // Widgets vor dem Anlegen, für Launcher, die im Rückruf die Nummer weglassen
        val before = runCatching { manager.getAppWidgetIds(provider) }.getOrNull() ?: IntArray(0)
        val callbackIntent = Intent(context, WidgetPinnedReceiver::class.java)
            // Eigene Adresse je action, damit sich die Rückrufe verschiedener actions nicht ersetzen
            .setData(Uri.fromParts("sshactions-widget", actionUuid, null))
            .putExtra(EXTRA_ACTION_UUID, actionUuid)
            .putExtra(EXTRA_WIDGETS_BEFORE, before)
        // Veränderbar: Android trägt die Nummer des neuen Widgets ein (EXTRA_APPWIDGET_ID)
        val callback = PendingIntent.getBroadcast(
            context,
            nextRequestCode.getAndIncrement(),
            callbackIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        return runCatching {
            manager.requestPinAppWidget(provider, null, callback)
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
    internal suspend fun assign(context: Context, appWidgetId: Int, actionUuid: String) = assignLock.withLock {
        val glanceId = GlanceAppWidgetManager(context).getGlanceIdBy(appWidgetId)
        updateAppWidgetState(context, glanceId) { it[ActionWidget.KEY_ACTION_UUID] = actionUuid }
        ActionWidget().update(context, glanceId)
        notifyChanged()
    }

    /**
     * Rückruf ohne Nummer des Widgets (z. B. MIUI): neues Widget aus „jetzt minus vorher“ bestimmen.
     * Zugeordnet wird nur, wenn es genau ein neues Widget gibt und es noch keine uuid hat.
     */
    internal suspend fun assignWithoutId(context: Context, widgetsBefore: IntArray, actionUuid: String) =
        assignLock.withLock {
            val provider = ComponentName(context, ActionWidgetReceiver::class.java)
            val now = AppWidgetManager.getInstance(context).getAppWidgetIds(provider)
            val added = now.toSet() - widgetsBefore.toSet()
            if (added.size != 1) return@withLock   // keins oder mehrere: nicht raten
            val glanceId = GlanceAppWidgetManager(context).getGlanceIdBy(added.single())
            val state: Preferences = getAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId)
            if (state[ActionWidget.KEY_ACTION_UUID] != null) return@withLock   // schon zugeordnet
            updateAppWidgetState(context, glanceId) { it[ActionWidget.KEY_ACTION_UUID] = actionUuid }
            ActionWidget().update(context, glanceId)
            notifyChanged()
        }

    internal fun uuidFrom(intent: Intent): String? = intent.getStringExtra(EXTRA_ACTION_UUID)

    internal fun widgetsBeforeFrom(intent: Intent): IntArray? = intent.getIntArrayExtra(EXTRA_WIDGETS_BEFORE)
}

/** Empfängt den Rückruf nach dem Anlegen eines Widgets (nur von Android über unseren PendingIntent). */
class WidgetPinnedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        val uuid = WidgetPinning.uuidFrom(intent) ?: return
        // Manche Launcher (MIUI/HyperOS) lassen die Nummer weg
        val hasId = appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID
        val widgetsBefore = WidgetPinning.widgetsBeforeFrom(intent)
        if (!hasId && widgetsBefore == null) return

        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                if (hasId) {
                    WidgetPinning.assign(app, appWidgetId, uuid)
                } else if (widgetsBefore != null) {
                    WidgetPinning.assignWithoutId(app, widgetsBefore, uuid)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
