package com.khovakrishnapilato.pixelpaper.data.edit

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** What a finger has hold of while it changes the crop. */
enum class CropHandle(val x: Int, val y: Int) {
    TOP_LEFT(-1, -1),
    TOP(0, -1),
    TOP_RIGHT(1, -1),
    RIGHT(1, 0),
    BOTTOM_RIGHT(1, 1),
    BOTTOM(0, 1),
    BOTTOM_LEFT(-1, 1),
    LEFT(-1, 0),
    INSIDE(0, 0),
    ;

    val isCorner: Boolean get() = x != 0 && y != 0
}

/** All in shares of the frame. [ratio] is the locked width to height, also in shares, or null when free. */
object CropDrag {
    const val MIN_SIDE = 0.06f

    fun handleAt(crop: Crop, at: Point, reachX: Float, reachY: Float, locked: Boolean): CropHandle? {
        val nearest = CropHandle.entries.filter { it != CropHandle.INSIDE && (it.isCorner || !locked) }.minByOrNull {
            val handle = center(crop, it)
            max(abs(at.x - handle.x) / reachX, abs(at.y - handle.y) / reachY) - if (it.isCorner) CORNER_BIAS else 0f
        }
        val near = nearest?.let {
            val handle = center(crop, it)
            val alongX = it.x == 0 && at.x in crop.left..crop.right
            val alongY = it.y == 0 && at.y in crop.top..crop.bottom
            (alongX || abs(at.x - handle.x) < reachX) && (alongY || abs(at.y - handle.y) < reachY)
        }
        return when {
            near == true -> nearest
            at.x in crop.left..crop.right && at.y in crop.top..crop.bottom -> CropHandle.INSIDE
            else -> null
        }
    }

    private fun center(crop: Crop, handle: CropHandle) = Point(
        (crop.left + crop.right) / 2 + handle.x * crop.width / 2,
        (crop.top + crop.bottom) / 2 + handle.y * crop.height / 2,
    )

    fun drag(crop: Crop, handle: CropHandle, dx: Float, dy: Float, ratio: Float?): Crop = when {
        handle == CropHandle.INSIDE -> {
            val x = dx.coerceIn(-crop.left, 1f - crop.right)
            val y = dy.coerceIn(-crop.top, 1f - crop.bottom)
            Crop(crop.left + x, crop.top + y, crop.right + x, crop.bottom + y)
        }

        ratio != null && handle.isCorner -> dragLocked(crop, handle, dx, dy, ratio)

        else -> Crop(
            left = if (handle.x < 0) (crop.left + dx).coerceIn(0f, crop.right - MIN_SIDE) else crop.left,
            top = if (handle.y < 0) (crop.top + dy).coerceIn(0f, crop.bottom - MIN_SIDE) else crop.top,
            right = if (handle.x > 0) (crop.right + dx).coerceIn(crop.left + MIN_SIDE, 1f) else crop.right,
            bottom = if (handle.y > 0) (crop.bottom + dy).coerceIn(crop.top + MIN_SIDE, 1f) else crop.bottom,
        )
    }

    private fun dragLocked(crop: Crop, handle: CropHandle, dx: Float, dy: Float, ratio: Float): Crop {
        val wanted = max(crop.width + dx * handle.x, (crop.height + dy * handle.y) * ratio)
        val roomX = if (handle.x > 0) 1f - crop.left else crop.right
        val roomY = if (handle.y > 0) 1f - crop.top else crop.bottom
        val width = wanted.coerceAtMost(min(roomX, roomY * ratio)).coerceAtLeast(MIN_SIDE)
        val height = width / ratio
        val left = if (handle.x > 0) crop.left else crop.right - width
        val top = if (handle.y > 0) crop.top else crop.bottom - height
        return Crop(left, top, left + width, top + height)
    }

    /** The largest crop of that shape, in the middle. */
    fun largest(ratio: Float): Crop {
        val width = min(1f, ratio)
        val height = min(1f, 1f / ratio)
        return Crop((1f - width) / 2, (1f - height) / 2, (1f + width) / 2, (1f + height) / 2)
    }

    private const val CORNER_BIAS = 0.35f
}
