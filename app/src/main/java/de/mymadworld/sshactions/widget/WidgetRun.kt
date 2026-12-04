package de.mymadworld.sshactions.widget

import android.app.ActivityManager
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import de.mymadworld.sshactions.R
import de.mymadworld.sshactions.data.db.AppDatabase
import de.mymadworld.sshactions.ssh.ActionExecutor
import de.mymadworld.sshactions.ssh.ActionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Ausführen per Antippen eines Widgets.
 *
 * Ablauf: WidgetTapReceiver (Antippen) → Eilauftrag (WorkManager, expedited) → RunActionWorker →
 * ActionExecutor.runFromWidget, also derselbe Weg wie in der App. Der Auftrag hält die App wach,
 * solange der Befehl läuft (sonst friert Android sie nach wenigen Sekunden ein).
 *
 * Nie verspätet ausführen (Licht, Türschloss …): Der Zeitpunkt des Antippens geht mit in den Auftrag
 * (SystemClock.elapsedRealtime, dazu die Startnummer des Geräts). Startet der Auftrag später als
 * START_DEADLINE_MS, führt er nichts aus und meldet einen Fehler. Ist das Kontingent für Eilaufträge
 * erschöpft, verwirft Android ihn (DROP_WORK_REQUEST). Ein einfacher Wächter meldet dasselbe, falls
 * der Auftrag gar nicht anläuft – nur als Zusatz, der Schutz ist die Prüfung im Worker.
 *
 * Mehrfaches Antippen: Je action höchstens ein Auftrag (active, vom Antippen bis zum Ende des Befehls);
 * weitere Tipps werden verworfen, nicht eingereiht. Verschiedene actions laufen gleichzeitig.
 * Der Receiver ist sofort fertig: Android stellt Broadcasts an die App nacheinander zu, ein wartender
 * Receiver hielte jedes weitere Antippen auf.
 */
object WidgetRun {

    /** Spätester Start nach dem Antippen. */
    const val START_DEADLINE_MS = 10_000L

    const val KEY_UUID = "uuid"
    const val KEY_TAPPED_AT = "tappedAt"
    const val KEY_BOOT_COUNT = "bootCount"
    /** true = gesperrte action, gerade in der UnlockActivity entsperrt. */
    const val KEY_UNLOCKED = "unlocked"

    private const val EXTRA_ACTION_UUID = "de.mymadworld.sshactions.extra.ACTION_UUID"

    /** actions (uuid) mit Auftrag: angetippt, wartend oder laufend. Gegen doppeltes Ausführen. */
    private val active = mutableSetOf<String>()

    /** Für den Wächter, unabhängig vom Receiver. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Aufträge (WorkRequest-id), die gestartet sind bzw. die der Wächter aufgegeben hat. */
    private val started = mutableSetOf<UUID>()
    private val givenUp = mutableSetOf<UUID>()

    /** Intent für das Antippen eines Widgets; eigene Adresse je action. */
    fun tapIntent(context: Context, actionUuid: String): Intent =
        Intent(context, WidgetTapReceiver::class.java)
            .setData(Uri.fromParts("sshactions-run", actionUuid, null))
            .putExtra(EXTRA_ACTION_UUID, actionUuid)

    internal fun uuidFrom(intent: Intent): String? = intent.getStringExtra(EXTRA_ACTION_UUID)

    /**
     * Intent für das rote X (Abbrechen). Startet nie etwas: Läuft die action nicht (mehr),
     * passiert nichts. Ohne Rückfrage und ohne Entsperren.
     */
    fun cancelIntent(context: Context, actionUuid: String): Intent =
        Intent(context, WidgetCancelReceiver::class.java)
            .setData(Uri.fromParts("sshactions-cancel", actionUuid, null))
            .putExtra(EXTRA_ACTION_UUID, actionUuid)

    /** Rotes X: laufende action abbrechen, wie das X in der App (ActionExecutor.cancel). */
    internal suspend fun onCancel(context: Context, actionUuid: String) {
        val entity = AppDatabase.getInstance(context).actionDao().getByUuid(actionUuid) ?: return
        withContext(Dispatchers.Main) {
            if (ActionExecutor.status.value[entity.id] is ActionStatus.Running) ActionExecutor.cancel(entity.id)
        }
    }

    /**
     * Blockiert die Akku-Einstellung Aufträge im Hintergrund? „Eingeschränkt“ in den App-Einstellungen
     * oder Standby-Gruppe „selten“/„eingeschränkt“. (Mit Widget auf dem Startbildschirm steht die App
     * laut Android mindestens in der Gruppe „aktiv“; geprüft wird trotzdem.)
     */
    fun isBatteryRestricted(context: Context): Boolean {
        val activityManager = context.getSystemService(ActivityManager::class.java)
        if (activityManager?.isBackgroundRestricted == true) return true
        val usage = context.getSystemService(UsageStatsManager::class.java) ?: return false
        return usage.appStandbyBucket >= UsageStatsManager.STANDBY_BUCKET_RARE
    }

    /** Startnummer des Geräts; elapsedRealtime beginnt nach jedem Neustart bei 0. */
    fun bootCount(context: Context): Int =
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)

    /** Startet der Auftrag rechtzeitig (gleicher Gerätestart, höchstens START_DEADLINE_MS nach dem Antippen)? */
    fun startedInTime(context: Context, data: Data): Boolean {
        val tappedAt = data.getLong(KEY_TAPPED_AT, -1L)
        if (tappedAt < 0 || data.getInt(KEY_BOOT_COUNT, -2) != bootCount(context)) return false
        val waited = SystemClock.elapsedRealtime() - tappedAt
        return waited in 0..START_DEADLINE_MS
    }

    /** Worker meldet seinen Start. false = der Wächter hat schon aufgegeben, nicht mehr ausführen. */
    @Synchronized
    fun claimStart(workId: UUID): Boolean {
        if (workId in givenUp) return false
        started += workId
        return true
    }

    /**
     * Auftrag nicht (rechtzeitig) angelaufen: gilt ab jetzt als aufgegeben.
     * true = als Erster aufgegeben, dann meldet der Aufrufer den Fehler (so nur ein Toast).
     */
    @Synchronized
    fun giveUp(workId: UUID, actionUuid: String): Boolean {
        if (workId in started) return false
        if (!givenUp.add(workId)) return false
        active.remove(actionUuid)
        return true
    }

    /** Neuer Auftrag für die action? false = es gibt schon einen (Tipp verwerfen). */
    @Synchronized
    private fun tryActivate(actionUuid: String): Boolean = active.add(actionUuid)

    /** Auftrag der action ist fertig (oder ausgefallen): neues Antippen wieder möglich. */
    @Synchronized
    fun release(actionUuid: String) {
        active.remove(actionUuid)
    }

    /** Fehler-Toast „Fehler: Name – Grund“ (Texte in der gewählten Sprache). */
    suspend fun showError(context: Context, label: String, reasonRes: Int) {
        val texts = WidgetTexts.context(context)
        val text = texts.getString(R.string.toast_failed, label, texts.getString(reasonRes))
        withContext(Dispatchers.Main) { Toast.makeText(context, text, Toast.LENGTH_LONG).show() }
    }

    /**
     * Gesperrte action wurde gerade entsperrt (UnlockActivity): wie Antippen, aber ausführen erlaubt.
     * Läuft im eigenen Ablauf weiter, auch wenn sich die Activity sofort schließt.
     */
    fun startUnlocked(context: Context, actionUuid: String) {
        val app = context.applicationContext
        scope.launch { onTap(app, actionUuid, unlocked = true) }
    }

    /**
     * Antippen eines Widgets (WidgetTapReceiver) bzw. nach dem Entsperren (unlocked = true).
     * Kehrt gleich nach dem Anmelden des Auftrags zurück.
     */
    internal suspend fun onTap(context: Context, actionUuid: String, unlocked: Boolean = false) {
        // Zeitpunkt sofort festhalten
        val tappedAt = SystemClock.elapsedRealtime()

        val entity = AppDatabase.getInstance(context).actionDao().getByUuid(actionUuid) ?: return
        // Ohne Host: nichts tun, das Widget zeigt den Grund. Gesperrt nur nach dem Entsperren.
        if (entity.hostId == null || (entity.locked && !unlocked)) return
        // Läuft schon (auch aus der App gestartet): nichts tun, das Widget zeigt „Läuft …“
        if (ActionExecutor.status.value[entity.id] is ActionStatus.Running) return

        if (isBatteryRestricted(context)) {
            showError(context, entity.label, R.string.widget_error_battery)
            return
        }
        // Schon angetippt bzw. Auftrag wartet oder läuft: verwerfen
        if (!tryActivate(actionUuid)) return

        val request = OneTimeWorkRequestBuilder<RunActionWorker>()
            .setExpedited(OutOfQuotaPolicy.DROP_WORK_REQUEST)
            .setInputData(
                Data.Builder()
                    .putString(KEY_UUID, actionUuid)
                    .putLong(KEY_TAPPED_AT, tappedAt)
                    .putInt(KEY_BOOT_COUNT, bootCount(context))
                    .putBoolean(KEY_UNLOCKED, unlocked)
                    .build()
            )
            .build()
        WorkManager.getInstance(context).enqueue(request)

        // Wächter (einfacher Zusatz, läuft nur, solange Android die App nicht einfriert):
        // nicht rechtzeitig angelaufen → abbrechen und melden
        scope.launch {
            delay(START_DEADLINE_MS + 500)
            if (giveUp(request.id, actionUuid)) {
                WorkManager.getInstance(context).cancelWorkById(request.id)
                showError(context, entity.label, R.string.widget_error_not_started)
            }
        }
    }
}

/** Empfängt das Antippen eines Widgets (nur über unseren PendingIntent, nicht exportiert). */
class WidgetTapReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val uuid = WidgetRun.uuidFrom(intent) ?: return
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                WidgetRun.onTap(app, uuid)
            } finally {
                pending.finish()
            }
        }
    }
}

/** Empfängt das Antippen des roten X im Widget (nur über unseren PendingIntent, nicht exportiert). */
class WidgetCancelReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val uuid = WidgetRun.uuidFrom(intent) ?: return
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                WidgetRun.onCancel(app, uuid)
            } finally {
                pending.finish()
            }
        }
    }
}
