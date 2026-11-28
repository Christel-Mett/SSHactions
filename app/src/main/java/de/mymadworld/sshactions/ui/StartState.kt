package de.mymadworld.sshactions.ui

import android.content.Context
import android.os.SystemClock

/**
 * Merkt sich beim Verlassen der App den Zustand der Hauptseite für eine Minute:
 * welche Seite (actions/Hosts), welche Gruppe aufgeklappt ist und die Scrollposition.
 * Gespeichert in SharedPreferences "app", damit es auch übersteht, wenn Android die App beendet.
 */
object StartState {

    /** So lange gilt der gemerkte Zustand. */
    private const val MAX_AGE_MS = 60_000L

    private const val KEY_SAVED_AT = "start_saved_at"
    private const val KEY_PAGE = "start_page"
    private const val KEY_GROUP = "start_group"
    private const val KEY_INDEX = "start_index"
    private const val KEY_OFFSET = "start_offset"
    private const val NO_GROUP = -1L

    data class Saved(
        val page: Int,
        val expandedGroupId: Long?,
        val scrollIndex: Int,
        val scrollOffset: Int
    )

    private fun prefs(context: Context) =
        context.getSharedPreferences("app", Context.MODE_PRIVATE)

    fun save(context: Context, state: Saved) {
        prefs(context).edit()
            // Zeit seit dem Einschalten des Handys: unabhängig von Uhrzeit-Umstellungen
            .putLong(KEY_SAVED_AT, SystemClock.elapsedRealtime())
            .putInt(KEY_PAGE, state.page)
            .putLong(KEY_GROUP, state.expandedGroupId ?: NO_GROUP)
            .putInt(KEY_INDEX, state.scrollIndex)
            .putInt(KEY_OFFSET, state.scrollOffset)
            .apply()
    }

    /** true, wenn der Zustand vor höchstens einer Minute gemerkt wurde. */
    fun isFresh(context: Context): Boolean {
        val savedAt = prefs(context).getLong(KEY_SAVED_AT, -1L)
        if (savedAt < 0) return false
        // Nach einem Neustart des Handys ist die Differenz negativ: dann nicht mehr gültig.
        return SystemClock.elapsedRealtime() - savedAt in 0..MAX_AGE_MS
    }

    /** Der gemerkte Zustand, oder null, wenn keiner da oder er älter als eine Minute ist. */
    fun loadIfFresh(context: Context): Saved? {
        if (!isFresh(context)) return null
        val p = prefs(context)
        return Saved(
            page = p.getInt(KEY_PAGE, 0),
            expandedGroupId = p.getLong(KEY_GROUP, NO_GROUP).takeIf { it != NO_GROUP },
            scrollIndex = p.getInt(KEY_INDEX, 0),
            scrollOffset = p.getInt(KEY_OFFSET, 0)
        )
    }
}
