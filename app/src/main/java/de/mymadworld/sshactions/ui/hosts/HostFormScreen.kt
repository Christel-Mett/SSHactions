package de.mymadworld.sshactions.ui.hosts

import android.content.Context
import android.content.Intent
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import de.mymadworld.sshactions.R
import de.mymadworld.sshactions.data.db.HostEntity
import de.mymadworld.sshactions.data.model.Host
import de.mymadworld.sshactions.ssh.KeyTransfer
import de.mymadworld.sshactions.ssh.SshKeys
import de.mymadworld.sshactions.ssh.SshRunner
import de.mymadworld.sshactions.ui.AppTextField
import de.mymadworld.sshactions.ui.FormHeader
import de.mymadworld.sshactions.ui.theme.AppTheme
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.res.pluralStringResource

@Composable
fun HostFormScreen(
    viewModel: HostViewModel,
    hostId: Long?,          // null bedeutet: neuen Host anlegen
    onDone: () -> Unit
) {
    var label by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }
    var port by rememberSaveable { mutableStateOf("22") }
    var username by rememberSaveable { mutableStateOf("") }
    var fieldsLoaded by rememberSaveable { mutableStateOf(false) }
    // id nach dem ersten Speichern ohne Schließen (vor dem Übertragen), damit nicht doppelt angelegt wird
    var savedId by rememberSaveable { mutableStateOf(hostId) }

    // Bewusst nur remember: So landet das Passwort nicht im gespeicherten App-Zustand.
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    // Anmeldung mit Passwort oder Schlüssel. Die Schlüssel ebenfalls nur mit remember:
    // privat und öffentlich müssen immer zusammenpassen.
    var authType by rememberSaveable { mutableStateOf(HostEntity.AUTH_PASSWORD) }
    var privateKey by remember { mutableStateOf<String?>(null) }
    var publicKey by remember { mutableStateOf<String?>(null) }
    // Laufende Arbeit am Schlüssel (Text dazu), null = keine
    var keyBusyText by remember { mutableStateOf<Int?>(null) }
    val keyBusy = keyBusyText != null
    // Fehlermeldung zum Schlüssel, null = keine
    var keyError by remember { mutableStateOf<Int?>(null) }
    // Rückfrage vor dem Ersetzen eines vorhandenen Schlüssels: erzeugen oder importieren
    var replaceFor by remember { mutableStateOf<KeySource?>(null) }
    // Import mit Passphrase: Dateiinhalt bis zur Eingabe nur im Speicher
    var pendingKeyFile by remember { mutableStateOf<ByteArray?>(null) }
    var passphrase by remember { mutableStateOf("") }
    var passphraseWrong by remember { mutableStateOf(false) }
    // Nach dem Import: Hinweis zum Löschen der Datei (true = Datei war mit Passphrase geschützt)
    var importDoneProtected by remember { mutableStateOf<Boolean?>(null) }
    // Übertragen auf den Host: Ergebnis (Text, Fehler ja/nein) und Rückfrage „Passwort löschen?“
    var transferMessage by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var askDeletePassword by remember { mutableStateOf(false) }
    var showToPasswordDialog by remember { mutableStateOf(false) }
    val usesKey = authType == HostEntity.AUTH_KEY

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Teilen-Dialog; solange er (oder die gewählte App) offen ist, bleibt das Formular offen.
    // Die Rückmeldung kommt schon, wenn eine App gewählt wurde, oft bevor diese sich öffnet.
    // Deshalb hier nur zurücksetzen, wenn das Formular eine Sekunde später noch vorn ist
    // (Teilen abgebrochen); sonst setzt MainActivity beim Zurückkommen (ON_START) zurück.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val shareLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        scope.launch {
            delay(1000)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                viewModel.keepFormOpenOnStop = false
            }
        }
    }

    val generateKey: () -> Unit = {
        keyBusyText = R.string.host_key_generating
        keyError = null
        scope.launch {
            try {
                val pair = withContext(Dispatchers.Default) { SshKeys.generateEd25519() }
                privateKey = pair.privateKey
                publicKey = pair.publicKey
            } catch (e: Exception) {
                keyError = R.string.host_key_generate_failed
            }
            keyBusyText = null
        }
    }

    // Schlüsseldatei einlesen (ggf. mit Passphrase); Ergebnis direkt ins Formular
    val readKeyFile: (ByteArray, String?) -> Unit = { bytes, phrase ->
        keyBusyText = R.string.host_key_importing
        keyError = null
        scope.launch {
            val result = withContext(Dispatchers.Default) { SshKeys.importPrivateKey(bytes, phrase) }
            keyBusyText = null
            when (result) {
                is SshKeys.ImportResult.Ok -> {
                    privateKey = result.pair.privateKey
                    publicKey = result.pair.publicKey
                    pendingKeyFile = null
                    passphrase = ""
                    importDoneProtected = result.wasProtected
                }
                SshKeys.ImportResult.NeedsPassphrase -> {
                    pendingKeyFile = bytes
                    passphraseWrong = false
                }
                SshKeys.ImportResult.WrongPassphrase -> passphraseWrong = true
                SshKeys.ImportResult.Invalid -> {
                    pendingKeyFile = null
                    keyError = R.string.host_key_import_invalid
                }
            }
        }
    }

    // Dateidialog; solange er offen ist, bleibt das Formular offen (MainActivity setzt bei ON_START zurück)
    val openKeyFile = rememberLauncherForActivityResult(OpenKeyDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        // Schlüsseldateien sind klein; alles Größere ist keine
                        stream.readBytes().takeIf { it.size <= 256 * 1024 }
                    }
                }.getOrNull()
            }
            if (bytes == null) keyError = R.string.host_key_import_unreadable else readKeyFile(bytes, null)
        }
    }
    val startImport: () -> Unit = {
        viewModel.keepFormOpenOnStop = true
        openKeyFile.launch(arrayOf("*/*"))   // Schlüsseldateien haben meist keine Endung
    }

    var isLoading by remember { mutableStateOf(hostId != null) }
    var isSaving by remember { mutableStateOf(false) }

    var showDeleteDialog by remember { mutableStateOf(false) }
    var actionCount by remember { mutableStateOf(0) }
    var deleteActions by remember { mutableStateOf(false) } // Voreinstellung: behalten

    // Anzeigetext des gemerkten Schlüssels, null = noch keiner gemerkt.
    var hostKeyInfo by remember { mutableStateOf<String?>(null) }
    var showForgetKeyDialog by remember { mutableStateOf(false) }

    LaunchedEffect(hostId) {
        if (hostId == null) return@LaunchedEffect

        val host = viewModel.loadHost(hostId)
        if (host == null) {
            onDone()
            return@LaunchedEffect
        }

        password = host.password.orEmpty()
        privateKey = host.privateKey
        publicKey = host.publicKey
        hostKeyInfo = host.hostKey?.let { SshRunner.describeHostKey(it) ?: context.getString(R.string.host_key_unreadable) }
        if (!fieldsLoaded) {
            label = host.label
            address = host.address
            port = host.port.toString()
            username = host.username
            authType = host.authType
            fieldsLoaded = true
        }
        isLoading = false
    }

    val portValid = port.toIntOrNull() in 1..65535
    val canSave = label.isNotBlank() &&
            address.isNotBlank() &&
            username.isNotBlank() &&
            portValid &&
            (!usesKey || privateKey != null) &&   // Anmeldeart Schlüssel braucht einen Schlüssel
            !isLoading &&
            !isSaving &&
            !keyBusy

    // Stand des Formulars als Host
    val currentHost: () -> Host = {
        Host(
            id = savedId ?: 0,
            label = label.trim(),
            address = address.trim(),
            port = port.toInt(),
            username = username.trim(),
            authType = authType,
            password = password.ifEmpty { null },
            privateKey = privateKey.takeIf { usesKey },
            publicKey = publicKey.takeIf { usesKey }
        )
    }

    // Gemeinsam für den Haken oben und den Knopf unten
    val save: () -> Unit = {
        if (canSave) {
            isSaving = true
            viewModel.saveHost(currentHost(), onDone)
        }
    }

    // Erst speichern (Formular bleibt offen), dann übertragen und mit dem Schlüssel testen
    val transferKey: () -> Unit = {
        keyBusyText = R.string.host_key_transferring
        keyError = null
        transferMessage = null
        scope.launch {
            val id = viewModel.saveHostAndStay(currentHost())
            savedId = id
            val result = viewModel.transferKey(id)
            // Beim ersten Verbinden kann ein Host-Key gemerkt worden sein
            viewModel.loadHost(id)?.let { host ->
                hostKeyInfo = host.hostKey?.let { SshRunner.describeHostKey(it) ?: context.getString(R.string.host_key_unreadable) }
            }
            keyBusyText = null
            when (result) {
                KeyTransfer.Result.Done -> askDeletePassword = true
                is KeyTransfer.Result.LoginFailed -> transferMessage =
                    context.getString(R.string.host_key_transfer_login_failed, result.reason) to true
                is KeyTransfer.Result.Failed -> transferMessage =
                    context.getString(R.string.host_key_transfer_failed, result.reason) to true
            }
        }
    }

    Scaffold(
        topBar = {
            FormHeader(
                subtitle = if (hostId == null) stringResource(R.string.host_form_title_new) else stringResource(R.string.host_form_title_edit),
                saveEnabled = canSave,
                onCancel = onDone,
                onSave = save
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)   // Platz für die Navigationsleiste nicht doppelt rechnen
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppTextField(
                value = label,
                onValueChange = { label = it },
                label = stringResource(R.string.form_label),
                singleLine = true
            )
            AppTextField(
                value = address,
                onValueChange = { address = it },
                label = stringResource(R.string.host_form_address),
                singleLine = true
            )
            AppTextField(
                value = port,
                onValueChange = { input -> port = input.filter { it.isDigit() }.take(5) },
                label = stringResource(R.string.host_form_port),
                singleLine = true,
                isError = !portValid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
            AppTextField(
                value = username,
                onValueChange = { username = it },
                label = stringResource(R.string.host_form_username),
                singleLine = true
            )
            Text(stringResource(R.string.host_auth_title), color = AppTheme.colors.textMuted)
            AuthChoiceRow(
                text = stringResource(R.string.host_auth_password),
                selected = !usesKey,
                onSelect = {
                    // Ein vorhandener Schlüssel ginge beim Speichern verloren: erst nachfragen
                    if (usesKey && privateKey != null) showToPasswordDialog = true
                    else authType = HostEntity.AUTH_PASSWORD
                }
            )
            AuthChoiceRow(
                text = stringResource(R.string.host_auth_key),
                selected = usesKey,
                onSelect = { authType = HostEntity.AUTH_KEY }
            )

            AppTextField(
                value = password,
                onValueChange = { password = it },
                label = if (usesKey) stringResource(R.string.host_password_for_transfer) else stringResource(R.string.host_form_password),
                singleLine = true,
                visualTransformation = if (passwordVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                trailingIcon = {
                    TextButton(onClick = { passwordVisible = !passwordVisible }) {
                        Text(if (passwordVisible) stringResource(R.string.common_hide) else stringResource(R.string.common_show))
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
            )

            if (usesKey) {
                val key = publicKey
                if (key == null) {
                    Text(stringResource(R.string.host_key_none), color = AppTheme.colors.textMuted)
                } else {
                    // Nur der öffentliche Schlüssel wird gezeigt, der private nie
                    Text(stringResource(R.string.host_key_public), color = AppTheme.colors.textMuted)
                    Text(
                        text = key,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        color = AppTheme.colors.textDark
                    )
                    // Teilen deckt auch „Kopieren“ ab (Eintrag im Android-Teilen-Dialog)
                    OutlinedButton(
                        onClick = {
                            val send = Intent(Intent.ACTION_SEND)
                                .setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, key)
                            viewModel.keepFormOpenOnStop = true
                            shareLauncher.launch(
                                Intent.createChooser(send, context.getString(R.string.host_key_share_title))
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.host_key_share)) }
                }
                OutlinedButton(
                    onClick = { if (privateKey != null) replaceFor = KeySource.GENERATE else generateKey() },
                    enabled = !keyBusy,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.host_key_generate)) }
                OutlinedButton(
                    onClick = { if (privateKey != null) replaceFor = KeySource.IMPORT else startImport() },
                    enabled = !keyBusy,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.host_key_import)) }
                if (publicKey != null) {
                    OutlinedButton(
                        onClick = transferKey,
                        enabled = canSave && password.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.host_key_transfer)) }
                    if (password.isEmpty()) {
                        Text(stringResource(R.string.host_key_transfer_needs_password), color = AppTheme.colors.textMuted)
                    }
                }
                keyBusyText?.let { Text(stringResource(it), color = AppTheme.colors.textMuted) }
                keyError?.let { Text(stringResource(it), color = AppTheme.colors.error) }
                transferMessage?.let { (text, isError) ->
                    Text(text, color = if (isError) AppTheme.colors.error else AppTheme.colors.success)
                }
            }

            Button(
                onClick = save,
                enabled = canSave,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = AppTheme.colors.saveButton)
            ) {
                Text(stringResource(R.string.common_save))
            }

            OutlinedButton(
                onClick = onDone,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.common_cancel))
            }

            if (hostId != null) {
                Text(stringResource(R.string.host_form_host_key, hostKeyInfo ?: stringResource(R.string.host_form_host_key_none)))

                if (hostKeyInfo != null) {
                    TextButton(
                        onClick = { showForgetKeyDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.host_key_forget))
                    }
                }

                TextButton(
                    onClick = {
                        scope.launch {
                            actionCount = viewModel.countActions(hostId)
                            deleteActions = false
                            showDeleteDialog = true
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.host_delete))
                }
            }
        }
    }

    replaceFor?.let { source ->
        AlertDialog(
            onDismissRequest = { replaceFor = null },
            title = {
                Text(
                    stringResource(
                        if (source == KeySource.GENERATE) R.string.host_key_replace_title
                        else R.string.host_key_replace_import_title
                    )
                )
            },
            text = { Text(stringResource(R.string.host_key_replace_text)) },
            confirmButton = {
                TextButton(onClick = {
                    replaceFor = null
                    if (source == KeySource.GENERATE) generateKey() else startImport()
                }) {
                    Text(
                        stringResource(
                            if (source == KeySource.GENERATE) R.string.host_key_replace_yes
                            else R.string.host_key_replace_import_yes
                        )
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { replaceFor = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    // Passphrase der Schlüsseldatei, nur einmal beim Import
    pendingKeyFile?.let { bytes ->
        var phraseVisible by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = {
                pendingKeyFile = null
                passphrase = ""
            },
            title = { Text(stringResource(R.string.host_key_passphrase_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.host_key_passphrase_text))
                    AppTextField(
                        value = passphrase,
                        onValueChange = {
                            passphrase = it
                            passphraseWrong = false
                        },
                        label = stringResource(R.string.host_key_passphrase),
                        singleLine = true,
                        isError = passphraseWrong,
                        supportingText = if (passphraseWrong) stringResource(R.string.host_key_passphrase_wrong) else null,
                        visualTransformation = if (phraseVisible) VisualTransformation.None
                        else PasswordVisualTransformation(),
                        trailingIcon = {
                            TextButton(onClick = { phraseVisible = !phraseVisible }) {
                                Text(if (phraseVisible) stringResource(R.string.common_hide) else stringResource(R.string.common_show))
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { readKeyFile(bytes, passphrase) },
                    enabled = passphrase.isNotEmpty() && !keyBusy
                ) { Text(stringResource(R.string.host_key_passphrase_ok)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingKeyFile = null
                    passphrase = ""
                }) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }

    // Übertragen geklappt: gespeichertes Passwort löschen?
    if (askDeletePassword) {
        AlertDialog(
            onDismissRequest = {
                askDeletePassword = false
                transferMessage = context.getString(R.string.host_key_transfer_done) to false
            },
            title = { Text(stringResource(R.string.host_key_transfer_ok_title)) },
            text = { Text(stringResource(R.string.host_key_transfer_ok_text)) },
            confirmButton = {
                TextButton(onClick = {
                    askDeletePassword = false
                    password = ""
                    scope.launch {
                        viewModel.saveHostAndStay(currentHost())
                        transferMessage = context.getString(R.string.host_key_transfer_done_password_deleted) to false
                    }
                }) { Text(stringResource(R.string.host_key_transfer_delete_password)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    askDeletePassword = false
                    transferMessage = context.getString(R.string.host_key_transfer_done) to false
                }) { Text(stringResource(R.string.host_key_transfer_keep_password)) }
            }
        )
    }

    // Hinweis nach dem Import: Datei vom Handy löschen
    importDoneProtected?.let { wasProtected ->
        AlertDialog(
            onDismissRequest = { importDoneProtected = null },
            title = { Text(stringResource(R.string.host_key_import_done_title)) },
            text = {
                Text(
                    stringResource(
                        if (wasProtected) R.string.host_key_import_done_text_protected
                        else R.string.host_key_import_done_text
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = { importDoneProtected = null }) {
                    Text(stringResource(R.string.common_ok))
                }
            }
        )
    }

    if (showToPasswordDialog) {
        AlertDialog(
            onDismissRequest = { showToPasswordDialog = false },
            title = { Text(stringResource(R.string.host_key_to_password_title)) },
            text = { Text(stringResource(R.string.host_key_to_password_text)) },
            confirmButton = {
                TextButton(onClick = {
                    showToPasswordDialog = false
                    authType = HostEntity.AUTH_PASSWORD
                    privateKey = null
                    publicKey = null
                }) { Text(stringResource(R.string.host_key_to_password_yes)) }
            },
            dismissButton = {
                TextButton(onClick = { showToPasswordDialog = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    if (showForgetKeyDialog && hostId != null) {
        AlertDialog(
            onDismissRequest = { showForgetKeyDialog = false },
            title = { Text(stringResource(R.string.hostkey_forget_title)) },
            text = { Text(stringResource(R.string.hostkey_forget_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showForgetKeyDialog = false
                        viewModel.forgetHostKey(hostId) { hostKeyInfo = null }
                    }
                ) {
                    Text(stringResource(R.string.host_key_forget_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showForgetKeyDialog = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    if (showDeleteDialog && hostId != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.host_delete_title)) },
            text = {
                if (actionCount == 0) {
                    Text(stringResource(R.string.delete_confirm_text, label))
                } else {
                    Column {
                        val countText = pluralStringResource(R.plurals.actions_count, actionCount, actionCount)
                        Text(stringResource(R.string.host_delete_question, label, countText))
                        DeleteChoiceRow(
                            text = stringResource(R.string.host_delete_keep),
                            selected = !deleteActions,
                            onSelect = { deleteActions = false }
                        )
                        DeleteChoiceRow(
                            text = stringResource(R.string.host_delete_with_actions),
                            selected = deleteActions,
                            onSelect = { deleteActions = true }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.deleteHost(hostId, deleteActions, onDone)
                    }
                ) {
                    Text(stringResource(R.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

/** Woher ein neuer Schlüssel kommt (für die Rückfrage vor dem Ersetzen). */
private enum class KeySource { GENERATE, IMPORT }

/**
 * Dateidialog „Öffnen“ mit dem Download-Ordner als erstem Vorschlag
 * (unbekannt: der Dialog öffnet dort, wo er zuletzt war).
 */
private class OpenKeyDocument : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent =
        super.createIntent(context, input).apply {
            putExtra(
                DocumentsContract.EXTRA_INITIAL_URI,
                DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download")
            )
        }
}

/** Auswahlzeile für die Anmeldeart; die ganze Zeile ist antippbar. */
@Composable
private fun AuthChoiceRow(text: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(text, modifier = Modifier.padding(start = 8.dp), color = AppTheme.colors.textDark)
    }
}

/** Eine Auswahlzeile in der Löschen-Rückfrage. */
@Composable
private fun DeleteChoiceRow(
    text: String,
    selected: Boolean,
    onSelect: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Text(text)
    }
}