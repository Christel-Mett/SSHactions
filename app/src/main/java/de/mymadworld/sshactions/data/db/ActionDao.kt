package de.mymadworld.sshactions.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Lese- und Schreibzugriffe auf die Actions und ihre Gruppenzugehörigkeiten. */
@Dao
interface ActionDao {

    /** Alle actions, für die Startseite. */
    @Query("SELECT * FROM actions ORDER BY sortOrder, id")
    fun observeAll(): Flow<List<ActionEntity>>

    /** Alle Gruppenzugehörigkeiten, für die Startseite mit aufklappbaren Gruppen. */
    @Query("SELECT * FROM action_group_members ORDER BY sortOrder, actionId")
    fun observeMembers(): Flow<List<GroupMemberEntity>>

    /** Alle actions auf einmal, für die Sicherung. */
    @Query("SELECT * FROM actions ORDER BY sortOrder, id")
    suspend fun getAll(): List<ActionEntity>

    /** Alle Gruppenzugehörigkeiten auf einmal, für die Sicherung. */
    @Query("SELECT * FROM action_group_members ORDER BY groupId, sortOrder, actionId")
    suspend fun getAllMembers(): List<GroupMemberEntity>

    @Query("SELECT * FROM actions WHERE id = :id")
    suspend fun getAction(id: Long): ActionEntity?

    /** action über ihre feste Kennung, z. B. für ein Widget. null = gibt es nicht (mehr). */
    @Query("SELECT * FROM actions WHERE uuid = :uuid")
    suspend fun getByUuid(uuid: String): ActionEntity?

    /** Wie getByUuid, meldet aber jede Änderung (für die Widgets). */
    @Query("SELECT * FROM actions WHERE uuid = :uuid")
    fun observeByUuid(uuid: String): Flow<ActionEntity?>

    /** Feste Kennung einer action, null = gibt es nicht. */
    @Query("SELECT uuid FROM actions WHERE id = :id")
    suspend fun getUuid(id: Long): String?

    /** Die IDs aller Gruppen, in denen eine Action liegt. */
    @Query("SELECT groupId FROM action_group_members WHERE actionId = :actionId")
    suspend fun getGroupIds(actionId: Long): List<Long>

    /** Anzahl aller actions; für den ersten Import ohne Displaysperre (App leer?). */
    @Query("SELECT COUNT(*) FROM actions")
    suspend fun count(): Int

    /** Anzahl der Actions eines Hosts, für die Rückfrage beim Löschen. */
    @Query("SELECT COUNT(*) FROM actions WHERE hostId = :hostId")
    suspend fun countByHost(hostId: Long): Int

    /** Anzahl der Actions einer Gruppe, für die Rückfrage beim Löschen. */
    @Query("SELECT COUNT(*) FROM action_group_members WHERE groupId = :groupId")
    suspend fun countByGroup(groupId: Long): Int

    /** Nächste freie Position für neue Actions und Gruppen. */
    @Query("SELECT MAX(highest) + 1 FROM (SELECT COALESCE(MAX(sortOrder), 0) AS highest FROM actions UNION ALL SELECT COALESCE(MAX(sortOrder), 0) FROM action_groups)")
    suspend fun nextSortOrder(): Int

    /** Nächste freie Position innerhalb einer Gruppe. */
    @Query("SELECT COALESCE(MAX(sortOrder), 0) + 1 FROM action_group_members WHERE groupId = :groupId")
    suspend fun nextSortOrderInGroup(groupId: Long): Int

    /** Legt eine Action an und liefert ihre neue ID. */
    @Insert
    suspend fun insert(action: ActionEntity): Long

    @Update
    suspend fun update(action: ActionEntity)

    @Query("DELETE FROM actions WHERE id = :id")
    suspend fun deleteById(id: Long)

    /** Löscht alle Actions eines Hosts ("Actions auch löschen"). */
    @Query("DELETE FROM actions WHERE hostId = :hostId")
    suspend fun deleteByHost(hostId: Long)

    /** Löscht nur die Actions dieser Gruppe, die in keiner anderen Gruppe liegen. */
    @Query(
        "DELETE FROM actions " +
                "WHERE id IN (SELECT actionId FROM action_group_members WHERE groupId = :groupId) " +
                "AND id NOT IN (SELECT actionId FROM action_group_members WHERE groupId != :groupId)"
    )
    suspend fun deleteActionsOnlyInGroup(groupId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMember(member: GroupMemberEntity)

    /** Löscht alle actions (Import „ersetzen“). */
    @Query("DELETE FROM actions")
    suspend fun deleteAll()

    /** Löscht alle Gruppenzugehörigkeiten (Import „ersetzen“). */
    @Query("DELETE FROM action_group_members")
    suspend fun deleteAllMembers()

    @Query("UPDATE actions SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: Long, sortOrder: Int)

    @Query("UPDATE action_group_members SET sortOrder = :sortOrder WHERE groupId = :groupId AND actionId = :actionId")
    suspend fun updateSortOrderInGroup(groupId: Long, actionId: Long, sortOrder: Int)

    /** Speichert die Reihenfolge der actions ohne Gruppe: ids von oben nach unten. */
    @Transaction
    suspend fun reorderUngrouped(ids: List<Long>) {
        ids.forEachIndexed { index, id -> updateSortOrder(id, index) }
    }

    /** Speichert die Reihenfolge innerhalb einer Gruppe: ids von oben nach unten. */
    @Transaction
    suspend fun reorderInGroup(groupId: Long, ids: List<Long>) {
        ids.forEachIndexed { index, id -> updateSortOrderInGroup(groupId, id, index) }
    }

    /** Fügt eine action einer Gruppe hinzu, ans Ende. Liegt sie schon darin, passiert nichts. */
    @Transaction
    suspend fun addToGroup(actionId: Long, groupId: Long) {
        insertMember(
            GroupMemberEntity(
                actionId = actionId,
                groupId = groupId,
                sortOrder = nextSortOrderInGroup(groupId)
            )
        )
    }

    @Query("DELETE FROM action_group_members WHERE actionId = :actionId AND groupId = :groupId")
    suspend fun deleteMember(actionId: Long, groupId: Long)

    /** Setzt die Gruppen einer Action. Bereits vorhandene behalten ihre Position. */
    @Transaction
    suspend fun setGroups(actionId: Long, groupIds: Set<Long>) {
        val existing = getGroupIds(actionId).toSet()
        (existing - groupIds).forEach { deleteMember(actionId, it) }
        (groupIds - existing).forEach { groupId ->
            insertMember(
                GroupMemberEntity(
                    actionId = actionId,
                    groupId = groupId,
                    sortOrder = nextSortOrderInGroup(groupId)
                )
            )
        }
    }

    /** Legt eine Action samt Gruppen an: entweder klappt beides oder nichts davon. */
    @Transaction
    suspend fun insertWithGroups(action: ActionEntity, groupIds: Set<Long>) {
        val id = insert(action)
        setGroups(id, groupIds)
    }

    /** Aktualisiert eine Action samt Gruppen: entweder klappt beides oder nichts davon. */
    @Transaction
    suspend fun updateWithGroups(action: ActionEntity, groupIds: Set<Long>) {
        update(action)
        setGroups(action.id, groupIds)
    }
}