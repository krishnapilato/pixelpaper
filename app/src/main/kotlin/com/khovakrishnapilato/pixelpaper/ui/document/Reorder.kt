package com.khovakrishnapilato.pixelpaper.ui.document

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.center
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toOffset
import com.khovakrishnapilato.pixelpaper.ui.components.edgeSpeed
import kotlinx.coroutines.flow.collectLatest

/**
 * The order of the pages while one of them is being moved. The rows are written once, when it is put down: until
 * then moving is only this list.
 */
@Stable
class ReorderState(private val grid: LazyGridState) {
    val order = mutableStateListOf<Long>()
    var dragged by mutableStateOf<Long?>(null)
        private set
    private var finger by mutableStateOf(Offset.Zero)
    private var grip = Offset.Zero
    internal var speed by mutableFloatStateOf(0f)

    fun sync(ids: List<Long>) {
        if (dragged == null && order.toList() != ids) {
            order.clear()
            order.addAll(ids)
        }
    }

    internal fun start(position: Offset): Boolean {
        val info = itemAt(position) ?: return false
        dragged = info.key as? Long
        finger = position
        grip = position - info.offset.toOffset()
        return dragged != null
    }

    internal fun move(position: Offset, height: Float, edge: Float) {
        val id = dragged ?: return
        finger = position
        speed = edgeSpeed(position.y, height, edge)
        val target = itemAt(position)?.key as? Long ?: return
        if (target == id) return
        val to = order.indexOf(target)
        val from = order.indexOf(id)
        if (from >= 0 && to >= 0) order.add(to, order.removeAt(from))
    }

    internal fun end() {
        dragged = null
        speed = 0f
    }

    /** How far the dragged page is from the place it would lie in. */
    fun offsetOf(id: Long): Offset {
        if (id != dragged) return Offset.Zero
        val info = grid.layoutInfo.visibleItemsInfo.find { it.key == id } ?: return Offset.Zero
        return finger - grip - info.offset.toOffset()
    }

    private fun itemAt(position: Offset): LazyGridItemInfo? = grid.layoutInfo.visibleItemsInfo.find { info ->
        val distance = position - info.offset.toOffset() - info.size.center.toOffset()
        kotlin.math.abs(distance.x) < info.size.width / 2f && kotlin.math.abs(distance.y) < info.size.height / 2f
    }
}

@Composable
fun rememberReorderState(grid: LazyGridState): ReorderState {
    val state = remember(grid) { ReorderState(grid) }
    LaunchedEffect(state) {
        snapshotFlow { state.speed != 0f }.collectLatest { moving ->
            while (moving) {
                withFrameNanos { }
                grid.scrollBy(state.speed)
            }
        }
    }
    return state
}

fun Modifier.reorderable(state: ReorderState, onMoved: (List<Long>) -> Unit): Modifier = pointerInput(state) {
    val edge = 96.dp.toPx()
    detectDragGesturesAfterLongPress(
        onDragStart = { state.start(it) },
        onDragEnd = {
            state.end()
            onMoved(state.order.toList())
        },
        onDragCancel = { state.end() },
    ) { change, _ ->
        change.consume()
        state.move(change.position, size.height.toFloat(), edge)
    }
}
