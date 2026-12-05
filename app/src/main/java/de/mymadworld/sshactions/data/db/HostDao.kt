package de.mymadworld.sshactions.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * Datenbankbefehle für die Tabelle "hosts".
 */
@Dao
interface HostDao {

    /** Alle Hosts in der gespeicherten Reihenfolge. Aktualisiert sich automatisch. */
    @Query("SELECT * FROM hosts ORDER BY sortOrder, id")
    fun observeAll(): Flow<List<HostEntity>>

    /** Alle Hosts auf einmal, für die Sicherung. */
    @Query("SELECT * FROM hosts ORDER BY sortOrder, id")
    suspend fun getAll(): List<HostEntity>

    /** Einen Host anhand seiner id holen (oder null, wenn es ihn nicht gibt). */
    @Query("SELECT * FROM hosts WHERE id = :id")
    suspend fun getById(id: Long): HostEntity?

    /** Neuen Host speichern. Gibt die neu vergebene id zurück. */
    @Insert
    suspend fun insert(host: HostEntity): Long

    /** Vorhandenen Host ändern (erkannt an der id). */
    @Update
    suspend fun update(host: HostEntity)

    /** Host löschen (erkannt an der id). */
    @Delete
    suspend fun delete(host: HostEntity)

    /** Nächste freie Position: neue Hosts kommen ans Ende der Liste. */
    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM hosts")
    suspend fun nextSortOrder(): Int

    @Query("UPDATE hosts SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: Long, sortOrder: Int)

    /** Speichert die Reihenfolge: ids von oben nach unten. Alles oder nichts. */
    @Transaction
    suspend fun reorder(ids: List<Long>) {
        ids.forEachIndexed { index, id -> updateSortOrder(id, index) }
    }

    /** Setzt das (verschlüsselte) Passwort, beim Import für Hosts ohne Passwort. */
    @Query("UPDATE hosts SET passwordEncrypted = :passwordEncrypted WHERE id = :id")
    suspend fun updatePassword(id: Long, passwordEncrypted: String)

    /** Setzt den (verschlüsselten) privaten und den öffentlichen Schlüssel, beim Import für Hosts ohne Schlüssel. */
    @Query("UPDATE hosts SET privateKeyEncrypted = :privateKeyEncrypted, publicKey = :publicKey WHERE id = :id")
    suspend fun updateKeys(id: Long, privateKeyEncrypted: String, publicKey: String?)

    /** Hosts mit Anmeldeart Passwort, aber ohne Passwort; für den Hinweis nach dem Import. */
    @Query("SELECT COUNT(*) FROM hosts WHERE authType != 'KEY' AND passwordEncrypted IS NULL")
    suspend fun countWithoutPassword(): Int

    /** Hosts mit Anmeldeart Schlüssel, aber ohne privaten Schlüssel; für den Hinweis nach dem Import. */
    @Query("SELECT COUNT(*) FROM hosts WHERE authType = 'KEY' AND privateKeyEncrypted IS NULL")
    suspend fun countWithoutKey(): Int

    /** Anzahl aller Hosts; für den ersten Import ohne Displaysperre (App leer?). */
    @Query("SELECT COUNT(*) FROM hosts")
    suspend fun count(): Int

    /** Löscht alle Hosts (Import „ersetzen“). */
    @Query("DELETE FROM hosts")
    suspend fun deleteAll()

    /** Merkt sich den Schlüssel des Servers. null = gemerkten Schlüssel vergessen. */
    @Query("UPDATE hosts SET hostKey = :hostKey WHERE id = :id")
    suspend fun updateHostKey(id: Long, hostKey: String?)
}