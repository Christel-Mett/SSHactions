package de.mymadworld.sshactions.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mymadworld.sshactions.ui.WidgetBatteryHint
import de.mymadworld.sshactions.ui.AppHeader
import de.mymadworld.sshactions.ui.theme.AppTheme
import de.mymadworld.sshactions.ui.theme.ColorProfile
import androidx.compose.ui.res.stringResource
import de.mymadworld.sshactions.R

/** Einstellungsseite, erreichbar über das Menü ⋮ auf der actions-Seite. */
@Composable
fun SettingsScreen(
    language: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    colorProfile: ColorProfile,
    onSelectColorProfile: (ColorProfile) -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            AppHeader(
                subtitle = stringResource(R.string.settings_title),
                arrowLeft = true,
                // nur der Pfeil: "Einstellungen" ist lang und braucht den Platz
                onArrowClick = onBack
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(top = 12.dp, bottom = 24.dp)
        ) {
            // Nur sichtbar, wenn die Akku-Einstellung vorhandene Widgets blockiert
            WidgetBatteryHint()

            Text(
                text = stringResource(R.string.settings_language),
                color = AppTheme.colors.textDark,
                fontSize = 22.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            AppLanguage.entries.forEach { entry ->
                LanguageCard(
                    label = stringResource(entry.label),
                    selected = entry == language,
                    onSelect = { if (entry != language) onSelectLanguage(entry) }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.settings_color_profile),
                color = AppTheme.colors.textDark,
                fontSize = 22.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            ColorProfile.entries.forEach { profile ->
                ColorProfileCard(
                    profile = profile,
                    selected = profile == colorProfile,
                    onSelect = { onSelectColorProfile(profile) }
                )
            }
        }
    }
}

/** Karte einer Sprache: Auswahlpunkt und Name, gestaltet wie die Farbprofil-Karten. */
@Composable
private fun LanguageCard(
    label: String,
    selected: Boolean,
    onSelect: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .clip(shape)
            .border(width = 6.dp, color = AppTheme.colors.frame, shape = shape)
            .background(AppTheme.colors.surface, shape = shape)
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton)
            .heightIn(min = 72.dp)
            .padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = label, color = AppTheme.colors.textDark, fontSize = 24.sp, modifier = Modifier.weight(1f))
    }
}

/** Karte eines Farbprofils: Auswahlpunkt, Name und vier Farbfelder als Vorschau. */
@Composable
private fun ColorProfileCard(
    profile: ColorProfile,
    selected: Boolean,
    onSelect: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    val preview = profile.colors

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .clip(shape)
            .border(width = 6.dp, color = AppTheme.colors.frame, shape = shape)
            .background(AppTheme.colors.surface, shape = shape)
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton)
            .heightIn(min = 72.dp)
            .padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Klick übernimmt die ganze Karte
        RadioButton(selected = selected, onClick = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(profile.label),
            color = AppTheme.colors.textDark,
            fontSize = 24.sp,
            modifier = Modifier.weight(1f)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Swatch(preview.background)
            Swatch(preview.frame)
            Swatch(preview.surface)
            Swatch(preview.accent)
        }
    }
}

/** Kleines Farbfeld mit dünnem dunklem Rand, damit auch helle Farben erkennbar sind. */
@Composable
private fun Swatch(color: Color) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier = Modifier
            .size(24.dp)
            .border(1.dp, AppTheme.colors.textDark.copy(alpha = 0.4f), shape)
            .background(color, shape)
    )
}
