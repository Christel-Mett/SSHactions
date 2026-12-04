package de.mymadworld.sshactions.data

import de.mymadworld.sshactions.data.db.ActionDao
import de.mymadworld.sshactions.data.db.ActionEntity
import de.mymadworld.sshactions.data.db.GroupDao
import de.mymadworld.sshactions.data.db.GroupEntity
import de.mymadworld.sshactions.data.model.Action
import de.mymadworld.sshactions.data.model.ActionSummary
import de.mymadworld.sshactions.data.model.Group
import de.mymadworld.sshactions.data.security.CryptoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

class ActionRepository(
    private val actionDao: ActionDao,
    private val groupDao: GroupDao
) {

    // ---------- Actions ----------

    /** Alle actions, für die Startseite. */
    fun observeAllActions(): Flow<List<ActionSummary>> =
        actionDao.observeAll().map { entities -> entities.map { it.toSummary() } }

    /** Alle Gruppenzugehörigkeiten als Paare (actionId, groupId), nach Position in der Gruppe. */
    fun observeMembers(): Flow<List<Pair<Long, Long>>> =
        actionDao.observeMembers().map { members -> members.map { it.actionId to it.groupId } }

    /** Lädt eine Action samt entschlüsseltem Befehl und ihren Gruppen. */
    suspend fun getAction(id: Long): Action? {
        val entity = actionDao.getAction(id) ?: return null
        val groupIds = actionDao.getGroupIds(id).toSet()
        return withContext(Dispatchers.IO) { entity.toAction(groupIds) }
    }

    /**
     * Legt die Action neu an (id = 0, ans Ende der Liste, neue uuid) oder aktualisiert sie.
     * Beim Aktualisieren bleibt die uuid aus der Datenbank, egal was in action.uuid steht.
     */
    suspend fun saveAction(action: Action) {
        if (action.id == 0L) {
            val entity = withContext(Dispatchers.IO) { action.toEntity(UUID.randomUUID().toString()) }
            actionDao.insertWithGroups(
                entity.copy(sortOrder = actionDao.nextSortOrder()),
                action.groupIds
            )
        } else {
            // Gibt es die action nicht mehr (z. B. inzwischen gelöscht), wird nichts gespeichert
            val uuid = actionDao.getUuid(action.id) ?: return
            val entity = withContext(Dispatchers.IO) { action.toEntity(uuid) }
            actionDao.updateWithGroups(entity, action.groupIds)
        }
    }

    suspend fun deleteAction(id: Long) = actionDao.deleteById(id)

    /** Speichert die Reihenfolge der actions ohne Gruppe: ids von oben nach unten. */
    suspend fun reorderUngrouped(ids: List<Long>) = actionDao.reorderUngrouped(ids)

    /** Speichert die Reihenfolge der actions innerhalb einer Gruppe: ids von oben nach unten. */
    suspend fun reorderInGroup(groupId: Long, ids: List<Long>) = actionDao.reorderInGroup(groupId, ids)

    /** Fügt die action der Gruppe hinzu (ans Ende). Liegt sie schon darin, passiert nichts. */
    suspend fun addToGroup(actionId: Long, groupId: Long) = actionDao.addToGroup(actionId, groupId)

    suspend fun countActionsOfHost(hostId: Long): Int = actionDao.countByHost(hostId)

    suspend fun deleteActionsOfHost(hostId: Long) = actionDao.deleteByHost(hostId)

    // ---------- Gruppen ----------

    fun observeGroups(): Flow<List<Group>> =
        groupDao.observeGroups().map { entities -> entities.map { it.toGroup() } }

    suspend fun getGroup(id: Long): Group? = groupDao.getGroup(id)?.toGroup()

    /** Legt die Gruppe neu an (id = 0, ans Ende der Liste) oder aktualisiert sie. */
    suspend fun saveGroup(group: Group) {
        val entity = group.toEntity()
        if (group.id == 0L) {
            groupDao.insert(entity.copy(sortOrder = actionDao.nextSortOrder()))
        } else {
            groupDao.update(entity)
        }
    }

    /** Speichert die Reihenfolge der Gruppen: ids von oben nach unten. */
    suspend fun reorderGroups(ids: List<Long>) = groupDao.reorder(ids)

    suspend fun countActionsInGroup(groupId: Long): Int = actionDao.countByGroup(groupId)

    /**
     * Löscht eine Gruppe. Ihre Verknüpfungen verschwinden dabei von selbst.
     * deleteActions = false: Alle actions bleiben erhalten; ohne andere Gruppe stehen sie danach direkt auf der Startseite.
     * deleteActions = true: Actions, die in keiner anderen Gruppe liegen, werden mitgelöscht.
     */
    suspend fun deleteGroup(id: Long, deleteActions: Boolean) {
        if (deleteActions) {
            actionDao.deleteActionsOnlyInGroup(id)
        }
        groupDao.deleteById(id)
    }

    // ---------- Umwandlungen ----------

    private fun ActionEntity.toSummary() = ActionSummary(
        id = id,
        label = label,
        hostId = hostId,
        locked = locked,
        sortOrder = sortOrder
    )

    private fun ActionEntity.toAction(groupIds: Set<Long>) = Action(
        id = id,
        label = label,
        hostId = hostId,
        // Nicht entschlüsselbar: Das Feld bleibt leer und die App stürzt nicht ab.
        command = runCatching { CryptoManager.decrypt(commandEncrypted) }.getOrNull() ?: "",
        locked = locked,
        groupIds = groupIds,
        sortOrder = sortOrder,
        timeoutSeconds = timeoutSeconds,
        longRunning = longRunning,
        uuid = uuid
    )

    private fun Action.toEntity(uuid: String) = ActionEntity(
        id = id,
        label = label,
        hostId = hostId,
        commandEncrypted = CryptoManager.encrypt(command),
        locked = locked,
        sortOrder = sortOrder,
        timeoutSeconds = timeoutSeconds,
        longRunning = longRunning,
        uuid = uuid
    )

    private fun GroupEntity.toGroup() = Group(
        id = id,
        label = label,
        sortOrder = sortOrder
    )

    private fun Group.toEntity() = GroupEntity(
        id = id,
        label = label,
        sortOrder = sortOrder
    )
}