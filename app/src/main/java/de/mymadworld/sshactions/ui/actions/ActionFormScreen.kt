package de.mymadworld.sshactions.ui.actions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import de.mymadworld.sshactions.data.model.Action
import de.mymadworld.sshactions.ui.AppCheckbox
import de.mymadworld.sshactions.ui.AppTextField
import de.mymadworld.sshactions.ui.FormHeader
import de.mymadworld.sshactions.ui.hosts.HostViewModel
import de.mymadworld.sshactions.ui.theme.AppTheme
import androidx.compose.ui.res.stringResource
import de.mymadworld.sshactions.R
import de.mymadworld.sshactions.ssh.SshRunner
import de.mymadworld.sshactions.widget.WidgetPinning

@Composable
fun ActionFormScreen(
    viewModel: ActionViewModel,
    hostViewModel: HostViewModel,
    actionId: Long?,          // null bedeutet: neue action anlegen
    onDone: () -> Unit
) {
    val hosts by hostViewModel.hosts.collectAsState()
    val groups by viewModel.groups.collectAsState()

    var label by rememberSaveable { mutableStateOf("") }
    var selectedHostId by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedGroupIds by rememberSaveable { mutableStateOf<Set<Long>>(emptySet()) }
    var locked by rememberSaveable { mutableStateOf(false) }
    var longRunning by rememberSaveable { mutableStateOf(false) }
    var timeoutText by rememberSaveable { mutableStateOf("15") }
    var sortOrder by rememberSaveable { mutableStateOf(0) }
    var fieldsLoaded by rememberSaveable { mutableStateOf(false) }

    // Bewusst nur remember: So landet der Befehl nicht im gespeicherten App-Zustand.
    var command by remember { mutableStateOf("") }
    // Feste Kennung der gespeicherten action (für Widgets), null = neue action bzw. noch nicht geladen
    var actionUuid by remember { mutableStateOf<String?>(null) }

    var isLoading by remember { mutableStateOf(actionId != null) }
    var isSaving by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    LaunchedEffect(actionId) {
        if (actionId == null) return@LaunchedEffect

        val action = viewModel.loadAction(actionId)
        if (action == null) {
            onDone()
            return@LaunchedEffect
        }

        command = action.command
        sortOrder = action.sortOrder
        actionUuid = action.uuid
        if (!fieldsLoaded) {
            label = action.label
            selectedHostId = action.hostId
            selectedGroupIds = action.groupIds
            locked = action.locked
            longRunning = action.longRunning
            // Ältere actions können Werte außerhalb des Bereichs haben (früher 1–3600 s Laufzeit)
            timeoutText = action.timeoutSeconds
                .coerceIn(SshRunner.MIN_CONNECT_TIMEOUT_SECONDS, SshRunner.MAX_CONNECT_TIMEOUT_SECONDS)
                .toString()
            fieldsLoaded = true
        }
        isLoading = false
    }

    // ---------- Widgets ----------
    val context = LocalContext.current
    var pinSupported by remember { mutableStateOf(WidgetPinning.isSupported(context)) }
    var widgetCount by remember { mutableStateOf<Int?>(null) }
    // Neu zählen: nach dem Anlegen (Rückruf des Launchers) und bei jeder Rückkehr ins Formular
    val widgetChanges by WidgetPinning.changes.collectAsState()
    var resumeCount by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeCount++
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(actionUuid, widgetChanges, resumeCount) {
        val uuid = actionUuid ?: return@LaunchedEffect
        widgetCount = runCatching { WidgetPinning.countWidgets(context, uuid) }.getOrNull()
    }

    // Null bedeutet: Die Eingabe ist leer oder liegt außerhalb des erlaubten Bereichs.
    val timeoutValue = timeoutText.toIntOrNull()
        ?.takeIf { it in SshRunner.MIN_CONNECT_TIMEOUT_SECONDS..SshRunner.MAX_CONNECT_TIMEOUT_SECONDS }

    // Neue actions brauchen einen Host. Eine vorhandene action ohne Host darf gespeichert werden.
    val hostOk = selectedHostId != null || actionId != null
    val canSave = label.isNotBlank() &&
            command.isNotBlank() &&
            hostOk &&
            timeoutValue != null &&
            !isLoading &&
            !isSaving

    // Gemeinsam für den Haken oben und den Knopf unten
    val save: () -> Unit = {
        if (canSave) {
            isSaving = true
            viewModel.saveAction(
                Action(
                    id = actionId ?: 0,
                    label = label.trim(),
                    hostId = selectedHostId,
                    command = command.trim(),
                    locked = locked,
                    longRunning = longRunning,
                    groupIds = selectedGroupIds,
                    sortOrder = sortOrder,
                    timeoutSeconds = timeoutValue
                ),
                onDone
            )
        }
    }

    Scaffold(
        topBar = {
            FormHeader(
                subtitle = if (actionId == null) stringResource(R.string.action_form_title_new) else stringResource(R.string.action_form_title_edit),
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

            SelectField(
                label = stringResource(R.string.action_form_host),
                selectedText = hosts.firstOrNull { it.id == selectedHostId }?.label ?: stringResource(R.string.status_no_host),
                options = hosts.map { it.id to it.label },
                onSelect = { selectedHostId = it }
            )

            AppTextField(
                value = command,
                onValueChange = { command = it },
                label = stringResource(R.string.action_form_command),
                minLines = 3
            )

            // Direkt unter dem Befehl: lange laufender Befehl (nur Start prüfen, läuft auf dem Host weiter)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { longRunning = !longRunning },
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppCheckbox(checked = longRunning, onCheckedChange = { longRunning = it })
                Text(stringResource(R.string.action_long_running))
            }

            AppTextField(
                value = timeoutText,
                onValueChange = { input -> timeoutText = input.filter { it.isDigit() }.take(3) },
                label = stringResource(R.string.action_connect_timeout),
                singleLine = true,
                isError = timeoutValue == null,
                supportingText = stringResource(R.string.action_connect_timeout_hint),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.action_form_locked))
                Switch(checked = locked, onCheckedChange = { locked = it })
            }

            if (groups.isNotEmpty()) {
                Text(stringResource(R.string.action_form_groups))
                groups.forEach { group ->
                    val checked = group.id in selectedGroupIds
                    val toggle = {
                        selectedGroupIds = if (checked) {
                            selectedGroupIds - group.id
                        } else {
                            selectedGroupIds + group.id
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = toggle),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppCheckbox(checked = checked, onCheckedChange = { toggle() })
                        Text(group.label)
                    }
                }
            }

            // Widget nur für gespeicherte actions; jedes Antippen bittet um ein neues Widget
            val uuid = actionUuid
            if (actionId != null && uuid != null) {
                if (pinSupported) {
                    OutlinedButton(
                        onClick = {
                            // Die Abfrage des Launchers soll das Formular nicht schließen (MainActivity)
                            viewModel.keepFormOpenOnStop = true
                            if (!WidgetPinning.requestPin(context, uuid)) {
                                viewModel.keepFormOpenOnStop = false
                                pinSupported = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.widget_add))
                    }
                    widgetCount?.let { count ->
                        Text(
                            text = pluralStringResource(R.plurals.widget_count, count, count),
                            color = AppTheme.colors.textMuted
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.widget_pin_unsupported),
                        color = AppTheme.colors.textMuted
                    )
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

            if (actionId != null) {
                TextButton(
                    onClick = { showDeleteDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            }
        }
    }

    if (showDeleteDialog && actionId != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.action_delete_title)) },
            text = { Text(stringResource(R.string.delete_confirm_text, label)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.deleteAction(actionId, onDone)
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

/** Auswahlfeld ohne freie Eingabe: Ein Tipp klappt die Liste der Möglichkeiten auf. */
@Composable
private fun <T> SelectField(
    label: String,
    selectedText: String,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxWidth()) {
        AppTextField(
            value = selectedText,
            onValueChange = {},
            label = label,
            readOnly = true,
            trailingIcon = { Text("▼") }
        )
        // Durchsichtige Fläche über Beschriftung und Feld: fängt den Tipp ab, damit keine Tastatur erscheint.
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable { expanded = true }
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { (value, text) ->
                DropdownMenuItem(
                    text = { Text(text) },
                    onClick = {
                        onSelect(value)
                        expanded = false
                    }
                )
            }
        }
    }
}