package de.mymadworld.sshactions.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.annotation.StringRes
import de.mymadworld.sshactions.R

/**
 * Farbrollen der App. Bausteine verwenden nur diese Rollen, nie feste Farben;
 * welche Farbe dahintersteht, bestimmt das gewählte Farbprofil.
 */
@Immutable
data class AppColors(
    /** Hintergrund der Seiten und des Kopfbereichs */
    val background: Color,
    /** Trennstreifen, Rahmen, Baumlinie, kleine gezeichnete Zeichen */
    val frame: Color,
    /** Flächen von Karten, Feldern und Knöpfen */
    val surface: Color,
    /** Überschriften im Kopfbereich */
    val headerText: Color,
    /** Pfeile im Kopfbereich, Haken zum Speichern */
    val accent: Color,
    /** Fläche des Knopfs „Speichern“ in den Formularen */
    val saveButton: Color,
    /** Erfolgsmeldung "OK" */
    val success: Color,
    /** normaler Text auf Karten und Formularen */
    val textDark: Color,
    /** schwächerer Text (Hinweise, Beschriftungen) */
    val textMuted: Color,
    /** Fehlermeldungen, "Kein Host", rotes X */
    val error: Color,
    /** Fehlerfarbe der Android-Bausteine (z. B. Rand eines falsch ausgefüllten Feldes) */
    val errorMuted: Color,
    /** ausgegraute Zeichen (Haken, solange nicht gespeichert werden kann) */
    val disabled: Color
)

/** Das bisherige Farbschema. */
private val BraunColors = AppColors(
    background = Khaki,
    frame = Braun,
    surface = Beige,
    headerText = Weiss,
    accent = PfeilGruen,
    saveButton = Braun,
    success = ErfolgGruen,
    textDark = TextDunkel,
    textMuted = TextBraun,
    error = FehlerRot,
    errorMuted = Rotbraun,
    disabled = Grau
)

/** Erdige Grüntöne, in Helligkeit und Kontrast wie Braun. */
private val GruenColors = AppColors(
    background = Salbei,
    frame = Olivgruen,
    surface = Lindgruen,
    headerText = Weiss,
    accent = Tannengruen,      // Neongrün wäre auf Grün kaum zu sehen
    saveButton = Olivgruen,
    success = Tannengruen,
    textDark = TextDunkel,
    textMuted = TextOliv,
    error = FehlerRot,
    errorMuted = Rotbraun,
    disabled = Grau
)

/** Gedecktes Blau. Neongrün hebt sich hier durch den Farbton deutlich ab und bleibt. */
private val BlauColors = AppColors(
    background = Taubenblau,
    frame = Stahlblau,
    surface = Eisblau,
    headerText = Weiss,
    accent = PfeilGruen,
    saveButton = Stahlblau,
    success = ErfolgGruen,
    textDark = TextDunkel,
    textMuted = TextBlau,
    error = FehlerRot,
    errorMuted = Rotbraun,
    disabled = Grau
)

/** Neutrales Grau. Neongrün leuchtet auf Grau besonders deutlich und bleibt. */
private val GrauColors = AppColors(
    background = Mittelgrau,
    frame = Dunkelgrau,
    surface = Hellgrau,
    headerText = Weiss,
    accent = PfeilGruen,
    saveButton = GrauGruen,    // reines Dunkelgrau sähe aus wie ein abgeschalteter Knopf
    success = ErfolgGruen,
    textDark = TextDunkel,
    textMuted = TextGrau,
    error = FehlerRot,
    errorMuted = Rotbraun,
    disabled = Grau
)

/**
 * Wählbare Farbprofile. Ein neues Profil: hier einen Eintrag mit Namen und Farben ergänzen.
 * Gespeichert wird der Name des Eintrags (z. B. "BRAUN"), daher bestehende Namen nicht umbenennen.
 */
enum class ColorProfile(@StringRes val label: Int, val colors: AppColors) {
    BRAUN(R.string.color_profile_brown, BraunColors),
    GRUEN(R.string.color_profile_green, GruenColors),
    BLAU(R.string.color_profile_blue, BlauColors),
    GRAU(R.string.color_profile_gray, GrauColors);

    companion object {
        /** Standardprofil bei der ersten Installation (und wenn der gespeicherte Name unbekannt ist). */
        val DEFAULT = GRAU
    }
}

/** Liefert die Farben des aktuellen Profils an alle Bausteine. */
val LocalAppColors = staticCompositionLocalOf { ColorProfile.DEFAULT.colors }

/** Zugriff in Bausteinen: AppTheme.colors.frame usw. */
object AppTheme {
    val colors: AppColors
        @Composable
        @ReadOnlyComposable
        get() = LocalAppColors.current
}
