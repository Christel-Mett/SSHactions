package de.mymadworld.sshactions.ui

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs

/** Ab diesem Abstand zum oberen/unteren Rand scrollt die Liste beim Ziehen mit. */
private val EDGE_ZONE = 72.dp

/** Höchste Scrollgeschwindigkeit am Rand, je Bild (ca. 60 Bilder pro Sekunde). */
private val MAX_SCROLL_PER_FRAME = 14.dp

/**
 * Umsortieren einer LazyColumn per langem Drücken und Ziehen.
 *
 * Ablauf: Lange drücken nimmt die Karte auf (kurze Vibration). Wird sie danach gezogen,
 * folgt sie dem Finger, und sobald ihre Mitte über einer erlaubten Nachbarkarte liegt,
 * werden beide getauscht (onMove ändert die angezeigte Liste sofort). Gespeichert wird
 * erst beim Loslassen (onDrop). Loslassen ohne Ziehen ruft onLongPressRelease auf
 * (z. B. Bearbeiten öffnen).
 *
 * Zusätzlich kann es Ablageziele geben (isDropTarget, z. B. Gruppenkarten): Liegt die Mitte
 * der gezogenen Karte über einem solchen Ziel, wird nicht getauscht, sondern das Ziel in
 * hoverKey gemeldet; Loslassen dort ruft onDropOnTarget auf.
 *
 * Die Karten werden über ihren key in der LazyColumn erkannt.
 */
class ReorderState internal constructor(val listState: LazyListState) {

    /** key der gerade gezogenen Karte, null = es wird nichts gezogen. */
    var draggingKey by mutableStateOf<Any?>(null)
        private set

    /** Lage der Karte beim Aufnehmen und bisher gezogene Strecke (Pixel). */
    private var initialOffset = 0
    private var draggedDelta by mutableFloatStateOf(0f)

    /** Gesamte Fingerbewegung; erst ab der Berührungsschwelle gilt es als Ziehen. */
    private var movedDistance = 0f
    private var touchSlop = 0f

    /** Ablageziel, über dem die gezogene Karte gerade liegt (key), sonst null. */
    var hoverKey by mutableStateOf<Any?>(null)
        private set

    private var canMoveTo: (Any) -> Boolean = { false }
    private var isDropTarget: (Any) -> Boolean = { false }
    private var onMove: (Any, Any) -> Unit = { _, _ -> }
    private var onMoveStart: () -> Unit = {}

    /** true, sobald der Finger nach dem Aufnehmen spürbar bewegt wurde. */
    val hasMoved: Boolean get() = movedDistance > touchSlop

    private val draggingItem: LazyListItemInfo?
        get() = draggingKey?.let { key ->
            listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }
        }

    /** Verschiebung der gezogenen Karte gegenüber ihrem Platz in der Liste (Pixel). */
    fun offsetOf(key: Any): Float {
        if (key != draggingKey) return 0f
        val item = draggingItem ?: return 0f
        return initialOffset + draggedDelta - item.offset
    }

    internal fun start(
        key: Any,
        slop: Float,
        canMoveTo: (Any) -> Boolean,
        isDropTarget: (Any) -> Boolean,
        onMove: (Any, Any) -> Unit,
        onMoveStart: () -> Unit
    ) {
        val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key } ?: return
        draggingKey = key
        initialOffset = item.offset
        draggedDelta = 0f
        movedDistance = 0f
        touchSlop = slop
        this.canMoveTo = canMoveTo
        this.isDropTarget = isDropTarget
        hoverKey = null
        this.onMove = onMove
        this.onMoveStart = onMoveStart
    }

    internal fun drag(dy: Float) {
        if (draggingKey == null) return
        val wasMoving = hasMoved
        draggedDelta += dy
        movedDistance += abs(dy)
        if (hasMoved && !wasMoving) onMoveStart()
        if (hasMoved) swapIfNeeded()
    }

    /** Ergebnis beim Loslassen. */
    internal sealed interface DragResult {
        /** Nicht gezogen, nur lange gedrückt. */
        data object NotMoved : DragResult
        /** Verschoben (Reihenfolge speichern). */
        data object Moved : DragResult
        /** Auf einem Ablageziel losgelassen. */
        data class Dropped(val targetKey: Any) : DragResult
    }

    /** Beendet das Ziehen und sagt, was passiert ist. */
    internal fun end(): DragResult {
        val target = hoverKey
        val result = when {
            draggingKey == null || !hasMoved -> DragResult.NotMoved
            target != null -> DragResult.Dropped(target)
            else -> DragResult.Moved
        }
        draggingKey = null
        hoverKey = null
        draggedDelta = 0f
        movedDistance = 0f
        return result
    }

    /**
     * Liegt die Mitte der gezogenen Karte über einem Ablageziel, wird es in hoverKey gemeldet.
     * Sonst wird mit der Nachbarkarte getauscht, über der die Mitte gerade liegt.
     */
    internal fun swapIfNeeded() {
        val key = draggingKey ?: return
        val item = draggingItem ?: return
        val top = item.offset + offsetOf(key)
        val middle = top + item.size / 2f

        val dropTarget = listState.layoutInfo.visibleItemsInfo.firstOrNull {
            it.key != key && middle >= it.offset && middle <= it.offset + it.size && isDropTarget(it.key)
        }
        hoverKey = dropTarget?.key
        if (dropTarget != null) return

        val target = listState.layoutInfo.visibleItemsInfo.firstOrNull {
            it.key != key && middle >= it.offset && middle <= it.offset + it.size && canMoveTo(it.key)
        } ?: return

        // Steht eine der beiden Karten ganz oben, würde die Liste sonst mit ihr mitspringen
        if (item.index == listState.firstVisibleItemIndex || target.index == listState.firstVisibleItemIndex) {
            listState.requestScrollToItem(
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset
            )
        }
        onMove(key, target.key)
    }

    /** Scrollstrecke für dieses Bild, wenn die Karte nahe am oberen oder unteren Rand ist. */
    internal fun edgeScroll(edgeZone: Float, maxSpeed: Float): Float {
        val key = draggingKey ?: return 0f
        if (!hasMoved) return 0f
        val item = draggingItem ?: return 0f
        val top = item.offset + offsetOf(key)
        val bottom = top + item.size
        // Sichtbarer Bereich der Liste (einschließlich des Innenabstands oben und unten)
        val info = listState.layoutInfo
        val viewTop = info.viewportStartOffset
        val viewBottom = info.viewportEndOffset
        val wanted = when {
            bottom > viewBottom - edgeZone ->
                maxSpeed * ((bottom - (viewBottom - edgeZone)) / edgeZone).coerceIn(0f, 1f)
            top < viewTop + edgeZone ->
                -maxSpeed * (((viewTop + edgeZone) - top) / edgeZone).coerceIn(0f, 1f)
            else -> 0f
        }
        // Nur so weit scrollen, dass der Platz der Karte in der Liste sichtbar bleibt.
        // Sonst räumt die Liste die Karte weg und das Ziehen bricht ab.
        return when {
            wanted > 0f -> wanted.coerceAtMost((item.offset - viewTop).toFloat().coerceAtLeast(0f))
            wanted < 0f -> wanted.coerceAtLeast(
                (item.offset + item.size - viewBottom).toFloat().coerceAtMost(0f)
            )
            else -> 0f
        }
    }
}

/** Legt den Zustand an und sorgt fürs Mitscrollen am Rand, solange gezogen wird. */
@Composable
fun rememberReorderState(listState: LazyListState): ReorderState {
    val state = remember(listState) { ReorderState(listState) }
    val density = LocalDensity.current
    val edgeZone = with(density) { EDGE_ZONE.toPx() }
    val maxSpeed = with(density) { MAX_SCROLL_PER_FRAME.toPx() }

    LaunchedEffect(state) {
        snapshotFlow { state.draggingKey != null }.collectLatest { dragging ->
            while (dragging) {
                val amount = state.edgeScroll(edgeZone, maxSpeed)
                if (amount != 0f) {
                    listState.scrollBy(amount)
                    state.swapIfNeeded()
                }
                withFrameNanos { }
            }
        }
    }
    return state
}

/**
 * Für die äußere Hülle eines Listeneintrags: Die gezogene Karte liegt obenauf, folgt dem Finger
 * und ist leicht vergrößert; alle anderen rücken weich an ihren neuen Platz.
 */
@Composable
fun LazyItemScope.reorderItemModifier(state: ReorderState, key: Any): Modifier =
    if (state.draggingKey == key) {
        Modifier
            .zIndex(1f)
            .graphicsLayer {
                translationY = state.offsetOf(key)
                // Über einem Ablageziel kleiner und durchscheinend, damit dessen Rahmen sichtbar ist
                val overTarget = state.hoverKey != null
                scaleX = if (overTarget) 0.92f else 1.03f
                scaleY = scaleX
                alpha = if (overTarget) 0.6f else 1f
            }
    } else {
        Modifier.animateItem()
    }

/**
 * Gesten-Erkennung für die Karte selbst. Muss in der Karte NACH clickable stehen, damit
 * das Loslassen nach langem Drücken nicht zusätzlich als normales Antippen zählt.
 *
 * canMoveTo: mit welchen anderen Karten (key) getauscht werden darf
 * onMove: zwei Karten in der angezeigten Liste tauschen (von, nach)
 * onDrop: Ziehen beendet, neue Reihenfolge speichern
 * onLongPressRelease: lange gedrückt und ohne Ziehen losgelassen
 * onMoveStart: einmal, sobald nach dem Aufnehmen wirklich gezogen wird
 * isDropTarget: welche Karten (key) Ablageziele sind, z. B. Gruppenkarten
 * onDropOnTarget: auf einem Ablageziel losgelassen (key des Ziels)
 */
@Composable
fun ReorderState.dragHandle(
    key: Any,
    canMoveTo: (Any) -> Boolean,
    onMove: (Any, Any) -> Unit,
    onDrop: () -> Unit,
    onLongPressRelease: () -> Unit,
    onMoveStart: () -> Unit = {},
    isDropTarget: (Any) -> Boolean = { false },
    onDropOnTarget: (Any) -> Unit = {}
): Modifier {
    val haptic = LocalHapticFeedback.current
    val currentCanMoveTo by rememberUpdatedState(canMoveTo)
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnDrop by rememberUpdatedState(onDrop)
    val currentOnRelease by rememberUpdatedState(onLongPressRelease)
    val currentOnMoveStart by rememberUpdatedState(onMoveStart)
    val currentIsDropTarget by rememberUpdatedState(isDropTarget)
    val currentOnDropOnTarget by rememberUpdatedState(onDropOnTarget)

    return Modifier.pointerInput(this, key) {
        detectDragGesturesAfterLongPress(
            onDragStart = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                start(
                    key = key,
                    slop = viewConfiguration.touchSlop,
                    canMoveTo = { currentCanMoveTo(it) },
                    isDropTarget = { currentIsDropTarget(it) },
                    onMove = { from, to -> currentOnMove(from, to) },
                    onMoveStart = { currentOnMoveStart() }
                )
            },
            onDrag = { change, amount ->
                change.consume()
                drag(amount.y)
            },
            onDragEnd = {
                when (val result = end()) {
                    ReorderState.DragResult.NotMoved -> currentOnRelease()
                    ReorderState.DragResult.Moved -> currentOnDrop()
                    is ReorderState.DragResult.Dropped -> currentOnDropOnTarget(result.targetKey)
                }
            },
            onDragCancel = {
                // Abgebrochen (z. B. vom System): bereits Verschobenes trotzdem speichern,
                // aber nichts in eine Gruppe ablegen
                if (end() != ReorderState.DragResult.NotMoved) currentOnDrop()
            }
        )
    }
}
