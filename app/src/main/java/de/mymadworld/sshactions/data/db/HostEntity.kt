package de.mymadworld.sshactions.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Ein Host, so wie er in der Datenbank steht.
 *
 * Das Passwort liegt hier NUR verschlüsselt (siehe CryptoManager).
 */
@Entity(tableName = "hosts")
data class HostEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val label: String,
    val address: String,
    val port: Int = 22,
    val username: String,

    /** Anmeldeart. Vorerst nur "PASSWORD", später evtl. "KEY". */
    val authType: String = AUTH_PASSWORD,

    /** Verschlüsseltes Passwort (Base64) oder null, falls keins gesetzt. */
    val passwordEncrypted: String? = null,

    /** Gemerkter Schlüssel des Servers (Base64) oder null, solange noch keiner bekannt ist. */
    val hostKey: String? = null,

    /** Position in der Host-Liste (per Ziehen änderbar). */
    val sortOrder: Int = 0,

    /** Privater Schlüssel (OpenSSH-Text), mit dem Geräteschlüssel verschlüsselt, oder null. */
    val privateKeyEncrypted: String? = null,

    /** Öffentlicher Schlüssel (eine Zeile wie in authorized_keys), nicht geheim, oder null. */
    val publicKey: String? = null
) {
    companion object {
        const val AUTH_PASSWORD = "PASSWORD"
        const val AUTH_KEY = "KEY"
    }
}