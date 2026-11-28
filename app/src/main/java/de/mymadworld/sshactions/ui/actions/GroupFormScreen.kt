package de.mymadworld.sshactions.ui.actions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import de.mymadworld.sshactions.data.model.Group
import de.mymadworld.sshactions.ui.AppTextField
import de.mymadworld.sshactions.ui.FormHeader
import de.mymadworld.sshactions.ui.theme.AppTheme
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import de.mymadworld.sshactions.R

@Composable
fun GroupFormScreen(
    viewModel: ActionViewModel,
    groupId: Long?,          // null bedeutet: neue Gruppe anlegen
    onRequestUnlock: (onSuccess: () -> Unit) -> Unit,
    onDone: () -> Unit
) {
    var label by rememberSaveable { mutableStateOf("") }
    var sortOrder by rememberSaveable { mutableStateOf(0) }
    var fieldsLoaded by rememberSaveable { mutableStateOf(false) }

    var isLoading by remember { mutableStateOf(groupId != null) }
    var isSaving by remember { mutableStateOf(false) }

    var showDeleteDialog by remember { mutableStateOf(false) }
    var actionCount by remember { mutableStateOf(0) }
    var deleteActions by remember { mutableStateOf(false) } // Voreinstellung: behalten

    val scope = rememberCoroutineScope()

    LaunchedEffect(groupId) {
        if (groupId == null) return@LaunchedEffect

        val group = viewModel.loadGroup(groupId)
        if (group == null) {
            onDone()
            return@LaunchedEffect
        }

        sortOrder = group.sortOrder
        if (!fieldsLoaded) {
            label = group.label
            fieldsLoaded = true
        }
        isLoading = false
    }

    val canSave = label.isNotBlank() && !isLoading && !isSaving

    // Gemeinsam für den Haken oben und den Knopf unten
    val save: () -> Unit = {
        if (canSave) {
            isSaving = true
            viewModel.saveGroup(
                Group(
                    id = groupId ?: 0,
                    label = label.trim(),
                    sortOrder = sortOrder
                ),
                onDone
            )
        }
    }

    Scaffold(
        topBar = {
            FormHeader(
                subtitle = if (groupId == null) stringResource(R.string.group_form_title_new) else stringResource(R.string.group_form_title_edit),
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

            if (groupId != null) {
                TextButton(
                    onClick = {
                        scope.launch {
                            actionCount = viewModel.countActionsInGroup(groupId)
                            deleteActions = false
                            showDeleteDialog = true
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.group_delete))
                }
            }
        }
    }

    if (showDeleteDialog && groupId != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.group_delete_title)) },
            text = {
                if (actionCount == 0) {
                    Text(stringResource(R.string.delete_confirm_text, label))
                } else {
                    Column {
                        val countText = pluralStringResource(R.plurals.actions_count, actionCount, actionCount)
                        Text(stringResource(R.string.group_delete_question, label, countText))
                        DeleteChoiceRow(
                            text = stringResource(R.string.group_delete_keep),
                            selected = !deleteActions,
                            onSelect = { deleteActions = false }
                        )
                        DeleteChoiceRow(
                            text = stringResource(R.string.group_delete_with_actions),
                            selected = deleteActions,
                            onSelect = { deleteActions = true }
                        )
                        if (deleteActions) {
                            Text(stringResource(R.string.group_delete_hint))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        if (actionCount > 0 && deleteActions) {
                            onRequestUnlock {
                                viewModel.deleteGroup(groupId, deleteActions = true, onDone = onDone)
                            }
                        } else {
                            viewModel.deleteGroup(groupId, deleteActions = false, onDone = onDone)
                        }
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