package de.mymadworld.sshactions.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import de.mymadworld.sshactions.R

/**
 * Eigener Hinweis vor der Android-Abfrage für Benachrichtigungen.
 * show = true nur beim allerersten Start. Bleibt beim Drehen des Handys stehen.
 */
@Composable
fun NotificationHint(
    show: Boolean,
    onContinue: () -> Unit
) {
    var visible by rememberSaveable { mutableStateOf(show) }
    if (!visible) return

    AlertDialog(
        onDismissRequest = { },   // nur über "Weiter" schließen
        title = { Text(stringResource(R.string.notification_hint_title)) },
        text = { Text(stringResource(R.string.notification_hint_text)) },
        confirmButton = {
            TextButton(onClick = {
                visible = false
                onContinue()
            }) {
                Text(stringResource(R.string.notification_hint_continue))
            }
        }
    )
}