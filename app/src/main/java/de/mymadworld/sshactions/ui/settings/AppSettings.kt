package de.mymadworld.sshactions.ui.settings

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale
import de.mymadworld.sshactions.ui.theme.ColorProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Einstellungen der App, gespeichert in SharedPreferences "app".
 * Änderungen wirken sofort, weil die App den StateFlow beobachtet.
 */
object AppSettings {

    private const val KEY_COLOR_PROFILE = "color_profile"
    private const val KEY_LANGUAGE = "language"

    private val _colorProfile = MutableStateFlow(ColorProfile.DEFAULT)

    /** Gewähltes Farbprofil, Standard "Grau" (ColorProfile.DEFAULT). */
    val colorProfile: StateFlow<ColorProfile> = _colorProfile

    private val _language = MutableStateFlow(AppLanguage.SYSTEM)

    /**
     * Gewählte Sprache der App. Ab Android 13 verwaltet Android sie selbst (LocaleManager, auch in den
     * Android-Einstellungen der App änderbar); bis Android 12 setzt die App sie selbst (wrapLanguage).
     */
    val language: StateFlow<AppLanguage> = _language

    private fun prefs(context: Context) =
        context.getSharedPreferences("app", Context.MODE_PRIVATE)

    /** Liest die gespeicherten Einstellungen. Einmal beim Start aufrufen. */
    fun load(context: Context) {
        val saved = prefs(context).getString(KEY_COLOR_PROFILE, null)
        // Unbekannter Name (z. B. später entferntes Profil): Standard verwenden
        _colorProfile.value = ColorProfile.entries.firstOrNull { it.name == saved } ?: ColorProfile.DEFAULT

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Android führt die Sprache; sie kann auch in den Android-Einstellungen geändert worden sein
            val tags = context.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags()
            _language.value = AppLanguage.fromTags(tags)
            prefs(context).edit().putString(KEY_LANGUAGE, _language.value.code).apply()   // für die Sicherung
        } else {
            _language.value = AppLanguage.fromCode(prefs(context).getString(KEY_LANGUAGE, null)) ?: AppLanguage.SYSTEM
        }
    }

    /**
     * Alle Einstellungen als Schlüssel/Wert, für die Sicherung.
     * Neue Einstellung (z. B. Sprache): hier einen Eintrag ergänzen und beim Einlesen auswerten.
     */
    fun backupValues(): Map<String, String> = mapOf(
        KEY_COLOR_PROFILE to _colorProfile.value.name,
        KEY_LANGUAGE to _language.value.code
    )

    /** Einstellungen aus einer Sicherung übernehmen. Unbekannte oder ungültige Werte werden übergangen. */
    fun restore(context: Context, values: Map<String, String>) {
        values[KEY_COLOR_PROFILE]
            ?.let { name -> ColorProfile.entries.firstOrNull { it.name == name } }
            ?.let { setColorProfile(context, it) }
        AppLanguage.fromCode(values[KEY_LANGUAGE])
            ?.takeIf { it != _language.value }
            ?.let { setLanguage(context, it) }
    }

    fun setColorProfile(context: Context, profile: ColorProfile) {
        prefs(context).edit().putString(KEY_COLOR_PROFILE, profile.name).apply()
        _colorProfile.value = profile
    }

    /**
     * Sprache wählen. Ab Android 13 übernimmt Android die Umstellung (die Seite wird neu aufgebaut).
     * Bis Android 12 wird die Activity neu gestartet, damit wrapLanguage greift; Meldungen im
     * Hintergrund (Toasts) folgen dort beim nächsten Start der App.
     */
    fun setLanguage(context: Context, language: AppLanguage) {
        prefs(context).edit().putString(KEY_LANGUAGE, language.code).apply()
        _language.value = language
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.getSystemService(LocaleManager::class.java).applicationLocales =
                if (language.tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(language.tag)
        } else {
            (context as? Activity)?.recreate()
        }
    }

    /**
     * Nur bis Android 12: Kontext mit der gewählten Sprache (für attachBaseContext von Activity und
     * Application). Ab Android 13 und bei „Systemsprache“ unverändert.
     */
    fun wrapLanguage(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
        val language = AppLanguage.fromCode(prefs(base).getString(KEY_LANGUAGE, null)) ?: AppLanguage.SYSTEM
        if (language == AppLanguage.SYSTEM) return base
        val locale = Locale.forLanguageTag(language.tag)
        Locale.setDefault(locale)   // auch Datumsangaben in der gewählten Sprache
        val config = Configuration(base.resources.configuration)
        config.setLocales(LocaleList(locale))
        return base.createConfigurationContext(config)
    }
}
