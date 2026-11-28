package de.mymadworld.sshactions.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mymadworld.sshactions.ui.theme.AppTheme
import androidx.compose.ui.res.stringResource
import de.mymadworld.sshactions.R
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription

/**
 * Gemeinsamer Kopfbereich aller Seiten.
 *
 * arrowLeft = true:  Pfeil links, Seitenname rechtsbündig (Hosts, Gruppe)
 * arrowLeft = false: Pfeil rechts, Seitenname linksbündig (actions)
 * menu: optionaler Inhalt rechts neben "SSH actions" (z. B. das Aufklappmenü ⋮), null = keiner
 */
@Composable
fun AppHeader(
    subtitle: String,
    arrowLeft: Boolean,
    arrowText: String = "",
    onArrowClick: () -> Unit,
    menu: (@Composable () -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppTheme.colors.background)
            // Abstand zur Statusleiste oben und zu Navigationstasten bzw. Kamera seitlich (Querformat)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 4.dp)
        ) {
            // Zeile 1: "SSH actions", rechts daneben ggf. das Menü
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "SSH actions",
                    color = AppTheme.colors.headerText,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp),
                    textAlign = if (arrowLeft) TextAlign.End else TextAlign.Start
                )
                menu?.invoke()
            }

            // Zeile 2: Pfeil und Seitenname
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (arrowLeft) {
                    ArrowButton(arrowLeft = true, text = arrowText, onClick = onArrowClick)
                }
                Text(
                    text = subtitle,
                    color = AppTheme.colors.headerText,
                    fontSize = 28.sp,
                    letterSpacing = 4.sp,   // gesperrt
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = if (arrowLeft) TextAlign.End else TextAlign.Start,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp)
                )
                if (!arrowLeft) {
                    ArrowButton(arrowLeft = false, text = arrowText, onClick = onArrowClick)
                }
            }
        }

        // Brauner Trennstreifen
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .background(AppTheme.colors.frame)
        )
    }
}

/** Antippbarer Bereich aus Pfeil und optionalem Text. */
@Composable
private fun ArrowButton(
    arrowLeft: Boolean,
    text: String,
    onClick: () -> Unit
) {
    // Pfeil ohne Text (z. B. Einstellungen, Hilfe): zum Vorlesen „Zurück“; mit Text wird dieser vorgelesen
    val backLabel = stringResource(R.string.cd_back)
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)          // ausreichend groß zum Antippen
            .clickable(onClick = onClick)
            .semantics { if (text.isEmpty()) contentDescription = backLabel }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (arrowLeft) {
            Arrow(pointsLeft = true)
            if (text.isNotEmpty()) Text(text, color = AppTheme.colors.headerText, fontSize = 18.sp)
        } else {
            if (text.isNotEmpty()) Text(text, color = AppTheme.colors.headerText, fontSize = 18.sp)
            Arrow(pointsLeft = false)
        }
    }
}

/** Grüner Pfeil, gezeichnet statt als Bild. */
@Composable
private fun Arrow(pointsLeft: Boolean) {
    val color = AppTheme.colors.accent
    Canvas(modifier = Modifier.size(width = 30.dp, height = 26.dp)) {
        val stroke = 6.dp.toPx()
        val y = size.height / 2
        val tip = if (pointsLeft) stroke / 2 else size.width - stroke / 2
        val tail = if (pointsLeft) size.width - stroke / 2 else stroke / 2
        val head = 10.dp.toPx()
        val headBack = if (pointsLeft) tip + head else tip - head

        // Schaft durchgehend
        drawLine(color, Offset(tail, y), Offset(tip, y), stroke, StrokeCap.Round)
        // Pfeilspitze
        drawLine(color, Offset(tip, y), Offset(headBack, y - head * 0.85f), stroke, StrokeCap.Round)
        drawLine(color, Offset(tip, y), Offset(headBack, y + head * 0.85f), stroke, StrokeCap.Round)
    }
}

