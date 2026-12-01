package com.khovakrishnapilato.pixelpaper.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toOffset
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import com.khovakrishnapilato.pixelpaper.data.db.TableItem
import com.khovakrishnapilato.pixelpaper.state.Selection
import kotlinx.coroutines.flow.collectLatest

/**
 * A grid that only ever holds what is near the screen: cells are recycled, rows come from the database in pages
 * and far ones are dropped, previews are made as they are needed.
 */
@Composable
fun ItemGrid(
    items: LazyPagingItems<TableItem>,
    selection: Selection,
    onOpen: (TableItem) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(),
    state: LazyGridState = rememberLazyGridState(),
    note: @Composable (TableItem) -> String? = { null },
    header: (@Composable () -> Unit)? = null,
) {
    val speed = remember { mutableFloatStateOf(0f) }
    val haptics = LocalHapticFeedback.current
    AutoScroll(state, speed)
    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (compact) 84.dp else 112.dp),
        state = state,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .testTag("grid")
            .pointerInput(state, selection) { pickByDragging(state, selection, speed, haptics) },
    ) {
        if (header != null) {
            item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") { header() }
        }
        items(
            count = items.itemCount,
            key = items.itemKey { it.id },
            contentType = items.itemContentType { it.kind },
        ) { index ->
            val item = items[index]
            if (item == null) {
                Placeholder(Modifier.animateItem())
            } else {
                Tile(item, selection, onOpen, Modifier.animateItem(), note(item))
            }
        }
    }
}

@Composable
private fun Placeholder(modifier: Modifier = Modifier) {
    Box(
        modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer),
    )
}

@Composable
private fun AutoScroll(state: LazyGridState, speed: MutableFloatState) {
    LaunchedEffect(state, speed) {
        snapshotFlow { speed.floatValue != 0f }.collectLatest { moving ->
            while (moving) {
                withFrameNanos { }
                state.scrollBy(speed.floatValue)
            }
        }
    }
}

/**
 * Hold a tile, then drag across the others: each one is picked as the finger meets it, so the path is the order
 * of the pages. It listens before the tiles and the scroll do, and takes over only once the hold has lasted.
 */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.pickByDragging(
    state: LazyGridState,
    selection: Selection,
    speed: MutableFloatState,
    haptics: HapticFeedback,
) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
    val held = waitForHold(down.id, down.position)
    val first = if (held) state.idAt(down.position) else null
    if (first == null) return@awaitEachGesture

    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    selection.toggle(first)
    var last = first
    try {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            event.changes.forEach { it.consume() }
            val change = event.changes.find { it.id == down.id }
            if (change == null || !change.pressed) break
            state.idAt(change.position)?.takeIf { it != last }?.let { id ->
                last = id
                if (id !in selection) {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    selection.add(id)
                }
            }
            speed.floatValue = edgeSpeed(change.position.y, size.height.toFloat(), EDGE.toPx())
        }
    } finally {
        speed.floatValue = 0f
    }
}

private suspend fun AwaitPointerEventScope.waitForHold(id: PointerId, start: Offset): Boolean {
    val slop = viewConfiguration.touchSlop
    val released = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.find { it.id == id }
            val moved = change == null || (change.position - start).getDistance() > slop
            if (moved || !change.pressed || event.changes.size > 1) break
        }
        true
    }
    return released == null
}

private fun LazyGridState.idAt(position: Offset): Long? = layoutInfo.visibleItemsInfo.find { info ->
    val local = position - info.offset.toOffset() + Offset(0f, layoutInfo.viewportStartOffset.toFloat())
    local.x >= 0 && local.y >= 0 && local.x < info.size.width && local.y < info.size.height
}?.key as? Long

/** Faster the closer to the edge, in pixels per frame. */
internal fun edgeSpeed(y: Float, height: Float, edge: Float): Float = when {
    y < edge -> -(1f - y.coerceAtLeast(0f) / edge) * MAX_SPEED
    y > height - edge -> (1f - (height - y).coerceAtLeast(0f) / edge) * MAX_SPEED
    else -> 0f
}

private val EDGE = 96.dp
private const val MAX_SPEED = 28f
