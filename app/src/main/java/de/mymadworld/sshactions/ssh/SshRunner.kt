package de.mymadworld.sshactions.ssh

import android.content.Context
import android.os.SystemClock
import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.JSch
import com.jcraft.jsch.JSchChangedHostKeyException
import com.jcraft.jsch.Session
import com.jcraft.jsch.UserInfo
import de.mymadworld.sshactions.R
import de.mymadworld.sshactions.data.model.Host
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Base64

/** Ergebnis einer Ausführung. Enthält bewusst weder Passwort noch Befehl. */
sealed interface SshResult {
    data object Success : SshResult
    /** exitCode: Exit-Code des Befehls, falls er gelaufen ist und nicht mit 0 endete, sonst null. */
    data class Failure(val reason: String, val exitCode: Int? = null) : SshResult

    /**
     * Noch kein Schlüssel gemerkt: Die Verbindung wurde vor dem Senden des Passworts beendet.
     * hostKey (Base64) muss erst bestätigt werden, fingerprint ist der Text für die Anzeige.
     */
    data class HostKeyUnknown(val hostKey: String, val fingerprint: String) : SshResult

    /** Befehl lief nach SshRunner.MAX_WAIT_MINUTES noch; die App hat aufgehört zu warten. Kein Fehler. */
    data object LongRunning : SshResult

    /** Auf Wunsch abgebrochen (rotes X), der Host hat den Befehl beendet. */
    data object Cancelled : SshResult

    /** Abbrechen angefordert, aber der Host beachtet das Signal nicht (der Befehl läuft evtl. weiter). */
    data object CancelUnsupported : SshResult

    /**
     * Verbindung abgerissen, während der Befehl lief (z. B. Flugmodus). Der Befehl läuft auf dem
     * Host meist weiter. Wird in der Karte gezeigt, aber ohne Toast.
     */
    data class Disconnected(val reason: String) : SshResult
}

object SshRunner {

    /** Womit angemeldet wird. HOST = wie beim Host eingestellt. */
    enum class Auth { HOST, PASSWORD, KEY }

    /** Bereich für den Verbindungs-Timeout einer action (Verbinden, Host-Key-Prüfung, Anmeldung). */
    const val MIN_CONNECT_TIMEOUT_SECONDS = 5
    const val MAX_CONNECT_TIMEOUT_SECONDS = 120

    /**
     * So lange wartet die App höchstens auf das Ende eines Befehls. Danach trennt sie die
     * Verbindung und meldet „läuft länger als …“ (SshResult.LongRunning). Ein Befehl, der dann
     * noch etwas ausgibt, wird vom Host meist beendet; stille Befehle laufen weiter.
     */
    const val MAX_WAIT_MINUTES = 3

    private const val POLL_INTERVAL_MS = 100L

    /** So lange wartet die App nach dem Abbrechen-Signal darauf, dass der Befehl endet. */
    private const val CANCEL_WAIT_MS = 3_000L

    /** So viel der Fehlerausgabe (stderr) wird behalten, für die Meldung bei einem Fehler. */
    private const val STDERR_KEEP_BYTES = 2048

    /** Höchstlänge des stderr-Auszugs in der Meldung (die Karte zeigt zwei Zeilen). */
    private const val STDERR_SNIPPET_CHARS = 120

    /**
     * Verbindet sich mit dem Host, führt den Befehl aus und trennt wieder.
     *
     * Ist für den Host noch kein Schlüssel gemerkt, endet die Verbindung vor dem Senden
     * des Passworts mit SshResult.HostKeyUnknown. Nach der Bestätigung durch den Nutzer
     * wird run erneut mit confirmedHostKey aufgerufen; dann gilt genau dieser Schlüssel,
     * und onHostKeyLearned wird nach erfolgreicher Anmeldung mit ihm aufgerufen.
     *
     * connectTimeoutSeconds gilt nur für den Verbindungsaufbau. Danach wartet die App bis zu
     * MAX_WAIT_MINUTES auf das Ende, mit detached (Häkchen „Laufzeit >3 min“) ohne Grenze.
     * Erfolg oder Fehler ergibt allein der Exit-Code. Reißt die Verbindung ab, während der
     * Befehl läuft, kommt SshResult.Disconnected.
     */
    suspend fun run(
        context: Context,
        host: Host,
        command: String,
        connectTimeoutSeconds: Int = 15,
        confirmedHostKey: String? = null,
        onHostKeyLearned: suspend (String) -> Unit = {},
        // Abweichend vom Host z. B. beim Übertragen des Schlüssels (erst Passwort, dann Test mit Schlüssel)
        auth: Auth = Auth.HOST,
        // Lange laufender Befehl: abgekoppelt starten, ohne Zeitgrenze warten (startDetachedScript)
        detached: Boolean = false,
        // Abbrechen per rotem X (ActionExecutor.cancel)
        cancel: CancelHandle? = null
    ): SshResult = withContext(Dispatchers.IO) {
        val useKey = when (auth) {
            Auth.HOST -> host.usesKey
            Auth.PASSWORD -> false
            Auth.KEY -> true
        }
        // Anmeldeart "Schlüssel": nur mit dem Schlüssel, kein Rückfall aufs Passwort
        val password = host.password
        val privateKey = host.privateKey
        if (useKey) {
            if (privateKey.isNullOrEmpty()) {
                return@withContext SshResult.Failure(context.getString(R.string.ssh_error_no_key))
            }
        } else if (password.isNullOrEmpty()) {
            return@withContext SshResult.Failure(context.getString(R.string.error_no_password))
        }
        if (command.isBlank()) {
            return@withContext SshResult.Failure(context.getString(R.string.error_command_empty))
        }

        val connectTimeoutMs = connectTimeoutSeconds
            .coerceIn(MIN_CONNECT_TIMEOUT_SECONDS, MAX_CONNECT_TIMEOUT_SECONDS) * 1000
        var session: Session? = null
        var channel: ChannelExec? = null
        val hostKeys = SingleHostKeyRepository(host.hostKey, confirmedHostKey)
        // true, sobald der Befehl auf dem Host läuft (für die Unterscheidung Verbindungsfehler / Abriss)
        var started = false
        try {
            val jsch = JSch()
            if (useKey) {
                try {
                    jsch.addIdentity(
                        "host-${host.id}",
                        privateKey!!.toByteArray(Charsets.UTF_8),
                        host.publicKey?.toByteArray(Charsets.UTF_8),
                        null
                    )
                } catch (e: Exception) {
                    return@withContext SshResult.Failure(context.getString(R.string.ssh_error_key_unreadable))
                }
            }
            val newSession = jsch.getSession(host.username, host.address, host.port)
            session = newSession
            if (useKey) {
                newSession.setConfig("PreferredAuthentications", "publickey")
            } else {
                newSession.setPassword(password)
                newSession.setConfig("PreferredAuthentications", "password,keyboard-interactive")
            }
            // Der Host-Key wird vor der Anmeldung geprüft, Passwort bzw. Schlüssel erst danach verwendet.
            newSession.setHostKeyRepository(hostKeys)
            newSession.setConfig("StrictHostKeyChecking", "yes")
            newSession.connect(connectTimeoutMs)

            // Erst nach erfolgreicher Anmeldung merken.
            hostKeys.learnedKey?.let { onHostKeyLearned(it) }

            val newChannel = newSession.openChannel("exec") as ChannelExec
            channel = newChannel
            if (detached) {
                // Das Startskript kommt über die Eingabe, so muss es nicht noch einmal geschützt werden.
                // exec: Das Abbrechen-Signal erreicht so direkt das Skript, nicht die Login-Shell davor.
                newChannel.setCommand("exec sh -s")
                newChannel.setInputStream(startDetachedScript(command).toByteArray(Charsets.UTF_8).inputStream())
            } else {
                newChannel.setCommand(command)
            }
            // Die Ausgabe wird vorerst verworfen, muss aber abfließen können.
            // Von der Fehlerausgabe bleibt das Ende, für die Meldung bei einem Fehler.
            val stderr = TailOutput(STDERR_KEEP_BYTES)
            newChannel.setOutputStream(DiscardOutput)
            newChannel.setErrStream(stderr)
            newChannel.connect(connectTimeoutMs)
            started = true
            cancel?.channel = newChannel

            // Ab hier läuft der Befehl; die App wartet höchstens MAX_WAIT_MINUTES, mit Häkchen ohne Grenze
            val deadline = SystemClock.elapsedRealtime() + MAX_WAIT_MINUTES * 60_000L
            var cancelSince = 0L
            while (!newChannel.isClosed) {
                val now = SystemClock.elapsedRealtime()
                if (cancel?.requested == true) {
                    if (cancelSince == 0L) {
                        cancelSince = now
                        cancel.sendSignal()   // falls Abbrechen schon vor dem Start angefordert wurde
                    } else if (now - cancelSince >= CANCEL_WAIT_MS) {
                        // Der Host beachtet das Signal nicht
                        return@withContext SshResult.CancelUnsupported
                    }
                } else if (!detached && now >= deadline) {
                    return@withContext SshResult.LongRunning
                }
                delay(POLL_INTERVAL_MS)
            }
            if (cancel?.requested == true) return@withContext SshResult.Cancelled

            when (val exitCode = newChannel.exitStatus) {
                0 -> SshResult.Success
                -1 -> SshResult.Disconnected(context.getString(R.string.error_disconnected))
                else -> {
                    // z. B. "Exit-Code 1: Permission denied"
                    val snippet = stderr.lastLine(STDERR_SNIPPET_CHARS)
                    val reason = if (snippet == null) {
                        context.getString(R.string.error_exit_code, exitCode)
                    } else {
                        context.getString(R.string.error_exit_code_detail, exitCode, snippet)
                    }
                    SshResult.Failure(reason, exitCode)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Unbekannter Schlüssel: JSch hat vor der Anmeldung abgebrochen, nichts wurde gesendet.
            val unknownKey = hostKeys.unknownKey
            if (unknownKey != null) {
                SshResult.HostKeyUnknown(unknownKey, describeHostKey(unknownKey) ?: "?")
            } else if (started && cancel?.requested == true) {
                SshResult.Cancelled
            } else if (started) {
                // Der Befehl lief schon: Die Verbindung ist unterwegs abgerissen (z. B. Flugmodus)
                SshResult.Disconnected(context.getString(R.string.error_disconnected))
            } else {
                SshResult.Failure(describe(context, e, useKey))
            }
        } finally {
            cancel?.channel = null
            channel?.disconnect()
            session?.disconnect()
        }
    }

    /**
     * Startskript (sh) für lange laufende Befehle: Der Befehl läuft in der Shell des Nutzers ($SHELL,
     * sonst sh) abgekoppelt (nohup, Ein-/Ausgabe umgeleitet). Das Skript wartet auf sein Ende und
     * liefert Exit-Code und Fehlerausgabe. Reißt die Verbindung ab, läuft der Befehl trotzdem zu Ende,
     * auch wenn er etwas ausgibt; das Skript ignoriert dann HUP/PIPE und räumt die Temp-Datei auf.
     * Abbrechen (Signal TERM/INT an das Skript) beendet die ganze Prozessgruppe, also auch den
     * abgekoppelten Befehl und alles, was er gestartet hat.
     * Den Befehl schützen einfache Anführungszeichen (' wird zu '\'').
     */
    private fun startDetachedScript(command: String): String {
        val quoted = "'" + command.replace("'", "'\\''") + "'"
        return listOf(
            "trap '' HUP PIPE",
            "trap 'trap - TERM INT; rm -f \"\$e\"; kill -TERM 0 2>/dev/null; exit 143' TERM INT",
            "cmd=$quoted",
            "e=\$(mktemp 2>/dev/null) || e=\"/tmp/sshactions.\$\$\"",
            "nohup \"\${SHELL:-/bin/sh}\" -c \"\$cmd\" </dev/null >/dev/null 2>\"\$e\" &",
            "p=\$!",
            "wait \"\$p\"; c=\$?",
            "cat \"\$e\" >&2 2>/dev/null; rm -f \"\$e\"",
            "exit \"\$c\""
        ).joinToString("\n", postfix = "\n")
    }

    /** Text für die Anzeige im Host-Formular: Schlüsseltyp und Fingerabdruck. */
    fun describeHostKey(hostKey: String): String? = runCatching {
        val key = HostKey("", Base64.getDecoder().decode(hostKey))
        "${key.type} ${key.getFingerPrint(JSch())}"
    }.getOrNull()

    /** Übersetzt technische Fehler in einen kurzen Text für die Anzeige. */
    private fun describe(context: Context, e: Exception, usesKey: Boolean): String {
        val causes = generateSequence<Throwable>(e) { it.cause }.take(8).toList()
        val message = e.message.orEmpty()
        return when {
            causes.any { it is JSchChangedHostKeyException } ->
                context.getString(R.string.error_host_key_changed)
            causes.any { it is UnknownHostException } ->
                context.getString(R.string.error_host_not_found)
            message.contains("auth", ignoreCase = true) ->
                if (usesKey) context.getString(R.string.ssh_error_key_rejected) else context.getString(R.string.error_login_failed)
            causes.any { it is SocketTimeoutException } || message.contains("timeout", ignoreCase = true) ->
                context.getString(R.string.ssh_error_connect_timeout)
            causes.any { it is SocketException } ->
                context.getString(R.string.error_host_unreachable)
            else ->
                context.getString(R.string.error_connection_failed, message)
        }
    }

    /**
     * Kennt genau einen Schlüssel: den gemerkten des Hosts oder, falls noch keiner gemerkt ist,
     * den gerade vom Nutzer bestätigten. Ohne beide wird jeder Schlüssel abgelehnt; JSch bricht
     * dann wegen StrictHostKeyChecking = yes vor der Anmeldung ab, und unknownKey enthält ihn.
     */
    private class SingleHostKeyRepository(
        storedKey: String?,
        confirmedKey: String?
    ) : HostKeyRepository {

        private val trustedKey: ByteArray? =
            (storedKey ?: confirmedKey)?.let { Base64.getDecoder().decode(it) }

        /** Bestätigt, aber noch nicht gespeichert: nach erfolgreicher Anmeldung merken. */
        private val saveAfterLogin = storedKey == null && confirmedKey != null

        @Volatile
        private var learned = false

        @Volatile
        private var seenUnknown: ByteArray? = null

        /** Der bestätigte Schlüssel als Base64, sobald der Server ihn geschickt hat, sonst null. */
        val learnedKey: String?
            get() = if (learned) trustedKey?.let { Base64.getEncoder().encodeToString(it) } else null

        /** Der abgelehnte unbekannte Schlüssel als Base64, sonst null. */
        val unknownKey: String?
            get() = seenUnknown?.let { Base64.getEncoder().encodeToString(it) }

        override fun check(host: String?, key: ByteArray?): Int {
            if (key == null) return HostKeyRepository.NOT_INCLUDED

            val known = trustedKey
            if (known == null) {
                seenUnknown = key.copyOf()
                return HostKeyRepository.NOT_INCLUDED
            }
            return if (known.contentEquals(key)) {
                if (saveAfterLogin) learned = true
                HostKeyRepository.OK
            } else {
                HostKeyRepository.CHANGED
            }
        }

        override fun add(hostkey: HostKey?, ui: UserInfo?) = Unit

        override fun remove(host: String?, type: String?) = Unit

        override fun remove(host: String?, type: String?, key: ByteArray?) = Unit

        override fun getKnownHostsRepositoryID(): String = "ssh_actions"

        override fun getHostKey(): Array<HostKey> = getHostKey(null, null)

        override fun getHostKey(host: String?, type: String?): Array<HostKey> {
            val known = trustedKey ?: return emptyArray()
            val key = HostKey(host.orEmpty(), known)
            return if (type == null || key.type == type) arrayOf(key) else emptyArray()
        }
    }

    /** Behält nur die letzten maxBytes der geschriebenen Daten (für die Fehlerausgabe). */
    private class TailOutput(private val maxBytes: Int) : OutputStream() {
        private val buffer = ArrayDeque<Byte>()

        @Synchronized
        override fun write(b: Int) {
            buffer.addLast(b.toByte())
            if (buffer.size > maxBytes) buffer.removeFirst()
        }

        @Synchronized
        override fun write(b: ByteArray, off: Int, len: Int) {
            for (i in off until off + len) write(b[i].toInt())
        }

        /** Letzte nicht leere Zeile, gekürzt; null, wenn nichts ausgegeben wurde. */
        @Synchronized
        fun lastLine(maxChars: Int): String? {
            val text = buffer.toByteArray().toString(Charsets.UTF_8)
            val line = text.lines().map { it.trim() }.lastOrNull { it.isNotEmpty() } ?: return null
            return if (line.length <= maxChars) line else line.take(maxChars - 1) + "…"
        }
    }

    private object DiscardOutput : OutputStream() {
        override fun write(b: Int) = Unit
        override fun write(b: ByteArray, off: Int, len: Int) = Unit
    }
}