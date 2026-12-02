package com.khovakrishnapilato.pixelpaper.data.edit

import androidx.room3.ColumnTypeConverter
import kotlin.math.roundToInt

/** A place on a picture, as a share of its width and height. */
data class Point(val x: Float, val y: Float)

/** What is kept of the frame, as shares of its sides. */
data class Crop(val left: Float = 0f, val top: Float = 0f, val right: Float = 1f, val bottom: Float = 1f) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    /** The same part of the picture, after the frame has been turned clockwise. */
    fun turned(): Crop = Crop(1f - bottom, left, 1f - top, right)

    fun mirrored(): Crop = Crop(1f - right, top, 1f - left, bottom)
}

/** The four corners of a page photographed at an angle. */
data class Corners(val topLeft: Point, val topRight: Point, val bottomRight: Point, val bottomLeft: Point) {
    val points: List<Point> get() = listOf(topLeft, topRight, bottomRight, bottomLeft)

    /** Only a convex shape can be laid flat. */
    val isConvex: Boolean
        get() = points.indices.all { index ->
            val a = points[index]
            val b = points[(index + 1) % SIDES]
            val c = points[(index + 2) % SIDES]
            (b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x) > MIN_TURN
        }

    fun with(index: Int, point: Point): Corners = of(points.toMutableList().also { it[index] = point })

    companion object {
        private const val SIDES = 4
        private const val MIN_TURN = 0.002f

        fun of(points: List<Point>): Corners = Corners(points[0], points[1], points[2], points[SIDES - 1])

        val INSET = of(listOf(Point(0.1f, 0.1f), Point(0.9f, 0.1f), Point(0.9f, 0.9f), Point(0.1f, 0.9f)))
    }
}

/** Sliders, from -100 to 100. Stored by name: never rename one without a migration. */
enum class Adjustment { LIGHT, CONTRAST, HIGHLIGHTS, SHADOWS, SHARPNESS, SATURATION, TEMPERATURE, TINT }

/** What the page is made to look like. Stored by name too. */
enum class Look {
    NATURAL,
    CLEAN,
    GREY,
    INK,
    NEGATIVE,
    ;

    /** These divide the photograph by the colour of its bare paper. */
    val needsPaper: Boolean get() = this == CLEAN || this == INK
}

/**
 * What to change on a photograph when it is shown or written. The file itself is never touched, and an empty recipe
 * is the photograph as shot.
 */
data class Recipe(
    /** Clockwise quarter turns, in degrees. */
    val rotation: Int = 0,
    /** Flipped left to right, before turning. */
    val mirrored: Boolean = false,
    /** Degrees, clockwise. */
    val straighten: Float = 0f,
    val crop: Crop = Crop(),
    val corners: Corners? = null,
    /** Only those that are not zero. */
    val adjustments: Map<Adjustment, Int> = emptyMap(),
    val look: Look = Look.NATURAL,
    /** Name of the file with what was drawn on it. */
    val marks: String? = null,
) {
    val isIdentity: Boolean get() = this == NONE

    /** A quarter turn is only a flag in a PDF: the bytes of the photograph can stay as they are. */
    val onlyTurns: Boolean get() = copy(rotation = 0).isIdentity

    operator fun get(adjustment: Adjustment): Int = adjustments[adjustment] ?: 0

    fun with(adjustment: Adjustment, value: Int): Recipe {
        val bounded = value.coerceIn(-LIMIT, LIMIT)
        return copy(
            adjustments = if (bounded == 0) adjustments - adjustment else adjustments + (adjustment to bounded),
        )
    }

    fun turned(): Recipe = copy(rotation = (rotation + QUARTER) % FULL, crop = crop.turned())

    /** Left to right, as it is seen now. */
    fun flipped(): Recipe = copy(
        mirrored = !mirrored,
        rotation = (FULL - rotation) % FULL,
        straighten = -straighten,
        crop = crop.mirrored(),
    )

    /** Light, colour and look of another photograph; its own frame and marks stay. */
    fun withAdjustmentsOf(other: Recipe): Recipe = copy(adjustments = other.adjustments, look = other.look)

    fun encode(): String = buildList {
        if (rotation != 0) add("rotation=$rotation")
        if (mirrored) add("mirrored=1")
        if (straighten != 0f) add("straighten=${(straighten * TENTHS).roundToInt()}")
        if (crop != Crop()) add("crop=${pack(listOf(crop.left, crop.top, crop.right, crop.bottom))}")
        corners?.let { quad -> add("corners=${pack(quad.points.flatMap { listOf(it.x, it.y) })}") }
        adjustments.toSortedMap().forEach { (key, value) -> add("${key.name.lowercase()}=$value") }
        if (look != Look.NATURAL) add("look=${look.name.lowercase()}")
        marks?.let { add("marks=$it") }
    }.joinToString(";")

    companion object {
        const val LIMIT = 100
        const val MAX_STRAIGHTEN = 45f
        private const val QUARTER = 90
        private const val FULL = 360
        private const val TENTHS = 10
        private const val CROP_VALUES = 4
        private const val CORNER_VALUES = 8
        private val NONE = Recipe()
        private val MARKS_NAME = Regex("[0-9a-f-]{36}")

        /** Understands what it can and leaves out the rest, so that a damaged row still shows its photograph. */
        fun decode(text: String): Recipe {
            if (text.isEmpty()) return NONE
            val values = text.split(";").associate { it.substringBefore("=") to it.substringAfter("=", "") }
            val adjustments = Adjustment.entries.mapNotNull { key ->
                val value = values[key.name.lowercase()]?.toIntOrNull()?.coerceIn(-LIMIT, LIMIT) ?: 0
                if (value == 0) null else key to value
            }.toMap()
            return Recipe(
                rotation = (values["rotation"]?.toIntOrNull() ?: 0).mod(FULL) / QUARTER * QUARTER,
                mirrored = values["mirrored"] == "1",
                straighten = ((values["straighten"]?.toIntOrNull() ?: 0) / TENTHS.toFloat())
                    .coerceIn(-MAX_STRAIGHTEN, MAX_STRAIGHTEN),
                crop = values["crop"]?.let { unpack(it, CROP_VALUES) }
                    ?.let { (left, top, right, bottom) -> Crop(left, top, right, bottom) }
                    ?.takeIf { it.width > 0f && it.height > 0f } ?: Crop(),
                corners = values["corners"]?.let { unpack(it, CORNER_VALUES) }
                    ?.let { flat -> Corners.of(flat.chunked(2).map { (x, y) -> Point(x, y) }) }
                    ?.takeIf { it.isConvex },
                adjustments = adjustments,
                look = Look.entries.find { it.name.lowercase() == values["look"] } ?: Look.NATURAL,
                marks = values["marks"]?.takeIf(MARKS_NAME::matches),
            )
        }
    }
}

private const val PRECISION = 10_000

internal fun pack(values: List<Float>) = values.joinToString(",") { (it * PRECISION).roundToInt().toString() }

private fun unpack(text: String, count: Int): List<Float>? = text.split(",")
    .mapNotNull { it.toIntOrNull()?.let { value -> (value.toFloat() / PRECISION).coerceIn(0f, 1f) } }
    .takeIf { it.size == count }

class RecipeConverter {
    @ColumnTypeConverter
    fun toText(recipe: Recipe): String = recipe.encode()

    @ColumnTypeConverter
    fun toRecipe(text: String): Recipe = Recipe.decode(text)
}
