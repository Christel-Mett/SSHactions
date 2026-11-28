package de.mymadworld.sshactions.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mymadworld.sshactions.ui.theme.AppTheme

/** Abgerundete Ecken der Eingabefelder, passend zu den Karten. */
val FieldShape = RoundedCornerShape(12.dp)

/** Farben aller Eingabefelder: helle Fläche, brauner Rand. */
@Composable
fun appFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    // Fläche
    focusedContainerColor = AppTheme.colors.surface,
    unfocusedContainerColor = AppTheme.colors.surface,
    disabledContainerColor = AppTheme.colors.surface,
    errorContainerColor = AppTheme.colors.surface,
    // Rand
    focusedBorderColor = AppTheme.colors.frame,
    unfocusedBorderColor = AppTheme.colors.frame,
    // Eingabe
    focusedTextColor = AppTheme.colors.textDark,
    unfocusedTextColor = AppTheme.colors.textDark,
    cursorColor = AppTheme.colors.textDark,
    // kleiner Hinweis unter dem Feld (z. B. "1 bis 3600 Sekunden")
    focusedSupportingTextColor = AppTheme.colors.textMuted,
    unfocusedSupportingTextColor = AppTheme.colors.textMuted
)

/**
 * Eingabefeld mit Beschriftung darüber (nicht auf dem Rand).
 * supportingText = kleiner Hinweis unter dem Feld, null = keiner.
 */
@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
    minLines: Int = 1,
    readOnly: Boolean = false,
    isError: Boolean = false,
    supportingText: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: (@Composable () -> Unit)? = null,
    // gilt für das Eingabefeld selbst (z. B. Art des Inhalts für den Passwort-Manager)
    fieldModifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            color = AppTheme.colors.textMuted,
            fontSize = 14.sp,
            modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            minLines = minLines,
            readOnly = readOnly,
            isError = isError,
            supportingText = supportingText?.let { text -> { Text(text) } },
            keyboardOptions = keyboardOptions,
            visualTransformation = visualTransformation,
            trailingIcon = trailingIcon,
            shape = FieldShape,
            colors = appFieldColors(),
            modifier = Modifier.fillMaxWidth().then(fieldModifier)
        )
    }
}

/** Häkchen-Kästchen mit heller Fläche innen. */
@Composable
fun AppCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Box(contentAlignment = Alignment.Center) {
        // Helle Fläche genau hinter dem Kästchen
        Box(
            modifier = Modifier
                .size(16.dp)
                .background(AppTheme.colors.surface, RoundedCornerShape(2.dp))
        )
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
    }
}