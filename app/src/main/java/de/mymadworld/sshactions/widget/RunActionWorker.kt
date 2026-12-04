package de.mymadworld.sshactions.widget

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import de.mymadworld.sshactions.R
import de.mymadworld.sshactions.data.db.AppDatabase
import de.mymadworld.sshactions.data.model.ActionSummary
import de.mymadworld.sshactions.ssh.ActionExecutor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Eilauftrag für das Ausführen aus einem Widget (siehe WidgetRun). Führt über ActionExecutor aus,
 * also genau wie in der App, und hält die App wach, bis das Ergebnis im Widget wieder verschwunden ist.
 */
class RunActionWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext
        val uuid = inputData.getString(WidgetRun.KEY_UUID) ?: return Result.success()

        // Neuer Versuch, nachdem Android den Auftrag beendet hat (z. B. nach ~10 Minuten): nie wiederholen
        if (runAttemptCount > 0) return Result.success()

        val dao = AppDatabase.getInstance(app).actionDao()

        // Zu spät gestartet (oder nach einem Neustart des Geräts): nicht ausführen, nur melden
        if (!WidgetRun.startedInTime(app, inputData)) {
            if (WidgetRun.giveUp(id, uuid)) {
                dao.getByUuid(uuid)?.let { WidgetRun.showError(app, it.label, R.string.widget_error_not_started) }
            }
            return Result.success()
        }
        // Der Wächter hat schon aufgegeben (und gemeldet)
        if (!WidgetRun.claimStart(id)) return Result.success()

        val entity = dao.getByUuid(uuid)
        // Gesperrte action nur, wenn sie für diesen Auftrag entsperrt wurde
        val unlocked = inputData.getBoolean(WidgetRun.KEY_UNLOCKED, false)
        if (entity == null || entity.hostId == null || (entity.locked && !unlocked)) {
            WidgetRun.release(uuid)
            return Result.success()
        }
        val action = ActionSummary(
            id = entity.id,
            label = entity.label,
            hostId = entity.hostId,
            locked = entity.locked,
            sortOrder = entity.sortOrder
        )

        try {
            try {
                ActionExecutor.runFromWidget(app, action)
            } finally {
                // Befehl fertig (oder Auftrag beendet): neues Antippen wieder möglich
                WidgetRun.release(uuid)
            }
            // Ergebnis steht 3 s im Widget; so lange wach bleiben, sonst friert Android die App vorher ein
            withTimeoutOrNull(WidgetStatus.RESULT_VISIBLE_MS + 2_000) { WidgetStatus.awaitIdle(entity.id) }
            WidgetUpdater.refreshAll(app)
        } catch (e: CancellationException) {
            // Android beendet den Auftrag (~10-Minuten-Grenze): neutral zurück in den Normalzustand,
            // kein Rot. Der Befehl läuft auf dem Host weiter.
            withContext(NonCancellable) {
                WidgetStatus.stopFollowing(entity.id)
                WidgetUpdater.refreshAll(app)
            }
            throw e
        }
        return Result.success()
    }

    /**
     * Nur bis Android 11 nötig: Dort laufen Eilaufträge als Vordergrunddienst und brauchen eine
     * (kurze) Benachrichtigung. Ab Android 12 ohne Benachrichtigung.
     */
    override suspend fun getForegroundInfo(): ForegroundInfo {
        val app = applicationContext
        val texts = WidgetTexts.context(app)
        val manager = app.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    texts.getString(R.string.widget_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
        val notification = NotificationCompat.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(texts.getString(R.string.widget_channel_name))
            .setOngoing(true)
            .build()
        return ForegroundInfo(NOTIFICATION_ID, notification)
    }

    private companion object {
        const val CHANNEL_ID = "widget_run"
        const val NOTIFICATION_ID = 1001
    }
}
