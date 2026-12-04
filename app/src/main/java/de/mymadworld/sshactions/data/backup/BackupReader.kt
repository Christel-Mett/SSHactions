package de.mymadworld.sshactions.data.backup

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.OffsetDateTime
import java.util.UUID

/** Ein Host aus der Sicherung. id gilt nur innerhalb der Datei. */
data class BackupHost(
    val id: Long,
    val label: String,
    val address: String,
    val port: Int,
    val username: String,
    val authType: String,
    val hostKey: String?,
    val sortOrder: Int,
    /** Nur in verschlüsselten Sicherungen, sonst null. */
    val password: String?,
    /** Öffentlicher Schlüssel (ab formatVersion 2), sonst null. */
    val publicKey: String? = null,
    /** Privater Schlüssel (ab formatVersion 2), nur in verschlüsselten Sicherungen, sonst null. */
    val privateKey: String? = null
) {
    val usesKey get() = authType == "KEY"

    // Verhindert, dass Passwort und privater Schlüssel versehentlich im Log landen.
    override fun toString() = "BackupHost(id=$id, label=$label, password=***, privateKey=***)"
}

data class BackupGroup(val id: Long, val label: String, val sortOrder: Int)

data class BackupAction(
    val id: Long,
    val label: String,
    val hostId: Long?,
    val command: String,
    val locked: Boolean,
    val sortOrder: Int,
    val timeoutSeconds: Int,
    /** Ab formatVersion 3, ältere Sicherungen: false. */
    val longRunning: Boolean = false,
    /** Feste Kennung (ab formatVersion 4). null = fehlt, ungültig oder doppelt; der Import vergibt dann eine neue. */
    val uuid: String? = null
) {
    // Verhindert, dass der Befehl versehentlich im Log landet.
    override fun toString() = "BackupAction(id=$id, label=$label, command=***)"
}

data class BackupMember(val actionId: Long, val groupId: Long, val sortOrder: Int)

/** Gelesener und geprüfter Inhalt einer Sicherung. */
data class BackupContent(
    val createdAt: OffsetDateTime?,
    val appVersion: String,
    val encrypted: Boolean,
    val settings: Map<String, String>,
    val hosts: List<BackupHost>,
    val groups: List<BackupGroup>,
    val actions: List<BackupAction>,
    val members: List<BackupMember>
) {
    val counts get() = BackupCounts(hosts.size, groups.size, actions.size)

    /** true, wenn mindestens ein Host ein Passwort oder einen privaten Schlüssel mitbringt. */
    val hasPasswords get() = hosts.any { !it.password.isNullOrEmpty() || !it.privateKey.isNullOrEmpty() }
}

/** Ergebnis beim Lesen einer Datei. */
sealed interface ReadResult {
    /** Lesbar und geprüft. */
    data class Ready(val content: BackupContent) : ReadResult
    /** Verschlüsselt: erst mit dem Export-Passwort öffnen (decrypt). */
    data class NeedsPassword(val header: JSONObject) : ReadResult
    /** Keine (gültige) Sicherung von SSH actions. */
    data object Invalid : ReadResult
    /** Sicherung einer neueren App-Version mit unbekanntem Format. */
    data object TooNew : ReadResult
    /** Datei lässt sich nicht öffnen. */
    data object Unreadable : ReadResult
}

/** Liest und prüft Sicherungsdateien. Verändert nichts an den Daten der App. */
class BackupReader(private val context: Context) {

    /** Größer ist keine echte Sicherung; schützt vor riesigen Dateien. */
    private val maxBytes = 20 * 1024 * 1024

    /** Anzeigename der gewählten Datei, z. B. sshactions-2026-11-15_1147.json */
    fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }.getOrNull()

    /** Datei lesen und Kopf prüfen. */
    suspend fun read(uri: Uri): ReadResult = withContext(Dispatchers.IO) {
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readBytes()
                if (bytes.size > maxBytes) null else bytes.toString(Charsets.UTF_8)
            }
        }.getOrNull() ?: return@withContext ReadResult.Unreadable

        val header = runCatching { JSONObject(text) }.getOrNull()
            ?: return@withContext ReadResult.Invalid
        if (header.optString("format") != BackupFormat.FORMAT_NAME) {
            return@withContext ReadResult.Invalid
        }
        val version = header.optInt("formatVersion", -1)
        if (version < 1) return@withContext ReadResult.Invalid
        if (version > BackupFormat.FORMAT_VERSION) return@withContext ReadResult.TooNew

        if (header.optBoolean("encrypted", false)) {
            ReadResult.NeedsPassword(header)
        } else {
            val data = header.optJSONObject("data") ?: return@withContext ReadResult.Invalid
            parse(header, data, encrypted = false)
        }
    }

    /**
     * Verschlüsselte Sicherung mit dem Export-Passwort öffnen.
     * Wirft BackupCrypto.WrongPasswordException bei falschem Passwort.
     */
    suspend fun decrypt(header: JSONObject, password: CharArray): ReadResult =
        withContext(Dispatchers.Default) {
            val plain = try {
                BackupCrypto.decrypt(header, password)
            } catch (e: BackupCrypto.WrongPasswordException) {
                throw e
            } catch (e: Exception) {
                return@withContext ReadResult.Invalid
            }
            val data = runCatching { JSONObject(plain.toString(Charsets.UTF_8)) }.getOrNull()
                ?: return@withContext ReadResult.Invalid
            parse(header, data, encrypted = true)
        }

    /** Inhalt lesen und auf Stimmigkeit prüfen. Jeder Fehler: Invalid. */
    private fun parse(header: JSONObject, data: JSONObject, encrypted: Boolean): ReadResult =
        runCatching {
            val settings = mutableMapOf<String, String>()
            data.optJSONObject("settings")?.let { json ->
                json.keys().forEach { key -> settings[key] = json.getString(key) }
            }

            val hosts = data.getJSONArray("hosts").objects().map { json ->
                BackupHost(
                    id = json.getLong("id"),
                    label = json.getString("label"),
                    address = json.getString("address"),
                    port = json.getInt("port").also { require(it in 1..65535) },
                    username = json.getString("username"),
                    authType = json.optString("authType", "PASSWORD"),
                    hostKey = json.optStringOrNull("hostKey"),
                    sortOrder = json.optInt("sortOrder", 0),
                    // Passwörter und private Schlüssel nur aus verschlüsselten Sicherungen übernehmen
                    password = if (encrypted) json.optStringOrNull("password") else null,
                    publicKey = json.optStringOrNull("publicKey"),
                    privateKey = if (encrypted) json.optStringOrNull("privateKey") else null
                )
            }
            val groups = data.getJSONArray("groups").objects().map { json ->
                BackupGroup(
                    id = json.getLong("id"),
                    label = json.getString("label"),
                    sortOrder = json.optInt("sortOrder", 0)
                )
            }
            val hostIds = hosts.map { it.id }.toSet()
            val actions = data.getJSONArray("actions").objects().map { json ->
                BackupAction(
                    id = json.getLong("id"),
                    label = json.getString("label"),
                    // Verweis auf einen Host, den es in der Datei nicht gibt: "kein Host"
                    hostId = (if (json.has("hostId") && !json.isNull("hostId")) json.getLong("hostId") else null)
                        ?.takeIf { it in hostIds },
                    command = json.getString("command"),
                    locked = json.optBoolean("locked", false),
                    sortOrder = json.optInt("sortOrder", 0),
                    timeoutSeconds = json.optInt("timeoutSeconds", 15).coerceIn(1, 3600),
                    longRunning = json.optBoolean("longRunning", false),
                    uuid = json.optStringOrNull("uuid")?.let { normalizedUuid(it) }
                )
            }
                // Eine uuid, die in der Datei mehrfach vorkommt, gilt nur für die erste action
                .let { list ->
                    val seen = mutableSetOf<String>()
                    list.map { action ->
                        if (action.uuid != null && !seen.add(action.uuid)) action.copy(uuid = null) else action
                    }
                }
            val actionIds = actions.map { it.id }.toSet()
            val groupIds = groups.map { it.id }.toSet()
            val members = data.optJSONArray("members")?.objects().orEmpty().map { json ->
                BackupMember(
                    actionId = json.getLong("actionId"),
                    groupId = json.getLong("groupId"),
                    sortOrder = json.optInt("sortOrder", 0)
                )
            }
                // Zuordnungen zu unbekannten Einträgen weglassen, doppelte nur einmal
                .filter { it.actionId in actionIds && it.groupId in groupIds }
                .distinctBy { it.actionId to it.groupId }

            // ids müssen innerhalb der Datei eindeutig sein
            require(hostIds.size == hosts.size)
            require(groupIds.size == groups.size)
            require(actionIds.size == actions.size)

            ReadResult.Ready(
                BackupContent(
                    createdAt = runCatching { OffsetDateTime.parse(header.getString("createdAt")) }.getOrNull(),
                    appVersion = header.optString("appVersion", "?"),
                    encrypted = encrypted,
                    settings = settings,
                    hosts = hosts,
                    groups = groups,
                    actions = actions,
                    members = members
                )
            )
        }.getOrElse { ReadResult.Invalid }

    /** Gültige UUID in Standardschreibweise (klein, mit Bindestrichen), sonst null. */
    private fun normalizedUuid(text: String): String? = runCatching {
        UUID.fromString(text.trim()).toString().takeIf { it.equals(text.trim(), ignoreCase = true) }
    }.getOrNull()

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (has(key) && !isNull(key)) getString(key) else null
}
