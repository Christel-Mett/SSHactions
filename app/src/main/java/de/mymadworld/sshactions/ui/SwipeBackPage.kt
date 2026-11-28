package de.mymadworld.sshactions.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch

/** Dauer des Hinein- und Hinausgleitens in Millisekunden. */
private const val SLIDE_MS = 250

/** Ab diesem Anteil der Breite gleitet die Seite beim Loslassen ganz hinaus. */
private const val BACK_THRESHOLD = 0.25f

/**
 * Seite, die von rechts hereingleitet und sich mit dem Finger nach rechts wegschieben lässt.
 * Darunter liegt background (die Seite, zu der man zurückkommt).
 * content bekommt animateBack: damit gleitet die Seite hinaus und danach wird onBack aufgerufen.
 */
@Composable
fun SwipeBackPage(
    onBack: () -> Unit,
    background: @Composable () -> Unit,
    content: @Composable (animateBack: () -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()
    val currentOnBack by rememberUpdatedState(onBack)

    // Nur beim ersten Öffnen hereingleiten, nicht nach dem Drehen oder Rückkehr aus einem Formular
    var entered by rememberSaveable { mutableStateOf(false) }

    // 0 = Seite liegt ganz vorn, 1 = Seite ganz nach rechts hinausgeschoben
    val progress = remember { Animatable(if (entered) 0f else 1f) }

    // Verhindert, dass das Hinausgleiten doppelt ausgelöst wird
    var leaving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!entered) {
            progress.animateTo(0f, tween(SLIDE_MS))
            entered = true
        }
    }

    val animateBack: () -> Unit = {
        if (!leaving) {
            leaving = true
            scope.launch {
                progress.animateTo(1f, tween(SLIDE_MS))
                currentOnBack()
            }
        }
    }

    // Zurück-Taste von Android: ebenfalls hinausgleiten
    BackHandler(enabled = !leaving) { animateBack() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            // Die Wischerkennung sitzt auf der festen äußeren Fläche,
            // nicht auf der verschobenen Seite, sonst "wandert" der Finger mit.
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (progress.value > BACK_THRESHOLD) {
                            animateBack()
                        } else {
                            scope.launch { progress.animateTo(0f, tween(SLIDE_MS)) }
                        }
                    },
                    onDragCancel = {
                        scope.launch { progress.animateTo(0f, tween(SLIDE_MS)) }
                    },
                    onHorizontalDrag = { change, amount ->
                        change.consume()
                        if (!leaving) {
                            val next = (progress.value + amount / size.width).coerceIn(0f, 1f)
                            scope.launch { progress.snapTo(next) }
                        }
                    }
                )
            }
    ) {
        // Darunter: die Seite, zu der man zurückkommt
        background()

        // Darüber: die eigentliche Seite, um progress nach rechts verschoben
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { translationX = progress.value * size.width }
                // Fängt Berührungen ab, damit nichts zur Seite darunter durchgreift
                // (z. B. eine action ausführen). Wischen bleibt möglich, weil nichts verbraucht wird.
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent()
                    }
                }
        ) {
            content(animateBack)
        }
    }
}