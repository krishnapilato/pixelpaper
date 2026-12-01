package com.khovakrishnapilato.pixelpaper.data.edit

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

data class Spot(val x: Double, val y: Double)

/** A change of place on a plane, perspective included: three by three, row by row. */
class Homography private constructor(private val m: DoubleArray) {
    /** First [first], then this. */
    operator fun times(first: Homography): Homography = Homography(
        DoubleArray(SIZE * SIZE) { index ->
            val row = index / SIZE
            val column = index % SIZE
            (0 until SIZE).sumOf { m[row * SIZE + it] * first.m[it * SIZE + column] }
        },
    )

    fun map(x: Double, y: Double): Spot {
        val w = m[6] * x + m[7] * y + m[8]
        return Spot((m[0] * x + m[1] * y + m[2]) / w, (m[3] * x + m[4] * y + m[5]) / w)
    }

    fun map(spot: Spot): Spot = map(spot.x, spot.y)

    fun inverse(): Homography {
        fun cofactor(a: Int, b: Int, c: Int, d: Int) = m[a] * m[d] - m[b] * m[c]
        val determinant = m[0] * cofactor(4, 5, 7, 8) - m[1] * cofactor(3, 5, 6, 8) + m[2] * cofactor(3, 4, 6, 7)
        val adjugate = doubleArrayOf(
            cofactor(4, 5, 7, 8), -cofactor(1, 2, 7, 8), cofactor(1, 2, 4, 5),
            -cofactor(3, 5, 6, 8), cofactor(0, 2, 6, 8), -cofactor(0, 2, 3, 5),
            cofactor(3, 4, 6, 7), -cofactor(0, 1, 6, 7), cofactor(0, 1, 3, 4),
        )
        return Homography(DoubleArray(SIZE * SIZE) { adjugate[it] / determinant })
    }

    /** How much longer a short line gets around a place. */
    fun scaleAt(x: Double, y: Double): Double {
        val origin = map(x, y)
        val right = map(x + 1, y)
        val down = map(x, y + 1)
        return sqrt(
            abs((right.x - origin.x) * (down.y - origin.y) - (right.y - origin.y) * (down.x - origin.x)),
        )
    }

    fun toFloats(): FloatArray = FloatArray(SIZE * SIZE) { m[it].toFloat() }

    companion object {
        private const val SIZE = 3

        fun translate(x: Double, y: Double) = Homography(doubleArrayOf(1.0, 0.0, x, 0.0, 1.0, y, 0.0, 0.0, 1.0))

        fun scale(x: Double, y: Double = x) = Homography(doubleArrayOf(x, 0.0, 0.0, 0.0, y, 0.0, 0.0, 0.0, 1.0))

        /** Clockwise on a screen, where y grows downwards. */
        fun rotate(degrees: Double): Homography {
            val angle = Math.toRadians(degrees)
            return Homography(
                doubleArrayOf(cos(angle), -sin(angle), 0.0, sin(angle), cos(angle), 0.0, 0.0, 0.0, 1.0),
            )
        }

        /** The unit square laid on four corners, clockwise from the top left. */
        fun squareTo(corners: List<Spot>): Homography {
            val (a, b, c, d) = corners
            val dx1 = b.x - c.x
            val dx2 = d.x - c.x
            val dy1 = b.y - c.y
            val dy2 = d.y - c.y
            val sx = a.x - b.x + c.x - d.x
            val sy = a.y - b.y + c.y - d.y
            val den = dx1 * dy2 - dx2 * dy1
            val g = (sx * dy2 - dx2 * sy) / den
            val h = (dx1 * sy - sx * dy1) / den
            return Homography(
                doubleArrayOf(
                    b.x - a.x + g * b.x, d.x - a.x + h * d.x, a.x,
                    b.y - a.y + g * b.y, d.y - a.y + h * d.y, a.y,
                    g, h, 1.0,
                ),
            )
        }
    }
}

/** A picture after some of its recipe: how to get there from the photograph, and how large it is. */
class Stage(val matrix: Homography, val width: Double, val height: Double) {
    val longSide: Double get() = max(width, height)

    private fun then(next: Homography, width: Double = this.width, height: Double = this.height) =
        Stage(next * matrix, width, height)

    companion object {
        private const val QUARTER = 90
        private const val HALF = 180

        /** Turned and flipped only: what the corners of a page are picked on. */
        fun oriented(recipe: Recipe, width: Int, height: Int): Stage =
            whole(width, height).flipped(recipe).turned(recipe)

        /** Everything but the crop: what the crop is chosen on. */
        fun framed(recipe: Recipe, width: Int, height: Int): Stage =
            whole(width, height).flattened(recipe).flipped(recipe).turned(recipe).straightened(recipe)

        fun finished(recipe: Recipe, width: Int, height: Int): Stage = framed(recipe, width, height).run {
            then(
                Homography.translate(-recipe.crop.left * this.width, -recipe.crop.top * this.height),
                this.width * recipe.crop.width,
                this.height * recipe.crop.height,
            )
        }

        private fun whole(width: Int, height: Int) = Stage(Homography.scale(1.0), width.toDouble(), height.toDouble())

        private fun Stage.flattened(recipe: Recipe): Stage {
            val corners = recipe.corners?.points?.map { Spot(it.x * width, it.y * height) } ?: return this
            val (a, b, c, d) = corners
            val newWidth = max(hypot(b.x - a.x, b.y - a.y), hypot(c.x - d.x, c.y - d.y))
            val newHeight = max(hypot(d.x - a.x, d.y - a.y), hypot(c.x - b.x, c.y - b.y))
            return then(
                Homography.scale(newWidth, newHeight) * Homography.squareTo(corners).inverse(),
                newWidth,
                newHeight,
            )
        }

        private fun Stage.flipped(recipe: Recipe): Stage =
            if (recipe.mirrored) then(Homography.translate(width, 0.0) * Homography.scale(-1.0, 1.0)) else this

        private fun Stage.turned(recipe: Recipe): Stage {
            val turn = Homography.rotate(recipe.rotation.toDouble())
            val sideways = recipe.rotation % HALF == QUARTER
            val newWidth = if (sideways) height else width
            val newHeight = if (sideways) width else height
            return then(
                Homography.translate(newWidth / 2, newHeight / 2) * turn *
                    Homography.translate(-width / 2, -height / 2),
                newWidth,
                newHeight,
            )
        }

        /** Enlarged just enough that no corner is left empty. */
        private fun Stage.straightened(recipe: Recipe): Stage {
            if (recipe.straighten == 0f) return this
            val angle = Math.toRadians(abs(recipe.straighten).toDouble())
            val cover = cos(angle) + max(width / height, height / width) * sin(angle)
            return then(
                Homography.translate(width / 2, height / 2) * Homography.rotate(recipe.straighten.toDouble()) *
                    Homography.scale(cover) * Homography.translate(-width / 2, -height / 2),
            )
        }
    }
}
