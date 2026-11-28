package de.mymadworld.sshactions.ui.about

/** Alle Internet-Adressen der Seite „Über“ an einer Stelle. */
object AppLinks {

    /**
     * GitHub-Repository der App. Wird erst öffentlich, wenn die App veröffentlicht wird;
     * bis dahin führt der Link für andere auf eine GitHub-Fehlerseite (gewollt).
     */
    const val REPO_URL = "https://github.com/Christel-Mett/SSHactions"

    /** Fehler melden und Vorschläge (GitHub-Issues), abgeleitet aus REPO_URL. */
    const val ISSUES_URL = "$REPO_URL/issues"

    /** Kontakt per E-Mail. */
    const val CONTACT_EMAIL = "christel-mett@tutamail.com"

    /** Lizenztext der GPL 3. */
    const val LICENSE_URL = "https://www.gnu.org/licenses/gpl-3.0.html"
}
