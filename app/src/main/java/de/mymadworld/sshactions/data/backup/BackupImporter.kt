package de.mymadworld.sshactions.data.backup

import android.content.Context
import androidx.room.withTransaction
import de.mymadworld.sshactions.data.db.ActionEntity
import de.mymadworld.sshactions.data.db.AppDatabase
import de.mymadworld.sshactions.data.db.GroupEntity
import de.mymadworld.sshactions.data.db.GroupMemberEntity
import de.mymadworld.sshactions.data.db.HostEntity
import de.mymadworld.sshactions.data.security.CryptoManager
import de.mymadworld.sshactions.ui.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

/** Ergebnis eines Imports, für die Meldung am Ende. */
data class ImportResult(
    /** Neu angelegt. */
    val added: BackupCounts,
    /** Schon vorhanden, nicht doppelt angelegt (nur beim Hinzufügen). */
    val existing: BackupCounts,
    /** Hosts in der App (Anmeldeart Passwort), bei denen danach noch das Passwort fehlt. */
    val hostsWithoutPassword: Int,
    /** Hosts in der App (Anmeldeart Schlüssel), bei denen danach noch der private Schlüssel fehlt. */
    val hostsWithoutKey: Int
)

/**
 * Spielt eine gelesene Sicherung ein. Alles geschieht in einer Datenbank-Transaktion:
 * Geht unterwegs etwas schief, bleibt die Datenbank wie vorher.
 *
 * replace = false („behalten und hinzufügen“): Vorhandenes bleibt. Gleiche Einträge werden
 * nicht doppelt angelegt:
 *  - Host gleich bei gleichem Namen, Adresse, Port und Benutzernamen. Nichts wird überschrieben,
 *    nur ein fehlendes Passwort, ein fehlender Host-Key bzw. ein fehlender Schlüssel wird ergänzt.
 *  - Gruppe gleich bei gleichem Namen.
 *  - action gleich bei gleicher uuid (auch wenn sich Name, Befehl usw. inzwischen unterscheiden),
 *    sonst bei gleichem Namen, Host, Befehl, Sperre, Zeitlimit und Häkchen „Laufzeit >3 min“ (die vorhandene
 *    behält ihre uuid, die aus der Datei wird verworfen). Sie kommt zusätzlich in Gruppen der Sicherung,
 *    in denen sie noch nicht liegt. Neu angelegte actions übernehmen die uuid aus der Datei, falls sie
 *    in der App noch frei ist; ohne uuid (ältere Sicherungen) bekommen sie eine neue.
 *  Danach gilt die Reihenfolge der Sicherung (Hosts, Gruppen, actions ohne Gruppe, Inhalt jeder
 *  Gruppe); Einträge, die nur in der App stehen, folgen dahinter in ihrer bisherigen Reihenfolge.
 *  Die Einstellungen werden aus der Sicherung übernommen.
 *
 * replace = true („löschen und ersetzen“): Alles wird gelöscht, danach steht nur der Inhalt
 * der Sicherung in der App, mit ihren Reihenfolgen, Einstellungen und uuids.
 * In beiden Fällen werden die Einstellungen erst nach geglückter Transaktion übernommen.
 *
 * Verglichen wird nur mit dem, was vor dem Import vorhanden war.
 *
 * requireEmpty = true (erster Import ohne Displaysperre): Nur erlaubt, solange es keine Hosts und keine
 * actions gibt (Gruppen zählen nicht). Geprüft in derselben Transaktion; sonst NotEmptyException,
 * und nichts wird geändert.
 */
class BackupImporter(private val context: Context) {

    /** Die App enthält schon Hosts oder actions; Import ohne Displaysperre nicht erlaubt. */
    class NotEmptyException : Exception()

    /** true, wenn es keine Hosts und keine actions gibt (Gruppen zählen nicht). */
    suspend fun appIsEmpty(): Boolean = withContext(Dispatchers.IO) {
        val db = AppDatabase.getInstance(context)
        db.hostDao().count() == 0 && db.actionDao().count() == 0
    }

    suspend fun import(content: BackupContent, replace: Boolean, requireEmpty: Boolean = false): ImportResult =
        withContext(Dispatchers.IO) {
            val db = AppDatabase.getInstance(context)
            val hostDao = db.hostDao()
            val groupDao = db.groupDao()
            val actionDao = db.actionDao()

            val result = db.withTransaction {
                if (requireEmpty && (hostDao.count() > 0 || actionDao.count() > 0)) {
                    throw NotEmptyException()
                }
                var addedHosts = 0
                var addedGroups = 0
                var addedActions = 0
                var existingHosts = 0
                var existingGroups = 0
                var existingActions = 0

                if (replace) {
                    actionDao.deleteAllMembers()
                    actionDao.deleteAll()
                    groupDao.deleteAll()
                    hostDao.deleteAll()
                }

                // ---------- Hosts ----------
                // Vorhandene (vor dem Import) nach Name, Adresse, Port, Benutzername
                val existingHostByKey = if (replace) emptyMap() else
                    hostDao.getAll().associateBy { HostKey(it.label, it.address, it.port, it.username) }

                val hostIdMap = mutableMapOf<Long, Long>()   // id in der Datei -> id in der App
                content.hosts.sortedBy { it.sortOrder }.forEachIndexed { index, host ->
                    val match = existingHostByKey[HostKey(host.label, host.address, host.port, host.username)]
                    if (match != null) {
                        hostIdMap[host.id] = match.id
                        existingHosts++
                        // Nichts überschreiben, nur Lücken füllen
                        if (match.passwordEncrypted == null && !host.password.isNullOrEmpty()) {
                            hostDao.updatePassword(match.id, CryptoManager.encrypt(host.password))
                        }
                        if (match.hostKey == null && host.hostKey != null) {
                            hostDao.updateHostKey(match.id, host.hostKey)
                        }
                        if (match.privateKeyEncrypted == null && !host.privateKey.isNullOrEmpty()) {
                            hostDao.updateKeys(match.id, CryptoManager.encrypt(host.privateKey), host.publicKey)
                        }
                    } else {
                        hostIdMap[host.id] = hostDao.insert(
                            HostEntity(
                                label = host.label,
                                address = host.address,
                                port = host.port,
                                username = host.username,
                                authType = host.authType,
                                passwordEncrypted = host.password
                                    ?.takeIf { it.isNotEmpty() }
                                    ?.let { CryptoManager.encrypt(it) },
                                hostKey = host.hostKey,
                                sortOrder = if (replace) index else hostDao.nextSortOrder(),
                                privateKeyEncrypted = host.privateKey
                                    ?.takeIf { host.usesKey && it.isNotEmpty() }
                                    ?.let { CryptoManager.encrypt(it) },
                                publicKey = host.publicKey?.takeIf { host.usesKey }
                            )
                        )
                        addedHosts++
                    }
                }

                // ---------- Gruppen ----------
                val existingGroupByLabel = if (replace) emptyMap() else
                    groupDao.getAll().groupBy { it.label }.mapValues { it.value.first() }

                val groupIdMap = mutableMapOf<Long, Long>()
                content.groups.sortedBy { it.sortOrder }.forEachIndexed { index, group ->
                    val match = existingGroupByLabel[group.label]
                    if (match != null) {
                        groupIdMap[group.id] = match.id
                        existingGroups++
                    } else {
                        groupIdMap[group.id] = groupDao.insert(
                            GroupEntity(
                                label = group.label,
                                sortOrder = if (replace) index else actionDao.nextSortOrder()
                            )
                        )
                        addedGroups++
                    }
                }

                // ---------- actions ----------
                val actionsBefore = if (replace) emptyList() else actionDao.getAll()
                // Vorhandene nach fester Kennung
                val existingActionByUuid = actionsBefore.associateBy { it.uuid }
                // Bereits vergebene Kennungen (vorhandene und in diesem Import neu angelegte)
                val usedUuids = actionsBefore.mapTo(mutableSetOf()) { it.uuid }
                // Vorhandene mit entschlüsseltem Befehl, zum Vergleich
                val existingActionByKey =
                    actionsBefore.mapNotNull { entity ->
                        val command = runCatching { CryptoManager.decrypt(entity.commandEncrypted) }
                            .getOrNull() ?: return@mapNotNull null
                        ActionKey(
                            entity.label, entity.hostId, command, entity.locked, entity.timeoutSeconds, entity.longRunning
                        ) to entity
                    }.toMap()

                val actionIdMap = mutableMapOf<Long, Long>()
                content.actions.sortedBy { it.sortOrder }.forEachIndexed { index, action ->
                    val hostId = action.hostId?.let { hostIdMap[it] }
                    val match = action.uuid?.let { existingActionByUuid[it] }
                        ?: existingActionByKey[
                            ActionKey(
                                action.label, hostId, action.command, action.locked, action.timeoutSeconds, action.longRunning
                            )
                        ]
                    if (match != null) {
                        actionIdMap[action.id] = match.id
                        existingActions++
                    } else {
                        actionIdMap[action.id] = actionDao.insert(
                            ActionEntity(
                                label = action.label,
                                hostId = hostId,
                                commandEncrypted = CryptoManager.encrypt(action.command),
                                locked = action.locked,
                                longRunning = action.longRunning,
                                sortOrder = if (replace) index else actionDao.nextSortOrder(),
                                timeoutSeconds = action.timeoutSeconds,
                                uuid = action.uuid?.takeIf { it !in usedUuids }
                                    ?: UUID.randomUUID().toString()
                            ).also { usedUuids += it.uuid }
                        )
                        addedActions++
                    }
                }

                // ---------- Gruppenzugehörigkeiten ----------
                content.members
                    .sortedWith(compareBy({ it.groupId }, { it.sortOrder }))
                    .forEach { member ->
                        val actionId = actionIdMap[member.actionId] ?: return@forEach
                        val groupId = groupIdMap[member.groupId] ?: return@forEach
                        if (replace) {
                            actionDao.insertMember(GroupMemberEntity(actionId, groupId, member.sortOrder))
                        } else {
                            // ans Ende der Gruppe; liegt sie schon darin, passiert nichts
                            actionDao.addToGroup(actionId, groupId)
                        }
                    }

                if (!replace) {
                    applyBackupOrder(content, hostIdMap, groupIdMap, actionIdMap)
                }

                ImportResult(
                    added = BackupCounts(addedHosts, addedGroups, addedActions),
                    existing = BackupCounts(existingHosts, existingGroups, existingActions),
                    hostsWithoutPassword = hostDao.countWithoutPassword(),
                    hostsWithoutKey = hostDao.countWithoutKey()
                )
            }

            // Einstellungen erst nach geglückter Transaktion
            withContext(Dispatchers.Main) { AppSettings.restore(context, content.settings) }
            result
        }

    /**
     * Beim Hinzufügen: Reihenfolge der Sicherung auf alle betroffenen Einträge übertragen.
     * Was nur in der App steht, kommt dahinter (bisherige Reihenfolge). Läuft in der Transaktion.
     */
    private suspend fun applyBackupOrder(
        content: BackupContent,
        hostIdMap: Map<Long, Long>,
        groupIdMap: Map<Long, Long>,
        actionIdMap: Map<Long, Long>
    ) {
        val db = AppDatabase.getInstance(context)
        val hostDao = db.hostDao()
        val groupDao = db.groupDao()
        val actionDao = db.actionDao()

        /** Zuerst die Einträge der Sicherung (in ihrer Reihenfolge), dann die übrigen. */
        fun merged(fromBackup: List<Long>, current: List<Long>): List<Long> {
            val first = fromBackup.distinct()
            return first + current.filter { it !in first }
        }

        hostDao.reorder(
            merged(
                content.hosts.sortedBy { it.sortOrder }.mapNotNull { hostIdMap[it.id] },
                hostDao.getAll().map { it.id }
            )
        )
        groupDao.reorder(
            merged(
                content.groups.sortedBy { it.sortOrder }.mapNotNull { groupIdMap[it.id] },
                groupDao.getAll().map { it.id }
            )
        )
        // actions.sortOrder bestimmt die Reihenfolge der actions ohne Gruppe
        actionDao.reorderUngrouped(
            merged(
                content.actions.sortedBy { it.sortOrder }.mapNotNull { actionIdMap[it.id] },
                actionDao.getAll().map { it.id }
            )
        )
        // Inhalt jeder Gruppe aus der Sicherung
        val currentMembers = actionDao.getAllMembers().groupBy({ it.groupId }, { it.actionId })
        content.members.groupBy { it.groupId }.forEach { (backupGroupId, members) ->
            val groupId = groupIdMap[backupGroupId] ?: return@forEach
            actionDao.reorderInGroup(
                groupId,
                merged(
                    members.sortedBy { it.sortOrder }.mapNotNull { actionIdMap[it.actionId] },
                    currentMembers[groupId].orEmpty()
                )
            )
        }
    }

    private data class HostKey(val label: String, val address: String, val port: Int, val username: String)

    private data class ActionKey(
        val label: String,
        val hostId: Long?,
        val command: String,
        val locked: Boolean,
        val timeoutSeconds: Int,
        val longRunning: Boolean
    ) {
        // Verhindert, dass der Befehl versehentlich im Log landet.
        override fun toString() = "ActionKey(label=$label, command=***)"
    }
}
