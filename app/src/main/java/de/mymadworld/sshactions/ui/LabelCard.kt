package de.mymadworld.sshactions.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mymadworld.sshactions.ui.theme.AppTheme

/**
 * Karte mit braunem Rahmen und mittig gesetzter Bezeichnung (Hosts).
 * onLongClick = null bedeutet: kein langes Drücken.
 * modifier: äußere Hülle (z. B. Lage beim Ziehen), dragModifier: Gesten zum Ziehen (nach clickable).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LabelCard(
    label: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    dragModifier: Modifier = Modifier,
    // zum Vorlesen: was ein Tipp bewirkt, z. B. „Bearbeiten“
    onClickLabel: String? = null
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 5.dp)   // Abstand zum Rand und zwischen den Karten
            .clip(RoundedCornerShape(14.dp))                 // abgerundete Ecken, auch für den Tipp-Effekt
            .border(width = 6.dp, color = AppTheme.colors.frame, shape = RoundedCornerShape(14.dp))
            .background(AppTheme.colors.surface, shape = RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, onClickLabel = onClickLabel, onLongClick = onLongClick)
            .then(dragModifier)
            .heightIn(min = 72.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = AppTheme.colors.textDark,
            fontSize = 24.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}