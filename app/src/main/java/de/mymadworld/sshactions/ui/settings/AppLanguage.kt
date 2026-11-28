package de.mymadworld.sshactions.ui.settings

import androidx.annotation.StringRes
import de.mymadworld.sshactions.R

/**
 * Sprache der App. code wird in den Einstellungen und in der Sicherung gespeichert
 * (daher nie ändern), tag ist der Sprach-Code für Android ("" = Sprache des Systems).
 */
enum class AppLanguage(val code: String, val tag: String, @StringRes val label: Int) {
    SYSTEM("system", "", R.string.language_system),
    GERMAN("de", "de", R.string.language_de),
    ENGLISH("en", "en", R.string.language_en);

    companion object {
        fun fromCode(code: String?): AppLanguage? = entries.firstOrNull { it.code == code }

        /** Aus den Sprach-Codes von Android, z. B. "de-DE" → Deutsch; leer → Systemsprache. */
        fun fromTags(tags: String): AppLanguage {
            val first = tags.split(',').firstOrNull()?.trim().orEmpty()
            return entries.firstOrNull { it.tag.isNotEmpty() && first.startsWith(it.tag) } ?: SYSTEM
        }
    }
}
