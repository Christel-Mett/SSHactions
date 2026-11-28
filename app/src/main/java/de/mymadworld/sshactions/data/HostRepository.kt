package de.mymadworld.sshactions.data

import de.mymadworld.sshactions.data.db.ActionDao
import de.mymadworld.sshactions.data.db.HostDao
import de.mymadworld.sshactions.data.db.HostEntity
import de.mymadworld.sshactions.data.model.Host
import de.mymadworld.sshactions.data.model.HostSummary
import de.mymadworld.sshactions.data.security.CryptoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class HostRepository(
    private val hostDao: HostDao,
    private val actionDao: ActionDao
) {

    /** Liefert die Hostliste und meldet sich bei jeder Änderung neu. */
    fun observeHosts(): Flow<List<HostSummary>> =
        hostDao.observeAll().map { entities ->
            entities.map { HostSummary(id = it.id, label = it.label) }
        }

    /** Lädt einen Host samt entschlüsseltem Passwort. */
    suspend fun getHost(id: Long): Host? {
        val entity = hostDao.getById(id) ?: return null
        return withContext(Dispatchers.IO) { entity.toHost() }
    }

    /** Legt den Host neu an (id = 0) oder aktualisiert ihn. Liefert seine id. */
    suspend fun saveHost(host: Host): Long {
        val entity = withContext(Dispatchers.IO) { host.toEntity() }
        if (host.id == 0L) {
            // Neue Hosts ans Ende der Liste
            return hostDao.insert(entity.copy(sortOrder = hostDao.nextSortOrder()))
        } else {
            val existing = hostDao.getById(host.id)
            // Der gemerkte Schlüssel gilt nur für dieselbe Adresse und denselben Port.
            val keptHostKey = existing
                ?.takeIf { it.address == host.address && it.port == host.port }
                ?.hostKey
            // Position in der Liste bleibt beim Bearbeiten erhalten
            hostDao.update(entity.copy(hostKey = keptHostKey, sortOrder = existing?.sortOrder ?: 0))
            return host.id
        }
    }

    /** Speichert die Reihenfolge der Hosts: ids von oben nach unten. */
    suspend fun reorderHosts(ids: List<Long>) = hostDao.reorder(ids)

    /** Merkt sich den Schlüssel des Servers nach der ersten erfolgreichen Anmeldung. */
    suspend fun rememberHostKey(hostId: Long, hostKey: String) =
        hostDao.updateHostKey(hostId, hostKey)

    /** Vergisst den Schlüssel. Beim nächsten Verbinden wird er neu gemerkt. */
    suspend fun forgetHostKey(hostId: Long) =
        hostDao.updateHostKey(hostId, null)

    /** Anzahl der Actions dieses Hosts, für die Rückfrage beim Löschen. */
    suspend fun countActions(hostId: Long): Int = actionDao.countByHost(hostId)

    /**
     * Löscht einen Host.
     * deleteActions = false: Seine Actions bleiben erhalten, nur ohne Host (SET_NULL).
     * deleteActions = true: Seine Actions werden mitgelöscht.
     */
    suspend fun deleteHost(id: Long, deleteActions: Boolean) {
        val entity = hostDao.getById(id) ?: return
        if (deleteActions) {
            actionDao.deleteByHost(id)
        }
        hostDao.delete(entity)
    }

    private fun HostEntity.toHost() = Host(
        id = id,
        label = label,
        address = address,
        port = port,
        username = username,
        authType = authType,
        // Nicht entschlüsselbar: Das Feld bleibt leer und die App stürzt nicht ab.
        password = passwordEncrypted?.let { encrypted ->
            runCatching { CryptoManager.decrypt(encrypted) }.getOrNull()
        },
        hostKey = hostKey,
        // Nicht entschlüsselbar: kein Schlüssel, die Anmeldung meldet das dann
        privateKey = privateKeyEncrypted?.let { encrypted ->
            runCatching { CryptoManager.decrypt(encrypted) }.getOrNull()
        },
        publicKey = publicKey
    )

    private fun Host.toEntity() = HostEntity(
        id = id,
        label = label,
        address = address,
        port = port,
        username = username,
        authType = authType,
        // Ein leeres Passwort wird als "kein Passwort" gespeichert.
        passwordEncrypted = password
            ?.takeIf { it.isNotEmpty() }
            ?.let { CryptoManager.encrypt(it) },
        // Schlüssel nur bei Anmeldeart "Schlüssel"; bei "Passwort" werden sie gelöscht
        privateKeyEncrypted = privateKey
            ?.takeIf { usesKey && it.isNotEmpty() }
            ?.let { CryptoManager.encrypt(it) },
        publicKey = publicKey?.takeIf { usesKey }
    )
}