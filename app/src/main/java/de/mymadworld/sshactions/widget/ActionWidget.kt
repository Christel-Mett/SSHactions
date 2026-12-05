package de.mymadworld.sshactions.widget

import android.content.Context
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionSendBroadcast
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import de.mymadworld.sshactions.R
import de.mymadworld.sshactions.data.db.AppDatabase
import de.mymadworld.sshactions.ui.settings.AppSettings
import de.mymadworld.sshactions.ui.theme.AppColors
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** Was das Widget über seine action weiß. Bewusst ohne Befehl. */
private sealed interface WidgetData {
    /** Noch nicht aus der Datenbank gelesen. */
    data object Loading : WidgetData

    /** action gibt es nicht (mehr). */
    data object Missing : WidgetData

    /** Das Widget kennt seine action nicht (Launcher hat sie nicht eindeutig gemeldet). */
    data object Unassigned : WidgetData

    data class Found(
        val id: Long,
        val uuid: String,
        val label: String,
        val hasHost: Boolean,
        val locked: Boolean
    ) : WidgetData
}

/**
 * Homescreen-Widget für eine einzelne action. Gespeichert wird je Widget nur die feste
 * Kennung (uuid) der action, nie die Datenbank-id. Alles andere wird beim Zeichnen frisch gelesen.
 * Neu gezeichnet wird nur bei Änderungen (WidgetUpdater), nie regelmäßig.
 *
 * Über das Widget öffnet sich nie ein Formular: Antippen führt nur aus; bei
 * „action wurde gelöscht“ passiert beim Antippen nichts.
 */
class ActionWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    // Eine feste Darstellung; die Breite passt sich an (Text wird bei Bedarf gekürzt)
    override val sizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Die App läuft evtl. gar nicht: Einstellungen (Farbprofil) selbst laden
        AppSettings.load(context)
        val dao = AppDatabase.getInstance(context).actionDao()

        provideContent {
            val uuid = currentState(KEY_ACTION_UUID)
            // Room meldet jede Änderung der action, solange das Widget gezeichnet wird
            val data by remember(uuid) {
                if (uuid == null) {
                    flowOf<WidgetData>(WidgetData.Unassigned)
                } else {
                    dao.observeByUuid(uuid).map { entity ->
                        if (entity == null) {
                            WidgetData.Missing
                        } else {
                            WidgetData.Found(entity.id, entity.uuid, entity.label, hasHost = entity.hostId != null, locked = entity.locked)
                        }
                    }
                }
            }.collectAsState(initial = WidgetData.Loading)
            val profile by AppSettings.colorProfile.collectAsState()
            // Texte ausdrücklich in der in der App gewählten Sprache (der Kontext von Glance
            // behält sonst die Sprache, mit der der Prozess gestartet wurde)
            val language by AppSettings.language.collectAsState()
            // Wechsel der Systemsprache (LocaleChangedReceiver): Kontext neu bauen
            val systemLocaleChanges by WidgetUpdater.systemLocaleChanges.collectAsState()
            val texts = remember(language, systemLocaleChanges) { WidgetTexts.context(context, language) }

            // Läuft / OK / Fehler, wie die Hinweiszeile der Karte (Ergebnis 3 s)
            val runStates by WidgetStatus.states.collectAsState()
            val runState = (data as? WidgetData.Found)?.let { runStates[it.id] }

            WidgetContent(context, data, runState, profile.colors, texts)
        }
    }

    companion object {
        /** Schlüssel im Zustand des Widgets: uuid der action. */
        val KEY_ACTION_UUID = stringPreferencesKey("action_uuid")
    }
}

@Composable
private fun WidgetContent(
    context: Context,
    data: WidgetData,
    runState: WidgetRunState?,
    colors: AppColors,
    texts: Context
) {
    // Gelöscht oder nicht zugeordnet: ausgegraut, Antippen tut nichts
    val missing = data is WidgetData.Missing || data is WidgetData.Unassigned

    // Name und Hinweiszeile mit Farbe, wie auf der ActionCard
    val name: String
    val note: Pair<String, Color>
    when (data) {
        WidgetData.Loading -> {
            name = ""
            note = "" to colors.textMuted
        }
        WidgetData.Missing -> {
            name = texts.getString(R.string.widget_action_deleted)
            note = "" to colors.disabled
        }
        WidgetData.Unassigned -> {
            name = texts.getString(R.string.widget_unassigned)
            note = texts.getString(R.string.widget_unassigned_hint) to colors.textMuted
        }
        is WidgetData.Found -> {
            name = data.label
            note = when {
                // Text kommt vom Chronometer (unten), hier nur die Farbe
                runState is WidgetRunState.Running -> "" to colors.textMuted
                runState == WidgetRunState.Success -> texts.getString(R.string.status_ok) to colors.success
                runState is WidgetRunState.Failed ->
                    texts.getString(R.string.status_failed, runState.reason) to colors.error
                runState is WidgetRunState.Notice -> runState.text to colors.textDark
                !data.hasHost -> texts.getString(R.string.status_no_host) to colors.error
                data.locked -> texts.getString(R.string.status_locked) to colors.textMuted
                else -> "" to colors.textMuted
            }
        }
    }

    // Gelöschte action: ausgegraut (Rahmen, Knopf, Text)
    val frameColor = if (missing) colors.disabled else colors.frame
    val nameColor = if (missing) colors.disabled else colors.textDark

    var outer = GlanceModifier
        .fillMaxSize()
        .background(
            imageProvider = ImageProvider(R.drawable.widget_frame),
            colorFilter = ColorFilter.tint(ColorProvider(frameColor))
        )
        .padding(6.dp)
    // Antippen führt nur aus (nie ein Formular). Gesperrt: erst Entsperren (durchsichtige
    // UnlockActivity), bei jedem Antippen. Gelöscht oder ohne Host: kein Antippen, es passiert nichts.
    if (data is WidgetData.Found && data.hasHost) {
        outer = outer.clickable(
            if (data.locked) {
                actionStartActivity(UnlockActivity.intent(context, data.uuid))
            } else {
                actionSendBroadcast(WidgetRun.tapIntent(context, data.uuid))
            }
        )
    }

    Box(modifier = outer) {
        Row(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(
                    imageProvider = ImageProvider(R.drawable.widget_surface),
                    colorFilter = ColorFilter.tint(ColorProvider(colors.surface))
                )
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                provider = ImageProvider(R.drawable.gruener_button),
                contentDescription = null,
                modifier = GlanceModifier.size(40.dp),
                colorFilter = if (missing) ColorFilter.tint(ColorProvider(colors.disabled)) else null
            )
            Spacer(modifier = GlanceModifier.width(10.dp))
            // Volle Restbreite: Der Zähler wird länger, sobald er läuft, und darf nicht abgeschnitten werden
            Column(
                modifier = GlanceModifier.defaultWeight(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = name,
                    maxLines = 1,
                    style = TextStyle(color = ColorProvider(nameColor), fontSize = 18.sp)
                )
                if (runState is WidgetRunState.Running) {
                    // „Läuft … 0:05“: zählt im Launcher selbst, ohne Neuzeichnen jede Sekunde
                    val format = texts.getString(R.string.action_running)
                    val color = note.second.toArgb()
                    val chronometer = remember(runState.startedAt, format, color) {
                        RemoteViews(context.packageName, R.layout.widget_chronometer).apply {
                            setChronometer(R.id.widget_chronometer, runState.startedAt, format, true)
                            setTextColor(R.id.widget_chronometer, color)
                        }
                    }
                    AndroidRemoteViews(chronometer, modifier = GlanceModifier.fillMaxWidth())
                } else {
                    // Auch leer eine Zeile hoch, damit nichts springt
                    Text(
                        text = note.first.ifEmpty { " " },
                        maxLines = 1,
                        style = TextStyle(color = ColorProvider(note.second), fontSize = 13.sp)
                    )
                }
            }

            // Rotes X (Abbrechen) rechts, wie auf der Karte in der App: nur während „Läuft …“.
            // Während das Ergebnis 3 s steht, bleibt die Fläche unsichtbar ohne Wirkung, damit ein
            // schneller zweiter Tipp aufs X die action nicht neu startet. Das X startet nie etwas.
            if (data is WidgetData.Found && runState != null) {
                Box(
                    modifier = GlanceModifier
                        .size(48.dp)
                        .clickable(actionSendBroadcast(WidgetRun.cancelIntent(context, data.uuid))),
                    contentAlignment = Alignment.Center
                ) {
                    if (runState is WidgetRunState.Running) {
                        Image(
                            provider = ImageProvider(R.drawable.widget_cancel),
                            contentDescription = texts.getString(R.string.action_cancel_description),
                            modifier = GlanceModifier.size(22.dp),
                            colorFilter = ColorFilter.tint(ColorProvider(colors.error))
                        )
                    }
                }
            }
        }
    }
}
