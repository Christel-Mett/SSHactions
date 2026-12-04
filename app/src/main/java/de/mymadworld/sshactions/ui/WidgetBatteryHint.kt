package de.mymadworld.sshactions.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import de.mymadworld.sshactions.R
import de.mymadworld.sshactions.ui.theme.AppTheme
import de.mymadworld.sshactions.widget.ActionWidget
import de.mymadworld.sshactions.widget.WidgetRun

/**
 * Hinweis mit Knopf zur App-Info, wenn die Akku-Einstellung die Widgets blockiert („Eingeschränkt“
 * bzw. niedrige Standby-Gruppe). Nur sichtbar, wenn es Widgets gibt. Geprüft bei jeder Rückkehr in
 * die App (ON_RESUME), z. B. nach dem Ändern der Einstellung. Kein Antrag „von Akku-Optimierung ausnehmen“.
 */
@Composable
fun WidgetBatteryHint() {
    val context = LocalContext.current
    var show by remember { mutableStateOf(false) }

    var resumeCount by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeCount++
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(resumeCount) {
        show = WidgetRun.isBatteryRestricted(context) &&
                runCatching {
                    GlanceAppWidgetManager(context).getGlanceIds(ActionWidget::class.java).isNotEmpty()
                }.getOrDefault(false)
    }

    if (!show) return

    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .border(width = 2.dp, color = AppTheme.colors.error, shape = shape)
            .background(AppTheme.colors.surface, shape = shape)
            .padding(12.dp)
    ) {
        Text(
            text = stringResource(R.string.widget_battery_hint_title),
            color = AppTheme.colors.error,
            fontSize = 18.sp
        )
        Text(
            text = stringResource(R.string.widget_battery_hint_text),
            color = AppTheme.colors.textDark,
            modifier = Modifier.padding(vertical = 6.dp)
        )
        OutlinedButton(
            onClick = {
                // Es gibt keine öffentliche Adresse direkt zur Akku-Seite der App, daher die App-Info
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                )
                try {
                    context.startActivity(intent)
                } catch (_: ActivityNotFoundException) {
                    // Sehr ungewöhnlich; dann bleibt der Text als Anleitung
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.widget_battery_hint_button))
        }
    }
}
