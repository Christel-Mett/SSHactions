package de.mymadworld.sshactions.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Lese- und Schreibzugriffe auf die Tabelle der Gruppen. */
@Dao
interface GroupDao {

    /** Alle Gruppen; die Liste aktualisiert sich bei Änderungen von selbst. */
    @Query("SELECT * FROM action_groups ORDER BY sortOrder, id")
    fun observeGroups(): Flow<List<GroupEntity>>

    /** Alle Gruppen auf einmal, für die Sicherung. */
    @Query("SELECT * FROM action_groups ORDER BY sortOrder, id")
    suspend fun getAll(): List<GroupEntity>

    @Query("SELECT * FROM action_groups WHERE id = :id")
    suspend fun getGroup(id: Long): GroupEntity?

    /** Legt eine Gruppe an und liefert ihre neue ID. */
    @Insert
    suspend fun insert(group: GroupEntity): Long

    @Update
    suspend fun update(group: GroupEntity)

    /** Löscht alle Gruppen (Import „ersetzen“). */
    @Query("DELETE FROM action_groups")
    suspend fun deleteAll()

    @Query("UPDATE action_groups SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: Long, sortOrder: Int)

    /** Speichert die Reihenfolge der Gruppen: ids von oben nach unten. Alles oder nichts. */
    @Transaction
    suspend fun reorder(ids: List<Long>) {
        ids.forEachIndexed { index, id -> updateSortOrder(id, index) }
    }

    /** Löscht die Gruppe. Ihre Actions wandern dabei auf die Startseite (SET_NULL). */
    @Query("DELETE FROM action_groups WHERE id = :id")
    suspend fun deleteById(id: Long)
}