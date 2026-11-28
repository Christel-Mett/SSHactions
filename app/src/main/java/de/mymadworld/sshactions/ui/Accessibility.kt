package de.mymadworld.sshactions.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import de.mymadworld.sshactions.R

/**
 * Für Bedienungshilfen (TalkBack): bietet „Bearbeiten“ als Aktion für langes Drücken an.
 * Die eigentliche Geste (lange drücken und loslassen) erkennt weiterhin dragHandle in ui/Reorder;
 * dies betrifft nur das Vorlesen und die Bedienung per TalkBack.
 * Muss auf demselben Element sitzen wie das Antippen (deshalb an dragModifier anhängen).
 */
@Composable
fun Modifier.editOnLongPress(onEdit: () -> Unit): Modifier {
    val label = stringResource(R.string.cd_edit)
    return this.semantics { onLongClick(label = label) { onEdit(); true } }
}
