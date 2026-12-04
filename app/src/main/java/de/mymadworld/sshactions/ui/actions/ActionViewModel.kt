package de.mymadworld.sshactions.ui.actions

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.mymadworld.sshactions.data.ActionRepository
import de.mymadworld.sshactions.data.db.AppDatabase
import de.mymadworld.sshactions.data.model.Action
import de.mymadworld.sshactions.data.model.ActionSummary
import de.mymadworld.sshactions.data.model.Group
import de.mymadworld.sshactions.ui.StartState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Eine Gruppe mit ihren actions (in der Reihenfolge der Gruppe). */
data class StartGroup(val group: Group, val actions: List<ActionSummary>)

/** Alles, was die Startseite zeigt, in drei Bereichen von oben nach unten. */
data class StartPage(
    val groups: List<StartGroup>,
    val ungrouped: List<ActionSummary>,
    val emptyGroups: List<Group>
)

class ActionViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = AppDatabase.getInstance(application).let { db ->
        ActionRepository(db.actionDao(), db.groupDao())
    }

    /** Alle Gruppen für die Startseite und die Häkchen im Formular. */
    val groups: StateFlow<List<Group>> =
        repository.observeGroups().stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    /** Inhalt der Startseite: Gruppen mit actions, Einzel-actions, leere Gruppen. */
    val startPage: StateFlow<StartPage?> =
        combine(
            repository.observeGroups(),
            repository.observeAllActions(),
            repository.observeMembers()
        ) { groups, actions, members ->
            val actionsById = actions.associateBy { it.id }
            // members ist schon nach Position in der Gruppe sortiert
            val actionsOfGroup = members.groupBy({ it.second }, { it.first })
            val groupedIds = members.map { it.first }.toSet()

            val withActions = mutableListOf<StartGroup>()
            val empty = mutableListOf<Group>()
            groups.forEach { group ->
                val list = actionsOfGroup[group.id].orEmpty().mapNotNull { actionsById[it] }
                if (list.isEmpty()) empty += group else withActions += StartGroup(group, list)
            }
            StartPage(
                groups = withActions,
                ungrouped = actions.filter { it.id !in groupedIds },
                emptyGroups = empty
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null   // null = noch nicht geladen
        )

    /**
     * true, solange das action-Formular den Launcher um ein Widget bittet: Das Formular schließt
     * dann bei ON_STOP nicht. MainActivity setzt bei ON_RESUME zurück.
     */
    var keepFormOpenOnStop = false

    // Beim Start die gemerkte Gruppe wieder aufklappen, wenn die App vor höchstens einer Minute verlassen wurde
    private val _expandedGroupId =
        MutableStateFlow(StartState.loadIfFresh(application)?.expandedGroupId)

    /** Die aufgeklappte Gruppe auf der Startseite (höchstens eine), null = alle zu. */
    val expandedGroupId: StateFlow<Long?> = _expandedGroupId

    /** Klappt die Gruppe auf (eine andere schließt sich dabei) oder wieder zu. */
    fun toggleGroup(id: Long) {
        _expandedGroupId.value = if (_expandedGroupId.value == id) null else id
    }

    /** Klappt alle Gruppen zu. */
    fun collapseAll() {
        _expandedGroupId.value = null
    }

    /** Speichert die Reihenfolge der Gruppen nach dem Ziehen: ids von oben nach unten. */
    fun reorderGroups(ids: List<Long>) {
        viewModelScope.launch { repository.reorderGroups(ids) }
    }

    /** Speichert die Reihenfolge der actions ohne Gruppe nach dem Ziehen. */
    fun reorderUngrouped(ids: List<Long>) {
        viewModelScope.launch { repository.reorderUngrouped(ids) }
    }

    /** Speichert die Reihenfolge der actions innerhalb einer Gruppe nach dem Ziehen. */
    fun reorderInGroup(groupId: Long, ids: List<Long>) {
        viewModelScope.launch { repository.reorderInGroup(groupId, ids) }
    }

    /** Fügt die action der Gruppe hinzu (ans Ende), nach dem Ziehen auf die Gruppenkarte. */
    fun addToGroup(actionId: Long, groupId: Long) {
        viewModelScope.launch { repository.addToGroup(actionId, groupId) }
    }

    /** Lädt eine Action fürs Bearbeiten-Formular. */
    suspend fun loadAction(id: Long): Action? = repository.getAction(id)

    /** Speichert die Action und ruft danach onDone auf. */
    fun saveAction(action: Action, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.saveAction(action)
            onDone()
        }
    }

    /** Löscht die Action und ruft danach onDone auf. */
    fun deleteAction(id: Long, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.deleteAction(id)
            onDone()
        }
    }

    /** Lädt eine Gruppe fürs Bearbeiten-Formular. */
    suspend fun loadGroup(id: Long): Group? = repository.getGroup(id)

    /** Speichert die Gruppe und ruft danach onDone auf. */
    fun saveGroup(group: Group, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.saveGroup(group)
            onDone()
        }
    }

    /** Anzahl der Actions einer Gruppe, für die Rückfrage beim Löschen. */
    suspend fun countActionsInGroup(groupId: Long): Int =
        repository.countActionsInGroup(groupId)

    /** Löscht die Gruppe und ruft danach onDone auf. */
    fun deleteGroup(id: Long, deleteActions: Boolean, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.deleteGroup(id, deleteActions)
            onDone()
        }
    }
}