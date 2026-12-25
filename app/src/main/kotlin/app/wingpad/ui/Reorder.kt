package app.wingpad.ui

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.zIndex

private data class Slot(val key: Any, val bounds: Rect)

/**
 * Lets the player drag items of a grid to a new place after a long press.
 *
 * The grid must have no content padding at the start or top, because positions of the finger and of
 * the items are compared directly.
 */
class Reorder private constructor(
    private val grid: ScrollableState,
    private val slots: () -> List<Slot>,
    private val height: () -> Int,
    private val keepScroll: () -> Unit,
) {
    constructor(state: LazyGridState) : this(
        state,
        { state.layoutInfo.visibleItemsInfo.map { Slot(it.key, Rect(it.offset.toOffset(), it.size.toSize())) } },
        { state.layoutInfo.viewportSize.height },
        { state.requestScrollToItem(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset) },
    )

    constructor(state: LazyStaggeredGridState) : this(
        state,
        { state.layoutInfo.visibleItemsInfo.map { Slot(it.key, Rect(it.offset.toOffset(), it.size.toSize())) } },
        { state.layoutInfo.viewportSize.height },
        { state.requestScrollToItem(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset) },
    )

    /** The item under the finger, or null. */
    var dragged by mutableStateOf<Any?>(null)
        private set
    private var finger by mutableStateOf(Offset.Zero)
    private var grip = Offset.Zero

    /** The item last swapped with. Items differ in size, so without this two of them could swap forever. */
    private var passed: Any? = null

    /** The item the finger rests on, and since when. */
    private var hovered: Any? = null
    private var hoveredSince = 0L

    private fun slotAt(position: Offset): Slot? = slots().find { it.bounds.contains(position) }

    fun start(at: Offset, movable: (Any) -> Boolean): Boolean {
        val slot = slotAt(at)?.takeIf { movable(it.key) } ?: return false
        finger = at
        grip = at - slot.bounds.topLeft
        passed = null
        dragged = slot.key
        return true
    }

    fun drag(by: Offset) {
        finger += by
    }

    /** Ends the drag. An item under the finger still gives way, even if the finger came there just now. */
    fun stop(movable: (Any) -> Boolean, onMove: (Any, Any) -> Unit) {
        val key = dragged ?: return
        target(key, movable)?.let { onMove(key, it) }
        dragged = null
    }

    private fun target(key: Any, movable: (Any) -> Boolean): Any? {
        val under = slotAt(finger)?.key
        if (under == null || under == key) passed = null
        return under?.takeIf { it != key && it != passed && movable(it) }
    }

    /** How far the dragged item has to be drawn from its place to stay under the finger. */
    fun shift(): Offset {
        val slot = slots().find { it.key == dragged } ?: return Offset.Zero
        return finger - grip - slot.bounds.topLeft
    }

    /**
     * Runs during a drag. The item under the finger gives way after a moment, not at once: on the way
     * to a distant place the finger crosses others that should stay. Near an edge the grid scrolls.
     */
    suspend fun follow(zone: Float, movable: (Any) -> Boolean, onMove: (Any, Any) -> Unit) {
        hovered = null
        while (true) {
            val now = withFrameMillis { it }
            val key = dragged ?: return
            val target = target(key, movable)
            if (target != hovered) {
                hovered = target
                hoveredSince = now
            } else if (target != null && now - hoveredSince >= REST_MS) {
                passed = target
                // Otherwise the grid scrolls along with its first item when that one moves.
                keepScroll()
                onMove(key, target)
            }
            val above = zone - finger.y
            val below = finger.y - (height() - zone)
            if (above > 0 && grid.canScrollBackward) grid.scrollBy(-above.coerceAtMost(zone) / 6)
            if (below > 0 && grid.canScrollForward) grid.scrollBy(below.coerceAtMost(zone) / 6)
        }
    }

    private companion object {
        const val REST_MS = 120L
    }
}

/** Goes on the grid itself. */
@Composable
fun Modifier.reorders(reorder: Reorder, enabled: Boolean, movable: (Any) -> Boolean, onMove: (Any, Any) -> Unit): Modifier {
    val mayMove by rememberUpdatedState(movable)
    val move by rememberUpdatedState(onMove)
    val haptics = LocalHapticFeedback.current
    val zone = with(LocalDensity.current) { 56.dp.toPx() }
    if (!enabled) return this
    LaunchedEffect(reorder.dragged != null) { reorder.follow(zone, { mayMove(it) }) { from, to -> move(from, to) } }
    return pointerInput(reorder) {
        detectDragGesturesAfterLongPress(
            onDragStart = { if (reorder.start(it, mayMove)) haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
            onDragEnd = { reorder.stop(mayMove, move) },
            onDragCancel = { reorder.stop(mayMove, move) },
        ) { change, by ->
            change.consume()
            reorder.drag(by)
        }
    }
}

/** Goes on the dragged item. The others get `animateItem()` instead. */
fun Modifier.lifted(reorder: Reorder): Modifier = zIndex(1f).graphicsLayer {
    val shift = reorder.shift()
    translationX = shift.x
    translationY = shift.y
    scaleX = 1.04f
    scaleY = 1.04f
    alpha = 0.9f
}

@Composable
fun rememberReorder(state: LazyGridState): Reorder = remember(state) { Reorder(state) }

@Composable
fun rememberReorder(state: LazyStaggeredGridState): Reorder = remember(state) { Reorder(state) }
