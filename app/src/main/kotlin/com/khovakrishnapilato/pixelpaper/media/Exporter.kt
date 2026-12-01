package com.khovakrishnapilato.pixelpaper.media

import android.graphics.Bitmap
import androidx.exifinterface.media.ExifInterface
import com.khovakrishnapilato.pixelpaper.data.Library
import com.khovakrishnapilato.pixelpaper.data.Limits
import com.khovakrishnapilato.pixelpaper.data.UnreadableException
import com.khovakrishnapilato.pixelpaper.data.db.ItemEntity
import com.khovakrishnapilato.pixelpaper.data.db.ItemKind
import com.khovakrishnapilato.pixelpaper.data.edit.Recipe
import com.khovakrishnapilato.pixelpaper.data.files.FileFormat
import com.khovakrishnapilato.pixelpaper.data.files.FileStore
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Writes what leaves the app: a copy, made when it is handed over. */
class Exporter(
    private val library: Library,
    private val files: FileStore,
    private val renderer: Renderer,
    private val io: CoroutineDispatcher,
) {
    /** A document is always written as a PDF; a loose photograph leaves as it was shot unless it has a recipe. */
    suspend fun export(item: ItemEntity, name: String, report: (done: Int, total: Int) -> Unit = { _, _ -> }): File =
        withContext(io) {
            when (item.kind) {
                ItemKind.ALBUM -> {
                    val sheets = library.pagesOf(item.id).map { Sheet(File(it.path), it.recipe) }
                    writePdf(name, sheets, report)
                }

                ItemKind.PDF, ItemKind.PHOTO -> writeCopy(item, name)
            }
        }

    private suspend fun writePdf(name: String, sheets: List<Sheet>, report: (done: Int, total: Int) -> Unit): File =
        withContext(io) {
            files.requireSpace(sheets.sumOf { it.file.length() })
            val target = files.newOutgoing(name, FileFormat.PDF.extension)
            target.outputStream().buffered().use { output ->
                PdfWriter(output, name).use { writer ->
                    for ((index, sheet) in sheets.withIndex()) {
                        ensureActive()
                        report(index + 1, sheets.size)
                        addSheet(writer, sheet)
                    }
                }
            }
            target
        }

    private suspend fun addSheet(writer: PdfWriter, sheet: Sheet) {
        val info = if (sheet.recipe.onlyTurns) JpegInfo.read(sheet.file) else null
        val exif = if (info == null) null else ExifInterface(sheet.file)
        if (info != null && exif != null && info.embeddable && !exif.isFlipped) {
            writer.addJpeg(sheet.file, info, exif.rotationDegrees + sheet.recipe.rotation)
            return
        }
        // One page at a time, and the bitmap is released before the next is opened.
        val rendered = files.newIncoming(FileFormat.JPEG.extension)
        try {
            renderJpeg(sheet.file, sheet.recipe, rendered)
            writer.addJpeg(rendered, JpegInfo.read(rendered) ?: throw UnreadableException(), rotation = 0)
        } finally {
            rendered.delete()
        }
    }

    private suspend fun writeCopy(item: ItemEntity, name: String): File {
        val source = File(item.path ?: throw UnreadableException())
        val format = FileFormat.of(source) ?: throw UnreadableException()
        files.requireSpace(source.length())
        if (item.kind == ItemKind.PDF || item.recipe.isIdentity) {
            return source.copyTo(files.newOutgoing(name, format.extension))
        }
        return files.newOutgoing(name, FileFormat.JPEG.extension).also { renderJpeg(source, item.recipe, it) }
    }

    /** A new file made of pixels only: what was cut off or blacked out is not in it, nor is any metadata. */
    private suspend fun renderJpeg(source: File, recipe: Recipe, target: File) {
        val drawn = renderer.render(source, recipe, Limits.EXPORT_PIXELS)
        try {
            target.outputStream().use { drawn.compress(Bitmap.CompressFormat.JPEG, Limits.EXPORT_QUALITY, it) }
        } finally {
            drawn.recycle()
        }
    }

    private data class Sheet(val file: File, val recipe: Recipe)
}
