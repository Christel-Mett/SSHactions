package de.mymadworld.sshactions.data.model

/** Kurzform für die Hostliste: enthält bewusst kein Passwort. */
data class HostSummary(
    val id: Long,
    val label: String
)

/** Vollständiger Host für das Formular und später die SSH-Verbindung. */
data class Host(
    val id: Long = 0,
    val label: String,
    val address: String,
    val port: Int = 22,
    val username: String,
    val authType: String = "PASSWORD",
    val password: String? = null,
    /** Gemerkter Schlüssel des Servers (Base64) oder null, solange noch keiner bekannt ist. */
    val hostKey: String? = null,
    /** Privater SSH-Schlüssel (OpenSSH-Text, entschlüsselt) bei authType "KEY", sonst null. Nie anzeigen. */
    val privateKey: String? = null,
    /** Öffentlicher SSH-Schlüssel (authorized_keys-Zeile) bei authType "KEY", sonst null. */
    val publicKey: String? = null
) {
    val usesKey: Boolean get() = authType == "KEY"

    // Verhindert, dass Passwort und privater Schlüssel versehentlich im Log landen.
    override fun toString(): String =
        "Host(id=$id, label=$label, address=$address, port=$port, " +
                "username=$username, authType=$authType, password=***, privateKey=***)"
}