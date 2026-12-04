package de.mymadworld.sshactions.ui.actions

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mymadworld.sshactions.R
import de.mymadworld.sshactions.ssh.ActionStatus
import de.mymadworld.sshactions.ui.theme.AppTheme
import android.os.SystemClock
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.delay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/** Lage einer aufgeklappten action unter ihrer Gruppe, für die braune Baumlinie. */
enum class TreeLine {
    /** Keine Linie: action steht direkt auf der Startseite. */
    None,
    /** Unter einer Gruppe, weitere folgen: Linie läuft weiter nach unten. */
    Middle,
    /** Letzte unter einer Gruppe: Linie endet hier. */
    Last
}

/**
 * Karte einer Action: links der grüne Knopf, rechts Bezeichnung und Hinweiszeile.
 * Die Hinweiszeile hat immer ihren Platz, damit die Bezeichnung nicht springt.
 * status = null bedeutet: gerade keine Meldung, dann gelten "Kein Host" bzw. "Gesperrt".
 * treeLine: unter einer aufgeklappten Gruppe leicht eingerückt mit brauner Linie links.
 */
@Composable
fun ActionCard(
    label: String,
    status: ActionStatus?,
    hasHost: Boolean,
    locked: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    treeLine: TreeLine = TreeLine.None,
    // Gesten zum Ziehen; sitzen in der Karte nach clickable (siehe Reorder)
    dragModifier: Modifier = Modifier,
    // Rotes X zum Abbrechen, nur solange die action läuft; null = kein X
    onCancel: (() -> Unit)? = null
) {
    val lineColor = AppTheme.colors.frame
    if (treeLine == TreeLine.None) {
        ActionCardBody(
            label, status, hasHost, locked, onClick, onLongClick, dragModifier, onCancel,
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 5.dp)
        )
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)   // damit die Linie so hoch wird wie die Karte
        ) {
            Box(
                modifier = Modifier
                    .width(28.dp)
                    .fillMaxHeight()
                    .drawBehind {
                        val stroke = 4.dp.toPx()
                        val x = 18.dp.toPx()
                        val middle = size.height / 2
                        // senkrecht: etwas nach oben verlängert, damit sie an die Gruppe bzw.
                        // die Karte darüber anschließt
                        val end = if (treeLine == TreeLine.Last) middle else size.height
                        drawLine(lineColor, Offset(x, -5.dp.toPx()), Offset(x, end), stroke, StrokeCap.Round)
                        // waagrecht: Abzweigung zur Karte
                        drawLine(lineColor, Offset(x, middle), Offset(size.width, middle), stroke, StrokeCap.Round)
                    }
            )
            ActionCardBody(
                label, status, hasHost, locked, onClick, onLongClick, dragModifier, onCancel,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp, top = 5.dp, bottom = 5.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ActionCardBody(
    label: String,
    status: ActionStatus?,
    hasHost: Boolean,
    locked: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    dragModifier: Modifier,
    onCancel: (() -> Unit)?,
    modifier: Modifier
) {
    val shape = RoundedCornerShape(14.dp)

    // Laufzeit für „Läuft … 0:42“: solange die action läuft, jede Sekunde neu
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(status) {
        while (status is ActionStatus.Running) {
            now = SystemClock.elapsedRealtime()
            delay(1000)
        }
    }

    // Text und Farbe der Hinweiszeile
    val (noteText, noteColor) = when (status) {
        is ActionStatus.Running ->
            stringResource(R.string.action_running, formatElapsed(now - status.startedAt)) to AppTheme.colors.textMuted
        ActionStatus.Success -> stringResource(R.string.status_ok) to AppTheme.colors.success
        is ActionStatus.Failed -> stringResource(R.string.status_failed, status.reason) to AppTheme.colors.error
        // Neutraler Hinweis, kein Fehler
        is ActionStatus.Notice -> status.text to AppTheme.colors.textDark
        null -> when {
            !hasHost -> stringResource(R.string.status_no_host) to AppTheme.colors.error
            locked -> stringResource(R.string.status_locked) to AppTheme.colors.textMuted
            else -> "" to AppTheme.colors.textMuted
        }
    }

    Row(
        modifier = modifier
            .clip(shape)
            .border(width = 6.dp, color = AppTheme.colors.frame, shape = shape)
            .background(AppTheme.colors.surface, shape = shape)
            .combinedClickable(
                onClick = onClick,
                onClickLabel = stringResource(R.string.cd_run),
                onLongClick = onLongClick
            )
            .then(dragModifier)
            .heightIn(min = 80.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(R.drawable.gruener_button),
            contentDescription = null,   // reine Verzierung, die Bezeichnung steht daneben
            modifier = Modifier.size(56.dp)
        )

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = AppTheme.colors.textDark,
                fontSize = 24.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            // Auch leer eine Zeile hoch, damit nichts springt. Längere Meldungen umbrechen
            // ohne Grenze: Die Karte wächst dann, solange die Meldung zu sehen ist.
            Text(
                text = noteText,
                color = noteColor,
                fontSize = 16.sp
            )
        }

        // Rotes X nur, solange die action läuft (der Zähler zu sehen ist)
        if (status is ActionStatus.Running && onCancel != null) {
            val crossColor = AppTheme.colors.error
            val description = stringResource(R.string.action_cancel_description)
            Box(
                modifier = Modifier
                    .size(48.dp)   // ausreichend groß zum Antippen
                    .clip(CircleShape)
                    .clickable(onClick = onCancel)
                    .semantics { contentDescription = description },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(22.dp)) {
                    val stroke = 5.dp.toPx()
                    val a = stroke / 2
                    val b = size.width - stroke / 2
                    drawLine(crossColor, Offset(a, a), Offset(b, b), stroke, StrokeCap.Round)
                    drawLine(crossColor, Offset(b, a), Offset(a, b), stroke, StrokeCap.Round)
                }
            }
        }
    }
}

/** Laufzeit als m:ss, ab einer Stunde h:mm:ss. */
private fun formatElapsed(millis: Long): String {
    val total = (millis / 1000).coerceAtLeast(0)
    val hours = total / 3600
    val minutes = (total % 3600) / 60
    val seconds = total % 60
    // Wie der Chronometer im Widget: Minuten zweistellig (00:05), ab einer Stunde 1:00:05
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%02d:%02d".format(minutes, seconds)
}
