package de.mymadworld.sshactions.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Eine Action, so wie sie in der Datenbank steht.
 *
 * Der Befehl liegt hier NUR verschlüsselt (siehe CryptoManager).
 * Die Gruppen einer Action stehen in GroupMemberEntity.
 */
@Entity(
    tableName = "actions",
    foreignKeys = [
        ForeignKey(
            entity = HostEntity::class,
            parentColumns = ["id"],
            childColumns = ["hostId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index("hostId"),
        Index(value = ["uuid"], unique = true)
    ]
)
data class ActionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    /** Text auf dem Button. */
    val label: String,

    /** Zugehöriger Host oder null = "kein Host" (Host wurde gelöscht). */
    val hostId: Long? = null,

    /** Verschlüsselter Befehl (Base64), auch mehrzeilig möglich. */
    val commandEncrypted: String,

    /** true = Ausführen verlangt Fingerabdruck oder Geräte-PIN. */
    val locked: Boolean = false,

    /** Position auf der Startseite, für das spätere Drag-and-drop. */
    val sortOrder: Int = 0,

    /** Maximale Laufzeit des Befehls in Sekunden. */
    val timeoutSeconds: Int = 15,

    /**
     * true = lange laufender Befehl: abgekoppelt starten, nur 5 s auf einen Fehler warten,
     * dann OK; der Befehl läuft auf dem Host weiter (siehe SshRunner).
     */
    val longRunning: Boolean = false,

    /**
     * Feste, eindeutige Kennung (UUID als Text). Ändert sich nie, auch nicht beim Bearbeiten
     * oder beim Import; Widgets merken sich nur diese, nicht die id.
     */
    val uuid: String
)