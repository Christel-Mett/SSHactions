package de.mymadworld.sshactions.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mymadworld.sshactions.ui.theme.AppTheme
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription

/** Knopf unten rechts zum Anlegen: Plus und kurzes Wort, beige mit braunem Rand. */
@Composable
fun AddButton(
    label: String,
    onClick: () -> Unit,
    // zum Vorlesen statt label, z. B. „Neue Gruppe anlegen“; null = label
    description: String? = null
) {
    val shape = RoundedCornerShape(16.dp)

    ExtendedFloatingActionButton(
        onClick = onClick,
        shape = shape,
        containerColor = AppTheme.colors.surface,
        contentColor = AppTheme.colors.textDark,
        modifier = Modifier
            .width(150.dp)           // alle Anlege-Knöpfe gleich breit, Inhalt linksbündig
            .border(width = 2.dp, color = AppTheme.colors.frame, shape = shape)
    ) {
        Plus()
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            fontSize = 18.sp,
            maxLines = 1,
            modifier = Modifier
                .weight(1f)   // nimmt den restlichen Platz ein, Text steht links
                .semantics { if (description != null) contentDescription = description }
        )
    }
}

/** Braunes Plus, gezeichnet statt als Zeichen, damit es mittig und kräftig ist. */
@Composable
private fun Plus() {
    val color = AppTheme.colors.frame
    Canvas(modifier = Modifier.size(18.dp)) {
        val stroke = 4.dp.toPx()
        val half = stroke / 2
        val mid = size.width / 2
        drawLine(color, Offset(half, mid), Offset(size.width - half, mid), stroke, StrokeCap.Round)
        drawLine(color, Offset(mid, half), Offset(mid, size.height - half), stroke, StrokeCap.Round)
    }
}