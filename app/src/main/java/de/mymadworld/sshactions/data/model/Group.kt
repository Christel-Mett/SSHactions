package de.mymadworld.sshactions.data.model

/** Eine Gruppe für Listen und Formular. Sie enthält nichts Geheimes. */
data class Group(
    val id: Long = 0,
    val label: String,
    val sortOrder: Int = 0
)