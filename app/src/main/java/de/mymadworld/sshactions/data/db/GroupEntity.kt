package de.mymadworld.sshactions.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Eine Gruppe von Actions, so wie sie in der Datenbank steht.
 * Es gibt nur eine Ebene, also keine Gruppen in Gruppen.
 */
@Entity(tableName = "action_groups")
data class GroupEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val label: String,

    /** Derzeit ungenutzt: Gruppen haben keine Sperre, die Spalte bleibt nur bestehen. */
    val locked: Boolean = false,

    /** Position in der Liste, für das spätere Drag-and-drop. */
    val sortOrder: Int = 0
)