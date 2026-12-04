package de.mymadworld.sshactions.widget

import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

/** Anmeldung des Widgets bei Android (im Manifest eingetragen). */
class ActionWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ActionWidget()
}
