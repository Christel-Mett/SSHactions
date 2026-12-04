package de.mymadworld.sshactions.data.model

/** Kurzform für die Listen: enthält bewusst keinen Befehl. */
data class ActionSummary(
    val id: Long,
    val label: String,
    /** null = "kein Host", die Action ist dann nicht ausführbar. */
    val hostId: Long?,
    val locked: Boolean,
    val sortOrder: Int
)

/** Vollständige Action für das Formular und später die Ausführung. */
data class Action(
    val id: Long = 0,
    val label: String,
    val hostId: Long? = null,
    val command: String,
    val locked: Boolean = false,
    /** Gruppen der action. Leer = sie steht direkt auf der Startseite. */
    val groupIds: Set<Long> = emptySet(),
    val sortOrder: Int = 0,
    /** Maximale Laufzeit des Befehls in Sekunden. */
    val timeoutSeconds: Int = 15,
    /** Lange laufender Befehl: nur den Start prüfen, er läuft auf dem Host weiter. */
    val longRunning: Boolean = false,
    /** Feste Kennung; leer = neue action (bekommt beim Speichern eine). */
    val uuid: String = ""
) {
    // Verhindert, dass der Befehl versehentlich im Log landet.
    override fun toString(): String =
        "Action(id=$id, label=$label, hostId=$hostId, command=***, " +
                "locked=$locked, groupIds=$groupIds, sortOrder=$sortOrder, " +
                "timeoutSeconds=$timeoutSeconds, longRunning=$longRunning, uuid=$uuid)"
}