package de.mymadworld.sshactions.ssh

import android.app.Application
import de.mymadworld.sshactions.R
import de.mymadworld.sshactions.data.HostRepository
import de.mymadworld.sshactions.data.db.AppDatabase

/**
 * Überträgt den öffentlichen Schlüssel eines Hosts in dessen ~/.ssh/authorized_keys.
 * Anmeldung dafür einmal mit dem Passwort (mit Host-Key-Prüfung wie beim Ausführen),
 * danach Test-Anmeldung mit dem Schlüssel. Setzt eine Linux-/Unix-Shell (sh) voraus.
 */
object KeyTransfer {

    /** Verbindungs-Timeout fürs Übertragen und den Test. */
    private const val TIMEOUT_SECONDS = 30

    /** Eigene Exit-Codes des Übertragungs-Befehls. */
    private const val EXIT_PREPARE_FAILED = 10
    private const val EXIT_WRITE_FAILED = 11

    sealed interface Result {
        /** Eingetragen (oder stand schon da), Anmeldung mit dem Schlüssel klappt. */
        data object Done : Result
        /** Eingetragen, aber die Test-Anmeldung mit dem Schlüssel schlug fehl. */
        data class LoginFailed(val reason: String) : Result
        /** Nicht übertragen. */
        data class Failed(val reason: String) : Result
    }

    suspend fun transfer(app: Application, hostId: Long): Result {
        val db = AppDatabase.getInstance(app)
        val host = HostRepository(db.hostDao(), db.actionDao()).getHost(hostId)
            ?: return Result.Failed(app.getString(R.string.status_no_host))
        val line = authorizedKeysLine(host.publicKey)
            ?: return Result.Failed(app.getString(R.string.ssh_error_no_key))

        // 1. Mit dem Passwort anmelden und den Schlüssel eintragen
        val install = ActionExecutor.runOnHost(
            app, hostId, installCommand(line), TIMEOUT_SECONDS, SshRunner.Auth.PASSWORD
        )
        when (install) {
            SshResult.Success -> Unit
            is SshResult.Failure -> return Result.Failed(
                when (install.exitCode) {
                    null -> install.reason   // Verbindung oder Anmeldung gescheitert
                    EXIT_PREPARE_FAILED, EXIT_WRITE_FAILED ->
                        app.getString(R.string.host_key_transfer_write_failed)
                    // Befehl lief, aber nicht wie erwartet: vermutlich keine Unix-Shell (Windows)
                    else -> app.getString(R.string.host_key_transfer_no_unix)
                }
            )
            is SshResult.HostKeyUnknown -> return Result.Failed(app.getString(R.string.hostkey_error_rejected))
            // Der Eintrag dauert Sekundenbruchteile; drei Minuten heißt: etwas hängt
            SshResult.LongRunning -> return Result.Failed(app.getString(R.string.ssh_long_running, SshRunner.MAX_WAIT_MINUTES))
            is SshResult.Disconnected -> return Result.Failed(install.reason)
            SshResult.Cancelled, SshResult.CancelUnsupported -> return Result.Failed(app.getString(R.string.action_cancelled))
        }

        // 2. Test: mit dem Schlüssel anmelden
        return when (val test = ActionExecutor.runOnHost(app, hostId, "true", TIMEOUT_SECONDS, SshRunner.Auth.KEY)) {
            SshResult.Success -> Result.Done
            is SshResult.Failure -> Result.LoginFailed(test.reason)
            is SshResult.HostKeyUnknown -> Result.LoginFailed(app.getString(R.string.hostkey_error_rejected))
            SshResult.LongRunning -> Result.LoginFailed(app.getString(R.string.ssh_long_running, SshRunner.MAX_WAIT_MINUTES))
            is SshResult.Disconnected -> Result.LoginFailed(test.reason)
            SshResult.Cancelled, SshResult.CancelUnsupported -> Result.LoginFailed(app.getString(R.string.action_cancelled))
        }
    }

    /**
     * Zeile für authorized_keys aus dem gespeicherten öffentlichen Schlüssel. Nur unbedenkliche
     * Zeichen, damit der Befehl unten sicher bleibt; sonst null.
     */
    private fun authorizedKeysLine(publicKey: String?): String? {
        val parts = publicKey?.trim()?.split(Regex("\\s+"), limit = 3) ?: return null
        if (parts.size < 2) return null
        val type = parts[0].takeIf { it.matches(Regex("[A-Za-z0-9@.-]+")) } ?: return null
        val blob = parts[1].takeIf { it.matches(Regex("[A-Za-z0-9+/=]+")) } ?: return null
        val comment = parts.getOrNull(2).orEmpty().filter { it.isLetterOrDigit() || it in "@._- " }.trim()
        return if (comment.isEmpty()) "$type $blob" else "$type $blob $comment"
    }

    /**
     * Shell-Befehl: ~/.ssh (700) und authorized_keys (600) bei Bedarf anlegen, Schlüssel nur anhängen,
     * wenn er dort noch nicht steht (erkannt am Base64-Teil). Fehlt am Dateiende der Zeilenumbruch,
     * wird er vorher ergänzt. Läuft in sh, damit auch Nutzer mit fish oder zsh funktionieren.
     */
    private fun installCommand(line: String): String {
        val blob = line.split(" ")[1]
        val script = listOf(
            "umask 077",
            "d=\"\$HOME/.ssh\"",
            "f=\"\$d/authorized_keys\"",
            "mkdir -p \"\$d\" && chmod 700 \"\$d\" || exit $EXIT_PREPARE_FAILED",
            "touch \"\$f\" && chmod 600 \"\$f\" || exit $EXIT_PREPARE_FAILED",
            "grep -qF \"$blob\" \"\$f\" && exit 0",
            "if [ -s \"\$f\" ] && [ \"\$(tail -c 1 \"\$f\" | wc -l)\" -eq 0 ]; then echo >> \"\$f\"; fi",
            "echo \"$line\" >> \"\$f\" || exit $EXIT_WRITE_FAILED"
        ).joinToString("; ")
        return "sh -c '$script'"
    }
}
