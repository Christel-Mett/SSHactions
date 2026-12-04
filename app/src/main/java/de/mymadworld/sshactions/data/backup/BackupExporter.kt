package de.mymadworld.sshactions.data.backup

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import de.mymadworld.sshactions.data.db.AppDatabase
import de.mymadworld.sshactions.data.security.CryptoManager
import de.mymadworld.sshactions.ui.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * Aufbau einer Sicherungsdatei (JSON). Spätere App-Versionen erkennen ältere Dateien
 * an FORMAT_VERSION und lesen sie weiter ein.
 *
 * {
 *   "format": "sshactions-backup", "formatVersion": 1, "encrypted": false,
 *   "createdAt": "2026-11-15T11:47:00+01:00", "appVersion": "1.0",
 *   "data": {
 *     "settings": { "color_profile": "BRAUN" },
 *     "hosts":   [ { id, label, address, port, username, authType, hostKey?, sortOrder, password?,
 *                    publicKey?, privateKey? } ],
 *     "groups":  [ { id, label, sortOrder } ],
 *     "actions": [ { id, label, hostId?, command, locked, sortOrder, timeoutSeconds, longRunning, uuid } ],
 *     "members": [ { actionId, groupId, sortOrder } ]
 *   }
 * }
 * Die ids gelten nur innerhalb der Datei; beim Import werden sie neu vergeben.
 * uuid ist dagegen die feste Kennung der action und bleibt beim Import erhalten (für Widgets).
 *
 * Verschlüsselt ("encrypted": true) enthält "data" stattdessen das obige data-Objekt
 * verschlüsselt (Base64), dazu stehen "kdf" und "cipher" im Kopf (siehe BackupCrypto).
 * Nur verschlüsselte Sicherungen enthalten die Passwörter und privaten Schlüssel der Hosts.
 *
 * Versionen: 1 = bis Datenbank 6 (ohne SSH-Schlüssel); 2 = mit publicKey/privateKey (authType "KEY");
 * 3 = actions mit longRunning (Datenbank 8); timeoutSeconds ist seitdem der Verbindungs-Timeout;
 * 4 = actions mit uuid (Datenbank 9).
 * Der Leser (BackupReader) kann alle Versionen bis FORMAT_VERSION.
 */
object BackupFormat {
    const val FORMAT_NAME = "sshactions-backup"
    const val FORMAT_VERSION = 4
}

/** Erstellt Sicherungen aller Daten. */
class BackupExporter(private val context: Context) {

    /** Vorschlag für den Dateinamen, z. B. sshactions-2026-11-15_1147.json */
    fun suggestedFileName(): String =
        "sshactions-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmm")) + ".json"

    /**
     * Unverschlüsselte Sicherung ohne Passwörter in die gewählte Datei schreiben.
     * Liefert die Anzahl der gesicherten Hosts, Gruppen und actions.
     */
    suspend fun exportPlain(target: Uri): BackupCounts = withContext(Dispatchers.IO) {
        val (data, counts) = buildData(includePasswords = false)
        val file = header(encrypted = false).put("data", data)
        write(target, readable(file.toString(2)))
        counts
    }

    /**
     * Verschlüsselte Sicherung mit Passwörtern in die gewählte Datei schreiben.
     * Das Ableiten des Schlüssels dauert ein paar Sekunden.
     */
    suspend fun exportEncrypted(target: Uri, password: CharArray): BackupCounts =
        withContext(Dispatchers.Default) {
            val (data, counts) = buildData(includePasswords = true)
            val file = header(encrypted = true)
            BackupCrypto.encryptInto(file, data.toString().toByteArray(Charsets.UTF_8), password)
            withContext(Dispatchers.IO) { write(target, readable(file.toString(2))) }
            counts
        }

    /** Kopf der Datei: Format, Version, verschlüsselt ja/nein, Zeitpunkt, App-Version. */
    private fun header(encrypted: Boolean): JSONObject = JSONObject()
        .put("format", BackupFormat.FORMAT_NAME)
        .put("formatVersion", BackupFormat.FORMAT_VERSION)
        .put("encrypted", encrypted)
        .put("createdAt", OffsetDateTime.now().truncatedTo(ChronoUnit.SECONDS).toString())
        .put("appVersion", appVersion())

    /** Liest alles aus der Datenbank und den Einstellungen. Befehle (und ggf. Passwörter) im Klartext. */
    private suspend fun buildData(includePasswords: Boolean): Pair<JSONObject, BackupCounts> {
        val db = AppDatabase.getInstance(context)
        val hosts = db.hostDao().getAll()
        val groups = db.groupDao().getAll()
        val actions = db.actionDao().getAll()
        val members = db.actionDao().getAllMembers()

        val settings = JSONObject()
        AppSettings.backupValues().forEach { (key, value) -> settings.put(key, value) }

        val hostArray = JSONArray()
        hosts.forEach { host ->
            val json = JSONObject()
                .put("id", host.id)
                .put("label", host.label)
                .put("address", host.address)
                .put("port", host.port)
                .put("username", host.username)
                .put("authType", host.authType)
                .put("sortOrder", host.sortOrder)
            host.hostKey?.let { json.put("hostKey", it) }
            host.publicKey?.let { json.put("publicKey", it) }
            if (includePasswords) {
                host.passwordEncrypted
                    ?.let { runCatching { CryptoManager.decrypt(it) }.getOrNull() }
                    ?.let { json.put("password", it) }
                // Privater Schlüssel nur in der verschlüsselten Sicherung
                host.privateKeyEncrypted
                    ?.let { runCatching { CryptoManager.decrypt(it) }.getOrNull() }
                    ?.let { json.put("privateKey", it) }
            }
            hostArray.put(json)
        }

        val groupArray = JSONArray()
        groups.forEach { group ->
            groupArray.put(
                JSONObject()
                    .put("id", group.id)
                    .put("label", group.label)
                    .put("sortOrder", group.sortOrder)
            )
        }

        val actionArray = JSONArray()
        actions.forEach { action ->
            val json = JSONObject()
                .put("id", action.id)
                .put("label", action.label)
                // Nicht entschlüsselbar: leer sichern, wie im Formular
                .put("command", runCatching { CryptoManager.decrypt(action.commandEncrypted) }.getOrNull() ?: "")
                .put("locked", action.locked)
                .put("sortOrder", action.sortOrder)
                .put("timeoutSeconds", action.timeoutSeconds)
                .put("longRunning", action.longRunning)
                .put("uuid", action.uuid)
            action.hostId?.let { json.put("hostId", it) }
            actionArray.put(json)
        }

        val memberArray = JSONArray()
        members.forEach { member ->
            memberArray.put(
                JSONObject()
                    .put("actionId", member.actionId)
                    .put("groupId", member.groupId)
                    .put("sortOrder", member.sortOrder)
            )
        }

        val data = JSONObject()
            .put("settings", settings)
            .put("hosts", hostArray)
            .put("groups", groupArray)
            .put("actions", actionArray)
            .put("members", memberArray)
        return data to BackupCounts(hosts.size, groups.size, actions.size)
    }

    /** org.json schreibt "/" als "\\/"; für eine lesbare Datei (Pfade in Befehlen) zurückwandeln. */
    private fun readable(json: String): String = json.replace("\\/", "/")

    private fun write(target: Uri, text: String) {
        // "wt": vorhandenen Inhalt ersetzen, falls eine bestehende Datei gewählt wurde
        val stream = context.contentResolver.openOutputStream(target, "wt")
            ?: throw IllegalStateException("Datei lässt sich nicht öffnen")
        stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
    }

    private fun appVersion(): String = runCatching {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, 0)
        }
        info.versionName
    }.getOrNull() ?: "?"
}

/** Anzahl der Einträge einer Sicherung, für Meldungen und die Übersicht. */
data class BackupCounts(val hosts: Int, val groups: Int, val actions: Int)
