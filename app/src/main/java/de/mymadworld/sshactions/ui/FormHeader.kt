package de.mymadworld.sshactions.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mymadworld.sshactions.ui.theme.AppTheme
import androidx.compose.ui.res.stringResource
import de.mymadworld.sshactions.R
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription

/**
 * Kopfbereich der Formulare: links rotes X (abbrechen), rechts grüner Haken (speichern),
 * dazwischen "SSH actions" und der Formularname.
 */
@Composable
fun FormHeader(
    subtitle: String,
    saveEnabled: Boolean,
    onCancel: () -> Unit,
    onSave: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppTheme.colors.background)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconSpot(onClick = onCancel, description = stringResource(R.string.cd_form_cancel)) {
                CrossIcon(color = AppTheme.colors.error)
            }

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "SSH actions",
                    color = AppTheme.colors.headerText,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    maxLines = 1
                )
                Text(
                    text = subtitle,
                    color = AppTheme.colors.headerText,
                    fontSize = 22.sp,
                    letterSpacing = 2.sp,   // gesperrt
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconSpot(onClick = onSave, enabled = saveEnabled, description = stringResource(R.string.cd_form_save)) {
                // Blass, solange nicht gespeichert werden kann
                // Grau, solange nicht gespeichert werden kann; grün, sobald es geht
                CheckIcon(color = if (saveEnabled) AppTheme.colors.accent else AppTheme.colors.disabled)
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

/** Runde Tippfläche von 56 dp um ein Zeichen. */
@Composable
private fun IconSpot(
    onClick: () -> Unit,
    enabled: Boolean = true,
    // zum Vorlesen (TalkBack), das Zeichen selbst hat keinen Text
    description: String,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

/** Rotes X, gezeichnet. */
@Composable
private fun CrossIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
        val stroke = 5.dp.toPx()
        val a = stroke / 2
        val b = size.width - stroke / 2
        drawLine(color, Offset(a, a), Offset(b, b), stroke, StrokeCap.Round)
        drawLine(color, Offset(b, a), Offset(a, b), stroke, StrokeCap.Round)
    }
}

/** Grüner Haken, gezeichnet. */
@Composable
private fun CheckIcon(color: Color) {
    Canvas(modifier = Modifier.size(30.dp)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.10f, h * 0.55f)
            lineTo(w * 0.40f, h * 0.82f)
            lineTo(w * 0.92f, h * 0.20f)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}