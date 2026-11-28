package de.mymadworld.sshactions.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/**
 * Verknüpfung: Diese Action gehört zu dieser Gruppe.
 * Eine action kann mehrere solcher Einträge haben. Ohne Eintrag steht sie
 * direkt auf der Startseite.
 */
@Entity(
    tableName = "action_group_members",
    primaryKeys = ["actionId", "groupId"],
    foreignKeys = [
        ForeignKey(
            entity = ActionEntity::class,
            parentColumns = ["id"],
            childColumns = ["actionId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = GroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("groupId")]
)
data class GroupMemberEntity(
    val actionId: Long,
    val groupId: Long,

    /** Position innerhalb dieser Gruppe, für das spätere Drag-and-drop. */
    val sortOrder: Int = 0
)