package com.khovakrishnapilato.pixelpaper.media

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.core.graphics.createBitmap
import com.khovakrishnapilato.pixelpaper.data.UnreadableException
import java.io.File
import java.io.IOException
import kotlin.math.max

/** PDFs are opened for one question at a time and closed at once: no renderer outlives its page. */
object PdfPages {
    fun count(file: File): Int = open(file) { it.pageCount }

    fun render(file: File, index: Int, longSide: Int): Bitmap = open(file) { renderer ->
        renderer.openPage(index).use { page ->
            val scale = longSide.toFloat() / max(page.width, page.height)
            val bitmap = createBitmap(
                max(1, (page.width * scale).toInt()),
                max(1, (page.height * scale).toInt()),
            )
            bitmap.eraseColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bitmap
        }
    }

    private fun <T> open(file: File, block: (PdfRenderer) -> T): T = try {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use(block)
        }
    } catch (failure: SecurityException) {
        // Password protected.
        throw UnreadableException().apply { initCause(failure) }
    } catch (failure: IllegalArgumentException) {
        throw IOException("Broken PDF", failure)
    }
}
