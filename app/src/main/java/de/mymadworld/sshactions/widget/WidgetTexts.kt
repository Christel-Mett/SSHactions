package de.mymadworld.sshactions.widget

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import de.mymadworld.sshactions.ui.settings.AppLanguage
import de.mymadworld.sshactions.ui.settings.AppSettings

/**
 * Texte für Widgets und ihre Toasts in der gewählten Sprache. Der Kontext des Prozesses behält sonst
 * die Sprache, mit der er gestartet wurde.
 */
object WidgetTexts {

    /** Kontext mit der aktuell in der App gewählten Sprache. */
    fun context(context: Context): Context = context(context, AppSettings.language.value)

    /**
     * Kontext mit der Sprache language; „Systemsprache“ = Sprache der Android-Einstellungen,
     * jedes Mal frisch gelesen (nicht Locale.getDefault(), das im Prozess zwischengespeichert ist).
     */
    fun context(context: Context, language: AppLanguage): Context {
        val locales = if (language.tag.isEmpty()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                // Direkt vom System, unabhängig vom Zustand dieses Prozesses
                context.getSystemService(LocaleManager::class.java).systemLocales
            } else {
                Resources.getSystem().configuration.locales
            }
        } else {
            LocaleList.forLanguageTags(language.tag)
        }
        val config = Configuration(context.resources.configuration).apply { setLocales(locales) }
        return context.createConfigurationContext(config)
    }
}
