package de.mymadworld.sshactions.ui.backup

import android.content.Context
import android.content.Intent
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.annotation.StringRes
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalAutofillManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import kotlin.math.roundToInt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mymadworld.sshactions.R
import de.mymadworld.sshactions.data.backup.BackupContent
import de.mymadworld.sshactions.data.backup.BackupCounts
import de.mymadworld.sshactions.data.backup.BackupCrypto
import de.mymadworld.sshactions.data.backup.BackupReader
import de.mymadworld.sshactions.data.backup.ReadResult
import de.mymadworld.sshactions.data.backup.BackupExporter
import de.mymadworld.sshactions.data.backup.BackupImporter
import de.mymadworld.sshactions.ui.AppTextField
import de.mymadworld.sshactions.ui.AppHeader
import de.mymadworld.sshactions.ui.SecureScreen
import de.mymadworld.sshactions.ui.about.AboutCard
import de.mymadworld.sshactions.ui.theme.AppTheme
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Seite „Export/Import“ (Sicherung aller Daten), erreichbar über das Menü ⋮.
 * Nur nach Entsperren (in MainActivity) und vor Screenshots geschützt.
 *
 * importOnly = true: erster Import ohne Displaysperre in eine App ohne Hosts und actions
 * (ohne Entsperren geöffnet, siehe MainActivity). Kein Export, nur „hinzufügen“, Hinweis oben;
 * vor dem Import wird noch einmal geprüft, ob die App noch leer ist.
 */
@Composable
fun BackupScreen(onBack: () -> Unit, importOnly: Boolean = false) {
    // Zugangsdaten auf dieser Seite: keine Screenshots, kein Vorschaubild
    SecureScreen()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val exporter = remember { BackupExporter(context.applicationContext) }

    val autofill = LocalAutofillManager.current

    var busy by remember { mutableStateOf(false) }
    var exportMessage by remember { mutableStateOf<StatusMessage?>(null) }

    // Export: verschlüsselt (vorausgewählt) oder unverschlüsselt
    var encrypted by rememberSaveable { mutableStateOf(true) }
    // Passwörter bewusst nur mit remember: nicht in den gespeicherten Zustand von Android
    var password by remember { mutableStateOf("") }
    var passwordRepeat by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    val tooShort = password.length < BackupCrypto.MIN_PASSWORD_LENGTH
    val mismatch = passwordRepeat.isNotEmpty() && passwordRepeat != password
    val canExport = !busy && (!encrypted || (!tooShort && password == passwordRepeat))

    // Android-Dateidialog zum Speichern; nach der Auswahl wird die Datei geschrieben
    val createFile = rememberLauncherForActivityResult(CreateJsonDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult   // abgebrochen
        busy = true
        val running = if (encrypted) R.string.backup_export_encrypting else R.string.backup_export_running
        exportMessage = StatusMessage(context.getString(running), isError = false)
        scope.launch {
            exportMessage = try {
                val counts = if (encrypted) {
                    exporter.exportEncrypted(uri, password.toCharArray())
                } else {
                    exporter.exportPlain(uri)
                }
                if (encrypted) {
                    // Passwort-Manager darf das Speichern anbieten. Auf dem Testgerät erscheint
                    // keine Abfrage (vermutlich wegen FLAG_SECURE); der Passwort-Vorschlag geht aber.
                    autofill?.commit()
                }
                password = ""
                passwordRepeat = ""
                passwordVisible = false
                StatusMessage(
                    context.getString(R.string.backup_export_done, countsText(context, counts)),
                    isError = false
                )
            } catch (e: Exception) {
                StatusMessage(context.getString(R.string.backup_export_failed), isError = true)
            }
            busy = false
        }
    }

    // ---------- Import ----------
    val reader = remember { BackupReader(context.applicationContext) }
    var importState by remember { mutableStateOf<ImportState>(ImportState.Idle) }
    var importPassword by remember { mutableStateOf("") }
    var importPasswordVisible by remember { mutableStateOf(false) }
    val importer = remember { BackupImporter(context.applicationContext) }
    var replaceExisting by remember { mutableStateOf(false) }
    var confirmReplace by remember { mutableStateOf<BackupContent?>(null) }

    val runImport: (BackupContent, Boolean) -> Unit = { content, replace ->
        importState = ImportState.Working(R.string.backup_import_running)
        scope.launch {
            importState = try {
                val result = importer.import(content, replace, requireEmpty = importOnly)
                val done = if (replace) {
                    context.getString(R.string.backup_import_done_replace, countsText(context, result.added))
                } else {
                    context.getString(
                        R.string.backup_import_done_add,
                        countsText(context, result.added),
                        countsText(context, result.existing)
                    )
                }
                var missing = ""
                if (result.hostsWithoutPassword > 0) {
                    missing += "\n\n" + context.resources.getQuantityString(
                        R.plurals.backup_import_missing_passwords, result.hostsWithoutPassword, result.hostsWithoutPassword
                    )
                }
                if (result.hostsWithoutKey > 0) {
                    missing += "\n\n" + context.resources.getQuantityString(
                        R.plurals.backup_import_missing_keys, result.hostsWithoutKey, result.hostsWithoutKey
                    )
                }
                ImportState.Done(done + missing)
            } catch (e: BackupImporter.NotEmptyException) {
                ImportState.Failed(R.string.backup_import_only_not_empty)
            } catch (e: Exception) {
                ImportState.Failed(R.string.backup_import_failed)
            }
            replaceExisting = false
        }
    }

    val openFile = rememberLauncherForActivityResult(OpenBackupDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult   // abgebrochen
        val name = reader.displayName(uri)
        importState = ImportState.Working(R.string.backup_import_reading)
        scope.launch {
            importState = when (val result = reader.read(uri)) {
                is ReadResult.Ready -> ImportState.Overview(name, result.content)
                is ReadResult.NeedsPassword -> ImportState.AskPassword(name, result.header, wrong = false)
                ReadResult.Invalid -> ImportState.Failed(R.string.backup_import_invalid)
                ReadResult.TooNew -> ImportState.Failed(R.string.backup_import_too_new)
                ReadResult.Unreadable -> ImportState.Failed(R.string.backup_import_unreadable)
            }
        }
    }

    val decryptImport: (ImportState.AskPassword) -> Unit = { ask ->
        importState = ImportState.Working(R.string.backup_import_decrypting)
        scope.launch {
            importState = try {
                when (val result = reader.decrypt(ask.header, importPassword.toCharArray())) {
                    is ReadResult.Ready -> {
                        importPassword = ""
                        importPasswordVisible = false
                        ImportState.Overview(ask.fileName, result.content)
                    }
                    else -> ImportState.Failed(R.string.backup_import_invalid)
                }
            } catch (e: BackupCrypto.WrongPasswordException) {
                // Passwort bleibt stehen, damit ein Tippfehler korrigiert werden kann
                ask.copy(wrong = true)
            }
        }
    }

    // Zweite, deutliche Rückfrage vor „löschen und ersetzen“
    confirmReplace?.let { content ->
        AlertDialog(
            onDismissRequest = { confirmReplace = null },
            title = { Text(stringResource(R.string.backup_import_confirm_title)) },
            text = { Text(stringResource(R.string.backup_import_confirm_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmReplace = null
                    runImport(content, true)
                }) {
                    Text(
                        stringResource(R.string.backup_import_confirm_yes),
                        color = AppTheme.colors.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmReplace = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    // Import: Sobald Passwortabfrage, Übersicht oder Ergebnis erscheinen, rückt der Abschnitt
    // „Import“ nach oben, damit man sieht, dass es darunter weitergeht.
    val scrollState = rememberScrollState()
    var importTop by remember { mutableIntStateOf(0) }
    val importStep = when (importState) {
        is ImportState.AskPassword, is ImportState.Overview, is ImportState.Done, is ImportState.Failed ->
            importState::class
        else -> null
    }
    LaunchedEffect(importStep) {
        if (importStep != null) scrollState.animateScrollTo(importTop)
    }

    Scaffold(
        topBar = {
            AppHeader(
                subtitle = stringResource(R.string.backup_title),
                arrowLeft = true,
                onArrowClick = onBack
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                // wie in den Formularen: Scrollbereich endet direkt über der Tastatur;
                // Platz für die Navigationsleiste nicht doppelt rechnen
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .verticalScroll(scrollState)
                .padding(top = 12.dp, bottom = 24.dp)
        ) {
            if (importOnly) {
                // Erster Import ohne Displaysperre: Folgen vorher erklären, kein Export
                Section(stringResource(R.string.backup_import_only_title)) {
                    BodyText(stringResource(R.string.backup_import_only_hint))
                }
            } else Section(stringResource(R.string.backup_export_title)) {
                BodyText(stringResource(R.string.backup_export_intro))
                Spacer(modifier = Modifier.height(4.dp))

                ModeOption(
                    label = stringResource(R.string.backup_mode_encrypted),
                    selected = encrypted,
                    onSelect = { encrypted = true }
                )
                if (encrypted) {
                    val newPassword = Modifier.semantics { contentType = ContentType.NewPassword }
                    val showHide = @Composable {
                        TextButton(onClick = { passwordVisible = !passwordVisible }) {
                            Text(
                                stringResource(
                                    if (passwordVisible) R.string.common_hide
                                    else R.string.common_show
                                )
                            )
                        }
                    }
                    AppTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = stringResource(R.string.backup_password),
                        singleLine = true,
                        isError = password.isNotEmpty() && tooShort,
                        supportingText = stringResource(R.string.backup_password_too_short),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            autoCorrectEnabled = false
                        ),
                        visualTransformation = if (passwordVisible) VisualTransformation.None
                        else PasswordVisualTransformation(),
                        trailingIcon = showHide,
                        fieldModifier = newPassword
                    )
                    AppTextField(
                        value = passwordRepeat,
                        onValueChange = { passwordRepeat = it },
                        label = stringResource(R.string.backup_password_repeat),
                        singleLine = true,
                        isError = mismatch,
                        supportingText = if (mismatch) stringResource(R.string.backup_password_mismatch) else null,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            autoCorrectEnabled = false
                        ),
                        visualTransformation = if (passwordVisible) VisualTransformation.None
                        else PasswordVisualTransformation(),
                        fieldModifier = newPassword
                    )
                    HintText(stringResource(R.string.backup_password_hint))
                }

                ModeOption(
                    label = stringResource(R.string.backup_mode_plain),
                    selected = !encrypted,
                    onSelect = { encrypted = false }
                )
                if (!encrypted) {
                    HintText(stringResource(R.string.backup_plain_hint))
                }

                Spacer(modifier = Modifier.height(8.dp))
                ActionButton(
                    text = stringResource(R.string.backup_export_button),
                    enabled = canExport,
                    onClick = {
                        exportMessage = null
                        createFile.launch(exporter.suggestedFileName())
                    }
                )
                exportMessage?.let { StatusText(it) }
            }

            Section(
                title = stringResource(R.string.backup_import_title),
                // Lage der Überschrift merken (für das Hochrücken)
                headingModifier = Modifier.onGloballyPositioned { importTop = it.positionInParent().y.roundToInt() }
            ) {
                BodyText(stringResource(R.string.backup_import_intro))
                Spacer(modifier = Modifier.height(8.dp))

                when (val state = importState) {
                    ImportState.Idle, is ImportState.Failed, is ImportState.Done -> {
                        // Ohne Displaysperre nur ein Import: danach (oder wenn die App inzwischen
                        // nicht mehr leer ist) kein neuer Knopf, es gelten wieder die normalen Sperren
                        val importUsed = importOnly && (state is ImportState.Done ||
                            (state is ImportState.Failed && state.message == R.string.backup_import_only_not_empty))
                        if (!importUsed) ActionButton(
                            text = stringResource(R.string.backup_import_button),
                            enabled = !busy,
                            onClick = { openFile.launch(BACKUP_MIME_TYPES) }
                        )
                        if (state is ImportState.Failed) {
                            StatusText(StatusMessage(stringResource(state.message), isError = true))
                        }
                        if (state is ImportState.Done) {
                            StatusText(StatusMessage(state.text, isError = false))
                        }
                    }

                    is ImportState.Working ->
                        StatusText(StatusMessage(stringResource(state.message), isError = false))

                    is ImportState.AskPassword -> {
                        state.fileName?.let { HintText(stringResource(R.string.backup_import_file, it)) }
                        BodyText(stringResource(R.string.backup_import_password_needed))
                        AppTextField(
                            value = importPassword,
                            onValueChange = { importPassword = it },
                            label = stringResource(R.string.backup_password),
                            singleLine = true,
                            isError = state.wrong,
                            supportingText = if (state.wrong) stringResource(R.string.backup_import_wrong_password) else null,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                autoCorrectEnabled = false
                            ),
                            visualTransformation = if (importPasswordVisible) VisualTransformation.None
                            else PasswordVisualTransformation(),
                            trailingIcon = {
                                TextButton(onClick = { importPasswordVisible = !importPasswordVisible }) {
                                    Text(
                                        stringResource(
                                            if (importPasswordVisible) R.string.common_hide
                                            else R.string.common_show
                                        )
                                    )
                                }
                            },
                            // Passwort-Manager darf das gespeicherte Export-Passwort vorschlagen
                            fieldModifier = Modifier.semantics { contentType = ContentType.Password }
                        )
                        ActionButton(
                            text = stringResource(R.string.backup_import_open),
                            enabled = importPassword.isNotEmpty(),
                            onClick = { decryptImport(state) }
                        )
                        CancelButton(onClick = {
                            importPassword = ""
                            importPasswordVisible = false
                            importState = ImportState.Idle
                        })
                    }

                    is ImportState.Overview -> {
                        val content = state.content
                        Text(
                            text = stringResource(R.string.backup_import_summary_title),
                            color = AppTheme.colors.textDark,
                            fontSize = 20.sp
                        )
                        state.fileName?.let { HintText(stringResource(R.string.backup_import_file, it)) }
                        content.createdAt?.let {
                            BodyText(stringResource(R.string.backup_import_created, formatDate(it)))
                        }
                        BodyText(
                            countsText(LocalContext.current, content.counts)
                        )
                        BodyText(
                            stringResource(
                                if (content.hasPasswords) R.string.backup_import_with_passwords
                                else R.string.backup_import_without_passwords
                            )
                        )

                        // Ohne Displaysperre lassen sich fehlende Passwörter später nicht nachtragen
                        if (importOnly && !content.encrypted && content.hosts.isNotEmpty()) {
                            StatusText(
                                StatusMessage(stringResource(R.string.backup_import_only_no_passwords), isError = true)
                            )
                        }

                        // Ohne Displaysperre gibt es nur „hinzufügen“ (Hosts und actions sind keine da,
                        // vorhandene Gruppen bleiben)
                        if (!importOnly) {
                            Spacer(modifier = Modifier.height(8.dp))
                            BodyText(stringResource(R.string.backup_import_mode_question))
                            ModeOption(
                                label = stringResource(R.string.backup_import_mode_add),
                                selected = !replaceExisting,
                                onSelect = { replaceExisting = false }
                            )
                            if (!replaceExisting) HintText(stringResource(R.string.backup_import_mode_add_hint))
                            ModeOption(
                                label = stringResource(R.string.backup_import_mode_replace),
                                selected = replaceExisting,
                                onSelect = { replaceExisting = true }
                            )
                            if (replaceExisting) HintText(stringResource(R.string.backup_import_mode_replace_hint))
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        ActionButton(
                            text = stringResource(R.string.backup_import_run),
                            enabled = true,
                            onClick = {
                                // Ersetzen löscht alles: vorher noch einmal deutlich nachfragen
                                if (replaceExisting) confirmReplace = content else runImport(content, false)
                            }
                        )
                        CancelButton(onClick = {
                            replaceExisting = false
                            importState = ImportState.Idle
                        })
                    }
                }
            }
        }
    }
}

/** Überschrift wie auf der Einstellungsseite, darunter eine Karte mit dem Inhalt. */
@Composable
private fun Section(
    title: String,
    headingModifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Text(
        text = title,
        color = AppTheme.colors.textDark,
        fontSize = 22.sp,
        modifier = headingModifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 2.dp)
    )
    AboutCard(content = content)
}

@Composable
private fun BodyText(text: String) {
    Text(text = text, color = AppTheme.colors.textDark, fontSize = 18.sp, lineHeight = 25.sp)
}

/** „1 Host, 3 Gruppen, 5 actions“ mit richtiger Einzahl/Mehrzahl in der eingestellten Sprache. */
private fun countsText(context: Context, counts: BackupCounts): String {
    val res = context.resources
    return context.getString(
        R.string.counts_summary,
        res.getQuantityString(R.plurals.hosts_count, counts.hosts, counts.hosts),
        res.getQuantityString(R.plurals.groups_count, counts.groups, counts.groups),
        res.getQuantityString(R.plurals.actions_count, counts.actions, counts.actions)
    )
}

/** Zustand des Imports auf der Seite. */
private sealed interface ImportState {
    data object Idle : ImportState
    data class Working(@StringRes val message: Int) : ImportState
    data class Failed(@StringRes val message: Int) : ImportState
    data class AskPassword(val fileName: String?, val header: JSONObject, val wrong: Boolean) : ImportState
    data class Overview(val fileName: String?, val content: BackupContent) : ImportState
    data class Done(val text: String) : ImportState
}

/** Dateitypen im Auswahldialog; manche Speicherorte melden JSON-Dateien als Text oder unbekannt. */
private val BACKUP_MIME_TYPES = arrayOf("application/json", "text/*", "application/octet-stream")

/** Datum und Uhrzeit in der Schreibweise des Geräts, z. B. 15.11.2026, 11:47 */
private fun formatDate(dateTime: OffsetDateTime): String =
    dateTime.atZoneSameInstant(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT))

/** Zweiter Knopf, umrandet wie „Abbrechen“ in den Formularen. */
@Composable
private fun CancelButton(onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.common_cancel))
    }
}

/**
 * Dateidialog „Öffnen“ mit dem Download-Ordner als erstem Vorschlag
 * (wie beim Speichern; unbekannt: der Dialog öffnet dort, wo er zuletzt war).
 */
private class OpenBackupDocument : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent =
        super.createIntent(context, input).apply {
            putExtra(
                DocumentsContract.EXTRA_INITIAL_URI,
                DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download")
            )
        }
}

/** Auswahlpunkt mit Text; die ganze Zeile ist antippbar. */
@Composable
private fun ModeOption(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = label, color = AppTheme.colors.textDark, fontSize = 18.sp)
    }
}

/** Schwächerer Hinweis unter einem Text oder einer Auswahl. */
@Composable
private fun HintText(text: String) {
    Text(text = text, color = AppTheme.colors.textMuted, fontSize = 16.sp, lineHeight = 22.sp)
}

/** Ergebnis- oder Fehlermeldung unter einem Knopf. */
private data class StatusMessage(val text: String, val isError: Boolean)

@Composable
private fun StatusText(message: StatusMessage) {
    Text(
        text = message.text,
        color = if (message.isError) AppTheme.colors.error else AppTheme.colors.textDark,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        modifier = Modifier.padding(top = 4.dp)
    )
}

/**
 * Dateidialog „Speichern unter“ für JSON, mit dem Download-Ordner als erstem Vorschlag.
 * Kennt das Gerät den Ordner nicht, öffnet der Dialog einfach dort, wo er zuletzt war.
 */
private class CreateJsonDocument : ActivityResultContracts.CreateDocument("application/json") {
    override fun createIntent(context: Context, input: String): Intent =
        super.createIntent(context, input).apply {
            putExtra(
                DocumentsContract.EXTRA_INITIAL_URI,
                DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download")
            )
        }
}

/** Knopf wie „Speichern“ in den Formularen (Farbrolle saveButton). */
@Composable
private fun ActionButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(containerColor = AppTheme.colors.saveButton)
    ) {
        Text(text)
    }
}
