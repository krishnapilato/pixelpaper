package com.khovakrishnapilato.pixelpaper.ui.editor

import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.core.graphics.withClip
import com.khovakrishnapilato.pixelpaper.data.edit.Corners
import com.khovakrishnapilato.pixelpaper.data.edit.Crop
import com.khovakrishnapilato.pixelpaper.data.edit.CropDrag
import com.khovakrishnapilato.pixelpaper.data.edit.Homography
import com.khovakrishnapilato.pixelpaper.data.edit.Mark
import com.khovakrishnapilato.pixelpaper.data.edit.MarkPoint
import com.khovakrishnapilato.pixelpaper.data.edit.MarkTool
import com.khovakrishnapilato.pixelpaper.data.edit.Point
import com.khovakrishnapilato.pixelpaper.data.edit.Recipe
import com.khovakrishnapilato.pixelpaper.data.edit.Spot
import com.khovakrishnapilato.pixelpaper.data.edit.Stage
import com.khovakrishnapilato.pixelpaper.media.MarkPainter
import com.khovakrishnapilato.pixelpaper.media.RecipeShader
import com.khovakrishnapilato.pixelpaper.ui.components.ZoomState
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Where the photograph lies on the screen at this moment, and the frame it is shown in. */
internal class Placement(val toCanvas: Homography, val frame: Rect) {
    private val fromCanvas by lazy { toCanvas.inverse() }

    /** From the screen to a share of the photograph. */
    fun onPhoto(at: Offset, width: Int, height: Int): Point {
        val spot = fromCanvas.map(at.x.toDouble(), at.y.toDouble())
        return Point((spot.x / width).toFloat(), (spot.y / height).toFloat())
    }

    fun onCanvas(x: Float, y: Float, width: Int, height: Int): Offset {
        val spot = toCanvas.map(x.toDouble() * width, y.toDouble() * height)
        return Offset(spot.x.toFloat(), spot.y.toFloat())
    }

    companion object {
        fun of(stage: Stage, area: Size, margin: Float, zoom: ZoomState): Placement {
            val scale = min((area.width - 2 * margin) / stage.width, (area.height - 2 * margin) / stage.height)
            val width = stage.width * scale
            val height = stage.height * scale
            val centerX = area.width / 2.0
            val centerY = area.height / 2.0
            val fit = Homography.translate(centerX + zoom.offset.x, centerY + zoom.offset.y) *
                Homography.scale(scale * zoom.scale) *
                Homography.translate(-stage.width / 2, -stage.height / 2)
            val corner = fit.map(0.0, 0.0)
            return Placement(
                fit * stage.matrix,
                Rect(
                    Offset(corner.x.toFloat(), corner.y.toFloat()),
                    Size((width * zoom.scale).toFloat(), (height * zoom.scale).toFloat()),
                ),
            )
        }
    }
}

/** What is being drawn and not yet kept. */
@Stable
internal class Sketch {
    var mark by mutableStateOf<Mark?>(null)
}

@Composable
internal fun EditorCanvas(
    model: EditorViewModel,
    negative: Negative,
    onText: (Offset, Placement) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shader = remember(negative) { RecipeShader(negative.photo, negative.paper) }
    val painter = remember { MarkPainter() }
    val zoom = remember { ZoomState() }
    val sketch = remember { Sketch() }
    val accent = MaterialTheme.colorScheme.primary
    val margin = 24.dp
    fun placement(area: Size, marginPx: Float) = place(model, negative, area, marginPx, zoom)

    Canvas(
        modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { zoom.size = it }
            .pointerInput(negative, model.tab, model.perspective, model.tool) {
                val marginPx = margin.toPx()
                val area = Size(size.width.toFloat(), size.height.toFloat())
                val where = { placement(area, marginPx) }
                when {
                    model.tab == EditorTab.CROP && model.perspective -> dragCorners(model, negative, where)

                    model.tab == EditorTab.CROP -> dragCrop(model, where)

                    model.tab == EditorTab.DRAW && model.tool == MarkTool.TEXT -> placeText(
                        model,
                        negative,
                        where,
                        onText,
                    )

                    model.tab == EditorTab.DRAW -> sketch(model, negative, sketch, zoom, where)

                    else -> zoomFreely(zoom)
                }
            },
    ) {
        val place = placement(size, margin.toPx())
        val recipe = if (model.comparing) Recipe() else model.recipe
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            val frame = place.frame
            shader.draw(
                native,
                recipe,
                place.toCanvas,
                RectF(frame.left, frame.top, frame.right, frame.bottom),
                max(frame.width, frame.height),
            )
            if (!model.comparing) {
                native.withClip(frame.left, frame.top, frame.right, frame.bottom) {
                    val marks = sketch.mark?.let { model.marks + it } ?: model.marks
                    painter.draw(this, marks, place.toCanvas, negative.photo.width, negative.photo.height)
                }
            }
        }
        if (model.tab == EditorTab.CROP && !model.comparing) {
            if (model.perspective) drawCorners(model, negative, place, accent) else drawCrop(model, place.frame, accent)
        }
    }
}

private fun place(model: EditorViewModel, negative: Negative, area: Size, margin: Float, zoom: ZoomState): Placement {
    val recipe = if (model.comparing) Recipe() else model.recipe
    val width = negative.photo.width
    val height = negative.photo.height
    val cropping = model.tab == EditorTab.CROP && !model.comparing
    val stage = when {
        cropping && model.perspective -> Stage.oriented(recipe, width, height)
        cropping -> Stage.framed(recipe, width, height)
        else -> Stage.finished(recipe, width, height)
    }
    return Placement.of(stage, area, margin, if (cropping) RESTING else zoom)
}

/** Choosing a frame is always done on the whole picture. */
private val RESTING = ZoomState()

private fun DrawScope.drawCrop(model: EditorViewModel, frame: Rect, accent: Color) {
    val crop = model.recipe.crop
    val box = Rect(
        frame.left + crop.left * frame.width,
        frame.top + crop.top * frame.height,
        frame.left + crop.right * frame.width,
        frame.top + crop.bottom * frame.height,
    )
    val veil = Color.Black.copy(alpha = VEIL)
    drawRect(veil, frame.topLeft, Size(frame.width, box.top - frame.top))
    drawRect(veil, Offset(frame.left, box.bottom), Size(frame.width, frame.bottom - box.bottom))
    drawRect(veil, Offset(frame.left, box.top), Size(box.left - frame.left, box.height))
    drawRect(veil, Offset(box.right, box.top), Size(frame.right - box.right, box.height))
    for (part in 1 until THIRDS) {
        val x = box.left + box.width * part / THIRDS
        val y = box.top + box.height * part / THIRDS
        drawLine(Color.White.copy(alpha = GRID), Offset(x, box.top), Offset(x, box.bottom))
        drawLine(Color.White.copy(alpha = GRID), Offset(box.left, y), Offset(box.right, y))
    }
    drawRect(Color.White, box.topLeft, box.size, style = Stroke(1.5.dp.toPx()))
    val arm = min(22.dp.toPx(), min(box.width, box.height) / THIRDS)
    val thick = 4.dp.toPx()
    for (corner in listOf(box.topLeft, box.topRight, box.bottomRight, box.bottomLeft)) {
        val x = if (corner.x == box.left) arm else -arm
        val y = if (corner.y == box.top) arm else -arm
        drawLine(accent, corner, corner + Offset(x, 0f), thick)
        drawLine(accent, corner, corner + Offset(0f, y), thick)
    }
}

private fun DrawScope.drawCorners(model: EditorViewModel, negative: Negative, place: Placement, accent: Color) {
    val corners = (model.recipe.corners ?: Corners.INSET).points.map {
        place.onCanvas(it.x, it.y, negative.photo.width, negative.photo.height)
    }
    val outline = Path().apply {
        corners.forEachIndexed { index, at -> if (index == 0) moveTo(at.x, at.y) else lineTo(at.x, at.y) }
        close()
    }
    drawPath(outline, accent.copy(alpha = FILL))
    drawPath(outline, accent, style = Stroke(2.dp.toPx()))
    corners.forEach {
        drawCircle(Color.White, 11.dp.toPx(), it)
        drawCircle(accent, 8.dp.toPx(), it)
    }
}

private suspend fun PointerInputScope.dragCrop(model: EditorViewModel, where: () -> Placement) = awaitEachGesture {
    val down = awaitFirstDown()
    val frame = where().frame
    fun share(at: Offset) = Point((at.x - frame.left) / frame.width, (at.y - frame.top) / frame.height)
    val reach = REACH.toPx()
    val start = model.recipe.crop
    val locked = model.ratio?.let { it * frame.height / frame.width }
    val handle = CropDrag.handleAt(
        start,
        share(down.position),
        reach / frame.width,
        reach / frame.height,
        locked != null,
    ) ?: return@awaitEachGesture
    val from = share(down.position)
    follow(down.id) { change ->
        val to = share(change.position)
        val crop = CropDrag.drag(start, handle, to.x - from.x, to.y - from.y, locked)
        model.preview { it.copy(crop = crop) }
    }
    model.keep()
}

private suspend fun PointerInputScope.dragCorners(model: EditorViewModel, negative: Negative, where: () -> Placement) =
    awaitEachGesture {
        val down = awaitFirstDown()
        val place = where()
        val width = negative.photo.width
        val height = negative.photo.height
        val start = model.recipe.corners ?: Corners.INSET
        val index = start.points.indices.minBy {
            (place.onCanvas(start.points[it].x, start.points[it].y, width, height) - down.position).getDistance()
        }
        // The corner keeps its distance from the finger, so it is never hidden under it.
        val corner = place.onCanvas(start.points[index].x, start.points[index].y, width, height)
        val grip = corner - down.position
        if (grip.getDistance() > REACH.toPx() * 2) return@awaitEachGesture
        follow(down.id) { change ->
            val at = place.onPhoto(change.position + grip, width, height)
            val moved = start.with(index, Point(at.x.coerceIn(0f, 1f), at.y.coerceIn(0f, 1f)))
            // A page laid flat has a new shape: a crop chosen on the old one means nothing.
            if (moved.isConvex) {
                model.preview {
                    it.copy(corners = moved, crop = Crop())
                }
            }
        }
        model.keep()
    }

private suspend fun PointerInputScope.zoomFreely(zoom: ZoomState) = awaitEachGesture {
    awaitFirstDown()
    do {
        val event = awaitPointerEvent()
        zoom.transform(event.calculateCentroid(useCurrent = false), event.calculatePan(), event.calculateZoom())
        event.changes.forEach { it.consume() }
    } while (event.changes.any { it.pressed })
}

private suspend fun PointerInputScope.placeText(
    model: EditorViewModel,
    negative: Negative,
    where: () -> Placement,
    onText: (Offset, Placement) -> Unit,
) {
    val width = negative.photo.width
    val height = negative.photo.height
    detectTapGestures(
        onTap = { at ->
            val place = where()
            val near = model.marks.lastOrNull { mark ->
                mark.tool == MarkTool.TEXT &&
                    (place.onCanvas(mark.points[0].x, mark.points[0].y, width, height) - at).getDistance() <
                    REACH.toPx()
            }
            // A tap on a text picks it up: the next tap puts it down.
            if (near != null) model.setMarks { it - near }
            onText(at, place)
        },
    )
}

/** One finger draws, two move the picture. */
private suspend fun PointerInputScope.sketch(
    model: EditorViewModel,
    negative: Negative,
    sketch: Sketch,
    zoom: ZoomState,
    where: () -> Placement,
) = awaitEachGesture {
    val down = awaitFirstDown()
    val place = where()
    val width = negative.photo.width
    val height = negative.photo.height
    val tool = model.tool
    val points = mutableListOf<Pair<Offset, Float>>(down.position to down.pressure)
    var moving = false
    do {
        val event = awaitPointerEvent()
        if (event.changes.size > 1) {
            moving = true
            sketch.mark = null
            zoom.transform(event.calculateCentroid(useCurrent = false), event.calculatePan(), event.calculateZoom())
        } else if (!moving) {
            event.changes.filter { it.pressed && it.position != points.last().first }.forEach { change ->
                points.add(change.position to change.pressure)
                if (tool == null) {
                    erase(model, place, change.position, width, height, REACH.toPx() / 2)
                } else {
                    sketch.mark = markOf(tool, points, place, model, width, height)
                }
            }
        }
        event.changes.forEach { it.consume() }
    } while (event.changes.any { it.pressed })
    sketch.mark?.let { mark -> model.setMarks { it + mark } }
    sketch.mark = null
}

private fun markOf(
    tool: MarkTool,
    points: List<Pair<Offset, Float>>,
    place: Placement,
    model: EditorViewModel,
    width: Int,
    height: Int,
): Mark {
    fun on(at: Offset, pressure: Float = 1f) = place.onPhoto(at, width, height).let { MarkPoint(it.x, it.y, pressure) }
    val from = points.first().first
    val to = points.last().first
    val laid = when (tool) {
        MarkTool.PEN, MarkTool.HIGHLIGHTER -> points.map { (at, pressure) -> on(at, pressure) }

        MarkTool.LINE, MarkTool.ARROW -> listOf(on(from), on(to))

        MarkTool.RECTANGLE, MarkTool.ELLIPSE, MarkTool.REDACT, MarkTool.TEXT ->
            listOf(on(from), on(Offset(to.x, from.y)), on(to), on(Offset(from.x, to.y)))
    }
    val color = if (tool == MarkTool.REDACT) BLACK else model.color
    val thickness = if (tool == MarkTool.HIGHLIGHTER) model.thickness * HIGHLIGHT else model.thickness
    return Mark(tool, color, thickness, laid)
}

private fun erase(model: EditorViewModel, place: Placement, at: Offset, width: Int, height: Int, reach: Float) {
    val touched = model.marks.lastOrNull { mark ->
        val spots = mark.points.map { place.onCanvas(it.x, it.y, width, height) }
        val closed = mark.tool in CLOSED
        val ends = if (closed) spots + spots.first() else spots
        ends.zipWithNext().any { (a, b) -> distance(at, a, b) < reach } ||
            spots.any { (it - at).getDistance() < reach } ||
            (mark.tool == MarkTool.REDACT && Rect(spots.first(), spots[2]).normalized().contains(at))
    }
    if (touched != null) model.setMarks { it - touched }
}

private fun Rect.normalized() = Rect(min(left, right), min(top, bottom), max(left, right), max(top, bottom))

/** From a place to the nearest point of a line. */
internal fun distance(at: Offset, from: Offset, to: Offset): Float {
    val line = to - from
    val length = line.getDistanceSquared()
    val along = if (length == 0f) 0f else (((at - from).x * line.x + (at - from).y * line.y) / length).coerceIn(0f, 1f)
    val nearest = Spot(from.x.toDouble() + line.x * along, from.y.toDouble() + line.y * along)
    return hypot(at.x - nearest.x, at.y - nearest.y).toFloat()
}

private suspend fun AwaitPointerEventScope.follow(id: PointerId, onMove: (PointerInputChange) -> Unit) {
    do {
        val event = awaitPointerEvent()
        val change = event.changes.find { it.id == id }
        change?.let(onMove)
        event.changes.forEach { it.consume() }
    } while (change?.pressed == true)
}

private val CLOSED = setOf(MarkTool.RECTANGLE, MarkTool.ELLIPSE, MarkTool.REDACT)
private val REACH = 32.dp
private const val BLACK = 0xFF000000.toInt()
private const val HIGHLIGHT = 4f
private const val VEIL = 0.6f
private const val GRID = 0.35f
private const val FILL = 0.14f
private const val THIRDS = 3
