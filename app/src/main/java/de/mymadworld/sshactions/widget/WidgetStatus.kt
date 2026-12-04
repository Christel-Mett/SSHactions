package de.mymadworld.sshactions.widget

import android.content.Context
import de.mymadworld.sshactions.ssh.ActionExecutor
import de.mymadworld.sshactions.ssh.ActionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Zustand einer action im Widget. Kein Eintrag = Normalzustand. */
sealed interface WidgetRunState {
    /** Läuft seit startedAt (SystemClock.elapsedRealtime, für den Sekundenzähler). */
    data class Running(val startedAt: Long) : WidgetRunState
    data object Success : WidgetRunState
    data class Failed(val reason: String) : WidgetRunState
    data class Notice(val text: String) : WidgetRunState
}

/**
 * Spiegelt den Zustand aus dem ActionExecutor für die Widgets – egal, ob die action im Widget oder in
 * der App gestartet wurde. Unterschied zur Karte in der App: Ergebnisse stehen nur 3 Sekunden.
 * Nur auf dem Hauptthread verändert.
 */
object WidgetStatus {

    /** So lange steht „OK“, ein Fehler oder ein Hinweis im Widget. */
    const val RESULT_VISIBLE_MS = 3_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _states = MutableStateFlow<Map<Long, WidgetRunState>>(emptyMap())

    /** Zustand je action-id. */
    val states: StateFlow<Map<Long, WidgetRunState>> = _states.asStateFlow()

    private val clearJobs = mutableMapOf<Long, Job>()

    /** actions, deren laufende Ausführung das Widget nicht mehr verfolgt (nach der ~10-Minuten-Grenze). */
    private val suppressed = mutableSetOf<Long>()

    private var started = false

    /** Einmal beim Start der App (SshActionsApp). */
    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        scope.launch {
            var previous = emptyMap<Long, ActionStatus>()
            ActionExecutor.status.collect { current ->
                if (onChange(app, previous, current)) WidgetUpdater.refreshAllSoon(app)
                previous = current
            }
        }
    }

    private fun onChange(app: Context, previous: Map<Long, ActionStatus>, current: Map<Long, ActionStatus>): Boolean {
        var changed = false
        current.forEach { (id, status) ->
            if (previous[id] == status) return@forEach
            if (status is ActionStatus.Running) {
                // Neue Ausführung: wieder verfolgen
                suppressed.remove(id)
                clearJobs.remove(id)?.cancel()
                _states.update { it + (id to WidgetRunState.Running(status.startedAt)) }
                changed = true
                return@forEach
            }
            // Ergebnis nur zeigen, wenn das Widget den Lauf gesehen hat (z. B. nicht „Kein Host“ aus der App)
            if (id in suppressed || _states.value[id] !is WidgetRunState.Running) return@forEach
            val result = when (status) {
                ActionStatus.Success -> WidgetRunState.Success
                is ActionStatus.Failed -> WidgetRunState.Failed(status.reason)
                is ActionStatus.Notice -> WidgetRunState.Notice(status.text)
                is ActionStatus.Running -> return@forEach
            }
            _states.update { it + (id to result) }
            clearJobs[id] = scope.launch {
                delay(RESULT_VISIBLE_MS)
                clearJobs.remove(id)
                _states.update { it - id }
                WidgetUpdater.refreshAll(app)
            }
            changed = true
        }
        return changed
    }

    /**
     * Das Widget verfolgt die laufende Ausführung nicht mehr (Android hat den Auftrag nach ~10 Minuten
     * beendet): zurück in den Normalzustand, ohne Rot. Der Befehl läuft auf dem Host weiter.
     */
    suspend fun stopFollowing(actionId: Long) = withContext(Dispatchers.Main.immediate) {
        suppressed += actionId
        clearJobs.remove(actionId)?.cancel()
        _states.update { it - actionId }
    }

    /** Wartet, bis das Widget wieder im Normalzustand ist (Ergebnis ausgeblendet). */
    suspend fun awaitIdle(actionId: Long) {
        states.first { actionId !in it }
    }
}
