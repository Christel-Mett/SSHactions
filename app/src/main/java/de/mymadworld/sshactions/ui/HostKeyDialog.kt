package de.mymadworld.sshactions.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import de.mymadworld.sshactions.R
import de.mymadworld.sshactions.ssh.HostKeyQuestion
import de.mymadworld.sshactions.ui.theme.AppTheme

/**
 * Frage beim ersten Verbinden mit einem Host: Fingerabdruck zeigen, Vertrauen oder Abbrechen.
 * Antippen daneben schließt ihn nicht (versehentlich), die Zurück-Taste wirkt wie Abbrechen.
 */
@Composable
fun HostKeyDialog(
    question: HostKeyQuestion,
    onTrust: () -> Unit,
    onCancel: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.hostkey_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.hostkey_dialog_intro))
                Text(stringResource(R.string.hostkey_dialog_host, question.hostLabel))
                Text(
                    stringResource(
                        R.string.hostkey_dialog_address,
                        "${question.address}:${question.port}"
                    )
                )
                Text(stringResource(R.string.hostkey_dialog_fingerprint))
                // Festbreitenschrift, damit sich der Fingerabdruck Zeichen für Zeichen vergleichen lässt
                Text(
                    text = question.fingerprint,
                    fontFamily = FontFamily.Monospace,
                    color = AppTheme.colors.textDark
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onTrust) {
                Text(stringResource(R.string.hostkey_dialog_trust))
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}
