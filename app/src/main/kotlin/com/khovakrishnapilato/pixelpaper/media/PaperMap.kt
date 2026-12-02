package com.khovakrishnapilato.pixelpaper.media

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ImageDecoder
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import java.io.File
import kotlin.math.max

/**
 * The colour of the bare paper, block by block: shadows, the curve of a book and the light of the room, without what is
 * written. Dividing a photograph by it gives an evenly white page.
 */
object PaperMap {
    const val BLOCKS = 20
    private const val BLOCK_PIXELS = 12
    private const val PAPER_SHARE = 0.88f
    private const val CHANNEL = 0xFF
    private val SHIFTS = intArrayOf(16, 8, 0)
    private const val DECODED_LONG_SIDE = BLOCKS * BLOCK_PIXELS * 2

    /** From the file, decoded small: a photograph of fifty megapixels is never read whole for this. */
    fun of(file: File): Bitmap {
        val small = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = DECODED_LONG_SIDE.toFloat() / max(info.size.width, info.size.height)
            if (scale < 1f) {
                decoder.setTargetSize(
                    max(1, (info.size.width * scale).toInt()),
                    max(1, (info.size.height * scale).toInt()),
                )
            }
        }
        return try {
            of(small)
        } finally {
            small.recycle()
        }
    }

    /** For the looks that do not divide by the paper: one white pixel. */
    fun blank(): Bitmap = createBitmap(1, 1).apply { eraseColor(Color.WHITE) }

    fun of(photo: Bitmap): Bitmap {
        val longSide = max(photo.width, photo.height)
        val columns = max(2, BLOCKS * photo.width / longSide)
        val rows = max(2, BLOCKS * photo.height / longSide)
        val software = if (photo.config == Bitmap.Config.HARDWARE) photo.copy(Bitmap.Config.ARGB_8888, false) else photo
        val small = software.scale(columns * BLOCK_PIXELS, rows * BLOCK_PIXELS)
        val pixels = IntArray(small.width * small.height)
        small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
        if (software !== photo) software.recycle()
        if (small !== software) small.recycle()
        return createBitmap(columns, rows).apply {
            setPixels(blocks(pixels, columns, rows), 0, columns, 0, 0, columns, rows)
        }
    }

    internal fun blocks(pixels: IntArray, columns: Int, rows: Int): IntArray {
        val stride = columns * BLOCK_PIXELS
        val paper = IntArray(columns * rows) { block ->
            val left = block % columns * BLOCK_PIXELS
            val top = block / columns * BLOCK_PIXELS
            val inside = IntArray(BLOCK_PIXELS * BLOCK_PIXELS) {
                pixels[(top + it / BLOCK_PIXELS) * stride + left + it % BLOCK_PIXELS]
            }
            SHIFTS.fold(CHANNEL shl 24) { color, shift ->
                val values = IntArray(inside.size) { inside[it] shr shift and CHANNEL }.apply { sort() }
                color or (values[(values.lastIndex * PAPER_SHARE).toInt()] shl shift)
            }
        }
        return smooth(paper, columns, rows)
    }

    /** The mean of a block and those around it, so that no edge shows. */
    private fun smooth(paper: IntArray, columns: Int, rows: Int) = IntArray(paper.size) { block ->
        val column = block % columns
        val row = block / columns
        val near = (max(0, row - 1)..minOf(rows - 1, row + 1)).flatMap { y ->
            (max(0, column - 1)..minOf(columns - 1, column + 1)).map { x -> paper[y * columns + x] }
        }
        SHIFTS.fold(CHANNEL shl 24) { color, shift ->
            color or (near.sumOf { it shr shift and CHANNEL } / near.size shl shift)
        }
    }
}
