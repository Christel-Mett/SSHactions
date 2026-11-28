package de.mymadworld.sshactions.ui.actions

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mymadworld.sshactions.R
import de.mymadworld.sshactions.ui.theme.AppTheme
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource

/**
 * Karte einer Gruppe auf der Startseite: links drei kleine grüne Knöpfe im Dreieck,
 * daneben Bezeichnung und Anzahl der actions, rechts ein Pfeil (zu = nach rechts, offen = nach unten).
 * actionCount = 0: Gruppe ist leer, wird ausgegraut, kein Pfeil, kurzes Tippen bewirkt nichts.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GroupCard(
    label: String,
    actionCount: Int,
    expanded: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    // Gesten zum Ziehen; sitzen in der Karte nach clickable (siehe Reorder)
    dragModifier: Modifier = Modifier,
    // Eine action wird gerade darübergezogen: Rahmen in der Akzentfarbe
    highlighted: Boolean = false
) {
    val shape = RoundedCornerShape(14.dp)
    val arrowColor = AppTheme.colors.frame
    val isEmpty = actionCount == 0
    val noteText = if (actionCount == 0) {
        stringResource(R.string.group_empty)
    } else {
        pluralStringResource(R.plurals.actions_count, actionCount, actionCount)
    }
    // Pfeil dreht sich beim Aufklappen sanft nach unten
    val arrowRotation by animateFloatAsState(if (expanded) 90f else 0f, label = "Pfeil")

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .alpha(if (isEmpty && !highlighted) 0.45f else 1f)
            .clip(shape)
            .border(
                width = 6.dp,
                color = if (highlighted) AppTheme.colors.accent else AppTheme.colors.frame,
                shape = shape
            )
            .background(AppTheme.colors.surface, shape = shape)
            .combinedClickable(
                onClick = { if (!isEmpty) onClick() },
                // zum Vorlesen: was ein Tipp bewirkt (leere Gruppen lassen sich nicht aufklappen)
                onClickLabel = if (isEmpty) null else stringResource(if (expanded) R.string.cd_collapse else R.string.cd_expand),
                onLongClick = onLongClick,
                onLongClickLabel = if (onLongClick != null) stringResource(R.string.cd_edit) else null
            )
            .then(dragModifier)
            .heightIn(min = 80.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GroupSymbol()

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = AppTheme.colors.textDark,
                fontSize = 24.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = noteText,
                color = AppTheme.colors.textMuted,
                fontSize = 16.sp,
                maxLines = 1
            )
        }

        if (!isEmpty) {
            Spacer(modifier = Modifier.width(8.dp))
            // Gezeichneter Pfeil ">" (keine Icon-Bibliothek)
            Canvas(
                modifier = Modifier
                    .size(24.dp)
                    .rotate(arrowRotation)
            ) {
                val stroke = 4.dp.toPx()
                val left = size.width * 0.35f
                val right = size.width * 0.7f
                drawLine(arrowColor, Offset(left, size.height * 0.2f), Offset(right, size.height / 2), stroke, StrokeCap.Round)
                drawLine(arrowColor, Offset(right, size.height / 2), Offset(left, size.height * 0.8f), stroke, StrokeCap.Round)
            }
        }
    }
}

/** Gruppensymbol: drei verkleinerte grüne Knöpfe im Dreieck, gleich groß wie der action-Knopf (56dp). */
@Composable
private fun GroupSymbol() {
    val button = painterResource(R.drawable.gruener_button)
    Box(modifier = Modifier.size(56.dp)) {
        // oben Mitte
        Image(button, contentDescription = null, modifier = Modifier.size(30.dp).offset(x = 13.dp, y = 2.dp))
        // unten links
        Image(button, contentDescription = null, modifier = Modifier.size(30.dp).offset(x = 0.dp, y = 24.dp))
        // unten rechts
        Image(button, contentDescription = null, modifier = Modifier.size(30.dp).offset(x = 26.dp, y = 24.dp))
    }
}
