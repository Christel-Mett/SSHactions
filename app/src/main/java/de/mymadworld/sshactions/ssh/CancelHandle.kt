package de.mymadworld.sshactions.ssh

import com.jcraft.jsch.ChannelExec

/**
 * Abbrechen einer laufenden action (rotes X auf der Karte). SshRunner trägt den Kanal ein,
 * sobald der Befehl läuft; cancel() schickt dem Befehl über die Verbindung das Signal TERM.
 * cancel() schreibt ins Netz und darf daher nicht auf dem Hauptthread laufen.
 */
class CancelHandle {

    @Volatile
    internal var channel: ChannelExec? = null

    /** true, sobald Abbrechen angefordert wurde (auch, wenn der Befehl noch gar nicht lief). */
    @Volatile
    var requested = false
        private set

    fun cancel() {
        requested = true
        sendSignal()
    }

    /** Signal an den laufenden Befehl; ohne Kanal (noch nicht gestartet) passiert nichts. */
    internal fun sendSignal() {
        runCatching { channel?.sendSignal("TERM") }
    }
}
