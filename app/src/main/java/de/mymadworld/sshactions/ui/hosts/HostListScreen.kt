package de.mymadworld.sshactions.ui.hosts

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.mymadworld.sshactions.ui.AddButton
import de.mymadworld.sshactions.ui.AppHeader
import de.mymadworld.sshactions.ui.LabelCard
import de.mymadworld.sshactions.ui.dragHandle
import de.mymadworld.sshactions.ui.rememberReorderState
import de.mymadworld.sshactions.ui.reorderItemModifier
import androidx.compose.ui.res.stringResource
import de.mymadworld.sshactions.R
import de.mymadworld.sshactions.ui.editOnLongPress

@Composable
fun HostListScreen(
    viewModel: HostViewModel,
    onShowActions: () -> Unit,
    onAddHost: () -> Unit,
    onEditHost: (Long) -> Unit
) {
    val hosts by viewModel.hosts.collectAsState()

    // Angezeigte Reihenfolge: beim Ziehen sofort geändert, gespeichert erst beim Loslassen.
    // Kommt eine neue Liste aus der Datenbank, wird sie übernommen.
    var shownHosts by remember(hosts) { mutableStateOf(hosts) }
    val listState = rememberLazyListState()
    val reorder = rememberReorderState(listState)

    Scaffold(
        topBar = {
            AppHeader(
                subtitle = stringResource(R.string.hosts_title),
                arrowLeft = true,
                arrowText = stringResource(R.string.hosts_arrow_actions),
                onArrowClick = onShowActions
            )
        },
        floatingActionButton = {
            AddButton(
                label = stringResource(R.string.add_host),
                onClick = onAddHost,
                description = stringResource(R.string.cd_add_host)
            )
        }
    ) { innerPadding ->
        if (shownHosts.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(stringResource(R.string.hosts_empty))
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                // oben etwas Luft unter dem Streifen, unten Platz für den Button
                contentPadding = PaddingValues(top = 6.dp, bottom = 88.dp)
            ) {
                items(shownHosts, key = { it.id }) { host ->
                    LabelCard(
                        label = host.label,
                        onClick = { onEditHost(host.id) },
                        onClickLabel = stringResource(R.string.cd_edit),
                        modifier = reorderItemModifier(reorder, host.id),
                        dragModifier = reorder.dragHandle(
                            key = host.id,
                            canMoveTo = { true },   // alle Hosts untereinander
                            onMove = { from, to ->
                                val list = shownHosts.toMutableList()
                                val fromIndex = list.indexOfFirst { it.id == from }
                                val toIndex = list.indexOfFirst { it.id == to }
                                if (fromIndex >= 0 && toIndex >= 0) {
                                    list.add(toIndex, list.removeAt(fromIndex))
                                    shownHosts = list
                                }
                            },
                            onDrop = { viewModel.reorderHosts(shownHosts.map { it.id }) },
                            // lange drücken und loslassen: bearbeiten, wie kurzes Antippen
                            onLongPressRelease = { onEditHost(host.id) }
                        ).editOnLongPress { onEditHost(host.id) }
                    )
                }
            }
        }
    }
}