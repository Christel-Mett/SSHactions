package de.mymadworld.sshactions.ui.hosts

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.mymadworld.sshactions.data.HostRepository
import de.mymadworld.sshactions.data.db.AppDatabase
import de.mymadworld.sshactions.data.model.Host
import de.mymadworld.sshactions.data.model.HostSummary
import de.mymadworld.sshactions.ssh.KeyTransfer
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HostViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = AppDatabase.getInstance(application).let { db ->
        HostRepository(db.hostDao(), db.actionDao())
    }

    /** Die aktuelle Hostliste für die Anzeige. */
    val hosts: StateFlow<List<HostSummary>> =
        repository.observeHosts().stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    /** Lädt einen Host fürs Bearbeiten-Formular. */
    suspend fun loadHost(id: Long): Host? = repository.getHost(id)

    /**
     * true, solange das Host-Formular selbst eine andere App geöffnet hat (Teilen, Dateidialog).
     * Dann schließt das Formular beim Verlassen der App nicht (sonst gingen Eingaben verloren).
     */
    var keepFormOpenOnStop = false

    /** Speichert den Host und ruft danach onDone auf. */
    fun saveHost(host: Host, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.saveHost(host)
            onDone()
        }
    }

    /** Speichert, ohne das Formular zu schließen (z. B. vor dem Übertragen des Schlüssels). Liefert die id. */
    suspend fun saveHostAndStay(host: Host): Long = repository.saveHost(host)

    /** Schlüssel auf den Host übertragen und die Anmeldung damit testen (siehe KeyTransfer). */
    suspend fun transferKey(hostId: Long): KeyTransfer.Result =
        KeyTransfer.transfer(getApplication(), hostId)

    /** Anzahl der Actions dieses Hosts, für die Rückfrage beim Löschen. */
    suspend fun countActions(hostId: Long): Int = repository.countActions(hostId)

    /** Löscht den Host und ruft danach onDone auf. */
    fun deleteHost(id: Long, deleteActions: Boolean, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.deleteHost(id, deleteActions)
            onDone()
        }
    }

    /** Speichert die Reihenfolge der Hosts nach dem Ziehen: ids von oben nach unten. */
    fun reorderHosts(ids: List<Long>) {
        viewModelScope.launch { repository.reorderHosts(ids) }
    }

    /** Vergisst den gemerkten Schlüssel des Servers und ruft danach onDone auf. */
    fun forgetHostKey(id: Long, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.forgetHostKey(id)
            onDone()
        }
    }
}