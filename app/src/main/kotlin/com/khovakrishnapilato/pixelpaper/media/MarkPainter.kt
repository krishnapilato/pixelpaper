package com.khovakrishnapilato.pixelpaper.media

import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.withSave
import androidx.ink.brush.Brush
import androidx.ink.brush.InputToolType
import androidx.ink.brush.StockBrushes
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import com.khovakrishnapilato.pixelpaper.data.edit.Homography
import com.khovakrishnapilato.pixelpaper.data.edit.Mark
import com.khovakrishnapilato.pixelpaper.data.edit.MarkTool
import com.khovakrishnapilato.pixelpaper.data.edit.Spot
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/** Draws marks where the recipe puts them. Pen and highlighter are strokes of androidx.ink. */
class MarkPainter {
    private val strokes = CanvasStrokeRenderer.create()
    private val identity = Matrix()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()

    /** [toCanvas] places a photograph of [width] by [height]. */
    fun draw(canvas: Canvas, marks: List<Mark>, toCanvas: Homography, width: Int, height: Int) {
        marks.forEach { mark ->
            val places = mark.points.map { toCanvas.map(it.x.toDouble() * width, it.y.toDouble() * height) }
            val first = mark.points.firstOrNull() ?: return@forEach
            val scale = toCanvas.scaleAt(first.x.toDouble() * width, first.y.toDouble() * height)
            val thickness = (mark.width * max(width, height) * scale).toFloat().coerceAtLeast(MIN_THICKNESS)
            draw(canvas, mark, places, thickness)
        }
    }

    private fun draw(canvas: Canvas, mark: Mark, places: List<Spot>, thickness: Float) {
        paint.color = mark.color
        paint.strokeWidth = thickness
        paint.style = Paint.Style.STROKE
        when (mark.tool) {
            MarkTool.PEN, MarkTool.HIGHLIGHTER -> drawStroke(canvas, mark, places, thickness)

            MarkTool.LINE -> drawLine(canvas, places)

            MarkTool.ARROW -> drawArrow(canvas, places, thickness)

            MarkTool.RECTANGLE -> canvas.drawPath(polygon(places), paint)

            MarkTool.ELLIPSE -> if (places.size == BOX) canvas.drawPath(polygon(round(places)), paint)

            MarkTool.REDACT -> {
                paint.style = Paint.Style.FILL
                canvas.drawPath(polygon(places), paint)
            }

            MarkTool.TEXT -> drawText(canvas, mark, places)
        }
    }

    private fun drawStroke(canvas: Canvas, mark: Mark, places: List<Spot>, thickness: Float) {
        val inputs = MutableStrokeInputBatch()
        places.forEachIndexed { index, place ->
            inputs.add(
                InputToolType.TOUCH,
                place.x.toFloat(),
                place.y.toFloat(),
                index * STEP_MILLIS,
                pressure = mark.points[index].pressure.coerceIn(0f, 1f),
            )
        }
        strokes.draw(canvas, Stroke(brush(mark.tool, mark.color, thickness), inputs), identity)
    }

    private fun drawLine(canvas: Canvas, places: List<Spot>) {
        if (places.size < 2) return
        val (from, to) = places
        canvas.drawLine(from.x.toFloat(), from.y.toFloat(), to.x.toFloat(), to.y.toFloat(), paint)
    }

    private fun drawArrow(canvas: Canvas, places: List<Spot>, thickness: Float) {
        drawLine(canvas, places)
        if (places.size < 2) return
        val (from, to) = places
        val angle = atan2(to.y - from.y, to.x - from.x)
        val length = (thickness * HEAD_LENGTH).toDouble().coerceAtMost(hypot(to.x - from.x, to.y - from.y))
        listOf(-HEAD_ANGLE, HEAD_ANGLE).forEach { side ->
            canvas.drawLine(
                to.x.toFloat(),
                to.y.toFloat(),
                (to.x - length * cos(angle + side)).toFloat(),
                (to.y - length * sin(angle + side)).toFloat(),
                paint,
            )
        }
    }

    private fun drawText(canvas: Canvas, mark: Mark, places: List<Spot>) {
        if (places.size < 2) return
        val (start, along) = places
        paint.style = Paint.Style.FILL
        paint.textSize = hypot(along.x - start.x, along.y - start.y).toFloat()
        canvas.withSave {
            translate(start.x.toFloat(), start.y.toFloat())
            rotate(Math.toDegrees(atan2(along.y - start.y, along.x - start.x)).toFloat())
            mark.text.lines().forEachIndexed { index, line ->
                drawText(line, 0f, paint.textSize * (1f + index * LINE_HEIGHT), paint)
            }
        }
    }

    private fun polygon(places: List<Spot>): Path = path.apply {
        rewind()
        places.forEachIndexed { index, place ->
            if (index ==
                0
            ) {
                moveTo(place.x.toFloat(), place.y.toFloat())
            } else {
                lineTo(place.x.toFloat(), place.y.toFloat())
            }
        }
        close()
    }

    private fun round(corners: List<Spot>): List<Spot> {
        val square = Homography.squareTo(corners)
        return List(ROUND_POINTS) {
            val angle = 2 * Math.PI * it / ROUND_POINTS
            square.map(HALF + HALF * cos(angle), HALF + HALF * sin(angle))
        }
    }

    companion object {
        private const val MIN_THICKNESS = 1f
        private const val BOX = 4
        private const val STEP_MILLIS = 8L
        private const val HEAD_LENGTH = 5f
        private const val HEAD_ANGLE = 0.5
        private const val LINE_HEIGHT = 1.2f
        private const val ROUND_POINTS = 72
        private const val HALF = 0.5
        private const val EPSILON = 0.1f
        private const val HIGHLIGHT_ALPHA = 110

        /** The same for the stroke under the finger and for the finished one. */
        fun brush(tool: MarkTool, color: Int, thickness: Float): Brush = if (tool == MarkTool.HIGHLIGHTER) {
            Brush.createWithColorIntArgb(
                StockBrushes.highlighter(),
                ColorUtils.setAlphaComponent(color, HIGHLIGHT_ALPHA),
                thickness,
                EPSILON,
            )
        } else {
            Brush.createWithColorIntArgb(StockBrushes.pressurePen(), color, thickness, EPSILON)
        }
    }
}
