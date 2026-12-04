package de.mymadworld.sshactions.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Systemsprache in den Android-Einstellungen geändert: Widgets neu zeichnen (nur, wenn es welche gibt).
 * Im Manifest angemeldet, damit es auch klappt, wenn die App vorher nicht lief
 * (LOCALE_CHANGED ist von den Einschränkungen für implizite Broadcasts ausgenommen).
 */
class LocaleChangedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_LOCALE_CHANGED) return
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                WidgetUpdater.onSystemLocaleChanged(app)
            } finally {
                pending.finish()
            }
        }
    }
}
