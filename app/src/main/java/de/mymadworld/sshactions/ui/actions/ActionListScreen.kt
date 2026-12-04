package de.mymadworld.sshactions.ui.actions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.mymadworld.sshactions.R
import de.mymadworld.sshactions.data.model.ActionSummary
import de.mymadworld.sshactions.ssh.ActionExecutor
import de.mymadworld.sshactions.ssh.ActionStatus
import de.mymadworld.sshactions.ui.AddButton
import de.mymadworld.sshactions.ui.WidgetBatteryHint
import de.mymadworld.sshactions.ui.AppHeader
import de.mymadworld.sshactions.ui.MenuEntry
import de.mymadworld.sshactions.ui.OverflowMenu
import de.mymadworld.sshactions.ui.dragHandle
import de.mymadworld.sshactions.ui.rememberReorderState
import de.mymadworld.sshactions.ui.reorderItemModifier
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import de.mymadworld.sshactions.ui.editOnLongPress

/**
 * Startseite: oben die Gruppen (aufklappbar, immer nur eine offen),
 * darunter die actions ohne Gruppe, ganz unten die leeren Gruppen (ausgegraut).
 */
@Composable
fun ActionListScreen(
    viewModel: ActionViewModel,
    listState: LazyListState,   // von außen, damit die Scrollposition gemerkt werden kann
    resetKey: Int,              // ändert sich beim Zurücksetzen: Liste wird ohne Animation neu aufgebaut
    onShowHosts: () -> Unit,
    onNewAction: () -> Unit,
    onNewGroup: () -> Unit,
    onEditGroup: (Long) -> Unit,
    onRunAction: (ActionSummary) -> Unit,
    onEditAction: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenHelp: () -> Unit,
    onOpenAbout: () -> Unit
) {
    val page by viewModel.startPage.collectAsState()
    val expandedGroupId by viewModel.expandedGroupId.collectAsState()

    // Zustand jeder action (läuft, OK, Fehler) für die Hinweiszeile
    val statusMap by ActionExecutor.status.collectAsState()

    // Rückfrage nach Tipp aufs rote X; verschwindet von selbst, wenn die action inzwischen fertig ist
    var askCancel by remember { mutableStateOf<ActionSummary?>(null) }
    LaunchedEffect(statusMap) {
        askCancel?.let { if (statusMap[it.id] !is ActionStatus.Running) askCancel = null }
    }
    askCancel?.let { action ->
        if (statusMap[action.id] is ActionStatus.Running) {
            AlertDialog(
                onDismissRequest = { askCancel = null },
                title = { Text(stringResource(R.string.action_cancel_question)) },
                text = { Text(action.label) },
                confirmButton = {
                    TextButton(onClick = {
                        askCancel = null
                        ActionExecutor.cancel(action.id)
                    }) { Text(stringResource(R.string.common_yes)) }
                },
                dismissButton = {
                    TextButton(onClick = { askCancel = null }) {
                        Text(stringResource(R.string.common_no))
                    }
                }
            )
        }
    }

    Scaffold(
        topBar = {
            Column {
                AppHeader(
                    subtitle = stringResource(R.string.actions_title),
                    arrowLeft = false,
                    arrowText = stringResource(R.string.actions_arrow_hosts),
                    onArrowClick = onShowHosts,
                    menu = {
                        OverflowMenu(
                            listOf(
                                MenuEntry(stringResource(R.string.menu_settings), onOpenSettings),
                                MenuEntry(stringResource(R.string.menu_backup), onOpenBackup),
                                MenuEntry(stringResource(R.string.menu_help), onOpenHelp),
                                MenuEntry(stringResource(R.string.menu_about), onOpenAbout)
                            )
                        )
                    }
                )
                // Nur sichtbar, wenn die Akku-Einstellung vorhandene Widgets blockiert
                WidgetBatteryHint()
            }
        },
        floatingActionButton = {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AddButton(
                    label = stringResource(R.string.add_group),
                    onClick = onNewGroup,
                    description = stringResource(R.string.cd_add_group)
                )
                AddButton(
                    label = stringResource(R.string.add_action),
                    onClick = onNewAction,
                    description = stringResource(R.string.cd_add_action)
                )
            }
        }
    ) { innerPadding ->
        val content = page

        if (content == null) {
            // Noch nicht geladen: nichts zeigen. Die Liste erst mit Inhalt anlegen,
            // sonst ginge die gemerkte Scrollposition verloren.
            Box(modifier = Modifier.fillMaxSize())
        } else if (content.groups.isEmpty() && content.ungrouped.isEmpty() && content.emptyGroups.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(stringResource(R.string.actions_empty))
            }
        } else key(resetKey) {
            // Angezeigter Stand: beim Ziehen sofort geändert, gespeichert erst beim Loslassen.
            // Kommt ein neuer Stand aus der Datenbank, wird er übernommen.
            var shown by remember(content) { mutableStateOf(content) }
            val reorder = rememberReorderState(listState)

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                // oben etwas Luft unter dem Streifen, unten Platz für die Buttons
                contentPadding = PaddingValues(top = 6.dp, bottom = 160.dp)
            ) {
                // 1. Gruppen mit actions, die offene mit ihrem Inhalt darunter
                shown.groups.forEach { startGroup ->
                    val group = startGroup.group
                    val expanded = group.id == expandedGroupId
                    val groupKey = "g${group.id}"
                    item(key = groupKey) {
                        GroupCard(
                            label = group.label,
                            actionCount = startGroup.actions.size,
                            expanded = expanded,
                            onClick = { viewModel.toggleGroup(group.id) },
                            onLongClick = null,
                            modifier = reorderItemModifier(reorder, groupKey),
                            dragModifier = reorder.dragHandle(
                                key = groupKey,
                                // nur mit anderen Gruppen mit actions tauschen
                                canMoveTo = { (it as String).isGroupKey() },
                                onMove = { from, to ->
                                    shown = shown.copy(
                                        groups = shown.groups.moved(
                                            from = (from as String).groupId(),
                                            to = (to as String).groupId()
                                        ) { it.group.id }
                                    )
                                },
                                onDrop = {
                                    // leere Gruppen behalten ihren Platz ganz unten
                                    viewModel.reorderGroups(
                                        shown.groups.map { it.group.id } + shown.emptyGroups.map { it.id }
                                    )
                                },
                                onLongPressRelease = { onEditGroup(group.id) },
                                // beim Verschieben einer Gruppe klappt die offene zu
                                onMoveStart = { viewModel.collapseAll() }
                            ).editOnLongPress { onEditGroup(group.id) },
                            highlighted = reorder.hoverKey == groupKey
                        )
                    }
                    if (expanded) {
                        itemsIndexed(
                            startGroup.actions,
                            key = { _, action -> "g${group.id}a${action.id}" }
                        ) { index, action ->
                            val itemKey = "g${group.id}a${action.id}"
                            val isLast = index == startGroup.actions.lastIndex
                            ActionItem(
                                action, statusMap[action.id], onRunAction,
                                if (isLast) TreeLine.Last else TreeLine.Middle,
                                modifier = reorderItemModifier(reorder, itemKey),
                                dragModifier = reorder.dragHandle(
                                    key = itemKey,
                                    // nur innerhalb dieser Gruppe
                                    canMoveTo = { (it as String).startsWith("g${group.id}a") },
                                    onMove = { from, to ->
                                        shown = shown.copy(
                                            groups = shown.groups.map { sg ->
                                                if (sg.group.id != group.id) sg
                                                else sg.copy(
                                                    actions = sg.actions.moved(
                                                        from = (from as String).actionId(),
                                                        to = (to as String).actionId()
                                                    ) { it.id }
                                                )
                                            }
                                        )
                                    },
                                    onDrop = {
                                        val ids = shown.groups
                                            .firstOrNull { it.group.id == group.id }
                                            ?.actions?.map { it.id }
                                        if (ids != null) viewModel.reorderInGroup(group.id, ids)
                                    },
                                    onLongPressRelease = { onEditAction(action.id) },
                                    isDropTarget = { shown.canDropInto(action.id, it as String) },
                                    onDropOnTarget = { target ->
                                        shown = content   // Reihenfolge nicht speichern, nur hinzufügen
                                        viewModel.addToGroup(action.id, (target as String).targetGroupId())
                                    }
                                ).editOnLongPress { onEditAction(action.id) },
                                onCancel = { askCancel = action }
                            )
                        }
                    }
                }

                // 2. actions ohne Gruppe
                items(shown.ungrouped, key = { "a${it.id}" }) { action ->
                    val itemKey = "a${action.id}"
                    ActionItem(
                        action, statusMap[action.id], onRunAction, TreeLine.None,
                        modifier = reorderItemModifier(reorder, itemKey),
                        dragModifier = reorder.dragHandle(
                            key = itemKey,
                            // nur mit anderen actions ohne Gruppe
                            canMoveTo = { (it as String).startsWith("a") },
                            onMove = { from, to ->
                                shown = shown.copy(
                                    ungrouped = shown.ungrouped.moved(
                                        from = (from as String).actionId(),
                                        to = (to as String).actionId()
                                    ) { it.id }
                                )
                            },
                            onDrop = { viewModel.reorderUngrouped(shown.ungrouped.map { it.id }) },
                            onLongPressRelease = { onEditAction(action.id) },
                            isDropTarget = { shown.canDropInto(action.id, it as String) },
                            onDropOnTarget = { target ->
                                shown = content   // Reihenfolge nicht speichern, nur hinzufügen
                                viewModel.addToGroup(action.id, (target as String).targetGroupId())
                            }
                        ).editOnLongPress { onEditAction(action.id) },
                        onCancel = { askCancel = action }
                    )
                }

                // 3. leere Gruppen, ausgegraut, nicht verschiebbar
                items(shown.emptyGroups, key = { "e${it.id}" }) { group ->
                    GroupCard(
                        label = group.label,
                        actionCount = 0,
                        expanded = false,
                        onClick = { },
                        onLongClick = { onEditGroup(group.id) },
                        modifier = Modifier.animateItem(),
                        highlighted = reorder.hoverKey == "e${group.id}"
                    )
                }
            }
        }
    }
}

/** Eine action-Karte in der Liste, gleich für Gruppeninhalt und Einzel-actions. */
@Composable
private fun ActionItem(
    action: ActionSummary,
    status: ActionStatus?,
    onRunAction: (ActionSummary) -> Unit,
    treeLine: TreeLine,
    modifier: Modifier,
    dragModifier: Modifier,
    onCancel: () -> Unit
) {
    ActionCard(
        label = action.label,
        status = status,
        hasHost = action.hostId != null,
        locked = action.locked,
        onClick = {
            // Während die action läuft, bewirkt ein weiterer Tipp nichts.
            if (status !is ActionStatus.Running) onRunAction(action)
        },
        // Lange drücken: loslassen = bearbeiten, ziehen = verschieben (beides über dragModifier)
        onLongClick = null,
        modifier = modifier,
        treeLine = treeLine,
        dragModifier = dragModifier,
        onCancel = onCancel
    )
}

// ---------- Schlüssel der Listeneinträge: "g7" Gruppe, "g7a3" action 3 in Gruppe 7, "a3" action ohne Gruppe ----------

private fun String.isGroupKey() = startsWith("g") && !contains("a")

private fun String.groupId() = removePrefix("g").substringBefore("a").toLong()

private fun String.actionId() = substringAfterLast("a").toLong()

/** Gruppe hinter einem Ablageziel: "g7" (Gruppe mit actions) oder "e7" (leere Gruppe). */
private fun String.targetGroupId() = if (startsWith("e")) removePrefix("e").toLong() else groupId()

/**
 * Darf die action auf diese Karte gezogen werden? Nur auf Gruppenkarten (auch leere),
 * und nur, wenn sie noch nicht in dieser Gruppe liegt (sonst passiert nichts).
 */
private fun StartPage.canDropInto(actionId: Long, key: String): Boolean = when {
    key.startsWith("e") -> true
    key.isGroupKey() -> groups.firstOrNull { it.group.id == key.groupId() }
        ?.actions?.none { it.id == actionId } ?: false
    else -> false
}

/** Verschiebt den Eintrag mit der id from an die Stelle des Eintrags mit der id to. */
private fun <T> List<T>.moved(from: Long, to: Long, id: (T) -> Long): List<T> {
    val fromIndex = indexOfFirst { id(it) == from }
    val toIndex = indexOfFirst { id(it) == to }
    if (fromIndex < 0 || toIndex < 0) return this
    return toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
}
