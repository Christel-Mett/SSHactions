package de.mymadworld.sshactions.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember

/**
 * Farben der Android-Bausteine (Knöpfe, Dialoge, Häkchen, Schalter …) aus dem Farbprofil.
 * Immer hell, unabhängig vom Hell-/Dunkelmodus des Handys.
 */
private fun materialColors(c: AppColors) = lightColorScheme(
    primary = c.frame,
    onPrimary = c.headerText,
    primaryContainer = c.surface,
    onPrimaryContainer = c.textDark,

    secondary = c.frame,
    onSecondary = c.headerText,
    secondaryContainer = c.surface,
    onSecondaryContainer = c.textDark,

    tertiary = c.frame,
    onTertiary = c.headerText,

    background = c.background,
    onBackground = c.textDark,

    surface = c.background,
    onSurface = c.textDark,
    surfaceVariant = c.surface,
    onSurfaceVariant = c.textMuted,

    surfaceContainerLowest = c.surface,
    surfaceContainerLow = c.surface,
    surfaceContainer = c.surface,
    surfaceContainerHigh = c.surface,
    surfaceContainerHighest = c.surface,

    outline = c.frame,
    outlineVariant = c.frame,

    error = c.errorMuted,
    onError = c.headerText
)

@Composable
fun SshActionsTheme(
    profile: ColorProfile = ColorProfile.DEFAULT,
    content: @Composable () -> Unit
) {
    val colors = profile.colors
    val scheme = remember(profile) { materialColors(colors) }
    CompositionLocalProvider(LocalAppColors provides colors) {
        MaterialTheme(
            colorScheme = scheme,
            typography = Typography,
            content = content
        )
    }
}
