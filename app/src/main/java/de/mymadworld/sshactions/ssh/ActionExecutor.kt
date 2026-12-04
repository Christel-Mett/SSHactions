package de.mymadworld.sshactions.ssh

import android.app.Application
import android.content.Context
import android.os.SystemClock
import android.widget.Toast
import de.mymadworld.sshactions.R
import de.mymadworld.sshactions.data.ActionRepository
import de.mymadworld.sshactions.data.HostRepository
import de.mymadworld.sshactions.data.db.AppDatabase
import de.mymadworld.sshactions.data.model.ActionSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Zustand einer Action für die Anzeige in ihrer Karte. Kein Eintrag = nichts anzeigen. */
sealed interface ActionStatus {
    /** Läuft gerade, seit startedAt (SystemClock.elapsedRealtime, für den Timer in der Karte). */
    data class Running(val startedAt: Long) : ActionStatus

    /** Erfolgreich beendet. */
    data object Success : ActionStatus

    /** Fehlgeschlagen, mit Grund. */
    data class Failed(val reason: String) : ActionStatus

    /** Neutraler Hinweis, kein Fehler (z. B. „Befehl läuft länger als 3 Minuten.“). */
    data class Notice(val text: String) : ActionStatus
}

/** Offene Frage an den Nutzer: Soll dem Schlüssel dieses Hosts vertraut werden? */
data class HostKeyQuestion(
    val hostLabel: String,
    val address: String,
    val port: Int,
    val fingerprint: String
)

/**
 * Führt Actions aus. Lebt unabhängig von den Bildschirmen, damit eine laufende
 * Action beim Drehen des Handys oder beim Verlassen der App nicht abbricht.
 * Wird nur auf dem Hauptthread benutzt.
 */
object ActionExecutor {

    /** So lange bleibt eine Erfolgs- oder Fehlermeldung stehen. */
    private const val RESULT_VISIBLE_MS = 15_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _status = MutableStateFlow<Map<Long, ActionStatus>>(emptyMap())

    /** Aktueller Zustand je Action-ID, für die Anzeige in den Karten. */
    val status: StateFlow<Map<Long, ActionStatus>> = _status.asStateFlow()

    /** Zeitgeber, die eine Meldung wieder ausblenden; je Action höchstens einer. */
    private val clearJobs = mutableMapOf<Long, Job>()

    private var currentToast: Toast? = null

    /** Wird von MainActivity gesetzt. Toasts gibt es nur, wenn die App nicht sichtbar ist. */
    var appVisible = false

    private val _hostKeyQuestion = MutableStateFlow<HostKeyQuestion?>(null)

    /** Offene Host-Key-Frage für den Dialog in MainActivity, null = keine. */
    val hostKeyQuestion: StateFlow<HostKeyQuestion?> = _hostKeyQuestion.asStateFlow()

    private var pendingAnswer: CompletableDeferred<Boolean>? = null

    /** Abbrechen je laufender action (rotes X), nur solange sie läuft. */
    private val cancelHandles = mutableMapOf<Long, CancelHandle>()

    /** Laufende action auf dem Host abbrechen (nach der Rückfrage auf der Karte). */
    fun cancel(actionId: Long) {
        val handle = cancelHandles[actionId] ?: return
        // Das Signal geht übers Netz, also nicht auf dem Hauptthread
        scope.launch(Dispatchers.IO) { handle.cancel() }
    }

    /** Immer nur eine Host-Key-Frage auf einmal; weitere actions warten. */
    private val hostKeyMutex = Mutex()

    /** Antwort aus dem Dialog: true = Vertrauen, false = Abbrechen. */
    fun answerHostKeyQuestion(trust: Boolean) {
        pendingAnswer?.complete(trust)
    }

    fun run(context: Context, action: ActionSummary) {
        start(context, action, fromWidget = false)
    }

    /**
     * Start aus einem Widget: dieselbe Ausführung wie in der App (Timeout, Host-Key-Prüfung, Meldungen),
     * aber Toasts nur bei Fehlern, auch bei Verbindungsabriss. Wartet bis zum Ende.
     * Läuft die action schon, passiert nichts. Aufruf von jedem Thread aus.
     */
    suspend fun runFromWidget(context: Context, action: ActionSummary) {
        val job = withContext(Dispatchers.Main.immediate) { start(context, action, fromWidget = true) }
        job?.join()
    }

    /** Startet die action; liefert den Ablauf, null = läuft schon. Nur auf dem Hauptthread. */
    private fun start(context: Context, action: ActionSummary, fromWidget: Boolean): Job? {
        val app = context.applicationContext as Application

        if (_status.value[action.id] is ActionStatus.Running) {
            if (!fromWidget) showToast(app, app.getString(R.string.toast_already_running, action.label))
            return null
        }

        cancelTimer(action.id)
        setStatus(action.id, ActionStatus.Running(SystemClock.elapsedRealtime()))
        if (!fromWidget) showToast(app, app.getString(R.string.toast_running, action.label))

        val handle = CancelHandle()
        cancelHandles[action.id] = handle
        return scope.launch {
            val result = try {
                execute(app, action.id, handle)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Sicherheitsnetz, damit die Karte nie dauerhaft auf "Läuft" hängen bleibt
                SshResult.Failure(app.getString(R.string.error_unexpected))
            } finally {
                cancelHandles.remove(action.id)
            }

            when (result) {
                SshResult.Success -> {
                    if (!fromWidget) showToast(app, app.getString(R.string.toast_ok, action.label))
                    showResult(action.id, ActionStatus.Success)
                }
                is SshResult.Failure -> {
                    showToast(app, app.getString(R.string.toast_failed, action.label, result.reason))
                    showResult(action.id, ActionStatus.Failed(result.reason))
                }
                // Rot in der Karte, aber kein Toast: Der Befehl läuft auf dem Host meist weiter,
                // und ein Abriss im Hintergrund (Display aus, App eingefroren) ist normal.
                // Start aus dem Widget: doch ein Toast, dort ist für die Meldung zu wenig Platz.
                is SshResult.Disconnected -> {
                    if (fromWidget) showToast(app, app.getString(R.string.toast_failed, action.label, result.reason))
                    showResult(action.id, ActionStatus.Failed(result.reason))
                }
                // Selbst ausgelöst: neutral, ohne Toast (die App ist ja offen)
                SshResult.Cancelled ->
                    showResult(action.id, ActionStatus.Notice(app.getString(R.string.action_cancelled)))
                SshResult.CancelUnsupported ->
                    showResult(action.id, ActionStatus.Notice(app.getString(R.string.action_cancel_unsupported)))
                // Kein Fehler: Die App hat nur aufgehört zu warten
                SshResult.LongRunning -> {
                    if (!fromWidget) {
                        showToast(app, app.getString(R.string.ssh_long_running_toast, action.label, SshRunner.MAX_WAIT_MINUTES))
                    }
                    showResult(action.id, ActionStatus.Notice(app.getString(R.string.ssh_long_running, SshRunner.MAX_WAIT_MINUTES)))
                }
                // Kommt hier nicht an (execute fragt nach), zur Sicherheit als Fehler
                is SshResult.HostKeyUnknown -> {
                    val reason = app.getString(R.string.hostkey_error_rejected)
                    showToast(app, app.getString(R.string.toast_failed, action.label, reason))
                    showResult(action.id, ActionStatus.Failed(reason))
                }
            }
        }
    }

    /** Für Fehler, die schon vor dem Start feststehen, zum Beispiel "Kein Host". */
    fun reportFailure(actionId: Long, reason: String) {
        if (_status.value[actionId] is ActionStatus.Running) return
        showResult(actionId, ActionStatus.Failed(reason))
    }

    /** Lädt Action und Host frisch aus der Datenbank und startet die Ausführung. */
    private suspend fun execute(app: Application, actionId: Long, cancel: CancelHandle): SshResult {
        val db = AppDatabase.getInstance(app)

        val action = ActionRepository(db.actionDao(), db.groupDao()).getAction(actionId)
            ?: return SshResult.Failure(app.getString(R.string.error_action_not_found))
        val hostId = action.hostId
            ?: return SshResult.Failure(app.getString(R.string.status_no_host))
        // Der Timeout der action gilt nur für den Verbindungsaufbau
        return runOnHost(app, hostId, action.command, action.timeoutSeconds, detached = action.longRunning, cancel = cancel)
    }

    /**
     * Führt command auf dem Host aus, mit Host-Key-Prüfung: Beim ersten Verbinden wird der
     * Fingerabdruck im Dialog bestätigt (nur wenn die App sichtbar ist). Auch für das
     * Übertragen des Schlüssels aus dem Host-Formular (auth = PASSWORD bzw. KEY).
     */
    internal suspend fun runOnHost(
        app: Application,
        hostId: Long,
        command: String,
        connectTimeoutSeconds: Int,
        auth: SshRunner.Auth = SshRunner.Auth.HOST,
        detached: Boolean = false,
        cancel: CancelHandle? = null
    ): SshResult {
        val db = AppDatabase.getInstance(app)
        val hostRepository = HostRepository(db.hostDao(), db.actionDao())
        val host = hostRepository.getHost(hostId)
            ?: return SshResult.Failure(app.getString(R.string.status_no_host))

        val result = SshRunner.run(
            context = app,
            host = host,
            command = command,
            connectTimeoutSeconds = connectTimeoutSeconds,
            auth = auth,
            detached = detached,
            cancel = cancel
        )
        if (result !is SshResult.HostKeyUnknown) return result

        // Erstes Verbinden: Schlüssel vom Nutzer bestätigen lassen, dann neu verbinden.
        return hostKeyMutex.withLock {
            // Eine andere action könnte den Schlüssel inzwischen gespeichert haben
            val fresh = hostRepository.getHost(hostId)
                ?: return@withLock SshResult.Failure(app.getString(R.string.status_no_host))
            if (fresh.hostKey != null) {
                return@withLock SshRunner.run(
                    context = app,
                    host = fresh,
                    command = command,
                    connectTimeoutSeconds = connectTimeoutSeconds,
                    auth = auth,
                    detached = detached,
                    cancel = cancel
                )
            }

            // Im Hintergrund nie automatisch vertrauen
            if (!appVisible) {
                return@withLock SshResult.Failure(app.getString(R.string.hostkey_error_not_visible))
            }

            val trusted = ask(
                HostKeyQuestion(
                    hostLabel = fresh.label,
                    address = fresh.address,
                    port = fresh.port,
                    fingerprint = result.fingerprint
                )
            )
            if (!trusted) {
                return@withLock SshResult.Failure(app.getString(R.string.hostkey_error_rejected))
            }

            val retry = SshRunner.run(
                context = app,
                host = fresh,
                command = command,
                connectTimeoutSeconds = connectTimeoutSeconds,
                confirmedHostKey = result.hostKey,
                onHostKeyLearned = { key -> hostRepository.rememberHostKey(hostId, key) },
                auth = auth,
                detached = detached,
                cancel = cancel
            )
            if (retry is SshResult.HostKeyUnknown) {
                SshResult.Failure(app.getString(R.string.hostkey_error_rejected))
            } else {
                retry
            }
        }
    }

    /** Zeigt die Frage im Dialog und wartet auf die Antwort. */
    private suspend fun ask(question: HostKeyQuestion): Boolean {
        val answer = CompletableDeferred<Boolean>()
        pendingAnswer = answer
        _hostKeyQuestion.value = question
        return try {
            answer.await()
        } finally {
            _hostKeyQuestion.value = null
            pendingAnswer = null
        }
    }

    /** Zeigt Erfolg oder Fehler 15 Sekunden lang an, danach nichts mehr. */
    private fun showResult(id: Long, status: ActionStatus) {
        cancelTimer(id)
        setStatus(id, status)
        clearJobs[id] = scope.launch {
            delay(RESULT_VISIBLE_MS)
            removeStatus(id)
            clearJobs.remove(id)
        }
    }

    private fun setStatus(id: Long, status: ActionStatus) {
        _status.update { it + (id to status) }
    }

    private fun removeStatus(id: Long) {
        _status.update { it - id }
    }

    private fun cancelTimer(id: Long) {
        clearJobs.remove(id)?.cancel()
    }

    /**
     * Nur wenn die App gerade nicht sichtbar ist; sonst steht die Meldung in der Karte.
     * Ersetzt eine noch sichtbare Meldung, damit sich nichts aufstaut.
     */
    private fun showToast(app: Application, text: String) {
        if (appVisible) return
        currentToast?.cancel()
        currentToast = Toast.makeText(app, text, Toast.LENGTH_SHORT).also { it.show() }
    }
}