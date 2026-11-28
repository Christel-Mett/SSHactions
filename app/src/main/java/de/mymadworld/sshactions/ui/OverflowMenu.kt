package de.mymadworld.sshactions.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mymadworld.sshactions.ui.theme.AppTheme
import androidx.compose.ui.res.stringResource
import de.mymadworld.sshactions.R
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription

/** Ein Eintrag im Aufklappmenü. */
data class MenuEntry(val label: String, val onClick: () -> Unit)

/**
 * Aufklappmenü ⋮ (drei gezeichnete Punkte). Antippen öffnet die Liste der Einträge,
 * ein Eintrag schließt das Menü und führt seine Aktion aus.
 */
@Composable
fun OverflowMenu(entries: List<MenuEntry>) {
    var expanded by remember { mutableStateOf(false) }
    val dotColor = AppTheme.colors.headerText
    val menuLabel = stringResource(R.string.cd_menu)

    Box {
        // Tippfläche 48 dp, Punkte gezeichnet (keine Icon-Bibliothek)
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable { expanded = true }
                .semantics { contentDescription = menuLabel },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(width = 8.dp, height = 28.dp)) {
                val radius = 3.5.dp.toPx()
                val x = size.width / 2
                listOf(radius, size.height / 2, size.height - radius).forEach { y ->
                    drawCircle(dotColor, radius, Offset(x, y))
                }
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            entries.forEach { entry ->
                DropdownMenuItem(
                    text = {
                        Text(entry.label, color = AppTheme.colors.textDark, fontSize = 18.sp)
                    },
                    onClick = {
                        expanded = false
                        entry.onClick()
                    }
                )
            }
        }
    }
}
