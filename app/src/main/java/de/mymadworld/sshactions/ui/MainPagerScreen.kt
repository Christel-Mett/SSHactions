package de.mymadworld.sshactions.ui

import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch

/** Dauer des Hinein- und Hinausgleitens der Hosts-Seite in Millisekunden (wie SwipeBackPage). */
private const val SLIDE_MS = 250

/** Ab diesem Anteil der Breite gleitet die Seite beim Loslassen ganz hinüber (wie SwipeBackPage). */
private const val SWITCH_THRESHOLD = 0.25f

/**
 * Hauptseite: links die actions (Start), rechts die Hosts.
 * Erreichbar per Wischen oder über den Pfeil im Kopfbereich.
 * Die actions-Seite bleibt liegen, die Hosts-Seite gleitet von rechts darüber
 * (wie Einstellungen, Über und Lizenzen).
 * pagerState kommt von außen, damit MainActivity die Seite merken und zurücksetzen kann.
 */
@Composable
fun MainPagerScreen(
    pagerState: PagerState,
    actionsPage: @Composable (showHosts: () -> Unit) -> Unit,
    hostsPage: @Composable (showActions: () -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()

    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
        // Nachbarseite immer fertig aufgebaut halten, sonst ruckelt der Anfang der Bewegung
        beyondViewportPageCount = 1,
        // Nach dem Loslassen gleichmäßig in 250 ms ausgleiten statt federn, Schwelle 25 %
        flingBehavior = PagerDefaults.flingBehavior(
            state = pagerState,
            snapAnimationSpec = tween(SLIDE_MS),
            snapPositionalThreshold = SWITCH_THRESHOLD
        )
    ) { page ->
        when (page) {
            0 -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    // Gegenbewegung: Der Pager schiebt die Seite nach links, wir schieben sie
                    // um genau dieselbe Strecke zurück. Dadurch bleibt sie an ihrem Platz und
                    // die Hosts-Seite (vom Pager danach gezeichnet) gleitet darüber.
                    .graphicsLayer {
                        val offset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                        translationX = offset * size.width
                    }
            ) {
                actionsPage {
                    scope.launch { pagerState.animateScrollToPage(1, animationSpec = tween(SLIDE_MS)) }
                }
            }
            else -> hostsPage {
                scope.launch { pagerState.animateScrollToPage(0, animationSpec = tween(SLIDE_MS)) }
            }
        }
    }
}
