package de.mymadworld.sshactions.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext

/**
 * Schützt die aktuelle Seite: keine Screenshots, keine Bildschirmaufnahme,
 * kein Vorschaubild in der App-Übersicht. Einfach am Anfang der Seite aufrufen.
 * Das Flag wird beim Öffnen gesetzt und beim Verlassen wieder entfernt.
 *
 * Genutzt nur für Host anlegen/bearbeiten, denn nur dort stehen Zugangsdaten.
 * Nicht für den direkten Wechsel zwischen zwei geschützten Seiten gedacht:
 * Die alte Seite würde beim Schließen den Schutz der neuen wieder entfernen.
 */
@Composable
fun SecureScreen() {
    val activity = LocalContext.current.findActivity() ?: return
    DisposableEffect(activity) {
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}

// Der Compose-Kontext kann eine Hülle um die Activity sein, daher nach innen suchen.
private fun Context.findActivity(): Activity? {
    var context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}
